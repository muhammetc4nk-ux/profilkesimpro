package com.profilkesim.pro;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

public class TemaCatalogTest {
 @Test public void everySeriesOffersItsSkirtOnceAsAFrame() {
  for (TemaCatalog.Series series : TemaCatalog.Series.values()) {
   TemaCatalog.Profile skirt = series.skirt();
   int matches = 0;
   for (TemaCatalog.Profile frame : series.frames) {
    if (frame.code.equals(skirt.code)) {
     assertSame(series.name(), skirt, frame);
     matches++;
    }
   }
   assertEquals(series.name(), 1, matches);
   assertSame(series.name(), skirt, series.find(skirt.code));
  }
 }

 @Test public void dedicatedManufacturingFoldersKeepAllOriginalBrandsSeparate() {
  TemaCatalog.Series[] aldox = MainActivity.joineryDrawingChoices("aldox");
  TemaCatalog.Series[] c60 = MainActivity.joineryDrawingChoices("c60");
  assertEquals(4, aldox.length);
  assertEquals(4, c60.length);
  for (TemaCatalog.Series brand : aldox)
   assertSame(TemaCatalog.Series.ALDOKS, MainActivity.joineryManufacturingFamily(brand));
  for (TemaCatalog.Series brand : c60)
   assertSame(TemaCatalog.Series.C60, MainActivity.joineryManufacturingFamily(brand));
  assertEquals(null, MainActivity.joineryManufacturingFamily(TemaCatalog.Series.ZENDOW70));
 }

 @Test public void savedFrameIndicesStillSelectTheOriginalProfiles() {
  assertEquals("T.3106", TemaCatalog.Series.C60.frames[4].code);
  assertEquals("T.3011", TemaCatalog.Series.ALDOKS.frames[4].code);
  assertEquals("A003292", TemaCatalog.Series.ASAS_ALDOKS.frames[3].code);
  assertEquals("RW60 F 05", TemaCatalog.Series.ASAS_RW60.frames[4].code);
  assertEquals("C60 012-15", TemaCatalog.Series.ASISTAL_C60.frames[4].code);
  assertEquals("AL45-061-12", TemaCatalog.Series.ASISTAL_AL45.frames[5].code);
  assertEquals("20165", TemaCatalog.Series.SARAY_C60.frames[5].code);
  assertEquals("1622", TemaCatalog.Series.SARAY_ALDOKS.frames[8].code);
 }
}
