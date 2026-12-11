package com.profilkesim.pro;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Person;
import android.media.AudioAttributes;
import android.net.Uri;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.webkit.CookieManager;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;

public final class ChatNotifications extends FirebaseMessagingService {
    static final String OPEN_CHAT = "com.profilkesim.pro.OPEN_CHAT";
    static final String PEER = "chat_peer";
    static final String CALL = "chat_call";
    static final String TARGET = "chat_target";
    static final String ANSWER = "chat_answer";
    static final String CALL_EXPIRES = "chat_call_expires";
    static final String CALL_NOTICE = "chat_call_notice";
    static final String CALLER_PROFILE = "chat_caller_profile";
    static final String CALLER_NAME = "chat_caller_name";
    static final String CALLER_COMPANY = "chat_caller_company";
    private static final String MESSAGES = "company_chat_messages";
    private static final String CALLS = "company_chat_calls";
    private static final String CALL_MUSIC = "company_chat_call_music";
    private static final java.util.Set<String> FAST_NOTICE_KINDS = new java.util.HashSet<>(java.util.Arrays.asList(
            "message", "mention", "reply", "general_call", "friend_request", "friend_accepted", "company_owner"));
    private static final String API = BuildConfig.ACCESS_ORIGIN + "/api/chat";
    private static final ExecutorService REGISTRATION = Executors.newSingleThreadExecutor();
    private static final Object LOCK = new Object();

    private static SharedPreferences settings(Context context) {
        return context.getSharedPreferences("company_chat_notifications", Context.MODE_PRIVATE);
    }

    static boolean permitted(Context context) {
        return Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    static void openFullScreenSettings(android.app.Activity activity) {
        if (Build.VERSION.SDK_INT >= 34) {
            Intent settings = new Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:" + activity.getPackageName()));
            try {
                activity.startActivity(settings);
                return;
            } catch (android.content.ActivityNotFoundException ignored) { }
        }
        activity.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + activity.getPackageName())));
    }

    static void promptForFullScreen(android.app.Activity activity) {
        if (!permitted(activity)) return;
        NotificationManager manager = activity.getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            String channelId = prepareCallChannel(activity, manager);
            NotificationChannel channel = manager.getNotificationChannel(channelId);
            if (channel != null && (channel.getImportance() < NotificationManager.IMPORTANCE_HIGH || channel.getSound() == null)) {
                SharedPreferences prefs = settings(activity);
                long now = System.currentTimeMillis();
                if (now - prefs.getLong("callChannelPromptAt", 0) >= 300_000) {
                    prefs.edit().putLong("callChannelPromptAt", now).apply();
                    new android.app.AlertDialog.Builder(activity).setTitle("Yüksek öncelikli aramalar")
                            .setMessage("Gelen aramalar için sesli ve yüksek öncelikli bildirimleri etkinleştir.")
                            .setPositiveButton("Ayarları aç", (dialog, button) -> activity.startActivity(new Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, activity.getPackageName())
                                    .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, channelId)))
                            .setNegativeButton("Daha sonra", null).show();
                }
                return;
            }
        }
        if (Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()) return;
        SharedPreferences preferences = settings(activity);
        if (preferences.getLong("fullScreenPromptAt", 0) > System.currentTimeMillis() - 300_000) return;
        preferences.edit().putLong("fullScreenPromptAt", System.currentTimeMillis()).apply();
        new android.app.AlertDialog.Builder(activity).setTitle("Tam ekran aramalar")
                .setMessage("OptiProfil aramalarının kilit ekranında açılması için Android ayarlarında tam ekran aramalarına izin ver.")
                .setPositiveButton("Ayarları aç", (dialog, button) -> openFullScreenSettings(activity))
                .setNegativeButton("Daha sonra", null).show();
    }

    static void bind(Context context, String account) {
        Context app = context.getApplicationContext();
        SharedPreferences preferences = settings(app);
        String next = account == null ? "" : account;
        synchronized (LOCK) {
            if (!next.equals(preferences.getString("account", ""))) {
                boolean explained = preferences.getBoolean("fullScreenExplained", false);
                preferences.edit().clear().putBoolean("fullScreenExplained", explained).putString("account", next)
                        .putLong("baseline", System.currentTimeMillis()).putLong("cursor", System.currentTimeMillis()).apply();
                NotificationManager notifications = app.getSystemService(NotificationManager.class);
                if (Build.VERSION.SDK_INT >= 23) {
                    for (android.service.notification.StatusBarNotification active : notifications.getActiveNotifications()) {
                        if ("company-chat".equals(active.getTag())) notifications.cancel(active.getTag(), active.getId());
                    }
                }
            }
            long now = System.currentTimeMillis();
            long previous = preferences.getLong("registration", 0);
            if (FirebaseApp.getApps(app).isEmpty()) return;
            FirebaseMessaging messaging = FirebaseMessaging.getInstance();
            boolean receive = !next.isEmpty() && permitted(app);
            if (messaging.isAutoInitEnabled() != receive) messaging.setAutoInitEnabled(receive);
            if (!receive || now - previous < (preferences.getString("profile", "").isEmpty() ? 5_000 : 60_000)) return;
            preferences.edit().putLong("registration", now).apply();
        }
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> register(app, next, token))
                .addOnFailureListener(error -> {
                    preferences.edit().remove("registration").apply();
                    android.util.Log.w("ChatPush", "FCM token unavailable", error);
                });
    }

    private static HttpsURLConnection connection(String endpoint, String cookie) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(endpoint).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(6500);
        connection.setReadTimeout(8000);
        connection.setRequestProperty("Cookie", cookie);
        return connection;
    }

    private static void register(Context context, String account, String token) {
        REGISTRATION.execute(() -> {
            SharedPreferences preferences = settings(context);
            if (!account.equals(preferences.getString("account", "")) || account.isEmpty() || !permitted(context)) return;
            HttpsURLConnection connection = null;
            try {
                if (token.equals(preferences.getString("token", ""))
                        && !preferences.getString("profile", "").isEmpty()
                        && System.currentTimeMillis() - preferences.getLong("registered", 0) < 300_000) return;
                String cookies = CookieManager.getInstance().getCookie(API);
                if (cookies == null || cookies.isEmpty()) {
                    preferences.edit().remove("registration").apply();
                    android.util.Log.w("ChatPush", "Session cookie unavailable");
                    return;
                }
                connection = connection(API, cookies);
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setRequestProperty("Origin", BuildConfig.ACCESS_ORIGIN);
                connection.setRequestProperty("X-ProfilX-Account", account);
                connection.setRequestProperty("Content-Type", "application/json");
                byte[] value = new JSONObject().put("action", "push_token").put("token", token).toString()
                        .getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(value.length);
                try (OutputStream stream = connection.getOutputStream()) { stream.write(value); }
                int status = connection.getResponseCode();
                if (status == 200) {
                    String profileId = readJson(connection, 4096).optString("profile_id");
                    if (!profileId.matches("[0-9a-f]{32}")) {
                        preferences.edit().remove("registration").remove("registered").apply();
                        android.util.Log.w("ChatPush", "Registration response missing profile");
                        return;
                    }
                    synchronized (LOCK) {
                        if (account.equals(preferences.getString("account", ""))) {
                            SharedPreferences.Editor edit = preferences.edit().putString("token", token)
                                    .putLong("registered", System.currentTimeMillis());
                            if (profileId.matches("[0-9a-f]{32}")) edit.putString("profile", profileId);
                            edit.apply();
                        }
                    }
                } else {
                    preferences.edit().remove("registration").apply();
                    android.util.Log.w("ChatPush", "Registration HTTP " + status);
                }
            } catch (Exception error) {
                preferences.edit().remove("registration").apply();
                android.util.Log.w("ChatPush", "Registration failed", error);
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    @Override public void onNewToken(String token) {
        register(getApplicationContext(), settings(this).getString("account", ""), token);
    }

    @Override public void onMessageReceived(RemoteMessage message) {
        String event = message.getData().get("event");
        if ("chat".equals(message.getData().get("type")) && event != null && event.matches("[0-9a-f]{32}")) {
            if ("1".equals(message.getData().get("call_closed"))) {
                String recipient = message.getData().get("recipient");
                synchronized (LOCK) {
                    SharedPreferences preferences = settings(this);
                    if (recipient != null && recipient.equals(preferences.getString("profile", ""))) {
                        LinkedHashSet<String> seen = seenNotices(preferences);
                        seen.add(event);
                        saveSeenNotices(preferences.edit(), seen);
                        cancelCallNotice(this, event.hashCode());
                        IncomingChatCall.dismissFor(message.getData().get("call"));
                    }
                }
                return;
            }
            if (!deliverImmediately(message.getData(), event)
                    && !check(this, settings(this).getString("account", ""), event)) {
                FeedbackNotifications.retryChat(this);
            }
        }
    }

    private boolean deliverImmediately(java.util.Map<String, String> data, String event) {
        String recipient = data.get("recipient");
        if (recipient == null || !recipient.matches("[0-9a-f]{32}") || !permitted(this)) return false;
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 24 && !manager.areNotificationsEnabled()) return false;
        synchronized (LOCK) {
            SharedPreferences preferences = settings(this);
            String account = preferences.getString("account", "");
            if (account.isEmpty() || !recipient.equals(preferences.getString("profile", ""))) return false;
            try {
                JSONObject row = new JSONObject().put("id", event);
                String call = data.get("call");
                long now = System.currentTimeMillis();
                if (call != null) {
                    String deadline = data.get("expires");
                    if (!call.matches("[0-9a-f]{32}") || deadline == null || !deadline.matches("[0-9]{13}")) return false;
                    long expires = Long.parseLong(deadline);
                    if (expires <= now || expires - now > 120_000) return false;
                    row.put("created", now).put("kind", "call").put("ringing", true)
                            .put("call_id", call).put("expires", expires);
                    String caller = data.get("caller");
                    if (caller != null && caller.matches("[0-9a-f]{32}")) {
                        row.put("peer", caller).put("first_name", data.get("caller_name"))
                                .put("company", data.get("caller_company"));
                    }
                } else {
                    String kind = data.get("kind");
                    String created = data.get("created");
                    if (!FAST_NOTICE_KINDS.contains(kind) || created == null || !created.matches("[0-9]{13}")) {
                        return false;
                    }
                    String peer = data.get("peer");
                    if (peer != null && peer.matches("(group:)?[0-9a-f]{32}")) row.put("peer", peer);
                    row.put("kind", kind).put("created", Long.parseLong(created))
                            .put("content_kind", data.get("content_kind"));
                    if (data.get("sender_name") != null) {
                        row.put("first_name", data.get("sender_name")).put("company", data.get("sender_company"))
                                .put("preview", data.get("preview"));
                    }
                    if ("friend_request".equals(kind) || "friend_accepted".equals(kind) || "company_owner".equals(kind)) {
                        row.put("target", "people");
                    }
                }
                deliver(this, preferences, account, new JSONArray().put(row), false);
                return true;
            } catch (Exception ignored) {
                return false;
            }
        }
    }

    private static JSONObject readJson(HttpsURLConnection connection, int limit) throws Exception {
        try (InputStream input = connection.getInputStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int size;
            while ((size = input.read(buffer)) != -1) {
                if (bytes.size() + size > limit) throw new IOException("Response too large");
                bytes.write(buffer, 0, size);
            }
            return new JSONObject(bytes.toString("UTF-8"));
        }
    }

    static boolean check(Context context, String account, String event) {
        if (account.isEmpty() || BuildConfig.ACCESS_ORIGIN.isEmpty() || !permitted(context)) return false;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 24 && !manager.areNotificationsEnabled()) return false;
        SharedPreferences preferences = settings(context);
        if (!account.equals(preferences.getString("account", ""))) return false;
        long cursor = preferences.getLong("cursor", System.currentTimeMillis());
        String endpoint = API + "?view=notices&" + (event == null ? "since=" + cursor : "event=" + event);
        HttpsURLConnection connection = null;
        try {
            String cookies = CookieManager.getInstance().getCookie(API);
            if (cookies == null || cookies.isEmpty()) return false;
            connection = connection(endpoint, cookies);
            if (connection.getResponseCode() != 200 || !account.equals(connection.getHeaderField("X-ProfilX-Account"))) return false;
            JSONArray entries = readJson(connection, 128 * 1024).getJSONArray("entries");
            deliver(context, preferences, account, entries, event == null);
            return true;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static void cancelCallNotice(Context context, int id) {
        context.getSystemService(NotificationManager.class).cancel("company-chat", id);
    }

    static android.graphics.Bitmap loadCallerAvatar(String caller) {
        if (caller == null || !caller.matches("[0-9a-f]{32}")) return null;
        String endpoint = BuildConfig.ACCESS_ORIGIN + "/chat/avatar/" + caller;
        HttpsURLConnection request = null;
        try {
            String cookies = CookieManager.getInstance().getCookie(endpoint);
            if (cookies == null || cookies.isEmpty()) return null;
            request = connection(endpoint, cookies);
            request.setConnectTimeout(3000);
            request.setReadTimeout(3000);
            if (request.getResponseCode() != 200) return null;
            try (InputStream photo = request.getInputStream()) {
                return android.graphics.BitmapFactory.decodeStream(photo);
            }
        } catch (IOException | RuntimeException error) {
            return null;
        } finally {
            if (request != null) request.disconnect();
        }
    }

    static Intent callAction(Context context, String callId) {
        return new Intent(context, MainActivity.class).putExtra(OPEN_CHAT, true)
                .putExtra(CALL, callId).putExtra(ANSWER, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    static void decline(Context context, String callId, Runnable finished) {
        if (callId == null || !callId.matches("[0-9a-f]{32}")) {
            finished.run();
            return;
        }
        REGISTRATION.execute(() -> {
            HttpsURLConnection connection = null;
            try {
                String cookies = CookieManager.getInstance().getCookie(API);
                if (cookies == null || cookies.isEmpty()) return;
                connection = connection(API, cookies);
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Origin", BuildConfig.ACCESS_ORIGIN);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setDoOutput(true);
                byte[] data = new JSONObject().put("action", "call_decline").put("id", callId).toString()
                        .getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(data.length);
                try (OutputStream stream = connection.getOutputStream()) { stream.write(data); }
                connection.getResponseCode();
            } catch (Exception ignored) {
            } finally {
                if (connection != null) connection.disconnect();
                finished.run();
            }
        });
    }

    private static Uri callRingtone(Context context) {
        return Uri.parse("android.resource://" + context.getPackageName() + "/raw/workshop_track");
    }

    private static String prepareCallChannel(Context context, NotificationManager manager) {
        if (Build.VERSION.SDK_INT < 26) return CALL_MUSIC;
        NotificationChannel previous = manager.getNotificationChannel(CALLS);
        if (previous != null && (previous.getImportance() < NotificationManager.IMPORTANCE_HIGH
                || previous.getSound() == null)) return CALLS;
        NotificationChannel channel = new NotificationChannel(
                CALL_MUSIC, "OptiProfil gelen arama zili", NotificationManager.IMPORTANCE_HIGH);
        channel.setSound(callRingtone(context), new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build());
        channel.enableVibration(true);
        manager.createNotificationChannel(channel);
        return CALL_MUSIC;
    }

    private static LinkedHashSet<String> seenNotices(SharedPreferences preferences) {
        return new LinkedHashSet<>(java.util.Arrays.asList(preferences.getString("seen", "").split(",")));
    }

    private static void saveSeenNotices(SharedPreferences.Editor edit, LinkedHashSet<String> seen) {
        while (seen.size() > 220) seen.remove(seen.iterator().next());
        edit.putString("seen", android.text.TextUtils.join(",", seen)).apply();
    }

    private static void deliver(Context context, SharedPreferences preferences, String account, JSONArray entries, boolean batch) {
        synchronized (LOCK) {
            if (!account.equals(preferences.getString("account", ""))) return;
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            String messageChannel = ProfilXNotificationSound.channel(
                    context, MESSAGES, "Canlı Sohbet", NotificationManager.IMPORTANCE_DEFAULT);
            String callChannel = prepareCallChannel(context, manager);
            LinkedHashSet<String> seen = seenNotices(preferences);
            long cursor = preferences.getLong("cursor", 0);
            for (int index = 0; index < entries.length(); index++) {
                JSONObject row = entries.optJSONObject(index);
                if (row == null) continue;
                long created = row.optLong("created");
                String id = row.optString("id");
                if (!id.matches("[0-9a-f]{32}") || created < preferences.getLong("baseline", 0)
                        || (batch && created < cursor)) continue;
                if (batch) cursor = Math.max(cursor, created);
                if (!seen.add(id)) continue;
                String kind = row.optString("kind");
                boolean call = "call".equals(kind);
                boolean ringing = call && row.optBoolean("ringing");
                String source = row.has("company") ? row.optString("company") + " · " + row.optString("first_name")
                        : "OptiProfil Canlı Sohbet";
                String title;
                switch (kind) {
                    case "call": title = ringing ? "Gelen arama" : "Cevapsız arama"; break;
                    case "general_call": title = "Grup araması"; break;
                    case "mention": title = "Bir kişi sizden bahsetti"; break;
                    case "reply": title = "Mesajınıza yanıt geldi"; break;
                    case "friend_request": title = "Yeni arkadaşlık isteği"; break;
                    case "friend_accepted": title = "Arkadaşlık isteğiniz kabul edildi"; break;
                    case "company_owner": title = "Firma Sahibi rozeti verildi"; break;
                    case "message":
                        switch (row.optString("content_kind")) {
                            case "audio": title = "Yeni ses kaydı"; break;
                            case "image": title = "Yeni fotoğraf"; break;
                            case "document": title = "Yeni belge"; break;
                            case "link": title = "Yeni bağlantı"; break;
                            default: title = "Yeni sohbet mesajı";
                        }
                        break;
                    default: continue;
                }
                boolean message = "message".equals(kind) || "reply".equals(kind) || "mention".equals(kind);
                String preview = row.optString("preview").trim();
                String sender = row.optString("first_name").trim();
                if (message) {
                    source = preview.isEmpty() ? title : preview;
                    title = sender.isEmpty() ? "ProfilX" : "ProfilX · " + sender;
                }
                int number = id.hashCode();
                Intent route = new Intent(context, MainActivity.class).putExtra(OPEN_CHAT, true)
                        .putExtra(PEER, row.optString("peer")).putExtra(CALL, ringing ? row.optString("call_id") : "")
                        .putExtra(TARGET, row.optString("target"))
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                PendingIntent open = PendingIntent.getActivity(context, number, route,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                Notification.Builder notice = Build.VERSION.SDK_INT >= 26
                        ? new Notification.Builder(context, ringing ? callChannel : messageChannel) : new Notification.Builder(context);
                notice.setSmallIcon(android.R.drawable.stat_notify_chat).setContentTitle(title).setContentText(source)
                        .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(open)
                        .setPriority(ringing ? Notification.PRIORITY_HIGH : Notification.PRIORITY_DEFAULT);
                if (!ringing && Build.VERSION.SDK_INT < 26) notice.setSound(ProfilXNotificationSound.tone(context));
                if (message) notice.setStyle(new Notification.BigTextStyle().bigText(source));
                if (ringing) {
                    String callId = row.optString("call_id");
                    if (!callId.matches("[0-9a-f]{32}")) continue;
                    long expires = row.optLong("expires", System.currentTimeMillis() + 45_000);
                    if (expires <= System.currentTimeMillis()) continue;
                    int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
                    Intent answer = callAction(context, callId).putExtra(CALL_NOTICE, number)
                            .putExtra(CALL_EXPIRES, expires).setAction("com.profilkesim.pro.ANSWER_CALL");
                    PendingIntent accept = PendingIntent.getActivity(context, number, answer, flags);
                    Intent decline = new Intent(context, IncomingChatCall.DeclineReceiver.class)
                            .putExtra(CALL, callId).putExtra(CALL_NOTICE, number).putExtra(CALL_EXPIRES, expires);
                    PendingIntent reject = PendingIntent.getBroadcast(context, number, decline, flags);
                    String caller = row.optString("first_name");
                    String company = row.optString("company");
                    Intent screen = new Intent(context, IncomingChatCall.class).putExtra(CALL, callId)
                            .putExtra(CALL_NOTICE, number).putExtra(CALL_EXPIRES, expires)
                            .putExtra(CALLER_PROFILE, row.optString("peer")).putExtra(CALLER_NAME, caller)
                            .putExtra(CALLER_COMPANY, company);
                    if (caller.isEmpty()) caller = "ProfilX";
                    notice.setContentTitle(caller + " · ProfilX").setContentText("Gelen arama");
                    PendingIntent fullScreen = PendingIntent.getActivity(context, number, screen, flags);
                    notice.setContentIntent(fullScreen).setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_CALL)
                            .setOngoing(true).setAutoCancel(false);
                    if (Build.VERSION.SDK_INT >= 26) {
                        notice.setTimeoutAfter(Math.max(1L, expires - System.currentTimeMillis()));
                    } else {
                        notice.setSound(callRingtone(context)).setDefaults(Notification.DEFAULT_VIBRATE);
                    }
                    if (Build.VERSION.SDK_INT >= 31) {
                        notice.setStyle(Notification.CallStyle.forIncomingCall(
                                new Person.Builder().setName(caller).setImportant(true).build(), reject, accept));
                    } else {
                        notice.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Reddet", reject);
                        notice.addAction(android.R.drawable.ic_menu_call, "Kabul et", accept);
                    }
                    if (Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()) {
                        notice.setFullScreenIntent(fullScreen, true);
                    }
                }
                Notification notification = notice.build();
                if (ringing) notification.flags |= Notification.FLAG_INSISTENT;
                manager.notify("company-chat", number, notification);
            }
            saveSeenNotices(preferences.edit().putLong("cursor", cursor), seen);
        }
    }
}
