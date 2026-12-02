package com.profilkesim.pro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.text.InputType;
import android.util.Base64;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class WorkshopExtras {
 private static final String INVENTORY = "workshop.inventory";
 private static final int DECIMAL = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
 private static final int PICK_QR = 141, CAMERA_QR = 142;
 private final MainActivity app;
 private final SharedPreferences prefs;
 private final WorkshopCatalog catalog;
 private final WorkshopSync sync;
 private final CatalogComparison comparison;
 private Uri qrCameraPhoto;

 WorkshopExtras(MainActivity app) {
  this.app = app;
  prefs = app.getPreferences(Activity.MODE_PRIVATE);
  catalog = new WorkshopCatalog(prefs);
  sync = new WorkshopSync(app);
  comparison = new CatalogComparison(app, catalog);
 }

 WorkshopCatalog catalog() { return catalog; }
 CatalogComparison comparison() { return comparison; }

 void home() {
  app.page("Atölye araçları");
  app.pageBack = app::home;
  app.button("İmalat iş panosu", () -> app.production().board());
  app.button("Atölye Hafızası", () -> app.production().memory(""));
  app.button("Siparişleri birlikte kes", () -> app.production().batch());
  app.button("Profil artığı deposu", this::inventory);
  app.button("Marka katalogları", this::catalogs);
  app.button("QR etiketi oku", this::labels);
  app.button("Android–PC proje eşitleme", sync::show);
  app.button("Ana menü", app::home);
 }

 private JSONObject stockState() {
  try { return new JSONObject(prefs.getString(INVENTORY, "{}")); }
  catch (JSONException error) { throw new IllegalArgumentException("Artık deposu okunamadı.", error); }
 }

 List<WorkshopStock.Remnant> remnants() {
  List<WorkshopStock.Remnant> result = new ArrayList<>();
  JSONArray rows = stockState().optJSONArray("rows");
  if (rows != null) for (int i = 0; i < rows.length(); i++) {
   JSONObject row = rows.optJSONObject(i);
   if (row == null || row.optInt("length") <= 0) continue;
   result.add(new WorkshopStock.Remnant(row.optString("id"), row.optString("profile"),
    row.optString("color"), row.optInt("length")));
  }
  return result;
 }

 private void storeStock(List<WorkshopStock.Remnant> rows, JSONArray committed) throws JSONException {
  JSONArray serialized = new JSONArray();
  for (WorkshopStock.Remnant row : rows)
   serialized.put(new JSONObject().put("id", row.id).put("profile", row.profile)
    .put("color", row.color).put("length", row.length));
  if (!prefs.edit().putString(INVENTORY, new JSONObject().put("rows", serialized)
   .put("completed", committed).toString()).commit()) throw new IllegalArgumentException("Artık deposu kaydedilemedi.");
 }

 private JSONArray completed() {
  JSONArray completed = stockState().optJSONArray("completed");
  return completed == null ? new JSONArray() : completed;
 }

 private void inventory() {
  app.page("Profil artığı deposu");
  app.pageBack = this::home;
  app.button("Profil artığı kaydet", () -> editRemnant(null));
  List<WorkshopStock.Remnant> rows = remnants();
  if (rows.isEmpty()) app.note("Kayıtlı profil artığı yok.");
  for (WorkshopStock.Remnant row : rows) {
   app.button(row.profile + " · " + row.color + " · " + ShopDimensions.mm(row.length) + " mm", () -> editRemnant(row));
  }
  app.button("Atölye araçlarına dön", this::home);
 }

 private void editRemnant(WorkshopStock.Remnant prior) {
  app.page(prior == null ? "Profil artığı kaydet" : "Profil artığını düzenle");
  app.pageBack = this::inventory;
  EditText code = app.input("Profil kodu", prior == null ? "" : prior.profile);
  EditText finish = app.input("Renk", prior == null ? "" : prior.color);
  EditText length = numeric("Kalan boy (mm)", prior == null ? "" : ShopDimensions.mm(prior.length));
  app.button("Kaydet", () -> {
   try {
    String profile = text(code), color = text(finish);
    int size = ShopDimensions.tenths(text(length), "Kalan boy");
    if (profile.isEmpty() || color.isEmpty() || profile.length() > 60 || color.length() > 60 || size <= 0)
     throw new IllegalArgumentException("Profil kodu, renk ve pozitif kalan boy girin.");
    List<WorkshopStock.Remnant> rows = remnants();
    if (prior != null) rows.removeIf(row -> row.id.equals(prior.id));
    rows.add(new WorkshopStock.Remnant(prior == null ? UUID.randomUUID().toString() : prior.id, profile, color, size));
    storeStock(rows, completed());
    inventory();
   } catch (IllegalArgumentException | JSONException error) { app.pdfMessage(error.getMessage()); }
  });
  if (prior != null) app.button("Artığı depodan çıkar", () -> new AlertDialog.Builder(app)
   .setMessage("Bu profil artığı depodan çıkarılsın mı?").setNegativeButton("Vazgeç", null)
   .setPositiveButton("Çıkar", (d, i) -> {
    try {
     List<WorkshopStock.Remnant> rows = remnants();
     rows.removeIf(row -> row.id.equals(prior.id));
     storeStock(rows, completed());
     inventory();
    } catch (IllegalArgumentException | JSONException error) { app.pdfMessage(error.getMessage()); }
   }).show());
 }

 void catalogs() {
  app.page("Marka katalogları");
  app.pageBack = this::home;
  for (TemaCatalog.Series system : TemaCatalog.Series.values()) {
   app.button(system.displayTitle(), () -> catalog(system));
  }
  app.button("Albert Genau · Tam Balkon", () -> albertCatalog(false));
  app.button("Albert Genau · Sürme", () -> albertCatalog(true));
 }

 void catalog(TemaCatalog.Series system) {
  String group = system.name();
  JSONObject version = catalog.current(group);
  app.page(system.displayTitle() + " · Profil kataloğu");
  app.pageBack = this::catalogs;
  app.button("Eski ve yeni föyü karşılaştır", () -> comparison.show(group));
  app.note("Katalog sürümü " + version.optInt("_version") + " · Değişiklikler yeni çizimlerde kullanılır.");
  java.util.Set<String> codes = new java.util.HashSet<>();
  for (TemaCatalog.Profile[] profiles : new TemaCatalog.Profile[][]{system.frames, system.mullions, system.sashes, system.beads})
   for (TemaCatalog.Profile profile : profiles) if (codes.add(profile.code)) {
    app.button(profile.code + " · " + WorkshopCatalog.name(version, profile.code, profile.name)
     + " · " + ShopDimensions.mm(WorkshopCatalog.pay(version, profile.code, profile.face)) + " mm"
     + (profile.page > 0 ? " · Katalog s. " + profile.page : ""), () ->
      editProfile(group, profile.code, profile.name, profile.face, false, profile.image, () -> catalog(system)));
   }
 }

 private void albertCatalog(boolean slide) {
  String group = slide ? "ALBERT_SLIDE" : "ALBERT_TAM";
  JSONObject version = catalog.current(group);
  app.page(slide ? "Albert Genau · Sürme kataloğu" : "Albert Genau · Tam Balkon kataloğu");
  app.pageBack = this::catalogs;
  app.button("Eski ve yeni föyü karşılaştır", () -> comparison.show(group));
  app.note("Katalog sürümü " + version.optInt("_version") + " · Boy düzeltmesi hesaplanan kesim ölçüsüne eklenir.");
  java.util.Set<String> codes = new java.util.HashSet<>();
  if (slide) {
   for (SlideMasterPlan.Profile profile : SlideMasterPlan.Profile.values()) if (profile.inReference() && codes.add(profile.code))
    app.button(profile.code + " · " + WorkshopCatalog.name(version, profile.code, profile.name),
     () -> editProfile(group, profile.code, profile.name, 0, true, 0, () -> albertCatalog(true)));
  } else {
   for (TamBalkon.Profile profile : TamBalkon.PROFILES) if (codes.add(profile.code))
    app.button(profile.code + " · " + WorkshopCatalog.name(version, profile.code, profile.name),
     () -> editProfile(group, profile.code, profile.name, 0, true, 0, () -> albertCatalog(false)));
  }
 }

 boolean catalogSupports(String system, String code) {
  if ("ALBERT_SLIDE".equals(system)) {
   for (SlideMasterPlan.Profile profile : SlideMasterPlan.Profile.values())
    if (profile.inReference() && profile.code.equals(code)) return true;
   return false;
  }
  if ("ALBERT_TAM".equals(system)) {
   for (TamBalkon.Profile profile : TamBalkon.PROFILES) if (profile.code.equals(code)) return true;
   return false;
  }
  TemaCatalog.Series series = TemaCatalog.Series.valueOf(system);
  for (TemaCatalog.Profile[] profiles : new TemaCatalog.Profile[][]{series.frames, series.mullions, series.sashes, series.beads})
   for (TemaCatalog.Profile profile : profiles) if (profile.code.equals(code)) return true;
  return false;
 }

 private void editProfile(String system, String code, String original, int originalPay, boolean correction, int image, Runnable back) {
  JSONObject current = catalog.current(system);
  app.page(code + " · " + original);
  app.pageBack = back;
  String source = WorkshopCatalog.source(current,code);
  if (!source.isEmpty()) app.note("Katalog kaynağı · " + source);
  Bitmap icon = image == 0 ? null : android.graphics.BitmapFactory.decodeResource(app.getResources(), image);
  if (icon != null) {
   ImageView preview = new ImageView(app);
   preview.setImageBitmap(icon);
   app.body.addView(preview, new LinearLayout.LayoutParams(-1, app.dp(130)));
  } else if (TamBalkonSections.hasShape(code)) {
   app.body.addView(new android.view.View(app) {
    @Override protected void onDraw(android.graphics.Canvas canvas) {
     TamBalkonSections.draw(canvas, code, (getWidth() - app.dp(120)) / 2f, 0, app.dp(120), getHeight(), 0xffe5f8ff);
    }
   }, new LinearLayout.LayoutParams(-1, app.dp(76)));
  }
  EditText name = app.input("Görünen ad", WorkshopCatalog.name(current, code, original));
  EditText pay = numeric(correction ? "Kesim boyu düzeltmesi (mm)" : "Profil yüzü / payı (mm)",
   ShopDimensions.mm(WorkshopCatalog.pay(current, code, originalPay)));
  if (correction) pay.setInputType(DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
  app.button("Katalog değişikliğini kaydet", () -> {
   try {
    String alias = text(name);
    int size = ShopDimensions.tenths(text(pay), "Profil payı");
    if (alias.length() > 80 || (correction ? Math.abs(size) > 1000 : size <= 0 || size > 3000))
     throw new IllegalArgumentException("Profil adını ve ölçüyü kontrol edin.");
    if (system.equals("ALBERT_TAM") && size % 10 != 0)
     throw new IllegalArgumentException("Tam Balkon düzeltmesini tam milimetre olarak girin.");
    catalog.save(system, code, alias.equals(original) ? "" : alias, size == originalPay ? null : size,
     size == WorkshopCatalog.pay(current, code, originalPay) ? source : "");
    back.run();
   } catch (IllegalArgumentException | JSONException error) { app.pdfMessage(error.getMessage()); }
  });
 }

 static final class Step {
  final String profile, label;
  final TemaCutBatch.Piece piece;
  final int bar, number, offset;

  Step(String profile, TemaCutBatch.Piece piece, int bar, int number, int offset) {
   this.profile = profile;
   this.piece = piece;
   this.bar = bar;
   this.number = number;
   this.offset = offset;
   try {
    JSONObject data = new JSONObject().put("poz", piece.position).put("profil", profile).put("boy", piece.length)
     .put("uç", piece.ends).put("çubuk", bar).put("sıra", number);
    label = "PFX1:" + Base64.encodeToString(data.toString().getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
   } catch (JSONException impossible) { throw new IllegalArgumentException("Etiket hazırlanamadı.", impossible); }
  }
 }

 void cutMode(String context, TemaCutBatch.Result plan, int kerf, String color, Runnable back) {
  List<Step> steps = new ArrayList<>();
  StringBuilder identity = new StringBuilder(context).append('|').append(kerf).append('|').append(color);
  int barNumber = 0;
  for (TemaCutBatch.Profile profile : plan.profiles.values()) for (TemaCutBatch.Bar bar : profile.bars) {
   barNumber++;
   identity.append('|').append(bar.layout.stock).append(':').append(bar.remnant == null ? "new" : bar.remnant.id);
   int offset = 0;
   for (TemaCutBatch.Piece piece : bar.pieces) {
    Step step = new Step(profile.key, piece, barNumber, steps.size() + 1, offset);
    steps.add(step);
    identity.append('|').append(step.label);
    offset += piece.length + kerf;
   }
  }
  String id = UUID.nameUUIDFromBytes(identity.toString().getBytes(StandardCharsets.UTF_8)).toString();
  showCut(context, plan, steps, kerf, color, id, back);
 }

 private void showCut(String context, TemaCutBatch.Result plan, List<Step> steps, int kerf, String color, String id, Runnable back) {
  String stored = "workshop.cut." + id;
  int cursor = Math.min(prefs.getInt(stored, 0), steps.size());
  app.page("Atölye kesim modu");
  app.pageBack = back;
  int inventoryBars = 0;
  for (TemaCutBatch.Profile profile : plan.profiles.values())
   for (TemaCutBatch.Bar bar : profile.bars) if (bar.remnant != null) inventoryBars++;
  app.note(context + "\n" + cursor + " / " + steps.size() + " parça kesildi"
   + "\n" + inventoryBars + " artık · " + (plan.barCount - inventoryBars) + " yeni çubuk");
  if (cursor < steps.size()) {
   Step step = steps.get(cursor);
   app.note("Çubuk " + step.bar + " · " + step.profile + " · " + step.piece.position);
   app.planLabel(app.body, "Dayama " + ShopDimensions.mm(step.piece.length) + " mm", 29, 0xffa7ffdd);
   app.note((step.piece.ends.isEmpty() ? "Uç açıları kaynak listede belirtilmemiş." : "Uçlar · " + step.piece.ends)
    + "\nTestere konumu " + ShopDimensions.mm(step.offset + step.piece.length) + " mm · Testere payı " + ShopDimensions.mm(kerf) + " mm");
   app.button("Kesildi · Sonraki parça", () -> {
    prefs.edit().putInt(stored, cursor + 1).apply();
    showCut(context, plan, steps, kerf, color, id, back);
   });
   app.button("Bu parçanın QR etiketi", () -> showLabel(step));
  } else if (!color.isEmpty()) {
   if (stockRecorded(id)) app.note("Depo işlendi.");
   else app.button("Kullanılan artıkları düş ve kalanları kaydet", () -> {
    try {
     finishStock(plan, color, id);
     showCut(context, plan, steps, kerf, color, id, back);
    } catch (JSONException | IllegalArgumentException error) { app.pdfMessage(error.getMessage()); }
   });
  }
  if (cursor > 0 && !stockRecorded(id)) app.button("Önceki parçaya dön", () -> {
   prefs.edit().putInt(stored, cursor - 1).apply();
   showCut(context, plan, steps, kerf, color, id, back);
  });
  app.button("QR etiketlerini PDF al", () ->
   app.exportWorkshopPdf("ProfilX-Montaj-Etiketleri.pdf", out -> WorkshopReports.labels(out, steps)));
  app.button("Stok planına dön", back);
 }

 private boolean stockRecorded(String id) {
  JSONArray jobs = completed();
  for (int i = 0; i < jobs.length(); i++) if (id.equals(jobs.optString(i))) return true;
  return false;
 }

 private void finishStock(TemaCutBatch.Result plan, String color, String id) throws JSONException {
  JSONArray finished = completed();
  for (int i = 0; i < finished.length(); i++) if (id.equals(finished.getString(i))) return;
  List<WorkshopStock.Remnant> rows = remnants();
  for (TemaCutBatch.Profile profile : plan.profiles.values()) for (TemaCutBatch.Bar bar : profile.bars) {
   if (bar.remnant != null && !rows.removeIf(row -> row.id.equals(bar.remnant.id) && row.length == bar.remnant.length
    && row.matches(bar.remnant.profile, bar.remnant.color))) {
    throw new IllegalArgumentException("Planın artığı depoda değişti. Planı yeniden oluşturun.");
   }
   if (bar.layout.remaining() > 0) rows.add(new WorkshopStock.Remnant(UUID.randomUUID().toString(),
    profile.key, color, bar.layout.remaining()));
  }
  finished.put(id);
  storeStock(rows, finished);
 }

 private void showLabel(Step step) {
  ImageView image = new ImageView(app);
  image.setImageBitmap(WorkshopReports.qr(step.label));
  image.setAdjustViewBounds(true);
  image.setMaxHeight(app.dp(240));
  new AlertDialog.Builder(app).setTitle(step.piece.position + " · " + step.profile).setView(image)
   .setPositiveButton("Kapat", null).show();
 }

 private void labels() {
  app.page("QR etiketi oku");
  app.pageBack = this::home;
  app.button("Kameradan QR oku", this::captureQr);
  app.button("Fotoğraftan QR oku", () -> launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
   .addCategory(Intent.CATEGORY_OPENABLE), PICK_QR));
  EditText manual = app.input("QR metni", "");
  app.button("Etiketi aç", () -> showDecoded(text(manual)));
 }

 private void captureQr() {
  try {
   java.io.File directory = new java.io.File(app.getCacheDir(), "camera");
   if (!directory.isDirectory() && !directory.mkdirs()) throw new java.io.IOException();
   java.io.File photo = new java.io.File(directory, "workshop-qr.jpg");
   qrCameraPhoto = androidx.core.content.FileProvider.getUriForFile(app, app.getPackageName() + ".photos", photo);
   Intent camera = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
    .putExtra(android.provider.MediaStore.EXTRA_OUTPUT, qrCameraPhoto)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
   camera.setClipData(android.content.ClipData.newRawUri("QR fotoğrafı", qrCameraPhoto));
   launch(camera, CAMERA_QR);
  } catch (java.io.IOException | RuntimeException error) { app.pdfMessage("Kamera fotoğrafı hazırlanamadı."); }
 }

 private void launch(Intent intent, int request) {
  try { app.startActivityForResult(intent, request); }
  catch (RuntimeException error) { app.pdfMessage("Bu işlem için bir uygulama bulunamadı."); }
 }

 boolean result(int request, int result, Intent data) {
  if (sync.result(request, result, data)) return true;
  if (request != PICK_QR && request != CAMERA_QR) return false;
  if (result != Activity.RESULT_OK) return true;
  try {
   Uri uri = request == CAMERA_QR ? qrCameraPhoto : data == null ? null : data.getData();
   Bitmap bitmap = uri == null ? null : app.decodeSampledPhoto(uri);
   if (bitmap == null) throw new IllegalArgumentException("QR fotoğrafı açılamadı.");
   try { showDecoded(WorkshopReports.scan(bitmap)); }
   finally { bitmap.recycle(); }
  } catch (java.io.IOException | com.google.zxing.NotFoundException | RuntimeException error) {
   app.pdfMessage("QR okunamadı. Etiketi yakından ve ışık yansımadan çekin.");
  } finally {
   if (request == CAMERA_QR) {
    qrCameraPhoto = null;
    new java.io.File(app.getCacheDir(), "camera/workshop-qr.jpg").delete();
   }
  }
  return true;
 }

 private void showDecoded(String value) {
  try {
   if (!value.startsWith("PFX1:") || value.length() > 3000) throw new JSONException("Etiket");
   JSONObject data = new JSONObject(new String(Base64.decode(value.substring(5), Base64.DEFAULT), StandardCharsets.UTF_8));
   int length = data.getInt("boy");
   if (length < 1 || length > ShopDimensions.MAX_TENTHS) throw new JSONException("Ölçü");
   String position = data.getString("poz");
   List<String> choices = new ArrayList<>();
   List<Runnable> drawings = app.workshopDrawings(position, choices);
   AlertDialog.Builder result = new AlertDialog.Builder(app).setTitle(position + " · " + data.getString("profil"))
    .setMessage(ShopDimensions.mm(length) + " mm · Çubuk " + data.getInt("çubuk") + " · Parça " + data.getInt("sıra")
     + "\n" + data.optString("uç")).setNegativeButton("Kapat", null);
   if (!drawings.isEmpty()) result.setPositiveButton("Çizimi aç", (dialog, index) -> {
    if (drawings.size() == 1) drawings.get(0).run();
    else new AlertDialog.Builder(app).setTitle("Çizim sistemi").setItems(choices.toArray(new String[0]),
     (select, selected) -> drawings.get(selected).run()).show();
   });
   result.setNeutralButton("Montaj konumu", (dialog, index) -> app.production().fromQr(position));
   result.show();
  } catch (JSONException | IllegalArgumentException error) { app.pdfMessage("Bu kod bir ProfilX montaj etiketi değil."); }
 }

 void quote(String title, long net, long waste, BigDecimal area, Runnable back) {
  app.page("Teklif ve maliyet · " + title);
  app.pageBack = back;
  EditText customer = app.input("Müşteri", "");
  EditText profileRate = numeric("Profil (TL/metre)", "");
  EditText glassRate = numeric("Cam (TL/m²)", "");
  EditText extras = numeric("Aksesuar toplamı (TL)", "");
  EditText labor = numeric("İşçilik toplamı (TL)", "");
  android.widget.CheckBox fire = new android.widget.CheckBox(app);
  fire.setText("Fireyi profil bedeline kat");
  fire.setChecked(waste > 0);
  app.body.addView(fire);
  app.note("Net profil " + metres(net) + " m · Fire " + metres(waste) + " m · Cam " + ShopDimensions.squareMeters(area) + " m²");
  app.button("Teklifi hesapla", () -> {
   try {
    long billed = net + (fire.isChecked() ? waste : 0);
    WorkshopQuote price = new WorkshopQuote(billed, area, rate(profileRate, "Profil"), rate(glassRate, "Cam"),
     rate(extras, "Aksesuar"), rate(labor, "İşçilik"));
    List<String> rows = java.util.Arrays.asList("Profil · " + metres(billed) + " m · " + WorkshopQuote.display(price.profile),
     "Cam · " + ShopDimensions.squareMeters(area) + " m² · " + WorkshopQuote.display(price.glass),
     "Aksesuar · " + WorkshopQuote.display(price.accessories), "İşçilik · " + WorkshopQuote.display(price.labor),
     "Toplam · " + WorkshopQuote.display(price.total));
    String client = text(customer);
    new AlertDialog.Builder(app).setTitle("Fiyat teklifi").setMessage(android.text.TextUtils.join("\n", rows))
     .setNegativeButton("Düzenle", null).setPositiveButton("Teklif PDF’si", (d, i) ->
      app.exportWorkshopPdf("ProfilX-Teklif.pdf", out -> WorkshopReports.quote(out, title, client, rows))).show();
   } catch (IllegalArgumentException error) { app.pdfMessage(error.getMessage()); }
  });
 }

 private static BigDecimal rate(EditText field, String name) { return WorkshopQuote.amount(text(field), name); }
 private static String metres(long tenths) { return BigDecimal.valueOf(tenths, 4).stripTrailingZeros().toPlainString().replace('.', ','); }
 private static String text(EditText field) { return field.getText().toString().trim(); }
 private EditText numeric(String label, String initial) {
  EditText field = app.input(label, initial);
  field.setInputType(DECIMAL);
  return field;
 }
}
