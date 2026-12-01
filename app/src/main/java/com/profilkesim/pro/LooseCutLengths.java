package com.profilkesim.pro;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Unit-bearing standalone lengths, kept separate from overall drawing dimensions. */
final class LooseCutLengths {
 private static final Pattern LINE = Pattern.compile(
  "^[ \\t]*([0-9]{1,6}(?:[ \\t]*[.,][ \\t]*[0-9]{1,3})?)[ \\t]*(m[ \\t]*m|c[ \\t]*m|m)"
   + "(?:[ \\t]*(?:[x×*][ \\t]*([0-9]{1,4})(?:[ \\t]*adet)?|([0-9]{1,4})[ \\t]*adet))?[ \\t]*$",
  Pattern.CASE_INSENSITIVE);

 static final class Entry {
  final int length, quantity;

  Entry(int length, int quantity) {
   this.length = length;
   this.quantity = quantity;
  }
 }

 private LooseCutLengths() {}

 static List<Entry> read(String text) {
  List<Entry> result = new ArrayList<>();
  for (String line : text.split("\\R")) {
   Matcher match = LINE.matcher(line);
   if (!match.matches()) continue;
   BigDecimal value = new BigDecimal(match.group(1).replace(',', '.').replace(" ", "").replace("\t", ""));
   String unit = match.group(2).replace(" ", "").replace("\t", "");
   int places = "mm".equalsIgnoreCase(unit) ? 1 : "cm".equalsIgnoreCase(unit) ? 2 : 4;
   String count = match.group(3) != null ? match.group(3) : match.group(4);
   try {
    int length = value.movePointRight(places).intValueExact();
    int quantity = count == null ? -1 : Integer.parseInt(count);
    if (length > 0 && length <= ShopDimensions.MAX_TENTHS && quantity <= 1000) {
     result.add(new Entry(length, quantity));
     if (result.size() == 100) break;
    }
   } catch (ArithmeticException ignored) {
    // Leave values finer than the supported precision for manual entry.
   }
  }
  return result;
 }
}
