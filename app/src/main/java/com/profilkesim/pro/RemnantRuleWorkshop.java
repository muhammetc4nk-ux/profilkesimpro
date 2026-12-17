package com.profilkesim.pro;
import android.app.AlertDialog;
import android.widget.*;
import org.json.JSONObject;
import java.util.*;
/** Company-scoped rule editor. Every mutation is revision checked by CompanyStockSync. */
final class RemnantRuleWorkshop {
 private final MainActivity a;
 private final String account;
 private final Runnable back;
 private CompanyStockSync.Session session;
 RemnantRuleWorkshop(MainActivity a,Runnable back){this.a=a;this.back=back;account=a.historyAccount();}
 void open(){
  a.page("Profil bazlı kalan parça sınırları");a.pageBack=back;a.note("Firma kuralları yükleniyor…");LinearLayout target=a.body;
  a.companyStock().load(account,s->{if(a.body==target){session=s;show();}},error->{if(a.body==target){a.note(error);a.button("Tekrar dene",this::open);a.button("Geri dön",back);}});
 }
 private JSONObject rules(){JSONObject r=session.doc.optJSONObject("minimums");return r==null?new JSONObject():r;}
 private void show(){
  a.page("Profil bazlı kalan parça sınırları");a.pageBack=back;
  a.note("Firma: "+session.name+" · Her profil için eşik ayrı. Gerçek kalan boy eşik altında ise etiket numarası oluşturulmaz.");
  a.button("Varsayılan sınır: "+ShopDimensions.mm(RemnantRules.defaultMinimum(rules()))+" mm",()->editValue(RemnantRules.DEFAULT));
  a.button("+ Profile özel minimum boy ekle",()->editProfile("","","",""));
  List<String> keys=new ArrayList<>();Iterator<String> iterator=rules().keys();while(iterator.hasNext()){String key=iterator.next();if(!RemnantRules.DEFAULT.equals(key))keys.add(key);}Collections.sort(keys);
  for(String key:keys){
   LinearLayout card=a.planCard(a.body,0xff14243b,0xff26455e,0xff578c9e);
   a.planLabel(card,RemnantRules.label(key),16,0xffdff5ff);
   a.planLabel(card,"En az "+ShopDimensions.mm(rules().optInt(key))+" mm",18,0xff85e6b8);
   a.button(card,"Düzenle",()->editValue(key));
   a.button(card,"Özel kuralı kaldır",()->new AlertDialog.Builder(a).setTitle("Özel sınır kaldırılsın mı?").setMessage("Varsayılan firma sınırı kullanılacak. Mevcut parça etiketleri değişmez.").setNegativeButton("Vazgeç",null).setPositiveButton("Kaldır",(d,w)->save(key,null,this::show)).show());
  }
  a.button("Geri dön",back);
 }
 void forPlan(MainActivity.ProfileCutPlan plan){
  a.page("Profilin kalan parça sınırı");a.pageBack=back;a.note("Firma kuralı yükleniyor…");LinearLayout target=a.body;
  a.companyStock().load(account,s->{if(a.body==target){session=s;editProfile(plan.stockBrand,plan.stockSystem,ProfileIdentity.input(plan.code),plan.stockName.isEmpty()?plan.name:plan.stockName);}},error->{if(a.body==target){a.note(error);a.button("Geri dön",back);}});
 }
 private void editProfile(String b,String sy,String co,String n){
  a.page("Profile özel minimum boy");a.pageBack=back;
  a.note("Marka ve sistem ayrı tutulur; eşikli ve eşiksiz aynı kurala bağlanmaz. Kod bilinmiyorsa tam profil adı ile ayrı kural kaydedilebilir.");
  EditText name=a.input("Profil adı",n),brand=a.input("Marka",b),system=a.input("Sistem",sy),code=a.input("Profil kodu (bilinmiyorsa boş)",co);
  a.button("Katalog / geçmiş / firma stoğundan profil seç",()->PaintProfileHistory.chooseStock(a,brand,system,code,name,null));
  EditText limit=a.input("Minimum kalan boy (mm)",ShopDimensions.mm(RemnantRules.minimum(rules(),b,sy,co,n)));
  limit.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  a.button("Eşiği kaydet",()->{
   try{
    String key=RemnantRules.key(brand.getText().toString(),system.getText().toString(),code.getText().toString(),name.getText().toString());
    if(key.isEmpty())throw new IllegalArgumentException("Marka, sistem ve kod veya profil adı gereklidir.");
    int minimum=read(limit);save(key,minimum,back);
   }catch(IllegalArgumentException e){a.companyStock().error(e.getMessage());}
  });a.button("Vazgeç",back);
 }
 private int read(EditText field){int value=ShopDimensions.tenths(field.getText().toString(),"Minimum boy");if(value<=0||value>1000000)throw new IllegalArgumentException("Minimum boy 0'dan büyük ve 100.000 mm veya daha az olmalı.");return value;}
 private void editValue(String key){
  EditText field=new EditText(a);field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);field.setText(ShopDimensions.mm(rules().optInt(key,RemnantRules.defaultMinimum(rules()))));
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle(RemnantRules.label(key)).setMessage("Minimum kalan boy (mm)").setView(field).setNegativeButton("Vazgeç",null).setPositiveButton("Kaydet",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{int value=read(field);dialog.dismiss();save(key,value,this::show);}catch(IllegalArgumentException e){field.setError(e.getMessage());}}));dialog.show();
 }
 private void save(String key,Integer value,Runnable success){
  try{
   JSONObject updated=new JSONObject(rules().toString());if(value==null)updated.remove(key);else updated.put(key,value);
   JSONObject doc=new JSONObject(session.doc.toString()).put("minimums",updated);
   LinearLayout target=a.body;
   a.companyStock().save(session,doc,result->{session=result;if(a.body==target){Toast.makeText(a,"Firma sınırı kaydedildi.",Toast.LENGTH_SHORT).show();success.run();}},error->{a.companyStock().error(error);if(a.body==target)open();});
  }catch(Exception e){a.companyStock().error("Kural kaydedilemedi.");}
 }
}
