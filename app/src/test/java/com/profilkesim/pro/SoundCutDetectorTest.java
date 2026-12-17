package com.profilkesim.pro;
import org.junit.Test;
import static org.junit.Assert.*;
public class SoundCutDetectorTest {
 @Test public void ignoresBriefNoiseAndWaitsForQuietBeforeEnd(){
  SoundCutDetector d=new SoundCutDetector(-30);
  assertEquals(SoundCutDetector.Event.NONE,d.sample(-20));
  assertEquals(SoundCutDetector.Event.NONE,d.sample(-20));
  assertEquals(SoundCutDetector.Event.NONE,d.sample(-45));
  assertEquals(SoundCutDetector.Event.NONE,d.sample(-20));
  assertEquals(SoundCutDetector.Event.NONE,d.sample(-20));
  assertEquals(SoundCutDetector.Event.START,d.sample(-20));
  assertTrue(d.active());
  for(int i=0;i<7;i++)assertEquals(SoundCutDetector.Event.NONE,d.sample(-45));
  assertEquals(SoundCutDetector.Event.END,d.sample(-45));assertFalse(d.active());
 }
 @Test public void validCalibrationUsesMiddleThreshold(){assertEquals(-29,SoundCutDetector.threshold(-40,-20),0.01);}
 @Test(expected=IllegalArgumentException.class) public void rejectsIndistinguishableSound(){SoundCutDetector.threshold(-35,-30);}
 @Test public void silenceFinite(){assertEquals(-90,SoundCutDetector.db(new short[1600],1600),0.01);}
}
