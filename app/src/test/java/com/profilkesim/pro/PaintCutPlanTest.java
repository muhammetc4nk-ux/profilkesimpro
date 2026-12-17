package com.profilkesim.pro;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class PaintCutPlanTest {
 private PieceInventory typed(String code,String color,int length,int quantity){return new PieceInventory(code,color,length,quantity,java.util.UUID.randomUUID().toString(),false,"Albert Genau","SlideMaster Twin","Profil");}
 private PaintCutPlan.Order order(String customer,String color,String code,int net,int qty) {
  PaintCutPlan.Order o=new PaintCutPlan.Order();
  o.customer=customer; o.color=color; o.brand="Albert Genau"; o.system="SlideMaster Twin";
  o.rows.add(new PaintCutPlan.Row(code,"Profil",net,qty,60000));
  return o;
 }
 @Test public void sampleSheetAllowanceAppliedOnceAndStockIncludesSaw() {
  PaintCutPlan.Order o=order("AKDENİZ CAM 1","7039","B15082",32870,2);
  o.rows.add(new PaintCutPlan.Row("B15083","Yan dikme",22700,2,60000));
  o.rows.add(new PaintCutPlan.Row("B15085","Kanat",7870,8,60000));
  o.rows.add(new PaintCutPlan.Row("B15086","Çektirme",22120,6,60000));
  o.rows.add(new PaintCutPlan.Row("B15087","Kilit karşılık",22480,2,60000));
  o.rows.add(new PaintCutPlan.Row("B15099","Ara dikme",22120,2,60000));
  List<PaintCutPlan.Group> groups=PaintCutPlan.combine(Collections.singletonList(o),true);
  assertEquals(6,groups.size());
  assertEquals(33370,groups.get(0).pieces.get(0).cut);
  assertEquals(8370,groups.get(2).pieces.get(0).cut);
  assertEquals(32870,o.rows.get(0).net);
  assertEquals(33370,PaintCutPlan.combine(Collections.singletonList(o),true).get(0).pieces.get(0).cut);
  int total=0;
  for(PaintCutPlan.Group group:groups) {
   List<Integer> cuts=new ArrayList<>();
   for(PaintCutPlan.Piece p:group.pieces) { cuts.add(p.cut); total++; assertTrue(p.label.contains("AKDENİZ CAM 1")); assertTrue(p.label.contains("7039")); }
   for(CutPacking.Bar b:CutPacking.pack(cuts,Collections.singletonList(group.stock),PaintCutPlan.KERF)) {
    int sum=0; for(int p:b.pieces) sum+=p+50;
    assertEquals(sum,b.used); assertTrue(b.remaining()>=0);
   }
  }
  assertEquals(22,total);
 }
 @Test public void sameRawStockCanMixCustomersAndColorsButNeverDifferentCodesOrBrands() {
  PaintCutPlan.Order a=order("A","7039","B15082",24000,1), b=order("B","7016","B15082",24000,1);

  List<PaintCutPlan.Group> mixed=PaintCutPlan.combine(Arrays.asList(a,b),true);
  assertEquals(1,mixed.size()); assertEquals(2,mixed.get(0).pieces.size());
  assertTrue(mixed.get(0).pieces.get(0).label.contains("A ·"));
  assertTrue(mixed.get(0).pieces.get(1).label.contains("7016"));
  assertEquals(2,PaintCutPlan.combine(Arrays.asList(a,b),false).size());
  b.system="SlideMaster Flat Twin (eşiksiz)"; assertEquals(2,PaintCutPlan.combine(Arrays.asList(a,b),true).size()); b.system=a.system;
  b.rows.get(0).code="B15083"; assertEquals(2,PaintCutPlan.combine(Arrays.asList(a,b),true).size());
  b.rows.get(0).code="B15082"; b.brand="Başka marka"; assertEquals(2,PaintCutPlan.combine(Arrays.asList(a,b),true).size());
  b.included=false; assertEquals(1,PaintCutPlan.combine(Arrays.asList(a,b),true).get(0).pieces.size());
 }
 @Test(expected=IllegalArgumentException.class) public void rejectsCutThatFitsOnlyWithoutAllowance() {
  PaintCutPlan.combine(Collections.singletonList(order("A","7039","B15082",59500,1)),true);
 }
 @Test public void existingStockIsUsedFirstAndNoteAndLabelsRemain() {
  PaintCutPlan.Order o=order("A","7039","B15082",20000,3);
  PaintCutPlan.Stock s=new PaintCutPlan.Stock("Albert Genau","SlideMaster Twin","B15082","Profil",42000,1,"Raf 3");
  List<PaintCutPlan.Allocation> plan=PaintCutPlan.allocate(PaintCutPlan.combine(Collections.singletonList(o),true),Collections.singletonList(s));
  assertEquals(2,plan.size());
  assertEquals(s,plan.get(0).stock);
  assertEquals(1,plan.get(0).bars.size());
  assertEquals(41100,plan.get(0).bars.get(0).used);
  assertEquals(900,plan.get(0).bars.get(0).remaining());
  assertEquals("Raf 3",plan.get(0).stock.note);
  assertEquals(2,plan.get(0).pieces.size());
  assertTrue(plan.get(0).pieces.get(0).label.contains("7039"));
  assertNull(plan.get(1).stock);
  assertEquals(1,plan.get(1).pieces.size());
 }
 @Test public void finiteInventoryNeverDoubleCountedAcrossColorGroups() {
  PaintCutPlan.Order a=order("A","7039","B15082",20000,1),b=order("B","7016","B15082",20000,1);
  PaintCutPlan.Stock s=new PaintCutPlan.Stock("Albert Genau","SlideMaster Twin","B15082","Profil",30000,1,"Raf");
  List<PaintCutPlan.Allocation> plan=PaintCutPlan.allocate(PaintCutPlan.combine(Arrays.asList(a,b),false),Collections.singletonList(s));
  int old=0,fresh=0,parts=0;
  for(PaintCutPlan.Allocation x:plan){if(x.stock==null)fresh+=x.bars.size();else old+=x.bars.size();parts+=x.pieces.size();}
  assertEquals(1,old);assertEquals(1,fresh);assertEquals(2,parts);
  assertEquals(1,s.qty); // preparing a plan never mutates the stock ledger
 }
 @Test public void skipsWrongUnavailableAndTooShortStock() {
  PaintCutPlan.Order o=order("A","7039","B15082",20000,1);
  PaintCutPlan.Stock unavailable=new PaintCutPlan.Stock("Albert Genau","SlideMaster Twin","B15082","Profil",60000,1,"Rezerve");
  unavailable.available=false;
  List<PaintCutPlan.Stock> stock=Arrays.asList(unavailable,
   new PaintCutPlan.Stock("Başka marka","B15082",60000,1,""),
   new PaintCutPlan.Stock("Albert Genau","SlideMaster Twin","B15083","Profil",60000,1,""),
   new PaintCutPlan.Stock("Albert Genau","SlideMaster Twin","B15082","Profil",20500,1,"Testere payı sığmaz"));
  List<PaintCutPlan.Allocation> plan=PaintCutPlan.allocate(PaintCutPlan.combine(Collections.singletonList(o),true),stock);
  assertEquals(1,plan.size());assertNull(plan.get(0).stock);
  assertEquals(20550,plan.get(0).bars.get(0).used);
 }
 @Test public void colouredExactPiecesIgnoreColourAndNeedNoSaw(){
  PaintCutPlan.Order a=order("A","7039","B15082",20000,2);
  List<PaintCutPlan.Group> groups=PaintCutPlan.combine(Collections.singletonList(a),true);
  PieceInventory red=typed("b15082","Kırmızı",20500,1);
  List<PaintCutPlan.Reuse> choices=PaintCutPlan.proposeReuse(groups,Collections.singletonList(red));
  assertEquals(1,choices.size());assertEquals(0,choices.get(0).kerf);
  assertEquals(0,choices.get(0).bar().remaining());
  assertTrue(choices.get(0).pieces.get(0).label.contains("7039"));
  assertEquals(1,PaintCutPlan.remainingAfterReuse(groups,choices).get(0).pieces.size());
  assertEquals(2,PaintCutPlan.remainingAfterReuse(groups,Collections.emptyList()).get(0).pieces.size());
  assertEquals(2,groups.get(0).pieces.size());assertEquals(1,red.quantity);
 }
 @Test public void colouredRemnantCanBeCutOnlyWhenFullyUsedIncludingSaw(){
  PaintCutPlan.Order a=order("A","7039","B15082",10000,1),b=order("B","7016","B15082",15000,1);
  List<PaintCutPlan.Group> groups=PaintCutPlan.combine(Arrays.asList(a,b),true);
  List<PieceInventory> inventory=Arrays.asList(
   typed("B15083","Mavi",26100,1),
   typed("B15082","Siyah",26101,1),
   typed("B15082","Beyaz",26100,1));
  List<PaintCutPlan.Reuse> choices=PaintCutPlan.proposeReuse(groups,inventory);
  assertEquals(1,choices.size());assertEquals("Beyaz",choices.get(0).item.color);
  assertEquals(PaintCutPlan.KERF,choices.get(0).kerf);
  assertEquals(2,choices.get(0).pieces.size());assertEquals(0,choices.get(0).bar().remaining());
  assertTrue(PaintCutPlan.remainingAfterReuse(groups,choices).isEmpty());
  assertTrue(PaintCutPlan.allocate(PaintCutPlan.remainingAfterReuse(groups,choices),Collections.emptyList()).isEmpty());
  assertEquals(2,PaintCutPlan.remainingAfterReuse(groups,Collections.emptyList()).get(0).pieces.size());
 }
 @Test public void ambiguousBrandAndUnavailableQuantityCannotBeReusedTwice(){
  PaintCutPlan.Order a=order("A","7039","B15082",10000,1),b=order("B","7016","B15082",10000,1);
  PieceInventory item=typed("B15082","Beyaz",10500,1);
  List<PaintCutPlan.Group> groups=PaintCutPlan.combine(Arrays.asList(a,b),false);
  assertEquals(1,PaintCutPlan.proposeReuse(groups,Collections.singletonList(item)).size());
  b.brand="Başka marka";
  assertEquals(1,PaintCutPlan.proposeReuse(PaintCutPlan.combine(Arrays.asList(a,b),true),Collections.singletonList(item)).size());
 }
 @Test public void archivedColoredPiecesAreNeverRecommended(){
  PaintCutPlan.Order o=order("A","7039","B15082",20000,2);
  PieceInventory lot=typed("B15082","9016",20500,2);
  List<PieceInventory> stock=PieceInventory.consume(Collections.singletonList(lot),Collections.singletonMap(lot.id,1));
  List<PaintCutPlan.Reuse> choices=PaintCutPlan.proposeReuse(PaintCutPlan.combine(Collections.singletonList(o),true),stock);
  assertEquals(1,choices.size());assertFalse(choices.get(0).item.cut);
 }
 @Test public void sameCodeThresholdVariantsNeverShareStock(){
  PaintCutPlan.Order a=order("A","7016","B15082",33070,1),b=order("B","7039","B15082",16590,1);
  b.system="SlideMaster Flat Twin (eşiksiz)";
  List<PaintCutPlan.Group> groups=PaintCutPlan.combine(Arrays.asList(a,b),true);
  assertEquals(2,groups.size());
  PieceInventory wrong=new PieceInventory("B15082","7016",17090,1,java.util.UUID.randomUUID().toString(),false,"Albert Genau","SlideMaster Twin","Profil");
  assertTrue(PaintCutPlan.proposeReuse(groups,Collections.singletonList(wrong)).isEmpty());
  assertTrue(PaintCutPlan.proposeReuse(groups,Collections.singletonList(new PieceInventory("B15082","7016",17090,1))).isEmpty());
  assertEquals(2,PaintCutPlan.allocate(groups,Collections.emptyList()).size());
 }
}
