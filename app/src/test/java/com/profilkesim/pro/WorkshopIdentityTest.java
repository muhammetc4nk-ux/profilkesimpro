package com.profilkesim.pro;

import static org.junit.Assert.*;

import org.junit.Test;

public final class WorkshopIdentityTest {
 @Test public void albertGateAcceptsOnlyTheRequestedPassword() {
  String fixture = "test-fixture-only";
  String verifier = "144683cbcb0161d1a3ce57eaed505ea35c4e56a163694fbd5d7507d484d45688";
  assertTrue(AlbertDealerAccess.accepts(fixture, verifier));
  assertFalse(AlbertDealerAccess.accepts("different fixture", verifier));
  assertFalse(AlbertDealerAccess.accepts(fixture, ""));
  assertFalse(AlbertDealerAccess.accepts(fixture, "invalid"));
 }

 @Test public void networkTimeAdvancesMonotonicallyAndReturnsToThePhoneTimeOffline() {
  long server = 1_795_816_800_000L;
  long local = server + 60_000L;
  WorkshopClock.Reading online = WorkshopClock.select(true, server, 1400, 6100, local);
  assertTrue(online.online);
  assertEquals(server + 4700, online.millis);
  WorkshopClock.Reading offline = WorkshopClock.select(false, server, 1400, 6100, local);
  assertFalse(offline.online);
  assertEquals(local, offline.millis);
  assertEquals(local, WorkshopClock.select(true, server, 1400, 800_000, local).millis);
 }
}
