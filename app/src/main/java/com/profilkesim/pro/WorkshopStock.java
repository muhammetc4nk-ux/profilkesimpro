package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Allocates individually recorded remnants before purchasing full stock. Lengths use tenths of a millimetre. */
final class WorkshopStock {
 static final class Remnant {
  final String id, profile, color;
  final int length;

  Remnant(String id, String profile, String color, int length) {
   this.id = id;
   this.profile = profile;
   this.color = color;
   this.length = length;
  }

  boolean matches(String code, String finish) {
   return key(profile).equals(key(code)) && key(color).equals(key(finish));
  }
 }

 static final class Allocation {
  final CutPacking.Bar bar;
  final Remnant source;

  Allocation(CutPacking.Bar bar, Remnant source) {
   this.bar = bar;
   this.source = source;
  }
 }

 private WorkshopStock() {}

 private static String key(String value) { return value.trim().toLowerCase(Locale.forLanguageTag("tr-TR")); }

 static List<Allocation> pack(List<Integer> lengths, int stock, int kerf, String profile, String color,
                              List<Remnant> available) {
  List<Integer> pending = new ArrayList<>(lengths);
  pending.sort(Comparator.reverseOrder());
  List<Allocation> candidates = new ArrayList<>(), result = new ArrayList<>();
  if (!color.trim().isEmpty()) for (Remnant remnant : available) {
   if (remnant.matches(profile, color)) candidates.add(new Allocation(new CutPacking.Bar(remnant.length), remnant));
  }
  List<Integer> fresh = new ArrayList<>();
  for (int length : pending) {
   Allocation best = null;
   long smallestGap = Long.MAX_VALUE;
   for (Allocation candidate : candidates) {
    long gap = (long) candidate.bar.remaining() - length - kerf;
    if (gap >= 0 && (best == null || gap < smallestGap)) {
     best = candidate;
     smallestGap = gap;
    }
   }
   if (best == null) fresh.add(length);
   else {
    if (best.bar.pieces.isEmpty()) result.add(best);
    best.bar.pieces.add(length);
    best.bar.used += length + kerf;
   }
  }
  for (CutPacking.Bar bar : CutPacking.pack(fresh, java.util.Collections.singletonList(stock), kerf))
   result.add(new Allocation(bar, null));
  return result;
 }
}
