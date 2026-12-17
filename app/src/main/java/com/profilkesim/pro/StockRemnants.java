package com.profilkesim.pro;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.*;
import java.util.*;
/** One remnant per saved physical bar; duplicate key and stock record commit atomically. */
final class StockRemnants {
 private final MainActivity a;private final String account;private final SharedPreferences prefs;
 private final String planId;private final String initialCompany;private boolean loading;
 StockRemnants(MainActivity a,String account,String planId){
  this.a=a;this.account=account;this.planId=planId;CompanyStockSync.Session current=a.companyStock().current();initialCompany=current==null?null:current.company;
  String scope=UUID.nameUUIDFromBytes((account==null?"local":account).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
  prefs=a.getSharedPreferences("colored_piece_inventory_v1_"+scope,0);
 }
 String label(String source){CompanyStockSync.Session current=a.companyStock().current();return current==null||initialCompany!=null&&!initialCompany.equals(current.company)?"":current.doc.optJSONObject("remnants").optString(source,"");}
 private org.json.JSONObject rules(CompanyStockSync.Session current){return current==null||initialCompany!=null&&!initialCompany.equals(current.company)?null:current.doc.optJSONObject("minimums");}
 int minimum(MainActivity.ProfileCutPlan plan){return RemnantRules.minimum(rules(a.companyStock().current()),plan.stockBrand,plan.stockSystem,plan.code,plan.stockName.isEmpty()?plan.name:plan.stockName);}
 void settings(Runnable refresh){new RemnantRuleWorkshop(a,refresh).open();}
 void settings(MainActivity.ProfileCutPlan plan,Runnable refresh){new RemnantRuleWorkshop(a,refresh).forPlan(plan);}
 void offer(MainActivity.ProfileCutPlan plan,String source,int stock,int expected,Runnable refresh,java.util.function.BooleanSupplier completed){openConfirmation(plan,source,stock,expected,refresh,true,completed);}
 void confirm(MainActivity.ProfileCutPlan plan,String source,int stock,int expected,Runnable refresh){openConfirmation(plan,source,stock,expected,refresh,false,()->true);}
 private EditText field(LinearLayout panel,String hint,String value){TextView label=new TextView(a);label.setText(hint);panel.addView(label);EditText f=new EditText(a);f.setSingleLine(true);f.setText(value);panel.addView(f);return f;}
 private void openConfirmation(MainActivity.ProfileCutPlan plan,String source,int stock,int expected,Runnable refresh,boolean automatic,java.util.function.BooleanSupplier completed){
  if(expected<=0||loading)return;
  if(account==null||!account.equals(a.historyAccount())){Toast.makeText(a,"Stok kaydı için giriş yapın.",Toast.LENGTH_LONG).show();return;}
  LinearLayout target=a.body;
  loading=true;a.companyStock().load(account,session->{loading=false;if(a.body!=target||!completed.getAsBoolean())return;if(initialCompany!=null&&!initialCompany.equals(session.company)){a.companyStock().error("Firma yetkiniz değişti; planı yeniden açın.");return;}if(automatic&&!RemnantRules.eligible(expected,minimum(plan))){refresh.run();return;}confirmLoaded(plan,source,stock,expected,refresh,session);},error->{loading=false;a.companyStock().error(error);});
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
  Button history=new Button(a);history.setText("Katalog / geçmiş / firma stoğundan profil seç");detail.addView(history);history.setOnClickListener(v->PaintProfileHistory.chooseStock(a,brand,system,code,name,null));
  boolean known=!defaults[0].isEmpty()&&!defaults[1].isEmpty()&&!ProfileIdentity.unknown(defaults[2])&&!defaults[4].isEmpty();
  if(known){detail.setVisibility(android.view.View.GONE);Button edit=new Button(a);edit.setText("Profil / renk bilgilerini kontrol et");panel.addView(edit);edit.setOnClickListener(v->detail.setVisibility(detail.getVisibility()==android.view.View.GONE?android.view.View.VISIBLE:android.view.View.GONE));}
  CheckBox raw=new CheckBox(a);if(plan.existingRaw){raw.setText("Kullanılan ham boyu eski stok kaydından düşürdüm");panel.addView(raw);}
  ScrollView scroll=new ScrollView(a);scroll.addView(panel);
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Artan parçayı stoğa al").setMessage("Firma: "+session.name+" · Kesim tamamlandıysa gerçek kalan ölçüyü kontrol edin. Profilin minimum kalan boyu: "+ShopDimensions.mm(minimum(plan))+" mm. Altında etiket oluşturulmaz.").setView(scroll).setNegativeButton("Şimdi değil",null).setPositiveButton("Kaydet / numara ver",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   try{
    if(plan.existingRaw&&!raw.isChecked())throw new IllegalArgumentException("Önce kullanılan ham boyu stok kaydından düşürün.");
    int measured=ShopDimensions.tenths(length.getText().toString(),"Gerçek kalan boy");if(measured<=0||measured>stock)throw new IllegalArgumentException("Kalan boy 0'dan büyük ve ham boydan küçük/eşit olmalı.");
    String[] values={brand.getText().toString().trim(),system.getText().toString().trim(),code.getText().toString().trim(),name.getText().toString().trim(),color.getText().toString().trim(),rack.getText().toString().trim()};
    int threshold=RemnantRules.minimum(session.doc.optJSONObject("minimums"),values[0],values[1],values[2],values[3]);
    if(!RemnantRules.eligible(measured,threshold))throw new IllegalArgumentException("Bu profil için en az "+ShopDimensions.mm(threshold)+" mm gerekli. Etiket oluşturulmadı.");
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
    new PieceInventoryWorkshop(a,()->{},account,session).addRemnant(source,values[0],values[1],values[2],values[3],values[4],values[5],measured,number->{
    if(number.isEmpty()){dialog.dismiss();return;}
    org.json.JSONArray meta=new org.json.JSONArray();for(String value:values)meta.put(value);prefs.edit().putString(metaKey,meta.toString()).apply();
    dialog.dismiss();refresh.run();new AlertDialog.Builder(a).setTitle(number).setMessage("Bu numarayı kalan parçanın üzerine yazın. "+ShopDimensions.mm(measured)+" mm · "+ProfileIdentity.display(values[2])+" · "+values[4]).setNeutralButton("QR etiketi yazdır",(printDialog,which)->printLabel(number)).setPositiveButton("Tamam",null).show();});
   }catch(RuntimeException error){dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);Toast.makeText(a,error.getMessage(),Toast.LENGTH_LONG).show();}
  }));dialog.show();
 }
 private void printLabel(String number){
  CompanyStockSync.Session current=a.companyStock().current();if(current==null)return;
  try{for(PieceInventory item:new PieceInventoryWorkshop(a,()->{},account,current).snapshot())if(number.equals(item.number)){StockQr.print(a,Collections.singletonList(StockQr.label(item)));return;}}catch(RuntimeException e){a.companyStock().error(e.getMessage());}
 }
}
