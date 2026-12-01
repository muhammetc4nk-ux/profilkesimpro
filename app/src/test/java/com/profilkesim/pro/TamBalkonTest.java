package com.profilkesim.pro;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class TamBalkonTest {
 private final TamBalkon.Position p1 = new TamBalkon.Position("P1", 2400, 2290, 0, 0, Collections.emptyMap());
 private final TamBalkon.Position p2 = new TamBalkon.Position("P2", 2375, 2270, 0, 0, Collections.emptyMap());

 @Test public void reproducesPrintedExamples() {
  assertSample(p1, 2290, new int[]{2259, 2255, 2255}, new int[]{671, 680, 682},
   new int[]{2394,2212,2216,2212,1379,2126,1381,2126,2372,2220,0,2218,727,742,745,2216,722,727,1381,706,2315,400,1738},
   new String[]{"1 set","8,872 m","12,000 m","2,400 m","13,296 m","25,386 m"});
  assertSample(p2, 2269, new int[]{2234, 2230, 2230}, new int[]{664, 673, 675},
   new int[]{2369,2187,2191,2187,1365,2105,1367,2105,2347,2195,0,2193,720,735,738,2191,715,720,1367,699,2290,400,1724},
   new String[]{"1 set","8,772 m","11,875 m","2,375 m","13,146 m","25,134 m"});
 }

 private static void assertSample(TamBalkon.Position p, int height, int[] glassWidths, int[] glassHeights,
                                  int[] cuts, String[] accessories) {
  assertTrue(p.reference());
  assertEquals(height, p.roundedHeight());
  for (int i = 0; i < 3; ++i) {
   assertEquals(glassWidths[i], p.glassWidth(i));
   assertEquals(glassHeights[i], p.glassHeight(i));
  }
  assertEquals(cuts.length, TamBalkon.PROFILES.size());
  for (int i = 0; i < cuts.length; ++i) assertEquals(cuts[i], p.cut(i));
  for (int i = 0; i < accessories.length; ++i) assertEquals(accessories[i], TamBalkon.accessory(p, i));
 }

 @Test public void honorsCorrectionsAndCombinesOnlyMatchingColors() {
  TamBalkon.Position corrected = new TamBalkon.Position("P2", 2375, 2270, 0, 0,
   Collections.singletonMap(8, 2400));
  TamBalkon.Position natural = new TamBalkon.Position("P3", 2400, 2290, 1, 0, Collections.emptyMap());
  List<TamBalkon.Position> positions = Arrays.asList(p1, corrected, natural);
  Map<Integer, TemaCutBatch.Result> plan = TamBalkon.optimize(positions, 6000);
  TemaCutBatch.Result stock = plan.get(7000);
  List<TemaCutBatch.Bar> anthracite = stock.profiles.get("B15139:0").bars;
  assertEquals(1, anthracite.size());
  assertEquals(2, anthracite.get(0).pieces.size());
  assertEquals("P2", anthracite.get(0).pieces.get(0).position);
  assertEquals(24000, anthracite.get(0).pieces.get(0).length);
  assertEquals(22180, anthracite.get(0).layout.remaining());
  assertEquals(1, stock.profiles.get("B15139:1").bars.get(0).pieces.size());
  assertFalse(stock.profiles.containsKey("ZİNCİR"));
  assertTrue(plan.get(6000).profiles.containsKey("B15118:0"));
  for (TemaCutBatch.Result batch : plan.values()) {
   for (TemaCutBatch.Profile profile : batch.profiles.values()) {
    for (TemaCutBatch.Bar bar : profile.bars) {
     int pieces = 0;
     for (TemaCutBatch.Piece piece : bar.pieces) pieces += piece.length;
     assertEquals(bar.layout.stock, pieces + 50 * bar.pieces.size() + bar.layout.remaining());
    }
   }
  }
 }

 @Test public void calculatesBrushForNewSizeAndPreservesManualOverride() {
  TamBalkon.Position auto = new TamBalkon.Position("P1", 2000, 2500, 21, 0, Collections.emptyMap());
  assertEquals(27906, TamBalkon.brushLength(auto));
  assertEquals("27,906 m", TamBalkon.accessory(auto, 5));
  TamBalkon.Position manual = new TamBalkon.Position("P2", 2000, 2500, 21, 0,
   Collections.singletonMap(TamBalkon.BRUSH_OVERRIDE, 28000));
  assertEquals("28,000 m · Elle", TamBalkon.accessory(manual, 5));
  assertEquals(TamBalkon.COLORS.length, TamBalkon.SWATCHES.length);
 }

 @Test public void photoMatchNeedsMeasureAndProfileEvidence() {
  assertArrayEquals(new int[]{2375, 2270}, TamBalkon.referenceFromText("Vertiflex 2375 2270 2369 2105"));
  assertNull(TamBalkon.referenceFromText("Vertiflex 2375 2270"));
  assertNull(TamBalkon.referenceFromText("Vertiflex 2375 2270 12369 2105"));
  assertNull(TamBalkon.referenceFromText("B15115 2375 2270 2369 2105 2400 2290 2394 2126"));
 }
}
