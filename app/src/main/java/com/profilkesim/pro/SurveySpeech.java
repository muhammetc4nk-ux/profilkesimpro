package com.profilkesim.pro;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class SurveySpeech {
 private static final Pattern MEASURE = Pattern.compile(
  "(sol(?: duvar| cephe)?|ön(?: cephe)?|sağ(?: duvar| cephe)?|dış en|en|genişlik|yükseklik|dış boy|boy)"
  + "\\s*(?:ölçüsü\\s*)?[:=]?\\s*([0-9]+(?:[.,][0-9]+)?)\\s*(mm|cm|metre|m)?\\b");
 private static final Pattern ANGLE = Pattern.compile(
  "(?:(sol|sağ)\\s+)?(?:köşesi|köşe|açı|açısı)\\s*[:=]?\\s*([0-9]+(?:[.,][0-9]+)?)\\s*(?:°|derece)?");

 final String[] sides = new String[3];
 final String[] angles = new String[3];
 String height = "";

 static SurveySpeech read(String transcript) {
  SurveySpeech fields = new SurveySpeech();
  String normalized = transcript.toLowerCase(Locale.forLanguageTag("tr-TR"));
  Matcher lengths = MEASURE.matcher(normalized);
  while (lengths.find()) {
   String label = lengths.group(1), unit = lengths.group(3), number = lengths.group(2);
   if (unit == null || unit.equals("mm")) number = number.replaceAll("\\.(?=[0-9]{3}$)", "");
   try {
    java.math.BigDecimal mm = new java.math.BigDecimal(number.replace(',', '.'));
    if ("cm".equals(unit)) mm = mm.movePointRight(1);
    if ("metre".equals(unit) || "m".equals(unit)) mm = mm.movePointRight(3);
    int tenths = ShopDimensions.tenths(mm.toPlainString(), "Ölçü");
    if (tenths <= 0) continue;
    String value = ShopDimensions.mm(tenths);
    if (label.contains("boy") || label.equals("yükseklik")) fields.height = value;
    else fields.sides[label.startsWith("sol") ? 0 : label.startsWith("sağ") ? 2 : 1] = value;
   } catch (IllegalArgumentException ignored) { }
  }
  Matcher turns = ANGLE.matcher(normalized);
  while (turns.find()) {
   String side = turns.group(1), value = turns.group(2).replace(',', '.');
   double angle = Double.parseDouble(value);
   if (angle > 0 && angle <= 180) fields.angles[side == null ? 1 : side.equals("sol") ? 0 : 2] = value;
  }
  return fields;
 }
}
