package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.List;

final class BalconyPlan {
 enum Rules { OUTLINE, AB40, AB40T, RFG46_PLUS }

 static final class Cut {
  final String code, part;
  final int quantity;
  final double length;
  Cut(String code, String part, int quantity, double length) {
   this.code = code;
   this.part = part;
   this.quantity = quantity;
   this.length = length;
  }
 }

 final int width, height, panels;
 final boolean opensLeft;
 final double glassWidth, glassHeight, sashHeight, railFace;
 final List<Cut> cuts = new ArrayList<>();
 final List<String> allowances;

 BalconyPlan(Rules rules, int width, int height, int panels, boolean opensLeft) {
  if (width <= 0 || height <= 0 || panels < 2 || panels > 24) {
   throw new IllegalArgumentException("Pozitif kasa ölçüleri ve 2–24 arası kanat adedi girin.");
  }
  this.width = width;
  this.height = height;
  this.panels = panels;
  this.opensLeft = opensLeft;
  double fw = width / 10.0, fh = height / 10.0;
  switch (rules) {
   case AB40:
    railFace = 62.3;
    allowances = java.util.Arrays.asList("Yan kasa: dış boy − 124,6 mm · Kanat: dış boy − 135 mm",
     "Cam boyu: kanat boyu − 50 mm",
     "Cam eni: [dış en − (28 mm + 5,5 mm × (kanat adedi − 1))] / kanat adedi",
     "Uç kanat yatayı: cam eni − 29 mm · Ara kanat yatayı: cam eni − 14 mm");
    glassWidth = (fw - 28 - (panels - 1) * 5.5) / panels;
    sashHeight = fh - 135;
    glassHeight = sashHeight - 50;
    if (glassWidth > 650 || sashHeight > 2200) {
     throw new IllegalArgumentException("AB40 katalog sınırı: kanat eni 650 mm, kanat boyu 2200 mm.");
    }
    add("AB40-11", "Yatay kasa", 2, fw);
    add("AB40-31", "Yan kasa", 2, fh - 124.6);
    add("AB40-21", "İlk ve son kanat yatayı", 4, glassWidth - 29);
    add("AB40-21", "Ara kanat yatayı", (panels - 2) * 2, glassWidth - 14);
    add("CCh-8S", "Uç cam contası", 2, glassHeight - 17);
    add("CCh-8S", "Ara cam contası", panels - 2, glassHeight - 17);
    break;
   case AB40T:
    railFace = 59.3;
    allowances = java.util.Arrays.asList("Yan kasa: dış boy − 118,6 mm · Kanat: dış boy − 129,6 mm",
     "Kanat yatayı: [dış en − (125,2 mm + 23,8 mm × (kanat adedi − 2))] / kanat adedi",
     "Cam eni: kanat yatayı − 3 mm · Cam boyu: kanat boyu − 70 mm");
    double sashWidth = (fw - 125.2 - (panels - 2) * 23.8) / panels;
    glassWidth = sashWidth - 3;
    sashHeight = fh - 129.6;
    glassHeight = sashHeight - 70;
    add("AB40T-01", "Yatay kasa", 2, fw);
    add("AB40T-12", "Yan kasa", 2, fh - 118.6);
    add("AB40T-12", "Yan kanat profili", panels * 2, sashHeight);
    add("AB40T-14", "Kanat kilitleme profili", 1, sashHeight);
    add("AB40T-11", "Yatay kanat profili", panels * 2, sashWidth);
    add("AB40-EP2", "Yatay kanat fitili", panels * 4, sashWidth + 19);
    add("AB40-EP1", "Yan kanat fitili", (panels + 1) * 2, sashHeight);
    break;
   case RFG46_PLUS:
    if (panels != 3) throw new IllegalArgumentException("Bu RFG46+ imalat tablosu üç kanatlı düz cephe içindir.");
    railFace = 58.62;
    glassWidth = (fw - 54.4 - (panels - 1) * 4.3) / panels;
    glassHeight = fh - 167.8;
    sashHeight = 0;
    allowances = java.util.Arrays.asList("Yan kasa: dış boy − 27,2 mm · Cam boyu: dış boy − 167,8 mm",
     "Cam eni: [dış en − (54,4 mm + 4,3 mm × (kanat adedi − 1))] / kanat adedi",
     "Kanat yatayları: cam eni − 20,2 mm veya − 8,6 mm · Dikey profiller: dış boy − 206 mm");
    add("RFG46 F 01", "Yatay kasa", 2, fw);
    add("RFG46 F 05", "Yan kasa", 2, fh - 27.2);
    add("RFG46 V 06", "Kanat yatayı · 20,2 mm pay", 4, glassWidth - 20.2);
    add("RFG46 V 06", "Kanat yatayı · 8,6 mm pay", 2, glassWidth - 8.6);
    add("RFG46 A 09", "Dikey profil", 4, fh - 206);
    add("RFG46 A 11", "Dikey profil", 1, fh - 206);
    add("RFG46 A 10", "Dikey profil", 1, fh - 206);
    break;
   default:
    allowances = java.util.Collections.emptyList();
    glassWidth = glassHeight = sashHeight = railFace = 0;
  }
  if (rules != Rules.OUTLINE && (glassWidth <= 0 || glassHeight <= 0)) {
   throw new IllegalArgumentException("Kasa ölçüleri katalog payları için yetersiz.");
  }
 }

 private void add(String code, String part, int quantity, double length) {
  if (quantity == 0) return;
  if (length <= 0) throw new IllegalArgumentException("Kasa ölçüleri " + part + " için yetersiz.");
  cuts.add(new Cut(code, part, quantity, length));
 }

 double horizontalSash(int number, Rules rules) {
  boolean outer = number == 1 || number == panels;
  switch (rules) {
   case AB40: return glassWidth - (outer ? 29 : 14);
   case AB40T: return glassWidth + 3;
   case RFG46_PLUS: return glassWidth - (outer ? 20.2 : 8.6);
   default: throw new IllegalArgumentException("Bu seri için kanat imalat ölçüsü yok.");
  }
 }

 static String mm(double mm) {
  return java.math.BigDecimal.valueOf(mm).setScale(2, java.math.RoundingMode.HALF_UP)
   .stripTrailingZeros().toPlainString().replace('.', ',') + " mm";
 }

 String glassSize() { return mm(glassWidth) + " × " + mm(glassHeight); }
}
