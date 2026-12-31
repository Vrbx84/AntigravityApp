package com.agy.core;

import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import android.util.Log;

import com.agy.runtime.NetworkConfigWriter;
import com.agy.runtime.RuntimeManager;
import com.agy.util.AtomicFileWriter;
import com.agy.util.FileModeUtil;
import com.agy.util.ProcessUtils;
import com.agy.util.SecretRedactor;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Supervises the embedded agy-byom local gateway (127.0.0.1:24181) so the
 * Antigravity engine routes custom BYOK providers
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

    private static final long START_TIMEOUT_MS = 4500L;
    private static final long SYNC_TIMEOUT_MS = 20_000L;
    private static final int MAX_CONFIG_BYTES = 4 * 1024 * 1024;
    private static final long MAX_LOG_BYTES = 1024L * 1024L;
    private static final int MAX_SYNC_OUTPUT_CHARS = 1500;
    private static final long WATCHDOG_INTERVAL_MS = 5000L;
    private static final int WATCHDOG_HEALTH_TIMEOUT_MS = 1500;
    private static final int WATCHDOG_MAX_FAILURES = 3;
    private static final int STREAM_CHUNK_BYTES = 65536;
    private static final long CA_WAIT_TIMEOUT_MS = 8000L;
    private static final long CA_REFRESH_TIMEOUT_MS = 30_000L;
    private static final String BYOM_GOMEMLIMIT = "192MiB";

    private static final Object LOCK = new Object();
    private static final Object LOG_LOCK = new Object();
    private static long sharedLogBytes = -1L;
    private static volatile Process gatewayProcess;
    private static volatile boolean portConfirmedReady = false;
    private static volatile boolean stopping = false;
    private static volatile boolean dnsPatchWarning = false;
    private static volatile Thread watchdogThread;
    private static volatile Thread caRefreshThread;

    private ByomGatewaySupervisor() {
    }

    public static boolean isPortReady() {
        return isGatewayHealthy(250);
    }

    public static boolean wasStartedReady() {
        return portConfirmedReady && isGatewayHealthy(200);
    }

    public static boolean isDnsPatchWarning() {
        return dnsPatchWarning;
    }

    /** Returns agy-byom's auto-generated local CA cert ($filesDir/.config/agy-byom/certs/ca.crt). */
    public static File getLocalCaCertFile(File filesDir) {
        if (filesDir == null) {
            return null;
        }
        File ca = new File(new File(configDir(filesDir), "certs"), "ca.crt");
        return (ca.isFile() && ca.length() > 0) ? ca : null;
    }

    /**
     * Returns the Android combined CA bundle (runtime public CAs + agy-byom local CA)
     * so language_server's Go/gRPC TLS client trusts 127.0.0.1:24181 for voice dictation
     * (StreamVoice / AICode HTTP/2 gRPC) without mutating runtime/certs/ca-certificates.crt.
     */
    public static File getCertBundleFile(File filesDir) {
        if (filesDir == null) {
            return null;
        }
        File bundle = new File(new File(configDir(filesDir), "certs"), "ca-bundle.pem");
        return (bundle.isFile() && bundle.length() > 0) ? bundle : null;
    }

    /** Waits up to {@code timeoutMs} for port 24181 to close (used by relaunch). */
    public static boolean waitForPortClosed(long timeoutMs) {
        long deadline = System.currentTimeMillis() + Math.max(0L, timeoutMs);
        while (System.currentTimeMillis() < deadline) {
            if (!isPortOpen(PORT, 120)) {
                return true;
            }
            ProcessUtils.sleep(80);
        }
        return !isPortOpen(PORT, 120);
    }

    /**
     * Ensures the agy-byom gateway binary is running on 127.0.0.1:24181 before
     * language_server launches. Best-effort: never crashes startup if absent.
     */
    public static boolean ensureStarted(RuntimeManager runtime, File filesDir) {
        synchronized (LOCK) {
            stopping = false;
            return ensureStartedLocked(runtime, filesDir);
        }
    }

    private static boolean ensureStartedLocked(RuntimeManager runtime, File filesDir) {
        if (isGatewayHealthy(250)) {
            portConfirmedReady = true;
            if (!ensureCombinedCaBundle(runtime, filesDir, CA_WAIT_TIMEOUT_MS)) {
                scheduleCaBundleRefresh(runtime, filesDir);
            }
            startWatchdogLocked(runtime, filesDir);
            return true;
        }
        // Reap any stale/orphaned same-UID agy-byom process holding or lingering on PORT.
        if (isPortOpen(PORT, 120) || !findSameUidByomPids().isEmpty()) {
            Log.w(TAG, "reaping stale same-UID agy-byom process(es) before launch");
            reapOrphanGatewayProcesses();
            waitForPortClosed(1500L);
        }
        File bin = new File(runtime.getBinDir(), BINARY_NAME);
        if (!bin.isFile()) {
            Log.w(TAG, "agy-byom binary missing at " + bin.getAbsolutePath());
            portConfirmedReady = false;
            return false;
        }
        Process proc = null;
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
            proc = pb.start();
            gatewayProcess = proc;

            final Process logProc = proc;
            Thread logger = new Thread(() -> drainLog(logProc, logFile), "ByomLogThread");
            logger.setDaemon(true);
            logger.start();

            long deadline = System.currentTimeMillis() + START_TIMEOUT_MS;
            while (System.currentTimeMillis() < deadline) {
                if (stopping) {
                    terminateGatewayProcess(proc);
                    portConfirmedReady = false;
                    return false;
                }
                if (!ProcessUtils.isAlive(proc)) {
                    Log.w(TAG, "agy-byom exited early (code " + ProcessUtils.exitCode(proc) + ")");
                    if (gatewayProcess == proc) {
                        gatewayProcess = null;
                    }
                    portConfirmedReady = false;
                    return false;
                }
                if (isGatewayHealthy(250)) {
                    portConfirmedReady = true;
                    if (!ensureCombinedCaBundle(runtime, filesDir, CA_WAIT_TIMEOUT_MS)) {
                        scheduleCaBundleRefresh(runtime, filesDir);
                    }
                    startWatchdogLocked(runtime, filesDir);
                    Log.i(TAG, "agy-byom ready at " + GATEWAY_URL);
                    return true;
                }
                ProcessUtils.sleep(80);
            }
            Log.w(TAG, "timed out waiting for agy-byom on port " + PORT + "; terminating hung process");
            terminateGatewayProcess(proc);
            portConfirmedReady = false;
            return false;
        } catch (Throwable t) {
            if (proc != null) {
                terminateGatewayProcess(proc);
            }
            Log.w(TAG, "failed to launch agy-byom: " + t.getMessage());
            portConfirmedReady = false;
            return false;
        }
    }

    private static void terminateGatewayProcess(Process proc) {
        if (proc == null) {
            return;
        }
        if (gatewayProcess == proc) {
            gatewayProcess = null;
        }
        ProcessUtils.terminateAndWait(proc, 400L, 400L);
    }

    private static void startWatchdogLocked(final RuntimeManager runtime, final File filesDir) {
        Thread existing = watchdogThread;
        if (existing != null && existing.isAlive()) {
            return;
        }
        Thread wd = new Thread(() -> runWatchdog(runtime, filesDir), "ByomWatchdog");
        wd.setDaemon(true);
        watchdogThread = wd;
        wd.start();
    }

    private static void runWatchdog(RuntimeManager runtime, File filesDir) {
        int consecutiveFailures = 0;
        while (!stopping) {
            ProcessUtils.sleep(WATCHDOG_INTERVAL_MS);
            if (stopping || !portConfirmedReady) {
                return;
            }
            if (isGatewayHealthy(WATCHDOG_HEALTH_TIMEOUT_MS)) {
                consecutiveFailures = 0;
                continue;
            }
            consecutiveFailures++;
            if (consecutiveFailures < WATCHDOG_MAX_FAILURES) {
                continue;
            }
            consecutiveFailures = 0;
            synchronized (LOCK) {
                if (stopping || !portConfirmedReady) {
                    return;
                }
                if (!isGatewayHealthy(WATCHDOG_HEALTH_TIMEOUT_MS)) {
                    Log.w(TAG, "agy-byom unhealthy or dead mid-session; terminating and restarting");
                    Process old = gatewayProcess;
                    if (old != null) {
                        terminateGatewayProcess(old);
                    }
                    reapOrphanGatewayProcesses();
                    waitForPortClosed(1200L);
                    ensureStartedLocked(runtime, filesDir);
                }
            }
        }
    }

    /**
     * Triggers `agy-byom sync-antigravity --unlock-orchestrator` so newly added
     * BYOK models appear in the native Antigravity model picker on relaunch.
     * Serialized with {@link #LOCK} and bounded by {@link #SYNC_TIMEOUT_MS}.
     */
    public static String syncSettings(RuntimeManager runtime, File filesDir) {
        synchronized (LOCK) {
            File bin = new File(runtime.getBinDir(), BINARY_NAME);
            if (!bin.isFile()) {
                return "Error: agy-byom binary not found";
            }
            Process proc = null;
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
                proc = pb.start();

                final Process activeProc = proc;
                final StringBuilder out = new StringBuilder();
                Thread reader = new Thread(() -> {
                    try (BufferedReader br = new BufferedReader(
                            new InputStreamReader(activeProc.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            synchronized (out) {
                                if (out.length() < MAX_SYNC_OUTPUT_CHARS) {
                                    int remain = MAX_SYNC_OUTPUT_CHARS - out.length();
                                    if (line.length() > remain) {
                                        out.append(line, 0, remain);
                                    } else {
                                        out.append(line).append('\n');
                                    }
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }, "ByomSyncDrain");
                reader.setDaemon(true);
                reader.start();

                // API-24-safe bounded wait (Process.waitFor(long, TimeUnit) requires API 26).
                long deadline = System.currentTimeMillis() + SYNC_TIMEOUT_MS;
                boolean timedOut = false;
                while (ProcessUtils.isAlive(proc)) {
                    if (System.currentTimeMillis() >= deadline) {
                        timedOut = true;
                        break;
                    }
                    ProcessUtils.sleep(80);
                }
                if (timedOut) {
                    ProcessUtils.terminateAndWait(proc, 400L, 400L);
                    reader.join(300L);
                    return "Error: sync timed out after " + (SYNC_TIMEOUT_MS / 1000L) + "s";
                }
                reader.join(500L);
                int code = ProcessUtils.exitCode(proc);
                String text;
                synchronized (out) {
                    text = redactSecrets(out.toString().trim());
                }
                return (code == 0 ? "OK" : "Error (exit " + code + ")")
                        + (text.isEmpty() ? "" : ": " + text);
            } catch (Throwable t) {
                if (proc != null) {
                    ProcessUtils.terminateAndWait(proc, 300L, 300L);
                }
                return "Error: " + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage());
            }
        }
    }

    public static void stop() {
        synchronized (LOCK) {
            stopping = true;
            portConfirmedReady = false;
            final Thread wd = watchdogThread;
            watchdogThread = null;
            if (wd != null) {
                wd.interrupt();
            }
            final Thread cr = caRefreshThread;
            caRefreshThread = null;
            if (cr != null) {
                cr.interrupt();
            }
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

    /** Forcefully reaps any lingering same-UID agy-byom / agy-byom-dns processes. */
    public static void forceKillOrphans() {
        synchronized (LOCK) {
            Process proc = gatewayProcess;
            if (proc != null) {
                terminateGatewayProcess(proc);
            }
            reapOrphanGatewayProcesses();
        }
    }

    private static void reapOrphanGatewayProcesses() {
        List<Integer> stale = findSameUidByomPids();
        if (stale.isEmpty()) {
            return;
        }
        signalPids(stale, OsConstants.SIGTERM);
        waitForPidsExit(stale, 400L);
        List<Integer> survivors = findSameUidByomPids();
        if (!survivors.isEmpty()) {
            signalPids(survivors, OsConstants.SIGKILL);
            waitForPidsExit(survivors, 400L);
        }
    }

    private static List<Integer> findSameUidByomPids() {
        List<Integer> result = new ArrayList<>();
        try {
            int myUid = Os.getuid();
            int myPid = Os.getpid();
            File procDir = new File("/proc");
            String[] entries = procDir.list();
            if (entries == null) {
                return result;
            }
            for (String entry : entries) {
                if (entry == null || entry.isEmpty() || !Character.isDigit(entry.charAt(0))) {
                    continue;
                }
                int pid;
                try {
                    pid = Integer.parseInt(entry);
                } catch (NumberFormatException ignored) {
                    continue;
                }
                if (pid <= 1 || pid == myPid) {
                    continue;
                }
                File pidDir = new File(procDir, entry);
                try {
                    StructStat st = Os.stat(pidDir.getAbsolutePath());
                    if (st == null || st.st_uid != myUid) {
                        continue;
                    }
                } catch (Throwable ignored) {
                    continue;
                }
                if (isByomExecutable(pidDir)) {
                    result.add(pid);
                }
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private static boolean isByomExecutable(File pidDir) {
        try {
            String exeTarget = Os.readlink(new File(pidDir, "exe").getAbsolutePath());
            if (isByomBinaryPath(exeTarget)) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        String argv0 = readProcArgv0(new File(pidDir, "cmdline"));
        return isByomBinaryPath(argv0);
    }

    private static boolean isByomBinaryPath(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        String clean = path.endsWith(" (deleted)")
                ? path.substring(0, path.length() - " (deleted)".length())
                : path;
        int slash = clean.lastIndexOf('/');
        String base = slash >= 0 ? clean.substring(slash + 1) : clean;
        return BINARY_NAME.equals(base) || "agy-byom-dns".equals(base);
    }

    private static String readProcArgv0(File cmdlineFile) {
        try (FileInputStream fis = new FileInputStream(cmdlineFile);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[512];
            int n;
            while ((n = fis.read(buf)) > 0) {
                for (int i = 0; i < n; i++) {
                    if (buf[i] == 0) {
                        bos.write(buf, 0, i);
                        return new String(bos.toByteArray(), StandardCharsets.UTF_8).trim();
                    }
                }
                bos.write(buf, 0, n);
                if (bos.size() >= 1024) {
                    break;
                }
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8).trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static void signalPids(List<Integer> pids, int sig) {
        for (Integer pid : pids) {
            if (pid != null && pid > 1) {
                try {
                    Os.kill(pid, sig);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void waitForPidsExit(List<Integer> pids, long timeoutMs) {
        long deadline = System.currentTimeMillis() + Math.max(0L, timeoutMs);
        while (System.currentTimeMillis() < deadline) {
            boolean anyAlive = false;
            for (Integer pid : pids) {
                if (pid != null && new File("/proc/" + pid).exists()) {
                    anyAlive = true;
                    break;
                }
            }
            if (!anyAlive) {
                return;
            }
            ProcessUtils.sleep(35);
        }
    }

    private static File configDir(File filesDir) {
        return new File(filesDir, ".config/agy-byom");
    }

    /**
     * Builds $filesDir/.config/agy-byom/certs/ca-bundle.pem by concatenating
     * Android's bundled public root CAs (runtime/certs/ca-certificates.crt) with
     * agy-byom's auto-generated local CA (certs/ca.crt).
     *
     * Without this, agy-byom finds no /etc/ssl/certs/ca-certificates.crt on Android
     * and never creates ca-bundle.pem, causing language_server's TLS/HTTP2 gRPC
     * voice dictation client to fail against 127.0.0.1:24181 with "TLS inspection".
     */
    private static void scheduleCaBundleRefresh(final RuntimeManager runtime, final File filesDir) {
        Thread existing = caRefreshThread;
        if (existing != null && existing.isAlive()) {
            return;
        }
        Thread t = new Thread(() -> {
            ensureCombinedCaBundle(runtime, filesDir, CA_REFRESH_TIMEOUT_MS);
            if (caRefreshThread == Thread.currentThread()) {
                caRefreshThread = null;
            }
        }, "ByomCaRefresh");
        t.setDaemon(true);
        caRefreshThread = t;
        t.start();
    }

    private static boolean ensureCombinedCaBundle(RuntimeManager runtime, File filesDir, long waitTimeoutMs) {
        try {
            File certsDir = new File(configDir(filesDir), "certs");
            File localCa = new File(certsDir, "ca.crt");
            long deadline = System.currentTimeMillis() + Math.max(0L, waitTimeoutMs);
            while (!stopping && (!localCa.isFile() || localCa.length() == 0) && System.currentTimeMillis() < deadline) {
                ProcessUtils.sleep(100);
            }
            if (!localCa.isFile() || localCa.length() == 0) {
                Log.w(TAG, "agy-byom local CA missing at " + localCa.getAbsolutePath()
                        + "; voice dictation TLS against 127.0.0.1:" + PORT + " may fail");
                return false;
            }
            File sysCa = runtime.getCertFile();
            if (sysCa == null || !sysCa.isFile() || sysCa.length() == 0) {
                Log.w(TAG, "runtime CA bundle missing; cannot build combined ca-bundle.pem");
                return false;
            }
            File bundleFile = new File(certsDir, "ca-bundle.pem");
            File stampFile = new File(certsDir, "ca-bundle.stamp");
            String expectedStamp = sysCa.length() + ":" + sysCa.lastModified()
                    + "|" + localCa.length() + ":" + localCa.lastModified();
            if (bundleFile.isFile() && bundleFile.length() > 0 && stampFile.isFile()) {
                String existing = readTextUpTo(stampFile, 256).trim();
                if (expectedStamp.equals(existing)) {
                    return true;
                }
            }
            certsDir.mkdirs();
            File tmp = new File(certsDir, "ca-bundle.pem.tmp");
            byte[] buf = new byte[16384];
            int lastByte = '\n';
            try (FileOutputStream fos = new FileOutputStream(tmp);
                 BufferedOutputStream bos = new BufferedOutputStream(fos)) {
                try (FileInputStream in = new FileInputStream(sysCa)) {
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        bos.write(buf, 0, n);
                        if (n > 0) {
                            lastByte = buf[n - 1] & 0xFF;
                        }
                    }
                }
                if (lastByte != '\n') {
                    bos.write('\n');
                }
                try (FileInputStream in = new FileInputStream(localCa)) {
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        bos.write(buf, 0, n);
                        if (n > 0) {
                            lastByte = buf[n - 1] & 0xFF;
                        }
                    }
                }
                if (lastByte != '\n') {
                    bos.write('\n');
                }
                bos.flush();
                fos.getFD().sync();
            }
            chmod0644(tmp);
            if (!tmp.renameTo(bundleFile)) {
                if (bundleFile.exists()) {
                    bundleFile.delete();
                }
                if (!tmp.renameTo(bundleFile)) {
                    tmp.delete();
                    Log.w(TAG, "failed to move ca-bundle.pem into place");
                    return false;
                }
            }
            chmod0644(bundleFile);
            AtomicFileWriter.writeText(stampFile, expectedStamp + "\n");
            Log.i(TAG, "wrote combined BYOM CA bundle at " + bundleFile.getAbsolutePath());
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "ensureCombinedCaBundle failed: " + t.getMessage());
            return false;
        }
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
     * Streams agy-byom into cfgDir/agy-byom-dns with constant heap memory and
     * rewrites the exact 16-byte literal "/etc/resolv.conf" (or "/proc/self/fd/99")
     * to "etc//resolv.conf" so pure-Go DNS reads $filesDir/etc/resolv.conf
     * (cwd=$filesDir) without mutating runtime/bin/agy-byom or requiring LD_PRELOAD.
     */
    private static File prepareDnsPatchedBinary(File srcBin, File cfgDir) {
        File dstBin = new File(cfgDir, "agy-byom-dns");
        File stampFile = new File(cfgDir, "agy-byom-dns.stamp");
        String expectedStamp = srcBin.length() + ":" + srcBin.lastModified();
        try {
            if (dstBin.isFile() && dstBin.length() == srcBin.length() && stampFile.isFile()) {
                String existing = readTextUpTo(stampFile, 256).trim();
                if (expectedStamp.equals(existing)) {
                    FileModeUtil.setExec(dstBin);
                    return dstBin;
                }
            }
            byte[] target = "etc//resolv.conf".getBytes(StandardCharsets.US_ASCII); // 16 bytes
            byte[] n1 = "/etc/resolv.conf".getBytes(StandardCharsets.US_ASCII);     // 16 bytes
            byte[] n2 = "/proc/self/fd/99".getBytes(StandardCharsets.US_ASCII);     // 16 bytes
            int overlap = target.length - 1;

            File tmp = new File(cfgDir, "agy-byom-dns.tmp");
            int patched = 0;
            byte[] window = new byte[STREAM_CHUNK_BYTES + overlap];
            int carry = 0;

            try (BufferedInputStream in = new BufferedInputStream(new FileInputStream(srcBin), STREAM_CHUNK_BYTES);
                 FileOutputStream fos = new FileOutputStream(tmp);
                 BufferedOutputStream out = new BufferedOutputStream(fos, STREAM_CHUNK_BYTES)) {
                int n;
                while ((n = in.read(window, carry, STREAM_CHUNK_BYTES)) != -1) {
                    int valid = carry + n;
                    if (valid <= overlap) {
                        carry = valid;
                        continue;
                    }
                    int patchLimit = valid - overlap;
                    patched += replaceInRange(window, patchLimit, n1, target);
                    patched += replaceInRange(window, patchLimit, n2, target);
                    out.write(window, 0, patchLimit);
                    System.arraycopy(window, patchLimit, window, 0, overlap);
                    carry = overlap;
                }
                if (carry > 0) {
                    patched += replaceInRange(window, carry, n1, target);
                    patched += replaceInRange(window, carry, n2, target);
                    out.write(window, 0, carry);
                }
                out.flush();
                fos.getFD().sync();
            }

            if (patched == 0) {
                dnsPatchWarning = true;
                Log.w(TAG, "agy-byom-dns warning: 0 resolv.conf literal(s) patched; check upstream binary layout");
            } else {
                dnsPatchWarning = false;
                Log.i(TAG, "prepared agy-byom-dns (patched " + patched + " resolv.conf literal(s))");
            }
            FileModeUtil.setExec(tmp);
            if (!tmp.renameTo(dstBin)) {
                if (dstBin.exists()) {
                    dstBin.delete();
                }
                if (!tmp.renameTo(dstBin)) {
                    tmp.delete();
                    Log.w(TAG, "rename agy-byom-dns failed; falling back to srcBin");
                    return srcBin;
                }
            }
            FileModeUtil.setExec(dstBin);
            AtomicFileWriter.writeText(stampFile, expectedStamp + "\n");
            return dstBin;
        } catch (Throwable t) {
            Log.w(TAG, "prepareDnsPatchedBinary failed, using srcBin: " + t.getMessage());
            return srcBin;
        }
    }

    /**
     * Replaces occurrences of {@code needle} whose match starts before {@code startLimit}
     * inside {@code buf[0..buf.length)} (caller ensures {@code buf} has {@code needle.length - 1}
     * overlap bytes available past {@code startLimit} when not at EOF).
     */
    static int replaceInRange(byte[] buf, int startLimit, byte[] needle, byte[] repl) {
        if (needle.length != repl.length || needle.length == 0) {
            return 0;
        }
        int maxStart = Math.min(startLimit - 1, buf.length - needle.length);
        if (maxStart < 0) {
            return 0;
        }
        int hits = 0;
        byte first = needle[0];
        for (int i = 0; i <= maxStart; i++) {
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

    private static String readTextUpTo(File file, int maxBytes) throws IOException {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream(Math.min((int) file.length(), 4096))) {
            byte[] chunk = new byte[Math.min(maxBytes, 8192)];
            int total = 0;
            int n;
            while (total < maxBytes && (n = fis.read(chunk, 0, Math.min(chunk.length, maxBytes - total))) != -1) {
                bos.write(chunk, 0, n);
                total += n;
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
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
        env.put("GOMEMLIMIT", BYOM_GOMEMLIMIT);
        env.remove("LD_LIBRARY_PATH");
        env.remove("LD_PRELOAD");
    }

    private static void seedConfigIfNeeded(File cfgDir, File appDataDir) {
        File cfgFile = new File(cfgDir, "config.json");
        if (cfgFile.isFile() && cfgFile.length() > 10) {
            if (cfgFile.length() > MAX_CONFIG_BYTES) {
                Log.w(TAG, "config.json exceeds " + MAX_CONFIG_BYTES + " bytes; skipping auto-patch");
                return;
            }
            // Ensure hubSettingsPath points to appDataDir/settings.json without overwriting user providers.
            try {
                String raw = readTextUpTo(cfgFile, MAX_CONFIG_BYTES);
                JSONObject root = new JSONObject(raw);
                boolean changed = false;
                JSONObject server = root.optJSONObject("server");
                if (server == null) {
                    server = new JSONObject();
                    root.put("server", server);
                    changed = true;
                }
                if (!"127.0.0.1".equals(server.optString("host", ""))) {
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
                    AtomicFileWriter.writeText(cfgFile, root.toString(2) + "\n", 0600);
                } else {
                    chmod0600(cfgFile);
                }
            } catch (Throwable t) {
                Log.w(TAG, "failed to parse/update existing config.json: " + t.getMessage());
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
            AtomicFileWriter.writeText(cfgFile, root.toString(2) + "\n", 0600);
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

    private static void chmod0644(File file) {
        try {
            android.system.Os.chmod(file.getAbsolutePath(), 0644);
        } catch (Throwable ignored) {
            file.setReadable(true, false);
            file.setWritable(false, false);
            file.setWritable(true, true);
        }
    }

    private static String redactSecrets(String line) {
        return SecretRedactor.redact(line);
    }

    private static void drainLog(Process proc, File logFile) {
        Writer w = null;
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
            synchronized (LOG_LOCK) {
                w = openRotatedLogWriter(logFile);
                if (sharedLogBytes < 0L) {
                    sharedLogBytes = logFile.isFile() ? logFile.length() : 0L;
                }
            }
            String line;
            while ((line = br.readLine()) != null) {
                String safeLine = redactSecrets(line);
                synchronized (LOG_LOCK) {
                    if (sharedLogBytes >= MAX_LOG_BYTES) {
                        closeQuietly(w);
                        rotateLogFile(logFile);
                        w = openRotatedLogWriter(logFile);
                        sharedLogBytes = 0L;
                    } else if (w == null) {
                        w = openRotatedLogWriter(logFile);
                    }
                    if (w != null) {
                        w.write(safeLine);
                        w.write('\n');
                        w.flush();
                        sharedLogBytes += safeLine.length() + 1L;
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            closeQuietly(w);
        }
    }

    private static Writer openRotatedLogWriter(File logFile) throws IOException {
        if (logFile.isFile() && logFile.length() >= MAX_LOG_BYTES) {
            rotateLogFile(logFile);
            sharedLogBytes = 0L;
        }
        return new OutputStreamWriter(new FileOutputStream(logFile, true), StandardCharsets.UTF_8);
    }

    private static void rotateLogFile(File logFile) {
        try {
            File backup = new File(logFile.getParentFile(), logFile.getName() + ".1");
            if (backup.exists()) {
                backup.delete();
            }
            if (!logFile.renameTo(backup)) {
                new FileOutputStream(logFile, false).close();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void closeQuietly(Writer w) {
        if (w != null) {
            try {
                w.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean isGatewayHealthy(int timeoutMs) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(GATEWAY_URL + "/healthz");
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setUseCaches(false);
            conn.setInstanceFollowRedirects(false);
            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                return false;
            }
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                char[] buf = new char[256];
                int n;
                while (sb.length() < 512 && (n = br.read(buf)) > 0) {
                    sb.append(buf, 0, n);
                }
                String body = sb.toString();
                return body.contains("\"ok\":true") || body.contains("\"ok\": true");
            }
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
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
