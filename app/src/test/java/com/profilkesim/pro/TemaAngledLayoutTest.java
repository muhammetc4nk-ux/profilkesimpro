package com.profilkesim.pro;

import static org.junit.Assert.*;

import java.util.Collections;
import org.junit.Test;

public final class TemaAngledLayoutTest {
 private TemaJoinery.Order order() {
  TemaJoinery.Order order = new TemaJoinery.Order();
  order.width = 12000;
  order.height = 11000;
  order.quantity = 2;
  order.frameFace = 500;
  order.frameCode = "KASA";
  order.mullionFace = 400;
  order.mullionCode = "KAYIT";
  order.sashCode = "KANAT";
  order.sashFace = 600;
  order.fixedBead = new TemaJoinery.Bead("CITA", 170, 0, TemaJoinery.Corner.MITER);
  order.sashBead = order.fixedBead;
  return order;
 }

 @Test public void slopeDevelopsFrameRecordsSashBeadAndIndividualGlassFromTheSameBoundaries() {
  TemaJoinery.Order order = order();
  order.vertical = 1;
  order.horizontal = 1;
  order.openingSashes = Collections.singleton(1);
  order.topSlope = 150;
  TemaJoinery.Plan first = TemaJoinery.calculate(order);
  TemaAngledLayout shape = first.angled;
  assertEquals(75, shape.outside.angle(0), .0001);
  assertEquals(105, shape.outside.angle(1), .0001);
  assertEquals(12000 / Math.cos(Math.toRadians(15)), shape.outside.edgeLength(0), .001);
  assertEquals(4, shape.glass.size());
  assertEquals(1, shape.sashes.size());
  assertEquals(3, shape.records.size());
  assertTrue(first.cuts.stream().anyMatch(cut -> cut.code.equals("KAYIT") && Math.abs(cut.firstDegrees - 75) < .01));
  assertTrue(first.cuts.stream().anyMatch(cut -> cut.code.equals("KANAT") && Math.abs(cut.firstDegrees - 37.5) < .01));
  assertTrue(first.cuts.stream().anyMatch(cut -> cut.code.equals("CITA") && cut.angledBead));
  assertTrue(first.cuts.stream().filter(cut -> cut.locations.containsKey("3. bölme · Alt cam çıtası"))
   .allMatch(cut -> Math.abs(cut.firstDegrees - 90) < .001 && Math.abs(cut.lastDegrees - 90) < .001));
  assertTrue(first.cuts.stream().anyMatch(cut -> cut.locations.containsKey("1. bölme · Üst cam çıtası")
   && Math.abs(cut.firstDegrees - 75) < .001));
  assertNotEquals(shape.glass.get(0).outline.diagonal(0), shape.glass.get(0).outline.diagonal(1), .01);
  assertTrue(shape.glass.get(0).outline.area() < shape.openings.get(0).area());
  double area = shape.glass.stream().mapToDouble(glass -> glass.outline.area()).sum();
  assertEquals(area * 2 / 100_000_000, first.glassArea.doubleValue(), .000001);

  order.topSlope = -150;
  TemaJoinery.Plan reversed = TemaJoinery.calculate(order);
  assertEquals(105, reversed.angled.outside.angle(0), .001);
  assertNotEquals(first.angled.glass.get(0).outline.edgeLength(3), reversed.angled.glass.get(0).outline.edgeLength(3), .1);
 }

 @Test public void openThresholdUsesFloorLineAndOnlyCutsTheRemainingSill() {
  TemaJoinery.Order order = order();
  order.vertical = 1;
  order.openingSashes = Collections.singleton(1);
  order.removeDoorSills = true;
  order.topSlope = 100;
  order.bottomSlope = -50;
  TemaJoinery.Plan plan = TemaJoinery.calculate(order);
  assertEquals(2, plan.angled.glass.size());
  assertEquals(4, plan.angled.frameStrips.size());
  TemaAngledLayout.Quad door = plan.angled.openings.get(0);
  assertEquals(plan.angled.outside.edge(2).yAt(door.p[2].x), door.p[2].y, .0001);
  assertTrue(plan.cuts.stream().anyMatch(cut -> cut.locations.containsKey("Alt kasa") && cut.length < order.width));
 }

 @Test(expected = IllegalArgumentException.class)
 public void rejectsCrossingOuterEdgesBeforePreparingCuts() {
  TemaJoinery.Order order = order();
  order.topSlope = 850;
  TemaJoinery.calculate(order);
 }
}
