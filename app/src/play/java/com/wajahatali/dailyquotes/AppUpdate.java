package com.wajahatali.dailyquotes;

import android.content.Context;

import org.json.JSONObject;

/** The Play Store updates this version of the app, so there is nothing to do here. */
final class AppUpdate {
    static final boolean SUPPORTED = false;

    private AppUpdate() {}

    static boolean check(Context c) { return false; }
    static JSONObject ready(Context c) { return null; }
    static void background(Context c) { }
    static boolean canInstall(Context c) { return false; }
    static void install(Context c) { }
}
