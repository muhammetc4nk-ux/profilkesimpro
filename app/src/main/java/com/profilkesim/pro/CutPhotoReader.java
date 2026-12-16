package com.profilkesim.pro;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Log;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;

final class CutPhotoReader {
 private static final String TAG = "ProfilKesimOCR";
 private static final Paint FILTER = new Paint(Paint.FILTER_BITMAP_FLAG);

 static final class Selection {
  final RectF area;
  final float firstDivider, secondDivider;

  Selection(RectF area, float firstDivider, float secondDivider) {
   this.area = area;
   this.firstDivider = firstDivider;
   this.secondDivider = secondDivider;
  }

  boolean usesDividers() { return firstDivider > 0; }
 }

 static final class Result {
  final List<MainActivity.CutRow> rows;
  final Bitmap original, preview;
  final List<RectF> highlights;
  final DrawingDimensions drawing;
  String failure = "";

  Result(List<MainActivity.CutRow> rows, Bitmap original, Bitmap preview, List<RectF> highlights) {
   this(rows, original, preview, highlights, null);
  }

  Result(List<MainActivity.CutRow> rows, Bitmap original, Bitmap preview, List<RectF> highlights, DrawingDimensions drawing) {
   this.rows = rows;
   this.original = original;
   this.preview = preview;
   this.highlights = highlights;
   this.drawing = drawing;
  }
 }

 private static final class Candidate {
  final List<CutSheet.Row> rows;
  final TableOcrRegion region;

  Candidate(List<CutSheet.Row> rows, TableOcrRegion region) {
   this.rows = rows;
   this.region = region;
  }

  int score() {
   int score = 0;
   for (CutSheet.Row row : rows) score += 3 + (row.length >= 0 ? 1 : 0) + (row.quantity >= 0 ? 1 : 0);
   return score;
  }

  boolean complete() {
   if (rows.isEmpty()) return false;
   for (CutSheet.Row row : rows) if (row.length < 0 || row.quantity < 0) return false;
   return true;
  }
 }

 private static final class Words {
  final List<CutSheet.Word> elements = new ArrayList<>();
  final List<Float> tilt = new ArrayList<>();

  float angle() {
   if (tilt.size() < 4) return 0;
   Collections.sort(tilt);
   float median = tilt.get(tilt.size() / 2);
   int agreeing = 0;
   for (float angle : tilt) if (Math.abs(angle - median) < 3) agreeing++;
   return agreeing * 3 >= tilt.size() * 2 && Math.abs(median) >= 1.1f && Math.abs(median) <= 16 ? median : 0;
  }
 }

 private CutPhotoReader() {}

 private static MainActivity.CutRow cutRow(CutSheet.Row row, int length, int quantity, Bitmap icon) {
  MainActivity.CutRow cut = new MainActivity.CutRow(row.code, row.name, length, quantity, icon);
  if (row.lengthConflict && row.quantityConflict) cut.readNote = "Ölçü ve adet taramalarda farklı çıktı. Belgeden doğrula.";
  else if (row.lengthConflict) cut.readNote = "Kesim ölçüsü taramalarda farklı çıktı. Belgeden doğrula.";
  else if (row.quantityConflict) cut.readNote = "Kesim adedi taramalarda farklı çıktı. Belgeden doğrula.";
  else if (row.sharedIdentity) cut.readNote = "Kod birleşik hücreden okundu. Bu alt satırın ölçüsünü ve adedini kontrol et.";
  return cut;
 }

 static Result scan(Bitmap original, InputImage file, RectF crop, TextRecognizer recognizer) throws InterruptedException {
  Bitmap source = original == null || crop == null ? original : crop(original, crop);
  Bitmap thumb = thumbnail(original, 840);
  if (source == null) {
   Words words = words(file, 0, 0, 1, recognizer);
   int height = 0;
   for (CutSheet.Word word : words.elements) height = Math.max(height, word.box.bottom + 1);
   return result(new Candidate(CutSheet.read(words.elements, 0, height), null), null, null, recognizer);
  }
  for (int turn = 0; turn < 4; turn++) {
   Bitmap oriented = turn == 0 ? source : rotate(source, turn * 90);
   CutTableGrid.Pixels pixels = pixels(oriented);
   TableOcrRegion region = TableOcrRegion.find(pixels, oriented.getWidth(), oriented.getHeight());
   Candidate isolated = isolated(oriented, region, recognizer);
   Words raw = words(InputImage.fromBitmap(oriented, 0), 0, 0, 1, recognizer);
   Candidate clean = candidate(raw, oriented);
   Candidate best = prefer(isolated, clean);
   CutSheet.Bounds caption = CutSheet.cuttingCaption(raw.elements);
   if (caption != null) {
    Result form = scanUnitForm(oriented, thumb, caption, best.rows.size(), recognizer);
    if (form != null) return form;
   }
   if (!best.complete() && (turn % 2 == 0 || best.score() > 0)) {
    best = prefer(best, enhanced(oriented, recognizer));
   }
   float skew = raw.angle();
   if (skew != 0 && !best.complete()) {
    Bitmap straight = rotate(oriented, -skew);
    Words levelWords = words(InputImage.fromBitmap(straight, 0), 0, 0, 1, recognizer);
    Candidate leveled = candidate(levelWords, straight);
    if (!leveled.complete()) {
     TableOcrRegion levelRegion = TableOcrRegion.find(pixels(straight), straight.getWidth(), straight.getHeight());
     leveled = prefer(leveled, isolated(straight, levelRegion, recognizer));
     leveled = prefer(leveled, enhanced(straight, recognizer));
    }
    if (!leveled.complete() && !best.complete()) {
     Result recovered = scanRuledWithoutHeading(straight, thumb, levelWords,
      Math.max(best.rows.size(), leveled.rows.size()), recognizer);
     if (recovered != null) return recovered;
    }
    if (leveled.score() > best.score()) return result(leveled, thumb, straight, recognizer);
    straight.recycle();
   }
   if (!best.complete()) {
    Result recovered = scanRuledWithoutHeading(oriented, thumb, raw, best.rows.size(), recognizer);
    if (recovered != null) return recovered;
   }
   if (!best.complete() || (best.rows.size() <= 2 && oriented.getHeight() > oriented.getWidth() * 1.6f)) {
    Result document = scanDocument(oriented, thumb, crop != null, raw, best.rows.size(), recognizer);
    if (document != null) return document;
   }
   if (best.score() > 0) return result(best, thumb, oriented, recognizer);
   if (turn > 0) oriented.recycle();
  }
  return new Result(Collections.emptyList(), thumb, thumb, Collections.emptyList());
 }

 private static Result scanDocument(Bitmap image, Bitmap thumb, boolean selected, Words raw, int previousRows,
                                    TextRecognizer recognizer) throws InterruptedException {
  Bitmap page = paperImage(image);
  Bitmap normalized = localContrast(page);
  try {
   Words clear = words(InputImage.fromBitmap(normalized, 0), 0, 0, 1, recognizer);
   CutSheet.Bounds caption = CutSheet.cuttingCaption(clear.elements);
   if (caption == null) caption = CutSheet.unitFormHeading(clear.elements);
   if (caption == null && page != image) {
    Words paperWords = words(InputImage.fromBitmap(page, 0), 0, 0, 1, recognizer);
    caption = CutSheet.cuttingCaption(paperWords.elements);
    if (caption == null) caption = CutSheet.unitFormHeading(paperWords.elements);
   }
   if (caption != null) {
    Result form = scanUnitForm(page, thumb, caption, previousRows, recognizer);
    if (form != null) return form;
   }
   if (previousRows > 0) return null;
   Candidate table = candidate(clear, page);
   if (!table.rows.isEmpty()) return result(table, thumb, page, recognizer);
   Candidate direct = new Candidate(CutSheet.readFreeList(raw.elements, selected), null);
   Candidate enhanced = new Candidate(CutSheet.readFreeList(clear.elements, selected), null);
   if (!enhanced.rows.isEmpty() && enhanced.score() >= direct.score()) return result(enhanced, thumb, page, recognizer);
   return direct.rows.isEmpty() ? null : result(direct, thumb, image, recognizer);
  } finally {
   normalized.recycle();
  }
 }

 private static Result scanUnitForm(Bitmap image, Bitmap thumb, CutSheet.Bounds caption, int previousRows,
                                   TextRecognizer recognizer) throws InterruptedException {
  float scale = Math.min(1f, Math.min(610f / image.getWidth(), 1450f / image.getHeight()));
  Bitmap small = Bitmap.createScaledBitmap(image, Math.max(1, Math.round(image.getWidth() * scale)),
   Math.max(1, Math.round(image.getHeight() * scale)), true);
  int[][] grey = greyRows(small);
  if (small != image) small.recycle();
  CutSheet.Bounds anchor = new CutSheet.Bounds(Math.round(caption.left * scale), Math.round(caption.top * scale),
   Math.round(caption.right * scale), Math.round(caption.bottom * scale));
  CutFormGeometry layout = CutFormGeometry.find(grey, anchor);
  if (layout == null || layout.columns.size() != 7) return null;
  float[] from = layout.corners.clone();
  for (int i = 0; i < from.length; i++) from[i] /= scale;
  int width = Math.round(Math.max(from[2] - from[0], from[4] - from[6]));
  int height = Math.round(Math.max(from[5] - from[3], from[7] - from[1]));
  if (width < 200 || height < 120 || width > 3100 || height > 3100) return null;
  Matrix mapping = new Matrix();
  if (!mapping.setPolyToPoly(from, 0, new float[]{0, 0, width, 0, width, height, 0, height}, 0, 4)) return null;
  int[] x = new int[7];
  for (int i = 0; i < x.length; i++) {
   float[] point = {layout.columns.get(i).position / scale, layout.columnSampleY / scale};
   mapping.mapPoints(point);
   x[i] = Math.max(0, Math.min(width, Math.round(point[0])));
   if (i > 0 && x[i] - x[i - 1] < 18) return null;
  }
  List<Integer> bandEdges = new ArrayList<>();
  for (int i = 1; i < layout.rows.size(); i++) {
   float[] point = {layout.rowSampleX / scale, layout.rows.get(i).position / scale};
   mapping.mapPoints(point);
   int y = Math.round(point[1]);
   if (y > 0 && y < height && (bandEdges.isEmpty() || y - bandEdges.get(bandEdges.size() - 1) >= 15)) bandEdges.add(y);
  }
  if (bandEdges.size() < 4) return null;
  bandEdges.add(height);
  Bitmap form = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
  Canvas flat = new Canvas(form);
  flat.drawColor(Color.WHITE);
  flat.drawBitmap(image, mapping, FILTER);
  Bitmap cleaned = localContrast(form, true);
  try {
   Canvas clean = new Canvas(cleaned);
   Paint eraser = new Paint();
   eraser.setColor(Color.WHITE);
   for (int y : bandEdges) clean.drawRect(0, y - 4f, width, y + 4f, eraser);
   int bodyTop = bandEdges.get(0);
   CutTableGrid.Pixels pixels = pixels(cleaned);
   List<CutSheet.Word> unitLength = formColumn(cleaned, pixels, x, 3, bodyTop, recognizer);
   List<CutSheet.Word> unitCount = formColumn(cleaned, pixels, x, 5, bodyTop, recognizer);
   if (unitHits(unitLength, "MM") < 2 || unitHits(unitCount, "ADET") < 2) {
    form.recycle();
    return null;
   }
   List<CutSheet.Word> data = new ArrayList<>();
   for (int field : new int[]{1, 2, 4}) data.addAll(formColumn(cleaned, pixels, x, field, bodyTop, recognizer));
   List<CutSheet.Row> rows = CutSheet.readUnitForm(data, x, bandEdges, pixels(form), width);
   if (rows.size() <= previousRows || rows.size() < 2) {
    form.recycle();
    return null;
   }
   List<MainActivity.CutRow> cuts = new ArrayList<>();
   List<RectF> highlights = new ArrayList<>();
   for (CutSheet.Row row : rows) {
    int length = row.length >= 0 ? row.length : retryFormNumber(cleaned, pixels, row.lengthCell, false, recognizer);
    int quantity = row.quantity >= 0 ? row.quantity : retryFormNumber(cleaned, pixels, row.quantityCell, true, recognizer);
    Bitmap icon = valid(row.section, form) ? thumbnail(Bitmap.createBitmap(form, row.section.left, row.section.top,
     row.section.right - row.section.left, row.section.height()), 720) : null;
    if (icon != null) highlights.add(normalized(row.section, form));
    if (valid(row.lengthCell, form)) highlights.add(normalized(row.lengthCell, form));
    if (valid(row.quantityCell, form)) highlights.add(normalized(row.quantityCell, form));
    cuts.add(cutRow(row, length, quantity, icon));
   }
   Bitmap preview = thumbnail(form, 840);
   if (preview != form) form.recycle();
   return new Result(cuts, thumb, preview, highlights);
  } finally {
   cleaned.recycle();
  }
 }

 private static List<CutSheet.Word> formColumn(Bitmap image, CutTableGrid.Pixels pixels, int[] x, int field,
                                               int top, TextRecognizer recognizer) throws InterruptedException {
  int inset = Math.max(4, image.getWidth() / 130);
  CutSheet.Bounds box = new CutSheet.Bounds(x[field] + inset, top, x[field + 1] - inset, image.getHeight());
  return extract(image, pixels, null, box, 1.7f, recognizer);
 }

 private static int unitHits(List<CutSheet.Word> words, String unit) {
  int matches = 0;
  for (CutSheet.Word word : words) if (CutSheet.identity(word.text).equals(unit)) matches++;
  return matches;
 }

 private static int retryFormNumber(Bitmap image, CutTableGrid.Pixels pixels, CutSheet.Bounds cell,
                                    boolean quantity, TextRecognizer recognizer) throws InterruptedException {
  if (!valid(cell, image)) return -1;
  if (ZeroCell.matches(pixels, image.getWidth(), cell, true)) return 0;
  int wide = retry(image, pixels, null, cell, quantity, recognizer);
  int insetX = (cell.right - cell.left) / 5, insetY = cell.height() / 5;
  CutSheet.Bounds center = new CutSheet.Bounds(cell.left + insetX, cell.top + insetY,
   cell.right - insetX, cell.bottom - insetY);
  List<CutSheet.Word> read = extract(image, pixels, null, center, 3.4f, recognizer);
  for (CutSheet.Word word : read) {
   if (word.box.left <= center.left + 2 || word.box.right >= center.right - 2) return wide;
  }
  return agreement(wide, CutSheet.number(read, quantity));
 }

 private static int[][] greyRows(Bitmap image) { return greyRows(image, false); }

 private static int[][] greyRows(Bitmap image, boolean ignoreBlueNotes) {
  int w = image.getWidth(), h = image.getHeight();
  int[][] grey = new int[h][w];
  for (int y = 0; y < h; y++) {
   int[] values = grey[y];
   image.getPixels(values, 0, w, 0, y, w, 1);
   for (int x = 0; x < w; x++) {
    int c = values[x], r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
    values[x] = ignoreBlueNotes && b - r >= 10 && b - g >= 4 ? 255 : (3 * r + 6 * g + b) / 10;
   }
  }
  return grey;
 }

 private static Bitmap paperImage(Bitmap original) {
  int longest = Math.max(original.getHeight(), original.getWidth());
  int limit = Math.min(3000, Math.round(longest * Math.min(1f, 1500f / original.getWidth())));
  Bitmap image = thumbnail(original, limit);
  Bitmap probe = thumbnail(image, 470);
  int[][] grey = greyRows(probe);
  int width = probe.getWidth(), height = probe.getHeight();
  int first = 0, last = 0, start = -1, previous = 0;
  for (int y = 0; y < height; y++) {
   int pale = 0;
   for (int x = width / 4; x < width * 3 / 4; x++) if (grey[y][x] >= 158) pale++;
   if (pale > width * .32f) {
    if (start < 0 || y - previous > 6) start = y;
    previous = y;
    if (y - start > last - first) {
     first = start;
     last = y;
    }
   }
  }
  if (probe != image) probe.recycle();
  if (last - first < height * .35f || last - first > height * .91f) return image;
  int top = Math.max(0, (first - 5) * image.getHeight() / height);
  int bottom = Math.min(image.getHeight(), (last + 7) * image.getHeight() / height);
  return Bitmap.createBitmap(image, 0, top, image.getWidth(), bottom - top);
 }

 static Bitmap localContrast(Bitmap source) { return localContrast(source, false); }

 private static Bitmap localContrast(Bitmap source, boolean ignoreBlueNotes) {
  int w = source.getWidth(), h = source.getHeight(), radius = Math.max(7, w / 95);
  int[][] grey = greyRows(source, ignoreBlueNotes), horizontal = new int[h][w];
  int[] sum = new int[w], row = new int[w];
  Bitmap output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
  int diameter = radius * 2 + 1;
  for (int y = 0; y < h; y++) {
   int total = grey[y][0] * radius;
   for (int i = 0; i <= radius; i++) total += grey[y][Math.min(i, w - 1)];
   for (int x = 0; x < w; x++) {
    horizontal[y][x] = total / diameter;
    total += grey[y][Math.min(w - 1, x + radius + 1)] - grey[y][Math.max(0, x - radius)];
   }
  }
  for (int i = -radius; i <= radius; i++) {
   int[] line = horizontal[Math.max(0, Math.min(h - 1, i))];
   for (int x = 0; x < w; x++) sum[x] += line[x];
  }
  for (int y = 0; y < h; y++) {
   int[] add = horizontal[Math.min(h - 1, y + radius + 1)], drop = horizontal[Math.max(0, y - radius)];
   for (int x = 0; x < w; x++) {
    int ink = Math.max(0, sum[x] / diameter - grey[y][x] - 3);
    int level = Math.max(0, 255 - ink * 10);
    row[x] = Color.rgb(level, level, level);
    sum[x] += add[x] - drop[x];
   }
   output.setPixels(row, 0, w, 0, y, w, 1);
  }
  return output;
 }

 private static Candidate enhanced(Bitmap image, TextRecognizer recognizer) throws InterruptedException {
  Bitmap highContrast = contrast(image);
  try {
   return candidate(words(InputImage.fromBitmap(highContrast, 0), 0, 0, 1, recognizer), image);
  } finally {
   highContrast.recycle();
  }
 }

 private static Result scanRuledWithoutHeading(Bitmap image, Bitmap thumb, Words raw, int previousRows,
                                               TextRecognizer recognizer) throws InterruptedException {
  TableOcrRegion area = TableOcrRegion.findWithoutHeading(pixels(image), image.getWidth(), image.getHeight());
  if (area == null || CutSheet.hasNonCutHeading(raw.elements, area.box)) return null;
  CutSheet.Bounds areaBox = area.box;
  Bitmap table = Bitmap.createBitmap(image, areaBox.left, areaBox.top, areaBox.right - areaBox.left, areaBox.height());
  int first = area.columnEdge(1) - areaBox.left, second = area.columnEdge(2) - areaBox.left;
  Candidate best = selectedColumns(table, first, second, area.cropped(), true, recognizer);
  if (!best.complete()) {
   best = prefer(best, selectedColumns(table, first, second, null, true, recognizer));
  }
  return best.rows.size() > previousRows ? result(best, thumb, table, recognizer) : null;
 }

 private static Candidate prefer(Candidate first, Candidate second) {
  if (!first.rows.isEmpty() && first.rows.size() == second.rows.size()) {
   List<CutSheet.Row> merged = new ArrayList<>();
   for (int i = 0; i < first.rows.size(); i++) {
    CutSheet.Row a = first.rows.get(i), b = second.rows.get(i);
    if ((!a.code.isEmpty() && !b.code.isEmpty() && !a.code.equals(b.code))
      || Math.abs(a.identity.y() - b.identity.y()) > Math.max(a.identity.height(), b.identity.height())
      || !(CutSheet.identity(a.name).equals(CutSheet.identity(b.name)) || (!a.code.isEmpty() && a.code.equals(b.code)))) {
     return first.score() >= second.score() ? first : second;
    }
    boolean lengthConflict = a.lengthConflict || b.lengthConflict || (a.length >= 0 && b.length >= 0 && a.length != b.length);
    boolean countConflict = a.quantityConflict || b.quantityConflict || (a.quantity >= 0 && b.quantity >= 0 && a.quantity != b.quantity);
    CutSheet.Row row = new CutSheet.Row(a.name, a.code.isEmpty() ? b.code : a.code,
     lengthConflict ? -1 : agreement(a.length, b.length), countConflict ? -1 : agreement(a.quantity, b.quantity), a.identity);
    row.lengthConflict = lengthConflict;
    row.quantityConflict = countConflict;
    row.section = a.section == null ? b.section : a.section;
    row.lengthCell = a.lengthCell == null ? b.lengthCell : a.lengthCell;
    row.quantityCell = a.quantityCell == null ? b.quantityCell : a.quantityCell;
    merged.add(row);
   }
   return new Candidate(merged, first.region);
  }
  return first.score() >= second.score() ? first : second;
 }

 static Result scanColumns(Bitmap original, Selection selection, TextRecognizer recognizer) throws InterruptedException {
  Bitmap table = crop(original, selection.area);
  int width = table.getWidth(), height = table.getHeight();
  int first = Math.round(selection.firstDivider * width), second = Math.round(selection.secondDivider * width);
  if (first < 12 || second - first < 12 || width - second < 12) {
   throw new IllegalArgumentException("Tablo sütunları tarama için çok dar.");
  }
  TableOcrRegion cleanup = TableOcrRegion.selected(pixels(table), width, height, first, second);
  Candidate best = selectedColumns(table, first, second, cleanup, false, recognizer);
  if (!best.complete()) {
   best = prefer(best, selectedColumns(table, first, second, null, false, recognizer));
  }
  return result(best, thumbnail(original, 840), table, recognizer);
 }

 private static Candidate selectedColumns(Bitmap table, int first, int second, TableOcrRegion cleanup, boolean auto,
                                          TextRecognizer recognizer) throws InterruptedException {
  int[] edges = {0, first, second, table.getWidth()};
  CutTableGrid.Pixels pixels = pixels(table);
  List<CutSheet.Word> words = new ArrayList<>();
  for (int i = 0; i < 3; i++) {
   CutSheet.Bounds column = new CutSheet.Bounds(edges[i], 0, edges[i + 1], table.getHeight());
   words.addAll(extract(table, pixels, cleanup, column, 1.35f, recognizer));
  }
  List<CutSheet.Row> rows = auto
   ? CutSheet.readRuledWithoutHeading(words, table.getWidth(), table.getHeight(), first, second, pixels)
   : CutSheet.readSelectedColumns(words, table.getWidth(), table.getHeight(), first, second, pixels);
  return new Candidate(rows, cleanup);
 }

 private static int agreement(int a, int b) { return a < 0 ? b : b < 0 || a == b ? a : -1; }

 /** Determine upright orientation from actual printed text before sending coordinates to AI. */
 static Bitmap orientProfilePage(Bitmap original, TextRecognizer recognizer) throws InterruptedException {
  Bitmap small = thumbnail(original, 1300);
  int best = -1, bestTurn = 0, baseline = 0;
  try {
   for (int turn = 0; turn < 4; turn++) {
    Bitmap probe = turn == 0 ? small : rotate(small, turn * 90);
    try {
     Words read = words(InputImage.fromBitmap(probe, 0), 0, 0, 1, recognizer);
     int score = 0;
     boolean reportTitle = false, footer = false;
     for (CutSheet.Word word : read.elements) {
      String key = ProfileScanDetails.key(word.text);
      if (key.contains("OPTIMIZASYONU")) { score += 45; reportTitle = true; }
      else if (key.contains("ORGADATA") || key.contains("LOGIKAL")) { score += 25; footer = true; }
      else if (key.matches("PROFIL|KESIM|ADET|OLCU|KESIT|KOD|BOY|UZUNLUK|NAME|LENGTH|QUANTITY")) score += 12;
      else if (key.length() >= 3 && key.matches(".*[A-Z].*")) score += 2;
      else if (key.matches("[0-9]{2,}")) score++;
     }
     if (turn == 0) baseline = score;
     if (score > best) { best = score; bestTurn = turn; }
     if (reportTitle && footer) { bestTurn = turn; best = Math.max(best, baseline + Math.max(8, baseline / 3)); break; }
    } finally { if (probe != small) probe.recycle(); }
   }
  } finally { if (small != original) small.recycle(); }
  return bestTurn != 0 && best >= baseline + Math.max(8, baseline / 3) ? rotate(original, bestTurn * 90) : original;
 }

 static boolean isLogikalReport(Bitmap image, TextRecognizer recognizer) throws InterruptedException {
  Bitmap probe = thumbnail(image, 1800);
  try {
   Words raw = words(InputImage.fromBitmap(probe, 0), 0, 0, 1, recognizer);
   boolean title = false, maker = false;
   for (CutSheet.Word word : raw.elements) {
    String key = ProfileScanDetails.key(word.text);
    title |= key.contains("OPTIMIZASYONU");
    maker |= key.contains("ORGADATA") || key.contains("LOGIKAL");
   }
   return maker || title && !LogikalHeaders.read(raw.elements, probe.getHeight()).isEmpty();
  } finally { if (probe != image) probe.recycle(); }
 }

 /** Read tiny lower-right page numbering independently of the dense cut bars. */
 private static List<CutSheet.Word> withLogikalFooter(Bitmap image, List<CutSheet.Word> raw, TextRecognizer model)
   throws InterruptedException {
  if (LogikalLocalReader.document(raw).page > 0) return raw;
  int w=image.getWidth(),h=image.getHeight();
  CutSheet.Bounds region=new CutSheet.Bounds(w*2/3,h*7/10,w,h);
  if (region.height()<24 || region.right-region.left<24) return raw;
  float zoom=Math.max(1f,Math.min(3f,2800f/Math.max(region.right-region.left,region.height())));
  Bitmap enhanced=contrast(image);
  try {
   List<CutSheet.Word> focused=extract(enhanced,pixels(enhanced),null,region,zoom,model);
   if (LogikalLocalReader.document(focused).page < 1) return raw;
   List<CutSheet.Word> merged=new ArrayList<>();
   for(CutSheet.Word word:raw) if (word.box.x()<region.left || word.box.y()<region.top) merged.add(word);
   merged.addAll(focused);
   return merged;
  } finally { enhanced.recycle(); }
 }

 /** A second, independent reader for actual stock-bar pieces. Never uses the generic table parser. */
 static Result scanLocalLogikal(Bitmap image, TextRecognizer recognizer, String reason) throws InterruptedException {
  if (image == null) return null;
  Words raw = words(InputImage.fromBitmap(image, 0), 0, 0, 1, recognizer);
  LogikalLocalReader.Report report = LogikalLocalReader.read(raw.elements, image.getWidth(), image.getHeight());
  if (!report.document.logikal) return null;
  List<CutSheet.Word> baseWords = withLogikalFooter(image, raw.elements, recognizer);
  report = LogikalLocalReader.read(baseWords, image.getWidth(), image.getHeight());
  if (report.pieces.isEmpty() || LogikalLocalReader.missingAngles(report)) {
   float scale = Math.min(2f, 3000f / Math.max(image.getWidth(), image.getHeight()));
   Bitmap enlarged = scale > 1 ? Bitmap.createScaledBitmap(image, Math.round(image.getWidth()*scale),
    Math.round(image.getHeight()*scale), true) : image;
   Bitmap enhanced = contrast(enlarged);
   try {
    Words clearer = words(InputImage.fromBitmap(enhanced,0),0,0,scale > 1 ? scale : 1,recognizer);
    LogikalLocalReader.Report retry = LogikalLocalReader.read(withLogikalFooter(image,clearer.elements,recognizer),image.getWidth(),image.getHeight());
    report = retry.pieces.size() > report.pieces.size() ? LogikalLocalReader.supplementAngles(retry,report) : LogikalLocalReader.supplementAngles(report,retry);
   } finally {
    enhanced.recycle();
    if (enlarged != image) enlarged.recycle();
   }
  }
  if (report.pieces.isEmpty()) {
   // Sparse continuation pages contain stock bars just below the report title.
   // Zoom that region separately while retaining the original footer/job evidence.
   int y = -1;
   for (CutSheet.Word word : raw.elements)
    if (ProfileScanDetails.key(word.text).contains("OPTIMIZASYONU")) { y = word.box.top; break; }
   int top = Math.max(0, y < 0 ? 0 : y - image.getHeight()/30);
   int bottom = Math.min(image.getHeight(), top + image.getHeight()/2);
   if (bottom - top > 30) {
    CutSheet.Bounds region = new CutSheet.Bounds(0,top,image.getWidth(),bottom);
    float zoom = Math.max(1f,Math.min(3f,3200f/Math.max(image.getWidth(),bottom-top)));
    List<CutSheet.Word> focused = new ArrayList<>(extract(image,pixels(image),null,region,zoom,recognizer));
    for (CutSheet.Word word : baseWords) if (word.box.y() < top || word.box.y() >= bottom) focused.add(word);
    LogikalLocalReader.Report retry = LogikalLocalReader.read(focused,image.getWidth(),image.getHeight());
    if (retry.pieces.size() > report.pieces.size()) report = retry;
   }
  }
  List<MainActivity.CutRow> rows = new ArrayList<>();
  for (LogikalLocalReader.Piece piece : report.pieces) {
   MainActivity.CutRow row = new MainActivity.CutRow(piece.code,"",piece.length,piece.quantity,null);
   row.logikal = true; row.localPartial = true; row.position = piece.position; row.positionBox = piece.positionBox;
   row.leftAngle = piece.leftAngle; row.rightAngle = piece.rightAngle;
   row.continuation = piece.continuation; row.reportRef = report.document.reference;
   row.reportLastCode=report.document.lastHeaderCode;
   row.reportPage = report.document.page; row.reportPages = report.document.pages;
   if (!row.code.isEmpty()) row.manufacturer = "ASAŞ";
   row.readNote = "Gemini kullanılamadı. " + (reason != null && reason.startsWith("Gemini") && reason.length() < 180 ? reason + " " : "") + "Cihazdan kısmi LogiKal okuması; eksik kesimleri, adetleri ve açıları belgeyle karşılaştırın.";
   rows.add(row);
  }
  focusLogikalAngles(image,rows,recognizer);
  Result result = new Result(rows,thumbnail(image,1200),thumbnail(image,640),Collections.emptyList());
  result.failure = reason;
  return result;
 }

 /** Read dense labels in overlapping tiles, not only whole-width strips.
  * Missing positions no longer prevent reading the angles or locating a cut. */
 private static boolean needsLogikalDetail(MainActivity.CutRow row) {
  return row.logikal && row.length>0 && (row.code.isEmpty() || row.position.isEmpty() || row.positionBox==null
   || row.qty<=0 || row.leftAngle.isEmpty() || row.rightAngle.isEmpty()
   || row.leftAngleFromOutline || row.rightAngleFromOutline);
 }

 private static void focusLogikalAngles(Bitmap image, List<MainActivity.CutRow> rows, TextRecognizer model)
   throws InterruptedException {
  boolean localOnly=rows.isEmpty() || rows.stream().allMatch(row->row.localPartial);
  if (!localOnly && rows.stream().noneMatch(CutPhotoReader::needsLogikalDetail)) return;
  int w=image.getWidth(),h=image.getHeight();
  List<CutSheet.Word> base=words(InputImage.fromBitmap(image,0),0,0,1,model).elements;
  List<CutSheet.Word> tiled=new ArrayList<>();
  // Zoom both halves of each horizontal band. The 20% overlap preserves
  // labels split at tile boundaries, then coordinates are stitched together.
  int[][] bands={{0,280},{210,490},{420,700},{630,910},{820,1000}};
  int[][] columns={{0,610},{390,1000}};
  long deadline=android.os.SystemClock.elapsedRealtime()+42000;
  Bitmap enhanced=contrast(image);
  try {
   for (int pass=0;pass<2;pass++) for (int[] band:bands) {
    if (android.os.SystemClock.elapsedRealtime()>=deadline) break;
    boolean relevant=localOnly;
    for (MainActivity.CutRow row:rows) if (needsLogikalDetail(row)) {
     if (row.positionBox!=null) {
      if (row.positionBox[0]<band[1] && row.positionBox[2]+35>band[0]) relevant=true;
     } else if (row.groupTop<0 || row.groupBottom<0 || row.groupTop<band[1] && row.groupBottom>band[0]) relevant=true;
    }
    if (!relevant) continue;
    for (int[] col:columns) {
     if (android.os.SystemClock.elapsedRealtime()>=deadline) break;
     CutSheet.Bounds region=new CutSheet.Bounds(w*col[0]/1000,h*band[0]/1000,w*col[1]/1000,h*band[1]/1000);
     float zoom=Math.max(1f,Math.min(7f,2800f/Math.max(region.right-region.left,region.height())));
     // Preserve faint small characters, using a second contrast view where time allows.
     Bitmap source=pass==0?image:enhanced;
     tiled=LogikalLocalReader.stitch(tiled,extract(source,pixels(source),null,region,zoom,model));
    }
   }
  } finally { enhanced.recycle(); }
  // Keep the original report and headings for exact profile identity.
  List<CutSheet.Word> merged=LogikalLocalReader.stitch(tiled,base);
  LogikalLocalReader.Report report=LogikalLocalReader.read(merged,w,h);
  List<LogikalLocalReader.Piece> local=report.pieces;
  for (MainActivity.CutRow row:rows) {
   if (!report.document.lastHeaderCode.isEmpty() && report.document.page==row.reportPage && report.document.reference.equals(row.reportRef))
    row.reportLastCode=report.document.lastHeaderCode;
   if (!needsLogikalDetail(row)) continue;
   LogikalLocalReader.Piece match=row.positionBox==null?null:LogikalLocalReader.matchingPiece(local,row.length,row.position,row.code,row.positionBox);
   if (match==null && row.positionBox!=null)
    match=LogikalLocalReader.focusedPiece(merged,w,h,row.length,row.position,row.code,row.positionBox);
   // When the model supplied no usable box, recover only from a single
   // independently located piece with the same verified profile and measure.
   if (match==null && row.positionBox==null) {
    int duplicates=0;
    for (MainActivity.CutRow other:rows) if (other.length==row.length
      && LogikalHeaders.sameCode(other.code,row.code)
      && (other.position.isEmpty() || row.position.isEmpty() || other.position.equals(row.position))) duplicates++;
    if (duplicates==1) match=LogikalLocalReader.matchingPiece(local,row.length,row.position,row.code,null);
   }
   if (match==null) continue;
   if (row.position.isEmpty()) row.position=match.position;
   if (row.code.isEmpty() && !match.code.isEmpty() && !row.continuation) {
    row.code=match.code;row.manufacturer="ASAŞ";row.icon=null;row.sectionBox=null;
    row.readNote=(row.readNote+" Profil başlığı ayrıntılı taramada bulundu.").trim();
   }
   if (row.positionBox==null) row.positionBox=match.positionBox;
   if (row.qty<=0 && match.quantity>0) row.qty=match.quantity;
   if (row.leftAngle.isEmpty() || row.leftAngleFromOutline) applyPrintedEnd(row,true,match.leftAngle);
   if (row.rightAngle.isEmpty() || row.rightAngleFromOutline) applyPrintedEnd(row,false,match.rightAngle);
  }
  if (localOnly) {
   // The earlier implementation only improved existing rows. Add independently
   // found pieces with explicit length/reference/position that were missed in pass one.
   for (LogikalLocalReader.Piece p:local) {
    if (p.code.isEmpty() && !p.continuation) continue;
    boolean located=false;
    for (MainActivity.CutRow row:rows) if (LogikalLocalReader.sameLocation(row.positionBox,p.positionBox)) {
     located=true;
     if (row.length!=p.length) row.readNote=(row.readNote+" Ölçü iki okumada farklı; belgeden kontrol edin.").trim();
     break;
    }
    if (located) continue;
    MainActivity.CutRow row=new MainActivity.CutRow(p.code,"",p.length,p.quantity,null);
    row.logikal=true;row.localPartial=true;row.position=p.position;row.positionBox=p.positionBox;
    row.leftAngle=p.leftAngle;row.rightAngle=p.rightAngle;row.continuation=p.continuation;
    row.reportRef=report.document.reference;row.reportPage=report.document.page;row.reportPages=report.document.pages;
    row.reportLastCode=report.document.lastHeaderCode;
    if (!p.code.isEmpty()) row.manufacturer="ASAŞ";
    row.readNote="Cihazın ayrıntılı taramasında bulunan kesim; belgeyle karşılaştırın.";
    rows.add(row);
   }
   rows.sort(java.util.Comparator.comparingInt((MainActivity.CutRow row)->row.positionBox==null?1001:row.positionBox[0])
    .thenComparingInt(row->row.positionBox==null?1001:row.positionBox[1]));
  }
 }

 private static void applyPrintedEnd(MainActivity.CutRow row, boolean left, String angle) {
  if (angle.isEmpty()) return;
  if (left) { row.leftAngle=angle; row.leftAngleFromOutline=false; }
  else { row.rightAngle=angle; row.rightAngleFromOutline=false; }
  String label=left?"Sol":"Sağ";
  row.readNote=row.readNote.replace(label+" 90°: düz uç çiziminden; kesmeden önce doğrulayın.","").trim();
 }

 private static String recoveredAngle(String first, String second) {
  return first.isEmpty() ? second : second.isEmpty() || first.equals(second) ? first : "";
 }

 /** Secondary OCR reads names from matching rows, and rejects angle-only crops. */
 static void enrichProfileRows(Bitmap image, List<MainActivity.CutRow> rows, TextRecognizer recognizer)
   throws InterruptedException {
  if (rows.isEmpty()) return;
  Words raw = words(InputImage.fromBitmap(image, 0), 0, 0, 1, recognizer);
  boolean logikal = rows.stream().anyMatch(row -> row.logikal);
  List<CutSheet.Row> local = logikal ? Collections.emptyList() : candidate(raw, image).rows;
  if (logikal) {
   List<LogikalHeaders.Header> headers = LogikalHeaders.read(raw.elements, image.getHeight());
   if (headers.isEmpty() && Math.max(image.getWidth(), image.getHeight()) < 2400) {
    float scale = 2400f / Math.max(image.getWidth(), image.getHeight());
    Bitmap enlarged = Bitmap.createScaledBitmap(image, Math.round(image.getWidth() * scale), Math.round(image.getHeight() * scale), true);
    Bitmap enhanced = contrast(enlarged);
    try {
     Words clearer = words(InputImage.fromBitmap(enhanced, 0), 0, 0, scale, recognizer);
     headers = LogikalHeaders.read(clearer.elements, image.getHeight());
    } finally {
     enhanced.recycle();
     if (enlarged != image) enlarged.recycle();
    }
   }
   List<CutSheet.Word> documentWords = rows.stream().anyMatch(row -> row.reportPage < 1)
    ? withLogikalFooter(image, raw.elements, recognizer) : raw.elements;
   LogikalLocalReader.Report localReport = LogikalLocalReader.read(documentWords, image.getWidth(), image.getHeight());
   List<LogikalLocalReader.Piece> anglePieces = localReport.pieces;
   // Small angle labels can be lost on the first pass. Make one bounded,
   // contrast-enhanced OCR pass only when the model left an end unreadable.
   if (rows.stream().anyMatch(row -> row.qty <= 0 || row.leftAngle.isEmpty() || row.rightAngle.isEmpty())
     && Math.max(image.getWidth(), image.getHeight()) < 3200) {
    float scale = Math.min(2f,3200f/Math.max(image.getWidth(),image.getHeight()));
    Bitmap enlarged = Bitmap.createScaledBitmap(image,Math.round(image.getWidth()*scale),Math.round(image.getHeight()*scale),true);
    Bitmap enhanced = contrast(enlarged);
    try {
     Words clearer = words(InputImage.fromBitmap(enhanced,0),0,0,scale,recognizer);
     anglePieces = LogikalLocalReader.read(clearer.elements,image.getWidth(),image.getHeight()).pieces;
    } finally { enhanced.recycle(); if (enlarged != image) enlarged.recycle(); }
   }
   for (MainActivity.CutRow row : rows) {
    if (row.length > 0 && row.positionBox != null && (row.position.isEmpty() || row.qty <= 0 || row.leftAngle.isEmpty() || row.rightAngle.isEmpty() || row.leftAngleFromOutline || row.rightAngleFromOutline)) {
     LogikalLocalReader.Piece original = LogikalLocalReader.matchingPiece(localReport.pieces,row.length,row.position,row.code,row.positionBox);
     LogikalLocalReader.Piece enhanced = LogikalLocalReader.matchingPiece(anglePieces,row.length,row.position,row.code,row.positionBox);
     if (row.position.isEmpty()) {
      String a=original==null?"":original.position,b=enhanced==null?"":enhanced.position;
      row.position=recoveredAngle(a,b);
      if (row.position.isEmpty()) continue;
     }
     if (row.qty <= 0) {
      int a=original==null?-1:original.quantity,b=enhanced==null?-1:enhanced.quantity;
      if (a>0 && (b<=0 || a==b)) row.qty=a; else if (a<=0 && b>0) row.qty=b;
     }
     if (row.leftAngle.isEmpty() || row.leftAngleFromOutline) applyPrintedEnd(row,true,recoveredAngle(original == null ? "" : original.leftAngle,enhanced == null ? "" : enhanced.leftAngle));
     if (row.rightAngle.isEmpty() || row.rightAngleFromOutline) applyPrintedEnd(row,false,recoveredAngle(original == null ? "" : original.rightAngle,enhanced == null ? "" : enhanced.rightAngle));
    }
    LogikalLocalReader.Document doc = localReport.document;
    if (row.reportRef.isEmpty() && !doc.reference.isEmpty()) row.reportRef = doc.reference;
    if (row.reportPage < 1 && doc.page > 0) { row.reportPage = doc.page; row.reportPages = doc.pages; }
    if (!row.code.isEmpty() || row.position.isEmpty() || row.length <= 0 || row.continuation) continue;
    LogikalLocalReader.Piece located=row.positionBox==null?null:LogikalLocalReader.matchingPiece(localReport.pieces,row.length,row.position,"",row.positionBox);
    if (located!=null && !located.code.isEmpty()) {
     row.code=located.code;row.manufacturer="ASAŞ";row.icon=null;row.sectionBox=null;
     row.readNote="Profil kodu aynı ölçü ve poz kutusundan doğrulandı.";
     continue;
    }
    String candidateCode = "";
    int matches = 0;
    for (LogikalLocalReader.Piece piece : localReport.pieces) if (piece.length == row.length
     && piece.position.equals(row.position) && !piece.code.isEmpty()) {
     if (matches==0) { candidateCode=piece.code;matches=1; }
     else if (!LogikalHeaders.sameCode(candidateCode,piece.code)) matches=2;
    }
    if (matches == 1) {
     row.code = candidateCode; row.manufacturer = "ASAŞ"; row.icon = null; row.sectionBox = null;
     row.readNote = "Profil kodu belgedeki yerel başlık ve aynı ölçü/poz eşleşmesinden kurtarıldı; kontrol edin.";
    }
   }
   java.util.Map<String,Integer> seen = new java.util.HashMap<>();
   java.util.Set<String> reported = new java.util.HashSet<>();
   for (CutSheet.Word word : raw.elements) if (word.text.matches("00[1-9]"))
    seen.merge(word.text, 1, Integer::sum);
   for (MainActivity.CutRow row : rows) {
    if (row.groupTop >= 0 && !row.continuation) {
     String headerCode = LogikalHeaders.near(headers, row.groupTop);
     if (row.positionBox != null) {
      String intervening = LogikalHeaders.intervening(headers, row.groupTop, (row.positionBox[0] + row.positionBox[2]) / 2);
      if (!intervening.isEmpty()) headerCode = intervening;
     }
     if (!headerCode.isEmpty() && !row.code.isEmpty() && !LogikalHeaders.sameCode(headerCode, row.code)) {
      row.code = ""; row.name = ""; row.icon = null; row.sectionBox = null;
      row.readNote = ("Profil grup kodu iki okumada uyuşmadı (" + headerCode + "); başlığı kontrol edin. " + row.readNote).trim();
     } else if (!headerCode.isEmpty() && OptimizationCatalog.find(row.code, row.manufacturer, row.system, row.name) == null
       && OptimizationCatalog.find(headerCode, row.manufacturer, row.system, row.name) != null) {
      row.code = headerCode;
     }
    }
    if (row.positionBox != null) {
     int[] box = row.positionBox;
     int x1 = box[1] * image.getWidth() / 1000, x2 = box[3] * image.getWidth() / 1000;
     int y1 = box[0] * image.getHeight() / 1000, y2 = box[2] * image.getHeight() / 1000;
     java.util.Set<String> labels = new java.util.HashSet<>();
     for (CutSheet.Word word : raw.elements) {
      if (word.box.x() >= x1 && word.box.x() <= x2 && word.box.y() >= y1 && word.box.y() <= y2
        && word.text.matches("00[1-9]")) labels.add(word.text);
     }
     if (labels.size() == 1) {
      String label = labels.iterator().next();
      // Independent OCR can safely fill a missing position. Conflicts need user review.
      if (row.position.isEmpty()) row.position = label;
      else if (!row.position.equals(label)) {
       row.position = "";
       row.readNote = (row.readNote + " Poz okuması uyuşmadı; etiketi kontrol edin.").trim();
      }
     }
    }
    if (!row.position.isEmpty()) reported.add(row.position);
   }
   // If the OCR independently sees multiple repeated position labels, do not accept a
   // model response assigning the entire page to a single position.
   long repeated = seen.values().stream().filter(n -> n >= 2).count();
   if (reported.size() <= 1 && repeated >= 2 && rows.size() > 2) for (MainActivity.CutRow row : rows) {
    LogikalLocalReader.Piece verified=row.positionBox==null?null:LogikalLocalReader.matchingPiece(localReport.pieces,row.length,row.position,row.code,row.positionBox);
    if (verified==null) {
     row.position = "";
     row.readNote = (row.readNote + " Belgede birden fazla poz var; pozları belgeden doğrulayın.").trim();
    }
   }
  }
  if (logikal) focusLogikalAngles(image,rows,recognizer);
  for (MainActivity.CutRow row : rows) {
   String code = ProfileScanDetails.key(row.code);
   String name = ProfileScanDetails.name(row.code, row.name);
   CutSheet.Row match = null;
   boolean ambiguous = false;
   for (CutSheet.Row other : local) {
    if (row.length < 0 || row.qty < 0 || row.length != other.length || row.qty != other.quantity) continue;
    if (!code.isEmpty() ? !code.equals(ProfileScanDetails.key(other.code)) :
      name.isEmpty() || !ProfileScanDetails.key(name).equals(ProfileScanDetails.key(other.name))) continue;
    if (match != null) { ambiguous = true; break; }
    match = other;
   }
   if (!ambiguous && match != null && name.isEmpty()) row.name = ProfileScanDetails.name(row.code, match.name);
   if (row.icon != null && row.sectionBox != null) {
    int[] box = ProfileScanDetails.cropBounds(row.sectionBox, image.getWidth(), image.getHeight(), false);
    if (box != null) {
     int angles = 0;
     for (CutSheet.Word word : raw.elements) {
      if (word.box.x() < box[0] || word.box.x() > box[2] || word.box.y() < box[1] || word.box.y() > box[3]) continue;
      String key = ProfileScanDetails.key(word.text);
      if (key.matches("45|90|135|0")) angles++;
     }
     if (angles >= 2) {
      row.icon = null;
      row.readNote = (row.readNote + " Kesim açısı görseli profil kesiti olarak kullanılmadı.").trim();
     }
    }
   }
   if (row.icon == null && !ambiguous && match != null && match.explicitSection && valid(match.section, image)) {
    CutSheet.Bounds b = match.section;
    row.icon = thumbnail(Bitmap.createBitmap(image,b.left,b.top,b.right-b.left,b.height()),720);
    row.sectionBox = null;
   }
   if (row.icon == null && (!row.logikal || OptimizationCatalog.find(row.code, row.manufacturer, row.system, row.name) == null)) row.readNote = (row.readNote + " Belgeden profil görselini seçebilirsiniz.").trim();
  }
 }

 private static Candidate candidate(Words words, Bitmap image) {
  return new Candidate(CutSheet.read(words.elements, image.getWidth(), image.getHeight(), pixels(image)), null);
 }

 private static Candidate isolated(Bitmap image, TableOcrRegion region, TextRecognizer recognizer) throws InterruptedException {
  if (region == null) return new Candidate(Collections.emptyList(), null);
  List<CutSheet.Word> all = new ArrayList<>();
  CutTableGrid.Pixels pixels = pixels(image);
  for (int column = 0; column < 3; column++) {
   CutSheet.Bounds box = new CutSheet.Bounds(region.columnEdge(column), region.box.top,
    region.columnEdge(column + 1), region.box.bottom);
   all.addAll(extract(image, pixels, region, box, 1.35f, recognizer));
  }
  return new Candidate(CutSheet.read(all, image.getWidth(), image.getHeight(), pixels, region), region);
 }

 private static List<CutSheet.Word> extract(Bitmap original, CutTableGrid.Pixels pixels, TableOcrRegion region,
                                            CutSheet.Bounds box, float scale, TextRecognizer recognizer) throws InterruptedException {
  int width = box.right - box.left, height = box.height();
  int padding = 18;
  Bitmap prepared = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
  if (region == null) {
   new Canvas(prepared).drawBitmap(original, -box.left, -box.top, FILTER);
  } else {
   int[] row = new int[original.getWidth()];
   for (int y = box.top; y < box.bottom; y++) {
    pixels.readRow(y, row);
    region.prepareRow(y, row);
    prepared.setPixels(row, box.left, row.length, 0, y - box.top, width, 1);
   }
  }
  Bitmap padded = Bitmap.createBitmap(Math.round(width * scale) + 2 * padding,
   Math.round(height * scale) + 2 * padding, Bitmap.Config.ARGB_8888);
  Canvas canvas = new Canvas(padded);
  canvas.drawColor(Color.WHITE);
  canvas.drawBitmap(prepared, null, new RectF(padding, padding, padding + width * scale, padding + height * scale), FILTER);
  prepared.recycle();
  try {
   return words(InputImage.fromBitmap(padded, 0), box.left - padding / scale, box.top - padding / scale, scale, recognizer).elements;
  } finally {
   padded.recycle();
  }
 }

 private static Words words(InputImage image, float x, float y, float scale, TextRecognizer recognizer) throws InterruptedException {
  Words words = new Words();
  try {
   Text recognized = Tasks.await(recognizer.process(image), 12, java.util.concurrent.TimeUnit.SECONDS);
   for (Text.TextBlock block : recognized.getTextBlocks()) for (Text.Line line : block.getLines()) {
    android.graphics.Point[] corners = line.getCornerPoints();
    if (Math.abs(line.getAngle()) > 22 || (corners != null && corners.length >= 2 && corners[1].x <= corners[0].x)) continue;
    if (line.getText().length() >= 5) words.tilt.add(line.getAngle());
    for (Text.Element word : line.getElements()) {
     android.graphics.Rect b = word.getBoundingBox();
     if (b == null || b.isEmpty()) continue;
     words.elements.add(new CutSheet.Word(word.getText(), new CutSheet.Bounds(
      Math.round(x + b.left / scale), Math.round(y + b.top / scale),
      Math.round(x + b.right / scale), Math.round(y + b.bottom / scale)), word.getConfidence()));
    }
   }
  } catch (ExecutionException | java.util.concurrent.TimeoutException | RuntimeException error) {
   Log.w(TAG, "Text recognition pass failed", error);
  }
  return words;
 }

 private static Result result(Candidate candidate, Bitmap original, Bitmap image, TextRecognizer recognizer) throws InterruptedException {
  List<MainActivity.CutRow> rows = new ArrayList<>();
  List<RectF> highlights = new ArrayList<>();
  CutTableGrid.Pixels pixels = image == null ? null : pixels(image);
  for (CutSheet.Row row : candidate.rows) {
   Bitmap icon = null;
   if (valid(row.section, image)) {
    icon = thumbnail(Bitmap.createBitmap(image, row.section.left, row.section.top,
     row.section.right - row.section.left, row.section.height()), 720);
    highlights.add(normalized(row.section, image));
   }
   int length = row.length < 0 && !row.lengthConflict ? retry(image, pixels, candidate.region, row.lengthCell, false, recognizer) : row.length;
   int count = row.quantity < 0 && !row.quantityConflict ? retry(image, pixels, candidate.region, row.quantityCell, true, recognizer) : row.quantity;
   if (valid(row.lengthCell, image)) highlights.add(normalized(row.lengthCell, image));
   if (valid(row.quantityCell, image)) highlights.add(normalized(row.quantityCell, image));
   rows.add(cutRow(row, length, count, icon));
  }
  return new Result(rows, original, thumbnail(image, 840), highlights);
 }

 private static int retry(Bitmap image, CutTableGrid.Pixels pixels, TableOcrRegion region, CutSheet.Bounds box,
                          boolean quantity, TextRecognizer recognizer) throws InterruptedException {
  if (!valid(box, image)) return -1;
  if (ZeroCell.matches(pixels, image.getWidth(), box, false)) return 0;
  float scale = Math.max(1.5f, Math.min(4f, 105f / box.height()));
  int raw = CutSheet.number(extract(image, pixels, null, box, scale, recognizer), quantity);
  if (region == null) return raw;
  int clean = CutSheet.number(extract(image, pixels, region, box, scale, recognizer), quantity);
  return agreement(raw, clean);
 }

 private static boolean valid(CutSheet.Bounds box, Bitmap image) {
  return box != null && image != null && box.left >= 0 && box.top >= 0 && box.right <= image.getWidth()
   && box.bottom <= image.getHeight() && box.height() > 1 && box.right - box.left > 1;
 }

 private static RectF normalized(CutSheet.Bounds box, Bitmap image) {
  float width = image.getWidth(), height = image.getHeight();
  return new RectF(box.left / width, box.top / height, box.right / width, box.bottom / height);
 }

 private static CutTableGrid.Pixels pixels(Bitmap image) {
  int width = image.getWidth();
  return (y, row) -> image.getPixels(row, 0, width, 0, y, width, 1);
 }

 private static Bitmap contrast(Bitmap image) {
  Bitmap enhanced = Bitmap.createBitmap(image.getWidth(), image.getHeight(), Bitmap.Config.ARGB_8888);
  android.graphics.ColorMatrix matrix = new android.graphics.ColorMatrix();
  matrix.setSaturation(0);
  matrix.postConcat(new android.graphics.ColorMatrix(new float[]{1.7f,0,0,0,-77, 0,1.7f,0,0,-77, 0,0,1.7f,0,-77, 0,0,0,1,0}));
  Paint contrast = new Paint(FILTER);
  contrast.setColorFilter(new android.graphics.ColorMatrixColorFilter(matrix));
  new Canvas(enhanced).drawBitmap(image, 0, 0, contrast);
  return enhanced;
 }

 static Bitmap rotate(Bitmap image, float angle) {
  Matrix rotation = new Matrix();
  rotation.setRotate(angle);
  return Bitmap.createBitmap(image, 0, 0, image.getWidth(), image.getHeight(), rotation, true);
 }

 static Bitmap thumbnail(Bitmap image, int longest) {
  if (image == null) return null;
  float scale = Math.min(1f, (float) longest / Math.max(image.getWidth(), image.getHeight()));
  return Bitmap.createScaledBitmap(image, Math.max(1, Math.round(image.getWidth() * scale)),
   Math.max(1, Math.round(image.getHeight() * scale)), true);
 }

 static Bitmap crop(Bitmap image, RectF region) {
  int x = Math.max(0, Math.round(region.left * image.getWidth()));
  int y = Math.max(0, Math.round(region.top * image.getHeight()));
  int width = Math.min(image.getWidth(), Math.round(region.right * image.getWidth())) - x;
  int height = Math.min(image.getHeight(), Math.round(region.bottom * image.getHeight())) - y;
  if (width < 24 || height < 24) throw new IllegalArgumentException("Kesim tablosu alanı çok küçük.");
  return Bitmap.createBitmap(image, x, y, width, height);
 }
}
