package com.profilkesim.pro;

import static org.junit.Assert.*;
import org.junit.Test;

public class UiAuditRulesTest {
 @Test public void productionControlsAreScopedToTheCorrectNativeScreen() {
  assertTrue(UiAuditRules.belongs(UiAuditRules.SLIDE_FORM,"slide.width"));
  assertTrue(UiAuditRules.belongs(UiAuditRules.SLIDE_FORM,"slide.scan.apply"));
  assertFalse(UiAuditRules.belongs(UiAuditRules.PVC,"slide.scan.apply"));
  assertFalse(UiAuditRules.belongs(UiAuditRules.SLIDE_FORM,"pvc.drawing"));
  assertFalse(UiAuditRules.belongs(UiAuditRules.PDF,"slide.pdf"));
  assertTrue(UiAuditRules.belongs(UiAuditRules.PDF,"pdf.download"));
 }

 @Test public void reportVocabularyDoesNotAcceptNamesOrInputValues() {
  assertFalse(UiAuditRules.knownRoute("Sürme İmalat · Müşteri P03"));
  assertFalse(UiAuditRules.knownEvent("2656"));
  assertFalse(UiAuditRules.knownControl("test@example.com"));
  assertFalse(UiAuditRules.knownControl("albert.password"));
  assertTrue(UiAuditRules.knownEvent("scan_ready"));
  assertTrue(UiAuditRules.knownControl("audit.report"));
 }

 @Test public void routesHaveUniqueRequiredControls() {
  for(String screen:new String[]{UiAuditRules.HOME,UiAuditRules.BALCONY,UiAuditRules.ALBERT,
   UiAuditRules.SLIDE_FOLDER,UiAuditRules.SLIDE_FORM,UiAuditRules.SLIDE_RESULT,UiAuditRules.PDF,
   UiAuditRules.PVC,UiAuditRules.THERMAL,UiAuditRules.WORKSHOP,UiAuditRules.WORKSPACE}) {
   assertFalse(UiAuditRules.required(screen).isEmpty());
   assertEquals(UiAuditRules.required(screen).size(),new java.util.HashSet<>(UiAuditRules.required(screen)).size());
   for(String control:UiAuditRules.required(screen))assertTrue(UiAuditRules.knownControl(control));
  }
 }
}
