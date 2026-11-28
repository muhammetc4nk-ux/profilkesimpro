package com.profilkesim.pro;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.util.Set;

final class TemaDiagramRenderer {
 private final TemaJoinery.Order order;
 private final TemaJoinery.Plan plan;
 private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
 private final float density;
 private final TemaElevation elevation;
 private final TemaBayDimensions dimensions = new TemaBayDimensions();
 private final Typeface typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL);
 private final Set<Integer> leftCells;
 private final TemaJoinery.Pane[] panes;
 private final boolean print;

 TemaDiagramRenderer(TemaJoinery.Order order, TemaJoinery.Plan plan, TemaCatalog.Series series,
                     Set<Integer> leftCells, float density, boolean print) {
  this.order = order;
  this.plan = plan;
  this.leftCells = leftCells;
  this.density = density;
  this.print = print;
  elevation = new TemaElevation(series, density);
  panes = new TemaJoinery.Pane[plan.layout.bays.size()];
  for (TemaJoinery.Pane pane : plan.panes) panes[pane.number - 1] = pane;
 }

 void draw(Canvas canvas, int viewWidth, int viewHeight) {
  float margin = 50f * density;
  if (viewWidth <= 2 * margin || viewHeight <= 2 * margin) return;
  float scale = Math.min((viewWidth - 2 * margin) / order.width, (viewHeight - 2 * margin) / order.height);
  float width = order.width * scale, height = order.height * scale;
  float left = (viewWidth - width) / 2f, top = (viewHeight - height) / 2f;
  paint.setColor(print ? 0x16224e65 : 0x1238cfe0);
  paint.setStrokeWidth(density / 2f);
  Rect visible = canvas.getClipBounds();
  float gridStep = 18 * density;
  for (float x = margin + Math.max(0, (int)((visible.left - margin) / gridStep)) * gridStep;
       x < Math.min(visible.right, viewWidth - margin); x += gridStep) {
   canvas.drawLine(x, margin, x, viewHeight - margin, paint);
  }
  for (float y = margin + Math.max(0, (int)((visible.top - margin) / gridStep)) * gridStep;
       y < Math.min(visible.bottom, viewHeight - margin); y += gridStep) {
   canvas.drawLine(margin, y, viewWidth - margin, y, paint);
  }
  elevation.structure(canvas, plan.layout, plan.layout.members(order.continuous), order.corner, left, top, scale, scale);
  for (int i = 0; i < panes.length; i++) {
   drawBay(canvas, i + 1, plan.layout.bays.get(i), panes[i], left, top, scale);
  }
  for (TemaJoinery.ProfileMark mark : plan.profileMarks) {
   if (mark.role != TemaJoinery.ProfileRole.SASH) drawProfileMark(canvas, mark, left, top, scale);
  }
  if (print) {
   drawDimensionChain(canvas, false, left, top, width, height, scale);
   drawDimensionChain(canvas, true, left, top, width, height, scale);
  }
  paint.setColor(print ? 0xff526775 : 0xffecc78f);
  paint.setStrokeWidth(density);
  float dimensionY = top - 29f * density;
  canvas.drawLine(left, dimensionY, left + width, dimensionY, paint);
  canvas.drawLine(left, dimensionY - 2f * density, left, dimensionY + 2f * density, paint);
  canvas.drawLine(left + width, dimensionY - 2f * density, left + width, dimensionY + 2f * density, paint);
  drawLabel(canvas, "Dış en " + ShopDimensions.mm(order.width) + " mm", viewWidth / 2f,
   dimensionY - 3f * density, 9f * density, print ? 0xff243645 : 0xffe8f8f8);
  paint.setColor(print ? 0xff526775 : 0xffecc78f);
  float dimensionX = left + width + (print ? 39 : 29) * density;
  canvas.drawLine(dimensionX, top, dimensionX, top + height, paint);
  canvas.drawLine(dimensionX - 2 * density, top, dimensionX + 2 * density, top, paint);
  canvas.drawLine(dimensionX - 2 * density, top + height, dimensionX + 2 * density, top + height, paint);
  float middle = top + height / 2;
  canvas.save();
  canvas.rotate(90, dimensionX, middle);
  drawLabel(canvas, "Dış boy " + ShopDimensions.mm(order.height) + " mm", dimensionX,
   middle - 3 * density, 9f * density, print ? 0xff243645 : 0xffe8f8f8);
  canvas.restore();
 }

 private void drawDimensionChain(Canvas canvas, boolean vertical, float left, float top,
                                 float width, float height, float scale) {
  List<TemaLayout.Opening> bays = new ArrayList<>();
  int guide = 0;
  for (TemaLayout.Opening bay : plan.layout.bays) {
   guide = Math.max(guide, vertical ? bay.right : bay.bottom);
  }
  if (guide == 0) return;
  for (TemaLayout.Opening bay : plan.layout.bays) {
   int near = vertical ? bay.left : bay.top;
   int far = vertical ? bay.right : bay.bottom;
   if (near < guide && guide <= far) bays.add(bay);
  }
  bays.sort(Comparator.comparingInt(bay -> vertical ? bay.top : bay.left));
  canvas.save();
  if (vertical) {
   canvas.translate(left + width, top);
   canvas.rotate(90);
   canvas.scale(1, -1);
  } else canvas.translate(left, top + height);
  int previous = 0;
  for (TemaLayout.Opening bay : bays) {
   int near = vertical ? bay.top : bay.left;
   int far = vertical ? bay.bottom : bay.right;
   dimensionSegment(canvas, previous, near, scale, true, vertical);
   dimensionSegment(canvas, near, far, scale, false, vertical);
   previous = far;
  }
  dimensionSegment(canvas, previous, vertical ? order.height : order.width, scale, true, vertical);
  canvas.restore();
 }

 private void dimensionSegment(Canvas canvas, int start, int end, float scale,
                               boolean profile, boolean vertical) {
  if (end <= start) return;
  float a = start * scale, b = end * scale;
  float line = 14 * density;
  paint.setColor(0xff526775);
  paint.setStrokeWidth(.65f * density);
  paint.setPathEffect(new DashPathEffect(new float[]{2 * density, 2 * density}, 0));
  canvas.drawLine(a, 0, a, line, paint);
  canvas.drawLine(b, 0, b, line, paint);
  paint.setPathEffect(null);
  canvas.drawLine(a, line, b, line, paint);
  int mm = Math.round(end / (float) ShopDimensions.PER_MM)
   - Math.round(start / (float) ShopDimensions.PER_MM);
  float center = (a + b) / 2;
  int color = profile ? 0xffa82432 : 0xff192f3e;
  if (vertical) {
   canvas.save();
   canvas.translate(center, line + 6 * density);
   canvas.scale(1, -1);
   drawLabel(canvas, String.valueOf(mm), 0, 0, 7 * density, color);
   canvas.restore();
  } else drawLabel(canvas, String.valueOf(mm), center, line + 7 * density, 7 * density, color);
 }

 private void drawBay(Canvas canvas, int number, TemaLayout.Opening bay, TemaJoinery.Pane pane,
                      float x, float y, float scale) {
  float left = x + bay.left * scale, right = x + bay.right * scale;
  float top = y + bay.top * scale, bottom = y + bay.bottom * scale;
  if (canvas.quickReject(left, top, right, bottom, Canvas.EdgeType.AA)) return;
  RectF bounds = new RectF(left, top, right, bottom);
  boolean sash = pane != null && pane.sash != null;
  String glass = null;
  if (pane != null) {
   elevation.opening(canvas, bay, pane.sash, pane.skirt, leftCells.contains(number), order.sashCorner, x, y, scale, scale);
   glass = TemaBayDimensions.size(pane.width, pane.height);
   if (pane.adapterCode != null && bounds.height() >= 115 * density && bounds.width() >= 65 * density) {
    elevation.accessoryLabel(canvas, pane.adapterCode, bounds.centerX(), bounds.top + 14 * density,
     bounds.width() - 12 * density, 0xff1d3448);
   }
  }
  dimensions.draw(canvas, bounds, bay, number, TemaBayDimensions.kind(bay, sash, pane == null), true, density, glass);
 }

 private void drawProfileMark(Canvas canvas, TemaJoinery.ProfileMark mark, float left, float top, float scale) {
  float x = left + (mark.vertical ? mark.axis : (mark.start + mark.end) / 2f) * scale;
  float y = top + (mark.vertical ? (mark.start + mark.end) / 2f : mark.axis) * scale;
  int color;
  switch (mark.role) {
   case FRAME:
    color = 0xff284756;
    float profileX = x, profileY = y;
    if (mark.vertical) x = mark.axis < order.width / 2 ? left - 9 * density : left + order.width * scale + 9 * density;
    else y = mark.axis < order.height / 2 ? top - 8 * density : top + order.height * scale + 8 * density;
    elevation.profileLeader(canvas, x, y, profileX, profileY);
    break;
   default: color = 0xff184f55;
  }
  elevation.fabricationLabel(canvas, mark, x, y, (mark.end - mark.start) * scale, color);
 }

 private void drawLabel(Canvas canvas, String value, float x, float y, float size, int color) {
  paint.setColor(color);
  paint.setTextAlign(Paint.Align.CENTER);
  paint.setTypeface(typeface);
  paint.setTextSize(size);
  canvas.drawText(value, x, y, paint);
 }
}
