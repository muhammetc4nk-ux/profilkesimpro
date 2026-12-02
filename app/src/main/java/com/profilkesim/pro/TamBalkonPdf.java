package com.profilkesim.pro;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class TamBalkonPdf {
 private static final int PAGE_WIDTH = 595, PAGE_HEIGHT = 842, MARGIN = 24;
 private static final int INK = 0xff182831, RULE = 0xffa4b1b5, FILL = 0xffdfebed;
 private static final int CUT = 0xff258658, REMAIN = 0xffc8444f, KERF = 0xfff5be28;

 private TamBalkonPdf() {}

 static void write(OutputStream stream, String customer, List<TamBalkon.Position> positions, int stock,
                   Map<Integer, TemaCutBatch.Result> batches) throws IOException {
  PdfDocument document = new PdfDocument();
  try {
   Writer writer = new Writer(document);
   try {
    for (TamBalkon.Position position : positions) writer.position(customer, position, stock);
    writer.optimization(batches);
   } finally {
    writer.finish();
   }
   document.writeTo(stream);
  } finally {
   document.close();
  }
 }

 static void writePhotoPlan(OutputStream stream, String source, Map<MainActivity.ProfileCutPlan, List<CutPacking.Bar>> plans,
                            int kerf) throws IOException {
  PdfDocument document = new PdfDocument();
  try {
   Writer writer = new Writer(document, "PROFİLX · FOTOĞRAFTAN KESİM PLANI");
   try { writer.photoOptimization(source, plans, kerf); }
   finally { writer.finish(); }
   document.writeTo(stream);
  } finally { document.close(); }
 }

 static void writeSlideMaster(OutputStream stream, String name, SlideMasterPlan plan,
                              Map<MainActivity.ProfileCutPlan, List<CutPacking.Bar>> packed) throws IOException {
  PdfDocument document = new PdfDocument();
  try {
   Writer writer = new Writer(document, "ALBERT GENAU · SÜRME İMALAT");
   try {
    writer.slideMaster(name, plan);
    writer.slideOptimization(name, plan, packed);
   } finally { writer.finish(); }
   document.writeTo(stream);
  } finally { document.close(); }
 }

 static void elevation(Canvas canvas, TamBalkon.Position p, float x, float y, float w, float h, boolean labels) {
  Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
  pen.setColor(0xffd9eef3);
  canvas.drawRect(x, y, x + w, y + h, pen);
  int profileColor = TamBalkon.SWATCHES[p.color];
  float edge = Math.max(3, w * .045f);
  pen.setColor(profileColor);
  float sum = p.glassHeight(0) + p.glassHeight(1) + p.glassHeight(2);
  float rowY = y;
  for (int i = 0; i < 3; i++) {
   float lower = rowY + h * p.glassHeight(i) / sum;
   pen.setColor(profileColor);
   canvas.drawRect(x, rowY, x + w, rowY + edge * .75f, pen);
   if (labels) {
    pen.setColor(INK);
    pen.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    pen.setTextSize(Math.min(12, w * .078f));
    pen.setTextAlign(Paint.Align.CENTER);
    canvas.drawText(TamBalkon.GLASS_NAMES[i], x + w / 2, (rowY + lower) / 2 + 2, pen);
    if (i < 2) {
     float arrowX = x + w - edge * 2.3f, arrowY = (rowY + lower) / 2;
     canvas.drawLine(arrowX, arrowY - 6, arrowX, arrowY + 6, pen);
     canvas.drawLine(arrowX, arrowY + 6, arrowX - 3, arrowY + 2, pen);
     canvas.drawLine(arrowX, arrowY + 6, arrowX + 3, arrowY + 2, pen);
    }
   }
   rowY = lower;
  }
  pen.setColor(profileColor);
  canvas.drawRect(x, y, x + edge, y + h, pen);
  canvas.drawRect(x + w - edge, y, x + w, y + h, pen);
  canvas.drawRect(x, y + h - edge, x + w, y + h, pen);
  if (p.color == 0) {
   pen.setColor(0xff899397);
   for (int i = 1; i < 32; ++i) {
    float dot = i * h / 32;
    canvas.drawCircle(x + edge * (i % 3 + 1) / 4, y + dot, .55f, pen);
    canvas.drawCircle(x + w - edge * (i % 3 + 1) / 4, y + dot, .55f, pen);
   }
  }
 }

 private static final class Writer {
  private final PdfDocument document;
  private final String banner;
  private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Typeface normal = Typeface.create("sans-serif", Typeface.NORMAL);
  private final Typeface bold = Typeface.create("sans-serif", Typeface.BOLD);
  private PdfDocument.Page page;
  private Canvas canvas;
  private int number;
  private float y;

  Writer(PdfDocument document) { this(document, "ALBERT GENAU · TAM BALKON"); }
  Writer(PdfDocument document, String banner) { this.document = document; this.banner = banner; }

  void page(String title) {
   finish();
   page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, ++number).create());
   canvas = page.getCanvas();
   canvas.drawColor(Color.WHITE);
   text(banner, MARGIN, 37, 15, true);
   text(title, MARGIN, 55, 10, true);
   text("ProfilX   /   " + number, PAGE_WIDTH - 84, PAGE_HEIGHT - 16, 8, false);
   y = 69;
  }

  void finish() {
   if (page != null) document.finishPage(page);
   page = null;
  }

  void position(String customer, TamBalkon.Position p, int stock) {
   page("VERTIFLEX CLEAN TWIN · Üç panelli imalat föyü");
   y = cells(MARGIN, y, 9, true, new int[]{150, 217}, "Poz · " + p.name, "Müşteri · " + customer);
   float colorTop = y;
   y = cells(MARGIN, y, 8, false, new int[]{19, 348}, "", TamBalkon.COLORS[p.color] + "   |   " + TamBalkon.MOTORS[p.motor]);
   fill(MARGIN + 4, colorTop + 3, 11, 8, TamBalkon.SWATCHES[p.color]);
   y += 5;
   y = cells(MARGIN, y, 8, true, new int[]{367}, "BÖLÜM ÖLÇÜLERİ");
   int[] sizes = {87, 87, 102, 91};
   y = cells(MARGIN, y, 7.5f, true, sizes, "Dış en (mm)", "Dış yükseklik (mm)", "Yuvarlanan yükseklik", "Cam sayısı");
   y = cells(MARGIN, y, 8, false, sizes, String.valueOf(p.width), String.valueOf(p.height),
    String.valueOf(p.roundedHeight()), "3");
   y += 5;
   y = cells(MARGIN, y, 8, true, new int[]{367}, "CAM ÖLÇÜLERİ");
   int[] glass = {75, 177, 67, 48};
   y = cells(MARGIN, y, 7.5f, true, glass, "En × Boy (mm)", "Cam tanımı", "Panel", "Miktar");
   for (int i = 0; i < 3; i++) {
    y = cells(MARGIN, y, 7.5f, false, glass, p.glassWidth(i) + " × " + p.glassHeight(i),
     TamBalkon.GLASS_TYPES[i], TamBalkon.GLASS_NAMES[i], "1 adet");
   }
   y = cells(MARGIN, y, 7, false, new int[]{367}, "Cam en payı · Dış −141 mm  /  Orta ve iç −145 mm  |  Cam boyu · T−92 / T−83 / T−81");
   y += 5;
   y = cells(MARGIN, y, 8, true, new int[]{367}, "PROFİL KESİM ÖLÇÜLERİ");
   int[] profileColumns = {42, 180, 45, 32, 68};
   y = cells(MARGIN, y, 7.5f, true, profileColumns, "Kesit", "Profil / Yeri", "Boy (mm)", "Adet", "Pay");
   for (int i = 0; i < TamBalkon.PROFILES.size(); i++) {
    TamBalkon.Profile row = TamBalkon.PROFILES.get(i);
    String title = p.profileTitle(row) + (row.section.isEmpty() ? "" : " · " + row.section);
    float top = y;
    y = cells(17, MARGIN, y, 7.2f, false, profileColumns, "", title, String.valueOf(p.cut(i)),
     String.valueOf(row.quantity), p.adjusted.containsKey(i) ? "Elle · " + p.profileFormula(row) : p.profileFormula(row));
    TamBalkonSections.draw(canvas, row.code, MARGIN + 4, top + 2, 34, y - top - 4, INK);
   }

   float x = 415, w = 139, h = Math.min(218, w * p.height / p.width);
   text("ÖN GÖRÜNÜŞ", x, 96, 8, true);
   elevation(canvas, p, x, 114, w, h, true);
   line(x, 108, x + w, 108);
   text(p.width + " mm", x + 45, 105, 8, false);
   text("Yükseklik " + p.height + " mm", x, 127 + h, 8, false);
   cells(x, 140 + h, 7.5f, true, new int[]{146}, "Renk · " + TamBalkon.COLORS[p.color]);
   cells(x, 171 + h, 7.5f, false, new int[]{146}, "T = ⌊(dış yükseklik − 1) / 3⌋ = " + p.module() + " mm. Çizim şematiktir.");
   drive(x, 216 + h);
   if (!p.reference()) cells(x, 405 + h, 7.5f, false, new int[]{146}, "Hesap kaynağı · Örnek föylerden türetilen ölçüler");
   if (y + 136 > 800) {
    page("VERTIFLEX CLEAN TWIN · Poz aksesuarları");
    y = cells(MARGIN, y, 9, true, new int[]{367}, "Poz · " + p.name);
   }
   y += 5;
   y = cells(MARGIN, y, 8, true, new int[]{367}, "AKSESUAR, CONTA VE FIRÇA");
   for (int i = 0; i < TamBalkon.ACCESSORIES.length; i++) {
    y = cells(MARGIN, y, 7.2f, false, new int[]{277, 90}, TamBalkon.ACCESSORIES[i], TamBalkon.accessory(p, i));
   }
   y += 4;
   y = cells(MARGIN, y, 7, false, new int[]{367}, "Uygun kanal sayılı AG kumandayı siparişte belirtin. Stok 5/6 m grubu · " + stock + " mm.");
  }

  void slideMaster(String name, SlideMasterPlan plan) {
   SlideMasterPlan.Order order = plan.order;
   page(SlideMasterPlan.SYSTEM + " · İmalat föyü");
   y = cells(MARGIN, y, 10, true, new int[]{547}, "Poz · " + name + "   |   " + order.configuration());
   y = cells(MARGIN, y, 9, false, new int[]{274, 273},
    "Dış ölçü · " + SlideMasterWorkshop.size(order.width, order.height),
    "İç ölçü · " + SlideMasterWorkshop.size(order.innerWidth, order.innerHeight));
   y = cells(MARGIN, y, 8.5f, false, new int[]{274, 273},
    "İç en: " + (order.customInnerWidth ? "ölçülen" : "hesaplanan")
      + "  /  İç boy: " + (order.customInnerHeight ? "ölçülen" : "hesaplanan"),
    "Toplam yatay kanat payı · " + ShopDimensions.mm(order.jointDeduction) + " mm");
   float swatch = y;
   y = cells(16, MARGIN, y, 9, false, new int[]{24, 523}, "", "Profil rengi · " + SlideMasterWorkshop.COLORS[plan.color]);
   fill(MARGIN + 5, swatch + 4, 14, 8, TamBalkon.SWATCHES[plan.color]);
   if (!order.referenceConfiguration()) {
    y = cells(MARGIN, y, 8, true, new int[]{547}, "Kesim payları ve profil adetleri 3 camlı örnekten uyarlanmıştır.");
   }
   y += 8;
   SlideMasterDrawing.draw(canvas, plan, MARGIN, y, SlideMasterDrawing.WIDTH);
   y += SlideMasterDrawing.HEIGHT + 8;
   y = cells(MARGIN, y, 9, true, new int[]{547}, "CAM LİSTESİ · 4+12+4 mm Isıcam · Toplam " + order.panels + " adet");
   int[] glassColumns = {104, 125, 124, 99, 95};
   y = cells(MARGIN, y, 8, true, glassColumns, "Cam (soldan)", "En (mm)", "Boy (mm)", "Ray (içten)", "Adet");
   for (int panel = 0; panel < order.panels; panel++) {
    y = cells(MARGIN, y, 8.4f, false, glassColumns, "C" + (panel + 1), ShopDimensions.mm(plan.glassWidth),
     ShopDimensions.mm(plan.glassHeight), String.valueOf(order.stackSide.railForPanel(panel, order.panels)), "1");
   }
   y = cells(MARGIN, y, 8, false, new int[]{547}, "Cam eni = kanat eni − 3 mm  /  Cam boyu = iç net boy − 136 mm");
   y += 7;
   y = cells(MARGIN, y, 9, true, new int[]{547}, "PROFİL KESİM LİSTESİ · Kesitler şematiktir");
   int[] columns = {46, 212, 57, 35, 197};
   y = cells(MARGIN, y, 8.5f, true, columns, "Kesit", "Kod / Profil / Konum", "Boy (mm)", "Adet", "Boy hesabı / Uç açıları");
   for (SlideMasterPlan.Cut row : plan.cuts) {
    if (y + 27 > 787) {
     page("PROFİL KESİM LİSTESİ · " + name + " · Devam");
     y = cells(MARGIN, y, 8.5f, true, columns, "Kesit", "Kod / Profil / Konum", "Boy (mm)", "Adet", "Boy hesabı / Uç açıları");
    }
    float top = y;
    y = cells(23, MARGIN, y, 8.1f, false, columns, "", plan.profileTitle(row.profile), ShopDimensions.mm(row.length),
     String.valueOf(row.quantity), row.basis + (row.profile.miter ? " · 45°/45°" : " · 90°/90°"));
    TamBalkonSections.draw(canvas, row.profile.code, MARGIN + 4, top + 3, 38, y - top - 6, INK);
   }
  }

  void slideOptimization(String name, SlideMasterPlan plan, Map<MainActivity.ProfileCutPlan, List<CutPacking.Bar>> packed) {
   slideOptimizationPage(name, plan, false);
   long stock = 0, remainder = 0;
   int pieces = 0, bars = 0;
   for (List<CutPacking.Bar> group : packed.values()) {
    bars += group.size();
    for (CutPacking.Bar bar : group) {
     pieces += bar.pieces.size();
     stock += bar.stock;
     remainder += bar.remaining();
    }
   }
   y = cells(MARGIN, y, 8.7f, true, new int[]{547}, bars + " stok çubuğu · " + pieces + " kesim parçası");
   stockTotals(stock, remainder, pieces);
   for (Map.Entry<MainActivity.ProfileCutPlan, List<CutPacking.Bar>> entry : packed.entrySet()) {
    MainActivity.ProfileCutPlan profile = entry.getKey();
    List<CutPacking.Bar> group = entry.getValue();
    int groupStock = 0, groupRemainder = 0, groupPieces = 0;
    for (CutPacking.Bar bar : group) {
     groupStock += bar.stock;
     groupRemainder += bar.remaining();
     groupPieces += bar.pieces.size();
    }
    if (y > 620) slideOptimizationPage(name, plan, true);
    photoGroup(profile);
    stockTotals(groupStock, groupRemainder, groupPieces);
    int number = 0;
    for (CutPacking.Bar bar : group) {
     if (y > 690) {
      slideOptimizationPage(name, plan, true);
      photoGroup(profile);
     }
     boolean miter = profile.name.endsWith("45°/45°");
     slideStockBar(bar, ++number, miter, () -> {
      slideOptimizationPage(name, plan, true);
      photoGroup(profile);
     });
    }
   }
  }

  private void slideOptimizationPage(String name, SlideMasterPlan plan, boolean continuation) {
   page(continuation ? "PROFİL KESİM OPTİMİZASYONU · Devam" : "PROFİL KESİM OPTİMİZASYONU");
   y = cells(MARGIN, y, 9, true, new int[]{547}, "Poz · " + name + "   |   " + SlideMasterWorkshop.COLORS[plan.color]);
   paintLegend(MARGIN, y + 4, CUT, "Kesilecek parça");
   paintLegend(MARGIN + 143, y + 4, REMAIN, "Kalan stok");
   paintLegend(MARGIN + 273, y + 4, KERF, "Testere payı · 5 mm / kesim");
   y += 22;
   slideMachineLayout();
   y = cells(MARGIN, y, 8, false, new int[]{547}, "Sağdan sola kesim sırası. Testere konumu çubuğun sağ ucundan ölçülür.");
  }

  private void slideMachineLayout() {
   float x = MARGIN, top = y;
   fill(x, top, 547, 83, 0xffeff4f5);
   text("TESTERE VE SAĞ DAYAMA · ÜSTTEN ŞEMA", x + 10, top + 14, 8, true);
   fill(x + 203, top + 20, 102, 27, 0xff597480);
   text("Makine arkada", x + 314, top + 30, 8, false);
   pen.setStyle(Paint.Style.FILL);
   pen.setColor(KERF);
   canvas.drawCircle(x + 254, top + 38, 11, pen);
   fill(x + 30, top + 53, 223, 11, REMAIN);
   fill(x + 253, top + 47, 4, 21, KERF);
   fill(x + 257, top + 53, 250, 11, CUT);
   fill(x + 507, top + 45, 6, 25, INK);
   text("Sağ dayama", x + 481, top + 41, 8, true);
   text("Testere hattı", x + 214, top + 76, 7.5f, true);
   text("Net parça boyu", x + 346, top + 76, 7.5f, true);
   y += 89;
  }

  private void stockTotals(long stock, long remaining, int pieces) {
   long lost = (long) SlideMasterPlan.KERF * pieces;
   y = cells(MARGIN, y, 8, false, new int[]{170, 112, 130, 135},
    "Stok " + decimalLength(stock) + " / Net " + decimalLength(stock - remaining - lost) + " mm",
    "Testere " + decimalLength(lost) + " mm",
    "Kalan " + decimalLength(remaining) + " mm",
    "Toplam fire " + decimalLength(remaining + lost) + " mm · " + percent(remaining + lost, stock));
  }

  private void slideStockBar(CutPacking.Bar layout, int number, boolean miter, Runnable continuePage) {
   final int kerf = SlideMasterPlan.KERF;
   y += 6;
   y = cells(MARGIN, y, 8, true, new int[]{168, 146, 113, 120},
    "Çubuk " + number + " · " + ShopDimensions.mm(layout.stock) + " mm",
    "Kalan " + ShopDimensions.mm(layout.remaining()) + " mm",
    "Kalan oranı " + percent(layout.remaining(), layout.stock),
    "Testere " + ShopDimensions.mm(kerf * layout.pieces.size()) + " mm");
   float scale = 547f / layout.stock, cursor = PAGE_WIDTH - MARGIN, top = y + 3;
   for (int i = 0; i < layout.pieces.size(); i++) {
    float width = layout.pieces.get(i) * scale;
    cursor -= width;
    fill(cursor, top, width, 16, CUT);
    if (width > 15) textOnBar(String.valueOf(i + 1), cursor + 3, top + 11);
    cursor -= kerf * scale;
    fill(cursor, top - 2, kerf * scale, 20, KERF);
   }
   fill(MARGIN, top, layout.remaining() * scale, 16, REMAIN);
   text("SAĞ DAYAMA", PAGE_WIDTH - MARGIN - 54, top + 26, 7, true);
   y = top + 29;
   int offset = 0;
   for (int start = 0; start < layout.pieces.size(); start += 3) {
    if (y + 28 > 787) {
     continuePage.run();
     y = cells(MARGIN, y, 8, true, new int[]{547}, "Çubuk " + number + " · Kesim sırası devamı");
    }
    int count = Math.min(3, layout.pieces.size() - start);
    for (int lane = 0; lane < count; lane++) {
     int step = start + lane;
     int length = layout.pieces.get(step);
     int bladeAt = offset + length;
     float x = MARGIN + 182 * lane;
     String angles = miter ? "45° / 45°" : "90° / 90°";
     cells(28, x, y, 8, false, new int[]{182}, (step + 1) + " · Dayama " + ShopDimensions.mm(length) + " mm");
     text("Testere " + ShopDimensions.mm(bladeAt) + " mm · " + angles, x + 4, y + 23, 7, false);
     offset = bladeAt + kerf;
    }
    y += 28;
   }
  }

  private String percent(long length, long stock) {
   return String.format(java.util.Locale.forLanguageTag("tr-TR"), "%.1f%%", stock == 0 ? 0 : 100.0 * length / stock);
  }

  void drive(float x, float top) {
   text("MOTOR TARAFI / BORU BAŞI", x, top, 8, true);
   pen.setColor(RULE);
   pen.setStyle(Paint.Style.STROKE);
   pen.setStrokeWidth(1);
   Path section = new Path();
   for (int k = 0; k < 8; k++) {
    double angle = (k + .5) * Math.PI / 4;
    float sx = x + 69 + (float) Math.cos(angle) * 16;
    float sy = top + 33 + (float) Math.sin(angle) * 16;
    if (k == 0) section.moveTo(sx, sy); else section.lineTo(sx, sy);
   }
   section.close();
   canvas.drawPath(section, pen);
   canvas.drawRoundRect(x + 45, top + 10, x + 93, top + 141, 24, 24, pen);
   pen.setStyle(Paint.Style.FILL);
   text("TS85003201 · Ø70×1,2 mm", x, top + 159, 8, false);
   text("Zincir ve koruma borusu şeması", x, top + 173, 7, false);
  }

  void optimization(Map<Integer, TemaCutBatch.Result> batches) {
   optimizationPage(false, TamBalkon.KERF);
   int bars = 0, pieces = 0;
   long remaining = 0, net = 0;
   for (TemaCutBatch.Result result : batches.values()) {
    bars += result.barCount;
    pieces += result.pieceCount;
    remaining += result.remaining;
    net += result.net;
   }
   y = cells(MARGIN, y, 9, true, new int[]{547}, bars + " çubuk · " + pieces + " parça · 5 mm / kesim");
   y = cells(MARGIN, y, 8, false, new int[]{547}, "Net " + ShopDimensions.mm((int) net) + " mm · Testere "
    + ShopDimensions.mm(pieces * TamBalkon.KERF) + " mm · Kalan " + ShopDimensions.mm((int) remaining) + " mm");
   for (Map.Entry<Integer, TemaCutBatch.Result> batch : batches.entrySet()) {
    for (TemaCutBatch.Profile profile : batch.getValue().profiles.values()) {
     int index = 0;
     for (TemaCutBatch.Bar bar : profile.bars) {
      if (y > 705) {
       optimizationPage(true, TamBalkon.KERF);
       group(profile, batch.getKey());
      } else if (index == 0) group(profile, batch.getKey());
      stockBar(bar.layout, bar.pieces, ++index, TamBalkon.KERF, () -> group(profile, batch.getKey()));
     }
    }
   }
  }

  void photoOptimization(String source, Map<MainActivity.ProfileCutPlan, List<CutPacking.Bar>> plans, int kerf) {
   optimizationPage(false, kerf);
   y = cells(MARGIN, y, 8, true, new int[]{547}, source);
   int bars = 0, pieces = 0;
   long remaining = 0, net = 0;
   for (List<CutPacking.Bar> group : plans.values()) {
    bars += group.size();
    for (CutPacking.Bar bar : group) {
     pieces += bar.pieces.size();
     remaining += bar.remaining();
     net += bar.used - (long) kerf * bar.pieces.size();
    }
   }
   y = cells(MARGIN, y, 8, false, new int[]{547}, bars + " çubuk · " + pieces + " parça · Net "
    + decimalLength(net) + " mm · Testere " + decimalLength((long) pieces * kerf)
    + " mm · Kalan " + decimalLength(remaining) + " mm");
   for (Map.Entry<MainActivity.ProfileCutPlan, List<CutPacking.Bar>> entry : plans.entrySet()) {
    MainActivity.ProfileCutPlan plan = entry.getKey();
    int index = 0;
    for (CutPacking.Bar bar : entry.getValue()) {
     if (y > 680) {
      optimizationPage(true, kerf);
      photoGroup(plan);
     } else if (index == 0) photoGroup(plan);
     List<TemaCutBatch.Piece> barPieces = new ArrayList<>();
     for (int cut : bar.pieces) barPieces.add(new TemaCutBatch.Piece("", cut, ""));
     stockBar(bar, barPieces, ++index, kerf, () -> photoGroup(plan));
    }
   }
  }

  String decimalLength(long tenths) {
   return java.math.BigDecimal.valueOf(tenths, 1).stripTrailingZeros().toPlainString().replace('.', ',');
  }

  void photoGroup(MainActivity.ProfileCutPlan plan) {
   y += 6;
   float top = y;
   y = cells(48, MARGIN, y, 9, true, new int[]{79, 104, 265, 99}, "",
    plan.code.isEmpty() ? "Kod · Belirtilmedi" : "Kod · " + plan.code,
    plan.name.isEmpty() ? "Profil adı · Belirtilmedi" : plan.name, "Stok " + ShopDimensions.mm(plan.stock) + " mm");
   if (plan.icon != null && !plan.icon.isRecycled()) {
    float scale = Math.min(68f / plan.icon.getWidth(), 38f / plan.icon.getHeight());
    float w = plan.icon.getWidth() * scale, h = plan.icon.getHeight() * scale;
    float x = MARGIN + (79 - w) / 2;
    float iconTop = top + (y - top - h) / 2;
    canvas.drawBitmap(plan.icon, null, new RectF(x, iconTop, x + w, iconTop + h), pen);
   } else if (TamBalkonSections.hasShape(plan.code)) {
    TamBalkonSections.draw(canvas, plan.code, MARGIN + 6, top + 4, 67, y - top - 8, INK);
   } else {
    text("Görsel yok", MARGIN + 8, top + 25, 8, false);
   }
  }

  void optimizationPage(boolean continuation, int kerf) {
   page(continuation ? "TOPLU KESİM OPTİMİZASYONU · Devam" : "TOPLU KESİM OPTİMİZASYONU");
   paintLegend(MARGIN, y, CUT, "Kesilecek parça");
   paintLegend(MARGIN + 135, y, REMAIN, "Kalan profil");
   paintLegend(MARGIN + 270, y, KERF, "Testere payı · " + ShopDimensions.mm(kerf) + " mm");
   y += 22;
   machineLayout();
  }

  void paintLegend(float x, float top, int color, String label) {
   fill(x, top, 11, 9, color);
   text(label, x + 15, top + 8, 8, true);
  }

  void machineLayout() {
   float x = MARGIN, top = y;
   fill(x, top, 547, 65, 0xffeff4f5);
   text("KESİM YERLEŞİMİ · ÜSTTEN ŞEMA", x + 10, top + 13, 8, true);
   fill(x + 210, top + 17, 94, 23, 0xff597480);
   text("Kesim makinesi (arka)", x + 313, top + 28, 8, false);
   fill(x + 254, top + 20, 5, 27, KERF);
   fill(x + 34, top + 43, 471, 10, 0xff8daca9);
   fill(x + 254, top + 43, 5, 10, KERF);
   fill(x + 505, top + 31, 7, 29, INK);
   text("Sağ dayama", x + 475, top + 27, 7, true);
   text("Profil", x + 11, top + 51, 7, false);
   y += 76;
  }

  void group(TemaCutBatch.Profile profile, int stock) {
   y += 5;
   String code = TamBalkon.profileCode(profile.key);
   String name = "";
   for (TamBalkon.Profile row : TamBalkon.PROFILES) {
    if (row.code.equals(code)) { name = row.name; break; }
   }
   float top = y;
   y = cells(27, MARGIN, y, 8.5f, true, new int[]{60, 487}, "",
    profile.label + " · " + name + " · Stok " + stock + " mm");
   TamBalkonSections.draw(canvas, code, MARGIN + 6, top + 3, 48, y - top - 6, INK);
  }

  void stockBar(CutPacking.Bar layout, List<TemaCutBatch.Piece> pieces, int number, int kerf, Runnable repeatGroup) {
   int startY = Math.round(y);
   text("Çubuk " + number + " · " + ShopDimensions.mm(layout.stock) + " mm", MARGIN + 3, y + 11, 8, true);
   text("Kalan " + ShopDimensions.mm(layout.remaining()) + " mm", MARGIN + 333, y + 11, 8, true);
   text("Testere " + ShopDimensions.mm(pieces.size() * kerf) + " mm", MARGIN + 448, y + 11, 8, true);
   float cursor = MARGIN, barTop = startY + 16, scale = 547f / layout.stock;
   int cutNumber = 0;
   for (TemaCutBatch.Piece piece : pieces) {
    float size = piece.length * scale;
    fill(cursor, barTop, size, 12, CUT);
    if (size > 18) {
     textOnBar(String.valueOf(cutNumber + 1), cursor + 3, barTop + 9);
    }
    cursor += size;
    fill(cursor, barTop - 2, kerf * scale, 16, KERF);
    cursor += kerf * scale;
    cutNumber++;
   }
   fill(cursor, barTop, layout.remaining() * scale, 12, REMAIN);
   pen.setStyle(Paint.Style.STROKE);
   pen.setStrokeWidth(.55f);
   pen.setColor(RULE);
   canvas.drawRect(MARGIN, startY, PAGE_WIDTH - MARGIN, barTop + 15, pen);
   pen.setStyle(Paint.Style.FILL);
   y = barTop + 18;
   cutNumber = 0;
   for (int start = 0; start < pieces.size(); start += 4) {
    if (y > 765) {
     optimizationPage(true, kerf);
     repeatGroup.run();
     text("Çubuk " + number + " · parça listesi devamı", MARGIN, y + 10, 8, true);
     y += 15;
    }
    int count = Math.min(4, pieces.size() - start);
    String[] parts = new String[count];
    int[] sizes = new int[count];
    for (int i = 0; i < count; i++) {
     TemaCutBatch.Piece piece = pieces.get(start + i);
     parts[i] = (++cutNumber) + " · " + (piece.position.isEmpty() ? "" : piece.position + " · ") + ShopDimensions.mm(piece.length) + " mm";
     sizes[i] = i == count - 1 ? 139 : 136;
    }
    y = cells(MARGIN, y, 7.5f, false, sizes, parts);
   }
   y += 6;
  }

  void fill(float x, float top, float width, float height, int color) {
   if (width <= 0) return;
   pen.setColor(color);
   canvas.drawRect(x, top, x + width, top + height, pen);
  }

  void textOnBar(String value, float x, float baseline) {
   pen.setColor(Color.WHITE);
   pen.setTypeface(bold);
   pen.setTextSize(7);
   canvas.drawText(value, x, baseline, pen);
  }

  float cells(float x, float top, float size, boolean header, int[] widths, String... contents) {
   return cells(14, x, top, size, header, widths, contents);
  }

  float cells(float minHeight, float x, float top, float size, boolean header, int[] widths, String... contents) {
   List<List<String>> groups = new ArrayList<>();
   int count = 1, total = 0;
   pen.setTypeface(header ? bold : normal);
   pen.setTextSize(size);
   for (int i = 0; i < contents.length; i++) {
    List<String> lines = wrap(contents[i], widths[i] - 7);
    groups.add(lines);
    count = Math.max(count, lines.size());
    total += widths[i];
   }
   float bottom = top + Math.max(minHeight, count * (size + 2) + 4);
   if (header) {
    pen.setColor(FILL);
    canvas.drawRect(x, top, x + total, bottom, pen);
   }
   line(x, top, x + total, top);
   line(x, bottom, x + total, bottom);
   line(x + total, top, x + total, bottom);
   for (int i = 0; i < groups.size(); i++) {
    line(x, top, x, bottom);
    float baseline = top + size + 2;
    for (String value : groups.get(i)) {
     text(value, x + 3.5f, baseline, size, header);
     baseline += size + 2;
    }
    x += widths[i];
   }
   return bottom;
  }

  List<String> wrap(String value, float width) {
   List<String> lines = new ArrayList<>();
   while (!value.isEmpty()) {
    int take = pen.breakText(value, true, width, null);
    if (take == 0) take = 1;
    int breakAt = take == value.length() ? -1 : value.lastIndexOf(' ', take - 1);
    if (breakAt > 0) take = breakAt;
    lines.add(value.substring(0, take).trim());
    value = value.substring(take).trim();
   }
   return lines;
  }

  void line(float x, float y, float x2, float y2) {
   pen.setColor(RULE);
   pen.setStrokeWidth(.45f);
   canvas.drawLine(x, y, x2, y2, pen);
  }

  void text(String value, float x, float y, float size, boolean strong) {
   pen.setColor(INK);
   pen.setTypeface(strong ? bold : normal);
   pen.setTextSize(size);
   canvas.drawText(value, x, y, pen);
  }
 }
}
