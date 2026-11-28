package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Resolves drawing centre lines into actual profile faces and clear openings. */
final class TemaLayout {
 static final int LEFT = 0, TOP = 1, RIGHT = 2, BOTTOM = 3;

 static final class Section {
  final String code;
  final int face;
  Section(String code, int face) {
   if (face <= 0) throw new IllegalArgumentException("Profil genişliği sıfırdan büyük olmalı.");
   this.code = code;
   this.face = face;
  }
 }

 static final class Frame {
  final Section left, top, right, bottom;
  private final TemaJoinery.Corner[] corners;
  Frame(Section left, Section top, Section right, Section bottom) {
   this(left, top, right, bottom, new TemaJoinery.Corner[4]);
  }
  Frame(Section left, Section top, Section right, Section bottom, TemaJoinery.Corner[] corners) {
   this.corners = corners.clone();
   this.left = left;
   this.top = top;
   this.right = right;
   this.bottom = bottom;
  }
  TemaJoinery.Corner corner(boolean top, boolean left) {
   return corners[(top ? 0 : 2) + (left ? 0 : 1)];
  }
  Frame(Section section) { this(section, section, section, section); }
 }

 static final class Span {
  final int start, end;
  Span(int start, int end) { this.start = start; this.end = end; }
 }

 static final class Opening {
  final int left, top, right, bottom;
  final boolean door;
  Opening(int left, int top, int right, int bottom, boolean door) {
   if (left >= right || top >= bottom) throw new IllegalArgumentException("Bölme, seçilen profil genişliklerine sığmıyor.");
   this.left = left;
   this.top = top;
   this.right = right;
   this.bottom = bottom;
   this.door = door;
  }
  int width() { return right - left; }
  int height() { return bottom - top; }
 }

 static final class Record {
  final boolean vertical;
  final int axis, start, end;
  final Section section;
  Record(int x1, int y1, int x2, int y2, Section section) {
   vertical = x1 == x2;
   if ((vertical && y1 >= y2) || (!vertical && (y1 != y2 || x1 >= x2))) {
    throw new IllegalArgumentException("Orta kayıt çizgisini kontrol edin.");
   }
   axis = vertical ? x1 : y1;
   start = vertical ? y1 : x1;
   end = vertical ? y2 : x2;
   this.section = section;
  }
 }

 static final class Member {
  final Section section;
  final boolean vertical, frameStart, frameEnd, floorEnd;
  final int axis, start, end;
  final String angleKey;
  final int startAngle, endAngle;
  Member(Section section, boolean vertical, int axis, int start, int end,
         boolean frameStart, boolean frameEnd, boolean floorEnd, String angleKey, int startAngle, int endAngle) {
   this.section = section;
   this.vertical = vertical;
   this.axis = axis;
   this.start = start;
   this.end = end;
   this.frameStart = frameStart;
   this.frameEnd = frameEnd;
   this.floorEnd = floorEnd;
   this.angleKey = angleKey;
   this.startAngle = startAngle;
   this.endAngle = floorEnd ? 90 : endAngle;
  }
  int cutLength(int frameJoint, int mullionJoint) {
   int startPay = startAngle == 45 ? section.face : floorEnd && frameStart ? 0 : frameStart ? frameJoint : mullionJoint;
   int endPay = floorEnd ? 0 : endAngle == 45 ? section.face : frameEnd ? frameJoint : mullionJoint;
   return end - start + startPay + endPay;
  }
 }

 final int width, height, scale, innerWidth, innerHeight, bottomFace;
 final Frame frame;
 final List<Opening> bays = new ArrayList<>();
 final List<Span> rails;
 final List<List<Integer>> widthChains;
 final List<Record> records;

 TemaLayout(int width, int height, Frame frame, int scale, List<int[]> cells, List<Record> records,
            Set<Integer> floorDoors) {
  this.width = width;
  this.height = height;
  this.frame = frame;
  this.scale = scale;
  this.records = Collections.unmodifiableList(new ArrayList<>(records));
  if (scale <= 0 || cells.isEmpty()) throw new IllegalArgumentException("Çizimde en az bir bölme olmalı.");
  for (Record record : records) {
   if (record.axis <= 0 || record.axis >= scale || record.start < 0 || record.end > scale) {
    throw new IllegalArgumentException("Orta kayıt kasa sınırları içinde olmalı.");
   }
  }
  innerWidth = width - frame.left.face - frame.right.face;
  if (innerWidth <= 0 || height <= frame.top.face) throw new IllegalArgumentException("Profil payları dış ölçüyü aşıyor.");
  List<Span> gaps = new ArrayList<>();
  for (int i = 0; i < cells.size(); i++) {
   int[] cell = cells.get(i);
   if (cell[LEFT] < 0 || cell[TOP] < 0 || cell[RIGHT] > scale || cell[BOTTOM] > scale
     || cell[LEFT] >= cell[RIGHT] || cell[TOP] >= cell[BOTTOM]) {
    throw new IllegalArgumentException("Çizimde bölme sınırını kontrol edin.");
   }
   if (cell[BOTTOM] != scale || !floorDoors.contains(i + 1)) continue;
   int l = cell[LEFT] == 0 ? 0 : x(cell[LEFT]) - wallFace(cell, LEFT) / 2;
   int r = cell[RIGHT] == scale ? width : x(cell[RIGHT]) + afterCentre(wallFace(cell, RIGHT));
   gaps.add(new Span(l, r));
  }
  rails = bottomRails(width, gaps);
  // The vertical datum must depend on the actual bottom cells, not on
  // the length of the remaining rail pieces (which include joint geometry).
  boolean hasBottomFrame = false;
  for (int i = 0; i < cells.size(); i++) {
   if (cells.get(i)[BOTTOM] == scale && !floorDoors.contains(i + 1)) {
    hasBottomFrame = true;
    break;
   }
  }
  bottomFace = hasBottomFrame ? frame.bottom.face : 0;
  innerHeight = height - frame.top.face - bottomFace;
  if (innerHeight <= 0) throw new IllegalArgumentException("Profil payları dış ölçüyü aşıyor.");
  for (int i = 0; i < cells.size(); i++) {
   int[] cell = cells.get(i);
   boolean door = cell[BOTTOM] == scale && floorDoors.contains(i + 1);
   bays.add(new Opening(x(cell[LEFT]) + afterCentre(wallFace(cell, LEFT)),
    y(cell[TOP]) + afterCentre(wallFace(cell, TOP)),
    x(cell[RIGHT]) - wallFace(cell, RIGHT) / 2,
    door ? height : y(cell[BOTTOM]) - wallFace(cell, BOTTOM) / 2, door));
  }
  widthChains = widthChains(cells);
 }

 private List<List<Integer>> widthChains(List<int[]> cells) {
  Set<Integer> levels = new TreeSet<>();
  for (int[] cell : cells) levels.add(cell[TOP]);
  List<List<Integer>> chains = new ArrayList<>();
  for (int level : levels) {
   List<Opening> row = new ArrayList<>();
   for (int i = 0; i < cells.size(); i++) {
    int[] cell = cells.get(i);
    if (cell[TOP] <= level && level < cell[BOTTOM]) row.add(bays.get(i));
   }
   row.sort((a, b) -> Integer.compare(a.left, b.left));
   List<Integer> chain = new ArrayList<>();
   int end = 0;
   for (Opening bay : row) {
    chain.add(bay.left - end);
    chain.add(bay.width());
    end = bay.right;
   }
   chain.add(width - end);
   if (!chains.contains(chain)) chains.add(Collections.unmodifiableList(chain));
  }
  return Collections.unmodifiableList(chains);
 }

 String widthBreakdown(List<Integer> chain) {
  int openings = 0, profiles = 0;
  for (int i = 0; i < chain.size(); i += 2) profiles += chain.get(i);
  for (int i = 1; i < chain.size(); i += 2) openings += chain.get(i);
  return "Net " + ShopDimensions.roundedMm(openings) + " · Profil " + ShopDimensions.roundedMm(profiles)
   + " · Dış en " + ShopDimensions.roundedMm(openings + profiles) + " mm";
 }

 static List<Span> bottomRails(int width, List<Span> gaps) {
  Collections.sort(gaps, (a, b) -> Integer.compare(a.start, b.start));
  List<Span> rails = new ArrayList<>();
  int start = 0;
  for (Span gap : gaps) {
   if (gap.start > start) rails.add(new Span(start, gap.start));
   start = Math.max(start, gap.end);
  }
  if (start < width) rails.add(new Span(start, width));
  return rails;
 }

 int x(int at) { return frame.left.face + (int) Math.round((double) innerWidth * at / scale); }
 int y(int at) { return frame.top.face + (int) Math.round((double) innerHeight * at / scale); }

 List<Member> members(TemaJoinery.Continuous continuous) {
  return members(continuous, Collections.emptyMap());
 }

 List<Member> members(TemaJoinery.Continuous continuous, java.util.Map<String,Integer> angles) {
  List<Member> members = new ArrayList<>();
  for (Record record : records) {
   TreeSet<Integer> ends = new TreeSet<>();
   if (record.vertical != (continuous == TemaJoinery.Continuous.VERTICAL)) {
    for (Record other : records) {
     if (other.vertical == record.vertical || other.start >= record.axis || other.end <= record.axis
       || other.axis <= record.start || other.axis >= record.end) continue;
     ends.add(other.axis);
    }
   }
   ends.add(record.end);
   int start = record.start;
   int fixed = record.vertical ? x(record.axis) : y(record.axis);
   for (int end : ends) {
    boolean floor = record.vertical && end == scale && !hasSillAt(fixed, record.section.face);
    int first = coordinate(record, start) + afterCentre(contactFace(record, start));
    int last = floor ? height : coordinate(record, end) - contactFace(record, end) / 2;
    String key = "a:" + (record.vertical ? "v:" : "h:") + record.axis + ":" + start + ":" + end;
    members.add(new Member(record.section, record.vertical, fixed, first, last, start == 0, end == scale, floor, key,
     angles.getOrDefault(key + ":0", 90), angles.getOrDefault(key + ":1", 90)));
    start = end;
   }
  }
  return members;
 }

 private boolean hasSillAt(int x, int face) {
  int left = x - face / 2, right = x + afterCentre(face);
  // A sill meeting the side of a mullion is a butt joint, not a support below it.
  for (Span rail : rails) if (right > rail.start && left < rail.end) return true;
  return false;
 }

 private int coordinate(Record record, int at) { return record.vertical ? y(at) : x(at); }

 private int contactFace(Record piece, int at) {
  if (at == 0 || at == scale) return 0;
  int axis = piece.vertical ? x(piece.axis) : y(piece.axis);
  int low = axis - piece.section.face / 2, high = axis + afterCentre(piece.section.face);
  int face = 0;
  for (Record support : records) {
   if (support.vertical == piece.vertical || support.axis != at) continue;
   int start = coordinate(support, support.start), end = coordinate(support, support.end);
   if (start < high && end > low) face = Math.max(face, support.section.face);
  }
  return face;
 }

 private int wallFace(int[] cell, int edge) {
  if (cell[edge] == 0 || cell[edge] == scale) return 0;
  boolean vertical = edge == LEFT || edge == RIGHT;
  int start = cell[vertical ? TOP : LEFT], end = cell[vertical ? BOTTOM : RIGHT];
  int face = 0;
  for (Record boundary : records) {
   if (boundary.vertical == vertical && boundary.axis == cell[edge] && boundary.start < end && boundary.end > start) {
    face = Math.max(face, boundary.section.face);
   }
  }
  return face;
 }

 private static int afterCentre(int face) { return face - face / 2; }
}
