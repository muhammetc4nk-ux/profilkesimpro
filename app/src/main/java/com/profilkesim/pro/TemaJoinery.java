package com.profilkesim.pro;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;

/** Rectangular joinery geometry. Dimensions are integer tenths of a millimetre. */
final class TemaJoinery {
 static final int SASH_GAP = 5 * ShopDimensions.PER_MM;
 static final int GLASS_DEDUCTION = 10 * ShopDimensions.PER_MM;
 private static final int ALDOKS_BEAD_END = 17 * ShopDimensions.PER_MM;

 enum Corner { MITER, VERTICAL_FULL, HORIZONTAL_FULL }
 enum Continuous { VERTICAL, HORIZONTAL }
 enum ProfileRole { FRAME, MULLION, SASH }

 static final class Order {
  BalconyPlan balcony;
  TemaLayout layout;
  Map<String,Integer> recordAngles = Collections.emptyMap();
  Map<Integer,TemaLayout.Section> sashProfiles = Collections.emptyMap();
  Map<Integer,TemaLayout.Section> skirtProfiles = Collections.emptyMap();
  boolean removeDoorSills;
  boolean aldoksDrawing, aldoksBeads, beadsOnlyWithAngles;
  int width, height, quantity;
  double topSlope, bottomSlope;
  String frameCode, mullionCode, sashCode;
  int frameFace, mullionFace, sashFace;
  int vertical, horizontal, joint;
  Integer frameJoint, mullionJoint;
  Set<Integer> emptyCells = Collections.emptySet();
  Bead fixedBead, sashBead;
  String adapterCode;
  Corner corner = Corner.MITER;
  Corner sashCorner = Corner.MITER;
  Continuous continuous = Continuous.VERTICAL;
  List<Integer> columnOpenings = Collections.emptyList(), rowOpenings = Collections.emptyList();
  Set<Integer> openingSashes = Collections.emptySet();
 }

 static final class Bead {
  final String code;
  final int face, edgeAdjustment;
  final Corner corner;

  Bead(String code, int face, int edgeAdjustment, Corner corner) {
   this.code = code;
   this.face = face;
   this.edgeAdjustment = edgeAdjustment;
   this.corner = corner;
  }
 }

 static final class Cut {
  final String code, role;
  final int length, angle, endAngle, outerLength, innerLength;
  int quantity;
  final double firstDegrees, lastDegrees;
  final Map<String,Integer> locations = new LinkedHashMap<>();

  boolean angledBead, developed;
  boolean vertical() { return role.toLowerCase(java.util.Locale.ROOT).contains("dikey"); }
  String instructions(String location) {
   return location + " · " + (vertical() ? "Üst " : "Sol ") + degree(firstDegrees) + " · "
    + (vertical() ? "Alt " : "Sağ ") + degree(lastDegrees);
  }

  String endAngles() { return degree(firstDegrees) + "/" + degree(lastDegrees); }

  Cut(String code, String role, int length, int angle, int endAngle, int quantity) {
   this(code, role, length, angle, endAngle, quantity, -1, -1);
  }

  Cut(String code, String role, int length, double angle, double endAngle, int quantity, int outerLength, int innerLength) {
   this.outerLength = outerLength;
   this.innerLength = innerLength;
   this.code = code;
   this.role = role;
   this.length = length;
   this.firstDegrees = angle;
   this.lastDegrees = endAngle;
   this.angle = (int) Math.round(angle);
   this.endAngle = (int) Math.round(endAngle);
   this.quantity = quantity;
  }
 }

 static String degree(double angle) {
  return BigDecimal.valueOf(Math.round(angle * 100), 2).stripTrailingZeros().toPlainString().replace('.', ',') + "°";
 }

 static final class Pane {
  final int number, width, height, insideWidth, insideHeight;
  final TemaLayout.Section sash, skirt;
  final String adapterCode;

  Pane(int number, int insideWidth, int insideHeight, TemaLayout.Section sash, TemaLayout.Section skirt, String adapterCode) {
   this.number = number;
   this.insideWidth = insideWidth;
   this.insideHeight = insideHeight;
   this.width = insideWidth - GLASS_DEDUCTION;
   this.height = insideHeight - GLASS_DEDUCTION;
   this.sash = sash;
   this.skirt = skirt;
   this.adapterCode = adapterCode;
  }
 }

 static final class ProfileMark {
  final String code;
  final int face, length, axis, start, end;
  final boolean vertical;
  final ProfileRole role;
  Cut cut;

  ProfileMark(TemaLayout.Section section, int length, int axis, int start, int end, boolean vertical, ProfileRole role) {
   this.code = section.code;
   this.face = section.face;
   this.length = length;
   this.axis = axis;
   this.start = start;
   this.end = end;
   this.vertical = vertical;
   this.role = role;
  }

  String allowanceText() {
   return "Pay " + ShopDimensions.mm(face) + " mm";
  }

 }

 static final class Plan {
  final List<Cut> cuts = new ArrayList<>();
  final List<Pane> panes = new ArrayList<>();
  final List<ProfileMark> profileMarks = new ArrayList<>();
  final List<Integer> columns, rows;
  final TemaLayout layout;
  TemaAngledLayout angled;
  BigDecimal glassArea = BigDecimal.ZERO;
  int mullionEnds, frameCorners;
  final Map<String,Integer> sashAngles = new LinkedHashMap<>();

  Plan(List<Integer> columns, List<Integer> rows, TemaLayout layout) {
   this.columns = columns;
   this.rows = rows;
   this.layout = layout;
  }

  Cut addAngledCut(String code, String role, int length, double first, double last, int quantity,
                     int outer, int inner, String location, boolean bead) {
   Cut cut = new Cut(code, role, length, first, last, quantity, outer, inner);
   cut.locations.put(location, quantity);
   cut.angledBead = bead;
   cut.developed = true;
   cuts.add(cut);
   return cut;
  }

  Map<String, List<Cut>> cutsByProfile() {
   Map<String, List<Cut>> grouped = new LinkedHashMap<>();
   for (Cut cut : cuts) {
    List<Cut> parts = grouped.get(cut.code);
    if (parts == null) {
     parts = new ArrayList<>();
     grouped.put(cut.code, parts);
    }
    parts.add(cut);
   }
   return grouped;
  }

  void addCut(String code, String role, int length, int angle, int quantity) {
   addCut(code, role, length, angle, angle, quantity);
  }

  void addCut(String code, String role, int length, int angle, int endAngle, int quantity) {
   addCut(code, role, length, angle, endAngle, quantity, -1, -1);
  }

  Cut addCut(String code, String role, int length, int angle, int endAngle, int quantity, int outerLength, int innerLength) {
   if (length <= 0) throw new IllegalArgumentException(role + " kesim boyu sıfırdan büyük olmalı.");
   for (Cut cut : cuts) {
    if (cut.code.equals(code) && cut.role.equals(role) && cut.angle == angle && cut.endAngle == endAngle && cut.length == length
     && cut.outerLength == outerLength && cut.innerLength == innerLength) {
     cut.quantity += quantity;
     return cut;
    }
   }
   Cut cut = new Cut(code, role, length, angle, endAngle, quantity, outerLength, innerLength);
   cuts.add(cut);
   return cut;
  }
 }

 private TemaJoinery() {}

 static int glassAllowance(TemaLayout.Section sash) {
  return GLASS_DEDUCTION + (sash == null ? 0 : 2 * (SASH_GAP + sash.face));
 }

 static void addManualCuts(Plan plan, String input) {
  int lineNumber = 0;
  for (String line : input.split("\\r?\\n")) {
   lineNumber++;
   if (line.trim().isEmpty()) continue;
   String[] fields = line.split(";", -1);
   if (fields.length != 4 || fields[0].trim().isEmpty()) {
    throw new IllegalArgumentException("Ek kesim satırı " + lineNumber + " için kod;ölçü;adet;açı girin.");
   }
   int length = ShopDimensions.tenths(fields[1], "Ek kesim boyu");
   int quantity, angle;
   try {
    quantity = Integer.parseInt(fields[2].trim());
    angle = Integer.parseInt(fields[3].trim());
   } catch (NumberFormatException error) {
    throw new IllegalArgumentException("Ek kesim satırı " + lineNumber + " için adet ve açıyı kontrol edin.");
   }
   if (quantity < 1 || quantity > 1000 || (angle != 45 && angle != 90)) {
    throw new IllegalArgumentException("Ek kesim adedi 1–1000, açı 45° veya 90° olmalı.");
   }
   plan.addCut(TemaCatalog.normalizeCode(fields[0]), "Ek katalog kesimi", length, angle, quantity);
  }
 }

 static Plan calculate(Order o) {
  if (o.width <= 0 || o.height <= 0 || o.frameFace <= 0 || o.quantity <= 0
    || o.vertical < 0 || o.horizontal < 0 || o.vertical > 12 || o.horizontal > 12) {
   throw new IllegalArgumentException("Kasa dış ölçülerini, profil yüzünü, adedi ve kayıt sayısını kontrol edin.");
  }
  boolean hasMullion = o.vertical + o.horizontal > 0;
  if (hasMullion && o.mullionFace <= 0) throw new IllegalArgumentException("Orta kayıt yüz ölçüsü sıfırdan büyük olmalı.");
  if (!o.openingSashes.isEmpty() && o.sashFace <= 0) throw new IllegalArgumentException("Kanat yüz ölçüsü sıfırdan büyük olmalı.");
  Plan plan = o.layout != null ? new Plan(Collections.singletonList(o.layout.innerWidth),
   Collections.singletonList(o.layout.innerHeight), o.layout) : gridPlan(o);
  for (int index : o.openingSashes) {
   if (index < 1 || index > plan.layout.bays.size()) {
    throw new IllegalArgumentException("Kanat hücresi 1–" + plan.layout.bays.size() + " aralığında olmalı.");
   }
  }
  if (o.topSlope != 0 || o.bottomSlope != 0 || TemaMiterGeometry.active(o.recordAngles)) {
   plan.angled = developedShape(plan.layout, o);
   plan.angled.makeCuts(o, plan);
   populateNominalDrawing(o, plan);
   return plan;
  }
  plan.sashAngles.putAll(o.recordAngles);
  addFrame(o, plan);
  int frameJoint = o.frameJoint == null ? o.joint : o.frameJoint;
  int mullionJoint = o.mullionJoint == null ? o.joint : o.mullionJoint;
  for (TemaLayout.Member member : plan.layout.members(o.continuous, o.recordAngles)) {
   int outer = member.edgeLength(true, frameJoint, mullionJoint);
   int inner = member.edgeLength(false, frameJoint, mullionJoint);
   if (outer <= 0 || inner <= 0) throw new IllegalArgumentException("Orta kayıt uç payları profil boyuna sığmıyor.");
   int length = Math.max(outer, inner);
   Cut recordCut = plan.addCut(member.section.code, member.vertical ? "Dikey orta kayıt" : "Yatay orta kayıt",
    length, member.startAngle, member.endAngle, o.quantity,
    outer, inner);
   ProfileMark mark=new ProfileMark(member.section,length,member.axis,member.start,member.end,member.vertical,ProfileRole.MULLION);
   mark.cut=recordCut;
   plan.profileMarks.add(mark);
   plan.mullionEnds += (member.floorEnd ? 1 : 2) * o.quantity;
  }
  for (int index = 0; index < plan.layout.bays.size(); index++) {
   int number = index + 1;
   if (o.emptyCells.contains(number)) continue;
   TemaLayout.Opening bay = plan.layout.bays.get(index);
   addPaneDimensions(o, plan, number, bay, o.openingSashes.contains(number));
  }
  if (o.aldoksBeads) plan.cuts.sort((a, b) -> Integer.compare(beadCutSequence(a), beadCutSequence(b)));
  return plan;
 }

 static void populateNominalDrawing(Order o, Plan plan) {
  plan.sashAngles.putAll(o.recordAngles);
  for (int index = 0; index < plan.layout.bays.size(); index++) {
   int number = index + 1;
   if (o.emptyCells.contains(number)) continue;
   TemaLayout.Opening bay = plan.layout.bays.get(index);
   boolean opening = o.openingSashes.contains(number);
   TemaLayout.Section sash = null, skirt = null;
   int width = bay.width(), height = bay.height();
   if (opening) {
    sash = o.sashProfiles.get(number);
    if (sash == null) sash = new TemaLayout.Section(o.sashCode, o.sashFace);
    skirt = o.skirtProfiles.get(number);
    width -= 2 * SASH_GAP;
    height -= 2 * SASH_GAP;
    int bottomFace = skirt == null ? sash.face : skirt.face;
    width -= 2 * sash.face;
    height -= sash.face + bottomFace;
   }
   if (width <= 0 || height <= 0) continue;
   int[] beadDimensions = o.aldoksBeads
    ? aldoksBeadDimensions(bay.width(), bay.height(), sash, skirt, o.sashCorner, o.aldoksDrawing)
    : null;
   int paneWidth = beadDimensions == null ? width : beadDimensions[0];
   int paneHeight = beadDimensions == null ? height : beadDimensions[1];
   if (paneWidth <= 0 || paneHeight <= 0) continue;
   plan.panes.add(new Pane(number, paneWidth, paneHeight, sash, skirt, opening ? o.adapterCode : null));
  }
 }

 static TemaAngledLayout developedShape(TemaLayout layout, Order order) {
  if (!TemaMiterGeometry.active(order.recordAngles)) {
   return new TemaAngledLayout(layout, order.topSlope, order.bottomSlope, order.continuous);
  }
  TemaMiterGeometry.Result result = TemaMiterGeometry.solve(layout, order.recordAngles, order.continuous);
  result.requireValid();
  return result.shape;
 }

 static Plan gridPlan(Order o) {
  int columnCount = o.vertical + 1, rowCount = o.horizontal + 1;
  Set<Integer> doors = new LinkedHashSet<>();
  if (o.removeDoorSills) {
   for (int i = columnCount * (rowCount - 1) + 1; i <= columnCount * rowCount; i++) {
    if (o.openingSashes.contains(i)) doors.add(i);
   }
  }
  int width = o.width - 2 * o.frameFace;
  int height = o.height - o.frameFace - (doors.size() == columnCount ? 0 : o.frameFace);
  List<Integer> columns = openings(width - o.vertical * o.mullionFace, columnCount, o.columnOpenings, "Yatay");
  List<Integer> rows = openings(height - o.horizontal * o.mullionFace, rowCount, o.rowOpenings, "Dikey");
  int scale = 1_000_000;
  List<Integer> xs = gridCentres(columns, o.mullionFace, width, scale);
  List<Integer> ys = gridCentres(rows, o.mullionFace, height, scale);
  List<int[]> bays = new ArrayList<>();
  for (int y = 0; y < rowCount; y++) {
   for (int x = 0; x < columnCount; x++) bays.add(new int[]{xs.get(x), ys.get(y), xs.get(x + 1), ys.get(y + 1)});
  }
  List<TemaLayout.Record> records = new ArrayList<>();
  if (o.vertical + o.horizontal > 0) {
   TemaLayout.Section profile = new TemaLayout.Section(o.mullionCode, o.mullionFace);
   if (o.continuous == Continuous.VERTICAL) addGridRecords(records, xs, true, profile, scale);
   addGridRecords(records, ys, false, profile, scale);
   if (o.continuous == Continuous.HORIZONTAL) addGridRecords(records, xs, true, profile, scale);
  }
  TemaLayout.Frame frame = new TemaLayout.Frame(new TemaLayout.Section(o.frameCode, o.frameFace));
  return new Plan(columns, rows, new TemaLayout(o.width, o.height, frame, scale, bays, records, doors));
 }

 private static List<Integer> gridCentres(List<Integer> openings, int face, int span, int scale) {
  List<Integer> centres = new ArrayList<>();
  centres.add(0);
  int position = face / 2;
  for (int i = 0; i + 1 < openings.size(); i++) {
   position += openings.get(i);
   centres.add((int)Math.round((double)position * scale / span));
   position += face;
  }
  centres.add(scale);
  return centres;
 }

 private static void addGridRecords(List<TemaLayout.Record> out, List<Integer> centres, boolean vertical,
                                    TemaLayout.Section profile, int scale) {
  for (int i = 1; i + 1 < centres.size(); i++) {
   int at = centres.get(i);
   out.add(vertical ? new TemaLayout.Record(at, 0, at, scale, profile)
    : new TemaLayout.Record(0, at, scale, at, profile));
  }
 }

 private static List<Integer> openings(int net, int count, List<Integer> entered, String axis) {
  if (net < count) throw new IllegalArgumentException(axis + " boşluk kasa ve kayıt ölçülerine sığmıyor.");
  if (!entered.isEmpty()) {
   long sum = 0;
   for (int opening : entered) {
    if (opening <= 0) throw new IllegalArgumentException(axis + " açıklıklar sıfırdan büyük olmalı.");
    sum += opening;
   }
   if (entered.size() != count || sum != net) {
    throw new IllegalArgumentException(axis + " eksende " + count + " açıklık girin. Toplamları "
     + ShopDimensions.mm(net) + " mm olmalı.");
   }
   return new ArrayList<>(entered);
  }
  List<Integer> values = new ArrayList<>();
  for (int i = 0; i < count; i++) values.add(net / count + (i < net % count ? 1 : 0));
  return values;
 }

 private static void addRectangle(Plan plan, String code, String role, int width, int height,
                                  int face, Corner corner, int quantity) {
  int angle = corner == Corner.MITER ? 45 : 90;
  plan.addCut(code, role + " yatay", horizontalLength(width, face, corner), angle, 2 * quantity);
  plan.addCut(code, role + " dikey", verticalLength(height, face, corner), angle, 2 * quantity);
 }

 private static int horizontalLength(int width, int face, Corner corner) {
  return corner == Corner.VERTICAL_FULL ? width - 2 * face : width;
 }

 private static int verticalLength(int height, int face, Corner corner) {
  return corner == Corner.HORIZONTAL_FULL ? height - 2 * face : height;
 }

 static Corner frameCorner(TemaLayout.Frame frame, Corner configured, boolean top, boolean left) {
  TemaLayout.Section rail = top ? frame.top : frame.bottom;
  TemaLayout.Section jamb = left ? frame.left : frame.right;
  if (isAngleProfile(rail)) return Corner.HORIZONTAL_FULL;
  if (isAngleProfile(jamb)) return Corner.VERTICAL_FULL;
  if (isSkirt(rail)) return Corner.VERTICAL_FULL;
  if (isSkirt(jamb)) return Corner.HORIZONTAL_FULL;
  Corner selected = frame.corner(top, left);
  return selected == null ? configured : selected;
 }

 private static boolean isAngleProfile(TemaLayout.Section section) {
  return "T.3011".equals(section.code);
 }

 private static boolean isSkirt(TemaLayout.Section section) {
  return "T.3010".equals(section.code) || "T.3109".equals(section.code);
 }

 static final class CornerFit {
  final Corner joint;
  final int railAngle, jambAngle, inside;
  final boolean edited, fits;

  CornerFit(Corner joint, int rail, int jamb, int railFace, int jambFace) {
   edited = rail != 0 || jamb != 0;
   int defaultAngle = joint == Corner.MITER ? 45 : 90;
   if (rail == 0) rail = jamb == 0 ? defaultAngle : matchingMiter(jamb);
   if (jamb == 0) jamb = rail == 0 ? defaultAngle : matchingMiter(rail);
   railAngle = rail == 0 ? defaultAngle : rail;
   jambAngle = jamb == 0 ? defaultAngle : jamb;
   boolean square = railAngle == 90 && jambAngle == 90;
   this.joint = !edited ? joint : square
    ? (joint == Corner.MITER ? Corner.HORIZONTAL_FULL : joint) : Corner.MITER;
   inside = square ? 90 : railAngle + jambAngle;
   fits = !edited || square || (railAngle < 90 && jambAngle < 90 && inside == 90
    && Math.abs(TemaLayout.cutProjection(railFace, railAngle) - jambFace) <= 1
    && Math.abs(TemaLayout.cutProjection(jambFace, jambAngle) - railFace) <= 1);
  }

  private String heading(boolean top, boolean left) {
   return (top ? "Üst " : "Alt ") + (left ? "sol" : "sağ");
  }

  String direction(boolean top, boolean left) {
   if (railAngle == 90) return "Düz";
   boolean slopesRight = (top == left) == (railAngle < 90);
   return slopesRight ? "Sağa eğimli" : "Sola eğimli";
  }

  String message(boolean top, boolean left) {
   return heading(top, left) + " · " + direction(top, left) + " · İç açı " + inside + "°"
    + (fits ? "" : inside != 90 ? " · Kesimler 90° köşeye uymuyor"
    : " · Kesim çizgisi profil yüzlerine uymuyor");
  }
 }

 static boolean hasFrameCorner(TemaLayout layout, boolean top, boolean left) {
  if (top) return true;
  if (layout.rails.isEmpty()) return false;
  return left ? layout.rails.get(0).start == 0 : layout.rails.get(layout.rails.size() - 1).end == layout.width;
 }

 static CornerFit frameFit(TemaLayout layout, Corner setting, boolean top, boolean left, int railAngle, int jambAngle) {
  TemaLayout.Frame frame = layout.frame;
  return new CornerFit(frameCorner(frame, setting, top, left), railAngle, jambAngle,
   (top ? frame.top : frame.bottom).face, (left ? frame.left : frame.right).face);
 }

 static CornerFit frameFit(TemaLayout layout, Corner setting, boolean top, boolean left) {
  return frameFit(layout, setting, top, left, layout.frame.explicitAngle(top ? 0 : 1, left ? 0 : 1),
   layout.frame.explicitAngle(left ? 2 : 3, top ? 0 : 1));
 }

 static int defaultFrameAngle(TemaLayout layout, Corner setting, int side, int end) {
  boolean across = side < 2, top = across ? side == 0 : end == 0, left = across ? end == 0 : side == 2;
  if (!hasFrameCorner(layout, top, left)) return 90;
  int mate = layout.frame.explicitAngle(across ? (left ? 2 : 3) : (top ? 0 : 1),
   across ? (top ? 0 : 1) : (left ? 0 : 1));
  CornerFit fit = frameFit(layout, setting, top, left, across ? 0 : mate, across ? mate : 0);
  return across ? fit.railAngle : fit.jambAngle;
 }

 static final class FramePiece {
  final TemaLayout.Section section;
  final int side, outerStart, outerEnd, innerStart, innerEnd, startAngle, endAngle;

  FramePiece(TemaLayout.Section section, int side, int start, int end, Corner first, Corner last,
             int firstFace, int lastFace, int firstAngle, int lastAngle) {
   this.section = section;
   this.side = side;
   boolean horizontal = side < 2;
   Corner full = horizontal ? Corner.HORIZONTAL_FULL : Corner.VERTICAL_FULL;
   int[] startOffsets = offsets(section.face, first, full, firstFace, firstAngle);
   int[] endOffsets = offsets(section.face, last, full, lastFace, lastAngle);
   outerStart = start + startOffsets[0];
   outerEnd = end - endOffsets[0];
   innerStart = start + startOffsets[1];
   innerEnd = end - endOffsets[1];
   startAngle = firstAngle != 0 ? firstAngle : first == Corner.MITER ? 45 : 90;
   endAngle = lastAngle != 0 ? lastAngle : last == Corner.MITER ? 45 : 90;
  }

  private static int[] offsets(int face, Corner joint, Corner full, int adjacent, int angle) {
   int shoulder = joint == full || joint == Corner.MITER ? 0 : adjacent;
   if (angle == 0) return new int[]{shoulder, joint == Corner.MITER ? adjacent : shoulder};
   if (angle == 90) return new int[]{shoulder, shoulder};
   int shift = TemaLayout.cutProjection(face, angle);
   return new int[]{angle > 90 ? shoulder + shift : shoulder, angle < 90 ? shoulder + shift : shoulder};
  }

  int length() { return Math.max(outerEnd - outerStart, innerEnd - innerStart); }
  int axis(TemaLayout l) {
   if (side == 0 || side == 2) return section.face / 2;
   return (side == 1 ? l.height : l.width) - section.face / 2;
  }
 }

 static List<FramePiece> framePieces(TemaLayout layout, Corner setting) {
  TemaLayout.Frame f = layout.frame;
  CornerFit tl = frameFit(layout, setting, true, true), tr = frameFit(layout, setting, true, false);
  CornerFit bl = frameFit(layout, setting, false, true), br = frameFit(layout, setting, false, false);
  List<FramePiece> pieces = new ArrayList<>();
  pieces.add(new FramePiece(f.top, 0, 0, layout.width, tl.joint, tr.joint, f.left.face, f.right.face,
   tl.edited ? tl.railAngle : 0, tr.edited ? tr.railAngle : 0));
  boolean leftSill = false, rightSill = false;
  for (int rail = 0; rail < layout.rails.size(); rail++) {
   TemaLayout.Span span = layout.rails.get(rail);
   boolean left = span.start == 0, right = span.end == layout.width;
   leftSill |= left;
   rightSill |= right;
   pieces.add(new FramePiece(f.bottom, 1, span.start, span.end,
    left ? bl.joint : Corner.HORIZONTAL_FULL, right ? br.joint : Corner.HORIZONTAL_FULL,
    left ? f.left.face : 0, right ? f.right.face : 0,
    left ? (bl.edited ? bl.railAngle : 0) : f.railAngle(rail, 0),
    right ? (br.edited ? br.railAngle : 0) : f.railAngle(rail, 1)));
  }
  pieces.add(new FramePiece(f.left, 2, 0, layout.height, tl.joint, leftSill ? bl.joint : Corner.VERTICAL_FULL,
   f.top.face, leftSill ? f.bottom.face : 0, tl.edited ? tl.jambAngle : 0,
   leftSill && bl.edited ? bl.jambAngle : f.explicitAngle(2, 1)));
  pieces.add(new FramePiece(f.right, 3, 0, layout.height, tr.joint, rightSill ? br.joint : Corner.VERTICAL_FULL,
   f.top.face, rightSill ? f.bottom.face : 0, tr.edited ? tr.jambAngle : 0,
   rightSill && br.edited ? br.jambAngle : f.explicitAngle(3, 1)));
  return pieces;
 }

 private static void addFrame(Order o, Plan plan) {
  TemaLayout layout = plan.layout;
  boolean leftSill = !layout.rails.isEmpty() && layout.rails.get(0).start == 0;
  boolean rightSill = !layout.rails.isEmpty() && layout.rails.get(layout.rails.size() - 1).end == layout.width;
  plan.frameCorners = (2 + (leftSill ? 1 : 0) + (rightSill ? 1 : 0)) * o.quantity;
  int rail = 0;
  for (FramePiece piece : framePieces(layout, o.corner)) {
   boolean vertical = piece.side >= 2;
   String role = vertical ? "Kasa dikey" : piece.side == 1 && !(layout.rails.size() == 1 && leftSill && rightSill)
    ? "Kasa alt yatay" : "Kasa yatay";
   String location = piece.side == 1 && layout.rails.size() > 1 ? "Alt kasa " + (++rail)
    : sideLocation("kasa", piece.side);
   ProfileMark mark=new ProfileMark(piece.section,piece.length(),piece.axis(layout),
    Math.min(piece.outerStart,piece.innerStart),Math.max(piece.outerEnd,piece.innerEnd),vertical,ProfileRole.FRAME);
   mark.cut=addFrameCut(plan,piece,role,o.quantity,location);
   plan.profileMarks.add(mark);
  }
 }

 static String sashAngleKey(int number, int side, int end) {
  return "a:sash:" + number + ":" + side + ":" + end;
 }

 private static String sideLocation(String name, int side) {
  return new String[]{"Üst ", "Alt ", "Sol ", "Sağ "}[side] + name;
 }

 private static Cut addFrameCut(Plan plan, FramePiece piece, String role, int quantity, String location) {
  if (piece.outerEnd <= piece.outerStart || piece.innerEnd <= piece.innerStart) {
   throw new IllegalArgumentException(role + " uç açıları profil boyuna sığmıyor.");
  }
  Cut cut = plan.addCut(piece.section.code, role, piece.length(), piece.startAngle, piece.endAngle, quantity,
   piece.outerEnd - piece.outerStart, piece.innerEnd - piece.innerStart);
  cut.locations.merge(location, quantity, Integer::sum);
  return cut;
 }

 static List<FramePiece> sashPieces(int number, TemaLayout.Section sash, TemaLayout.Section skirt,
                                    Corner setting, int width, int height, Map<String,Integer> angles) {
  Corner upper = skirt == null ? setting : Corner.MITER;
  Corner lower = skirt == null ? setting : Corner.VERTICAL_FULL;
  TemaLayout.Section bottom = skirt == null ? sash : skirt;
  List<FramePiece> pieces = new ArrayList<>(4);
  for (int side = 0; side < 4; side++) {
   boolean horizontal = side < 2;
   Corner first = side == 1 ? lower : upper;
   Corner last = side == 0 ? upper : lower;
   pieces.add(new FramePiece(side == 1 ? bottom : sash, side, 0, horizontal ? width : height,
    first, last, sash.face, horizontal ? sash.face : bottom.face,
    angles.getOrDefault(sashAngleKey(number, side, 0), 0),
    angles.getOrDefault(sashAngleKey(number, side, 1), 0)));
  }
  return pieces;
 }

 static int[][] openingFrameAngles(TemaLayout layout, TemaLayout.Opening bay) {
  TemaLayout.Frame f = layout.frame;
  int[][] angles = new int[4][2];
  for (int row = 0; row < 2; row++) {
   boolean onRail = row == 0 ? bay.top == f.top.face
    : !bay.door && bay.bottom == layout.height - layout.bottomFace;
   if (!onRail) continue;
   for (int column = 0; column < 2; column++) {
    boolean onJamb = column == 0 ? bay.left == f.left.face : bay.right == layout.width - f.right.face;
    int across = onJamb ? f.explicitAngle(row, column) : 0;
    int down = onJamb ? f.explicitAngle(column + 2, row) : 0;
    if (row == 1 && !onJamb) {
     for (int rail = 0; rail < layout.rails.size(); rail++) {
      TemaLayout.Span span = layout.rails.get(rail);
      if (column == 0 ? span.start == bay.left : span.end == bay.right) {
       across = f.railAngle(rail, column);
       break;
      }
     }
    }
    angles[row][column] = across != 0 ? across : matchingMiter(down);
    angles[column + 2][row] = down != 0 ? down : matchingMiter(across);
   }
  }
  return angles;
 }

 private static int matchingMiter(int angle) {
  return angle > 0 && angle < 90 ? 90 - angle : angle == 90 ? 90 : 0;
 }

 private static boolean hasAngles(int[][] angles) {
  for (int[] side : angles) if (side[0] != 0 || side[1] != 0) return true;
  return false;
 }

 private static void addLocatedBead(Plan plan, Bead bead, String role, int number, int width, int height,
                                       int quantity, boolean aldoks) {
  if (bead == null) return;
  TemaLayout.Section section = new TemaLayout.Section(bead.code, bead.face);
  for (int side = 0; side < 4; side++) {
   boolean horizontal = side < 2;
   int length = (horizontal ? width : height) + 2 * bead.edgeAdjustment;
   Corner base = aldoks ? (horizontal ? Corner.HORIZONTAL_FULL : Corner.VERTICAL_FULL) : straightBeadJoint(bead);
   FramePiece piece = new FramePiece(section, side, 0, length, base, base, bead.face, bead.face,
    0, 0);
   addFrameCut(plan, piece, role + (horizontal ? " yatay" : " dikey"), quantity,
    number + ". bölme · " + sideLocation("çıta", side)).angledBead = true;
  }
 }

 static int[] glassDeductions(TemaLayout.Section sash, TemaLayout.Section skirt, Corner corner,
                              boolean aldoksBeads, boolean aldoksDrawing) {
  if (!aldoksBeads) {
   int allowance = glassAllowance(sash);
   return new int[]{allowance, allowance + (skirt == null ? 0 : skirt.face - sash.face)};
  }
  int[] beads = aldoksBeadDimensions(0, 0, sash, skirt, corner, aldoksDrawing);
  return new int[]{GLASS_DEDUCTION - beads[0], GLASS_DEDUCTION - beads[1]};
 }

 static int[] aldoksBeadDimensions(int width, int height, TemaLayout.Section sash, TemaLayout.Section skirt,
                                           Corner corner, boolean drawing) {
  if (sash == null) return new int[]{width - ShopDimensions.PER_MM, height - 2 * ALDOKS_BEAD_END};
  int bottomFace = skirt == null ? sash.face : skirt.face;
  int insideHeight = height - 2 * SASH_GAP - sash.face - bottomFace;
  return new int[]{aldoksHorizontalBead(width, sash, skirt == null ? corner : Corner.MITER, drawing),
   insideHeight - 2 * ALDOKS_BEAD_END};
 }

 private static int aldoksHorizontalBead(int openingWidth, TemaLayout.Section sash, Corner corner, boolean drawing) {
  int cutWidth = openingWidth + (drawing ? 14 * ShopDimensions.PER_MM : -2 * SASH_GAP);
  return horizontalLength(cutWidth, sash.face, corner) - 2 * aldoksBeadCheek(sash);
 }

 private static int sashInsideWidth(int openingWidth, TemaLayout.Section sash) {
  return openingWidth - 2 * SASH_GAP - 2 * sash.face;
 }

 private static void addPaneDimensions(Order o, Plan plan, int number, TemaLayout.Opening bay,
                                        boolean opening) {
  int width = bay.width(), height = bay.height();
  TemaLayout.Section sash = null;
  TemaLayout.Section skirt = opening ? o.skirtProfiles.get(number) : null;
  Bead bead = opening ? o.sashBead : o.fixedBead;
  int skirtCut = 0;
  int[][] frameAngles = openingFrameAngles(plan.layout, bay);
  int[][] beadAngles = frameAngles;
  if (opening) {
   if (o.adapterCode != null) {
    if (bay.door) {
     plan.addCut(o.adapterCode, "Kanat adaptörü yatay", width, 45, o.quantity);
     plan.addCut(o.adapterCode, "Kanat adaptörü dikey", height, 45, 90, 2 * o.quantity);
    } else addRectangle(plan, o.adapterCode, "Kanat adaptörü", width, height, 0, Corner.MITER, o.quantity);
   }
   sash = o.sashProfiles.get(number);
   if (sash == null) sash = new TemaLayout.Section(o.sashCode, o.sashFace);
   int cutWidth = width + (o.aldoksDrawing ? 14 * ShopDimensions.PER_MM : -2 * SASH_GAP);
   int cutHeight = height + (o.aldoksDrawing ? -8 * ShopDimensions.PER_MM : -2 * SASH_GAP);
   width -= 2 * SASH_GAP;
   height -= 2 * SASH_GAP;
   int bottomFace = skirt == null ? sash.face : skirt.face;
   if (width <= 2 * sash.face || height <= sash.face + bottomFace) {
    throw new IllegalArgumentException(number + ". hücrede kanat profili cam açıklığına sığmıyor.");
   }
   int[][] sashAngles = new int[4][2];
   for (int side = 0; side < 4; side++) {
    for (int end = 0; end < 2; end++) {
     String key = sashAngleKey(number, side, end);
     int angle = o.recordAngles.getOrDefault(key, frameAngles[side][end]);
     sashAngles[side][end] = angle;
     if (angle != 0) plan.sashAngles.put(key, angle);
    }
   }
   beadAngles = sashAngles;
   Cut[] sashCuts=new Cut[4];
   if (hasAngles(sashAngles)) {
    for (FramePiece piece : sashPieces(number, sash, skirt, o.sashCorner, cutWidth, cutHeight, plan.sashAngles)) {
     if (piece.side == 1 && skirt != null && o.aldoksDrawing) {
      piece = sashPieces(number, sash, skirt, o.sashCorner, width, height, plan.sashAngles).get(1);
     }
     String role = piece.side == 1 && skirt != null ? "Kanat alt etek profili"
      : piece.side < 2 ? "Kanat yatay" : "Kanat dikey";
     sashCuts[piece.side]=addFrameCut(plan,piece,role,o.quantity,number+". bölme · "+sideLocation("kanat",piece.side));
    }
    if (skirt != null) skirtCut = sashInsideWidth(bay.width(), sash);
   } else if (skirt == null) {
   int angle=o.sashCorner==Corner.MITER?45:90;
    sashCuts[0]=sashCuts[1]=plan.addCut(sash.code,"Kanat yatay",horizontalLength(cutWidth,sash.face,o.sashCorner),angle,angle,2*o.quantity,-1,-1);
    sashCuts[2]=sashCuts[3]=plan.addCut(sash.code,"Kanat dikey",verticalLength(cutHeight,sash.face,o.sashCorner),angle,angle,2*o.quantity,-1,-1);
   } else {
    skirtCut = sashInsideWidth(bay.width(), sash);
    sashCuts[0]=plan.addCut(sash.code,"Kanat yatay",cutWidth,45,45,o.quantity,-1,-1);
    sashCuts[2]=sashCuts[3]=plan.addCut(sash.code,"Kanat dikey",cutHeight,45,90,2*o.quantity,-1,-1);
    sashCuts[1]=plan.addCut(skirt.code,"Kanat alt etek profili",skirtCut,90,90,o.quantity,-1,-1);
   }
   int left = bay.left + SASH_GAP, top = bay.top + SASH_GAP;
   int halfFace = sash.face / 2;
   Corner topJoint = skirt == null ? o.sashCorner : Corner.MITER;
   int horizontal = horizontalLength(width, sash.face, topJoint);
   int vertical = verticalLength(height, sash.face, topJoint);
   int markIndex=plan.profileMarks.size();
   plan.profileMarks.add(new ProfileMark(sash, horizontal, top + halfFace, left, left + width,
    false, ProfileRole.SASH));
   plan.profileMarks.add(new ProfileMark(skirt == null ? sash : skirt, skirt == null ? horizontal : skirtCut, top + height - bottomFace / 2, left, left + width,
    false, ProfileRole.SASH));
   plan.profileMarks.add(new ProfileMark(sash, vertical, left + halfFace, top, top + height,
    true, ProfileRole.SASH));
   plan.profileMarks.add(new ProfileMark(sash, vertical, left + width - halfFace, top, top + height,
    true, ProfileRole.SASH));
   for(int side=0;side<4;side++)plan.profileMarks.get(markIndex+side).cut=sashCuts[side];
   width -= 2 * sash.face;
   height -= sash.face + bottomFace;
  }
  int[] beads = o.aldoksBeads ? aldoksBeadDimensions(bay.width(), bay.height(), sash, skirt, o.sashCorner, o.aldoksDrawing) : null;
  Pane pane = new Pane(number, beads == null ? width : beads[0], beads == null ? height : beads[1],
   sash, skirt, opening ? o.adapterCode : null);
  if (pane.width <= 0 || pane.height <= 0) {
   throw new IllegalArgumentException(number + ". bölmede cam için iç en ve boydan 10 mm düşülemiyor.");
  }
  String beadRole = opening ? "Kanat cam çıtası" : "Sabit cam çıtası";
  if (hasAngles(beadAngles)) {
   addLocatedBead(plan, bead, beadRole, number, beads == null ? width : beads[0],
    beads == null ? height : beads[1], o.quantity, o.aldoksBeads);
  } else if (beads != null) addAldoksBead(plan, bead, beadRole, beads[0], beads[1], o.quantity);
  else if (!o.beadsOnlyWithAngles) addBead(plan, bead, beadRole, width, height, o.quantity);
  plan.panes.add(pane);
  plan.glassArea = plan.glassArea.add(ShopDimensions.area(pane.width, pane.height, o.quantity));
 }

 private static int aldoksBeadCheek(TemaLayout.Section sash) {
  switch (sash.code) {
   case "T.3002": return 420;
   case "T.3005": return 595;
   case "T.3008": return 930;
   default: return Math.max(0, sash.face - ALDOKS_BEAD_END);
  }
 }

 private static int beadCutSequence(Cut cut) {
  if (cut.role.endsWith("cam çıtası yatay")) return 1;
  if (cut.role.endsWith("cam çıtası dikey")) return 2;
  return 0;
 }

 private static void addAldoksBead(Plan plan, Bead bead, String role, int width, int height, int quantity) {
  if (bead == null) return;
  if (width <= 0 || height <= 0) {
   throw new IllegalArgumentException(role + " seçilen açıklığa sığmıyor.");
  }
  plan.addCut(bead.code, role + " yatay", width, 90, 2 * quantity);
  plan.addCut(bead.code, role + " dikey", height, 90, 2 * quantity);
 }

 private static Corner straightBeadJoint(Bead bead) {
  return bead.corner == Corner.VERTICAL_FULL ? Corner.VERTICAL_FULL : Corner.HORIZONTAL_FULL;
 }

 private static void addBead(Plan plan, Bead bead, String role, int width, int height, int quantity) {
  if (bead == null) return;
  // Long points are measured on the bead seating line.
  width += 2 * bead.edgeAdjustment;
  height += 2 * bead.edgeAdjustment;
  if (width <= 2 * bead.face || height <= 2 * bead.face) {
   throw new IllegalArgumentException(role + " seçilen açıklığa sığmıyor. Çıta oturma ölçüsünü kontrol edin.");
  }
  addStraightBead(plan, bead, role, width, height, quantity);
 }

 /**
  * A normal glass bead is butt-jointed: both ends are straight 90° cuts.
  * Angled beads are added separately from the developed geometry above.
  */
 private static void addStraightBead(Plan plan, Bead bead, String role,
                                     int width, int height, int quantity) {
  Corner joint = straightBeadJoint(bead);
  plan.addCut(bead.code, role + " yatay",
   horizontalLength(width, bead.face, joint), 90, 2 * quantity);
  plan.addCut(bead.code, role + " dikey",
   verticalLength(height, bead.face, joint), 90, 2 * quantity);
 }
}
