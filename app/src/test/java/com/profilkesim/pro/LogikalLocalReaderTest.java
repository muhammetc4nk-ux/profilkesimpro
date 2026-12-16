package com.profilkesim.pro;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class LogikalLocalReaderTest {
 private CutSheet.Word w(String text,int x,int y,int width) {
  return new CutSheet.Word(text,new CutSheet.Bounds(x,y,x+width,y+10),.98f);
 }
 @Test public void readsContinuationPiecesNotFireOrReferenceNumbers() {
  List<CutSheet.Word> words=Arrays.asList(
   w("Kesim",20,20,40),w("Optimizasyonu",65,20,90),
   w("İş",200,40,15),w("Numarası:",220,40,55),w("0000000348",290,40,90),
   w("002",105,80,20),w("002",410,80,20),w("1x",25,100,20),
   w("2395",180,100,40),w("(2)",225,100,20),w("2355*(6)",475,100,70),w("10",780,100,20),
   w("45",105,120,20),w("(20)",420,120,25),
   w("001",105,150,20),w("001",410,150,20),w("1x",25,170,20),
   w("1485(4)",180,170,75),w("1485(3)",475,170,75),w("16",780,170,20),
   w("ORGADATA",20,800,95),w("Sayfa",730,800,40),w("3",775,800,12),w("min",790,800,30),w("4",825,800,12));
  LogikalLocalReader.Report r=LogikalLocalReader.read(words,1000,1000);
  assertEquals(3,r.document.page); assertEquals(4,r.document.pages); assertEquals("0000000348",r.document.reference);
  assertEquals(4,r.pieces.size()); assertEquals(14850,r.pieces.get(2).length);
  assertEquals("001",r.pieces.get(2).position); assertEquals(1,r.pieces.get(2).quantity);
  assertTrue(r.pieces.get(2).continuation); assertEquals("",r.pieces.get(2).code);
 }
 @Test public void keepsDifferentProfileHeadingsSeparate() {
  List<CutSheet.Word> words=Arrays.asList(
   w("ORGADATA",30,10,90),w("Asas",20,40,35),w("T116F16",65,40,75),
   w("003",100,80,20),w("1x",25,100,20),w("2495(2)",180,100,75),
   w("Asas",20,150,35),w("T116V02",65,150,75),
   w("004",100,180,20),w("1x",25,200,20),w("877(3)",180,200,75));
  LogikalLocalReader.Report r=LogikalLocalReader.read(words,1000,1000);
  assertEquals(2,r.pieces.size());
  assertEquals("T116F16",r.pieces.get(0).code); assertEquals("T116V02",r.pieces.get(1).code);
  assertEquals("004",r.pieces.get(1).position);
 }
 @Test public void missingBarMultiplierIsNotInvented() {
  List<CutSheet.Word> words=Arrays.asList(w("ORGADATA",20,10,90),w("003",100,80,20),w("1485(4)",180,100,70));
  LogikalLocalReader.Report r=LogikalLocalReader.read(words,1000,1000);
  assertEquals(1,r.pieces.size()); assertEquals(-1,r.pieces.get(0).quantity);
 }
}
