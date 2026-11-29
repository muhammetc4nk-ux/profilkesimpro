package com.profilkesim.pro;

import java.util.Map;

/** Resolves the two end cuts at each miter against the same offset lines used in production. */
final class TemaMiterGeometry {
 static final String PREFIX = "miterShape:";
 static final String[] NAMES = {"Üst sol", "Üst sağ", "Alt sağ", "Alt sol"};
 private static final double ANGLE_EPS = .051;

 static String key(int corner, int edge) { return PREFIX + corner + ":" + edge; }

 static boolean active(Map<String,Integer> profiles) {
  for (String key : profiles.keySet()) if (key.startsWith(PREFIX)) return true;
  return false;
 }

 static final class Result {
  final double top, bottom;
  final TemaAngledLayout shape;
  final boolean[] green;
  final String[] notes;
  final String error;

  Result(double top, double bottom, TemaAngledLayout shape, boolean[] green, String[] notes, String error) {
   this.top = top;
   this.bottom = bottom;
   this.shape = shape;
   this.green = green;
   this.notes = notes;
   this.error = error;
  }

  void requireValid() {
   if (error != null) throw new IllegalArgumentException(error);
   for (int i = 0; i < 4; i++) if (!green[i]) throw new IllegalArgumentException(NAMES[i] + " · " + notes[i]);
  }
 }

 static Result solve(TemaLayout layout, Map<String,Integer> input, TemaJoinery.Continuous continuous) {
  double[][] requested = new double[4][2];
  double[] proposals = new double[4];
  boolean[] green = new boolean[4];
  String[] notes = new String[4];
  for (int i = 0; i < 4; i++) {
   boolean top = i < 2, left = i == 0 || i == 3;
   double rail = input.getOrDefault(key(i, 0), 0) / 10.0;
   double jamb = input.getOrDefault(key(i, 1), 0) / 10.0;
   requested[i][0] = rail;
   requested[i][1] = jamb;
   proposals[i] = Double.NaN;
   green[i] = true;
   if (rail == 0 && jamb == 0) continue;
   if (!TemaJoinery.hasFrameCorner(layout, top, left)) {
    green[i] = false;
    notes[i] = "Bu uçta alt kasa profili bulunmuyor.";
    continue;
   }
   int railFace = (top ? layout.frame.top : layout.frame.bottom).face;
   int jambFace = (left ? layout.frame.left : layout.frame.right).face;
   double fallback = input.getOrDefault(top ? TemaAngledLayout.TOP : TemaAngledLayout.BOTTOM, 0) / 10.0;
   double sign = (i == 0 || i == 2) ? -1 : 1;
   double target = 90 + sign * fallback;
   if (rail == 0) rail = match(jamb, jambFace, railFace, target);
   if (jamb == 0) jamb = match(rail, railFace, jambFace, target);
   if (!(rail > 0 && jamb > 0 && rail + jamb < 180)) {
    green[i] = false;
    notes[i] = "Bu kesimlerle geçerli bir iç köşe oluşmuyor.";
    continue;
   }
   proposals[i] = (rail + jamb - 90) * sign;
  }
  double top = choose(proposals, requested, 0, 1, input.getOrDefault(TemaAngledLayout.TOP, 0) / 10.0);
  double bottom = choose(proposals, requested, 3, 2, input.getOrDefault(TemaAngledLayout.BOTTOM, 0) / 10.0);
  TemaAngledLayout shape;
  try {
   shape = new TemaAngledLayout(layout, top * 10, bottom * 10, continuous);
  } catch (IllegalArgumentException error) {
   for (int i = 0; i < 4; i++) {
    green[i] = false;
    if (notes[i] == null) notes[i] = "Kesimler girilen dış ölçülere sığmıyor.";
   }
   return new Result(top * 10, bottom * 10, null, green, notes, error.getMessage());
  }
  for (int i = 0; i < 4; i++) {
   if (!green[i]) continue;
   boolean upper = i < 2, left = i == 0 || i == 3;
   if (!TemaJoinery.hasFrameCorner(layout, upper, left)) {
    notes[i] = "Eşiksiz uç";
    continue;
   }
   double corner = shape.outside.angle(i);
   TemaAngledLayout.Point vertex = shape.outside.p[i];
   TemaAngledLayout.Point seam = shape.inside.p[i].sub(vertex);
   boolean nextIsRail = (i & 1) == 0;
   TemaAngledLayout.Point next = shape.outside.p[(i + 1) % 4].sub(vertex);
   TemaAngledLayout.Point previous = shape.outside.p[(i + 3) % 4].sub(vertex);
   double rail = (nextIsRail ? next : previous).angle(seam);
   double jamb = (nextIsRail ? previous : next).angle(seam);
   green[i] = (requested[i][0] == 0 || Math.abs(requested[i][0] - rail) <= ANGLE_EPS)
    && (requested[i][1] == 0 || Math.abs(requested[i][1] - jamb) <= ANGLE_EPS);
   notes[i] = "Yatay " + TemaJoinery.degree(rail) + " · Yan " + TemaJoinery.degree(jamb)
    + " · İç " + TemaJoinery.degree(corner);
   if (!green[i]) {
    boolean conflict = !Double.isNaN(proposals[i]) && Math.abs(proposals[i] - (upper ? top : bottom)) > ANGLE_EPS;
    notes[i] = (conflict ? "Aynı kenarın iki ucu farklı eğim istiyor. " : "Gönye profil yüzlerine oturmuyor. ") + notes[i];
   }
  }
  return new Result(top * 10, bottom * 10, shape, green, notes, null);
 }

 private static double choose(double[] values, double[][] requested, int left, int right, double fallback) {
  if (Double.isNaN(values[left])) return Double.isNaN(values[right]) ? fallback : values[right];
  if (Double.isNaN(values[right])) return values[left];
  if (Math.abs(values[left] - values[right]) <= ANGLE_EPS) return (values[left] + values[right]) / 2;
  boolean rightPair = requested[right][0] != 0 && requested[right][1] != 0;
  boolean leftPair = requested[left][0] != 0 && requested[left][1] != 0;
  return rightPair && !leftPair ? values[right] : values[left];
 }

 private static double match(double known, int knownFace, int otherFace, double target) {
  if (!(known > 0 && known < 180)) return Double.NaN;
  double ratio = otherFace * Math.sin(Math.toRadians(known)) / knownFace;
  if (ratio > 1 + 1e-9) return Double.NaN;
  double first = Math.toDegrees(Math.asin(Math.min(1, ratio))), second = 180 - first;
  if (known + second >= 180 - 1e-9) return first;
  return Math.abs(known + first - target) <= Math.abs(known + second - target) ? first : second;
 }
}
