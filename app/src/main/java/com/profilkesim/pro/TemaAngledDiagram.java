package com.profilkesim.pro;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** The editor, fabrication view and PDF use the same developed polygons. */
final class TemaAngledDiagram {
 static final int MEASUREMENTS_ONLY = 6;
 int selectedCorner = -1;
 private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

 void structure(Canvas c, TemaAngledLayout model, float x, float y, float w, float h, boolean print) {
  structure(c, model, x, y, w, h, print, null, 0);
 }

 void structure(Canvas c, TemaAngledLayout model, float x, float y, float w, float h, boolean print,
                boolean[] cornerStatus, int layer) {
  float margin = layer == MEASUREMENTS_ONLY ? 86 : print ? 40 : 31;
  float scale = fit(model.outside, w, h, margin);
  if (scale <= 0) return;
  x += (w - (float) model.outside.width() * scale) / 2;
  y += (h - (float) model.outside.height() * scale) / 2;
  polygon(c, model.outside, x, y, scale, print ? 0xfff4f8fa : 0xff103045, 0xff233d4c);
  for (TemaAngledLayout.FrameStrip strip : model.frameStrips) {
   polygon(c, strip.outline(), x, y, scale, 0xff718a99, 0xff233d4c);
   if (layer != MEASUREMENTS_ONLY) {
    cutLine(c, strip.outerStart, strip.innerStart, x, y, scale, fitAt(model, strip.outerStart, cornerStatus));
    cutLine(c, strip.outerEnd, strip.innerEnd, x, y, scale, fitAt(model, strip.outerEnd, cornerStatus));
   }
  }
  for (int i = 0; i < model.records.size(); i++) {
   TemaAngledLayout.Quad record = model.records.get(i);
   polygon(c, record, x, y, scale, 0xff718a99, 0xff233d4c);
   if (layer == 0) label(c, record.p[0].add(record.p[2]).times(.5), x, y, scale, (i + 1) + ". kayıt");
  }
  for (TemaAngledLayout.Quad sash : model.sashes) polygon(c, sash, x, y, scale, 0x553ca5bd, 0xff165d72);
  for (int i = 0; i < model.openings.size(); i++) {
   TemaAngledLayout.Quad opening = model.openings.get(i);
   polygon(c, opening, x, y, scale, 0, 0xff4a8798);
   if (layer == 4) {
    dimensions(c, opening, x, y, scale, -12);
   }
   if (layer == 0 || layer == 4 || layer == MEASUREMENTS_ONLY) label(c, opening.p[0].add(opening.p[2]).times(.5), x, y, scale, (i + 1) + ". bölme");
  }
  if (layer == MEASUREMENTS_ONLY) fabricationMeasures(c, model, x, y, scale);
   if (layer == 0 || layer == 5) {
    dimensions(c, model.outside, x, y, scale);
    cornerAngles(c, model.outside, x, y, scale);
   }
  if (selectedCorner >= 0) {
   TemaAngledLayout.Point point = model.outside.p[selectedCorner];
   float px = x + (float) point.x * scale, py = y + (float) point.y * scale;
   paint.setColor(0xff2156c4);
   paint.setStrokeWidth(2);
   paint.setStyle(Paint.Style.STROKE);
   c.drawCircle(px, py, 8, paint);
   paint.setStyle(Paint.Style.FILL);
   label(c, point, x, y, scale, String.valueOf((char) ('A' + selectedCorner)));
  }
  for (TemaAngledLayout.EndDetail part : model.endDetails) {
   String kind = layer == 1 ? "orta kayıt" : layer == 2 ? "kanat" : layer == 3 ? "çıta" : layer == 5 ? "kasa" : "";
   if (kind.isEmpty() || !part.name.contains(kind)) continue;
   if (layer == 2 && part.name.contains("adaptörü")) continue;
   paint.setColor(0xff3c9c9d);
   paint.setStrokeWidth(2);
   c.drawLine(x + (float) part.start.x * scale, y + (float) part.start.y * scale,
    x + (float) part.end.x * scale, y + (float) part.end.y * scale, paint);
   TemaAngledLayout.Point direction = part.end.sub(part.start);
   double length = direction.length();
   double gap = Math.min(.26, 18 / (length * scale));
   label(c, part.start.add(part.innerStart).times(.5).add(direction.times(gap)), x, y, scale, TemaJoinery.degree(part.startAngle));
   label(c, part.end.add(part.innerEnd).times(.5).sub(direction.times(gap)), x, y, scale, TemaJoinery.degree(part.endAngle));
  }
 }

  private void cornerAngles(Canvas c, TemaAngledLayout.Quad quad,
                            float x, float y, float scale) {
   TemaAngledLayout.Point center = quad.p[0].add(quad.p[1]).add(quad.p[2]).add(quad.p[3]).times(.25);
   for (int i = 0; i < 4; i++) {
    TemaAngledLayout.Point corner = quad.p[i];
    TemaAngledLayout.Point toward = center.sub(corner);
    double distance = toward.length();
    if (distance < 1) continue;
    double inset = Math.min(.16, Math.max(.035, 30 / (distance * scale)));
    TemaAngledLayout.Point labelPoint = corner.add(toward.times(inset));
    label(c, labelPoint, x, y, scale,
     (char) ('A' + i) + " · İç " + TemaJoinery.degree(quad.angle(i)));
   }
  }

 private void fabricationMeasures(Canvas c, TemaAngledLayout m, float x, float y, float scale) {
  TemaAngledLayout.Quad q = m.outside, inner = m.inside;
  double w = q.width(), h = q.height();
  float right = x + (float) w * scale, bottom = y + (float) h * scale;
  paint.setStrokeWidth(1);
  paint.setColor(0xff517486);
  c.drawLine(x, bottom + 15, right, bottom + 15, paint);
  c.drawLine(x, bottom + 10, x, bottom + 20, paint);
  c.drawLine(right, bottom + 10, right, bottom + 20, paint);
  label(c, new TemaAngledLayout.Point(w / 2, h + 15 / scale), x, y, scale, "Dış en " + millimetres(w));
  label(c, new TemaAngledLayout.Point(w / 2, h + 32 / scale), x, y, scale,
   "Sol pay " + millimetres(m.base.frame.left.face) + " · Net en " + millimetres(inner.width())
   + " · Sağ pay " + millimetres(m.base.frame.right.face));
  paint.setColor(0xff517486);
  c.drawLine(right + 18, y, right + 18, bottom, paint);
  c.drawLine(right + 13, y, right + 23, y, paint);
  c.drawLine(right + 13, bottom, right + 23, bottom, paint);
  c.save();
  c.rotate(90, right + 18, (y + bottom) / 2);
  label(c, new TemaAngledLayout.Point(0, 0), right + 18, (y + bottom) / 2, scale, "Dış boy " + millimetres(h));
  c.restore();
  c.save();
  c.rotate(90, right + 37, (y + bottom) / 2);
  label(c, new TemaAngledLayout.Point(0, 0), right + 37, (y + bottom) / 2, scale,
   "Üst pay " + millimetres(m.base.frame.top.face) + " · Alt pay " + millimetres(m.base.bottomFace));
  c.restore();
  c.save();
  c.rotate(90, right + 55, (y + bottom) / 2);
  label(c, new TemaAngledLayout.Point(0, 0), right + 55, (y + bottom) / 2, scale,
   "Sol net boy " + millimetres(inner.edgeLength(3)) + " · Sağ net boy " + millimetres(inner.edgeLength(1)));
  c.restore();
 }

 private boolean fitAt(TemaAngledLayout model, TemaAngledLayout.Point point, boolean[] status) {
  if (status != null) for (int i = 0; i < 4; i++) {
   if (point.sub(model.outside.p[i]).length() < .01) return status[i];
  }
  return true;
 }

 void measured(Canvas c, TemaAngledLayout.Quad quad, float x, float y, float w, float h) {
  float scale = fit(quad, w, h, 48);
  if (scale <= 0) return;
  x += (w - (float) quad.width() * scale) / 2 - quad.minX() * scale;
  y += (h - (float) quad.height() * scale) / 2 - quad.minY() * scale;
  polygon(c, quad, x, y, scale, 0xffd9eef4, 0xff123c50);
  paint.setColor(0xff688596);
  paint.setStrokeWidth(1);
  for (int i = 0; i < 2; i++) {
   TemaAngledLayout.Point a = quad.p[i], b = quad.p[i + 2];
   c.drawLine(x + (float) a.x * scale, y + (float) a.y * scale, x + (float) b.x * scale, y + (float) b.y * scale, paint);
  }
  dimensions(c, quad, x, y, scale);
 }

 private void cutLine(Canvas c, TemaAngledLayout.Point a, TemaAngledLayout.Point b, float x, float y, float scale, boolean fits) {
  paint.setColor(fits ? TemaElevation.VALID_CUT : TemaElevation.INVALID_CUT);
  paint.setStrokeWidth(2);
  c.drawLine(x + (float) a.x * scale, y + (float) a.y * scale, x + (float) b.x * scale, y + (float) b.y * scale, paint);
 }

 private float fit(TemaAngledLayout.Quad q, float w, float h, float margin) {
  return (float) Math.min((w - 2 * margin) / q.width(), (h - 2 * margin) / q.height());
 }

 private void polygon(Canvas c, TemaAngledLayout.Quad q, float x, float y, float scale, int fill, int stroke) {
  Path path = new Path();
  path.moveTo(x + (float) q.p[0].x * scale, y + (float) q.p[0].y * scale);
  for (int i = 1; i < 4; i++) path.lineTo(x + (float) q.p[i].x * scale, y + (float) q.p[i].y * scale);
  path.close();
  if (fill != 0) {
   paint.setStyle(Paint.Style.FILL);
   paint.setColor(fill);
   c.drawPath(path, paint);
  }
  paint.setStyle(Paint.Style.STROKE);
  paint.setColor(stroke);
  paint.setStrokeWidth(1.3f);
  c.drawPath(path, paint);
  paint.setStyle(Paint.Style.FILL);
 }

 private void dimensions(Canvas c, TemaAngledLayout.Quad q, float x, float y, float scale) {
  dimensions(c, q, x, y, scale, 18);
 }

 private void dimensions(Canvas c, TemaAngledLayout.Quad q, float x, float y, float scale, float offset) {
  for (int i = 0; i < 4; i++) {
   TemaAngledLayout.Point a = q.p[i], b = q.p[(i + 1) % 4];
   TemaAngledLayout.Point delta = b.sub(a);
   TemaAngledLayout.Point off = new TemaAngledLayout.Point(delta.y, -delta.x).times(offset / (delta.length() * scale));
   TemaAngledLayout.Point start = a.add(off), end = b.add(off);
   paint.setColor(0xff517486);
   paint.setStrokeWidth(1);
   c.drawLine(x + (float) start.x * scale, y + (float) start.y * scale,
    x + (float) end.x * scale, y + (float) end.y * scale, paint);
   c.drawLine(x + (float) a.x * scale, y + (float) a.y * scale, x + (float) start.x * scale, y + (float) start.y * scale, paint);
   c.drawLine(x + (float) b.x * scale, y + (float) b.y * scale, x + (float) end.x * scale, y + (float) end.y * scale, paint);
   label(c, start.add(end).times(.5), x, y, scale, millimetres(q.edgeLength(i)));
   TemaAngledLayout.Point center = q.p[0].add(q.p[1]).add(q.p[2]).add(q.p[3]).times(.25);
   TemaAngledLayout.Point inward = center.sub(a);
   double distance = Math.min(inward.length() * .35, 20 / scale);
   label(c, a.add(inward.times(distance / inward.length())), x, y, scale,
    (char) ('A' + i) + " " + TemaJoinery.degree(q.angle(i)));
  }
 }

 static String millimetres(double tenths) { return ShopDimensions.mm((int) Math.round(tenths)) + " mm"; }

 private void label(Canvas c, TemaAngledLayout.Point p, float x, float y, float scale, String value) {
  float px = x + (float) p.x * scale, py = y + (float) p.y * scale;
  paint.setTextSize(10);
  paint.setTextAlign(Paint.Align.CENTER);
  float half = paint.measureText(value) / 2 + 3;
  paint.setColor(0xfff3fbfd);
  c.drawRoundRect(px - half, py - 7, px + half, py + 7, 3, 3, paint);
  paint.setColor(0xff153e51);
  c.drawText(value, px, py + 3, paint);
 }
}
