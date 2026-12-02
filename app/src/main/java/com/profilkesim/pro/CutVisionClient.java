package com.profilkesim.pro;

import android.graphics.Bitmap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.HttpsURLConnection;

final class CutVisionClient {
 static final String ENDPOINT = BuildConfig.ACCESS_ORIGIN + "/api/cut-vision";
 static final int IMAGE_LIMIT = 4 * 1024 * 1024;

 static final class Report {
  final List<MainActivity.CutRow> rows;
  final String summary;
  final DrawingDimensions drawing;

  Report(List<MainActivity.CutRow> rows, String summary) {
   this(rows, summary, null);
  }

  Report(List<MainActivity.CutRow> rows, String summary, DrawingDimensions drawing) {
   this.rows = rows;
   this.summary = summary;
   this.drawing = drawing;
  }
 }

 static final class Unavailable extends IOException {
  Unavailable(String message) { super(message); }
 }

 private CutVisionClient() {}

 static Report scan(Bitmap original, String cookies) throws IOException, JSONException {
  return scan(original, cookies, "auto");
 }

 static Report scanDrawingCuts(Bitmap image, String cookies) throws IOException, JSONException {
  return scan(image, cookies, "drawing-cuts");
 }

 private static Report scan(Bitmap original, String cookies, String mode) throws IOException, JSONException {
  JSONObject report = request(original, cookies, mode);
  JSONArray proposals = report.getJSONArray("rows");
  List<MainActivity.CutRow> rows = new ArrayList<>();
  for (int i = 0; i < proposals.length(); ++i) {
   JSONObject proposal = proposals.getJSONObject(i);
   MainActivity.CutRow row = new MainActivity.CutRow(proposal.getString("code"), proposal.getString("name"),
    proposal.optInt("length_tenths_mm", -1), proposal.optInt("quantity", -1),
    sectionIcon(original, proposal.optJSONArray("section_box")));
   row.readNote = proposal.getString("note");
   rows.add(row);
  }
  JSONObject drawing = report.optJSONObject("drawing");
  return new Report(rows, report.getString("summary"), drawing == null ? null : drawingDimensions(drawing));
 }

 static DrawingDimensions scanDrawing(Bitmap image, String cookies) throws IOException, JSONException {
  return drawingDimensions(request(image, cookies, "drawing"));
 }

 private static DrawingDimensions drawingDimensions(JSONObject report) {
  DrawingDimensions result = new DrawingDimensions(report.optInt("width_tenths_mm", -1), report.optInt("height_tenths_mm", -1))
   .withSource(report.optString("summary"), java.util.Collections.emptyList(), java.util.Collections.emptyList());
  JSONObject layout = report.optJSONObject("layout");
  if (layout == null) return result;
  List<DrawingDimensions.Position> positions = new ArrayList<>();
  JSONArray items = layout.optJSONArray("positions");
  if (items != null) for (int i = 0; i < Math.min(12, items.length()); i++) {
   JSONObject item = items.optJSONObject(i);
   if (item == null) continue;
   int width = item.optInt("width_tenths_mm", -1), height = item.optInt("height_tenths_mm", -1);
   DrawingDimensions.Sketch geometry = sketch(item, 1, java.util.Collections.emptyList());
   CutSheet.Bounds bounds = positionBounds(item.optJSONArray("bounds"));
   String label = item.optString("label");
   if ((width <= 0 || height <= 0) && geometry.records.isEmpty() && geometry.panels.isEmpty()
       && (bounds == null || !label.matches("(?i).*(?:P[ .-]*[0-9]+|poz[ .-]*[0-9]+).*"))
       && !item.optBoolean("clipped") && !item.optBoolean("crossed_out")) continue;
   DrawingDimensions dimensions = new DrawingDimensions(width, height).withSketch(geometry)
    .withSource(item.optString("notes"), java.util.Collections.emptyList(), java.util.Collections.emptyList());
   positions.add(new DrawingDimensions.Position(label, dimensions, bounds,
    item.optBoolean("clipped"), item.optBoolean("crossed_out")));
  }
  return result.withSketch(sketch(layout, layout.optInt("frame_count"), positions));
 }

 private static CutSheet.Bounds positionBounds(JSONArray bounds) {
  if (bounds == null || bounds.length() != 4) return null;
  int left = bounds.optInt(0, -1), top = bounds.optInt(1, -1);
  int right = bounds.optInt(2, -1), bottom = bounds.optInt(3, -1);
  return left >= 0 && top >= 0 && right <= 1000 && bottom <= 1000 && right > left && bottom > top
   ? new CutSheet.Bounds(left, top, right, bottom) : null;
 }

 private static DrawingDimensions.Sketch sketch(JSONObject layout, int count,
                                                 List<DrawingDimensions.Position> positions) {
  List<int[]> records = new ArrayList<>();
  List<DrawingDimensions.Panel> panels = new ArrayList<>();
  JSONArray lines = layout.optJSONArray("records");
  if (lines != null) for (int i = 0; i < Math.min(48, lines.length()); i++) {
   JSONArray line = lines.optJSONArray(i);
   if (line == null || line.length() != 4) continue;
   int x1 = line.optInt(0, -1), y1 = line.optInt(1, -1), x2 = line.optInt(2, -1), y2 = line.optInt(3, -1);
   if (Math.min(Math.min(x1, x2), Math.min(y1, y2)) < 0
    || Math.max(Math.max(x1, x2), Math.max(y1, y2)) > 1000) continue;
   // Slight hand/camera skew is straightened without changing which bay an endpoint belongs to.
   int dx = Math.abs(x2 - x1), dy = Math.abs(y2 - y1);
   if (dy >= 20 && dx <= Math.min(38, dy / 6)) {
    int x = (x1 + x2) * 500;
    if (x > 0 && x < 1_000_000) records.add(new int[]{x, Math.min(y1, y2) * 1000, x, Math.max(y1, y2) * 1000});
   } else if (dx >= 20 && dy <= Math.min(38, dx / 6)) {
    int y = (y1 + y2) * 500;
    if (y > 0 && y < 1_000_000) records.add(new int[]{Math.min(x1, x2) * 1000, y, Math.max(x1, x2) * 1000, y});
   }
  }
  JSONArray bays = layout.optJSONArray("panels");
  if (bays != null) for (int i = 0; i < Math.min(48, bays.length()); i++) {
   JSONObject bay = bays.optJSONObject(i);
   if (bay == null) continue;
   int x = bay.optInt("x"), y = bay.optInt("y");
   String kind = bay.optString("kind");
   if (x > 0 && x < 1000 && y > 0 && y < 1000)
    panels.add(new DrawingDimensions.Panel(x * 1000, y * 1000, kind));
  }
  return new DrawingDimensions.Sketch(count, records, panels, positions);
 }

 private static JSONObject request(Bitmap original, String cookies, String mode) throws IOException, JSONException {
  if (original == null) throw new IOException("Fotoğraf açılamadı.");
  byte[] image;
  Bitmap bitmap = CutPhotoReader.thumbnail(original, 3000);
  try {
   ByteArrayOutputStream jpg = new ByteArrayOutputStream();
   if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 86, jpg)) throw new IOException("Fotoğraf hazırlanamadı.");
   if (jpg.size() > IMAGE_LIMIT) {
    jpg.reset();
    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 65, jpg) || jpg.size() > IMAGE_LIMIT)
     throw new IOException("Görsel çok büyük. Liste alanının yakın çekimini kullanın.");
   }
   image = jpg.toByteArray();
  } finally {
   if (bitmap != original) bitmap.recycle();
  }
  HttpsURLConnection connection = connect(cookies);
  try {
   connection.setRequestMethod("POST");
   connection.setRequestProperty("Origin", BuildConfig.ACCESS_ORIGIN);
   connection.setRequestProperty("X-ProfilX-Vision-Mode", mode);
   connection.setRequestProperty("Content-Type", "image/jpeg");
   connection.setDoOutput(true);
   connection.setFixedLengthStreamingMode(image.length);
   try (OutputStream body = connection.getOutputStream()) { body.write(image); }
   expect(connection.getResponseCode(), 200);
   ByteArrayOutputStream json = new ByteArrayOutputStream();
   try (InputStream result = connection.getInputStream()) {
    byte[] buffer = new byte[4096];
    int count;
    while ((count = result.read(buffer)) != -1) {
     if (json.size() + count > 512 * 1024) throw new IOException("Tarama sonucu çok büyük.");
     json.write(buffer, 0, count);
    }
   }
   return new JSONObject(json.toString("UTF-8"));
  } finally { connection.disconnect(); }
 }

 private static Bitmap sectionIcon(Bitmap image, JSONArray bounds) {
  if (bounds == null || bounds.length() != 4) return null;
  int top = bounds.optInt(0, -1), left = bounds.optInt(1, -1);
  int bottom = bounds.optInt(2, -1), right = bounds.optInt(3, -1);
  if (top < 0 || left < 0 || bottom > 1000 || right > 1000 || bottom - top < 8
    || right - left < 8 || (bottom - top) * (right - left) > 160_000) return null;
  int x = left * image.getWidth() / 1000, y = top * image.getHeight() / 1000;
  int w = right * image.getWidth() / 1000 - x, h = bottom * image.getHeight() / 1000 - y;
  if (w < 4 || h < 4) return null;
  Bitmap section = Bitmap.createBitmap(image, x, y, w, h);
  Bitmap thumbnail = CutPhotoReader.thumbnail(section, 260);
  if (section != thumbnail) section.recycle();
  return thumbnail;
 }

 private static HttpsURLConnection connect(String cookies) throws IOException {
  if (BuildConfig.ACCESS_ORIGIN.isEmpty()) throw new IOException("Giriş sunucusu ayarlanmadı.");
  HttpsURLConnection connection = (HttpsURLConnection) new URL(ENDPOINT).openConnection();
  connection.setInstanceFollowRedirects(false);
  connection.setConnectTimeout(8000);
  connection.setReadTimeout(65000);
  connection.setUseCaches(false);
  connection.setRequestProperty("X-ProfilX-Cut-Vision-Provider", "gemini");
  if (cookies != null) connection.setRequestProperty("Cookie", cookies);
  return connection;
 }

 private static void expect(int status, int expected) throws IOException {
  if (status == expected) return;
  if (status == 503) throw new Unavailable("Gemini servisi şu anda etkin değil.");
  if (status == 502) throw new Unavailable("Gemini geçerli bir tarama yanıtı vermedi.");
  if (status == 409) throw new IOException("Gemini taraması için ProfilX’i güncelle.");
  if (status == 401 || status == 403) throw new IOException("Bulut taraması için uygulamada oturum aç.");
  if (status == 429) throw new Unavailable("Gemini kotası doldu veya servis meşgul.");
  throw new IOException("Bulut taraması tamamlanamadı. Cihazda okunan liste korunuyor.");
 }
}
