package com.profilkesim.pro;

import java.util.*;
import java.util.regex.*;

/** Positioned OCR parser for Albert Genau manufacturing sheets and work orders.
 * Never reads glass, external dimensions, hardware or angle columns as profile cuts. */
final class PaintDocumentReader {
 private static final Pattern CODE=Pattern.compile("(?i)^B[0-9]{5}(?:[-–—:].*)?$");
 private static final Pattern RAL=Pattern.compile("(?i)\\bR\\s*[AO04]\\s*[L1I]\\s*[:.=–-]?\\s*([0-9]{4})\\b");
 static final class Header {
  String brand="",customer="",system="",color="";
  boolean form,report;
  boolean recognized(){return form||report;}
 }
 static final class Scan {
  final Header header; final List<CutSheet.Row> rows;
  Scan(Header header,List<CutSheet.Row> rows){this.header=header;this.rows=rows;}
 }
 private static String key(String s){return CutSheet.identity(s);}
 private static String join(List<CutSheet.Word> words){
  List<CutSheet.Word> copy=new ArrayList<>(words);
  copy.sort(Comparator.comparingInt(w->w.box.left));
  StringBuilder out=new StringBuilder();
  for(CutSheet.Word w:copy){if(out.length()>0)out.append(' ');out.append(w.text);}
  return out.toString();
 }
 private static List<CutSheet.Word> line(List<CutSheet.Word> words,CutSheet.Word anchor,int tolerance){
  List<CutSheet.Word> result=new ArrayList<>();
  for(CutSheet.Word w:words)if(Math.abs(w.box.y()-anchor.box.y())<=tolerance)result.add(w);
  return result;
 }
 private static boolean isCode(CutSheet.Word w){return CODE.matcher(w.text.trim()).matches();}
 private static String code(CutSheet.Word w){return w.text.trim().toUpperCase(Locale.ROOT).substring(0,6);}
 static int orientationScore(List<CutSheet.Word> words,int width,int height){
  Header h=header(words,width,height);
  int n=0;for(CutSheet.Word w:words)if(isCode(w))n++;
  return (h.recognized()?100:0)+(h.brand.isEmpty()?0:20)+(h.system.isEmpty()?0:20)+Math.min(20,n)*8;
 }
 static Header header(List<CutSheet.Word> words,int width,int height){
  Header h=new Header();
  StringBuilder all=new StringBuilder();
  for(CutSheet.Word w:words)all.append(' ').append(w.text);
  String text=key(all.toString());
  boolean albert=text.contains("ALBERTGENAU")||text.contains("ALBERT GENAU")||text.contains("SLIDEMASTER")||text.contains("SLIDE MASTER");
  int codeCount=0;for(CutSheet.Word w:words)if(isCode(w))codeCount++;
  if(!albert&&codeCount<2)return h;
  h.brand="Albert Genau";
  for(CutSheet.Word w:words){
   if(w.box.y()>height*.48)continue;
   String raw=join(line(words,w,Math.max(w.box.height()*2, height/100)));
   String k=key(raw);
   if(k.contains("SLIDEMASTER")||k.contains("SLIDE MASTER")){
    if((k.contains("FLAT")||k.contains("ESIKSIZ"))&&k.contains("TWIN"))h.system="SlideMaster Flat Twin (eşiksiz)";
    else if(k.contains("TWIN")&&h.system.isEmpty())h.system=k.contains("BALUMAX")||k.contains("BALUMAY")?"SlideMaster Twin / BaluMax Twin":"SlideMaster Twin";
   }
   if(key(w.text).matches("MUSTERI|PROJE")){
    List<CutSheet.Word> right=new ArrayList<>();
    for(CutSheet.Word x:line(words,w,Math.max(w.box.height()*2,height/100))){
     if(x.box.left<=w.box.right)continue;
     String v=key(x.text);
     if(v.matches("ADI|S{1,2}OYADI|SOYADT|SOYAD|AD|TARIH")||v.isEmpty()||x.confidence<.5f)continue;
     if(x.text.matches(".*[0-9]{2}\\.[0-9]{2}\\.[0-9]{4}.*"))continue;
     if(x.box.left<w.box.right+width*.02&&v.length()<3)continue;
     right.add(x);
    }
    String candidate=join(right).replaceFirst("^[:| ]+","").trim();
    if(candidate.length()>2&&candidate.length()<=100)h.customer=candidate;
   }
  }
  CutSheet.Bounds caption=CutSheet.cuttingCaption(words);
  if(caption==null)caption=CutSheet.unitFormHeading(words);
  h.form=caption!=null&&(albert||codeCount>0);
  h.report=!h.form&&(albert||codeCount>0)&&(text.contains("DIKEY PROFIL")||text.contains("KANAT PROFIL")||text.contains("UZUNLUK")||text.contains("IS EMRI"));
  h.color=readColor(words,height);
  return h;
 }
 static String readColor(List<CutSheet.Word> words,int height){
  Set<String> colors=new HashSet<>();
  for(CutSheet.Word w:words)if(key(w.text).matches("R(?:\\s*[AO04]\\s*[L1I])?(?:\\s*[0-9]{4})?")){
   Matcher m=RAL.matcher(join(line(words,w,Math.max(w.box.height()*2,height/90))));
   while(m.find())colors.add(m.group(1));
  }
  return colors.size()==1?colors.iterator().next():"";
 }
 // A unit token gives the numeric row's baseline even if the profile description wraps.
 private static CutSheet.Word unit(List<CutSheet.Word> words,String token,int y,int vertical,int left,int right){
  CutSheet.Word best=null;int gap=vertical+1;
  for(CutSheet.Word w:words)if(key(w.text).equals(token)&&w.box.x()>left&&w.box.x()<right){
   int d=Math.abs(w.box.y()-y);if(d<gap){best=w;gap=d;}
  }
  return best;
 }
 private static int medianUnitX(List<CutSheet.Word> words,String token,int top,int bottom,int left,int right){
  List<Integer> values=new ArrayList<>();
  for(CutSheet.Word w:words)if(key(w.text).equals(token)&&w.box.y()>top&&w.box.y()<bottom&&w.box.x()>left&&w.box.x()<right)values.add(w.box.x());
  if(values.size()<2)return -1;Collections.sort(values);return values.get(values.size()/2);
 }
 private static CutSheet.Word nearest(List<CutSheet.Word> words,String pattern,int y,int maxGap){
  CutSheet.Word best=null;int gap=maxGap;
  for(CutSheet.Word w:words)if(key(w.text).matches(pattern)){
   int d=y-w.box.y();if(d>0&&d<gap){gap=d;best=w;}
  }
  return best;
 }
 private static int numeric(List<CutSheet.Word> words,int x,int tolerance,int y,int vertical,boolean qty){
  int value=-1,dist=Integer.MAX_VALUE;
  for(CutSheet.Word w:words){
   if(Math.abs(w.box.x()-x)>tolerance||Math.abs(w.box.y()-y)>vertical)continue;
   int n=CutSheet.number(Collections.singletonList(w),qty);
   if(n<0)continue;
   int d=Math.abs(w.box.y()-y)*3+Math.abs(w.box.x()-x);
   if(d<dist){value=n;dist=d;}else if(d==dist&&n!=value)value=-1;
  }
  return value;
 }
 private static CutSheet.Word[] formHeadings(List<CutSheet.Word> words,CutSheet.Bounds caption,int y,int height){
  CutSheet.Word[] best=null;int bestY=-1;
  for(CutSheet.Word len:words){
   if(!key(len.text).matches("OLCU|OLCUSU")||len.box.y()>=y||caption!=null&&len.box.y()<caption.top)continue;
   for(CutSheet.Word qty:words){
    if(!key(qty.text).matches("MIKTAR|ADET")||qty.box.x()<=len.box.x()||qty.box.y()>=y)continue;
    if(Math.abs(qty.box.y()-len.box.y())>Math.max(Math.max(len.box.height(),qty.box.height())*2,height/100))continue;
    if(len.box.y()>bestY||len.box.y()==bestY&&key(qty.text).equals("MIKTAR")&&best!=null&&!key(best[1].text).equals("MIKTAR")){best=new CutSheet.Word[]{len,qty};bestY=len.box.y();}
   }
  }
  return best;
 }
 static Scan parse(List<CutSheet.Word> words,int width,int height){return parse(words,words,width,height);}
 /** Header evidence from the other OCR pass can locate cells without mixing their numeric readings. */
 static Scan parse(List<CutSheet.Word> words,List<CutSheet.Word> headings,int width,int height){
  Header h=header(headings,width,height);
  List<CutSheet.Row> rows=new ArrayList<>();
  if(!h.recognized())return new Scan(h,rows);
  List<CutSheet.Word> codes=new ArrayList<>();
  CutSheet.Bounds caption=CutSheet.cuttingCaption(headings);
  if(caption==null)caption=CutSheet.unitFormHeading(headings);
  int stop=height;
  for(CutSheet.Word w:words){
   String k=key(join(line(words,w,Math.max(w.box.height(),height/150))));
   if(k.startsWith("KANAT VE KILIT")||k.startsWith("YAN MALZEMELER")||k.startsWith("AKSESUAR"))stop=Math.min(stop,w.box.y());
  }
  for(CutSheet.Word w:words)if(isCode(w)&&w.box.y()<stop&&(!h.form||caption!=null&&w.box.y()>caption.bottom))codes.add(w);
  codes.sort(Comparator.comparingInt(w->w.box.y()));
  for(int i=0;i<codes.size();i++){
   CutSheet.Word c=codes.get(i);int y=c.box.y();
   int vertical=Math.max(c.box.height()*2,height/100);
   if(i>0)vertical=Math.min(vertical,Math.max(c.box.height(),(y-codes.get(i-1).box.y())/2));
   if(i+1<codes.size())vertical=Math.min(vertical,Math.max(c.box.height(),(codes.get(i+1).box.y()-y)/2));
   int maxGap=Math.max(height/2,c.box.height()*40);
   CutSheet.Word qtyHeader=nearest(headings,"MIKTAR",y,maxGap);
   CutSheet.Word lenHeader=nearest(headings,h.form?"OLCU|OLCUSU":"UZUNLUK",y,maxGap);
   if(h.form){
    // Pair headings on the same horizontal line. Do not use a later isolated label as a column.
    CutSheet.Word[] pair=formHeadings(headings,caption,y,height);
    if(pair!=null){lenHeader=pair[0];qtyHeader=pair[1];}
   }
   if(qtyHeader==null||lenHeader==null||qtyHeader.box.x()<=lenHeader.box.x()||h.form&&(lenHeader.box.y()<caption.top||qtyHeader.box.y()<caption.top)) {rows.add(new CutSheet.Row("",code(c),-1,-1,c.box));continue;}
   int lenX=lenHeader.box.x(),qtyX=qtyHeader.box.x();
   int tolerance=Math.max(c.box.height()*2,width/22);
   if(h.form)tolerance=Math.max(tolerance,Math.min((qtyX-lenX)*2/5,width/12));
   int lenY=y,qtyY=y,cellVertical=vertical;
   int rowTop=Math.max(caption==null?0:caption.bottom,y-vertical),rowBottom=Math.min(stop,y+vertical);
   if(h.form){
    if(i>0)rowTop=Math.max(lenHeader.box.bottom,(codes.get(i-1).box.y()+y)/2+1);
    if(i+1<codes.size())rowBottom=Math.min(stop,(codes.get(i+1).box.y()+y)/2-1);
    else rowBottom=Math.min(stop,y+Math.max(vertical,c.box.height()*2));
   }
   if(h.form){
    CutSheet.Word mm=unit(words,"MM",y,vertical,lenX,qtyX);
    CutSheet.Word adet=unit(words,"ADET",y,vertical,qtyX,width);
    int mmX=medianUnitX(words,"MM",caption.bottom,stop,lenX,qtyX);
    int adetX=medianUnitX(words,"ADET",caption.bottom,stop,qtyX,width);
    if(mm!=null){lenY=mm.box.y();if(mmX>=0)lenX+=mm.box.x()-mmX;}
    if(adet!=null){qtyY=adet.box.y();if(adetX>=0)qtyX+=adet.box.x()-adetX;}
    if(mm!=null&&adet!=null&&Math.abs(lenY-qtyY)>vertical){lenY=y;qtyY=y;}
    // Avoid adjoining rows and table rules when isolating small printed numeric cells.
    cellVertical=Math.max(5,Math.min(vertical,Math.max(c.box.height(),height/150)));
   }
   // Printed order reports have external and internal length columns. Use the larger verified
   // value for raw paint blank; do not substitute the saw-angle or quantity.
   int n=numeric(words,lenX,tolerance,lenY,cellVertical,false);
   if(h.report){
    List<CutSheet.Word> lengths=new ArrayList<>();
    for(CutSheet.Word w:words)if(key(w.text).equals("UZUNLUK")&&Math.abs(w.box.y()-lenHeader.box.y())<Math.max(w.box.height(),height/150)&&w.box.x()<qtyX)lengths.add(w);
    if(lengths.size()>1){
     int max=-1;boolean complete=true;
     for(CutSheet.Word w:lengths){int v=numeric(words,w.box.x(),tolerance,y,vertical,false);if(v<0)complete=false;max=Math.max(max,v);}
     n=complete?max:-1;
    }
   }
   int qty=numeric(words,qtyX,tolerance,qtyY,cellVertical,true);
   List<CutSheet.Word> name=new ArrayList<>();
   for(CutSheet.Word w:line(words,c,Math.max(c.box.height(),height/180)))if(w.box.left>=c.box.right&&w.box.right<lenX-tolerance)name.add(w);
   String label=join(name).replaceFirst("^[-–—: ]+","").trim();
   CutSheet.Row row=new CutSheet.Row(label,code(c),n,qty,c.box);
   if(h.form){
    int yTop=Math.max(0,rowTop),yBottom=Math.min(height,rowBottom);
    if(yBottom>yTop){
     int half=Math.max(8,Math.min(tolerance,(qtyX-lenX)*2/5));
     row.lengthCell=new CutSheet.Bounds(Math.max(0,lenX-half),yTop,Math.min(width,lenX+half),yBottom);
     row.quantityCell=new CutSheet.Bounds(Math.max(0,qtyX-half),yTop,Math.min(width,qtyX+half),yBottom);
    }
   }else row.quantityCell=new CutSheet.Bounds(Math.max(0,qtyX-tolerance),Math.max(0,qtyY-cellVertical),Math.min(width,qtyX+tolerance),Math.min(height,qtyY+cellVertical));
   rows.add(row);
   if(h.report){
    int limit=Math.min(stop,i+1<codes.size()?codes.get(i+1).box.y()-vertical:y+height/12);
    limit=Math.min(limit,y+height/9);
    for(CutSheet.Word w:words){
     String heading=key(join(line(words,w,Math.max(w.box.height(),height/180))));
     if(w.box.y()>y+vertical&&(heading.startsWith("KANAT DETAY")||heading.startsWith("DIKEY PROFIL")||heading.startsWith("KANAT PROFIL")||heading.startsWith("KASA PROFIL")))limit=Math.min(limit,w.box.y());
    }
    List<CutSheet.Word> extra=new ArrayList<>();
    for(CutSheet.Word w:words)if(w.box.y()>y+vertical&&w.box.y()<limit&&Math.abs(w.box.x()-qtyX)<=tolerance&&CutSheet.number(Collections.singletonList(w),true)>=0)extra.add(w);
    extra.sort(Comparator.comparingInt(w->w.box.y()));
    int last=y;
    for(CutSheet.Word w:extra){
     int ey=w.box.y();if(ey-last<=vertical/2)continue;
     int value=numeric(words,lenX,tolerance,ey,vertical,false);
     boolean complete=value>=0;
     for(CutSheet.Word x:words)if(key(x.text).equals("UZUNLUK")&&Math.abs(x.box.y()-lenHeader.box.y())<Math.max(x.box.height(),height/150)&&x.box.x()<qtyX){
      int v=numeric(words,x.box.x(),tolerance,ey,vertical,false);if(v<0)complete=false;value=Math.max(value,v);
     }
     if(!complete)continue;
     CutSheet.Row continuation=new CutSheet.Row(label,code(c),value,CutSheet.number(Collections.singletonList(w),true),w.box);
     continuation.sharedIdentity=true;rows.add(continuation);last=ey;
    }
   }
  }
  return new Scan(h,rows);
 }
}
