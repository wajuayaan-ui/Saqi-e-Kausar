package com.wajahatali.dailyquotes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Runs at quote time, and after a restart, app update, clock or time zone change. */
public final class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        try {
            Reminders.deliverDue(c);
        } finally {
            Reminders.schedule(c);
            Updater.schedule(c);
        }
    }
}
