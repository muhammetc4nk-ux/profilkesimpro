package com.profilkesim.pro;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LogikalHeadersTest {
 private CutSheet.Word word(String value, int x, int y, int width, float confidence) {
  return new CutSheet.Word(value, new CutSheet.Bounds(x,y,x+width,y+12),confidence);
 }
 @Test public void onlyActualHeadingCodesAreIndependentEvidence() {
  List<LogikalHeaders.Header> headers = LogikalHeaders.read(Arrays.asList(
   word("Asaş", 40, 200, 30, .98f), word("T116FO3", 78, 201, 65,.94f),
   word("003", 80, 235, 25,.99f), word("Asas", 40, 300, 30,.92f),
   word("TI16F16", 78, 302, 65,.95f), word("AsasT116V02",40,480,100,.98f),
   word("Asas",40,650,30,.91f), word("T64F07",78,650,65,.96f)),1000);
  assertEquals(4,headers.size());
  assertEquals("T116F03",LogikalHeaders.near(headers,200));
  assertEquals("T116F16",LogikalHeaders.near(headers,300));
  assertEquals("T116V02",LogikalHeaders.intervening(headers,300,550));
  assertEquals("",LogikalHeaders.near(headers,235));
  assertTrue(LogikalHeaders.sameCode("AT116F16","Asas T116F16"));
  assertFalse(LogikalHeaders.sameCode("T116F16","T116V02"));
 }
 @Test public void namesCannotCrossCatalogProfileKinds() {
  assertTrue(OptimizationCatalog.sameProfileKind("Kasa Profili","Tek raylı kasa profili"));
  assertFalse(OptimizationCatalog.sameProfileKind("Kanat Profili","Tek raylı kasa profili"));
  assertFalse(OptimizationCatalog.sameProfileKind("Kenet Profili","Cam Çıtası"));
 }
}
