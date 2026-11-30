package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.List;

final class PvcCutPlan {
 enum Rules { OUTLINE, GARNET70, ELEGANCE80 }

 static final class Row {
  final String part, measure;
  Row(String part, String measure) { this.part = part; this.measure = measure; }
 }

 private PvcCutPlan() {}

 static List<Row> calculate(Rules rules, TemaJoinery.Order order) {
  List<Row> rows = new ArrayList<>();
  if (rules == Rules.OUTLINE) return rows;
  TemaLayout layout = order.layout;
  if (!"PVC Kasa".equalsIgnoreCase(layout.frame.left.code) || !"PVC Kasa".equalsIgnoreCase(layout.frame.top.code)
   || !"PVC Kasa".equalsIgnoreCase(layout.frame.right.code) || !"PVC Kasa".equalsIgnoreCase(layout.frame.bottom.code)
   || order.corner != TemaJoinery.Corner.MITER || order.sashCorner != TemaJoinery.Corner.MITER
   || order.topSlope != 0 || order.bottomSlope != 0 || TemaMiterGeometry.active(order.recordAngles)
   || unsupportedProfiles(order)
   || layout.rails.size() != 1 || layout.rails.get(0).start != 0 || layout.rails.get(0).end != layout.width) {
   throw new IllegalArgumentException("PVC katalog hesabı düz, dört tarafı kasalı ve standart gönye köşeli pencere içindir.");
  }
  rows.add(new Row("Üst ve alt kasa · dış en + 6 mm", mm(layout.width + 60) + " × 2 adet"));
  rows.add(new Row("Sağ ve sol kasa · dış boy + 6 mm", mm(layout.height + 60) + " × 2 adet"));
  for (TemaLayout.Member member : layout.members(order.continuous, order.recordAngles)) {
   int low = member.gridStart, high = member.gridEnd;
   if (!supported(layout, member, low) || !supported(layout, member, high)) {
    throw new IllegalArgumentException("Katalog kesimi için orta kayıt uçları kasaya veya bir orta kayda oturmalı.");
   }
   int pay = deduction(80, low, high, layout.scale);
   int cut = span(layout, low, high, member.vertical) - pay;
   rows.add(new Row((member.vertical ? "Dikey" : "Yatay") + " orta kayıt · −" + mm(pay), mm(cut) + " × 1 adet"));
  }
  for (int i = 0; i < layout.cells.size(); i++) {
   int number = i + 1;
   if (order.emptyCells.contains(number)) continue;
   int[] cell = layout.cells.get(i);
   boolean sash = order.openingSashes.contains(number);
   if (sash) addPair(rows, layout, cell, number + ". bölme · Kanat", 64, true);
   addPair(rows, layout, cell, number + ". bölme · " + (sash ? "Kanat içi cam" : "Sabit cam"),
    sash ? 196 : rules == Rules.ELEGANCE80 ? 114 : 96, false);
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

 private static void addPair(List<Row> rows, TemaLayout layout, int[] cell, String label, int base, boolean profile) {
  int x = deduction(base, cell[0], cell[2], layout.scale), y = deduction(base, cell[1], cell[3], layout.scale);
  String width = mm(span(layout, cell[0], cell[2], false) - x);
  String height = mm(span(layout, cell[1], cell[3], true) - y);
  rows.add(new Row(label + " · en −" + mm(x) + " / boy −" + mm(y),
   width + " × " + height + (profile ? " · 2 yatay, 2 dikey" : " · 1 adet")));
 }

 static int deduction(int base, int low, int high, int scale) {
  return (base - (low == 0 ? 0 : 23) - (high == scale ? 0 : 23)) * 10;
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
