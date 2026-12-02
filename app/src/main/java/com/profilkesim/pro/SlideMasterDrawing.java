package com.profilkesim.pro;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/** Shared dimensioned elevation and track diagram for the editor and the PDF. */
final class SlideMasterDrawing {
 static final float WIDTH = 547, HEIGHT = 356;
 private static final int INK = 0xff182831, RULE = 0xff9eaeb6, BLUE = 0xff11637f;

 private final Canvas canvas;
 private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);

 private SlideMasterDrawing(Canvas canvas) { this.canvas = canvas; }

 static void draw(Canvas canvas, SlideMasterPlan plan, float x, float y, float width) {
  canvas.save();
  canvas.translate(x, y);
  float scale = width / WIDTH;
  canvas.scale(scale, scale);
  new SlideMasterDrawing(canvas).draw(plan);
  canvas.restore();
 }

 private void draw(SlideMasterPlan plan) {
  SlideMasterPlan.Order order = plan.order;
  fill(0, 0, WIDTH, HEIGHT, 0xfff5f9fa);
  box(0, 0, WIDTH, HEIGHT, RULE, 1);
  text("İÇ BAKIŞ · ÖN GÖRÜNÜŞ", 12, 17, 11, true);
  text(order.stackSide.label, 12, 32, 9, false);
  float w = 438, h = 140;
  float ratio = (float) order.width / order.height;
  if (w / h > ratio) w = Math.max(110, h * ratio);
  else h = Math.max(55, w / ratio);
  float x = (WIDTH - w) / 2, y = 154 - h / 2;
  float panelWidth = w / order.panels;
  int frame = TamBalkon.SWATCHES[plan.color];
  for (int panel = 0; panel < order.panels; panel++) {
   float left = x + panel * panelWidth;
   int rail = order.stackSide.railForPanel(panel, order.panels);
   fill(left, y, panelWidth, h, (rail % 2 == 0) ? 0xffd2e9f1 : 0xffe4f3f8);
   box(left, y, panelWidth, h, frame, 3);
   if (panelWidth >= 45) center("C" + (panel + 1), left + panelWidth / 2, y + h / 2 - 5, 10, true);
   float middle = left + panelWidth / 2, span = Math.min(15, panelWidth / 3);
   boolean leftSide = order.stackSide == SlideMasterPlan.StackSide.LEFT;
   if (rail > 1) arrow(middle + (leftSide ? span : -span), y + h / 2 + 10,
    middle + (leftSide ? -span : span), BLUE);
  }
  box(x, y, w, h, INK, 1);
  dimension(x, x + w, y - 14, "Dış en " + mm(order.width));
  verticalDimension(y, y + h, x - 14, "Dış boy " + mm(order.height));
  float insetX = w * (order.width - order.innerWidth) / (2f * order.width);
  float insetY = h * (order.height - order.innerHeight) / (2f * order.height);
  dimension(x + insetX, x + w - insetX, y + h + 15, "İç net en " + mm(order.innerWidth));
  verticalDimension(y + insetY, y + h - insetY, x + w + 20, "İç net boy " + mm(order.innerHeight));
  text("Her cam " + mm(plan.glassWidth) + " × " + mm(plan.glassHeight), 12, 245, 9, true);

  line(12, 253, WIDTH - 12, 253, RULE, 1);
  text("ÜSTTEN GÖRÜNÜŞ · RAY VE KANAT SIRASI", 12, 269, 10, true);
  float trackX = 66, trackWidth = 421, lane = 14, trackTop = 288;
  text("DIŞ", 12, trackTop + 4, 8, true);
  text("İÇ", 12, trackTop + lane * (order.panels - 1) + 4, 8, true);
  for (int panel = 0; panel < order.panels; panel++) {
   int rail = order.stackSide.railForPanel(panel, order.panels);
   float lineY = trackTop + lane * (order.panels - rail);
   float bay = trackWidth / order.panels;
   float left = trackX + panel * bay;
   float start = Math.max(trackX, left - 7);
   float end = Math.min(trackX + trackWidth, left + bay + 7);
   line(trackX, lineY, trackX + trackWidth, lineY, RULE, 1);
   line(start, lineY, end, lineY, BLUE, 5);
   center("C" + (panel + 1), (start + end) / 2, lineY - 3, 8, true);
   text("Ray " + rail, trackX + trackWidth + 9, lineY + 3, 8, false);
  }
  text("Ray 1 iç taraftadır. Oklar kanatların toplanma yönünü gösterir.", 12, 347, 8, false);
 }

 private void dimension(float x1, float x2, float y, String label) {
  line(x1, y, x2, y, BLUE, 1);
  line(x1, y - 4, x1, y + 5, BLUE, 1);
  line(x2, y - 4, x2, y + 5, BLUE, 1);
  center(label, (x1 + x2) / 2, y - 4, 9, true);
 }

 private void verticalDimension(float y1, float y2, float x, String label) {
  line(x, y1, x, y2, BLUE, 1);
  line(x - 4, y1, x + 4, y1, BLUE, 1);
  line(x - 4, y2, x + 4, y2, BLUE, 1);
  canvas.save();
  canvas.rotate(-90, x - 4, (y1 + y2) / 2);
  center(label, x - 4, (y1 + y2) / 2, 9, true);
  canvas.restore();
 }

 private void arrow(float from, float y, float tip, int color) {
  float back = tip + (from > tip ? 5 : -5);
  line(from, y, tip, y, color, 1.4f);
  line(tip, y, back, y - 4, color, 1.4f);
  line(tip, y, back, y + 4, color, 1.4f);
 }

 private void line(float x, float y, float endX, float endY, int color, float stroke) {
  pen.setColor(color);
  pen.setStrokeWidth(stroke);
  canvas.drawLine(x, y, endX, endY, pen);
 }

 private void fill(float x, float y, float w, float h, int color) {
  pen.setColor(color);
  canvas.drawRect(x, y, x + w, y + h, pen);
 }

 private void box(float x, float y, float w, float h, int color, float stroke) {
  pen.setStyle(Paint.Style.STROKE);
  pen.setColor(color);
  pen.setStrokeWidth(stroke);
  canvas.drawRect(x, y, x + w, y + h, pen);
  pen.setStyle(Paint.Style.FILL);
 }

 private void center(String value, float x, float y, float size, boolean bold) {
  pen.setTextAlign(Paint.Align.CENTER);
  text(value, x, y, size, bold);
  pen.setTextAlign(Paint.Align.LEFT);
 }

 private void text(String value, float x, float y, float size, boolean bold) {
  pen.setColor(INK);
  pen.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
  pen.setTextSize(size);
  canvas.drawText(value, x, y, pen);
 }

 private static String mm(int value) { return ShopDimensions.mm(value) + " mm"; }
}
