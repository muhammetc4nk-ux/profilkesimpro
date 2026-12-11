package com.profilkesim.pro;

import android.Manifest;
import android.app.Notification;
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
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

public final class FeedbackNotifications extends JobService {
 static final String OPEN_FEEDBACK = "com.profilkesim.pro.OPEN_FEEDBACK";
 private static final String CHANNEL = "customer_feedback";
 private static final int PERIODIC_JOB = 24401;
 private static final int QUICK_JOB = 24402;
 private static final int CHAT_RETRY_JOB = 24405;
 private static final int NOTICE = 24403;
 static final int PERMISSION_REQUEST = 24404;
 private static final long FIFTEEN_MINUTES = 15 * 60 * 1000L;
 private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
 private final Handler main = new Handler(Looper.getMainLooper());
 private final Map<Integer, Attempt> running = new java.util.HashMap<>();

 static void bind(android.app.Activity activity, String account) {
  ChatNotifications.bind(activity, account);
  SharedPreferences preferences = preferences(activity);
  JobScheduler jobs = activity.getSystemService(JobScheduler.class);
  NotificationManager notices = activity.getSystemService(NotificationManager.class);
  String previous = preferences.getString("account", "");
  String next = account == null ? "" : account;
  if (!next.equals(previous)) {
   preferences.edit().putString("account", next).remove("lastAttempt").remove("latest").remove("tokens").apply();
   jobs.cancel(PERIODIC_JOB);
   jobs.cancel(QUICK_JOB);
   jobs.cancel(CHAT_RETRY_JOB);
   notices.cancel(NOTICE);
  }
  if (next.isEmpty() || BuildConfig.ACCESS_ORIGIN.isEmpty()) return;
  requestPermission(activity);
  new Handler(Looper.getMainLooper()).postDelayed(() -> {
   if (next.equals(preferences(activity).getString("account", ""))) ChatNotifications.bind(activity, next);
  }, 3000);
  ComponentName service = new ComponentName(activity, FeedbackNotifications.class);
  if (!hasJob(jobs, PERIODIC_JOB)) {
   jobs.schedule(new JobInfo.Builder(PERIODIC_JOB, service)
    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(FIFTEEN_MINUTES).setPersisted(true).build());
  }
  long last = preferences.getLong("lastAttempt", 0);
  long now = System.currentTimeMillis();
  if ((last > now || now - last >= 60000L) && !hasJob(jobs, QUICK_JOB)) {
   jobs.schedule(new JobInfo.Builder(QUICK_JOB, service).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
  }
 }

 static void requestPermission(android.app.Activity activity) {
  SharedPreferences state = preferences(activity);
  if (Build.VERSION.SDK_INT >= 33 && !ChatNotifications.permitted(activity)
      && !state.getBoolean("permissionAsked", false)) {
   state.edit().putBoolean("permissionAsked", true).apply();
   activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PERMISSION_REQUEST);
  }
 }

 static void retryChat(Context context) {
  JobScheduler jobs = context.getSystemService(JobScheduler.class);
  if (!hasJob(jobs, CHAT_RETRY_JOB)) {
   jobs.schedule(new JobInfo.Builder(CHAT_RETRY_JOB, new ComponentName(context, FeedbackNotifications.class))
    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(2000).build());
  }
 }

 private static boolean hasJob(JobScheduler jobs, int id) {
  for (JobInfo job : jobs.getAllPendingJobs()) if (job.getId() == id) return true;
  return false;
 }

 private static SharedPreferences preferences(Context context) {
  return context.getSharedPreferences("customer_feedback_delivery", MODE_PRIVATE);
 }

 @Override public boolean onStartJob(JobParameters params) {
  SharedPreferences settings = preferences(this);
  String account = settings.getString("account", "");
  NotificationManager notices = getSystemService(NotificationManager.class);
  if (account.isEmpty() || BuildConfig.ACCESS_ORIGIN.isEmpty() || (Build.VERSION.SDK_INT >= 24 && !notices.areNotificationsEnabled())
      || (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)) return false;
  String channel = feedbackChannel();
  boolean feedbackEnabled = Build.VERSION.SDK_INT < 26
   || notices.getNotificationChannel(channel).getImportance() != NotificationManager.IMPORTANCE_NONE;
  for (int job : running.keySet()) if (job != params.getJobId()) return false;
  long latest = settings.getLong("latest", 0);
  String endpoint = BuildConfig.ACCESS_ORIGIN + "/api/android-feedback?since=" + latest;
  String cookies = CookieManager.getInstance().getCookie(endpoint);
  if (cookies == null || cookies.isEmpty()) return false;
  settings.edit().putLong("lastAttempt", System.currentTimeMillis()).apply();
  Attempt attempt = new Attempt();
  running.put(params.getJobId(), attempt);
  attempt.task = NETWORK.submit(() -> {
   try {
    ChatNotifications.bind(this, account);
    ChatNotifications.check(this, account, null);
    Response response = feedbackEnabled ? fetch(endpoint, cookies, account) : null;
    main.post(() -> finish(params, attempt, account, endpoint, response, false));
   } catch (Exception error) {
    main.post(() -> finish(params, attempt, account, endpoint, null, params.getJobId() == PERIODIC_JOB));
   }
  });
  return true;
 }

 @Override public boolean onStopJob(JobParameters params) {
  Attempt attempt = running.remove(params.getJobId());
  if (attempt != null) attempt.task.cancel(true);
  return params.getJobId() == PERIODIC_JOB;
 }

 private static Response fetch(String endpoint, String cookies, String account) throws Exception {
  HttpsURLConnection connection = (HttpsURLConnection) new URL(endpoint).openConnection();
  try {
   connection.setInstanceFollowRedirects(false);
   connection.setConnectTimeout(10000);
   connection.setReadTimeout(35000);
   connection.setUseCaches(false);
   connection.setRequestProperty("Cookie", cookies);
   int code = connection.getResponseCode();
   if (code == 401) return null;
   if (code != 200) throw new IOException("Could not check project feedback");
   if (!account.equals(connection.getHeaderField("X-ProfilX-Account"))) return null;
   List<String> updates = new ArrayList<>();
   for (Map.Entry<String, List<String>> header : connection.getHeaderFields().entrySet()) {
    if ("Set-Cookie".equalsIgnoreCase(header.getKey())) updates.addAll(header.getValue());
   }
   try (InputStream input = connection.getInputStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
    byte[] buffer = new byte[4096];
    for (int read; (read = input.read(buffer)) != -1;) {
     if (bytes.size() + read > 128 * 1024) throw new IOException("Feedback response too large");
     bytes.write(buffer, 0, read);
    }
    JSONArray entries = new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8)).getJSONArray("entries");
    return new Response(entries, updates);
   }
  } finally {
   connection.disconnect();
  }
 }

 private void finish(JobParameters params, Attempt attempt, String account, String endpoint, Response response, boolean retry) {
  if (running.get(params.getJobId()) != attempt) return;
  running.remove(params.getJobId());
  SharedPreferences settings = preferences(this);
  if (response != null && account.equals(settings.getString("account", ""))) {
   if (!response.cookies.isEmpty()) {
    CookieManager jar = CookieManager.getInstance();
    for (String cookie : response.cookies) jar.setCookie(endpoint, cookie);
    jar.flush();
   }
   try { deliver(response.entries, settings); } catch (RuntimeException ignored) {}
  }
  jobFinished(params, retry);
 }

 private String feedbackChannel() {
  return ProfilXNotificationSound.channel(this, CHANNEL, "Müşteri geri bildirimleri", NotificationManager.IMPORTANCE_HIGH);
 }

 private void deliver(JSONArray entries, SharedPreferences settings) {
  long latest = settings.getLong("latest", 0), newest = latest;
  Set<String> seen = settings.getStringSet("tokens", new HashSet<>());
  Set<String> atNewest = new HashSet<>(seen);
  List<String> messages = new ArrayList<>();
  for (int i = 0; i < entries.length(); i++) {
   JSONObject row = entries.optJSONObject(i);
   if (row == null) continue;
   long date = row.optLong("created", 0);
   String token = row.optString("token"), decision = row.optString("decision");
   if (date < latest || !token.matches("[A-Za-z0-9_-]{32}") || !(decision.equals("approved") || decision.equals("changes"))) continue;
   if (date > newest) { newest = date; atNewest.clear(); }
   if (date == newest) atNewest.add(token);
   if (date > latest || !seen.contains(token)) {
    messages.add(row.optString("title", "Proje") + (decision.equals("approved") ? " · Onaylandı" : " · Değişiklik istendi"));
   }
  }
  if (messages.isEmpty()) return;
  Intent route = new Intent(this, MainActivity.class).putExtra(OPEN_FEEDBACK, true)
   .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
  PendingIntent open = PendingIntent.getActivity(this, NOTICE, route, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
  Notification.Builder notice = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, feedbackChannel()) : new Notification.Builder(this);
  notice.setSmallIcon(android.R.drawable.stat_notify_chat)
   .setContentTitle(messages.size() == 1 ? "Müşteri geri bildirimi" : messages.size() + " yeni müşteri geri bildirimi")
   .setContentText(messages.get(0)).setVisibility(Notification.VISIBILITY_PRIVATE)
   .setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_LIGHTS | Notification.DEFAULT_VIBRATE)
   .setAutoCancel(true).setContentIntent(open);
  if (Build.VERSION.SDK_INT < 26) notice.setSound(ProfilXNotificationSound.tone(this));
  if (messages.size() > 1) {
   Notification.InboxStyle style = new Notification.InboxStyle();
   for (String message : messages.subList(0, Math.min(messages.size(), 5))) style.addLine(message);
   notice.setStyle(style);
  }
  getSystemService(NotificationManager.class).notify(NOTICE, notice.build());
  settings.edit().putLong("latest", newest).putStringSet("tokens", atNewest).apply();
 }

 private static final class Attempt { Future<?> task; }

 private static final class Response {
  final JSONArray entries;
  final List<String> cookies;
  Response(JSONArray entries, List<String> cookies) { this.entries = entries; this.cookies = cookies; }
 }
}
