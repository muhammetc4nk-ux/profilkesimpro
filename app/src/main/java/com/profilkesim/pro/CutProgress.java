package com.profilkesim.pro;

import java.util.*;
/** Counts each physical cut once, while showing the total across matching profile/position/angle rows. */
final class CutProgress {
 static final class Row {
  final int index, total;
  final List<String> identity;
  int done;
  Row(int index,int total,List<String> identity){this.index=index;this.total=total;this.identity=identity;}
 }
 final List<Row> rows=new ArrayList<>();
 private final Map<List<String>,List<Row>> groups=new LinkedHashMap<>();
 Row add(int total,List<String> identity){
  if(total<1)throw new IllegalArgumentException("Invalid cut count");
  Row row=new Row(rows.size(),total,new ArrayList<>(identity));rows.add(row);
  groups.computeIfAbsent(row.identity,key->new ArrayList<>()).add(row);return row;
 }
 void change(Row row,int count){row.done=Math.max(0,Math.min(row.total,count));}
 int total(){int n=0;for(Row row:rows)n+=row.total;return n;}
 int done(){int n=0;for(Row row:rows)n+=row.done;return n;}
 int groupTotal(Row row){int n=0;for(Row item:groups.get(row.identity))n+=item.total;return n;}
 int groupDone(Row row){int n=0;for(Row item:groups.get(row.identity))n+=item.done;return n;}
 String state(){
  StringBuilder b=new StringBuilder();for(Row row:rows){if(b.length()>0)b.append(',');b.append(row.done);}return b.toString();
 }
 void restore(String state){
  String[] values=state.split(",",-1);if(values.length!=rows.size())return;
  try {
   int[] counts=new int[values.length];
   for(int i=0;i<values.length;i++){counts[i]=Integer.parseInt(values[i]);if(counts[i]<0||counts[i]>rows.get(i).total)return;}
   for(int i=0;i<values.length;i++)rows.get(i).done=counts[i];
  }catch(NumberFormatException ignored){}
 }
}
