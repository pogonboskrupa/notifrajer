package ba.spd.nedim;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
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
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;

/** ŠPD Nedim: WebView koji učitava ugrađeni index.html preko lažne https adrese (da IndexedDB i clipboard rade). */
public class MainActivity extends Activity {
    private static final String HOST = "spd-nedim.app";
    private static final int REQ_FILE = 1;

    private WebView web;
    private ValueCallback<Uri[]> chooserCb;
    private Uri cameraUri;
    private Uri lastSaved;
    private String lastMime = "application/octet-stream";
    private Uri outUri;
    private OutputStream out;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#dfe5de"));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        web.addJavascriptInterface(new Bridge(), "AndroidApp");
        web.addJavascriptInterface(new NotifBridge(), "AndroidNotif");
        web.addJavascriptInterface(new UpdateBridge(), "AndroidUpdate");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!HOST.equals(u.getHost())) return null;
                String p = u.getPath();
                if (p == null || p.equals("/")) p = "/index.html";
                try {
                    InputStream in = getAssets().open(p.substring(1));
                    return new WebResourceResponse(mime(p), "UTF-8", in);
                } catch (IOException e) {
                    return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found",
                            new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (ActivityNotFoundException e) {
                    toast("Nema aplikacije za otvaranje ovog linka.");
                }
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (chooserCb != null) chooserCb.onReceiveValue(null);
                chooserCb = cb;
                cameraUri = null;
                Intent intent;
                if (p.isCaptureEnabled()) {
                    try {
                        ContentValues cv = new ContentValues();
                        cv.put(MediaStore.Images.Media.DISPLAY_NAME, "akt_" + System.currentTimeMillis() + ".jpg");
                        cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                        cameraUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                        intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        intent.putExtra(MediaStore.EXTRA_OUTPUT, cameraUri);
                    } catch (Exception e) {
                        cameraUri = null;
                        intent = p.createIntent();
                    }
                } else {
                    intent = p.createIntent();
                    boolean images = false;
                    for (String t : p.getAcceptTypes()) if (t != null && t.startsWith("image")) images = true;
                    if (!images) { // npr. .json kopija: neki izbornici sakrivaju fajlove s nepoznatim tipom
                        intent.setType("*/*");
                        intent.removeExtra(Intent.EXTRA_MIME_TYPES);
                    }
                }
                try {
                    startActivityForResult(intent, REQ_FILE);
                } catch (ActivityNotFoundException e) {
                    chooserCb = null;
                    cb.onReceiveValue(null);
                    toast("Nema aplikacije za izbor fajla.");
                    return false;
                }
                return true;
            }
        });

        if (b != null) web.restoreState(b);
        else web.loadUrl("https://" + HOST + "/index.html");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req != REQ_FILE || chooserCb == null) { super.onActivityResult(req, res, data); return; }
        Uri[] result = null;
        if (res == RESULT_OK) {
            if (cameraUri != null) result = new Uri[]{cameraUri};
            else result = WebChromeClient.FileChooserParams.parseResult(res, data);
        } else if (cameraUri != null) {
            try { getContentResolver().delete(cameraUri, null, null); } catch (Exception ignore) { }
        }
        chooserCb.onReceiveValue(result);
        chooserCb = null;
        cameraUri = null;
    }

    @Override
    protected void onSaveInstanceState(Bundle o) {
        super.onSaveInstanceState(o);
        web.saveState(o);
    }

    @Override
    public void onBackPressed() {
        moveTaskToBack(true);
    }

    private void toast(final String t) {
        runOnUiThread(new Runnable() { public void run() { Toast.makeText(MainActivity.this, t, Toast.LENGTH_LONG).show(); } });
    }

    private static String mime(String p) {
        if (p.endsWith(".html")) return "text/html";
        if (p.endsWith(".js")) return "text/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".json")) return "application/json";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }

    /** Ažuriranje iz aplikacije (vidi Updater). */
    private class UpdateBridge {
        @JavascriptInterface
        public int versionCode() { return Updater.versionCode(MainActivity.this); }

        @JavascriptInterface
        public void install(String url) { Updater.install(MainActivity.this, url); }
    }

    /** Nativne obavijesti (vidi Notifs). */
    private class NotifBridge {
        @JavascriptInterface
        public void sync(final String json) {
            runOnUiThread(new Runnable() {
                public void run() {
                    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
                        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
                }
            });
            Notifs.sync(MainActivity.this, json);
        }

        @JavascriptInterface
        public void widget(String json) { Widget.save(MainActivity.this, json); }

        @JavascriptInterface
        public String takeCommands() { return Notifs.takeCommands(MainActivity.this); }
    }

    /** Spremanje u Preuzimanja u komadima (begin, chunk, end) i dijeljenje zadnjeg fajla. */
    private class Bridge {
        @JavascriptInterface
        public String begin(String name, String mime) {
            try {
                abort();
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                cv.put(MediaStore.Downloads.MIME_TYPE, mime);
                cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                outUri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (outUri == null) return "Ne mogu napraviti fajl.";
                out = getContentResolver().openOutputStream(outUri);
                lastMime = mime;
                return "";
            } catch (Exception e) {
                return String.valueOf(e.getMessage());
            }
        }

        @JavascriptInterface
        public void chunk(String b64) throws IOException {
            if (out != null) out.write(Base64.decode(b64, Base64.DEFAULT));
        }

        @JavascriptInterface
        public void end() throws IOException {
            if (out == null) return;
            out.close();
            out = null;
            lastSaved = outUri;
            outUri = null;
            toast("Spremljeno u mapu Preuzimanja.");
        }

        @JavascriptInterface
        public void abort() {
            try { if (out != null) out.close(); } catch (IOException ignore) { }
            out = null;
            if (outUri != null) {
                try { getContentResolver().delete(outUri, null, null); } catch (Exception ignore) { }
                outUri = null;
            }
        }

        @JavascriptInterface
        public void shareLast(final String title) {
            runOnUiThread(new Runnable() {
                public void run() {
                    if (lastSaved == null) return;
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType(lastMime);
                    i.putExtra(Intent.EXTRA_STREAM, lastSaved);
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(i, title));
                }
            });
        }
    }
}
