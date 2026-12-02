package com.profilkesim.pro;

import android.graphics.Bitmap;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognizer;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;

final class LooseCutPhotoReader {
 private LooseCutPhotoReader() {}

 static List<LooseCutLengths.Entry> scan(Bitmap original, TextRecognizer recognizer)
   throws InterruptedException {
  Bitmap image = CutPhotoReader.thumbnail(original, 1800);
  try {
   List<LooseCutLengths.Entry> best = readOrientations(image, recognizer, Collections.emptyList());
   Bitmap ink = blueInk(image);
   if (ink != null) {
    try {
     best = readOrientations(ink, recognizer, best);
    } finally {
     ink.recycle();
    }
   }
   if (best.size() < 2) {
    Bitmap contrast = CutPhotoReader.localContrast(image);
    try {
     best = readOrientations(contrast, recognizer, best);
    } finally {
     if (contrast != image) contrast.recycle();
    }
   }
   return best.size() >= 2 ? best : Collections.emptyList();
  } finally {
   if (image != original) image.recycle();
  }
 }

 private static List<LooseCutLengths.Entry> readOrientations(Bitmap image, TextRecognizer recognizer,
   List<LooseCutLengths.Entry> best) throws InterruptedException {
  for (int rotation : new int[]{0, 90, 270, 180}) {
   try {
    String text = Tasks.await(recognizer.process(InputImage.fromBitmap(image, rotation))).getText();
    List<LooseCutLengths.Entry> rows = LooseCutLengths.read(text);
    if (rows.size() > best.size() || rows.size() == best.size() &&
        rows.stream().filter(row -> row.quantity >= 0).count() > best.stream().filter(row -> row.quantity >= 0).count()) best = rows;
   } catch (ExecutionException ignored) {
    // Continue with the other orientations.
   }
  }
  return best;
 }

 private static Bitmap blueInk(Bitmap image) {
  int w = image.getWidth(), h = image.getHeight();
  int[] pixels = new int[w * h];
  image.getPixels(pixels, 0, w, 0, 0, w, h);
  int count = 0;
  for (int i = 0; i < pixels.length; i++) {
   int color = pixels[i];
   int red = (color >>> 16) & 255, green = (color >>> 8) & 255, blue = color & 255;
   boolean ink = blue >= red && 2 * blue - red - green >= 2 && green < 201;
   pixels[i] = ink ? 0xff222222 : 0xffffffff;
   if (ink) count++;
  }
  if (count < 24 || count > pixels.length / 6) return null;
  return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
 }
}
