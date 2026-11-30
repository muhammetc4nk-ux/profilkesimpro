package com.profilkesim.pro;

import java.util.Locale;

final class TemaCatalog {
 static final String DETAILS = "https://temaaluminyum.com.tr/wp-content/uploads/2016/10/isi-yalitimsiz-kapi-pencere-sistemi-katalogu.pdf";

 // The dimensions and images below come from the manufacturer’s section sheets.
 // The glass, gasket and connector clearances are assembly dimensions.
 private static final Profile C60_STANDARD = profile(3101, "Standart kutu", 490, 600, 14, 79, R.drawable.tema_3101);
 private static final Profile C60_WIDE = profile(3102, "Geniş kutu", 900, 600, 14, 79, R.drawable.tema_3102);
 private static final Profile C60_SLIM = profile(3103, "İnce çift kanallı", 207, 600, 14, 79, R.drawable.tema_3103);
 private static final Profile C60_ONE_SIDE = profile(3104, "Geniş tek kanallı", 1100, 600, 16, 79, R.drawable.tema_3104);
 private static final Profile C60_CURVED = profile(3106, "Açılı / kavisli köşe profili", 650, 650, 15, 80, 0);
 private static final Profile C60_SASH = profile(3105, "Standart kanat", 660, 600, 14, 80, R.drawable.tema_3105);
 static final Profile C60_ADAPTER = profile(3107, "Kanat adaptörü", 220, 559, 0, 80, R.drawable.tema_3107);

 private static final Profile ALDOKS_SKIRT = profile(3010, "Etek profili", 1029, 454, 15, 74, R.drawable.tema_3010);
 private static final Profile ALDOKS_ANGLE = profile(3011, "45° köşe profili", 656, 655, 0, 75, R.drawable.tema_3011);
 private static final Profile C60_SKIRT = profile(3109, "Etek profili", 1330, 600, 20, 81, R.drawable.tema_3109);

 private static final Profile ASISTAL_SKIRT = new Profile("C60 141-15", "Etek profili", 1328, 600, 18, 13, 0);
 static final Profile ASISTAL_ADAPTER = new Profile("C60 171-15", "Kanat adaptörü", 237, 570, 15, 14, 0);
 private static final Profile ASISTAL_AL45_SKIRT = new Profile("AL45-041-14", "Etek profili", 1010, 455, 14, 16, 0);
 enum Series {
  ASISTAL_C60("Asistal C60", "C60", 0xfff87171,
   new Profile[]{new Profile("C60 112-15", "Standart kasa", 490, 600, 15, 8, 0),new Profile("C60 113-15", "Geniş kasa", 980, 600, 15, 9, 0),new Profile("C60 111-15", "İnce kasa", 190, 600, 20, 8, 0),new Profile("C60 011-15", "Bini kasa", 660, 600, 15, 11, 0),new Profile("C60 012-15", "Geniş bini kasa", 1038, 600, 15, 12, 0)},
   new Profile[]{new Profile("C60 112-15", "Standart kasa", 490, 600, 15, 8, 0),new Profile("C60 113-15", "Geniş kasa", 980, 600, 15, 9, 0),new Profile("C60 111-15", "İnce kasa", 190, 600, 20, 8, 0),new Profile("C60 131-15", "Takviyeli kayıt", 620, 1200, 15, 10, 0),new Profile("C60 132-19", "Takviyeli kayıt", 490, 1300, 19, 10, 0)},
   new Profile[]{new Profile("C60 011-15", "Bini kasa", 660, 600, 15, 11, 0),new Profile("C60 012-15", "Geniş bini kasa", 1038, 600, 15, 12, 0)},
   new Profile[]{new Profile("C11 190-13", "Cam çıtası", 190, 218, 13, 17, 0),new Profile("C11 236-13", "Cam çıtası", 236, 172, 13, 17, 0),new Profile("C11 170", "Cam çıtası", 170, 170, 0, 17, 0)}),
  C60("C60", "C60", 0xff4ff3d2,
   new Profile[]{C60_STANDARD, C60_WIDE, C60_ONE_SIDE, C60_SKIRT, C60_CURVED},
   new Profile[]{C60_STANDARD, C60_WIDE, C60_SLIM},
   new Profile[]{C60_SASH},
   new Profile[]{profile(3112, "Cam çıtası · eğimli", 220, 165, 0, 82, R.drawable.tema_3112),
    profile(3111, "Cam çıtası · düz", 170, 235, 0, 82, R.drawable.tema_3111)}),
  ASISTAL_AL45("Asistal AL45", "ALDOKS", 0xfff87171,
   new Profile[]{new Profile("AL45-011-10", "Dar kasa", 250, 455, 10, 9, 0),new Profile("AL45-011A", "Dar kasa", 250, 455, 12, 9, 0),new Profile("AL45-012A", "Geniş kasa", 426, 455, 12, 9, 0),new Profile("AL45-012-15", "Geniş kasa", 426, 455, 15, 10, 0),new Profile("AL45-012-20", "Geniş kasa", 444, 473, 20, 10, 0),new Profile("AL45-061-12", "90° köşe", 655, 655, 12, 18, 0)},
   new Profile[]{new Profile("AL45-031-10", "Dar kayıt", 250, 455, 10, 11, 0),new Profile("AL45-031A", "Dar kayıt", 250, 455, 12, 11, 0),new Profile("AL45-032-11", "Geniş kayıt", 426, 455, 11, 12, 0),new Profile("AL45-032A", "Geniş kayıt", 428, 455, 12, 12, 0),new Profile("AL45-032-15", "Geniş kayıt", 426, 440, 15, 12, 0),new Profile("AL45-033-14", "Baza kayıt", 760, 455, 14, 13, 0),new Profile("AL45-034-14", "Baza kayıt", 910, 455, 14, 13, 0),new Profile("AL45-035-15", "Takviyeli kayıt", 428, 850, 15, 13, 0)},
   new Profile[]{new Profile("AL45-021-10", "Dar kanat", 420, 455, 10, 14, 0),new Profile("AL45-021A", "Dar kanat", 420, 455, 12, 14, 0),new Profile("AL45-022-11", "Geniş kanat", 596, 455, 11, 14, 0),new Profile("AL45-022A", "Geniş kanat", 596, 455, 12, 15, 0),new Profile("AL45-022-15", "Geniş kanat", 596, 455, 15, 15, 0),new Profile("AL45-023-14", "Kapı kanadı", 930, 455, 14, 15, 0),new Profile("AL45-024-14", "Kapı kanadı", 1080, 455, 14, 16, 0)},
   new Profile[]{new Profile("AL11-300-10", "Tek cam çıtası", 300, 168, 10, 20, 0),new Profile("AL11-300-12", "Tek cam çıtası", 300, 168, 12, 20, 0),new Profile("AL11-300-16", "Tek cam çıtası", 307, 168, 16, 20, 0),new Profile("AL11-357-11", "Tek cam çıtası", 357, 168, 11, 20, 0),new Profile("AL11-166-10", "Çift cam çıtası", 166, 170, 10, 20, 0)}),
  ALDOKS("Aldoks", "ALDOKS", 0xffffb86d,
   new Profile[]{profile(3001, "Dar kasa", 250, 455, 11, 71, R.drawable.tema_3001),
    profile(3004, "Geniş kasa", 420, 454, 11, 71, R.drawable.tema_3004),
    profile(3007, "Ekstra geniş kasa", 740, 455, 15, 71, R.drawable.tema_3007), ALDOKS_SKIRT, ALDOKS_ANGLE},
   new Profile[]{profile(3003, "Standart kayıt", 250, 455, 11, 73, R.drawable.tema_3003),
    profile(3006, "Geniş kayıt", 430, 454, 11, 73, R.drawable.tema_3006),
    profile(3009, "Ekstra geniş kayıt", 760, 455, 17, 73, R.drawable.tema_3009)},
   new Profile[]{profile(3002, "Standart kanat", 420, 455, 11, 72, R.drawable.tema_3002),
    profile(3005, "Geniş kanat", 595, 454, 11, 72, R.drawable.tema_3005),
    profile(3008, "Ekstra geniş kanat", 930, 454, 14, 72, R.drawable.tema_3008)},
   new Profile[]{profile(3020, "Cam çıtası · geniş", 170, 291, 0, 74, R.drawable.tema_3020),
    profile(3021, "Cam çıtası · dar", 170, 140, 0, 74, R.drawable.tema_3021)});

  final String label, url;
  final int accent;
  final Profile[] frames, mullions, sashes, beads;

  Series(String label, String file, int accent, Profile[] frames, Profile[] mullions, Profile[] sashes, Profile[] beads) {
   this.label = label;
   this.accent = accent;
   url = "https://temaaluminyum.com.tr/wp-content/uploads/2022/03/"
    + file + "-SI%CC%87STEM-PROFI%CC%87LLERI%CC%87.pdf";
   this.frames = frames;
   this.mullions = mullions;
   this.sashes = sashes;
   this.beads = beads;
  }

  String nameOf(String code) {
   Profile profile = find(code);
   return profile == null ? "Özel profil" : profile.name;
  }

  String displayOf(String code) {
   Profile profile = find(code);
   return profile == null ? "Özel profil" : profile.label();
  }

  boolean isBead(String code) {
   for (Profile bead : beads) if (bead.code.equals(code)) return true;
   return false;
  }

  boolean isBead(String code, String name) {
   return isBead(code) || (" " + CutSheet.identity(name) + " ").matches(".* (CITA|CITASI|CITALAR|CITALARI) .*");
  }

  Profile skirt() { return this == ASISTAL_AL45 ? ASISTAL_AL45_SKIRT : this == ALDOKS ? ALDOKS_SKIRT : this == ASISTAL_C60 ? ASISTAL_SKIRT : C60_SKIRT; }

  Profile find(String code) {
   if (skirt().code.equals(code)) return skirt();
   if (this == ASISTAL_C60 && ASISTAL_ADAPTER.code.equals(code)) return ASISTAL_ADAPTER;
   if (this == C60 && C60_ADAPTER.code.equals(code)) return C60_ADAPTER;
   for (Profile[] group : new Profile[][]{frames, mullions, sashes, beads}) {
    for (Profile profile : group) if (profile.code.equals(code)) return profile;
   }
   return null;
  }
 }

 static final class Profile {
  final String code, name;
  final int face, depth, wall, page, image;

  private Profile(String code, String name, int face, int depth, int wall, int page, int image) {
   this.code = code;
   this.name = name;
   this.face = face;
   this.depth = depth;
   this.wall = wall;
   this.page = page;
   this.image = image;
  }

  String label() { return name + " · " + ShopDimensions.mm(face) + " mm"; }

  String dimensions() {
   String section = ShopDimensions.mm(face) + " × " + ShopDimensions.mm(depth) + " mm";
   return wall == 0 ? section + " katalog ölçüsü" : section + " · et " + ShopDimensions.mm(wall) + " mm";
  }
 }

 private TemaCatalog() {}

 private static Profile profile(int code, String name, int face, int depth, int wall, int page, int image) {
  return new Profile("T." + code, name, face, depth, wall, page, image);
 }

 static String normalizeCode(String text) {
  return text.trim().toUpperCase(Locale.ROOT).replaceFirst("^T[ .-]*(3[01][0-9]{2})$", "T.$1");
 }
}
