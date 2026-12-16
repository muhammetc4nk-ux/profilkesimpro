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
 @Test public void readsEachEndIndependentlyWithoutUsingAdjacentPieceAngle() {
  List<CutSheet.Word> words=Arrays.asList(
   w("ORGADATA",20,10,90),w("Asas",20,40,35),w("T116F16",65,40,75),
   w("003",100,80,20),w("004",410,80,20),w("1x",25,100,20),
   w("2495(2)",180,100,75),w("2460(3)",475,100,75),w("20",780,100,20),
   w("45",101,120,20),w("(-19°)",365,120,35),w("(20)",410,120,25),w("0°",730,120,20),
   w("003",100,160,20),w("1x",25,180,20),w("877(7)",180,180,75),
   w("45",100,200,20));
  List<LogikalLocalReader.Piece> p=LogikalLocalReader.read(words,1000,1000).pieces;
  assertEquals(3,p.size());
  assertEquals("45",p.get(0).leftAngle); assertEquals("-19",p.get(0).rightAngle);
  assertEquals("20",p.get(1).leftAngle); assertEquals("0",p.get(1).rightAngle);
  assertEquals("45",p.get(2).leftAngle); assertEquals("",p.get(2).rightAngle);
 }
 @Test public void missingLeftIsNotCopiedFromRightAndRepeatedPositionsRequireLocation() {
  List<CutSheet.Word> words=Arrays.asList(w("ORGADATA",20,10,90),
   w("003",100,80,20),w("1x",25,100,20),w("1485(4)",180,100,70),w("45",350,120,20),
   w("003",100,150,20),w("1x",25,170,20),w("1485(3)",180,170,70),w("19",350,190,20));
  List<LogikalLocalReader.Piece> p=LogikalLocalReader.read(words,1000,1000).pieces;
  assertEquals("",p.get(0).leftAngle); assertEquals("45",p.get(0).rightAngle);
  assertEquals("",p.get(1).leftAngle); assertEquals("19",p.get(1).rightAngle);
  assertNull(LogikalLocalReader.matchingPiece(p,14850,"003","",null));
  assertEquals("19",LogikalLocalReader.matchingPiece(p,14850,"003","",p.get(1).positionBox).rightAngle);
 }
 @Test public void interpretsOnlyValidExplicitAngleTokens() {
  assertEquals("0",LogikalLocalReader.angleToken("(0°)"));
  assertEquals("-22.5",LogikalLocalReader.angleToken("−22,5°"));
  assertEquals("",LogikalLocalReader.angleToken("95"));
  assertEquals("",LogikalLocalReader.angleToken("6000"));
  assertEquals("",LogikalLocalReader.angleToken("45mm"));
 }
 @Test public void focusedStripCanRecoverBothEndsWhenReferenceSuffixWasLost() {
  List<CutSheet.Word> words=Arrays.asList(
   w("003",100,80,20),w("004",410,77,20),
   w("2495",185,100,50), w("2460",480,97,50),
   w("(19°)",101,120,25),w("45",365,117,20),
   w("0°",410,117,20),w("45",720,114,20));
  int[] box={80,100,90,120};
  LogikalLocalReader.Piece p=LogikalLocalReader.focusedPiece(words,1000,1000,24950,"003","T116F16",box);
  assertEquals("19",p.leftAngle); assertEquals("45",p.rightAngle);
  assertNull(LogikalLocalReader.focusedPiece(words,1000,1000,24960,"003","T116F16",box));
  assertNull(LogikalLocalReader.focusedPiece(words,1000,1000,24950,"004","T116F16",box));
 }
 @Test public void focusedStripNeverCopiesMissingEndFromNextSegment() {
  List<CutSheet.Word> words=Arrays.asList(w("003",100,80,20),w("004",410,80,20),
   w("2495",185,100,50),w("2460",480,100,50),w("0°",410,120,20),w("45",700,120,20));
  LogikalLocalReader.Piece p=LogikalLocalReader.focusedPiece(words,1000,1000,24950,"003","T116F16",new int[]{80,100,90,120});
  assertEquals("",p.leftAngle);assertEquals("",p.rightAngle);
 }
 @Test public void slantedStockBarReadsMultiplierAtOppositeEnd() {
  List<CutSheet.Word> words=Arrays.asList(w("ORGADATA",20,10,90),
   w("003",130,100,20),w("004",660,86,20),
   w("2",25,123,10),w("×",39,123,10),
   w("2401(7)",220,118,70),w("877(17)",685,104,70),
   w("45",659,123,20),w("45",795,119,20),
   w("1x",25,168,20),w("004",660,138,20),w("877(16)",685,156,70));
  List<LogikalLocalReader.Piece> p=LogikalLocalReader.read(words,1000,1000).pieces;
  LogikalLocalReader.Piece row=p.stream().filter(x->x.length==8770 && x.positionBox[0]<100).findFirst().orElseThrow();
  assertEquals(2,row.quantity);
  assertEquals("45",row.leftAngle); assertEquals("45",row.rightAngle);
 }
 @Test public void focusedRetryRestoresMissingQuantityNotFromReference() {
  List<CutSheet.Word> words=Arrays.asList(w("003",100,80,20),w("1",25,100,10),w("×",38,100,10),
   w("1485",180,100,70),w("45",100,120,20),w("45",350,120,20));
  LogikalLocalReader.Piece p=LogikalLocalReader.focusedPiece(words,1000,1000,14850,"003","",new int[]{80,100,90,120});
  assertEquals(1,p.quantity);
  LogikalLocalReader.Document doc=new LogikalLocalReader.Document();
  LogikalLocalReader.Piece old=new LogikalLocalReader.Piece(14850,-1,"003","",false,p.positionBox,"","");
  LogikalLocalReader.Report recovered=LogikalLocalReader.supplementAngles(new LogikalLocalReader.Report(doc,Arrays.asList(old)),new LogikalLocalReader.Report(doc,Arrays.asList(p)));
  assertEquals(1,recovered.pieces.get(0).quantity);
  assertEquals("45",recovered.pieces.get(0).leftAngle);
 }
 @Test public void missingPositionRecoveredFromLocatedPieceAndEnds() {
  List<CutSheet.Word> words=Arrays.asList(w("OO2",100,80,20),w("1x",25,100,20),
   w("2277",180,100,70),w("(O°)",100,120,20),w("(0°)",350,120,20));
  LogikalLocalReader.Piece p=LogikalLocalReader.focusedPiece(words,1000,1000,22770,"","25G12",new int[]{80,100,90,120});
  assertEquals("002",p.position); assertEquals("0",p.leftAngle); assertEquals("0",p.rightAngle);
 }
 @Test public void overlappingTilesDoNotDuplicatePrintedLabels() {
  List<CutSheet.Word> a=Arrays.asList(w("004",100,80,20),w("45",100,120,20));
  List<CutSheet.Word> b=Arrays.asList(w("004",101,81,20),w("45",101,121,20),w("45",350,120,20));
  List<CutSheet.Word> stitched=LogikalLocalReader.stitch(a,b);
  assertEquals(3,stitched.size());
 }
 @Test public void missingPositionDoesNotGuessRepeatedLength() {
  int[] a={80,100,90,120}, b={150,100,160,120};
  List<LogikalLocalReader.Piece> p=Arrays.asList(
   new LogikalLocalReader.Piece(22770,1,"002","25G12",false,a,"0","0"),
   new LogikalLocalReader.Piece(22770,1,"003","25G12",false,b,"45","45"));
  assertNull(LogikalLocalReader.matchingPiece(p,22770,"","25G12",null));
  assertEquals("002",LogikalLocalReader.matchingPiece(p,22770,"","25G12",a).position);
 }
 @Test public void newPiecesAreDeduplicatedByLocationNotLength() {
  assertTrue(LogikalLocalReader.sameLocation(new int[]{80,100,90,120},new int[]{81,101,91,121}));
  assertEquals(false,LogikalLocalReader.sameLocation(new int[]{80,100,90,120},new int[]{80,300,90,320}));
  assertEquals(false,LogikalLocalReader.sameLocation(new int[]{80,100,90,120},new int[]{150,100,160,120}));
 }
}
