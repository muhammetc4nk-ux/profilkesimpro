package com.profilkesim.pro;

import static org.junit.Assert.*;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;

public final class TemaMiterGeometryTest {
 private TemaJoinery.Order order(int height) {
  TemaJoinery.Order order = new TemaJoinery.Order();
  order.width = 12000;
  order.height = height;
  order.frameCode = "K";
  order.frameFace = 500;
  order.mullionCode = "M";
  order.mullionFace = 400;
  order.quantity = 1;
  order.vertical = 1;
  order.fixedBead = new TemaJoinery.Bead("C", 170, 0, TemaJoinery.Corner.MITER);
  return order;
 }

 @Test public void singleCutShapesTheFrameAndRecalculatesTheOtherParts() {
  TemaJoinery.Order order = order(15000);
  order.recordAngles = java.util.Collections.singletonMap(TemaMiterGeometry.key(0, 0), 600);
  TemaJoinery.Plan plan = TemaJoinery.calculate(order);
  assertEquals(120, plan.angled.outside.angle(0), .001);
  assertEquals(60, plan.angled.outside.angle(1), .001);
  assertTrue(plan.angled.outside.p[0].y > plan.angled.outside.p[1].y);
  assertTrue(plan.angled.endDetails.stream().anyMatch(cut -> cut.name.equals("Üst kasa") && Math.abs(cut.startAngle - 60) < .001));
  assertTrue(plan.angled.endDetails.stream().anyMatch(cut -> cut.name.contains("orta kayıt") && Math.abs(cut.startAngle - 120) < .001));
  assertTrue(plan.angled.endDetails.stream().anyMatch(cut -> cut.name.contains("çıta")));
 }

 @Test public void eightyEightyWorksAtOneCornerOnlyWhenTheInclinedFrameFits() {
  Map<String,Integer> cuts = new LinkedHashMap<>();
  cuts.put(TemaMiterGeometry.key(0, 0), 800);
  cuts.put(TemaMiterGeometry.key(0, 1), 800);
  TemaJoinery.Order shortOrder = order(15000), tallOrder = order(42000);
  TemaMiterGeometry.Result shortFit = TemaMiterGeometry.solve(TemaJoinery.gridPlan(shortOrder).layout, cuts, shortOrder.continuous);
  assertFalse(shortFit.green[0]);
  TemaMiterGeometry.Result tallFit = TemaMiterGeometry.solve(TemaJoinery.gridPlan(tallOrder).layout, cuts, tallOrder.continuous);
  tallFit.requireValid();
  assertEquals(-700, tallFit.top, .001);
  assertEquals(160, tallFit.shape.outside.angle(0), .001);
  cuts.put(TemaMiterGeometry.key(1, 0), 800);
  TemaMiterGeometry.Result conflict = TemaMiterGeometry.solve(TemaJoinery.gridPlan(tallOrder).layout, cuts, tallOrder.continuous);
  assertTrue(conflict.green[0]);
  assertFalse(conflict.green[1]);
 }

 @Test public void checksActualUnequalProfileFacesBeforeApprovingAPair() {
  TemaJoinery.Order order = order(22000);
  TemaLayout original = TemaJoinery.gridPlan(order).layout;
  TemaLayout.Section wide = new TemaLayout.Section("GENİŞ", 800);
  TemaLayout layout = new TemaLayout(original.width, original.height,
   new TemaLayout.Frame(wide, original.frame.top, original.frame.right, original.frame.bottom),
   original.scale, original.cells, original.records, java.util.Collections.emptySet());
  Map<String,Integer> cuts = new LinkedHashMap<>();
  cuts.put(TemaMiterGeometry.key(0, 0), 450);
  cuts.put(TemaMiterGeometry.key(0, 1), 450);
  assertFalse(TemaMiterGeometry.solve(layout, cuts, order.continuous).green[0]);
  cuts.remove(TemaMiterGeometry.key(0, 1));
  cuts.put(TemaMiterGeometry.key(0, 0), 300);
  assertTrue(TemaMiterGeometry.solve(layout, cuts, order.continuous).green[0]);
 }
}
