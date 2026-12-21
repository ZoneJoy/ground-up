package com.dsh.grades;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.Map;

/**
 * 高中成绩记录 —— 单文件网页版的 Android 外壳。
 * 页面本身放在 assets/www/index.html，通过虚拟 https 源（app.local）提供给 WebView，
 * 这样 localStorage / Blob / 相对路径的行为都和浏览器里一致。
 */
public class MainActivity extends Activity {

    private static final String HOST = "app.local";
    private static final String BASE_URL = "https://" + HOST + "/index.html";
    private static final int REQ_FILE = 1001;
    private static final int REQ_PERM = 1002;

    private WebView web;
    private ValueCallback<Uri[]> pendingFiles;
    private boolean usedFallback;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setBackgroundDrawable(new ColorDrawable(0xFF0A0C11));

        web = new WebView(this);
        web.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        web.setBackgroundColor(0xFF0A0C11);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        if (Build.VERSION.SDK_INT >= 26) {
            s.setSafeBrowsingEnabled(false);
        }

        web.addJavascriptInterface(new Bridge(), "NativeBridge");
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        if (Build.VERSION.SDK_INT >= 19) {
            WebView.setWebContentsDebuggingEnabled(true);
        }

        if (Build.VERSION.SDK_INT < 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM);
        }

        if (saved != null) {
            web.restoreState(saved);
        } else {
            web.loadUrl(BASE_URL);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null) {
            web.saveState(out);
        }
    }

    /** 返回键：先关弹层 / 图片，再回总览，都没有才退出 App。 */
    @Override
    public void onBackPressed() {
        if (web == null) {
            super.onBackPressed();
            return;
        }
        if (web.canGoBack()) {
            web.goBack();
            return;
        }
        web.evaluateJavascript(
                "(function(){try{return (window.__goBack && window.__goBack()) ? '1' : '0';}catch(e){return '0';}})()",
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        if (value == null || value.indexOf('1') < 0) {
                            MainActivity.super.onBackPressed();
                        }
                    }
                });
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.setVisibility(View.GONE);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /* ---------------- 网页里的存储桥 ---------------- */

    private class Bridge {
        @JavascriptInterface
        public String platform() {
            return "android";
        }

        @JavascriptInterface
        public void saveFileAs(final String name, final String base64, final String mime) {
            try {
                byte[] data = android.util.Base64.decode(base64, android.util.Base64.DEFAULT);
                String where = saveBytes(MainActivity.this, name, data,
                        (mime == null || mime.length() == 0) ? "application/octet-stream" : mime);
                final String msg = where;
                runOnUiThread(new Runnable() {
                    public void run() {
                        Toast.makeText(MainActivity.this, "已保存到 " + msg, Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                final String err = String.valueOf(e.getMessage());
                runOnUiThread(new Runnable() {
                    public void run() {
                        Toast.makeText(MainActivity.this, "保存失败：" + err, Toast.LENGTH_LONG).show();
                    }
                });
            }
        }

        @JavascriptInterface
        public void saveBackup(final String name, final String content) {
            final String result;
            try {
                result = saveText(MainActivity.this, name, content);
            } catch (Exception e) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        Toast.makeText(MainActivity.this, "保存失败：" + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                    }
                });
                return;
            }
            final String msg = result;
            runOnUiThread(new Runnable() {
                public void run() {
                    Toast.makeText(MainActivity.this, "已保存到 " + msg, Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    private static String saveText(Activity act, String name, String content) throws IOException {
        return saveBytes(act, name, content.getBytes(Charset.forName("UTF-8")), "application/json");
    }

    /** 把任意二进制写到「下载/DSH-Go/」，返回给人看的位置。 */
    private static String saveBytes(Activity act, String name, byte[] data, String mime)
            throws IOException {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/DSH-Go");
            Uri uri = act.getContentResolver()
                    .insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) {
                throw new IOException("无法创建下载文件");
            }
            OutputStream os = act.getContentResolver().openOutputStream(uri);
            if (os == null) {
                throw new IOException("无法写入下载文件");
            }
            try {
                os.write(data);
                os.flush();
            } finally {
                os.close();
            }
            return "下载/DSH-Go/" + name;
        }

        File dir;
        if (act.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED) {
            dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), "DSH-Go");
        } else {
            dir = act.getExternalFilesDir(null);
        }
        if (dir == null) {
            throw new IOException("没有可写的目录");
        }
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("无法创建目录");
        }
        File f = new File(dir, name);
        FileOutputStream fos = new FileOutputStream(f);
        try {
            fos.write(data);
            fos.flush();
        } finally {
            fos.close();
        }
        return f.getAbsolutePath();
    }

    /* ---------------- 把 assets 当成一个网站 ---------------- */

    private boolean isAppHost(Uri u) {
        return u != null && HOST.equalsIgnoreCase(u.getHost());
    }

    private WebResourceResponse serve(Uri u) {
        if (!isAppHost(u)) {
            return null;
        }
        String path = u.getPath();
        if (path == null || path.length() == 0 || "/".equals(path)) {
            path = "/index.html";
        }
        String mime = mimeOf(path);
        try {
            InputStream in = getAssets().open("www" + path);
            WebResourceResponse r;
            if (mime.startsWith("text/") || mime.equals("application/json")
                    || mime.equals("application/javascript")
                    || mime.equals("application/manifest+json")) {
                r = new WebResourceResponse(mime, "utf-8", in);
            } else {
                r = new WebResourceResponse(mime, null, in);
            }
            Map<String, String> headers = new HashMap<String, String>();
            headers.put("Cache-Control", "no-store");
            r.setResponseHeaders(headers);
            return r;
        } catch (IOException e) {
            return new WebResourceResponse("text/plain", "utf-8",
                    new ByteArrayInputStream("Not found".getBytes(Charset.forName("UTF-8"))));
        }
    }

    private static String mimeOf(String path) {
        int dot = path.lastIndexOf('.');
        String ext = dot < 0 ? "" : path.substring(dot + 1).toLowerCase();
        if (ext.equals("html") || ext.equals("htm")) return "text/html";
        if (ext.equals("css")) return "text/css";
        if (ext.equals("js")) return "application/javascript";
        if (ext.equals("json")) return "application/json";
        if (ext.equals("webmanifest") || ext.equals("manifest")) return "application/manifest+json";
        if (ext.equals("png")) return "image/png";
        if (ext.equals("jpg") || ext.equals("jpeg")) return "image/jpeg";
        if (ext.equals("svg")) return "image/svg+xml";
        if (ext.equals("webp")) return "image/webp";
        if (ext.equals("ico")) return "image/x-icon";
        if (ext.equals("woff2")) return "font/woff2";
        return "application/octet-stream";
    }

    private class Client extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
            return serve(req.getUrl());
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, String url) {
            return serve(Uri.parse(url));
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
            return openExternally(req.getUrl());
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return openExternally(Uri.parse(url));
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest req,
                                    android.webkit.WebResourceError err) {
            if (req != null && req.isForMainFrame()) {
                loadFallback(view);
            }
        }
    }

    /** 兜底：万一拦截请求没生效，直接把 assets 里的 HTML 塞进 WebView。 */
    private void loadFallback(WebView view) {
        if (usedFallback) {
            return;
        }
        usedFallback = true;
        try {
            InputStream in = getAssets().open("www/index.html");
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
            }
            in.close();
            String html = new String(bo.toByteArray(), Charset.forName("UTF-8"));
            view.loadDataWithBaseURL(BASE_URL, html, "text/html", "utf-8", null);
        } catch (IOException e) {
            Toast.makeText(this, "页面加载失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private boolean openExternally(Uri uri) {
        if (uri == null) {
            return false;
        }
        if (isAppHost(uri)) {
            return false;
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if (scheme.equals("http") || scheme.equals("https")
                || scheme.equals("mailto") || scheme.equals("tel")) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            } catch (Exception ignored) {
            }
            return true;
        }
        return true;
    }

    private class Chrome extends WebChromeClient {
        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb,
                                         FileChooserParams params) {
            if (pendingFiles != null) {
                pendingFiles.onReceiveValue(null);
            }
            pendingFiles = cb;
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("*/*");
            if (params != null
                    && params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            }
            try {
                startActivityForResult(Intent.createChooser(pick, "选择备份文件"), REQ_FILE);
                return true;
            } catch (Exception e) {
                pendingFiles = null;
                return false;
            }
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_FILE) {
            if (pendingFiles == null) {
                return;
            }
            Uri[] out = null;
            if (res == RESULT_OK && data != null) {
                if (data.getData() != null) {
                    out = new Uri[]{data.getData()};
                } else if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    out = new Uri[n];
                    for (int i = 0; i < n; i++) {
                        out[i] = data.getClipData().getItemAt(i).getUri();
                    }
                }
            }
            pendingFiles.onReceiveValue(out);
            pendingFiles = null;
            return;
        }
        super.onActivityResult(req, res, data);
    }
}
