package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.regex.Pattern;

final class TamBalkon {
 static final int MAX_POSITIONS = 50;
 static final int KERF = 5 * ShopDimensions.PER_MM;
 static final String[] COLORS = {"Albert simli antrasit gri", "Natural", "Mat antrasit", "Grafit gri",
  "Bazalt gri", "Gümüş gri", "Açık gri", "Füme", "Mat siyah", "Sinyal beyazı",
  "Kırık beyaz", "Krem", "Kum beji", "Bronz", "Koyu kahve", "Altın meşe", "Ceviz",
  "Zeytin yeşili", "Petrol mavisi", "Gece mavisi", "Bordo", "Bakır"};
 static final int[] SWATCHES = {0xff424951, 0xffb2bdc4, 0xff383e42, 0xff464949,
  0xff575b59, 0xff989e9f, 0xffc0c5c6, 0xff68696f, 0xff202123, 0xfff2f3ee,
  0xffeee9df, 0xffe6d7b9, 0xffc5ad8d, 0xff8a6b4c, 0xff4c352d, 0xffba854a, 0xff72503b,
  0xff494c38, 0xff24606b, 0xff23314c, 0xff773743, 0xffac6848};
 static final String[] MOTORS = {"ALBERT GENAU MOTOR · G05001", "SOMFY MOTOR · G05002"};
 static final String[] GLASS_NAMES = {"DIŞ", "ORTA", "İÇ-SABİT"};
 static final String[] GLASS_TYPES = {"5 mm + 12 + 5 mm Isıcam", "5 mm + 12 + 5 mm Isıcam", "4.4.2 (0,76) + 9 + 5 mm Isıcam"};
 private static final int[] GLASS_HEIGHT_OFFSETS = {92, 83, 81};

 enum Base {
  WIDTH("En", 0, 1), PANEL("T", 1, 0), TWO("2T", 2, 0), THREE("3T", 3, 0), FIXED("Sabit", 0, 0);
  final String label;
  final int heightFactor, widthFactor;
  Base(String label, int heightFactor, int widthFactor) {
   this.label = label; this.heightFactor = heightFactor; this.widthFactor = widthFactor;
  }
 }

 static final class Profile {
  final String code, name, section;
  final Base base;
  final int offset, quantity, stock;
  Profile(String code, String name, String section, Base base, int offset, int quantity, int stock) {
   this.code = code; this.name = name; this.section = section; this.base = base;
   this.offset = offset; this.quantity = quantity; this.stock = stock;
  }
  int length(Position poz) { return base.heightFactor * poz.module() + base.widthFactor * poz.width + offset; }
  String title() { return code.isEmpty() ? name : code + " · " + name; }
  String formula() {
   if (base == Base.FIXED) return offset == 0 ? "Kullanılmaz" : "Sabit " + offset;
   return base.label + (offset < 0 ? " − " + -offset : " + " + offset);
  }
 }

 static final List<Profile> PROFILES = Collections.unmodifiableList(java.util.Arrays.asList(
  new Profile("B15115", "137×127 MOTOR KAPAĞI PROFİLİ", "", Base.WIDTH, -6, 2, 7000),
  new Profile("B15114", "35×34 ÇEKTİRME PROFİLİ", "Orta", Base.WIDTH, -188, 1, 6700),
  new Profile("B15114", "35×34 ÇEKTİRME PROFİLİ", "Dış", Base.WIDTH, -184, 1, 6700),
  new Profile("B15119", "117×28 TRABZAN PROFİLİ", "", Base.WIDTH, -188, 1, 6700),
  new Profile("B15118", "47 · 61×74 YAN DİKME İKİLİ KANAL PROFİLİ", "", Base.TWO, -147, 2, -1),
  new Profile("B15117", "46 · 19×84 YAN DİKME TEKLİ KANAL PROFİLİ", "Uzun", Base.THREE, -163, 2, -1),
  new Profile("B15117", "46 · 19×84 YAN DİKME TEKLİ KANAL PROFİLİ", "Kısa", Base.TWO, -145, 2, -1),
  new Profile("B15122", "49 · 16×116 YAN DİKME PROFİLİ", "", Base.THREE, -163, 2, -1),
  new Profile("B15139", "37×127 ALT KASA PROFİLİ", "", Base.WIDTH, -28, 1, 7000),
  new Profile("B15143", "74×36 ÇEKTİRME PROFİLİ", "", Base.WIDTH, -180, 1, 6700),
  new Profile("B15145", "73×36 UZAK ÇEKTİRME PROFİLİ", "", Base.FIXED, 0, 0, 6700),
  new Profile("B15140", "35×48 ÇEKTİRME PROFİLİ", "", Base.WIDTH, -182, 2, 6700),
  new Profile("B15141", "65×43 İSPANYOLET KİLİT PROFİLİ", "", Base.PANEL, -36, 2, 6000),
  new Profile("B15142", "38×30 KİLİT KARŞILIK PROFİLİ", "", Base.PANEL, -21, 2, 6000),
  new Profile("B15164", "61×74 YAN DİKME İKİLİ TIRNAKSIZ KANAL PROFİLİ", "", Base.PANEL, -18, 2, 6000),
  new Profile("B15121", "18×50 PANEL PROFİLİ", "Üst panel üstü", Base.WIDTH, -184, 1, 6700),
  new Profile("B15121", "18×50 PANEL PROFİLİ", "Orta panel yanları", Base.PANEL, -41, 2, 6700),
  new Profile("B15121", "18×50 PANEL PROFİLİ", "Üst panel yanları", Base.PANEL, -36, 2, 6700),
  new Profile("B15120", "48 · 35×14 YAN DİKME KAPAK PROFİLİ", "İç panel üstü", Base.TWO, -145, 2, -1),
  new Profile("B15120", "48 · 35×14 YAN DİKME KAPAK PROFİLİ", "Orta panel üstü", Base.PANEL, -57, 2, -1),
  new Profile("TS85003201", "Ø70×1,2 mm SEKİZGEN KORUMA BORUSU", "", Base.WIDTH, -85, 1, 7000),
  new Profile("", "ZİNCİR", "Sabit", Base.FIXED, 400, 2, 0),
  new Profile("", "ZİNCİR", "Kesim ölçüsü", Base.TWO, 212, 2, 0)
 ));
 static final int BRUSH_OVERRIDE = PROFILES.size();

 static final class Position {
  final String id, name;
  final int width, height, color, motor;
  final Map<Integer, Integer> adjusted;
  final Map<String, Integer> catalogueCorrections;
  final Map<String, String> catalogueNames;
  final String catalogue;

  Position(String name, int width, int height, int color, int motor, Map<Integer, Integer> adjusted) {
   this(java.util.UUID.randomUUID().toString(), name, width, height, color, motor, adjusted);
  }

  Position(String id, String name, int width, int height, int color, int motor, Map<Integer, Integer> adjusted) {
   this(id, name, width, height, color, motor, adjusted, "{}", Collections.emptyMap(), Collections.emptyMap());
  }

  Position(String id, String name, int width, int height, int color, int motor, Map<Integer, Integer> adjusted,
           String catalogue, Map<String, Integer> corrections, Map<String, String> aliases) {
   this.catalogue = catalogue;
   catalogueCorrections = Collections.unmodifiableMap(new LinkedHashMap<>(corrections));
   catalogueNames = Collections.unmodifiableMap(new LinkedHashMap<>(aliases));
   this.id = id;
   if (name.trim().isEmpty() || name.trim().length() > 40)
    throw new IllegalArgumentException("Poz adını 1–40 karakterle yazın.");
   if (width < 850 || width > 4500 || height < 1200 || height > 4500)
    throw new IllegalArgumentException("Dış eni 850–4500 mm, yüksekliği 1200–4500 mm aralığında girin.");
   if (color < 0 || color >= COLORS.length || motor < 0 || motor >= MOTORS.length)
    throw new IllegalArgumentException("Renk ve motor seçimini kontrol edin.");
   this.name = name.trim(); this.width = width; this.height = height;
   this.color = color; this.motor = motor;
   this.adjusted = Collections.unmodifiableMap(new LinkedHashMap<>(adjusted));
  }

  int module() { return (height - 1) / 3; }
  int roundedHeight() { return module() * 3 + 1; }
  boolean reference() {
   return motor == 0 && ((width == 2400 && height == 2290) || (width == 2375 && height == 2270));
  }
  int glassWidth(int i) { return width - (i == 0 ? 141 : 145); }
  int glassHeight(int i) { return module() - GLASS_HEIGHT_OFFSETS[i]; }
  int baseCut(Profile profile) {
   return profile.length(this) + (profile.quantity == 0 ? 0 : catalogueCorrections.getOrDefault(profile.code, 0));
  }
  String profileTitle(Profile profile) {
   return profile.code.isEmpty() ? profile.name : profile.code + " · " + catalogueNames.getOrDefault(profile.code, profile.name);
  }
  String profileFormula(Profile profile) {
   int correction = catalogueCorrections.getOrDefault(profile.code, 0);
   return profile.formula() + (correction == 0 ? "" : " · Katalog " + (correction > 0 ? "+" : "") + correction + " mm");
  }
  int cut(int index) { return adjusted.getOrDefault(index, baseCut(PROFILES.get(index))); }
 }

 static final String[] ACCESSORIES = {
  "G05040 · VERTIFLEX CLEAN TWIN ÜÇLÜ PANEL SETİ", "AW1600106 / AG806 CONTA",
  "B8505401 / YARIK HORTUM YAN KAPAMA CONTASI", "B8505405 / 15×18 BALON CONTA",
  "B8505308 / KIL FIRÇA 048×0800", "B8505305 / KIL FIRÇA 067×1000"
 };

 static String accessory(Position p, int row) {
  switch (row) {
   case 0: return "1 set";
   case 1: return meters(4 * p.width - 728);
   case 2: return meters(5 * p.width);
   case 3: return meters(p.width);
   case 4: return meters(6 * p.width - 1104);
   case 5:
    if (p.adjusted.containsKey(BRUSH_OVERRIDE)) return meters(p.adjusted.get(BRUSH_OVERRIDE)) + " · Elle";
    return meters(brushLength(p));
   default: throw new IllegalArgumentException("Aksesuar satırı bulunamadı.");
  }
 }

 // In both sample sheets the brush total changes by 12 mm per mm of rounded height.
 static int brushLength(Position p) { return 12 * p.roundedHeight() - 2094; }

 static String profileCode(String groupKey) { return groupKey.substring(0, groupKey.lastIndexOf(':')); }

 static String meters(int mm) { return String.format(Locale.forLanguageTag("tr"), "%.3f m", mm / 1000d); }

 static int[] referenceFromText(String text) {
  String sheet = text.toUpperCase(Locale.ROOT);
  if (!sheet.contains("VERTIFLEX") && !sheet.contains("B15115")) return null;
  boolean first = containsMeasurements(sheet, 2400, 2290, 2394, 2126);
  boolean second = containsMeasurements(sheet, 2375, 2270, 2369, 2105);
  if (first == second) return null;
  return first ? new int[]{2400, 2290} : new int[]{2375, 2270};
 }

 private static boolean containsMeasurements(String text, int... values) {
  for (int value : values) {
   if (!Pattern.compile("(?<![0-9])" + value + "(?![0-9])").matcher(text).find()) return false;
  }
  return true;
 }

 static Map<Integer, TemaCutBatch.Result> optimize(List<Position> positions, int sideStock) {
  return optimize(positions, sideStock, "", Collections.emptyList());
 }

 static Map<Integer, TemaCutBatch.Result> optimize(List<Position> positions, int sideStock, String color,
                                                  List<WorkshopStock.Remnant> remnants) {
  Map<Integer, Map<String, List<TemaCutBatch.Line>>> batches = new TreeMap<>();
  for (Position p : positions) {
   for (int i = 0; i < PROFILES.size(); i++) {
    Profile profile = PROFILES.get(i);
    if (profile.stock == 0 || profile.quantity == 0) continue;
    int stock = profile.stock < 0 ? sideStock : profile.stock;
    Map<String, List<TemaCutBatch.Line>> byPosition = batches.computeIfAbsent(stock, ignored -> new LinkedHashMap<>());
    byPosition.computeIfAbsent(p.name, ignored -> new ArrayList<>()).add(new TemaCutBatch.Line(
     (color.isEmpty() ? profile.code + ":" + p.color : profile.code), p.profileTitle(profile) + " · " + COLORS[p.color], p.cut(i) * ShopDimensions.PER_MM,
     profile.quantity, profile.section.isEmpty() ? profile.name : profile.section));
   }
  }
  Map<Integer, TemaCutBatch.Result> result = new LinkedHashMap<>();
  for (Map.Entry<Integer, Map<String, List<TemaCutBatch.Line>>> batch : batches.entrySet()) {
   result.put(batch.getKey(), TemaCutBatch.pack(batch.getValue(), batch.getKey() * ShopDimensions.PER_MM, KERF, color, remnants));
  }
  return result;
 }
}
