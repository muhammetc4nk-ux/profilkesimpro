package com.profilkesim.pro;
import static org.junit.Assert.*;
import org.junit.Test;
public class RemnantRulesTest {
 @Test public void inclusiveThresholdAndProfileVariantKey(){
  assertFalse(RemnantRules.eligible(4999,5000));assertTrue(RemnantRules.eligible(5000,5000));
  assertFalse(RemnantRules.eligible(14999,15000));assertTrue(RemnantRules.eligible(15000,15000));
  assertNotEquals(RemnantRules.key("Albert","Eşikli","B15082","Kasa"),RemnantRules.key("Albert","Eşiksiz","B15082","Kasa"));
  assertEquals(RemnantRules.key("Albert","Twin","B15082","Kasa"),RemnantRules.key(" ALBERT ","TWIN","b15082","Başka ad"));
  assertNotEquals(RemnantRules.key("Albert","Twin","","Kasa alt"),RemnantRules.key("Albert","Twin","","Kasa üst"));
 }
}
