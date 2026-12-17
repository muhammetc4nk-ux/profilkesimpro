package com.profilkesim.pro;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class OptimizationStockUsageTest {
 @Test public void countsActualStockBarsNotCutPieces() {
  OptimizationStockUsage usage=new OptimizationStockUsage();
  usage.add("25G37","Cam Çıtası",CutPacking.pack(Arrays.asList(22030,22030,23940,23940),
    Collections.singletonList(60000),50));
  usage.add("T116F16","Kasa Profili",CutPacking.pack(Arrays.asList(24950,24950,16600),
    Collections.singletonList(50000),50));
  assertEquals(2,usage.rows.size());
  assertEquals(2,usage.rows.get(0).bars);
  assertEquals(2,usage.rows.get(1).bars);
  assertEquals(120000L,usage.rows.get(0).totalStock());
  assertEquals(100000L,usage.rows.get(1).totalStock());
  assertEquals(4,usage.totalBars);
  assertEquals("22 m",OptimizationStockUsage.metres(usage.totalStock));
 }
 @Test public void separatesMixedStockLengthsAndColors() {
  OptimizationStockUsage usage=new OptimizationStockUsage();
  usage.add("A1","Naturel",Arrays.asList(new CutPacking.Bar(50000),new CutPacking.Bar(60000),new CutPacking.Bar(50000)));
  usage.add("A1","Antrasit",Collections.singletonList(new CutPacking.Bar(50000)));
  usage.add("A2","Boş",Collections.emptyList());
  assertEquals(3,usage.rows.size());
  assertEquals(2,usage.rows.get(0).bars);
  assertEquals(60000,usage.rows.get(1).stock);
  assertEquals("Antrasit",usage.rows.get(2).name);
  assertEquals(4,usage.totalBars);
  assertEquals(210000L,usage.totalStock);
 }
 @Test public void handlesDecimalAndLargeTotalsWithoutOverflow() {
  OptimizationStockUsage usage=new OptimizationStockUsage();
  usage.add("K1","",Collections.nCopies(3000,new CutPacking.Bar(900000)));
  assertEquals(2700000000L,usage.totalStock);
  assertEquals("0,0001 m",OptimizationStockUsage.metres(1));
 }
}
