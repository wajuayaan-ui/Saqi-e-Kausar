package com.wajahatali.dailyquotes;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private static final String HOST = "https://appassets.androidplatform.net/";
    private static final String PAGE = HOST + "index.html";
    private static final String NOTIFY_PERMISSION = "android.permission.POST_NOTIFICATIONS";
    private static final long CHECK_EVERY = 6L * 60 * 60 * 1000;

    private WebView web;
    private volatile long openSlot = -1;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Store s = Store.get(this);
        if (!s.prefs.contains("installed")) s.prefs.edit().putLong("installed", System.currentTimeMillis()).commit();
        Reminders.createChannel(this);
        if (state == null) readIntent(getIntent());
        buildScreen();
        if (Build.VERSION.SDK_INT >= 33) {
            registerBack();
            if (state == null && checkSelfPermission(NOTIFY_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[] {NOTIFY_PERMISSION}, 1);
            }
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.surface));
        final View top = new View(this);
        top.setBackgroundColor(getColor(R.color.header));
        root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));

        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.page));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setAllowContentAccess(false);
        ws.setAllowFileAccess(false);
        ws.setSupportZoom(false);
        web.addJavascriptInterface(new Bridge(), "App");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return true; // The app never leaves its own page.
            }

            /** Every file comes from inside the app. Nothing on this screen uses the internet. */
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String path = u.getPath();
                if (u.toString().startsWith(HOST) && path != null && !path.contains("..")) {
                    String type = path.endsWith(".html") ? "text/html" : path.endsWith(".woff2") ? "font/woff2" : null;
                    try {
                        if (type != null) return new WebResourceResponse(type, type.equals("text/html") ? "utf-8" : null, getAssets().open(path.substring(1)));
                    } catch (IOException ignored) { }
                }
                return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                if (v == web) {
                    ((ViewGroup) v.getParent()).removeView(v);
                    v.destroy();
                    web = null;
                    if (!isFinishing()) recreate();
                }
                return true;
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                ViewGroup.LayoutParams lp = top.getLayoutParams();
                if (lp.height != in.getSystemWindowInsetTop()) {
                    lp.height = in.getSystemWindowInsetTop();
                    top.setLayoutParams(lp);
                }
                v.setPadding(in.getSystemWindowInsetLeft(), 0, in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
                return in.consumeSystemWindowInsets();
            }
        });
        setContentView(root);
        web.loadUrl(PAGE);
    }

    private void registerBack() {
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                new OnBackInvokedCallback() {
                    @Override public void onBackInvoked() { goBack(); }
                });
    }

    @Override
    public void onBackPressed() {
        goBack();
    }

    private void goBack() {
        if (web == null) {
            finish();
            return;
        }
        web.evaluateJavascript("window.goBack ? goBack() : false", new android.webkit.ValueCallback<String>() {
            @Override public void onReceiveValue(String handled) {
                if (!"true".equals(handled)) finish();
            }
        });
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        readIntent(i);
    }

    private void readIntent(Intent i) {
        boolean fromHistory = (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0;
        openSlot = fromHistory ? -1 : i.getLongExtra(Reminders.EXTRA_SLOT, -1);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        Reminders.schedule(this);
        Updater.schedule(this);
        refresh();
        long age = System.currentTimeMillis() - Store.get(this).prefs.getLong("checked", 0);
        if (age > CHECK_EVERY || age < 0) checkNow(false);
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            WebView w = web;
            web = null;
            ((ViewGroup) w.getParent()).removeView(w);
            w.destroy();
        }
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        refresh();
    }

    private void refresh() {
        js("window.refresh && refresh()");
    }

    private void js(String code) {
        if (web != null) web.evaluateJavascript(code, null);
    }

    private void checkNow(final boolean tell) {
        new Thread(new Runnable() {
            @Override public void run() {
                final int r = Updater.run(getApplicationContext());
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (r == Updater.NEW || tell) refresh();
                        if (tell) js("window.checked && checked(" + r + ")");
                    }
                });
            }
        }, "quotes-check").start();
    }

    private void open(Intent... choices) {
        for (Intent i : choices) {
            try {
                startActivity(i);
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) { }
        }
    }

    private Intent appDetails() {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
    }

    /** The only functions the page can call. */
    private final class Bridge {
        @JavascriptInterface
        public String state() throws JSONException {
            Store s = Store.get(MainActivity.this);
            LocalDate today = LocalDate.now(ZoneId.systemDefault());
            JSONObject o = new JSONObject();
            o.put("quotes", s.quotes());
            o.put("names", new JSONArray(java.util.Arrays.asList(Store.NAMES)));
            o.put("today", new JSONArray()
                    .put(s.forSlot(Core.slotKey(today, Core.MORNING)).getString("id"))
                    .put(s.forSlot(Core.slotKey(today, Core.NIGHT)).getString("id")));
            if (openSlot >= 0) {
                o.put("open", new JSONObject().put("slot", Core.slotOf(openSlot)).put("id", s.forSlot(openSlot).getString("id")));
                openSlot = -1;
            }
            o.put("saved", new JSONArray(s.saved()));
            for (String k : new String[] {"morning", "night", "arabic", "big"}) o.put(k, s.on(k));
            o.put("allowed", Reminders.allowed(MainActivity.this));
            o.put("exact", Reminders.canBeExact(MainActivity.this));
            o.put("battery", getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()));
            o.put("checked", s.prefs.getLong("checked", 0));
            o.put("contentVersion", s.version());
            try {
                o.put("version", getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
            } catch (PackageManager.NameNotFoundException ignored) { }
            return o.toString();
        }

        @JavascriptInterface
        public void set(String key, boolean on) {
            if (!key.equals("morning") && !key.equals("night") && !key.equals("arabic") && !key.equals("big")) return;
            Store.get(MainActivity.this).prefs.edit().putBoolean(key, on).commit();
            Reminders.schedule(MainActivity.this);
        }

        @JavascriptInterface
        public void save(String id) {
            Store.get(MainActivity.this).toggleSaved(id);
        }

        @JavascriptInterface
        public void share(String id) {
            JSONObject q = Store.get(MainActivity.this).byId(id);
            if (q == null) return;
            String ar = q.optString("ar");
            String text = Store.name(q) + "\n\n" + (ar.isEmpty() ? "" : ar + "\n\n") + q.optString("ur") + "\n\n" + q.optString("src");
            open(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null));
        }

        @JavascriptInterface
        public void test() {
            LocalDate today = LocalDate.now(ZoneId.systemDefault());
            Reminders.show(MainActivity.this, Core.slotKey(today, Core.MORNING), true);
        }

        @JavascriptInterface
        public void check() {
            checkNow(true);
        }

        @JavascriptInterface
        public void fix(String what) {
            String pkg = getPackageName();
            if (what.equals("allowed")) {
                open(new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", pkg), appDetails());
            } else if (what.equals("exact")) {
                open(new Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM", Uri.parse("package:" + pkg)), appDetails());
            } else if (what.equals("battery")) {
                open(appDetails());
            } else if (what.equals("dial")) {
                open(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + getString(R.string.developer_phone))));
            }
        }
    }
}
