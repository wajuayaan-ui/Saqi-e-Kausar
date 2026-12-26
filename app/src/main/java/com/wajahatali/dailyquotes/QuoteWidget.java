package com.wajahatali.dailyquotes;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.widget.RemoteViews;

import java.io.IOException;
import java.io.InputStream;

import org.json.JSONObject;

/** Home screen widget, 4 x 2 and resizable. Shows the current quote over a photo of a holy place of its Masoom. */
public final class QuoteWidget extends AppWidgetProvider {
    private static Typeface nastaliq;

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) draw(c, m, id);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        draw(c, m, id);
    }

    static synchronized void refreshAll(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            for (int id : m.getAppWidgetIds(new ComponentName(c, QuoteWidget.class))) draw(c, m, id);
        } catch (RuntimeException ignored) {
            // Some phones have no widget support at all.
        }
    }

    private static void draw(Context c, AppWidgetManager m, int id) {
        long key = Reminders.currentSlot(c);
        JSONObject q = Store.get(c).forSlot(key);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        Bundle o = m.getAppWidgetOptions(id);
        float d = c.getResources().getDisplayMetrics().density;
        int w = size(o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), 330);
        int h = size(o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT), 160);
        // Enough for a sharp picture, small enough to be sent to any launcher.
        float scale = Math.min(d, 1000f / w);
        try {
            v.setImageViewBitmap(R.id.picture, picture(c, q, Math.round(w * scale), Math.round(h * scale), scale));
            v.setViewVisibility(R.id.plain, View.GONE);
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            v.setTextViewText(R.id.plain, Store.name(q) + "\n" + q.optString("ur"));
            v.setViewVisibility(R.id.plain, View.VISIBLE);
        }
        v.setContentDescription(R.id.picture, Store.name(q) + ". " + q.optString("ur"));
        Intent open = new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(Reminders.EXTRA_SLOT, key);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 30, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(id, v);
    }

    private static int size(int dp, int fallback) {
        return dp <= 0 ? fallback : Math.max(120, Math.min(dp, 700));
    }

    private static synchronized Typeface nastaliq(Context c) {
        if (nastaliq == null) nastaliq = Typeface.createFromAsset(c.getAssets(), "fonts/nastaliq-600.ttf");
        return nastaliq;
    }

    private static Bitmap picture(Context c, JSONObject q, int w, int h, float dp) throws IOException {
        Store store = Store.get(c);
        String photo = store.photo(q);
        JSONObject theme = store.themes().optJSONObject("pics").optJSONObject(photo);
        Bitmap scene;
        InputStream in = c.getAssets().open("themes/" + photo + "-s.webp");
        try {
            scene = BitmapFactory.decodeStream(in);
        } finally {
            in.close();
        }
        if (scene == null || theme == null) throw new IOException("scene");
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas k = new Canvas(out);
        float r = 24 * dp;
        boolean wide = w > h * 1.25f;
        boolean onLeft = wide && "l".equals(theme.optString("text"));

        // Fill the widget with the photo, moved so that the shrine is in view.
        float s = Math.max((float) w / scene.getWidth(), (float) h / scene.getHeight());
        float focus = (float) theme.optDouble("focus", .6);
        float y = h * (wide ? .52f : .7f) - scene.getHeight() * s * focus;
        y = Math.min(0, Math.max(y, h - scene.getHeight() * s));
        Matrix m = new Matrix();
        m.setScale(s, s);
        m.postTranslate((w - scene.getWidth() * s) / 2, y);
        BitmapShader fill = new BitmapShader(scene, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        fill.setLocalMatrix(m);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(fill);
        k.drawRoundRect(0, 0, w, h, r, r, p);
        p.setShader(!wide ? new LinearGradient(0, h * .3f, 0, h, 0xB0000000, 0x14000000, Shader.TileMode.CLAMP)
                : onLeft ? new LinearGradient(w * .84f, 0, w * .4f, 0, 0x00000000, 0xC8000000, Shader.TileMode.CLAMP)
                : new LinearGradient(w * .16f, 0, w * .6f, 0, 0x00000000, 0xC8000000, Shader.TileMode.CLAMP));
        k.drawRoundRect(0, 0, w, h, r, r, p);

        float pad = 14 * dp;
        int width = Math.round(wide ? w * .59f - pad : w - 2 * pad);
        int left = Math.round(wide && !onLeft ? w - pad - width : pad);
        TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        t.setTypeface(nastaliq(c));
        t.setShadowLayer(3 * dp, 0, dp, 0x99000000);

        t.setColor(0xFFF6D792);
        t.setTextSize(Math.min(14 * dp, h * .1f));
        StaticLayout name = layout(Store.name(q), t, width, 1);
        t.setColor(0xFFFFFFFF);
        int room = Math.round((wide ? h : h * .72f) - 12 * dp) - name.getHeight();
        StaticLayout text = null;
        for (float size = 24; size >= 11; size -= 1) {
            t.setTextSize(size * dp);
            text = layout(q.optString("ur"), t, width, 12);
            if (text.getHeight() <= room) break;
            text = null;
        }
        if (text == null) {
            t.setTextSize(11 * dp);
            int line = Math.max(1, layout("ا", t, width, 1).getHeight());
            text = layout(q.optString("ur"), t, width, Math.max(1, room / line));
        }
        float top = Math.max(4 * dp, wide ? (h - name.getHeight() - text.getHeight()) / 2f : 6 * dp);
        k.save();
        k.translate(left, top);
        TextPaint gold = name.getPaint();
        gold.setColor(0xFFF6D792);
        name.draw(k);
        k.translate(0, name.getHeight());
        text.draw(k);
        k.restore();
        return out;
    }

    /** Each layout gets its own paint, because a layout keeps using the paint it was made with. */
    private static StaticLayout layout(String s, TextPaint paint, int width, int lines) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), new TextPaint(paint), width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setLineSpacing(0, .86f)
                .setMaxLines(lines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
    }
}
