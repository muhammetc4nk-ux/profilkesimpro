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
  assertEquals("P0001",StockNumbering.fromText("P001"));
  assertEquals("P0001",StockNumbering.fromText("POO1"));
  assertEquals("P0001",StockNumbering.fromText("P 0 0 1"));
  assertEquals("P0042",StockNumbering.fromText("P O O 4 2"));
  assertEquals("",StockNumbering.fromText("P001 P002"));
  assertEquals("",StockNumbering.fromText("P001\nP 0 0 2"));
  assertEquals("",StockNumbering.fromText("POOL"));
  assertEquals("",StockNumbering.fromText("XP001"));
  assertEquals("",StockNumbering.fromText("P001ABC"));
 }
 @Test public void separatedHandwrittenInkFallback(){
  int w=240,h=80;boolean[] ink=new boolean[w*h];
  // P ring and stem; two isolated zeros; a narrow one.
  for(int y=7;y<42;y++)for(int x=10;x<43;x++)if(y<14||y>=35||x<17||x>=36)ink[y*w+x]=true;
  for(int y=7;y<68;y++)for(int x=10;x<18;x++)ink[y*w+x]=true;
  for(int offset:new int[]{57,117})for(int y=16;y<64;y++)for(int x=offset;x<offset+45;x++)if(y<23||y>=57||x<offset+7||x>=offset+38)ink[y*w+x]=true;
  for(int y=8;y<69;y++)for(int x=187;x<198;x++)ink[y*w+x]=true;
  assertEquals("P0001",StockNumbering.fromInk(ink,w,h));
  assertEquals("",StockNumbering.fromInk(new boolean[w*h],w,h));
 }
}
