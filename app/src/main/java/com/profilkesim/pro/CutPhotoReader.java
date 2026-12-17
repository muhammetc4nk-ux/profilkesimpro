package com.profilkesim.pro;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Log;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;

final class CutPhotoReader {
 private static final String TAG = "ProfilKesimOCR";
 private static final Paint FILTER = new Paint(Paint.FILTER_BITMAP_FLAG);

 static final class Selection {
  final RectF area;
  final float firstDivider, secondDivider;

  Selection(RectF area, float firstDivider, float secondDivider) {
   this.area = area;
   this.firstDivider = firstDivider;
   this.secondDivider = secondDivider;
  }

  boolean usesDividers() { return firstDivider > 0; }
 }

 static final class Result {
  final List<MainActivity.CutRow> rows;
  final Bitmap original, preview;
  final List<RectF> highlights;
  final DrawingDimensions drawing;
  String failure = "";
  PaintDocumentReader.Header paintHeader;
  final java.util.Set<MainActivity.CutRow> verifiedPaintLengths=new java.util.HashSet<>(), verifiedPaintQuantities=new java.util.HashSet<>();

  Result(List<MainActivity.CutRow> rows, Bitmap original, Bitmap preview, List<RectF> highlights) {
   this(rows, original, preview, highlights, null);
  }

  Result(List<MainActivity.CutRow> rows, Bitmap original, Bitmap preview, List<RectF> highlights, DrawingDimensions drawing) {
   this.rows = rows;
   this.original = original;
   this.preview = preview;
   this.highlights = highlights;
   this.drawing = drawing;
  }
 }

 private static final class Candidate {
  final List<CutSheet.Row> rows;
  final TableOcrRegion region;

  Candidate(List<CutSheet.Row> rows, TableOcrRegion region) {
   this.rows = rows;
   this.region = region;
  }

  int score() {
   int score = 0;
   for (CutSheet.Row row : rows) score += 3 + (row.length >= 0 ? 1 : 0) + (row.quantity >= 0 ? 1 : 0);
   return score;
  }

  boolean complete() {
   if (rows.isEmpty()) return false;
   for (CutSheet.Row row : rows) if (row.length < 0 || row.quantity < 0) return false;
   return true;
  }
 }

 private static final class Words {
  final List<CutSheet.Word> elements = new ArrayList<>();
  final List<Float> tilt = new ArrayList<>();

  float angle() {
   if (tilt.size() < 4) return 0;
   Collections.sort(tilt);
   float median = tilt.get(tilt.size() / 2);
   int agreeing = 0;
   for (float angle : tilt) if (Math.abs(angle - median) < 3) agreeing++;
   return agreeing * 3 >= tilt.size() * 2 && Math.abs(median) >= 1.1f && Math.abs(median) <= 16 ? median : 0;
  }
 }

 private CutPhotoReader() {}

 private static MainActivity.CutRow cutRow(CutSheet.Row row, int length, int quantity, Bitmap icon) {
  MainActivity.CutRow cut = new MainActivity.CutRow(row.code, row.name, length, quantity, icon);
  if (row.lengthConflict && row.quantityConflict) cut.readNote = "Ölçü ve adet taramalarda farklı çıktı. Belgeden doğrula.";
  else if (row.lengthConflict) cut.readNote = "Kesim ölçüsü taramalarda farklı çıktı. Belgeden doğrula.";
  else if (row.quantityConflict) cut.readNote = "Kesim adedi taramalarda farklı çıktı. Belgeden doğrula.";
  else if (row.sharedIdentity) cut.readNote = "Kod birleşik hücreden okundu. Bu alt satırın ölçüsünü ve adedini kontrol et.";
  return cut;
 }

 /** Upright, multi-pass OCR dedicated to the painting document intake. */
 static Result scanPaintDocument(Bitmap image, TextRecognizer recognizer) throws InterruptedException {
  if(image==null)return null;
  int longest=Math.max(image.getWidth(),image.getHeight());
  float scale=Math.min(2.5f,3200f/longest);
  Bitmap probe=Bitmap.createScaledBitmap(image,Math.max(1,Math.round(image.getWidth()*scale)),Math.max(1,Math.round(image.getHeight()*scale)),true),bestImage=probe;
  Words bestWords=null;int best=-1;
  try {
   for(int turn=0;turn<4;turn++){
    Bitmap oriented=turn==0?probe:rotate(probe,turn*90);
    Words raw=words(InputImage.fromBitmap(oriented,0),0,0,1,recognizer);
    int score=PaintDocumentReader.orientationScore(raw.elements,oriented.getWidth(),oriented.getHeight());
    if(score>best){if(bestImage!=probe&&bestImage!=oriented)bestImage.recycle();bestImage=oriented;bestWords=raw;best=score;}
    else if(oriented!=probe)oriented.recycle();
   }
   if(bestWords==null)return null;
   // Faint print can defeat raw orientation detection; contrast-check all four directions.
   if(best<100){
    for(int turn=0;turn<4;turn++){
     Bitmap oriented=turn==0?probe:rotate(probe,turn*90);
     Bitmap contrast=localContrast(oriented,false);
     Words read;
     try{read=words(InputImage.fromBitmap(contrast,0),0,0,1,recognizer);}finally{contrast.recycle();}
     int score=PaintDocumentReader.orientationScore(read.elements,oriented.getWidth(),oriented.getHeight());
     if(score>best){if(bestImage!=probe&&bestImage!=oriented)bestImage.recycle();bestImage=oriented;bestWords=read;best=score;}
     else if(oriented!=probe)oriented.recycle();
    }
   }
   float skew=bestWords.angle();
   if(skew!=0&&!PaintDocumentReader.header(bestWords.elements,bestImage.getWidth(),bestImage.getHeight()).form){
    Bitmap straight=rotate(bestImage,-skew);
    Words read=words(InputImage.fromBitmap(straight,0),0,0,1,recognizer);
    if(PaintDocumentReader.orientationScore(read.elements,straight.getWidth(),straight.getHeight())>=best){
     if(bestImage!=probe)bestImage.recycle();bestImage=straight;bestWords=read;
    }else straight.recycle();
   }
   PaintDocumentReader.Scan scan=PaintDocumentReader.parse(bestWords.elements,bestImage.getWidth(),bestImage.getHeight());
   Bitmap clear=localContrast(bestImage,false);
   Words enhanced;
   try{enhanced=words(InputImage.fromBitmap(clear,0),0,0,1,recognizer);}finally{clear.recycle();}
   PaintDocumentReader.Scan second=PaintDocumentReader.parse(enhanced.elements,bestImage.getWidth(),bestImage.getHeight());
   PaintDocumentReader.Header rawHeader=scan.header, enhancedHeader=second.header;
   // Prefer the pass that actually located the numeric columns; use its heading geometry for the other
   // pass, but keep the numbers and code observations independent.
   List<CutSheet.Word> geometry=paintCellCoverage(scan)>=paintCellCoverage(second)?bestWords.elements:enhanced.elements;
   if(scan.header.form||second.header.form){
    if(paintCellCoverage(scan)<paintCellCoverage(second))scan=PaintDocumentReader.parse(bestWords.elements,geometry,bestImage.getWidth(),bestImage.getHeight());
    else if(paintCellCoverage(second)<paintCellCoverage(scan))second=PaintDocumentReader.parse(enhanced.elements,geometry,bestImage.getWidth(),bestImage.getHeight());
   }
   if(!scan.header.recognized()&&!second.header.recognized()){
    if(scan.header.brand.isEmpty()&&second.header.brand.isEmpty())return null;
    Result missing=new Result(Collections.emptyList(),thumbnail(bestImage,2000),thumbnail(bestImage,840),Collections.emptyList());
    missing.paintHeader=scan.header.brand.isEmpty()?second.header:scan.header;
    missing.failure="Albert Genau belgesi algılandı, profil tablosu başlıkları okunamadı. Profil tablosunun yakın çekimini veya PDF dosyasını ekleyin.";
    return missing;
   }
   PaintDocumentReader.Header header=rawHeader.recognized()?rawHeader:enhancedHeader;
   PaintDocumentReader.Header other=rawHeader.recognized()?enhancedHeader:rawHeader;
   if(header.customer.isEmpty())header.customer=other.customer;
   boolean colorConflict=!header.color.isEmpty()&&!other.color.isEmpty()&&!header.color.equals(other.color);
   if(header.color.isEmpty())header.color=other.color;
   else if(colorConflict)header.color="";
   if(header.system.isEmpty())header.system=other.system;
   if(header.color.isEmpty()&&!colorConflict){
    // Handwritten RAL often sits along the right edge of the photographed sheet.
    // Inspect original colour margins separately; never infer a code from arbitrary digits.
    java.util.Set<String> colors=new java.util.HashSet<>();
    int w=bestImage.getWidth(),h=bestImage.getHeight();
    for(CutSheet.Bounds margin:new CutSheet.Bounds[]{
      new CutSheet.Bounds(w*2/3,0,w,h),
      new CutSheet.Bounds(0,h*3/4,w,h),
      new CutSheet.Bounds(0,0,w/3,h)}){
     List<CutSheet.Word> rawMargin=extract(bestImage,pixels(bestImage),null,margin,1.3f,recognizer);
     String color=PaintDocumentReader.readColor(rawMargin,h);
     if(!color.isEmpty())colors.add(color);
     if(margin.right-margin.left<h/2){
      Bitmap strip=Bitmap.createBitmap(bestImage,margin.left,margin.top,margin.right-margin.left,margin.height());
      try{
       for(int angle:new int[]{90,270}){
        Bitmap turned=rotate(strip,angle);
        try{String side=PaintDocumentReader.readColor(words(InputImage.fromBitmap(turned,0),0,0,1,recognizer).elements,turned.getHeight());
         if(!side.isEmpty())colors.add(side);
        }finally{turned.recycle();}
       }
      }finally{if(strip!=bestImage)strip.recycle();}
     }
    }
    if(colors.size()==1)header.color=colors.iterator().next();
   }
   // Prefer the perspective-corrected six-column form, including merged pair rows.
   Result form=null;
   if(header.form){
    CutSheet.Bounds caption=CutSheet.cuttingCaption(bestWords.elements);
    if(caption==null)caption=CutSheet.unitFormHeading(bestWords.elements);
    if(caption==null)caption=CutSheet.cuttingCaption(enhanced.elements);
    if(caption==null)caption=CutSheet.unitFormHeading(enhanced.elements);
    if(caption!=null){
     List<CutSheet.Word> evidence=new ArrayList<>(geometry);
     List<CutSheet.Word> alternative=geometry==bestWords.elements?enhanced.elements:bestWords.elements;
     for(CutSheet.Word word:alternative)if(word.text.trim().matches("(?i)B[0-9]{5}(?:[-–—:].*)?"))evidence.add(word);
     form=scanUnitForm(bestImage,thumbnail(bestImage,2000),caption,0,recognizer,evidence);
    }
   }
   List<CutSheet.Row> merged=new ArrayList<>();
   // Preserve independently found codes and rows; conflicting values require review.
   for(CutSheet.Row row:scan.rows)merged.add(row);
   for(CutSheet.Row row:second.rows){
    CutSheet.Row match=null;
    for(CutSheet.Row a:merged)if(a.code.equals(row.code)&&Math.abs(a.identity.y()-row.identity.y())<=Math.max(a.identity.height(),row.identity.height())*2){match=a;break;}
    if(match==null)merged.add(row);
    else{
     int length=agreement(match.length,row.length),qty=agreement(match.quantity,row.quantity);
     CutSheet.Row joined=new CutSheet.Row(match.name.isEmpty()?row.name:match.name,match.code,length,qty,match.identity);
     joined.lengthConflict=match.length>=0&&row.length>=0&&length<0;
     joined.quantityConflict=match.quantity>=0&&row.quantity>=0&&qty<0;
     joined.lengthCell=match.lengthCell!=null?match.lengthCell:row.lengthCell;joined.quantityCell=match.quantityCell!=null?match.quantityCell:row.quantityCell;
     merged.set(merged.indexOf(match),joined);
    }
   }
   merged.sort(java.util.Comparator.comparingInt(r->r.identity.y()));
   Result independently=paintResult(merged,bestImage,recognizer);
   Result result=form!=null?form:independently;
   if(form!=null){
    java.util.Map<String,Integer> formCounts=new java.util.HashMap<>(),independentCounts=new java.util.HashMap<>();
    for(MainActivity.CutRow row:form.rows)formCounts.merge(row.code,1,Integer::sum);
    for(MainActivity.CutRow row:independently.rows)independentCounts.merge(row.code,1,Integer::sum);
    for(MainActivity.CutRow row:form.rows){
     // Only cross-fill a unique profile row; a merged code can describe two distinct cuts.
     if(formCounts.getOrDefault(row.code,0)!=1||independentCounts.getOrDefault(row.code,0)!=1)continue;
     for(MainActivity.CutRow otherRow:independently.rows)if(otherRow.code.equals(row.code)){
      int length=agreement(row.length,otherRow.length),quantity=agreement(row.qty,otherRow.qty);
      if(form.verifiedPaintLengths.contains(row))length=row.length;
      if(form.verifiedPaintQuantities.contains(row))quantity=row.qty;
      if(!form.verifiedPaintLengths.contains(row)&&row.length>=0&&otherRow.length>=0&&length<0)row.readNote=(row.readNote+" Ölçü okumaları uyuşmadı.").trim();
      if(!form.verifiedPaintQuantities.contains(row)&&row.qty>=0&&otherRow.qty>=0&&quantity<0)row.readNote=(row.readNote+" Adet okumaları uyuşmadı.").trim();
      // A conflict in either pass must stay unresolved.
      if(!form.verifiedPaintLengths.contains(row)){if(!row.readNote.contains("Ölçü okumaları uyuşmadı")&&!row.readNote.contains("Kesim ölçüsü taramalarda farklı")&&!row.readNote.contains("Ölçü ve adet taramalarda")&&!otherRow.readNote.contains("Kesim ölçüsü taramalarda farklı")&&!otherRow.readNote.contains("Ölçü ve adet taramalarda"))row.length=length;else row.length=-1;}
      if(!form.verifiedPaintQuantities.contains(row)){if(!row.readNote.contains("Adet okumaları uyuşmadı")&&!row.readNote.contains("Kesim adedi taramalarda farklı")&&!row.readNote.contains("Ölçü ve adet taramalarda")&&!otherRow.readNote.contains("Kesim adedi taramalarda farklı")&&!otherRow.readNote.contains("Ölçü ve adet taramalarda"))row.qty=quantity;else row.qty=-1;}
      break;
     }
    }
    // Add absent codes, not ambiguous extra subrows of a code already present in the grid.
    for(MainActivity.CutRow row:independently.rows)if(!formCounts.containsKey(row.code)){
     row.readNote=(row.readNote+" Ek okumada bulunan satır; belgeden kontrol edin.").trim();result.rows.add(row);
    }
   }
   result.paintHeader=header;
   for(MainActivity.CutRow row:result.rows){
    row.manufacturer=header.brand;row.system=header.system;row.paintCustomer=header.customer;row.paintColor=header.color;
    if(header.report)row.readNote=(row.readNote+" İş emri: dış/iç uzunluk farklıysa büyük ölçü seçilir; belgeden doğrulayın.").trim();
   }
   if(result.rows.isEmpty())result.failure="Profil kesim tablosu okunamadı. Yakın çekim veya PDF ile tekrar tara.";
   return result;
  }finally{
   // Result may retain the upright bitmap as its source/preview; do not recycle it here.
   if(probe!=image&&probe!=bestImage)probe.recycle();
  }
 }

 private static int paintCellCoverage(PaintDocumentReader.Scan scan){
  int n=scan.header.form?1:0;for(CutSheet.Row row:scan.rows){if(row.lengthCell!=null)n++;if(row.quantityCell!=null)n++;}return n;
 }
 private static Result paintResult(List<CutSheet.Row> rows,Bitmap image,TextRecognizer recognizer) throws InterruptedException {
  Result result=result(new Candidate(rows,null),thumbnail(image,2000),image,recognizer);
  Bitmap contrast=localContrast(image,false);
  try{
   CutTableGrid.Pixels pixels=pixels(contrast);
   for(int i=0;i<rows.size();i++){
    CutSheet.Row source=rows.get(i);MainActivity.CutRow target=result.rows.get(i);
    if(target.length<0&&!source.lengthConflict)target.length=recoverPaintCell(image,contrast,pixels,source.lengthCell,false,recognizer);
    if(target.qty<0&&!source.quantityConflict)target.qty=recoverPaintCell(image,contrast,pixels,source.quantityCell,true,recognizer);
   }
  }finally{contrast.recycle();}
  return result;
 }

 static Result scan(Bitmap original, InputImage file, RectF crop, TextRecognizer recognizer) throws InterruptedException {
  Bitmap source = original == null || crop == null ? original : crop(original, crop);
  Bitmap thumb = thumbnail(original, 840);
  if (source == null) {
   Words words = words(file, 0, 0, 1, recognizer);
   int height = 0;
   for (CutSheet.Word word : words.elements) height = Math.max(height, word.box.bottom + 1);
   return result(new Candidate(CutSheet.read(words.elements, 0, height), null), null, null, recognizer);
  }
  for (int turn = 0; turn < 4; turn++) {
   Bitmap oriented = turn == 0 ? source : rotate(source, turn * 90);
   CutTableGrid.Pixels pixels = pixels(oriented);
   TableOcrRegion region = TableOcrRegion.find(pixels, oriented.getWidth(), oriented.getHeight());
   Candidate isolated = isolated(oriented, region, recognizer);
   Words raw = words(InputImage.fromBitmap(oriented, 0), 0, 0, 1, recognizer);
   Candidate clean = candidate(raw, oriented);
   Candidate best = prefer(isolated, clean);
   CutSheet.Bounds caption = CutSheet.cuttingCaption(raw.elements);
   if (caption != null) {
    Result form = scanUnitForm(oriented, thumb, caption, best.rows.size(), recognizer);
    if (form != null) return form;
   }
   if (!best.complete() && (turn % 2 == 0 || best.score() > 0)) {
    best = prefer(best, enhanced(oriented, recognizer));
   }
   float skew = raw.angle();
   if (skew != 0 && !best.complete()) {
    Bitmap straight = rotate(oriented, -skew);
    Words levelWords = words(InputImage.fromBitmap(straight, 0), 0, 0, 1, recognizer);
    Candidate leveled = candidate(levelWords, straight);
    if (!leveled.complete()) {
     TableOcrRegion levelRegion = TableOcrRegion.find(pixels(straight), straight.getWidth(), straight.getHeight());
     leveled = prefer(leveled, isolated(straight, levelRegion, recognizer));
     leveled = prefer(leveled, enhanced(straight, recognizer));
    }
    if (!leveled.complete() && !best.complete()) {
     Result recovered = scanRuledWithoutHeading(straight, thumb, levelWords,
      Math.max(best.rows.size(), leveled.rows.size()), recognizer);
     if (recovered != null) return recovered;
    }
    if (leveled.score() > best.score()) return result(leveled, thumb, straight, recognizer);
    straight.recycle();
   }
   if (!best.complete()) {
    Result recovered = scanRuledWithoutHeading(oriented, thumb, raw, best.rows.size(), recognizer);
    if (recovered != null) return recovered;
   }
   if (!best.complete() || (best.rows.size() <= 2 && oriented.getHeight() > oriented.getWidth() * 1.6f)) {
    Result document = scanDocument(oriented, thumb, crop != null, raw, best.rows.size(), recognizer);
    if (document != null) return document;
   }
   if (best.score() > 0) return result(best, thumb, oriented, recognizer);
   if (turn > 0) oriented.recycle();
  }
  return new Result(Collections.emptyList(), thumb, thumb, Collections.emptyList());
 }

 private static Result scanDocument(Bitmap image, Bitmap thumb, boolean selected, Words raw, int previousRows,
                                    TextRecognizer recognizer) throws InterruptedException {
  Bitmap page = paperImage(image);
  Bitmap normalized = localContrast(page);
  try {
   Words clear = words(InputImage.fromBitmap(normalized, 0), 0, 0, 1, recognizer);
   CutSheet.Bounds caption = CutSheet.cuttingCaption(clear.elements);
   if (caption == null) caption = CutSheet.unitFormHeading(clear.elements);
   if (caption == null && page != image) {
    Words paperWords = words(InputImage.fromBitmap(page, 0), 0, 0, 1, recognizer);
    caption = CutSheet.cuttingCaption(paperWords.elements);
    if (caption == null) caption = CutSheet.unitFormHeading(paperWords.elements);
   }
   if (caption != null) {
    Result form = scanUnitForm(page, thumb, caption, previousRows, recognizer);
    if (form != null) return form;
   }
   if (previousRows > 0) return null;
   Candidate table = candidate(clear, page);
   if (!table.rows.isEmpty()) return result(table, thumb, page, recognizer);
   Candidate direct = new Candidate(CutSheet.readFreeList(raw.elements, selected), null);
   Candidate enhanced = new Candidate(CutSheet.readFreeList(clear.elements, selected), null);
   if (!enhanced.rows.isEmpty() && enhanced.score() >= direct.score()) return result(enhanced, thumb, page, recognizer);
   return direct.rows.isEmpty() ? null : result(direct, thumb, image, recognizer);
  } finally {
   normalized.recycle();
  }
 }

 private static Result scanUnitForm(Bitmap image, Bitmap thumb, CutSheet.Bounds caption, int previousRows,
                                   TextRecognizer recognizer) throws InterruptedException {
  return scanUnitForm(image,thumb,caption,previousRows,recognizer,null);
 }

 private static Result scanUnitForm(Bitmap image,Bitmap thumb,CutSheet.Bounds caption,int previousRows,
                                    TextRecognizer recognizer,List<CutSheet.Word> paintWords)throws InterruptedException {
  float scale = Math.min(1f, Math.min(610f / image.getWidth(), 1450f / image.getHeight()));
  Bitmap small = Bitmap.createScaledBitmap(image, Math.max(1, Math.round(image.getWidth() * scale)),
   Math.max(1, Math.round(image.getHeight() * scale)), true);
  int[][] grey = greyRows(small);
  if (small != image) small.recycle();
  CutSheet.Bounds anchor = new CutSheet.Bounds(Math.round(caption.left * scale), Math.round(caption.top * scale),
   Math.round(caption.right * scale), Math.round(caption.bottom * scale));
  CutFormGeometry layout = CutFormGeometry.find(grey, anchor);
  if (layout == null || layout.columns.size() != 7) return null;
  float[] from = layout.corners.clone();
  for (int i = 0; i < from.length; i++) from[i] /= scale;
  int width = Math.round(Math.max(from[2] - from[0], from[4] - from[6]));
  int height = Math.round(Math.max(from[5] - from[3], from[7] - from[1]));
  if (width < 200 || height < 120 || width > 3100 || height > 3100) return null;
  Matrix mapping = new Matrix();
  if (!mapping.setPolyToPoly(from, 0, new float[]{0, 0, width, 0, width, height, 0, height}, 0, 4)) return null;
  int[] x = new int[7];
  for (int i = 0; i < x.length; i++) {
   float[] point = {layout.columns.get(i).position / scale, layout.columnSampleY / scale};
   mapping.mapPoints(point);
   x[i] = Math.max(0, Math.min(width, Math.round(point[0])));
   if (i > 0 && x[i] - x[i - 1] < 18) return null;
  }
  List<Integer> bandEdges = new ArrayList<>(), bandIndices = new ArrayList<>();
  for (int i = 1; i < layout.rows.size(); i++) {
   float[] point = {layout.rowSampleX / scale, layout.rows.get(i).position / scale};
   mapping.mapPoints(point);
   int y = Math.round(point[1]);
   if (y > 0 && y < height - 8 && (bandEdges.isEmpty() || y - bandEdges.get(bandEdges.size() - 1) >= 15)) {bandEdges.add(y);bandIndices.add(i);}
  }
  if (bandEdges.size() < 4) return null;
  bandEdges.add(height); bandIndices.add(layout.rows.size()-1);
  Bitmap form = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
  Canvas flat = new Canvas(form);
  flat.drawColor(Color.WHITE);
  flat.drawBitmap(image, mapping, FILTER);
  Bitmap cleaned = localContrast(form, false);
  try {
   Canvas clean = new Canvas(cleaned);
   Paint eraser = new Paint();
   eraser.setColor(Color.WHITE);
   for (int y : bandEdges) clean.drawRect(0, y - 4f, width, y + 4f, eraser);
   int bodyTop = bandEdges.get(0);
   CutTableGrid.Pixels pixels = pixels(cleaned);
   List<CutSheet.Word> unitLength = formColumn(cleaned, pixels, x, 3, bodyTop, recognizer);
   List<CutSheet.Word> unitCount = formColumn(cleaned, pixels, x, 5, bodyTop, recognizer);
   if (unitHits(unitLength, "MM") < 2 || unitHits(unitCount, "ADET") < 2) {
    // The already recognized Albert form has a known six-column schema. Allow
    // the original page's unit words to validate a faint rectified unit column.
    if(paintWords==null || unitHits(paintWords,"MM")<2 || unitHits(paintWords,"ADET")<2){
     form.recycle();
     return null;
    }
   }
   List<CutSheet.Word> data = new ArrayList<>();
   for (int field : new int[]{1, 2, 4}) data.addAll(formColumn(cleaned, pixels, x, field, bodyTop, recognizer));
   boolean[] shared=null;
   if(paintWords!=null){
    // OCR on the original page often recognizes a code that the narrow column
    // misses. Project only explicit codes into their physical row, never numbers.
    for(CutSheet.Word word:paintWords){
     if(!word.text.trim().matches("(?i)B[0-9]{5}(?:[-–—:].*)?"))continue;
     RectF box=new RectF(word.box.left,word.box.top,word.box.right,word.box.bottom);
     mapping.mapRect(box);
     int cy=Math.round(box.centerY());
     if(box.centerX()<=x[1]||box.centerX()>=x[2])continue;
     for(int j=1;j<bandEdges.size();j++)if(cy>bandEdges.get(j-1)&&cy<bandEdges.get(j)){
      boolean hasCode=false;
      for(CutSheet.Word w:data)if(w.box.y()>bandEdges.get(j-1)&&w.box.y()<bandEdges.get(j)
       &&w.box.x()>x[1]&&w.box.x()<x[2]&&w.text.matches("(?i).*B[0-9]{5}.*")){hasCode=true;break;}
      if(!hasCode)data.add(new CutSheet.Word(word.text,new CutSheet.Bounds(Math.max(x[1]+1,Math.round(box.left)),Math.round(box.top),Math.min(x[2]-1,Math.round(box.right)),Math.round(box.bottom)),word.confidence));
      break;
     }
    }
    shared=new boolean[bandEdges.size()];
    for(int j=1;j+1<bandEdges.size();j++)shared[j]=layout.sharedName(grey,bandIndices.get(j));
   }
   List<CutSheet.Row> rows = CutSheet.readUnitForm(data, x, bandEdges, pixels(form), width,shared);
   if (rows.size() <= previousRows || rows.size() < 2) {
    form.recycle();
    return null;
   }
   List<MainActivity.CutRow> cuts = new ArrayList<>();
   List<RectF> highlights = new ArrayList<>();
   java.util.Set<MainActivity.CutRow> verifiedLengths=new java.util.HashSet<>(),verifiedQty=new java.util.HashSet<>();
   for (CutSheet.Row row : rows) {
    int length=row.length,quantity=row.quantity;
    boolean preciseLength=false,preciseQty=false;
    int band=-1;
    if(row.lengthCell!=null){
     int cy=row.lengthCell.y();
     for(int j=1;j<bandEdges.size();j++)if(cy>bandEdges.get(j-1)&&cy<bandEdges.get(j)
        &&bandIndices.get(j)==bandIndices.get(j-1)+1){band=bandIndices.get(j-1);break;}
    }
    if(paintWords!=null&&band>=1&&band+1<layout.rows.size()){
     int l=readPrecisePaintCell(image,layout.cell(band,2),scale,false,recognizer,length>=0);
     int q=readPrecisePaintCell(image,layout.cell(band,4),scale,true,recognizer,quantity>=0);
     // A cell with a verified zero glyph is independent of the full-page OCR.
     if(l>=0){preciseLength=true;length=agreement(length,l);}
     if(q>=0){preciseQty=true;quantity=agreement(quantity,q);}
     if(length<0&&preciseLength)row.lengthConflict=true;
     if(quantity<0&&preciseQty)row.quantityConflict=true;
    }
    if(length<0&&!row.lengthConflict)length=paintWords==null?retryFormNumber(cleaned,pixels,row.lengthCell,false,recognizer):recoverPaintCell(form,cleaned,pixels,row.lengthCell,false,recognizer);
    if(quantity<0&&!row.quantityConflict)quantity=paintWords==null?retryFormNumber(cleaned,pixels,row.quantityCell,true,recognizer):recoverPaintCell(form,cleaned,pixels,row.quantityCell,true,recognizer);
    if(paintWords==null&&length<0&&!row.lengthConflict)length=retryFormNumber(form,pixels(form),row.lengthCell,false,recognizer);
    if(paintWords==null&&quantity<0&&!row.quantityConflict)quantity=retryFormNumber(form,pixels(form),row.quantityCell,true,recognizer);
    Bitmap icon = valid(row.section, form) ? thumbnail(Bitmap.createBitmap(form, row.section.left, row.section.top,
     row.section.right - row.section.left, row.section.height()), 720) : null;
    if (icon != null) highlights.add(normalized(row.section, form));
    if (valid(row.lengthCell, form)) highlights.add(normalized(row.lengthCell, form));
    if (valid(row.quantityCell, form)) highlights.add(normalized(row.quantityCell, form));
    MainActivity.CutRow cut=cutRow(row,length,quantity,icon);
    if(preciseLength)verifiedLengths.add(cut);if(preciseQty)verifiedQty.add(cut);
    cuts.add(cut);
   }
   Bitmap preview = thumbnail(form, 840);
   if (preview != form) form.recycle();
   Result result=new Result(cuts,thumb,preview,highlights);
   result.verifiedPaintLengths.addAll(verifiedLengths);result.verifiedPaintQuantities.addAll(verifiedQty);
   return result;
  } finally {
   cleaned.recycle();
  }
 }

 private static int readPrecisePaintCell(Bitmap image,float[] bounds,float layoutScale,boolean quantity,
                                         TextRecognizer recognizer,boolean alreadyRead)throws InterruptedException {
  for(int i=0;i<bounds.length;i++)bounds[i]/=layoutScale;
  // Remove the four table rules before magnifying the digits. The numeric glyph
  // is centered in the cell, with ample whitespace to either side.
  float[] inside=new float[8];
  float[][] uv={{.12f,.15f},{.88f,.15f},{.88f,.85f},{.12f,.85f}};
  for(int i=0;i<4;i++){
   float u=uv[i][0],v=uv[i][1];
   for(int k=0;k<2;k++)inside[i*2+k]=(1-v)*((1-u)*bounds[k]+u*bounds[2+k])+v*((1-u)*bounds[6+k]+u*bounds[4+k]);
  }
  int w=220,h=Math.max(80,Math.min(260,Math.round(w * (float)Math.hypot(inside[6]-inside[0],inside[7]-inside[1])/(float)Math.max(1,Math.hypot(inside[2]-inside[0],inside[3]-inside[1])))));
  Matrix transform=new Matrix();
  if(!transform.setPolyToPoly(inside,0,new float[]{0,0,w,0,w,h,0,h},0,4))return -1;
  Bitmap patch=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
  try{
   Canvas canvas=new Canvas(patch);canvas.drawColor(Color.WHITE);canvas.drawBitmap(image,transform,FILTER);
   int[][] grey=greyRows(patch,false);
   // A valid printed zero is detected even if the text recognizer omits it.
   boolean zero=PaintCellInk.zero(grey);
   if(alreadyRead)return zero?0:-1;
   int found=CutSheet.number(words(InputImage.fromBitmap(patch,0),0,0,1,recognizer).elements,quantity);
   for(int strength:new int[]{2,3,5,8}){
    int[][] ink=PaintCellInk.normalize(grey,strength);
    for(int y=0;y<h;y++)patch.setPixels(ink[y],0,w,0,y,w,1);
    int value=CutSheet.number(words(InputImage.fromBitmap(patch,0),0,0,1,recognizer).elements,quantity);
    if(value>=0){if(found>=0&&found!=value)return -1;found=value;}
   }
   return zero&&found>0?-1:found>=0?found:zero?0:-1;
  }finally{patch.recycle();}
 }

 /** Re-read an individually isolated numeric cell at enlarged scale, in original and local ink variants. */
 private static int recoverPaintCell(Bitmap original,Bitmap contrast,CutTableGrid.Pixels pixels,CutSheet.Bounds cell,
                                   boolean quantity,TextRecognizer model)throws InterruptedException{
  if(!valid(cell,original))return -1;
  int insetX=Math.max(1,(cell.right-cell.left)/16),insetY=Math.max(1,cell.height()/12);
  float[] rect={cell.left+insetX,cell.top+insetY,cell.right-insetX,cell.top+insetY,
   cell.right-insetX,cell.bottom-insetY,cell.left+insetX,cell.bottom-insetY};
  int specific=readPrecisePaintCell(original,rect,1f,quantity,model,false);
  int normal=retryFormNumber(contrast,pixels,cell,quantity,model);
  int raw=retryFormNumber(original,pixels(original),cell,quantity,model);
  // A positive/zero disagreement is never resolved by guessing.
  int found=-1;
  for(int value:new int[]{specific,normal,raw})if(value>=0){if(found>=0&&value!=found)return -1;found=value;}
  return found;
 }

 private static List<CutSheet.Word> formColumn(Bitmap image, CutTableGrid.Pixels pixels, int[] x, int field,
                                               int top, TextRecognizer recognizer) throws InterruptedException {
  int inset = Math.max(4, image.getWidth() / 130);
  CutSheet.Bounds box = new CutSheet.Bounds(x[field] + inset, top, x[field + 1] - inset, image.getHeight());
  return extract(image, pixels, null, box, 1.7f, recognizer);
 }

 private static int unitHits(List<CutSheet.Word> words, String unit) {
  int matches = 0;
  for (CutSheet.Word word : words) if (CutSheet.identity(word.text).equals(unit)) matches++;
  return matches;
 }

 private static int retryFormNumber(Bitmap image, CutTableGrid.Pixels pixels, CutSheet.Bounds cell,
                                    boolean quantity, TextRecognizer recognizer) throws InterruptedException {
  if (!valid(cell, image)) return -1;
  if (ZeroCell.matches(pixels, image.getWidth(), cell, true)) return 0;
  int wide = retry(image, pixels, null, cell, quantity, recognizer);
  int insetX = (cell.right - cell.left) / 5, insetY = cell.height() / 5;
  CutSheet.Bounds center = new CutSheet.Bounds(cell.left + insetX, cell.top + insetY,
   cell.right - insetX, cell.bottom - insetY);
  List<CutSheet.Word> read = extract(image, pixels, null, center, 3.4f, recognizer);
  for (CutSheet.Word word : read) {
   if (word.box.left <= center.left + 2 || word.box.right >= center.right - 2) return wide;
  }
  return agreement(wide, CutSheet.number(read, quantity));
 }

 private static int[][] greyRows(Bitmap image) { return greyRows(image, false); }

 private static int[][] greyRows(Bitmap image, boolean ignoreBlueNotes) {
  int w = image.getWidth(), h = image.getHeight();
  int[][] grey = new int[h][w];
  for (int y = 0; y < h; y++) {
   int[] values = grey[y];
   image.getPixels(values, 0, w, 0, y, w, 1);
   for (int x = 0; x < w; x++) {
    int c = values[x], r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
    values[x] = ignoreBlueNotes && b - r >= 10 && b - g >= 4 ? 255 : (3 * r + 6 * g + b) / 10;
   }
  }
  return grey;
 }

 private static Bitmap paperImage(Bitmap original) {
  int longest = Math.max(original.getHeight(), original.getWidth());
  int limit = Math.min(3000, Math.round(longest * Math.min(1f, 1500f / original.getWidth())));
  Bitmap image = thumbnail(original, limit);
  Bitmap probe = thumbnail(image, 470);
  int[][] grey = greyRows(probe);
  int width = probe.getWidth(), height = probe.getHeight();
  int first = 0, last = 0, start = -1, previous = 0;
  for (int y = 0; y < height; y++) {
   int pale = 0;
   for (int x = width / 4; x < width * 3 / 4; x++) if (grey[y][x] >= 158) pale++;
   if (pale > width * .32f) {
    if (start < 0 || y - previous > 6) start = y;
    previous = y;
    if (y - start > last - first) {
     first = start;
     last = y;
    }
   }
  }
  if (probe != image) probe.recycle();
  if (last - first < height * .35f || last - first > height * .91f) return image;
  int top = Math.max(0, (first - 5) * image.getHeight() / height);
  int bottom = Math.min(image.getHeight(), (last + 7) * image.getHeight() / height);
  return Bitmap.createBitmap(image, 0, top, image.getWidth(), bottom - top);
 }

 static Bitmap localContrast(Bitmap source) { return localContrast(source, false); }

 private static Bitmap localContrast(Bitmap source, boolean ignoreBlueNotes) {
  int w = source.getWidth(), h = source.getHeight(), radius = Math.max(7, w / 95);
  int[][] grey = greyRows(source, ignoreBlueNotes), horizontal = new int[h][w];
  int[] sum = new int[w], row = new int[w];
  Bitmap output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
  int diameter = radius * 2 + 1;
  for (int y = 0; y < h; y++) {
   int total = grey[y][0] * radius;
   for (int i = 0; i <= radius; i++) total += grey[y][Math.min(i, w - 1)];
   for (int x = 0; x < w; x++) {
    horizontal[y][x] = total / diameter;
    total += grey[y][Math.min(w - 1, x + radius + 1)] - grey[y][Math.max(0, x - radius)];
   }
  }
  for (int i = -radius; i <= radius; i++) {
   int[] line = horizontal[Math.max(0, Math.min(h - 1, i))];
   for (int x = 0; x < w; x++) sum[x] += line[x];
  }
  for (int y = 0; y < h; y++) {
   int[] add = horizontal[Math.min(h - 1, y + radius + 1)], drop = horizontal[Math.max(0, y - radius)];
   for (int x = 0; x < w; x++) {
    int ink = Math.max(0, sum[x] / diameter - grey[y][x] - 3);
    int level = Math.max(0, 255 - ink * 10);
    row[x] = Color.rgb(level, level, level);
    sum[x] += add[x] - drop[x];
   }
   output.setPixels(row, 0, w, 0, y, w, 1);
  }
  return output;
 }

 private static Candidate enhanced(Bitmap image, TextRecognizer recognizer) throws InterruptedException {
  Bitmap highContrast = contrast(image);
  try {
   return candidate(words(InputImage.fromBitmap(highContrast, 0), 0, 0, 1, recognizer), image);
  } finally {
   highContrast.recycle();
  }
 }

 private static Result scanRuledWithoutHeading(Bitmap image, Bitmap thumb, Words raw, int previousRows,
                                               TextRecognizer recognizer) throws InterruptedException {
  TableOcrRegion area = TableOcrRegion.findWithoutHeading(pixels(image), image.getWidth(), image.getHeight());
  if (area == null || CutSheet.hasNonCutHeading(raw.elements, area.box)) return null;
  CutSheet.Bounds areaBox = area.box;
  Bitmap table = Bitmap.createBitmap(image, areaBox.left, areaBox.top, areaBox.right - areaBox.left, areaBox.height());
  int first = area.columnEdge(1) - areaBox.left, second = area.columnEdge(2) - areaBox.left;
  Candidate best = selectedColumns(table, first, second, area.cropped(), true, recognizer);
  if (!best.complete()) {
   best = prefer(best, selectedColumns(table, first, second, null, true, recognizer));
  }
  return best.rows.size() > previousRows ? result(best, thumb, table, recognizer) : null;
 }

 private static Candidate prefer(Candidate first, Candidate second) {
  if (!first.rows.isEmpty() && first.rows.size() == second.rows.size()) {
   List<CutSheet.Row> merged = new ArrayList<>();
   for (int i = 0; i < first.rows.size(); i++) {
    CutSheet.Row a = first.rows.get(i), b = second.rows.get(i);
    if ((!a.code.isEmpty() && !b.code.isEmpty() && !a.code.equals(b.code))
      || Math.abs(a.identity.y() - b.identity.y()) > Math.max(a.identity.height(), b.identity.height())
      || !(CutSheet.identity(a.name).equals(CutSheet.identity(b.name)) || (!a.code.isEmpty() && a.code.equals(b.code)))) {
     return first.score() >= second.score() ? first : second;
    }
    boolean lengthConflict = a.lengthConflict || b.lengthConflict || (a.length >= 0 && b.length >= 0 && a.length != b.length);
    boolean countConflict = a.quantityConflict || b.quantityConflict || (a.quantity >= 0 && b.quantity >= 0 && a.quantity != b.quantity);
    CutSheet.Row row = new CutSheet.Row(a.name, a.code.isEmpty() ? b.code : a.code,
     lengthConflict ? -1 : agreement(a.length, b.length), countConflict ? -1 : agreement(a.quantity, b.quantity), a.identity);
    row.lengthConflict = lengthConflict;
    row.quantityConflict = countConflict;
    row.section = a.section == null ? b.section : a.section;
    row.lengthCell = a.lengthCell == null ? b.lengthCell : a.lengthCell;
    row.quantityCell = a.quantityCell == null ? b.quantityCell : a.quantityCell;
    merged.add(row);
   }
   return new Candidate(merged, first.region);
  }
  return first.score() >= second.score() ? first : second;
 }

 static Result scanColumns(Bitmap original, Selection selection, TextRecognizer recognizer) throws InterruptedException {
  Bitmap table = crop(original, selection.area);
  int width = table.getWidth(), height = table.getHeight();
  int first = Math.round(selection.firstDivider * width), second = Math.round(selection.secondDivider * width);
  if (first < 12 || second - first < 12 || width - second < 12) {
   throw new IllegalArgumentException("Tablo sütunları tarama için çok dar.");
  }
  TableOcrRegion cleanup = TableOcrRegion.selected(pixels(table), width, height, first, second);
  Candidate best = selectedColumns(table, first, second, cleanup, false, recognizer);
  if (!best.complete()) {
   best = prefer(best, selectedColumns(table, first, second, null, false, recognizer));
  }
  return result(best, thumbnail(original, 840), table, recognizer);
 }

 private static Candidate selectedColumns(Bitmap table, int first, int second, TableOcrRegion cleanup, boolean auto,
                                          TextRecognizer recognizer) throws InterruptedException {
  int[] edges = {0, first, second, table.getWidth()};
  CutTableGrid.Pixels pixels = pixels(table);
  List<CutSheet.Word> words = new ArrayList<>();
  for (int i = 0; i < 3; i++) {
   CutSheet.Bounds column = new CutSheet.Bounds(edges[i], 0, edges[i + 1], table.getHeight());
   words.addAll(extract(table, pixels, cleanup, column, 1.35f, recognizer));
  }
  List<CutSheet.Row> rows = auto
   ? CutSheet.readRuledWithoutHeading(words, table.getWidth(), table.getHeight(), first, second, pixels)
   : CutSheet.readSelectedColumns(words, table.getWidth(), table.getHeight(), first, second, pixels);
  return new Candidate(rows, cleanup);
 }

 private static int agreement(int a, int b) { return a < 0 ? b : b < 0 || a == b ? a : -1; }

 /** Determine upright orientation from actual printed text before sending coordinates to AI. */
 static Bitmap orientProfilePage(Bitmap original, TextRecognizer recognizer) throws InterruptedException {
  Bitmap small = thumbnail(original, 2200);
  int best = -1, bestTurn = 0, baseline = 0;
  try {
   for (int turn = 0; turn < 4; turn++) {
    Bitmap probe = turn == 0 ? small : rotate(small, turn * 90);
    try {
     Words read = words(InputImage.fromBitmap(probe, 0), 0, 0, 1, recognizer);
     int score = LogikalLocalReader.orientationScore(read.elements,probe.getHeight());
     if (turn == 0) baseline = score;
     if (score > best) { best = score; bestTurn = turn; }
    } finally { if (probe != small) probe.recycle(); }
   }
  } finally { if (small != original) small.recycle(); }
  return bestTurn != 0 && best >= baseline + Math.max(8, baseline / 8) ? rotate(original, bestTurn * 90) : original;
 }

 static boolean isLogikalReport(Bitmap image, TextRecognizer recognizer) throws InterruptedException {
  Bitmap probe = thumbnail(image, 1800);
  try {
   Words raw = words(InputImage.fromBitmap(probe, 0), 0, 0, 1, recognizer);
   boolean title = false, maker = false;
   for (CutSheet.Word word : raw.elements) {
    String key = ProfileScanDetails.key(word.text);
    title |= key.contains("OPTIMIZASYONU");
    maker |= key.contains("ORGADATA") || key.contains("LOGIKAL");
   }
   return maker || title && !LogikalHeaders.read(raw.elements, probe.getHeight()).isEmpty();
  } finally { if (probe != image) probe.recycle(); }
 }

 /** Read report identity independently at enlarged header and footer scale.
  * The job number and page number may be in different regions. */
 private static List<CutSheet.Word> withLogikalFooter(Bitmap image,List<CutSheet.Word> raw,TextRecognizer model)
   throws InterruptedException {
  LogikalLocalReader.Document doc=LogikalLocalReader.document(raw);
  if (doc.page>0 && !doc.reference.isEmpty()) return raw;
  int w=image.getWidth(),h=image.getHeight();
  List<CutSheet.Word> result=new ArrayList<>(raw);
  Bitmap enhanced=contrast(image);
  try {
   int[][] regions={{0,650,1000,1000},{350,0,1000,330}};
   for (int i=0;i<regions.length;i++) {
    if (i==0 && doc.page>0 || i==1 && !doc.reference.isEmpty()) continue;
    int[] r=regions[i];
    CutSheet.Bounds area=new CutSheet.Bounds(w*r[0]/1000,h*r[1]/1000,w*r[2]/1000,h*r[3]/1000);
    float zoom=Math.max(1f,Math.min(5f,3200f/Math.max(area.right-area.left,area.height())));
    List<CutSheet.Word> focused=extract(enhanced,pixels(enhanced),null,area,zoom,model);
    LogikalLocalReader.Document detail=LogikalLocalReader.document(focused);
    if (i==0 && detail.page>0 || i==1 && !detail.reference.isEmpty()) {
     // Prefer the clearer isolated OCR in its region; do not retain duplicate footer tokens.
     for (CutSheet.Word label:focused) {
      String key=ProfileScanDetails.key(label.text);
      if (i==0 && !key.startsWith("SAYFA") || i==1 && !key.contains("NUMARAS")) continue;
      result.removeIf(word->word.box.x()>=area.left && word.box.x()<area.right &&
       Math.abs(word.box.y()-label.box.y())<=Math.max(word.box.height(),label.box.height()));
     }
    }
    result=LogikalLocalReader.stitch(result,focused);
   }
   return result;
  } finally {enhanced.recycle();}
 }

 /** A second, independent reader for actual stock-bar pieces. Never uses the generic table parser. */
 static Result scanLocalLogikal(Bitmap image, TextRecognizer recognizer, String reason) throws InterruptedException {
  if (image == null) return null;
  Words raw = words(InputImage.fromBitmap(image, 0), 0, 0, 1, recognizer);
  LogikalLocalReader.Report report = LogikalLocalReader.read(raw.elements, image.getWidth(), image.getHeight());
  if (!report.document.logikal) return null;
  List<CutSheet.Word> baseWords = withLogikalFooter(image, raw.elements, recognizer);
  report = LogikalLocalReader.read(baseWords, image.getWidth(), image.getHeight());
  if (report.pieces.isEmpty() || LogikalLocalReader.missingAngles(report)) {
   float scale = Math.min(2f, 3000f / Math.max(image.getWidth(), image.getHeight()));
   Bitmap enlarged = scale > 1 ? Bitmap.createScaledBitmap(image, Math.round(image.getWidth()*scale),
    Math.round(image.getHeight()*scale), true) : image;
   Bitmap enhanced = contrast(enlarged);
   try {
    Words clearer = words(InputImage.fromBitmap(enhanced,0),0,0,scale > 1 ? scale : 1,recognizer);
    LogikalLocalReader.Report retry = LogikalLocalReader.read(withLogikalFooter(image,clearer.elements,recognizer),image.getWidth(),image.getHeight());
    report = retry.pieces.size() > report.pieces.size() ? LogikalLocalReader.supplementAngles(retry,report) : LogikalLocalReader.supplementAngles(report,retry);
   } finally {
    enhanced.recycle();
    if (enlarged != image) enlarged.recycle();
   }
  }
  if (report.pieces.isEmpty()) {
   // Sparse continuation pages contain stock bars just below the report title.
   // Zoom that region separately while retaining the original footer/job evidence.
   int y = -1;
   for (CutSheet.Word word : raw.elements)
    if (ProfileScanDetails.key(word.text).contains("OPTIMIZASYONU")) { y = word.box.top; break; }
   int top = Math.max(0, y < 0 ? 0 : y - image.getHeight()/30);
   int bottom = Math.min(image.getHeight(), top + image.getHeight()/2);
   if (bottom - top > 30) {
    CutSheet.Bounds region = new CutSheet.Bounds(0,top,image.getWidth(),bottom);
    float zoom = Math.max(1f,Math.min(3f,3200f/Math.max(image.getWidth(),bottom-top)));
    List<CutSheet.Word> focused = new ArrayList<>(extract(image,pixels(image),null,region,zoom,recognizer));
    for (CutSheet.Word word : baseWords) if (word.box.y() < top || word.box.y() >= bottom) focused.add(word);
    LogikalLocalReader.Report retry = LogikalLocalReader.read(focused,image.getWidth(),image.getHeight());
    if (retry.pieces.size() > report.pieces.size()) report = retry;
   }
  }
  List<MainActivity.CutRow> rows = new ArrayList<>();
  for (LogikalLocalReader.Piece piece : report.pieces) {
   MainActivity.CutRow row = new MainActivity.CutRow(piece.code,"",piece.length,piece.quantity,null);
   row.logikal = true; row.localPartial = true; row.position = piece.position; row.positionBox = piece.positionBox; row.sourceVerified=true;
   row.leftAngle = piece.leftAngle; row.rightAngle = piece.rightAngle;
   row.continuation = piece.continuation; row.reportRef = report.document.reference;
   row.reportLastCode=report.document.lastHeaderCode;
   row.reportPage = report.document.page; row.reportPages = report.document.pages;
   if (!row.code.isEmpty()) row.manufacturer = "ASAŞ";
   row.readNote = "Gemini kullanılamadı. " + (reason != null && reason.startsWith("Gemini") && reason.length() < 180 ? reason + " " : "") + "Cihazdan kısmi LogiKal okuması; eksik kesimleri, adetleri ve açıları belgeyle karşılaştırın.";
   rows.add(row);
  }
  focusLogikalAngles(image,rows,recognizer);
  Result result = new Result(rows,thumbnail(image,2000),thumbnail(image,640),Collections.emptyList());
  result.failure = reason;
  return result;
 }

 /** Read dense labels in overlapping tiles, not only whole-width strips.
  * Missing positions no longer prevent reading the angles or locating a cut. */
 private static boolean needsLogikalDetail(MainActivity.CutRow row) {
  return row.logikal && row.length>0 && (row.code.isEmpty() || row.position.isEmpty() || row.positionBox==null
   || row.qty<=0 || row.leftAngle.isEmpty() || row.rightAngle.isEmpty()
   || row.leftAngleFromOutline || row.rightAngleFromOutline);
 }

 private static void focusLogikalAngles(Bitmap image, List<MainActivity.CutRow> rows, TextRecognizer model)
   throws InterruptedException {
  boolean localOnly=rows.isEmpty() || rows.stream().allMatch(row->row.localPartial);
  // Always inspect every band once to catch cuts omitted entirely by the model.
  int w=image.getWidth(),h=image.getHeight();
  List<CutSheet.Word> base=withLogikalFooter(image,words(InputImage.fromBitmap(image,0),0,0,1,model).elements,model);
  List<CutSheet.Word> tiled=new ArrayList<>();
  // Zoom both halves of each horizontal band. The 20% overlap preserves
  // labels split at tile boundaries, then coordinates are stitched together.
  int[][] bands={{0,280},{210,490},{420,700},{630,910},{820,1000}};
  int[][] columns={{0,610},{390,1000}};
  long deadline=android.os.SystemClock.elapsedRealtime()+42000;
  Bitmap enhanced=contrast(image);
  try {
   for (int pass=0;pass<2;pass++) for (int[] band:bands) {
    if (android.os.SystemClock.elapsedRealtime()>=deadline) break;
    boolean relevant=localOnly || pass==0;
    for (MainActivity.CutRow row:rows) if (needsLogikalDetail(row)) {
     if (row.positionBox!=null) {
      if (row.positionBox[0]<band[1] && row.positionBox[2]+35>band[0]) relevant=true;
     } else if (row.groupTop<0 || row.groupBottom<0 || row.groupTop<band[1] && row.groupBottom>band[0]) relevant=true;
    }
    if (!relevant) continue;
    for (int[] col:columns) {
     if (android.os.SystemClock.elapsedRealtime()>=deadline) break;
     CutSheet.Bounds region=new CutSheet.Bounds(w*col[0]/1000,h*band[0]/1000,w*col[1]/1000,h*band[1]/1000);
     float zoom=Math.max(1f,Math.min(7f,2800f/Math.max(region.right-region.left,region.height())));
     // Preserve faint small characters, using a second contrast view where time allows.
     Bitmap source=pass==0?image:enhanced;
     tiled=LogikalLocalReader.stitch(tiled,extract(source,pixels(source),null,region,zoom,model));
    }
   }
  } finally { enhanced.recycle(); }
  // High-resolution header column and per-bar strips. OCR on the entire
  // page cannot reliably resolve a tiny "(0°)" or "1 x" on a 3-pixel line.
  long detailDeadline=android.os.SystemClock.elapsedRealtime()+55000;
  Bitmap contrastView=inkContrast(image);
  try {
   CutTableGrid.Pixels detailPixels=pixels(contrastView);
   for (int top=0;top<1000;top+=250) {
    if (android.os.SystemClock.elapsedRealtime()>detailDeadline) break;
    CutSheet.Bounds region=new CutSheet.Bounds(0,h*top/1000,w*45/100,h*Math.min(1000,top+320)/1000);
    float zoom=Math.max(1f,Math.min(7f,3000f/Math.max(region.right,region.height())));
    tiled=LogikalLocalReader.stitch(tiled,extract(contrastView,detailPixels,null,region,zoom,model));
   }
   // Re-read uncertain group headers at line resolution, before spending
   // the remaining budget on bar endpoints. A code and its right-side name
   // are recognized separately and merged in original coordinates.
   List<CutSheet.Word> headingWords=LogikalLocalReader.stitch(tiled,base);
   List<Integer> headingYs=new ArrayList<>();
   List<LogikalHeaders.Header> knownHeadings=LogikalHeaders.read(headingWords,h);
   for (CutSheet.Word word:headingWords) if (ProfileScanDetails.key(word.text).startsWith("ASAS")) {
    int y=word.box.y()*1000/h;
    if(LogikalHeaders.near(knownHeadings,y).isEmpty() && headingYs.stream().noneMatch(old->Math.abs(old-y)<12))headingYs.add(y);
   }
   for (MainActivity.CutRow row:rows) if(row.code.isEmpty() && row.groupTop>=0) {
    int y=row.groupTop+5;
    if(LogikalHeaders.near(knownHeadings,y).isEmpty() && headingYs.stream().noneMatch(old->Math.abs(old-y)<18))headingYs.add(y);
   }
   long headerStart=android.os.SystemClock.elapsedRealtime(),headerDeadline=headerStart+24000;
   if(rows.stream().anyMatch(row->row.code.isEmpty())) for(int y:headingYs) {
    if(android.os.SystemClock.elapsedRealtime()>headerDeadline)break;
    int top=Math.max(0,h*(y-15)/1000),bottom=Math.min(h,h*(y+22)/1000);
    if(bottom-top<5)continue;
    for(int[] col:new int[][]{{0,48},{45,100}}) {
     if(android.os.SystemClock.elapsedRealtime()>headerDeadline)break;
     CutSheet.Bounds region=new CutSheet.Bounds(w*col[0]/100,top,w*col[1]/100,bottom);
     float zoom=Math.max(1f,Math.min(8f,2800f/Math.max(region.right-region.left,region.height())));
     tiled=LogikalLocalReader.stitch(tiled,extract(image,pixels(image),null,region,zoom,model));
    }
   }
   detailDeadline+=android.os.SystemClock.elapsedRealtime()-headerStart;
   List<Integer> visited=new ArrayList<>();
   for (MainActivity.CutRow row:rows) {
    if (android.os.SystemClock.elapsedRealtime()>detailDeadline || visited.size()>=12) break;
    if (!needsLogikalDetail(row) || row.positionBox==null) continue;
    int[] box=row.positionBox;
    int center=(box[0]+box[2])/2;
    int charH=Math.max(5,box[2]-box[0]);
    if (visited.stream().anyMatch(y->Math.abs(y-center)<charH*2)) continue;
    visited.add(center);
    int top=Math.max(0,h*(box[0]-charH*2)/1000);
    int bottom=Math.min(h,h*(box[2]+charH*6)/1000);
    if (bottom-top<8) continue;
    // 3 overlapping columns keep the glyphs large while avoiding clipping
    // a segment angle at a tile edge.
    for (int[] col:new int[][]{{0,430},{285,715},{570,1000}}) {
     if (android.os.SystemClock.elapsedRealtime()>detailDeadline) break;
     CutSheet.Bounds region=new CutSheet.Bounds(w*col[0]/1000,top,w*col[1]/1000,bottom);
     float zoom=Math.max(1f,Math.min(9f,3000f/Math.max(region.right-region.left,region.height())));
     tiled=LogikalLocalReader.stitch(tiled,extract(contrastView,detailPixels,null,region,zoom,model));
    }
   }
  } finally {contrastView.recycle();}
  // Keep the original report and headings for exact profile identity.
  List<CutSheet.Word> merged=LogikalLocalReader.stitch(tiled,base);
  LogikalLocalReader.Report report=LogikalLocalReader.read(merged,w,h);
  LogikalLocalReader.mergeDocument(report.document,LogikalLocalReader.document(base));
  List<LogikalLocalReader.Piece> locatedPieces=new ArrayList<>(report.pieces);
  for (MainActivity.CutRow row:rows) if (needsLogikalDetail(row)) {
   for (LogikalLocalReader.Piece p:LogikalLocalReader.locateByPrintedLength(merged,w,h,row.length,row.position,row.code))
    if (locatedPieces.stream().noneMatch(q->LogikalLocalReader.sameLocation(q.positionBox,p.positionBox))) locatedPieces.add(p);
  }
  List<LogikalLocalReader.Piece> local=readEndpointCrops(image,merged,locatedPieces,model);
  int footer=LogikalLocalReader.footerTop(merged,h)*1000/h;
  List<LogikalLocalReader.Piece> available=new ArrayList<>(local);
  List<LogikalLocalReader.Piece> plainPieces=LogikalLocalReader.read(base,w,h).pieces;
  List<LogikalLocalReader.Piece> zoomPieces=LogikalLocalReader.read(tiled,w,h).pieces;
  List<int[]> claimed=new ArrayList<>();
  List<LogikalHeaders.Header> verifiedHeadings=LogikalHeaders.read(merged,h);
  for (MainActivity.CutRow row:rows) {
   if (row.reportRef.isEmpty()) row.reportRef=report.document.reference;
   if (row.reportPage<1 && report.document.page>0) {row.reportPage=report.document.page;row.reportPages=report.document.pages;}
   if (!report.document.lastHeaderCode.isEmpty()) row.reportLastCode=report.document.lastHeaderCode;
   if (row.code.isEmpty() && row.reportPage>1 && row.positionBox!=null) {
    boolean headingBefore=false;
    for (CutSheet.Word word:merged) if (ProfileScanDetails.key(word.text).startsWith("ASAS")
      && word.box.y()*1000/h<row.positionBox[0]) {headingBefore=true;break;}
    if (!headingBefore) row.continuation=true;
   }
   if(row.code.isEmpty() && !row.continuation) {
    String recovered=LogikalLocalReader.recoverProfileCode(local,row.length,row.position,row.groupTop,row.groupBottom,verifiedHeadings);
    if(!recovered.isEmpty()) {
     row.code=recovered;row.name="";row.manufacturer="ASAŞ";row.icon=null;row.sectionBox=null;
     row.readNote=row.readNote.replace("Profil grup başlığı doğrulanamadı; kodu ve adı kontrol edin.","").trim();
     row.readNote=(row.readNote+" Profil kodu aynı ölçü/poz ve belge başlığından eşleşti; kontrol edin.").trim();
    }
   }
   boolean hadVerified=row.sourceVerified;
   int[] oldBox=row.positionBox;
   LogikalLocalReader.Piece match=LogikalLocalReader.physicalPiece(available,row.length,row.position,row.code,oldBox);
   if (match==null && !localOnly && oldBox!=null && oldBox[2]<footer) {
    LogikalLocalReader.Piece correction=LogikalLocalReader.verifiedMeasureCorrection(plainPieces,zoomPieces,row.length,row.position,row.code,oldBox);
    if (correction!=null && claimed.stream().noneMatch(b->LogikalLocalReader.sameLocation(b,correction.positionBox))) {
     String old=ShopDimensions.mm(row.length);
     row.length=correction.length;
     row.readNote=(row.readNote+" Ölçü "+old+" mm yerine iki bağımsız okumada "+ShopDimensions.mm(row.length)+" mm olarak okundu; doğrulayın.").trim();
     match=LogikalLocalReader.physicalPiece(available,row.length,row.position,row.code,correction.positionBox);
     if (match==null) match=correction;
    }
   }
   if (match!=null) available.remove(match);
   if (match==null && oldBox!=null && oldBox[2]<footer && (!hadVerified || needsLogikalDetail(row)))
    match=LogikalLocalReader.focusedPiece(merged,w,h,row.length,row.position,row.code,oldBox);
   boolean alreadyClaimed=false;
   if (!localOnly && match!=null && match.positionBox!=null)
    for (int[] claimedBox:claimed) if (LogikalLocalReader.sameLocation(claimedBox,match.positionBox)) {alreadyClaimed=true;break;}
   if (match!=null && match.positionBox!=null && match.positionBox[2]<footer && !alreadyClaimed) {
    claimed.add(match.positionBox);
    applyMeasuredEvidence(row,match);
    row.sourceVerified=true;
   } else {
    if (!hadVerified || oldBox==null || oldBox[2]>=footer) {
     row.sourceVerified=false;row.positionBox=null;
     row.readNote=(row.readNote+" Kesimin kaynak konumu bağımsız taramada bulunamadı; ölçü ve açıyı belgeyle karşılaştırın.").trim();
    }
    if (needsLogikalDetail(row)) {
     LogikalLocalReader.Piece evidence=LogikalLocalReader.measuredEvidence(local,row.length,row.position,row.code,null);
     if (evidence!=null) applyMeasuredEvidence(row,new LogikalLocalReader.Piece(evidence.length,-1,evidence.position,evidence.code,
       evidence.continuation,null,evidence.leftAngle,evidence.rightAngle,evidence.leftOutline,evidence.rightOutline));
    }
   }
  }

  if (localOnly || !local.isEmpty()) {
   // The earlier implementation only improved existing rows. Add independently
   // found pieces with explicit length/reference/position that were missed in pass one.
   for (LogikalLocalReader.Piece p:local) {
    if (p.code.isEmpty() && !p.continuation) continue;
    boolean located=false;
    for (MainActivity.CutRow row:rows) if (LogikalLocalReader.sameLocation(row.positionBox,p.positionBox)) {
     located=true;
     if (row.length!=p.length) row.readNote=(row.readNote+" Ölçü iki okumada farklı; belgeden kontrol edin.").trim();
     break;
    }
    if (located) continue;
    if (!localOnly) {
     // Cloud can aggregate several equal segments; never append another
     // copy based on uncertain coordinates or increase its quantity.
     boolean sameMeasure=false;
     for (MainActivity.CutRow existing:rows) if (existing.length==p.length) {
      sameMeasure=true;break;
     }
     if (sameMeasure || p.code.isEmpty() || p.quantity<=0 || p.leftAngle.isEmpty() || p.rightAngle.isEmpty()) continue;
    }
    MainActivity.CutRow row=new MainActivity.CutRow(p.code,"",p.length,p.quantity,null);
    row.logikal=true;row.localPartial=true;row.position=p.position;row.positionBox=p.positionBox;row.sourceVerified=true;
    row.leftAngle=p.leftAngle;row.rightAngle=p.rightAngle;row.continuation=p.continuation;
    row.leftAngleFromOutline=p.leftOutline;row.rightAngleFromOutline=p.rightOutline;
    row.reportRef=report.document.reference;row.reportPage=report.document.page;row.reportPages=report.document.pages;
    row.reportLastCode=report.document.lastHeaderCode;
    if (!p.code.isEmpty()) row.manufacturer="ASAŞ";
    row.readNote="Cihazın ayrıntılı taramasında bulunan kesim; belgeyle karşılaştırın.";
    rows.add(row);
   }
   if (localOnly) rows.sort(java.util.Comparator.comparingInt((MainActivity.CutRow row)->row.positionBox==null?1001:row.positionBox[0])
    .thenComparingInt(row->row.positionBox==null?1001:row.positionBox[1]));
  }
  // If the exact catalogue has no code, preserve the report's printed
  // cross-section as a visibly unverified fallback, not an invented profile.
  java.util.Map<String,Bitmap> sourceSections=new java.util.HashMap<>();
  for (MainActivity.CutRow row:rows) {
   if (!row.sourceVerified || row.icon!=null || OptimizationCatalog.find(row.code,row.manufacturer,row.system,row.name)!=null) continue;
   int[] region=LogikalLocalReader.sectionRegion(local,merged,w,h,row.positionBox);
   if (region==null) continue;
   int left=region[1]*w/1000,top=region[0]*h/1000,right=region[3]*w/1000,bottom=region[2]*h/1000;
   if (right-left<4 || bottom-top<4) continue;
   String key=java.util.Arrays.toString(region);
   row.icon=sourceSections.get(key);
   if (row.icon==null) {
    Bitmap cropped=Bitmap.createBitmap(image,left,top,right-left,bottom-top);
    float scale=Math.min(3f,650f/Math.max(cropped.getWidth(),cropped.getHeight()));
    row.icon=Bitmap.createScaledBitmap(cropped,Math.max(1,Math.round(cropped.getWidth()*scale)),Math.max(1,Math.round(cropped.getHeight()*scale)),true);
    if (row.icon!=cropped && cropped!=image) cropped.recycle();
    sourceSections.put(key,row.icon);
   }
   row.sectionBox=region;
  }

 }

 /** Dedicated endpoint OCR: broad tiles still leave tiny zero/degree glyphs
  * unreadable; cut the left and right label into separate small images. */
 private static List<LogikalLocalReader.Piece> readEndpointCrops(Bitmap image,List<CutSheet.Word> words,
   List<LogikalLocalReader.Piece> pieces,TextRecognizer model) throws InterruptedException {
  if (pieces.isEmpty() || pieces.stream().noneMatch(p->p.leftAngle.isEmpty() || p.rightAngle.isEmpty())) return pieces;
  int w=image.getWidth(),h=image.getHeight();
  long deadline=android.os.SystemClock.elapsedRealtime()+45000;
  Bitmap ink=inkContrast(image);
  List<LogikalLocalReader.Piece> result=new ArrayList<>();
  int attempts=0;
  try {
   for (LogikalLocalReader.Piece p:pieces) {
    String left=p.leftAngle,right=p.rightAngle;
    boolean leftOutline=false,rightOutline=false;
    for (boolean isLeft:new boolean[]{true,false}) {
     if (!(isLeft?left:right).isEmpty()) continue;
     LogikalLocalReader.EndRegion end=LogikalLocalReader.endpointRegion(words,w,h,p,isLeft);
     if (end==null || !valid(end.angle,image)) continue;
     String angle="";boolean conflict=false;
     if (android.os.SystemClock.elapsedRealtime()<deadline && attempts<40) {
     attempts++;
     CutSheet.Bounds b=end.angle;
     float scale=Math.max(2f,Math.min(12f,600f/Math.max(b.right-b.left,b.height())));
     String raw=LogikalLocalReader.angleFromCrop(extract(image,pixels(image),null,b,scale,model));
     String enhanced="";
     if (android.os.SystemClock.elapsedRealtime()<deadline)
      enhanced=LogikalLocalReader.angleFromCrop(extract(ink,pixels(ink),null,b,scale,model));
     angle=recoveredAngle(raw,enhanced);
     conflict=!raw.isEmpty()&&!enhanced.isEmpty()&&angle.isEmpty();
     }
     boolean outline=!conflict && angle.isEmpty() && LogikalLocalReader.squareEnd(pixels(ink),w,h,end,isLeft);
     if (outline) angle="0";
     if (isLeft) {left=angle;leftOutline=outline;}else {right=angle;rightOutline=outline;}
    }
    result.add(new LogikalLocalReader.Piece(p.length,p.quantity,p.position,p.code,p.continuation,p.positionBox,left,right,leftOutline,rightOutline));
   }
   return result;
  } finally {ink.recycle();}
 }

 private static void applyMeasuredEvidence(MainActivity.CutRow row,LogikalLocalReader.Piece match) {
  if (match==null) return;
  if (!match.position.isEmpty() && (row.position.isEmpty() || match.positionBox!=null && !row.position.equals(match.position))) {
   row.position=match.position;
   row.readNote=(row.readNote+" Poz, aynı ölçünün belge etiketinden doğrulandı.").trim();
  }
  if (!match.code.isEmpty() && !LogikalHeaders.sameCode(row.code,match.code)) {
   row.continuation=false;
   row.code=match.code;row.name="";row.manufacturer="ASAŞ";row.icon=null;row.sectionBox=null;
   row.readNote=(row.readNote.replace("Profil grup başlığı doğrulanamadı; kodu ve adı kontrol edin.","")+" Profil kodu aynı ölçü/poz başlığından doğrulandı.").trim();
  }
  if (match.positionBox!=null) row.positionBox=match.positionBox;
  else if (row.leftAngle.isEmpty() || row.rightAngle.isEmpty())
   row.readNote=(row.readNote+" Aynı profil/poz/ölçüdeki tekrarların uçları karşılaştırıldı; kesmeden önce doğrulayın.").trim();
  if (row.qty<=0 && match.quantity>0) row.qty=match.quantity;
  // Each end must be printed independently. Never mirror the other end.
  if (match.positionBox!=null && ((!match.leftOutline && !match.leftAngle.isEmpty() && !row.leftAngle.isEmpty() && !sameAngle(match.leftAngle,row.leftAngle))
      || (!match.rightOutline && !match.rightAngle.isEmpty() && !row.rightAngle.isEmpty() && !sameAngle(match.rightAngle,row.rightAngle))))
   row.readNote=(row.readNote+" Yazılı açı ile ilk okuma farklı; kaynak uç etiketini kontrol edin.").trim();
  if (row.leftAngle.isEmpty() || row.leftAngleFromOutline || match.positionBox!=null) applyEndpoint(row,true,match.leftAngle,match.leftOutline);
  if (row.rightAngle.isEmpty() || row.rightAngleFromOutline || match.positionBox!=null) applyEndpoint(row,false,match.rightAngle,match.rightOutline);
 }

 private static boolean sameAngle(String a,String b) {
  try {return new java.math.BigDecimal(a.replace(',','.')).compareTo(new java.math.BigDecimal(b.replace(',','.')))==0;}
  catch (NumberFormatException invalid) {return a.equals(b);}
 }

 private static void applyEndpoint(MainActivity.CutRow row,boolean left,String angle,boolean outline) {
  if (!outline) {applyPrintedEnd(row,left,angle);return;}
  if (left && row.leftAngle.isEmpty()) {row.leftAngle=angle;row.leftAngleFromOutline=true;}
  if (!left && row.rightAngle.isEmpty()) {row.rightAngle=angle;row.rightAngleFromOutline=true;}
 }

 private static void applyPrintedEnd(MainActivity.CutRow row, boolean left, String angle) {
  if (angle.isEmpty()) return;
  if (left) { row.leftAngle=angle; row.leftAngleFromOutline=false; }
  else { row.rightAngle=angle; row.rightAngleFromOutline=false; }
  String label=left?"Sol":"Sağ";
  row.readNote=row.readNote.replace(label+" 90°: düz uç çiziminden; kesmeden önce doğrulayın.","").replace(label+" 0°: düz uç çiziminden; kesmeden önce doğrulayın.","").trim();
 }

 private static String recoveredAngle(String first, String second) {
  return first.isEmpty() ? second : second.isEmpty() || first.equals(second) ? first : "";
 }

 /** Secondary OCR reads names from matching rows, and rejects angle-only crops. */
 static void enrichProfileRows(Bitmap image, List<MainActivity.CutRow> rows, TextRecognizer recognizer)
   throws InterruptedException {
  if (rows.isEmpty()) return;
  Words raw = words(InputImage.fromBitmap(image, 0), 0, 0, 1, recognizer);
  boolean logikal = rows.stream().anyMatch(row -> row.logikal);
  List<CutSheet.Row> local = logikal ? Collections.emptyList() : candidate(raw, image).rows;
  if (logikal) {
   List<CutSheet.Word> documentWords = rows.stream().anyMatch(row -> row.reportPage < 1)
    ? withLogikalFooter(image, raw.elements, recognizer) : raw.elements;
   LogikalLocalReader.Report localReport = LogikalLocalReader.read(documentWords, image.getWidth(), image.getHeight());
   List<LogikalLocalReader.Piece> anglePieces = localReport.pieces;
   // Small angle labels can be lost on the first pass. Make one bounded,
   // contrast-enhanced OCR pass only when the model left an end unreadable.
   if (rows.stream().anyMatch(row -> row.qty <= 0 || row.leftAngle.isEmpty() || row.rightAngle.isEmpty())
     && Math.max(image.getWidth(), image.getHeight()) < 3200) {
    float scale = Math.min(2f,3200f/Math.max(image.getWidth(),image.getHeight()));
    Bitmap enlarged = Bitmap.createScaledBitmap(image,Math.round(image.getWidth()*scale),Math.round(image.getHeight()*scale),true);
    Bitmap enhanced = contrast(enlarged);
    try {
     Words clearer = words(InputImage.fromBitmap(enhanced,0),0,0,scale,recognizer);
     anglePieces = LogikalLocalReader.read(clearer.elements,image.getWidth(),image.getHeight()).pieces;
    } finally { enhanced.recycle(); if (enlarged != image) enlarged.recycle(); }
   }
   for (MainActivity.CutRow row : rows) {
    LogikalLocalReader.Piece original=LogikalLocalReader.measuredEvidence(localReport.pieces,row.length,row.position,row.code,row.positionBox);
    LogikalLocalReader.Piece enhanced=LogikalLocalReader.measuredEvidence(anglePieces,row.length,row.position,row.code,row.positionBox);
    // Different OCR passes can disagree; only use a compatible reading.
    if (original!=null && enhanced!=null && (!original.position.equals(enhanced.position)
      || !LogikalHeaders.sameCode(original.code,enhanced.code))) {
     row.readNote=(row.readNote+" Ölçüye ait iki bağımsız okuma farklı; kaynak etiketi kontrol edin.").trim();
    } else if (original!=null || enhanced!=null) {
     LogikalLocalReader.Piece chosen=original==null?enhanced:original;
     String left=recoveredAngle(original==null?"":original.leftAngle,enhanced==null?"":enhanced.leftAngle);
     String right=recoveredAngle(original==null?"":original.rightAngle,enhanced==null?"":enhanced.rightAngle);
     int qty=chosen.quantity;
     if (qty<=0 && enhanced!=null) qty=enhanced.quantity;
     if (original!=null && enhanced!=null && original.quantity>0 && enhanced.quantity>0 && original.quantity!=enhanced.quantity) qty=-1;
     int[] box=chosen.positionBox!=null?chosen.positionBox:enhanced==null?null:enhanced.positionBox;
     applyMeasuredEvidence(row,new LogikalLocalReader.Piece(chosen.length,qty,chosen.position,chosen.code,chosen.continuation,box,left,right));
    }
    LogikalLocalReader.Document doc=localReport.document;
    if (row.reportRef.isEmpty() && !doc.reference.isEmpty()) row.reportRef=doc.reference;
    if (row.reportPage<1 && doc.page>0) { row.reportPage=doc.page;row.reportPages=doc.pages; }
    // A group header inferred from an approximate AI box is not proof of
    // its identity. Keep the code until an independently measured piece resolves it.
   }

   java.util.Set<String> printedPositions=new java.util.HashSet<>(), reportedPositions=new java.util.HashSet<>();
   for (LogikalLocalReader.Piece piece:localReport.pieces) printedPositions.add(piece.position);
   for (MainActivity.CutRow row:rows) if (!row.position.isEmpty()) reportedPositions.add(row.position);
   if (printedPositions.size()>1 && reportedPositions.size()==1 && rows.size()>2)
    for (MainActivity.CutRow row:rows) if (LogikalLocalReader.measuredEvidence(localReport.pieces,row.length,row.position,row.code,row.positionBox)==null) {
     row.position="";
     row.readNote=(row.readNote+" Belgede birden fazla poz var; bu etiketi yeniden doğrulayın.").trim();
    }

  }
  if (logikal) focusLogikalAngles(image,rows,recognizer);
  for (MainActivity.CutRow row : rows) {
   String code = ProfileScanDetails.key(row.code);
   String name = ProfileScanDetails.name(row.code, row.name);
   CutSheet.Row match = null;
   boolean ambiguous = false;
   for (CutSheet.Row other : local) {
    if (row.length < 0 || row.qty < 0 || row.length != other.length || row.qty != other.quantity) continue;
    if (!code.isEmpty() ? !code.equals(ProfileScanDetails.key(other.code)) :
      name.isEmpty() || !ProfileScanDetails.key(name).equals(ProfileScanDetails.key(other.name))) continue;
    if (match != null) { ambiguous = true; break; }
    match = other;
   }
   if (!ambiguous && match != null && name.isEmpty()) row.name = ProfileScanDetails.name(row.code, match.name);
   if (row.icon != null && row.sectionBox != null) {
    int[] box = ProfileScanDetails.cropBounds(row.sectionBox, image.getWidth(), image.getHeight(), false);
    if (box != null) {
     int angles = 0;
     for (CutSheet.Word word : raw.elements) {
      if (word.box.x() < box[0] || word.box.x() > box[2] || word.box.y() < box[1] || word.box.y() > box[3]) continue;
      String key = ProfileScanDetails.key(word.text);
      if (key.matches("45|90|135|0")) angles++;
     }
     if (angles >= 2) {
      row.icon = null;
      row.readNote = (row.readNote + " Kesim açısı görseli profil kesiti olarak kullanılmadı.").trim();
     }
    }
   }
   if (row.icon == null && !ambiguous && match != null && match.explicitSection && valid(match.section, image)) {
    CutSheet.Bounds b = match.section;
    row.icon = thumbnail(Bitmap.createBitmap(image,b.left,b.top,b.right-b.left,b.height()),720);
    row.sectionBox = null;
   }
   if (row.icon == null && (!row.logikal || OptimizationCatalog.find(row.code, row.manufacturer, row.system, row.name) == null)) row.readNote = (row.readNote + " Belgeden profil görselini seçebilirsiniz.").trim();
  }
 }

 private static Candidate candidate(Words words, Bitmap image) {
  return new Candidate(CutSheet.read(words.elements, image.getWidth(), image.getHeight(), pixels(image)), null);
 }

 private static Candidate isolated(Bitmap image, TableOcrRegion region, TextRecognizer recognizer) throws InterruptedException {
  if (region == null) return new Candidate(Collections.emptyList(), null);
  List<CutSheet.Word> all = new ArrayList<>();
  CutTableGrid.Pixels pixels = pixels(image);
  for (int column = 0; column < 3; column++) {
   CutSheet.Bounds box = new CutSheet.Bounds(region.columnEdge(column), region.box.top,
    region.columnEdge(column + 1), region.box.bottom);
   all.addAll(extract(image, pixels, region, box, 1.35f, recognizer));
  }
  return new Candidate(CutSheet.read(all, image.getWidth(), image.getHeight(), pixels, region), region);
 }

 private static List<CutSheet.Word> extract(Bitmap original, CutTableGrid.Pixels pixels, TableOcrRegion region,
                                            CutSheet.Bounds box, float scale, TextRecognizer recognizer) throws InterruptedException {
  int width = box.right - box.left, height = box.height();
  int padding = 18;
  Bitmap prepared = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
  if (region == null) {
   new Canvas(prepared).drawBitmap(original, -box.left, -box.top, FILTER);
  } else {
   int[] row = new int[original.getWidth()];
   for (int y = box.top; y < box.bottom; y++) {
    pixels.readRow(y, row);
    region.prepareRow(y, row);
    prepared.setPixels(row, box.left, row.length, 0, y - box.top, width, 1);
   }
  }
  Bitmap padded = Bitmap.createBitmap(Math.round(width * scale) + 2 * padding,
   Math.round(height * scale) + 2 * padding, Bitmap.Config.ARGB_8888);
  Canvas canvas = new Canvas(padded);
  canvas.drawColor(Color.WHITE);
  canvas.drawBitmap(prepared, null, new RectF(padding, padding, padding + width * scale, padding + height * scale), FILTER);
  prepared.recycle();
  try {
   return words(InputImage.fromBitmap(padded, 0), box.left - padding / scale, box.top - padding / scale, scale, recognizer).elements;
  } finally {
   padded.recycle();
  }
 }

 private static Words words(InputImage image, float x, float y, float scale, TextRecognizer recognizer) throws InterruptedException {
  Words words = new Words();
  try {
   Text recognized = Tasks.await(recognizer.process(image), 12, java.util.concurrent.TimeUnit.SECONDS);
   for (Text.TextBlock block : recognized.getTextBlocks()) for (Text.Line line : block.getLines()) {
    android.graphics.Point[] corners = line.getCornerPoints();
    if (Math.abs(line.getAngle()) > 22 || (corners != null && corners.length >= 2 && corners[1].x <= corners[0].x)) continue;
    if (line.getText().length() >= 5) words.tilt.add(line.getAngle());
    for (Text.Element word : line.getElements()) {
     android.graphics.Rect b = word.getBoundingBox();
     if (b == null || b.isEmpty()) continue;
     words.elements.add(new CutSheet.Word(word.getText(), new CutSheet.Bounds(
      Math.round(x + b.left / scale), Math.round(y + b.top / scale),
      Math.round(x + b.right / scale), Math.round(y + b.bottom / scale)), word.getConfidence()));
    }
   }
  } catch (ExecutionException | java.util.concurrent.TimeoutException | RuntimeException error) {
   Log.w(TAG, "Text recognition pass failed", error);
  }
  return words;
 }

 private static Result result(Candidate candidate, Bitmap original, Bitmap image, TextRecognizer recognizer) throws InterruptedException {
  List<MainActivity.CutRow> rows = new ArrayList<>();
  List<RectF> highlights = new ArrayList<>();
  CutTableGrid.Pixels pixels = image == null ? null : pixels(image);
  for (CutSheet.Row row : candidate.rows) {
   Bitmap icon = null;
   if (valid(row.section, image)) {
    icon = thumbnail(Bitmap.createBitmap(image, row.section.left, row.section.top,
     row.section.right - row.section.left, row.section.height()), 720);
    highlights.add(normalized(row.section, image));
   }
   int length = row.length < 0 && !row.lengthConflict ? retry(image, pixels, candidate.region, row.lengthCell, false, recognizer) : row.length;
   int count = row.quantity < 0 && !row.quantityConflict ? retry(image, pixels, candidate.region, row.quantityCell, true, recognizer) : row.quantity;
   if (valid(row.lengthCell, image)) highlights.add(normalized(row.lengthCell, image));
   if (valid(row.quantityCell, image)) highlights.add(normalized(row.quantityCell, image));
   rows.add(cutRow(row, length, count, icon));
  }
  return new Result(rows, original, thumbnail(image, 840), highlights);
 }

 private static int retry(Bitmap image, CutTableGrid.Pixels pixels, TableOcrRegion region, CutSheet.Bounds box,
                          boolean quantity, TextRecognizer recognizer) throws InterruptedException {
  if (!valid(box, image)) return -1;
  if (ZeroCell.matches(pixels, image.getWidth(), box, false)) return 0;
  float scale = Math.max(1.5f, Math.min(4f, 105f / box.height()));
  int raw = CutSheet.number(extract(image, pixels, null, box, scale, recognizer), quantity);
  if (region == null) return raw;
  int clean = CutSheet.number(extract(image, pixels, region, box, scale, recognizer), quantity);
  return agreement(raw, clean);
 }

 private static boolean valid(CutSheet.Bounds box, Bitmap image) {
  return box != null && image != null && box.left >= 0 && box.top >= 0 && box.right <= image.getWidth()
   && box.bottom <= image.getHeight() && box.height() > 1 && box.right - box.left > 1;
 }

 private static RectF normalized(CutSheet.Bounds box, Bitmap image) {
  float width = image.getWidth(), height = image.getHeight();
  return new RectF(box.left / width, box.top / height, box.right / width, box.bottom / height);
 }

 private static CutTableGrid.Pixels pixels(Bitmap image) {
  int width = image.getWidth();
  return (y, row) -> image.getPixels(row, 0, width, 0, y, width, 1);
 }

 /** Local background normalization for pale printed digits on photographed paper.
  * A fixed high-contrast filter clips faint grey ink on bright stock. */
 private static Bitmap inkContrast(Bitmap image) {
  int w=image.getWidth(),h=image.getHeight();
  int[] values=new int[w*h];image.getPixels(values,0,w,0,0,w,h);
  byte[] grey=new byte[values.length];
  for (int i=0;i<values.length;i++) {
   int c=values[i];grey[i]=(byte)((((c>>>16)&255)*77+((c>>>8)&255)*150+(c&255)*29)>>>8);
  }
  int radius=Math.max(3,Math.min(12,Math.max(w,h)/180));
  for (int y=0;y<h;y++) {
   int above=Math.max(0,y-radius)*w,below=Math.min(h-1,y+radius)*w,base=y*w;
   for (int x=0;x<w;x++) {
    int l=Math.max(0,x-radius),r=Math.min(w-1,x+radius),v=grey[base+x]&255;
    int paper=Math.max(Math.max(grey[above+x]&255,grey[below+x]&255),Math.max(grey[base+l]&255,grey[base+r]&255));
    int tone=Math.max(0,255-Math.max(0,paper-v-3)*5);
    values[base+x]=0xff000000|tone*0x010101;
   }
  }
  return Bitmap.createBitmap(values,w,h,Bitmap.Config.ARGB_8888);
 }

 private static Bitmap contrast(Bitmap image) {
  Bitmap enhanced = Bitmap.createBitmap(image.getWidth(), image.getHeight(), Bitmap.Config.ARGB_8888);
  android.graphics.ColorMatrix matrix = new android.graphics.ColorMatrix();
  matrix.setSaturation(0);
  matrix.postConcat(new android.graphics.ColorMatrix(new float[]{1.7f,0,0,0,-77, 0,1.7f,0,0,-77, 0,0,1.7f,0,-77, 0,0,0,1,0}));
  Paint contrast = new Paint(FILTER);
  contrast.setColorFilter(new android.graphics.ColorMatrixColorFilter(matrix));
  new Canvas(enhanced).drawBitmap(image, 0, 0, contrast);
  return enhanced;
 }

 static Bitmap rotate(Bitmap image, float angle) {
  Matrix rotation = new Matrix();
  rotation.setRotate(angle);
  return Bitmap.createBitmap(image, 0, 0, image.getWidth(), image.getHeight(), rotation, true);
 }

 static Bitmap thumbnail(Bitmap image, int longest) {
  if (image == null) return null;
  float scale = Math.min(1f, (float) longest / Math.max(image.getWidth(), image.getHeight()));
  return Bitmap.createScaledBitmap(image, Math.max(1, Math.round(image.getWidth() * scale)),
   Math.max(1, Math.round(image.getHeight() * scale)), true);
 }

 static Bitmap crop(Bitmap image, RectF region) {
  int x = Math.max(0, Math.round(region.left * image.getWidth()));
  int y = Math.max(0, Math.round(region.top * image.getHeight()));
  int width = Math.min(image.getWidth(), Math.round(region.right * image.getWidth())) - x;
  int height = Math.min(image.getHeight(), Math.round(region.bottom * image.getHeight())) - y;
  if (width < 24 || height < 24) throw new IllegalArgumentException("Kesim tablosu alanı çok küçük.");
  return Bitmap.createBitmap(image, x, y, width, height);
 }
}
