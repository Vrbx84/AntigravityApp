package com.agy.core;

import android.app.ActivityManager;
import android.content.Context;
import android.util.Log;

import com.agy.runtime.RuntimeManager;

import java.io.File;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** Builds the environment for the glibc core child process. */
public final class CoreEnvironment {

    private static final String TAG = "CoreEnvironment";

    private CoreEnvironment() {
    }

    public static void apply(RuntimeManager rm, ProcessBuilder pb) {
        apply(rm, pb, ByomGatewaySupervisor.wasStartedReady());
    }

    public static void apply(RuntimeManager rm, ProcessBuilder pb, boolean useByom) {
        File files = rm.appContext().getFilesDir();
        File bin = rm.getBinDir();
        File appDataDir = rm.getAppDataDir();
        File appDataBin = new File(appDataDir, "bin");
        File localBin = new File(files, ".local/bin");
        appDataBin.mkdirs();
        localBin.mkdirs();

        Map<String, String> env = pb.environment();
        // HOME is the app files dir and never a temp dir; it is stable across
        // builds so the core always finds $HOME/.gemini (token, config, chats).
        env.put("HOME", files.getAbsolutePath());
        env.put("ANTIGRAVITY_APP_DATA_DIR", appDataDir.getAbsolutePath());
        env.put("TMPDIR", rm.appContext().getCacheDir().getAbsolutePath());
        Log.i(TAG, "core env: HOME=" + files.getAbsolutePath()
                + " appDataDir=" + appDataDir.getAbsolutePath()
                + " projectsDir=" + rm.getProjectsDir().getAbsolutePath()
                + " TMPDIR=" + rm.appContext().getCacheDir().getAbsolutePath());
        env.put("SSL_CERT_FILE", rm.getCertFile().getAbsolutePath());
        String inheritedPath = env.get("PATH");
        String basePath = bin.getAbsolutePath()
                + ":" + appDataBin.getAbsolutePath()
                + ":" + localBin.getAbsolutePath();
        env.put("PATH", basePath
                + (inheritedPath == null || inheritedPath.isEmpty() ? "" : ":" + inheritedPath));
        // The core's PTY spawner uses $SHELL (or falls back to /bin/bash, which
        // does not exist on Android). Point it at the bridge in runtime/bin.
        env.put("SHELL", new File(bin, "bash").getAbsolutePath());
        env.put("LANG", "C.UTF-8");
        env.put("LC_ALL", "C.UTF-8");
        // Android lacks /etc/localtime; pass IANA TZ so Go's embedded time/tzdata
        // and child sidecars (e.g. Swarm board) match the device's local timezone.
        String tz = env.get("TZ");
        if (tz == null || tz.trim().isEmpty()) {
            tz = resolveTimeZoneId();
            env.put("TZ", tz);
            Log.i(TAG, "core env: TZ=" + tz);
        }
        // Pure-Go resolver keeps DNS independent of Android's missing /etc.
        String godebug = env.get("GODEBUG");
        if (godebug == null || godebug.isEmpty()) {
            env.put("GODEBUG", "netdns=go");
        } else if (!godebug.contains("netdns=")) {
            env.put("GODEBUG", godebug + ",netdns=go");
        }
        // Soft memory limit for the Go runtime GC: keeps RSS bounded on mobile
        // without dropping features or causing OOM when the heap is below the limit.
        String goMemLimit = env.get("GOMEMLIMIT");
        if (goMemLimit == null || goMemLimit.isEmpty()) {
            goMemLimit = resolveGoMemLimit(rm.appContext());
            env.put("GOMEMLIMIT", goMemLimit);
            Log.i(TAG, "core env: GOMEMLIMIT=" + goMemLimit);
        }
        // Emits "ANTIGRAVITY_OPEN_URL: <url>" directly to stdout from language_server
        // so OpenUrlWatcher captures the auth URL and opens the external browser reliably.
        env.put("ANTIGRAVITY_VSCODE_HOST", "1");
        // Configure browser and desktop environment so core OAuth/open tools find the browser
        if (useByom) {
            env.put("CLOUD_CODE_URL", ByomGatewaySupervisor.GATEWAY_URL);
            env.put("GOOGLE_GEMINI_BASE_URL", ByomGatewaySupervisor.GATEWAY_URL);
            env.put("AICODE_ENDPOINT_URL", ByomGatewaySupervisor.GATEWAY_URL);
            env.put("AGY_BYOM_URL", ByomGatewaySupervisor.GATEWAY_URL);
            // Required local placeholder so google/genai SDK builds the client
            // targeting 127.0.0.1:24181 (real provider keys live in agy-byom).
            // Deliberately omits GEMINI_API_KEY per agy-byom #62.
            String existingKey = env.get("GOOGLE_API_KEY");
            if (existingKey == null || existingKey.isEmpty()) {
                env.put("GOOGLE_API_KEY", "agy-byom-local");
            }
            // Wire combined CA bundle (runtime public CAs + agy-byom local CA) so Go/gRPC
            // voice dictation (StreamVoice / AICode HTTP/2 TLS) trusts 127.0.0.1:24181
            // instead of failing with "exempt 127.0.0.1 from TLS inspection".
            File byomCaBundle = ByomGatewaySupervisor.getCertBundleFile(files);
            if (byomCaBundle != null) {
                String bundlePath = byomCaBundle.getAbsolutePath();
                env.put("SSL_CERT_FILE", bundlePath);
                env.put("GRPC_DEFAULT_SSL_ROOTS_FILE_PATH", bundlePath);
                Log.i(TAG, "core env: SSL_CERT_FILE wired to combined BYOM bundle " + bundlePath);
            } else {
                Log.w(TAG, "core env: combined BYOM CA bundle not ready at launch; voice dictation TLS may require reload");
            }
            File byomLocalCa = ByomGatewaySupervisor.getLocalCaCertFile(files);
            if (byomLocalCa != null) {
                env.put("NODE_EXTRA_CA_CERTS", byomLocalCa.getAbsolutePath());
            }
            Log.i(TAG, "core env: routing models via BYOM gateway " + ByomGatewaySupervisor.GATEWAY_URL);
        }
        File xdgOpen = new File(bin, "xdg-open");
        File chromeShim = new File(bin, "chrome");
        env.put("BROWSER", xdgOpen.getAbsolutePath());
        env.put("CHROME_PATH", chromeShim.getAbsolutePath());
        env.put("PUPPETEER_EXECUTABLE_PATH", chromeShim.getAbsolutePath());
        env.put("DISPLAY", ":0");
        env.put("WAYLAND_DISPLAY", "wayland-0");
        env.put("XDG_CURRENT_DESKTOP", "X-Generic");
        env.put("XDG_DATA_DIRS", rm.getRuntimeDir().getAbsolutePath());
        env.put("XDG_DATA_HOME", new File(files, ".local/share").getAbsolutePath());
        env.put("XDG_CONFIG_HOME", new File(files, ".config").getAbsolutePath());
        // The glibc loader resolves libraries via --library-path; keep bionic's out of the way.
        env.remove("LD_LIBRARY_PATH");
        // Do NOT export LD_PRELOAD into the process environment!
        // liblse_compat.so is a GLIBC library; exporting it in env causes Bionic's
        // dynamic linker to crash when executing /system/bin/sh (xdg-open, bridges, termux).
        // RuntimeManager.coreCommand() already preloads it into language_server via the
        // glibc loader's CLI argument: --preload <path>/liblse_compat.so.
        env.remove("LD_PRELOAD");
    }

    private static String resolveGoMemLimit(Context context) {
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                long totalMb = mi.totalMem / (1024L * 1024L);
                if (totalMb > 0) {
                    if (totalMb <= 4200) {
                        return "300MiB";
                    } else if (totalMb <= 6400) {
                        return "450MiB";
                    } else if (totalMb <= 8600) {
                        return "650MiB";
                    } else {
                        return "1024MiB";
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "450MiB";
    }

    /**
     * Resolves the device IANA timezone ID (e.g. "America/La_Paz") for Go's embedded
     * time/tzdata. If a custom ROM returns a synthetic Java "GMT+HH:MM" / "GMT-HH:MM"
     * offset instead of an IANA zone, converts it to POSIX TZ sign convention ("UTC = local + offset")
     * so Go and glibc never invert the offset sign.
     */
    public static String resolveTimeZoneId() {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Method get = sp.getMethod("get", String.class);
            Object prop = get.invoke(null, "persist.sys.timezone");
            if (prop instanceof String) {
                String tzProp = ((String) prop).trim();
                if (!tzProp.isEmpty() && !isSyntheticGmtOffset(tzProp)) {
                    return tzProp;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            TimeZone tz = TimeZone.getDefault();
            if (tz != null) {
                String id = tz.getID();
                if (id != null) {
                    id = id.trim();
                    if (!id.isEmpty() && !isSyntheticGmtOffset(id)) {
                        return id;
                    }
                }
                int offsetSec = tz.getOffset(System.currentTimeMillis()) / 1000;
                if (offsetSec == 0) {
                    return "UTC";
                }
                int posixWestSec = -offsetSec;
                char sign = posixWestSec >= 0 ? '+' : '-';
                int absMin = Math.abs(posixWestSec) / 60;
                int hh = absMin / 60;
                int mm = absMin % 60;
                return String.format(Locale.US, "UTC%c%02d:%02d", sign, hh, mm);
            }
        } catch (Throwable ignored) {
        }
        return "UTC";
    }

    private static boolean isSyntheticGmtOffset(String id) {
        return id.startsWith("GMT+") || id.startsWith("GMT-")
                || id.startsWith("UTC+") || id.startsWith("UTC-");
    }
}
