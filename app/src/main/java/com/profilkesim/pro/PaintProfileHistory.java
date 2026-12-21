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

 static void chooseStock(MainActivity a,EditText brand,EditText system,EditText code,EditText name,android.net.Uri photo){chooseStock(a,brand,system,code,name,photo,null,"");}
 static void chooseVideo(MainActivity a,EditText brand,EditText system,EditText code,EditText name,android.graphics.Bitmap frame,String evidence){chooseStock(a,brand,system,code,name,null,frame,evidence);}
 private static void chooseStock(MainActivity a,EditText brand,EditText system,EditText code,EditText name,android.net.Uri photo,android.graphics.Bitmap frame,String evidence){
  List<String[]> all=new ArrayList<>();
  for(String[] r:load(a))if(!ProfileIdentity.unknown(r[2]))all.add(new String[]{r[0],r[1],r[2],r[3],"Tarama geçmişi",""});
  CompanyStockSync.Session session=a.companyStock().current();
  if(session!=null){
   JSONArray arr=session.doc.optJSONArray("pieces");
   if(arr!=null)for(int i=0;i<arr.length();i++){JSONObject r=arr.optJSONObject(i);if(r==null)continue;String c=r.optString("profile");if(!ProfileIdentity.unknown(c)&&!r.optString("brand").isEmpty()&&!r.optString("system").isEmpty())all.add(new String[]{r.optString("brand"),r.optString("system"),c,r.optString("name"),"Firma stok hafızası",""});}
  }
  for(TemaCatalog.Series series:TemaCatalog.Series.values()){
   String b="",sys="";
   switch(series.name()){
    case "ASAS_RW60":b="ASAŞ";sys="RW60";break;
    case "ASAS_ALDOKS":b="ASAŞ";sys="Düz Aldoks";break;
    case "SARAY_C60":b="Saray";sys="C60";break;
    case "SARAY_ALDOKS":b="Saray";sys="Aldoks";break;
    case "ASISTAL_C60":b="Asistal";sys="C60";break;
    case "ASISTAL_AL45":b="Asistal";sys="AL45";break;
    case "C60":b="Tema";sys="C60";break;
    case "ALDOKS":b="Tema";sys="Aldoks";break;
    case "ASAS_RST116":b="ASAŞ / Rescara";sys="RST116";break;
    case "ASAS_RWT55":b="ASAŞ / Rescara";sys="RWT55";break;
    case "ASAS_RWT64":b="ASAŞ / Rescara";sys="RWT64";break;
    default:continue;
   }
   for(TemaCatalog.Profile[] collection:new TemaCatalog.Profile[][]{series.frames,series.mullions,series.sashes,series.beads})
    for(TemaCatalog.Profile r:collection)if(r.code.matches(".*[0-9].*"))all.add(new String[]{b,sys,r.code,r.name,"Uygulama kataloğu",r.image==0?"":String.valueOf(r.image)});
  }
  for(OptimizationCatalog.Entry r:OptimizationCatalog.entries()){
   for(String sys:r.system.split(" / "))all.add(new String[]{"ASAŞ / Rescara",sys,r.code,r.name,"Kesit kataloğu",r.file});
  }
  for(TamBalkon.Profile r:TamBalkon.PROFILES)if(!r.code.isEmpty())all.add(new String[]{"Albert Genau","Vertiflex Clean Twin",r.code,r.name,"Tam Balkon kataloğu",""});
  Map<String,String[]> unique=new LinkedHashMap<>();
  for(String[] r:all){String k=PaintCutPlan.key(r[0])+"|"+PaintCutPlan.key(r[1])+"|"+PaintCutPlan.key(r[2])+"|"+PaintCutPlan.key(r[3]);String[] old=unique.get(k);if(old==null||old[5].isEmpty()&&!r[5].isEmpty())unique.put(k,r);}
  all=new ArrayList<>(unique.values());
  final List<String[]> rows=all;
  final byte[] visualExample=ProfileVisualMemory.descriptor(frame);
  final Map<String,Integer> visualMatches=ProfileVisualMemory.compare(a,visualExample);
  LinearLayout panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);
  if(photo!=null||frame!=null){
   ImageView picture=new ImageView(a);picture.setAdjustViewBounds(true);picture.setScaleType(ImageView.ScaleType.FIT_CENTER);if(frame!=null)picture.setImageBitmap(frame);else picture.setImageURI(photo);panel.addView(picture,new LinearLayout.LayoutParams(-1,a.dp(130)));
  }
  TextView explanation=new TextView(a);explanation.setText(frame!=null?"Video yazıları ve daha önce doğrulanan benzer kesitler adayları sıralar. Profili fiziksel olarak doğrulayın.":photo==null?"İsim, kod, marka veya sistemle ara. Benzer isimler kesin eşleşme değildir.":"Fotoğrafı katalog kesitiyle karşılaştırın. Üzerindeki yazı okunursa adaylar üste çıkar; yazısız kesit otomatik tanınmaz.");panel.addView(explanation);
  EditText search=new EditText(a);search.setHint("Profil adı / kod / marka / sistem");search.setSingleLine(true);search.setText(frame==null?name.getText().toString():"");panel.addView(search);
  ListView list=new ListView(a);panel.addView(list,new LinearLayout.LayoutParams(-1,a.dp(260)));
  ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_list_item_1,new ArrayList<String>());list.setAdapter(adapter);
  List<String[]> visible=new ArrayList<>();final String[] ocr={ProfileIdentity.normalized(evidence).replace(" ","")};
  Runnable filter=()->{
   visible.clear();adapter.setNotifyOnChange(false);adapter.clear();
   String term=ProfileIdentity.normalized(search.getText().toString()), b=PaintCutPlan.key(brand.getText().toString()), sy=PaintCutPlan.key(system.getText().toString());
   List<String[]> sorted=new ArrayList<>(rows);
   sorted.sort(Comparator.comparingInt((String[] r)->score(r,term,b,sy,ocr[0],ProfileVisualMemory.score(visualMatches,r))).reversed());
   for(String[] r:sorted){int rank=score(r,term,b,sy,ocr[0],ProfileVisualMemory.score(visualMatches,r));if(!term.isEmpty()&&rank<1)continue;if(visible.size()>=150)break;visible.add(r);adapter.add(r[2]+" · "+r[3]+"\n"+r[0]+" · "+r[1]+" · "+r[4]+(ProfileVisualMemory.score(visualMatches,r)>0?" · Benzer kayıtlı kesit":""));}
   adapter.notifyDataSetChanged();
  };
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Profil eşleştirme").setView(panel).setNegativeButton("Kod bilinmiyor",null).create();
  list.setOnItemClickListener((parent,v,index,id)->{
   String[] r=visible.get(index);LinearLayout confirm=new LinearLayout(a);confirm.setOrientation(LinearLayout.VERTICAL);
   TextView desc=new TextView(a);desc.setText(r[2]+" · "+r[3]+"\n"+r[0]+" · "+r[1]+"\nKesitin ve sistemin aynı olduğunu fiziksel olarak kontrol edin. Eşikli ve eşiksiz birbirinden farklıdır.");confirm.addView(desc);
   if(!r[5].isEmpty()){
    ImageView preview=new ImageView(a);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
    try{if(r[5].matches("[0-9]+"))preview.setImageResource(Integer.parseInt(r[5]));else try(java.io.InputStream in=a.getAssets().open(r[5])){preview.setImageBitmap(android.graphics.BitmapFactory.decodeStream(in));}confirm.addView(preview,new LinearLayout.LayoutParams(-1,a.dp(130)));}catch(Exception ignored){}
   }
   if(photo!=null||frame!=null){ImageView actual=new ImageView(a);actual.setScaleType(ImageView.ScaleType.FIT_CENTER);if(frame!=null)actual.setImageBitmap(frame);else actual.setImageURI(photo);confirm.addView(actual,new LinearLayout.LayoutParams(-1,a.dp(130)));}
   CheckBox learn=new CheckBox(a);learn.setText("Kesit net ve önden çekildi; benzer taramalar için hatırla");if(visualExample!=null)confirm.addView(learn);
   new AlertDialog.Builder(a).setTitle("Profil kodunu doğrula").setView(confirm).setNegativeButton("Geri",null).setPositiveButton("Doğruladım",(d,w)->{brand.setText(r[0]);system.setText(r[1]);code.setText(r[2]);if(frame!=null||name.getText().toString().trim().isEmpty())name.setText(r[3]);if(learn.isChecked())ProfileVisualMemory.remember(a,r,visualExample);dialog.dismiss();}).show();
  });
  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int after){}public void onTextChanged(CharSequence s,int st,int before,int c){filter.run();}public void afterTextChanged(Editable e){}});
  filter.run();dialog.show();
  if(photo!=null)try{
   com.google.mlkit.vision.text.TextRecognizer reader=com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS);
   reader.process(com.google.mlkit.vision.common.InputImage.fromFilePath(a,photo)).addOnSuccessListener(result->{ocr[0]=ProfileIdentity.normalized(result.getText()).replace(" ","");if(dialog.isShowing()){explanation.setText("Fotoğraf yazısı tarandı. Adayı fiziksel kesitle doğrulayın; otomatik kod ataması yapılmaz.");filter.run();}}).addOnCompleteListener(result->reader.close());
  }catch(Exception ignored){}
 }
 private static int score(String[] r,String term,String brand,String system,String ocr,int visual){
  String label=ProfileIdentity.normalized(r[0]+" "+r[1]+" "+r[2]+" "+r[3]);
  String code=ProfileIdentity.normalized(r[2]).replace(" ","");
  boolean photo=!ocr.isEmpty()&&code.length()>=4&&ocr.contains(code);
  int match=term.isEmpty()?1:label.contains(term)?100:ProfileIdentity.nameScore(term,r[3]);
  if(photo)match+=500;
  if(match<=0)return 0;
  if(visual>0)match+=visual+40;
  if(!brand.isEmpty()&&PaintCutPlan.key(r[0]).equals(brand))match+=30;
  if(!system.isEmpty()&&PaintCutPlan.key(r[1]).equals(system))match+=50;
  return match;
 }

}
