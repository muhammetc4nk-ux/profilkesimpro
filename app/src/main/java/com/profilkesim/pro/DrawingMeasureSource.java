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
import java.util.List;

final class DrawingMeasureSource {
 private DrawingMeasureSource() {}

 static List<RectF> find(Bitmap image, int tenths) throws Exception {
  List<RectF> hits = new ArrayList<>();
  if (tenths <= 0) return hits;
  try (com.google.mlkit.vision.text.TextRecognizer reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
   Text result = Tasks.await(reader.process(InputImage.fromBitmap(image, 0)),30,java.util.concurrent.TimeUnit.SECONDS);
   for (Text.TextBlock block : result.getTextBlocks()) for (Text.Line line : block.getLines()) {
    boolean lineContains = matches(line.getText(),tenths);
    if (!lineContains) continue;
    boolean elementFound = false;
    for (Text.Element token : line.getElements()) {
     Rect box = token.getBoundingBox();
     if (box == null || !matches(token.getText(),tenths)) continue;
     hits.add(rect(image,box));
     elementFound = true;
    }
    if (!elementFound && line.getBoundingBox() != null) hits.add(rect(image,line.getBoundingBox()));
   }
  }
  return hits;
 }

 private static RectF rect(Bitmap image,Rect box) {
  return new RectF(box.left/(float)image.getWidth(),box.top/(float)image.getHeight(),
   box.right/(float)image.getWidth(),box.bottom/(float)image.getHeight());
 }

 static boolean matches(String text,int target) {
  java.util.regex.Matcher number=java.util.regex.Pattern
   .compile("(?<![\\p{L}\\d])([0-9]{1,6}(?:[.,][0-9]{1,3})?)\\s*(mm|cm|m)?(?![\\p{L}\\d])",
    java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text);
  while (number.find()) {
   String raw=number.group(1), unit=number.group(2);
   if ((unit==null || "mm".equalsIgnoreCase(unit)) && raw.matches("[0-9]{1,3}\\.[0-9]{3}")) raw=raw.replace(".","");
   try {
    java.math.BigDecimal value=new java.math.BigDecimal(raw.replace(',','.'));
    if ("cm".equalsIgnoreCase(unit)) value=value.movePointRight(1);
    if ("m".equalsIgnoreCase(unit)) value=value.movePointRight(3);
    if (value.movePointRight(1).compareTo(java.math.BigDecimal.valueOf(target))==0) return true;
   } catch (NumberFormatException ignored) { }
  }
  return false;
 }
}
