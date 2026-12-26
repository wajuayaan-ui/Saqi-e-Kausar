package com.wajahatali.dailyquotes;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.TimePickerDialog;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.Base64;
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
import android.widget.FrameLayout;
import android.widget.TimePicker;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private static final String HOST = "https://appassets.androidplatform.net/";
    private static final String PAGE = HOST + "index.html";
    private static final String NOTIFY_PERMISSION = "android.permission.POST_NOTIFICATIONS";
    private static final long CHECK_EVERY = 60L * 60 * 1000;

    /** True while the user is looking at the app. */
    static volatile boolean visible;

    private WebView web;
    private volatile long openSlot = -1;
    private volatile int insetTop;
    private volatile int insetBottom;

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
        final FrameLayout root = new FrameLayout(this);
        web = new WebView(this);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        applyTheme();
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
                    String type = path.endsWith(".html") ? "text/html" : path.endsWith(".woff2") ? "font/woff2"
                            : path.endsWith(".ttf") ? "font/ttf" : path.endsWith(".webp") ? "image/webp" : null;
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
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                int bottom = in.getSystemWindowInsetBottom();
                boolean keyboard = bottom > in.getStableInsetBottom();
                v.setPadding(in.getSystemWindowInsetLeft(), 0, in.getSystemWindowInsetRight(), keyboard ? bottom : 0);
                float d = getResources().getDisplayMetrics().density;
                insetTop = Math.round(in.getSystemWindowInsetTop() / d);
                insetBottom = keyboard ? 0 : Math.round(bottom / d);
                js("window.setInsets && setInsets(" + insetTop + "," + insetBottom + ")");
                return in.consumeSystemWindowInsets();
            }
        });
        setContentView(root);
        web.loadUrl(PAGE);
    }

    private boolean dark() {
        int t = Store.get(this).theme();
        if (t != 0) return t == 2;
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    /** The page is drawn behind the status and navigation bars, so their icons must match it. */
    private void applyTheme() {
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!dark()) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10 /* light navigation bar */;
        getWindow().getDecorView().setSystemUiVisibility(flags);
        if (web != null) web.setBackgroundColor(dark() ? 0xFF062422 : 0xFFDCEEE9);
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
        visible = true;
        if (web != null) web.onResume();
        Reminders.schedule(this);
        Updater.schedule(this);
        new Thread(new Runnable() {
            @Override public void run() { QuoteWidget.refreshAll(getApplicationContext()); }
        }, "widget").start();
        refresh();
        long age = System.currentTimeMillis() - Store.get(this).prefs.getLong("checked", 0);
        if (age > CHECK_EVERY || age < 0) checkNow(false);
    }

    @Override
    protected void onPause() {
        visible = false;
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
                final boolean app = AppUpdate.check(getApplicationContext());
                Server.count(getApplicationContext());
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (r == Updater.NEW || app || tell) refresh();
                        if (tell) js("window.checked && checked(" + r + "," + app + ")");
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

    private boolean canAddWidget() {
        AppWidgetManager m = getSystemService(AppWidgetManager.class);
        return m != null && m.isRequestPinAppWidgetSupported();
    }

    private Intent appDetails() {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
    }

    private void pickTime(final int slot) {
        final Store s = Store.get(this);
        int now = slot == 2 ? s.fridayTime() : s.times()[slot];
        int style = dark() ? android.R.style.Theme_Material_Dialog_Alert : android.R.style.Theme_Material_Light_Dialog_Alert;
        new TimePickerDialog(this, style, new TimePickerDialog.OnTimeSetListener() {
            @Override
            public void onTimeSet(TimePicker p, int hour, int minute) {
                int t = hour * 60 + minute;
                if (slot < 2 && t == s.times()[1 - slot]) {
                    Toast.makeText(MainActivity.this, "Choose two different times", Toast.LENGTH_LONG).show();
                    return;
                }
                if (t == (slot == 2 ? s.fridayTime() : s.times()[slot])) return;
                s.prefs.edit().putInt("time" + slot, t).putBoolean(slot == 2 ? "friday" : Store.SLOT_PREF[slot], true).commit();
                Reminders.settingsChanged(MainActivity.this);
                refresh();
            }
        }, now / 60, now % 60, DateFormat.is24HourFormat(this)).show();
    }

    /** The only functions the page can call. They run on a background thread. */
    private final class Bridge {
        private final MainActivity me = MainActivity.this;

        @JavascriptInterface
        public String quotes() {
            return Store.get(me).quotes().toString();
        }

        @JavascriptInterface
        public String state() throws JSONException {
            Store s = Store.get(me);
            LocalDate today = LocalDate.now(Reminders.zone());
            JSONObject o = new JSONObject();
            o.put("names", new JSONArray(java.util.Arrays.asList(Store.NAMES)));
            o.put("today", new JSONArray()
                    .put(s.forSlot(Core.slotKey(today, Core.MORNING)).getString("id"))
                    .put(s.forSlot(Core.slotKey(today, Core.NIGHT)).getString("id")));
            if (openSlot == Reminders.FRIDAY_SLOT) {
                o.put("open", new JSONObject().put("slot", 2).put("id", Store.FRIDAY));
                openSlot = -1;
            } else if (openSlot >= 0) {
                o.put("open", new JSONObject().put("slot", Core.slotOf(openSlot)).put("id", s.forSlot(openSlot).getString("id")));
                openSlot = -1;
            }
            o.put("saved", new JSONArray(s.saved()));
            for (String k : new String[] {"morning", "night", "friday", "arabic", "count"}) o.put(k, s.on(k));
            o.put("times", new JSONArray().put(s.times()[0]).put(s.times()[1]).put(s.fridayTime()));
            o.put("fridayCard", Store.friday());
            o.put("hijri", s.prefs.getInt("hijri", 2));
            o.put("widget", canAddWidget());
            o.put("h24", DateFormat.is24HourFormat(me));
            o.put("zone", Reminders.zone().getId());
            o.put("next", Reminders.nextTime(me));
            o.put("theme", s.theme());
            o.put("themes", s.themes());
            o.put("size", s.textSize());
            o.put("dark", dark());
            o.put("top", insetTop);
            o.put("bottom", insetBottom);
            o.put("allowed", Reminders.allowed(me));
            o.put("exact", Reminders.canBeExact(me));
            o.put("battery", getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()));
            o.put("updates", AppUpdate.SUPPORTED);
            o.put("server", Server.ready(me));
            o.put("update", AppUpdate.ready(me));
            o.put("checked", s.prefs.getLong("checked", 0));
            o.put("contentVersion", s.version());
            try {
                o.put("version", getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
            } catch (PackageManager.NameNotFoundException ignored) { }
            return o.toString();
        }

        @JavascriptInterface
        public void set(String key, boolean on) {
            boolean slot = key.equals("morning") || key.equals("night") || key.equals("friday");
            if (!slot && !key.equals("arabic") && !key.equals("count")) return;
            Store.get(me).prefs.edit().putBoolean(key, on).commit();
            if (slot) Reminders.settingsChanged(me);
        }

        @JavascriptInterface
        public void choose(String key, int value) {
            if (value < 0 || value > (key.equals("hijri") ? 4 : 2) || !(key.equals("theme") || key.equals("size") || key.equals("hijri"))) return;
            Store.get(me).prefs.edit().putInt(key, value).commit();
            if (key.equals("theme")) runOnUiThread(new Runnable() {
                @Override public void run() {
                    applyTheme();
                    refresh();
                }
            });
        }

        @JavascriptInterface
        public void time(final int slot) {
            if (slot >= 0 && slot <= 2) runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (!isFinishing()) pickTime(slot);
                }
            });
        }

        @JavascriptInterface
        public void save(String id) {
            Store.get(me).toggleSaved(id);
        }

        private String text(String id) {
            JSONObject q = Store.get(me).byId(id);
            if (q == null) return null;
            String ar = q.optString("ar");
            return Store.name(q) + "\n\n" + (ar.isEmpty() ? "" : ar + "\n\n") + q.optString("ur") + "\n\n" + q.optString("src");
        }

        @JavascriptInterface
        public void copy(final String id) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    String t = text(id);
                    if (t != null) getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Quote", t));
                }
            });
        }

        /** Sends the picture straight to WhatsApp, or to any app the user picks. */
        @JavascriptInterface
        public boolean image(String base64, boolean whatsapp) {
            try {
                Uri uri = ImageProvider.save(me, Base64.decode(base64, Base64.DEFAULT));
                Intent i = new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                i.setClipData(ClipData.newRawUri(null, uri));
                Intent any = Intent.createChooser(i, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (whatsapp) open(new Intent(i).setPackage("com.whatsapp"), new Intent(i).setPackage("com.whatsapp.w4b"), any);
                else open(any);
                return true;
            } catch (IOException | IllegalArgumentException e) {
                return false;
            }
        }

        @JavascriptInterface
        public void test() {
            Reminders.showTest(me);
        }

        /** Returns the time the test will arrive. */
        @JavascriptInterface
        public String testSoon() {
            return String.valueOf(Reminders.testSoon(me));
        }

        /** Asks the home screen to add the widget. */
        @JavascriptInterface
        public void widget() {
            if (canAddWidget()) getSystemService(AppWidgetManager.class).requestPinAppWidget(new ComponentName(me, QuoteWidget.class), null, null);
        }

        @JavascriptInterface
        public void check() {
            checkNow(true);
        }

        /** Installs the downloaded version. Returns false if the user must first allow it. */
        @JavascriptInterface
        public boolean update() {
            if (!AppUpdate.canInstall(me)) {
                open(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + getPackageName())), appDetails());
                return false;
            }
            AppUpdate.install(getApplicationContext());
            return true;
        }

        @JavascriptInterface
        public void feedback(final String text, final String contact) {
            new Thread(new Runnable() {
                @Override public void run() {
                    final int code = Server.feedback(getApplicationContext(), text, contact);
                    runOnUiThread(new Runnable() {
                        @Override public void run() { js("window.sent && sent(" + code + ")"); }
                    });
                }
            }, "feedback").start();
        }

        @JavascriptInterface
        public void go(String what) {
            String pkg = getPackageName();
            Intent notifications = new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", pkg);
            if (what.equals("allowed")) {
                open(notifications, appDetails());
            } else if (what.equals("sound")) {
                open(new Intent("android.settings.CHANNEL_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", pkg)
                        .putExtra("android.provider.extra.CHANNEL_ID", Reminders.CHANNEL), notifications, appDetails());
            } else if (what.equals("exact")) {
                open(new Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM", Uri.parse("package:" + pkg)), appDetails());
            } else if (what.equals("battery")) {
                open(appDetails());
            } else if (what.equals("portfolio")) {
                open(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.portfolio_url))));
            } else if (what.equals("feedback")) {
                open(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.feedback_url))));
            } else if (what.equals("friends")) {
                open(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, getString(R.string.share_app)), null));
            } else if (what.equals("privacy")) {
                open(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.privacy_url))));
            }
        }
    }
}
