package com.profilkesim.pro;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class ProfileIdentityTest {
 private PieceInventory item(String brand,String system,String name,String code,boolean cut){
  return new PieceInventory(code,"7016",20500,1,"id-"+system+"-"+code,cut,brand,system,name,"A3","P0001");
 }
 private PaintCutPlan.Group group(String system){
  PaintCutPlan.Group g=new PaintCutPlan.Group("B15082","Kasa alt profili","ALBERT GENAU",system,70000);
  g.profileName="Kasa alt profili";g.pieces.add(new PaintCutPlan.Piece("poz",20000));return g;
 }
 @Test public void unknownStockRequiresNameAndNeverAutoMatches(){
  assertEquals(ProfileIdentity.UNKNOWN,ProfileIdentity.code("","Kasa alt profili"));
  try{ProfileIdentity.code("","");fail();}catch(IllegalArgumentException expected){}
  PieceInventory p=item("Albert Genau","Eşiksiz","Kasa alt",ProfileIdentity.UNKNOWN,false);
  PaintCutPlan.Group g=group("EŞIKSIZ");
  assertFalse(PaintCutPlan.matches(g,p.brand,p.system,p.profile));
  assertTrue(PaintCutPlan.proposeReuse(Collections.singletonList(g),Collections.singletonList(p)).isEmpty());
  assertEquals(1,ProfileIdentity.candidates(Collections.singletonList(g),Collections.singletonList(p)).size());
  PieceInventory verified=ProfileIdentity.confirmed(p,"B15082");
  assertEquals(p.id,verified.id);assertEquals(p.number,verified.number);assertEquals(p.length,verified.length);
  assertEquals(1,PaintCutPlan.proposeReuse(Collections.singletonList(g),Collections.singletonList(verified)).size());
 }
 @Test public void systemAndBrandMustMatchAndCutExcluded(){
  PaintCutPlan.Group g=group("EŞIKSIZ");
  assertTrue(ProfileIdentity.candidates(Collections.singletonList(g),Arrays.asList(
    item("Albert Genau","Eşikli","Kasa alt",ProfileIdentity.UNKNOWN,false),
    item("Başka marka","Eşiksiz","Kasa alt",ProfileIdentity.UNKNOWN,false),
    item("Albert Genau","Eşiksiz","Kasa alt",ProfileIdentity.UNKNOWN,true))).isEmpty());
 }
 @Test public void bulkAndCsvWorkWithoutCode(){
  List<PieceInventory> lot=StockEntryParser.parse("Albert Genau","Eşiksiz","","Kasa alt","7016","A3","2450 x 2",true);
  assertEquals(2,lot.size());assertEquals(ProfileIdentity.UNKNOWN,lot.get(0).profile);
  List<PieceInventory> csv=StockEntryParser.table("Albert Genau;Eşiksiz;;Kasa alt;7016;2450;1;A3",true);
  assertEquals(ProfileIdentity.UNKNOWN,csv.get(0).profile);assertEquals("Kasa alt",csv.get(0).name);
 }
}
