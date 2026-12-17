package com.profilkesim.pro;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.*;
import java.util.*;
/** One remnant per saved physical bar; duplicate key and stock record commit atomically. */
final class StockRemnants {
 private final MainActivity a;private final String account;private final SharedPreferences prefs;
 private final String planId;private final String initialCompany;
 StockRemnants(MainActivity a,String account,String planId){
  this.a=a;this.account=account;this.planId=planId;CompanyStockSync.Session current=a.companyStock().current();initialCompany=current==null?null:current.company;
  String scope=UUID.nameUUIDFromBytes((account==null?"local":account).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
  prefs=a.getSharedPreferences("colored_piece_inventory_v1_"+scope,0);
 }
 String label(String source){CompanyStockSync.Session current=a.companyStock().current();return current==null||initialCompany!=null&&!initialCompany.equals(current.company)?"":current.doc.optJSONObject("remnants").optString(source,"");}
 int minimum(){return Math.max(1,prefs.getInt("remnant_minimum",300*ShopDimensions.PER_MM));}
 void settings(Runnable refresh){
  EditText field=new EditText(a);field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);field.setText(ShopDimensions.mm(minimum()));
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Otomatik artan parça teklifi (mm)").setMessage("Sınırın altındaki parçaları isterseniz elle kaydedebilirsiniz.").setView(field).setNegativeButton("Vazgeç",null).setPositiveButton("Kaydet",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{int n=ShopDimensions.tenths(field.getText().toString(),"Minimum boy");if(n<=0)throw new IllegalArgumentException("Pozitif boy girin.");if(!prefs.edit().putInt("remnant_minimum",n).commit())throw new IllegalArgumentException("Kaydedilemedi.");dialog.dismiss();refresh.run();}catch(IllegalArgumentException e){field.setError(e.getMessage());}}));dialog.show();
 }
 private EditText field(LinearLayout panel,String hint,String value){TextView label=new TextView(a);label.setText(hint);panel.addView(label);EditText f=new EditText(a);f.setSingleLine(true);f.setText(value);panel.addView(f);return f;}
 void confirm(MainActivity.ProfileCutPlan plan,String source,int stock,int expected,Runnable refresh){
  if(expected<=0)return;
  if(account==null||!account.equals(a.historyAccount())){Toast.makeText(a,"Stok kaydı için giriş yapın.",Toast.LENGTH_LONG).show();return;}
  LinearLayout target=a.body;
  a.companyStock().load(account,session->{if(a.body!=target)return;if(initialCompany!=null&&!initialCompany.equals(session.company)){a.companyStock().error("Firma yetkiniz değişti; planı yeniden açın.");return;}confirmLoaded(plan,source,stock,expected,refresh,session);},a.companyStock()::error);
 }
 private void confirmLoaded(MainActivity.ProfileCutPlan plan,String source,int stock,int expected,Runnable refresh,CompanyStockSync.Session session){
  if(!label(source).isEmpty()){refresh.run();return;}
  LinearLayout panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(a.dp(16),a.dp(5),a.dp(16),a.dp(8));
  String metaKey="remnant_meta:"+planId+":"+plan.code+":"+plan.name;
  String[] defaults={plan.stockBrand,plan.stockSystem,plan.code,plan.stockName.isEmpty()?plan.name:plan.stockName,plan.stockColor,""};
  try{org.json.JSONArray data=new org.json.JSONArray(prefs.getString(metaKey,"[]"));if(data.length()==6)for(int i=0;i<6;i++)defaults[i]=data.getString(i);}catch(org.json.JSONException ignored){}
  EditText length=field(panel,"Gerçek kalan boy (mm)",ShopDimensions.mm(expected));length.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  EditText rack=field(panel,"Raf / sıra (isteğe bağlı)",defaults[5]);
  LinearLayout detail=new LinearLayout(a);detail.setOrientation(LinearLayout.VERTICAL);panel.addView(detail);
  EditText brand=field(detail,"Marka",defaults[0]),system=field(detail,"Sistem",defaults[1]),code=field(detail,"Profil kodu (bilinmiyorsa boş)",ProfileIdentity.input(defaults[2])),name=field(detail,"Profil adı",defaults[3]),color=field(detail,"Mevcut renk",defaults[4]);
  Button history=new Button(a);history.setText("Geçmişten profil seç");detail.addView(history);history.setOnClickListener(v->PaintProfileHistory.choose(a,brand,system,code,name));
  boolean known=!defaults[0].isEmpty()&&!defaults[1].isEmpty()&&!ProfileIdentity.unknown(defaults[2])&&!defaults[4].isEmpty();
  if(known){detail.setVisibility(android.view.View.GONE);Button edit=new Button(a);edit.setText("Profil / renk bilgilerini kontrol et");panel.addView(edit);edit.setOnClickListener(v->detail.setVisibility(detail.getVisibility()==android.view.View.GONE?android.view.View.VISIBLE:android.view.View.GONE));}
  CheckBox raw=new CheckBox(a);if(plan.existingRaw){raw.setText("Kullanılan ham boyu eski stok kaydından düşürdüm");panel.addView(raw);}
  ScrollView scroll=new ScrollView(a);scroll.addView(panel);
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Artan parçayı stoğa al").setMessage("Firma: "+session.name+" · Kesim tamamlandıysa gerçek kalan ölçüyü kontrol edin. Numara otomatik verilecek.").setView(scroll).setNegativeButton("Şimdi değil",null).setPositiveButton("Kaydet / numara ver",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   try{
    if(plan.existingRaw&&!raw.isChecked())throw new IllegalArgumentException("Önce kullanılan ham boyu stok kaydından düşürün.");
    int measured=ShopDimensions.tenths(length.getText().toString(),"Gerçek kalan boy");if(measured<=0||measured>stock)throw new IllegalArgumentException("Kalan boy 0'dan büyük ve ham boydan küçük/eşit olmalı.");
    String[] values={brand.getText().toString().trim(),system.getText().toString().trim(),code.getText().toString().trim(),name.getText().toString().trim(),color.getText().toString().trim(),rack.getText().toString().trim()};
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
    new PieceInventoryWorkshop(a,()->{},account,session).addRemnant(source,values[0],values[1],values[2],values[3],values[4],values[5],measured,number->{
    if(number.isEmpty()){dialog.dismiss();return;}
    org.json.JSONArray meta=new org.json.JSONArray();for(String value:values)meta.put(value);prefs.edit().putString(metaKey,meta.toString()).apply();
    dialog.dismiss();refresh.run();new AlertDialog.Builder(a).setTitle(number).setMessage("Bu numarayı kalan parçanın üzerine yazın. "+ShopDimensions.mm(measured)+" mm · "+values[2]+" · "+values[4]) .setPositiveButton("Tamam",null).show();});
   }catch(RuntimeException error){dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);Toast.makeText(a,error.getMessage(),Toast.LENGTH_LONG).show();}
  }));dialog.show();
 }
}
