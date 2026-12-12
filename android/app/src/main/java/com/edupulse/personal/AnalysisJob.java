package com.edupulse.personal;

import android.Manifest;
import android.app.Notification;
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
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Network;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class AnalysisJob extends JobService {
    private static final int JOB_ID = 7231;
    private static final String CHANNEL = "group_alerts";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private JobParameters running;
    private Future<?> task;

    static void schedule(Context context) {
        SharedPreferences settings = AppSettings.get(context);
        if (!settings.getBoolean(AppSettings.ENABLED, false) || !hasAccess(context)) return;
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler.getPendingJob(JOB_ID) != null) return;
        int result = scheduler.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(context, AnalysisJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(30000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(true)
                .build());
        if (result != JobScheduler.RESULT_SUCCESS) {
            settings.edit().putString(AppSettings.CONNECTION_ERROR, "Android could not schedule analysis").apply();
        }
    }

    static void cancel(Context context) {
        context.getSystemService(JobScheduler.class).cancel(JOB_ID);
    }

    private static boolean hasAccess(Context context) {
        return context.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(
                new ComponentName(context, WhatsAppListener.class));
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        running = params;
        task = EXECUTOR.submit(() -> {
            boolean retry = process(params.getNetwork());
            main.post(() -> {
                if (running != params) return;
                running = null;
                task = null;
                jobFinished(params, retry);
                if (!retry) main.postDelayed(() -> {
                    if (hasPendingMessages()) schedule(this);
                }, 1000);
            });
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        running = null;
        if (task != null) task.cancel(true);
        task = null;
        return AppSettings.get(this).getBoolean(AppSettings.ENABLED, false) && hasAccess(this);
    }

    private boolean hasPendingMessages() {
        try (Cursor cursor = MessageStore.get(this).pending()) {
            return cursor.moveToFirst();
        }
    }

    boolean process(Network network) {
        SharedPreferences settings = AppSettings.get(this);
        if (!settings.getBoolean(AppSettings.ENABLED, false)) return false;
        MessageStore store = MessageStore.get(this);
        String url = settings.getString(AppSettings.URL, "");
        String token = settings.getString(AppSettings.TOKEN, "");
        try {
            AnalysisClient client = new AnalysisClient(url, token, network);
            while (isCurrent(settings, url, token)) {
                long id;
                String group;
                String body;
                try (Cursor cursor = store.pending()) {
                    if (!cursor.moveToFirst()) break;
                    id = cursor.getLong(0);
                    group = cursor.getString(1);
                    body = cursor.getString(2);
                }

                JSONObject result;
                try {
                    result = client.request("/mobile/analyze-message", new JSONObject().put("message", body));
                } catch (AnalysisClient.HttpFailure failure) {
                    if (failure.status != 422) throw failure;
                    if (!isCurrent(settings, url, token)) return false;
                    store.markFailed(id);
                    continue;
                }
                if (!isCurrent(settings, url, token)) return false;
                store.saveResult(id, result);
                settings.edit().remove(AppSettings.CONNECTION_ERROR).apply();
                if ("RED".equals(result.getString("traffic_light"))) showAlert(store, group);
            }

            while (isCurrent(settings, url, token)) {
                String group;
                int count;
                try (Cursor cursor = store.topicWork()) {
                    if (!cursor.moveToFirst()) break;
                    group = cursor.getString(0);
                    count = cursor.getInt(1);
                }
                JSONObject response = client.request("/analyze-topics",
                        new JSONObject().put("messages", store.topicMessages(group)));
                if (!isCurrent(settings, url, token)) return false;
                store.saveTopics(group, count, response.getJSONArray("topics"));
                settings.edit().remove(AppSettings.CONNECTION_ERROR).apply();
                // Give message scoring priority when a notification arrived during topic analysis.
                if (hasPendingMessages()) break;
            }
            return false;
        } catch (Exception error) {
            if (!isCurrent(settings, url, token)) return false;
            String message = error instanceof AnalysisClient.HttpFailure ? error.getMessage()
                    : error instanceof IllegalArgumentException ? "Check the analysis server settings"
                    : error instanceof IOException ? "Waiting for the analysis server"
                    : "The server returned an invalid analysis";
            settings.edit().putString(AppSettings.CONNECTION_ERROR, message).apply();
            return true;
        }
    }

    private boolean isCurrent(SharedPreferences settings, String url, String token) {
        return !Thread.currentThread().isInterrupted() && settings.getBoolean(AppSettings.ENABLED, false)
                && hasAccess(this)
                && url.equals(settings.getString(AppSettings.URL, ""))
                && token.equals(settings.getString(AppSettings.TOKEN, ""));
    }

    private void showAlert(MessageStore store, String group) {
        String title = store.alertTitle(group);
        if (title == null || (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)) {
            return;
        }
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(
                CHANNEL, "High-severity messages", NotificationManager.IMPORTANCE_HIGH));
        Intent view = new Intent(this, DashboardActivity.class);
        view.setData(android.net.Uri.parse("edupulse://conversation/" + android.net.Uri.encode(group)));
        PendingIntent open = PendingIntent.getActivity(this, 0, view, PendingIntent.FLAG_IMMUTABLE);
        Notification alert = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_alert)
                .setContentTitle("High-severity message flagged")
                .setContentText(title)
                .setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .build();
        notifications.notify(group, 1, alert);
    }
}
