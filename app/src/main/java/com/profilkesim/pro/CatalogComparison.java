package com.profilkesim.pro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.EditText;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class CatalogComparison {
 static final int OLD = 151, NEW = 152;
 private static final Pattern LINE = Pattern.compile(
  "^\\s*([\\p{L}0-9][\\p{L}0-9 ._/-]{0,34})\\s*[|;\\t]\\s*([^|;\\t]+?)\\s*[|;\\t]\\s*([+−-]?\\d+(?:[.,]\\d+)?)\\s*(?:mm)?(?:\\s*[|;\\t]\\s*(.+))?$",
  Pattern.CASE_INSENSITIVE);
 private static final Pattern PAY = Pattern.compile(
  "(?iu)(?:profil\\s+yüzü|kesim\\s+payı|boy\\s+düzeltmesi|pay)\\s*[:=]?\\s*([+−-]?\\d+(?:[.,]\\d+)?)\\s*mm");
 private final MainActivity app;
 private final WorkshopCatalog catalog;
 private String system;
 private String previous = "", latest = "", oldRevision = "", newRevision = "";
 private EditText oldInput, newInput, oldVersion, newVersion;
 private boolean scanning;

 CatalogComparison(MainActivity app, WorkshopCatalog catalog) { this.app = app; this.catalog = catalog; }

 void show(String group) {
  if (!group.equals(system)) { previous = ""; latest = ""; oldRevision = ""; newRevision = ""; }
  system = group;
  form();
 }

 private void form() {
  app.page("Katalog föylerini karşılaştır");
  app.pageBack = () -> app.extras().catalogs();
  app.note("Her satıra kod | profil adı | pay (mm) | sayfa girin. PDF yüklediğinizde açıkça belirtilen paylar aday olarak alınır. Föyle karşılaştırıp satırları düzeltebilirsiniz.");
  oldVersion = app.input("Önceki katalog sürümü / dosya adı", oldRevision);
  oldInput = app.input("Önceki föy satırları", previous);
  newVersion = app.input("Yeni katalog sürümü / dosya adı", newRevision);
  newInput = app.input("Yeni föy satırları", latest);
  oldInput.setMinLines(3);
  newInput.setMinLines(3);
  app.button("Drive veya cihazdan önceki PDF’yi tara", () -> pick(OLD));
  app.button("Drive veya cihazdan yeni PDF’yi tara", () -> pick(NEW));
  app.button("Farkları göster", () -> {
   remember();
   try { differences(read(previous), read(latest)); }
   catch (IllegalArgumentException e) { app.pdfMessage(e.getMessage()); }
  });
 }

 private void remember() {
  previous = oldInput.getText().toString();
  latest = newInput.getText().toString();
  oldRevision = oldVersion.getText().toString().trim();
  newRevision = newVersion.getText().toString().trim();
 }

 private String fileName(Uri source) {
  String column = android.provider.OpenableColumns.DISPLAY_NAME;
  try (android.database.Cursor rows = app.getContentResolver().query(source,new String[]{column},null,null,null)) {
   if (rows != null && rows.moveToFirst() && rows.getString(0) != null)
    return rows.getString(0).replaceAll("[|;\\p{Cntrl}]", " ").trim();
  } catch (RuntimeException ignored) { }
  return "";
 }

 private void pick(int request) {
  if (scanning) return;
  remember();
  app.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/pdf")
   .addCategory(Intent.CATEGORY_OPENABLE), request);
 }

 boolean result(int request, int status, Intent data) {
  if (request != OLD && request != NEW) return false;
  if (status != Activity.RESULT_OK || data == null || data.getData() == null || system == null) return true;
  Uri source = data.getData();
  String requestedSystem = system;
  scanning = true;
  android.app.ProgressDialog progress = android.app.ProgressDialog.show(app, "Katalog taranıyor", "PDF sayfalarındaki profil satırları okunuyor…", true, false);
  new Thread(() -> {
   List<CutDocumentPages.Page> pages = java.util.Collections.emptyList();
   try (com.google.mlkit.vision.text.TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
    pages = CutDocumentPages.read(app, source, 100);
    List<String> candidates = new ArrayList<>();
    String file = fileName(source);
    for (CutDocumentPages.Page page : pages) {
     String ocr = Tasks.await(recognizer.process(InputImage.fromFilePath(app, page.uri)), 45, java.util.concurrent.TimeUnit.SECONDS).getText();
     candidates.addAll(extract(ocr, page.label));
    }
    String prepared = android.text.TextUtils.join("\n", candidates);
    app.runOnUiThread(() -> {
     if (app.isFinishing() || app.isDestroyed() || !requestedSystem.equals(system)) return;
     if (prepared.isEmpty()) app.pdfMessage("Açıkça belirtilen kod ve pay satırı bulunamadı. İlgili sayfayı föyden elle girin.");
     else {
      (request == OLD ? oldInput : newInput).setText(prepared);
      EditText revision = request == OLD ? oldVersion : newVersion;
      if (revision.getText().toString().trim().isEmpty() && !file.isEmpty()) revision.setText(file);
     }
    });
   } catch (Exception e) {
    app.runOnUiThread(() -> { if (!app.isDestroyed()) app.pdfMessage("PDF taranamadı. En fazla 100 sayfalık bir föy seçin."); });
   } finally {
    for (CutDocumentPages.Page page : pages) CutDocumentPages.deleteRendered(app, page.uri);
    app.runOnUiThread(() -> { scanning = false; if (!app.isDestroyed()) progress.dismiss(); });
   }
  }, "catalog-pdf").start();
  return true;
 }

 static final class Row {
  final String code, name, source;
  final int pay;
  Row(String code, String name, int pay, String source) { this.code=code; this.name=name; this.pay=pay; this.source=source; }
  String display() { return name + " · " + ShopDimensions.mm(pay) + " mm" + (source.isEmpty() ? "" : " · " + source); }
 }

 static Map<String, Row> read(String input) {
  Map<String, Row> rows = new LinkedHashMap<>();
  int line = 0;
  for (String raw : input.split("\\R")) {
   line++;
   if (raw.trim().isEmpty()) continue;
   Matcher fields = LINE.matcher(raw);
   if (!fields.matches()) throw new IllegalArgumentException(line + ". satırı kod | profil adı | pay | sayfa biçiminde yazın.");
   String code = fields.group(1).trim().toUpperCase(Locale.ROOT);
   String name = fields.group(2).trim(), source = fields.group(4) == null ? "" : fields.group(4).trim();
   int pay = ShopDimensions.tenths(fields.group(3).replace('−', '-'), "Profil payı");
   Row old = rows.putIfAbsent(code, new Row(code, name, pay, source));
   if (old != null && (!old.name.equals(name) || old.pay != pay))
    throw new IllegalArgumentException(code + " birden fazla farklı değerle yazılmış. Föyü kontrol edin.");
  }
  return rows;
 }

 private static List<String> extract(String text, String page) {
  List<String> rows = new ArrayList<>();
  for (String line : text.split("\\R")) {
   Matcher pay = PAY.matcher(line);
   if (!pay.find()) continue;
   String[] head = line.substring(0, pay.start()).trim().split("\\s+", 2);
   if (head.length != 2 || !head[0].matches("(?=.*[0-9])[0-9A-Za-z._/-]{3,25}")) continue;
   String name = head[1].replaceAll("[|;\\t]", " ").replaceAll("[:=–-]+$", "").trim();
   if (!name.isEmpty()) rows.add(head[0] + " | " + name + " | " + pay.group(1) + " | " + page.replaceAll("[|;\\t]", " "));
  }
  return rows;
 }

 private void differences(Map<String, Row> oldRows, Map<String, Row> newRows) {
  if (oldRows.isEmpty() || newRows.isEmpty()) { app.pdfMessage("Karşılaştırmak için iki föye de satır ekleyin."); return; }
  app.page("Katalog değişiklikleri");
  app.pageBack = this::form;
  TreeSet<String> codes = new TreeSet<>(oldRows.keySet());
  codes.addAll(newRows.keySet());
  boolean changed = false;
  for (String code : codes) {
   Row before = oldRows.get(code), after = newRows.get(code);
   if (before != null && after != null && before.name.equals(after.name) && before.pay == after.pay) continue;
   changed = true;
   app.note(code + "\nÖnceki · " + (before == null ? "Föyde yer almıyor" : before.display())
    + "\nYeni · " + (after == null ? "Föyde yer almıyor" : after.display()));
   List<ProductionSheet> affected = app.production().usingCatalogCode(system,code);
   if (!affected.isEmpty()) app.note("Etkilenebilecek kayıtlı pozlar · " + android.text.TextUtils.join(", ",
    affected.stream().map(sheet -> sheet.title).collect(java.util.stream.Collectors.toList())));
   if (after != null && app.extras().catalogSupports(system, code))
    app.button(code + " değişikliğini onayla", () -> confirm(code, after));
   else if (after != null) app.note("Bu kod sistemin profil seçim listesine eklenmeden imalatta kullanılamaz.");
  }
  if (!changed) app.note("Girilen satırlarda ad veya pay farkı yok.");
 }

 private void confirm(String code, Row row) {
  boolean albert = system.startsWith("ALBERT_");
  if (row.name.length() > 80 || (albert ? Math.abs((long)row.pay) > 1000 : row.pay <= 0 || row.pay > 3000)
      || "ALBERT_TAM".equals(system) && row.pay % 10 != 0) {
   app.pdfMessage("Bu pay veya isim, seçilen katalog sisteminin sınırlarına uymuyor.");
   return;
  }
  if (newRevision.isEmpty() || row.source.isEmpty()) {
   app.pdfMessage("Uygulamadan önce yeni katalog sürümünü ve kaynak sayfayı girin.");
   return;
  }
  String source = newRevision + " · " + row.source;
  new AlertDialog.Builder(app).setTitle(code + " · Kataloğa kaydet")
   .setMessage(row.display() + "\nKatalog sürümü · " + newRevision).setNegativeButton("Vazgeç", null).setPositiveButton("Onayla", (d, which) -> {
    try { catalog.save(system, code, row.name, row.pay, source); app.pdfMessage("Katalog sürümü güncellendi."); }
    catch (org.json.JSONException | IllegalArgumentException e) { app.pdfMessage(e.getMessage()); }
   }).show();
 }
}
