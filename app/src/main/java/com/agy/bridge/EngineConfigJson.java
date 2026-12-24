package com.agy.bridge;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Environment;
import android.util.Log;

import com.agy.runtime.RuntimeConfig;
import com.agy.runtime.RuntimeManager;
import com.agy.shell.ShizukuBridge;

import org.json.JSONObject;

import java.io.File;

/** Serializes the app config object injected as window.__APP_CONFIG__. */
public final class EngineConfigJson {

    private static final String TAG = "EngineConfigJson";
    private static final String DEFAULT_PROJECTS_FOLDER = "AntigravityProjects";

    private final Context appContext;
    private final RuntimeManager runtime;
    private final EngineBridge engine;
    private final ShizukuBridge shizuku;
    private final ThemeBridge theme;

    public EngineConfigJson(Context appContext, RuntimeManager runtime, EngineBridge engine,
                            ShizukuBridge shizuku, ThemeBridge theme) {
        this.appContext = appContext;
        this.runtime = runtime;
        this.engine = engine;
        this.shizuku = shizuku;
        this.theme = theme;
    }

    public String get() {
        try {
            JSONObject o = new JSONObject();
            o.put("productName", "antigravity-app");
            o.put("csrfToken", engine.getCsrfToken());
            o.put("appVersion", RuntimeConfig.CORE_VERSION);
            o.put("releaseChannel", "stable");
            o.put("devMode", false);
            o.put("enginePort", runtime.getHttpsPort());
            o.put("engineBaseUrl", engine.getBaseUrl());
            o.put("filesDir", appContext.getFilesDir().getAbsolutePath());
            o.put("runtimeDir", runtime.getRuntimeDir().getAbsolutePath());
            o.put("home", appContext.getFilesDir().getAbsolutePath());
            o.put("tmpDir", appContext.getCacheDir().getAbsolutePath());
            o.put("appDataDir", runtime.getAppDataDir().getAbsolutePath());
            o.put("workspaceRoot", getWorkspaceRoot());
            o.put("shizukuAvailable", shizuku.isAvailable());
            o.put("theme", theme.getTheme());
            String resolvedLang = com.agy.i18n.AppLanguageManager.resolveLanguage(appContext);
            String upstreamLocale = "zh-cn".equals(resolvedLang) ? "zh-CN"
                    : ("zh-tw".equals(resolvedLang) ? "zh-TW"
                    : ("es".equals(resolvedLang) || "ru".equals(resolvedLang) ? resolvedLang : "en"));
            o.put("locale", upstreamLocale);
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    private String getWorkspaceRoot() {
        File privateRoot = appContext.getFilesDir();
        if (!hasSharedStorageAccess()
                || !Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
            return privateRoot.getAbsolutePath();
        }

        File projectsRoot = new File(Environment.getExternalStorageDirectory(), DEFAULT_PROJECTS_FOLDER);
        if ((!projectsRoot.isDirectory() && !projectsRoot.mkdirs()) || !projectsRoot.canWrite()) {
            Log.w(TAG, "Shared project folder unavailable; using app-private workspace root: "
                    + projectsRoot.getAbsolutePath());
            return privateRoot.getAbsolutePath();
        }
        return projectsRoot.getAbsolutePath();
    }

    private boolean hasSharedStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return appContext.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED
                && appContext.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }
}
