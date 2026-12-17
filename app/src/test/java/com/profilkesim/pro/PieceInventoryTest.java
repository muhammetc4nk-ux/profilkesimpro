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
}
