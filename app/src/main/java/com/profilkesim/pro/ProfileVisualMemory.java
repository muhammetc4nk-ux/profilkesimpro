package com.profilkesim.pro;

import android.graphics.*;
import android.util.Base64;
import org.json.*;
import java.util.*;

/** Account-local, explicitly confirmed visual examples. Never assigns a stock code automatically. */
final class ProfileVisualMemory {
 private static final int GRID=12, SIDE=96, MAX=160;
 private static final String KEY="confirmed_profile_visual_examples_v1";
 private ProfileVisualMemory(){}
 static Bitmap center(Bitmap image,int side){
  int w=image.getWidth(),h=image.getHeight(),size=Math.max(1,Math.round(Math.min(w,h)*.86f));
  Bitmap crop=Bitmap.createBitmap(image,(w-size)/2,(h-size)/2,size,size);
  Bitmap scaled=Bitmap.createScaledBitmap(crop,side,side,true);
  if(crop!=image&&crop!=scaled)crop.recycle();
  return scaled;
 }
 static byte[] descriptor(Bitmap image){
  if(image==null)return null;
  Bitmap small=center(image,SIDE);
  int[] px=new int[SIDE*SIDE];small.getPixels(px,0,SIDE,0,0,SIDE,SIDE);if(small!=image)small.recycle();
  int[] gray=new int[px.length];for(int i=0;i<px.length;i++)gray[i]=(Color.red(px[i])*77+Color.green(px[i])*150+Color.blue(px[i])*29)>>8;
  double[] bins=new double[GRID*GRID];double total=0;
  for(int y=1;y<SIDE-1;y++)for(int x=1;x<SIDE-1;x++){int j=y*SIDE+x;int g=Math.abs(gray[j+1]-gray[j-1])+Math.abs(gray[j+SIDE]-gray[j-SIDE]);bins[y*GRID/SIDE*GRID+x*GRID/SIDE]+=Math.min(120,g);total+=Math.min(120,g);}
  if(total<3500)return null;
  double avg=total/bins.length;byte[] result=new byte[bins.length];
  for(int i=0;i<bins.length;i++)result[i]=(byte)Math.min(255,Math.round(bins[i]*65/avg));
  return result;
 }
 private static String identity(String[] row){return PaintCutPlan.key(row[0])+"|"+PaintCutPlan.key(row[1])+"|"+PaintCutPlan.key(row[2]);}
 private static int similarity(byte[] a,byte[] b){
  if(a==null||b==null||a.length!=GRID*GRID||b.length!=a.length)return 0;
  double best=1;for(int rotation=0;rotation<4;rotation++){
   double diff=0,mass=0;for(int y=0;y<GRID;y++)for(int x=0;x<GRID;x++){
    int u=x,v=y;for(int i=0;i<rotation;i++){int z=u;u=GRID-1-v;v=z;}
    int first=a[y*GRID+x]&255,second=b[v*GRID+u]&255;diff+=Math.abs(first-second);mass+=first+second;
   }if(mass>0)best=Math.min(best,diff/mass);
  }return (int)Math.round((1-best)*100);
 }
 static Map<String,Integer> compare(MainActivity a,byte[] sample){
  Map<String,Integer> scores=new HashMap<>();if(sample==null)return scores;
  try{JSONArray arr=new JSONArray(PaintProfileHistory.prefs(a).getString(KEY,"[]"));for(int i=0;i<arr.length();i++){
   JSONObject o=arr.optJSONObject(i);if(o==null)continue;try{int n=similarity(sample,Base64.decode(o.getString("d"),Base64.DEFAULT));String k=o.getString("k");if(n>=72)scores.put(k,Math.max(n,scores.containsKey(k)?scores.get(k):0));}catch(Exception ignored){}
  }}catch(Exception ignored){}return scores;
 }
 static int score(Map<String,Integer> scores,String[] row){Integer i=scores.get(identity(row));return i==null?0:i;}
 static void remember(MainActivity a,String[] row,byte[] sample){
  if(sample==null||ProfileIdentity.unknown(row[2]))return;
  try{JSONArray old=new JSONArray(PaintProfileHistory.prefs(a).getString(KEY,"[]"));JSONArray next=new JSONArray();int same=0;String k=identity(row);List<JSONObject> keep=new ArrayList<>();
   for(int i=old.length()-1;i>=0;i--){JSONObject o=old.optJSONObject(i);if(o==null)continue;if(k.equals(o.optString("k"))&&++same>4)continue;keep.add(o);if(keep.size()>=MAX-1)break;}
   Collections.reverse(keep);for(JSONObject o:keep)next.put(o);
   next.put(new JSONObject().put("k",k).put("d",Base64.encodeToString(sample,Base64.NO_WRAP)));
   PaintProfileHistory.prefs(a).edit().putString(KEY,next.toString()).apply();
  }catch(Exception ignored){}
 }
}
