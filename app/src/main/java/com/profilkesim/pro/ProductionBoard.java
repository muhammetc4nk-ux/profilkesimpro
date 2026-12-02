package com.profilkesim.pro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.text.InputType;
import android.util.AtomicFile;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class ProductionBoard {
 static final String JOBS = "production.jobs", SHEETS = "production.versions";
 private static final String TRACE = "production.trace";
 private static final String[] STAGES = {"Keşif", "Teklif", "Onay", "Kesim", "Montaj", "Tamamlandı"};
 private static final int PICK = 147, CAMERA = 148, EXPORT = 149;
 private static final int DECIMAL = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
 private final MainActivity app;
 private final SharedPreferences prefs;
 private final WorkshopIntelligence intelligence;
 private Uri camera;
 private File pendingExport;
 private String exportPosition = "", exportRevision = "";
 private String imageJob;
 private boolean fieldPhoto, offlinePhoto;

 ProductionBoard(MainActivity app) {
  this.app = app;
  prefs = app.getPreferences(Activity.MODE_PRIVATE);
  intelligence = new WorkshopIntelligence(app, this, prefs);
  String file = prefs.getString("production.pendingExport", "");
  if (file.matches("production_[0-9A-Za-z_-]+\\.tmp")) {
   pendingExport = new File(app.getCacheDir(), file);
   exportPosition = prefs.getString("production.pendingPosition","");
   exportRevision = prefs.getString("production.pendingRevision","");
  }
  imageJob = prefs.getString("production.imageJob", "");
  fieldPhoto = prefs.getBoolean("production.fieldPhoto", false);
  offlinePhoto = prefs.getBoolean("production.offlinePhoto", false);
  String uri = prefs.getString("production.cameraUri", "");
  if (!uri.isEmpty()) camera = Uri.parse(uri);
 }

 JSONObject object(String key) {
  try { return new JSONObject(prefs.getString(key, "{}")); }
  catch (JSONException error) { throw new IllegalStateException("Atölye kayıtları okunamadı.", error); }
 }

 static JSONArray array(JSONObject object, String key) {
  JSONArray result = object.optJSONArray(key);
  return result == null ? new JSONArray() : result;
 }

 private void store(String key, JSONObject value) {
  if (!prefs.edit().putString(key, value.toString()).commit()) throw new IllegalStateException("Kayıt kaydedilemedi.");
 }

 void change(JSONObject target, String key, Object value) {
  try { target.put(key, value); }
  catch (JSONException error) { throw new IllegalArgumentException("Geçersiz bilgi.", error); }
 }

 JSONObject job(String id) { return object(JOBS).optJSONObject(id); }

 void saveJob(String id, JSONObject job) {
  JSONObject jobs = object(JOBS);
  if (!jobs.has(id) && !job.has("created")) change(job, "created", System.currentTimeMillis());
  change(jobs, id, job);
  store(JOBS, jobs);
 }

 void memory(String query) { intelligence.memory(query, app.extras()::home); }
 void batch() { intelligence.batch(); }
 void montajPhotos(String id) { photos(id, false); }

 void board() {
  app.page("İmalat iş panosu");
  app.pageBack = () -> app.extras().home();
  app.button("Atölye Hafızasında ara", () -> memory(""));
  app.button("Siparişleri birlikte kes", this::batch);
  app.button("Yeni iş oluştur", () -> editJob(UUID.randomUUID().toString(), new JSONObject()));
  JSONObject jobs = object(JOBS);
  List<String> keys = new ArrayList<>();
  jobs.keys().forEachRemaining(keys::add);
  keys.sort(Comparator.comparing(id -> jobs.optJSONObject(id).optString("due", "9999")));
  for (int stage = 0; stage < STAGES.length; stage++) {
   boolean hasJobs = false;
   for (String id : keys) {
    JSONObject item = jobs.optJSONObject(id);
    if (item == null || item.optInt("stage") != stage) continue;
    if (!hasJobs) app.note(STAGES[stage]);
    hasJobs = true;
    String due = item.optString("due");
    String label = item.optString("name", "İş") + (due.isEmpty() ? "" : " · Teslim " + due);
    app.button(label, () -> detail(id));
   }
  }
  if (keys.isEmpty()) app.note("İş oluşturup keşif fotoğraflarını ve çizim pozlarını ekleyebilirsin.");
 }

 private void editJob(String id, JSONObject item) {
  app.page("İş bilgileri");
  app.pageBack = this::board;
  EditText name = app.input("İş / müşteri adı", item.optString("name"));
  EditText due = app.input("Teslim tarihi (YYYY-AA-GG)", item.optString("due"));
  app.button("Kaydet", () -> {
   String title = text(name), date = text(due);
   SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
   iso.setLenient(false);
   java.text.ParsePosition offset = new java.text.ParsePosition(0);
   if (title.isEmpty() || title.length() > 90 || !date.isEmpty()
     && (!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") || iso.parse(date, offset) == null || offset.getIndex() != date.length())) {
    app.pdfMessage("İş adını ve teslim tarihini kontrol edin.");
    return;
   }
   change(item, "name", title);
   change(item, "due", date);
   saveJob(id, item);
   detail(id);
  });
 }

 void detail(String id) {
  JSONObject job = job(id);
  if (job == null) { board(); return; }
  app.page(job.optString("name"));
  app.pageBack = this::board;
  int stage = job.optInt("stage");
  app.note(STAGES[stage] + (job.optString("due").isEmpty() ? "" : " · Teslim " + job.optString("due")));
  app.button("İş aşamasını değiştir", () -> new AlertDialog.Builder(app).setTitle("İş aşaması")
   .setSingleChoiceItems(STAGES, stage, (dialog, index) -> {
    dialog.dismiss();
    change(job, "stage", index);
    saveJob(id, job);
    detail(id);
   }).setNegativeButton("Vazgeç", null).show());
  app.button("Sesle keşif defteri", () -> intelligence.survey(id, null, job.optString("speechTranscript", job.optString("speech"))));
  app.button("İşi Atölye Hafızasında aç", () -> intelligence.jobMemory(id));
  app.button("Yerinde keşif", () -> photos(id, true));
  app.button("İmalat öncesi ölçü kontrolü", () -> preflight(id));
  app.button("Malzeme sipariş listesi", () -> order(id));
  app.button("Montaj takibi", () -> installation(id));
  app.button("İş bilgilerini düzenle", () -> editJob(id, job));
  JSONObject linked = job.optJSONObject("positions");
  if (linked != null) linked.keys().forEachRemaining(key -> {
   JSONObject place = linked.optJSONObject(key);
   ProductionSheet sheet = latest(key);
   app.button(place.optString("title") + " · " + (sheet == null ? "Föy bekleniyor" : place.optString("place", "Konum bekleniyor")),
    () -> { if (sheet != null) position(sheet, () -> detail(id)); else openLinked(place); });
  });
 }

 private void openLinked(JSONObject link) {
  if (!app.openProductionPosition(link.optString("key"))) app.pdfMessage("Bu pozun çizim kaydı bulunamadı.");
 }

 private boolean validJob(String id) { return id != null && id.matches("[a-f0-9-]{36}") && job(id) != null; }

 void attach(String id, String key, String title) {
  JSONObject job = job(id);
  if (job == null) return;
  JSONObject positions = job.optJSONObject("positions");
  if (positions == null) positions = new JSONObject();
  if (!positions.has(key)) {
   JSONObject link = new JSONObject();
   change(link, "key", key);
   change(link, "title", title);
   change(positions, key, link);
  }
  change(job, "positions", positions);
  saveJob(id, job);
 }

 private void chooseJob(ProductionSheet sheet) {
  JSONObject jobs = object(JOBS);
  List<String> keys = new ArrayList<>(), titles = new ArrayList<>();
  jobs.keys().forEachRemaining(id -> { keys.add(id); titles.add(jobs.optJSONObject(id).optString("name")); });
  if (keys.isEmpty()) { app.pdfMessage("Önce imalat iş panosundan bir iş oluşturun."); return; }
  new AlertDialog.Builder(app).setTitle("Pozu işe ekle")
   .setItems(titles.toArray(new String[0]), (dialog, i) -> {
    attach(keys.get(i), sheet.key, sheet.title);
    detail(keys.get(i));
   }).setNegativeButton("Vazgeç", null).show();
 }

 List<ProductionSheet> usingCatalogCode(String system, String code) {
  List<ProductionSheet> matches = new ArrayList<>();
  String prefix = "ALBERT_TAM".equals(system) ? "TAM" : "ALBERT_SLIDE".equals(system) ? "SLIDE" : system;
  object(SHEETS).keys().forEachRemaining(key -> {
   if (!key.startsWith(prefix + ":")) return;
   ProductionSheet sheet = latest(key);
   if (sheet != null && sheet.parts.stream().anyMatch(p -> CutSheet.identity(p.code).equals(CutSheet.identity(code)))) matches.add(sheet);
  });
  return matches;
 }

 JSONObject portableTrace() { return object(TRACE); }

 void mergeTrace(JSONObject remote) throws JSONException {
  if (remote == null) return;
  JSONObject merged = object(TRACE);
  if (remote.length() > 3000) throw new JSONException("İmalat kayıt sınırı aşıldı.");
  java.util.Iterator<String> keys = remote.keys();
  while (keys.hasNext()) {
   String id = keys.next();
   if (!id.matches("[0-9a-f-]{36}") || merged.has(id)) continue;
   JSONObject row = remote.getJSONObject(id);
   String key = row.getString("key"), rev = row.getString("revision"), action = row.getString("action");
   String actor = row.optString("actor"), note = row.optString("note");
   long time = row.getLong("time");
   if (key.length()>120 || rev.length()>36 || action.length()>30 || actor.length()>254 || note.length()>400 || time<0)
    throw new JSONException("İmalat kayıt alanı geçersiz.");
   merged.put(id, new JSONObject().put("key",key).put("revision",rev).put("action",action)
    .put("actor",actor).put("note",note).put("time",time));
  }
  store(TRACE,merged);
 }

 private String revision(ProductionSheet sheet) throws JSONException {
  return UUID.nameUUIDFromBytes(sheet.json().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
 }

 private void trace(String key, String revision, String action, String note) {
  try {
   JSONObject rows=object(TRACE);
   String email=AccessGate.accountEmail(app);
   rows.put(UUID.randomUUID().toString(), new JSONObject().put("key",key).put("revision",revision)
    .put("action",action).put("actor",email).put("note",note.substring(0,Math.min(400,note.length())))
    .put("time",System.currentTimeMillis()));
   store(TRACE,rows);
  } catch (JSONException | RuntimeException error) { app.pdfMessage("İmalat hareketi kaydedilemedi."); }
 }

 private void traceScreen(ProductionSheet sheet, Runnable back) {
  app.page(sheet.title + " · İmalat geçmişi");
  app.pageBack=back;
  final String rev;
  try { rev=revision(sheet); }
  catch (JSONException error) { app.note("Revizyon okunamadı."); return; }
  app.note("Açık revizyon · " + rev.substring(0,8));
  JSONObject data=object(TRACE);
  List<JSONObject> rows=new ArrayList<>();
  data.keys().forEachRemaining(id -> {
   JSONObject item=data.optJSONObject(id);
   if (item != null && sheet.key.equals(item.optString("key"))) rows.add(item);
  });
  rows.sort(Comparator.comparingLong((JSONObject item) -> item.optLong("time")).reversed());
  boolean approved=rows.stream().anyMatch(row -> rev.equals(row.optString("revision")) && "Onay".equals(row.optString("action")));
  app.note(approved ? "Bu revizyon onaylandı." : "Bu revizyon için onay bekleniyor.");
  if (!approved) app.button("Bu revizyonu onayla", () -> {
   if (AccessGate.accountEmail(app).isEmpty()) { app.pdfMessage("Onay için ProfilX hesabıyla giriş yapın."); return; }
   List<String> errors=sheet.check();
   if (!errors.isEmpty()) { app.pdfMessage("Önce imalat ölçü kontrolündeki sorunları giderin."); return; }
   new AlertDialog.Builder(app).setTitle("Revizyonu onayla").setMessage(sheet.title + " · " + rev.substring(0,8))
    .setNegativeButton("Vazgeç",null).setPositiveButton("Onayla",(d,i) -> {
     trace(sheet.key,rev,"Onay","");
     traceScreen(sheet,back);
    }).show();
  });
  SimpleDateFormat format = new SimpleDateFormat("dd.MM.yyyy HH:mm",new Locale("tr","TR"));
  for (JSONObject row:rows) {
   String reference=row.optString("revision"), user=row.optString("actor",""), note=row.optString("note","");
   app.note(row.optString("action") + " · " + (reference.isEmpty() ? "Revizyon kaydı yok" : reference.substring(0,Math.min(8,reference.length())))
    + "\n" + format.format(new Date(row.optLong("time"))) + " · " + (user.isEmpty()?"Oturum kimliği yok":user)
    + (note.isEmpty()?"":"\n"+note));
  }
 }

 void controls(ProductionSheet sheet, Runnable back) {
  controls(sheet, java.util.Collections.emptyList(), back);
 }

 void controls(ProductionSheet sheet, List<String> catalogIssues, Runnable back) {
  record(sheet);
  app.button("İmalata Göndermeden Kontrol Et", () -> showCheck(sheet, catalogIssues, back));
  app.button("Revizyon ve dışa aktarım", () -> position(sheet, back));
 }

 private void record(ProductionSheet sheet) {
  try {
   JSONObject all = object(SHEETS);
   JSONArray versions = array(all, sheet.key);
   JSONObject current = sheet.json();
   if (versions.length() > 0) {
    JSONObject previous = versions.getJSONObject(versions.length() - 1).getJSONObject("sheet");
    if (current.toString().equals(previous.toString())) return;
   }
   JSONArray kept = new JSONArray();
   for (int i = Math.max(0, versions.length() - 9); i < versions.length(); i++) kept.put(versions.get(i));
   kept.put(new JSONObject().put("time", System.currentTimeMillis()).put("sheet", current));
   change(all, sheet.key, kept);
   store(SHEETS, all);
   trace(sheet.key,revision(sheet),"Revizyon",sheet.system);
  } catch (JSONException | RuntimeException error) { app.pdfMessage("Revizyon kaydedilemedi."); }
 }

 ProductionSheet latest(String key) {
  JSONArray versions = array(object(SHEETS), key);
  if (versions.length() == 0) return null;
  try { return ProductionSheet.read(versions.getJSONObject(versions.length() - 1).getJSONObject("sheet")); }
  catch (JSONException | RuntimeException error) { return null; }
 }

 void openPosition(ProductionSheet sheet, Runnable back) {
  record(sheet);
  position(sheet, back);
 }

 void position(ProductionSheet sheet, Runnable back) {
  app.page(sheet.title + " · İmalat araçları");
  app.pageBack = back;
  app.note(sheet.system + " · " + ProductionSheet.dimensions(sheet.width, sheet.height));
  app.button("İmalat öncesi ölçü kontrolü", () -> showCheck(sheet, java.util.Collections.emptyList(), () -> position(sheet, back)));
  app.button("Önceki revizyonlarla karşılaştır", () -> revisions(sheet, () -> position(sheet, back)));
  app.button("Revizyon onayı ve imalat geçmişi", () -> traceScreen(sheet, () -> position(sheet,back)));
  app.button("İmalat işine ekle", () -> chooseJob(sheet));
  if (!sheet.geometry.isEmpty()) app.button("Çizimi DXF al · mm", () ->
   export(sheet.title + ".dxf", "application/dxf", ProductionFiles.dxf(sheet.geometry)));
  app.button("Kesim tablosunu Excel al", () -> {
   if (pendingExport != null && pendingExport.exists()) { app.pdfMessage("Önce açık dışa aktarmayı tamamlayın."); return; }
   excel(sheet.title + "-kesim.xlsx", "Kesim", ProductionSheets.cutRows(sheet));
   if (pendingExport != null) try {
    exportPosition = sheet.key;
    exportRevision = revision(sheet);
    prefs.edit().putString("production.pendingPosition",exportPosition)
     .putString("production.pendingRevision",exportRevision).apply();
   } catch (JSONException error) { app.pdfMessage("Kesim tablosunun revizyonu okunamadı."); }
  });
  app.button("Malzeme listesini aç", () -> showOrder(sheet.title, Arrays.asList(sheet), () -> position(sheet, back)));
 }

 void verifyBeforePdf(List<ProductionSheet> sheets, List<String> catalogIssues, Runnable export) {
  List<String> blocks = new ArrayList<>(), reviews = new ArrayList<>(catalogIssues);
  for (ProductionSheet sheet : sheets) {
   for (String issue : sheet.blockingIssues()) blocks.add(sheet.title + " · " + issue);
   for (String issue : sheet.reviewIssues()) reviews.add(sheet.title + " · " + issue);
  }
  if (blocks.isEmpty() && reviews.isEmpty()) { export.run(); return; }
  List<String> messages = new ArrayList<>(new java.util.LinkedHashSet<>(blocks));
  messages.addAll(new java.util.LinkedHashSet<>(reviews));
  AlertDialog.Builder dialog = new AlertDialog.Builder(app).setTitle("İmalata Göndermeden Kontrol Et")
   .setMessage(android.text.TextUtils.join("\n\n", messages)).setNegativeButton("Geri dön", null);
  if (blocks.isEmpty()) dialog.setPositiveButton("Kontrol ettim, PDF al", (d, i) -> export.run());
  dialog.show();
 }

 private void showCheck(ProductionSheet sheet, List<String> catalogIssues, Runnable back) {
  app.page(sheet.title + " · Ölçü kontrolü");
  app.pageBack = back;
  List<String> errors = sheet.check();
  errors.addAll(catalogIssues);
  if (errors.isEmpty()) app.note("Mevcut kesim, ölçü ve stok kontrollerinde sorun bulunmadı.");
  else for (String error : errors) app.note(error);
  app.button("Çizimi aç", () -> {
   if (!app.openProductionPosition(sheet.key)) back.run();
  });
 }

 private List<ProductionSheet> linkedSheets(JSONObject job) {
  List<ProductionSheet> result = new ArrayList<>();
  JSONObject links = job.optJSONObject("positions");
  if (links != null) links.keys().forEachRemaining(key -> {
   ProductionSheet sheet = latest(key);
   if (sheet != null) result.add(sheet);
  });
  return result;
 }

 private void preflight(String id) {
  JSONObject job = job(id), links = job.optJSONObject("positions");
  app.page(job.optString("name") + " · Ölçü kontrolü");
  app.pageBack = () -> detail(id);
  if (links == null || links.length() == 0) app.note("Kontrol için işe poz ekleyin.");
  else links.keys().forEachRemaining(key -> {
   JSONObject link = links.optJSONObject(key);
   ProductionSheet sheet = latest(key);
   int count = sheet == null ? 0 : sheet.check().size();
   String status = sheet == null ? "İmalat föyü eksik" : count == 0 ? "Uygun" : count + " kontrol bildirimi";
   app.button(link.optString("title") + " · " + status, () -> {
    if (sheet == null) openLinked(link); else showCheck(sheet, java.util.Collections.emptyList(), () -> preflight(id));
   });
  });
 }

 private void revisions(ProductionSheet sheet, Runnable back) {
  JSONArray versions = array(object(SHEETS), sheet.key);
  app.page(sheet.title + " · Revizyonlar");
  app.pageBack = back;
  if (versions.length() < 2) app.note("Pozu değiştirip yeniden imalat föyü oluşturduğunda karşılaştırma burada görünür.");
  SimpleDateFormat format = new SimpleDateFormat("dd.MM.yyyy HH:mm", new Locale("tr", "TR"));
  for (int i = versions.length() - 2; i >= 0; i--) {
   JSONObject v = versions.optJSONObject(i);
   try {
    ProductionSheet before = ProductionSheet.read(v.getJSONObject("sheet"));
    String time = format.format(new Date(v.optLong("time")));
    app.button(time + " · " + ProductionSheet.dimensions(before.width, before.height), () ->
     difference(before, sheet, () -> revisions(sheet, back)));
   } catch (JSONException | RuntimeException error) { app.pdfMessage("Bir revizyon okunamadı."); }
  }
 }

 private void difference(ProductionSheet a, ProductionSheet b, Runnable back) {
  app.page(b.title + " · Revizyon karşılaştırma");
  app.pageBack = back;
  app.note("Önceki " + ProductionSheet.dimensions(a.width, a.height) + "\nGüncel " + ProductionSheet.dimensions(b.width, b.height));
  LinearLayout drawings = new LinearLayout(app);
  app.body.addView(drawings, new LinearLayout.LayoutParams(-1, app.dp(150)));
  drawings.addView(wireframe(a), new LinearLayout.LayoutParams(0, -1, 1));
  drawings.addView(wireframe(b), new LinearLayout.LayoutParams(0, -1, 1));
  app.note("Yeniden kullanım için profili, rengi ve uç yönlerini tezgâhta teyit edin.");
  for (String[] row : ProductionSheet.compare(a, b)) app.note(row[0] + " · " + row[1] + " · " + row[2] + " adet");
 }

 View wireframe(ProductionSheet sheet) {
  return new View(app) {
   final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
   @Override protected void onDraw(Canvas canvas) {
    if (sheet.geometry.isEmpty()) return;
    double minX = 0, maxX = 0, minY = 0, maxY = 0;
    for (ProductionFiles.Segment line : sheet.geometry) {
     minX = Math.min(minX, Math.min(line.x1, line.x2)); maxX = Math.max(maxX, Math.max(line.x1, line.x2));
     minY = Math.min(minY, Math.min(line.y1, line.y2)); maxY = Math.max(maxY, Math.max(line.y1, line.y2));
    }
    double scale = Math.min((getWidth() - 16d) / Math.max(1, maxX - minX), (getHeight() - 16d) / Math.max(1, maxY - minY));
    pen.setStrokeWidth(2);
    for (ProductionFiles.Segment line : sheet.geometry) {
     pen.setColor(line.layer.equals("CAM") ? 0xff5ccbe6 : 0xffdae9f3);
     canvas.drawLine((float) (8 + (line.x1 - minX) * scale), (float) (8 + (maxY - line.y1) * scale),
      (float) (8 + (line.x2 - minX) * scale), (float) (8 + (maxY - line.y2) * scale), pen);
    }
   }
  };
 }

 private void order(String id) {
  JSONObject job = job(id);
  List<ProductionSheet> sheets = linkedSheets(job);
  JSONObject links = job.optJSONObject("positions");
  showOrder(job.optString("name"), sheets, () -> detail(id));
  if (links != null && links.length() > sheets.size())
   app.note((links.length() - sheets.size()) + " pozun föyü eksik. Bu pozlar sipariş miktarına eklenmedi.");
 }

 private void showOrder(String title, List<ProductionSheet> sheets, Runnable back) {
  app.page(title + " · Malzeme sipariş listesi");
  app.pageBack = back;
  if (sheets.isEmpty()) { app.note("Sipariş listesi için işe en az bir tamamlanmış imalat föyü ekleyin."); return; }
  try {
   List<Object[]> rows = ProductionSheets.orderRows(sheets);
   app.button("Sipariş listesini Excel al", () -> excel(title + "-siparis.xlsx", "Sipariş", rows));
   app.button("Çubuk stok planını Excel al", () -> {
    try { excel(title + "-stok.xlsx", "Stok", ProductionSheets.stockRows(sheets)); }
    catch (IllegalArgumentException error) { app.pdfMessage(error.getMessage()); }
   });
   for (int i = 1; i < rows.size(); i++) {
    Object[] row = rows.get(i);
    List<String> columns = new ArrayList<>();
    for (Object part : row) if (!String.valueOf(part).isEmpty()) columns.add(String.valueOf(part));
    app.note(android.text.TextUtils.join(" · ", columns));
   }
  } catch (IllegalArgumentException error) { app.note(error.getMessage()); }
 }

 private void installation(String id) {
  JSONObject job = job(id);
  app.page(job.optString("name") + " · Montaj takibi");
  app.pageBack = () -> detail(id);
  app.button("Montaj fotoğrafları", () -> photos(id, false));
  JSONObject positions = job.optJSONObject("positions");
  if (positions == null || positions.length() == 0) { app.note("Montaj takibi için işe poz ekleyin."); return; }
  List<String> keys = new ArrayList<>();
  positions.keys().forEachRemaining(keys::add);
  keys.sort(Comparator.comparing(key -> positions.optJSONObject(key).optString("place")));
  for (String key : keys) {
   JSONObject row = positions.optJSONObject(key);
   app.button(row.optString("place", "Konum bekliyor") + " · " + row.optString("title") + " · "
    + row.optString("status", "Bekliyor"), () -> editInstallation(id, key, row));
  }
 }

 private void editInstallation(String id, String key, JSONObject row) {
  app.page(row.optString("title") + " · Montaj");
  app.pageBack = () -> installation(id);
  EditText place = app.input("Kat / cephe / oda", row.optString("place"));
  EditText missing = app.input("Eksik parça ve montaj notu", row.optString("missing"));
  for (String state : new String[]{"Bekliyor", "Eksik var", "Montaj tamam"}) app.button(state + " olarak kaydet", () -> {
   JSONObject current = job(id);
   change(row, "place", text(place)); change(row, "missing", text(missing)); change(row, "status", state);
   change(current.optJSONObject("positions"), key, row);
   saveJob(id, current);
   ProductionSheet sheet=latest(key);
   try { trace(key,sheet == null ? "" : revision(sheet),"Montaj",state + " · " + text(place)); }
   catch (JSONException error) { app.pdfMessage("Montaj revizyonu okunamadı."); }
   installation(id);
  });
  app.button("Fotoğraflı montaj geri bildirimi", () -> intelligence.feedback(id, key));
  app.button("Benzer montajları bul", () -> intelligence.related(id, key, () -> editInstallation(id, key, row)));
  app.button("Pozun çizimini aç", () -> openLinked(row));
 }

 void fromQr(String title) {
  List<String> ids = new ArrayList<>(), positions = new ArrayList<>(), labels = new ArrayList<>();
  JSONObject jobs = object(JOBS);
  jobs.keys().forEachRemaining(id -> {
   JSONObject j = jobs.optJSONObject(id), rows = j.optJSONObject("positions");
   if (rows != null) rows.keys().forEachRemaining(key -> {
    JSONObject link = rows.optJSONObject(key);
    if (title.equalsIgnoreCase(link.optString("title"))) {
     ids.add(id); positions.add(key); labels.add(j.optString("name") + " · " + link.optString("place", "Konum bekliyor"));
    }
   });
  });
  if (ids.isEmpty()) { app.pdfMessage("Bu poz bir montaj işine eklenmemiş."); return; }
  new AlertDialog.Builder(app).setTitle("Montaj konumunu aç").setItems(labels.toArray(new String[0]), (d, i) ->
   editInstallation(ids.get(i), positions.get(i), job(ids.get(i)).optJSONObject("positions").optJSONObject(positions.get(i))))
   .setNegativeButton("Kapat", null).show();
 }

 void offlineCapture() {
  EditText name = new EditText(app);
  name.setHint("Yeni keşif adı");
  name.setSingleLine(true);
  AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Çevrimdışı keşif").setView(name)
   .setNegativeButton("Vazgeç", null).setPositiveButton("Oluştur", null).create();
  dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   String title = text(name);
   if (title.isEmpty() || title.length() > 90) { name.setError("1–90 karakter arası bir keşif adı yazın."); return; }
   String id = UUID.randomUUID().toString();
   JSONObject item = new JSONObject();
   change(item, "name", title);
   change(item, "stage", 0);
   saveJob(id, item);
   dialog.dismiss();
   offlinePhotos(id);
  }));
  dialog.show();
 }

 private void offlinePhotos(String id) {
  JSONObject item = job(id);
  if (item == null || app.isFinishing() || app.isDestroyed()) return;
  JSONArray photos = array(item, "photos");
  List<String> actions = new ArrayList<>();
  actions.add("Kameradan fotoğraf çek");
  actions.add("Galeriden fotoğraf ekle");
  for (int i = 0; i < photos.length(); i++) actions.add("Fotoğraf " + (i + 1) + " · " + array(photos.optJSONObject(i), "pins").length() + " not");
  new AlertDialog.Builder(app).setTitle(item.optString("name") + " · Cihaza kaydedildi")
   .setItems(actions.toArray(new String[0]), (d, index) -> {
    if (index < 2) pick(id, true, index == 0, true);
    else offlinePreview(id, photos.optJSONObject(index - 2));
   }).setNegativeButton("Bitir", null).show();
 }

 private void offlinePreview(String id, JSONObject photo) {
  Bitmap image = BitmapFactory.decodeFile(imageFile(photo.optString("id")).getPath());
  if (image == null) { app.pdfMessage("Keşif fotoğrafı açılamadı."); offlinePhotos(id); return; }
  JSONArray pins = array(photo, "pins");
  LinearLayout content = new LinearLayout(app);
  content.setOrientation(LinearLayout.VERTICAL);
  android.widget.TextView instructions = new android.widget.TextView(app);
  instructions.setPadding(app.dp(12), app.dp(8), app.dp(12), app.dp(8));
  instructions.setText("Fotoğrafta bir noktaya dokunup ölçü veya not ekle. Çizime aktarmak için oturum açınca İmalat iş panosunu kullan.");
  content.addView(instructions);
  AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Keşif fotoğrafı").setView(content)
   .setNegativeButton("Fotoğraflara dön", (d, which) -> offlinePhotos(id)).create();
  content.addView(annotated(image, pins, (x, y) -> {
   dialog.dismiss();
   pin(id, photo, x, y, -1, () -> offlinePreview(id, photo));
  }), new LinearLayout.LayoutParams(-1, app.dp(270)));
  if (pins.length() > 0) {
   android.widget.Button list = new android.widget.Button(app);
   list.setText("Ölçü ve notları düzenle");
   content.addView(list);
   list.setOnClickListener(view -> {
    String[] labels = new String[pins.length()];
    for (int i = 0; i < labels.length; i++) labels[i] = pinLabel(pins.optJSONObject(i));
    new AlertDialog.Builder(app).setTitle("Fotoğraf notları").setItems(labels, (d, i) -> {
     JSONObject point = pins.optJSONObject(i);
     dialog.dismiss();
     pin(id, photo, point.optDouble("x"), point.optDouble("y"), i, () -> offlinePreview(id, photo));
    }).setNegativeButton("Kapat", null).show();
   });
  }
  dialog.setOnDismissListener(d -> image.recycle());
  dialog.show();
 }

 void photos(String id, boolean survey) {
  JSONObject job = job(id);
  app.page(job.optString("name") + (survey ? " · Yerinde keşif" : " · Montaj fotoğrafları"));
  app.pageBack = survey ? () -> detail(id) : () -> installation(id);
  app.button("Kameradan fotoğraf çek", () -> pick(id, survey, true));
  app.button("Galeriden fotoğraf ekle", () -> pick(id, survey, false));
  JSONArray photos = array(job, "photos");
  for (int i = 0; i < photos.length(); i++) {
   JSONObject photo = photos.optJSONObject(i);
   if (photo != null && photo.optBoolean("survey") == survey) {
    app.button("Fotoğraf " + (i + 1) + " · " + array(photo, "pins").length() + " not", () -> photo(id, photo));
   }
  }
 }

 private void pick(String id, boolean survey, boolean capture) { pick(id, survey, capture, false); }

 private void pick(String id, boolean survey, boolean capture, boolean offline) {
  try {
   imageJob = id;
   fieldPhoto = survey;
   offlinePhoto = offline;
   camera = capture ? app.cameraFile() : null;
   prefs.edit().putString("production.imageJob", imageJob).putBoolean("production.fieldPhoto", fieldPhoto).putBoolean("production.offlinePhoto", offlinePhoto)
    .putString("production.cameraUri", camera == null ? "" : camera.toString()).apply();
   if (capture) app.capturePhoto(camera, CAMERA);
   else app.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
    .addCategory(Intent.CATEGORY_OPENABLE), PICK);
  } catch (IOException | RuntimeException error) { app.pdfMessage("Fotoğraf seçici açılamadı."); }
 }

 File imageFile(String id) {
  return new File(app.getFilesDir(), "production-photo-" + UUID.fromString(id) + ".jpg");
 }

 void photo(String id, JSONObject photo) {
  Bitmap bitmap = BitmapFactory.decodeFile(imageFile(photo.optString("id")).getPath());
  boolean survey = photo.optBoolean("survey");
  if (bitmap == null) { app.pdfMessage("Fotoğraf açılamadı."); return; }
  app.page(survey ? "Keşif fotoğrafı" : "Montaj fotoğrafı");
  app.pageBack = () -> photos(id, survey);
  app.note("Ölçü veya not eklemek için fotoğrafta ilgili noktaya dokun.");
  JSONArray pins = array(photo, "pins");
  app.body.addView(annotated(bitmap, pins, (x, y) -> pin(id, photo, x, y, -1)),
   new LinearLayout.LayoutParams(-1, app.dp(290)));
  for (int i = 0; i < pins.length(); i++) {
   int index = i;
   JSONObject pin = pins.optJSONObject(i);
   app.button((i + 1) + " · " + pinLabel(pin), () -> pin(id, photo, pin.optDouble("x"), pin.optDouble("y"), index));
  }
  if (survey) {
   app.button("Çizim taslağına aktar", () -> transfer(id, photo, bitmap));
   app.button("Fotoğrafa sesli ölçü ekle", () -> intelligence.survey(id, photo, photo.optString("speechTranscript", photo.optString("speech"))));
   app.button("Fotoğrafta balkon renklerini göster", () -> intelligence.choosePreview(id, photo));
  } else app.button("Bu fotoğrafı pozun montaj notuna bağla", () -> intelligence.chooseFeedback(id, photo));
 }

 private interface PointTap { void at(double x, double y); }

 private View annotated(Bitmap bitmap, JSONArray pins, PointTap touched) {
  return new View(app) {
   final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
   final RectF area = new RectF();
   @Override protected void onDraw(Canvas canvas) {
    float scale = Math.min((float) getWidth() / bitmap.getWidth(), (float) getHeight() / bitmap.getHeight());
    float w = bitmap.getWidth() * scale, h = bitmap.getHeight() * scale;
    area.set((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
    canvas.drawBitmap(bitmap, null, area, pen);
    for (int i = 0; i < pins.length(); i++) {
     JSONObject pin = pins.optJSONObject(i);
     float x = area.left + (float) pin.optDouble("x") * area.width(), y = area.top + (float) pin.optDouble("y") * area.height();
     pen.setColor(0xff17877b);
     canvas.drawCircle(x, y, app.dp(12), pen);
     pen.setTextSize(app.dp(13)); pen.setTextAlign(Paint.Align.CENTER); pen.setColor(0xffffffff);
     canvas.drawText(String.valueOf(i + 1), x, y + app.dp(4), pen);
    }
   }
   @Override public boolean onTouchEvent(MotionEvent event) {
    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) return area.contains(event.getX(), event.getY());
    if (event.getActionMasked() == MotionEvent.ACTION_UP && area.contains(event.getX(), event.getY())) {
     performClick();
     touched.at((event.getX() - area.left) / area.width(), (event.getY() - area.top) / area.height());
    }
    return true;
   }
   @Override public boolean performClick() { super.performClick(); return true; }
  };
 }

 private static String pinLabel(JSONObject pin) {
  String note = pin.optString("note");
  int w = pin.optInt("w"), h = pin.optInt("h");
  String sizes = (w > 0 ? "En " + ShopDimensions.mm(w) + " mm " : "") + (h > 0 ? "Boy " + ShopDimensions.mm(h) + " mm" : "");
  return (note + " " + sizes).trim();
 }

 private void pin(String id, JSONObject photo, double x, double y, int index) {
  pin(id, photo, x, y, index, () -> photo(id, photo));
 }

 private void pin(String id, JSONObject photo, double x, double y, int index, Runnable reopen) {
  JSONArray pins = array(photo, "pins");
  JSONObject old = pins.optJSONObject(index);
  LinearLayout form = new LinearLayout(app);
  form.setOrientation(LinearLayout.VERTICAL);
  form.setPadding(app.dp(14), 0, app.dp(14), 0);
  EditText note = app.input(form, "Not", old == null ? "" : old.optString("note"));
  EditText w = app.input(form, "En (mm)", old == null || old.optInt("w") == 0 ? "" : ShopDimensions.mm(old.optInt("w")));
  EditText h = app.input(form, "Boy (mm)", old == null || old.optInt("h") == 0 ? "" : ShopDimensions.mm(old.optInt("h")));
  w.setInputType(DECIMAL); h.setInputType(DECIMAL);
  AlertDialog.Builder builder = new AlertDialog.Builder(app).setTitle("Fotoğraf notu").setView(form)
   .setNegativeButton("Vazgeç", (dialog, button) -> reopen.run()).setPositiveButton("Kaydet", null);
  if (index >= 0) builder.setNeutralButton("Notu kaldır", (d, i) -> {
   pins.remove(index); change(photo, "pins", pins); replacePhoto(id, photo); reopen.run();
  });
  AlertDialog dialog = builder.create();
  dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   try {
    int width = measure(w), height = measure(h);
    String label = text(note);
    if (label.length() > 240 || label.isEmpty() && width == 0 && height == 0)
     throw new IllegalArgumentException("Bir not veya ölçü girin.");
    JSONObject entry = new JSONObject().put("x", x).put("y", y).put("w", width).put("h", height).put("note", label);
    if (index < 0) pins.put(entry); else pins.put(index, entry);
    change(photo, "pins", pins); replacePhoto(id, photo);
    dialog.dismiss(); reopen.run();
   } catch (JSONException | IllegalArgumentException error) { app.pdfMessage(error.getMessage()); }
  }));
  dialog.show();
 }

 void replacePhoto(String id, JSONObject photo) {
  JSONObject job = job(id);
  JSONArray photos = array(job, "photos");
  for (int i = 0; i < photos.length(); i++) if (photos.optJSONObject(i).optString("id").equals(photo.optString("id"))) {
   try { photos.put(i, photo); }
   catch (JSONException error) { throw new IllegalStateException(error); }
   break;
  }
  change(job, "photos", photos);
  saveJob(id, job);
 }

 private void transfer(String id, JSONObject photo, Bitmap bitmap) {
  JSONArray pins = array(photo, "pins");
  List<JSONObject> measurements = new ArrayList<>();
  List<String> labels = new ArrayList<>();
  measurements.add(new JSONObject()); labels.add("Ölçüleri çizimde gireceğim");
  StringBuilder notes = new StringBuilder();
  for (int i = 0; i < pins.length(); i++) {
   JSONObject point = pins.optJSONObject(i);
   String label = pinLabel(point);
   if (notes.length() > 0) notes.append('\n');
   notes.append(i + 1).append(" · ").append(label);
   if (point.optInt("w") > 0 || point.optInt("h") > 0) { measurements.add(point); labels.add(label); }
  }
  new AlertDialog.Builder(app).setTitle("Dış ölçü olarak aktarılacak not")
   .setItems(labels.toArray(new String[0]), (d, index) -> {
    JSONObject p = measurements.get(index);
    app.createFromSurvey(id, bitmap, p.optInt("w"), p.optInt("h"), notes.toString());
   }).setNegativeButton("Vazgeç", null).show();
 }

 private static int measure(EditText value) {
  if (text(value).isEmpty()) return 0;
  int length = ShopDimensions.tenths(text(value), "Ölçü");
  if (length <= 0) throw new IllegalArgumentException("Ölçü sıfırdan büyük olmalı.");
  return length;
 }

 private static String text(EditText field) { return field.getText().toString().trim(); }

 void excel(String name, String sheet, List<Object[]> rows) {
  try {
   export(name, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", ProductionFiles.excel(sheet, rows));
  } catch (IOException error) { app.pdfMessage("Excel tablosu hazırlanamadı."); }
 }

 void export(String name, String type, byte[] payload) {
  if (pendingExport != null && pendingExport.exists()) { app.pdfMessage("Önce açık dışa aktarma işlemini tamamlayın."); return; }
  try {
   pendingExport = File.createTempFile("production_", ".tmp", app.getCacheDir());
   try (FileOutputStream out = new FileOutputStream(pendingExport)) { out.write(payload); }
   prefs.edit().putString("production.pendingExport", pendingExport.getName()).apply();
   app.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(type)
    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, name.replace('/', '-').replace('\\', '-')), EXPORT);
  } catch (IOException | RuntimeException error) {
   clearExport();
   app.pdfMessage("Dışa aktarma ekranı açılamadı.");
  }
 }

 private void clearExport() {
  if (pendingExport != null) pendingExport.delete();
  pendingExport = null;
  exportPosition = "";
  exportRevision = "";
  prefs.edit().remove("production.pendingExport").remove("production.pendingPosition")
   .remove("production.pendingRevision").apply();
 }

 boolean result(int request, int status, Intent data) {
  if (request == WorkshopIntelligence.SPEECH) return intelligence.voiceResult(status, data);
  if (request != PICK && request != CAMERA && request != EXPORT) return false;
  if (request == EXPORT) {
   try {
    if (status != Activity.RESULT_OK || data == null || data.getData() == null || pendingExport == null) return true;
    try (java.io.InputStream in = new java.io.FileInputStream(pendingExport);
         OutputStream out = app.getContentResolver().openOutputStream(data.getData())) {
     if (out == null) throw new IOException();
     byte[] buffer = new byte[8192];
     for (int count; (count = in.read(buffer)) >= 0;) out.write(buffer, 0, count);
    }
    if (!exportPosition.isEmpty()) trace(exportPosition,exportRevision,"Kesim tablosu","Excel kaydedildi");
    app.pdfMessage("Dosya kaydedildi.");
   } catch (IOException | RuntimeException error) { app.pdfMessage("Dosya kaydedilemedi."); }
   finally { clearExport(); }
   return true;
  }
  Uri source = request == CAMERA ? camera : data == null ? null : data.getData();
  try {
   if (!validJob(imageJob)) return true;
   if (status != Activity.RESULT_OK || source == null) {
    if (offlinePhoto) offlinePhotos(imageJob);
    return true;
   }
   Bitmap raw = app.decodeSampledPhoto(source);
   if (raw == null) throw new IOException();
   Bitmap preview = CutPhotoReader.thumbnail(raw, 1400);
   String photoId = UUID.randomUUID().toString();
   AtomicFile file = new AtomicFile(imageFile(photoId));
   FileOutputStream out = file.startWrite();
   try {
    if (!preview.compress(Bitmap.CompressFormat.JPEG, 85, out)) throw new IOException();
    file.finishWrite(out);
   } catch (IOException error) { file.failWrite(out); throw error; }
   finally { if (preview != raw) preview.recycle(); raw.recycle(); }
   JSONObject photo = new JSONObject().put("id", photoId).put("survey", fieldPhoto).put("pins", new JSONArray());
   JSONObject job = job(imageJob);
   change(job, "photos", array(job, "photos").put(photo));
   saveJob(imageJob, job);
   if (offlinePhoto) offlinePreview(imageJob, photo); else photo(imageJob, photo);
  } catch (IOException | JSONException | RuntimeException error) { app.pdfMessage("Fotoğraf kaydedilemedi."); }
  finally {
   if (request == CAMERA && source != null) try { app.getContentResolver().delete(source, null, null); }
   catch (RuntimeException ignored) { }
   prefs.edit().remove("production.imageJob").remove("production.cameraUri").remove("production.offlinePhoto").apply();
   camera = null;
  }
  return true;
 }
}
