package com.hycalendar.app;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.os.Handler;
import android.os.Looper;

/** 진단 전용. 알람 예약을 취소하거나 다시 걸지 않는다. */
public final class PermissionJob extends JobService {
    private JobParameters running;

    @Override public boolean onStartJob(JobParameters params) {
        running = params;
        Handler main = new Handler(Looper.getMainLooper());
        PermissionWatch.submit(this, "주기 점검", () -> main.post(() -> {
            if (running == params) {
                running = null;
                jobFinished(params, false);
            }
        }));
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        running = null;
        return false;
    }
}
