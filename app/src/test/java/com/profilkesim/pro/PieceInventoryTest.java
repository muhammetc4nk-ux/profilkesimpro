package com.profilkesim.pro;
import org.junit.Test;
import static org.junit.Assert.*;

public class PieceInventoryTest {
 @Test public void recordsCustomColorAndExactDimensions(){
  PieceInventory piece=PieceInventory.parse("  B15082 Kasa  ","Simli antrasit RAL 7016","1250,5","12");
  assertEquals("B15082 Kasa",piece.profile);
  assertEquals("Simli antrasit RAL 7016",piece.color);
  assertEquals(12505,piece.length);
  assertEquals(12,piece.quantity);
 }
 @Test public void sameProfileMayHaveDifferentColorsAndLengths(){
  PieceInventory a=PieceInventory.parse("Kasa","9016","1200","2");
  PieceInventory b=PieceInventory.parse("Kasa","7016","850","3");
  assertNotEquals(a.color,b.color);assertNotEquals(a.length,b.length);
 }
 @Test(expected=IllegalArgumentException.class) public void rejectsMissingColor(){PieceInventory.parse("Kasa"," ","500","1");}
 @Test(expected=IllegalArgumentException.class) public void rejectsZeroQuantity(){PieceInventory.parse("Kasa","RAL 7016","500","0");}
 @Test(expected=IllegalArgumentException.class) public void rejectsFractionalQuantity(){PieceInventory.parse("Kasa","RAL 7016","500","1,5");}
 @Test(expected=IllegalArgumentException.class) public void rejectsNegativeLength(){PieceInventory.parse("Kasa","RAL 7016","-500","1");}
 @Test public void usedQuantityIsArchivedAndRemainingQuantityStaysAvailable(){
  PieceInventory a=PieceInventory.parse("B15082","9016","2050","5");
  java.util.List<PieceInventory> result=PieceInventory.consume(java.util.Collections.singletonList(a),java.util.Collections.singletonMap(a.id,2));
  assertEquals(2,result.size());assertFalse(result.get(0).cut);assertEquals(3,result.get(0).quantity);
  assertEquals(a.id,result.get(0).id);assertTrue(result.get(1).cut);assertEquals(2,result.get(1).quantity);
  java.util.List<PieceInventory> second=PieceInventory.consume(result,java.util.Collections.singletonMap(a.id,3));
  assertEquals(2,second.size());assertTrue(second.get(0).cut);assertTrue(second.get(1).cut);
 }
 @Test(expected=IllegalArgumentException.class) public void rejectsStaleOrOverdrawnApproval(){
  PieceInventory a=PieceInventory.parse("B15082","9016","2050","1");
  PieceInventory.consume(java.util.Collections.singletonList(a),java.util.Collections.singletonMap(a.id,2));
 }
 @Test(expected=IllegalArgumentException.class) public void consumedStockCannotBeConsumedAgain(){
  PieceInventory a=PieceInventory.parse("B15082","9016","2050","1");
  java.util.List<PieceInventory> archived=PieceInventory.consume(java.util.Collections.singletonList(a),java.util.Collections.singletonMap(a.id,1));
  PieceInventory.consume(archived,java.util.Collections.singletonMap(archived.get(0).id,1));
 }
 @Test public void explicitRestoreReturnsOnlyTheArchivedLot(){
  PieceInventory a=PieceInventory.parse("B15082","9016","2050","5");
  java.util.List<PieceInventory> consumed=PieceInventory.consume(java.util.Collections.singletonList(a),java.util.Collections.singletonMap(a.id,2));
  java.util.List<PieceInventory> restored=PieceInventory.restore(consumed,consumed.get(1).id);
  assertEquals(2,restored.size());assertFalse(restored.get(0).cut);assertFalse(restored.get(1).cut);
  assertEquals(3,restored.get(0).quantity);assertEquals(2,restored.get(1).quantity);
  assertEquals(consumed.get(1).id,restored.get(1).id);
 }
 @Test(expected=IllegalArgumentException.class) public void cannotRestoreActiveStock(){
  PieceInventory a=PieceInventory.parse("B15082","9016","2050","1");
  PieceInventory.restore(java.util.Collections.singletonList(a),a.id);
 }
 @Test public void qrAndRackSurviveFullConsumptionAndRestore(){
  PieceInventory a=new PieceInventory("B15082","7016",25000,2,"stable",false,"Albert","Twin","Kasa","A-2");
  java.util.List<PieceInventory> archived=PieceInventory.consume(java.util.Collections.singletonList(a),java.util.Collections.singletonMap(a.id,2));
  assertEquals(a.id,archived.get(0).id);assertEquals("A-2",archived.get(0).rack);assertTrue(archived.get(0).cut);
  assertEquals(a.id,PieceInventory.restore(archived,a.id).get(0).id);
 }
}
