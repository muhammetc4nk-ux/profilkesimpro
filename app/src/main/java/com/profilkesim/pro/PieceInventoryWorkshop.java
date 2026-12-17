package com.profilkesim.pro;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class PieceInventoryWorkshop {
 private final MainActivity a;
 private final Runnable back;
 private final SharedPreferences prefs;
 private List<PieceInventory> items=new ArrayList<>();
 private boolean readable=true;
 PieceInventoryWorkshop(MainActivity activity,Runnable back,String account) {
  a=activity;this.back=back;
  String scope=UUID.nameUUIDFromBytes(account.getBytes(StandardCharsets.UTF_8)).toString();
  prefs=a.getSharedPreferences("colored_piece_inventory_v1_"+scope,0);
  try {
   JSONArray data=new JSONArray(prefs.getString("pieces","[]"));
   for(int i=0;i<data.length();i++){
    JSONObject row=data.getJSONObject(i);
    String legacy=UUID.nameUUIDFromBytes(("legacy-"+i+"-"+row.toString()).getBytes(StandardCharsets.UTF_8)).toString();
    items.add(new PieceInventory(row.getString("profile"),row.getString("color"),row.getInt("length"),row.getInt("quantity"),row.optString("id",legacy),row.optBoolean("cut",false),row.optString("brand",""),row.optString("system",""),row.optString("name","")));
   }
  }catch(JSONException|IllegalArgumentException error){readable=false;items.clear();}
 }
 List<PieceInventory> snapshot(){
  if(!readable)throw new IllegalStateException("Renkli parça kayıtları okunamadı.");
  List<PieceInventory> active=new ArrayList<>();for(PieceInventory item:items)if(!item.cut)active.add(item);
  return active;
 }
 boolean consume(List<PaintCutPlan.Reuse> accepted){
  if(!readable)throw new IllegalStateException("Renkli stok kayıtları okunamadı.");
  java.util.Map<String,Integer> used=new java.util.HashMap<>();
  for(PaintCutPlan.Reuse reuse:accepted){
   boolean matches=false;
   for(PieceInventory item:items)if(item.id.equals(reuse.item.id)&&!item.cut&&item.length==reuse.item.length&&item.profile.equals(reuse.item.profile)&&item.color.equals(reuse.item.color)&&item.brand.equals(reuse.item.brand)&&item.system.equals(reuse.item.system)){matches=true;break;}
   if(!matches)throw new IllegalArgumentException("Stok bilgisi değişmiş. Optimizasyonu tekrar başlatın.");
   used.merge(reuse.item.id,1,Integer::sum);
  }
  return save(PieceInventory.consume(items,used));
 }
 private boolean save(List<PieceInventory> next) {
  try{
   JSONArray data=new JSONArray();
   for(PieceInventory item:next)data.put(new JSONObject().put("profile",item.profile).put("color",item.color).put("length",item.length).put("quantity",item.quantity).put("id",item.id).put("cut",item.cut).put("brand",item.brand).put("system",item.system).put("name",item.name));
   if(!prefs.edit().putString("pieces",data.toString()).commit())throw new IllegalStateException();
   items=next;return true;
  }catch(JSONException|IllegalStateException error){toast("Kayıt güncellenemedi. Tekrar deneyin.");return false;}
 }
 private void toast(String text){Toast.makeText(a,text,Toast.LENGTH_LONG).show();}
 private String value(EditText field){return field.getText().toString();}
 void show(){show(false);}
 private void show(boolean cutTab){
  a.page("Elimizdeki Parça Malzemeler");a.pageBack=back;
  if(!readable){a.note("Mevcut kayıtlar okunamadı. Veri kaybını önlemek için değişiklik yapılamıyor.");a.button("Geri dön",back);return;}
  long available=0,cut=0;for(PieceInventory item:items){if(item.cut)cut+=item.quantity;else available+=item.quantity;}
  LinearLayout tabs=new LinearLayout(a);tabs.setOrientation(LinearLayout.HORIZONTAL);a.body.addView(tabs);
  android.widget.Button current=a.button(tabs,"Mevcut ("+available+")",()->show(false));
  android.widget.Button archive=a.button(tabs,"Kesilen ("+cut+")",()->show(true));
  for(android.widget.Button button:new android.widget.Button[]{current,archive}){
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,a.dp(58),1f);lp.setMargins(a.dp(3),a.dp(4),a.dp(3),a.dp(4));button.setLayoutParams(lp);
  }
  current.setEnabled(cutTab);archive.setEnabled(!cutTab);
  a.note(cutTab?"Kesilen parçalar arşivi. Bunlar optimizasyonda tekrar önerilmez.":"Mevcut parçalar. Kullanılan adedi Kesildi olarak işaretleyin; kalan adet burada kalır.");
  if(!cutTab)a.button("+ Parça malzeme ekle",()->edit(null));
  EditText search=a.input("Profil adı veya renk ile ara","");
  search.setSingleLine(true);
  TextView summary=a.planLabel(a.body,"",15,0xffdff5ff);
  LinearLayout list=new LinearLayout(a);list.setOrientation(LinearLayout.VERTICAL);a.body.addView(list);
  render(list,summary,"",cutTab);
  search.addTextChangedListener(new TextWatcher(){
   @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   @Override public void onTextChanged(CharSequence s,int start,int before,int count){render(list,summary,s.toString(),cutTab);}
   @Override public void afterTextChanged(Editable s){}
  });
  a.button("Geri dön",back);
 }
 private void render(LinearLayout list,TextView summary,String query,boolean cutTab){
  list.removeAllViews();long quantity=0;int count=0;
  String term=query.trim().toLowerCase(new Locale("tr","TR"));
  for(PieceInventory item:items){
   if(item.cut!=cutTab)continue;
   if(!term.isEmpty()&&!(item.profile+" "+item.color+" "+item.brand+" "+item.system+" "+item.name).toLowerCase(new Locale("tr","TR")).contains(term))continue;
   count++;quantity+=item.quantity;
   LinearLayout card=a.planCard(list,0xff14243b,0xff26455e,0xff578c9e);
   a.planLabel(card,item.profile+" · "+item.name,18,0xffe0f5ff);
   a.planLabel(card,item.system.isEmpty()?"Sistem doğrulanmalı · Otomatik önerilmez":item.brand+" · "+item.system,14,0xffdff5ff);
   a.planLabel(card,"Renk: "+item.color,15,0xfff7d7a1);
   a.planLabel(card,ShopDimensions.mm(item.length)+" mm · "+item.quantity+" adet",17,0xff85e6b8);
   if(cutTab){
    a.planLabel(card,"KESİLDİ · Arşiv",14,0xfff7b4a5);
    a.button(card,"Yanlış işaretlendi · Geri al",()->restore(item));
   }else{
    a.button(card,"Kesildi olarak işaretle",()->{if(item.quantity==1)markCut(item,1);else chooseCutQuantity(item);});
    a.button(card,"Düzenle",()->edit(item));
   }
   a.button(card,cutTab?"Arşiv kaydını sil":"Stok kaydını sil",()->new AlertDialog.Builder(a)
    .setTitle("Parça kaydını sil")
    .setMessage(item.profile+" · "+item.color+" · "+ShopDimensions.mm(item.length)+" mm × "+item.quantity+" adet silinsin mi?")
    .setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(d,w)->{
     List<PieceInventory> next=new ArrayList<>(items);next.remove(item);
     if(save(next))show(cutTab);
    }).show());
  }
  summary.setText(count+" kayıt · "+quantity+(cutTab?" kesilen adet":" mevcut adet"));
  if(count==0)a.planLabel(list,term.isEmpty()?(cutTab?"Henüz kesilen parça yok.":"Mevcut parça yok."):"Aramanıza uyan parça bulunamadı.",14,0xffc9e6f3);
 }
 private void markCut(PieceInventory item,int amount){
  try{
   if(save(PieceInventory.consume(items,java.util.Collections.singletonMap(item.id,amount)))){
    toast(amount+" adet Kesilen parçalar bölümüne taşındı.");show(false);
   }
  }catch(IllegalArgumentException error){toast(error.getMessage());}
 }
 private void chooseCutQuantity(PieceInventory item){
  EditText amount=new EditText(a);amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);amount.setText("1");
  amount.setSelectAllOnFocus(true);
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Kaç adet kesildi?")
   .setMessage(item.profile+" · "+item.color+" · "+ShopDimensions.mm(item.length)+" mm · Mevcut: "+item.quantity+" adet")
   .setView(amount).setNegativeButton("Vazgeç",null)
   .setNeutralButton("Tümü", (d,w)-> markCut(item,item.quantity))
   .setPositiveButton("İşaretle",null).create();
  dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   try{int n=Integer.parseInt(value(amount).trim());if(n<1||n>item.quantity)throw new NumberFormatException();dialog.dismiss();markCut(item,n);}
   catch(NumberFormatException error){amount.setError("1 ile "+item.quantity+" arasında adet girin.");}
  }));
  dialog.show();
 }
 private void restore(PieceInventory item){
  new AlertDialog.Builder(a).setTitle("Kesildi işaretini geri al?")
   .setMessage("Yalnızca yanlışlıkla işaretlenen, fiziksel olarak hâlâ mevcut "+item.quantity+" adet parçayı stok listesine döndürün. Tekrar önerilebilir.")
   .setNegativeButton("Vazgeç",null).setPositiveButton("Mevcut stoğa geri al",(d,w)->{
    try{if(save(PieceInventory.restore(items,item.id))){toast("Parçalar mevcut stoğa geri alındı.");show(true);}}
    catch(IllegalArgumentException error){toast(error.getMessage());}
   }).show();
 }
 private void edit(PieceInventory old){
  a.page(old==null?"Parça malzeme ekle":"Parça malzemeyi düzenle");a.pageBack=this::show;
  EditText brand=a.input("Marka",old==null?"":old.brand);
  EditText system=a.input("Sistem (eşikli / eşiksiz)",old==null?"":old.system);
  EditText profile=a.input("Profil kodu",old==null?"":old.profile);profile.setSingleLine(true);
  EditText name=a.input("Profil adı",old==null?"":old.name);
  a.button("Geçmişten profil seç",()->PaintProfileHistory.choose(a,brand,system,profile,name));
  EditText color=a.input("Renk adı / RAL / özel renk kodu",old==null?"":old.color);color.setSingleLine(true);
  EditText length=a.input("Parça boyu (mm)",old==null?"":ShopDimensions.mm(old.length));
  length.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  EditText quantity=a.input("Mevcut adet",old==null?"1":String.valueOf(old.quantity));
  quantity.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  a.button("Kaydet",()->{
   try{
    PieceInventory item=PieceInventory.parse(value(profile),value(color),value(length),value(quantity));
    List<PieceInventory> next=new ArrayList<>(items);
    PieceInventory typed=new PieceInventory(item.profile,item.color,item.length,item.quantity,old==null?item.id:old.id,false,PaintCutPlan.required(value(brand),"Marka"),PaintCutPlan.required(value(system),"Sistem"),value(name).trim());
    if(old==null)next.add(typed);else next.set(next.indexOf(old),typed);
    if(save(next))show();
   }catch(IllegalArgumentException error){toast(error.getMessage());}
  });
  a.button("Vazgeç",this::show);
 }
}
