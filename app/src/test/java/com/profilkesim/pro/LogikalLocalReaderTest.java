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
 @Test public void repeated1660UsesSameProfileAndPositionWithoutBorrowingQuantityOrBox() {
  List<LogikalLocalReader.Piece> p=Arrays.asList(
   new LogikalLocalReader.Piece(16600,1,"004","T116F16",false,new int[]{700,540,710,560},"45","45"),
   new LogikalLocalReader.Piece(16600,1,"004","T116F16",false,new int[]{730,540,740,560},"45","45"));
  LogikalLocalReader.Piece found=LogikalLocalReader.measuredEvidence(p,16600,"","AT116F16",new int[]{600,300,610,320});
  assertEquals("004",found.position);assertEquals("45",found.leftAngle);assertEquals("45",found.rightAngle);
  assertEquals(-1,found.quantity);assertNull(found.positionBox);
 }
 @Test public void wrongGroupBoxDoesNotEraseActual2394Code() {
  List<LogikalLocalReader.Piece> p=Arrays.asList(
   new LogikalLocalReader.Piece(23940,1,"004","25G37",false,new int[]{450,150,460,170},"0","0"),
   new LogikalLocalReader.Piece(23940,1,"004","25G37",false,new int[]{480,150,490,170},"0","0"),
   new LogikalLocalReader.Piece(23770,1,"004","T116A06",false,new int[]{710,150,720,170},"45","45"));
  LogikalLocalReader.Piece found=LogikalLocalReader.measuredEvidence(p,23940,"004","T116A06",new int[]{710,150,720,170});
  assertEquals("25G37",found.code);assertEquals("0",found.leftAngle);
 }
 @Test public void repeated2277CanRecoverPrintedZeroButDisagreementStaysMissing() {
  List<LogikalLocalReader.Piece> p=Arrays.asList(
   new LogikalLocalReader.Piece(22770,1,"002","25G12",false,new int[]{200,150,210,170},"0","0"),
   new LogikalLocalReader.Piece(22770,1,"002","25G12",false,new int[]{230,150,240,170},"0",""));
  LogikalLocalReader.Piece found=LogikalLocalReader.measuredEvidence(p,22770,"002","25G12",null);
  assertEquals("0",found.leftAngle);assertEquals("0",found.rightAngle);
  assertEquals("",LogikalLocalReader.measuredEvidence(Arrays.asList(p.get(0),
   new LogikalLocalReader.Piece(22770,1,"002","25G12",false,new int[]{270,150,280,170},"45","0")),22770,"002","25G12",null).leftAngle);
  assertNull(LogikalLocalReader.measuredEvidence(Arrays.asList(p.get(0),
   new LogikalLocalReader.Piece(22770,1,"003","25G12",false,new int[]{270,150,280,170},"45","0")),22770,"","25G12",null));
 }
 @Test public void orientationPrefersPrintedHeadingsAndPieceLabels() {
  List<CutSheet.Word> upright=Arrays.asList(w("Kesim",20,10,40),w("Optimizasyonu",70,10,80),
   w("Asas",20,50,40),w("25G12",68,50,70),w("2277(2)",100,150,70),w("002",100,130,20),w("ORGADATA",20,800,90));
  assertTrue(LogikalLocalReader.orientationScore(upright,1000)>
   LogikalLocalReader.orientationScore(Arrays.asList(w("AA",100,100,20),w("2277",200,200,50)),1000)+100);
 }
 @Test public void clippedParenthesesPreserveExplicitZeroAndDegree() {
  assertEquals("0",LogikalLocalReader.angleToken("(O°"));
  assertEquals("0",LogikalLocalReader.angleToken("0°)"));
  assertEquals("19",LogikalLocalReader.angleToken("(19°"));
  assertEquals("",LogikalLocalReader.angleToken("O"));
 }
 @Test public void finalPrintedHeaderIsIndependentOfIncompleteFooter() {
  List<CutSheet.Word> words=Arrays.asList(w("ORGADATA",30,10,90),w("Asas",20,40,40),w("T64F07",65,40,75),
   w("001",100,80,20),w("1x",25,100,20),w("1485(4)",180,100,70));
  LogikalLocalReader.Report report=LogikalLocalReader.read(words,1000,1000);
  assertEquals("T64F07",report.document.lastHeaderCode);
  LogikalLocalReader.Document footer=LogikalLocalReader.document(Arrays.asList(w("Sayfa",700,900,40),w("2",745,900,10),w("min",760,900,30),w("4",795,900,10)));
  LogikalLocalReader.Document header=LogikalLocalReader.document(Arrays.asList(w("İş",600,100,15),w("Numarası:",620,100,60),w("0000000348",685,100,95)));
  LogikalLocalReader.mergeDocument(report.document,footer);LogikalLocalReader.mergeDocument(report.document,header);
  assertEquals(2,report.document.page);assertEquals(4,report.document.pages);assertEquals("0000000348",report.document.reference);
  assertEquals("T64F07",report.document.lastHeaderCode);
 }
 @Test public void continuationProfilePreviewUsesActualLeftSideIconNotCutBar() {
  List<CutSheet.Word> words=Arrays.asList(w("1x",70,105,22),w("001",180,90,20),w("001",360,90,20));
  List<LogikalLocalReader.Piece> pieces=Arrays.asList(
   new LogikalLocalReader.Piece(14850,1,"001","",true,new int[]{90,180,100,200},"45","45"),
   new LogikalLocalReader.Piece(14850,1,"001","",true,new int[]{90,360,100,380},"45","45"));
  int[] region=LogikalLocalReader.sectionRegion(pieces,words,1000,1000,pieces.get(1).positionBox);
  assertTrue(region[1]>92);assertTrue(region[3]<180);
  assertNull(LogikalLocalReader.sectionRegion(pieces,Arrays.asList(w("001",180,90,20)),1000,1000,pieces.get(1).positionBox));
 }
 @Test public void sameBarDuplicateMultiplierDoesNotMakeQuantityMissing() {
  List<CutSheet.Word> words=Arrays.asList(w("ORGADATA",20,10,90),w("003",100,80,20),
   w("1x",25,100,20),w("1x",26,101,20),w("800(3)",180,100,60),w("(0°",100,119,20),w("0°)",350,119,20));
  LogikalLocalReader.Piece p=LogikalLocalReader.read(words,1000,1000).pieces.get(0);
  assertEquals(1,p.quantity);assertEquals("0",p.leftAngle);assertEquals("0",p.rightAngle);
 }
 @Test public void uniquePhysicalSegmentReplacesWrongFooterBox() {
  List<LogikalLocalReader.Piece> pieces=Arrays.asList(
   new LogikalLocalReader.Piece(23770,1,"003","T116A06",false,new int[]{720,150,727,172},"0","0"),
   new LogikalLocalReader.Piece(24010,1,"003","T116A09",false,new int[]{790,160,797,180},"0","0"));
  LogikalLocalReader.Piece p=LogikalLocalReader.physicalPiece(pieces,23770,"003","T116A06",new int[]{940,130,950,150});
  assertEquals(720,p.positionBox[0]);assertEquals("T116A06",p.code);
  assertNull(LogikalLocalReader.physicalPiece(pieces,60000,"003","T116V02",new int[]{940,130,950,150}));
 }
 @Test public void footerNumbersCannotBecomeCutSegments() {
  List<CutSheet.Word> words=Arrays.asList(w("Kesim",20,10,40),w("Optimizasyonu",70,10,100),
   w("Asas",20,50,40),w("T116A09",70,50,80),w("003",120,80,30),w("1x",25,100,20),w("2401(3)",200,100,70),
   w("ORGADATA",20,850,100),w("003",120,875,30),w("6000(1)",200,895,70));
  LogikalLocalReader.Report r=LogikalLocalReader.read(words,1000,1000);
  assertEquals(1,r.pieces.size());assertEquals(24010,r.pieces.get(0).length);
 }
 @Test public void oversizedMisreadMayBeCorrectedOnlyByTwoPhysicalReadings() {
  LogikalLocalReader.Piece a=new LogikalLocalReader.Piece(24010,1,"004","T116V02",false,new int[]{400,150,410,170},"45","45");
  LogikalLocalReader.Piece b=new LogikalLocalReader.Piece(24010,1,"004","T116V02",false,new int[]{401,151,411,171},"45","45");
  assertEquals(24010,LogikalLocalReader.verifiedMeasureCorrection(Arrays.asList(a),Arrays.asList(b),240170,"004","T116V02",a.positionBox).length);
  assertNull(LogikalLocalReader.verifiedMeasureCorrection(Arrays.asList(a),Arrays.asList(b),240170,"004","T116V02",new int[]{800,150,810,170}));
  assertNull(LogikalLocalReader.verifiedMeasureCorrection(Arrays.asList(a),Arrays.asList(new LogikalLocalReader.Piece(24020,1,"004","T116V02",false,b.positionBox,"45","45")),240170,"004","T116V02",a.positionBox));
 }
 @Test public void repeatedPiecesWithoutReliableBoxAreNotMislocated() {
  List<LogikalLocalReader.Piece> pieces=Arrays.asList(
   new LogikalLocalReader.Piece(14850,1,"001","T64F07",false,new int[]{200,150,210,170},"45","45"),
   new LogikalLocalReader.Piece(14850,1,"001","T64F07",false,new int[]{200,350,210,370},"45","45"));
  assertNull(LogikalLocalReader.physicalPiece(pieces,14850,"001","T64F07",new int[]{900,200,910,220}));
  assertEquals(350,LogikalLocalReader.physicalPiece(pieces,14850,"001","T64F07",pieces.get(1).positionBox).positionBox[1]);
 }

 @Test public void tinyZeroDegreeRecognitionAcceptsKnownPhotographicConfusions() {
  for (String raw:Arrays.asList("(0%)","(0*)","{0*)","(O%)","(0°)"))
   assertEquals("0",LogikalLocalReader.angleToken(raw));
  assertEquals("",LogikalLocalReader.angleToken("0%"));
  assertEquals("",LogikalLocalReader.angleToken("45*"));
  assertEquals("",LogikalLocalReader.angleFromCrop(Arrays.asList(w("(0%)",0,0,20),w("45",40,0,20))));
  assertEquals("0",LogikalLocalReader.angleFromCrop(Arrays.asList(w("(",0,0,5),w("0",6,0,5),w("°)",12,0,10))));
 }
 @Test public void findsLengthWithDegreeLikeReferenceSuffixAndMissingBox() {
  List<CutSheet.Word> words=Arrays.asList(w("ORGADATA",10,10,70),
   w("Asas",20,40,35),w("25G37",60,40,65),w("003",100,80,20),w("1x",25,100,20),
   w("2394’(2)",180,100,75),w("004",410,80,20),w("2203*",(int)480,100,50));
  List<LogikalLocalReader.Piece> pieces=LogikalLocalReader.locateByPrintedLength(words,1000,1000,22030,"004","25G37");
  assertEquals(1,pieces.size());assertEquals("004",pieces.get(0).position);
  assertEquals(1,LogikalLocalReader.locateByPrintedLength(words,1000,1000,23940,"003","25G37").size());
  assertTrue(LogikalLocalReader.locateByPrintedLength(words,1000,1000,23940,"003","25G12").isEmpty());
 }
 @Test public void isolatedEndCropsAvoidLengthAndNextPosition() {
  List<CutSheet.Word> words=Arrays.asList(w("ORGADATA",10,10,70),w("Asas",20,40,35),w("25G12",60,40,55),w("001",100,80,20),
   w("2427(1)",190,100,60),w("002",410,80,20),w("1161(4)",480,100,70));
  LogikalLocalReader.Piece p=LogikalLocalReader.read(words,1000,1000).pieces.get(0);
  LogikalLocalReader.EndRegion l=LogikalLocalReader.endpointRegion(words,1000,1000,p,true);
  LogikalLocalReader.EndRegion r=LogikalLocalReader.endpointRegion(words,1000,1000,p,false);
  assertTrue(l.angle.right<190);assertTrue(r.angle.left>=250);assertTrue(r.angle.right<410);
 }
 @Test public void squareOutlineRequiresBothArmsAndNoVisibleAngleLabel() {
  int[][] data=new int[80][100];
  for(int[] line:data)Arrays.fill(line,255);
  for(int y=20;y<=30;y++)data[y][20]=0;
  for(int x=20;x<50;x++){data[20][x]=0;data[30][x]=0;}
  CutTableGrid.Pixels pixels=(y,row)->System.arraycopy(data[y],0,row,0,100);
  LogikalLocalReader.EndRegion region=new LogikalLocalReader.EndRegion(new CutSheet.Bounds(12,32,38,46),new CutSheet.Bounds(12,15,33,35));
  assertTrue(LogikalLocalReader.squareEnd(pixels,100,80,region,true));
  for(int y=34;y<44;y++)for(int x=20;x<25;x++)data[y][x]=0;
  assertFalse(LogikalLocalReader.squareEnd(pixels,100,80,region,true));
  for(int y=34;y<44;y++)Arrays.fill(data[y],255);
  for(int y=21;y<30;y++){data[y][20]=255;data[y][20+y-20]=0;}
  assertFalse(LogikalLocalReader.squareEnd(pixels,100,80,region,true));
 }

 @Test public void repeatedSquareEndsUseWorkshopZeroWithoutChangingPrintedAngles() {
  List<LogikalLocalReader.Piece> pieces=Arrays.asList(
   new LogikalLocalReader.Piece(22030,1,"003","25G37",false,new int[]{80,100,90,120},"0","45",true,false),
   new LogikalLocalReader.Piece(22030,1,"003","25G37",false,new int[]{150,100,160,120},"0","45",true,false));
  LogikalLocalReader.Piece p=LogikalLocalReader.measuredEvidence(pieces,22030,"003","25G37",null);
  assertEquals("0",p.leftAngle);assertTrue(p.leftOutline);assertEquals("45",p.rightAngle);assertFalse(p.rightOutline);
 }

 @Test public void missingCodeAndReferenceStillLocateMatchingRepeatedCuts() {
  List<CutSheet.Word> words=Arrays.asList(w("ORGADATA",10,10,70),w("Asas",20,40,35),w("25G37",60,40,65),
   w("003",100,80,20),w("1x",25,100,20),w("2203*",180,100,60),w("2203*(5)",180,100,75),
   w("003",100,150,20),w("1x",25,170,20),w("2203",180,170,50));
  List<LogikalLocalReader.Piece> pieces=LogikalLocalReader.locateByPrintedLength(words,1000,1000,22030,"003","");
  assertEquals(2,pieces.size());
  assertEquals("25G37",LogikalLocalReader.recoverProfileCode(pieces,22030,"003",-1,-1,LogikalHeaders.read(words,1000)));
  assertEquals("25G37",pieces.get(0).code);
 }
 @Test public void sameMeasureAcrossDifferentProfilesRequiresPhysicalGroupEvidence() {
  List<LogikalLocalReader.Piece> pieces=Arrays.asList(
   new LogikalLocalReader.Piece(22030,1,"003","25G37",false,new int[]{120,100,130,120},"0","0"),
   new LogikalLocalReader.Piece(22030,1,"003","25G12",false,new int[]{350,100,360,120},"0","0"));
  List<LogikalHeaders.Header> headings=Arrays.asList(new LogikalHeaders.Header("25G37",100),new LogikalHeaders.Header("25G12",300));
  assertEquals("",LogikalLocalReader.recoverProfileCode(pieces,22030,"003",-1,-1,headings));
  assertEquals("25G37",LogikalLocalReader.recoverProfileCode(pieces,22030,"003",100,300,headings));
  assertEquals("",LogikalLocalReader.recoverProfileCode(pieces,22030,"003",100,450,headings));
 }
}
