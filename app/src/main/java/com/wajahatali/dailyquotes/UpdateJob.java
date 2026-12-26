package com.wajahatali.dailyquotes;

import android.app.job.JobParameters;
import android.app.job.JobService;

public final class UpdateJob extends JobService {
    @Override
    public boolean onStartJob(final JobParameters p) {
        new Thread(new Runnable() {
            @Override public void run() {
                int result = Updater.run(UpdateJob.this);
                AppUpdate.check(UpdateJob.this);
                Server.count(UpdateJob.this);
                QuoteWidget.refreshAll(UpdateJob.this);
                jobFinished(p, result == Updater.FAILED);
                // Last, because a successful update restarts the app.
                AppUpdate.background(getApplicationContext());
            }
        }, "quotes-update").start();
        // A second safety net: put the alarm back if the phone ever dropped it.
        Reminders.schedule(this);
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        return true;
    }
}
