package com.profilkesim.pro;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import androidx.core.app.NotificationCompat;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public final class UpdateNotifications extends JobService {
    static final String OPEN_UPDATE = "com.profilkesim.pro.OPEN_UPDATE";
    private static final String CHANNEL = "app_release_updates";
    private static final int JOB_ID = 24501;
    private static final int NOTICE_ID = 24502;
    static final long REMINDER_INTERVAL = TimeUnit.MINUTES.toMillis(30);
    private static final String NOTIFIED_VERSION = "notifiedVersion";
    private static final String NOTIFIED_AT = "updateReminderAt";
    private static final Object LOCK = new Object();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private JobParameters running;
    private Future<?> task;

    static void schedule(Context context) {
        if (!AndroidUpdates.supported(context)) return;
        updateChannel(context);
        JobScheduler jobs = context.getSystemService(JobScheduler.class);
        for (JobInfo job : jobs.getAllPendingJobs()) {
            if (job.getId() == JOB_ID && job.getIntervalMillis() == REMINDER_INTERVAL) return;
        }
        jobs.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(context, UpdateNotifications.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(REMINDER_INTERVAL)
                .setPersisted(true).build());
    }

    private static String updateChannel(Context context) {
        return ProfilXNotificationSound.channel(context, CHANNEL, "ProfilX güncellemeleri", NotificationManager.IMPORTANCE_DEFAULT);
    }

    static void cleared(Context context) {
        context.getSystemService(NotificationManager.class).cancel(NOTICE_ID);
    }

    static void announce(Context context, AndroidUpdates.Release release) {
        if (release == null) {
            cleared(context);
            return;
        }
        if (!ChatNotifications.permitted(context)) return;
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 24 && !notifications.areNotificationsEnabled()) return;
        String channelId = updateChannel(context);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = notifications.getNotificationChannel(channelId);
            if (channel == null || channel.getImportance() == NotificationManager.IMPORTANCE_NONE) return;
        }
        synchronized (LOCK) {
            SharedPreferences state = context.getSharedPreferences("profilx_updates", MODE_PRIVATE);
            long now = System.currentTimeMillis();
            if (!reminderDue(release.versionCode, state.getInt(NOTIFIED_VERSION, 0),
                    state.getLong(NOTIFIED_AT, 0), now)) return;
            Intent launch = new Intent(context, MainActivity.class).putExtra(OPEN_UPDATE, true)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent open = PendingIntent.getActivity(context, NOTICE_ID, launch,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            NotificationCompat.Builder notice = new NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("ProfilX " + release.version + " güncellemesi hazır")
                    .setContentText("Yeni sürümü yüklemek için dokunun.")
                    .setAutoCancel(true).setContentIntent(open);
            if (Build.VERSION.SDK_INT < 26) notice.setSound(ProfilXNotificationSound.tone(context));
            notifications.notify(NOTICE_ID, notice.build());
            state.edit().putInt(NOTIFIED_VERSION, release.versionCode).putLong(NOTIFIED_AT, now).apply();
        }
    }

    static boolean reminderDue(int availableVersion, int lastVersion, long lastReminder, long now) {
        return availableVersion != lastVersion || lastReminder <= 0
                || now < lastReminder || now - lastReminder >= REMINDER_INTERVAL;
    }

    @Override public boolean onStartJob(JobParameters params) {
        if (!AndroidUpdates.supported(this) || !ChatNotifications.permitted(this)) return false;
        running = params;
        task = worker.submit(() -> {
            try {
                AndroidUpdates.Release release = AndroidUpdates.findAvailable(this);
                main.post(() -> finish(params, release, true));
            } catch (Exception ignored) {
                main.post(() -> finish(params, null, false));
            }
        });
        return true;
    }

    private void finish(JobParameters params, AndroidUpdates.Release release, boolean checked) {
        if (running != params) return;
        running = null;
        task = null;
        if (checked) announce(this, release);
        jobFinished(params, false);
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (running == params) {
            running = null;
            if (task != null) task.cancel(true);
            task = null;
        }
        return true;
    }

    @Override public void onDestroy() {
        running = null;
        worker.shutdownNow();
        super.onDestroy();
    }
}
