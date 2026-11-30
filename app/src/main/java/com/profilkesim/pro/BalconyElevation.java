package com.profilkesim.pro;

import android.graphics.Canvas;
import android.graphics.Paint;

final class BalconyElevation {
 private BalconyElevation() {}

 static void draw(Canvas canvas, Paint paint, BalconyPlan plan, float x, float y, float width, float height) {
  if (width <= 48 || height <= 60) return;
  float scale = Math.min((width - 44) / plan.width, (height - 55) / plan.height);
  float left = x + (width - plan.width * scale) / 2;
  float top = y + (height - plan.height * scale) / 2;
  float right = left + plan.width * scale, bottom = top + plan.height * scale;
  float cell = (right - left) / plan.panels;
  paint.setStyle(Paint.Style.FILL);
  paint.setColor(0xffe3f1f6);
  canvas.drawRect(left, top, right, bottom, paint);
  if (plan.railFace > 0) {
   float rail = (float) (plan.railFace * 10 * scale);
   paint.setColor(0xff62859a);
   canvas.drawRect(left, top, right, top + rail, paint);
   canvas.drawRect(left, bottom - rail, right, bottom, paint);
  }
  paint.setStyle(Paint.Style.STROKE);
  paint.setStrokeWidth(2);
  paint.setColor(0xff23485d);
  canvas.drawRect(left, top, right, bottom, paint);
  for (int i = 1; i < plan.panels; i++) canvas.drawLine(left + i * cell, top, left + i * cell, bottom, paint);
  paint.setStyle(Paint.Style.FILL);
  paint.setTextAlign(Paint.Align.CENTER);
  paint.setTextSize(12);
  canvas.drawText(ShopDimensions.mm(plan.width) + " mm", (left + right) / 2, top - 10, paint);
  canvas.drawText(ShopDimensions.mm(plan.height) + " mm · " + plan.panels + " kanat",
   (left + right) / 2, bottom + 18, paint);
  if (cell >= 32) {
   float middle = (top + bottom) / 2;
   for (int i = 0; i < plan.panels; i++) {
    float center = left + (i + .5f) * cell;
    canvas.drawText(Integer.toString(i + 1), center, middle - 8, paint);
    canvas.drawText(plan.opensLeft ? "←" : "→", center, middle + 10, paint);
   }
  }
  paint.setTextAlign(Paint.Align.LEFT);
 }
}
