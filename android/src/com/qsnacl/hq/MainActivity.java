package com.qsnacl.hq;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.media.MediaScannerConnection;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.widget.Toast;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** QSNACL 总部：把社区网页套进一个全屏 WebView。 */
public class MainActivity extends Activity {

    static final String HOME = "https://4ksgnmykjwhx3.doubaoapps.com/app/app_17kemez3sz1";
    static final int REQ_FILE = 1001;
    static final int REQ_STORAGE = 1002;

    WebView web;
    FrameLayout root;
    WebView errorView;               // 错误页：盖在社区上面，社区在下面悄悄重试
    View progress;
    ValueCallback<Uri[]> fileCallback;
    final Handler ui = new Handler(Looper.getMainLooper());

    // ---- 加载状态与自动重试 ----
    boolean showingError = false;   // 正在显示「暂时连不上社区」页
    boolean loadFailed = false;     // 本次主页面加载是否失败
    boolean pageReady = false;      // 社区页面是否真正加载成功过
    int retries = 0;
    static final long[] RETRY_DELAYS = {1000, 2000, 3000, 5000};   // 静默重试间隔
    static final long ERROR_RETRY_EVERY = 6000;                      // 错误页上的自动重试间隔
    final Runnable reloadHome = () -> { if (web != null) web.loadUrl(HOME); };

    // ---- 开屏 ----
    FrameLayout splash;
    long splashStart;
    static final long SPLASH_MIN = 2600, SPLASH_MAX = 16000, SPLASH_AFTER_READY = 500;
    long readyAt = 0;

    // 注入社区网页的样式脚本（res/raw/qs_inject.js）
    String injectJs = "";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        injectJs = readRaw(R.raw.qs_inject);

        root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(Color.WHITE);

        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        progress = new View(this);
        progress.setBackgroundColor(0xFFC9A46C);
        progress.setPivotX(0);
        progress.setScaleX(0);
        root.addView(progress, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3), Gravity.TOP));

        setContentView(root);
        setupWebView();

        // 内容延伸到状态栏下（开屏图铺满顶部），WebView 按 fitsSystemWindows 留出状态栏
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);

        if (state != null) web.restoreState(state);
        if (web.getUrl() == null) web.loadUrl(HOME);

        if (state == null) showSplash();
        else getWindow().setStatusBarColor(Color.WHITE);
    }

    String readRaw(int id) {
        try (InputStream in = getResources().openRawResource(id)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    void inject() {
        if (web != null && !injectJs.isEmpty()) web.evaluateJavascript(injectJs, null);
    }

    int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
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
        s.setUserAgentString(s.getUserAgentString() + " QSNACLApp/1.4");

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
            public void onPageStarted(WebView view, String url, Bitmap icon) {
                if (url != null && url.startsWith("http")) loadFailed = false;
                inject();
            }

            @Override
            public void onPageCommitVisible(WebView view, String url) {
                inject();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                CookieManager.getInstance().flush();
                if (url == null || !url.startsWith("http")) return;
                if (loadFailed) return;
                inject();
                retries = 0;
                ui.removeCallbacks(reloadHome);
                hideError();
                if (!pageReady) {
                    pageReady = true;
                    readyAt = SystemClock.uptimeMillis();
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError err) {
                if (req.isForMainFrame()) onMainFrameFailed();
            }

            // 妙搭容器回收、网关错误时，主页面会返回 5xx：同样按失败处理并重试
            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest req, WebResourceResponse res) {
                if (req.isForMainFrame() && res != null && res.getStatusCode() >= 500) onMainFrameFailed();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int p) {
                if (p > 10) inject();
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
        web.addJavascriptInterface(new Bridge(), "QSNative");
    }

    // =================== 保存图片 ===================

    /**
     * 网页里调用的原生接口：只在社区自己的页面上生效。
     * 注意：这些方法在 JS 桥线程上被调用；凡是碰 WebView / 界面的操作一律 ui.post 回主线程。
     * 后台线程里只做：网络下载、解码、写相册（都不碰 WebView）。
     */
    class Bridge {
        /** 网页已经取到图片（data:image/...;base64,...）：直接写入相册 */
        @JavascriptInterface
        public void saveImageData(String dataUrl, String how, String pageErrors) {
            ui.post(() -> { if (onCommunityPage()) withStorage(() -> saveDataAsync(dataUrl, how)); });
        }

        /** 网页里取不到：App 自己下载；再不行就截取屏幕上显示的图片 */
        @JavascriptInterface
        public void saveImageNative(String stored, String shown, String pageErrors, String rect, String dpr) {
            ui.post(() -> { if (onCommunityPage()) withStorage(() -> saveNativeThenCapture(stored, shown, pageErrors, rect, dpr)); });
        }
    }

    boolean onCommunityPage() {
        String u = web == null ? null : web.getUrl();
        if (u == null) return false;
        Uri p = Uri.parse(u);
        return "https".equals(p.getScheme()) && p.getHost() != null && p.getHost().endsWith(Uri.parse(HOME).getHost());
    }

    Runnable pendingSave;   // 等待存储权限时暂存（安卓 9 及以下）

    void withStorage(Runnable r) {
        if (Build.VERSION.SDK_INT < 29
            && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingSave = r;
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
            return;
        }
        r.run();
    }

    /** 第 1 步成功：网页给的图片数据 */
    void saveDataAsync(String dataUrl, String how) {
        new Thread(() -> {
            String err;
            try {
                int comma = dataUrl == null ? -1 : dataUrl.indexOf(',');
                if (comma < 0) err = "图片数据为空";
                else err = writeToGallery(Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT));
            } catch (Throwable e) {
                err = "写入相册出错：" + e;
            }
            final String fe = err;
            ui.post(() -> {
                if (fe == null) toast("已保存到相册（" + how + "）");
                else showSaveError("网页已取到图片，但写入相册失败：\n" + fe);
            });
        }).start();
    }

    /** 第 2 步：App 自己下载（带登录 Cookie）；失败则第 3 步：截取屏幕上的图片。 */
    void saveNativeThenCapture(String stored, String shown, String pageErrors, String rect, String dpr) {
        // 以下几样必须在主线程读取，再交给后台线程使用
        final String ua = web.getSettings().getUserAgentString();
        final String referer = web.getUrl() != null ? web.getUrl() : HOME;
        final String cookieStored = stored == null ? null : CookieManager.getInstance().getCookie(stored);
        final String cookieShown = shown == null ? null : CookieManager.getInstance().getCookie(shown);
        new Thread(() -> {
            StringBuilder log = new StringBuilder();
            if (pageErrors != null && !pageErrors.isEmpty()) log.append(pageErrors).append('\n');
            byte[] d = null;
            String how = null;
            String[][] tries = {{stored, cookieStored, "App下载服务器版"}, {shown, cookieShown, "App下载预览版"}};
            for (String[] t : tries) {
                if (t[0] == null || t[0].isEmpty() || (t == tries[1] && t[0].equals(stored))) continue;
                try {
                    d = download(t[0], t[1], ua, referer);
                    how = t[2];
                    break;
                } catch (Throwable e) {
                    log.append(t[2]).append("：").append(e.getMessage()).append('\n');
                }
            }
            String err = null;
            if (d != null) {
                try {
                    err = writeToGallery(d);
                } catch (Throwable e) {
                    err = "写入相册出错：" + e;
                }
                if (err == null) {
                    final String fh = how;
                    ui.post(() -> toast("已保存到相册（" + fh + "）"));
                    return;
                }
                log.append("写入相册：").append(err).append('\n');
            }
            final String flog = log.toString();
            ui.post(() -> captureShown(rect, dpr, flog));
        }).start();
    }

    /** 第 3 步：把屏幕上正在显示的那张图截下来（不经过任何服务器）。 */
    void captureShown(String rect, String dprStr, String log) {
        float[] r;
        float dpr;
        try {
            String[] p = rect.split(",");
            r = new float[]{Float.parseFloat(p[0]), Float.parseFloat(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3])};
            dpr = Float.parseFloat(dprStr);
        } catch (Throwable e) {
            showSaveError(log + "屏幕截取：图片位置无效（" + rect + "）");
            return;
        }
        // 先隐藏预览上的按钮和页码，等页面重绘后再截
        web.evaluateJavascript("document.documentElement.classList.add('qs-capturing')", null);
        ui.postDelayed(() -> {
            int[] loc = new int[2];
            web.getLocationInWindow(loc);
            int left = Math.max(0, Math.round(r[0] * dpr));
            int top = Math.max(0, Math.round(r[1] * dpr));
            int right = Math.min(web.getWidth(), Math.round((r[0] + r[2]) * dpr));
            int bottom = Math.min(web.getHeight(), Math.round((r[1] + r[3]) * dpr));
            if (right - left < 8 || bottom - top < 8) {
                endCapture();
                showSaveError(log + "屏幕截取：图片不在屏幕上");
                return;
            }
            final android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(right - left, bottom - top, android.graphics.Bitmap.Config.ARGB_8888);
            if (Build.VERSION.SDK_INT >= 26) {
                android.graphics.Rect src = new android.graphics.Rect(loc[0] + left, loc[1] + top, loc[0] + right, loc[1] + bottom);
                try {
                    android.view.PixelCopy.request(getWindow(), src, bmp, result -> {
                        endCapture();
                        if (result == android.view.PixelCopy.SUCCESS) saveBitmapAsync(bmp, log);
                        else showSaveError(log + "屏幕截取：失败（代码 " + result + "）");
                    }, ui);
                } catch (Throwable e) {
                    endCapture();
                    showSaveError(log + "屏幕截取：" + e);
                }
            } else {
                try {
                    android.graphics.Canvas c = new android.graphics.Canvas(bmp);
                    c.translate(-left, -top);
                    web.draw(c);
                    endCapture();
                    saveBitmapAsync(bmp, log);
                } catch (Throwable e) {
                    endCapture();
                    showSaveError(log + "屏幕截取：" + e);
                }
            }
        }, 180);
    }

    void endCapture() {
        web.evaluateJavascript("document.documentElement.classList.remove('qs-capturing')", null);
    }

    void saveBitmapAsync(android.graphics.Bitmap bmp, String log) {
        new Thread(() -> {
            String err;
            try {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, o);
                bmp.recycle();
                err = writeToGallery(o.toByteArray());
            } catch (Throwable e) {
                err = e.toString();
            }
            final String fe = err;
            ui.post(() -> {
                if (fe == null) toast("已保存到相册（屏幕截取，清晰度同屏幕显示）");
                else showSaveError(log + "屏幕截取后写入相册：" + fe);
            });
        }).start();
    }

    /** 全部失败：弹出完整的失败原因（可选中复制），不再用会被截断的小提示。 */
    void showSaveError(String detail) {
        if (isFinishing()) return;
        android.widget.TextView tv = new android.widget.TextView(this);
        tv.setText(detail.trim());
        tv.setTextIsSelectable(true);
        tv.setTextSize(13);
        tv.setPadding(dp(22), dp(10), dp(22), dp(4));
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(tv);
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
            .setTitle("保存失败")
            .setView(sv)
            .setPositiveButton("知道了", null)
            .show();
    }

    /** App 自己下载：只在后台线程调用；所需的 Cookie / UA / Referer 由主线程事先取好传进来。 */
    static byte[] download(String url, String cookie, String ua, String referer) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(60000);
        c.setInstanceFollowRedirects(true);
        if (cookie != null) c.setRequestProperty("Cookie", cookie);
        if (ua != null) c.setRequestProperty("User-Agent", ua);
        if (referer != null) c.setRequestProperty("Referer", referer);
        c.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8");
        try {
            int code = c.getResponseCode();
            if (code / 100 != 2) throw new Exception("HTTP " + code);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            byte[] d = out.toByteArray();
            if (!looksLikeImage(d)) {
                String head = new String(d, 0, Math.min(d.length, 120), "UTF-8").replaceAll("\\s+", " ");
                throw new Exception("返回的不是图片（" + c.getContentType() + "）：" + head);
            }
            return d;
        } finally {
            c.disconnect();
        }
    }

    static boolean looksLikeImage(byte[] d) {
        if (d == null || d.length < 12) return false;
        if (isJpeg(d) || isPng(d) || isGif(d)) return true;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(d, 0, d.length, o);
        return o.outWidth > 0 && o.outHeight > 0;
    }

    /** 写入相册的「Pictures/QSNACL」。WebP 转成 JPG，方便在微信等地方转发。成功返回 null，失败返回原因。 */
    String writeToGallery(byte[] data) throws Exception {
        if (!looksLikeImage(data)) return "数据不是图片";
        String ext = "jpg", mime = "image/jpeg";
        if (isPng(data)) { ext = "png"; mime = "image/png"; }
        else if (isGif(data)) { ext = "gif"; mime = "image/gif"; }
        else if (!isJpeg(data)) {
            android.graphics.Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
            if (bmp == null) return "图片无法解码";
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, o);
            bmp.recycle();
            data = o.toByteArray();
        }
        String name = "QSNACL_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS", java.util.Locale.US).format(new java.util.Date()) + "." + ext;

        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            v.put(MediaStore.Images.Media.MIME_TYPE, mime);
            v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/QSNACL");
            v.put(MediaStore.Images.Media.IS_PENDING, 1);
            Uri item = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (item == null) return "相册拒绝写入";
            try (OutputStream os = cr.openOutputStream(item)) {
                if (os == null) return "相册拒绝写入";
                os.write(data);
            } catch (Exception e) {
                cr.delete(item, null, null);
                throw e;
            }
            v.clear();
            v.put(MediaStore.Images.Media.IS_PENDING, 0);
            cr.update(item, v, null, null);
            return null;
        }
        @SuppressWarnings("deprecation")
        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "QSNACL");
        if (!dir.exists() && !dir.mkdirs()) return "无法创建相册文件夹";
        File f = new File(dir, name);
        try (FileOutputStream fo = new FileOutputStream(f)) { fo.write(data); }
        MediaScannerConnection.scanFile(this, new String[]{f.getAbsolutePath()}, new String[]{mime}, null);
        return null;
    }

    static boolean isJpeg(byte[] d) { return d.length > 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8; }
    static boolean isPng(byte[] d) { return d.length > 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G'; }
    static boolean isGif(byte[] d) { return d.length > 6 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F'; }

    void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms, results);
        if (req != REQ_STORAGE) return;
        Runnable r = pendingSave;
        pendingSave = null;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED && r != null) r.run();
        else toast("需要存储权限才能保存图片");
    }

    /** 主页面加载失败：先静默重试几次；都失败了且开屏已结束，才显示错误页（错误页上继续定时重试）。 */
    void onMainFrameFailed() {
        loadFailed = true;
        ui.removeCallbacks(reloadHome);
        if (retries < RETRY_DELAYS.length) {
            ui.postDelayed(reloadHome, RETRY_DELAYS[retries++]);
            return;
        }
        if (splash == null) showError();
        ui.postDelayed(reloadHome, ERROR_RETRY_EVERY);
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
        if (errorView != null) return;
        showingError = true;
        String html = "<!DOCTYPE html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<style>body{margin:0;height:100vh;display:flex;flex-direction:column;align-items:center;justify-content:center;"
            + "font-family:serif;background:#F6EFE2;color:#2A1F14;text-align:center;padding:0 32px;box-sizing:border-box}"
            + "h1{font-size:22px;margin:24px 0 10px;letter-spacing:2px}p{font-size:14px;line-height:1.9;color:#5A4732;margin:0}"
            + "a{margin-top:28px;display:inline-block;padding:13px 38px;border-radius:999px;background:#C9A46C;color:#2A1F14;"
            + "font-weight:bold;text-decoration:none;letter-spacing:3px}"
            + ".t{margin-top:16px;font-size:12px;color:#8B7558}"
            + ".l{width:72px;height:72px;border-radius:18px;background:#2A1F14;display:flex;align-items:center;justify-content:center;font-size:30px;color:#C9A46C}</style></head>"
            + "<body><div class='l'>Q</div><h1>暂时连不上社区</h1>"
            + "<p>可能是网络不稳定，或部署节点遭遇 DNS 污染；<br>也可能是服务器正在维护。</p>"
            + "<a href='" + HOME + "'>重新加载</a><div class='t'>正在自动重试…</div></body></html>";
        errorView = new WebView(this);
        errorView.setBackgroundColor(0xFFF6EFE2);
        errorView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                retryNow();   // 点「重新加载」
                return true;
            }
        });
        errorView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
        root.addView(errorView, root.indexOfChild(progress), new FrameLayout.LayoutParams(-1, -1));
    }

    void hideError() {
        showingError = false;
        if (errorView == null) return;
        final WebView v = errorView;
        errorView = null;
        v.animate().alpha(0f).setDuration(250).withEndAction(() -> { root.removeView(v); v.destroy(); }).start();
    }

    void retryNow() {
        ui.removeCallbacks(reloadHome);
        ui.post(reloadHome);
    }

    // =================== 开屏 ===================

    boolean isLandscape() {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    /** 竖屏：上 3/4 躬行楼 + 诗句，下 1/4 白底名称；横屏：左 2/3 图，右 1/3 白底名称。 */
    void showSplash() {
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        splashStart = SystemClock.uptimeMillis();
        splash = new FrameLayout(this);
        splash.setBackgroundColor(Color.WHITE);
        splash.setClickable(true);
        addContentView(splash, new ViewGroup.LayoutParams(-1, -1));
        buildSplash(true);
        ui.postDelayed(this::maybeDismissSplash, SPLASH_MIN);
    }

    void buildSplash(boolean animate) {
        splash.removeAllViews();
        boolean land = isLandscape();

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);

        FrameLayout art = new FrameLayout(this);
        ImageView bg = new ImageView(this);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bg.setImageResource(land ? R.drawable.splash_bg_land : R.drawable.splash_bg);
        ImageView text = new ImageView(this);
        text.setScaleType(ImageView.ScaleType.CENTER_CROP);
        text.setImageResource(land ? R.drawable.splash_text_land : R.drawable.splash_text);
        art.addView(bg, new FrameLayout.LayoutParams(-1, -1));
        art.addView(text, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout brandBox = new FrameLayout(this);
        ImageView brand = new ImageView(this);
        brand.setAdjustViewBounds(true);
        brand.setImageResource(R.drawable.splash_brand);
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int bw = land ? Math.min(dp(320), Math.round(screenW / 3f * 0.82f))
                      : Math.min(dp(300), Math.round(screenW * 0.8f));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(bw, -2, Gravity.CENTER);
        if (!land) blp.bottomMargin = dp(12);
        brandBox.addView(brand, blp);

        if (land) {
            box.addView(art, new LinearLayout.LayoutParams(0, -1, 2f));
            box.addView(brandBox, new LinearLayout.LayoutParams(0, -1, 1f));
        } else {
            box.addView(art, new LinearLayout.LayoutParams(-1, 0, 3f));
            box.addView(brandBox, new LinearLayout.LayoutParams(-1, 0, 1f));
        }
        splash.addView(box, new FrameLayout.LayoutParams(-1, -1));

        if (!animate) return;
        DecelerateInterpolator ease = new DecelerateInterpolator(2.2f);
        bg.setAlpha(0f); bg.setScaleX(1.1f); bg.setScaleY(1.1f);
        bg.animate().alpha(1f).setDuration(500).start();
        bg.animate().scaleX(1f).scaleY(1f).setDuration(3200).setInterpolator(ease).start();
        text.setAlpha(0f); text.setTranslationY(dp(28));
        text.animate().alpha(1f).translationY(0).setStartDelay(350).setDuration(1000).setInterpolator(ease).start();
        brand.setAlpha(0f); brand.setTranslationY(dp(18));
        brand.animate().alpha(1f).translationY(0).setStartDelay(650).setDuration(900).setInterpolator(ease).start();
    }

    /** 社区真正加载完成（再多等一小会儿让页面渲染）才揭开；网络很差时最多等 SPLASH_MAX。 */
    void maybeDismissSplash() {
        if (splash == null) return;
        long now = SystemClock.uptimeMillis();
        boolean ready = pageReady && now - readyAt >= SPLASH_AFTER_READY;
        if (!ready && now - splashStart < SPLASH_MAX) {
            ui.postDelayed(this::maybeDismissSplash, 150);
            return;
        }
        final View v = splash;
        splash = null;
        getWindow().setStatusBarColor(Color.WHITE);
        // 开屏结束时仍未连上：显示错误页（后台继续自动重试）
        if (!pageReady && loadFailed && retries >= RETRY_DELAYS.length) showError();
        v.animate().alpha(0f).scaleX(1.04f).scaleY(1.04f).setDuration(420)
            .setInterpolator(new DecelerateInterpolator())
            .withEndAction(() -> ((ViewGroup) v.getParent()).removeView(v)).start();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (splash != null) buildSplash(false);   // 开屏期间旋转：换成对应方向的版式
    }

    // =================== 其他 ===================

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
        if (splash != null) return;
        if (showingError) {
            retryNow();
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
        // 回到前台时若停在错误页，立刻重试一次
        if (showingError) retryNow();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        if (web != null) {
            web.stopLoading();
            web.destroy();
        }
        super.onDestroy();
    }
}
