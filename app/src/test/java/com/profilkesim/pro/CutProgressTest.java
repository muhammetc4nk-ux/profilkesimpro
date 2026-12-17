package com.profilkesim.pro;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class CutProgressTest {
 @Test public void matchingPiecesAcrossBarsOnlyCompleteAfterAllCuts(){
  CutProgress progress=new CutProgress();
  CutProgress.Row one=progress.add(3,Arrays.asList("profile","1200","003","0/0"));
  CutProgress.Row two=progress.add(5,Arrays.asList("profile","1200","003","0/0"));
  CutProgress.Row another=progress.add(2,Arrays.asList("profile","1200","004","0/0"));
  progress.change(one,3);progress.change(two,4);
  assertEquals(8,progress.groupTotal(one));assertEquals(7,progress.groupDone(one));
  assertEquals(0,progress.groupDone(another));assertEquals(10,progress.total());
  progress.change(two,5);assertEquals(8,progress.groupDone(one));assertEquals(8,progress.done());
  progress.change(two,4);assertEquals(7,progress.groupDone(one));
 }
 @Test public void restoresCountsAndClampsUpdates(){
  CutProgress progress=new CutProgress();
  CutProgress.Row row=progress.add(5,Arrays.asList("a","500","1","0/0"));
  progress.change(row,100);assertEquals(5,progress.done());
  progress.change(row,-3);assertEquals(0,progress.done());
  progress.change(row,3);String state=progress.state();
  CutProgress reopened=new CutProgress();reopened.add(5,Arrays.asList("a","500","1","0/0"));
  reopened.restore(state);assertEquals(3,reopened.done());
  reopened.restore("99");assertEquals(3,reopened.done());
 }
 @Test public void identicalPiecesKeepTheirExactBarPositions(){
  CutProgress progress=new CutProgress();
  java.util.List<String> a=Arrays.asList("profile","1200","003","0/0"), b=Arrays.asList("profile","800","004","0/0");
  CutProgress.Row first=progress.add(2,a),second=progress.add(1,b);
  java.util.List<CutProgress.Segment> segments=CutProgress.segments(Arrays.asList(first,second),Arrays.asList(a,b,a));
  progress.toggle(segments.get(2));
  assertFalse(segments.get(0).marked());assertFalse(segments.get(1).marked());assertTrue(segments.get(2).marked());assertEquals(1,progress.done());
  String state=progress.state();assertEquals("s1,0",state);
  CutProgress restored=new CutProgress();CutProgress.Row r1=restored.add(2,a),r2=restored.add(1,b);
  java.util.List<CutProgress.Segment> again=CutProgress.segments(Arrays.asList(r1,r2),Arrays.asList(a,b,a));restored.restore(state);
  assertTrue(again.get(2).marked());assertFalse(again.get(0).marked());
  restored.change(r1,2);assertTrue(again.get(0).marked());assertTrue(again.get(2).marked());
  restored.toggle(again.get(0));assertTrue(again.get(2).marked());assertFalse(again.get(0).marked());assertEquals(1,restored.done());
  restored.restore("1,1");assertTrue(again.get(0).marked());assertTrue(again.get(1).marked());assertFalse(again.get(2).marked());
  restored.restore("s5,0");assertEquals(2,restored.done());
 }
}
