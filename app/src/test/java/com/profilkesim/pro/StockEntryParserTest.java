package com.profilkesim.pro;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class StockEntryParserTest {
 @Test public void groupedAndIndividualLabelsKeepLengthColorAndRack(){
  List<PieceInventory> grouped=StockEntryParser.parse("Albert","Twin","B15082","Kasa","7016","A-2","1250 x 3\n2400,5 x 2",false);
  assertEquals(2,grouped.size());assertEquals(3,grouped.get(0).quantity);assertEquals(24005,grouped.get(1).length);assertEquals("A-2",grouped.get(1).rack);
  List<PieceInventory> individual=StockEntryParser.parse("Albert","Twin","B15082","Kasa","7016","A-2","1250 x 3",true);
  assertEquals(3,individual.size());assertNotEquals(individual.get(0).id,individual.get(1).id);assertEquals(1,individual.get(1).quantity);
 }
 @Test public void importsExcelTableWithDifferentColorsAndRacks(){
  List<PieceInventory> rows=StockEntryParser.table("Marka;Sistem;Kod;Ad;Renk;Boy(mm);Adet;Raf\nAlbert;Twin;B15082;Kasa;7016;1250;2;A-1\nAlbert;Flat;B15082;Kasa;9016;2400;1;B-3",false);
  assertEquals(2,rows.size());assertNotEquals(rows.get(0).system,rows.get(1).system);assertEquals("B-3",rows.get(1).rack);
 }
 @Test(expected=IllegalArgumentException.class) public void rejectsIncompleteLine(){StockEntryParser.parse("Albert","Twin","B15082","Kasa","7016","A-2","1250 x 2\n2400 x",false);}
 @Test(expected=IllegalArgumentException.class) public void rejectsExcessiveQuantity(){StockEntryParser.parse("Albert","Twin","B15082","Kasa","7016","A-2","1250 x 5001",true);}
}
