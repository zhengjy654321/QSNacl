package com.qsnacl.hq;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

/** QSNACL 总部：把社区网页套进一个全屏 WebView。 */
public class MainActivity extends Activity {

    static final String HOME = "https://4ksgnmykjwhx3.doubaoapps.com/app/app_17kemez3sz1";
    static final int REQ_FILE = 1001;

    WebView web;
    View progress;
    ValueCallback<Uri[]> fileCallback;
    boolean showingError = false;

    // 开屏
    View splash;
    int pageProgress = 0;
    long splashStart;
    static final long SPLASH_MIN = 2000, SPLASH_MAX = 5000;
    final Handler ui = new Handler(Looper.getMainLooper());

    // 隐藏妙搭/豆包平台自动插入的右下角「AI 生成」角标
    static final String HIDE_BADGE_JS =
        "(function(){try{if(document.getElementById('qs-hide-wm'))return;"
        + "var s=document.createElement('style');s.id='qs-hide-wm';"
        + "s.textContent='[data-custom-element$=\"-watermark\"],[data-custom-element$=\"-watermark-mobile\"]"
        + "{display:none!important;visibility:hidden!important;pointer-events:none!important}';"
        + "(document.head||document.documentElement).appendChild(s);}catch(e){}})();";

    void hideBadge() {
        if (web != null) web.evaluateJavascript(HIDE_BADGE_JS, null);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        FrameLayout root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(Color.WHITE);

        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        progress = new View(this);
        progress.setBackgroundColor(0xFFC9A46C);
        progress.setPivotX(0);
        progress.setScaleX(0);
        int h = Math.round(3 * getResources().getDisplayMetrics().density);
        root.addView(progress, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h, Gravity.TOP));

        setContentView(root);
        setupWebView();

        // 内容延伸到状态栏下（开屏图铺满顶部），WebView 自己按 fitsSystemWindows 留出状态栏
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);

        if (state != null) web.restoreState(state);
        if (web.getUrl() == null) web.loadUrl(HOME);

        if (state == null) showSplash();
        else getWindow().setStatusBarColor(Color.WHITE);
    }

    int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** 上 3/4 躬行楼背景 + 诗句，下 1/4 白底 logo 与名称。 */
    void showSplash() {
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        splashStart = SystemClock.uptimeMillis();

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Color.WHITE);
        box.setClickable(true);

        FrameLayout top = new FrameLayout(this);
        top.setClipChildren(true);
        ImageView bg = new ImageView(this);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bg.setImageResource(R.drawable.splash_bg);
        ImageView text = new ImageView(this);
        text.setScaleType(ImageView.ScaleType.CENTER_CROP);
        text.setImageResource(R.drawable.splash_text);
        top.addView(bg, new FrameLayout.LayoutParams(-1, -1));
        top.addView(text, new FrameLayout.LayoutParams(-1, -1));
        box.addView(top, new LinearLayout.LayoutParams(-1, 0, 3f));

        FrameLayout bottom = new FrameLayout(this);
        ImageView brand = new ImageView(this);
        brand.setAdjustViewBounds(true);
        brand.setImageResource(R.drawable.splash_brand);
        int bw = Math.min(dp(300), Math.round(getResources().getDisplayMetrics().widthPixels * 0.8f));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(bw, -2, Gravity.CENTER);
        blp.bottomMargin = dp(12);
        bottom.addView(brand, blp);
        box.addView(bottom, new LinearLayout.LayoutParams(-1, 0, 1f));

        addContentView(box, new ViewGroup.LayoutParams(-1, -1));
        splash = box;

        DecelerateInterpolator ease = new DecelerateInterpolator(2.2f);
        bg.setAlpha(0f); bg.setScaleX(1.1f); bg.setScaleY(1.1f);
        bg.animate().alpha(1f).setDuration(500).start();
        bg.animate().scaleX(1f).scaleY(1f).setDuration(2600).setInterpolator(ease).start();
        text.setAlpha(0f); text.setTranslationY(dp(28));
        text.animate().alpha(1f).translationY(0).setStartDelay(350).setDuration(1000).setInterpolator(ease).start();
        brand.setAlpha(0f); brand.setTranslationY(dp(18));
        brand.animate().alpha(1f).translationY(0).setStartDelay(650).setDuration(900).setInterpolator(ease).start();

        ui.postDelayed(this::maybeDismissSplash, SPLASH_MIN);
    }

    void maybeDismissSplash() {
        if (splash == null) return;
        long t = SystemClock.uptimeMillis() - splashStart;
        if (pageProgress < 70 && t < SPLASH_MAX) {
            ui.postDelayed(this::maybeDismissSplash, 100);
            return;
        }
        final View v = splash;
        splash = null;
        getWindow().setStatusBarColor(Color.WHITE);
        v.animate().alpha(0f).scaleX(1.04f).scaleY(1.04f).setDuration(420)
            .setInterpolator(new DecelerateInterpolator())
            .withEndAction(() -> ((ViewGroup) v.getParent()).removeView(v)).start();
    }

    void setupWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(true);
        s.setUserAgentString(s.getUserAgentString() + " QSNACLApp/1.1");

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.setOverScrollMode(View.OVER_SCROLL_NEVER);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                return handleUrl(req.getUrl().toString());
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(url);
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
                if (url != null && url.startsWith("http")) showingError = false;
                hideBadge();
            }

            @Override
            public void onPageCommitVisible(WebView view, String url) {
                hideBadge();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                hideBadge();
                CookieManager.getInstance().flush();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError err) {
                if (req.isForMainFrame()) showError();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int p) {
                pageProgress = Math.max(pageProgress, p);
                if (p > 10) hideBadge();
                progress.animate().cancel();
                if (p >= 100) {
                    progress.setScaleX(1f);
                    progress.animate().alpha(0f).setDuration(300).start();
                } else {
                    progress.setAlpha(1f);
                    progress.animate().scaleX(p / 100f).setDuration(200).start();
                }
            }

            // 网页里的 target=_blank / window.open：在当前页面里打开
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                WebView tmp = new WebView(MainActivity.this);
                tmp.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                        String u = req.getUrl().toString();
                        if (!handleUrl(u)) web.loadUrl(u);
                        v.destroy();
                        return true;
                    }
                });
                ((WebView.WebViewTransport) resultMsg.obj).setWebView(tmp);
                resultMsg.sendToTarget();
                return true;
            }

            // 发帖、聊天里选图片
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                String[] types = params.getAcceptTypes();
                String type = (types != null && types.length > 0 && types[0] != null && !types[0].isEmpty()) ? types[0] : "*/*";
                if (type.startsWith(".")) type = "*/*";
                pick.setType(type);
                if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(Intent.createChooser(pick, "选择文件"), REQ_FILE);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        web.setDownloadListener((url, ua, cd, mime, len) -> openExternal(Uri.parse(url)));
    }

    /** 返回 true 表示已由 App 处理（不在 WebView 里加载）。 */
    boolean handleUrl(String url) {
        if (url == null) return false;
        if (url.startsWith("http://") || url.startsWith("https://")) return false;
        // 飞书登录等：intent:// 或 lark:// feishu:// 之类，交给系统打开对应 App
        try {
            if (url.startsWith("intent:")) {
                Intent it = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                it.addCategory(Intent.CATEGORY_BROWSABLE);
                it.setComponent(null);
                it.setSelector(null);
                try {
                    startActivity(it);
                } catch (ActivityNotFoundException e) {
                    String fb = it.getStringExtra("browser_fallback_url");
                    if (fb != null) web.loadUrl(fb);
                }
                return true;
            }
            if (url.startsWith("javascript:") || url.startsWith("about:") || url.startsWith("data:") || url.startsWith("blob:")) return false;
            openExternal(Uri.parse(url));
        } catch (Exception ignored) {
        }
        return true;
    }

    void openExternal(Uri uri) {
        try {
            Intent it = new Intent(Intent.ACTION_VIEW, uri);
            it.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(it);
        } catch (ActivityNotFoundException ignored) {
        }
    }

    void showError() {
        showingError = true;
        String html = "<!DOCTYPE html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<style>body{margin:0;height:100vh;display:flex;flex-direction:column;align-items:center;justify-content:center;"
            + "font-family:serif;background:#F6EFE2;color:#2A1F14;text-align:center;padding:0 32px;box-sizing:border-box}"
            + "h1{font-size:22px;margin:24px 0 10px;letter-spacing:2px}p{font-size:14px;line-height:1.9;color:#5A4732;margin:0}"
            + "a{margin-top:28px;display:inline-block;padding:13px 38px;border-radius:999px;background:#C9A46C;color:#2A1F14;"
            + "font-weight:bold;text-decoration:none;letter-spacing:3px}"
            + ".l{width:72px;height:72px;border-radius:18px;background:#2A1F14;display:flex;align-items:center;justify-content:center;font-size:30px;color:#C9A46C}</style></head>"
            + "<body><div class='l'>Q</div><h1>暂时连不上社区</h1>"
            + "<p>可能是网络不稳定，或部署节点遭遇 DNS 污染；<br>也可能是服务器正在维护。稍后再试试。</p>"
            + "<a href='" + HOME + "'>重新加载</a></body></html>";
        web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_FILE) {
            if (fileCallback == null) return;
            Uri[] result = null;
            if (res == RESULT_OK && data != null) {
                ClipData clip = data.getClipData();
                if (clip != null) {
                    result = new Uri[clip.getItemCount()];
                    for (int i = 0; i < clip.getItemCount(); i++) result[i] = clip.getItemAt(i).getUri();
                } else if (data.getData() != null) {
                    result = new Uri[]{data.getData()};
                }
            }
            fileCallback.onReceiveValue(result);
            fileCallback = null;
            return;
        }
        super.onActivityResult(req, res, data);
    }

    @Override
    public void onBackPressed() {
        if (showingError) {
            showingError = false;
            web.loadUrl(HOME);
            return;
        }
        if (web.canGoBack()) web.goBack();
        else moveTaskToBack(true);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // 飞书登录完成后跳回来：若带的是 https 链接，就在 App 里打开
        Uri u = intent.getData();
        if (u != null && ("https".equals(u.getScheme()) || "http".equals(u.getScheme()))) web.loadUrl(u.toString());
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.stopLoading();
            web.destroy();
        }
        super.onDestroy();
    }
}
