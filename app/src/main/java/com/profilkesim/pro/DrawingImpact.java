package com.profilkesim.pro;

import android.app.AlertDialog;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

final class DrawingImpact {
 private DrawingImpact() {}

 static Map<String,Integer> cuts(TemaJoinery.Plan plan) {
  Map<String,Integer> result=new LinkedHashMap<>();
  for(TemaJoinery.Cut cut:plan.cuts)result.merge(CutInspector.signature(cut),cut.quantity,Integer::sum);
  return result;
 }

 static void show(MainActivity app,ProductionSheet before,TemaJoinery.Plan oldPlan,ProductionSheet after,TemaJoinery.Plan newPlan) {
  ScrollView scroll=new ScrollView(app);
  LinearLayout content=new LinearLayout(app);
  content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(app.dp(12),app.dp(6),app.dp(12),app.dp(12));
  scroll.addView(content);
  app.planLabel(content,ProductionSheet.dimensions(before.width,before.height)+" → "+ProductionSheet.dimensions(after.width,after.height),16,0xffd9efff);
  Map<String,Integer> oldCuts=cuts(oldPlan),newCuts=cuts(newPlan);
  LinearLayout drawings=new LinearLayout(app);
  content.addView(drawings,new LinearLayout.LayoutParams(-1,app.dp(175)));
  CutInspector oldView=new CutInspector(app,oldPlan),newView=new CutInspector(app,newPlan);
  oldView.highlight(cut->!oldCuts.get(CutInspector.signature(cut)).equals(newCuts.get(CutInspector.signature(cut))));
  newView.highlight(cut->!newCuts.get(CutInspector.signature(cut)).equals(oldCuts.get(CutInspector.signature(cut))));
  drawings.addView(oldView,new LinearLayout.LayoutParams(0,-1,1));
  drawings.addView(newView,new LinearLayout.LayoutParams(0,-1,1));
  app.planLabel(content,"Önceki çizim solda · Yeni çizim sağda · Turuncu kesimler değişti",13,0xfff9cc84);
  boolean changed=false;
  for(String[] row:ProductionSheet.compare(before,after)) {
   if(row[0].equals("Yeniden değerlendirilebilir"))continue;
   changed=true;
   app.planLabel(content,row[0]+" · "+row[1]+" · "+row[2]+" adet",14,0xffe4f1fa);
  }
  Map<String,BigDecimal> accessories=new LinkedHashMap<>();
  for(ProductionSheet.Supply item:before.supplies) if(!item.name.startsWith("Cam")) add(accessories,item,item.count.negate());
  for(ProductionSheet.Supply item:after.supplies) if(!item.name.startsWith("Cam")) add(accessories,item,item.count);
  for(Map.Entry<String,BigDecimal> item:accessories.entrySet())if(item.getValue().signum()!=0) {
   changed=true;
   app.planLabel(content,item.getKey()+" · "+(item.getValue().signum()>0?"+":"")+item.getValue().toPlainString(),14,0xffe4f1fa);
  }
  if(!changed)app.planLabel(content,"Kesim, cam ve aksesuar listelerinde fark yok.",14,0xffe4f1fa);
  new AlertDialog.Builder(app).setTitle("Değişikliğin imalata etkisi").setView(scroll).setPositiveButton("Çizime dön",null).show();
 }

 static void showRows(MainActivity app,java.util.List<String> oldRows,java.util.List<String> current) {
  ScrollView scroll=new ScrollView(app);
  LinearLayout content=new LinearLayout(app);content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(app.dp(12),app.dp(8),app.dp(12),app.dp(12));scroll.addView(content);
  java.util.List<String> old=new java.util.ArrayList<>(oldRows), next=new java.util.ArrayList<>(current);
  for(String row:new java.util.ArrayList<>(old))if(next.remove(row))old.remove(row);
  if(old.isEmpty()&&next.isEmpty())app.planLabel(content,"Ölçü ve malzeme listelerinde fark yok.",14,0xffdff2fc);
  if(!old.isEmpty())app.planLabel(content,"Önceki",16,0xfff4c486);
  for(String row:old)app.planLabel(content,row,14,0xffdff2fc);
  if(!next.isEmpty())app.planLabel(content,"Yeni",16,0xff80efcf);
  for(String row:next)app.planLabel(content,row,14,0xffdff2fc);
  new AlertDialog.Builder(app).setTitle("Ölçü değişiminin etkisi").setView(scroll).setPositiveButton("Kapat",null).show();
 }

 private static void add(Map<String,BigDecimal> accessories,ProductionSheet.Supply item,BigDecimal amount) {
  accessories.merge(item.name+(item.size.isEmpty()?"":" · "+item.size)+" · "+item.unit,amount,BigDecimal::add);
 }
}
