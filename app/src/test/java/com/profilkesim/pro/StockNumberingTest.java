package com.profilkesim.pro;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class StockNumberingTest {
 @Test public void individualLabelsAreUniqueAndStableAcrossConsumption(){
  PieceInventory lot=new PieceInventory("B15082","7016",14900,3,"old",false,"Albert","Twin","Kasa","A-2");
  StockNumbering.Result numbered=StockNumbering.assign(StockNumbering.individualize(Collections.singletonList(lot)),0);
  assertEquals(3,numbered.items.size());assertEquals("P0001",numbered.items.get(0).number);assertEquals("P0003",numbered.items.get(2).number);
  List<PieceInventory> consumed=PieceInventory.consume(numbered.items,Collections.singletonMap(numbered.items.get(0).id,1));
  assertTrue(consumed.get(0).cut);assertEquals("P0001",consumed.get(0).number);
  StockNumbering.Result restored=StockNumbering.assign(PieceInventory.restore(consumed,consumed.get(0).id),numbered.last);
  assertEquals("P0001",restored.items.get(0).number);assertEquals(3,restored.last);
  StockNumbering.Result newStock=StockNumbering.assign(Collections.singletonList(new PieceInventory("B15082","7016",14900,1)),restored.last);
  assertEquals("P0004",newStock.items.get(0).number);
 }
 @Test public void ocrRequiresSingleUnambiguousNumber(){
  assertEquals("P0042",StockNumbering.fromText("Barkod P 0042"));
  assertEquals("",StockNumbering.fromText("P0042 P0043"));
  assertEquals("",StockNumbering.fromText("B15082 1490"));
  assertEquals("P0042",StockNumbering.manual("42"));
 }
}
