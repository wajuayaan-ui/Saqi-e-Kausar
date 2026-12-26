package com.wajahatali.dailyquotes;

import android.app.job.JobParameters;
import android.app.job.JobService;

public final class NewsJob extends JobService {
    @Override
    public boolean onStartJob(final JobParameters p) {
        new Thread(new Runnable() {
            @Override public void run() {
                News.check(NewsJob.this);
                jobFinished(p, false);
                // After the job is finished, because a changed interval replaces it.
                News.schedule(getApplicationContext());
            }
        }, "news").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        return false;
    }
}
