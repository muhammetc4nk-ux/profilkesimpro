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
 private final String account;
 private final Runnable back;
 private final SharedPreferences prefs;
 private List<PieceInventory> items=new ArrayList<>();
 private boolean readable=true;
 private CompanyStockSync.Session session;
 private boolean saving;
 PieceInventoryWorkshop(MainActivity activity,Runnable back,String account) {
  this(activity,back,account,activity.companyStock().current());
 }
 PieceInventoryWorkshop(MainActivity activity,Runnable back,String account,CompanyStockSync.Session session){
  a=activity;this.back=back;this.account=account;this.session=session;
  String scope=UUID.nameUUIDFromBytes(account.getBytes(StandardCharsets.UTF_8)).toString();
  prefs=a.getSharedPreferences("colored_piece_inventory_v1_"+scope,0);
  try {
   if(session==null||!account.equals(session.account))throw new IllegalArgumentException("Firma erişimi yok.");
   JSONArray data=session.doc.getJSONArray("pieces");
   for(int i=0;i<data.length();i++){
    JSONObject row=data.getJSONObject(i);
    String legacy=UUID.nameUUIDFromBytes(("legacy-"+i+"-"+row.toString()).getBytes(StandardCharsets.UTF_8)).toString();
    items.add(new PieceInventory(row.getString("profile"),row.getString("color"),row.getInt("length"),row.getInt("quantity"),row.optString("id",legacy),row.optBoolean("cut",false),row.optString("brand",""),row.optString("system",""),row.optString("name",""),row.optString("rack",""),row.optString("number","")));
   }
  }catch(JSONException|IllegalArgumentException error){readable=false;items.clear();}
 }
 List<PieceInventory> snapshot(){
  if(!readable)throw new IllegalStateException("Renkli parça kayıtları okunamadı.");
  List<PieceInventory> active=new ArrayList<>();for(PieceInventory item:items)if(!item.cut)active.add(item);
  return active;
 }
 void consume(List<PaintCutPlan.Reuse> accepted,java.util.function.Consumer<Boolean> done){
  List<PieceInventory> selected=new ArrayList<>();for(PaintCutPlan.Reuse reuse:accepted)selected.add(reuse.item);consumeItems(selected,done);
 }
 void consumeItems(List<PieceInventory> accepted,java.util.function.Consumer<Boolean> done){
  if(!readable)throw new IllegalStateException("Renkli stok kayıtları okunamadı.");
  java.util.Map<String,Integer> used=new java.util.HashMap<>();
  for(PieceInventory reuse:accepted){
   boolean matches=false;
   for(PieceInventory item:items)if(item.id.equals(reuse.id)&&!item.cut&&item.length==reuse.length&&item.profile.equals(reuse.profile)&&item.color.equals(reuse.color)&&item.brand.equals(reuse.brand)&&item.system.equals(reuse.system)){matches=true;break;}
   if(!matches)throw new IllegalArgumentException("Stok bilgisi değişmiş. Optimizasyonu tekrar başlatın.");
   used.merge(reuse.id,1,Integer::sum);
  }
  save(PieceInventory.consume(items,used),"allocation",done);
 }
 private void save(List<PieceInventory> next,java.util.function.Consumer<Boolean> done){save(next,null,null,"stock",done);}
 private void save(List<PieceInventory> next,String source,String remnantId,java.util.function.Consumer<Boolean> done){
  save(next,source,remnantId,"stock",done);
 }
 private void save(List<PieceInventory> next,String reason,java.util.function.Consumer<Boolean> done){save(next,null,null,reason,done);}
 private void save(List<PieceInventory> next,String source,String remnantId,String reason,java.util.function.Consumer<Boolean> done){
  if(saving){toast("Stok kaydı devam ediyor.");done.accept(false);return;}
  try{
   StockNumbering.Result numbered=StockNumbering.assign(next,session.doc.getInt("number_sequence"));
   JSONArray data=new JSONArray();
   for(PieceInventory item:numbered.items)data.put(new JSONObject().put("profile",item.profile).put("color",item.color).put("length",item.length).put("quantity",item.quantity).put("id",item.id).put("cut",item.cut).put("brand",item.brand).put("system",item.system).put("name",item.name).put("rack",item.rack).put("number",item.number));
   JSONObject doc=new JSONObject(session.doc.toString()).put("pieces",data).put("number_sequence",numbered.last);
   if(source!=null){String number="";for(PieceInventory item:numbered.items)if(item.id.equals(remnantId))number=item.number;if(number.isEmpty())throw new IllegalStateException();doc.getJSONObject("remnants").put(source,number);}
   saving=true; LinearLayout target=a.body;a.companyStock().save(session,doc,reason,result->{saving=false;session=result;items=numbered.items;if(a.body==target)done.accept(true);},error->{saving=false;toast(error);if(a.body==target)done.accept(false);});
  }catch(Exception error){toast("Stok kaydedilemedi. "+(error.getMessage()==null?"Yenileyin.":error.getMessage()));done.accept(false);}
 }
 private void toast(String text){Toast.makeText(a,text,Toast.LENGTH_LONG).show();}
 private String value(EditText field){return field.getText().toString();}
 void show(){hub();}
 private String rackFilter="";
 private int inventoryPage=0;
 void stationBack(){a.openPieceInventory(back);}
 void stationLookup(String payload,java.util.function.Consumer<PieceInventory> done){
  if(!account.equals(a.historyAccount())){done.accept(null);return;}
  a.companyStock().load(account,result->{
   if(!result.company.equals(session.company)){done.accept(null);return;}
   PieceInventoryWorkshop latest=new PieceInventoryWorkshop(a,back,account,result);
   String id=payload.startsWith(StockQr.PIECE)?payload.substring(StockQr.PIECE.length()):"";String number=StockNumbering.manual(payload);
   for(PieceInventory item:latest.items)if(!item.cut&&(!id.isEmpty()&&item.id.equals(id)||!number.isEmpty()&&item.number.equals(number))){done.accept(item);return;}done.accept(null);
  },error->{toast(error);done.accept(null);});
 }
 void stationConfirm(PieceInventory selected,int amount,java.util.function.Consumer<Boolean> done){
  if(!account.equals(a.historyAccount())||amount<=0){done.accept(false);return;}
  a.companyStock().load(account,result->{
   if(!result.company.equals(session.company)){done.accept(false);return;}
   PieceInventoryWorkshop latest=new PieceInventoryWorkshop(a,back,account,result);
   for(PieceInventory current:latest.items)if(current.id.equals(selected.id)&&!current.cut){
    if(current.quantity<amount||current.length!=selected.length||!current.profile.equals(selected.profile)||!current.color.equals(selected.color)||!current.system.equals(selected.system)||!current.brand.equals(selected.brand)){done.accept(false);return;}
    try{latest.save(PieceInventory.consume(latest.items,java.util.Collections.singletonMap(current.id,amount)),"cut",done);}catch(IllegalArgumentException e){done.accept(false);}return;
   }done.accept(false);
  },error->{toast(error);done.accept(false);});
 }
 private void hub(){
  a.page("Stok ve Raf Yönetimi");a.pageBack=back;
  if(!readable){a.note("Mevcut kayıtlar okunamadı. Veri kaybını önlemek için değişiklik yapılamıyor.");a.button("Geri dön",back);return;}
  long stock=0,cut=0;for(PieceInventory item:items){if(item.cut)cut+=item.quantity;else stock+=item.quantity;}
  a.note("Firma: "+session.name);a.button("Firma ve stok paylaşımı",()->new CompanyMembershipWorkshop(a,back).open());a.button("Firma İmalat ve Kesim Arşivi",()->new CompanyArchiveWorkshop(a,()->a.openPieceInventory(back)).open());a.button("Ortak stoğu yenile",()->a.openPieceInventory(back));
  long unknown=0;for(PieceInventory item:items)if(!item.cut&&ProfileIdentity.unknown(item.profile))unknown+=item.quantity;
  a.note(stock+" mevcut parça · "+cut+" kesilen parça · "+racks().size()+" raf");
  a.button("Factory 360 · Akıllı Atölye",()->new FactoryWorkshop(a,()->a.openPieceInventory(back),session).open());
  a.button("Akıllı Kesim Takibi",()->a.openSmartCutStation(this));
  if(unknown>0)a.button("Kod doğrulaması bekleyenler ("+unknown+")",this::unknownList);
  a.button("Profil bazlı kalan parça sınırları",()->new RemnantRuleWorkshop(a,()->a.openPieceInventory(back)).open());
  a.button("Hızlı stok girişi",this::bulk);
  a.button("Numara / QR okut",this::scanMenu);
  a.button("Sayım · tüm mevcut parçaları numaralandır",this::numberExisting);
  a.button("Mevcut parçalar ("+stock+")",()->{rackFilter="";show(false);});
  a.button("Raflar ve A4 QR etiketleri",this::rackMenu);
  a.button("Kesilen parçalar ("+cut+")",()->{rackFilter="";show(true);});
  a.button("Ham boy stokları",()->new PaintPreparationWorkshop(a).showInventoryFrom(this::hub));
  a.button("Excel / CSV toplu aktar",this::tableImport);
  if(!prefs.getBoolean("company_stock_imported",false)&&!prefs.getString("pieces","[]").equals("[]"))a.button("Eski telefon stoğunu firmaya aktar",this::importLegacy);
  a.button("Geri dön",back);
 }
 private void importLegacy(){
  new AlertDialog.Builder(a).setTitle("Eski stokları "+session.name+" firmasına aktar?")
   .setMessage("Eski telefon kayıtları bu firmanın çalışanlarına açılır. Aktif parçaları sayarak doğrulayın; yeni ortak numaralar verilir, eski numaraları değiştirmeniz gerekir. Eski kayıtlar telefondan silinmez.")
   .setNegativeButton("Vazgeç",null).setPositiveButton("Aktar",(d,w)->{
    try{
     JSONArray old=new JSONArray(prefs.getString("pieces","[]"));List<PieceInventory> next=new ArrayList<>(items);java.util.Set<String> ids=new java.util.HashSet<>();for(PieceInventory item:items)ids.add(item.id);
     List<PieceInventory> added=new ArrayList<>();
     for(int i=0;i<old.length();i++){
      JSONObject row=old.getJSONObject(i);
      String id=row.optString("id",UUID.nameUUIDFromBytes(("legacy-"+i+"-"+row.toString()).getBytes(StandardCharsets.UTF_8)).toString());
      if(!ids.add(id))continue;
      PieceInventory piece=new PieceInventory(row.getString("profile"),row.getString("color"),row.getInt("length"),row.getInt("quantity"),id,row.optBoolean("cut",false),row.optString("brand",""),row.optString("system",""),row.optString("name",""),row.optString("rack",""),"");
      added.add(piece);
     }
     added=StockNumbering.individualize(added);next.addAll(added);save(next,ok->{if(ok){prefs.edit().putBoolean("company_stock_imported",true).apply();toast("Eski kayıtlar aktarıldı. Yeni numaraları kontrol edin.");numberList(snapshot(),0);}else a.openPieceInventory(back);});
    }catch(Exception error){toast("Eski kayıtlar okunamadı; hiçbir kayıt silinmedi.");}
   }).show();
 }
 private void unknownList(){
  a.page("Kod doğrulaması bekleyenler");a.pageBack=this::hub;a.note("Kodunu bilmiyorsanız numarasıyla stokta saklanır. Kesim önerisi için önce doğru kesiti ve kodu eşleştirin.");
  int n=0;for(PieceInventory item:items)if(!item.cut&&ProfileIdentity.unknown(item.profile)){
   if(++n>100){a.note("İlk 100 kayıt gösteriliyor. Diğerleri mevcut parçalar listesinden aranabilir.");break;}
   LinearLayout card=a.planCard(a.body,0xff14243b,0xff26455e,0xff578c9e);
   a.planLabel(card,item.number+" · "+item.name,18,0xffe0f5ff);
   a.planLabel(card,item.brand+" · "+item.system+" · "+ShopDimensions.mm(item.length)+" mm · "+item.color+" · "+item.rack,14,0xffdff5ff);
   a.button(card,"Profili doğrula / düzenle",()->edit(item));
  }a.button("Geri dön",this::hub);
 }
 void confirmIdentity(PieceInventory item,String code,java.util.function.Consumer<Boolean> done){
  try{
   List<PieceInventory> next=new ArrayList<>(items);
   for(int i=0;i<next.size();i++)if(next.get(i).id.equals(item.id)&&!next.get(i).cut&&ProfileIdentity.unknown(next.get(i).profile)){
    next.set(i,ProfileIdentity.confirmed(next.get(i),code));save(next,done);return;
   }
   toast("Stok kaydı değişti. Yenileyin.");done.accept(false);
  }catch(RuntimeException e){toast(e.getMessage());done.accept(false);}
 }
 private void profileTools(EditText brand,EditText system,EditText code,EditText name){
  a.note("Profil adı ve sistem yeterli. Kodu bilmiyorsanız boş bırakın; doğrulanana kadar otomatik kesime girmez.");
  a.button("İsimden / katalog ve firma geçmişinden profil bul",()->PaintProfileHistory.chooseStock(a,brand,system,code,name,null));
  a.button("Profil kesitinin fotoğrafını çek / karşılaştır",()->a.captureProjectPhoto(uri->PaintProfileHistory.chooseStock(a,brand,system,code,name,uri)));
  a.button("Kesit fotoğrafını galeriden seç",()->a.pickGeminiPhoto(uri->PaintProfileHistory.chooseStock(a,brand,system,code,name,uri)));
 }
 private void show(boolean cutTab){
  inventoryPage=0;
  a.page(cutTab?"Kesilen parçalar":(rackFilter.isEmpty()?"Mevcut parçalar":"Raf: "+rackFilter));a.pageBack=this::hub;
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
  if(!cutTab){a.button("+ Parça malzeme ekle",()->edit(null));a.button("A4 QR etiketleri · bu liste",()->printPieces(rackFilter));}
  EditText search=a.input("Profil, renk, raf veya boy ile ara","");
  search.setSingleLine(true);
  TextView summary=a.planLabel(a.body,"",15,0xffdff5ff);
  LinearLayout list=new LinearLayout(a);list.setOrientation(LinearLayout.VERTICAL);a.body.addView(list);
  render(list,summary,"",cutTab);
  search.addTextChangedListener(new TextWatcher(){
   @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   @Override public void onTextChanged(CharSequence s,int start,int before,int count){inventoryPage=0;render(list,summary,s.toString(),cutTab);}
   @Override public void afterTextChanged(Editable s){}
  });
  a.button("Stok menüsüne dön",this::hub);
 }
 private void render(LinearLayout list,TextView summary,String query,boolean cutTab){
  list.removeAllViews();long quantity=0;int count=0;
  String term=query.trim().toLowerCase(new Locale("tr","TR"));
  for(PieceInventory item:items){
   if(item.cut!=cutTab||(!rackFilter.isEmpty()&&!rackFilter.equals(item.rack)))continue;
   if(!term.isEmpty()&&!(item.number+" "+item.profile+" "+item.color+" "+item.brand+" "+item.system+" "+item.name+" "+item.rack+" "+ShopDimensions.mm(item.length)).toLowerCase(new Locale("tr","TR")).contains(term))continue;
   count++;quantity+=item.quantity;
   if(count<=inventoryPage*50||count>(inventoryPage+1)*50)continue;
   LinearLayout card=a.planCard(list,0xff14243b,0xff26455e,0xff578c9e);
   a.planLabel(card,(item.number.isEmpty()?"Numara yok":item.number)+" · "+ProfileIdentity.display(item.profile)+" · "+item.name,18,0xffe0f5ff);
   a.planLabel(card,item.system.isEmpty()||ProfileIdentity.unknown(item.profile)?"Kod/sistem doğrulanmalı · Otomatik önerilmez":item.brand+" · "+item.system,14,0xffdff5ff);
   a.planLabel(card,"Renk: "+item.color,15,0xfff7d7a1);
   a.planLabel(card,ShopDimensions.mm(item.length)+" mm · "+item.quantity+" adet",17,0xff85e6b8);
   a.planLabel(card,"Raf: "+(item.rack.isEmpty()?"Belirtilmedi":item.rack),14,0xffdff5ff);
   if(cutTab){
    a.planLabel(card,"KESİLDİ · Arşiv",14,0xfff7b4a5);
    a.button(card,"Yanlış işaretlendi · Geri al",()->restore(item));
   }else{
    a.button(card,"Kesildi olarak işaretle",()->{if(item.quantity==1)markCut(item,1);else chooseCutQuantity(item);});
    a.button(card,"Düzenle",()->edit(item));
    a.button(card,"QR etiketi",()->StockQr.print(a,java.util.Collections.singletonList(StockQr.label(item))));
   }
   a.button(card,cutTab?"Arşiv kaydını sil":"Stok kaydını sil",()->new AlertDialog.Builder(a)
    .setTitle("Parça kaydını sil")
    .setMessage(item.profile+" · "+item.color+" · "+ShopDimensions.mm(item.length)+" mm × "+item.quantity+" adet silinsin mi?")
    .setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(d,w)->{
     List<PieceInventory> next=new ArrayList<>(items);next.remove(item);
     save(next,ok->{if(ok)show(cutTab);else a.openPieceInventory(back);});
    }).show());
  }
  int pages=Math.max(1,(count+49)/50);
  summary.setText(count+" kayıt · "+quantity+(cutTab?" kesilen adet":" mevcut adet")+" · Sayfa "+(inventoryPage+1)+"/"+pages);
  if(inventoryPage>0)a.button(list,"Önceki 50 kayıt",()->{inventoryPage--;render(list,summary,query,cutTab);});
  if(inventoryPage+1<pages)a.button(list,"Sonraki 50 kayıt",()->{inventoryPage++;render(list,summary,query,cutTab);});
  if(count==0)a.planLabel(list,term.isEmpty()?(cutTab?"Henüz kesilen parça yok.":"Mevcut parça yok."):"Aramanıza uyan parça bulunamadı.",14,0xffc9e6f3);
 }
 private void markCut(PieceInventory item,int amount){
  try{
   save(PieceInventory.consume(items,java.util.Collections.singletonMap(item.id,amount)),"cut",ok->{if(ok){toast(amount+" adet Kesilen parçalar bölümüne taşındı.");show(false);}else a.openPieceInventory(back);});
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
    try{save(PieceInventory.restore(items,item.id),"restore",ok->{if(ok){toast("Parçalar mevcut stoğa geri alındı.");show(true);}else a.openPieceInventory(back);});}
    catch(IllegalArgumentException error){toast(error.getMessage());}
   }).show();
 }
 private void edit(PieceInventory old){
  a.page(old==null?"Parça malzeme ekle":"Parça malzemeyi düzenle");a.pageBack=this::show;
  EditText name=a.input("Profil adı",old==null?"":old.name);
  EditText brand=a.input("Marka",old==null?"":old.brand);
  EditText system=a.input("Sistem (eşikli / eşiksiz)",old==null?"":old.system);
  EditText profile=a.input("Profil kodu (bilinmiyorsa boş)",old==null?"":ProfileIdentity.input(old.profile));profile.setSingleLine(true);
  profileTools(brand,system,profile,name);
  EditText color=a.input("Renk adı / RAL / özel renk kodu",old==null?"":old.color);color.setSingleLine(true);
  EditText rack=a.input("Raf / sıra (ör. A-2)",old==null?rackFilter:old.rack);
  a.button("Mevcut rafı seç",()->chooseRack(rack));
  EditText length=a.input("Parça boyu (mm)",old==null?"":ShopDimensions.mm(old.length));
  length.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  EditText quantity=a.input("Mevcut adet",old==null?"1":String.valueOf(old.quantity));
  quantity.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  a.button("Kaydet",()->{
   try{
    PieceInventory item=PieceInventory.parse(ProfileIdentity.code(value(profile),value(name)),value(color),value(length),value(quantity));
    List<PieceInventory> next=new ArrayList<>(items);
    PieceInventory typed=new PieceInventory(item.profile,item.color,item.length,item.quantity,old==null?item.id:old.id,false,PaintCutPlan.required(value(brand),"Marka"),PaintCutPlan.required(value(system),"Sistem"),value(name).trim(),value(rack),old==null?"":old.number);
    if(old!=null&&!old.number.isEmpty()&&item.quantity!=1)throw new IllegalArgumentException("Numaralı parçanın adedi 1 olmalı; yeni parçaları ayrı ekleyin.");
    List<PieceInventory> added=old==null?StockNumbering.individualize(java.util.Collections.singletonList(typed)):java.util.Collections.singletonList(typed);
    if(old==null)next.addAll(added);else next.set(next.indexOf(old),typed);
    save(next,ok->{if(ok)numberList(findAdded(added),0);else a.openPieceInventory(back);});
   }catch(IllegalArgumentException error){toast(error.getMessage());}
  });
  a.button("Vazgeç",this::show);
 }
 private java.util.SortedSet<String> racks(){
  java.util.SortedSet<String> result=new java.util.TreeSet<>();JSONArray stored=session.doc.optJSONArray("racks");if(stored!=null)for(int i=0;i<stored.length();i++)result.add(stored.optString(i));
  for(PieceInventory item:items)if(!item.rack.isEmpty())result.add(item.rack);return result;
 }
 private void chooseRack(EditText target){
  String[] choices=racks().toArray(new String[0]);
  if(choices.length==0){toast("Raf adı elle girilebilir.");return;}
  new AlertDialog.Builder(a).setTitle("Raf seç").setItems(choices,(d,w)->target.setText(choices[w])).setNegativeButton("Vazgeç",null).show();
 }
 private void rackMenu(){
  a.page("Raflar ve QR etiketleri");a.pageBack=this::hub;
  a.button("+ Raf oluştur",()->{
   EditText field=new EditText(a);field.setHint("Ör. A-2 / Arka raf");
   AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Raf adı").setView(field).setNegativeButton("Vazgeç",null).setPositiveButton("Kaydet",null).create();
   dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{
    String name=value(field).trim();if(name.isEmpty()||name.length()>60){field.setError("Raf adı 1–60 karakter olmalı.");return;}
    java.util.Set<String> next=new java.util.HashSet<>(racks());next.add(name);
    try{JSONObject doc=new JSONObject(session.doc.toString()).put("racks",new JSONArray(next));dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);a.companyStock().save(session,doc,result->{session=result;dialog.dismiss();rackMenu();},error->{toast(error);dialog.dismiss();a.openPieceInventory(back);});}catch(JSONException error){toast("Raf kaydedilemedi.");}
   }));dialog.show();
  });
  a.button("Tüm raf QR etiketleri · A4",()->{List<StockQr.Label> labels=new ArrayList<>();for(String r:racks())labels.add(StockQr.rackLabel(r));StockQr.print(a,labels);});
  a.button("Tüm mevcut parça QR etiketleri · A4",()->printPieces(""));
  for(String r:racks()){
   long count=0;for(PieceInventory item:items)if(!item.cut&&r.equals(item.rack))count+=item.quantity;
   LinearLayout card=a.planCard(a.body,0xff14243b,0xff26455e,0xff578c9e);
   a.planLabel(card,r+" · "+count+" parça",17,0xffe0f5ff);
   a.button(card,"Rafı aç",()->{rackFilter=r;show(false);});
   a.button(card,"Raf QR etiketi",()->StockQr.print(a,java.util.Collections.singletonList(StockQr.rackLabel(r))));
  }
  a.button("Geri dön",this::hub);
 }
 private void printPieces(String rack){
  List<StockQr.Label> labels=new ArrayList<>();for(PieceInventory item:items)if(!item.cut&&(rack.isEmpty()||rack.equals(item.rack)))labels.add(StockQr.label(item));StockQr.print(a,labels);
 }
 private void scanMenu(){
  a.page("Numara / QR okut");a.pageBack=this::hub;
  a.note("P001, P0001 veya QR etiketi kameraya gösterin. El yazısı kısa numaralar stok numarasına çevrilir ve kayıt doğrudan açılır.");
  EditText number=a.input("Parça numarası (ör. P0042)","");
  a.button("Numarayı aç",()->openQr(StockNumbering.manual(value(number))));
  a.button("Kamera ile numara / QR oku",()->a.captureProjectPhoto(this::readQr));
  a.button("Galeriden etiket fotoğrafı seç",()->a.pickGeminiPhoto(this::readQr));
  a.button("Geri dön",this::hub);
 }
 private void readQr(android.net.Uri uri){
  LinearLayout target=a.body;toast("Etiket taranıyor…");
  new Thread(()->{try{String label=StockQr.read(a,uri);a.runOnUiThread(()->{if(a.body==target)openQr(label);});}catch(Exception e){a.runOnUiThread(()->{if(a.body==target)readNumberPhoto(uri);});}},"stock-qr-read").start();
 }
 private void openQr(String label){
  a.companyStock().load(account,result->{if(!result.company.equals(session.company)){toast("Firma yetkisi değişti.");a.openPieceInventory(back);return;}new PieceInventoryWorkshop(a,back,account,result).openLocalQr(label);},error->{toast(error);a.openPieceInventory(back);});
 }
 private void openLocalQr(String label){
  if(label.startsWith(StockQr.RACK)){
   String rack=android.net.Uri.decode(label.substring(StockQr.RACK.length()));
   if(!racks().contains(rack)){toast("Bu raf kayıtlı değil.");return;}new FactoryWorkshop(a,()->{rackFilter=rack;show(false);},session).openRack(rack);return;
  }
  String id=label.startsWith(StockQr.PIECE)?label.substring(StockQr.PIECE.length()):"";String num=StockNumbering.manual(label);
  for(PieceInventory item:items)if((!id.isEmpty()&&item.id.equals(id))||(!num.isEmpty()&&item.number.equals(num))){pieceDetail(item);return;}toast("Numara / QR mevcut kayıtlarda bulunamadı.");
 }
 private void pieceDetail(PieceInventory item){
  a.page("Parça "+item.number);a.pageBack=this::hub;
  a.note((item.number.isEmpty()?"Numarasız":item.number)+" · "+item.profile+" · "+item.name+"\n"+item.brand+" · "+item.system+"\n"+ShopDimensions.mm(item.length)+" mm × "+item.quantity+" adet · "+item.color+"\nRaf: "+(item.rack.isEmpty()?"Belirtilmedi":item.rack));
  a.note(item.cut?"KESİLDİ · Arşivde":ProfileIdentity.unknown(item.profile)?"MEVCUT · Kod doğrulaması bekliyor":"MEVCUT · Kullanılabilir");
  if(item.cut)a.button("Kesildi işaretini geri al",()->restore(item));
  else{a.button("Kesildi olarak işaretle",()->{if(item.quantity==1)markCut(item,1);else chooseCutQuantity(item);});a.button("Bilgileri / rafı düzenle",()->edit(item));a.button("QR etiketi oluştur",()->StockQr.print(a,java.util.Collections.singletonList(StockQr.label(item))));}
  a.button("Stok menüsü",this::hub);
 }
 private void bulk(){
  a.page("Hızlı stok girişi");a.pageBack=this::hub;
  EditText brand=a.input("Marka",""),system=a.input("Sistem (eşikli / eşiksiz)",""),code=a.input("Profil kodu (bilinmiyorsa boş)",""),name=a.input("Profil adı","");
  profileTools(brand,system,code,name);
  EditText color=a.input("Renk / RAL",""),rack=a.input("Raf / sıra",rackFilter);
  a.button("Mevcut rafı seç",()->chooseRack(rack));
  a.note("Aynı profil ve renk için her satıra mm × adet girin. Ölçü tek başınaysa 1 adet kabul edilir.");
  EditText data=a.input("1250 x 3\n2400 x 2","");
  data.setSingleLine(false);data.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);data.setMinLines(4);
  android.widget.CheckBox separate=new android.widget.CheckBox(a);separate.setText("Her fiziksel parçaya ayrı numara");separate.setChecked(true);separate.setEnabled(false);a.body.addView(separate);
  a.button("Sesle ölçü ekle",()->a.openStockSpeech(words->{String normalized=words.toLowerCase(Locale.ROOT).replace(" milimetre","").replace(" mm","").replace(" adet","\n").replace(" çarpı "," x ").trim();append(data,normalized);toast("Ses metnini kontrol edin; kaydetmeden düzeltilebilir.");}));
  a.button("Fotoğraftan ölçü listesi oku",()->new AlertDialog.Builder(a).setTitle("Stok listesini tara").setItems(new String[]{"Kamera","Galeri"},(d,w)->{if(w==0)a.captureProjectPhoto(uri->ocr(uri,data));else a.pickGeminiPhoto(uri->ocr(uri,data));}).show());
  a.button("Kontrol et ve kaydet",()->{try{
   List<PieceInventory> next=StockEntryParser.parse(PaintCutPlan.required(value(brand),"Marka"),PaintCutPlan.required(value(system),"Sistem"),value(code),value(name).trim(),value(color),value(rack),value(data),separate.isChecked());
   confirmBatch(next);
  }catch(IllegalArgumentException e){toast(e.getMessage());}});
  a.button("Vazgeç",this::hub);
 }
 private void append(EditText field,String value){field.append((field.length()==0?"":"\n")+value);}
 private void ocr(android.net.Uri uri,EditText field){
  try{
   com.google.mlkit.vision.common.InputImage image=com.google.mlkit.vision.common.InputImage.fromFilePath(a,uri);
   com.google.mlkit.vision.text.TextRecognizer reader=com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS);
   toast("Fotoğraf taranıyor…");
   reader.process(image).addOnSuccessListener(result->{append(field,result.getText());toast("Okunan metni ölçü × adet biçiminde doğrulayın.");}).addOnFailureListener(e->toast("Fotoğraf okunamadı.")).addOnCompleteListener(done->reader.close());
  }catch(Exception e){toast("Fotoğraf açılamadı.");}
 }
 private void confirmBatch(List<PieceInventory> added){
  long count=0;for(PieceInventory item:added)count+=item.quantity;
  new AlertDialog.Builder(a).setTitle("Stok kaydını onayla").setMessage(added.size()+" stok kaydı · "+count+" parça eklenecek. Mevcut kayıtlar değişmez.")
   .setNegativeButton("Kontrole dön",null).setPositiveButton("Kaydet",(d,w)->{List<PieceInventory> next=new ArrayList<>(items);next.addAll(added);save(next,ok->{if(ok){toast("Stok kaydedildi.");numberList(findAdded(added),0);}else a.openPieceInventory(back);});}).show();
 }
 private void tableImport(){
  a.page("Excel / CSV toplu aktar");a.pageBack=this::hub;
  a.note("Kod bilinmiyorsa kod sütununu boş bırakın; profil adı zorunludur.");
  a.note("Excel'den 8 sütunu kopyalayın veya UTF-8 noktalı virgülle ayrılmış CSV seçin. Sıra: Marka;Sistem;Kod;Ad;Renk;Boy(mm);Adet;Raf. İlk satır başlık olabilir.");
  EditText data=a.input("Marka;Sistem;Kod;Ad;Renk;Boy(mm);Adet;Raf","");
  data.setSingleLine(false);data.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);data.setMinLines(5);
  android.widget.CheckBox separate=new android.widget.CheckBox(a);separate.setText("Her fiziksel parçaya ayrı numara");separate.setChecked(true);separate.setEnabled(false);a.body.addView(separate);
  a.button("CSV / TSV dosyası seç",()->a.openStockImport(uri->{
   try(java.io.InputStream in=a.getContentResolver().openInputStream(uri);java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
    if(in==null)throw new java.io.IOException();byte[] buffer=new byte[4096];int n;
    while((n=in.read(buffer))!=-1){if(out.size()+n>1024*1024)throw new java.io.IOException();out.write(buffer,0,n);}
    data.setText(out.toString("UTF-8"));
   }catch(Exception e){toast("Dosya açılamadı. UTF-8 CSV veya TSV seçin.");}
  }));
  a.button("Kontrol et ve kaydet",()->{try{confirmBatch(StockEntryParser.table(value(data),separate.isChecked()));}catch(IllegalArgumentException e){toast(e.getMessage());}});
  a.button("Geri dön",this::hub);
 }
 private List<PieceInventory> findAdded(List<PieceInventory> added){
  java.util.Set<String> ids=new java.util.HashSet<>();for(PieceInventory i:added)ids.add(i.id);
  List<PieceInventory> result=new ArrayList<>();for(PieceInventory i:items)if(ids.contains(i.id))result.add(i);return result;
 }
 private void numberExisting(){
  int unnumbered=0;long qty=0;for(PieceInventory i:items)if(!i.cut){qty+=i.quantity;if(i.number.isEmpty()||i.quantity>1)unnumbered++;}
  final int pending=unnumbered;
  new AlertDialog.Builder(a).setTitle("Fiziksel sayımı onayla").setMessage(qty+" mevcut parça · "+pending+" numarasız/toplu kayıt. Gerçek adedi kontrol ettiyseniz her parçaya kalıcı numara verilecek. Eski grup QR etiketi ilk parçayı temsil eder; diğerlerine yeni numaraları yazın.")
   .setNegativeButton("Vazgeç",null).setPositiveButton("Numaraları hazırla",(d,w)->{try{save(StockNumbering.individualize(items),ok->{if(ok)numberList(snapshot(),0);else a.openPieceInventory(back);});}catch(IllegalArgumentException e){toast(e.getMessage());}}).show();
 }
 private void numberList(List<PieceInventory> numbered,int page){
  a.page("Numaralı stok etiketleri");a.pageBack=this::hub;
  a.note("Parçanın üzerine aşağıdaki numarayı kalemle yazın. QR çıktısı zorunlu değildir.");
  int start=page*50,end=Math.min(numbered.size(),start+50);
  a.note(numbered.isEmpty()?"Numaralandırılacak parça bulunamadı.":(start+1)+"–"+end+" / "+numbered.size()+" parça");
  for(int i=start;i<end;i++){
   PieceInventory item=numbered.get(i);LinearLayout card=a.planCard(a.body,0xff14243b,0xff26455e,0xff578c9e);
   a.planLabel(card,item.number.isEmpty()?"Numara yok":item.number,25,0xff85e6b8);
   a.planLabel(card,item.profile+" · "+item.name+" · "+ShopDimensions.mm(item.length)+" mm · "+item.color+" · "+item.rack,14,0xffdff5ff);
  }
  if(page>0)a.button("Önceki",()->numberList(numbered,page-1));if(end<numbered.size())a.button("Sonraki",()->numberList(numbered,page+1));
  a.button("Stok menüsüne dön",this::hub);
 }
 private void readNumberPhoto(android.net.Uri uri){
  LinearLayout target=a.body;
  com.google.mlkit.vision.text.TextRecognizer reader=com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS);
  try{
   com.google.mlkit.vision.common.InputImage image=com.google.mlkit.vision.common.InputImage.fromFilePath(a,uri);
   reader.process(image).addOnSuccessListener(result->{
    if(a.body!=target){reader.close();return;}
    java.util.Set<String> found=StockNumbering.readCandidates(result.getText());
    if(found.size()==1){reader.close();openQr(found.iterator().next());}
    else if(found.size()>1){reader.close();toast("Birden fazla parça numarası görüldü. Tek etiketi kameraya gösterin.");}
    else enhanceNumberPhoto(uri,target,reader);
   }).addOnFailureListener(e->{if(a.body==target)enhanceNumberPhoto(uri,target,reader);else reader.close();});
  }catch(Exception e){enhanceNumberPhoto(uri,target,reader);}
 }
 private void enhanceNumberPhoto(android.net.Uri uri,LinearLayout target,com.google.mlkit.vision.text.TextRecognizer reader){
  toast("Etiket farklı açılardan taranıyor…");
  new Thread(()->{
   java.util.List<android.graphics.Bitmap> images=new java.util.ArrayList<>();
   String shape="";
   android.graphics.Bitmap source=null;
   try{
    StockLabelPhoto.Result strong=StockLabelPhoto.enhance(a,uri);
    if(strong!=null){images.add(strong.bitmap);shape=strong.shape;}
    source=StockLabelPhoto.decode(a,uri);
    if(source!=null){
     android.graphics.Bitmap center=StockLabelPhoto.center(source);
     images.add(center);
     images.add(StockLabelPhoto.paleInk(center));
     if(source!=center){images.add(source);source=null;}else source=null;
    }
   }catch(Exception ignored){}finally{if(source!=null&&!images.contains(source))source.recycle();}
   final String fallback=shape;
   a.runOnUiThread(()->scanLabelPass(uri,target,reader,images,0,new java.util.LinkedHashSet<>(),fallback));
  },"stock-label-ink").start();
 }
 private void scanLabelPass(android.net.Uri uri,LinearLayout target,com.google.mlkit.vision.text.TextRecognizer reader,
    java.util.List<android.graphics.Bitmap> images,int pass,java.util.Set<String> ids,String shape){
  // Each bitmap is tried upright and in all right-angle rotations. Collect conflicts instead of guessing.
  if(a.body!=target||pass>=images.size()*4){
   for(android.graphics.Bitmap image:images)if(!image.isRecycled())image.recycle();
   reader.close();
   if(a.body!=target)return;
   if(!shape.isEmpty())ids.add(shape);
   if(ids.size()==1){openQr(ids.iterator().next());return;}
   offerLabelVision(uri,target,ids.size()>1);
   return;
  }
  int[] rotations={0,90,270,180};
  try{
   reader.process(com.google.mlkit.vision.common.InputImage.fromBitmap(images.get(pass/4),rotations[pass%4]))
    .addOnSuccessListener(result->ids.addAll(StockNumbering.readCandidates(result.getText())))
    .addOnCompleteListener(done->scanLabelPass(uri,target,reader,images,pass+1,ids,shape));
  }catch(RuntimeException e){scanLabelPass(uri,target,reader,images,pass+1,ids,shape);}
 }
 private void offerLabelVision(android.net.Uri uri,LinearLayout target,boolean conflict){
  new AlertDialog.Builder(a).setTitle(conflict?"Birden fazla olası numara":"El yazısı net okunamadı")
   .setMessage("Gemini ile ayrıntılı etiket okuma yapalım mı? Fotoğrafın orta alanı güvenli tarama sunucusuna gönderilir.")
   .setNegativeButton("Elle gir",null).setPositiveButton("Yapay zekâ ile oku",(d,w)->{
    toast("Yapay zekâ etiketi tarıyor…");
    String cookies=android.webkit.CookieManager.getInstance().getCookie(CutVisionClient.ENDPOINT);
    new Thread(()->{
     android.graphics.Bitmap photo=null,crop=null;
     try{
      photo=StockLabelPhoto.decode(a,uri);if(photo==null)throw new java.io.IOException();
      crop=StockLabelPhoto.center(photo);
      String number=CutVisionClient.scanStockLabel(crop,cookies);
      a.runOnUiThread(()->{if(a.body==target){if(number.isEmpty())toast("Tek bir kesin parça numarası bulunamadı.");else openQr(number);}});
     }catch(Exception e){a.runOnUiThread(()->{if(a.body==target)toast("Yapay zekâ taraması tamamlanamadı. Tek etiketi yeniden çekin veya elle girin.");});}
     finally{if(crop!=null&&crop!=photo)crop.recycle();if(photo!=null)photo.recycle();}
    },"stock-label-vision").start();
   }).show();
 }
 String remnantLabel(String source){return session==null?"":session.doc.optJSONObject("remnants").optString(source,"");}
 void addRemnant(String source,String brand,String system,String code,String name,String color,String rack,int length,java.util.function.Consumer<String> done){
  if(!account.equals(a.historyAccount())||!readable)throw new IllegalStateException("Stok erişimi yok.");
  String existing=remnantLabel(source);if(!existing.isEmpty()){done.accept(existing);return;}
  PieceInventory item=new PieceInventory(ProfileIdentity.code(code,name),PaintCutPlan.required(color,"Renk"),length,1,UUID.randomUUID().toString(),false,PaintCutPlan.required(brand,"Marka"),PaintCutPlan.required(system,"Sistem"),name,rack);
  List<PieceInventory> next=new ArrayList<>(items);next.add(item);
  save(next,source,item.id,ok->done.accept(ok?remnantLabel(source):""));
 }
}
