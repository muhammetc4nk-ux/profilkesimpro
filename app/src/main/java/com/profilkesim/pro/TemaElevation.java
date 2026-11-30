package com.profilkesim.pro;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.util.List;

/** Front elevation drawn from the same frame, records and openings used for fabrication. */
final class TemaElevation {
 private final TemaCatalog.Series series;
 private final float density;
 private float annotationDensity;
 private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
 private final Path outline = new Path();
 private final RectF bounds = new RectF();

 TemaElevation(TemaCatalog.Series series, float density) {
  this.series = series;
  this.density = density;
  annotationDensity = density;
  paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
 }

 void structure(Canvas canvas, TemaLayout layout, List<TemaLayout.Member> members, TemaJoinery.Corner corner,
                float x, float y, float sx, float sy) {
  for (TemaJoinery.FramePiece piece : TemaJoinery.framePieces(layout, corner)) {
   drawPiece(canvas, piece, layout.width, layout.height, x, y, sx, sy, false);
  }
  for (TemaLayout.Member member : members) {
   int low = member.axis - member.section.face / 2;
   int first = member.start, last = member.end, innerFirst = first, innerLast = last;
   int startProjection = TemaLayout.cutProjection(member.section.face, member.startAngle);
   int endProjection = TemaLayout.cutProjection(member.section.face, member.endAngle);
   if (member.startAngle < 90) first -= startProjection;
   else innerFirst -= startProjection;
   if (member.endAngle < 90) last += endProjection;
   else innerLast += endProjection;
   if (member.vertical) {
    float edge = x + low * sx;
    band(canvas, true, y + first * sy, y + last * sy, y + innerLast * sy, y + innerFirst * sy,
     edge, edge + member.section.face * sx, false);
   } else {
    float edge = y + low * sy;
    band(canvas, false, x + first * sx, x + last * sx, x + innerLast * sx, x + innerFirst * sx,
     edge, edge + member.section.face * sy, false);
   }
  }
 }

 private void drawPiece(Canvas canvas, TemaJoinery.FramePiece piece, int width, int height,
                        float x, float y, float sx, float sy, boolean leaf) {
  boolean vertical = piece.side >= 2;
  boolean reverse = piece.side == 1 || piece.side == 3;
  float along = vertical ? sy : sx, across = vertical ? sx : sy;
  float origin = vertical ? y : x;
  float low = (vertical ? x : y) + (reverse
   ? (vertical ? width : height) - piece.section.face : 0) * across;
  band(canvas, vertical, origin + (reverse ? piece.innerStart : piece.outerStart) * along,
   origin + (reverse ? piece.innerEnd : piece.outerEnd) * along,
   origin + (reverse ? piece.outerEnd : piece.innerEnd) * along,
   origin + (reverse ? piece.outerStart : piece.innerStart) * along,
   low, low + piece.section.face * across, leaf);
 }

 void sliding(Canvas canvas, TemaLayout.Opening bay, TemaLayout.Section sash, boolean towardLeft, float x, float y, float sx, float sy) {
  float left = x + bay.left * sx, right = x + bay.right * sx;
  float top = y + bay.top * sy, bottom = y + bay.bottom * sy;
  paint.setColor(0xff314e60);
  canvas.drawRect(left, top, right, bottom, paint);
  if (sash != null) {
   left += sash.face * sx;
   right -= sash.face * sx;
   top += sash.face * sy;
   bottom -= sash.face * sy;
  }
  if (right <= left || bottom <= top) return;
  glass(canvas, left, top, right, bottom, sx, sy);
  float width = right - left;
  float center = (top + bottom) / 2;
  float start = left + width * (towardLeft ? .68f : .32f);
  float end = left + width * (towardLeft ? .32f : .68f);
  float head = (start - end) / 4;
  float height = Math.min(Math.abs(head), (bottom - top) / 6);
  paint.setColor(0xff8bf7e3);
  canvas.drawLine(start, center, end, center, paint);
  canvas.drawLine(end, center, end + head, center - height, paint);
  canvas.drawLine(end, center, end + head, center + height, paint);
 }

 void opening(Canvas canvas, TemaLayout.Opening bay, TemaLayout.Section sash, TemaLayout.Section skirt, boolean leftHinge,
               TemaJoinery.Corner sashCorner, int number, java.util.Map<String,Integer> angles, float x, float y, float sx, float sy) {
  float left = x + bay.left * sx, top = y + bay.top * sy;
  float right = x + bay.right * sx, bottom = y + bay.bottom * sy;
  paint.setColor(0xff14212b);
  canvas.drawRect(left, top, right, bottom, paint);
  if (sash == null) {
   glass(canvas, left, top, right, bottom, sx, sy);
   return;
  }

  float lx = left + TemaJoinery.SASH_GAP * sx, rx = right - TemaJoinery.SASH_GAP * sx;
  float ty = top + TemaJoinery.SASH_GAP * sy, by = bottom - TemaJoinery.SASH_GAP * sy;
  float fx = sash.face * sx, fy = sash.face * sy;
  float bottomFace = skirt == null ? fy : skirt.face * sy;
  if (rx - lx <= 2 * fx || by - ty <= fy + bottomFace) {
   paint.setColor(0xff704552);
   canvas.drawRect(left, top, right, bottom, paint);
   return;
  }
  int width = bay.width() - 2 * TemaJoinery.SASH_GAP, height = bay.height() - 2 * TemaJoinery.SASH_GAP;
  for (TemaJoinery.FramePiece piece : TemaJoinery.sashPieces(number, sash, skirt, sashCorner, width, height, angles)) {
   drawPiece(canvas, piece, width, height, lx, ty, sx, sy, true);
  }
  if (skirt != null) {
   float center = (lx + rx) / 2;
   String pay = "Pay " + ShopDimensions.roundedMm(skirt.face) + " mm";
   drawProfileText(canvas, skirt.code + " · Etek", skirt.code, pay, pay, false, center, by - bottomFace / 2,
    rx - lx - 2 * fx, 0xee284756);
  }
  float insideLeft = lx + fx, insideRight = rx - fx, insideTop = ty + fy, insideBottom = by - bottomFace;
  glass(canvas, insideLeft, insideTop, insideRight, insideBottom, sx, sy);
  openingDirection(canvas, leftHinge, insideLeft, insideTop, insideRight, insideBottom);
  hardware(canvas, bay.door, leftHinge, lx, ty, rx, by, fx);
 }

 void structureAngles(Canvas canvas, TemaLayout layout, List<TemaLayout.Member> members,
                      TemaJoinery.Corner setting, float x, float y, float sx, float sy) {
  structureAngles(canvas, layout, members, setting, x, y, sx, sy, false);
 }

 void structureAngles(Canvas canvas, TemaLayout layout, List<TemaLayout.Member> members,
                      TemaJoinery.Corner setting, float x, float y, float sx, float sy, boolean showAllCorners) {
  List<TemaJoinery.FramePiece> pieces = TemaJoinery.framePieces(layout, setting);
  int railIndex = 0;
  for (TemaJoinery.FramePiece piece : pieces) {
   boolean vertical = piece.side >= 2;
   float along = vertical ? sy : sx;
   float origin = vertical ? y : x;
   ends(canvas, vertical, origin + (piece.outerStart + piece.innerStart) * along / 2,
    origin + (piece.outerEnd + piece.innerEnd) * along / 2,
    vertical ? x + piece.axis(layout) * sx : y + piece.axis(layout) * sy,
    piece.startAngle, piece.endAngle);
   for (int end = 0; end < 2; end++) {
    boolean top = vertical ? end == 0 : piece.side == 0;
    boolean left = vertical ? piece.side == 2 : end == 0;
    boolean insideRail = piece.side == 1 && (left ? layout.rails.get(railIndex).start != 0
     : layout.rails.get(railIndex).end != layout.width);
    if (!insideRail && TemaJoinery.hasFrameCorner(layout, top, left)) {
     TemaJoinery.CornerFit fit = TemaJoinery.frameFit(layout, setting, top, left);
     if (fit.edited) colorCutEnd(canvas, layout, piece, end, x, y, sx, sy, fit.fits ? VALID_CUT : INVALID_CUT);
    } else {
     int angle = end == 0 ? piece.startAngle : piece.endAngle;
     if (angle != 90) colorCutEnd(canvas, layout, piece, end, x, y, sx, sy, INVALID_CUT);
    }
   }
   if (piece.side == 1) railIndex++;
  }
  for (int row = 0; row < 2; row++) {
   for (int col = 0; col < 2; col++) {
    boolean top = row == 0, left = col == 0;
    if (!TemaJoinery.hasFrameCorner(layout, top, left)) continue;
    TemaJoinery.CornerFit fit = TemaJoinery.frameFit(layout, setting, top, left);
    if (!fit.edited && !showAllCorners) continue;
    float inset = 17 * annotationDensity;
    float px = x + (left ? layout.frame.left.face * sx + inset
     : (layout.width - layout.frame.right.face) * sx - inset);
    float py = y + (top ? layout.frame.top.face * sy + inset
     : (layout.height - layout.bottomFace) * sy - inset);
    String arrow = fit.railAngle == 90 ? "" : fit.direction(top, left).startsWith("Sağa") ? "↘ " : "↙ ";
    cornerBadge(canvas, px, py, arrow + "İç " + fit.inside + "°", fit.fits);
   }
  }
  for (TemaLayout.Member member : members) {
   ends(canvas, member.vertical,
    member.vertical ? y + member.start * sy : x + member.start * sx,
    member.vertical ? y + member.end * sy : x + member.end * sx,
    member.vertical ? x + member.axis * sx : y + member.axis * sy, member.startAngle, member.endAngle);
  }
 }

 void openingAngles(Canvas canvas, TemaLayout.Opening bay, TemaLayout.Section sash, TemaLayout.Section skirt,
                    TemaJoinery.Corner setting, int number, java.util.Map<String,Integer> angles,
                    float x, float y, float sx, float sy) {
  if (sash == null) return;
  float left = x + (bay.left + TemaJoinery.SASH_GAP) * sx, right = x + (bay.right - TemaJoinery.SASH_GAP) * sx;
  float top = y + (bay.top + TemaJoinery.SASH_GAP) * sy, bottom = y + (bay.bottom - TemaJoinery.SASH_GAP) * sy;
  float fx = sash.face * sx, fy = sash.face * sy, foot = skirt == null ? fy : skirt.face * sy;
  if (right - left <= 2 * fx || bottom - top <= fy + foot) return;
  int width = bay.width() - 2 * TemaJoinery.SASH_GAP, height = bay.height() - 2 * TemaJoinery.SASH_GAP;
  for (TemaJoinery.FramePiece piece : TemaJoinery.sashPieces(number, sash, skirt, setting, width, height, angles)) {
   boolean vertical = piece.side >= 2;
   float along = vertical ? sy : sx;
   float origin = vertical ? top : left;
   float axis = vertical
    ? (piece.side == 2 ? left + fx / 2 : right - fx / 2)
    : (piece.side == 0 ? top + fy / 2 : bottom - foot / 2);
   ends(canvas, vertical, origin + (piece.outerStart + piece.innerStart) * along / 2,
    origin + (piece.outerEnd + piece.innerEnd) * along / 2, axis, piece.startAngle, piece.endAngle);
  }
 }

 private void colorCutEnd(Canvas canvas, TemaLayout layout, TemaJoinery.FramePiece piece,
                           int end, float x, float y, float sx, float sy, int color) {
  boolean vertical = piece.side >= 2, reverse = piece.side == 1 || piece.side == 3;
  int outer = end == 0 ? piece.outerStart : piece.outerEnd;
  int inner = end == 0 ? piece.innerStart : piece.innerEnd;
  paint.setColor(color);
  paint.setStrokeWidth(2.5f * annotationDensity);
  if (vertical) {
   float ax = reverse ? x + layout.width * sx : x;
   canvas.drawLine(ax, y + outer * sy, ax + (reverse ? -1 : 1) * piece.section.face * sx, y + inner * sy, paint);
  } else {
   float ay = reverse ? y + layout.height * sy : y;
   canvas.drawLine(x + outer * sx, ay, x + inner * sx, ay + (reverse ? -1 : 1) * piece.section.face * sy, paint);
  }
 }

 private void cornerBadge(Canvas canvas, float x, float y, String text, boolean fits) {
  float size = 9 * annotationDensity;
  paint.setTextSize(size);
  float half = paint.measureText(text) / 2;
  paint.setColor(0xff142b37);
  canvas.drawRoundRect(x - half - 4, y - size, x + half + 4, y + size / 2, 3, 3, paint);
  paint.setColor(fits ? 0xff80ef9a : 0xffff9696);
  canvas.drawText(text, x - half, y, paint);
 }

 static final int VALID_CUT = 0xff187c41, INVALID_CUT = 0xffd63434;

 private void ends(Canvas canvas, boolean vertical, float start, float end, float axis, int first, int last) {
  float inset = Math.min((end - start) / 4, 25 * annotationDensity);
  if (end <= start) return;
  if (end - start < 36 * annotationDensity) {
   angleBadge(canvas, vertical, (start + end) / 2, axis, first + "°/" + last + "°");
  } else {
   angleBadge(canvas, vertical, start + inset, axis, first + "°");
   angleBadge(canvas, vertical, end - inset, axis, last + "°");
  }
 }

 private void angleBadge(Canvas canvas, boolean vertical, float along, float axis, String label) {
  canvas.save();
  canvas.translate(vertical ? axis : along, vertical ? along : axis);
  if (vertical) canvas.rotate(-90);
  float size = 7.5f * annotationDensity;
  paint.setTextSize(size);
  float half = paint.measureText(label) / 2 + 2 * annotationDensity;
  paint.setColor(0xff162e41);
  canvas.drawRoundRect(-half, -size * .72f, half, size * .72f, 2, 2, paint);
  paint.setColor(0xffffe39b);
  canvas.drawText(label, -paint.measureText(label) / 2, size * .34f, paint);
  canvas.restore();
 }

 private void band(Canvas c, boolean vertical, float first, float last, float innerLast, float innerFirst,
                   float low, float high, boolean leaf) {
  if (high <= low || last <= first || innerLast <= innerFirst) return;
  outline.reset();
  point(outline, vertical, first, low, true);
  point(outline, vertical, last, low, false);
  point(outline, vertical, innerLast, high, false);
  point(outline, vertical, innerFirst, high, false);
  outline.close();
  paint.setColor(0xffffffff);
  paint.setShader(new LinearGradient(vertical ? low : 0, vertical ? 0 : low, vertical ? high : 0, vertical ? 0 : high,
   leaf ? new int[]{0xff344654, 0xffd5e1e7, 0xff899eae, 0xff637b8c, 0xff304653}
    : new int[]{0xff425868, 0xffdce6ec, 0xff94a6b1, 0xff788d9d, 0xff344753},
   new float[]{0f, .16f, .28f, .82f, 1f}, Shader.TileMode.CLAMP));
  c.drawPath(outline, paint);
  paint.setShader(null);
  paint.setStyle(Paint.Style.STROKE);
  paint.setStrokeWidth(Math.min(.8f * density, (high - low) / 5f));
  paint.setColor(0xff243846);
  c.drawPath(outline, paint);
  paint.setStyle(Paint.Style.FILL);
  if (high - low >= 3 * density) {
   groove(c, vertical, first, last, innerFirst, innerLast, low, high, .77f, 0x88324756);
   groove(c, vertical, first, last, innerFirst, innerLast, low, high, .89f, 0x99e0edf2);
  }
 }

 private static void point(Path path, boolean vertical, float along, float across, boolean move) {
  float x = vertical ? across : along, y = vertical ? along : across;
  if (move) path.moveTo(x, y);
  else path.lineTo(x, y);
 }

 private void groove(Canvas c, boolean vertical, float start, float end, float innerStart, float innerEnd,
                     float low, float high, float offset, int color) {
  float axis = low + (high - low) * offset;
  float first = start + (innerStart - start) * offset, last = end + (innerEnd - end) * offset;
  paint.setColor(color);
  c.drawLine(vertical ? axis : first, vertical ? first : axis, vertical ? axis : last, vertical ? last : axis, paint);
 }

 private void glass(Canvas c, float left, float top, float right, float bottom, float sx, float sy) {
  float trim = TemaJoinery.GLASS_DEDUCTION / 2f;
  left += trim * sx;
  right -= trim * sx;
  top += trim * sy;
  bottom -= trim * sy;
  if (right <= left || bottom <= top) return;
  paint.setColor(0xffffffff);
  paint.setShader(new LinearGradient(left, top, right, bottom, new int[]{0xff507589, 0xff244451, 0xff365f74},
   new float[]{0f, .68f, 1f}, Shader.TileMode.CLAMP));
  c.drawRect(left, top, right, bottom, paint);
  paint.setShader(null);
  c.save();
  c.clipRect(left, top, right, bottom);
  paint.setColor(0x24dff9ff);
  paint.setStrokeWidth(Math.min(right - left, bottom - top) * .07f);
  c.drawLine(left, top + (bottom - top) * .9f, right, top + (bottom - top) * .12f, paint);
  paint.setColor(0x1788ddee);
  paint.setStrokeWidth(Math.min(right - left, bottom - top) * .02f);
  c.drawLine(left, top + (bottom - top) * .97f, right, top + (bottom - top) * .19f, paint);
  c.restore();
  paint.setColor(0xff192a35);
  paint.setStyle(Paint.Style.STROKE);
  paint.setStrokeWidth(Math.min(density * 1.3f, Math.min(right - left, bottom - top) / 4f));
  c.drawRect(left, top, right, bottom, paint);
  paint.setStyle(Paint.Style.FILL);
 }

 private void openingDirection(Canvas canvas, boolean leftHinge, float left, float top, float right, float bottom) {
  float inset = Math.min(right - left, bottom - top) * .08f;
  float tip = leftHinge ? right - inset : left + inset;
  float base = leftHinge ? left + inset : right - inset;
  paint.setColor(0xeef0faff);
  paint.setStrokeWidth(annotationDensity);
  canvas.drawLine(base, top + inset, tip, (top + bottom) / 2, paint);
  canvas.drawLine(tip, (top + bottom) / 2, base, bottom - inset, paint);
 }

 private void hardware(Canvas c, boolean door, boolean leftHinge, float left, float top, float right,
                       float bottom, float face) {
  if (face < density || right - left < 20 * density || bottom - top < 22 * density) return;
  float hingeX = leftHinge ? left + face * .22f : right - face * .22f;
  float handleX = leftHinge ? right - face * .48f : left + face * .48f;
  float unit = Math.min(2.9f * density, face * .26f);
  float height = bottom - top;
  paint.setColor(0xff263743);
  hardwareHinge(c, hingeX, top + height * .17f, unit);
  hardwareHinge(c, hingeX, bottom - height * .17f, unit);
  float handleY = door ? top + height * .59f : (top + bottom) / 2;
  bounds.set(handleX - unit, handleY - 2 * unit, handleX + unit, handleY + 2 * unit);
  c.drawRoundRect(bounds, unit, unit, paint);
  float leverLength = Math.min(10 * density, 4.5f * unit);
  paint.setColor(0xffecf4f8);
  paint.setStrokeWidth(1.22f * unit);
  paint.setStrokeCap(Paint.Cap.ROUND);
  c.drawLine(handleX, handleY, handleX + (leftHinge ? -leverLength : leverLength), handleY, paint);
  paint.setStrokeCap(Paint.Cap.BUTT);
 }

 private void hardwareHinge(Canvas c, float x, float y, float unit) {
  bounds.set(x - unit, y - unit * 1.9f, x + unit, y + unit * 1.9f);
  c.drawRoundRect(bounds, unit * .4f, unit * .4f, paint);
 }

 void setAnnotationDensity(float density) { annotationDensity = density; }

 void profileLeader(Canvas canvas, float x, float y, float targetX, float targetY) {
  paint.setColor(0xaa96bdcf);
  paint.setStrokeWidth(annotationDensity);
  canvas.drawLine(x, y, targetX, targetY, paint);
 }

 void profileLabel(Canvas c, String code, int face, boolean vertical, float x, float y, float span, int background) {
  TemaCatalog.Profile profile = series.find(code);
  if (face <= 0 && profile != null) face = profile.face;
  String name = series.nameOf(code);
  String width = face > 0 ? ShopDimensions.roundedMm(face) + " mm" : "";
  String combined = width.isEmpty() ? name : name + " · " + width;
  paint.setTextSize(8 * annotationDensity);
  if (paint.measureText(combined) <= (span - 8 * annotationDensity) / .8f) {
   drawProfileText(c, combined, combined, "", "", vertical, x, y, span, background);
  } else {
   drawProfileText(c, name, name, width, width, vertical, x, y, span, background);
  }
 }

 static void cutPreview(Canvas canvas, Paint paint, float width, float height, float inset, int first, int last, int firstColor, int lastColor) {
  float left = inset, right = width - inset;
  if (right <= left) return;
  float firstSlope = (float) Math.abs(1 / Math.tan(Math.toRadians(first)));
  float lastSlope = (float) Math.abs(1 / Math.tan(Math.toRadians(last)));
  float face = Math.min(height * .58f, (right - left) / (3 * Math.max(1, Math.max(firstSlope, lastSlope))));
  float firstShift = first == 90 ? 0 : face * firstSlope;
  float lastShift = last == 90 ? 0 : face * lastSlope;
  float outerStart = left + (first > 90 ? firstShift : 0);
  float innerStart = left + (first < 90 ? firstShift : 0);
  float outerEnd = right - (last > 90 ? lastShift : 0);
  float innerEnd = right - (last < 90 ? lastShift : 0);
  float top = (height - face) / 2, bottom = top + face;

  Path profile = new Path();
  profile.moveTo(outerStart, top);
  profile.lineTo(outerEnd, top);
  profile.lineTo(innerEnd, bottom);
  profile.lineTo(innerStart, bottom);
  profile.close();
  paint.setColor(0xff9ab7c6);
  canvas.drawPath(profile, paint);
  paint.setStyle(Paint.Style.STROKE);
  paint.setStrokeWidth(inset / 8);
  paint.setColor(0xff36576a);
  canvas.drawPath(profile, paint);
  paint.setStrokeWidth(inset / 4);
  paint.setColor(firstColor);
  canvas.drawLine(outerStart, top, innerStart, bottom, paint);
  paint.setColor(lastColor);
  canvas.drawLine(outerEnd, top, innerEnd, bottom, paint);
  if (face >= inset) {
   float radius = Math.min(face * .7f, inset * 1.8f);
   paint.setStrokeWidth(inset / 6);
   paint.setColor(0xff1c4965);
   canvas.drawArc(innerStart - radius, bottom - radius, innerStart + radius, bottom + radius,
    0, -TemaLayout.insideCutAngle(first), false, paint);
   canvas.drawArc(innerEnd - radius, bottom - radius, innerEnd + radius, bottom + radius,
    180, TemaLayout.insideCutAngle(last), false, paint);
  }
  paint.setStyle(Paint.Style.FILL);
 }

 static void allowanceChain(Canvas canvas, Paint paint, List<Integer> chain,
                            float x, float y, float width, float height) {
  int total = 0;
  for (int value : chain) total += Math.max(0, value);
  if (total == 0 || width <= 0) return;
  int distance = 0;
  for (int i = 0; i < chain.size(); i++) {
   int value = Math.max(0, chain.get(i));
   float start = x + width * distance / total;
   distance += value;
   float end = x + width * distance / total;
   paint.setColor(i % 2 == 0 ? 0xffb8621a : 0xff1d687f);
   canvas.drawRect(start, y, end, y + height, paint);
   if (value > 0) {
    paint.setColor(0xfff0f7f9);
    canvas.drawLine(start, y, start, y + height, paint);
   }
  }
 }

 void fabricationLabel(Canvas c, TemaJoinery.ProfileMark mark, float x, float y, float span, int background) {
  String name = series.nameOf(mark.code);
  String allowance = "Pay " + ShopDimensions.roundedMm(mark.face) + " mm";
  String detail = allowance + " · Kesim " + ShopDimensions.roundedMm(mark.length) + " mm";
  drawProfileText(c, name, name, detail, allowance, mark.vertical, x, y, span, background);
 }

 void accessoryLabel(Canvas c, String code, float x, float y, float span, int background) {
  TemaCatalog.Profile profile = series.find(code);
  String name = series.nameOf(code);
  String face = profile == null ? "" : ShopDimensions.roundedMm(profile.face) + " mm";
  drawProfileText(c, name, name, face, face, false, x, y, span, background);
 }

 private void drawProfileText(Canvas c, String text, String shortName, String detail, String shortDetail, boolean vertical,
                              float x, float y, float span, int background) {
  paint.setTextAlign(Paint.Align.CENTER);
  paint.setTextSize(8 * annotationDensity);
  float max = span - 8 * annotationDensity;
  if (max <= 0) return;
  if (paint.measureText(text) > max / .8f) text = shortName;
  if (paint.measureText(detail) > max / .8f) detail = shortDetail;
  if (paint.measureText(text) > max / .76f) {
   int count = paint.breakText(text, true, Math.max(0f, max / .76f - paint.measureText("…")), null);
   if (count < 2) return;
   text = text.substring(0, count) + "…";
  }
  float width = Math.max(paint.measureText(text), paint.measureText(detail));
  if (width <= 0) return;
  float sizeRatio = Math.min(1f, max / width);
  if (sizeRatio < .76f) return;
  paint.setTextSize(8 * sizeRatio * annotationDensity);
  float line = paint.descent() - paint.ascent();
  float halfHeight = (detail.isEmpty() ? .5f : 1f) * line + annotationDensity;
  float halfWidth = width * sizeRatio / 2 + 3 * annotationDensity;
  float baseline = y - (paint.ascent() + paint.descent()) / 2;
  c.save();
  if (vertical) c.rotate(-90, x, y);
  paint.setColor(background);
  c.drawRoundRect(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight, 3 * annotationDensity, 3 * annotationDensity, paint);
  paint.setColor(0xffeaf8fc);
  c.drawText(text, x, detail.isEmpty() ? baseline : baseline - line / 2, paint);
  if (!detail.isEmpty()) {
   paint.setColor(0xffb9d9e6);
   c.drawText(detail, x, baseline + line / 2, paint);
  }
  c.restore();
 }
}
