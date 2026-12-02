package com.profilkesim.pro;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Developed geometry in tenths of a millimetre. Positive slopes descend to the right. */
final class TemaAngledLayout {
 static final String TOP = "outlineTop", BOTTOM = "outlineBottom";

 static final class Point {
  final double x, y;
  Point(double x, double y) { this.x = x; this.y = y; }
  Point add(Point b) { return new Point(x + b.x, y + b.y); }
  Point sub(Point b) { return new Point(x - b.x, y - b.y); }
  Point times(double n) { return new Point(x * n, y * n); }
  double length() { return Math.hypot(x, y); }
  double dot(Point b) { return x * b.x + y * b.y; }
  double cross(Point b) { return x * b.y - y * b.x; }
  double angle(Point b) { return Math.toDegrees(Math.atan2(Math.abs(cross(b)), x * b.x + y * b.y)); }
 }

 static final class Line {
  final Point at, unit;
  Line(Point a, Point b) {
   at = a;
   Point delta = b.sub(a);
   if (delta.length() < .001) throw invalid();
   unit = delta.times(1 / delta.length());
  }
  Line offset(double inside) {
   Point start = at.add(new Point(-unit.y, unit.x).times(inside));
   return new Line(start, start.add(unit));
  }
  Point meets(Line b) {
   double determinant = unit.cross(b.unit);
   if (Math.abs(determinant) < .00001) throw invalid();
   return at.add(unit.times(b.at.sub(at).cross(b.unit) / determinant));
  }
  double yAt(double x) { return at.y + (x - at.x) * unit.y / unit.x; }
 }

 static final class Quad {
  // Upper left, upper right, lower right, lower left.
  final Point[] p;
  Quad(Point... points) {
   p = points;
   for (int i = 0; i < 4; i++) {
    if (p[(i + 1) % 4].sub(p[i]).cross(p[(i + 2) % 4].sub(p[(i + 1) % 4])) <= .01) throw invalid();
   }
  }
  Line edge(int i) { return new Line(p[i], p[(i + 1) % 4]); }
  Quad inset(double top, double right, double bottom, double left) {
   return intersection(edge(0).offset(top), edge(1).offset(right), edge(2).offset(bottom), edge(3).offset(left));
  }
  Quad inset(int amount) { return inset(amount, amount, amount, amount); }
  double angle(int i) { return p[(i + 3) % 4].sub(p[i]).angle(p[(i + 1) % 4].sub(p[i])); }
  double edgeLength(int i) { return p[(i + 1) % 4].sub(p[i]).length(); }
  double diagonal(int i) { return p[(i + 2) % 4].sub(p[i]).length(); }
  double minX() { return Math.min(Math.min(p[0].x, p[1].x), Math.min(p[2].x, p[3].x)); }
  double minY() { return Math.min(Math.min(p[0].y, p[1].y), Math.min(p[2].y, p[3].y)); }
  double width() { return Math.max(Math.max(p[0].x, p[1].x), Math.max(p[2].x, p[3].x)) - minX(); }
  double height() { return Math.max(Math.max(p[0].y, p[1].y), Math.max(p[2].y, p[3].y)) - minY(); }
  double area() {
   double total = 0;
   for (int i = 0; i < 4; i++) total += p[i].cross(p[(i + 1) % 4]);
   return total / 2;
  }
 }

 static final class FrameStrip {
  final int side;
  final String label;
  final Point outerStart, outerEnd, innerStart, innerEnd;
  FrameStrip(int side, String label, Point a, Point b, Point c, Point d) {
   this.side = side;
   this.label = label;
   outerStart = a;
   outerEnd = b;
   innerStart = c;
   innerEnd = d;
  }
  Quad outline() {
   return side < 2 ? new Quad(outerStart, outerEnd, innerEnd, innerStart)
    : new Quad(innerStart, innerEnd, outerEnd, outerStart);
  }
 }

 static final class Glass {
  final int number;
  final Quad outline;
  Glass(int number, Quad outline) { this.number = number; this.outline = outline; }
 }

 static final int[] START = {0, 1, 3, 0}, END = {1, 2, 2, 3};
 static final String[] SIDE = {"Üst", "Sağ", "Alt", "Sol"};
 final Quad outside, inside;
 final List<Quad> openings = new ArrayList<>();
 final List<Quad> records = new ArrayList<>();
 final List<FrameStrip> frameStrips = new ArrayList<>();
 final List<Quad> sashes = new ArrayList<>();
 final List<Glass> glass = new ArrayList<>();
 final List<EndDetail> endDetails = new ArrayList<>();

 static final class EndDetail {
  final String name;
  final Point start, end, innerStart, innerEnd;
  final double startAngle, endAngle;
  final TemaJoinery.Cut cut;
  EndDetail(String name, Point start, Point end, Point innerStart, Point innerEnd,
            double startAngle, double endAngle,TemaJoinery.Cut cut) {
   this.cut=cut;
   this.name = name;
   this.start = start;
   this.end = end;
   this.innerStart = innerStart;
   this.innerEnd = innerEnd;
   this.startAngle = startAngle;
   this.endAngle = endAngle;
  }
 }
 final TemaLayout base;
 private final List<TemaLayout.Member> members;

 TemaAngledLayout(TemaLayout base, double top, double bottom, TemaJoinery.Continuous continuous) {
  this.base = base;
  members = base.members(continuous);
  if (Math.abs(top) >= 900 || Math.abs(bottom) >= 900) throw invalid();
  double w = base.width, h = base.height;
  double rise = w * Math.tan(Math.toRadians(top / 10.0));
  double fall = w * Math.tan(Math.toRadians(bottom / 10.0));
  outside = new Quad(new Point(0, Math.max(0, -rise)), new Point(w, Math.max(0, rise)),
   new Point(w, h - Math.max(0, -fall)), new Point(0, h - Math.max(0, fall)));
  inside = outside.inset(base.frame.top.face, base.frame.right.face, base.bottomFace, base.frame.left.face);
  buildFrame();
  for (int i = 0; i < base.bays.size(); i++) openings.add(opening(i));
  for (TemaLayout.Member member : members) records.add(record(member));
 }

 private void buildFrame() {
  frameStrips.add(new FrameStrip(0, "Üst kasa", outside.p[0], outside.p[1], inside.p[0], inside.p[1]));
  boolean hasLeft = !base.rails.isEmpty() && base.rails.get(0).start == 0;
  boolean hasRight = !base.rails.isEmpty() && base.rails.get(base.rails.size() - 1).end == base.width;
  frameStrips.add(new FrameStrip(1, "Sağ kasa", outside.p[1], outside.p[2], inside.p[1],
   hasRight ? inside.p[2] : pointOn(outside.edge(2), inside.p[2].x)));
  frameStrips.add(new FrameStrip(3, "Sol kasa", outside.p[0], outside.p[3], inside.p[0],
   hasLeft ? inside.p[3] : pointOn(outside.edge(2), inside.p[3].x)));
  for (int i = 0; i < base.rails.size(); i++) {
   TemaLayout.Span span = base.rails.get(i);
   Point a = pointOn(outside.edge(2), span.start), b = pointOn(outside.edge(2), span.end);
   Point c = span.start == 0 ? inside.p[3] : pointOn(inside.edge(2), span.start);
   Point d = span.end == base.width ? inside.p[2] : pointOn(inside.edge(2), span.end);
   frameStrips.add(new FrameStrip(2, base.rails.size() == 1 ? "Alt kasa" : "Alt kasa " + (i + 1), a, b, c, d));
  }
  for (FrameStrip strip : frameStrips) strip.outline();
 }

 private static Point pointOn(Line line, double x) { return new Point(x, line.yAt(x)); }

 private Quad opening(int index) {
  int[] cell = base.cells.get(index);
  TemaLayout.Opening bay = base.bays.get(index);
  Line top = horizontal(cell[TemaLayout.TOP]).offset(bay.top - base.y(cell[TemaLayout.TOP]));
  Line bottom = bay.door ? outside.edge(2)
   : horizontal(cell[TemaLayout.BOTTOM]).offset(bay.bottom - base.y(cell[TemaLayout.BOTTOM]));
  return intersection(top, vertical(bay.right), bottom, vertical(bay.left));
 }

 private Quad record(TemaLayout.Member m) {
  double low = m.axis - m.section.face / 2, high = low + m.section.face;
  if (m.vertical) {
   Line top = horizontal(m.gridStart).offset(m.start - base.y(m.gridStart));
   Line bottom = m.floorEnd ? outside.edge(2) : horizontal(m.gridEnd).offset(m.end - base.y(m.gridEnd));
   return intersection(top, vertical(high), bottom, vertical(low));
  }
  Line axis = horizontal(m.gridAxis);
  return intersection(axis.offset(low - m.axis), vertical(m.end), axis.offset(high - m.axis), vertical(m.start));
 }

 private Line horizontal(int at) {
  double fraction = (double) at / base.scale;
  return new Line(inside.p[0].add(inside.p[3].sub(inside.p[0]).times(fraction)),
   inside.p[1].add(inside.p[2].sub(inside.p[1]).times(fraction)));
 }

 private static Line vertical(double x) { return new Line(new Point(x, 0), new Point(x, 1)); }

 private static Quad intersection(Line top, Line right, Line bottom, Line left) {
  Quad q = new Quad(top.meets(left), top.meets(right), bottom.meets(right), bottom.meets(left));
  if (q.p[1].x <= q.p[0].x || q.p[2].y <= q.p[1].y || q.p[3].y <= q.p[0].y) throw invalid();
  return q;
 }

 private static IllegalArgumentException invalid() {
  return new IllegalArgumentException("Bu eğim ve profil paylarıyla geçerli bir açıklık oluşmuyor. Dış boyu veya eğimi kontrol edin.");
 }

 void makeCuts(TemaJoinery.Order order, TemaJoinery.Plan plan) {
  TemaLayout.Section[] frame = {base.frame.top, base.frame.right, base.frame.bottom, base.frame.left};
  for (FrameStrip strip : frameStrips) {
   addCut(plan, frame[strip.side].code, strip.side % 2 == 0 ? "Kasa yatay" : "Kasa dikey",
    strip.label, strip.outerStart, strip.outerEnd, strip.innerStart, strip.innerEnd, order.quantity, false);
  }
  int frameJoint = order.frameJoint == null ? order.joint : order.frameJoint;
  int mullionJoint = order.mullionJoint == null ? order.joint : order.mullionJoint;
  for (int i = 0; i < members.size(); i++) {
   TemaLayout.Member m = members.get(i);
   Quad q = records.get(i);
   int side = m.vertical ? 3 : 0;
   int a = START[side], b = END[side], c = m.vertical ? 1 : 3, d = 2;
   Point axis = q.edge(m.vertical ? 1 : 0).unit;
   int first = m.floorEnd && m.frameStart ? 0 : m.frameStart ? frameJoint : mullionJoint;
   int last = m.floorEnd ? 0 : m.frameEnd ? frameJoint : mullionJoint;
   Point shiftStart = axis.times(-first), shiftEnd = axis.times(last);
   addCut(plan, m.section.code, m.vertical ? "Dikey orta kayıt" : "Yatay orta kayıt",
    (i + 1) + ". orta kayıt", q.p[a].add(shiftStart), q.p[b].add(shiftEnd),
    q.p[c].add(shiftStart), q.p[d].add(shiftEnd), order.quantity, false);
   plan.mullionEnds += 2 * order.quantity;
  }
  plan.frameCorners = (2 + (TemaJoinery.hasFrameCorner(base, false, true) ? 1 : 0)
   + (TemaJoinery.hasFrameCorner(base, false, false) ? 1 : 0)) * order.quantity;
  for (int i = 0; i < openings.size(); i++) {
   int number = i + 1;
   Quad opening = openings.get(i);
   if (order.emptyCells.contains(number)) continue;
   boolean movable = order.openingSashes.contains(number);
   TemaJoinery.Bead bead = movable ? order.sashBead : order.fixedBead;
   Quad seating = opening;
   TemaLayout.Section selectedSash = null, selectedSkirt = null;
   String location = number + ". bölme · ";
   if (movable) {
    TemaLayout.Section sash = order.sashProfiles.get(number);
    if (sash == null) sash = new TemaLayout.Section(order.sashCode, order.sashFace);
    TemaLayout.Section bottom = order.skirtProfiles.get(number);
    selectedSash = sash;
    selectedSkirt = bottom;
    if (bottom == null) bottom = sash;
    Quad contour = opening.inset(TemaJoinery.SASH_GAP);
    sashes.add(contour);
    seating = contour.inset(sash.face, sash.face, bottom.face, sash.face);
    addSurround(plan, contour, seating, new TemaLayout.Section[]{sash, sash, bottom, sash}, "kanat", location, order.quantity, false);
    if (order.adapterCode != null) {
     TemaCatalog.Profile adapter = TemaCatalog.C60_ADAPTER;
     TemaLayout.Section section = new TemaLayout.Section(order.adapterCode, adapter.face);
     addSurround(plan, opening, opening.inset(section.face), same(section), "kanat adaptörü", location, order.quantity, false);
    }
   }
   if (order.aldoksBeads) {
    TemaLayout.Opening nominal = base.bays.get(i);
    int[] target = TemaJoinery.aldoksBeadDimensions(nominal.width(), nominal.height(),
     selectedSash, selectedSkirt, order.sashCorner, order.aldoksDrawing);
    int nominalWidth = nominal.width(), nominalHeight = nominal.height();
    if (selectedSash != null) {
     nominalWidth -= 2 * (TemaJoinery.SASH_GAP + selectedSash.face);
     nominalHeight -= 2 * TemaJoinery.SASH_GAP + selectedSash.face
      + (selectedSkirt == null ? selectedSash.face : selectedSkirt.face);
    }
    double vertical = (nominalHeight - target[1]) / 2.0;
    double horizontal = (nominalWidth - target[0]) / 2.0;
    seating = seating.inset(vertical, horizontal, vertical, horizontal);
   }
   if (bead != null) {
    TemaLayout.Section section = new TemaLayout.Section(bead.code, bead.face);
    Quad beadOuter = seating.inset(-bead.edgeAdjustment);
    addButtBeads(plan, beadOuter, section, location, order.quantity, order.aldoksBeads);
   }
   Quad glassCut = seating.inset(TemaJoinery.GLASS_DEDUCTION / 2);
   glass.add(new Glass(number, glassCut));
   plan.glassArea = plan.glassArea.add(BigDecimal.valueOf(glassCut.area()).multiply(BigDecimal.valueOf(order.quantity)).movePointLeft(8));
  }
 }

 private void addButtBeads(TemaJoinery.Plan plan, Quad q, TemaLayout.Section section,
                           String location, int quantity, boolean seatingIncludesEndPay) {
  int face = section.face;
  Line head = q.edge(0), sill = q.edge(2), left = q.edge(3), right = q.edge(1);
  Line headInside = head.offset(face), sillInside = sill.offset(face);
  Line leftInside = left.offset(face), rightInside = right.offset(face);
  addCut(plan, section.code, "Cam çıtası yatay", location + "Üst cam çıtası",
   q.p[0], q.p[1], headInside.meets(left), headInside.meets(right), quantity, true);
  addCut(plan, section.code, "Cam çıtası yatay", location + "Alt cam çıtası",
   q.p[3], q.p[2], sillInside.meets(left), sillInside.meets(right), quantity, true);
  Line start = seatingIncludesEndPay ? head : headInside, end = seatingIncludesEndPay ? sill : sillInside;
  addCut(plan, section.code, "Cam çıtası dikey", location + "Sol cam çıtası",
   start.meets(left), end.meets(left), start.meets(leftInside), end.meets(leftInside), quantity, true);
  addCut(plan, section.code, "Cam çıtası dikey", location + "Sağ cam çıtası",
   start.meets(right), end.meets(right), start.meets(rightInside), end.meets(rightInside), quantity, true);
 }

 private static TemaLayout.Section[] same(TemaLayout.Section s) { return new TemaLayout.Section[]{s, s, s, s}; }

 private void addSurround(TemaJoinery.Plan plan, Quad outer, Quad inner, TemaLayout.Section[] sections,
                                 String part, String location, int quantity, boolean bead) {
  for (int i = 0; i < 4; i++) {
   int a = START[i], b = END[i];
   addCut(plan, sections[i].code, part + (i % 2 == 0 ? " yatay" : " dikey"),
    location + SIDE[i] + " " + part, outer.p[a], outer.p[b], inner.p[a], inner.p[b], quantity, bead);
  }
 }

 private void addCut(TemaJoinery.Plan plan, String code, String part, String location,
                            Point a, Point b, Point c, Point d, int quantity, boolean bead) {
  Point along = b.sub(a);
  double first = along.angle(c.sub(a)), last = along.times(-1).angle(d.sub(b));
  double length = along.length();
  if (length <= 0 || d.sub(c).dot(along) <= 0) throw invalid();
  int outer = (int) Math.round(length), inner = (int) Math.round(d.sub(c).length());
  Point axis = along.times(1 / length);
  double innerStart = c.sub(a).dot(axis), innerEnd = d.sub(a).dot(axis);
  int stock = (int) Math.ceil(Math.max(length, innerEnd) - Math.min(0, innerStart) - 1e-8);
  TemaJoinery.Cut cut=plan.addAngledCut(code,part,stock,first,last,quantity,outer,inner,location,bead);
  endDetails.add(new EndDetail(location,a,b,c,d,first,last,cut));
 }
}
