package com.agy.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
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

/**
 * Adds a sleek draggable "BYOK" pill on top of the exact Antigravity Workbench
 * UI. Tapping it opens the embedded agy-byom Studio dashboard
 * (http://127.0.0.1:24181/studio) inside a full-screen overlay WebView with
 * one-tap "Apply & Reload" to inject newly added providers into the native
 * Antigravity model picker.
 */
public final class ByomStudioOverlay {

    private final Activity activity;
    private final RuntimeManager runtimeManager;
    private final FrameLayout rootLayout;

    private TextView fabPill;
    private LinearLayout modalContainer;
    private WebView studioWebView;
    private TextView statusLabel;
    private boolean open = false;

    private float dragStartY = 0f;
    private float dragStartTopMargin = 0f;
    private boolean moved = false;

    public ByomStudioOverlay(Activity activity, RuntimeManager runtimeManager, FrameLayout rootLayout) {
        this.activity = activity;
        this.runtimeManager = runtimeManager;
        this.rootLayout = rootLayout;
    }

    public void attach() {
        if (fabPill != null) {
            return;
        }
        fabPill = buildPill();
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.TOP
        );
        lp.topMargin = dp(112);
        lp.rightMargin = dp(10);
        rootLayout.addView(fabPill, lp);
    }

    public boolean isOpen() {
        return open;
    }

    public boolean handleBack() {
        if (!open) {
            return false;
        }
        if (studioWebView != null && studioWebView.canGoBack()) {
            studioWebView.goBack();
            return true;
        }
        close();
        return true;
    }

    public void open() {
        if (open) {
            return;
        }
        ensureModalCreated();
        if (fabPill != null) {
            fabPill.setVisibility(View.GONE);
        }
        modalContainer.setVisibility(View.VISIBLE);
        modalContainer.bringToFront();
        open = true;
        statusLabel.setText("Connecting :24181…");
        new Thread(() -> {
            final boolean ready = ByomGatewaySupervisor.ensureStarted(runtimeManager, activity.getFilesDir());
            activity.runOnUiThread(() -> {
                if (!open || studioWebView == null) {
                    return;
                }
                if (ready) {
                    statusLabel.setText("BYOK Live · 127.0.0.1:" + ByomGatewaySupervisor.PORT);
                    statusLabel.setTextColor(Color.parseColor("#34D399"));
                    studioWebView.loadUrl(ByomGatewaySupervisor.STUDIO_URL);
                } else {
                    statusLabel.setText("Gateway offline (check logs/byom.log)");
                    statusLabel.setTextColor(Color.parseColor("#F59E0B"));
                    studioWebView.loadDataWithBaseURL(
                            null,
                            "<html><body style='background:#070708;color:#fff;font-family:sans-serif;padding:24px'>"
                                    + "<h3>BYOM Gateway could not start</h3>"
                                    + "<p style='color:#9CA3AF'>Verify agy-byom binary exists in runtime/bin and check logs/byom.log.</p>"
                                    + "</body></html>",
                            "text/html",
                            "UTF-8",
                            null
                    );
                }
            });
        }, "ByomOpenThread").start();
    }

    public void close() {
        open = false;
        if (modalContainer != null) {
            modalContainer.setVisibility(View.GONE);
        }
        if (fabPill != null) {
            fabPill.setVisibility(View.VISIBLE);
            fabPill.bringToFront();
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
        open = false;
        if (studioWebView != null) {
            try {
                studioWebView.stopLoading();
                studioWebView.loadUrl("about:blank");
                studioWebView.destroy();
            } catch (Throwable ignored) {
            }
            studioWebView = null;
        }
        if (modalContainer != null) {
            rootLayout.removeView(modalContainer);
            modalContainer = null;
        }
        if (fabPill != null) {
            rootLayout.removeView(fabPill);
            fabPill = null;
        }
    }

    private TextView buildPill() {
        TextView pill = new TextView(activity);
        pill.setText("BYOK");
        pill.setTextColor(Color.WHITE);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setPadding(dp(12), dp(7), dp(12), dp(7));
        pill.setElevation(dp(8));

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#E60F1013"));
        bg.setCornerRadius(dp(99));
        bg.setStroke(dp(1), Color.parseColor("#FF2F71E3"));
        pill.setBackground(bg);

        pill.setOnTouchListener((v, ev) -> {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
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
                    if (!moved) {
                        open();
                    }
                    return true;
                default:
                    return false;
            }
        });
        return pill;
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
        LinearLayout topBar = new LinearLayout(activity);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Color.parseColor("#0F1013"));
        topBar.setPadding(dp(10), dp(10), dp(10), dp(10));

        TextView backBtn = makeBarButton("← Back", "#1C1F26", "#FFFFFF");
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

        TextView applyBtn = makeBarButton("↻ Sync & Reload", "#2F71E3", "#FFFFFF");
        applyBtn.setOnClickListener(v -> applyAndReload());
        topBar.addView(applyBtn);

        modalContainer.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Embedded Studio WebView
        studioWebView = new WebView(activity);
        studioWebView.setBackgroundColor(Color.parseColor("#070708"));
        WebSettings ws = studioWebView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        studioWebView.setWebChromeClient(new WebChromeClient());
        studioWebView.setWebViewClient(new WebViewClient());

        modalContainer.addView(studioWebView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        rootLayout.addView(modalContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
    }

    private void applyAndReload() {
        Toast.makeText(activity, "Syncing BYOK models & reloading Antigravity…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            final String res = ByomGatewaySupervisor.syncSettings(runtimeManager, activity.getFilesDir());
            activity.runOnUiThread(() -> {
                Toast.makeText(activity, "BYOK Sync: " + res, Toast.LENGTH_SHORT).show();
                close();
                CoreServerService.requestRelaunch(activity);
            });
        }, "ByomSyncThread").start();
    }

    private TextView makeBarButton(String label, String bgHex, String textHex) {
        TextView tv = new TextView(activity);
        tv.setText(label);
        tv.setTextColor(Color.parseColor(textHex));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(bgHex));
        gd.setCornerRadius(dp(99));
        tv.setBackground(gd);
        return tv;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, activity.getResources().getDisplayMetrics()));
    }
}
