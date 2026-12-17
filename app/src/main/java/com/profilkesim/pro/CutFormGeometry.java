package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Finds the long rulings around a photographed cutting form, even when they converge. */
final class CutFormGeometry {
 final float[] corners;
 final List<Rule> columns, rows;
 final int columnSampleY, rowSampleX;

 private CutFormGeometry(float[] corners, List<Rule> columns, List<Rule> rows, int columnSampleY, int rowSampleX) {
  this.corners = corners;
  this.columns = columns;
  this.rows = rows;
  this.columnSampleY = columnSampleY;
  this.rowSampleX = rowSampleX;
 }

 static CutFormGeometry find(int[][] grey, CutSheet.Bounds caption) {
  int h = grey.length, w = grey[0].length;
  int top = caption.bottom + Math.max(6, caption.height() * 2);
  int end = Math.min(h - 2, top + (int) (w * 1.12f));
  int dark = 0;
  for (int y = top; y < end; y++) {
   int light = 0;
   for (int x = w / 4; x < w * 3 / 4; x += 4) if (grey[y][x] >= 154) light++;
   dark = light * 12 >= w ? 0 : dark + 1;
   if (dark >= 10) {
    end = y - dark + 1;
    break;
   }
  }
  if (end - top < 88) return null;
  int middleY = (top + end) / 2;
  List<Rule> columns = project(grey, true, top, end, 4, w - 4, 45, .43f);
  if (columns.size() < 7) return null;
  Rule left = columns.get(0), right = columns.get(columns.size() - 1);
  if (right.position - left.position < w * .35f || caption.x() <= left.at(top, middleY)
    || caption.x() >= right.at(top, middleY)) return null;
  int x1 = Math.round(Math.max(left.at(top, middleY), left.at(end, middleY))) + 3;
  int x2 = Math.round(Math.min(right.at(top, middleY), right.at(end, middleY))) - 3;
  if (x1 < 4 || x2 >= w - 4 || x2 - x1 < 100) return null;
  // The last four numeric/unit columns have rulings even where profile names are merged.
  // Search those columns rather than demanding a rule across the entire profile drawing.
  if (columns.size() == 7) {
   x1 = Math.round(Math.max(columns.get(2).at(top, middleY), columns.get(2).at(end, middleY))) + 5;
   x2 = Math.round(Math.min(right.at(top, middleY), right.at(end, middleY))) - 5;
  }
  if (x2 - x1 < 65) return null;
  int middleX = (x1 + x2) / 2;
  List<Rule> rows = project(grey, false, x1, x2, caption.y() + 2, end, 30, .58f);
  if (rows.size() < 5) return null;
  float[] horizontal = new float[rows.size()];
  for (int i = 0; i < rows.size(); i++) horizontal[i] = rows.get(i).slope;
  Arrays.sort(horizontal);
  float angle = horizontal[horizontal.length / 2];
  float startY = Math.max(2, caption.top - 2 * caption.height());
  Rule last = rows.get(rows.size() - 1);
  int gap = last.position - rows.get(rows.size() - 2).position;
  // Open-ended printed forms omit the last horizontal rule. Only extend when the
  // vertical numeric dividers actually continue through most of another row.
  if (columns.size() == 7 && gap >= 12) {
   int supported = 0, examined = 0;
   for (int d = Math.max(3, gap / 3); d <= gap * 3 / 4; d += 2) {
    int y = last.position + d;
    if (y >= h - 4) break;
    int hits = 0;
    for (int c = 2; c < columns.size(); c++) {
     int x = Math.round(columns.get(c).at(y, middleY));
     if (lineNear(grey[y], x)) hits++;
    }
    if (hits >= 3) supported++;
    examined++;
   }
   if (examined > 0 && supported * 3 >= examined * 2 && last.position + gap < h - 2) {
    last = new Rule(last.position + gap, last.slope);
    rows.add(last);
   }
  }
  float endY = Math.min(h - 2, last.position);
  // Use the lower rule's slope for its own intersections rather than projecting
  // a single median slope over a perspective-distorted page.
  float[] corners = new float[8];
  intersect(corners, 0, left, startY, angle, middleY, middleX);
  intersect(corners, 2, right, startY, angle, middleY, middleX);
  intersect(corners, 4, right, endY, last.slope, middleY, middleX);
  intersect(corners, 6, left, endY, last.slope, middleY, middleX);
  for (int i = 0; i < corners.length; i++) {
   if (corners[i] < 0 || corners[i] >= (i % 2 == 0 ? w : h)) return null;
  }
  return new CutFormGeometry(corners, columns, rows, middleY, middleX);
 }

 /** Source quadrilateral of an actual numeric cell. Both row slopes are independent. */
 float[] cell(int band, int column) {
  Rule top = rows.get(band), bottom = rows.get(band + 1);
  Rule left = columns.get(column), right = columns.get(column + 1);
  float[] points = new float[8];
  intersect(points, 0, left, top.position, top.slope, columnSampleY, rowSampleX);
  intersect(points, 2, right, top.position, top.slope, columnSampleY, rowSampleX);
  intersect(points, 4, right, bottom.position, bottom.slope, columnSampleY, rowSampleX);
  intersect(points, 6, left, bottom.position, bottom.slope, columnSampleY, rowSampleX);
  return points;
 }

 /** A split numeric row has no rule across the leftmost profile-code cell. */
 boolean sharedName(int[][] grey,int boundary) {
  if(boundary<=1||boundary>=rows.size()-1)return false;
  Rule r=rows.get(boundary);
  int l=Math.round(columns.get(0).at(r.position,columnSampleY));
  int right=Math.round(columns.get(2).at(r.position,columnSampleY));
  int a=l+6,b=l+(right-l)*45/100;
  int best=0,samples=0;
  for(int dy=-5;dy<=5;dy++){
   int hits=0; samples=0;
   for(int x=a;x<b;x++){
    int y=Math.round(r.at(x,rowSampleX))+dy;
    if(y>=3&&y<grey.length-3&&grey[y][x]+7<=Math.min(grey[y-3][x],grey[y+3][x]))hits++;
    samples++;
   }
   best=Math.max(best,hits);
  }
  return samples>=12&&best*2<samples;
 }

 private static boolean lineNear(int[] grey, int x) {
  for (int p = Math.max(4, x - 3); p <= Math.min(grey.length - 5, x + 3); p++)
   if (grey[p] + 7 <= Math.min(grey[p - 4], grey[p + 4])) return true;
  return false;
 }

 private static void intersect(float[] corners, int i, Rule vertical, float level, float angle, int middleY, int middleX) {
  float x = (vertical.position + vertical.slope * (level - middleY - angle * middleX)) / (1 - vertical.slope * angle);
  corners[i] = x;
  corners[i + 1] = level + angle * (x - middleX);
 }

 private static List<Rule> project(int[][] grey, boolean vertical, int start, int end, int low, int high,
                                    int steps, float support) {
  int span = vertical ? grey[0].length : grey.length;
  boolean[][] ink = new boolean[end - start][span];
  int flank = 4;
  for (int t = start; t < end; t += 3) {
   for (int p = flank; p < span - flank; p++) {
    int c = vertical ? grey[t][p] : grey[p][t];
    int a = vertical ? grey[t][p - flank] : grey[p - flank][t];
    int b = vertical ? grey[t][p + flank] : grey[p + flank][t];
    ink[t - start][p] = c + 7 <= Math.min(a, b);
   }
  }
  int[] votes = new int[span];
  float[] slopes = new float[span];
  int[] offsets = new int[end - start];
  int middle = (start + end) / 2;
  for (int s = -steps; s <= steps; s++) {
   float slope = s * .004f;
   for (int t = start; t < end; t += 3) offsets[t - start] = Math.round((t - middle) * slope);
   for (int p = low; p < high; p++) {
    int score = 0;
    for (int t = 0; t < offsets.length; t += 3) {
     int x = p + offsets[t];
     if (x >= 0 && x < span && ink[t][x]) score++;
    }
    if (score > votes[p]) {
     votes[p] = score;
     slopes[p] = slope;
    }
   }
  }
  List<Rule> result = new ArrayList<>();
  int minimum = Math.max(10, Math.round((end - start) / 3f * support));
  while (true) {
   int best = low;
   for (int p = low + 1; p < high; p++) if (votes[p] > votes[best]) best = p;
   if (votes[best] < minimum) break;
   result.add(new Rule(best, slopes[best]));
   Arrays.fill(votes, Math.max(low, best - 6), Math.min(high, best + 7), 0);
  }
  Collections.sort(result, (a, b) -> Integer.compare(a.position, b.position));
  return result;
 }

 static final class Rule {
  final int position;
  final float slope;
  Rule(int position, float slope) {
   this.position = position;
   this.slope = slope;
  }
  float at(int offset, int origin) { return position + slope * (offset - origin); }
 }
}
