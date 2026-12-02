package com.profilkesim.pro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class LooseCutLengthsTest {
 @Test public void acceptsStandaloneHandwrittenLengthsWithMixedDecimalSeparators() {
  List<LooseCutLengths.Entry> rows = LooseCutLengths.read("224 , 5 m m\r\n284.4mm\n243 mm\n652.3 mm");
  assertEquals(4, rows.size());
  assertEquals(2245, rows.get(0).length);
  assertEquals(2844, rows.get(1).length);
  assertEquals(2430, rows.get(2).length);
  assertEquals(6523, rows.get(3).length);
  assertEquals(-1, rows.get(0).quantity);
 }

 @Test public void distinguishesAnExplicitCountFromAWidthTimesHeight() {
  List<LooseCutLengths.Entry> rows = LooseCutLengths.read("3 adet 224,5 mm\n284,4 mm | 2 adet\n652.3 mm × 4\n120 x 80 mm");
  assertEquals(3, rows.size());
  assertEquals(2245, rows.get(0).length);
  assertEquals(3, rows.get(0).quantity);
  assertEquals(2844, rows.get(1).length);
  assertEquals(2, rows.get(1).quantity);
  assertEquals(6523, rows.get(2).length);
  assertEquals(4, rows.get(2).quantity);
 }

 @Test public void keepsExplicitUnitsAndQuantitiesAndAvoidsGuessingDimensions() {
  List<LooseCutLengths.Entry> rows = LooseCutLengths.read("65,23 cm ×2 adet\n0.243 m 3 adet\n0.2 mm");
  assertEquals(3, rows.size());
  assertEquals(6523, rows.get(0).length);
  assertEquals(2, rows.get(0).quantity);
  assertEquals(2430, rows.get(1).length);
  assertEquals(3, rows.get(1).quantity);
  assertTrue(LooseCutLengths.read("224,5\nEn 220 mm\n120 x 80 mm\n25.002 mm").isEmpty());
 }
}
