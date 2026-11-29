package com.profilkesim.pro;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.TreeSet;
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
 int angledLayer;
 enum View { SCREEN, FABRICATION, ANGLES }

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
  draw(canvas, viewWidth, viewHeight, View.SCREEN);
 }

 void draw(Canvas canvas, int viewWidth, int viewHeight, View view) {
  // The fabrication view is intentionally the nominal, rectangular drawing.
  // The developed/angled geometry belongs to the separate angle sheet.
  if (plan.angled != null && view != View.FABRICATION) {
   new TemaAngledDiagram().structure(canvas, plan.angled, 0, 0, viewWidth, viewHeight, print, null, angledLayer);
   return;
  }
  float margin = 50f * density;
  Set<List<TemaLayout.Opening>> horizontal = view == View.FABRICATION ? dimensionChains(false) : java.util.Collections.emptySet();
  Set<List<TemaLayout.Opening>> vertical = view == View.FABRICATION ? dimensionChains(true) : java.util.Collections.emptySet();
  float rightMargin = margin + Math.min(10, Math.max(0, vertical.size() - 1)) * 14 * density;
  float bottomMargin = margin + Math.min(10, Math.max(0, horizontal.size() - 1)) * 14 * density;
  if (viewWidth <= margin + rightMargin || viewHeight <= margin + bottomMargin) return;
  float scale = Math.min((viewWidth - margin - rightMargin) / order.width,
   (viewHeight - margin - bottomMargin) / order.height);
  float width = order.width * scale, height = order.height * scale;
  float left = (viewWidth - width + margin - rightMargin) / 2f;
  float top = (viewHeight - height + margin - bottomMargin) / 2f;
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
  java.util.List<TemaLayout.Member> members = plan.layout.members(order.continuous, order.recordAngles);
  elevation.structure(canvas, plan.layout, members, order.corner, left, top, scale, scale);
  for (int i = 0; i < panes.length; i++) {
   drawBay(canvas, i + 1, plan.layout.bays.get(i), panes[i], left, top, scale);
  }
  if (view != View.ANGLES) for (TemaJoinery.ProfileMark mark : plan.profileMarks) {
   if (mark.role != TemaJoinery.ProfileRole.SASH) drawProfileMark(canvas, mark, left, top, scale);
  }
  if (view != View.FABRICATION) {
   for (int i = 0; i < panes.length; i++) {
    TemaJoinery.Pane pane = panes[i];
    if (pane != null) elevation.openingAngles(canvas, plan.layout.bays.get(i), pane.sash, pane.skirt,
     order.sashCorner, i + 1, plan.sashAngles, left, top, scale, scale);
   }
   elevation.structureAngles(canvas, plan.layout, members, order.corner,
    left, top, scale, scale, view == View.ANGLES);
  }
  if (view == View.FABRICATION) {
   int lane = 0;
   for (List<TemaLayout.Opening> chain : horizontal) {
    if (lane >= 11) break;
    drawDimensionChain(canvas, chain, false, left, top + height, scale, lane++);
   }
   lane = 0;
   for (List<TemaLayout.Opening> chain : vertical) {
    if (lane >= 11) break;
    drawDimensionChain(canvas, chain, true, left + width, top, scale, lane++);
   }
  }
  paint.setColor(print ? 0xff526775 : 0xffecc78f);
  paint.setStrokeWidth(density);
  float dimensionY = top - 29f * density;
  canvas.drawLine(left, dimensionY, left + width, dimensionY, paint);
  canvas.drawLine(left, dimensionY - 2f * density, left, dimensionY + 2f * density, paint);
  canvas.drawLine(left + width, dimensionY - 2f * density, left + width, dimensionY + 2f * density, paint);
  drawLabel(canvas, "Dış en " + ShopDimensions.roundedMm(order.width) + " mm", left + width / 2f,
   dimensionY - 3f * density, 9f * density, print ? 0xff243645 : 0xffe8f8f8);
  paint.setColor(print ? 0xff526775 : 0xffecc78f);
  float dimensionX = left + width + (print ? 39 + 14 * Math.min(10, Math.max(0, vertical.size() - 1)) : 29) * density;
  canvas.drawLine(dimensionX, top, dimensionX, top + height, paint);
  canvas.drawLine(dimensionX - 2 * density, top, dimensionX + 2 * density, top, paint);
  canvas.drawLine(dimensionX - 2 * density, top + height, dimensionX + 2 * density, top + height, paint);
  float middle = top + height / 2;
  canvas.save();
  canvas.rotate(90, dimensionX, middle);
  drawLabel(canvas, "Dış boy " + ShopDimensions.roundedMm(order.height) + " mm", dimensionX,
   middle - 3 * density, 9f * density, print ? 0xff243645 : 0xffe8f8f8);
  canvas.restore();
 }

 private Set<List<TemaLayout.Opening>> dimensionChains(boolean vertical) {
  TreeSet<Integer> boundaries = new TreeSet<>();
  for (TemaLayout.Opening bay : plan.layout.bays) {
   boundaries.add(vertical ? bay.left : bay.top);
   boundaries.add(vertical ? bay.right : bay.bottom);
  }
  Set<List<TemaLayout.Opening>> chains = new LinkedHashSet<>();
  Integer previous = null;
  for (int end : boundaries.descendingSet()) {
   if (previous != null) {
    double sample = (previous + (double) end) / 2;
    List<TemaLayout.Opening> bays = new ArrayList<>();
    for (TemaLayout.Opening bay : plan.layout.bays) {
     if (vertical ? bay.left < sample && sample < bay.right : bay.top < sample && sample < bay.bottom) bays.add(bay);
    }
    if (!bays.isEmpty()) {
     bays.sort(Comparator.comparingInt(bay -> vertical ? bay.top : bay.left));
     chains.add(bays);
    }
   }
   previous = end;
  }
  Set<List<TemaLayout.Opening>> complete = new LinkedHashSet<>(chains);
  for (List<TemaLayout.Opening> chain : chains) {
   for (List<TemaLayout.Opening> other : chains) {
    if (other.size() > chain.size() && other.containsAll(chain)) {
     complete.remove(chain);
     break;
    }
   }
  }
  return complete;
 }

 private void drawDimensionChain(Canvas canvas, List<TemaLayout.Opening> bays, boolean vertical,
                                 float left, float top, float scale, int lane) {
  canvas.save();
  canvas.translate(left, top);
  if (vertical) {
   canvas.rotate(90);
   canvas.scale(1, -1);
  }
  int previous = 0;
  for (TemaLayout.Opening bay : bays) {
   int near = vertical ? bay.top : bay.left;
   int far = vertical ? bay.bottom : bay.right;
   dimensionSegment(canvas, previous, near, scale, true, vertical, lane);
   dimensionSegment(canvas, near, far, scale, false, vertical, lane);
   previous = far;
  }
  dimensionSegment(canvas, previous, vertical ? order.height : order.width, scale, true, vertical, lane);
  canvas.restore();
 }

 private void dimensionSegment(Canvas canvas, int start, int end, float scale,
                               boolean profile, boolean vertical, int lane) {
  if (end <= start) return;
  float a = start * scale, b = end * scale;
  float line = (14 + 14 * lane) * density;
  paint.setColor(0xff526775);
  paint.setStrokeWidth(.65f * density);
  paint.setPathEffect(new DashPathEffect(new float[]{2 * density, 2 * density}, 0));
  canvas.drawLine(a, lane == 0 ? 0 : line - 5 * density, a, line, paint);
  canvas.drawLine(b, lane == 0 ? 0 : line - 5 * density, b, line, paint);
  paint.setPathEffect(null);
  canvas.drawLine(a, line, b, line, paint);
  String mm = ShopDimensions.roundedMm(end - start);
  float center = (a + b) / 2;
  int color = profile ? 0xffa82432 : 0xff192f3e;
  if (vertical) {
   canvas.save();
   canvas.translate(center, line + 6 * density);
   canvas.scale(1, -1);
   drawLabel(canvas, mm, 0, 0, 7 * density, color);
   canvas.restore();
  } else drawLabel(canvas, mm, center, line + 7 * density, 7 * density, color);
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
   elevation.opening(canvas, bay, pane.sash, pane.skirt, leftCells.contains(number), order.sashCorner, number, plan.sashAngles, x, y, scale, scale);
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
