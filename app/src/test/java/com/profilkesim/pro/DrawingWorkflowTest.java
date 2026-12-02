package com.profilkesim.pro;

import static org.junit.Assert.*;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class DrawingWorkflowTest {
 @Test public void dxfRoundTripKeepsRecordAxisAndSashCell() throws Exception {
  TemaJoinery.Order order=order();
  TemaJoinery.Plan plan=TemaJoinery.calculate(order);
  ProductionSheet sheet=ProductionSheets.joinery("test","P1","ALDOX",order,plan,60000,50);
  DrawingDxf dxf=DrawingDxf.read(new StringReader(new String(ProductionFiles.dxf(sheet.geometry),StandardCharsets.US_ASCII)));
  assertEquals(1,dxf.mmPerUnit,0.001);
  DrawingDimensions shape=dxf.model("KASA","KAYIT_EKSEN","KANAT",order.width,order.height);
  assertEquals(1,shape.sketch.records.size());
  assertEquals(500000,shape.sketch.records.get(0)[0],200);
  assertEquals(1,shape.sketch.panels.size());
  assertTrue(shape.sketch.panels.get(0).x<500000);
 }

 @Test public void canReadClosedPolylineAndRespectsDxfUnits() throws Exception {
  String dxf="0\nSECTION\n2\nHEADER\n9\n$INSUNITS\n70\n5\n0\nENDSEC\n"
   +"0\nSECTION\n2\nENTITIES\n0\nLWPOLYLINE\n8\nCASA\n70\n1\n10\n0\n20\n0\n"
   +"10\n100\n20\n0\n10\n100\n20\n150\n10\n0\n20\n150\n0\nENDSEC\n0\nEOF\n";
  DrawingDxf parsed=DrawingDxf.read(new StringReader(dxf));
  assertEquals(10,parsed.mmPerUnit,0.001);
  assertEquals(4,parsed.lines.size());
  assertEquals(10000,parsed.model("CASA",DrawingDxf.IGNORE,DrawingDxf.IGNORE,10000,15000).width);
 }

 @Test public void profileMarksLinkToTheirActualCutIncludingSashAdjustments() {
  TemaJoinery.Order order=order();
  order.aldoksDrawing=true;
  TemaJoinery.Plan plan=TemaJoinery.calculate(order);
  assertFalse(plan.profileMarks.isEmpty());
  for(TemaJoinery.ProfileMark mark:plan.profileMarks) {
   assertNotNull(mark.cut);
   assertEquals(mark.code,mark.cut.code);
   assertTrue(plan.cuts.contains(mark.cut));
  }
  assertTrue(plan.profileMarks.stream().anyMatch(m->m.role==TemaJoinery.ProfileRole.SASH&&m.cut.length!=m.length));
 }

 @Test public void movingRecordPreservesConnectedEndpointsAndCustomCutAngles() {
  int scale=1000000,old=500000,next=600000;
  Map<String,Integer> profiles=new LinkedHashMap<>();
  profiles.put("v"+old,2);
  profiles.put("a:v:"+old+":0:"+scale+":0",45);
  profiles.put("a:h:400000:0:"+old+":1",70);
  List<int[]> local=Collections.singletonList(new int[]{0,400000,old,400000,2});
  TemaOpeningResize.Drawing original=new TemaOpeningResize.Drawing(22000,18000,scale,
   Collections.singleton(old),Collections.emptySet(),local,profiles);
  TemaLayout.Section section=new TemaLayout.Section("T",400);
  TemaLayout.Frame frame=new TemaLayout.Frame(section,section,section,section);
  TemaOpeningResize.Drawing moved=TemaOpeningResize.drag(original,new int[]{old,0,old,scale,2},next,2,draw->{
   List<TemaLayout.Record> records=new ArrayList<>();
   for(int[] coords:draw.records(2))records.add(new TemaLayout.Record(coords[0],coords[1],coords[2],coords[3],section));
   return new TemaLayout(draw.width,draw.height,frame,draw.scale,draw.cells(),records,Collections.emptySet());
  });
  assertTrue(moved.columns.contains(next));
  assertEquals(next,moved.local.get(0)[2]);
  assertEquals(Integer.valueOf(45),moved.profiles.get("a:v:"+next+":0:"+scale+":0"));
  assertEquals(Integer.valueOf(70),moved.profiles.get("a:h:400000:0:"+next+":1"));
  assertTrue(original.columns.contains(old));
 }

 @Test public void photoEvidenceMatchesTheActualNumberAndUnit() {
  assertTrue(DrawingMeasureSource.matches("Dış en 1.840 mm",18400));
  assertTrue(DrawingMeasureSource.matches("yüks. 1,84 m",18400));
  assertFalse(DrawingMeasureSource.matches("Dış en 1840 cm",18400));
  assertFalse(DrawingMeasureSource.matches("P1840",18400));
  assertFalse(DrawingMeasureSource.matches("18400 mm",18400));
 }

 private TemaJoinery.Order order() {
  TemaJoinery.Order o=new TemaJoinery.Order();
  o.width=22000;o.height=16000;o.quantity=1;
  o.frameCode="T.3004";o.frameFace=425;
  o.mullionCode="T.3006";o.mullionFace=600;
  o.sashCode="T.3002";o.sashFace=590;
  o.vertical=1;o.openingSashes=Collections.singleton(1);
  return o;
 }
}
