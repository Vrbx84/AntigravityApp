package com.agy.core;

import android.util.Log;

import com.agy.runtime.NetworkConfigWriter;
import com.agy.runtime.RuntimeManager;
import com.agy.util.AtomicFileWriter;
import com.agy.util.FileModeUtil;
import com.agy.util.ProcessUtils;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Supervises the embedded agy-byom local gateway (127.0.0.1:24181) so the
 * unmodified Antigravity v2.42.1 engine routes custom BYOK providers
 * (OpenRouter, NVIDIA NIM, Claude, OpenAI, Groq, DeepSeek, Ollama, ChatGPT,
 * etc.) straight into the native model picker while still forwarding native
 * Google requests upstream.
 */
public final class ByomGatewaySupervisor {

    private static final String TAG = "ByomGateway";
    public static final int PORT = 24181;
    public static final String GATEWAY_URL = "http://127.0.0.1:" + PORT;
    public static final String STUDIO_URL = GATEWAY_URL + "/studio";
    public static final String BINARY_NAME = "agy-byom";

    private static final Object LOCK = new Object();
    private static volatile Process gatewayProcess;
    private static volatile boolean portConfirmedReady = false;

    private ByomGatewaySupervisor() {
    }

    public static boolean isPortReady() {
        return isPortOpen(PORT, 150);
    }

    public static boolean wasStartedReady() {
        return portConfirmedReady && isPortOpen(PORT, 120);
    }

    /**
     * Ensures the agy-byom gateway binary is running on 127.0.0.1:24181 before
     * language_server launches. Best-effort: never crashes startup if absent.
     */
    public static boolean ensureStarted(RuntimeManager runtime, File filesDir) {
        synchronized (LOCK) {
            if (isPortOpen(PORT, 150)) {
                portConfirmedReady = true;
                return true;
            }
            File bin = new File(runtime.getBinDir(), BINARY_NAME);
            if (!bin.isFile()) {
                Log.w(TAG, "agy-byom binary missing at " + bin.getAbsolutePath());
                portConfirmedReady = false;
                return false;
            }
            try {
                FileModeUtil.setExec(bin);
                File cfgDir = configDir(filesDir);
                cfgDir.mkdirs();
                ensureResolvConf(runtime, filesDir);
                seedConfigIfNeeded(cfgDir, runtime.getAppDataDir());
                File execBin = prepareDnsPatchedBinary(bin, cfgDir);

                File logDir = new File(filesDir, "logs");
                logDir.mkdirs();
                File logFile = new File(logDir, "byom.log");

                ProcessBuilder pb = new ProcessBuilder(
                        execBin.getAbsolutePath(),
                        "serve",
                        "--port", String.valueOf(PORT)
                );
                pb.directory(filesDir);
                pb.redirectErrorStream(true);
                applyGatewayEnv(pb, runtime, filesDir, cfgDir);
                final Process proc = pb.start();
                gatewayProcess = proc;

                Thread logger = new Thread(() -> drainLog(proc, logFile), "ByomLogThread");
                logger.setDaemon(true);
                logger.start();

                long deadline = System.currentTimeMillis() + 4500L;
                while (System.currentTimeMillis() < deadline) {
                    if (!ProcessUtils.isAlive(proc)) {
                        Log.w(TAG, "agy-byom exited early (code " + ProcessUtils.exitCode(proc) + ")");
                        portConfirmedReady = false;
                        return false;
                    }
                    if (isPortOpen(PORT, 150)) {
                        portConfirmedReady = true;
                        Log.i(TAG, "agy-byom ready at " + GATEWAY_URL);
                        return true;
                    }
                    ProcessUtils.sleep(80);
                }
                Log.w(TAG, "timed out waiting for agy-byom on port " + PORT);
                portConfirmedReady = false;
                return false;
            } catch (Throwable t) {
                Log.w(TAG, "failed to launch agy-byom: " + t.getMessage());
                portConfirmedReady = false;
                return false;
            }
        }
    }

    /**
     * Triggers `agy-byom sync-antigravity --unlock-orchestrator` so newly added
     * BYOK models appear in the native Antigravity model picker on relaunch.
     */
    public static String syncSettings(RuntimeManager runtime, File filesDir) {
        File bin = new File(runtime.getBinDir(), BINARY_NAME);
        if (!bin.isFile()) {
            return "agy-byom binary not found";
        }
        try {
            File cfgDir = configDir(filesDir);
            cfgDir.mkdirs();
            ensureResolvConf(runtime, filesDir);
            seedConfigIfNeeded(cfgDir, runtime.getAppDataDir());
            File execBin = prepareDnsPatchedBinary(bin, cfgDir);
            ProcessBuilder pb = new ProcessBuilder(
                    execBin.getAbsolutePath(),
                    "sync-antigravity",
                    "--unlock-orchestrator"
            );
            pb.directory(filesDir);
            pb.redirectErrorStream(true);
            applyGatewayEnv(pb, runtime, filesDir, cfgDir);
            Process proc = pb.start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null && out.length() < 1500) {
                    out.append(line).append('\n');
                }
            }
            int code = proc.waitFor();
            return (code == 0 ? "OK" : "exit " + code) + (out.length() > 0 ? ": " + out.toString().trim() : "");
        } catch (Throwable t) {
            return "Sync error: " + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage());
        }
    }

    public static void stop() {
        synchronized (LOCK) {
            portConfirmedReady = false;
            final Process proc = gatewayProcess;
            gatewayProcess = null;
            if (proc != null) {
                try {
                    proc.destroy();
                } catch (Throwable ignored) {
                }
                Thread reaper = new Thread(
                        () -> ProcessUtils.terminateAndWait(proc, 400L, 400L),
                        "ByomStopReaper");
                reaper.setDaemon(true);
                reaper.start();
            }
        }
    }

    private static File configDir(File filesDir) {
        return new File(filesDir, ".config/agy-byom");
    }

    /**
     * Ensures $filesDir/etc/resolv.conf exists and has at least one nameserver so
     * Go's pure-Go resolver (reading "etc//resolv.conf" with cwd=$filesDir) never
     * falls back to [::1]:53 on Android.
     */
    private static void ensureResolvConf(RuntimeManager runtime, File filesDir) {
        File resolv = new File(filesDir, "etc/resolv.conf");
        try {
            NetworkConfigWriter.write(runtime.appContext());
        } catch (Throwable t) {
            Log.w(TAG, "NetworkConfigWriter failed: " + t.getMessage());
        }
        if (resolv.isFile() && resolv.length() >= 12) {
            return;
        }
        try {
            File etcDir = resolv.getParentFile();
            if (etcDir != null) {
                etcDir.mkdirs();
            }
            AtomicFileWriter.writeText(resolv, "nameserver 8.8.8.8\nnameserver 1.1.1.1\n");
        } catch (Throwable t) {
            Log.w(TAG, "fallback resolv.conf write failed: " + t.getMessage());
        }
    }

    /**
     * Copies agy-byom into cfgDir/agy-byom-dns and rewrites the exact 16-byte
     * literal "/etc/resolv.conf" (or "/proc/self/fd/99") to "etc//resolv.conf"
     * so pure-Go DNS reads $filesDir/etc/resolv.conf (cwd=$filesDir) without
     * mutating runtime/bin/agy-byom or requiring LD_PRELOAD.
     */
    private static File prepareDnsPatchedBinary(File srcBin, File cfgDir) {
        File dstBin = new File(cfgDir, "agy-byom-dns");
        File stampFile = new File(cfgDir, "agy-byom-dns.stamp");
        String expectedStamp = srcBin.length() + ":" + srcBin.lastModified();
        try {
            if (dstBin.isFile() && dstBin.length() == srcBin.length() && stampFile.isFile()) {
                byte[] sb = readAllBytes(stampFile);
                if (expectedStamp.equals(new String(sb, StandardCharsets.UTF_8).trim())) {
                    FileModeUtil.setExec(dstBin);
                    return dstBin;
                }
            }
            byte[] data = readAllBytes(srcBin);
            byte[] target = "etc//resolv.conf".getBytes(StandardCharsets.US_ASCII); // 16 bytes
            byte[] n1 = "/etc/resolv.conf".getBytes(StandardCharsets.US_ASCII);     // 16 bytes
            byte[] n2 = "/proc/self/fd/99".getBytes(StandardCharsets.US_ASCII);     // 16 bytes
            int patched = replaceInPlace(data, n1, target) + replaceInPlace(data, n2, target);
            File tmp = new File(cfgDir, "agy-byom-dns.tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(data);
                fos.getFD().sync();
            }
            FileModeUtil.setExec(tmp);
            if (dstBin.exists()) {
                dstBin.delete();
            }
            if (!tmp.renameTo(dstBin)) {
                Log.w(TAG, "rename agy-byom-dns failed; falling back to srcBin");
                return srcBin;
            }
            FileModeUtil.setExec(dstBin);
            AtomicFileWriter.writeText(stampFile, expectedStamp + "\n");
            Log.i(TAG, "prepared agy-byom-dns (patched " + patched + " resolv.conf literal(s))");
            return dstBin;
        } catch (Throwable t) {
            Log.w(TAG, "prepareDnsPatchedBinary failed, using srcBin: " + t.getMessage());
            return srcBin;
        }
    }

    private static int replaceInPlace(byte[] buf, byte[] needle, byte[] repl) {
        if (needle.length != repl.length || needle.length == 0) {
            return 0;
        }
        int hits = 0;
        byte first = needle[0];
        int limit = buf.length - needle.length;
        for (int i = 0; i <= limit; i++) {
            if (buf[i] != first) {
                continue;
            }
            boolean match = true;
            for (int j = 1; j < needle.length; j++) {
                if (buf[i + j] != needle[j]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                System.arraycopy(repl, 0, buf, i, repl.length);
                hits++;
                i += needle.length - 1;
            }
        }
        return hits;
    }

    private static byte[] readAllBytes(File file) throws Exception {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream((int) Math.min(file.length(), 16 * 1024 * 1024))) {
            byte[] chunk = new byte[65536];
            int n;
            while ((n = fis.read(chunk)) != -1) {
                bos.write(chunk, 0, n);
            }
            return bos.toByteArray();
        }
    }

    private static void applyGatewayEnv(ProcessBuilder pb, RuntimeManager runtime, File filesDir, File cfgDir) {
        Map<String, String> env = pb.environment();
        env.put("HOME", filesDir.getAbsolutePath());
        env.put("XDG_CONFIG_HOME", new File(filesDir, ".config").getAbsolutePath());
        env.put("XDG_DATA_HOME", new File(filesDir, ".local/share").getAbsolutePath());
        env.put("AGY_BYOM_CONFIG_DIR", cfgDir.getAbsolutePath());
        env.put("AGY_BYOM_URL", GATEWAY_URL);
        env.put("TMPDIR", runtime.appContext().getCacheDir().getAbsolutePath());
        env.put("SSL_CERT_FILE", runtime.getCertFile().getAbsolutePath());
        env.put("GODEBUG", "netdns=go");
        env.remove("LD_LIBRARY_PATH");
        env.remove("LD_PRELOAD");
    }

    private static void seedConfigIfNeeded(File cfgDir, File appDataDir) {
        File cfgFile = new File(cfgDir, "config.json");
        if (cfgFile.isFile() && cfgFile.length() > 10) {
            // Ensure hubSettingsPath points to appDataDir/settings.json without overwriting user providers.
            try (FileInputStream fis = new FileInputStream(cfgFile)) {
                byte[] buf = new byte[(int) Math.min(cfgFile.length(), 256 * 1024)];
                int n = fis.read(buf);
                if (n > 0) {
                    JSONObject root = new JSONObject(new String(buf, 0, n, StandardCharsets.UTF_8));
                    boolean changed = false;
                    JSONObject server = root.optJSONObject("server");
                    if (server == null) {
                        server = new JSONObject();
                        root.put("server", server);
                        changed = true;
                    }
                    if (!server.has("host")) {
                        server.put("host", "127.0.0.1");
                        changed = true;
                    }
                    if (server.optInt("port", 0) != PORT) {
                        server.put("port", PORT);
                        changed = true;
                    }
                    JSONObject agy = root.optJSONObject("antigravity");
                    if (agy == null) {
                        agy = new JSONObject();
                        root.put("antigravity", agy);
                        changed = true;
                    }
                    String targetHub = new File(appDataDir, "settings.json").getAbsolutePath();
                    if (!targetHub.equals(agy.optString("hubSettingsPath", ""))) {
                        agy.put("hubSettingsPath", targetHub);
                        changed = true;
                    }
                    if (changed) {
                        AtomicFileWriter.writeText(cfgFile, root.toString(2) + "\n");
                        chmod0600(cfgFile);
                    }
                }
            } catch (Throwable ignored) {
            }
            return;
        }
        try {
            JSONObject server = new JSONObject()
                    .put("host", "127.0.0.1")
                    .put("port", PORT)
                    .put("readTimeoutSec", 60)
                    .put("writeTimeoutSec", 0)
                    .put("upstreamTimeoutSec", 180)
                    .put("logPrompts", false);
            JSONObject agy = new JSONObject()
                    .put("hubSettingsPath", new File(appDataDir, "settings.json").getAbsolutePath())
                    .put("unlockOrchestrator", true)
                    .put("exposeTierAliases", true);
            JSONObject root = new JSONObject()
                    .put("schemaVersion", 1)
                    .put("server", server)
                    .put("antigravity", agy);
            AtomicFileWriter.writeText(cfgFile, root.toString(2) + "\n");
            chmod0600(cfgFile);
        } catch (Throwable t) {
            Log.w(TAG, "seed config failed: " + t.getMessage());
        }
    }

    private static void chmod0600(File file) {
        try {
            android.system.Os.chmod(file.getAbsolutePath(), 0600);
        } catch (Throwable ignored) {
            file.setReadable(false, false);
            file.setReadable(true, true);
            file.setWritable(false, false);
            file.setWritable(true, true);
        }
    }

    private static void drainLog(Process proc, File logFile) {
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8));
             Writer w = new OutputStreamWriter(new FileOutputStream(logFile, true), StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                Log.d(TAG, line);
                w.write(line);
                w.write('\n');
                w.flush();
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isPortOpen(int port, int timeoutMs) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", port), timeoutMs);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
