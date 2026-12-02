package com.profilkesim.pro;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Unit-bearing standalone lengths, kept separate from overall drawing dimensions. */
final class LooseCutLengths {
 private static final String MEASURE =
  "([0-9]{1,6}(?:[ \\t]*[.,][ \\t]*[0-9]{1,3})?)[ \\t]*(m[ \\t]*m|c[ \\t]*m|m)";
 private static final String COUNT = "([0-9]{1,4})";
 private static final Pattern LINE = Pattern.compile(
  "^[ \\t]*" + MEASURE + "(?:[ \\t]*(?:[x×*][ \\t]*" + COUNT
   + "(?:[ \\t]*adet)?|(?:[-:|][ \\t]*)?" + COUNT + "[ \\t]*adet))?[ \\t]*$",
  Pattern.CASE_INSENSITIVE);
 private static final Pattern COUNT_FIRST = Pattern.compile(
  "^[ \\t]*" + COUNT + "[ \\t]*adet(?:[ \\t]*[x×*:-])?[ \\t]*"
   + MEASURE + "[ \\t]*$", Pattern.CASE_INSENSITIVE);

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
   String numeral, unit, count;
   if (match.matches()) {
    numeral = match.group(1);
    unit = match.group(2);
    count = match.group(3) != null ? match.group(3) : match.group(4);
   } else {
    match = COUNT_FIRST.matcher(line);
    if (!match.matches()) continue;
    count = match.group(1);
    numeral = match.group(2);
    unit = match.group(3);
   }
   BigDecimal value = new BigDecimal(numeral.replace(',', '.').replace(" ", "").replace("\t", ""));
   unit = unit.replace(" ", "").replace("\t", "");
   int places = "mm".equalsIgnoreCase(unit) ? 1 : "cm".equalsIgnoreCase(unit) ? 2 : 4;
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
