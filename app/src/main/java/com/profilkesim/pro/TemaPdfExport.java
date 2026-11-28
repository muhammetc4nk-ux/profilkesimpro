package com.profilkesim.pro;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class TemaPdfExport {
 private static final int MARGIN = 38;
 private static final int INK = 0xff192f3e;
 private static final int MUTED = 0xff4d6372;
 private static final int RULE = 0xffd7e4ea;
 private static final int CUT = 0xff16864d, WASTE = 0xffc53340, KERF = 0xffffca28, KERF_INK = 0xff785000;

 private TemaPdfExport() {}

 private static int wholeMm(int value) {
  return Math.round(value / (float) ShopDimensions.PER_MM);
 }

 static void write(OutputStream output, Resources resources, String name, TemaCatalog.Series series,
                   TemaJoinery.Order order, TemaJoinery.Plan plan, Set<Integer> leftHinges, long timestamp, int stock, int kerf) throws IOException {
  boolean landscape = order.width > order.height;
  int pageWidth = landscape ? 842 : 595, pageHeight = landscape ? 595 : 842;
  PdfDocument pdf = new PdfDocument();
  Bitmap balcony = BitmapFactory.decodeResource(resources, R.drawable.pdf_balcony);
  Pages pages = new Pages(pdf, pageWidth, pageHeight, series.label + " · " + name,
   WorkshopClock.format(timestamp, "dd.MM.yyyy  HH:mm:ss"), balcony);
  Map<Integer, Bitmap> sections = new LinkedHashMap<>();
  try {
   pages.next("İmalat çizimi");
   pages.line("Dış kasa  " + size(order.width, order.height) + "   ·   " + order.quantity + " doğrama", "", false);
   Canvas canvas = pages.page.getCanvas();
   int top = Math.round(pages.y);
   int width = pageWidth - 2 * MARGIN, height = pageHeight - top - MARGIN - 20;
   canvas.save();
   canvas.translate(MARGIN, top);
   canvas.clipRect(0, 0, width, height);
   new TemaDiagramRenderer(order, plan, series, leftHinges, .86f, true).draw(canvas, width, height);
   canvas.restore();
   pages.y = pageHeight - MARGIN - 15;
   pages.line("Tüm ölçüler mm. Profil payı toplam düşümü gösterir.", "", false);

   writeOptimization(pages, resources, sections, name, series, plan, stock, kerf);
   pages.next("Profil kesim listesi");
   for (Map.Entry<String, List<TemaJoinery.Cut>> group : plan.cutsByProfile().entrySet()) {
    TemaCatalog.Profile profile = series.find(group.getKey());
    Bitmap symbol = profileImage(resources, sections, profile);
    String label = series.displayOf(group.getKey());
    if (pages.y + 110 > pages.height - MARGIN) pages.next("Profil kesim listesi · Devam");
    pages.profileBox(label);
    pages.cutHeader();
    for (TemaJoinery.Cut cut : group.getValue()) pages.cutRow(label, cut, symbol, label);
    pages.y += 12;
   }

   pages.next("Bölme ölçüleri ve profil payları");
   pages.heading("Dış en hesabı");
   for (List<Integer> chain : plan.layout.widthChains) pages.line(plan.layout.widthBreakdown(chain), "", true);
   pages.heading("Bölme iç ölçüleri · En × Boy");
   for (int i = 0; i < plan.layout.bays.size(); i++) {
    int number = i + 1;
    TemaLayout.Opening bay = plan.layout.bays.get(i);
    String kind = TemaBayDimensions.kind(bay, order.openingSashes.contains(number), order.emptyCells.contains(number));
    pages.line(TemaBayDimensions.caption(number, kind), size(bay.width(), bay.height()), true);
   }
   pages.heading("Çizimdeki profil payları");
   Map<String, TemaJoinery.ProfileMark> marks = new LinkedHashMap<>();
   for (TemaJoinery.ProfileMark mark : plan.profileMarks) {
    if (mark.role == TemaJoinery.ProfileRole.SASH) continue;
    marks.putIfAbsent(mark.code + ":" + mark.face + ":" + mark.role, mark);
   }
   for (TemaJoinery.ProfileMark mark : marks.values()) {
    String role = mark.role == TemaJoinery.ProfileRole.FRAME ? "Kasa" : "Orta kayıt";
    pages.line(series.nameOf(mark.code) + " · " + role, mark.allowanceText(), true);
   }
   if (!plan.panes.isEmpty()) {
    pages.next("Cam kesim ölçüleri");
    pages.heading("Cam kesim listesi");
    pages.glassHeader();
    Map<String, List<TemaJoinery.Pane>> glassGroups = new LinkedHashMap<>();
    for (TemaJoinery.Pane pane : plan.panes) {
     String key = wholeMm(pane.width) + "×" + wholeMm(pane.height);
     glassGroups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(pane);
    }
    for (List<TemaJoinery.Pane> group : glassGroups.values()) pages.glassRow(group, order.quantity);
   }
   pages.finish();
   pdf.writeTo(output);
  } finally {
   try {
    pages.finish();
   } finally {
    try {
     pdf.close();
    } finally {
     if (balcony != null) balcony.recycle();
     for (Bitmap bitmap : sections.values()) if (bitmap != null) bitmap.recycle();
    }
   }
  }
 }

 private static Bitmap profileImage(Resources resources, Map<Integer, Bitmap> sections, TemaCatalog.Profile profile) {
  if (profile == null || profile.image == 0) return null;
  if (!sections.containsKey(profile.image)) sections.put(profile.image, BitmapFactory.decodeResource(resources, profile.image));
  return sections.get(profile.image);
 }

 private static void writeOptimization(Pages pages, Resources resources, Map<Integer, Bitmap> sections,
                                       String name, TemaCatalog.Series series,
                                       TemaJoinery.Plan plan, int stock, int kerf) {
  pages.next("Profil bazında kesim optimizasyonu");
  pages.line("Stok boyu " + metres(stock) + " · Testere payı " + mm(kerf) + " mm/kesim", "", false);
  TemaCutBatch.Result result;
  try {
   result = TemaCutBatch.packPlan(name, plan, stock, kerf);
  } catch (IllegalArgumentException error) {
   pages.line("Optimizasyon oluşturulamadı", "", false);
   pages.line(error.getMessage(), "", true);
   return;
  }
  pages.line("Toplam " + result.barCount + " boy · " + result.pieceCount + " parça",
   "Stok " + metres((long) stock * result.barCount) + " · Fire " + metres(result.remaining), true);
  pages.line("Toplam testere kaybı", mm((long) kerf * result.pieceCount) + " mm", true);
  pages.profileBox("Gerekli malzeme · Stok boyu adedi");
  for (TemaCutBatch.Profile profile : result.profiles.values()) {
   if (pages.y + 24 > pages.height - MARGIN) {
    pages.next("Gerekli malzeme · Devam");
    pages.profileBox("Gerekli malzeme · Stok boyu adedi");
   }
   long length = 0;
   for (TemaCutBatch.Bar bar : profile.bars) length += bar.layout.stock;
   pages.line(series.displayOf(profile.key), profile.bars.size() + " boy × " + metres(stock)
    + " = " + metres(length), true);
  }
  pages.y += 12;
  if (pages.y + 24 > pages.height - MARGIN) pages.next("Kesim optimizasyonu · Devam");
  pages.legend();
  for (TemaCutBatch.Profile profile : result.profiles.values()) {
   long net = 0, fire = 0, saw = 0;
   for (TemaCutBatch.Bar bar : profile.bars) {
    fire += bar.layout.remaining();
    saw += (long) kerf * bar.pieces.size();
    net += bar.layout.used - (long) kerf * bar.pieces.size();
   }
   String title = profile.key + " · " + series.nameOf(profile.key);
   Bitmap section = profileImage(resources, sections, series.find(profile.key));
   if (pages.y + 190 > pages.height - MARGIN) pages.next("Kesim optimizasyonu · Devam");
   pages.optimizationProfile(title, section);
   pages.line(profile.bars.size() + " boy × " + metres(stock) + " = " + metres((long) stock * profile.bars.size()), "", false);
   pages.line("Net kesim " + metres(net) + " · Testere " + metres(saw) + " · Fire " + metres(fire), "", true);
   for (int index = 0; index < profile.bars.size(); index++) {
    pages.stockBar(title, section, index + 1, profile.bars.get(index), kerf);
   }
  }
 }

 private static String metres(long amount) {
  return java.math.BigDecimal.valueOf(amount, 4).stripTrailingZeros().toPlainString().replace('.', ',') + " m";
 }

 private static String mm(int value) { return ShopDimensions.mm(value); }
 private static String mm(long value) {
  return java.math.BigDecimal.valueOf(value, 1).stripTrailingZeros().toPlainString().replace('.', ',');
 }
 private static String size(int width, int height) { return TemaBayDimensions.size(width, height); }

 private static final class Pages {
  final PdfDocument pdf;
  final int width, height;
  final String title, timestamp;
  final Bitmap backdrop;
  final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
  final RectF picture = new RectF();
  PdfDocument.Page page;
  boolean alternate;
  int number;
  float y;

  Pages(PdfDocument pdf, int width, int height, String title, String timestamp, Bitmap backdrop) {
   this.pdf = pdf;
   this.width = width;
   this.height = height;
   this.title = title;
   this.timestamp = timestamp;
   this.backdrop = backdrop;
  }

  void next(String label) {
   finish();
   page = pdf.startPage(new PdfDocument.PageInfo.Builder(width, height, ++number).create());
   drawPageBackground(page.getCanvas());
   float timestampWidth = 132;
   text(label, MARGIN, MARGIN, 10, MUTED, true, width - 2 * MARGIN - timestampWidth - 8);
   text(timestamp, width - MARGIN - timestampWidth, MARGIN, 10, MUTED, true, timestampWidth);
   text(title, MARGIN, MARGIN + 26, 22, INK, true, width - 2 * MARGIN);
   y = MARGIN + 49;
  }

  private void drawPageBackground(Canvas canvas) {
   canvas.drawColor(android.graphics.Color.WHITE);
   if (backdrop != null) {
    float scale = Math.max(width / (float) backdrop.getWidth(), height / (float) backdrop.getHeight());
    float dx = (width - backdrop.getWidth() * scale) / 2;
    float dy = (height - backdrop.getHeight() * scale) / 2;
    canvas.drawBitmap(backdrop, null, new RectF(dx, dy, width - dx, height - dy), bitmapPaint);
   }
   Paint decoration = new Paint(Paint.ANTI_ALIAS_FLAG);
   decoration.setColor(0xebffffff);
   float inset = MARGIN - 16;
   canvas.drawRoundRect(inset, 19, width - inset, height - 19, 10, 10, decoration);
   int[] colors = {0xffff48a8, 0xff784cff, 0xff15dfea, 0xff4ade80, 0xffffc145};
   decoration.setShader(new android.graphics.LinearGradient(0, 0, width, 0, colors, null, android.graphics.Shader.TileMode.CLAMP));
   canvas.drawRoundRect(inset, 10, width - inset, 14, 2, 2, decoration);
   canvas.drawRoundRect(inset, height - 14, width - inset, height - 10, 2, 2, decoration);
  }

  void heading(String value) {
   if (y > height - MARGIN - 40) next("İmalat föyü");
   text(value, MARGIN, y, 13, INK, true, width - 2 * MARGIN);
   y += 23;
  }

  void line(String label, String measurement, boolean ruled) {
   if (y > height - MARGIN) next("İmalat föyü");
   paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
   paint.setTextSize(10);
   float measureWidth = paint.measureText(measurement);
   text(label, MARGIN, y, 10, INK, false, width - 2 * MARGIN - (measurement.isEmpty() ? 0 : measureWidth + 18));
   if (!measurement.isEmpty()) text(measurement, width - MARGIN - measureWidth, y, 10, MUTED, false, measureWidth + 1);
   if (ruled) {
    paint.setColor(RULE);
    paint.setStrokeWidth(.55f);
    page.getCanvas().drawLine(MARGIN, y + 6, width - MARGIN, y + 6, paint);
   }
   y += 20;
  }

  private float infoColumn() { return MARGIN + 73; }

  private float quantityColumn() { return width - MARGIN - 226; }

  void profileBox(String title) {
   paint.setColor(0xff25485d);
   page.getCanvas().drawRoundRect(MARGIN, y, width - MARGIN, y + 27, 5, 5, paint);
   text(title, MARGIN + 9, y + 17, 11, 0xfff4fbff, true, width - 2 * MARGIN - 18);
   y += 27;
  }

  void cutHeader() {
   Canvas canvas = page.getCanvas();
   paint.setColor(0xffdcecf4);
   canvas.drawRect(MARGIN, y, width - MARGIN, y + 27, paint);
   float baseline = y + 17;
   float quantity = quantityColumn();
   text("Kesit", MARGIN + 8, baseline, 10, INK, true, 48);
   text("Profil / Parça", infoColumn(), baseline, 10, INK, true, quantity - infoColumn() - 10);
   text("Adet", quantity, baseline, 10, INK, true, 41);
   text("Boy (mm)", quantity + 44, baseline, 10, INK, true, 67);
   text("1. uç", quantity + 118, baseline, 10, INK, true, 46);
   text("2. uç", quantity + 171, baseline, 10, INK, true, 47);
   y += 27;
   alternate = false;
  }

  void cutRow(String profile, TemaJoinery.Cut cut, Bitmap symbol, String heading) {
   float rowHeight = 49;
   if (y + rowHeight > height - MARGIN) {
    next("Profil kesim listesi · Devam");
    profileBox(heading);
    cutHeader();
   }
   Canvas canvas = page.getCanvas();
   if (alternate) {
    paint.setColor(0xfff1f7fa);
    canvas.drawRect(MARGIN, y, width - MARGIN, y + rowHeight, paint);
   }
   alternate = !alternate;
   drawSection(symbol, rowHeight);
   float quantity = quantityColumn(), nameWidth = quantity - infoColumn() - 10;
   text(profile, infoColumn(), y + 20, 11, INK, true, nameWidth);
   text(cut.role, infoColumn(), y + 36, 9, MUTED, false, nameWidth);
   text(String.valueOf(cut.quantity), quantity, y + 29, 11, INK, false, 41);
   text(mm(cut.length), quantity + 44, y + 29, 11, INK, false, 67);
   text(cut.angle + "°", quantity + 118, y + 29, 11, INK, false, 46);
   text(cut.endAngle + "°", quantity + 171, y + 29, 11, INK, false, 47);
   y += rowHeight;
   paint.setColor(RULE);
   paint.setStrokeWidth(.55f);
   canvas.drawLine(MARGIN, y, width - MARGIN, y, paint);
  }

  void legend() {
   String[] labels = {"Kesilen parça", "Kalan fire", "Testere payı"};
   int[] colors = {CUT, WASTE, KERF};
   float x = MARGIN;
   for (int i = 0; i < labels.length; i++) {
    paint.setColor(colors[i]);
    page.getCanvas().drawRect(x, y - 9, x + 9, y, paint);
    text(labels[i], x + 14, y, 10, INK, false, 106);
    x += 118;
   }
   y += 24;
  }

  void optimizationProfile(String title, Bitmap section) {
   if (y + 132 > height - MARGIN) next("Kesim optimizasyonu · Devam");
   profileBox(title);
   if (section == null) {
    return;
   }
   drawPicture(section, MARGIN + 36, y + 24, 68, 40);
   y += 49;
  }

  void roomForBar(String profile, Bitmap section, float space) {
   if (y + space <= height - MARGIN) return;
   next("Kesim optimizasyonu · Devam");
   optimizationProfile(profile, section);
  }

  void stockBar(String profile, Bitmap section, int number, TemaCutBatch.Bar bar, int kerf) {
   roomForBar(profile, section, 70);
   String label = "Boy " + number + " · " + mm(bar.layout.stock) + " mm";
   text(label, MARGIN, y, 10, INK, true, width / 2f);
   String fire = "Fire " + mm(bar.layout.remaining()) + " mm";
   paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
   paint.setTextSize(10);
   text(fire, width - MARGIN - paint.measureText(fire), y, 10, WASTE, true, width / 2f);
   y += 6;
   float left = MARGIN, scale = (width - 2f * MARGIN) / bar.layout.stock;
   for (int i = 0; i < bar.pieces.size(); i++) {
    left = segment(left, bar.pieces.get(i).length * scale, CUT);
    if (i + 1 < bar.pieces.size()) {
     paint.setColor(0xffeef8f0);
     paint.setStrokeWidth(.45f);
     page.getCanvas().drawLine(left, y, left, y + 9, paint);
    }
   }
   long saw = (long) kerf * bar.pieces.size();
   left = segment(left, saw * scale, KERF);
   segment(left, bar.layout.remaining() * scale, WASTE);
   y += 24;
   if (saw > 0) {
    paint.setColor(KERF);
    page.getCanvas().drawRect(MARGIN, y - 8, MARGIN + 8, y, paint);
    text("Testere kaybı " + bar.pieces.size() + " × " + mm(kerf) + " = " + mm(saw) + " mm",
     MARGIN + 13, y, 9, KERF_INK, true, width - 2 * MARGIN - 13);
    y += 14;
   }
   StringBuilder row = new StringBuilder();
   Map<String, Integer> counts = new LinkedHashMap<>();
   for (TemaCutBatch.Piece piece : bar.pieces) {
    String spec = mm(piece.length) + " mm (" + piece.ends + ")";
    counts.put(spec, counts.getOrDefault(spec, 0) + 1);
   }
   for (Map.Entry<String, Integer> group : counts.entrySet()) {
    String entry = group.getValue() + " × " + group.getKey();
    paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
    paint.setTextSize(9);
    if (row.length() > 0 && paint.measureText(row + "  ·  " + entry) > width - 2 * MARGIN) {
     roomForBar(profile + " · Boy " + number, section, 16);
     text(row.toString(), MARGIN, y, 9, CUT, false, width - 2 * MARGIN);
     y += 14;
     row.setLength(0);
    }
    if (row.length() > 0) row.append("  ·  ");
    row.append(entry);
   }
   roomForBar(profile + " · Boy " + number, section, 16);
   text(row.toString(), MARGIN, y, 9, CUT, false, width - 2 * MARGIN);
   y += 25;
  }

  private float segment(float left, float size, int color) {
   paint.setColor(color);
   page.getCanvas().drawRect(left, y, left + size, y + 9, paint);
   return left + size;
  }

  private void drawSection(Bitmap symbol, float rowHeight) {
   if (symbol == null) {
    text("—", MARGIN + 27, y + 29, 10, MUTED, false, 28);
    return;
   }
   drawPicture(symbol, MARGIN + 32, y + rowHeight / 2, 56, rowHeight - 10);
  }

  void glassHeader() {
   Canvas canvas = page.getCanvas();
   paint.setColor(0xffdcecf4);
   canvas.drawRect(MARGIN, y, width - MARGIN, y + 27, paint);
   glassColumns("Bölme", "Tip", "En (mm)", "Boy (mm)", "Adet", y + 17, true);
   y += 27;
   alternate = false;
  }

  void glassRow(List<TemaJoinery.Pane> group, int quantity) {
   TemaJoinery.Pane first = group.get(0);
   StringBuilder bays = new StringBuilder();
   boolean fixed = false, sash = false;
   for (TemaJoinery.Pane pane : group) {
    if (bays.length() > 0) bays.append(", ");
    bays.append(pane.number);
    fixed |= pane.sash == null;
    sash |= pane.sash != null;
   }
   if (y + 30 > height - MARGIN) {
    next("Cam kesim ölçüleri · Devam");
    glassHeader();
   }
   Canvas canvas = page.getCanvas();
   if (alternate) {
    paint.setColor(0xfff1f7fa);
    canvas.drawRect(MARGIN, y, width - MARGIN, y + 30, paint);
   }
   alternate = !alternate;
   glassColumns(bays.toString(), fixed && sash ? "Sabit / Kanat" : fixed ? "Sabit" : "Kanat",
    String.valueOf(wholeMm(first.width)), String.valueOf(wholeMm(first.height)),
    String.valueOf(group.size() * quantity), y + 19, false);
   y += 30;
   paint.setColor(RULE);
   paint.setStrokeWidth(.55f);
   canvas.drawLine(MARGIN, y, width - MARGIN, y, paint);
  }

  private void glassColumns(String bay, String kind, String paneWidth, String paneHeight, String qty,
                            float baseline, boolean header) {
   String[] values = {bay, kind, paneWidth, paneHeight, qty};
   float column = (width - 2f * MARGIN) / values.length;
   for (int i = 0; i < values.length; i++) {
    text(values[i], MARGIN + i * column + 10, baseline, 11, INK, header, column - 20);
   }
  }

  private void drawPicture(Bitmap symbol, float cx, float cy, float width, float height) {
   float scale = Math.min(width / symbol.getWidth(), height / symbol.getHeight());
   float halfWidth = symbol.getWidth() * scale / 2, halfHeight = symbol.getHeight() * scale / 2;
   picture.set(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight);
   page.getCanvas().drawBitmap(symbol, null, picture, bitmapPaint);
  }

  void finish() {
   if (page == null) return;
   text(String.valueOf(number), width - MARGIN - 12, height - 20, 9, MUTED, false, 40);
   pdf.finishPage(page);
   page = null;
  }

  private void text(String value, float x, float baseline, int size, int color, boolean bold, float max) {
   paint.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
   paint.setTextSize(size);
   paint.setColor(color);
   if (paint.measureText(value) > max) {
    int fit = paint.breakText(value, true, Math.max(0, max - paint.measureText("…")), null);
    value = value.substring(0, fit) + "…";
   }
   page.getCanvas().drawText(value, x, baseline, paint);
  }
 }
}
