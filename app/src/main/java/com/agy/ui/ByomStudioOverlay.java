package com.agy.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.agy.core.ByomGatewaySupervisor;
import com.agy.core.CoreServerService;
import com.agy.runtime.RuntimeManager;
import com.agy.ui.download.FileDownloader;
import com.agy.util.LoopbackHost;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Adds a sleek draggable "BYOK" pill on top of the exact Antigravity Workbench
 * UI. Tapping it opens the embedded agy-byom Studio dashboard
 * (http://127.0.0.1:24181/studio) inside a full-screen overlay WebView with
 * one-tap "Sync & Reload" to inject newly added providers into the native
 * Antigravity model picker.
 */
public final class ByomStudioOverlay {

    private static final String PREFS_NAME = "agy_byok_overlay_prefs";
    private static final String KEY_PILL_TOP_MARGIN = "pill_top_margin_px";

    private final Activity activity;
    private final Context appContext;
    private final RuntimeManager runtimeManager;
    private final FrameLayout rootLayout;

    private TextView fabPill;
    private LinearLayout modalContainer;
    private LinearLayout offlinePanel;
    private WebView studioWebView;
    private TextView statusLabel;
    private TextView applyBtn;
    private volatile boolean open = false;
    private volatile boolean destroyed = false;
    private volatile boolean syncing = false;
    private final AtomicInteger openSessionSeq = new AtomicInteger(0);

    private float dragStartY = 0f;
    private float dragStartTopMargin = 0f;
    private boolean moved = false;

    public ByomStudioOverlay(Activity activity, RuntimeManager runtimeManager, FrameLayout rootLayout) {
        this.activity = activity;
        this.appContext = activity.getApplicationContext();
        this.runtimeManager = runtimeManager;
        this.rootLayout = rootLayout;
    }

    public void attach() {
        if (fabPill != null || destroyed) {
            return;
        }
        fabPill = buildPill();
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.TOP
        );
        int savedTop = loadPillTopMargin();
        int screenH = rootLayout.getHeight() > 0
                ? rootLayout.getHeight()
                : activity.getResources().getDisplayMetrics().heightPixels;
        int maxTop = Math.max(dp(120), screenH - dp(140));
        int initialTop = savedTop > 0 ? savedTop : dp(112);
        lp.topMargin = Math.max(dp(48), Math.min(maxTop, initialTop));
        lp.rightMargin = dp(10);
        rootLayout.addView(fabPill, lp);
        refreshPillBadgeAsync();
    }

    public boolean isOpen() {
        return open;
    }

    public boolean handleBack() {
        if (!open) {
            return false;
        }
        if (studioWebView != null && studioWebView.getVisibility() == View.VISIBLE && studioWebView.canGoBack()) {
            studioWebView.goBack();
            return true;
        }
        close();
        return true;
    }

    public void open() {
        if (open || destroyed) {
            return;
        }
        ensureModalCreated();
        if (fabPill != null) {
            fabPill.setVisibility(View.GONE);
        }
        modalContainer.setVisibility(View.VISIBLE);
        modalContainer.bringToFront();
        open = true;
        connectAndLoadStudio();
    }

    private void connectAndLoadStudio() {
        if (destroyed || !open || statusLabel == null || studioWebView == null) {
            return;
        }
        statusLabel.setText("Connecting :24181…");
        statusLabel.setTextColor(Color.parseColor("#9CA3AF"));
        if (offlinePanel != null) {
            offlinePanel.setVisibility(View.GONE);
        }
        studioWebView.setVisibility(View.VISIBLE);
        final int sessionId = openSessionSeq.incrementAndGet();
        final RuntimeManager rm = runtimeManager;
        final Context ctx = appContext;
        new Thread(() -> {
            final boolean ready = ByomGatewaySupervisor.ensureStarted(rm, ctx.getFilesDir());
            runOnUiIfAlive(() -> {
                if (!open || studioWebView == null || openSessionSeq.get() != sessionId) {
                    return;
                }
                updatePillText(ready);
                if (ready) {
                    statusLabel.setText("BYOK Live · 127.0.0.1:" + ByomGatewaySupervisor.PORT);
                    statusLabel.setTextColor(Color.parseColor("#34D399"));
                    if (offlinePanel != null) {
                        offlinePanel.setVisibility(View.GONE);
                    }
                    studioWebView.setVisibility(View.VISIBLE);
                    studioWebView.loadUrl(ByomGatewaySupervisor.STUDIO_URL);
                } else {
                    statusLabel.setText("Gateway offline (check logs/byom.log)");
                    statusLabel.setTextColor(Color.parseColor("#F59E0B"));
                    studioWebView.loadUrl("about:blank");
                    studioWebView.setVisibility(View.GONE);
                    if (offlinePanel != null) {
                        offlinePanel.setVisibility(View.VISIBLE);
                    }
                }
            });
        }, "ByomOpenThread").start();
    }

    public void close() {
        openSessionSeq.incrementAndGet();
        open = false;
        if (modalContainer != null) {
            modalContainer.setVisibility(View.GONE);
        }
        if (fabPill != null) {
            fabPill.setVisibility(View.VISIBLE);
            fabPill.bringToFront();
            refreshPillBadgeAsync();
        }
    }

    public void bringPillToFront() {
        if (fabPill != null && !open) {
            fabPill.bringToFront();
        } else if (modalContainer != null && open) {
            modalContainer.bringToFront();
        }
    }

    public void destroy() {
        openSessionSeq.incrementAndGet();
        destroyed = true;
        open = false;
        if (studioWebView != null) {
            WebView wv = studioWebView;
            studioWebView = null;
            try {
                wv.stopLoading();
                wv.loadUrl("about:blank");
                if (wv.getParent() instanceof ViewGroup) {
                    ((ViewGroup) wv.getParent()).removeView(wv);
                }
                wv.removeAllViews();
                wv.destroy();
            } catch (Throwable ignored) {
            }
        }
        if (modalContainer != null) {
            rootLayout.removeView(modalContainer);
            modalContainer = null;
        }
        offlinePanel = null;
        applyBtn = null;
        if (fabPill != null) {
            rootLayout.removeView(fabPill);
            fabPill = null;
        }
    }

    private void refreshPillBadgeAsync() {
        new Thread(() -> {
            final boolean ready = ByomGatewaySupervisor.isPortReady();
            runOnUiIfAlive(() -> updatePillText(ready));
        }, "ByomPillStatus").start();
    }

    private void updatePillText(boolean ready) {
        if (fabPill == null) {
            return;
        }
        fabPill.setText(ready ? "● BYOK" : "○ BYOK");
        fabPill.setContentDescription(ready
                ? "BYOM Studio gateway running. Tap to open."
                : "BYOM Studio gateway offline. Tap to open.");
    }

    private void runOnUiIfAlive(final Runnable task) {
        if (destroyed) {
            return;
        }
        activity.runOnUiThread(() -> {
            if (destroyed || activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            task.run();
        });
    }

    private TextView buildPill() {
        TextView pill = new TextView(activity) {
            @Override
            public boolean performClick() {
                super.performClick();
                open();
                return true;
            }
        };
        pill.setText("BYOK");
        pill.setContentDescription("Open BYOM Studio");
        pill.setTextColor(Color.WHITE);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setPadding(dp(12), dp(8), dp(12), dp(8));
        pill.setMinHeight(dp(36));
        pill.setGravity(Gravity.CENTER);
        pill.setElevation(dp(8));
        pill.setFocusable(true);
        pill.setClickable(true);

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.parseColor("#E60F1013"));
        normal.setCornerRadius(dp(99));
        normal.setStroke(dp(1), Color.parseColor("#FF2F71E3"));
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(Color.parseColor("#FF1C2333"));
        pressed.setCornerRadius(dp(99));
        pressed.setStroke(dp(1), Color.parseColor("#FF60A5FA"));
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        states.addState(new int[]{}, normal);
        pill.setBackground(states);

        pill.setOnTouchListener((v, ev) -> {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    dragStartY = ev.getRawY();
                    dragStartTopMargin = lp.topMargin;
                    moved = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dy = ev.getRawY() - dragStartY;
                    if (Math.abs(dy) > dp(6)) {
                        moved = true;
                        int maxTop = Math.max(dp(120), rootLayout.getHeight() - dp(140));
                        lp.topMargin = Math.max(dp(48), Math.min(maxTop, (int) (dragStartTopMargin + dy)));
                        v.setLayoutParams(lp);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    v.setPressed(false);
                    if (moved) {
                        savePillTopMargin(lp.topMargin);
                    } else {
                        v.performClick();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    return true;
                default:
                    return false;
            }
        });
        return pill;
    }

    private int loadPillTopMargin() {
        try {
            SharedPreferences sp = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            return sp.getInt(KEY_PILL_TOP_MARGIN, -1);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private void savePillTopMargin(int px) {
        try {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_PILL_TOP_MARGIN, px)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    private void ensureModalCreated() {
        if (modalContainer != null) {
            return;
        }
        modalContainer = new LinearLayout(activity);
        modalContainer.setOrientation(LinearLayout.VERTICAL);
        modalContainer.setBackgroundColor(Color.parseColor("#070708"));
        modalContainer.setVisibility(View.GONE);
        modalContainer.setClickable(true);

        // Top Bar
        final LinearLayout topBar = new LinearLayout(activity);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Color.parseColor("#0F1013"));
        final int basePadH = dp(10);
        final int basePadV = dp(10);
        topBar.setPadding(basePadH, basePadV, basePadH, basePadV);

        TextView backBtn = makeBarButton("← Back", "#1C1F26", "#2B303B", "#FFFFFF");
        backBtn.setContentDescription("Close BYOM Studio");
        backBtn.setOnClickListener(v -> close());
        topBar.addView(backBtn);

        LinearLayout titleWrap = new LinearLayout(activity);
        titleWrap.setOrientation(LinearLayout.VERTICAL);
        titleWrap.setPadding(dp(10), 0, dp(10), 0);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleWrap.setLayoutParams(titleLp);

        TextView title = new TextView(activity);
        title.setText("BYOM Studio");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleWrap.addView(title);

        statusLabel = new TextView(activity);
        statusLabel.setText("34+ Providers · OpenRouter / NVIDIA / Claude / Groq / Ollama");
        statusLabel.setTextColor(Color.parseColor("#9CA3AF"));
        statusLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        titleWrap.addView(statusLabel);

        topBar.addView(titleWrap);

        applyBtn = makeBarButton("↻ Sync & Reload", "#2F71E3", "#1D56B8", "#FFFFFF");
        applyBtn.setContentDescription("Sync BYOK models into picker and reload Antigravity");
        applyBtn.setOnClickListener(v -> applyAndReload());
        topBar.addView(applyBtn);

        modalContainer.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Native offline panel with Retry action
        offlinePanel = new LinearLayout(activity);
        offlinePanel.setOrientation(LinearLayout.VERTICAL);
        offlinePanel.setGravity(Gravity.CENTER);
        offlinePanel.setPadding(dp(24), dp(24), dp(24), dp(24));
        offlinePanel.setBackgroundColor(Color.parseColor("#070708"));
        offlinePanel.setVisibility(View.GONE);

        TextView offTitle = new TextView(activity);
        offTitle.setText("BYOM Gateway could not start");
        offTitle.setTextColor(Color.WHITE);
        offTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        offTitle.setTypeface(Typeface.DEFAULT_BOLD);
        offTitle.setGravity(Gravity.CENTER);
        offlinePanel.addView(offTitle);

        TextView offDesc = new TextView(activity);
        offDesc.setText("Verify agy-byom exists in runtime/bin and inspect logs/byom.log.");
        offDesc.setTextColor(Color.parseColor("#9CA3AF"));
        offDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        offDesc.setGravity(Gravity.CENTER);
        offDesc.setPadding(0, dp(8), 0, dp(18));
        offlinePanel.addView(offDesc);

        TextView retryBtn = makeBarButton("↻ Retry Connection", "#2F71E3", "#1D56B8", "#FFFFFF");
        retryBtn.setOnClickListener(v -> connectAndLoadStudio());
        offlinePanel.addView(retryBtn);

        TextView copyLogBtn = makeBarButton("Copy byom.log", "#1C1F26", "#2B303B", "#E5E7EB");
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        copyLp.topMargin = dp(10);
        copyLogBtn.setOnClickListener(v -> copyByomLogToClipboard());
        offlinePanel.addView(copyLogBtn, copyLp);

        modalContainer.addView(offlinePanel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Embedded Studio WebView (strictly scoped to 127.0.0.1:24181)
        studioWebView = new WebView(activity);
        studioWebView.setBackgroundColor(Color.parseColor("#070708"));
        WebSettings ws = studioWebView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        studioWebView.setWebChromeClient(new WebChromeClient());
        studioWebView.setWebViewClient(new StudioWebViewClient());
        studioWebView.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) ->
                FileDownloader.handleDownload(activity, studioWebView, url, userAgent, contentDisposition, mimetype, contentLength));

        modalContainer.addView(studioWebView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH) {
            modalContainer.setOnApplyWindowInsetsListener((v, insets) -> {
                int topInset = insets.getSystemWindowInsetTop();
                int bottomInset = insets.getSystemWindowInsetBottom();
                topBar.setPadding(basePadH, basePadV + topInset, basePadH, basePadV);
                modalContainer.setPadding(0, 0, 0, bottomInset);
                return insets;
            });
        }

        rootLayout.addView(modalContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH) {
            modalContainer.requestApplyInsets();
        }
    }

    private final class StudioWebViewClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            String url = request != null && request.getUrl() != null
                    ? request.getUrl().toString() : null;
            return handleStudioNavigation(url);
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return handleStudioNavigation(url);
        }

        @Override
        public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
            if (handler != null) {
                handler.cancel();
            }
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (request == null || !request.isForMainFrame()) {
                return;
            }
            String desc = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && error != null && error.getDescription() != null)
                    ? error.getDescription().toString() : "Connection error";
            showStudioOfflineError("Studio load error: " + desc);
        }

        @Override
        public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
            if (request == null || !request.isForMainFrame() || errorResponse == null) {
                return;
            }
            if (errorResponse.getStatusCode() >= 500) {
                showStudioOfflineError("Studio HTTP " + errorResponse.getStatusCode());
            }
        }
    }

    private void showStudioOfflineError(final String message) {
        runOnUiIfAlive(() -> {
            if (!open) {
                return;
            }
            if (statusLabel != null) {
                statusLabel.setText(message);
                statusLabel.setTextColor(Color.parseColor("#F59E0B"));
            }
            if (studioWebView != null) {
                studioWebView.setVisibility(View.GONE);
            }
            if (offlinePanel != null) {
                offlinePanel.setVisibility(View.VISIBLE);
            }
        });
    }

    private boolean handleStudioNavigation(String url) {
        if (url == null || url.isEmpty()) {
            return true;
        }
        try {
            Uri uri = Uri.parse(url);
            String scheme = uri.getScheme();
            if ("about".equalsIgnoreCase(scheme) || "data".equalsIgnoreCase(scheme)
                    || "blob".equalsIgnoreCase(scheme)) {
                return false;
            }
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                return true;
            }
            boolean isStudioOrigin = "http".equalsIgnoreCase(scheme)
                    && LoopbackHost.isLoopback(uri.getHost())
                    && uri.getPort() == ByomGatewaySupervisor.PORT;
            if (isStudioOrigin) {
                return false;
            }
            Intent external = new Intent(Intent.ACTION_VIEW, uri);
            external.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            appContext.startActivity(external);
            return true;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private void applyAndReload() {
        if (syncing || destroyed) {
            return;
        }
        syncing = true;
        if (applyBtn != null) {
            applyBtn.setEnabled(false);
            applyBtn.setAlpha(0.6f);
        }
        if (statusLabel != null) {
            statusLabel.setText("Syncing BYOK models…");
            statusLabel.setTextColor(Color.parseColor("#9CA3AF"));
        }
        Toast.makeText(appContext, "Syncing BYOK models…", Toast.LENGTH_SHORT).show();
        final RuntimeManager rm = runtimeManager;
        final Context ctx = appContext;
        new Thread(() -> {
            final String res = ByomGatewaySupervisor.syncSettings(rm, ctx.getFilesDir());
            final boolean ok = res != null && res.startsWith("OK");
            runOnUiIfAlive(() -> {
                syncing = false;
                if (applyBtn != null) {
                    applyBtn.setEnabled(true);
                    applyBtn.setAlpha(1f);
                }
                Toast.makeText(ctx, "BYOK Sync: " + res, ok ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                if (ok) {
                    close();
                    CoreServerService.requestRelaunch(ctx);
                } else if (statusLabel != null) {
                    statusLabel.setText("Sync failed: " + (res == null ? "unknown error" : res));
                    statusLabel.setTextColor(Color.parseColor("#F87171"));
                }
            });
            if (destroyed) {
                syncing = false;
            }
        }, "ByomSyncThread").start();
    }

    private TextView makeBarButton(String label, String bgHex, String pressedHex, String textHex) {
        TextView tv = new TextView(activity);
        tv.setText(label);
        tv.setTextColor(Color.parseColor(textHex));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(12), dp(8), dp(12), dp(8));
        tv.setMinHeight(dp(36));
        tv.setGravity(Gravity.CENTER);
        tv.setClickable(true);
        tv.setFocusable(true);
        GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.parseColor(bgHex));
        normal.setCornerRadius(dp(99));
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(Color.parseColor(pressedHex));
        pressed.setCornerRadius(dp(99));
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        states.addState(new int[]{}, normal);
        tv.setBackground(states);
        return tv;
    }

    private void copyByomLogToClipboard() {
        try {
            java.io.File logFile = new java.io.File(appContext.getFilesDir(), "logs/byom.log");
            String text;
            if (!logFile.isFile() || logFile.length() == 0) {
                text = "(logs/byom.log is empty or does not exist)";
            } else {
                long len = logFile.length();
                int maxBytes = 64 * 1024;
                long skip = Math.max(0L, len - maxBytes);
                StringBuilder sb = new StringBuilder();
                try (java.io.FileInputStream fis = new java.io.FileInputStream(logFile)) {
                    if (skip > 0L) {
                        fis.skip(skip);
                        sb.append("... [truncated]\n");
                    }
                    try (java.io.BufferedReader br = new java.io.BufferedReader(
                            new java.io.InputStreamReader(fis, java.nio.charset.StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            sb.append(com.agy.util.SecretRedactor.redact(line)).append('\n');
                        }
                    }
                }
                text = sb.toString();
            }
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) appContext.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText("BYOM Log", text));
                Toast.makeText(appContext, "BYOM log copied (redacted)", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable t) {
            Toast.makeText(appContext, "Failed to copy byom.log: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, activity.getResources().getDisplayMetrics()));
    }
}
