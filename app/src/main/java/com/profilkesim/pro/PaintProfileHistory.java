package com.profilkesim.pro;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.*;
import android.text.*;
import org.json.*;
import java.util.*;
final class PaintProfileHistory {
 static SharedPreferences prefs(MainActivity a){
  String account=a.historyAccount();
  String scope=UUID.nameUUIDFromBytes((account==null?"local":account).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
  return a.getSharedPreferences("paint_preparation_v1_"+scope,0);
 }
 static void add(Map<String,String[]> map,String brand,String system,String code,String name){
  if(brand.trim().isEmpty()||system.trim().isEmpty()||code.trim().isEmpty())return;
  String key=PaintCutPlan.key(brand)+"|"+PaintCutPlan.key(system)+"|"+PaintCutPlan.key(code);
  map.remove(key);map.put(key,new String[]{brand,system,code,name});
 }
 static List<String[]> load(MainActivity a){
  SharedPreferences p=prefs(a);Map<String,String[]> map=new LinkedHashMap<>();
  try{JSONArray arr=new JSONArray(p.getString("profile_history","[]"));for(int i=0;i<arr.length();i++){JSONArray r=arr.getJSONArray(i);add(map,r.getString(0),r.getString(1),r.getString(2),r.getString(3));}}catch(JSONException ignored){}
  try{JSONArray arr=new JSONArray(p.getString("orders","[]"));for(int i=0;i<arr.length();i++){JSONObject o=arr.getJSONObject(i);JSONArray rows=o.getJSONArray("rows");for(int j=0;j<rows.length();j++){JSONObject r=rows.getJSONObject(j);add(map,o.getString("brand"),o.getString("system"),r.getString("code"),r.optString("name",""));}}}catch(JSONException ignored){}
  return new ArrayList<>(map.values());
 }
 static void remember(MainActivity a){List<String[]> all=load(a);JSONArray rows=new JSONArray();for(int i=Math.max(0,all.size()-2000);i<all.size();i++){JSONArray row=new JSONArray();for(String s:all.get(i))row.put(s);rows.put(row);}prefs(a).edit().putString("profile_history",rows.toString()).apply();}
 static void choose(MainActivity a,EditText brand,EditText system,EditText code,EditText name){
  List<String[]> all=load(a);Collections.reverse(all);
  if(all.isEmpty()){new AlertDialog.Builder(a).setMessage("Henüz profil geçmişi yok. Bilgileri elle girebilirsiniz.").setPositiveButton("Tamam",null).show();return;}
  LinearLayout panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);
  EditText search=new EditText(a);search.setHint("Kod, isim, marka veya sistem");search.setSingleLine(true);panel.addView(search);
  ListView list=new ListView(a);panel.addView(list,new LinearLayout.LayoutParams(-1,a.dp(320)));
  ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_list_item_1,new ArrayList<String>());list.setAdapter(adapter);
  List<String[]> visible=new ArrayList<>();
  Runnable filter=()->{visible.clear();adapter.setNotifyOnChange(false);adapter.clear();String term=PaintCutPlan.key(search.getText().toString());for(String[] r:all){String label=r[2]+" · "+r[3]+"\n"+r[0]+" · "+r[1];if(PaintCutPlan.key(label).contains(term)){visible.add(r);adapter.add(label);}}adapter.notifyDataSetChanged();};
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Geçmişten profil seç").setView(panel).setNegativeButton("Vazgeç",null).create();
  list.setOnItemClickListener((parent,v,index,id)->{String[] r=visible.get(index);brand.setText(r[0]);system.setText(r[1]);code.setText(r[2]);name.setText(r[3]);dialog.dismiss();});
  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int after){}public void onTextChanged(CharSequence s,int st,int before,int c){filter.run();}public void afterTextChanged(Editable e){}});
  filter.run();dialog.show();
 }
}
