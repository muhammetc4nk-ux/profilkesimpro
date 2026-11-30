package com.profilkesim.pro;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import java.io.IOException;
import java.io.InputStream;

final class WorkshopMascots extends View {
 private final Bitmap yellow;
 private final Bitmap white;
 private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
 private final RectF card = new RectF();
 private boolean active;

 WorkshopMascots(Context context) {
  super(context);
  yellow = read(context, "mascot-yellow.webp");
  white = read(context, "mascot-white.webp");
  setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
 }

 private static Bitmap read(Context context, String name) {
  try (InputStream stream = context.getAssets().open(name)) {
   return BitmapFactory.decodeStream(stream);
  } catch (IOException ignored) {
   return null;
  }
 }

 void setActive(boolean enabled) {
  active = enabled;
  invalidate();
 }

 @Override protected void onDraw(Canvas canvas) {
  super.onDraw(canvas);
  double phase = active ? (SystemClock.uptimeMillis() % 1450L) * Math.PI * 2 / 1450 : 0;
  float pictureWidth = getWidth() * .43f;
  float pictureHeight = pictureWidth * 1.25f;
  drawDancer(canvas, yellow, getWidth() * .25f, pictureWidth, pictureHeight, phase);
  drawDancer(canvas, white, getWidth() * .75f, pictureWidth, pictureHeight, phase + Math.PI);
  if (active && getWindowVisibility() == VISIBLE) postInvalidateDelayed(32);
 }

 private void drawDancer(Canvas canvas, Bitmap dancer, float center, float width, float height, double phase) {
  if (dancer == null) return;
  float wave = active ? (float) Math.sin(phase) : 0;
  float top = (getHeight() - height) / 2 + wave * getHeight() * .075f;
  card.set(center - width / 2, top, center + width / 2, top + height);
  canvas.save();
  canvas.rotate(wave * 8f, center, card.centerY());
  canvas.drawBitmap(dancer, null, card, paint);
  canvas.restore();
 }
}
