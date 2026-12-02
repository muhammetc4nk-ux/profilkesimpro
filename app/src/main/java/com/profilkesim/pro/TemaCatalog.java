package com.profilkesim.pro;

import java.util.Arrays;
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
 private static final Profile SARAY_C60_SKIRT = new Profile("4189", "Etek profili", 1330, 600, 17, 16, 0);
 private static final Profile SARAY_ALDOKS_SKIRT = new Profile("1610", "Etek profili", 1200, 455, 14, 7, 0);
 private static final Profile ASAS_RW60_SKIRT = new Profile("RW60 K 01", "Etek profili", 1200, 600, 16, 7, 0);
 private static final Profile ASAS_ALDOKS_SKIRT = new Profile("A003292", "Etek profili", 1030, 455, 14, 573, 0);
 // Schematic faces are used only for drawing, never for manufacturing cut calculations.
 private static final Profile SKETCH_FRAME = new Profile("Kasa", "Şematik kasa", 400, 400, 0, 0, 0);
 private static final Profile SKETCH_RECORD = new Profile("Kayıt", "Şematik kayıt", 400, 400, 0, 0, 0);
 private static final Profile SKETCH_SASH = new Profile("Kanat", "Şematik kanat", 500, 500, 0, 0, 0);
 private static final Profile SKETCH_SKIRT = new Profile("Alt profil", "Şematik alt profil", 700, 500, 0, 0, 0);

 enum Series {
  ASAS_RW60("ASAŞ RW60","C60",0xff38bdf8, ASAS_RW60_SKIRT,new Profile[]{new Profile("RW60 F 02", "Kasa", 500, 600, 16, 4, 0),new Profile("RW60 F 06", "Kasa", 496, 600, 14, 4, 0),new Profile("RW60 F 03", "Geniş kasa", 950, 600, 16, 5, 0),new Profile("RW60 F 04", "İnce kasa", 197, 600, 16, 5, 0),new Profile("RW60 F 05", "Takviyeli kasa", 500, 1300, 16, 5, 0)},new Profile[]{new Profile("RW60 F 02", "Kasa", 500, 600, 16, 4, 0),new Profile("RW60 F 06", "Kasa", 496, 600, 14, 4, 0),new Profile("RW60 F 03", "Geniş kasa", 950, 600, 16, 5, 0),new Profile("RW60 F 04", "İnce kasa", 197, 600, 16, 5, 0),new Profile("RW60 F 05", "Takviyeli kasa", 500, 1300, 16, 5, 0)},new Profile[]{new Profile("RW60 V 01", "Kanat", 670, 600, 16, 6, 0),new Profile("RW60 V 03", "Kanat", 666, 600, 14, 6, 0),new Profile("RW60 V 04", "Geniş kanat", 960, 600, 16, 6, 0)},new Profile[]{new Profile("25 G 30", "Cam çıtası", 170, 235, 0, 10, 0),new Profile("25 G 31", "Cam çıtası", 170, 170, 0, 10, 0),new Profile("25 G 21", "Cam çıtası", 198, 70, 0, 9, 0),new Profile("25 G 11", "Cam çıtası", 198, 120, 0, 9, 0),new Profile("25 G 10", "Cam çıtası", 198, 140, 0, 9, 0),new Profile("25 G 09", "Cam çıtası", 198, 160, 0, 9, 0),new Profile("25 G 12", "Cam çıtası", 198, 180, 0, 9, 0),new Profile("25 G 13", "Cam çıtası", 198, 200, 0, 9, 0),new Profile("25 G 14", "Cam çıtası", 198, 220, 0, 9, 0),new Profile("25 G 15", "Cam çıtası", 198, 240, 0, 9, 0),new Profile("25 G 16", "Cam çıtası", 198, 260, 0, 9, 0),new Profile("25 G 17", "Cam çıtası", 198, 280, 0, 9, 0)}),
  ASAS_ALDOKS("ASAŞ Düz Aldoks","ALDOKS",0xff38bdf8, ASAS_ALDOKS_SKIRT,new Profile[]{new Profile("A000538", "Dar kasa", 246, 455, 11, 572, 0),new Profile("A000536", "Geniş kasa", 416, 455, 11, 572, 0),new Profile("A000181", "Ekstra geniş kasa", 595, 455, 11, 572, 0),ASAS_ALDOKS_SKIRT,new Profile("A000184", "Takviyeli kasa", 1030, 455, 20, 574, 0)},new Profile[]{new Profile("A000537", "Dar kayıt", 246, 455, 11, 572, 0),new Profile("A000182", "Geniş kayıt", 425, 455, 11, 572, 0),new Profile("A003294", "Geniş kayıt", 760, 407, 14, 573, 0),new Profile("A000185", "Takviyeli kayıt", 1040, 455, 20, 574, 0),new Profile("A000110", "Takviyeli kayıt", 425, 1000, 20, 575, 0)},new Profile[]{new Profile("A000536", "Kanat kesiti", 416, 455, 11, 572, 0),new Profile("A000181", "Geniş kanat kesiti", 595, 455, 11, 572, 0),new Profile("A003293", "Geniş kanat kesiti", 930, 455, 14, 573, 0)},new Profile[]{new Profile("A000104", "Cam çıtası", 170, 290, 11, 577, 0),new Profile("A000105", "Cam çıtası", 170, 140, 11, 577, 0)}),
  SARAY_C60("Saray C60","C60",0xffef4444, SARAY_C60_SKIRT,new Profile[]{new Profile("4184", "Standart kasa / kayıt", 492, 600, 16, 14, 0),new Profile("19128", "Standart kasa / kayıt", 492, 600, 13, 14, 0),new Profile("4182", "Geniş kasa / kayıt", 902, 600, 16, 14, 0),new Profile("4197", "İnce kasa / kayıt", 190, 600, 15, 14, 0),new Profile("4149", "Takviyeli kasa / kayıt", 1300, 500, 19, 15, 0),new Profile("20165", "Takviyeli kasa / kayıt", 950, 400, 20, 16, 0)},new Profile[]{new Profile("4184", "Standart kasa / kayıt", 492, 600, 16, 14, 0),new Profile("19128", "Standart kasa / kayıt", 492, 600, 13, 14, 0),new Profile("4182", "Geniş kasa / kayıt", 902, 600, 16, 14, 0),new Profile("4197", "İnce kasa / kayıt", 190, 600, 15, 14, 0),new Profile("4149", "Takviyeli kasa / kayıt", 1300, 500, 19, 15, 0),new Profile("20165", "Takviyeli kasa / kayıt", 950, 400, 20, 16, 0)},new Profile[]{new Profile("4185", "Kanat", 662, 600, 16, 15, 0),new Profile("19129", "Kanat", 662, 600, 13, 15, 0),new Profile("4178", "Geniş kanat", 1045, 600, 16, 16, 0)},new Profile[]{new Profile("4188", "Cam çıtası", 170, 170, 0, 18, 0),new Profile("4181", "Cam çıtası", 235, 168, 0, 18, 0),new Profile("4179", "Cam çıtası", 45, 218, 0, 18, 0)}),
  SARAY_ALDOKS("Saray Aldoks","ALDOKS",0xffef4444, SARAY_ALDOKS_SKIRT,new Profile[]{new Profile("1603", "Dar kasa", 250, 455, 12, 3, 0),new Profile("1607", "Geniş kasa", 413, 455, 12, 3, 0),new Profile("1503", "Fugalı dar kasa", 250, 455, 12, 1, 0),new Profile("1553", "Fugalı geniş kasa", 410, 455, 12, 1, 0),new Profile("1603-A", "Dar kasa", 250, 455, 15, 4, 0),new Profile("1607-A", "Geniş kasa", 413, 455, 15, 4, 0),new Profile("1613", "Dar kasa", 250, 455, 20, 5, 0),new Profile("1616", "Geniş kasa", 413, 455, 20, 5, 0),new Profile("1622", "Ekstra geniş kasa", 737, 455, 15, 6, 0)},new Profile[]{new Profile("1601", "Dar kayıt", 250, 455, 12, 3, 0),new Profile("1604", "Geniş kayıt", 428, 455, 12, 3, 0),new Profile("1501", "Fugalı dar kayıt", 250, 455, 12, 1, 0),new Profile("1551", "Fugalı geniş kayıt", 428, 455, 12, 1, 0),new Profile("1601-A", "Dar kayıt", 250, 455, 15, 4, 0),new Profile("1604-A", "Geniş kayıt", 428, 455, 15, 4, 0),new Profile("1611", "Dar kayıt", 250, 455, 20, 5, 0),new Profile("1614", "Geniş kayıt", 428, 455, 20, 5, 0),new Profile("1621", "Ekstra geniş kayıt", 752, 455, 15, 6, 0),new Profile("1617", "Baza", 1040, 455, 14, 7, 0)},new Profile[]{new Profile("1602", "Dar kanat", 420, 455, 12, 3, 0),new Profile("1605", "Geniş kanat", 598, 455, 12, 3, 0),new Profile("1502", "Fugalı dar kanat", 420, 455, 12, 1, 0),new Profile("1552", "Fugalı geniş kanat", 600, 455, 12, 1, 0),new Profile("1579", "Kapı kanadı", 930, 455, 14, 7, 0)},new Profile[]{new Profile("1507", "Tek cam çıtası", 287, 171, 0, 10, 0),new Profile("1508", "Isı cam çıtası", 165, 172, 0, 10, 0),new Profile("1510", "Jaluzi cam çıtası", 45, 172, 12, 10, 0),new Profile("1678", "Tek cam çıtası", 287, 171, 18, 10, 0),new Profile("1679", "Isı cam çıtası", 165, 172, 18, 10, 0)}),
  ASISTAL_C60("Asistal C60", "C60", 0xfff87171, ASISTAL_SKIRT,
   new Profile[]{new Profile("C60 112-15", "Standart kasa", 490, 600, 15, 8, 0),new Profile("C60 113-15", "Geniş kasa", 980, 600, 15, 9, 0),new Profile("C60 111-15", "İnce kasa", 190, 600, 20, 8, 0),new Profile("C60 011-15", "Bini kasa", 660, 600, 15, 11, 0),new Profile("C60 012-15", "Geniş bini kasa", 1038, 600, 15, 12, 0)},
   new Profile[]{new Profile("C60 112-15", "Standart kasa", 490, 600, 15, 8, 0),new Profile("C60 113-15", "Geniş kasa", 980, 600, 15, 9, 0),new Profile("C60 111-15", "İnce kasa", 190, 600, 20, 8, 0),new Profile("C60 131-15", "Takviyeli kayıt", 620, 1200, 15, 10, 0),new Profile("C60 132-19", "Takviyeli kayıt", 490, 1300, 19, 10, 0)},
   new Profile[]{new Profile("C60 011-15", "Bini kasa", 660, 600, 15, 11, 0),new Profile("C60 012-15", "Geniş bini kasa", 1038, 600, 15, 12, 0)},
   new Profile[]{new Profile("C11 190-13", "Cam çıtası", 190, 218, 13, 17, 0),new Profile("C11 236-13", "Cam çıtası", 236, 172, 13, 17, 0),new Profile("C11 170", "Cam çıtası", 170, 170, 0, 17, 0)}),
  C60("C60", "C60", 0xff4ff3d2, C60_SKIRT,
   new Profile[]{C60_STANDARD, C60_WIDE, C60_ONE_SIDE, C60_SKIRT, C60_CURVED},
   new Profile[]{C60_STANDARD, C60_WIDE, C60_SLIM},
   new Profile[]{C60_SASH},
   new Profile[]{profile(3112, "Cam çıtası · eğimli", 220, 165, 0, 82, R.drawable.tema_3112),
    profile(3111, "Cam çıtası · düz", 170, 235, 0, 82, R.drawable.tema_3111)}),
  ASISTAL_AL45("Asistal AL45", "ALDOKS", 0xfff87171, ASISTAL_AL45_SKIRT,
   new Profile[]{new Profile("AL45-011-10", "Dar kasa", 250, 455, 10, 9, 0),new Profile("AL45-011A", "Dar kasa", 250, 455, 12, 9, 0),new Profile("AL45-012A", "Geniş kasa", 426, 455, 12, 9, 0),new Profile("AL45-012-15", "Geniş kasa", 426, 455, 15, 10, 0),new Profile("AL45-012-20", "Geniş kasa", 444, 473, 20, 10, 0),new Profile("AL45-061-12", "90° köşe", 655, 655, 12, 18, 0)},
   new Profile[]{new Profile("AL45-031-10", "Dar kayıt", 250, 455, 10, 11, 0),new Profile("AL45-031A", "Dar kayıt", 250, 455, 12, 11, 0),new Profile("AL45-032-11", "Geniş kayıt", 426, 455, 11, 12, 0),new Profile("AL45-032A", "Geniş kayıt", 428, 455, 12, 12, 0),new Profile("AL45-032-15", "Geniş kayıt", 426, 440, 15, 12, 0),new Profile("AL45-033-14", "Baza kayıt", 760, 455, 14, 13, 0),new Profile("AL45-034-14", "Baza kayıt", 910, 455, 14, 13, 0),new Profile("AL45-035-15", "Takviyeli kayıt", 428, 850, 15, 13, 0)},
   new Profile[]{new Profile("AL45-021-10", "Dar kanat", 420, 455, 10, 14, 0),new Profile("AL45-021A", "Dar kanat", 420, 455, 12, 14, 0),new Profile("AL45-022-11", "Geniş kanat", 596, 455, 11, 14, 0),new Profile("AL45-022A", "Geniş kanat", 596, 455, 12, 15, 0),new Profile("AL45-022-15", "Geniş kanat", 596, 455, 15, 15, 0),new Profile("AL45-023-14", "Kapı kanadı", 930, 455, 14, 15, 0),new Profile("AL45-024-14", "Kapı kanadı", 1080, 455, 14, 16, 0)},
   new Profile[]{new Profile("AL11-300-10", "Tek cam çıtası", 300, 168, 10, 20, 0),new Profile("AL11-300-12", "Tek cam çıtası", 300, 168, 12, 20, 0),new Profile("AL11-300-16", "Tek cam çıtası", 307, 168, 16, 20, 0),new Profile("AL11-357-11", "Tek cam çıtası", 357, 168, 11, 20, 0),new Profile("AL11-166-10", "Çift cam çıtası", 166, 170, 10, 20, 0)}),
  ALDOKS("Aldoks", "ALDOKS", 0xffffb86d, ALDOKS_SKIRT,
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
    profile(3021, "Cam çıtası · dar", 170, 140, 0, 74, R.drawable.tema_3021)}),
  RST116("RST 116", "https://www.rescara.com.tr/aluminyum-mimari-sistemler/surme-sistemleri/rst116/"),
  RWT55("RWT 55", "https://www.asasarchitecture.com.tr/Sites/1/upload/files/06_RWT55_KATALOG-418.pdf"),
  RWT65("RWT 65", ""),
  ASAS_RST116("ASAŞ / Rescara · RST 116",
   "https://drive.temaaluminyum.com.tr/06%20-%20ASA%C5%9E%20CEPHE%20S%C4%B0STEMLER%C4%B0%20%28ASA%C5%9E%20FACEDE%20SYSTEMS%29/05%20-%20RST116%20S%C3%9CRME%20S%C4%B0STEM%C4%B0.pdf",
   new Profile[]{new Profile("AT116F16", "Tek raylı kasa", 533, 1164, 0, 265, 0)},
   new Profile[]{new Profile("AT116M03", "Orta kayıt", 733, 1085, 0, 271, 0)},
   new Profile[]{new Profile("AT116V01", "Sürme kanadı", 1000, 521, 20, 268, 0),
    new Profile("AT116V02", "Sürme kanadı", 992, 521, 18, 268, 0)}),
  ASAS_RWT55("ASAŞ / Rescara · RWT 55",
   "https://alsanaluminyum.com/wp-content/uploads/2024/05/06_RWT55_KATALOG-1.pdf",
   new Profile[]{new Profile("AT55F01", "Kasa", 450, 550, 20, 257, 0),
    new Profile("AT55F02", "Geniş kasa", 600, 550, 20, 257, 0)},
   new Profile[]{new Profile("AT55M01", "Orta kayıt", 650, 550, 20, 264, 0)},
   new Profile[]{new Profile("AT55V04", "Kanat", 1100, 650, 20, 261, 0)}),
  ASAS_RWT64("ASAŞ / Rescara · RWT 64",
   "https://www.rescara.com.tr/sites/1/upload/files/ASAS_Mimari_Sistemler_RWT64-317.pdf",
   new Profile[]{new Profile("AT64F01", "Kasa", 450, 642, 20, 0, 0),
    new Profile("AT64F02", "Geniş kasa", 600, 642, 20, 0, 0)},
   new Profile[]{new Profile("AT64M01", "Orta kayıt", 650, 642, 19, 0, 0)},
   new Profile[]{new Profile("AT64V04", "Kanat", 1100, 742, 20, 0, 0)}),
  RWT64("RWT 64", ""),
  AB40("Asistal · AB40", "https://asistal.com/storage/products/media/3688/ab40-m-2025-v2.pdf", BalconyPlan.Rules.AB40),
  AB40T("Asistal · AB40T", "https://asistal.com/storage/products/media/235/asistal-ab40t-montaj-katalogu.pdf", BalconyPlan.Rules.AB40T),
  TIARA_TWIN("Albert Genau · Tiara Twin",
   "https://www.albertgenau.com/upload/Node/28583/files/Dimension_Chart_23_AG%2B1.pdf", BalconyPlan.Rules.OUTLINE),
  OPTIMA08("Albert Genau · Optima 08",
   "https://www.albertgenau.com/tr/ekonomik-cam-balkon-optima", BalconyPlan.Rules.OUTLINE),
  RFG46_PLUS("ASAŞ / Rescara · RFG46+",
   "https://www.yavuzaluminyum.com/docs/rescara/rfg-46%2B-yavuz-metal.pdf", BalconyPlan.Rules.RFG46_PLUS),
  SARAY_BALCONY("Saray · Katlanır Cam Balkon",
   "https://saray.com/drive/ALU%20%7C%20CATALOG%20-%20ALU%20%7C%20KATALOG/7.%20Other%20Systems%20%7C%20Dig%CC%86er%20Sistemler/Folding%20Glass%20Balcony%20Systems%20%7C%20Cam%20Balkon%20Sistemleri.pdf", BalconyPlan.Rules.OUTLINE),
  TEMA_BALCONY("Tema · Katlanır Cam Balkon",
   "https://temaaluminyum.com.tr/wp-content/uploads/2022/03/Tema-Web.pdf", BalconyPlan.Rules.OUTLINE),
  GARNET70("Fıratpen · Garnet 70 Selective", "https://www.firatpen.com.tr/cmsfiles/tr-tr/products/garnet-70-selective.pdf?v=5",
   PvcCutPlan.Rules.GARNET70, 700),
  ELEGANCE80("Fıratpen · Elegance 80 (3 contalı sabit cam)", "https://www.firatpen.com.tr/cmsfiles/tr-tr/products/elegance-80.pdf?v=4",
   PvcCutPlan.Rules.ELEGANCE80, 800),
  ZENDOW70("Egepen · Zendow 70 (L36 / Z58)", "https://www.marmarapen.com/wp-content/uploads/2019/03/urun-katalogu.pdf", PvcCutPlan.Rules.ZENDOW70, 700),
  ELEGANS70("ASAŞPEN · Elegans 70", "https://www.asaspen.com.tr/sites/1/upload/files/Uygulama_Secenekleri_elegans_70-42.pdf",
   PvcCutPlan.Rules.OUTLINE, 700),
  DORADO76("Winsa · Dorado 76", "https://www.winsa.com.tr/files/dorado-76-teknik-sartnamepdf_05-06-2023_14-57-57.pdf",
   PvcCutPlan.Rules.OUTLINE, 760);

  String displayTitle() {
   if (balcony != null || pvc != null) return label;
   switch (this) {
    case RST116: case RWT55: case RWT65: case RWT64:
    case ASAS_RST116: case ASAS_RWT55: case ASAS_RWT64: return label;
    case C60: return "Tema · C60";
    case ALDOKS: return "Tema · ALDOX";
    case ASISTAL_AL45: return "Asistal · AL45 (ALDOX)";
    case ASAS_RW60: return "ASAŞ · RW60 (C60)";
    case ASAS_ALDOKS: return "ASAŞ · Düz Aldoks (ALDOX)";
    case SARAY_ALDOKS: return "Saray · ALDOX";
    case SARAY_C60: return "Saray · C60";
    default: return "Asistal · C60";
   }
  }
  final String label, url;
  final int accent;
  private final Profile skirt;
  final boolean insulated;
  final BalconyPlan.Rules balcony;
  final PvcCutPlan.Rules pvc;

  boolean sliding() { return this == RST116 || this == ASAS_RST116; }

  Series(String label, String url) {
   this(label, url, new Profile[]{SKETCH_FRAME}, new Profile[]{SKETCH_RECORD}, new Profile[]{SKETCH_SASH});
  }

  Series(String label, String url, PvcCutPlan.Rules pvc, int depth) {
   this.label = label;
   this.url = url;
   this.pvc = pvc;
   balcony = null;
   insulated = true;
   accent = 0xff70e7e0;
   skirt = SKETCH_SKIRT;
   boolean zendow = pvc == PvcCutPlan.Rules.ZENDOW70;
   frames = new Profile[]{zendow ? new Profile("12600", "L36 kasa", 360, depth, 0, 0, R.drawable.zendow_12600)
    : new Profile("PVC Kasa", "Standart kasa", 430, depth, 0, 0, 0), skirt};
   mullions = new Profile[]{zendow ? new Profile("12625", "T40 orta kayıt", 800, depth, 0, 0, R.drawable.zendow_12625)
    : new Profile("PVC Kayıt", "Standart orta kayıt", 800, depth, 0, 0, 0)};
   sashes = new Profile[]{zendow ? new Profile("12615", "Z58 kanat", 580, depth, 0, 0, R.drawable.zendow_12615)
    : new Profile("PVC Kanat", "Standart pencere kanadı", 660, depth, 0, 0, 0)};
   beads = new Profile[0];
  }

  Series(String label, String url, BalconyPlan.Rules balcony) {
   this(label, url, new Profile[]{SKETCH_FRAME}, new Profile[]{SKETCH_RECORD}, new Profile[]{SKETCH_SASH}, balcony);
  }

  Series(String label, String url, Profile[] frames, Profile[] mullions, Profile[] sashes) {
   this(label, url, frames, mullions, sashes, null);
  }

  Series(String label, String url, Profile[] frames, Profile[] mullions, Profile[] sashes, BalconyPlan.Rules balcony) {
   this.label = label;
   this.url = url;
   accent = 0xff70e7e0;
   insulated = balcony == null;
   this.balcony = balcony;
   pvc = null;
   skirt = SKETCH_SKIRT;
   this.frames = withSkirt(frames, skirt);
   this.mullions = mullions;
   this.sashes = sashes;
   beads = new Profile[0];
  }
  final Profile[] frames, mullions, sashes, beads;

  Series(String label, String file, int accent, Profile skirt, Profile[] frames, Profile[] mullions, Profile[] sashes, Profile[] beads) {
   this.label = label;
   this.accent = accent;
   insulated = false;
   balcony = null;
   pvc = null;
   url = label.startsWith("ASAŞ") ? "https://www.rescara.com.tr/media/information-center/catalogues/" : label.startsWith("Saray") ? "https://saray.com/" : label.startsWith("Asistal") ? "https://asistal.com/tr/tum-kataloglar" : "https://temaaluminyum.com.tr/wp-content/uploads/2022/03/"
    + file + "-SI%CC%87STEM-PROFI%CC%87LLERI%CC%87.pdf";
   this.skirt = skirt;
   this.frames = withSkirt(frames, skirt);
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

  Profile skirt() { return skirt; }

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

  Profile withCatalogue(String alias, int allowance) {
   return new Profile(code, alias, allowance, depth, wall, page, image);
  }

  String label() { return name + " · " + ShopDimensions.mm(face) + " mm"; }

  String dimensions() {
   if (name.startsWith("Şematik")) return "Şematik kesit";
   String section = ShopDimensions.mm(face) + " × " + ShopDimensions.mm(depth) + " mm";
   return wall == 0 ? section + " katalog ölçüsü" : section + " · et " + ShopDimensions.mm(wall) + " mm";
  }
 }

 private TemaCatalog() {}

 private static Profile[] withSkirt(Profile[] frames, Profile skirt) {
  for (Profile frame : frames) {
   if (frame.code.equals(skirt.code)) return frames;
  }
  // Drawing drafts store frame selections by index.
  Profile[] choices = Arrays.copyOf(frames, frames.length + 1);
  choices[frames.length] = skirt;
  return choices;
 }

 private static Profile profile(int code, String name, int face, int depth, int wall, int page, int image) {
  return new Profile("T." + code, name, face, depth, wall, page, image);
 }

 static String normalizeCode(String text) {
  return text.trim().toUpperCase(Locale.ROOT).replaceFirst("^T[ .-]*(3[01][0-9]{2})$", "T.$1");
 }
}
