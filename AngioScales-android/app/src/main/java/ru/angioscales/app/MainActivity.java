package ru.angioscales.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

/**
 * АнгиоШкалы для Android: страница приложения из assets/index.html в WebView.
 * Всё работает без сети; внешние ссылки (первоисточники) открываются в браузере.
 */
public class MainActivity extends Activity {

    private static final String START_URL = "file:///android_asset/index.html";
    private static final int BRAND = Color.rgb(0x0B, 0x1F, 0x4F);

    private WebView web;
    private int safeBottomPx = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BRAND);
        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        root.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);      // избранное и выбранная тема
        settings.setAllowFileAccess(false);       // файлы assets доступны и без этого
        settings.setAllowContentAccess(false);
        settings.setSupportMultipleWindows(false);
        settings.setTextZoom(100);

        web.addJavascriptInterface(new Bridge(), "AngioAndroid");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return openExternally(request.getUrl());
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pushSafeArea();
            }
        });

        // Android 15+: окно рисуется под системными панелями. Сверху отступ даёт синяя подложка,
        // снизу высота панели навигации передаётся странице, а при открытой клавиатуре — сжимаем окно.
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                boolean keyboard = insets.isVisible(WindowInsets.Type.ime());
                int imeBottom = insets.getInsets(WindowInsets.Type.ime()).bottom;
                view.setPadding(bars.left, bars.top, bars.right, keyboard ? imeBottom : 0);
                safeBottomPx = keyboard ? 0 : bars.bottom;
                pushSafeArea();
                return WindowInsets.CONSUMED;
            });
        }

        if (savedInstanceState == null || web.restoreState(savedInstanceState) == null) {
            web.loadUrl(START_URL);
        }
    }

    /** Ссылки http(s) и mailto уходят во внешнее приложение; страница приложения остаётся в WebView. */
    private boolean openExternally(Uri uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if (scheme.equals("file")) {
            return false;
        }
        if (scheme.equals("http") || scheme.equals("https") || scheme.equals("mailto")) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, "Нет приложения для открытия ссылки", Toast.LENGTH_SHORT).show();
            }
        }
        return true;
    }

    private void pushSafeArea() {
        if (web == null) {
            return;
        }
        float cssPx = safeBottomPx / getResources().getDisplayMetrics().density;
        web.evaluateJavascript(
                "document.documentElement.style.setProperty('--safe-b','" + cssPx + "px')", null);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (web != null) {
            web.saveState(outState);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();          // шаг назад внутри приложения: шкала → каталог
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.removeJavascriptInterface("AngioAndroid");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /** Методы, доступные странице как window.AngioAndroid. */
    public final class Bridge {
        @JavascriptInterface
        public boolean isNight() {
            int mode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return mode == Configuration.UI_MODE_NIGHT_YES;
        }

        @JavascriptInterface
        public void copy(final String text) {
            runOnUiThread(() -> {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("АнгиоШкалы", text));
                }
            });
        }
    }
}
