package com.profilkesim.pro;

import org.junit.Test;
import static org.junit.Assert.*;

public class UsageGuideTest {
 @Test public void directsTurkishQuestionsToTheirWorkspaces() {
  assertEquals(UsageGuide.Topic.EXPORT, UsageGuide.find("Fotoğraftan toplu PDF nasıl alırım?").get(0));
  assertEquals(UsageGuide.Topic.GEMINI, UsageGuide.find("Gemini ile listeyi nasıl kırparım?").get(0));
  assertEquals(UsageGuide.Topic.ALBERT, UsageGuide.find("Tam Balkon fitil hesabı nerede?").get(0));
  assertEquals(UsageGuide.Topic.ACCESS, UsageGuide.find("Yöneticiden giriş yetkisi nasıl alınır?").get(0));
  assertEquals(UsageGuide.Topic.GLASS, UsageGuide.find("cam m²").get(0));
 }

 @Test public void unrelatedQuestionHasNoInventedAnswer() {
  assertTrue(UsageGuide.find("bugün yağmur yağar mı").isEmpty());
 }
}
