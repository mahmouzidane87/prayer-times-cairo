package com.mawaqit.salah;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.net.Uri;
import android.os.*;
import android.print.*;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.database.Cursor;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.util.TimeZone;

public class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final int PICK_ADHAN = 1, PICK_FILE = 2, ASK_NOTIFY = 3, ASK_LOCATION = 4, PICK_FAJR = 5;
    private WebView web;
    private ValueCallback<Uri[]> fileCallback;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        web.addJavascriptInterface(new Bridge(), "AndroidAdhan");
        web.setWebViewClient(new WebViewClient() {
            /* الصفحة من داخل التطبيق على عنوان https ثابت، فتعمل الحساسات ويثبت التخزين */
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (!HOST.equals(r.getUrl().getHost())) return null;
                String p = r.getUrl().getPath().substring(1);
                if (p.length() == 0) p = "index.html";
                String mime = p.endsWith(".html") ? "text/html" : p.endsWith(".png") ? "image/png"
                    : p.endsWith(".mp3") ? "audio/mpeg" : p.endsWith(".js") ? "text/javascript" : "application/json";
                try {
                    /* زر «تجربة» يشغّل ملف المستخدم إن وُجد */
                    if (p.startsWith("adhan_") && r.getUrl().getQuery() == null) {
                        File own = AdhanService.custom(MainActivity.this, p.startsWith("adhan_fajr") ? "fajr" : "main");
                        if (own.exists()) return new WebResourceResponse(mime, "UTF-8", new FileInputStream(own));
                    }
                    return new WebResourceResponse(mime, "UTF-8", getAssets().open(p));
                }
                catch (IOException e) { return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0])); }
            }
            /* لا يُسمح لأي موقع خارجي بالوصول إلى جسر التطبيق */
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                Uri u = Uri.parse(url);
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (ActivityNotFoundException ignored) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try { startActivityForResult(p.createIntent(), PICK_FILE); }
                catch (ActivityNotFoundException e) { fileCallback = null; return false; }
                return true;
            }
        });
        web.loadUrl("https://" + HOST + "/index.html");
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, ASK_NOTIFY);
    }

    @Override public void onBackPressed() {
        web.evaluateJavascript("(function(){var p=document.getElementById('nvPanel');if(p&&p.classList.contains('open')){p.classList.remove('open');return true}var d=document.querySelector('dialog[open]');if(d){d.close();return true}return false})()",
            new ValueCallback<String>() {
                public void onReceiveValue(String handled) { if (!"true".equals(handled)) moveTaskToBack(true); }
            });
    }

    private void js(final String code) {
        runOnUiThread(new Runnable() { public void run() { web.evaluateJavascript(code, null); } });
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        if (req == PICK_FILE && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
            fileCallback = null;
        } else if ((req == PICK_ADHAN || req == PICK_FAJR) && result == RESULT_OK && data != null && data.getData() != null) {
            saveAdhan(data.getData(), req == PICK_FAJR ? "fajr" : "main");
        }
    }

    private void saveAdhan(Uri uri, String slot) {
        String name = "ملف من الجهاز";
        try {
            Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null) { if (c.moveToFirst()) name = c.getString(0); c.close(); }
            InputStream in = getContentResolver().openInputStream(uri);
            File tmp = new File(getFilesDir(), "custom_adhan.tmp");
            OutputStream out = new FileOutputStream(tmp);
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            out.close(); in.close();
            if (!tmp.renameTo(AdhanService.custom(this, slot))) throw new IOException("rename");
            Alarms.store(this).edit().putString("customName_" + slot, name).apply();
            js("window.__customAdhan(" + JSONObject.quote(customNames()) + ")");
        } catch (Exception e) {
            js("window.__customAdhanError('تعذّر حفظ الملف')");
        }
    }

    private String customNames() {
        SharedPreferences p = Alarms.store(this);
        String a = p.getString("customName_main", ""), b = p.getString("customName_fajr", "");
        return a.length() > 0 && b.length() > 0 ? a + "، " + b : a + b;
    }

    private void locate() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, ASK_LOCATION);
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (!lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            Location old = lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER);
            if (old != null) found(old); else js("window.__gpsError('فعّل خدمة الموقع ثم أعد المحاولة')");
            return;
        }
        lm.requestSingleUpdate(LocationManager.NETWORK_PROVIDER, new LocationListener() {
            public void onLocationChanged(Location l) { found(l); }
            public void onStatusChanged(String p, int s, Bundle b) { }
            public void onProviderEnabled(String p) { }
            public void onProviderDisabled(String p) { }
        }, Looper.getMainLooper());
    }

    private void found(Location l) {
        js("window.__gpsResult(" + l.getLatitude() + "," + l.getLongitude() + "," + JSONObject.quote(TimeZone.getDefault().getID()) + ")");
    }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        if (req != ASK_LOCATION) return;
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) locate();
        else js("window.__gpsError('لم يُمنح إذن الموقع')");
    }

    /** الدوال التي تناديها الصفحة. */
    private class Bridge {
        @JavascriptInterface public void setSchedule(String json) {
            try { new JSONArray(json); } catch (JSONException e) { return; }
            Alarms.store(MainActivity.this).edit().putString("events", json).apply();
            Alarms.scheduleNext(MainActivity.this);
        }
        @JavascriptInterface public void syncPrefs(String json) { }
        @JavascriptInterface public void syncNative(String json) { }
        @JavascriptInterface public String getSun() { return Alarms.store(MainActivity.this).getString("sun", "{}"); }
        @JavascriptInterface public void setSun(String json) { Alarms.store(MainActivity.this).edit().putString("sun", json).apply(); }
        @JavascriptInterface public String getCustomAdhan() { return customNames(); }
        @JavascriptInterface public void resetCustomAdhan() {
            AdhanService.custom(MainActivity.this, "main").delete();
            AdhanService.custom(MainActivity.this, "fajr").delete();
            Alarms.store(MainActivity.this).edit().remove("customName_main").remove("customName_fajr").apply();
            js("window.__customAdhan('')");
        }
        @JavascriptInterface public void pickAdhanSound(String slot) {
            try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), "fajr".equals(slot) ? PICK_FAJR : PICK_ADHAN); }
            catch (ActivityNotFoundException e) { js("window.__customAdhanError('لا يوجد تطبيق لاختيار الملفات')"); }
        }
        @JavascriptInterface public boolean dndGranted() {
            return ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).isNotificationPolicyAccessGranted();
        }
        @JavascriptInterface public void openDndSettings() {
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); } catch (ActivityNotFoundException ignored) { }
        }
        @JavascriptInterface public void requestGps() { runOnUiThread(new Runnable() { public void run() { locate(); } }); }
        @JavascriptInterface public void shareText(String title, String text) {
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, text), "مشاركة"));
        }
        @JavascriptInterface public void printPage(final String title, final boolean landscape, final String paper) {
            runOnUiThread(new Runnable() { public void run() { print(title, landscape, paper); } });
        }
    }

    private void print(String title, boolean landscape, String paper) {
        final PrintDocumentAdapter a = web.createPrintDocumentAdapter(title);
        PrintAttributes.MediaSize size = "A3".equals(paper) ? PrintAttributes.MediaSize.ISO_A3 : PrintAttributes.MediaSize.ISO_A4;
        ((PrintManager) getSystemService(PRINT_SERVICE)).print(title, new PrintDocumentAdapter() {
            @Override public void onStart() { a.onStart(); }
            @Override public void onLayout(PrintAttributes o, PrintAttributes n, CancellationSignal c, LayoutResultCallback cb, Bundle b) { a.onLayout(o, n, c, cb, b); }
            @Override public void onWrite(PageRange[] p, ParcelFileDescriptor f, CancellationSignal c, WriteResultCallback cb) { a.onWrite(p, f, c, cb); }
            @Override public void onFinish() { a.onFinish(); js("window.__cleanupPrint&&window.__cleanupPrint()"); }
        }, new PrintAttributes.Builder().setMediaSize(landscape ? size.asLandscape() : size.asPortrait()).build());
    }
}
