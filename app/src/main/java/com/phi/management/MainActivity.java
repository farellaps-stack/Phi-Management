package com.phi.management;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.system.Os;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.MimeTypeMap;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.TimeZone;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Phi Management — versi offline.
 * Server Flask asli berjalan di dalam aplikasi (Chaquopy) pada 127.0.0.1,
 * data tersimpan di penyimpanan internal aplikasi, UI ditampilkan lewat WebView.
 */
public class MainActivity extends Activity {

    private static final int REQ_FILE = 1;
    private static final int BG = Color.parseColor("#141416");
    private static final int PORT = 5050;

    // window.print() -> dialog cetak Android; download blob (export JSON) -> folder Download
    private static final String INJECT_JS =
            "(function(){"
          + "window.print=function(){PhiAndroid.print();};"
          + "var o=HTMLAnchorElement.prototype.click;"
          + "HTMLAnchorElement.prototype.click=function(){"
          + "if(this.download&&this.href.indexOf('blob:')===0){"
          + "var n=this.download;"
          + "fetch(this.href).then(function(r){return r.blob();}).then(function(b){"
          + "var f=new FileReader();"
          + "f.onloadend=function(){PhiAndroid.saveBase64(n,b.type||'application/octet-stream',String(f.result).split(',')[1]);};"
          + "f.readAsDataURL(b);});"
          + "return;}"
          + "return o.apply(this,arguments);};"
          + "})();";

    private WebView web;
    private TextView status;
    private ValueCallback<Uri[]> fileCb;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        web = new WebView(this);
        web.setBackgroundColor(BG);
        web.setVisibility(View.INVISIBLE);
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        status = new TextView(this);
        status.setText("Memulai Phi Management…");
        status.setTextColor(Color.WHITE);
        status.setTextSize(16);
        status.setGravity(Gravity.CENTER);
        status.setPadding(48, 48, 48, 48);
        root.addView(status, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        configureWebView();
        startBackend();
    }

    // ── Server Python di dalam aplikasi ─────────────────────────────────────
    private void startBackend() {
        new Thread(() -> {
            try {
                try {
                    Os.setenv("TZ", TimeZone.getDefault().getID(), true);
                } catch (Exception ignored) { }

                File codeDir = new File(getFilesDir(), "app");
                syncCode(codeDir);

                if (!Python.isStarted()) Python.start(new AndroidPlatform(this));
                int port = Python.getInstance().getModule("phi_android")
                        .callAttr("start", codeDir.getAbsolutePath(), PORT).toInt();

                final String url = "http://127.0.0.1:" + port + "/";
                runOnUiThread(() -> {
                    status.setVisibility(View.GONE);
                    web.setVisibility(View.VISIBLE);
                    web.loadUrl(url);
                });
            } catch (Throwable t) {
                final String msg = "Gagal memulai aplikasi:\n\n" + t;
                runOnUiThread(() -> {
                    status.setTextSize(13);
                    status.setText(msg);
                });
            }
        }).start();
    }

    /** Ekstrak kode aplikasi (assets/phi-pos.zip) ke penyimpanan internal bila baru/ter-update.
     *  Folder data/ dan uploads/ TIDAK pernah disentuh. */
    private void syncCode(File codeDir) throws Exception {
        PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
        String stamp = String.valueOf(pi.lastUpdateTime);
        File marker = new File(codeDir, ".stamp");
        if (marker.exists() && new File(codeDir, "app.py").exists()) {
            String cur = new String(readAll(new java.io.FileInputStream(marker)), "UTF-8");
            if (cur.equals(stamp)) return;
        }
        codeDir.mkdirs();
        for (String n : new String[]{"app.py", "phi", "templates", "static", "seed"}) {
            deleteRec(new File(codeDir, n));
        }
        String base = codeDir.getCanonicalPath() + File.separator;
        try (ZipInputStream zin = new ZipInputStream(getAssets().open("phi-pos.zip"))) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                File out = new File(codeDir, e.getName());
                if (!out.getCanonicalPath().startsWith(base)) continue; // anti zip-slip
                if (e.isDirectory()) {
                    out.mkdirs();
                    continue;
                }
                out.getParentFile().mkdirs();
                try (OutputStream os = new FileOutputStream(out)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = zin.read(buf)) > 0) os.write(buf, 0, n);
                }
            }
        }
        try (OutputStream os = new FileOutputStream(marker)) {
            os.write(stamp.getBytes("UTF-8"));
        }
    }

    private void deleteRec(File f) {
        if (!f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRec(k);
        f.delete();
    }

    private byte[] readAll(InputStream in) throws IOException {
        try (InputStream is = in) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        }
    }

    // ── WebView ─────────────────────────────────────────────────────────────
    private void configureWebView() {
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setTextZoom(100);
        ws.setBuiltInZoomControls(false);
        CookieManager.getInstance().setAcceptCookie(true);

        web.addJavascriptInterface(new Bridge(), "PhiAndroid");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if ("127.0.0.1".equals(u.getHost())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception ignored) { }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(INJECT_JS, null);
            }
        });

        // confirm()/alert() dipakai banyak di aplikasi; tanpa ini WebView menganggap "Batal".
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onJsAlert(WebView view, String url, String message, JsResult r) {
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton("OK", (d, w) -> r.confirm())
                        .setOnCancelListener(d -> r.cancel())
                        .show();
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, JsResult r) {
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton("OK", (d, w) -> r.confirm())
                        .setNegativeButton("Batal", (d, w) -> r.cancel())
                        .setOnCancelListener(d -> r.cancel())
                        .show();
                return true;
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                try {
                    startActivityForResult(params.createIntent(), REQ_FILE);
                } catch (Exception e) {
                    fileCb = null;
                    return false;
                }
                return true;
            }
        });

        // Download dari server lokal (export Excel / JSON / backup ZIP)
        web.setDownloadListener((url, userAgent, contentDisposition, mime, length) -> {
            if (url.startsWith("blob:")) return; // ditangani INJECT_JS
            new Thread(() -> {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    String cookie = CookieManager.getInstance().getCookie(url);
                    if (cookie != null) c.setRequestProperty("Cookie", cookie);
                    c.setRequestProperty("User-Agent", userAgent);
                    String type = c.getContentType();
                    if (type != null && type.contains(";")) type = type.substring(0, type.indexOf(';')).trim();
                    String name = URLUtil.guessFileName(url, c.getHeaderField("Content-Disposition"), type);
                    saveFile(name, type, readAll(c.getInputStream()));
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this, "Gagal mengunduh file", Toast.LENGTH_LONG).show());
                }
            }).start();
        });
    }

    /** Simpan ke folder Download, lalu tawarkan untuk membagikan (kirim ke HP lain). */
    private void saveFile(String name, String mime, byte[] bytes) {
        try {
            if (mime == null || mime.isEmpty()) mime = "application/octet-stream";
            if (name == null || name.isEmpty()) {
                String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
                name = "PhiManagement_" + System.currentTimeMillis() + (ext == null ? "" : "." + ext);
            }
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            final Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                os.write(bytes);
            }
            final String shown = name;
            final String type = mime;
            runOnUiThread(() -> new AlertDialog.Builder(MainActivity.this)
                    .setMessage(shown + " tersimpan di folder Download.")
                    .setPositiveButton("Bagikan", (d, w) -> {
                        Intent s = new Intent(Intent.ACTION_SEND);
                        s.setType(type);
                        s.putExtra(Intent.EXTRA_STREAM, uri);
                        s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(s, "Bagikan file"));
                    })
                    .setNegativeButton("Tutup", null)
                    .show());
        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, "Gagal menyimpan file", Toast.LENGTH_LONG).show());
        }
    }

    /** Jembatan JS -> Android. */
    private class Bridge {
        @JavascriptInterface
        public void print() {
            runOnUiThread(() -> {
                PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                PrintDocumentAdapter adapter = web.createPrintDocumentAdapter("Phi Management");
                pm.print("Phi Management", adapter, new PrintAttributes.Builder().build());
            });
        }

        @JavascriptInterface
        public void saveBase64(String name, String mime, String b64) {
            saveFile(name, mime, Base64.decode(b64, Base64.DEFAULT));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE && fileCb != null) {
            fileCb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCb = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onBackPressed() {
        if (web.getVisibility() == View.VISIBLE && web.canGoBack()) {
            web.goBack();
        } else {
            new AlertDialog.Builder(this)
                    .setMessage("Keluar dari Phi Management?")
                    .setPositiveButton("Keluar", (d, w) -> finish())
                    .setNegativeButton("Batal", null)
                    .show();
        }
    }
}
