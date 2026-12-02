package com.profilkesim.pro;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.AtomicFile;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class WorkshopSync {
 private static final int ATTACH = 143, IMPORT = 144, EXPORT = 145, SAVE_FILE = 146;
 private static final int FILE_LIMIT = 5 * 1024 * 1024, PACK_LIMIT = 10 * 1024 * 1024;
 private static final String ENDPOINT = "/api/workshop-project";
 private final MainActivity app;
 private final SharedPreferences prefs;
 private byte[] download;
 private boolean busy;

 WorkshopSync(MainActivity app) {
  this.app = app;
  prefs = app.getPreferences(Activity.MODE_PRIVATE);
 }

 void show() {
  app.page("Android–PC proje eşitleme");
  app.pageBack = () -> app.extras().home();
  app.note("Çizim pozlarını, kroki fotoğraflarını ve eklediğin PDF’leri aynı hesapta aç. Proje dosyasını da iki cihaz arasında taşıyabilirsin.");
  app.button("Buluttaki projeyi al", () -> cloud(false));
  app.button("Projeyi buluta gönder", () -> cloud(true));
  app.button("Proje dosyasını dışa aktar", () -> {
   try { saveFile("ProfilX-Proje.pfx", "application/json", snapshot()); }
   catch (IOException | JSONException | RuntimeException error) { app.pdfMessage(error.getMessage()); }
  });
  app.button("Proje dosyası içe aktar", () -> pick("*/*", IMPORT));
  app.button("Fotoğraf veya PDF ekle", () -> pick("*/*", ATTACH));
  try {
   JSONArray files = files();
   for (int i = 0; i < files.length(); i++) {
    JSONObject item = files.getJSONObject(i);
    app.button(item.getString("name") + " · Dosyayı kaydet", () -> {
     try { saveFile(item.getString("name"), item.getString("mime"), Base64.decode(item.getString("data"), Base64.DEFAULT)); }
     catch (JSONException | IllegalArgumentException error) { app.pdfMessage("Ek dosya açılamadı."); }
    });
   }
  } catch (IOException | JSONException error) { app.pdfMessage("Ek dosyalar okunamadı."); }
  app.button("Atölye araçlarına dön", () -> app.extras().home());
 }

 private void pick(String mime, int request) {
  try { app.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(mime)
   .addCategory(Intent.CATEGORY_OPENABLE), request); }
  catch (RuntimeException error) { app.pdfMessage("Dosya seçici açılamadı."); }
 }

 private void saveFile(String name, String mime, byte[] bytes) {
  if (download != null) throw new IllegalArgumentException("Açık dosya kaydetme işlemini tamamlayın.");
  download = bytes;
  try {
   app.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime)
    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, name), mime.equals("application/json") ? EXPORT : SAVE_FILE);
  } catch (RuntimeException error) {
   download = null;
   app.pdfMessage("Dosya kaydetme ekranı açılamadı.");
  }
 }

 boolean result(int request, int status, Intent data) {
  if (request < ATTACH || request > SAVE_FILE) return false;
  Uri uri = status == Activity.RESULT_OK && data != null ? data.getData() : null;
  if (request == EXPORT || request == SAVE_FILE) {
   byte[] bytes = download;
   download = null;
   if (uri != null && bytes != null) try (OutputStream out = app.getContentResolver().openOutputStream(uri)) {
    if (out == null) throw new IOException();
    out.write(bytes);
    app.pdfMessage("Dosya kaydedildi.");
   } catch (IOException | RuntimeException error) { app.pdfMessage("Dosya kaydedilemedi."); }
   return true;
  }
  if (uri == null) return true;
  try (InputStream in = app.getContentResolver().openInputStream(uri)) {
   byte[] content = read(in, request == ATTACH ? FILE_LIMIT : PACK_LIMIT);
   if (request == ATTACH) {
    String mime = app.getContentResolver().getType(uri);
    if (mime == null || !validMime(mime)) throw new IOException("Fotoğraf veya PDF seçin.");
    String name = "Ek dosya";
    try (android.database.Cursor rows = app.getContentResolver().query(uri,
         new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
     if (rows != null && rows.moveToFirst() && rows.getString(0) != null) name = rows.getString(0);
    }
    JSONArray merged = files().put(new JSONObject().put("id", java.util.UUID.randomUUID().toString())
     .put("name", safeName(name)).put("mime", mime).put("data", Base64.encodeToString(content, Base64.NO_WRAP)));
    saveAttachments(merged);
   } else apply(content);
   show();
  } catch (IOException | JSONException | RuntimeException error) { app.pdfMessage("Proje işlemi tamamlanamadı. " + error.getMessage()); }
  return true;
 }

 private void cloud(boolean send) {
  if (busy) return;
  if (BuildConfig.ACCESS_ORIGIN.isEmpty()) { app.pdfMessage("Bu sürümde sunucu adresi yok."); return; }
  String email = AccessGate.accountEmail(app);
  if (email.isEmpty()) { app.pdfMessage("Yetkili ProfilX hesabıyla giriş yapın."); return; }
  String revisionKey = "workshop.revision." + email;
  final byte[] payload;
  try { payload = send ? snapshot() : null; }
  catch (IOException | JSONException | RuntimeException error) { app.pdfMessage(error.getMessage()); return; }
  android.widget.LinearLayout page = app.body;
  busy = true;
  app.pdfMessage(send ? "Proje gönderiliyor…" : "Proje alınıyor…");
  new Thread(() -> {
   HttpsURLConnection connection = null;
   try {
    String address = BuildConfig.ACCESS_ORIGIN + ENDPOINT;
    connection = (HttpsURLConnection) new URL(address).openConnection();
    connection.setInstanceFollowRedirects(false);
    connection.setConnectTimeout(10000);
    connection.setReadTimeout(30000);
    connection.setRequestProperty("Origin", BuildConfig.ACCESS_ORIGIN);
    String cookies = android.webkit.CookieManager.getInstance().getCookie(address);
    if (cookies != null) connection.setRequestProperty("Cookie", cookies);
    if (send) {
     connection.setRequestMethod("POST");
     connection.setRequestProperty("Content-Type", "application/json");
     connection.setRequestProperty("If-Match", prefs.getString(revisionKey, "0"));
     connection.setDoOutput(true);
     connection.setFixedLengthStreamingMode(payload.length);
     try (OutputStream out = connection.getOutputStream()) { out.write(payload); }
    }
    int code = connection.getResponseCode();
    if (code == 409) throw new IOException("Bulutta daha yeni bir proje var. Önce buluttaki projeyi al.");
    if (code == 401 || code == 403) throw new IOException("Yetkili ProfilX hesabıyla giriş yapın.");
    if (code == 404 || code == 405) throw new IOException("Bu sunucuda proje eşitleme henüz açık değil. Proje dosyasıyla aktarabilirsiniz.");
    if (code != 200 && code != 204) throw new IOException("Sunucu proje işlemini tamamlamadı.");
    String revision = connection.getHeaderField("ETag");
    final byte[] content;
    if (!send && code == 200) try (InputStream in = connection.getInputStream()) { content = read(in, PACK_LIMIT); }
    else content = null;
    app.runOnUiThread(() -> {
     busy = false;
     if (app.isFinishing() || app.isDestroyed()) return;
     if (content != null && app.body != page) {
      app.pdfMessage("İçe aktarmak için proje eşitleme ekranında yeniden al.");
      return;
     }
     try {
      if (content != null) apply(content);
      if (send) app.markWorkshopSynced(new JSONObject(new String(payload, StandardCharsets.UTF_8)));
      if (revision != null) prefs.edit().putString(revisionKey, revision).apply();
      app.pdfMessage(send ? "Proje buluta kaydedildi." : content == null ? "Bu hesapta bulut projesi yok." : "Bulut projesi aktarıldı.");
      if (app.body == page) show();
     } catch (IOException | JSONException | RuntimeException error) { app.pdfMessage("Buluttaki proje açılamadı."); }
    });
   } catch (IOException | RuntimeException error) {
    app.runOnUiThread(() -> { busy = false; if (!app.isDestroyed()) app.pdfMessage(error.getMessage()); });
   } finally { if (connection != null) connection.disconnect(); }
  }, "projekopyasi").start();
 }

 private byte[] snapshot() throws IOException, JSONException {
  JSONObject project = app.workshopPositions();
  project.put("format", 1).put("files", files()).put("productionTrace", app.production().portableTrace());
  byte[] result = project.toString().getBytes(StandardCharsets.UTF_8);
  if (result.length > PACK_LIMIT) throw new IOException("Proje dosyası 10 MB sınırını aşıyor.");
  return result;
 }

 private void apply(byte[] content) throws IOException, JSONException {
  JSONObject project = new JSONObject(new String(content, StandardCharsets.UTF_8));
  if (project.getInt("format") != 1) throw new IOException("Proje biçimi desteklenmiyor.");
  JSONArray added = project.getJSONArray("files"), merged = files();
  java.util.Set<String> known = new java.util.HashSet<>();
  for (int i = 0; i < merged.length(); i++) known.add(merged.getJSONObject(i).getString("id"));
  for (int i = 0; i < added.length(); i++) {
   JSONObject item = added.getJSONObject(i);
   String key = java.util.UUID.fromString(item.getString("id")).toString();
   String type = item.getString("mime");
   if (!validMime(type) || item.getString("data").length() > FILE_LIMIT * 4 / 3 + 8)
    throw new IOException("Projede desteklenmeyen bir dosya var.");
   if (known.add(key)) merged.put(new JSONObject().put("id", key).put("mime", type)
    .put("name", safeName(item.getString("name"))).put("data", item.getString("data")));
  }
  if (merged.toString().getBytes(StandardCharsets.UTF_8).length > PACK_LIMIT)
   throw new IOException("Ek dosya sınırı aşıldı.");
  app.mergeWorkshopPositions(project);
  app.production().mergeTrace(project.optJSONObject("productionTrace"));
  saveAttachments(merged);
 }

 private static boolean validMime(String type) { return type.matches("image/(jpeg|png|webp|heic|heif)|application/pdf"); }
 private static String safeName(String name) {
  String clean = name.replace('/', '_').replace('\\', '_').replaceAll("[\\p{Cntrl}]", "_").trim();
  return clean.isEmpty() ? "Ek dosya" : clean.substring(0, Math.min(100, clean.length()));
 }

 private static byte[] read(InputStream in, int max) throws IOException {
  if (in == null) throw new IOException("Dosya bulunamadı.");
  ByteArrayOutputStream out = new ByteArrayOutputStream();
  byte[] buffer = new byte[8192];
  for (int n; (n = in.read(buffer)) >= 0;) {
   if (out.size() + n > max) throw new IOException("Dosya boyutu sınırı aşıldı.");
   out.write(buffer, 0, n);
  }
  return out.toByteArray();
 }

 private AtomicFile attachmentFile() { return new AtomicFile(new File(app.getFilesDir(), "workshop-attachments.json")); }

 private JSONArray files() throws IOException, JSONException {
  AtomicFile file = attachmentFile();
  if (!file.getBaseFile().exists()) return new JSONArray();
  return new JSONArray(new String(file.readFully(), StandardCharsets.UTF_8));
 }

 private void saveAttachments(JSONArray files) throws IOException {
  byte[] bytes = files.toString().getBytes(StandardCharsets.UTF_8);
  if (bytes.length > PACK_LIMIT) throw new IOException("Ek dosya sınırı aşıldı.");
  save(attachmentFile(), bytes);
 }

 static void saveReference(MainActivity app, String id, Bitmap bitmap) {
  try {
   ByteArrayOutputStream stream = new ByteArrayOutputStream();
   if (bitmap.compress(Bitmap.CompressFormat.JPEG, 80, stream)) save(reference(app, id), stream.toByteArray());
  } catch (IOException | IllegalArgumentException failure) {
   android.util.Log.w("ProfilX", "Kroki referansı kaydedilemedi.", failure);
  }
 }

 static Bitmap referenceBitmap(MainActivity app, String id) {
  try { return BitmapFactory.decodeFile(reference(app, id).getBaseFile().getPath()); }
  catch (IllegalArgumentException error) { return null; }
 }

 static String referenceData(MainActivity app, String id) {
  try { return Base64.encodeToString(reference(app, id).readFully(), Base64.NO_WRAP); }
  catch (IOException | IllegalArgumentException error) { return ""; }
 }

 static void mergeReference(MainActivity app, String id, String value) throws IOException {
  if (value.isEmpty()) return;
  AtomicFile target = reference(app, id);
  if (target.getBaseFile().exists()) return;
  byte[] bytes = Base64.decode(value, Base64.DEFAULT);
  if (bytes.length <= FILE_LIMIT && bytes.length > 3 && (bytes[0] & 255) == 255 && (bytes[1] & 255) == 216)
   save(target, bytes);
 }

 private static AtomicFile reference(MainActivity app, String id) {
  String safe = java.util.UUID.fromString(id).toString();
  return new AtomicFile(new File(app.getFilesDir(), "kroki-" + safe + ".jpg"));
 }

 private static void save(AtomicFile file, byte[] bytes) throws IOException {
  java.io.FileOutputStream stream = file.startWrite();
  try { stream.write(bytes); file.finishWrite(stream); }
  catch (IOException error) { file.failWrite(stream); throw error; }
 }
}
