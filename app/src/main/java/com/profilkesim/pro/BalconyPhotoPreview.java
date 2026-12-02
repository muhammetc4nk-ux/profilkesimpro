package com.profilkesim.pro;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

final class BalconyPhotoPreview extends View {
 private final Bitmap photo;
 private final ProductionSheet sheet;
 private final RectF area = new RectF();
 private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
 private final float[] points = new float[8];
 private int corners;
 private int finish = 0xff50565c;

 BalconyPhotoPreview(MainActivity app, Bitmap photo, ProductionSheet sheet) {
  super(app);
  this.photo = photo;
  this.sheet = sheet;
  setContentDescription("Balkonun dört dış köşesini seç");
 }

 void clear() { corners = 0; invalidate(); }
 void finish(int color) { finish = color; invalidate(); }

 @Override protected void onDraw(Canvas canvas) {
  float scale = Math.min((float) getWidth() / photo.getWidth(), (float) getHeight() / photo.getHeight());
  float w = photo.getWidth() * scale, h = photo.getHeight() * scale;
  area.set((getWidth()-w)/2, (getHeight()-h)/2, (getWidth()+w)/2, (getHeight()+h)/2);
  canvas.drawBitmap(photo, null, area, pen);
  if (!drawOverlay(canvas, area)) for (int i = 0; i < corners; i++) {
   float x = area.left + points[i*2]*area.width(), y = area.top + points[i*2+1]*area.height();
   pen.setColor(0xff72efd9);
   canvas.drawCircle(x, y, 8, pen);
   pen.setTextAlign(Paint.Align.CENTER);
   pen.setTextSize(24);
   canvas.drawText(Integer.toString(i+1), x, y-12, pen);
  }
 }

 @Override public boolean onTouchEvent(MotionEvent event) {
  if (event.getActionMasked() == MotionEvent.ACTION_DOWN) return area.contains(event.getX(), event.getY());
  if (event.getActionMasked() == MotionEvent.ACTION_UP && corners < 4 && area.contains(event.getX(), event.getY())) {
   points[corners*2] = (event.getX()-area.left)/area.width();
   points[corners*2+1] = (event.getY()-area.top)/area.height();
   corners++;
   if (corners == 4 && !validCorners()) {
    corners--;
    android.widget.Toast.makeText(getContext(), "Dört köşeyi sırasıyla ve birbirinden ayrı seçin.", android.widget.Toast.LENGTH_SHORT).show();
   }
   performClick();
   invalidate();
  }
  return true;
 }

 @Override public boolean performClick() { super.performClick(); return true; }

 boolean ready() { return corners == 4 && validCorners(); }

 org.json.JSONArray coordinates() {
  org.json.JSONArray result = new org.json.JSONArray();
  for (float point : points) result.put(Float.toString(point));
  return result;
 }

 void restore(org.json.JSONArray saved) {
  if (saved == null || saved.length() != points.length) return;
  for (int i=0; i<points.length; i++) {
   double coordinate = saved.optDouble(i);
   if (!Double.isFinite(coordinate) || coordinate<0 || coordinate>1) return;
   points[i] = (float)coordinate;
  }
  corners = validCorners() ? 4 : 0;
  invalidate();
 }

 Bitmap render() {
  if (!ready()) throw new IllegalArgumentException("Önce fotoğrafta dört köşeyi seçin.");
  Bitmap image = Bitmap.createBitmap(photo.getWidth(), photo.getHeight(), Bitmap.Config.ARGB_8888);
  Canvas canvas = new Canvas(image);
  canvas.drawBitmap(photo, 0, 0, pen);
  drawOverlay(canvas, new RectF(0, 0, photo.getWidth(), photo.getHeight()));
  return image;
 }

 private boolean validCorners() {
  for (int i=0; i<4; i++) {
   int a=i*2, b=((i+1)%4)*2, c=((i+2)%4)*2;
   float turn=(points[b]-points[a])*(points[c+1]-points[b+1])-(points[b+1]-points[a+1])*(points[c]-points[b]);
   if (turn < .001f) return false;
  }
  return true;
 }

 private boolean drawOverlay(Canvas canvas, RectF rect) {
  if (!ready()) return false;
  float[] target = points.clone();
  for (int i = 0; i < 4; i++) {
   target[2*i] = rect.left + target[2*i]*rect.width();
   target[2*i+1] = rect.top + target[2*i+1]*rect.height();
  }
  float left = Float.POSITIVE_INFINITY, right = Float.NEGATIVE_INFINITY;
  float top = Float.POSITIVE_INFINITY, bottom = Float.NEGATIVE_INFINITY;
  for (ProductionFiles.Segment line : sheet.geometry) {
   left=Math.min(left,(float)Math.min(line.x1,line.x2)); right=Math.max(right,(float)Math.max(line.x1,line.x2));
   top=Math.min(top,(float)-Math.max(line.y1,line.y2)); bottom=Math.max(bottom,(float)-Math.min(line.y1,line.y2));
  }
  if (left>=right || top>=bottom) return false;
  Matrix transform = new Matrix();
  if (!transform.setPolyToPoly(new float[]{left,top,right,top,right,bottom,left,bottom},0,target,0,4)) return false;
  Path glass = new Path();
  glass.moveTo(target[0],target[1]);
  for (int i=2; i<8; i+=2) glass.lineTo(target[i],target[i+1]);
  glass.close();
  pen.setColor(0x385acafa);
  canvas.drawPath(glass,pen);
  float[] line = new float[4];
  float stroke = Math.max(2, Math.min(rect.width(),rect.height())/100);
  for (ProductionFiles.Segment segment : sheet.geometry) {
   if ("CAM".equals(segment.layer)) continue;
   line[0]=(float)segment.x1; line[1]=(float)-segment.y1; line[2]=(float)segment.x2; line[3]=(float)-segment.y2;
   transform.mapPoints(line);
   pen.setColor(0xa8000000);
   pen.setStrokeWidth(stroke+2);
   canvas.drawLine(line[0],line[1],line[2],line[3],pen);
   pen.setColor(finish);
   pen.setStrokeWidth(stroke);
   canvas.drawLine(line[0],line[1],line[2],line[3],pen);
  }
  return true;
 }
}
