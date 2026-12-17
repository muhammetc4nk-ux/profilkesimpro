package com.profilkesim.pro;

import java.util.*;
/** Counts each physical cut once, while showing the total across matching profile/position/angle rows. */
final class CutProgress {
 static final class Row {
  final int index, total;
  final List<String> identity;
  int done;
  private final BitSet marks=new BitSet();
  boolean marked(int ordinal){return ordinal>=0&&ordinal<total&&marks.get(ordinal);}
  Row(int index,int total,List<String> identity){this.index=index;this.total=total;this.identity=identity;}
 }
 final List<Row> rows=new ArrayList<>();
 private final Map<List<String>,List<Row>> groups=new LinkedHashMap<>();
 Row add(int total,List<String> identity){
  if(total<1)throw new IllegalArgumentException("Invalid cut count");
  Row row=new Row(rows.size(),total,new ArrayList<>(identity));rows.add(row);
  groups.computeIfAbsent(row.identity,key->new ArrayList<>()).add(row);return row;
 }
 static final class Segment {
  final Row row;final int ordinal;
  Segment(Row row,int ordinal){if(ordinal<0||ordinal>=row.total)throw new IllegalArgumentException("Invalid segment");this.row=row;this.ordinal=ordinal;}
  boolean marked(){return row.marked(ordinal);}
 }
 static List<Segment> segments(List<Row> rows,List<List<String>> keys){
  Map<List<String>,Row> byIdentity=new HashMap<>();Map<Row,Integer> ordinals=new HashMap<>();
  for(Row row:rows)byIdentity.put(row.identity,row);
  List<Segment> result=new ArrayList<>();
  for(List<String> key:keys){Row row=byIdentity.get(key);if(row==null)throw new IllegalArgumentException("Unknown cut segment");int ordinal=ordinals.getOrDefault(row,0);result.add(new Segment(row,ordinal));ordinals.put(row,ordinal+1);}
  for(Row row:rows)if(ordinals.getOrDefault(row,0)!=row.total)throw new IllegalArgumentException("Missing cut segments");
  return result;
 }
 void toggle(Segment segment){Row row=segment.row;row.marks.flip(segment.ordinal);row.done=row.marks.cardinality();}
 void change(Row row,int count){
  int target=Math.max(0,Math.min(row.total,count));
  while(row.done<target){row.marks.set(row.marks.nextClearBit(0));row.done++;}
  while(row.done>target){row.marks.clear(row.marks.length()-1);row.done--;}
 }
 int total(){int n=0;for(Row row:rows)n+=row.total;return n;}
 int done(){int n=0;for(Row row:rows)n+=row.done;return n;}
 int groupTotal(Row row){int n=0;for(Row item:groups.get(row.identity))n+=item.total;return n;}
 int groupDone(Row row){int n=0;for(Row item:groups.get(row.identity))n+=item.done;return n;}
 String state(){
  StringBuilder b=new StringBuilder();for(Row row:rows){if(b.length()>0)b.append(',');
   // Keep legacy count-only format when marks are a contiguous prefix.
   if(row.marks.nextClearBit(0)==row.done)b.append(row.done);
   else {b.append('s');for(int j=row.marks.nextSetBit(0);j>=0;j=row.marks.nextSetBit(j+1)){if(b.charAt(b.length()-1)!='s')b.append(':');b.append(j);}}
  }return b.toString();
 }
 void restore(String state){
  String[] values=state.split(",",-1);if(values.length!=rows.size())return;
  try {
   BitSet[] saved=new BitSet[values.length];
   for(int i=0;i<values.length;i++){
    BitSet marks=new BitSet();int total=rows.get(i).total;
    if(values[i].startsWith("s")){
     for(String part:values[i].substring(1).split(":",-1)){int index=Integer.parseInt(part);if(index<0||index>=total||marks.get(index))return;marks.set(index);}
    }else{int count=Integer.parseInt(values[i]);if(count<0||count>total)return;marks.set(0,count);}
    saved[i]=marks;
   }
   for(int i=0;i<values.length;i++){Row row=rows.get(i);row.marks.clear();row.marks.or(saved[i]);row.done=row.marks.cardinality();}
  }catch(NumberFormatException ignored){}
 }
}
