package com.profilkesim.pro;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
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
    private static final String MESSAGES = "company_chat_messages";
    private static final String CALLS = "company_chat_calls";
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

    static void bind(Context context, String account) {
        Context app = context.getApplicationContext();
        SharedPreferences preferences = settings(app);
        String next = account == null ? "" : account;
        synchronized (LOCK) {
            if (!next.equals(preferences.getString("account", ""))) {
                preferences.edit().clear().putString("account", next).putLong("baseline", System.currentTimeMillis())
                        .putLong("cursor", System.currentTimeMillis()).apply();
                NotificationManager notifications = app.getSystemService(NotificationManager.class);
                if (Build.VERSION.SDK_INT >= 23) {
                    for (android.service.notification.StatusBarNotification active : notifications.getActiveNotifications()) {
                        if ("company-chat".equals(active.getTag())) notifications.cancel(active.getTag(), active.getId());
                    }
                }
            }
            long now = System.currentTimeMillis();
            long previous = preferences.getLong("registration", 0);
            if (next.isEmpty() || !permitted(app) || FirebaseApp.getApps(app).isEmpty()
                    || now - previous < 60_000) return;
            preferences.edit().putLong("registration", now).apply();
        }
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> register(app, next, token));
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
                        && System.currentTimeMillis() - preferences.getLong("registered", 0) < 86_400_000) return;
                String cookies = CookieManager.getInstance().getCookie(API);
                if (cookies == null || cookies.isEmpty()) return;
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
                if (connection.getResponseCode() == 200 && account.equals(preferences.getString("account", ""))) {
                    preferences.edit().putString("token", token).putLong("registered", System.currentTimeMillis()).apply();
                }
            } catch (Exception ignored) {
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
            if (!check(this, settings(this).getString("account", ""), event)) {
                FeedbackNotifications.retryChat(this);
            }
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
            JSONArray entries;
            try (InputStream input = connection.getInputStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int size;
                while ((size = input.read(buffer)) != -1) {
                    if (bytes.size() + size > 128 * 1024) throw new IOException("Response too large");
                    bytes.write(buffer, 0, size);
                }
                entries = new JSONObject(bytes.toString("UTF-8")).getJSONArray("entries");
            }
            deliver(context, preferences, account, entries, event == null);
            return true;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void deliver(Context context, SharedPreferences preferences, String account, JSONArray entries, boolean batch) {
        synchronized (LOCK) {
            if (!account.equals(preferences.getString("account", ""))) return;
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(new NotificationChannel(MESSAGES, "Canlı Sohbet", NotificationManager.IMPORTANCE_DEFAULT));
                manager.createNotificationChannel(new NotificationChannel(CALLS, "Canlı Sohbet aramaları", NotificationManager.IMPORTANCE_HIGH));
            }
            LinkedHashSet<String> seen = new LinkedHashSet<>(java.util.Arrays.asList(
                    preferences.getString("seen", "").split(",")));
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
                String source = row.optString("company") + " · " + row.optString("first_name");
                String title;
                switch (kind) {
                    case "call": title = ringing ? "Gelen sesli arama" : "Cevapsız arama"; break;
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
                int number = id.hashCode();
                Intent route = new Intent(context, MainActivity.class).putExtra(OPEN_CHAT, true)
                        .putExtra(PEER, row.optString("peer")).putExtra(CALL, ringing ? row.optString("call_id") : "")
                        .putExtra(TARGET, row.optString("target"))
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                PendingIntent open = PendingIntent.getActivity(context, number, route,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                Notification.Builder notice = Build.VERSION.SDK_INT >= 26
                        ? new Notification.Builder(context, ringing ? CALLS : MESSAGES) : new Notification.Builder(context);
                notice.setSmallIcon(android.R.drawable.stat_notify_chat).setContentTitle(title).setContentText(source)
                        .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(open)
                        .setPriority(ringing ? Notification.PRIORITY_HIGH : Notification.PRIORITY_DEFAULT);
                if (ringing) {
                    notice.setCategory(Notification.CATEGORY_CALL).setDefaults(Notification.DEFAULT_ALL);
                    if (Build.VERSION.SDK_INT >= 26) notice.setTimeoutAfter(45_000);
                }
                manager.notify("company-chat", number, notice.build());
            }
            while (seen.size() > 220) seen.remove(seen.iterator().next());
            preferences.edit().putLong("cursor", cursor).putString("seen", android.text.TextUtils.join(",", seen)).apply();
        }
    }
}
