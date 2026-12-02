package com.profilkesim.pro;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class WorkshopIntelligenceTest {
 @Test public void preservesSpokenTurkishMillimetresAnglesAndMissingValues() {
  SurveySpeech speech = SurveySpeech.read("Sol duvar 1.240, ön cephe 3.680 mm, sağ köşe 45 derece, yükseklik 2,1 metre");
  assertArrayEquals(new String[]{"1240","3680",null},speech.sides);
  assertEquals("2100",speech.height);
  assertEquals("45",speech.angles[2]);
 }

 @Test public void packsOrdersTogetherAndKeepsEqualLengthCutLabels() {
  Map<String,List<ProductionSheet>> orders = new LinkedHashMap<>();
  orders.put("İş A",Collections.singletonList(position("A","Antrasit",29000,"45°")));
  orders.put("İş B",Collections.singletonList(position("B","Antrasit",29000,"90°")));
  ProductionSheets.Batch batch = ProductionSheets.combine(orders);
  assertEquals(2,batch.separateBars);
  assertEquals(1,batch.combinedBars);
  assertEquals(1900,batch.combinedWaste);
  assertEquals(100,batch.saw);
  assertEquals(Arrays.asList("İş A","İş B"),Arrays.asList(batch.labels.get(1)[7],batch.labels.get(2)[7]));
  assertEquals(Arrays.asList("45°","90°"),Arrays.asList(batch.labels.get(1)[11],batch.labels.get(2)[11]));
 }

 @Test public void neverMixesUnknownOrDifferentColors() {
  Map<String,List<ProductionSheet>> orders = new LinkedHashMap<>();
  orders.put("İş A",Arrays.asList(position("A","",29000,"45°"),position("B","Naturel",29000,"45°")));
  orders.put("İş B",Arrays.asList(position("A","",29000,"45°"),position("C","Antrasit",29000,"90°")));
  assertEquals(4,ProductionSheets.combine(orders).combinedBars);
 }

 @Test public void catalogComparisonPreservesSourceAndRejectsConflictingCodes() {
  CatalogComparison.Row row = CatalogComparison.read("T.3004 | Dış kasa | 42,5 mm | Sayfa 12").get("T.3004");
  assertEquals(425,row.pay);
  assertEquals("Sayfa 12",row.source);
  try {
   CatalogComparison.read("T.3004 | Dış kasa | 42\nT.3004 | Dış kasa | 43");
   fail("Conflicting profile rows must be reviewed");
  } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("T.3004")); }
 }

 private ProductionSheet position(String key,String color,int length,String end) {
  ProductionSheet sheet = new ProductionSheet(key,key,"Aldox",20000,20000,60000,50);
  sheet.add("T.3004","Kasa",key,end,color,length,1,60000);
  return sheet;
 }
}
