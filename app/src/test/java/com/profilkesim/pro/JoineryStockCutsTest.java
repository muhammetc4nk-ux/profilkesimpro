package com.profilkesim.pro;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class JoineryStockCutsTest {
 @Test public void separatesColorAndCodeAndPreservesCuts(){
  Map<String,List<TemaCutBatch.Line>> lines=new LinkedHashMap<>();
  lines.put("P1",Arrays.asList(new TemaCutBatch.Line("A","Kasa",12500,2,"45°"),new TemaCutBatch.Line("B","Kanat",7000,1,"90°")));
  lines.put("P2",Collections.singletonList(new TemaCutBatch.Line("A","Kasa",9000,1,"90°")));
  lines.put("P3",Collections.singletonList(new TemaCutBatch.Line("A","Kasa",5000,1,"45°")));
  Map<String,String> colors=new LinkedHashMap<>();colors.put("P1","7016");colors.put("P2","7039");colors.put("P3","7016");
  List<JoineryStockCuts.Group> groups=JoineryStockCuts.group(lines,colors,6000,5);
  assertEquals(3,groups.size());assertEquals(3,groups.get(0).pieces.size());assertEquals(1250,groups.get(0).pieces.get(0).length);assertEquals("P3",groups.get(0).pieces.get(2).position);assertEquals("45°",groups.get(0).pieces.get(2).ends);
 }
 @Test(expected=IllegalArgumentException.class) public void rejectsFractional(){JoineryStockCuts.exactMm(12005);}
 @Test(expected=IllegalArgumentException.class) public void rejectsMissingColor(){JoineryStockCuts.group(Collections.singletonMap("P1",Collections.singletonList(new TemaCutBatch.Line("A","Kasa",12000,1,""))),Collections.emptyMap(),6000,5);}
 @Test(expected=IllegalArgumentException.class) public void rejectsMissingQuantity(){JoineryStockCuts.group(Collections.singletonMap("P1",Collections.singletonList(new TemaCutBatch.Line("A","Kasa",12000,0,""))),Collections.singletonMap("P1","7016"),6000,5);}
}
