package com.profilkesim.pro;

import android.graphics.Bitmap;
import android.graphics.Rect;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;

final class DrawingPhotoReader {
 private DrawingPhotoReader() {}

 static DrawingDimensions scan(Bitmap original, TextRecognizer recognizer) throws InterruptedException, ExecutionException {
  Bitmap input = CutPhotoReader.thumbnail(original, 2400);
  try {
   return scanImage(input, recognizer);
  } finally {
   if (input != original) input.recycle();
  }
 }

 private static DrawingDimensions scanImage(Bitmap original, TextRecognizer recognizer) throws InterruptedException, ExecutionException {
  DrawingDimensions positions = scanPositions(original, recognizer);
  if (positions != null) return positions;
  Scan first = read(original, recognizer, 0, original.getWidth(), original.getHeight());
  Bitmap enhanced = CutPhotoReader.localContrast(original);
  try {
   CutSheet.Bounds outline = frame(enhanced);
   if (outline == null) outline = frame(original);
   DrawingDimensions result = DrawingDimensions.readSketch(first.text, first.lines, outline);
   Scan second = read(enhanced, recognizer, 0, enhanced.getWidth(), enhanced.getHeight());
   String transcript = mergeText(first.text, second.text);
   result = result.withFallback(DrawingDimensions.readSketch(second.text, second.lines, outline));
   if (complete(result) && outline != null) return attach(result, transcript, enhanced, outline);
   if (darkPage(original)) {
    Bitmap negative = invert(original);
    try {
     Scan lightInk = read(negative, recognizer, 0, negative.getWidth(), negative.getHeight());
     transcript = mergeText(transcript, lightInk.text);
     result = result.withFallback(DrawingDimensions.readSketch(lightInk.text, lightInk.lines, outline));
     if (complete(result) && outline != null) return attach(result, transcript, enhanced, outline);
    } finally {
     negative.recycle();
    }
   }
   if (Math.abs(first.angle()) >= 2) {
    Bitmap flat = CutPhotoReader.rotate(enhanced, -first.angle());
    try {
     CutSheet.Bounds flattened = frame(flat);
     if (flattened != null) {
      result = result.withFallback(scanAligned(flat, flattened, recognizer));
      if (complete(result)) return attach(result, transcript, flat, flattened);
     }
    } finally {
     if (flat != enhanced) flat.recycle();
    }
   }
   if (outline != null && result.height < 0) {
    result = result.withFallback(readSideNumbers(enhanced, outline, recognizer));
    if (complete(result)) return attach(result, transcript, enhanced, outline);
   }
   for (int degrees : new int[]{90, -90, 180}) {
    Bitmap rotated = CutPhotoReader.rotate(enhanced, degrees);
    try {
     CutSheet.Bounds rotatedOutline = frame(rotated);
     Scan scan = read(rotated, recognizer, 0, rotated.getWidth(), rotated.getHeight());
     DrawingDimensions alternate = DrawingDimensions.readSketch(scan.text, scan.lines, rotatedOutline);
     DrawingDimensions combined = result.withFallback(alternate);
     if (complete(combined) && (rotatedOutline != null || outline != null)) {
      return attach(combined, mergeText(transcript, scan.text),
       rotatedOutline != null ? rotated : enhanced, rotatedOutline != null ? rotatedOutline : outline);
     }
    } finally {
     if (rotated != enhanced) rotated.recycle();
    }
   }
   return attach(result, transcript, enhanced, outline);
  } finally {
   enhanced.recycle();
  }
 }

 static DrawingDimensions scanPositions(Bitmap original, TextRecognizer recognizer)
  throws InterruptedException, ExecutionException {
  Bitmap page = CutPhotoReader.thumbnail(original, 1536);
  try {
   int width = page.getWidth(), height = page.getHeight();
   List<DrawingRegions.Region> regions = DrawingRegions.find(
    (y, row) -> page.getPixels(row, 0, width, 0, y, width, 1), width, height);
   if (regions.size() < 2) return null;
   List<DrawingDimensions.Position> positions = new ArrayList<>();
   for (DrawingRegions.Region region : regions) {
    if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
    int dx = Math.max(12, region.width() / 5), dy = Math.max(12, region.height() / 4);
    int left = Math.max(0, region.left - dx), top = Math.max(0, region.top - dy);
    int right = Math.min(width, region.right + dx), bottom = Math.min(height, region.bottom + dy);
    Bitmap crop = Bitmap.createBitmap(page, left, top, right - left, bottom - top);
    try {
     CutSheet.Bounds outline = new CutSheet.Bounds(region.left - left, region.top - top, region.right - left, region.bottom - top);
     DrawingDimensions size = new DrawingDimensions(-1, -1);
     String transcript = "";
     Bitmap highContrast = CutPhotoReader.localContrast(crop);
     try {
      Scan scan = read(highContrast, recognizer, 0, highContrast.getWidth(), highContrast.getHeight());
      transcript = scan.text;
      if (!region.clipped) {
       size = DrawingDimensions.readSketch(scan.text, scan.lines, outline);
       if (!complete(size)) {
        Scan plain = read(crop, recognizer, 0, crop.getWidth(), crop.getHeight());
        transcript = mergeText(transcript, plain.text);
        size = size.withFallback(DrawingDimensions.readSketch(plain.text, plain.lines, outline));
       }
       if (size.height < 0) size = size.withFallback(readSideNumbers(highContrast, outline, recognizer));
      }
     } catch (ExecutionException error) {
      android.util.Log.w("ProfilKesimOCR", "Poz yazısı okunamadı; çizgi tespiti korunuyor.", error);
     } finally {
      if (highContrast != crop) highContrast.recycle();
     }
     java.util.regex.Matcher label = java.util.regex.Pattern.compile("(?i)\\bP[ .-]*([0-9]{1,3})\\b").matcher(transcript);
     String name = label.find() ? "P" + label.group(1) : "";
     if (region.clipped) transcript = "Fotoğraf kenarında kesilen çizim. Tam kadrajdan ölçü doğrulanmalı.\n" + transcript;
     DrawingDimensions draft = size.withSource(transcript, region.divisions, region.horizontals, !region.clipped);
     if (!region.partialRecords.isEmpty())
      draft = draft.withSketch(new DrawingDimensions.Sketch(1, region.partialRecords, Collections.emptyList()));
     CutSheet.Bounds box = new CutSheet.Bounds(left * 1000 / width, top * 1000 / height,
       (right * 1000 + width - 1) / width, (bottom * 1000 + height - 1) / height);
     positions.add(new DrawingDimensions.Position(name, draft, box, region.clipped));
    } finally {
     if (crop != page) crop.recycle();
    }
   }
   return DrawingDimensions.batch(positions, positions.size() + " ayrı çizim alanı · Cihaz taraması");
  } finally {
   if (page != original) page.recycle();
  }
 }

 static Bitmap positionCrop(Bitmap photo, DrawingDimensions.Position position) {
  if (position.bounds == null) return photo;
  CutSheet.Bounds box = position.bounds;
  int width = photo.getWidth(), height = photo.getHeight();
  int left = box.left * width / 1000, top = box.top * height / 1000;
  int right = Math.min(width, (box.right * width + 999) / 1000);
  int bottom = Math.min(height, (box.bottom * height + 999) / 1000);
  return Bitmap.createBitmap(photo, left, top, Math.max(1, right - left), Math.max(1, bottom - top));
 }

 private static boolean darkPage(Bitmap image) {
  int dark = 0, total = 0;
  for (int y = 1; y <= 10; y++) for (int x = 1; x <= 10; x++) {
   int color = image.getPixel(x * (image.getWidth() - 1) / 11, y * (image.getHeight() - 1) / 11);
   if (3 * ((color >> 16) & 255) + 6 * ((color >> 8) & 255) + (color & 255) < 1100) dark++;
   total++;
  }
  return dark * 5 >= total * 3;
 }

 private static Bitmap invert(Bitmap source) {
  Bitmap result = Bitmap.createBitmap(source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
  android.graphics.Paint paint = new android.graphics.Paint();
  paint.setColorFilter(new android.graphics.ColorMatrixColorFilter(new float[]{
   -1, 0, 0, 0, 255, 0, -1, 0, 0, 255, 0, 0, -1, 0, 255, 0, 0, 0, 1, 0
  }));
  new android.graphics.Canvas(result).drawBitmap(source, 0, 0, paint);
  return result;
 }

 private static String mergeText(String first, String second) {
  java.util.Set<String> lines = new java.util.LinkedHashSet<>();
  for (String line : (first + "\n" + second).split("\n")) if (!line.trim().isEmpty()) lines.add(line.trim());
  return android.text.TextUtils.join("\n", lines);
 }

 private static DrawingDimensions attach(DrawingDimensions result, String transcript, Bitmap image, CutSheet.Bounds outline) {
  if (outline == null) return result.withSource(transcript, Collections.emptyList(), Collections.emptyList());
  Bitmap crop = Bitmap.createBitmap(image, outline.left, outline.top,
   Math.min(image.getWidth() - outline.left, outline.right - outline.left + 1),
   Math.min(image.getHeight() - outline.top, outline.height() + 1));
  Bitmap small = CutPhotoReader.thumbnail(crop, 805);
  try {
   int width = small.getWidth(), height = small.getHeight();
   return result.withSource(transcript,
    DrawingFrame.recordAxes((y, row) -> small.getPixels(row, 0, width, 0, y, width, 1), width, height, true),
    DrawingFrame.recordAxes((y, row) -> small.getPixels(row, 0, width, 0, y, width, 1), width, height, false), true);
  } finally {
   if (small != crop) small.recycle();
   if (crop != image) crop.recycle();
  }
 }

 private static DrawingDimensions scanAligned(Bitmap image, CutSheet.Bounds outline, TextRecognizer recognizer)
  throws ExecutionException, InterruptedException {
  Scan scan = read(image, recognizer, 0, image.getWidth(), image.getHeight());
  DrawingDimensions dimensions = DrawingDimensions.readSketch(scan.text, scan.lines, outline);
  return dimensions.height < 0 ? dimensions.withFallback(readSideNumbers(image, outline, recognizer)) : dimensions;
 }

 private static DrawingDimensions readSideNumbers(Bitmap image, CutSheet.Bounds frame, TextRecognizer recognizer)
  throws ExecutionException, InterruptedException {
  List<CutSheet.Word> lines = new ArrayList<>();
  int margin = Math.max(30, (frame.right - frame.left) / 4);
  for (int side : new int[]{-1, 1}) {
   int left = side < 0 ? Math.max(0, frame.left - margin) : frame.right;
   int right = side < 0 ? frame.left : Math.min(image.getWidth(), frame.right + margin);
   if (right - left < 16) continue;
   Bitmap strip = Bitmap.createBitmap(image, left, frame.top, right - left, frame.height());
   try {
    for (int direction : new int[]{90, -90}) {
     Bitmap turned = CutPhotoReader.rotate(strip, direction);
     try {
      Scan sideScan = read(turned, recognizer, direction, strip.getWidth(), strip.getHeight());
      for (CutSheet.Word word : sideScan.lines) {
       CutSheet.Bounds box = word.box;
       lines.add(new CutSheet.Word(word.text, new CutSheet.Bounds(
        box.left + left, box.top + frame.top, box.right + left, box.bottom + frame.top), word.confidence));
      }
     } finally {
      if (turned != strip) turned.recycle();
     }
    }
   } finally {
    if (strip != image) strip.recycle();
   }
  }
  DrawingDimensions side = DrawingDimensions.readSketch("", lines, frame);
  return new DrawingDimensions(-1, side.height);
 }

 private static CutSheet.Bounds frame(Bitmap image) {
  Bitmap small = CutPhotoReader.thumbnail(image, 805);
  try {
   int width = small.getWidth(), height = small.getHeight();
   CutSheet.Bounds box = DrawingFrame.find((y, row) -> small.getPixels(row, 0, width, 0, y, width, 1), width, height);
   if (box == null) return null;
   return new CutSheet.Bounds(box.left * image.getWidth() / width, box.top * image.getHeight() / height,
    box.right * image.getWidth() / width, box.bottom * image.getHeight() / height);
  } finally {
   if (small != image) small.recycle();
  }
 }

 private static boolean complete(DrawingDimensions dimensions) { return dimensions.width > 0 && dimensions.height > 0; }

 private static Scan read(Bitmap image, TextRecognizer recognizer, int rotation, int width, int height)
  throws InterruptedException, ExecutionException {
  Text text = Tasks.await(recognizer.process(InputImage.fromBitmap(image, 0)));
  Scan result = new Scan(text.getText());
  for (Text.TextBlock block : text.getTextBlocks()) for (Text.Line line : block.getLines()) {
   Rect bounds = line.getBoundingBox();
   android.graphics.Point[] corners = line.getCornerPoints();
   if (bounds == null || bounds.isEmpty() || Math.abs(line.getAngle()) > 18
     || (corners != null && corners.length >= 2 && corners[1].x <= corners[0].x)) continue;
   float confidence = 1;
   for (Text.Element item : line.getElements()) confidence = Math.min(confidence, item.getConfidence());
   if (rotation == 0 && line.getText().length() >= 3 && confidence >= .55f) result.angles.add(line.getAngle());
   CutSheet.Bounds box;
   if (rotation == 90) {
    box = new CutSheet.Bounds(bounds.top, height - bounds.right, bounds.bottom, height - bounds.left);
   } else if (rotation == -90) {
    box = new CutSheet.Bounds(width - bounds.bottom, bounds.left, width - bounds.top, bounds.right);
   } else box = new CutSheet.Bounds(bounds.left, bounds.top, bounds.right, bounds.bottom);
   result.lines.add(new CutSheet.Word(line.getText(), box, confidence));
  }
  return result;
 }

 private static final class Scan {
  final String text;
  final List<CutSheet.Word> lines = new ArrayList<>();
  final List<Float> angles = new ArrayList<>();
  Scan(String text) { this.text = text; }
  float angle() {
   if (angles.size() < 2) return 0;
   Collections.sort(angles);
   return angles.get(angles.size() / 2);
  }
 }
}
