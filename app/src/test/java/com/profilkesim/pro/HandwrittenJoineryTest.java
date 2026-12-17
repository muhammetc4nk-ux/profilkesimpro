package com.profilkesim.pro;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class HandwrittenJoineryTest {
 @Test public void p7TransomAndKanatSurviveImport(){
  List<int[]> records=Collections.singletonList(new int[]{0,180000,1000000,180000});
  List<int[]> ordered=TemaRecordPlacement.orderScannedSegments(records,1000000,0);
  List<int[]> bays=TemaRecordPlacement.bays(Collections.emptySortedSet(),Collections.emptySortedSet(),ordered,1000000);
  assertEquals(2,bays.size());
  List<DrawingDimensions.Panel> panels=Arrays.asList(new DrawingDimensions.Panel(500000,90000,"fixed"),new DrawingDimensions.Panel(500000,600000,"left"));
  Set<Integer> openings=new HashSet<>(),left=new HashSet<>(),empty=new HashSet<>();
  TemaWorkshop.applyScannedPanels(bays,panels,openings,left,empty);
  assertEquals(Collections.singleton(2),openings);assertEquals(openings,left);
 }
 @Test public void p10FourBaysRetainThirdSash(){
  List<int[]> records=Arrays.asList(new int[]{270000,0,270000,1000000},new int[]{640000,0,640000,1000000},new int[]{820000,0,820000,1000000});
  List<int[]> bays=TemaRecordPlacement.bays(Collections.emptySortedSet(),Collections.emptySortedSet(),TemaRecordPlacement.orderScannedSegments(records,1000000,0),1000000);
  assertEquals(4,bays.size());
  List<DrawingDimensions.Panel> panels=Collections.singletonList(new DrawingDimensions.Panel(730000,500000,"right"));
  Set<Integer> openings=new HashSet<>(),left=new HashSet<>(),empty=new HashSet<>();
  TemaWorkshop.applyScannedPanels(bays,panels,openings,left,empty);
  assertEquals(Collections.singleton(3),openings);assertTrue(left.isEmpty());
 }
 @Test public void unreadableDirectionIsNotFixed(){
  assertEquals("opening_unknown",TemaWorkshop.scanBayKind(new int[]{0,0,1000000,1000000},Collections.singletonList(new DrawingDimensions.Panel(500000,500000,"opening_unknown"))));
 }
 @Test public void handwrittenMetadataSurvivesSizeConfirmation(){
  DrawingDimensions d=new DrawingDimensions(-1,-1).withReading("89,5","244","P7",2).withOuterSize(8950,24400).withSketch(new DrawingDimensions.Sketch(1,Collections.emptyList(),Collections.emptyList()));
  assertEquals("P7",d.position);assertEquals(2,d.quantity);assertEquals("89,5",d.rawWidth);assertEquals(8950,d.width);
 }
}
