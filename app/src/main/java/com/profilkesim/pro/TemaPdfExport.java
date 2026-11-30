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
  Pages pages = new Pages(pdf, pageWidth, pageHeight, series.displayTitle() + " · " + name,
   WorkshopClock.format(timestamp, "dd.MM.yyyy  HH:mm:ss"), balcony);
  Map<Integer, Bitmap> sections = new LinkedHashMap<>();
  try {
   if (order.balcony != null) {
    BalconyPlan balconyPlan = order.balcony;
    pages.next("Cam balkon çizimi");
    pages.line("Dış kasa · " + size(balconyPlan.width, balconyPlan.height), balconyPlan.panels + " kanat", false);
    pages.line("Kanat toplama yönü", balconyPlan.opensLeft ? "Sol" : "Sağ", false);
    pages.balconyDrawing(balconyPlan);
    if (!balconyPlan.cuts.isEmpty()) {
     pages.next("Düz cephe · Katalog kesim ölçüleri");
     for (int i = 1; i <= balconyPlan.panels; i++) {
      pages.line("K" + i + " · Cam eni × boyu", balconyPlan.glassSize(), true);
      double sashWidth = balconyPlan.horizontalSash(i, series.balcony);
      String sash = BalconyPlan.mm(sashWidth);
      if (balconyPlan.sashHeight > 0) sash += " × " + BalconyPlan.mm(balconyPlan.sashHeight);
      pages.line("K" + i + " · Kanat profili", sash, false);
     }
     List<TemaCutBatch.Line> lines = new java.util.ArrayList<>();
     for (String allowance : balconyPlan.allowances) pages.line(allowance, "", false);
     for (BalconyPlan.Cut cut : balconyPlan.cuts) {
      pages.line(cut.code + " · " + cut.part, BalconyPlan.mm(cut.length) + " × " + cut.quantity, true);
      if (!cut.code.startsWith("AB40-EP") && !"CCh-8S".equals(cut.code)) {
       lines.add(new TemaCutBatch.Line(cut.code, cut.part, (int) Math.round(cut.length * 10), cut.quantity, ""));
      }
     }
     if (!lines.isEmpty()) writeLinesOptimization(pages, resources, sections, name, series, lines, stock, kerf);
    }
    pages.finish();
    pdf.writeTo(output);
    return;
   }
   if (series.insulated) {
    pages.next("Doğrama çizimi");
    pages.line("Dış kasa · " + size(order.width, order.height), "", false);
    List<PvcCutPlan.Row> pvcCuts = java.util.Collections.emptyList();
    List<TemaCutBatch.Line> pvcProfiles = new java.util.ArrayList<>();
    String cutProblem = "";
    if (series.pvc != null) {
     try { pvcCuts = PvcCutPlan.calculate(series.pvc, order, pvcProfiles); }
     catch (IllegalArgumentException error) { cutProblem = error.getMessage(); }
    }
    if (pvcCuts.isEmpty()) pages.line("Yerleşim çizimi · İmalat kesim listesi içermez.", "", false);
    pages.insulatedDrawing(order, series, leftHinges);
    pages.next("Profil ve bölme ölçüleri");
    pages.line("Kasa · " + order.frameCode, ShopDimensions.mm(order.frameFace) + " mm", false);
    if (order.mullionFace > 0) pages.line("Orta kayıt · " + order.mullionCode, ShopDimensions.mm(order.mullionFace) + " mm", false);
    if (order.sashFace > 0 && !order.openingSashes.isEmpty()) {
     pages.line("Kanat · " + order.sashCode, ShopDimensions.mm(order.sashFace) + " mm", false);
    }
    if (order.topSlope != 0 || order.bottomSlope != 0 || TemaMiterGeometry.active(order.recordAngles)) {
     TemaAngledLayout angled = TemaJoinery.developedShape(order.layout, order);
     pages.dimensioned(angled.outside, "Kasa dış hattı");
    } else {
     for (int i = 0; i < order.layout.bays.size(); i++) {
      int number = i + 1;
      TemaLayout.Opening bay = order.layout.bays.get(i);
      boolean sash = order.openingSashes.contains(number);
      String kind = series.sliding() && sash ? "Sürme kanadı"
       : TemaBayDimensions.kind(bay, sash, order.emptyCells.contains(number));
      pages.line(TemaBayDimensions.caption(number, kind), size(bay.width(), bay.height()), true);
     }
    }
    if (!pvcCuts.isEmpty() || !cutProblem.isEmpty()) {
     pages.next("PVC katalog kesim ölçüleri");
     pages.line("Referans: dış kasa kenarı ve orta kayıt ekseni.", "", false);
     if (!cutProblem.isEmpty()) pages.line(cutProblem, "", false);
     for (PvcCutPlan.Row cut : pvcCuts) pages.line(cut.part, cut.measure, true);
     if (!pvcCuts.isEmpty()) writeLinesOptimization(pages, resources, sections, name, series, pvcProfiles, stock, kerf);
    }
    pages.finish();
    pdf.writeTo(output);
    return;
   }
   TemaDiagramRenderer renderer = new TemaDiagramRenderer(order, plan, series, leftHinges, .86f, true);
   pages.next("Gerçek imalat çizimi");
   pages.line("Dış kasa  " + size(order.width, order.height) + "   ·   " + order.quantity + " doğrama", "", false);
   pages.line("Ölçüler ve paylar çizimin altında ve yanında gösterilir.", "", false);
   pages.drawing(renderer, TemaDiagramRenderer.View.FABRICATION);
   if (plan.angled != null) {
     pages.next("Açılı çizim ve köşe detayları");
     pages.line("İç açılar, uç kesimleri ve pay yönleri şeklin üzerinde gösterilir.", "", false);
     renderer.angledLayer = 5;
     pages.drawing(renderer, TemaDiagramRenderer.View.ANGLES);
    String[] layers = {"Orta kayıt", "Kanat", "Çıta"};
    String[] parts = {"orta kayıt", "kanat", "çıta"};
    for (int i = 0; i < layers.length; i++) {
     String part = parts[i];
     if (!plan.angled.endDetails.stream().anyMatch(detail -> detail.name.contains(part))) continue;
     pages.next("Açılı çizim · " + layers[i] + " kesimleri");
     renderer.angledLayer = i + 1;
     pages.drawing(renderer, TemaDiagramRenderer.View.ANGLES);
    }
   }

   writeOptimization(pages, resources, sections, name, series, plan, stock, kerf);
   pages.next("Profil kesim listesi");
   for (Map.Entry<String, List<TemaJoinery.Cut>> group : plan.cutsByProfile().entrySet()) {
    TemaCatalog.Profile profile = series.find(group.getKey());
    Bitmap symbol = profileImage(resources, sections, profile);
    String label = series.displayOf(group.getKey());
    if (pages.y + 110 > pages.height - MARGIN) pages.next("Profil kesim listesi · Devam");
    pages.profileBox(label);
    pages.cutHeader();
    for (TemaJoinery.Cut cut : group.getValue()) pages.cutRow(cut, symbol, label);
    pages.y += 12;
   }

   pages.next("Profil uç açıları");
   pages.line("Kesim sapması: dik kesime göre testere açısı.", "", false);
   for (TemaJoinery.Cut cut : plan.cuts) pages.angleDetail(cut);

   if (plan.angled != null) {
    writeRealAllowanceDetails(pages, plan, order, series);
    pages.next("Eğimli doğrama · Dış kasa ölçüleri");
    pages.dimensioned(plan.angled.outside, "Kasa dış hattı");
    for (int i = 0; i < plan.angled.openings.size(); i++) {
     pages.next((i + 1) + ". bölme · Net iç açıklık");
     pages.dimensioned(plan.angled.openings.get(i), "Net açıklık");
    }
    for (TemaAngledLayout.Glass glass : plan.angled.glass) {
     pages.next(glass.number + ". bölme · Açılı cam kesim şablonu");
     pages.dimensioned(glass.outline, order.quantity + " adet · Cam kesim ölçüleri");
    }
   } else {
    pages.next("Bölme ölçüleri ve profil payları");
    pages.heading("Dış ölçü ve pay kontrolü");
    pages.line("Turuncu: profil payı   ·   Mavi: net açıklık", "", false);
    for (List<Integer> chain : plan.layout.widthChains) pages.allowance(plan.layout, chain, false);
    for (List<Integer> chain : plan.layout.heightChains) pages.allowance(plan.layout, chain, true);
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
     pages.line(series.nameOf(mark.code) + " · " + role, "Pay " + mm(mark.face) + " mm", true);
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

  private static void writeRealAllowanceDetails(Pages pages, TemaJoinery.Plan plan,
                                                 TemaJoinery.Order order, TemaCatalog.Series series) {
   pages.next("Gerçek çizim · pay dökümü");
   pages.heading("Dış ölçü ve profil payları");
   pages.line("Turuncu: profil payı   ·   Mavi: net açıklık", "", false);
   for (List<Integer> chain : plan.layout.widthChains) pages.allowance(plan.layout, chain, false);
   for (List<Integer> chain : plan.layout.heightChains) pages.allowance(plan.layout, chain, true);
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
    pages.line(series.nameOf(mark.code) + " · " + role,
     "Pay " + mm(mark.face) + " mm · Kesim " + mm(mark.length) + " mm", true);
   }
   if (marks.isEmpty()) {
    TemaLayout.Frame frame = plan.layout.frame;
    pages.line(series.nameOf(frame.top.code) + " · Kasa üst/alt payları",
     "Üst " + mm(frame.top.face) + " mm · Alt " + mm(plan.layout.bottomFace) + " mm", true);
    pages.line(series.nameOf(frame.left.code) + " · Kasa sol/sağ payları",
     "Sol " + mm(frame.left.face) + " mm · Sağ " + mm(frame.right.face) + " mm", true);
   }
  }

  private static Bitmap profileImage(Resources resources, Map<Integer, Bitmap> sections, TemaCatalog.Profile profile) {
  if (profile == null || profile.image == 0) return null;
  if (!sections.containsKey(profile.image)) sections.put(profile.image, BitmapFactory.decodeResource(resources, profile.image));
  return sections.get(profile.image);
 }

 private static Bitmap stockSection(Resources resources, Map<Integer, Bitmap> sections,
       TemaCatalog.Series series, String code) {
  TemaCatalog.Profile profile = series.find(code);
  if (profile != null) return profileImage(resources, sections, profile);
  int res;
  switch (code) {
   case "AB40-11": res = R.drawable.catalog_ab40_11; break;
   case "AB40-21": res = R.drawable.catalog_ab40_21; break;
   case "AB40-31": res = R.drawable.catalog_ab40_31; break;
   case "AB40T-01": res = R.drawable.catalog_ab40t_01; break;
   case "AB40T-11": res = R.drawable.catalog_ab40t_11; break;
   case "AB40T-12": res = R.drawable.catalog_ab40t_12; break;
   case "AB40T-14": res = R.drawable.catalog_ab40t_14; break;
   case "RFG46 F 01": res = R.drawable.catalog_rfg46_f_01; break;
   case "RFG46 F 05": res = R.drawable.catalog_rfg46_f_05; break;
   case "RFG46 V 06": res = R.drawable.catalog_rfg46_v_06; break;
   case "RFG46 A 09": res = R.drawable.catalog_rfg46_a_09; break;
   case "RFG46 A 10": res = R.drawable.catalog_rfg46_a_10; break;
   case "RFG46 A 11": res = R.drawable.catalog_rfg46_a_11; break;
   default: return null;
  }
  if (!sections.containsKey(res)) sections.put(res, BitmapFactory.decodeResource(resources, res));
  return sections.get(res);
 }

 private static void writeOptimization(Pages pages, Resources resources, Map<Integer, Bitmap> sections,
                                       String name, TemaCatalog.Series series,
                                       TemaJoinery.Plan plan, int stock, int kerf) {
  writePacked(pages, resources, sections, series, stock, kerf, () -> TemaCutBatch.packPlan(name, plan, stock, kerf));
 }

 private static void writeLinesOptimization(Pages pages, Resources resources, Map<Integer, Bitmap> sections,
       String name, TemaCatalog.Series series, List<TemaCutBatch.Line> lines, int stock, int kerf) {
  writePacked(pages, resources, sections, series, stock, kerf,
   () -> TemaCutBatch.pack(java.util.Collections.singletonMap(name, lines), stock, kerf));
 }

 private static void writePacked(Pages pages, Resources resources, Map<Integer, Bitmap> sections,
       TemaCatalog.Series series, int stock, int kerf, java.util.function.Supplier<TemaCutBatch.Result> packing) {
  pages.next("Profil bazında kesim optimizasyonu");
  pages.line("Stok boyu " + metres(stock) + " · Testere payı " + mm(kerf) + " mm/kesim", "", false);
  TemaCutBatch.Result result;
  try {
   result = packing.get();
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
   pages.line(profile.key + " · " + profile.label, profile.bars.size() + " boy × " + metres(stock)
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
   String title = profile.key + " · " + profile.label;
   Bitmap section = stockSection(resources, sections, series, profile.key);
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

 private static String mm(long value) { return ShopDimensions.roundedMm(value); }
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
   text("Sol/Üst", quantity + 118, baseline, 10, INK, true, 46);
   text("Sağ/Alt", quantity + 171, baseline, 10, INK, true, 47);
   y += 27;
   alternate = false;
  }

  void cutRow(TemaJoinery.Cut cut, Bitmap symbol, String heading) {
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
   text(cut.role, infoColumn(), y + 29, 10, INK, true, nameWidth);
   text(String.valueOf(cut.quantity), quantity, y + 29, 11, INK, false, 41);
   text(cut.developed ? ShopDimensions.mm(cut.length) : mm(cut.length), quantity + 44, y + 29, 11, INK, false, 67);
   text(TemaJoinery.degree(cut.firstDegrees), quantity + 118, y + 29, 11, INK, false, 46);
   text(TemaJoinery.degree(cut.lastDegrees), quantity + 171, y + 29, 11, INK, false, 47);
   y += rowHeight;
   paint.setColor(RULE);
   paint.setStrokeWidth(.55f);
   canvas.drawLine(MARGIN, y, width - MARGIN, y, paint);
   for (Map.Entry<String,Integer> part : cut.locations.entrySet()) {
    if (y + 20 > height - MARGIN) {
     next("Profil kesim listesi · Devam");
     profileBox(heading);
    }
    line(cut.instructions(part.getKey()), part.getValue() + " adet", false);
   }
  }

  void balconyDrawing(BalconyPlan balcony) {
   BalconyElevation.draw(page.getCanvas(), paint, balcony, MARGIN, y, width - 2 * MARGIN, height - MARGIN - y);
  }

  void insulatedDrawing(TemaJoinery.Order order, TemaCatalog.Series series, Set<Integer> left) {
   Canvas canvas = page.getCanvas();
   TemaLayout layout = order.layout;
   float availableWidth = width - 2 * MARGIN, availableHeight = height - MARGIN - y - 12;
   if (order.topSlope != 0 || order.bottomSlope != 0 || TemaMiterGeometry.active(order.recordAngles)) {
    TemaAngledLayout angled = TemaJoinery.developedShape(layout, order);
    new TemaAngledDiagram().structure(canvas, angled, MARGIN, y, availableWidth, availableHeight, true);
    return;
   }

   float scale = Math.min((availableWidth - 28) / layout.width, (availableHeight - 28) / layout.height);
   float x = (width - layout.width * scale) / 2;
   float top = y + (availableHeight - layout.height * scale) / 2;
   TemaElevation elevation = new TemaElevation(series, 1f);
   List<TemaLayout.Member> members = layout.members(order.continuous, order.recordAngles);
   elevation.structure(canvas, layout, members, order.corner, x, top, scale, scale);
   for (int i = 0; i < layout.bays.size(); i++) {
    int number = i + 1;
    if (order.emptyCells.contains(number)) continue;
    TemaLayout.Opening bay = layout.bays.get(i);
    TemaLayout.Section sash = order.sashProfiles.get(number);
    if (sash == null && order.openingSashes.contains(number)) sash = new TemaLayout.Section(order.sashCode, order.sashFace);
    if (series.sliding() && sash != null) {
     elevation.sliding(canvas, bay, sash, left.contains(number), x, top, scale, scale);
    } else {
     elevation.opening(canvas, bay, sash, order.skirtProfiles.get(number), left.contains(number),
      order.sashCorner, number, order.recordAngles, x, top, scale, scale);
    }
   }
  }

  void drawing(TemaDiagramRenderer renderer, TemaDiagramRenderer.View view) {
   Canvas canvas = page.getCanvas();
   int top = Math.round(y), drawingWidth = width - 2 * MARGIN, drawingHeight = height - top - MARGIN - 12;
   canvas.save();
   canvas.translate(MARGIN, top);
   canvas.clipRect(0, 0, drawingWidth, drawingHeight);
   renderer.draw(canvas, drawingWidth, drawingHeight, view);
   canvas.restore();
  }

  void dimensioned(TemaAngledLayout.Quad quad, String caption) {
   heading(caption);
   line("A üst sol, B üst sağ, C alt sağ, D alt sol köşedir.", "", false);
   line("Kenarları köşeden köşeye ölçün. İki köşegenle şekli kontrol edin.", "", false);
   float diagramHeight = height - MARGIN - y - 180;
   new TemaAngledDiagram().measured(page.getCanvas(), quad, MARGIN, y, width - 2 * MARGIN, diagramHeight);
   y += diagramHeight + 10;
   for (int i = 0; i < 4; i++) {
    char from = (char) ('A' + i), to = (char) ('A' + (i + 1) % 4);
    line(from + "–" + to + " · " + TemaAngledLayout.SIDE[i] + " kenar  "
     + TemaAngledDiagram.millimetres(quad.edgeLength(i)), from + " iç açı  " + TemaJoinery.degree(quad.angle(i)), true);
   }
   line("A–C köşegen  " + TemaAngledDiagram.millimetres(quad.diagonal(0)),
    "B–D köşegen  " + TemaAngledDiagram.millimetres(quad.diagonal(1)), true);
   line("Yatay dış en  " + TemaAngledDiagram.millimetres(quad.width()),
    "Düşey toplam boy  " + TemaAngledDiagram.millimetres(quad.height()), true);
  }

  void allowance(TemaLayout layout, List<Integer> chain, boolean vertical) {
   if (y + 57 > height - MARGIN) next("Bölme ölçüleri ve profil payları · Devam");
   TemaElevation.allowanceChain(page.getCanvas(), paint, chain, MARGIN + 3, y + 2, width - 2 * MARGIN - 6, 12);
   y += 18;
   for (String row : layout.allowanceBreakdown(chain, vertical).split("\n")) line(row, "", true);
  }

  void angleDetail(TemaJoinery.Cut cut) {
   int rowHeight = 117;
   if (y + rowHeight > height - MARGIN) next("Profil uç açıları · Devam");
   Canvas canvas = page.getCanvas();
   paint.setColor(0xfff1f7fa);
   canvas.drawRoundRect(MARGIN, y, width - MARGIN, y + rowHeight - 5, 5, 5, paint);
   float available = width - 2 * MARGIN;
   String edges = cut.outerLength < 0 ? "" : " · Dış " + ShopDimensions.mm(cut.outerLength)
    + " mm · İç " + ShopDimensions.mm(cut.innerLength) + " mm";
   String part = cut.locations.size() == 1 ? cut.locations.keySet().iterator().next() : cut.role;
   text(cut.code + " · " + part + " · " + cut.quantity + " adet" + edges,
    MARGIN + 9, y + 16, 10, INK, true, available - 18);
   boolean vertical = cut.vertical();
   drawEnd(cut.firstDegrees, false, vertical ? "Üst uç" : "Sol uç", MARGIN + 9, y + 24, available / 2 - 14);
   drawEnd(cut.lastDegrees, true, vertical ? "Alt uç" : "Sağ uç", MARGIN + available / 2 + 5, y + 24, available / 2 - 14);
   y += rowHeight;
  }

  void drawEnd(double angle, boolean last, String label, float x, float top, float available) {
   Canvas canvas = page.getCanvas();
   float projection = (float) Math.abs(1 / Math.tan(Math.toRadians(angle)));
   float band = Math.min(30, 47 / Math.max(1, projection));
   float shift = angle == 90 ? 0 : band * projection;
   float a = last ? x + 59 : x + 8, b = last ? x + 8 : x + 59;
   float outer = a + (angle > 90 ? (last ? -shift : shift) : 0);
   float inner = a + (angle < 90 ? (last ? -shift : shift) : 0);
   float y1 = top + 25, y2 = y1 + band;
   android.graphics.Path end = new android.graphics.Path();
   end.moveTo(b, y1);
   end.lineTo(outer, y1);
   end.lineTo(inner, y2);
   end.lineTo(b, y2);
   end.close();
   paint.setColor(0xffd5e7ef);
   canvas.drawPath(end, paint);
   paint.setStrokeWidth(1);
   paint.setColor(INK);
   canvas.drawLine(b, y1, outer, y1, paint);
   canvas.drawLine(b, y2, inner, y2, paint);
   paint.setColor(0xffb8621a);
   paint.setStrokeWidth(2);
   canvas.drawLine(outer, y1, inner, y2, paint);
   drawAngleArc(canvas, outer, y1, angle, last, true, band);
   drawAngleArc(canvas, inner, y2, (180 - angle), last, false, band);
   text(label + " · " + TemaJoinery.degree(angle), x, top + 11, 10, INK, true, available);
   text("Dış açı " + TemaJoinery.degree(angle), x + 70, top + 27, 9, INK, false, available - 70);
   text("İç açı " + TemaJoinery.degree(180 - angle), x + 70, top + 43, 9, INK, false, available - 70);
   text("Kesim sapması " + TemaJoinery.degree(Math.abs(90 - angle)), x + 70, top + 59, 9, INK, false, available - 70);
   text("Dış kenar üstte · İç kenar altta", x, top + 78, 8, MUTED, false, available);
  }

  private void drawAngleArc(Canvas canvas, float x, float y, double angle, boolean last, boolean outer, float band) {
   if (band < 6) return;
   float radius = Math.min(12, band * .44f);
   int direction = last == outer ? -1 : 1;
   int start = last ? 180 : 0;
   paint.setColor(outer ? 0xff235f83 : 0xff5d3887);
   paint.setStrokeWidth(1);
   paint.setStyle(Paint.Style.STROKE);
   canvas.drawArc(x - radius, y - radius, x + radius, y + radius, start, (float) (direction * angle), false, paint);
   paint.setStyle(Paint.Style.FILL);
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
    text("Testere kaybı " + bar.pieces.size() + " kesimde toplam " + mm(saw) + " mm",
     MARGIN + 13, y, 9, KERF_INK, true, width - 2 * MARGIN - 13);
    y += 14;
   }
   StringBuilder row = new StringBuilder();
   Map<String, Integer> counts = new LinkedHashMap<>();
   Map<String, String> labels = new LinkedHashMap<>();
   for (TemaCutBatch.Piece piece : bar.pieces) {
    String spec = piece.length + "/" + piece.ends;
    counts.put(spec, counts.getOrDefault(spec, 0) + 1);
    labels.putIfAbsent(spec, mm(piece.length) + " mm · " + piece.ends);
   }
   for (Map.Entry<String, Integer> group : counts.entrySet()) {
    String entry = group.getValue() + " × " + labels.get(group.getKey());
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
