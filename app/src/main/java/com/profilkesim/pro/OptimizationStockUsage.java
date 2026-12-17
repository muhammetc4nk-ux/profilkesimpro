package com.profilkesim.pro;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Material requirements derived from actual packed stock bars, not cut quantities. */
final class OptimizationStockUsage {
 static final class Row {
  final String code, name;
  final int stock;
  int bars;
  Row(String code, String name, int stock) {
   this.code=code; this.name=name; this.stock=stock;
  }
  long totalStock() {return (long) stock * bars;}
 }

 final List<Row> rows=new ArrayList<>();
 long totalStock;
 int totalBars;

 void add(String code,String name,List<CutPacking.Bar> bars) {
  // Split sizes within the profile group. Separate calls retain independent
  // material groups (e.g. the same Albert profile in different colors).
  Map<Integer,Row> sizes=new LinkedHashMap<>();
  for(CutPacking.Bar bar:bars) {
   Row row=sizes.computeIfAbsent(bar.stock,stock->new Row(code,name,stock));
   row.bars++;
   totalBars++;
   totalStock+=bar.stock;
  }
  rows.addAll(sizes.values());
 }

 static String metres(long tenths) {
  return BigDecimal.valueOf(tenths,4).stripTrailingZeros().toPlainString().replace('.',',')+" m";
 }
}
