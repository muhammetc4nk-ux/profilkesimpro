package com.profilkesim.pro;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.HashMap;
import java.util.Map;

/** Section symbols traced schematically from the cutting sheet. Dimensions are not encoded here. */
final class TamBalkonSections {
 private static final Map<String, float[][]> SHAPES = new HashMap<>();
 static {
  SHAPES.put("B15115", shape(line(8,28,8,5,12,3,52,3), line(8,28,21,28,24,25)));
  SHAPES.put("B15114", shape(line(12,7,53,7,53,30), line(20,7,20,30), line(20,22,53,22),
   line(16,8,16,14,11,14,11,20), line(37,7,37,13,42,13,42,7), line(35,22,35,17,42,17,42,22)));
  SHAPES.put("B15119", shape(line(4,15,7,10,23,10,39,11,58,16,60,19), line(16,10,13,17), line(47,13,50,16)));
  SHAPES.put("B15118", shape(line(5,2,5,29), line(5,9,60,9), line(5,24,60,24),
   line(8,6,15,6,15,11,8,11,8,6), line(8,21,15,21,15,26,8,26,8,21),
   line(44,7,44,11), line(50,7,50,11), line(54,22,54,26)));
  SHAPES.put("B15117", shape(line(5,24,5,10,13,10,13,24,60,24), line(5,24,18,24),
   line(18,24,18,21,23,21,23,24), line(49,22,49,26), line(55,22,55,26)));
  SHAPES.put("B15122", shape(line(4,12,60,12), line(4,21,25,21,29,18,45,18,48,21,60,21),
   line(18,12,18,21), line(28,12,28,18), line(47,12,47,21)));
  SHAPES.put("B15139", shape(line(4,25,4,10,20,10,23,17,33,17,37,11,42,17,46,17,49,10,53,18,57,12,61,12,61,25,4,25),
   line(23,17,25,25), line(48,17,49,25)));
  SHAPES.put("B15143", shape(line(5,9,26,9,52,11,59,15,52,19,24,20,17,15,5,15),
   line(13,10,13,27), line(32,19,32,27), line(8,16,5,19,5,25)));
  SHAPES.put("B15145", shape(line(7,7,56,7,56,27), line(40,7,40,24,10,24,10,17,6,17,6,12),
   line(40,19,56,19), line(45,7,45,13,50,13,50,7)));
  SHAPES.put("B15140", shape(line(17,4,17,25,21,29,25,26), line(17,13,37,13,37,4),
   line(37,13,40,19,47,17,47,12), line(17,19,25,19,32,29,37,25,43,25,46,29,47,21)));
  SHAPES.put("B15141", shape(line(9,8,9,5,46,5,46,10,41,12,41,20,47,23,47,26,7,26,7,22,20,22,20,10,9,10,9,8),
   line(47,26,58,26)));
  SHAPES.put("B15142", shape(line(8,28,8,18,21,18,21,11,42,11,42,5,54,5),
   line(8,28,29,28,29,22,8,22), line(21,15,42,15,42,11)));
  SHAPES.put("B15164", shape(line(5,3,5,27,52,27), line(5,10,15,10), line(9,8,15,8,15,12,9,12),
   line(39,25,39,29), line(45,25,45,29)));
  SHAPES.put("B15121", shape(line(12,3,12,13,52,13,52,3), line(12,16,52,16),
   line(20,13,20,29,24,29), line(23,15,23,27), line(44,13,44,29,40,29), line(41,15,41,27)));
  SHAPES.put("B15120", shape(line(5,24,59,24), line(18,24,18,18,22,18,22,10,42,10,42,18,46,18,46,24),
   line(10,24,7,20,10,15,7,12), line(54,24,57,20,54,15,57,12)));
  SHAPES.put("TS85003201", shape(line(24,3,40,3,53,11,53,22,40,30,24,30,11,22,11,11,24,3)));
  SHAPES.put("", shape(line(54,7,15,7,7,12,5,16,7,21,15,26,54,26),
   line(14,10,9,14,9,19,14,23)));
 }

 private TamBalkonSections() {}
 private static float[] line(float... points) { return points; }
 private static float[][] shape(float[]... strokes) { return strokes; }

 static boolean hasShape(String code) { return !code.isEmpty() && SHAPES.containsKey(code); }

 static void draw(Canvas canvas, String code, float x, float y, float width, float height, int color) {
  float[][] strokes = SHAPES.get(code);
  if (strokes == null) return;
  float scale = Math.min(width / 64f, height / 32f);
  if (scale <= 0) return;
  float dx = x + (width - 64 * scale) / 2, dy = y + (height - 32 * scale) / 2;
  Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  paint.setColor(color);
  paint.setStyle(Paint.Style.STROKE);
  paint.setStrokeWidth(Math.max(.65f, 1.45f * scale));
  paint.setStrokeJoin(Paint.Join.ROUND);
  paint.setStrokeCap(Paint.Cap.ROUND);
  for (float[] stroke : strokes) {
   Path path = new Path();
   path.moveTo(dx + stroke[0] * scale, dy + stroke[1] * scale);
   for (int i = 2; i < stroke.length; i += 2) path.lineTo(dx + stroke[i] * scale, dy + stroke[i + 1] * scale);
   canvas.drawPath(path, paint);
  }
 }
}
