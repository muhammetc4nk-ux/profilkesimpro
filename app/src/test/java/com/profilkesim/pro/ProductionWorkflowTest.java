package com.profilkesim.pro;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProductionWorkflowTest {
 @Test public void revisionSeparatesReusablePartsFromNewCutsAndGlass() {
  ProductionSheet old = new ProductionSheet("id", "P1", "ALDOX", 22000, 15000, 60000, 50);
  ProductionSheet now = new ProductionSheet("id", "P1", "ALDOX", 23000, 15000, 60000, 50);
  old.add("T.3001", "Kasa", "Üst", "45°/45°", "Beyaz", 22000, 2, 60000);
  now.add("T.3001", "Kasa", "Üst", "45°/45°", "Beyaz", 23000, 2, 60000);
  old.add("T.3002", "Dikey", "Yan", "45°/45°", "Beyaz", 15000, 2, 60000);
  now.add("T.3002", "Dikey", "Yan", "45°/45°", "Beyaz", 15000, 2, 60000);
  old.glass("Cam 1", 20000, 14000, 1);
  now.glass("Cam 1", 21000, 14000, 1);
  List<String[]> rows = ProductionSheet.compare(old, now);
  assertTrue(rows.stream().anyMatch(r -> r[0].equals("Yeni cam") && r[1].contains("2100")));
  assertTrue(rows.stream().anyMatch(r -> r[0].equals("Yeniden değerlendirilebilir") && r[1].contains("Dikey")));
  assertTrue(rows.stream().anyMatch(r -> r[0].equals("Ölçüsü veya açısı değişti") && r[1].contains("2200")));
  assertFalse(rows.stream().anyMatch(r -> r[0].equals("Yeniden değerlendirilebilir") && r[1].contains("Kasa")));
 }

 @Test public void orderDoesNotMixProfileColorsAndCheckIncludesSawKerf() {
  ProductionSheet a = new ProductionSheet("id1", "P1", "ALDOX", 22000, 15000, 60000, 50);
  ProductionSheet b = new ProductionSheet("id2", "P2", "ALDOX", 23000, 15000, 60000, 50);
  a.add("T.3001", "Kasa", "Üst", "45°/45°", "Beyaz", 20000, 1, 60000);
  b.add("T.3001", "Kasa", "Üst", "45°/45°", "Siyah", 20000, 1, 60000);
  assertEquals(3, ProductionSheets.orderRows(Arrays.asList(a, b)).size());
  assertEquals(3, ProductionSheets.stockRows(Arrays.asList(a, b)).size());
  assertTrue(a.check().isEmpty());
  a.add("T.3001", "Kasa", "Alt", "45°/45°", "Beyaz", 59999, 1, 60000);
  assertTrue(a.check().stream().anyMatch(issue -> issue.contains("stoğa sığmıyor")));
 }
}
