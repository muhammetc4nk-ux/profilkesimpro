package com.profilkesim.pro;

import static org.junit.Assert.*;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

public class SlideMasterPlanTest {
 @Test public void referenceSheetMatchesPrintedGlassAndProfileDimensions() {
  SlideMasterPlan.Order order = new SlideMasterPlan.Order(26550, 24000);
  SlideMasterPlan plan = new SlideMasterPlan(order, 2);
  assertEquals(26560, order.workingWidth);
  assertEquals(21800, plan.glassHeight);
  assertEquals(8280, plan.glassWidth);
  assertEquals(2, plan.color);
  assertArrayEquals(new int[]{26340, 24000, 8310, 23420, 23780, 23420},
   plan.cuts.stream().mapToInt(cut -> cut.length).toArray());
  assertArrayEquals(new int[]{2, 2, 6, 4, 2, 2}, plan.cuts.stream().mapToInt(cut -> cut.quantity).toArray());
 }

 @Test public void newWidthAndHeightRecalculateWithoutManualMeasurements() {
  SlideMasterPlan.Order order = new SlideMasterPlan.Order(29000, 25000);
  SlideMasterPlan plan = new SlideMasterPlan(order, 0);
  assertEquals(28990, order.workingWidth);
  assertEquals(28770, plan.cuts.get(0).length);
  assertEquals(9120, plan.cuts.get(2).length);
  assertEquals(9090, plan.glassWidth);
  assertEquals(22800, plan.glassHeight);
 }

 @Test public void photoRowsOnlyInferDimensionsWhenTheWholeReferencePatternMatches() {
  Map<String, int[]> rows = new HashMap<>();
  SlideMasterPlan plan = new SlideMasterPlan(new SlideMasterPlan.Order(26550, 24000), 0);
  for (SlideMasterPlan.Cut cut : plan.cuts)
   rows.put(cut.profile.code, new int[]{cut.length, cut.quantity});
  assertArrayEquals(new int[]{26560, 24000}, SlideMasterPlan.dimensionsFromReferenceRows(rows));
  rows.put("B15092", new int[]{26340, 2});
  assertNull(SlideMasterPlan.dimensionsFromReferenceRows(rows));
  rows.remove("B15092");
  rows.get("B15085")[0] = 8390;
  assertNull(SlideMasterPlan.dimensionsFromReferenceRows(rows));
 }

 @Test public void measuredInnerDimensionsDriveGlassAndProfileCuts() {
  SlideMasterPlan.Order order = new SlideMasterPlan.Order(26550, 24000, 26000, 23000, 4,
   SlideMasterPlan.StackSide.LEFT, 2000);
  SlideMasterPlan plan = new SlideMasterPlan(order, 0);
  assertEquals(26550, order.width);
  assertEquals(26000, order.innerWidth);
  assertEquals(23000, order.innerHeight);
  assertEquals(5970, plan.glassWidth);
  assertEquals(21640, plan.glassHeight);
  assertArrayEquals(new int[]{26000, 24000, 6000, 23260, 23620, 23260},
   plan.cuts.stream().mapToInt(cut -> cut.length).toArray());
  assertArrayEquals(new int[]{2, 2, 8, 5, 2, 3}, plan.cuts.stream().mapToInt(cut -> cut.quantity).toArray());
  assertFalse(order.referenceConfiguration());
 }

 @Test public void mirrorsTrackNumbersWithoutChangingMeasurements() {
  for (int panels = 2; panels <= 4; panels++) {
   for (int panel = 0; panel < panels; panel++) {
    assertEquals(panel + 1, SlideMasterPlan.StackSide.LEFT.railForPanel(panel, panels));
    assertEquals(panels - panel, SlideMasterPlan.StackSide.RIGHT.railForPanel(panel, panels));
   }
  }
  assertThrows(IllegalArgumentException.class, () -> new SlideMasterPlan.Order(26550, 24000, 27000, 0, 3,
   SlideMasterPlan.StackSide.RIGHT, -1));
 }

 @Test public void rejectsNonpositiveGlassAndPiecesLongerThanStock() {
  assertThrows(IllegalArgumentException.class, () -> new SlideMasterPlan(new SlideMasterPlan.Order(26550, 2200), 0));
  assertThrows(IllegalArgumentException.class, () -> new SlideMasterPlan(new SlideMasterPlan.Order(1720, 24000), 0));
  assertThrows(IllegalArgumentException.class, () -> new SlideMasterPlan(new SlideMasterPlan.Order(26550, 60000), 0));
 }
}
