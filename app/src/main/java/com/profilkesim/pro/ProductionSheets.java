package com.profilkesim.pro;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ProductionSheets {
 private ProductionSheets() {}

 static ProductionSheet joinery(String key, String title, String system, TemaJoinery.Order order,
                                 TemaJoinery.Plan plan, int stock, int kerf) {
  ProductionSheet sheet = new ProductionSheet(key, title, system, order.width, order.height, stock, kerf);
  for (TemaJoinery.Cut item : plan.cuts) {
   int unassigned = item.quantity;
   for (Map.Entry<String,Integer> slot : item.locations.entrySet()) {
    sheet.add(item.code, item.code + " " + item.role, slot.getKey(), item.endAngles(), "", item.length, slot.getValue(), stock);
    unassigned -= slot.getValue();
   }
   if (unassigned > 0) sheet.add(item.code, item.code + " " + item.role, item.role, item.endAngles(), "", item.length, unassigned, stock);
  }
  if (plan.angled != null) {
   sheet.quad("KASA", plan.angled.outside);
   for (TemaAngledLayout.FrameStrip strip : plan.angled.frameStrips) sheet.quad("KASA", strip.outline());
   for (TemaAngledLayout.Quad outline : plan.angled.records) sheet.quad("KAYIT", outline);
   for (TemaAngledLayout.Quad outline : plan.angled.sashes) sheet.quad("KANAT", outline);
   for (TemaAngledLayout.Glass glass : plan.angled.glass) {
    sheet.quad("CAM", glass.outline);
    StringBuilder cut = new StringBuilder();
    for (int i = 0; i < 4; i++) {
     if (i > 0) cut.append(" / ");
     cut.append(ShopDimensions.mm((int) Math.round(glass.outline.edgeLength(i))));
    }
    sheet.addSupply("Cam · Bölme " + glass.number, "Kenarlar " + cut + " mm · DXF geometrisi", "adet", order.quantity);
   }
  } else if (plan.layout != null) {
   sheet.rect("KASA", 0, 0, order.width, order.height);
   TemaLayout layout=plan.layout;
   for(TemaLayout.Record record:layout.records) {
    double axis=(record.vertical?layout.x(record.axis):layout.y(record.axis))/10d;
    double start=(record.vertical?layout.y(record.start):layout.x(record.start))/10d;
    double end=(record.vertical?layout.y(record.end):layout.x(record.end))/10d;
    sheet.geometry.add(record.vertical?new ProductionFiles.Segment("KAYIT_EKSEN",axis,-start,axis,-end)
     :new ProductionFiles.Segment("KAYIT_EKSEN",start,-axis,end,-axis));
   }
   if(!layout.records.isEmpty())sheet.rect("IC_KASA",layout.x(0),layout.y(0),layout.x(layout.scale),layout.y(layout.scale));
   for(TemaJoinery.ProfileMark mark:plan.profileMarks)if(mark.role==TemaJoinery.ProfileRole.SASH) {
    double axis=mark.axis/10d,start=mark.start/10d,end=mark.end/10d;
    sheet.geometry.add(mark.vertical?new ProductionFiles.Segment("KANAT",axis,-start,axis,-end)
     :new ProductionFiles.Segment("KANAT",start,-axis,end,-axis));
   }
   for (boolean top : new boolean[]{true, false}) for (boolean left : new boolean[]{true, false}) {
    if (!TemaJoinery.hasFrameCorner(plan.layout, top, left)) continue;
    TemaJoinery.CornerFit fit = TemaJoinery.frameFit(plan.layout, order.corner, top, left);
    if (!fit.fits) sheet.fitWarnings.add(fit.message(top, left));
   }
   for (TemaLayout.Opening opening : plan.layout.bays) sheet.rect("BOLME", opening.left, opening.top, opening.right, opening.bottom);
   for (TemaJoinery.Pane pane : plan.panes) {
    if (pane.width <= 0 || pane.height <= 0 || pane.width > pane.insideWidth || pane.height > pane.insideHeight)
     sheet.fitWarnings.add("Bölme " + pane.number + " · Cam ölçüsü açıklığa sığmıyor.");
    sheet.glass("Bölme " + pane.number, pane.width, pane.height, order.quantity);
    if (pane.number < 1 || pane.number > plan.layout.bays.size()) continue;
    TemaLayout.Opening opening = plan.layout.bays.get(pane.number - 1);
    double x = (opening.left + opening.right - pane.width) / 2d, y = (opening.top + opening.bottom - pane.height) / 2d;
    sheet.rect("CAM", x, y, x + pane.width, y + pane.height);
   }
  }
  sheet.addSupply("Kasa köşesi", "", "adet", plan.frameCorners);
  sheet.addSupply("Kayıt bağlantı ucu", "", "adet", plan.mullionEnds);
  sheet.addSupply("Kanat köşesi", "", "adet", order.openingSashes.size() * order.quantity * 4);
  return sheet;
 }

 static ProductionSheet balcony(String key, String title, String system, BalconyPlan plan, int stock, int kerf) {
  ProductionSheet sheet = new ProductionSheet(key, title, system, plan.width, plan.height, stock, kerf);
  sheet.rect("KASA", 0, 0, plan.width, plan.height);
  for (BalconyPlan.Cut cut : plan.cuts) {
   if (cut.quantity <= 0) continue;
   if (cut.part.toLowerCase(java.util.Locale.forLanguageTag("tr")).contains("conta")
    || cut.part.toLowerCase(java.util.Locale.forLanguageTag("tr")).contains("fitil")) {
    sheet.supplies.add(new ProductionSheet.Supply(cut.code + " · " + cut.part, "", "m",
     BigDecimal.valueOf(cut.length * cut.quantity / 1000).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros()));
   } else sheet.add(cut.code, cut.part, cut.part, "", "", (int) Math.round(cut.length * 10), cut.quantity, stock);
  }
  if (plan.glassWidth > 0 && plan.glassHeight > 0)
   sheet.glass("Kanat", (int) Math.round(plan.glassWidth * 10), (int) Math.round(plan.glassHeight * 10), plan.panels);
  for (int i = 0; i < plan.panels; i++) sheet.rect("PANEL_SEMATIK", (double) i * sheet.width / plan.panels, 0,
   (double) (i + 1) * sheet.width / plan.panels, sheet.height);
  return sheet;
 }

 static ProductionSheet tam(TamBalkon.Position p, int sideStock) {
  ProductionSheet sheet = new ProductionSheet("TAM:" + p.id, p.name, "Albert Genau · Tam Balkon",
   p.width * 10, p.height * 10, sideStock * 10, TamBalkon.KERF);
  for (int i = 0; i < TamBalkon.PROFILES.size(); i++) {
   TamBalkon.Profile profile = TamBalkon.PROFILES.get(i);
   if (profile.quantity == 0) continue;
   if (profile.stock == 0) {
    sheet.addSupply(p.profileTitle(profile), ShopDimensions.mm(p.cut(i) * 10) + " mm", "adet", profile.quantity);
    continue;
   }
   sheet.add(profile.code, p.profileTitle(profile), profile.section, "", TamBalkon.COLORS[p.color],
    p.cut(i) * 10, profile.quantity, (profile.stock < 0 ? sideStock : profile.stock) * 10);
  }
  for (int i = 0; i < TamBalkon.ACCESSORIES.length; i++) {
   String value = TamBalkon.accessory(p, i);
   java.util.regex.Matcher match = java.util.regex.Pattern.compile("^([0-9]+(?:[,.][0-9]+)?) (m|set)").matcher(value);
   if (match.find()) sheet.supplies.add(new ProductionSheet.Supply(TamBalkon.ACCESSORIES[i], "", match.group(2),
    new BigDecimal(match.group(1).replace(',', '.'))));
  }
  sheet.rect("KASA", 0, 0, sheet.width, sheet.height);
  int top = 0;
  for (int i = 0; i < 3; i++) {
   sheet.glass(TamBalkon.GLASS_NAMES[i], p.glassWidth(i) * 10, p.glassHeight(i) * 10, 1);
   int next = sheet.height * (i + 1) / 3;
   sheet.rect("PANEL_SEMATIK", 0, top, sheet.width, next);
   top = next;
  }
  return sheet;
 }

 static ProductionSheet slide(String id, String title, SlideMasterPlan plan) {
  ProductionSheet sheet = new ProductionSheet("SLIDE:" + id, title, "Albert Genau · Sürme",
   plan.order.width, plan.order.height, SlideMasterPlan.STOCK, SlideMasterPlan.KERF);
  for (SlideMasterPlan.Cut cut : plan.cuts) if (cut.quantity > 0) sheet.add(cut.profile.code,
   plan.profileName(cut.profile), cut.profile.section, cut.profile.miter ? "45° / 45°" : "90° / 90°",
   SlideMasterWorkshop.COLORS[plan.color], cut.length, cut.quantity, SlideMasterPlan.STOCK);
  sheet.rect("KASA", 0, 0, sheet.width, sheet.height);
  sheet.glass("Isıcam", plan.glassWidth, plan.glassHeight, plan.order.panels);
  for (int i = 0; i < plan.order.panels; i++)
   sheet.rect("PANEL_SEMATIK", (double) i * sheet.width / plan.order.panels, 0,
    (double) (i + 1) * sheet.width / plan.order.panels, sheet.height);
  return sheet;
 }

 static List<Object[]> cutRows(ProductionSheet sheet) {
  List<Object[]> rows = new ArrayList<>();
  rows.add(new Object[]{"Poz", "Profil kodu", "Profil", "Yer", "Uç açıları", "Renk", "Boy (mm)", "Adet", "Stok (mm)", "Testere (mm)"});
  for (ProductionSheet.Part p : sheet.parts) rows.add(new Object[]{sheet.title, p.code, p.name, p.slot, p.angles, p.finish,
   BigDecimal.valueOf(p.length, 1), p.count, BigDecimal.valueOf(p.stock, 1), BigDecimal.valueOf(sheet.kerf, 1)});
  return rows;
 }

 static final class StockGroup {
  final ProductionSheet.Part part;
  final int kerf;
  final List<Integer> cuts = new ArrayList<>();
  StockGroup(ProductionSheet.Part part, int kerf) { this.part = part; this.kerf = kerf; }
 }

 static List<Object[]> orderRows(List<ProductionSheet> positions) {
  List<Object[]> rows = new ArrayList<>();
  rows.add(new Object[]{"Malzeme", "Kod", "Ölçü / renk", "Miktar", "Birim", "Açıklama"});
  Map<String, StockGroup> stock = stockGroups(positions);
  Map<String, ProductionSheet.Supply> goods = new LinkedHashMap<>();
  for (ProductionSheet sheet : positions) {
   for (ProductionSheet.Supply item : sheet.supplies) {
    // Cam tipleri farklı sistemler arasında karıştırılmaz.
    String key = sheet.system + "|" + item.name + "|" + item.size + "|" + item.unit;
    ProductionSheet.Supply old = goods.get(key);
    goods.put(key, new ProductionSheet.Supply(item.name + " · " + sheet.system, item.size, item.unit,
     old == null ? item.count : old.count.add(item.count)));
   }
  }
  for (StockGroup group : stock.values()) {
   ProductionSheet.Part p = group.part;
   String color = p.finish.isEmpty() ? "Renk teyit edilecek" : p.finish;
   try {
    int bars = CutPacking.pack(group.cuts, java.util.Collections.singletonList(p.stock), group.kerf).size();
    rows.add(new Object[]{"Profil", p.code, ShopDimensions.mm(p.stock) + " mm · " + color, bars, "boy", p.name});
   } catch (IllegalArgumentException error) {
    rows.add(new Object[]{"Profil", p.code, color, "", "", "Stok hesabı kontrol edilmeli · " + p.name});
   }
  }
  for (ProductionSheet.Supply item : goods.values()) rows.add(new Object[]{item.name, "", item.size, item.count, item.unit, ""});
  return rows;
 }
 static List<Object[]> stockRows(List<ProductionSheet> positions) {
  List<Object[]> rows = new ArrayList<>();
  rows.add(new Object[]{"Profil kodu", "Profil", "Renk", "Çubuk", "Stok (mm)", "Testere (mm)",
   "Kalan (mm)", "Kesimler (mm)"});
  for (StockGroup group : stockGroups(positions).values()) {
   ProductionSheet.Part p = group.part;
   int index = 0;
   try {
    for (CutPacking.Bar bar : CutPacking.pack(group.cuts, java.util.Collections.singletonList(p.stock), group.kerf)) {
     List<String> cuts = new ArrayList<>();
     for (int cut : bar.pieces) cuts.add(ShopDimensions.mm(cut));
     rows.add(new Object[]{p.code, p.name, p.finish, ++index, BigDecimal.valueOf(p.stock, 1),
      BigDecimal.valueOf(group.kerf, 1), BigDecimal.valueOf(bar.remaining(), 1),
      joinCuts(cuts)});
    }
   } catch (IllegalArgumentException error) { rows.add(new Object[]{p.code, p.name, p.finish, "Stok boyu kontrol edilmeli"}); }
  }
  return rows;
 }

 static final class Batch {
  int separateBars, combinedBars;
  long separateWaste, combinedWaste, saw;
  final List<Object[]> labels = new ArrayList<>();

  Batch() {
   labels.add(new Object[]{"Sistem", "Profil kodu", "Renk", "Stok (mm)", "Testere (mm)", "Çubuk", "Kesim", "İş", "Poz", "Yer", "Boy (mm)", "Uç açıları", "Çubukta kalan (mm)"});
  }
 }

 private static final class BatchCut {
  final String job, position;
  final ProductionSheet.Part part;

  BatchCut(String job, String position, ProductionSheet.Part part) {
   this.job = job;
   this.position = position;
   this.part = part;
  }
 }

 static Batch combine(Map<String, List<ProductionSheet>> jobs) {
  Batch result = new Batch();
  Map<String, List<BatchCut>> tags = new LinkedHashMap<>();
  Map<String, StockGroup> combined = new LinkedHashMap<>();
  for (Map.Entry<String, List<ProductionSheet>> job : jobs.entrySet()) {
   for (StockGroup group : stockGroups(job.getValue()).values()) {
    for (CutPacking.Bar bar : pack(group)) {
     result.separateBars++;
     result.separateWaste += bar.remaining();
    }
   }
   for (ProductionSheet sheet : job.getValue()) for (ProductionSheet.Part part : sheet.parts) {
    if (part.count <= 0) continue;
    if (part.code.trim().isEmpty()) throw new IllegalArgumentException(sheet.title + " · Profil kodu eksik.");
    String key = stockKey(sheet, part);
    // A finish awaiting confirmation is isolated even when the same position is in two jobs.
    if (part.finish.trim().isEmpty()) key += "|" + job.getKey();
    StockGroup group = combined.computeIfAbsent(key, ignored -> new StockGroup(part, sheet.kerf));
    List<BatchCut> ordered = tags.computeIfAbsent(key, ignored -> new ArrayList<>());
    if (part.count > 3000 || group.cuts.size() + part.count > 3000)
     throw new IllegalArgumentException("Bir profil grubunda en fazla 3000 parça planlanabilir.");
    for (int n = 0; n < part.count; n++) {
     group.cuts.add(part.length);
     ordered.add(new BatchCut(job.getKey(), sheet.title, part));
    }
   }
  }
  int barNumber = 0;
  for (Map.Entry<String, StockGroup> entry : combined.entrySet()) {
   StockGroup group = entry.getValue();
   Map<Integer, java.util.ArrayDeque<BatchCut>> byLength = new LinkedHashMap<>();
   for (BatchCut cut : tags.get(entry.getKey()))
    byLength.computeIfAbsent(cut.part.length, ignored -> new java.util.ArrayDeque<>()).add(cut);
   List<CutPacking.Bar> bars = pack(group);
   Map<String, List<Integer>> byJob = new LinkedHashMap<>();
   for (BatchCut cut : tags.get(entry.getKey()))
    byJob.computeIfAbsent(cut.job, ignored -> new ArrayList<>()).add(cut.part.length);
   List<CutPacking.Bar> fallback = new ArrayList<>();
   for (List<Integer> lengths : byJob.values()) fallback.addAll(CutPacking.pack(lengths,
    java.util.Collections.singletonList(group.part.stock), group.kerf));
   if (bars.size() > fallback.size()) bars = fallback;
   for (CutPacking.Bar bar : bars) {
    barNumber++;
    result.combinedWaste += bar.remaining();
    result.saw += (long) bar.pieces.size() * group.kerf;
    result.combinedBars++;
    int sequence = 0;
    for (int length : bar.pieces) {
     BatchCut cut = byLength.get(length).removeFirst();
     result.labels.add(new Object[]{entry.getKey().split("\\|", 2)[0], cut.part.code, cut.part.finish,
      BigDecimal.valueOf(group.part.stock, 1), BigDecimal.valueOf(group.kerf, 1), barNumber, ++sequence,
      cut.job, cut.position, cut.part.slot, BigDecimal.valueOf(length, 1), cut.part.angles,
      BigDecimal.valueOf(bar.remaining(), 1)});
    }
   }
  }
  return result;
 }

 private static List<CutPacking.Bar> pack(StockGroup group) {
  return CutPacking.pack(group.cuts, java.util.Collections.singletonList(group.part.stock), group.kerf);
 }

 private static String stockKey(ProductionSheet sheet, ProductionSheet.Part part) {
  return sheet.system + "|" + part.code + "|" + part.stock + "|" + sheet.kerf + "|"
   + (part.finish.trim().isEmpty() ? sheet.key : part.finish);
 }

 private static String joinCuts(List<String> cuts) {
  StringBuilder text = new StringBuilder();
  for (String cut : cuts) {
   if (text.length() > 0) text.append(" / ");
   text.append(cut);
  }
  return text.toString();
 }

 private static Map<String, StockGroup> stockGroups(List<ProductionSheet> positions) {
  Map<String, StockGroup> stock = new LinkedHashMap<>();
  for (ProductionSheet sheet : positions) for (ProductionSheet.Part p : sheet.parts) {
   if (p.count <= 0) continue;
   // Without a recorded finish, allocate each position separately instead of mixing colors.
   String key = stockKey(sheet, p);
   StockGroup group = stock.computeIfAbsent(key, ignored -> new StockGroup(p, sheet.kerf));
   if (p.count > 3000 || group.cuts.size() + p.count > 3000)
    throw new IllegalArgumentException("Bir profil grubunda en fazla 3000 parça planlanabilir.");
   for (int n = 0; n < p.count; n++) group.cuts.add(p.length);
  }
  return stock;
 }

}
