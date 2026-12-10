package com.profilkesim.pro;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.UnaryOperator;
import javax.net.ssl.HttpsURLConnection;

final class HistorySync {
 private static final String ENDPOINT = BuildConfig.ACCESS_ORIGIN + "/api/android-history";
 private static final String RECORD = "r:", PENDING = "p:", VERSION = "v:", CURSOR = "cursor";
 private static final String LEGACY_OWNER = "_history_owner", LEGACY_DONE = "_history_migrated";
 private static final int ITEM_BYTES = 2 * 1024 * 1024, BATCH_BYTES = 3 * 1024 * 1024;
 private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();

 interface Listener { void changed(boolean recordsChanged); }

 private final Context context;
 private final Handler handler = new Handler(Looper.getMainLooper());
 private final Listener listener;
 private final Runnable sync = this::sync;
 private SharedPreferences records;
 private String account;
 private int generation;
 private boolean running;
 private String status = "Geçmişi görmek için giriş yapın.";

 HistorySync(Context context, Listener listener) {
  this.context = context;
  this.listener = listener;
 }

 String account() { return account; }
 String status() { return status; }

 void bind(String email) {
  if (java.util.Objects.equals(account, email)) return;
  generation++;
  account = email;
  handler.removeCallbacks(sync);
  records = email == null ? null : context.getSharedPreferences("operation_history_" + accountKey(email), Context.MODE_PRIVATE);
  status = email == null ? "Geçmişi görmek için giriş yapın." : "Hesap geçmişi yükleniyor…";
  listener.changed(true);
  if (records != null) schedule(0);
 }

 void close() {
  generation++;
  account = null;
  records = null;
  handler.removeCallbacks(sync);
 }

 Map<String, String> entries() {
  Map<String, String> entries = new HashMap<>();
  if (records == null) return entries;
  for (Map.Entry<String, ?> row : records.getAll().entrySet()) {
   if (row.getKey().startsWith(RECORD) && row.getValue() instanceof String) {
    entries.put(row.getKey().substring(RECORD.length()), (String) row.getValue());
   }
  }
  return entries;
 }

 boolean save(OperationHistory entry) {
  if (records == null) return false;
  put(records.edit(), entry.id, entry.encode()).apply();
  queued();
  return true;
 }

 void saveAll(List<OperationHistory> entries) {
  if (records == null) return;
  SharedPreferences.Editor edit = records.edit();
  for (OperationHistory entry : entries) put(edit, entry.id, entry.encode());
  edit.apply();
  queued();
 }

 void delete(String id) {
  if (records == null) return;
  put(records.edit(), id, null).apply();
  queued();
 }

 private static final String CLEAR = "_clear_history";

 void deleteAll() {
  if (records == null) return;
  SharedPreferences.Editor edit = records.edit();
  for (String key : records.getAll().keySet()) {
   if (key.startsWith(RECORD) || key.startsWith(PENDING)) edit.remove(key);
  }
  edit.putString(CLEAR, UUID.randomUUID().toString()).apply();
  queued();
 }

 private static SharedPreferences.Editor put(SharedPreferences.Editor edit, String id, String entry) {
  if (entry == null) edit.remove(RECORD + id);
  else edit.putString(RECORD + id, entry);
  return edit.putString(PENDING + id, UUID.randomUUID().toString());
 }

 private void queued() {
  status = "Telefona kaydedildi. Bulut yedeği bekliyor.";
  listener.changed(false);
  schedule(1200);
 }

 private SharedPreferences legacy() {
  return context.getSharedPreferences("operation_history", Context.MODE_PRIVATE);
 }

 boolean canImportLegacy() {
  if (account == null || legacy().getBoolean(LEGACY_DONE, false)) return false;
  String owner = legacy().getString(LEGACY_OWNER, "");
  if (!owner.isEmpty() && !owner.equals(accountKey(account))) return false;
  for (Map.Entry<String, ?> row : legacy().getAll().entrySet()) {
   if (!row.getKey().startsWith("_") && row.getValue() instanceof String) return true;
  }
  return false;
 }

 int importLegacy(UnaryOperator<OperationHistory> named) {
  if (!canImportLegacy()) return 0;
  SharedPreferences old = legacy();
  if (!old.edit().putString(LEGACY_OWNER, accountKey(account)).commit()) return 0;
  SharedPreferences.Editor edit = records.edit();
  int imported = 0;
  for (Map.Entry<String, ?> row : old.getAll().entrySet()) {
   String id = row.getKey();
   if (id.startsWith("_") || !(row.getValue() instanceof String)) continue;
   try {
    String encoded = (String) row.getValue();
    OperationHistory entry = named.apply(OperationHistory.read(id, encoded));
    if (!records.contains(RECORD + id) && !records.contains(VERSION + id) && !records.contains(PENDING + id))
     put(edit, id, entry.encode());
    imported++;
   } catch (JSONException | RuntimeException ignored) {
    // Keep unreadable legacy records on the device.
   }
  }
  if (!edit.commit()) return 0;
  old.edit().putBoolean(LEGACY_DONE, true).apply();
  listener.changed(true);
  queued();
  return imported;
 }

 void request() { schedule(0); }

 private void schedule(long delay) {
  if (records == null || running) return;
  handler.removeCallbacks(sync);
  handler.postDelayed(sync, delay);
 }

 private static String accountKey(String email) {
  return UUID.nameUUIDFromBytes(email.getBytes(StandardCharsets.UTF_8)).toString();
 }

 private static final class Update {
  final String id, mutation, entry;
  final long version;

  Update(String id, String mutation, String entry, long version) {
   this.id = id;
   this.mutation = mutation;
   this.entry = entry;
   this.version = version;
  }

  JSONObject json() throws JSONException {
   return new JSONObject().put("id", id).put("mutation", mutation).put("base", version)
    .put("entry", entry == null ? JSONObject.NULL : entry);
  }
 }

 private static final class Batch {
  final Map<String, Update> updates = new HashMap<>();
  final byte[] body;
  final boolean skipped, more;
  final String clear;

  Batch(SharedPreferences records) throws JSONException {
   clear = records.getString(CLEAR, null);
   JSONArray changes = new JSONArray();
   List<String> ids = new ArrayList<>();
   for (String key : records.getAll().keySet()) {
    if (clear == null && key.startsWith(PENDING)) ids.add(key.substring(PENDING.length()));
   }
   ids.sort(java.util.Comparator.comparing((String id) -> records.contains(RECORD + id)).thenComparing(id -> id));
   int bytes = 128;
   boolean oversized = false, remaining = false;
   for (String id : ids) {
    String entry = records.getString(RECORD + id, null);
    Update update = new Update(id, records.getString(PENDING + id, ""), entry, records.getLong(VERSION + id, 0));
    JSONObject row = update.json();
    int weight = row.toString().getBytes(StandardCharsets.UTF_8).length + 1;
    if (entry != null && (entry.getBytes(StandardCharsets.UTF_8).length > ITEM_BYTES || weight + 128 > BATCH_BYTES)) {
     oversized = true;
     continue;
    }
    if (changes.length() >= 8 || bytes + weight > BATCH_BYTES) {
     remaining = true;
     continue;
    }
    bytes += weight;
    changes.put(row);
    updates.put(id, update);
   }
   skipped = oversized;
   more = remaining;
   JSONObject request = new JSONObject().put("cursor", records.getLong(CURSOR, 0)).put("changes", changes);
   if (clear != null) request.put("clear", clear);
   body = request.toString().getBytes(StandardCharsets.UTF_8);
  }
 }

 private void sync() {
  if (records == null || running || BuildConfig.ACCESS_ORIGIN.isEmpty()) return;
  final String email = account;
  final String cookie = CookieManager.getInstance().getCookie(ENDPOINT);
  if (cookie == null || cookie.isEmpty()) {
   failed("Yedekleme için oturum bekleniyor.", 30000);
   return;
  }
  final Batch batch;
  try {
   batch = new Batch(records);
  } catch (JSONException error) {
   failed("Yedekleme hazırlanamadı. Kayıtlar telefonda.", 60000);
   return;
  }
  final int request = generation;
  running = true;
  status = "Hesap geçmişi eşitleniyor…";
  listener.changed(false);
  NETWORK.execute(() -> {
   JSONObject response = null;
   String error = "Buluta ulaşılamadı. Yeni kayıtlar telefonda.";
   HttpsURLConnection connection = null;
   try {
    connection = (HttpsURLConnection) new URL(ENDPOINT).openConnection();
    connection.setInstanceFollowRedirects(false);
    connection.setConnectTimeout(10000);
    connection.setReadTimeout(75000);
    connection.setRequestMethod("POST");
    connection.setDoOutput(true);
    connection.setUseCaches(false);
    connection.setFixedLengthStreamingMode(batch.body.length);
    connection.setRequestProperty("Origin", BuildConfig.ACCESS_ORIGIN);
    connection.setRequestProperty("X-ProfilX-Account", email);
    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
    connection.setRequestProperty("Cookie", cookie);
    try (java.io.OutputStream output = connection.getOutputStream()) { output.write(batch.body); }
    int code = connection.getResponseCode();
    if (code == 200 && email.equals(connection.getHeaderField("X-ProfilX-Account"))) {
     try (InputStream input = connection.getInputStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[8192];
      for (int n; (n = input.read(buffer)) != -1;) {
       if (bytes.size() + n > 40 * 1024 * 1024) throw new IOException("History response too large");
       bytes.write(buffer, 0, n);
      }
      response = new JSONObject(bytes.toString("UTF-8"));
     }
    } else if (code == 401 || code == 403) {
     error = "Yedekleme için hesabınızın oturumu doğrulanmalı.";
    } else if (code == 429) {
     error = "Yedekleme sırası dolu. Kayıtlar telefonda bekliyor.";
    } else if (code == 404 || code == 503) {
     error = "Hesap yedeği şu anda kullanılamıyor. Kayıtlar telefonda.";
    }
   } catch (IOException | JSONException ignored) {
    // The pending edits remain available when the next connection succeeds.
   } finally {
    if (connection != null) connection.disconnect();
   }
   JSONObject result = response;
   String message = error;
   handler.post(() -> finish(request, batch, result, message));
  });
 }

 private void finish(int request, Batch batch, JSONObject result, String message) {
  running = false;
  if (request != generation || records == null) {
   schedule(0);
   return;
  }
  if (!java.util.Objects.equals(batch.clear, records.getString(CLEAR, null))) {
   schedule(0);
   return;
  }
  if (result == null) {
   failed(message, 60000);
   return;
  }
  try {
   boolean changed = apply(result, batch);
   boolean limited = result.optBoolean("limited");
   boolean pending = false;
   for (String key : records.getAll().keySet()) {
    if (key.startsWith(PENDING)) {
     pending = true;
     break;
    }
   }
   boolean more = result.getBoolean("more");
   if (limited) status = "Hesap yedeği kotası dolu. Bekleyen kayıtlar telefonda.";
   else if (batch.skipped && pending) status = "Büyük bir kayıt buluta sığmadı ve telefonda kaldı.";
   else if (pending || more) status = "Hesap geçmişi eşitleniyor…";
   else status = "Hesap yedeği güncel.";
   listener.changed(changed);
   if (more || pending && !limited && (!batch.skipped || !batch.updates.isEmpty() || batch.more)) schedule(250);
   else if (limited) schedule(60000);
  } catch (JSONException | RuntimeException error) {
   failed("Hesap yedeği okunamadı. Kayıtlar telefonda.", 60000);
  }
 }

 private boolean apply(JSONObject result, Batch batch) throws JSONException {
  SharedPreferences.Editor edit = records.edit();
  if (batch.clear != null) {
   if (!batch.clear.equals(result.optString("cleared"))) throw new JSONException("History clear not acknowledged");
   edit.remove(CLEAR);
  }
  Map<String, Long> versions = new HashMap<>();
  Set<String> settled = new HashSet<>();
  boolean changed = false;
  JSONArray acks = result.getJSONArray("acks");
  for (int i = 0; i < acks.length(); i++) {
   JSONObject ack = acks.getJSONObject(i);
   String id = ack.getString("id");
   Update update = batch.updates.get(id);
   if (update == null) continue;
   long version = ack.getLong("revision");
   versions.put(id, version);
   edit.putLong(VERSION + id, version);
   if (!update.mutation.equals(records.getString(PENDING + id, ""))) continue;
   if (!ack.getBoolean("ok")) {
    if (update.entry == null) continue;
    put(edit, UUID.randomUUID().toString(), update.entry);
    setRecord(edit, id, ack);
    changed = true;
   }
   edit.remove(PENDING + id);
   settled.add(id);
  }
  JSONArray entries = result.getJSONArray("entries");
  for (int i = 0; i < entries.length(); i++) {
   JSONObject entry = entries.getJSONObject(i);
   String id = entry.getString("id");
   if (records.contains(PENDING + id) && !settled.contains(id)) continue;
   long version = entry.getLong("revision"), known = versions.getOrDefault(id, records.getLong(VERSION + id, 0));
   if (version <= known) continue;
   setRecord(edit, id, entry);
   edit.putLong(VERSION + id, version);
   changed = true;
  }
  edit.putLong(CURSOR, result.getLong("cursor")).apply();
  return changed;
 }

 private static void setRecord(SharedPreferences.Editor edit, String id, JSONObject update) throws JSONException {
  if (update.isNull("entry")) edit.remove(RECORD + id);
  else edit.putString(RECORD + id, update.getString("entry"));
 }

 private void failed(String message, long retry) {
  status = message;
  listener.changed(false);
  schedule(retry);
 }
}
