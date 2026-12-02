package com.profilkesim.pro;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.RectF;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

final class PhotoEvidence {
 private final Bitmap photo;
 private final RectF measure, quantity, window;

 PhotoEvidence(Bitmap photo, RectF measure, RectF quantity) {
  this.photo = photo;
  this.measure = measure;
  this.quantity = quantity;
  window = new RectF(measure);
  if (quantity != null) window.union(quantity);
  float cx = window.centerX(), cy = window.centerY();
  float dx = Math.max(.12f,window.width() * .68f), dy = Math.max(.085f,window.height() * 1.15f);
  float w = photo.getWidth(), h = photo.getHeight();
  window.set((int)(Math.max(0,cx-dx)*w)/w,(int)(Math.max(0,cy-dy)*h)/h,
   (float)Math.ceil(Math.min(1,cx+dx)*w)/w,(float)Math.ceil(Math.min(1,cy+dy)*h)/h);
 }

 Bitmap crop() {
  int width = photo.getWidth(), height = photo.getHeight();
  int left = Math.round(window.left * width), top = Math.round(window.top * height);
  return Bitmap.createBitmap(photo,left,top,Math.round(window.right * width)-left,Math.round(window.bottom * height)-top);
 }

 void releaseCrop(Bitmap crop) { if (crop != photo) crop.recycle(); }

 List<RectF> highlights() {
  List<RectF> marks = new ArrayList<>(2);
  marks.add(relative(measure));
  if (quantity != null) marks.add(relative(quantity));
  return marks;
 }

 private RectF relative(RectF r) {
  return new RectF((r.left-window.left)/window.width(),(r.top-window.top)/window.height(),
   (r.right-window.left)/window.width(),(r.bottom-window.top)/window.height());
 }

 static void locate(Bitmap source, List<MainActivity.CutRow> rows) {
  Set<Integer> needed = new HashSet<>(), repeated = new HashSet<>();
  for (MainActivity.CutRow row : rows) if (row.length > 0 && row.evidence == null && !needed.add(row.length)) repeated.add(row.length);
  needed.removeAll(repeated);
  if (needed.isEmpty()) return;
  Bitmap sample = CutPhotoReader.thumbnail(source, 1800);
  try (com.google.mlkit.vision.text.TextRecognizer reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
   for (int turn : new int[]{0,90,270,180}) {
    Bitmap oriented = turn == 0 ? sample : CutPhotoReader.rotate(sample,turn);
    try {
     Text result = Tasks.await(reader.process(InputImage.fromBitmap(oriented,0)),8,TimeUnit.SECONDS);
     Map<Integer,RectF> found = new HashMap<>();
     Set<Integer> ambiguous = new HashSet<>();
     for (Text.TextBlock block : result.getTextBlocks()) for (Text.Line line : block.getLines()) {
      List<LooseCutLengths.Entry> parsed = LooseCutLengths.read(line.getText());
      Rect box = line.getBoundingBox();
      if (parsed.size() != 1 || box == null || box.isEmpty()) continue;
      int length = parsed.get(0).length;
      if (!needed.contains(length)) continue;
      if (found.containsKey(length)) ambiguous.add(length);
      else found.put(length,new RectF((float)box.left/oriented.getWidth(),(float)box.top/oriented.getHeight(),
       (float)box.right/oriented.getWidth(),(float)box.bottom/oriented.getHeight()));
     }
     found.keySet().removeAll(ambiguous);
     if (found.isEmpty()) continue;
     Bitmap preview = CutPhotoReader.thumbnail(oriented,1000);
     if (preview == oriented) preview = oriented.copy(Bitmap.Config.ARGB_8888,false);
     if (preview == null) continue;
     for (MainActivity.CutRow row : rows) {
      RectF box = found.get(row.length);
      if (row.evidence == null && box != null) row.evidence = new PhotoEvidence(preview,box,null);
     }
     needed.removeAll(found.keySet());
     if (needed.isEmpty()) return;
    } finally { if (oriented != sample) oriented.recycle(); }
   }
  } catch (InterruptedException error) {
   Thread.currentThread().interrupt();
  } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException | RuntimeException error) {
   android.util.Log.d("ProfilXPhoto", "Ölçü konumu doğrulanamadı.", error);
  } finally { if (sample != source) sample.recycle(); }
 }
}
