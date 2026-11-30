package com.profilkesim.pro;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class BalconyPlanTest {
 @Test public void ab40DistinguishesEndAndMiddleSashes() {
  BalconyPlan plan = new BalconyPlan(BalconyPlan.Rules.AB40, 24000, 22000, 4, false);
  assertEquals(588.875, plan.glassWidth, 0.00001);
  assertEquals(2015, plan.glassHeight, 0.00001);
  assertEquals(2075.4, plan.cuts.get(1).length, 0.00001);
  assertEquals(559.875, plan.cuts.get(2).length, 0.00001);
  assertEquals(574.875, plan.cuts.get(3).length, 0.00001);
 }

 @Test public void ab40tMatchesTheCatalogueExampleBeforeDisplayRounding() {
  BalconyPlan plan = new BalconyPlan(BalconyPlan.Rules.AB40T, 40000, 23000, 5, true);
  assertEquals(760.68, plan.cuts.get(4).length, 0.00001);
  assertEquals(757.68, plan.glassWidth, 0.00001);
  assertEquals(2100.4, plan.glassHeight, 0.00001);
  assertEquals(2181.4, plan.cuts.get(1).length, 0.00001);
 }

 @Test(expected = IllegalArgumentException.class)
 public void ab40RejectsOverwideSashes() {
  new BalconyPlan(BalconyPlan.Rules.AB40, 30000, 22000, 4, false);
 }

 @Test public void rfg46PlusUsesTheThreeSashCatalogueTable() {
  BalconyPlan plan = new BalconyPlan(BalconyPlan.Rules.RFG46_PLUS, 21000, 22000, 3, true);
  assertEquals(679, plan.glassWidth, 0.00001);
  assertEquals(2032.2, plan.glassHeight, 0.00001);
  assertEquals(658.8, plan.cuts.get(2).length, 0.00001);
  assertEquals(1994, plan.cuts.get(4).length, 0.00001);
 }

 @Test(expected = IllegalArgumentException.class)
 public void rfg46PlusRejectsUnverifiedPanelCounts() {
  new BalconyPlan(BalconyPlan.Rules.RFG46_PLUS, 21000, 22000, 4, true);
 }

 @Test public void outlineProducesNoManufacturingDimensions() {
  BalconyPlan plan = new BalconyPlan(BalconyPlan.Rules.OUTLINE, 24000, 22000, 4, false);
  assertEquals(0, plan.cuts.size());
 }
}
