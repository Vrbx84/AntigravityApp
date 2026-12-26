package com.agy.core;

import android.util.Log;

import com.agy.util.SecretRedactor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

/** Writes rotated (1 MiB), secret-redacted core stdout/stderr to files/logs/core.log. */
public final class CoreLogWriter {

    private static final String TAG = "CoreLogWriter";
    private static final long MAX_LOG_BYTES = 1024L * 1024L;

    private static final Object LOCK = new Object();
    private static File activeLogFile;
    private static Writer activeWriter;
    private static long writtenBytes = 0L;

    private CoreLogWriter() {
    }

    public static Writer open(File filesDir) {
        synchronized (LOCK) {
            closeActiveLocked();
            try {
                File dir = new File(filesDir, "logs");
                dir.mkdirs();
                File target = new File(dir, "core.log");
                if (target.isFile() && target.length() >= MAX_LOG_BYTES) {
                    rotate(target);
                }
                activeLogFile = target;
                activeWriter = new OutputStreamWriter(new FileOutputStream(target, false), StandardCharsets.UTF_8);
                writtenBytes = 0L;
                return activeWriter;
            } catch (Exception e) {
                Log.w(TAG, "cannot open core log", e);
                activeLogFile = null;
                activeWriter = null;
                return null;
            }
        }
    }

    public static void writeLine(Writer log, String line) {
        if (log == null || line == null) {
            return;
        }
        String safe = SecretRedactor.redact(line);
        synchronized (LOCK) {
            try {
                if (log == activeWriter && activeLogFile != null) {
                    if (writtenBytes >= MAX_LOG_BYTES) {
                        closeActiveLocked();
                        rotate(activeLogFile);
                        activeWriter = new OutputStreamWriter(
                                new FileOutputStream(activeLogFile, false), StandardCharsets.UTF_8);
                        writtenBytes = 0L;
                    }
                    activeWriter.write(safe);
                    activeWriter.write('\n');
                    activeWriter.flush();
                    writtenBytes += safe.length() + 1L;
                } else {
                    log.write(safe);
                    log.write('\n');
                    log.flush();
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static void rotate(File logFile) {
        try {
            File backup = new File(logFile.getParentFile(), logFile.getName() + ".1");
            if (backup.exists()) {
                backup.delete();
            }
            if (!logFile.renameTo(backup)) {
                new FileOutputStream(logFile, false).close();
            }
        } catch (Exception ignored) {
        }
    }

    private static void closeActiveLocked() {
        if (activeWriter != null) {
            try {
                activeWriter.close();
            } catch (Exception ignored) {
            }
            activeWriter = null;
        }
    }

    public static void closeQuietly(Writer writer) {
        synchronized (LOCK) {
            if (writer == null) {
                return;
            }
            if (writer == activeWriter) {
                closeActiveLocked();
            } else {
                try {
                    writer.close();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
