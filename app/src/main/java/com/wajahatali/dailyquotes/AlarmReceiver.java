package com.wajahatali.dailyquotes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Runs at quote time, and after a restart, app update, clock or time zone change. */
public final class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        try {
            if (Reminders.ACTION_TEST.equals(i.getAction())) Reminders.showTest(c);
            else {
                Reminders.deliverDue(c);
                Reminders.deliverFriday(c);
                Reminders.deliverEvents(c);
            }
        } finally {
            Reminders.schedule(c);
            Updater.schedule(c);
            News.schedule(c);
            News.soon(c);
            QuoteWidget.refreshAll(c);
        }
    }
}
