package com.profilkesim.pro;

import org.junit.Test;
import static org.junit.Assert.*;

public final class OptimizationCatalogTest {
 @Test public void matchesActualCodesNotPositions() {
  assertEquals("AT64F07", OptimizationCatalog.find("Asas T64F07", "", "", "").code);
  assertEquals("AT116F16", OptimizationCatalog.find("T116F16","ASAŞ","RST116","Kasa Profili").code);
  assertEquals("AT116V02", OptimizationCatalog.find("T116V02","ASAŞ","","Kanat Profili").code);
  assertEquals("25G37", OptimizationCatalog.find("25637","Asas","RST116","Cam Çıtası").code);
  assertNull(OptimizationCatalog.find("25637","","",""));
  assertNull(OptimizationCatalog.find("003","ASAŞ","RWT64",""));
  assertNull(OptimizationCatalog.find("T64F07","Saray","RWT64",""));
  assertNull(OptimizationCatalog.find("T64F99","ASAŞ","RWT64",""));
 }
 @Test public void keepsPositionsAndUsesActualDocumentSequence() {
  assertEquals("003", OptimizationCatalog.position("Poz 003",true));
  assertEquals("004", OptimizationCatalog.position("4",true));
  assertEquals("", OptimizationCatalog.position("",true));
  assertEquals("", OptimizationCatalog.position("Fotoğraf 1",true));
  assertEquals("Özel Poz", OptimizationCatalog.position("Özel Poz",false));
  assertTrue(OptimizationCatalog.previousPage("000348",3,4,"000348",2,4));
  assertTrue(OptimizationCatalog.previousPage("0000000348",3,-1,"000348",2,4));
  assertFalse(OptimizationCatalog.previousPage("000348",3,4,"000348",2,5));
  assertFalse(OptimizationCatalog.previousPage("000348",3,4,"000349",2,4));
  assertFalse(OptimizationCatalog.previousPage("000348",3,4,"000348",1,4));
  assertFalse(OptimizationCatalog.previousPage("",3,4,"",2,4));
 }
}
