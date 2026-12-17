package com.profilkesim.pro;

import java.util.*;

/** Bridges exact catalog cut dimensions (tenths of mm) to the whole-mm tracked stock engine. */
final class JoineryStockCuts {
 private JoineryStockCuts(){}
 static final class Group {
  final String key,label,color;
  final List<TemaCutBatch.Piece> pieces=new ArrayList<>();
  Group(String key,String label,String color){this.key=key;this.label=label;this.color=color;}
 }
 static int exactMm(int tenths){
  if(tenths<0||tenths%10!=0)throw new IllegalArgumentException("Firma stok takibi tam mm destekler. Ondalıklı ölçüyü yuvarlamadan imalat föyünden kontrol edin.");
  return tenths/10;
 }
 static List<Group> group(Map<String,List<TemaCutBatch.Line>> positions,Map<String,String> colors,int stock,int kerf){
  if(stock<=0||kerf<0)throw new IllegalArgumentException("Stok boyunu ve testere payını kontrol edin.");
  Map<List<String>,Group> groups=new LinkedHashMap<>();
  int count=0;
  for(Map.Entry<String,List<TemaCutBatch.Line>> position:positions.entrySet()){
   String color=colors.getOrDefault(position.getKey(),"").trim();
   if(color.isEmpty())throw new IllegalArgumentException(position.getKey()+" için profil rengini girin.");
   for(TemaCutBatch.Line line:position.getValue()){
    if(line.quantity==0&&line.length==0)continue;
    if(line.key.trim().isEmpty()||line.length<=0||line.quantity<=0||line.quantity>TemaCutBatch.MAX_PIECES)
     throw new IllegalArgumentException(position.getKey()+" · "+line.label+" ölçü ve adedini kontrol edin.");
    int length=exactMm(line.length);
    if((long)length+kerf>stock)throw new IllegalArgumentException(position.getKey()+" · "+line.label+" kesimi stok boyuna sığmıyor.");
    count+=line.quantity;
    if(count>TemaCutBatch.MAX_PIECES)throw new IllegalArgumentException("Bir planda en fazla "+TemaCutBatch.MAX_PIECES+" parça olabilir.");
    List<String> key=Arrays.asList(line.key,PaintCutPlan.key(color));
    Group group=groups.computeIfAbsent(key,k->new Group(line.key,line.label,color));
    for(int i=0;i<line.quantity;i++)group.pieces.add(new TemaCutBatch.Piece(position.getKey(),length,line.ends));
   }
  }
  if(groups.isEmpty())throw new IllegalArgumentException("Kesim için en az bir onaylı poz seçin.");
  return new ArrayList<>(groups.values());
 }
}
