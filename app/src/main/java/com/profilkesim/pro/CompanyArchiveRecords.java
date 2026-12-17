package com.profilkesim.pro;
import org.json.*;
import java.util.*;

final class CompanyArchiveRecords {
 private static String limit(String s,int n){return s==null?"":s.substring(0,Math.min(s.length(),n));}
 private static String name(MainActivity.ProfileCutPlan p){return p.stockName.isEmpty()?p.name:p.stockName;}
 private static String color(MainActivity.ProfileCutPlan p,String position){
  int i=position.indexOf(" · Renk ");
  if(i<0)return p.stockColor;String result=position.substring(i+8);int end=result.indexOf(" / ");return end<0?result:result.substring(0,end);
 }
 static JSONArray events(OperationHistory entry,Collection<MainActivity.ProfileCutPlan> profiles,CutProgress tracker,Map<CutProgress.Row,Integer> old,int before,String source)throws JSONException{
  JSONArray events=new JSONArray();List<MainActivity.ProfileCutPlan> ordered=new ArrayList<>(profiles);long now=System.currentTimeMillis();
  for(Map.Entry<CutProgress.Row,Integer> item:old.entrySet()){
   CutProgress.Row row=item.getKey();int delta=row.done-item.getValue();if(delta==0)continue;
   MainActivity.ProfileCutPlan p=ordered.get(Integer.parseInt(row.identity.get(0)));String position=row.identity.get(2);
   JSONObject data=new JSONObject().put("name",limit(name(p),3000)).put("code",limit(p.code,3000)).put("brand",limit(p.stockBrand,3000)).put("system",limit(p.stockSystem,3000)).put("color",limit(color(p,position),3000)).put("position",limit(position,3000)).put("length",Integer.parseInt(row.identity.get(1))).put("quantity",Math.abs(delta)).put("status",delta>0?"Kesildi":"Geri alındı").put("source",limit(source,3000)).put("plan",entry.id);
   events.put(event("cut:"+UUID.randomUUID(),"cut",now,data));
  }
  if(before<tracker.total()&&tracker.done()==tracker.total()&&tracker.total()>0){
   Set<String> brands=new LinkedHashSet<>(),systems=new LinkedHashSet<>(),colors=new LinkedHashSet<>();StringBuilder details=new StringBuilder();
   for(MainActivity.ProfileCutPlan p:profiles){
    if(!p.stockBrand.isEmpty())brands.add(p.stockBrand);if(!p.stockSystem.isEmpty())systems.add(p.stockSystem);if(!p.stockColor.isEmpty())colors.add(p.stockColor);
    if(p.details.isEmpty()){Map<Integer,Integer> qty=new TreeMap<>();for(int length:p.pieces)qty.merge(length,1,Integer::sum);for(Map.Entry<Integer,Integer> line:qty.entrySet())if(details.length()<12000)details.append(p.code).append(" · ").append(name(p)).append(" · ").append(ShopDimensions.mm(line.getKey())).append(" mm × ").append(line.getValue()).append("\n");}
    else for(TemaCutBatch.Piece d:p.details){String actual=color(p,d.position);if(!actual.isEmpty())colors.add(actual);if(details.length()<12000)details.append(p.code).append(" · ").append(name(p)).append(" · ").append(ShopDimensions.mm(d.length)).append(" mm · ").append(d.position).append("\n");}
   }
   String[] docs=entry.data().getStringArray("archiveDocuments");
   JSONObject data=new JSONObject().put("name",limit(entry.folder.isEmpty()?source:entry.folder,3000)).put("brand",limit(String.join(", ",brands),3000)).put("system",limit(String.join(", ",systems),3000)).put("color",limit(String.join(", ",colors),3000)).put("details",limit(details.toString(),12000)).put("total",tracker.total()).put("source",limit(source,3000)).put("status","Tamamlandı").put("plan",entry.id).put("documents",new JSONArray(docs==null?Collections.emptyList():Arrays.asList(docs)));
   events.put(event("production:"+entry.id,"production",now,data));
  }
  return events;
 }
 private static JSONObject event(String id,String kind,long created,JSONObject data)throws JSONException{return new JSONObject().put("id",id).put("kind",kind).put("created",created).put("data",data);}
}
