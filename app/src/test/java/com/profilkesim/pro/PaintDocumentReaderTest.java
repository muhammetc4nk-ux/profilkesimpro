package com.profilkesim.pro;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class PaintDocumentReaderTest {
 private List<CutSheet.Word> words=new ArrayList<>();
 private void w(String s,int x,int y){words.add(new CutSheet.Word(s,new CutSheet.Bounds(x,y,x+Math.max(10,s.length()*7),y+16),.95f));}
 private void line(int y,Object... a){for(int i=0;i<a.length;i+=2)w((String)a[i],(Integer)a[i+1],y);}
 @Test public void formReadsOnlyProfileTableAndCustomerColor(){
  line(50,"ALBERTGENAU",50,"SLIDEMASTER",500,"FLAT",600,"TWIN",660);
  line(100,"MÜŞTERİ",60,"ADI",125,"SOYADI:",160,"ÖRNEK",550,"CAM",610);
  line(260,"CAM",130,"ÖLÇÜLERİ",180);
  line(290,"809",500,"2395",640,"3",830);
  line(400,"PROFİL",300,"KESİM",360,"ÖLÇÜLERİ",425);
  line(440,"PROFİL",230,"ÖLÇÜ",630,"MİKTAR",820);
  line(500,"B15082--",145,"KASA",250,"2577",630,"mm",720,"1",830,"ADET",920);
  line(550,"B15093--",145,"ALT",250,"2577",630,"mm",720,"1",830,"ADET",920);
  line(600,"B15081--",145,"AYAR",250,"0",630,"mm",720,"0",830,"ADET",920);
  line(900,"RAL",500,"9016",550);
  PaintDocumentReader.Scan r=PaintDocumentReader.parse(words,1000,1200);
  assertTrue(r.header.form);assertEquals("ÖRNEK CAM",r.header.customer);assertEquals("9016",r.header.color);
  assertEquals("SlideMaster Flat Twin (eşiksiz)",r.header.system);
  assertEquals(3,r.rows.size());assertEquals("B15082",r.rows.get(0).code);assertEquals(25770,r.rows.get(0).length);assertEquals(1,r.rows.get(0).quantity);
  assertEquals(0,r.rows.get(2).quantity);
 }
 @Test public void workOrderUsesLargerLengthAndRetainsSecondLengthNotHardware(){
  line(30,"ALBERTGENAU",50,"SLIDEMASTER",500,"TWIN",610);
  line(80,"PROJE",50,"ADI:",110,"ÖRNEK",180,"İŞ",250);
  line(140,"KANAT",50,"PROFİLLERİ",105);
  line(175,"DIŞ",530,"UZUNLUK",560,"İÇ",680,"UZUNLUK",705,"MİKTAR",875);
  line(220,"B15085--",120,"KANAT",230,"632",580,"633",720,"4",890);
  line(260,"634",580,"634",720,"2",890);
  line(330,"KANAT",50,"DETAYI",105);
  line(380,"632",580,"633",720,"3",890);
  line(440,"DİKEY",50,"PROFİLLER",105);
  line(475,"UZUNLUK",710,"MİKTAR",875);
  line(520,"B15083--",120,"DİKME",230,"1600",720,"2",890);
  line(650,"KANAT",50,"VE",105,"KİLİT",130,"TAKIMLARI",180);
  line(690,"B15099--",120,"AKSESUAR",230,"1234",720,"2",890);
  PaintDocumentReader.Scan r=PaintDocumentReader.parse(words,1000,1000);
  assertTrue(r.header.report);assertEquals(3,r.rows.size());
  assertEquals(6330,r.rows.get(0).length);assertEquals(4,r.rows.get(0).quantity);
  assertEquals(6340,r.rows.get(1).length);assertEquals(2,r.rows.get(1).quantity);
  assertEquals(16000,r.rows.get(2).length);assertEquals("B15083",r.rows.get(2).code);assertEquals("",r.header.color);
 }
 @Test public void printedZeroRowsAndPositiveRowsRemainDistinct(){
  line(30,"ALBERTGENAU",30,"SLIDEMASTER",500,"TWIN",650);
  line(400,"PROFİL",300,"KESİM",360,"ÖLÇÜLERİ",425);
  line(440,"PROFİL",230,"ÖLÇÜ",630,"MİKTAR",820);
  line(500,"B15082--",145,"KASA",250,"3287",630,"mm",720,"2",830,"ADET",920);
  line(550,"B15081--",145,"AYAR",250,"0",630,"mm",720,"0",830,"ADET",920);
  line(600,"B15088--",145,"ORTA",250,"0",630,"mm",720,"0",830,"ADET",920);
  line(650,"B15099--",145,"KİLİT",250,"2212",630,"mm",720,"2",830,"ADET",920);
  line(700,"B15092--",145,"RAY",250,"mm",720,"ADET",920);
  line(900,"Rol",550,"9016",650);
  PaintDocumentReader.Scan result=PaintDocumentReader.parse(words,1000,1200);
  assertTrue(result.header.form);assertEquals("9016",result.header.color);
  assertEquals(5,result.rows.size());
  assertEquals(32870,result.rows.get(0).length);assertEquals(2,result.rows.get(0).quantity);
  assertEquals(0,result.rows.get(1).length);assertEquals(0,result.rows.get(1).quantity);
  assertEquals(0,result.rows.get(2).length);assertEquals(0,result.rows.get(2).quantity);
  assertEquals(22120,result.rows.get(3).length);assertEquals(2,result.rows.get(3).quantity);
  assertEquals(-1,result.rows.get(4).length);assertEquals(-1,result.rows.get(4).quantity);
 }
 @Test public void mergedHandwrittenColorTokenIsAcceptedButConflictsAreNot(){
  line(800,"ROL9016",600);
  assertEquals("9016",PaintDocumentReader.readColor(words,1000));
  line(900,"RAL",600,"7016",700);
  assertEquals("",PaintDocumentReader.readColor(words,1000));
 }
 @Test public void secondPassWithoutHeadersStillLocatesEveryNumericCell(){
  line(30,"ALBERTGENAU",30,"SLIDEMASTER",500,"TWIN",650);
  line(400,"PROFİL",300,"KESİM",360,"ÖLÇÜLERİ",425);
  line(440,"PROFİL",230,"ÖLÇÜ",630,"MİKTAR",820,"BİRİM",940);
  List<CutSheet.Word> header=new ArrayList<>(words);words.clear();
  line(500,"B15082--",145,"KASA",250,"3287",630,"2",830,"ADET",920);
  line(550,"B15081--",145,"AYAR",250,"0",630,"ADET",920);
  line(600,"B15091--",145,"ALT",250,"ADET",920);
  PaintDocumentReader.Scan result=PaintDocumentReader.parse(words,header,1000,1200);
  assertTrue(result.header.form);assertEquals(3,result.rows.size());
  assertEquals(32870,result.rows.get(0).length);assertEquals(2,result.rows.get(0).quantity);
  assertEquals(0,result.rows.get(1).length);assertEquals(-1,result.rows.get(1).quantity);
  assertEquals(-1,result.rows.get(2).length);assertNotNull(result.rows.get(2).lengthCell);assertNotNull(result.rows.get(2).quantityCell);
 }
 @Test public void handwrittenColorWithColonAndSplitLetters(){
  line(800,"RAL:7039",600);
  assertEquals("7039",PaintDocumentReader.readColor(words,1000));
  words.clear();line(800,"R",550,"A",570,"L",590,"9016",630);
  assertEquals("9016",PaintDocumentReader.readColor(words,1000));
 }
}
