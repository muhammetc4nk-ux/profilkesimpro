package com.profilkesim.pro;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import org.json.JSONException;
import org.json.JSONObject;

final class SlideDrafts {
 private static final String LAST="latest";
 private static final String[] TEXT={"name","width","height","innerWidth","innerHeight","jointDeduction","workshopCatalogue"};
 private final SharedPreferences prefs;

 SlideDrafts(Context context){prefs=context.getSharedPreferences("slide-drafts",Context.MODE_PRIVATE);}

 private static boolean valid(String id){return id!=null&&id.matches("[0-9a-f-]{36}");}

 String latest(){return prefs.getString(LAST,"");}

 Bundle read(String id) {
  if(!valid(id))return null;
  String raw=prefs.getString("draft."+id,null);
  if(raw==null)return null;
  try {
   JSONObject persisted=new JSONObject(raw);
   Bundle draft=new Bundle();
   for(String key:TEXT)draft.putString(key,persisted.optString(key));
   draft.putInt("panelCount",persisted.optInt("panelCount",3));
   draft.putInt("color",persisted.optInt("color",0));
   draft.putBoolean("stackLeft",persisted.optBoolean("stackLeft"));
   return draft;
  }catch(JSONException error){return null;}
 }

 void save(String id,Bundle draft){
  if(!valid(id))return;
  try {
   JSONObject stored=new JSONObject();
   for(String key:TEXT)stored.put(key,draft.getString(key,""));
   stored.put("panelCount",draft.getInt("panelCount",3)).put("color",draft.getInt("color"))
    .put("stackLeft",draft.getBoolean("stackLeft"));
   prefs.edit().putString("draft."+id,stored.toString()).putString(LAST,id).apply();
  }catch(JSONException error){android.util.Log.w("ProfilX","Sürme taslağı kaydedilemedi.",error);}
 }

 void saveScan(String id,DrawingDimensions result) {
  if(!valid(id)||result==null||result.width<=0&&result.height<=0)return;
  prefs.edit().putString("scan."+id,result.width+":"+result.height).apply();
 }

 DrawingDimensions scan(String id) {
  if(!valid(id))return null;
  String[] parts=prefs.getString("scan."+id,"").split(":");
  if(parts.length!=2)return null;
  try {return new DrawingDimensions(Integer.parseInt(parts[0]),Integer.parseInt(parts[1]));}
  catch(NumberFormatException error){return null;}
 }

 void clearScan(String id){if(valid(id))prefs.edit().remove("scan."+id).apply();}
}
