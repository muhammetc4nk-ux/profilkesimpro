package com.profilkesim.pro;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ProfileScanDetailsTest {
 @Test public void codeIsNotAName() {
  assertEquals("", ProfileScanDetails.name("001", "001"));
  assertEquals("", ProfileScanDetails.name("A-123", "a123"));
  assertEquals("", ProfileScanDetails.name("001", "1485"));
  assertEquals("İç kanat profili", ProfileScanDetails.name("001", "İç kanat profili"));
  assertEquals("İç kanat profili\nKod: 001", ProfileScanDetails.title("001", "İç kanat profili"));
 }
 @Test public void cropAddsMarginWithoutLeavingImage() {
  assertArrayEquals(new int[]{0,0,216,216}, ProfileScanDetails.cropBounds(new int[]{0,0,100,100}, 2000, 2000, true));
  assertNotNull(ProfileScanDetails.cropBounds(new int[]{120,250,500,390}, 1200, 800,true));
  assertNull(ProfileScanDetails.cropBounds(new int[]{0,0,1000,1000}, 1200, 800,true));
  assertNull(ProfileScanDetails.cropBounds(new int[]{100,300,90,500}, 1200, 800,true));
 }
}
