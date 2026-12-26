package com.agy.util;

import android.system.Os;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Writes files atomically (unique sibling temp file + fsync + optional chmod + rename). */
public final class AtomicFileWriter {

    private static final String TAG = "AtomicFileWriter";

    private AtomicFileWriter() {
    }

    /** Text write via a unique sibling temp file then rename. */
    public static void writeText(File target, String content) {
        writeText(target, content, -1);
    }

    /**
     * Text write via a unique sibling temp file, applying {@code posixMode} (when >= 0)
     * before renaming into place so secret files are never momentarily world-readable.
     */
    public static boolean writeText(File target, String content, int posixMode) {
        if (target == null || content == null) {
            return false;
        }
        File dir = target.getParentFile();
        if (dir != null && !dir.exists() && !dir.mkdirs()) {
            Log.w(TAG, "writeText: cannot create parent dir for " + target.getName());
            return false;
        }
        File tmp = null;
        try {
            tmp = File.createTempFile("." + target.getName() + ".", ".tmp", dir);
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(content.getBytes(StandardCharsets.UTF_8));
                out.flush();
                out.getFD().sync();
            }
            if (posixMode >= 0) {
                applyMode(tmp, posixMode);
            }
            if (tmp.renameTo(target)) {
                return true;
            }
            if (target.delete() && tmp.renameTo(target)) {
                return true;
            }
            Log.w(TAG, "writeText: rename failed for " + target.getName());
            IoUtil.deleteQuietly(tmp);
            return false;
        } catch (Exception e) {
            Log.w(TAG, "writeText failed for " + target.getName() + ": " + e.getMessage());
            IoUtil.deleteQuietly(tmp);
            return false;
        }
    }

    private static void applyMode(File file, int mode) {
        try {
            Os.chmod(file.getAbsolutePath(), mode);
        } catch (Throwable ignored) {
            boolean ownerOnly = (mode & 0077) == 0;
            file.setReadable(false, false);
            file.setReadable((mode & 0444) != 0, ownerOnly);
            file.setWritable(false, false);
            file.setWritable((mode & 0222) != 0, ownerOnly);
            file.setExecutable(false, false);
            file.setExecutable((mode & 0111) != 0, ownerOnly);
        }
    }

    /**
     * Byte write used by the prefix rewriters: temp file, preserve permissions,
     * rename over. Falls back to an in-place write when rename-over is refused.
     * Returns true when the bytes landed.
     */
    public static boolean writeBytes(File file, byte[] data) {
        File dir = file.getParentFile();
        File tmp = null;
        try {
            tmp = File.createTempFile(file.getName() + ".", ".tmp", dir);
            try (OutputStream out = new FileOutputStream(tmp)) {
                out.write(data);
            }
            FileModeUtil.copyPermissions(file, tmp);
            if (!tmp.renameTo(file)) {
                try (OutputStream out = new FileOutputStream(file)) {
                    out.write(data);
                }
                IoUtil.deleteQuietly(tmp);
            }
            return true;
        } catch (Exception e) {
            Log.w(TAG, "writeBytes failed for " + file.getName() + ": " + e.getMessage());
            IoUtil.deleteQuietly(tmp);
            return false;
        }
    }
}
