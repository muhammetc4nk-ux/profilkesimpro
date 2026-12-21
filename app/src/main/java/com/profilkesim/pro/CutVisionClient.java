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
  final boolean rateLimited;
  Unavailable(String message) { this(message, false); }
  Unavailable(String message, boolean rateLimited) { super(message); this.rateLimited = rateLimited; }
 }

 private CutVisionClient() {}

 static Report scan(Bitmap original, String cookies) throws IOException, JSONException {
  return scan(original, cookies, "auto");
 }

 static Report scanCutList(Bitmap image, String cookies) throws IOException, JSONException {
  Report report = scan(image, cookies, "cut");
  return new Report(report.rows, report.summary);
 }

 static Report scanDrawingCuts(Bitmap image, String cookies) throws IOException, JSONException {
  return scan(image, cookies, "drawing-cuts");
 }

 private static Report scan(Bitmap original, String cookies, String mode) throws IOException, JSONException {
  JSONObject report = request(original, cookies, mode);
  JSONArray proposals = report.getJSONArray("rows");
  JSONObject document = report.optJSONObject("document");
  List<MainActivity.CutRow> rows = new ArrayList<>();
  java.util.Map<String, Bitmap> icons = new java.util.HashMap<>();
  for (int i = 0; i < proposals.length(); ++i) {
   JSONObject proposal = proposals.getJSONObject(i);
   JSONArray section = proposal.optJSONArray("section_box");
   MainActivity.CutRow row = new MainActivity.CutRow(proposal.getString("code"), proposal.getString("name"),
    proposal.optInt("length_tenths_mm", -1), proposal.optInt("quantity", -1),
    null);
   row.name = ProfileScanDetails.name(row.code, row.name);
   if (section != null && section.length() == 4) {
    row.sectionBox = new int[4];
    for (int k = 0; k < 4; k++) row.sectionBox[k] = section.optInt(k, -1);
   }
   row.readNote = proposal.getString("note");
   row.logikal = document != null && "logikal".equals(document.optString("format"));
   row.reportRef = document == null ? "" : document.optString("reference", "");
   row.reportPage = document == null ? -1 : document.optInt("page", -1);
   row.reportPages = document == null ? -1 : document.optInt("pages", -1);
   row.continuation = row.logikal && proposal.optBoolean("continuation");
   row.manufacturer = proposal.optString("manufacturer", "");
   row.system = proposal.optString("system", "");
   row.groupTop = proposal.optInt("group_top", -1);
   row.groupBottom = proposal.optInt("group_bottom", -1);
   if (section != null && (!row.logikal || OptimizationCatalog.find(row.code, row.manufacturer, row.system, row.name) == null)) {
    String key = section.toString();
    if (!icons.containsKey(key)) icons.put(key, sectionIcon(original, section));
    row.icon = icons.get(key);
   }
   row.position = OptimizationCatalog.position(proposal.optString("position", ""), row.logikal);
   JSONArray position = proposal.optJSONArray("position_box");
   if (position != null && position.length() == 4) {
    row.positionBox = new int[4];
    for (int k = 0; k < 4; k++) row.positionBox[k] = position.optInt(k, -1);
   }
   if (!proposal.isNull("left_angle")) row.leftAngle = proposal.optString("left_angle", "");
   if (!proposal.isNull("right_angle")) row.rightAngle = proposal.optString("right_angle", "");
   row.leftAngleFromOutline = "square_outline".equals(proposal.optString("left_end_evidence")) && !row.leftAngle.isEmpty();
   row.rightAngleFromOutline = "square_outline".equals(proposal.optString("right_end_evidence")) && !row.rightAngle.isEmpty();
   // The workshop uses the saw's zero setting for a confirmed square cut.
   // Convert only explicitly inferred outline evidence, never a printed 90°.
   if (row.leftAngleFromOutline) row.leftAngle="0";
   if (row.rightAngleFromOutline) row.rightAngle="0";
   row.readNote=row.readNote.replace("90°: düz uç çiziminden; kesmeden önce doğrulayın.","0°: düz uç çiziminden; kesmeden önce doğrulayın.");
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
   .withSource(report.optString("summary"), java.util.Collections.emptyList(), java.util.Collections.emptyList())
   .withReading(report.optString("raw_width",""),report.optString("raw_height",""),report.optString("position",""),report.optInt("quantity",-1));
  JSONObject layout = report.optJSONObject("layout");
  if (layout == null) return result;
  List<int[]> records = new ArrayList<>();
  List<DrawingDimensions.Panel> panels = new ArrayList<>();
  JSONArray lines = layout.optJSONArray("records");
  if (lines != null) for (int i = 0; i < Math.min(48, lines.length()); i++) {
   JSONArray line = lines.optJSONArray(i);
   if (line == null || line.length() != 4) continue;
   int x1 = line.optInt(0, -1), y1 = line.optInt(1, -1), x2 = line.optInt(2, -1), y2 = line.optInt(3, -1);
   if (x1 < 0 || y1 < 0 || x2 < 0 || y2 < 0 || x1 > 1000 || y1 > 1000 || x2 > 1000 || y2 > 1000) continue;
   if (x1 == x2 && x1 > 0 && x1 < 1000 && y1 < y2
    || y1 == y2 && y1 > 0 && y1 < 1000 && x1 < x2)
    records.add(new int[]{x1 * 1000, y1 * 1000, x2 * 1000, y2 * 1000});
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
  return result.withSketch(new DrawingDimensions.Sketch(layout.optInt("frame_count"), records, panels));
 }

 static String scanStockLabel(Bitmap image,String cookies)throws IOException,JSONException{
  String number=request(image,cookies,"stock-label").optString("number","");
  return number.matches("P[0-9]{1,9}")?StockNumbering.manual(number):"";
 }

 static JSONObject scanProfileVideo(Bitmap image,String cookies)throws IOException,JSONException{
  return request(image,cookies,"profile-video");
 }

 private static JSONObject request(Bitmap original, String cookies, String mode) throws IOException, JSONException {
  if (original == null) throw new IOException("Fotoğraf açılamadı.");
  byte[] image;
  Bitmap bitmap = CutPhotoReader.thumbnail(original, 3200);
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
   int status=connection.getResponseCode();
   if (status==429) {
    String reason="";
    try (InputStream error=connection.getErrorStream()) {
     if (error!=null) {
      byte[] bytes=new byte[512]; int count=error.read(bytes);
      if (count>0) reason=new JSONObject(new String(bytes,0,count,java.nio.charset.StandardCharsets.UTF_8)).optString("reason","");
     }
    } catch (IOException | JSONException ignored) { }
    if ("busy".equals(reason)) throw new Unavailable("Gemini servisi şu anda meşgul; tekrar deneyin.", false);
    if ("account_limit".equals(reason)) throw new Unavailable("Gemini uygulama içi saatlik tarama sınırına ulaşıldı.", true);
    if ("daily_limit".equals(reason)) throw new Unavailable("Gemini uygulama içi günlük tarama sınırına ulaşıldı.", true);
    if ("provider_quota".equals(reason)) throw new Unavailable("Gemini sağlayıcısının kotası doldu; Google kotası yenilenince yeniden deneyin.", true);
   }
   expect(status, 200);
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
  int[] values = new int[4];
  for (int i = 0; i < 4; i++) values[i] = bounds.optInt(i, -1);
  int[] rect = ProfileScanDetails.cropBounds(values, image.getWidth(), image.getHeight(), true);
  if (rect == null) return null;
  Bitmap section = Bitmap.createBitmap(image, rect[0], rect[1], rect[2]-rect[0], rect[3]-rect[1]);
  Bitmap thumbnail = CutPhotoReader.thumbnail(section, 720);
  if (section != thumbnail && section != image) section.recycle();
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
  if (status == 409) throw new IOException("Gemini taraması için OptiProfil’i güncelle.");
  if (status == 401 || status == 403) throw new IOException("Bulut taraması için uygulamada oturum aç.");
  if (status == 429) throw new Unavailable("Gemini kotası doldu veya servis meşgul.", true);
  throw new IOException("Bulut taraması tamamlanamadı. Cihazda okunan liste korunuyor.");
 }
}
