package com.profilkesim.pro;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class DrawingDxf {
 static final String IGNORE = "Yok";
 final List<ProductionFiles.Segment> lines = new ArrayList<>();
 final Set<String> layers = new LinkedHashSet<>();
 double mmPerUnit;
 int unsupported;

 static DrawingDxf read(Reader input) throws IOException {
  DrawingDxf result = new DrawingDxf();
  BufferedReader reader = new BufferedReader(input);
  String section = "", entity = "", layer = "0";
  boolean sectionName = false, units = false;
  double[] coordinates = {Double.NaN,Double.NaN,Double.NaN,Double.NaN};
  List<double[]> vertices = new ArrayList<>();
  int flags = 0, pairs = 0;
  boolean curved = false, nonPlanar = false;
  for (String key; (key=reader.readLine())!=null;) {
   String value=reader.readLine();
   if (value==null || ++pairs>150000 || key.length()>100 || value.length()>2048)
    throw new IOException("DXF çok büyük veya eksik.");
   int code;
   try { code=Integer.parseInt(key.replace("\ufeff","").trim()); }
   catch (NumberFormatException error) { throw new IOException("ASCII DXF bekleniyor."); }
   value=value.trim();
   if (code==0) {
    if ("ENTITIES".equals(section)) {
     if (curved || nonPlanar) result.unsupported++;
     else if ("LINE".equals(entity)) result.add(layer,coordinates);
     else if ("LWPOLYLINE".equals(entity) && vertices.size()>=2) {
      for (int i=1;i<vertices.size();i++) result.polySegment(layer,vertices.get(i-1),vertices.get(i));
      if ((flags&1)!=0) result.polySegment(layer,vertices.get(vertices.size()-1),vertices.get(0));
     } else if (!entity.isEmpty() && !"TEXT".equals(entity) && !"MTEXT".equals(entity) && !"DIMENSION".equals(entity)) result.unsupported++;
    }
    if ("SECTION".equals(value)) sectionName=true;
    if ("ENDSEC".equals(value)) section="";
    entity=value; layer="0"; java.util.Arrays.fill(coordinates,Double.NaN);
    vertices.clear(); flags=0; curved=false; nonPlanar=false;
    continue;
   }
   if (sectionName && code==2) { section=value; sectionName=false; entity=""; continue; }
   if ("HEADER".equals(section)) {
    if (code==9) units="$INSUNITS".equals(value);
    else if (units && code==70) { result.mmPerUnit=units(value); units=false; }
   }
   if (!"ENTITIES".equals(section)) continue;
   try {
    if (code==8) layer=value.isEmpty()?"0":value;
    if ("LINE".equals(entity)) {
     if (code==10) coordinates[0]=Double.parseDouble(value);
     if (code==20) coordinates[1]=Double.parseDouble(value);
     if (code==11) coordinates[2]=Double.parseDouble(value);
     if (code==21) coordinates[3]=Double.parseDouble(value);
    } else if ("LWPOLYLINE".equals(entity)) {
     if (code==70) flags=Integer.parseInt(value);
     if (code==42 && Double.parseDouble(value)!=0) curved=true;
     if (code==10) vertices.add(new double[]{Double.parseDouble(value),Double.NaN});
     if (code==20 && !vertices.isEmpty()) vertices.get(vertices.size()-1)[1]=Double.parseDouble(value);
    }
    if ((code==30 || code==31 || code==38) && Double.parseDouble(value)!=0) nonPlanar=true;
    if ((code==210 || code==220) && Double.parseDouble(value)!=0 || code==230 && Double.parseDouble(value)!=1) nonPlanar=true;
   } catch (NumberFormatException error) { throw new IOException("DXF çizgisinde geçersiz sayı."); }
  }
  if (result.lines.isEmpty()) throw new IOException("Düzenlenebilir LINE veya düz LWPOLYLINE bulunamadı.");
  return result;
 }

 private void polySegment(String layer,double[] a,double[] b) throws IOException { add(layer,new double[]{a[0],a[1],b[0],b[1]}); }

 private void add(String layer,double[] x) throws IOException {
  for(double value:x) if(!Double.isFinite(value)||Math.abs(value)>1e10) throw new IOException("DXF koordinatı geçersiz.");
  if (x[0]==x[2] && x[1]==x[3]) return;
  if (lines.size()>=4000) throw new IOException("DXF çizgi sınırı aşıldı (4000).");
  lines.add(new ProductionFiles.Segment(layer,x[0],x[1],x[2],x[3])); layers.add(layer);
 }

 private static double units(String code) {
  switch (code) { case "1":return 25.4; case "2":return 304.8; case "4":return 1;
   case "5":return 10; case "6":return 1000; default:return 0; }
 }

 double[] bounds(String layer) {
  double[] range={Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY};
  for (ProductionFiles.Segment line:lines) if (layer.equals(line.layer)) {
   range[0]=Math.min(range[0],Math.min(line.x1,line.x2)); range[1]=Math.min(range[1],Math.min(line.y1,line.y2));
   range[2]=Math.max(range[2],Math.max(line.x1,line.x2)); range[3]=Math.max(range[3],Math.max(line.y1,line.y2));
  }
  if (!(range[2]>range[0] && range[3]>range[1])) throw new IllegalArgumentException("Dört kenarlı bir kasa katmanı seçin.");
  return range;
 }

 DrawingDimensions model(String frame,String record,String sash,int width,int height) {
  double[] range=bounds(frame);
  List<int[]> records=new ArrayList<>();
  Set<String> axes=new LinkedHashSet<>();
  List<DrawingDimensions.Panel> panels=new ArrayList<>();
  double epsilon=Math.max(range[2]-range[0],range[3]-range[1])*0.00005;
  boolean[] edges=new boolean[4];
  for (ProductionFiles.Segment line:lines) if (frame.equals(line.layer)) {
   if (Math.abs(line.x2-line.x1)<=epsilon) {
    if (Math.abs(line.x1-range[0])<=epsilon) edges[0]=true;
    if (Math.abs(line.x1-range[2])<=epsilon) edges[1]=true;
   }
   if (Math.abs(line.y2-line.y1)<=epsilon) {
    if (Math.abs(line.y1-range[1])<=epsilon) edges[2]=true;
    if (Math.abs(line.y1-range[3])<=epsilon) edges[3]=true;
   }
  }
  for(boolean found:edges) if(!found) throw new IllegalArgumentException("Kasa katmanında dört düz dış kenar bulunmalı.");
  if (frame.equals(record)||frame.equals(sash)||!IGNORE.equals(record)&&record.equals(sash))
   throw new IllegalArgumentException("Kasa, kayıt ve kanat için farklı katmanlar seçin.");
  double[] datum="KAYIT_EKSEN".equals(record)&&layers.contains("IC_KASA")?bounds("IC_KASA"):range;
  for (ProductionFiles.Segment line:lines) if (record.equals(line.layer)) {
   int x=axis(line.x1,datum[0],datum[2]), x2=axis(line.x2,datum[0],datum[2]);
   int y=axis(line.y1,datum[3],datum[1]), y2=axis(line.y2,datum[3],datum[1]);
   boolean vertical=Math.abs(x-x2)<=100, horizontal=Math.abs(y-y2)<=100;
   if (vertical==horizontal) continue;
   int at=vertical?(x+x2)/2:(y+y2)/2;
   int from=vertical?Math.min(y,y2):Math.min(x,x2);
   int to=vertical?Math.max(y,y2):Math.max(x,x2);
   if (at<=0||at>=1000000||from==to) continue;
   if(records.size()>=120)throw new IllegalArgumentException("Bir poz en fazla 120 kayıt ekseni içerebilir.");
   if (axes.add(vertical+":"+at+":"+from+":"+to)) records.add(vertical?new int[]{at,from,at,to}:new int[]{from,at,to,at});
  }
  List<int[]> ordered=TemaRecordPlacement.orderScannedSegments(records,1000000,0,Collections.emptySortedSet(),Collections.emptySortedSet());
  if (ordered.size()!=records.size()) throw new IllegalArgumentException("Kayıt uçlarının kasaya veya başka kayda oturduğunu kontrol edin. DXF'te kayıt eksenlerini seçin.");
  if (!IGNORE.equals(sash)) {
   for(int[] bay:TemaRecordPlacement.bays(Collections.emptySortedSet(),Collections.emptySortedSet(),ordered,1000000)) {
    for(ProductionFiles.Segment line:lines) if(sash.equals(line.layer)) {
     int x=axis((line.x1+line.x2)/2,datum[0],datum[2]);
     int y=axis((line.y1+line.y2)/2,datum[3],datum[1]);
     if(x>bay[0]&&x<bay[2]&&y>bay[1]&&y<bay[3]) {
      panels.add(new DrawingDimensions.Panel((bay[0]+bay[2])/2,(bay[1]+bay[3])/2,"left")); break;
     }
    }
   }
  }
  return new DrawingDimensions(width,height).withSource("DXF · Kasa "+frame+" · Kayıt "+record+" · Kanat "+sash,
   Collections.emptyList(),Collections.emptyList(),true).withSketch(new DrawingDimensions.Sketch(1,records,panels));
 }

 private static int axis(double p,double start,double end) {
  return (int)Math.round(1000000*Math.max(0,Math.min(1,(p-start)/(end-start))));
 }
}
