package com.agy.update;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebView;
import android.widget.Toast;

import java.io.File;

/**
 * Disabled no-op updater stub for personal BYOK builds (`com.alam.antigravity`).
 * Removes automatic GitHub Releases polling, APK downloading, Shizuku
 * `pm install -r`, and `REQUEST_INSTALL_PACKAGES` / PackageInstaller flows
 * while keeping the `window.electronUpdater` JS bridge safe and idle.
 */
public final class AppUpdateManager {

    public static final String STATE_IDLE = "idle";
    public static final String STATE_CHECKING = "checking for updates";
    public static final String STATE_AVAILABLE = "available for download";
    public static final String STATE_DOWNLOADING = "downloading";
    public static final String STATE_READY = "ready";

    public static final String EXTRA_OTA_NONCE = "com.agy.extra.OTA_NONCE";
    public static final String OTA_INTENT_NONCE = java.util.UUID.randomUUID().toString();

    private static volatile AppUpdateManager instance;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private AppUpdateManager(Context context) {
        this.appContext = context.getApplicationContext();
        cleanupLeftoverOtaFiles();
    }

    public static AppUpdateManager getInstance(Context context) {
        if (instance == null) {
            synchronized (AppUpdateManager.class) {
                if (instance == null) {
                    instance = new AppUpdateManager(context);
                }
            }
        }
        return instance;
    }

    public static File getOtaDir(Context context) {
        File dir = new File(context.getCacheDir(), "ota_updates");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static File getStagedApkFile(Context context) {
        return new File(getOtaDir(context), "update.apk");
    }

    public void attachWebView(WebView webView) {
        // Auto-update checks intentionally disabled.
    }

    public void detachWebView(WebView webView) {
        // No-op.
    }

    public void onWebViewPageFinished(WebView webView) {
        if (webView != null) {
            try {
                webView.evaluateJavascript(
                        "window.__agOnUpdaterStateChanged&&window.__agOnUpdaterStateChanged({\"type\":\"idle\"});",
                        null);
            } catch (Throwable ignored) {
            }
        }
    }

    public void onActivityResumed(Activity activity, WebView webView) {
        // Auto-update checks and pending package install prompts intentionally disabled.
    }

    public String getStateJson() {
        return "{\"type\":\"idle\"}";
    }

    public String getInstalledVersion() {
        try {
            PackageInfo pi = appContext.getPackageManager().getPackageInfo(appContext.getPackageName(), 0);
            if (pi != null && pi.versionName != null && !pi.versionName.trim().isEmpty()) {
                return normalizeVersion(pi.versionName);
            }
        } catch (Throwable ignored) {
        }
        return "2.43.3";
    }

    public static String normalizeVersion(String raw) {
        if (raw == null) {
            return "0.0.0";
        }
        String s = raw.trim();
        while (s.startsWith("v") || s.startsWith("V")) {
            s = s.substring(1).trim();
        }
        return s.isEmpty() ? "0.0.0" : s;
    }

    public static boolean isRemoteNewer(String installed, String remote) {
        return false;
    }

    public void checkForUpdates(final boolean manual) {
        if (manual) {
            showToast("In-app updates are disabled in this build");
        }
    }

    public void applyUpdate() {
        showToast("In-app updates are disabled in this build");
    }

    private void showToast(final String message) {
        mainHandler.post(() -> {
            try {
                Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {
            }
        });
    }

    private void cleanupLeftoverOtaFiles() {
        try {
            File apk = new File(new File(appContext.getCacheDir(), "ota_updates"), "update.apk");
            File meta = new File(new File(appContext.getCacheDir(), "ota_updates"), "update.json");
            File part = new File(new File(appContext.getCacheDir(), "ota_updates"), "update.apk.part");
            if (apk.exists()) apk.delete();
            if (meta.exists()) meta.delete();
            if (part.exists()) part.delete();
        } catch (Throwable ignored) {
        }
    }
}
