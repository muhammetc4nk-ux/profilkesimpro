package com.profilkesim.pro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class TamBalkonWorkshop {
 private static final int PICK_DRAWING = 120, TAKE_DRAWING = 121, SAVE_REPORT = 122;
 private final MainActivity app;
 private final SharedPreferences storage;
 private final List<TamBalkon.Position> positions = new ArrayList<>();
 private String customer;
 private int stock;
 private Uri camera;
 private byte[] pendingReport;
 private boolean preparing;

 TamBalkonWorkshop(MainActivity activity) {
  app = activity;
  storage = activity.getSharedPreferences("tam_balkon", Activity.MODE_PRIVATE);
  customer = storage.getString("customer", "");
  stock = storage.getInt("stock", 6000);
  try {
   JSONArray saved = new JSONArray(storage.getString("positions", "[]"));
   for (int i = 0; i < Math.min(TamBalkon.MAX_POSITIONS, saved.length()); i++) {
    positions.add(readPosition(saved.getJSONObject(i)));
   }
  } catch (JSONException | IllegalArgumentException error) {
   Toast.makeText(app, "Bazı kayıtlı Tam Balkon pozları açılamadı.", Toast.LENGTH_LONG).show();
  }
 }

 JSONArray portablePositions() throws JSONException {
  JSONArray data = new JSONArray();
  for (TamBalkon.Position position : positions) data.put(writePosition(position));
  return data;
 }

 void mergePortable(JSONArray incoming) throws JSONException {
  if (incoming.length() > TamBalkon.MAX_POSITIONS) throw new JSONException("Tam Balkon poz sınırı aşıldı.");
  List<TamBalkon.Position> merged = new ArrayList<>(positions);
  for (int row = 0; row < incoming.length(); row++) {
   JSONObject data = incoming.getJSONObject(row);
   TamBalkon.Position candidate = readPosition(data);
   String id = java.util.UUID.fromString(candidate.id).toString();
   TamBalkon.Position same = null;
   for (TamBalkon.Position position : merged) if (position.id.equals(id)) { same = position; break; }
   if (same != null) {
    if (writePosition(same).toString().equals(writePosition(candidate).toString())) continue;
    String copy = java.util.UUID.nameUUIDFromBytes(writePosition(candidate).toString()
     .getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    if (merged.stream().anyMatch(position -> position.id.equals(copy))) continue;
    id = copy;
   }
   String label = candidate.name;
   int number = 1;
   java.util.Set<String> names = new java.util.HashSet<>();
   for (TamBalkon.Position position : merged) names.add(position.name.toLowerCase(java.util.Locale.ROOT));
   while (names.contains(label.toLowerCase(java.util.Locale.ROOT))) label = "Aktarılan P" + number++;
   if (merged.size() == TamBalkon.MAX_POSITIONS) throw new JSONException("Tam Balkon poz sınırı aşıldı.");
   merged.add(new TamBalkon.Position(id, label, candidate.width, candidate.height, candidate.color,
    candidate.motor, candidate.adjusted, candidate.catalogue, candidate.catalogueCorrections, candidate.catalogueNames));
  }
  if (merged.size() != positions.size()) save(merged);
 }

 void open() {
  app.page("Tam Balkon · Çizim ve imalat");
  app.pageBack = app::openTamBalkonFolder;
  app.note("Vertiflex Clean Twin · 3 panel");
  app.button("Yeni poz çiz", () -> editor(-1, null, null));
  app.button("Fotoğraftan çizim oku", this::pickPhoto);
  app.button("Gemini ile çizim tara", this::pickGeminiPhoto);
  for (int i = 0; i < positions.size(); i++) {
   int index = i;
   TamBalkon.Position p = positions.get(i);
   app.button(p.name + " · " + p.width + " × " + p.height + " mm", () -> detail(index));
  }
  if (!positions.isEmpty()) {
   app.button("Toplu imalat PDF’si ve optimizasyon", this::reportOptions);
  }
  app.button("Tam Balkon klasörüne dön", app::openTamBalkonFolder);
 }

 void startDrawing() { editor(-1, null, null); }

 void importDrawing(DrawingDimensions dimensions, Bitmap photo) { editor(-1, dimensions, photo); }

 void pickGeminiPhoto() {
  app.pickGeminiPhoto(uri -> app.scanGeminiDrawing(uri, null, result -> editor(-1, result, null)));
 }

 void pickPhoto() {
  new AlertDialog.Builder(app).setTitle("Fotoğraftan çizim oku")
   .setItems(new String[]{"Galeriden seç", "Kamerayla çek"}, (dialog, index) -> {
    try {
     if (index == 1) {
      camera = app.cameraFile();
      app.capturePhoto(camera, TAKE_DRAWING);
     } else {
      Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*");
      intent.addCategory(Intent.CATEGORY_OPENABLE);
      intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      app.startActivityForResult(intent, PICK_DRAWING);
     }
    } catch (IOException | RuntimeException error) {
     message("Fotoğraf seçici açılamadı.");
    }
   }).show();
 }

 boolean result(int request, int result, Intent data) {
  if (request != PICK_DRAWING && request != TAKE_DRAWING && request != SAVE_REPORT) return false;
  Uri uri = request == TAKE_DRAWING ? camera : data == null ? null : data.getData();
  if (request == SAVE_REPORT) {
   byte[] report = pendingReport;
   pendingReport = null;
   if (result == Activity.RESULT_OK && uri != null && report != null) write(uri, report);
  } else if (result == Activity.RESULT_OK && uri != null) {
   scan(uri, request == TAKE_DRAWING);
  }
  return true;
 }

 private Bitmap decode(Uri uri) throws IOException {
  if (android.os.Build.VERSION.SDK_INT < 28) return app.decodeSampledPhoto(uri);
  return android.graphics.ImageDecoder.decodeBitmap(
   android.graphics.ImageDecoder.createSource(app.getContentResolver(), uri), (decoder, info, source) -> {
    decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
    int width = info.getSize().getWidth(), height = info.getSize().getHeight();
    float scale = Math.min(1f, 2400f / Math.max(width, height));
    decoder.setTargetSize(Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)));
   });
 }

 private void scan(Uri uri, boolean fromCamera) {
  app.page("Tam Balkon · Fotoğraf okunuyor");
  app.pageBack = this::open;
  app.note("Çizimdeki ölçü yazıları okunuyor…");
  LinearLayout target = app.body;
  new Thread(() -> {
   Bitmap preview = null;
   DrawingDimensions dimensions = new DrawingDimensions(-1, -1);
   try (TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
    Bitmap image = decode(uri);
    if (image == null) throw new IOException("Görsel boş.");
    try {
     Bitmap scaled = CutPhotoReader.thumbnail(image, 840);
     preview = scaled == image ? image.copy(Bitmap.Config.ARGB_8888, false) : scaled;
     dimensions = DrawingPhotoReader.scan(image, recognizer);
     int[] sheet = TamBalkon.referenceFromText(dimensions.sourceText);
     if (sheet != null) dimensions = dimensions.withOuterSize(sheet[0] * 10, sheet[1] * 10);
    } finally {
     image.recycle();
    }
   } catch (InterruptedException error) {
    Thread.currentThread().interrupt();
   } catch (IOException | java.util.concurrent.ExecutionException | RuntimeException ignored) {
    // The user can still use the photo as a visual reference and type the dimensions.
   } finally {
    if (fromCamera && uri.getLastPathSegment() != null)
     new File(new File(app.getCacheDir(), "camera"), uri.getLastPathSegment()).delete();
   }
   Bitmap source = preview;
   DrawingDimensions read = dimensions;
   app.runOnUiThread(() -> {
    if (app.isDestroyed() || app.body != target) {
     if (source != null) source.recycle();
     return;
    }
    if (source == null) message("Fotoğraf açılamadı. Dış ölçüleri elle yazabilirsiniz.");
    editor(-1, read, source);
   });
  }, "tam-balkon-photo").start();
 }

 private void editor(int index, DrawingDimensions scanned, Bitmap source) {
  TamBalkon.Position former = index < 0 ? null : positions.get(index);
  app.page(former == null ? "Tam Balkon · Yeni poz" : "Tam Balkon · " + former.name);
  app.pageBack = this::open;
  if (scanned != null) {
   app.note("Fotoğraftan gelen dış ölçüleri kontrol edin. Eksik veya hatalı değerleri düzeltip çizimi kaydedin.");
   if (source == null && !scanned.sourceText.isEmpty()) app.note(scanned.sourceText);
   if (source != null) {
    ImageView image = new ImageView(app);
    image.setContentDescription("Taranan balkon çizimi");
    image.setScaleType(ImageView.ScaleType.FIT_CENTER);
    image.setImageBitmap(source);
    app.body.addView(image, new LinearLayout.LayoutParams(-1, app.dp(180)));
   }
  }
  EditText name = app.input("Poz adı", former == null ? availableName() : former.name);
  EditText width = app.input("Dış en (mm)", former != null ? String.valueOf(former.width)
   : scanned == null || scanned.width <= 0 ? "" : ShopDimensions.mm(scanned.width));
  EditText height = app.input("Dış yükseklik (mm)", former != null ? String.valueOf(former.height)
   : scanned == null || scanned.height <= 0 ? "" : ShopDimensions.mm(scanned.height));
  width.setInputType(InputType.TYPE_CLASS_NUMBER);
  height.setInputType(InputType.TYPE_CLASS_NUMBER);
  int[] color = {former == null ? 0 : former.color};
  int[] motor = {former == null ? 0 : former.motor};
  colorPalette(color);
  choice("Motor tipi", TamBalkon.MOTORS, motor);
  app.button("Çizimi oluştur ve kaydet", () -> {
   try {
    int w = whole(width, "Dış en"), h = whole(height, "Dış yükseklik");
    boolean sameMeasures = former != null && former.width == w && former.height == h;
    JSONObject catalogue = former == null ? app.extras().catalog().current("ALBERT_TAM") : WorkshopCatalog.snapshot(former.catalogue);
    TamBalkon.Position p = new TamBalkon.Position(former == null ? java.util.UUID.randomUUID().toString() : former.id,
     name.getText().toString(), w, h, color[0], motor[0],
     sameMeasures ? former.adjusted : Collections.emptyMap(),
     catalogue.toString(), WorkshopCatalog.corrections(catalogue, 10), WorkshopCatalog.aliases(catalogue));
    checkName(p.name, index);
    if (former == null && positions.size() >= TamBalkon.MAX_POSITIONS)
     throw new IllegalArgumentException("Bir raporda en fazla " + TamBalkon.MAX_POSITIONS + " poz tutulabilir.");
    List<TamBalkon.Position> updated = new ArrayList<>(positions);
    if (former == null) updated.add(p); else updated.set(index, p);
    save(updated);
    if (former != null && !sameMeasures && !former.adjusted.isEmpty())
     message("Dış ölçüler değiştiği için elle girilen eski kesim boyları sıfırlandı.");
    detail(former == null ? positions.size() - 1 : index);
   } catch (IllegalArgumentException | IllegalStateException error) {
    message(error.getMessage());
   }
  });
  app.button("Pozlara dön", this::open);
 }

 private String availableName() {
  int i = 1;
  while (hasName("P" + i, -1)) i++;
  return "P" + i;
 }

 private boolean hasName(String name, int index) {
  for (int i = 0; i < positions.size(); i++)
   if (i != index && name.equalsIgnoreCase(positions.get(i).name)) return true;
  return false;
 }

 private void checkName(String name, int index) {
  if (hasName(name, index)) throw new IllegalArgumentException("Her poza farklı bir ad verin.");
 }

 private void choice(String title, String[] values, int[] selected) {
  Button button = app.button(title + " · " + values[selected[0]], () -> {});
  button.setOnClickListener(view -> new AlertDialog.Builder(app).setTitle(title)
   .setSingleChoiceItems(values, selected[0], (dialog, index) -> {
    selected[0] = index;
    button.setText(title + " · " + values[index]);
    dialog.dismiss();
   }).setNegativeButton("Vazgeç", null).show());
 }

 private void colorPalette(int[] selected) {
  ProfileColorPalette.add(app, TamBalkon.COLORS, TamBalkon.SWATCHES, selected);
 }

 void duplicateProductionPosition(String id, String job) {
  for (TamBalkon.Position source : positions) if (source.id.equals(id)) {
   if (positions.size() >= TamBalkon.MAX_POSITIONS) { app.pdfMessage("Tam Balkon poz sınırı aşıldı."); return; }
   TamBalkon.Position copy = new TamBalkon.Position(java.util.UUID.randomUUID().toString(), availableName(),
    source.width, source.height, source.color, source.motor, java.util.Collections.emptyMap(),
    source.catalogue, source.catalogueCorrections, source.catalogueNames);
   List<TamBalkon.Position> updated = new ArrayList<>(positions);
   updated.add(copy);
   save(updated);
   app.production().attach(job, "TAM:" + copy.id, copy.name);
   editor(positions.size() - 1, null, null);
   return;
  }
  app.pdfMessage("Kaynak poz bulunamadı.");
 }

 void openProductionPosition(String id) {
  for (int i = 0; i < positions.size(); i++) if (positions.get(i).id.equals(id)) { detail(i); return; }
  message("Tam Balkon pozu bulunamadı.");
 }

 private void detail(int index) {
  TamBalkon.Position p = positions.get(index);
  app.page("Tam Balkon · " + p.name);
  app.pageBack = this::open;
  app.production().controls(ProductionSheets.tam(p, stock), () -> detail(index));
  app.note("Dış ölçü " + p.width + " × " + p.height + " mm · " + TamBalkon.COLORS[p.color]);
  app.body.addView(new View(app) {
   @Override protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    float width = Math.min(getWidth() - app.dp(28), (getHeight() - app.dp(12)) * p.width / (float) p.height);
    if (width <= 0) return;
    float height = width * p.height / p.width;
    TamBalkonPdf.elevation(canvas, p, (getWidth() - width) / 2, (getHeight() - height) / 2, width, height, true);
   }
  }, new LinearLayout.LayoutParams(-1, app.dp(215)));
  if (!p.reference()) app.note("Hesap kaynağı · Örnek föylerden türetilen ölçüler");
  app.note("Yükseklik hesabı · " + p.height + " → " + p.roundedHeight() + " mm · T = " + p.module() + " mm");
  StringBuilder glass = new StringBuilder("Cam listesi (mm)");
  for (int i = 0; i < 3; i++) glass.append("\n").append(TamBalkon.GLASS_NAMES[i]).append("  ")
   .append(p.glassWidth(i)).append(" × ").append(p.glassHeight(i)).append(" · 1 adet · ").append(TamBalkon.GLASS_TYPES[i]);
  app.note(glass.toString());
  app.button("Profil kesim ölçüleri ve paylar", () -> cuts(index));
  app.button("Aksesuar ve sarf listesi", () -> accessories(index));
  app.button("Atölye kesim modu ve artık stok", () -> {
   String color = TamBalkon.COLORS[p.color];
   try {
    TemaCutBatch.Result combined = combineWorkshop(TamBalkon.optimize(Collections.singletonList(p), stock, color, app.extras().remnants()));
    app.extras().cutMode("Tam Balkon · " + p.name, combined, TamBalkon.KERF, color, () -> detail(index));
   } catch (IllegalArgumentException error) { message(error.getMessage()); }
  });
  app.button("Teklif ve maliyet", () -> {
   try {
    TemaCutBatch.Result combined = combineWorkshop(TamBalkon.optimize(Collections.singletonList(p), stock));
    java.math.BigDecimal glassArea = java.math.BigDecimal.ZERO;
    for (int i = 0; i < 3; i++) glassArea = glassArea.add(ShopDimensions.area(p.glassWidth(i) * 10, p.glassHeight(i) * 10, 1));
    app.extras().quote(p.name, combined.net, combined.remaining + (long) TamBalkon.KERF * combined.pieceCount,
     glassArea, () -> detail(index));
   } catch (IllegalArgumentException error) { message(error.getMessage()); }
  });
  app.button("Bu pozun PDF’sini önizle", () -> report(Collections.singletonList(p)));
  app.button("Pozu düzenle", () -> editor(index, null, null));
  app.button("Pozu sil", () -> new AlertDialog.Builder(app).setTitle(p.name + " silinsin mi?")
   .setNegativeButton("Vazgeç", null).setPositiveButton("Sil", (d, which) -> {
    List<TamBalkon.Position> updated = new ArrayList<>(positions);
    updated.remove(index);
    try { save(updated); open(); }
    catch (IllegalStateException error) { message(error.getMessage()); }
   }).show());
  app.button("Pozlara dön", this::open);
 }

 private static TemaCutBatch.Result combineWorkshop(Map<Integer, TemaCutBatch.Result> plans) {
  TemaCutBatch.Result combined = new TemaCutBatch.Result();
  for (TemaCutBatch.Result result : plans.values()) {
   for (TemaCutBatch.Profile profile : result.profiles.values()) {
    TemaCutBatch.Profile group = combined.profiles.computeIfAbsent(profile.key, key -> new TemaCutBatch.Profile(key, profile.label));
    group.bars.addAll(profile.bars);
   }
   combined.barCount += result.barCount;
   combined.pieceCount += result.pieceCount;
   combined.net += result.net;
   combined.remaining += result.remaining;
  }
  return combined;
 }

 private void accessories(int index) {
  TamBalkon.Position p = positions.get(index);
  app.page(p.name + " · Aksesuarlar");
  app.pageBack = () -> detail(index);
  for (int i = 0; i < TamBalkon.ACCESSORIES.length; i++)
   app.note(TamBalkon.ACCESSORIES[i] + "\n" + TamBalkon.accessory(p, i));
  app.button("Kıl fırça 067×1000 miktarını gir", () -> editCut(index, TamBalkon.BRUSH_OVERRIDE));
  app.button("Çizime dön", () -> detail(index));
 }

 private void cuts(int index) {
  TamBalkon.Position p = positions.get(index);
  app.page(p.name + " · Profil kesim ölçüleri");
  app.pageBack = () -> detail(index);
  app.note("T = " + p.module() + " mm");
  for (int i = 0; i < TamBalkon.PROFILES.size(); i++) {
   TamBalkon.Profile row = TamBalkon.PROFILES.get(i);
   String title = p.profileTitle(row) + (row.section.isEmpty() ? "" : " · " + row.section);
   LinearLayout card = app.planCard(app.body, 0xff13283a, 0xff20414d, 0xff55ddd5);
   app.planLabel(card, title, 14, 0xffe8f8ff);
   View section = new View(app) {
    @Override protected void onDraw(Canvas canvas) {
     super.onDraw(canvas);
     TamBalkonSections.draw(canvas, row.code, app.dp(8), 0, app.dp(96), getHeight(), 0xff9fecea);
    }
   };
   section.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   card.addView(section, new LinearLayout.LayoutParams(-1, app.dp(38)));
   app.planLabel(card, p.cut(i) + " mm  ·  " + row.quantity + " adet  ·  " + p.profileFormula(row)
    + (p.adjusted.containsKey(i) ? " · Elle girildi" : ""), 14, 0xffe8f8ff);
   if (row.quantity > 0) {
    int selected = i;
    app.button("Kesim boyunu düzelt", () -> editCut(index, selected));
   }
  }
  app.button("Çizime dön", () -> detail(index));
 }

 private void editCut(int index, int selected) {
  TamBalkon.Position p = positions.get(index);
  boolean brush = selected == TamBalkon.BRUSH_OVERRIDE;
  TamBalkon.Profile row = brush ? null : TamBalkon.PROFILES.get(selected);
  EditText length = new EditText(app);
  length.setInputType(InputType.TYPE_CLASS_NUMBER);
  length.setHint(brush ? "Toplam miktar (mm)" : "Kesim boyu (mm)");
  Integer edited = p.adjusted.get(selected);
  length.setText(brush ? String.valueOf(edited == null ? TamBalkon.brushLength(p) : edited) : String.valueOf(p.cut(selected)));
  AlertDialog dialog = new AlertDialog.Builder(app)
   .setTitle(brush ? TamBalkon.ACCESSORIES[5] : p.profileTitle(row)).setView(length)
   .setMessage(brush ? "Toplamı milimetre olarak girin. Örnek olarak 25,386 m için 25386 yazın."
    : "Hesaplanan boy " + p.baseCut(row) + " mm. Düzeltme satırdaki tüm parçalara uygulanır.")
   .setNegativeButton("Vazgeç", null).setNeutralButton("Hesaplananı kullan", (d, which) -> replaceCut(index, selected, 0))
   .setPositiveButton("Uygula", null).create();
  dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
   try {
    int mm = whole(length, "Kesim boyu");
    int limit = brush ? 100_000 : 7000;
    if (mm <= 0 || mm > limit) throw new IllegalArgumentException("Ölçü 1–" + limit + " mm olmalı.");
    if (replaceCut(index, selected, mm)) dialog.dismiss();
   } catch (IllegalArgumentException error) { length.setError(error.getMessage()); }
  }));
  dialog.show();
 }

 private boolean replaceCut(int index, int selected, int length) {
  TamBalkon.Position p = positions.get(index);
  Map<Integer, Integer> edits = new LinkedHashMap<>(p.adjusted);
  boolean brush = selected == TamBalkon.BRUSH_OVERRIDE;
  if (length == 0 || !brush && length == p.baseCut(TamBalkon.PROFILES.get(selected))) edits.remove(selected);
  else edits.put(selected, length);
  List<TamBalkon.Position> updated = new ArrayList<>(positions);
  updated.set(index, new TamBalkon.Position(p.id, p.name, p.width, p.height, p.color, p.motor, edits, p.catalogue, p.catalogueCorrections, p.catalogueNames));
  try {
   save(updated);
   if (brush) accessories(index); else cuts(index);
   return true;
  }
  catch (IllegalStateException error) { message(error.getMessage()); return false; }
 }

 private void reportOptions() {
  app.page("Tam Balkon · Toplu imalat PDF’si");
  app.pageBack = this::open;
  app.note(positions.size() + " poz · Stoklar profil koduna ve renge göre ayrılır.");
  EditText customerName = app.input("Müşteri / iş adı", customer);
  app.note("Standart testere payı · 5 mm / kesim");
  int[] selected = {stock == 5000 ? 0 : 1};
  choice("Yan profiller için stok boyu", new String[]{"5000 mm", "6000 mm"}, selected);
  app.button("İmalat PDF’sini önizle ve indir", () -> {
   try {
    String name = customerName.getText().toString().trim();
    if (name.length() > 80) throw new IllegalArgumentException("Müşteri adı en fazla 80 karakter olabilir.");
    int nextStock = selected[0] == 0 ? 5000 : 6000;
    storage.edit().putString("customer", name).putInt("stock", nextStock).apply();
    customer = name; stock = nextStock;
    report(new ArrayList<>(positions));
   } catch (IllegalArgumentException error) { message(error.getMessage()); }
  });
  app.button("Pozlara dön", this::open);
 }

 private void report(List<TamBalkon.Position> selected) {
  if (preparing || pendingReport != null) return;
  List<ProductionSheet> sheets = new ArrayList<>();
  for (TamBalkon.Position position : selected) sheets.add(ProductionSheets.tam(position, stock));
  app.production().verifyBeforePdf(sheets, Collections.emptyList(), () -> prepareReport(selected));
 }

 private void prepareReport(List<TamBalkon.Position> selected) {
  if (preparing || pendingReport != null) return;
  preparing = true;
  message("İmalat PDF’si hazırlanıyor…");
  int reportStock = stock;
  String reportCustomer = customer;
  LinearLayout target = app.body;
  new Thread(() -> {
   File file = null;
   try {
    Map<Integer, TemaCutBatch.Result> plan = TamBalkon.optimize(selected, reportStock);
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    TamBalkonPdf.write(output, reportCustomer, selected, reportStock, plan);
    byte[] pdf = output.toByteArray();
    file = File.createTempFile("tam_balkon_", ".pdf", app.getCacheDir());
    try (OutputStream preview = new FileOutputStream(file)) { preview.write(pdf); }
    File prepared = file;
    app.runOnUiThread(() -> {
     preparing = false;
     if (app.isDestroyed() || app.body != target) { prepared.delete(); return; }
     try { TemaPdfPreview.show(app, prepared, () -> download(pdf)); }
     catch (IOException | RuntimeException error) { prepared.delete(); message("PDF önizlemesi açılamadı."); }
    });
   } catch (IOException | RuntimeException error) {
    if (!(error instanceof IllegalArgumentException)) WorkshopDiagnostics.send("production-pdf");
    if (file != null) file.delete();
    app.runOnUiThread(() -> {
     preparing = false;
     if (!app.isDestroyed()) message(error instanceof IllegalArgumentException ? error.getMessage() : "PDF hazırlanamadı.");
    });
   }
  }, "tam-balkon-report").start();
 }

 private void download(byte[] pdf) {
  Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf");
  save.addCategory(Intent.CATEGORY_OPENABLE);
  save.putExtra(Intent.EXTRA_TITLE, "Tam Balkon - Vertiflex Clean Twin.pdf");
  try {
   pendingReport = pdf;
   app.startActivityForResult(save, SAVE_REPORT);
  } catch (RuntimeException error) {
   pendingReport = null;
   message("PDF kaydetme ekranı açılamadı.");
  }
 }

 private void write(Uri uri, byte[] pdf) {
  new Thread(() -> {
   boolean saved = false;
   try (OutputStream out = app.getContentResolver().openOutputStream(uri)) {
    if (out == null) throw new IOException("Çıkış dosyası açılamadı.");
    out.write(pdf);
    saved = true;
   } catch (IOException | RuntimeException ignored) { }
   boolean complete = saved;
   app.runOnUiThread(() -> {
    if (!app.isDestroyed()) message(complete ? "İmalat PDF’si kaydedildi." : "PDF kaydedilemedi.");
   });
  }, "tam-balkon-save").start();
 }

 private static TamBalkon.Position readPosition(JSONObject entry) throws JSONException {
  Map<Integer, Integer> adjusted = new LinkedHashMap<>();
  JSONArray cuts = entry.getJSONArray("cuts");
  for (int j = 0; j < cuts.length(); j++) {
   JSONArray cut = cuts.getJSONArray(j);
   int row = cut.getInt(0), length = cut.getInt(1);
   int limit = row == TamBalkon.BRUSH_OVERRIDE ? 100_000 : 7000;
   if (row >= 0 && row <= TamBalkon.BRUSH_OVERRIDE && length > 0 && length <= limit)
    adjusted.put(row, length);
  }
  String name = entry.getString("name");
  String id = entry.optString("id", java.util.UUID.nameUUIDFromBytes(
   name.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString());
  JSONObject catalogue = WorkshopCatalog.snapshot(entry.optString("workshopCatalogue", "{}"));
  return new TamBalkon.Position(id, name, entry.getInt("width"), entry.getInt("height"),
   entry.getInt("color"), entry.optInt("motor"), adjusted, catalogue.toString(),
   WorkshopCatalog.corrections(catalogue, 10), WorkshopCatalog.aliases(catalogue));
 }

 private static JSONObject writePosition(TamBalkon.Position p) throws JSONException {
  JSONArray edits = new JSONArray();
  for (Map.Entry<Integer, Integer> row : p.adjusted.entrySet())
   edits.put(new JSONArray().put(row.getKey()).put(row.getValue()));
  return new JSONObject().put("id", p.id).put("name", p.name).put("width", p.width).put("height", p.height)
   .put("color", p.color).put("motor", p.motor).put("cuts", edits).put("workshopCatalogue", p.catalogue);
 }

 private void saveHistory(TamBalkon.Position position, JSONObject snapshot, boolean previous) {
  android.os.Bundle data = new android.os.Bundle();
  data.putString("position", snapshot.toString());
  app.saveHistory("tam:" + position.id, MainActivity.TAM_BALCONY_HISTORY, data, previous);
 }

 void importPositionHistory() {
  for (TamBalkon.Position position : positions) {
   try { saveHistory(position, writePosition(position), true); }
   catch (JSONException error) { android.util.Log.w("TamBalkonWorkshop", "Could not import saved position", error); }
  }
 }

 void restoreHistory(android.os.Bundle data) {
  try {
   TamBalkon.Position snapshot = readPosition(new JSONObject(data.getString("position", "{}")));
   for (int index = 0; index < positions.size(); index++) {
    if (positions.get(index).id.equals(snapshot.id)) {
     editor(index, null, null);
     return;
    }
   }
   if (positions.size() >= TamBalkon.MAX_POSITIONS)
    throw new IllegalArgumentException("Poz sınırına ulaşıldı.");
   if (hasName(snapshot.name, -1))
    snapshot = new TamBalkon.Position(snapshot.id, availableName(), snapshot.width, snapshot.height,
     snapshot.color, snapshot.motor, snapshot.adjusted, snapshot.catalogue, snapshot.catalogueCorrections, snapshot.catalogueNames);
   List<TamBalkon.Position> updated = new ArrayList<>(positions);
   updated.add(snapshot);
   save(updated);
   editor(positions.size() - 1, null, null);
  } catch (JSONException | IllegalArgumentException | IllegalStateException error) {
   message("Bu Tam Balkon pozu açılamadı.");
   open();
  }
 }

 private void save(List<TamBalkon.Position> updated) {
  JSONArray saved = new JSONArray();
  try {
   Map<String, JSONObject> changed = new LinkedHashMap<>();
   for (TamBalkon.Position p : updated) {
    JSONObject snapshot = writePosition(p);
    saved.put(snapshot);
    if (!positions.contains(p)) changed.put(p.id, snapshot);
   }
   if (!storage.edit().putString("positions", saved.toString()).commit())
    throw new IllegalStateException("Poz kaydedilemedi.");
   positions.clear();
   positions.addAll(updated);
   for (TamBalkon.Position p : updated)
    if (changed.containsKey(p.id)) saveHistory(p, changed.get(p.id), false);
  } catch (JSONException error) {
   throw new IllegalStateException("Poz kaydedilemedi.");
  }
 }

 private static int whole(EditText field, String title) {
  int value = ShopDimensions.tenths(field.getText().toString(), title);
  if (value % ShopDimensions.PER_MM != 0)
   throw new IllegalArgumentException(title + " için tam milimetre yazın.");
  return value / ShopDimensions.PER_MM;
 }

 private void message(String text) { Toast.makeText(app, text, Toast.LENGTH_LONG).show(); }
}
