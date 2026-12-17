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
    items.add(new PieceInventory(row.getString("profile"),row.getString("color"),row.getInt("length"),row.getInt("quantity"),row.optString("id",legacy),row.optBoolean("cut",false)));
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
   for(PieceInventory item:items)if(item.id.equals(reuse.item.id)&&!item.cut&&item.length==reuse.item.length&&item.profile.equals(reuse.item.profile)&&item.color.equals(reuse.item.color)){matches=true;break;}
   if(!matches)throw new IllegalArgumentException("Stok bilgisi değişmiş. Optimizasyonu tekrar başlatın.");
   used.merge(reuse.item.id,1,Integer::sum);
  }
  return save(PieceInventory.consume(items,used));
 }
 private boolean save(List<PieceInventory> next) {
  try{
   JSONArray data=new JSONArray();
   for(PieceInventory item:next)data.put(new JSONObject().put("profile",item.profile).put("color",item.color).put("length",item.length).put("quantity",item.quantity).put("id",item.id).put("cut",item.cut));
   if(!prefs.edit().putString("pieces",data.toString()).commit())throw new IllegalStateException();
   items=next;return true;
  }catch(JSONException|IllegalStateException error){toast("Kayıt güncellenemedi. Tekrar deneyin.");return false;}
 }
 private void toast(String text){Toast.makeText(a,text,Toast.LENGTH_LONG).show();}
 private String value(EditText field){return field.getText().toString();}
 void show(){
  a.page("Elimizdeki Parça Malzemeler");a.pageBack=back;
  a.note("Boyanmış veya renkli hazır profil parçalarını kaydedin. Boyaya hazırlıktaki ham stoktan ayrı tutulur; firesiz eşleşmeler onayınızla kullanılır. Kullanılan adetler Kesildi olarak tutulur ve tekrar önerilmez. Kayıtlar bu cihazda hesabınıza özel saklanır.");
  if(!readable){a.note("Mevcut kayıtlar okunamadı. Veri kaybını önlemek için değişiklik yapılamıyor.");a.button("Geri dön",back);return;}
  a.button("+ Parça malzeme ekle",()->edit(null));
  EditText search=a.input("Profil adı veya renk ile ara","");
  search.setSingleLine(true);
  TextView summary=a.planLabel(a.body,"",15,0xffdff5ff);
  LinearLayout list=new LinearLayout(a);list.setOrientation(LinearLayout.VERTICAL);a.body.addView(list);
  render(list,summary,"");
  search.addTextChangedListener(new TextWatcher(){
   @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   @Override public void onTextChanged(CharSequence s,int start,int before,int count){render(list,summary,s.toString());}
   @Override public void afterTextChanged(Editable s){}
  });
  a.button("Geri dön",back);
 }
 private void render(LinearLayout list,TextView summary,String query){
  list.removeAllViews();long quantity=0,cutQuantity=0;int count=0;
  String term=query.trim().toLowerCase(new Locale("tr","TR"));
  for(PieceInventory item:items){
   if(!term.isEmpty()&&!(item.profile+" "+item.color).toLowerCase(new Locale("tr","TR")).contains(term))continue;
   count++;if(item.cut)cutQuantity+=item.quantity;else quantity+=item.quantity;
   LinearLayout card=a.planCard(list,0xff14243b,0xff26455e,0xff578c9e);
   a.planLabel(card,item.profile,18,0xffe0f5ff);
   a.planLabel(card,"Renk: "+item.color,15,0xfff7d7a1);
   a.planLabel(card,ShopDimensions.mm(item.length)+" mm × "+item.quantity+" adet",17,0xff85e6b8);
   a.planLabel(card,item.cut?"KESİLDİ · Kullanıldı, tekrar önerilmez":"MEVCUT · Kullanılabilir",15,item.cut?0xfff7b4a5:0xff85e6b8);
   if(!item.cut)a.button(card,"Düzenle",()->edit(item));
   a.button(card,"Sil",()->new AlertDialog.Builder(a)
    .setTitle("Parça kaydını sil")
    .setMessage(item.profile+" · "+item.color+" · "+ShopDimensions.mm(item.length)+" mm × "+item.quantity+" adet silinsin mi?")
    .setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(d,w)->{
     List<PieceInventory> next=new ArrayList<>(items);next.remove(item);
     if(save(next))show();
    }).show());
  }
  summary.setText(count+" kayıt · "+quantity+" mevcut adet · "+cutQuantity+" kesildi");
  if(count==0)a.planLabel(list,items.isEmpty()?"Henüz parça malzeme eklenmedi.":"Aramanıza uyan parça bulunamadı.",14,0xffc9e6f3);
 }
 private void edit(PieceInventory old){
  a.page(old==null?"Parça malzeme ekle":"Parça malzemeyi düzenle");a.pageBack=this::show;
  EditText profile=a.input("Profil adı / kodu",old==null?"":old.profile);profile.setSingleLine(true);
  EditText color=a.input("Renk adı / RAL / özel renk kodu",old==null?"":old.color);color.setSingleLine(true);
  EditText length=a.input("Parça boyu (mm)",old==null?"":ShopDimensions.mm(old.length));
  length.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  EditText quantity=a.input("Mevcut adet",old==null?"1":String.valueOf(old.quantity));
  quantity.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  a.button("Kaydet",()->{
   try{
    PieceInventory item=PieceInventory.parse(value(profile),value(color),value(length),value(quantity));
    List<PieceInventory> next=new ArrayList<>(items);
    if(old==null)next.add(item);else next.set(next.indexOf(old),new PieceInventory(item.profile,item.color,item.length,item.quantity,old.id,false));
    if(save(next))show();
   }catch(IllegalArgumentException error){toast(error.getMessage());}
  });
  a.button("Vazgeç",this::show);
 }
}
