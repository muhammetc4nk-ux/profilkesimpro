package com.profilkesim.pro;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class WorkshopQuote {
 final BigDecimal profile, glass, accessories, labor, total;

 WorkshopQuote(long profileTenths, BigDecimal area, BigDecimal profileRate, BigDecimal glassRate,
               BigDecimal accessories, BigDecimal labor) {
  profile = money(BigDecimal.valueOf(profileTenths, 4).multiply(profileRate));
  glass = money(area.multiply(glassRate));
  this.accessories = money(accessories);
  this.labor = money(labor);
  total = profile.add(glass).add(this.accessories).add(this.labor);
 }

 static BigDecimal amount(String input, String field) {
  String text = input.trim().replace(',', '.');
  if (text.isEmpty()) return BigDecimal.ZERO;
  if (!text.matches("[0-9]{1,9}(\\.[0-9]{1,2})?"))
   throw new IllegalArgumentException(field + " için geçerli bir tutar yazın.");
  return new BigDecimal(text);
 }

 static String display(BigDecimal value) { return money(value).toPlainString().replace('.', ',') + " TL"; }
 private static BigDecimal money(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP); }
}
