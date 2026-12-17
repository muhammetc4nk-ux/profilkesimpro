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
}
