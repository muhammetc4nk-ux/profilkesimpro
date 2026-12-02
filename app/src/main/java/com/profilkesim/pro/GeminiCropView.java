package com.profilkesim.pro;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Selects the exact rectangular image region sent to Gemini. */
final class GeminiCropView extends View {
 private final Bitmap image;
 private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
 private final RectF picture = new RectF(), frame = new RectF(), drawn = new RectF();
 private final float handle;
 private int corner = -1;
 private float previousX, previousY;

 GeminiCropView(Context context, Bitmap image) {
  super(context);
  this.image = image;
  handle = 22 * getResources().getDisplayMetrics().density;
  setContentDescription("Kesim tablosu kırpma çerçevesi");
  reset();
 }

 void reset() {
  frame.set(.08f, .19f, .92f, .81f);
  invalidate();
 }

 void selectWholePhoto() {
  frame.set(0f, 0f, 1f, 1f);
  invalidate();
 }

 RectF selection() { return new RectF(frame); }

 @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
  float scale = Math.min(w / (float) image.getWidth(), h / (float) image.getHeight());
  float iw = image.getWidth() * scale, ih = image.getHeight() * scale;
  picture.set((w - iw) / 2, (h - ih) / 2, (w + iw) / 2, (h + ih) / 2);
 }

 private void mapFrame() {
  drawn.set(picture.left + frame.left * picture.width(), picture.top + frame.top * picture.height(),
   picture.left + frame.right * picture.width(), picture.top + frame.bottom * picture.height());
 }

 @Override protected void onDraw(Canvas canvas) {
  mapFrame();
  canvas.drawBitmap(image, null, picture, paint);
  paint.setColor(0xa8000000);
  canvas.drawRect(picture.left, picture.top, picture.right, drawn.top, paint);
  canvas.drawRect(picture.left, drawn.bottom, picture.right, picture.bottom, paint);
  canvas.drawRect(picture.left, drawn.top, drawn.left, drawn.bottom, paint);
  canvas.drawRect(drawn.right, drawn.top, picture.right, drawn.bottom, paint);
  paint.setColor(0xff64f5db);
  paint.setStrokeWidth(2.5f);
  paint.setStyle(Paint.Style.STROKE);
  canvas.drawRect(drawn, paint);
  paint.setStyle(Paint.Style.FILL);
  for (int i = 0; i < 4; i++) {
   canvas.drawCircle(x(i), y(i), handle * .28f, paint);
  }
 }

 private float x(int i) { return (i & 1) == 0 ? drawn.left : drawn.right; }
 private float y(int i) { return i < 2 ? drawn.top : drawn.bottom; }
 private static float clamp(float value, float low, float high) {
  return Math.max(low, Math.min(high, value));
 }

 @Override public boolean onTouchEvent(MotionEvent event) {
  float px = event.getX(), py = event.getY();
  if (picture.isEmpty()) return false;
  switch (event.getActionMasked()) {
   case MotionEvent.ACTION_DOWN:
    mapFrame();
    corner = drawn.contains(px, py) ? 4 : -1;
    float closest = handle;
    for (int i = 0; i < 4; i++) {
     float distance = (float) Math.hypot(px - x(i), py - y(i));
     if (distance < closest) { closest = distance; corner = i; }
    }
    if (corner < 0) return false;
    previousX = px;
    previousY = py;
    getParent().requestDisallowInterceptTouchEvent(true);
    return true;
   case MotionEvent.ACTION_MOVE:
    float dx = (px - previousX) / picture.width(), dy = (py - previousY) / picture.height();
    if (corner == 4) frame.offset(clamp(dx, -frame.left, 1 - frame.right),
     clamp(dy, -frame.top, 1 - frame.bottom));
    else if (corner >= 0) {
     if ((corner & 1) == 0) frame.left = clamp(frame.left + dx, 0, frame.right - .04f);
     else frame.right = clamp(frame.right + dx, frame.left + .04f, 1);
     if (corner < 2) frame.top = clamp(frame.top + dy, 0, frame.bottom - .04f);
     else frame.bottom = clamp(frame.bottom + dy, frame.top + .04f, 1);
    }
    previousX = px;
    previousY = py;
    invalidate();
    return true;
   case MotionEvent.ACTION_UP:
   case MotionEvent.ACTION_CANCEL:
    corner = -1;
    getParent().requestDisallowInterceptTouchEvent(false);
    return true;
   default: return true;
  }
 }
}
