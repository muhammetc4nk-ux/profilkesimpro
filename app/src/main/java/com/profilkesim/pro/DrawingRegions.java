package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Locates separate pen outlines, including outlines with interrupted rails on squared paper. */
final class DrawingRegions {
 private DrawingRegions() {}

 static final class Region {
  int left, top, right, bottom;
  final List<Integer> divisions = new ArrayList<>(), horizontals = new ArrayList<>();
  final List<int[]> partialRecords = new ArrayList<>();
  boolean clipped;
  Region(int left, int top, int right, int bottom) {
   this.left = left; this.top = top; this.right = right; this.bottom = bottom;
  }
  int width() { return right - left; }
  int height() { return bottom - top; }
 }

 private static final class Stroke {
  final int start, end, first, last, votes;
  Stroke(int start, int end, int first, int last, int votes) {
   this.start = start; this.end = end; this.first = first; this.last = last; this.votes = votes;
  }
  int center() { return (first + last) / 2; }
  double at(double p) { return first + (last - first) * (p - start) / (end - start); }
 }

 static List<Region> find(CutTableGrid.Pixels pixels, int width, int height) {
  List<Region> normal = find(pixels, width, height, false);
  if (normal.size() >= 3) return normal;
  List<Region> detail = find(pixels, width, height, true);
  return detail.size() > normal.size() ? detail : normal;
 }

 private static List<Region> find(CutTableGrid.Pixels pixels, int width, int height, boolean detail) {
  List<Region> regions = new ArrayList<>();
  if (width < 120 || height < 120) return regions;
  boolean[][] ink = contrast(pixels, width, height, detail);
  List<Stroke> rails = strokes(ink, width, height, false, detail);
  List<Stroke> posts = strokes(ink, height, width, true, detail);
  int unit = Math.max(1, Math.min(width, height));
  int edge = detail ? Math.max(9, unit / 25) : Math.max(12, unit / 28);
  int minWidth = detail ? Math.max(19, unit / 18) : Math.max(33, unit / 11);
  int minHeight = detail ? Math.max(21, unit / 18) : Math.max(37, unit / 11);
  List<Region> candidates = new ArrayList<>();
  for (Stroke left : posts) for (Stroke right : posts) {
   int span = right.center() - left.center();
   if ((detail && span > width * .29) || span < minWidth || Math.min(left.end, right.end) - Math.max(left.start, right.start) < minHeight
    || Math.abs(left.start - right.start) > edge || Math.abs(left.end - right.end) > edge) continue;
   if (!supported(rails, left, right, true, unit) || !supported(rails, left, right, false, unit)) continue;
   candidates.add(new Region(left.center(), Math.min(left.start, right.start), right.center(), Math.max(left.end, right.end)));
  }
  if (detail) {
   for (Stroke top : rails) for (Stroke bottom : rails) {
    int span = Math.min(top.end - top.start, bottom.end - bottom.start);
    int rise = bottom.center() - top.center();
    if (span < minWidth || span > width * .29 || rise < minHeight || rise > height * .30
     || Math.abs(top.start - bottom.start) > Math.min(edge, span / 5)
     || Math.abs(top.end - bottom.end) > Math.min(edge, span / 5)
     || !sideSupport(posts, top.start, top.first, bottom.start, bottom.first, unit)
     || !sideSupport(posts, top.end, top.last, bottom.end, bottom.last, unit)) continue;
    candidates.add(new Region((top.start + bottom.start) / 2, top.center(),
     (top.end + bottom.end) / 2, bottom.center()));
   }
  }
  candidates.sort(Comparator.comparingInt(Region::width));
  for (Region candidate : candidates) {
   if (bridgesPositions(candidate, regions, edge)) continue;
   for (int i = regions.size() - 1; i >= 0; i--) {
    Region other = regions.get(i);
    int overlapX = Math.min(candidate.right, other.right) - Math.max(candidate.left, other.left);
    int overlapY = Math.min(candidate.bottom, other.bottom) - Math.max(candidate.top, other.top);
    boolean aligned = overlapX >= -Math.max(4, unit / 85)
     && Math.abs(candidate.top - other.top) <= edge && Math.abs(candidate.bottom - other.bottom) <= edge;
    boolean nested = overlapX >= 0 && overlapY >= 0
     && (long) overlapX * overlapY * 100 >= 69L * Math.min(candidate.width() * candidate.height(), other.width() * other.height());
    // Dense pages can have a narrow transom and lower frame whose faint side is interrupted.
    boolean sharedJambs = detail && overlapX > 0 && overlapY > 0
     && overlapX * 100 >= 83 * Math.min(candidate.width(), other.width())
     && Math.abs(candidate.left - other.left) < edge
     && Math.abs(candidate.right - other.right) < edge * 2
     && overlapY * 100 >= 29 * Math.min(candidate.height(), other.height());
    if (!aligned && !nested && !sharedJambs) continue;
    candidate.left = Math.min(candidate.left, other.left);
    candidate.top = Math.min(candidate.top, other.top);
    candidate.right = Math.max(candidate.right, other.right);
    candidate.bottom = Math.max(candidate.bottom, other.bottom);
    regions.remove(i);
   }
   regions.add(candidate);
  }
  if (detail) {
   List<Region> linked = new ArrayList<>(regions);
   regions.removeIf(narrow -> narrow.width() > 2.7 * narrow.height() && linked.stream().anyMatch(other ->
    other.height() > narrow.height() * 1.2
     && Math.min(other.right, narrow.right) - Math.max(other.left, narrow.left) >= narrow.width() * .41
     && Math.min(other.bottom, narrow.bottom) - Math.max(other.top, narrow.top) >= narrow.height() * .60));
  }
  for (Region region : regions) extendNestedOutline(region, rails, posts, unit, edge);
  for (Stroke post : posts) {
   int x = post.center();
   int left = Math.min(post.first, post.last);
   if (left < width - unit / 20 || x > width - 5 || post.end - post.start < minHeight
    || !inkToRightEdge(ink, post.first, post.start, width)
    || !inkToRightEdge(ink, post.last, post.end, width)) continue;
   boolean overlaps = regions.stream().anyMatch(region -> x >= region.left && x <= region.right
    && Math.min(post.end, region.bottom) - Math.max(post.start, region.top) >= minHeight);
   if (overlaps) continue;
   Region clipped = new Region(left, post.start, width - 1, post.end);
   clipped.clipped = true;
   regions.add(clipped);
  }
  regions.sort(Comparator.comparingInt((Region region) -> region.top / (edge * 2))
   .thenComparingInt(region -> region.left));
  if (regions.size() > 12) return new ArrayList<>();
  for (Region region : regions) {
   if (region.clipped) continue;
   int inset = Math.max(10, region.width() / 20);
   for (Stroke post : posts) {
    int x = post.center();
    if (x <= region.left + inset || x >= region.right - inset
     || Math.abs(post.start - region.top) > edge || Math.abs(post.end - region.bottom) > edge) continue;
    int axis = (int) (1_000_000L * (x - region.left) / region.width());
    if (region.divisions.stream().noneMatch(other -> Math.abs(other - axis) < 47_000)) region.divisions.add(axis);
   }
   for (Stroke rail : rails) {
    int y = rail.center(), margin = Math.max(8, region.height() / 12);
    if (y <= region.top + margin || y >= region.bottom - margin
     || Math.abs(rail.start - region.left) > inset || Math.abs(rail.end - region.right) > inset
     || rail.end - rail.start < region.width() * .86) continue;
    int axis = (int) (1_000_000L * (y - region.top) / region.height());
    if (region.horizontals.stream().noneMatch(other -> Math.abs(other - axis) < 52_000))
     region.horizontals.add(axis);
   }
  }
  for (Region region : regions) {
   if (region.clipped) continue;
   addPartialRecords(region, rails, false);
   addPartialRecords(region, posts, true);
  }
  return regions;
 }

 private static void addPartialRecords(Region region, List<Stroke> strokes, boolean vertical) {
  int crossStart = vertical ? region.left : region.top, crossSpan = vertical ? region.width() : region.height();
  int alongStart = vertical ? region.top : region.left, alongSpan = vertical ? region.height() : region.width();
  List<Integer> crossAxes = vertical ? region.divisions : region.horizontals;
  List<Integer> supports = new ArrayList<>(vertical ? region.horizontals : region.divisions);
  if (supports.isEmpty()) return;
  supports.add(0);
  supports.add(1_000_000);
  for (Stroke stroke : strokes) {
   int axis = normalized(stroke.center() - crossStart, crossSpan);
   if (axis < 90_000 || axis > 910_000 || crossAxes.stream().anyMatch(other -> Math.abs(other - axis) < 42_000)
    || stroke.end - stroke.start < alongSpan * .30 || stroke.end - stroke.start > alongSpan * .92
    || stroke.votes < .78 * (stroke.end - stroke.start)) continue;
   int from = nearestSupport(supports, normalized(stroke.start - alongStart, alongSpan));
   int to = nearestSupport(supports, normalized(stroke.end - alongStart, alongSpan));
   if (from < 0 || to < 0 || to - from < 250_000 || to - from == 1_000_000) continue;
   if (region.partialRecords.stream().anyMatch(r -> vertical == (r[0] == r[2])
    && Math.abs(axis - r[vertical ? 0 : 1]) < 45_000 && from == r[vertical ? 1 : 0] && to == r[vertical ? 3 : 2])) continue;
   region.partialRecords.add(vertical ? new int[]{axis, from, axis, to} : new int[]{from, axis, to, axis});
  }
 }

 private static int normalized(int size, int span) { return (int) (size * 1_000_000L / span); }

 private static int nearestSupport(List<Integer> supports, int raw) {
  int best = 57_000, found = -1;
  for (int support : supports) {
   int distance = Math.abs(support - raw);
   if (distance < best) { best = distance; found = support; }
  }
  return found;
 }

 private static void extendNestedOutline(Region inner, List<Stroke> rails, List<Stroke> posts, int unit, int tolerance) {
  int margin = Math.min(inner.width() / 2, unit / 18);
  int best = inner.width() * inner.height();
  Region outer = null;
  for (Stroke left : posts) for (Stroke right : posts) {
   if (left.center() > inner.left + 2 || left.center() < inner.left - margin
    || right.center() < inner.right - 2 || right.center() > inner.right + margin
    || left.start > inner.top - 8 || right.start > inner.top - 8
    || left.start < inner.top - inner.height() / 3 || right.start < inner.top - inner.height() / 3
    || left.end < inner.bottom - tolerance || right.end < inner.bottom - tolerance
    || Math.abs(left.start - right.start) > tolerance || !supported(rails, left, right, true, unit)) continue;
   int top = Math.min(left.start, right.start), bottom = Math.max(inner.bottom, Math.max(left.end, right.end));
   int area = (right.center() - left.center()) * (bottom - top);
   if (bottom > inner.bottom + tolerance || area <= best) continue;
   best = area;
   outer = new Region(left.center(), top, right.center(), bottom);
  }
  if (outer != null) {
   inner.left = outer.left; inner.top = outer.top; inner.right = outer.right; inner.bottom = outer.bottom;
  }
 }

 private static boolean inkToRightEdge(boolean[][] ink, int x, int y, int width) {
  int hits = 0;
  for (int at = x; at < width - 1; at++) {
   for (int offset = -5; offset <= 5; offset++) {
    int row = y + offset;
    if (row >= 0 && row < ink.length && ink[row][at]) {
     hits++;
     break;
    }
   }
  }
  return hits >= 6 && hits >= (width - x - 1) * .72;
 }

 private static boolean bridgesPositions(Region candidate, List<Region> distinct, int tolerance) {
  for (Region first : distinct) {
   if (!coversPosition(candidate, first, tolerance)) continue;
   for (Region next : distinct) {
    if (next.left - first.right > tolerance && coversPosition(candidate, next, tolerance)) return true;
   }
  }
  return false;
 }

 private static boolean coversPosition(Region candidate, Region position, int tolerance) {
  int overlap = Math.min(candidate.right, position.right) - Math.max(candidate.left, position.left);
  int verticalOverlap = Math.min(candidate.bottom, position.bottom) - Math.max(candidate.top, position.top);
  return candidate.width() > position.width() + tolerance
   && overlap >= position.width() / 2 && verticalOverlap >= position.height() * 2 / 3;
 }

 private static boolean sideSupport(List<Stroke> posts, int topX, int topY, int bottomX, int bottomY, int unit) {
  if (bottomY <= topY) return false;
  int hits = 0, first = -1, last = -1;
  double tolerance = Math.max(5, unit / 60);
  for (int sample = 0; sample < 20; sample++) {
   double fraction = (sample + .5) / 20, at = topY + (bottomY - topY) * fraction;
   for (Stroke post : posts) if (at >= post.start && at <= post.end
    && Math.abs(post.at(at) - (topX + (bottomX - topX) * fraction)) <= tolerance) {
    if (last >= 0 && sample - last > 4) return false;
    if (first < 0) first = sample;
    last = sample;
    hits++;
    break;
   }
  }
  return hits >= 13 && first <= 6 && last >= 13;
 }

 private static boolean supported(List<Stroke> rails, Stroke left, Stroke right, boolean top, int unit) {
  int x = left.center(), span = right.center() - x;
  int y = top ? left.start : left.end;
  int height = (top ? right.start : right.end) - y;
  int hits = 0;
  double tolerance = Math.max(8, unit / 46);
  for (int sample = 0; sample < 28; sample++) {
   double fraction = (sample + .5) / 28, at = x + span * fraction;
   for (Stroke rail : rails) if (at >= rail.start && at <= rail.end
    && Math.abs(rail.at(at) - (y + height * fraction)) <= tolerance) {
    hits++;
    break;
   }
  }
  return hits >= 17;
 }

 private static boolean[][] contrast(CutTableGrid.Pixels pixels, int width, int height, boolean detail) {
  int[] row = new int[width];
  int[][] sum = new int[height + 1][width + 1];
  for (int y = 0; y < height; y++) {
   pixels.readRow(y, row);
   int line = 0;
   for (int x = 0; x < width; x++) {
    int rgb = row[x];
    line += (3 * ((rgb >> 16) & 255) + 6 * ((rgb >> 8) & 255) + (rgb & 255)) / 10;
    sum[y + 1][x + 1] = line + sum[y][x + 1];
   }
  }
  boolean[][] ink = new boolean[height][width];
  int radius = Math.max(4, Math.min(width, height) / 86);
  for (int y = 0; y < height; y++) {
   pixels.readRow(y, row);
   int t = Math.max(0, y - radius), b = Math.min(height, y + radius + 1);
   for (int x = 0; x < width; x++) {
    int l = Math.max(0, x - radius), r = Math.min(width, x + radius + 1);
    int local = (sum[b][r] - sum[t][r] - sum[b][l] + sum[t][l]) / ((r - l) * (b - t));
    int color = sum[y + 1][x + 1] - sum[y][x + 1] - sum[y + 1][x] + sum[y][x];
    int rgb = row[x];
    int blue = (rgb & 255) - ((rgb >> 16) & 255);
    ink[y][x] = detail
     ? local > 65 && (color < 180 && local - color > 22 || blue > 8 && local - color > 12)
     : local > 65 && color < 165 && local - color > 26;
   }
  }
  return ink;
 }

 private static List<Stroke> strokes(boolean[][] ink, int length, int breadth, boolean vertical, boolean detail) {
  List<Stroke> all = new ArrayList<>();
  int unit = Math.min(length, breadth);
  int gap = detail ? Math.max(4, unit / 56) : Math.max(4, unit / 69);
  int min = detail ? Math.max(18, unit / 21) : Math.max(30, unit / 13);
  int spread = Math.max(1, unit / 480);
  int[] shift = new int[length];
  for (int n = -7; n <= 7; n++) {
   for (int at = 0; at < length; at++) shift[at] = (int) Math.round(n * .025 * at);
   for (int fixed = -length / 5; fixed < breadth + length / 5; fixed++) {
    int start = -1, last = -gap - 1, votes = 0;
    for (int at = 0; at < length; at++) {
     int p = fixed + shift[at];
     if (p < spread || p >= breadth - spread) continue;
     boolean found = false;
     for (int d = -spread; !found && d <= spread; d++)
      found = vertical ? ink[at][p + d] : ink[p + d][at];
     if (!found) continue;
     if (at - last > gap) {
      add(all, start, last, fixed, shift, votes, min);
      start = at; votes = 0;
     }
     last = at; votes++;
    }
    add(all, start, last, fixed, shift, votes, min);
   }
  }
  all.sort(Comparator.comparingInt((Stroke line) -> line.votes).reversed());
  List<Stroke> kept = new ArrayList<>();
  for (Stroke line : all) {
   double mid = (line.start + line.end) / 2d;
   boolean duplicate = false;
   for (Stroke prior : kept) {
    int overlap = Math.min(line.end, prior.end) - Math.max(line.start, prior.start);
    if (overlap > .58 * Math.min(line.end - line.start, prior.end - prior.start)
     && Math.abs(line.at(mid) - prior.at(mid)) < Math.max(5, unit / 115)) {
     duplicate = true; break;
    }
   }
   if (!duplicate) kept.add(line);
   if (kept.size() == (detail ? 145 : 65)) break;
  }
  return kept;
 }

 private static void add(List<Stroke> result, int start, int end, int axis, int[] shift, int votes, int min) {
  if (end - start >= min && votes >= .68 * (end - start))
   result.add(new Stroke(start, end, axis + shift[start], axis + shift[end], votes));
 }
}
