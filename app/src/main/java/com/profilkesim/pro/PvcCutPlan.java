package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.List;

final class PvcCutPlan {
 enum Rules { OUTLINE, GARNET70, ELEGANCE80, ZENDOW70 }

 static final class Row {
  final String part, measure;
  final int glassWidth, glassHeight;
  Row(String part, String measure) { this(part, measure, 0, 0); }

  Row(String part, String measure, int glassWidth, int glassHeight) {
   this.part = part;
   this.measure = measure;
   this.glassWidth = glassWidth;
   this.glassHeight = glassHeight;
  }
 }

 private PvcCutPlan() {}

 static List<Row> calculate(Rules rules, TemaJoinery.Order order) {
  return calculate(rules, order, new ArrayList<>());
 }

 static List<Row> calculate(Rules rules, TemaJoinery.Order order, List<TemaCutBatch.Line> cuts) {
  List<Row> rows = new ArrayList<>();
  if (rules == Rules.OUTLINE) return rows;
  TemaLayout layout = order.layout;
  boolean zendow = rules == Rules.ZENDOW70;
  String frame = zendow ? "12600" : "PVC Kasa";
  String record = zendow ? "12625 · " : "";
  String sashCode = zendow ? "12615 · " : "";
  int rebate = zendow ? 16 : 23;
  if (!frame.equalsIgnoreCase(layout.frame.left.code) || !frame.equalsIgnoreCase(layout.frame.top.code)
   || !frame.equalsIgnoreCase(layout.frame.right.code) || !frame.equalsIgnoreCase(layout.frame.bottom.code)
   || order.corner != TemaJoinery.Corner.MITER || order.sashCorner != TemaJoinery.Corner.MITER
   || order.topSlope != 0 || order.bottomSlope != 0 || TemaMiterGeometry.active(order.recordAngles)
   || unsupportedProfiles(order)
   || layout.rails.size() != 1 || layout.rails.get(0).start != 0 || layout.rails.get(0).end != layout.width) {
   throw new IllegalArgumentException("PVC katalog hesabı düz, dört tarafı kasalı ve standart gönye köşeli pencere içindir.");
  }
  String frameLabel = zendow ? frame + " · " : "";
  rows.add(new Row(frameLabel + "Üst ve alt kasa · dış en + 6 mm", mm(layout.width + 60) + " × 2 adet"));
  rows.add(new Row(frameLabel + "Sağ ve sol kasa · dış boy + 6 mm", mm(layout.height + 60) + " × 2 adet"));
  cuts.add(new TemaCutBatch.Line(frame, "Yatay kasa", layout.width + 60, 2, "45° / 45°"));
  cuts.add(new TemaCutBatch.Line(frame, "Dikey kasa", layout.height + 60, 2, "45° / 45°"));
  for (TemaLayout.Member member : layout.members(order.continuous, order.recordAngles)) {
   int low = member.gridStart, high = member.gridEnd;
   if (!supported(layout, member, low) || !supported(layout, member, high)) {
    throw new IllegalArgumentException("Katalog kesimi için orta kayıt uçları kasaya veya bir orta kayda oturmalı.");
   }
   int pay = deduction(zendow ? 72 : 80, low, high, layout.scale, rebate);
   int cut = span(layout, low, high, member.vertical) - pay;
   String label = (member.vertical ? "Dikey" : "Yatay") + " orta kayıt";
   rows.add(new Row(record + label + " · −" + mm(pay), mm(cut) + " × 1 adet"));
   cuts.add(new TemaCutBatch.Line(zendow ? "12625" : "PVC Kayıt", label, cut, 1, ""));
  }
  for (int i = 0; i < layout.cells.size(); i++) {
   int number = i + 1;
   if (order.emptyCells.contains(number)) continue;
   int[] cell = layout.cells.get(i);
   boolean sash = order.openingSashes.contains(number);
   if (sash) {
    int[] pair = addPair(rows, layout, cell, sashCode + number + ". bölme · Kanat", zendow ? 50 : 64, rebate, true);
    String code = zendow ? "12615" : "PVC Kanat";
    cuts.add(new TemaCutBatch.Line(code, "B" + number + " yatay kanat", pair[0], 2, "45° / 45°"));
    cuts.add(new TemaCutBatch.Line(code, "B" + number + " dikey kanat", pair[1], 2, "45° / 45°"));
   }
   int glassPay = sash ? (zendow ? 182 : 196) : (zendow ? 82 : (rules == Rules.ELEGANCE80 ? 114 : 96));
   addPair(rows, layout, cell, number + ". bölme · " + (sash ? "Kanat içi cam" : "Sabit cam"), glassPay, rebate, false);
  }
  return rows;
 }

 private static boolean unsupportedProfiles(TemaJoinery.Order order) {
  for (String key : order.recordAngles.keySet()) {
   if (key.startsWith("a:") || key.startsWith("corner") || key.startsWith("e")) return true;
  }
  return false;
 }

 private static boolean supported(TemaLayout layout, TemaLayout.Member member, int end) {
  if (end == 0 || end == layout.scale) return true;
  for (TemaLayout.Record support : layout.records) {
   if (support.vertical != member.vertical && support.axis == end
    && support.start <= member.gridAxis && support.end >= member.gridAxis) return true;
  }
  return false;
 }

 private static int[] addPair(List<Row> rows, TemaLayout layout, int[] cell, String label, int base, int rebate, boolean profile) {
  int x = deduction(base, cell[0], cell[2], layout.scale, rebate), y = deduction(base, cell[1], cell[3], layout.scale, rebate);
  int width = span(layout, cell[0], cell[2], false) - x;
  int height = span(layout, cell[1], cell[3], true) - y;
  rows.add(new Row(label + " · en −" + mm(x) + " / boy −" + mm(y),
   mm(width) + " × " + mm(height) + (profile ? " · 2 yatay, 2 dikey" : " · 1 adet"),
   profile ? 0 : width, profile ? 0 : height));
  return new int[]{width, height};
 }

 static int deduction(int base, int low, int high, int scale) {
  return deduction(base, low, high, scale, 23);
 }

 private static int deduction(int base, int low, int high, int scale, int rebate) {
  return (base - (low == 0 ? 0 : rebate) - (high == scale ? 0 : rebate)) * 10;
 }

 private static int span(TemaLayout layout, int low, int high, boolean vertical) {
  int first = low == 0 ? 0 : vertical ? layout.y(low) : layout.x(low);
  int last = high == layout.scale ? (vertical ? layout.height : layout.width)
   : vertical ? layout.y(high) : layout.x(high);
  return last - first;
 }

 private static String mm(int value) {
  if (value <= 0) throw new IllegalArgumentException("Bir kesim ölçüsü sıfır veya negatif. Bölme ölçülerini kontrol edin.");
  return ShopDimensions.mm(value) + " mm";
 }
}
