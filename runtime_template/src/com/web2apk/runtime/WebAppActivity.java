package com.web2apk.runtime;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Standalone generated WebApp runtime Activity for Web2APK.
 * Supports:
 * - Chrome-less fullscreen WebView with DisplayCutout safe-area padding
 * - Grouped Multi-Site Bundle Hub (floating switcher pill + icon grid sheet + Android dynamic launcher shortcuts)
 * - Multi-domain smart routing (keeps all category/allowed domains in-app, opens out-of-scope URLs via smart popup or system browser)
 * - Runtime permissions (Camera, Mic, Location, File Uploads, Notifications) + window.Web2ApkPermissions bridge
 * - Persistent Background Web Messages + window.Web2ApkPush bridge + Web Notification polyfill
 * - Custom CSS/JS injection, Splash Screen, Bottom Navigation Bar
 */
public class WebAppActivity extends Activity {

    private static final int FILE_CHOOSER_REQ = 1001;
    private static final int PERM_REQ = 1002;

    private static final class SiteEntry {
        final String label;
        final String url;
        final String host;
        final String iconAsset;
        Bitmap iconBitmap;

        SiteEntry(String label, String url, String iconAsset) {
            this.label = label;
            this.url = url;
            this.host = extractNormalizedHost(url);
            this.iconAsset = iconAsset;
        }
    }

    private FrameLayout rootContainer;
    private WebView webView;
    private int currentTopBarColor = Color.BLACK;

    private FrameLayout popupOverlay;
    private WebView popupWebView;
    private TextView popupTitleView;
    private TextView popupHostView;
    private View popupBackBtn;
    private boolean popupVisitedExternal = false;

    // Multi-Site Hub UI
    private FrameLayout hubOverlay;
    private LinearLayout hubGridHost;
    private LinearLayout floatingHubPill;
    private ImageView floatingPillIcon;
    private TextView floatingPillText;

    private ValueCallback<Uri[]> filePathCallback;
    private PermissionRequest pendingWebPermission;
    private String pendingGeoOrigin;
    private GeolocationPermissions.Callback pendingGeoCallback;

    private String baseUrl = "https://example.com";
    private String appName = "Web App";
    private int primaryColor = Color.parseColor("#0266A8");
    private int splashColor = Color.parseColor("#013B74");
    private String externalLinkMode = "EXTERNAL_BROWSER";
    private String userAgentMode = "MOBILE_DEFAULT";
    private String customUserAgent = "";
    private boolean jsEnabled = true;
    private boolean domStorageEnabled = true;
    private boolean zoomControlsEnabled = false;
    private boolean fullscreenMode = false;
    private boolean splashEnabled = true;
    private long splashDurationMs = 1000L;
    private boolean showBottomNav = false;
    private boolean groupedSitesEnabled = false;
    private boolean permFileUpload = true;
    private boolean permCamera = false;
    private boolean permLocation = false;
    private boolean permMicrophone = false;
    private boolean bgPushEnabled = false;
    private String customCss = "";
    private String customJs = "";

    private final List<String[]> bottomNavTabs = new ArrayList<>();
    private final List<SiteEntry> groupedSites = new ArrayList<>();
    private final Set<String> allowedRootHosts = new LinkedHashSet<>();
    private int activeSiteIndex = 0;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            loadConfigFromAssets();

            int initialBg = splashEnabled
                    ? splashColor
                    : (isNightModeActive() ? Color.parseColor("#121212") : Color.WHITE);
            currentTopBarColor = initialBg;

            rootContainer = new FrameLayout(this);
            rootContainer.setBackgroundColor(initialBg);

            final LinearLayout mainColumn = new LinearLayout(this);
            mainColumn.setOrientation(LinearLayout.VERTICAL);
            mainColumn.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));

            if (Build.VERSION.SDK_INT >= 28) {
                rootContainer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                    @Override
                    public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                        if (insets == null) return null;
                        try {
                            DisplayCutout cutout = insets.getDisplayCutout();
                            int left = cutout != null ? cutout.getSafeInsetLeft() : 0;
                            int top = cutout != null ? cutout.getSafeInsetTop() : 0;
                            int right = cutout != null ? cutout.getSafeInsetRight() : 0;
                            int bottom = cutout != null ? cutout.getSafeInsetBottom() : 0;
                            mainColumn.setPadding(left, top, right, bottom);
                        } catch (Throwable ignored) {}
                        return insets;
                    }
                });
            }

            webView = createWebViewSafely();
            if (webView == null) {
                showStartupFallbackUi("Android System WebView is currently unavailable or updating.");
                return;
            }
            webView.setBackgroundColor(initialBg);
            configureWebViewSettings(webView, true);
            webView.addJavascriptInterface(new PermissionJsBridge(), "Web2ApkPermissions");
            webView.addJavascriptInterface(new PushJsBridge(), "Web2ApkPush");
            webView.addJavascriptInterface(new SitesJsBridge(), "Web2ApkSites");
            webView.addJavascriptInterface(new ThemeJsBridge(), "Web2ApkTheme");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request == null || request.getUrl() == null) return false;
                if (!request.isForMainFrame()) return false;
                Uri uri = request.getUrl();
                String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "";
                if (!"http".equals(scheme) && !"https".equals(scheme)) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                        return true;
                    } catch (Throwable ignored) {
                        return false;
                    }
                }
                if (isExternalHost(uri)) {
                    if ("IN_APP".equals(externalLinkMode)) {
                        return false;
                    } else if ("CUSTOM_TABS".equals(externalLinkMode)) {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, uri));
                        } catch (Throwable ignored) {}
                        return true;
                    } else {
                        openExternalPopup(uri.toString(), null);
                        return true;
                    }
                }
                return false;
            }

            @Override
            public void onPageCommitVisible(WebView view, String url) {
                super.onPageCommitVisible(view, url);
                injectTopColorSampler(view);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                syncActiveSiteFromUrl(url);
                injectNotificationPolyfill(view);
                injectCustomScripts(view);
                injectTopColorSampler(view);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                if (resultMsg == null) return false;
                openExternalPopup(null, resultMsg);
                return true;
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (!permFileUpload) return false;
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = cb;
                try {
                    Intent intent = params != null ? params.createIntent() : new Intent(Intent.ACTION_GET_CONTENT).setType("*/*");
                    startActivityForResult(intent, FILE_CHOOSER_REQ);
                    return true;
                } catch (Throwable e) {
                    filePathCallback = null;
                    return false;
                }
            }

            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                if (request == null) return;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        handleWebPermissionRequest(request);
                    }
                });
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(final String origin, final GeolocationPermissions.Callback callback) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        handleGeoPermission(origin, callback);
                    }
                });
            }
        });

        LinearLayout.LayoutParams wvParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        mainColumn.addView(webView, wvParams);

        if (showBottomNav && !bottomNavTabs.isEmpty()) {
            mainColumn.addView(buildBottomNavBar());
        }

        rootContainer.addView(mainColumn);

        if (groupedSitesEnabled && groupedSites.size() > 1) {
            buildFloatingHubPill();
            publishDynamicShortcuts();
        }

        if (splashEnabled) {
            showSplashOverlay();
        }

        setContentView(rootContainer);
        applySystemBars();

        String launchUrl = extractTargetUrlFromIntent(getIntent());
        if (TextUtils.isEmpty(launchUrl)) {
            if (groupedSitesEnabled && !groupedSites.isEmpty()) {
                launchUrl = groupedSites.get(0).url;
            } else {
                launchUrl = baseUrl;
            }
        }
        launchUrl = ensureHttpScheme(launchUrl);
        syncActiveSiteFromUrl(launchUrl);
        webView.loadUrl(launchUrl);

        rootContainer.post(new Runnable() {
            @Override
            public void run() {
                applySystemBars();
                requestStartupPermissions();
            }
        });
        try {
            WebPushEngine.ensureScheduled(this);
        } catch (Throwable ignored) {}
        } catch (Throwable t) {
            showStartupFallbackUi(t.getClass().getSimpleName() + ": " + (t.getMessage() != null ? t.getMessage() : "Startup error"));
        }
    }

    private WebView createWebViewSafely() {
        try {
            return new WebView(this);
        } catch (Throwable firstErr) {
            try {
                return new WebView(getApplicationContext());
            } catch (Throwable secondErr) {
                return null;
            }
        }
    }

    private String ensureHttpScheme(String raw) {
        if (TextUtils.isEmpty(raw)) return "https://example.com";
        String trimmed = raw.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        return "https://" + trimmed;
    }

    private void showStartupFallbackUi(final String reason) {
        try {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setBackgroundColor(Color.WHITE);
            box.setPadding(dp(28), dp(28), dp(28), dp(28));

            TextView title = new TextView(this);
            title.setText(appName);
            title.setTextColor(Color.parseColor("#141413"));
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setGravity(Gravity.CENTER);
            box.addView(title);

            TextView msg = new TextView(this);
            msg.setText(reason != null ? reason : "Unable to start WebView.");
            msg.setTextColor(Color.parseColor("#555555"));
            msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            msg.setGravity(Gravity.CENTER);
            msg.setPadding(0, dp(12), 0, dp(20));
            box.addView(msg);

            TextView openBtn = new TextView(this);
            openBtn.setText("Open in Browser");
            openBtn.setTextColor(Color.WHITE);
            openBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            openBtn.setTypeface(Typeface.DEFAULT_BOLD);
            openBtn.setGravity(Gravity.CENTER);
            openBtn.setPadding(dp(24), dp(14), dp(24), dp(14));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(primaryColor);
            bg.setCornerRadius(dp(14));
            openBtn.setBackground(bg);
            openBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(ensureHttpScheme(baseUrl))));
                    } catch (Throwable ignored) {}
                }
            });
            box.addView(openBtn);
            setContentView(box);
        } catch (Throwable ignored) {}
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applySystemBars();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String target = extractTargetUrlFromIntent(intent);
        if (!TextUtils.isEmpty(target) && webView != null) {
            closeHubOverlay();
            closeExternalPopup();
            String normalized = ensureHttpScheme(target);
            syncActiveSiteFromUrl(normalized);
            webView.loadUrl(normalized);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        try {
            CookieManager.getInstance().flush();
        } catch (Throwable ignored) {}
        try {
            WebPushEngine.ensureScheduled(this);
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onDestroy() {
        try {
            closeExternalPopup();
            if (webView != null) {
                webView.stopLoading();
                webView.destroy();
                webView = null;
            }
        } catch (Throwable ignored) {}
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (hubOverlay != null && hubOverlay.getVisibility() == View.VISIBLE) {
            closeHubOverlay();
            return;
        }
        if (popupOverlay != null && popupOverlay.getVisibility() == View.VISIBLE) {
            if (popupWebView != null && popupWebView.canGoBack()) {
                popupWebView.goBack();
            } else {
                closeExternalPopup();
            }
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQ && filePathCallback != null) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    result = new Uri[count];
                    for (int i = 0; i < count; i++) {
                        result[i] = data.getClipData().getItemAt(i).getUri();
                    }
                } else if (data.getData() != null) {
                    result = new Uri[]{data.getData()};
                }
            }
            filePathCallback.onReceiveValue(result);
            filePathCallback = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != PERM_REQ) return;
        boolean allGranted = grantResults != null && grantResults.length > 0;
        if (allGranted) {
            for (int r : grantResults) {
                if (r != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
        }
        if (pendingWebPermission != null) {
            if (allGranted) pendingWebPermission.grant(pendingWebPermission.getResources());
            else pendingWebPermission.deny();
            pendingWebPermission = null;
        }
        if (pendingGeoCallback != null) {
            pendingGeoCallback.invoke(pendingGeoOrigin, allGranted, false);
            pendingGeoCallback = null;
            pendingGeoOrigin = null;
        }
    }

    private void loadConfigFromAssets() {
        try (InputStream is = getAssets().open("webapp_config.json")) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) baos.write(buf, 0, n);
            JSONObject cfg = new JSONObject(new String(baos.toByteArray(), StandardCharsets.UTF_8));

            baseUrl = cfg.optString("url", baseUrl);
            appName = cfg.optString("appName", appName);
            primaryColor = parseColorSafe(cfg.optString("primaryColorHex", "#0266A8"), primaryColor);
            splashColor = parseColorSafe(cfg.optString("splashColorHex", "#013B74"), splashColor);
            externalLinkMode = cfg.optString("externalLinkMode", externalLinkMode);
            userAgentMode = cfg.optString("userAgentMode", userAgentMode);
            customUserAgent = cfg.optString("customUserAgent", "");
            splashDurationMs = cfg.optLong("splashDurationMs", 1000L);
            jsEnabled = cfg.optBoolean("javascriptEnabled", true);
            domStorageEnabled = cfg.optBoolean("domStorageEnabled", true);
            zoomControlsEnabled = cfg.optBoolean("zoomControlsEnabled", false);
            fullscreenMode = cfg.optBoolean("fullscreenMode", false);
            splashEnabled = cfg.optBoolean("splashScreenEnabled", true);
            showBottomNav = cfg.optBoolean("showBottomNav", false);
            groupedSitesEnabled = cfg.optBoolean("groupedSitesEnabled", false);
            permFileUpload = cfg.optBoolean("permFileUpload", true);
            permCamera = cfg.optBoolean("permCamera", false);
            permLocation = cfg.optBoolean("permLocation", false);
            permMicrophone = cfg.optBoolean("permMicrophone", false);
            bgPushEnabled = cfg.optBoolean("bgPushEnabled", false);
            customCss = cfg.optString("customCss", "");
            customJs = cfg.optString("customJs", "");

            addAllowedHost(baseUrl);

            JSONArray tabs = cfg.optJSONArray("bottomNavEntries");
            if (tabs != null) {
                for (int i = 0; i < tabs.length() && i < 4; i++) {
                    String raw = tabs.optString(i, "");
                    int sep = raw.indexOf('|');
                    String lbl = sep > 0 ? raw.substring(0, sep).trim() : "Tab";
                    String pth = sep > 0 ? raw.substring(sep + 1).trim() : "/";
                    bottomNavTabs.add(new String[]{lbl, pth});
                    if (pth.startsWith("http://") || pth.startsWith("https://")) {
                        addAllowedHost(pth);
                    }
                }
            }

            JSONArray sites = cfg.optJSONArray("groupedSites");
            if (sites != null) {
                for (int i = 0; i < sites.length() && i < 12; i++) {
                    JSONObject obj = sites.optJSONObject(i);
                    if (obj == null) continue;
                    String sUrl = obj.optString("url", "").trim();
                    if (sUrl.isEmpty()) continue;
                    String sLabel = obj.optString("label", "").trim();
                    if (sLabel.isEmpty()) sLabel = extractNormalizedHost(sUrl);
                    String iconAsset = obj.optString("iconAsset", "").trim();
                    SiteEntry entry = new SiteEntry(sLabel, sUrl, iconAsset);
                    entry.iconBitmap = loadSiteIconBitmap(entry, i);
                    groupedSites.add(entry);
                    addAllowedHost(sUrl);
                }
            }

            JSONArray allowed = cfg.optJSONArray("allowedDomains");
            if (allowed != null) {
                for (int i = 0; i < allowed.length(); i++) {
                    addAllowedHost(allowed.optString(i, ""));
                }
            }
        } catch (Throwable ignored) {
            addAllowedHost(baseUrl);
        }
    }

    private void addAllowedHost(String urlOrHost) {
        String h = extractNormalizedHost(urlOrHost);
        if (!TextUtils.isEmpty(h)) {
            allowedRootHosts.add(h);
        }
    }

    private static String extractNormalizedHost(String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        String s = raw.trim().toLowerCase();
        if (s.startsWith("*.")) s = s.substring(2);
        String host = "";
        if (s.startsWith("http://") || s.startsWith("https://")) {
            try {
                Uri u = Uri.parse(s);
                host = u.getHost() != null ? u.getHost().toLowerCase() : "";
            } catch (Throwable ignored) {}
        } else {
            int slash = s.indexOf('/');
            host = slash >= 0 ? s.substring(0, slash) : s;
            int colon = host.indexOf(':');
            if (colon >= 0) host = host.substring(0, colon);
        }
        if (host.startsWith("www.")) host = host.substring(4);
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        return host;
    }

    private boolean isAppHost(Uri uri) {
        if (uri == null || allowedRootHosts.isEmpty()) return false;
        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "";
        if (!"http".equals(scheme) && !"https".equals(scheme)) return false;
        String host = uri.getHost() != null ? uri.getHost().toLowerCase() : "";
        if (host.startsWith("www.")) host = host.substring(4);
        if (host.isEmpty()) return false;
        for (String root : allowedRootHosts) {
            if (host.equals(root) || host.endsWith("." + root)) {
                return true;
            }
        }
        return false;
    }

    private boolean isExternalHost(Uri uri) {
        if (uri == null || allowedRootHosts.isEmpty()) return false;
        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "";
        if (!"http".equals(scheme) && !"https".equals(scheme)) return false;
        return !isAppHost(uri);
    }

    private Bitmap loadSiteIconBitmap(SiteEntry entry, int index) {
        if (!TextUtils.isEmpty(entry.iconAsset)) {
            try (InputStream is = getAssets().open(entry.iconAsset)) {
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (bmp != null) {
                    if (bmp.getWidth() > 128 || bmp.getHeight() > 128) {
                        Bitmap scaled = Bitmap.createScaledBitmap(bmp, 128, 128, true);
                        if (scaled != bmp) bmp.recycle();
                        return scaled;
                    }
                    return bmp;
                }
            } catch (Throwable ignored) {}
        }
        return renderMonogramBitmap(entry.label, index);
    }

    private Bitmap renderMonogramBitmap(String label, int index) {
        int[] palette = new int[]{
                primaryColor,
                Color.parseColor("#0F766E"),
                Color.parseColor("#2563EB"),
                Color.parseColor("#4F46E5"),
                Color.parseColor("#EA580C"),
                Color.parseColor("#BE123C")
        };
        int bg = palette[Math.abs(index) % palette.length];
        int size = 128;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(bg);
        c.drawRoundRect(new RectF(0, 0, size, size), 28f, 28f, p);

        String initials = "W";
        if (!TextUtils.isEmpty(label)) {
            String trimmed = label.trim();
            String[] parts = trimmed.split("\\s+");
            if (parts.length >= 2 && !parts[0].isEmpty() && !parts[1].isEmpty()) {
                initials = ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase();
            } else {
                initials = trimmed.substring(0, Math.min(2, trimmed.length())).toUpperCase();
            }
        }
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(Color.WHITE);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(size * 0.42f);
        tp.setTypeface(Typeface.DEFAULT_BOLD);
        Paint.FontMetrics fm = tp.getFontMetrics();
        float baseline = (size / 2f) - ((fm.ascent + fm.descent) / 2f);
        c.drawText(initials, size / 2f, baseline, tp);
        return bmp;
    }

    private void publishDynamicShortcuts() {
        if (Build.VERSION.SDK_INT < 25 || groupedSites.isEmpty()) return;
        try {
            ShortcutManager sm = getSystemService(ShortcutManager.class);
            if (sm == null) return;
            int max = Math.min(groupedSites.size(), Math.min(4, sm.getMaxShortcutCountPerActivity()));
            List<ShortcutInfo> shortcuts = new ArrayList<>();
            for (int i = 0; i < max; i++) {
                SiteEntry site = groupedSites.get(i);
                String safeLabel = !TextUtils.isEmpty(site.label) ? site.label : ("Site " + (i + 1));
                Intent intent = new Intent(this, WebAppActivity.class);
                intent.setAction(Intent.ACTION_VIEW);
                intent.putExtra(WebPushEngine.EXTRA_TARGET_URL, ensureHttpScheme(site.url));

                ShortcutInfo.Builder sb = new ShortcutInfo.Builder(this, "web2apk_site_" + i)
                        .setShortLabel(safeLabel)
                        .setLongLabel(TextUtils.isEmpty(site.host) ? safeLabel : (safeLabel + " (" + site.host + ")"))
                        .setIntent(intent);
                if (site.iconBitmap != null) {
                    sb.setIcon(Icon.createWithBitmap(site.iconBitmap));
                }
                shortcuts.add(sb.build());
            }
            sm.setDynamicShortcuts(shortcuts);
        } catch (Throwable ignored) {}
    }

    private void buildFloatingHubPill() {
        floatingHubPill = new LinearLayout(this);
        floatingHubPill.setOrientation(LinearLayout.HORIZONTAL);
        floatingHubPill.setGravity(Gravity.CENTER_VERTICAL);
        floatingHubPill.setPadding(dp(10), dp(8), dp(14), dp(8));

        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(Color.parseColor("#E6141413"));
        pillBg.setCornerRadius(dp(26));
        pillBg.setStroke(dp(1), Color.parseColor("#33FFFFFF"));
        floatingHubPill.setBackground(pillBg);
        floatingHubPill.setElevation(dp(8));

        floatingPillIcon = new ImageView(this);
        floatingPillIcon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(24), dp(24));
        iconLp.setMarginEnd(dp(8));
        floatingHubPill.addView(floatingPillIcon, iconLp);

        floatingPillText = new TextView(this);
        floatingPillText.setTextColor(Color.WHITE);
        floatingPillText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        floatingPillText.setTypeface(Typeface.DEFAULT_BOLD);
        floatingPillText.setMaxLines(1);
        floatingPillText.setEllipsize(TextUtils.TruncateAt.END);
        floatingHubPill.addView(floatingPillText);

        FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END
        );
        int bottomMargin = showBottomNav ? dp(74) : dp(22);
        pillLp.setMargins(dp(16), dp(16), dp(16), bottomMargin);
        floatingHubPill.setMinimumHeight(dp(48));
        floatingHubPill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openHubOverlay();
            }
        });

        updateFloatingPillUi();
        rootContainer.addView(floatingHubPill, pillLp);
    }

    private void updateFloatingPillUi() {
        if (floatingHubPill == null || groupedSites.isEmpty()) return;
        SiteEntry active = groupedSites.get(Math.max(0, Math.min(activeSiteIndex, groupedSites.size() - 1)));
        if (floatingPillIcon != null && active.iconBitmap != null) {
            floatingPillIcon.setImageBitmap(active.iconBitmap);
        }
        if (floatingPillText != null) {
            floatingPillText.setText(active.label + "  •  " + groupedSites.size());
        }
    }

    private void syncActiveSiteFromUrl(String url) {
        if (TextUtils.isEmpty(url) || groupedSites.isEmpty()) return;
        String host = extractNormalizedHost(url);
        for (int i = 0; i < groupedSites.size(); i++) {
            SiteEntry s = groupedSites.get(i);
            if (!TextUtils.isEmpty(s.host) && (host.equals(s.host) || host.endsWith("." + s.host))) {
                activeSiteIndex = i;
                updateFloatingPillUi();
                return;
            }
        }
    }

    private void openHubOverlay() {
        if (groupedSites.isEmpty()) return;
        if (hubOverlay == null) {
            hubOverlay = new FrameLayout(this);
            hubOverlay.setBackgroundColor(Color.parseColor("#99000000"));
            hubOverlay.setClickable(true);
            hubOverlay.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    closeHubOverlay();
                }
            });

            LinearLayout sheet = new LinearLayout(this);
            sheet.setOrientation(LinearLayout.VERTICAL);
            sheet.setClickable(true);
            GradientDrawable sheetBg = new GradientDrawable();
            sheetBg.setColor(Color.WHITE);
            sheetBg.setCornerRadii(new float[]{dp(24), dp(24), dp(24), dp(24), 0, 0, 0, 0});
            sheet.setBackground(sheetBg);
            sheet.setPadding(dp(18), dp(16), dp(18), dp(24));

            // Sheet Header
            LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(0, 0, 0, dp(12));

            LinearLayout titleCol = new LinearLayout(this);
            titleCol.setOrientation(LinearLayout.VERTICAL);
            TextView titleTv = new TextView(this);
            titleTv.setText(appName);
            titleTv.setTextColor(Color.parseColor("#141413"));
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            titleTv.setTypeface(Typeface.DEFAULT_BOLD);
            titleCol.addView(titleTv);

            TextView subTv = new TextView(this);
            subTv.setText(groupedSites.size() + " sites in this bundle");
            subTv.setTextColor(Color.parseColor("#6B7280"));
            subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            titleCol.addView(subTv);

            header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView closeBtn = new TextView(this);
            closeBtn.setText("✕");
            closeBtn.setTextColor(Color.parseColor("#141413"));
            closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            closeBtn.setGravity(Gravity.CENTER);
            GradientDrawable closeBg = new GradientDrawable();
            closeBg.setShape(GradientDrawable.OVAL);
            closeBg.setColor(Color.parseColor("#F2F4F7"));
            closeBtn.setBackground(closeBg);
            closeBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    closeHubOverlay();
                }
            });
            header.addView(closeBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));
            sheet.addView(header);

            ScrollView scroll = new ScrollView(this);
            hubGridHost = new LinearLayout(this);
            hubGridHost.setOrientation(LinearLayout.VERTICAL);
            scroll.addView(hubGridHost);
            sheet.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));

            FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM
            );
            hubOverlay.addView(sheet, sheetLp);
            rootContainer.addView(hubOverlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
        }

        rebuildHubGridItems();
        hubOverlay.setVisibility(View.VISIBLE);
        hubOverlay.bringToFront();
    }

    private void rebuildHubGridItems() {
        if (hubGridHost == null) return;
        hubGridHost.removeAllViews();

        int i = 0;
        while (i < groupedSites.size()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(10);

            row.addView(buildSiteGridCard(i), createHalfRowParams(true));
            if (i + 1 < groupedSites.size()) {
                row.addView(buildSiteGridCard(i + 1), createHalfRowParams(false));
            } else {
                View spacer = new View(this);
                row.addView(spacer, createHalfRowParams(false));
            }
            hubGridHost.addView(row, rowLp);
            i += 2;
        }
    }

    private LinearLayout.LayoutParams createHalfRowParams(boolean isLeft) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (isLeft) lp.setMarginEnd(dp(6));
        else lp.setMarginStart(dp(6));
        return lp;
    }

    private View buildSiteGridCard(final int index) {
        final SiteEntry site = groupedSites.get(index);
        boolean isActive = index == activeSiteIndex;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setMinimumHeight(dp(64));

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(dp(16));
        cardBg.setColor(isActive ? Color.parseColor("#141413") : Color.parseColor("#F5F6F8"));
        cardBg.setStroke(dp(1), isActive ? primaryColor : Color.parseColor("#E5E7EB"));
        card.setBackground(cardBg);

        ImageView iconView = new ImageView(this);
        iconView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (site.iconBitmap != null) {
            iconView.setImageBitmap(site.iconBitmap);
        }
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(36), dp(36));
        iconLp.setMarginEnd(dp(10));
        card.addView(iconView, iconLp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView nameTv = new TextView(this);
        nameTv.setText(site.label);
        nameTv.setTextColor(isActive ? Color.WHITE : Color.parseColor("#141413"));
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        nameTv.setTypeface(Typeface.DEFAULT_BOLD);
        nameTv.setMaxLines(1);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(nameTv);

        TextView hostTv = new TextView(this);
        hostTv.setText(site.host);
        hostTv.setTextColor(isActive ? Color.parseColor("#B8FFFFFF") : Color.parseColor("#6B7280"));
        hostTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        hostTv.setMaxLines(1);
        hostTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(hostTv);

        card.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openGroupedSite(index);
            }
        });
        return card;
    }

    private void openGroupedSite(int index) {
        if (index < 0 || index >= groupedSites.size()) return;
        activeSiteIndex = index;
        updateFloatingPillUi();
        closeHubOverlay();
        if (webView != null) {
            webView.loadUrl(groupedSites.get(index).url);
        }
    }

    private void closeHubOverlay() {
        if (hubOverlay != null) {
            hubOverlay.setVisibility(View.GONE);
        }
    }

    private View buildBottomNavBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Color.WHITE);
        bar.setElevation(dp(8));
        bar.setPadding(dp(4), dp(6), dp(4), dp(6));

        for (final String[] tab : bottomNavTabs) {
            final String label = tab[0];
            final String path = tab[1];
            TextView btn = new TextView(this);
            btn.setText(label);
            btn.setGravity(Gravity.CENTER);
            btn.setTextColor(Color.parseColor("#141413"));
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            btn.setTypeface(Typeface.DEFAULT_BOLD);
            btn.setMinHeight(dp(48));
            btn.setMaxLines(1);
            btn.setEllipsize(TextUtils.TruncateAt.END);
            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    String dest;
                    if (path.startsWith("http://") || path.startsWith("https://")) {
                        dest = path;
                    } else {
                        String trimmedBase = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
                        String trimmedPath = path.startsWith("/") ? path.substring(1) : path;
                        dest = trimmedBase + "/" + trimmedPath;
                    }
                    if (webView != null) webView.loadUrl(dest);
                }
            });
            bar.addView(btn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return bar;
    }

    private void showSplashOverlay() {
        try {
            final FrameLayout splash = new FrameLayout(this);
            splash.setBackgroundColor(splashColor);
            splash.setClickable(true);
            splash.setFocusable(true);
            splash.setClipChildren(false);
            splash.setClipToPadding(false);

            LinearLayout center = new LinearLayout(this);
            center.setOrientation(LinearLayout.VERTICAL);
            center.setGravity(Gravity.CENTER_HORIZONTAL);
            center.setPadding(dp(28), dp(24), dp(28), dp(24));
            center.setClipChildren(false);
            center.setClipToPadding(false);

            ImageView iconIv = new ImageView(this);
            try {
                int iconRes = getApplicationInfo().icon;
                if (iconRes != 0) iconIv.setImageResource(iconRes);
            } catch (Throwable ignored) {}
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(84), dp(84));
            iconLp.gravity = Gravity.CENTER_HORIZONTAL;
            center.addView(iconIv, iconLp);

            String displayTitle = !TextUtils.isEmpty(appName) ? appName.trim() : "";
            if (TextUtils.isEmpty(displayTitle)) {
                try {
                    CharSequence lbl = getApplicationInfo().loadLabel(getPackageManager());
                    if (lbl != null) displayTitle = lbl.toString().trim();
                } catch (Throwable ignored) {}
            }

            TextView titleTv = new TextView(this);
            titleTv.setText(displayTitle);
            titleTv.setTextColor(isColorLight(splashColor) ? Color.parseColor("#141413") : Color.WHITE);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
            titleTv.setTypeface(Typeface.DEFAULT_BOLD);
            titleTv.setGravity(Gravity.CENTER_HORIZONTAL);
            titleTv.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            titleTv.setSingleLine(false);
            titleTv.setMaxLines(4);
            titleTv.setEllipsize(null);
            titleTv.setHorizontallyScrolling(false);
            titleTv.setIncludeFontPadding(true);
            titleTv.setPadding(dp(8), dp(16), dp(8), dp(4));
            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            titleLp.gravity = Gravity.CENTER_HORIZONTAL;
            center.addView(titleTv, titleLp);

            splash.addView(center, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
            ));
            rootContainer.addView(splash, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));

            long dur = Math.max(500L, Math.min(5000L, splashDurationMs));
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (isFinishing() || isDestroyed()) return;
                    try {
                        splash.animate().alpha(0f).setDuration(250L).withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    if (rootContainer != null) rootContainer.removeView(splash);
                                } catch (Throwable ignored) {}
                            }
                        }).start();
                    } catch (Throwable ignored) {
                        try {
                            if (rootContainer != null) rootContainer.removeView(splash);
                        } catch (Throwable ignored2) {}
                    }
                }
            }, dur);
        } catch (Throwable ignored) {}
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void openExternalPopup(String url, Message transportMsg) {
        closeExternalPopup();
        popupVisitedExternal = (url != null);

        popupOverlay = new FrameLayout(this);
        popupOverlay.setBackgroundColor(Color.parseColor("#8C000000"));
        popupOverlay.setPadding(0, dp(24), 0, 0);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadii(new float[]{dp(20), dp(20), dp(20), dp(20), 0, 0, 0, 0});
        sheet.setBackground(bg);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(8), dp(6), dp(8), dp(6));

        TextView backBtn = new TextView(this);
        backBtn.setText("←");
        backBtn.setTextColor(Color.parseColor("#141413"));
        backBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        backBtn.setGravity(Gravity.CENTER);
        backBtn.setVisibility(View.GONE);
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (popupWebView != null && popupWebView.canGoBack()) popupWebView.goBack();
            }
        });
        popupBackBtn = backBtn;
        topBar.addView(backBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setPadding(dp(8), 0, dp(8), 0);

        popupTitleView = new TextView(this);
        popupTitleView.setText(url != null ? extractNormalizedHost(url) : appName);
        popupTitleView.setTextColor(Color.parseColor("#141413"));
        popupTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        popupTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        popupTitleView.setMaxLines(1);
        popupTitleView.setEllipsize(TextUtils.TruncateAt.END);
        titleBox.addView(popupTitleView);

        popupHostView = new TextView(this);
        popupHostView.setText(url != null ? extractNormalizedHost(url) : "");
        popupHostView.setTextColor(Color.parseColor("#6B7280"));
        popupHostView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        popupHostView.setMaxLines(1);
        popupHostView.setEllipsize(TextUtils.TruncateAt.END);
        titleBox.addView(popupHostView);

        topBar.addView(titleBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = new TextView(this);
        closeBtn.setText("✕");
        closeBtn.setTextColor(Color.parseColor("#141413"));
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        closeBtn.setGravity(Gravity.CENTER);
        GradientDrawable closeBg = new GradientDrawable();
        closeBg.setShape(GradientDrawable.OVAL);
        closeBg.setColor(Color.parseColor("#F2F4F7"));
        closeBtn.setBackground(closeBg);
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeExternalPopup();
            }
        });
        topBar.addView(closeBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));
        sheet.addView(topBar);

        popupWebView = createWebViewSafely();
        if (popupWebView == null) {
            closeExternalPopup();
            if (!TextUtils.isEmpty(url)) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Throwable ignored) {}
            }
            return;
        }
        configureWebViewSettings(popupWebView, false);
        popupWebView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request == null || request.getUrl() == null || !request.isForMainFrame()) return false;
                Uri uri = request.getUrl();
                if (isExternalHost(uri)) {
                    popupVisitedExternal = true;
                    popupHostView.setText(extractNormalizedHost(uri.toString()));
                    return false;
                }
                if (isAppHost(uri) && popupVisitedExternal) {
                    returnFromPopupToMain(uri.toString());
                    return true;
                }
                return false;
            }

            @Override
            public void onPageStarted(WebView view, String startedUrl, Bitmap favicon) {
                if (!TextUtils.isEmpty(startedUrl)) {
                    Uri uri = Uri.parse(startedUrl);
                    if (isExternalHost(uri)) {
                        popupVisitedExternal = true;
                        popupHostView.setText(extractNormalizedHost(startedUrl));
                    } else if (isAppHost(uri) && popupVisitedExternal) {
                        view.stopLoading();
                        returnFromPopupToMain(startedUrl);
                        return;
                    }
                }
                popupBackBtn.setVisibility(view.canGoBack() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onPageFinished(WebView view, String finishedUrl) {
                if (!TextUtils.isEmpty(finishedUrl)) {
                    Uri uri = Uri.parse(finishedUrl);
                    if (isAppHost(uri) && popupVisitedExternal) {
                        returnFromPopupToMain(finishedUrl);
                        return;
                    }
                    popupHostView.setText(extractNormalizedHost(finishedUrl));
                }
                popupBackBtn.setVisibility(view.canGoBack() ? View.VISIBLE : View.GONE);
            }
        });

        popupWebView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onReceivedTitle(WebView view, String title) {
                if (!TextUtils.isEmpty(title)) popupTitleView.setText(title);
            }

            @Override
            public void onCloseWindow(WebView window) {
                closeExternalPopup();
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (!permFileUpload) return false;
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = cb;
                try {
                    Intent intent = params != null ? params.createIntent() : new Intent(Intent.ACTION_GET_CONTENT).setType("*/*");
                    startActivityForResult(intent, FILE_CHOOSER_REQ);
                    return true;
                } catch (Throwable e) {
                    filePathCallback = null;
                    return false;
                }
            }

            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                if (request == null) return;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        handleWebPermissionRequest(request);
                    }
                });
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(final String origin, final GeolocationPermissions.Callback callback) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        handleGeoPermission(origin, callback);
                    }
                });
            }
        });

        sheet.addView(popupWebView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        popupOverlay.addView(sheet, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        rootContainer.addView(popupOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        if (transportMsg != null && transportMsg.obj instanceof WebView.WebViewTransport) {
            ((WebView.WebViewTransport) transportMsg.obj).setWebView(popupWebView);
            transportMsg.sendToTarget();
        } else if (!TextUtils.isEmpty(url)) {
            popupWebView.loadUrl(url);
        }
    }

    private void returnFromPopupToMain(final String returnedUrl) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    CookieManager.getInstance().flush();
                } catch (Throwable ignored) {}
                closeExternalPopup();
                if (webView != null) {
                    webView.loadUrl(returnedUrl);
                }
            }
        });
    }

    private void closeExternalPopup() {
        if (popupWebView != null) {
            popupWebView.stopLoading();
            popupWebView.destroy();
            popupWebView = null;
        }
        if (popupOverlay != null) {
            rootContainer.removeView(popupOverlay);
            popupOverlay = null;
        }
        popupVisitedExternal = false;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWebViewSettings(WebView view, boolean supportMultiWindow) {
        WebSettings ws = view.getSettings();
        ws.setJavaScriptEnabled(jsEnabled);
        ws.setDomStorageEnabled(domStorageEnabled);
        ws.setBuiltInZoomControls(zoomControlsEnabled);
        ws.setDisplayZoomControls(false);
        ws.setSupportZoom(zoomControlsEnabled);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setGeolocationEnabled(permLocation);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        ws.setSupportMultipleWindows(supportMultiWindow);
        ws.setJavaScriptCanOpenWindowsAutomatically(supportMultiWindow);

        if ("DESKTOP".equals(userAgentMode)) {
            ws.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36");
        } else if ("CUSTOM".equals(userAgentMode) && !TextUtils.isEmpty(customUserAgent)) {
            ws.setUserAgentString(customUserAgent.trim());
        }

        try {
            CookieManager cm = CookieManager.getInstance();
            cm.setAcceptCookie(true);
            cm.setAcceptThirdPartyCookies(view, true);
        } catch (Throwable ignored) {}
    }

    private void applySystemBars() {
        try {
            Window window = getWindow();
            if (window == null) return;
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            if (Build.VERSION.SDK_INT >= 28) {
                WindowManager.LayoutParams lp = window.getAttributes();
                lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                        ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                window.setAttributes(lp);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false);
                WindowInsetsController ctrl = window.getInsetsController();
                if (ctrl != null) {
                    ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    if (fullscreenMode) {
                        ctrl.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    } else {
                        ctrl.hide(WindowInsets.Type.statusBars());
                    }
                }
            } else {
                int flags = View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
                if (fullscreenMode) {
                    flags |= View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
                }
                View decor = window.getDecorView();
                if (decor != null) {
                    decor.setSystemUiVisibility(flags);
                }
            }
            applyTopBarColor(currentTopBarColor);
        } catch (Throwable ignored) {}
    }

    private void applyTopBarColor(int color) {
        currentTopBarColor = color;
        try {
            if (rootContainer != null) {
                rootContainer.setBackgroundColor(color);
            }
            if (webView != null) {
                webView.setBackgroundColor(color);
            }
            Window window = getWindow();
            if (window != null) {
                window.setStatusBarColor(color);
                window.setNavigationBarColor(color);
                View decor = window.getDecorView();
                if (decor != null) {
                    decor.setBackgroundColor(color);
                }
                boolean lightBg = isColorLight(color);
                if (Build.VERSION.SDK_INT >= 30) {
                    WindowInsetsController ctrl = window.getInsetsController();
                    if (ctrl != null) {
                        int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                        ctrl.setSystemBarsAppearance(lightBg ? mask : 0, mask);
                    }
                } else if (decor != null) {
                    int flags = decor.getSystemUiVisibility();
                    if (lightBg) {
                        flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        if (Build.VERSION.SDK_INT >= 26) {
                            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                        }
                    } else {
                        flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        if (Build.VERSION.SDK_INT >= 26) {
                            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                        }
                    }
                    decor.setSystemUiVisibility(flags);
                }
            }
        } catch (Throwable ignored) {}
    }

    private boolean isNightModeActive() {
        try {
            int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return uiMode == Configuration.UI_MODE_NIGHT_YES;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isColorLight(int color) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        double luminance = 0.299 * r + 0.587 * g + 0.114 * b;
        return luminance > 160.0;
    }

    private void injectTopColorSampler(WebView view) {
        if (!jsEnabled || view == null) return;
        String js = "(function(){"
                + "if(!window.Web2ApkTheme)return;"
                + "function parseRgba(str){"
                + "if(!str||str==='transparent'||str==='none')return null;"
                + "var m=str.match(/rgba?\\(\\s*([\\d.]+)\\s*[,\\s]\\s*([\\d.]+)\\s*[,\\s]\\s*([\\d.]+)(?:\\s*[,\\/]\\s*([\\d.]+%?))?\\s*\\)/i);"
                + "if(!m)return null;"
                + "var r=Math.round(parseFloat(m[1])),g=Math.round(parseFloat(m[2])),b=Math.round(parseFloat(m[3])),a=1;"
                + "if(m[4]!==undefined){a=m[4].indexOf('%')>=0?parseFloat(m[4])/100:parseFloat(m[4]);}"
                + "if(isNaN(r)||isNaN(g)||isNaN(b)||isNaN(a)||a<0.08)return null;"
                + "return [r,g,b,a];}"
                + "function parseCss(raw){"
                + "if(!raw)return null;var s=String(raw).trim();if(!s)return null;"
                + "var c=parseRgba(s);if(c)return c;"
                + "try{var d=document.createElement('div');d.style.color=s;d.style.display='none';"
                + "(document.body||document.documentElement).appendChild(d);"
                + "var res=getComputedStyle(d).color;d.remove();return parseRgba(res);}catch(e){return null;}}"
                + "function sampleEl(el){"
                + "var cur=el,layers=[];"
                + "while(cur&&cur.nodeType===1){try{var bg=parseRgba(getComputedStyle(cur).backgroundColor);"
                + "if(bg){layers.push(bg);if(bg[3]>=0.98)break;}}catch(e){}cur=cur.parentElement;}"
                + "if(!layers.length)return null;"
                + "var r=255,g=255,b=255;"
                + "if(layers[layers.length-1][3]>=0.98){var base=layers.pop();r=base[0];g=base[1];b=base[2];}"
                + "else if(window.matchMedia&&window.matchMedia('(prefers-color-scheme: dark)').matches){r=18;g=18;b=18;}"
                + "for(var i=layers.length-1;i>=0;i--){var a=layers[i][3];"
                + "r=Math.round(layers[i][0]*a+r*(1-a));g=Math.round(layers[i][1]*a+g*(1-a));b=Math.round(layers[i][2]*a+b*(1-a));}"
                + "return [r,g,b];}"
                + "function detect(){try{"
                + "var w=window.innerWidth||360;var xs=[Math.floor(w*0.5),Math.floor(w*0.15),Math.floor(w*0.85)];var ys=[2,8];"
                + "for(var yi=0;yi<ys.length;yi++){for(var xi=0;xi<xs.length;xi++){"
                + "var el=document.elementFromPoint(xs[xi],ys[yi]);"
                + "if(el){var c=sampleEl(el);if(c){window.Web2ApkTheme.setTopColor(c[0],c[1],c[2]);return;}}}}"
                + "if(document.body){var bc=sampleEl(document.body);if(bc){window.Web2ApkTheme.setTopColor(bc[0],bc[1],bc[2]);return;}}"
                + "if(document.documentElement){var hc=sampleEl(document.documentElement);if(hc){window.Web2ApkTheme.setTopColor(hc[0],hc[1],hc[2]);return;}}"
                + "var metas=document.querySelectorAll('meta[name=\"theme-color\"]');"
                + "for(var mi=0;mi<metas.length;mi++){"
                + "var media=metas[mi].getAttribute('media');"
                + "if(media&&window.matchMedia&&!window.matchMedia(media).matches)continue;"
                + "var mc=parseCss(metas[mi].getAttribute('content'));"
                + "if(mc){window.Web2ApkTheme.setTopColor(mc[0],mc[1],mc[2]);return;}}"
                + "if(window.matchMedia&&window.matchMedia('(prefers-color-scheme: dark)').matches){window.Web2ApkTheme.setTopColor(18,18,18);}"
                + "else{window.Web2ApkTheme.setTopColor(255,255,255);}"
                + "}catch(e){}}"
                + "detect();"
                + "if(!window.__web2apkThemeHooked){window.__web2apkThemeHooked=true;"
                + "var t=null;var sched=function(){if(t)clearTimeout(t);t=setTimeout(detect,120);};"
                + "setTimeout(detect,250);setTimeout(detect,900);setTimeout(detect,2000);"
                + "try{var obs=new MutationObserver(sched);"
                + "obs.observe(document.documentElement,{attributes:true,attributeFilter:['class','style','data-theme']});"
                + "if(document.body)obs.observe(document.body,{attributes:true,attributeFilter:['class','style','data-theme']});}catch(e){}"
                + "try{if(window.matchMedia){var mq=window.matchMedia('(prefers-color-scheme: dark)');if(mq.addEventListener)mq.addEventListener('change',sched);}}catch(e){}"
                + "window.addEventListener('scroll',sched,{passive:true});"
                + "}})();";
        try {
            view.evaluateJavascript(js, null);
        } catch (Throwable ignored) {}
    }

    private void requestStartupPermissions() {
        try {
            List<String> missing = new ArrayList<>();
            if (permCamera && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                missing.add(Manifest.permission.CAMERA);
            }
            if (permMicrophone && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                missing.add(Manifest.permission.RECORD_AUDIO);
            }
            if (permLocation && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
                missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            }
            if (bgPushEnabled && Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                missing.add("android.permission.POST_NOTIFICATIONS");
            }
            if (!missing.isEmpty()) {
                requestPermissions(missing.toArray(new String[0]), PERM_REQ);
            }
        } catch (Throwable ignored) {}
    }

    private void handleWebPermissionRequest(PermissionRequest req) {
        List<String> needed = new ArrayList<>();
        for (String res : req.getResources()) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res) && permCamera) {
                needed.add(Manifest.permission.CAMERA);
            }
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res) && permMicrophone) {
                needed.add(Manifest.permission.RECORD_AUDIO);
            }
        }
        if (needed.isEmpty()) {
            req.deny();
            return;
        }
        List<String> missing = new ArrayList<>();
        for (String p : needed) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        }
        if (missing.isEmpty()) {
            req.grant(req.getResources());
        } else {
            if (pendingWebPermission != null) pendingWebPermission.deny();
            pendingWebPermission = req;
            requestPermissions(missing.toArray(new String[0]), PERM_REQ);
        }
    }

    private void handleGeoPermission(String origin, GeolocationPermissions.Callback cb) {
        if (!permLocation || cb == null) {
            if (cb != null) cb.invoke(origin, false, false);
            return;
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            cb.invoke(origin, true, false);
        } else {
            pendingGeoOrigin = origin;
            pendingGeoCallback = cb;
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, PERM_REQ);
        }
    }

    private void injectNotificationPolyfill(WebView view) {
        if (!jsEnabled || view == null) return;
        String js = "(function(){if(window.__web2apkNotifPatched)return;window.__web2apkNotifPatched=true;"
                + "if(window.Web2ApkPush){window.Notification=function(t,o){o=o||{};window.Web2ApkPush.notify(String(t||''),String(o.body||''),String(o.data&&o.data.url?o.data.url:location.href));};"
                + "window.Notification.permission='granted';"
                + "window.Notification.requestPermission=function(cb){if(cb)cb('granted');return Promise.resolve('granted');};}})();";
        view.evaluateJavascript(js, null);
    }

    private void injectCustomScripts(WebView view) {
        if (!jsEnabled || view == null) return;
        if (!TextUtils.isEmpty(customCss)) {
            String escaped = customCss.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ");
            view.evaluateJavascript(
                    "(function(){var s=document.createElement('style');s.innerHTML='" + escaped + "';document.head.appendChild(s);})();",
                    null
            );
        }
        if (!TextUtils.isEmpty(customJs)) {
            view.evaluateJavascript(customJs, null);
        }
    }

    private String extractTargetUrlFromIntent(Intent intent) {
        if (intent == null) return null;
        String extra = intent.getStringExtra(WebPushEngine.EXTRA_TARGET_URL);
        if (!TextUtils.isEmpty(extra)) return extra;
        Uri data = intent.getData();
        if (data != null) {
            String scheme = data.getScheme();
            if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
                return data.toString();
            }
        }
        return null;
    }

    private int parseColorSafe(String hex, int fallback) {
        try {
            return Color.parseColor(hex.trim());
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    private final class PermissionJsBridge {
        @JavascriptInterface
        public void requestAllPermissions() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    requestStartupPermissions();
                }
            });
        }

        @JavascriptInterface
        public void requestCamera() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    requestPermissions(new String[]{Manifest.permission.CAMERA}, PERM_REQ);
                }
            });
        }

        @JavascriptInterface
        public void requestMicrophone() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, PERM_REQ);
                }
            });
        }

        @JavascriptInterface
        public void requestLocation() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    requestPermissions(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    }, PERM_REQ);
                }
            });
        }

        @JavascriptInterface
        public void requestNotifications() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, PERM_REQ);
                    }
                }
            });
        }

        @JavascriptInterface
        public boolean hasPermission(String permission) {
            return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
        }
    }

    private final class PushJsBridge {
        @JavascriptInterface
        public void notify(String title, String body, String targetUrl) {
            WebPushEngine.showNotification(
                    getApplicationContext(),
                    "js_" + System.currentTimeMillis(),
                    title,
                    body,
                    TextUtils.isEmpty(targetUrl) ? baseUrl : targetUrl,
                    appName
            );
        }

        @JavascriptInterface
        public void configure(String endpointUrl, String authHeader, int intervalMinutes) {
            WebPushEngine.saveConfig(
                    getApplicationContext(),
                    true,
                    endpointUrl,
                    authHeader,
                    intervalMinutes,
                    appName,
                    baseUrl
            );
            WebPushEngine.ensureScheduled(getApplicationContext());
        }

        @JavascriptInterface
        public void checkNow() {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    WebPushEngine.pollNowBlocking(getApplicationContext());
                }
            }).start();
        }

        @JavascriptInterface
        public boolean isEnabled() {
            return WebPushEngine.loadConfig(getApplicationContext()).enabled;
        }

        @JavascriptInterface
        public void setEnabled(boolean enabled) {
            WebPushEngine.setEnabled(getApplicationContext(), enabled);
        }
    }

    private final class SitesJsBridge {
        @JavascriptInterface
        public void openHub() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    openHubOverlay();
                }
            });
        }

        @JavascriptInterface
        public void openSite(final int index) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    openGroupedSite(index);
                }
            });
        }

        @JavascriptInterface
        public String getSitesJson() {
            JSONArray arr = new JSONArray();
            for (SiteEntry s : groupedSites) {
                try {
                    JSONObject obj = new JSONObject();
                    obj.put("label", s.label);
                    obj.put("url", s.url);
                    obj.put("host", s.host);
                    arr.put(obj);
                } catch (Throwable ignored) {}
            }
            return arr.toString();
        }
    }

    private final class ThemeJsBridge {
        @JavascriptInterface
        public void setTopColor(final int r, final int g, final int b) {
            final int cr = Math.max(0, Math.min(255, r));
            final int cg = Math.max(0, Math.min(255, g));
            final int cb = Math.max(0, Math.min(255, b));
            final int color = Color.rgb(cr, cg, cb);
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing() && !isDestroyed()) {
                        applyTopBarColor(color);
                    }
                }
            });
        }
    }
}
