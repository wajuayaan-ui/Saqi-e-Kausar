package com.wajahatali.dailyquotes;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.TimePickerDialog;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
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
    private static final long NEWS_EVERY = 2L * 60 * 1000;
    /** The designs of index.html, in the same order: background by day and by night. */
    private static final int[][] PAPER = {{0xFFDCEEE9, 0xFF062422}, {0xFFF1ECE0, 0xFF0C0B09}, {0xFFF6E7E5, 0xFF1C0708},
            {0xFFE3F1E3, 0xFF05200F}, {0xFFE1ECF7, 0xFF061529}, {0xFFF6ECDD, 0xFF1F130A}};
    /** On/off switches that the page may change. */
    private static final java.util.List<String> SWITCHES = java.util.Arrays.asList("arabic", "news", "showDate", "showDhikr", "showTasbih", "showPrayer", "vibrate", "pattern");
    /** Choices with a number: "lang" and "read" are the language (0 English, 1 Urdu) and text size of the biographies. */
    private static final java.util.List<String> CHOICES = java.util.Arrays.asList("theme", "size", "hijri", "design", "lang", "read", "guide");
    private static final java.util.List<String> ALARMS = java.util.Arrays.asList("morning", "night", "friday", "events");

    private static final int ASK_PLACE = 2;

    /** True while the user is looking at the app. */
    static volatile boolean visible;

    private WebView web;
    private volatile long openSlot = -1;
    private volatile String openEvent;
    private volatile int insetTop;
    private volatile int insetBottom;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Store s = Store.get(this);
        if (!s.prefs.contains("installed")) s.prefs.edit().putLong("installed", System.currentTimeMillis()).commit();
        Reminders.createChannel(this);
        if (state == null) readIntent(getIntent());
        // The quotes are read while the screen is being made, so both are ready at the same time.
        new Thread(new Runnable() {
            @Override public void run() { Store.get(getApplicationContext()).quotes(); }
        }, "quotes").start();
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
        if (web != null) web.setBackgroundColor(PAPER[Store.get(this).design()][dark() ? 1 : 0]);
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
        openEvent = fromHistory ? null : i.getStringExtra(Reminders.EXTRA_EVENT);
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        if (web != null) web.onResume();
        refresh();
        new Thread(new Runnable() {
            @Override public void run() {
                android.content.Context c = getApplicationContext();
                Reminders.schedule(c);
                Updater.schedule(c);
                News.schedule(c);
                QuoteWidget.refreshAll(c);
            }
        }, "widget").start();
        if (Place.old(this)) Place.locate(getApplicationContext(), new Place.Done() {
            @Override public void done(boolean ok) { if (ok) refresh(); }
        });
        long age = System.currentTimeMillis() - Store.get(this).prefs.getLong("checked", 0);
        if (age > CHECK_EVERY || age < 0) checkNow(false);
        long newsAge = System.currentTimeMillis() - Store.get(this).prefs.getLong("newsAt", 0);
        if (newsAge > NEWS_EVERY || newsAge < 0) new Thread(new Runnable() {
            @Override public void run() {
                if (News.check(getApplicationContext())) runOnUiThread(new Runnable() {
                    @Override public void run() { refresh(); }
                });
            }
        }, "news").start();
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
        if (code == ASK_PLACE && results.length > 0) {
            if (results[0] == PackageManager.PERMISSION_GRANTED) locate();
            else placed("denied");
        }
        refresh();
    }

    private void placed(String how) {
        js("window.placed && placed('" + how + "')");
    }

    private void locate() {
        if (!Place.on(this)) {
            placed("off");
            return;
        }
        Place.locate(getApplicationContext(), new Place.Done() {
            @Override public void done(boolean ok) { placed(ok ? "ok" : "failed"); }
        });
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

    /** Opens the first one that this phone can open. Returns false if it can open none. */
    private boolean open(Intent... choices) {
        for (Intent i : choices) {
            try {
                startActivity(i);
                return true;
            } catch (ActivityNotFoundException | SecurityException ignored) { }
        }
        return false;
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
        final int now = slot == 3 ? s.eventTime() : slot == 2 ? s.fridayTime() : s.times()[slot];
        int style = dark() ? android.R.style.Theme_Material_Dialog_Alert : android.R.style.Theme_Material_Light_Dialog_Alert;
        new TimePickerDialog(this, style, new TimePickerDialog.OnTimeSetListener() {
            @Override
            public void onTimeSet(TimePicker p, int hour, int minute) {
                int t = hour * 60 + minute;
                if (slot < 2 && t == s.times()[1 - slot]) {
                    Toast.makeText(MainActivity.this, "Choose two different times", Toast.LENGTH_LONG).show();
                    return;
                }
                if (t == now) return;
                s.prefs.edit().putInt("time" + slot, t).putBoolean(ALARMS.get(slot), true).commit();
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
            return Store.get(me).quotesText();
        }

        @JavascriptInterface
        public String state() throws JSONException {
            Store s = Store.get(me);
            LocalDate today = LocalDate.now(Reminders.zone());
            JSONObject o = new JSONObject();
            o.put("names", new JSONArray(java.util.Arrays.asList(Store.NAMES)));
            JSONObject morning = s.forSlot(Core.slotKey(today, Core.MORNING)), night = s.forSlot(Core.slotKey(today, Core.NIGHT));
            o.put("today", new JSONArray().put(morning.getString("id")).put(night.getString("id")));
            // These quotes in full: the first screen does not have to wait for all the others.
            JSONArray cards = new JSONArray().put(morning).put(night);
            o.put("cards", cards);
            if (openSlot == Reminders.FRIDAY_SLOT) {
                o.put("open", new JSONObject().put("slot", 2).put("id", Store.FRIDAY));
                openSlot = -1;
            } else if (openSlot >= 0) {
                JSONObject q = s.forSlot(openSlot);
                cards.put(q);
                o.put("open", new JSONObject().put("slot", Core.slotOf(openSlot)).put("id", q.getString("id")));
                openSlot = -1;
            }
            if (openEvent != null) {
                o.put("openEvent", openEvent);
                openEvent = null;
            }
            o.put("saved", new JSONArray(s.saved()));
            for (String k : ALARMS) o.put(k, s.on(k));
            for (String k : SWITCHES) o.put(k, s.on(k));
            o.put("times", new JSONArray().put(s.times()[0]).put(s.times()[1]).put(s.fridayTime()).put(s.eventTime()));
            JSONArray moons = new JSONArray();
            for (long[] m : s.moons()) moons.put(new JSONArray().put(m[0]).put(m[1]).put(m[2]));
            o.put("moons", moons);
            o.put("day", today.toEpochDay());
            o.put("announcements", News.current(me));
            o.put("prayer", Place.state(me));
            o.put("placeMode", Place.mode(me));
            o.put("design", s.design());
            o.put("dhikr", new JSONArray(s.prefs.getString("dhikr", "[0,0,0,0]")));
            o.put("fridayCard", Store.friday());
            o.put("fullName", s.fullName());
            o.put("lang", s.prefs.getInt("lang", 1));
            o.put("read", s.prefs.getInt("read", 1));
            o.put("guide", s.prefs.getInt("guide", 0));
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
            boolean slot = ALARMS.contains(key);
            if (!slot && !SWITCHES.contains(key)) return;
            Store.get(me).prefs.edit().putBoolean(key, on).commit();
            if (slot) Reminders.settingsChanged(me);
        }

        @JavascriptInterface
        public void choose(String key, int value) {
            int most = key.equals("hijri") || key.equals("read") ? 4 : key.equals("design") ? PAPER.length - 1 : key.equals("lang") || key.equals("guide") ? 1 : 2;
            if (value < 0 || value > most || !CHOICES.contains(key)) return;
            Store.get(me).prefs.edit().putInt(key, value).commit();
            if (key.equals("hijri")) Reminders.schedule(me);
            if (key.equals("theme") || key.equals("design")) runOnUiThread(new Runnable() {
                @Override public void run() {
                    applyTheme();
                    refresh();
                }
            });
        }

        @JavascriptInterface
        public void time(final int slot) {
            if (slot >= 0 && slot <= 3) runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (!isFinishing()) pickTime(slot);
                }
            });
        }

        @JavascriptInterface
        public String events() {
            return Store.get(me).asset("events.json");
        }

        @JavascriptInterface
        public String friday() {
            return Store.get(me).asset("friday.json");
        }

        /** The biographies of the 14 Masoomeen. */
        @JavascriptInterface
        public String sitary() {
            return Store.get(me).asset("sitary.json");
        }

        /** The verses of the More screen. */
        @JavascriptInterface
        public String more() {
            return Store.get(me).asset("more.json");
        }

        /** The name for WhatsApp pictures. Kept only on this phone. */
        @JavascriptInterface
        public void name(String name) {
            String n = name.replaceAll("\\s+", " ").trim();
            Store.get(me).prefs.edit().putString("fullName", n.length() > 40 ? n.substring(0, 40).trim() : n).apply();
        }

        /** The user closed an announcement on the first screen. */
        @JavascriptInterface
        public void closeNews(String id) {
            try {
                News.close(getApplicationContext(), Long.parseLong(id));
            } catch (NumberFormatException ignored) { }
        }

        /** Cities for the prayer times: [number, name, country]. */
        @JavascriptInterface
        public String cities(String words) {
            JSONArray out = new JSONArray();
            for (Cities.City c : Place.cities(me).find(words, 30)) out.put(new JSONArray().put(c.index).put(c.name).put(Place.country(c.country)));
            return out.toString();
        }

        @JavascriptInterface
        public boolean city(int index) {
            return Place.pick(me, index);
        }

        /** The phone's own location, with Android's question the first time. */
        @JavascriptInterface
        public void locate() {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (Place.allowed(me)) me.locate();
                    else requestPermissions(new String[] {Place.PERMISSION}, ASK_PLACE);
                }
            });
        }

        /** The city of the internet connection. */
        @JavascriptInterface
        public void online() {
            final android.content.SharedPreferences p = Store.get(me).prefs;
            final String mode = Place.mode(me);
            final long before = System.currentTimeMillis();
            p.edit().putString("placeMode", Place.NET).commit();
            new Thread(new Runnable() {
                @Override public void run() {
                    News.check(getApplicationContext());
                    final boolean ok = p.getLong("placeAt", 0) >= before;
                    if (!ok) p.edit().putString("placeMode", mode).commit(); // Nothing found: the old choice stays.
                    runOnUiThread(new Runnable() {
                        @Override public void run() { placed(ok ? "ok" : "offline"); }
                    });
                }
            }, "place").start();
        }

        /** Keeps the counters of today: the day, the dhikr of the day, the tasbih and how many are completed. "feel": 0 nothing, 1 a tap, 2 a part is complete, 3 everything. */
        @JavascriptInterface
        public void count(int day, int dhikr, int tasbih, int rounds, final int feel) {
            Store s = Store.get(me);
            s.prefs.edit().putString("dhikr", "[" + day + "," + dhikr + "," + tasbih + "," + rounds + "]").apply();
            if (feel == 0 || !s.on("vibrate")) return;
            if (feel > 1) {
                Vibrator v = getSystemService(Vibrator.class);
                if (v != null && v.hasVibrator()) v.vibrate(feel == 2 ? VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE)
                        : VibrationEffect.createWaveform(new long[] {0, 180, 120, 180, 120, 320}, -1));
                return;
            }
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (web != null) web.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                }
            });
        }

        @JavascriptInterface
        public void save(String id) {
            Store.get(me).toggleSaved(id);
        }

        /** Sends the picture straight to WhatsApp, or to any app the user picks. */
        @JavascriptInterface
        public boolean image(String base64, boolean whatsapp) {
            try {
                Uri uri = ImageProvider.save(me, Base64.decode(base64, Base64.DEFAULT));
                Intent i = new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
                        .putExtra(Intent.EXTRA_TEXT, getString(R.string.share_picture, Store.get(me).link()))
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
        public void feedback(final String text, final String name) {
            new Thread(new Runnable() {
                @Override public void run() { answer(Server.feedback(getApplicationContext(), text, name)); }
            }, "feedback").start();
        }

        /** A quote suggested at the end of the Quotes tab. of = number of the Masoom, or 0. */
        @JavascriptInterface
        public void suggest(final String text, final int of, final String source, final String name) {
            new Thread(new Runnable() {
                @Override public void run() { answer(Server.suggest(getApplicationContext(), text, of, source, name)); }
            }, "suggest").start();
        }

        private void answer(final int code) {
            runOnUiThread(new Runnable() {
                @Override public void run() { js("window.sent && sent(" + code + ")"); }
            });
        }

        /** Opens a screen of the phone or another app. Returns false if nothing could open it. */
        @JavascriptInterface
        public boolean go(String what) {
            String pkg = getPackageName();
            Intent notifications = new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", pkg);
            if (what.equals("allowed")) {
                return open(notifications, appDetails());
            } else if (what.equals("sound")) {
                return open(new Intent("android.settings.CHANNEL_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", pkg)
                        .putExtra("android.provider.extra.CHANNEL_ID", Reminders.CHANNEL), notifications, appDetails());
            } else if (what.equals("exact")) {
                return open(new Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM", Uri.parse("package:" + pkg)), appDetails());
            } else if (what.equals("battery")) {
                return open(appDetails());
            } else if (what.equals("portfolio")) {
                return open(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.portfolio_url))));
            } else if (what.equals("download")) {
                return open(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.site_url))));
            } else if (what.equals("friends")) {
                return open(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, getString(R.string.share_app, Store.get(me).link())), null));
            } else if (what.equals("privacy")) {
                return open(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.privacy_url))));
            } else if (what.equals("whatsapp")) {
                Intent chat = new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.whatsapp_url)));
                return open(new Intent(chat).setPackage("com.whatsapp"), new Intent(chat).setPackage("com.whatsapp.w4b"), chat);
            } else if (what.equals("mail")) {
                return open(new Intent(Intent.ACTION_SENDTO, Uri.parse(getString(R.string.mail_url))));
            } else if (what.equals("instagram")) {
                Intent profile = new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.instagram_url)));
                return open(new Intent(profile).setPackage("com.instagram.android"), profile);
            }
            return false;
        }
    }
}
