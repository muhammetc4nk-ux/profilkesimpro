package com.profilkesim.pro;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class PaintPreparationWorkshop {
 private final MainActivity a;
 private final SharedPreferences prefs;
 private final List<PaintCutPlan.Order> orders = new ArrayList<>();
 private final List<PaintCutPlan.Stock> inventory = new ArrayList<>();
 private CompanyStockSync.Session inventorySession;
 private boolean rawSaving;
 private boolean mix;
 private int defaultStock;
 PaintPreparationWorkshop(MainActivity activity) {
  a=activity;
  String account=a.historyAccount();
  String scope=java.util.UUID.nameUUIDFromBytes((account==null?"local":account).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
  prefs=a.getSharedPreferences("paint_preparation_v1_"+scope,0);
  mix=prefs.getBoolean("mix",true);
  defaultStock=StockPresets.normalize(prefs.getInt("default_stock_mm",6000));
  try {
   JSONArray saved=new JSONArray(prefs.getString("orders","[]"));
   for(int i=0;i<saved.length();i++) {
    JSONObject j=saved.getJSONObject(i);
    PaintCutPlan.Order o=new PaintCutPlan.Order();
    o.customer=j.getString("customer"); o.brand=j.getString("brand"); o.system=j.getString("system"); o.color=j.getString("color");
    o.included=j.optBoolean("included",true);JSONArray docs=j.optJSONArray("archiveDocuments");if(docs!=null)for(int d=0;d<docs.length();d++)o.archiveDocuments.add(docs.optString(d));
    JSONArray rows=j.getJSONArray("rows");
    for(int k=0;k<rows.length();k++) {
     JSONObject r=rows.getJSONObject(k);
     o.rows.add(new PaintCutPlan.Row(r.getString("code"),r.getString("name"),r.getInt("net"),r.getInt("qty"),r.getInt("stock")));
    }
    orders.add(o);
   }
  } catch(org.json.JSONException error) { toast("Boyaya hazırlık listelerinin bir bölümü okunamadı."); }
 }
 private void loadRaw(CompanyStockSync.Session session){
  inventorySession=session;inventory.clear();
  try {
   JSONArray saved=session.doc.getJSONArray("raw");
   for(int i=0;i<saved.length();i++){
    JSONObject j=saved.getJSONObject(i);
    PaintCutPlan.Stock stock=new PaintCutPlan.Stock(j.getString("brand"),j.optString("system",""),j.getString("code"),j.optString("name",""),j.getInt("length"),j.getInt("qty"),j.optString("note",""));
    stock.available=j.optBoolean("available",true);inventory.add(stock);
   }
  }catch(org.json.JSONException error){throw new IllegalStateException("Firma ham stok kaydı okunamadı.");}
 }
 private void saveRaw(){
  if(rawSaving)return;
  try{
   JSONArray stocks=new JSONArray();
   for(PaintCutPlan.Stock s:inventory) stocks.put(new JSONObject().put("brand",s.brand).put("system",s.system).put("name",s.name).put("code",s.code).put("length",s.length).put("qty",s.qty).put("note",s.note).put("available",s.available));
   JSONObject doc=new JSONObject(inventorySession.doc.toString()).put("raw",stocks);
   rawSaving=true;LinearLayout target=a.body;a.companyStock().save(inventorySession,doc,result->{rawSaving=false;loadRaw(result);if(a.body==target)showInventory();},error->{rawSaving=false;toast(error);if(a.body==target)showInventory();});
  }catch(Exception e){toast("Stok kaydedilemedi.");showInventory();}
 }
 private void save() {
  try {
   JSONArray all=new JSONArray();
   for(PaintCutPlan.Order o:orders) {
    JSONObject j=new JSONObject();
    j.put("customer",o.customer).put("brand",o.brand).put("system",o.system).put("color",o.color).put("included",o.included);
    JSONArray rows=new JSONArray();
    for(PaintCutPlan.Row r:o.rows) rows.put(new JSONObject().put("code",r.code).put("name",r.name).put("net",r.net).put("qty",r.qty).put("stock",r.stock));
    j.put("archiveDocuments",new JSONArray(o.archiveDocuments));j.put("rows",rows); all.put(j);
   }
   prefs.edit().putString("orders",all.toString()).putBoolean("mix",mix).putInt("default_stock_mm",defaultStock).apply();
   PaintProfileHistory.remember(a);
  } catch(org.json.JSONException error) { toast("Liste kaydedilemedi."); }
 }
 private void toast(String message) { Toast.makeText(a,message,Toast.LENGTH_LONG).show(); }
 private String value(EditText e) { return e.getText().toString().trim(); }
 private LinearLayout card() { return a.planCard(a.body,0xff14243b,0xff26455e,0xff578c9e); }
 private void label(LinearLayout card,String value,int size) { a.planLabel(card,value,size,0xffe0f5ff); }
 private void check(LinearLayout card,String label,boolean checked,java.util.function.Consumer<Boolean> listener) {
  CheckBox c=new CheckBox(a); c.setText(label); c.setTextColor(0xffeafaff); c.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff5af4ca)); c.setChecked(checked);
  c.setOnCheckedChangeListener((v,b)->listener.accept(b)); card.addView(c);
 }
 private void applyNewStockLength(int mm){
  StockPresets.require(mm);
  int changed=PaintCutPlan.applyStockPreset(orders,mm);
  defaultStock=mm;
  save();show();
  toast(changed+" profil satırına "+mm+" mm ham stok boyu uygulandı.");
 }
 void show() {
  a.page("Boyaya hazırlanacak malzemeler"); a.pageBack=a::home;
  a.note("50 mm boyama payı / parça · 5 mm testere payı / kesim. Ölçüleri boyama payı eklemeden girin.");
  LinearLayout mode=card();
  check(mode,"Aynı sistem ve profilde farklı renkleri birleştir (az fire)",mix,b->{mix=b;save();});
  label(mode,"Tüm listelerin yeni ham stok boyu",17);
  label(mode,"Varsayılan: "+defaultStock+" mm · Eldeki gerçek stok boyları değişmez.",14);
  LinearLayout presetRow=new LinearLayout(a);presetRow.setOrientation(LinearLayout.HORIZONTAL);mode.addView(presetRow);
  for(int mm:new int[]{6000,7000}){
   android.widget.Button choose=a.button(presetRow,mm+" mm",()->{
    applyNewStockLength(mm);
   });
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,a.dp(54),1);p.setMargins(a.dp(3),a.dp(4),a.dp(3),a.dp(4));choose.setLayoutParams(p);
  }
  EditText customStock=a.input(mode,"Özel ham stok boyu (mm)",String.valueOf(defaultStock));
  customStock.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  a.button(mode,"Özel boyu tüm listelere uygula",()->{try{applyNewStockLength(StockPresets.parse(value(customStock)));}catch(IllegalArgumentException error){customStock.setError(error.getMessage());}});
  a.button("Stok ve Raf Yönetimi",()->a.openPieceInventory(()->new PaintPreparationWorkshop(a).show()));
  a.button("Belgelerden müşteri listeleri oluştur (çoklu fotoğraf / PDF)",()->a.openPaintCutReview(this::importDocuments,this::show));
  a.button("+ Müşteri / sistem listesi ekle",()->metadata(null));
  for(PaintCutPlan.Order o:orders) {
   LinearLayout c=card();
   label(c,o.customer.isEmpty()?"Müşteri adı eksik":o.customer,19); label(c,(o.brand.isEmpty()?"Marka eksik":o.brand)+" · "+(o.system.isEmpty()?"Sistem eksik":o.system)+" · Renk "+(o.color.isEmpty()?"eksik":o.color),15);
   int count=0; for(PaintCutPlan.Row r:o.rows) count+=r.qty;
   label(c,o.rows.size()+" profil satırı · "+count+" parça",14);
   check(c,"Toplu plana dahil et",o.included,b->{o.included=b;save();});
   a.button(c,"Listeyi aç / düzenle",()->detail(o));
   a.button(c,"Listeyi sil",()->new AlertDialog.Builder(a).setMessage(o.customer+" · "+o.system+" listesi silinsin mi?")
    .setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(d,w)->{orders.remove(o);save();show();}).show());
  }
  a.button("Seçili listeleri optimize et",this::optimize);
  a.button("Ana menü",a::home);
 }
 private void metadata(PaintCutPlan.Order existing) {
  PaintCutPlan.Order o=existing==null?new PaintCutPlan.Order():existing;
  a.page(existing==null?"Yeni müşteri / sistem listesi":"Liste bilgilerini düzenle"); a.pageBack=existing==null?this::show:()->detail(o);
  EditText customer=a.input("Müşteri adı / proje",o.customer);
  EditText brand=a.input("Profil markası (örn. Albert Genau)",o.brand);
  EditText system=a.input("Sistem (örn. SlideMaster Twin)",o.system);
  EditText color=a.input("Renk kodu / adı (örn. 7039)",o.color);
  if(existing==null) a.note("Her müşteri ve her farklı renkli sistem için ayrı liste açın.");
  a.button("Kaydet ve kesim listesine geç",()->{
   try {
    String c=PaintCutPlan.required(value(customer),"Müşteri"),b=PaintCutPlan.required(value(brand),"Marka"),s=PaintCutPlan.required(value(system),"Sistem"),r=PaintCutPlan.required(value(color),"Renk kodu");
    o.customer=c; o.brand=b; o.system=s; o.color=r;
    if(existing==null) orders.add(o);
    save();detail(o);
   } catch(IllegalArgumentException error) {toast(error.getMessage());}
  });
  a.button("Geri dön",a.pageBack);
 }
 private void detail(PaintCutPlan.Order o) {
  a.page(o.customer+" · Boyaya hazırlık"); a.pageBack=this::show;
  a.note(o.brand+" · "+o.system+" · Renk "+o.color);
  a.button("Müşteri, sistem ve renk bilgilerini düzenle",()->metadata(o));
  a.button("Fotoğraf / PDF tara ve profil satırlarını ekle",()->a.openPaintCutReview(photos->importRows(o,photos),()->detail(o)));
  a.button("+ Toplu elle ölçü gir (tek profil)",()->bulkRows(o));
  a.button("+ Elle profil ekle",()->editRow(o,null));
  for(PaintCutPlan.Row r:o.rows) {
   LinearLayout c=card();
   label(c,r.code+" · "+r.name,17);
   label(c,ShopDimensions.mm(r.net)+" mm + 50 mm = "+ShopDimensions.mm(r.net+PaintCutPlan.ALLOWANCE)+" mm × "+r.qty+" adet",15);
   label(c,"Ham stok: "+ShopDimensions.mm(r.stock)+" mm · Renk "+o.color,14);
   a.button(c,"Düzenle",()->editRow(o,r));
   a.button(c,"Satırı kaldır",()->{o.rows.remove(r);save();detail(o);});
  }
  a.button("Listelere dön",this::show);
 }
 private void bulkRows(PaintCutPlan.Order o) {
  a.page("Toplu boyama kesimleri");a.pageBack=()->detail(o);
  EditText code=a.input("Tüm kesimlerin profil kodu","");
  EditText name=a.input("Profil adı (isteğe bağlı)","");
  EditText stock=a.input("Ham stok boyu (mm)",String.valueOf(defaultStock));
  EditText text=a.input("Her satıra net ölçü × adet","");
  text.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
  text.setGravity(android.view.Gravity.TOP);text.setLayoutParams(new LinearLayout.LayoutParams(-1,a.dp(170)));
  text.setHint("1200 x 4\n850 x 2\n1000");
  a.note("Tek profil için çok sayıda ölçü yazabilir veya Excel'den yapıştırabilirsiniz. 50 mm boyama payı otomatik eklenir.");
  a.button("Tüm ölçüleri kaydet",()->{
   try {
    String profile=PaintCutPlan.required(value(code),"Profil kodu");
    int raw=ShopDimensions.tenths(value(stock),"Stok boyu");
    List<PaintCutPlan.Row> added=new ArrayList<>();
    for(ManualCutInput.Cut cut:ManualCutInput.parse(value(text))){
     if(!cut.left.equals("0")||!cut.right.equals("0"))throw new IllegalArgumentException("Boyama hazırlığında yalnızca net ölçü ve adet girin.");
     PaintCutPlan.Row row=new PaintCutPlan.Row(profile,value(name),cut.length,cut.quantity,raw);
     PaintCutPlan.validate(row);added.add(row);
    }
    if(added.isEmpty())throw new IllegalArgumentException("En az bir ölçü girin.");
    o.rows.addAll(added);save();detail(o);
   }catch(IllegalArgumentException error){toast(error.getMessage());}
  });
  a.button("Vazgeç",()->detail(o));
 }
 private void editRow(PaintCutPlan.Order o,PaintCutPlan.Row old) {
  a.page("Boyama kesim ölçüsü"); a.pageBack=()->detail(o);
  EditText code=a.input("Profil kodu",old==null?"":old.code);
  EditText name=a.input("Profil adı",old==null?"":old.name);
  EditText net=a.input("Net ölçü (mm) · boyama payı hariç",old==null?"":ShopDimensions.mm(old.net));
  EditText qty=a.input("Kesim adedi",old==null?"1":String.valueOf(old.qty));
  EditText stock=a.input("Ham stok boyu (mm)",old==null?String.valueOf(defaultStock):ShopDimensions.mm(old.stock));
  for(EditText field:new EditText[]{net,stock}) field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  qty.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  a.note("Kesim ölçüsüne otomatik 50 mm eklenir. Testere payı ayrıca 5 mm düşülür.");
  a.button("Satırı kaydet",()->{
   try {
    PaintCutPlan.Row r=new PaintCutPlan.Row(value(code),value(name),ShopDimensions.tenths(value(net),"Net ölçü"),MainActivity.cutNumber(value(qty),"Adet"),ShopDimensions.tenths(value(stock),"Stok boyu"));
    PaintCutPlan.validate(r);
    if(old==null) o.rows.add(r); else o.rows.set(o.rows.indexOf(old),r);
    save();detail(o);
   } catch(IllegalArgumentException error){toast(error.getMessage());}
  });
  a.button("Vazgeç",()->detail(o));
 }
 private List<PaintCutPlan.Row> convertRows(List<MainActivity.CutRow> rows) {
  List<PaintCutPlan.Row> added=new ArrayList<>();
  for(MainActivity.CutRow row:rows) {
   if(row.draft==null)continue;
   int qty=MainActivity.cutNumber(row.draft[1],"Adet");if(qty==0)continue;
   int net=ShopDimensions.tenths(row.draft[0],"Net ölçü");
   PaintCutPlan.Row r=new PaintCutPlan.Row(row.code.trim(),row.name,net,qty,defaultStock*ShopDimensions.PER_MM);
   PaintCutPlan.required(r.code,"Profil kodu");
   if(net<=0||qty<=0||qty>1000||r.code.matches("[0-9]{3}"))throw new IllegalArgumentException("Profil kodunu, ölçüsünü ve adedi doğrulayın: "+r.code);
   added.add(r);
  }
  return added;
 }
 private void importRows(PaintCutPlan.Order o,Map<Integer,List<MainActivity.CutRow>> photos) {
  List<PaintCutPlan.Row> added=new ArrayList<>();
  for(List<MainActivity.CutRow> rows:photos.values())added.addAll(convertRows(rows));
  if(added.isEmpty())throw new IllegalArgumentException("Aktarılacak pozitif adetli profil bulunamadı.");
  o.rows.addAll(added);List<String> docs=new ArrayList<>(o.archiveDocuments);for(int n:photos.keySet())docs.add(a.archiveDocument(n));o.archiveDocuments.clear();o.archiveDocuments.addAll(java.util.Arrays.asList(ArchiveDocuments.bounded(docs)));save();detail(o);
 }
 private void importDocuments(Map<Integer,List<MainActivity.CutRow>> photos) {
  List<PaintCutPlan.Order> created=new ArrayList<>();
  for(Map.Entry<Integer,List<MainActivity.CutRow>> photo:photos.entrySet()){
   List<MainActivity.CutRow> rows=photo.getValue();
   List<PaintCutPlan.Row> cuts=convertRows(rows);
   if(cuts.isEmpty())continue;
   MainActivity.CutRow first=rows.get(0);
   PaintCutPlan.Order o=new PaintCutPlan.Order();
   o.customer=first.paintCustomer;o.brand=first.manufacturer;o.system=first.system;o.color=first.paintColor;
   o.rows.addAll(cuts);String doc=a.archiveDocument(photo.getKey());if(!doc.isEmpty())o.archiveDocuments.add(doc);created.add(o);
  }
  if(created.isEmpty())throw new IllegalArgumentException("Aktarılacak profil satırı bulunamadı.");
  orders.addAll(created);save();show();
  toast(created.size()+" ayrı belge listesi oluşturuldu. Müşteri, sistem ve renk bilgilerini kontrol edin.");
 }
 private Runnable inventoryBack=this::show;
 void showInventoryFrom(Runnable back){inventoryBack=back;showInventory();}
 private void showInventory() {
  a.page("Firma ham boy stokları");a.pageBack=inventoryBack;a.note("Ortak stok yükleniyor…");LinearLayout target=a.body;
  a.companyStock().load(a.historyAccount(),session->{if(a.body==target){loadRaw(session);showInventoryLoaded();}},error->{if(a.body==target){a.note(error);a.button("Firma oluştur / davetler",()->new CompanyMembershipWorkshop(a,inventoryBack).open());a.button("Tekrar dene",this::showInventory);a.button("Geri dön",inventoryBack);}});
 }
 private void showInventoryLoaded(){
  a.page("Ham boy stokları");a.pageBack=inventoryBack;a.note("Firma: "+inventorySession.name);
  a.note("Sadece kullanılabilir, boyanmamış ham profil ve artık boyları girin. Optimizasyon marka, sistem ve profil kodu eşleşen mevcut stokları öncelikli kullanır. Kesim gerçekleşince stok adedini burada güncelleyin; plan hazırlamak stok düşmez.");
  a.button("+ Eldeki malzeme ekle",()->editStock(null));
  if(!prefs.getBoolean("company_raw_imported",false)&&!prefs.getString("inventory","[]").equals("[]"))a.button("Eski ham stokları firmaya aktar",this::importRaw);
  for(PaintCutPlan.Stock stock:inventory) {
   LinearLayout c=card();label(c,stock.brand+" · "+stock.system+" · "+stock.code+" · "+stock.name,17);
   label(c,ShopDimensions.mm(stock.length)+" mm × "+stock.qty+" boy",15);
   if(stock.system.isEmpty())label(c,"Sistem doğrulanana kadar önerilmez.",14);
   if(!stock.note.isEmpty())label(c,"Not: "+stock.note,14);
   check(c,"Kullanılabilir ham stok",stock.available,b->{if(!rawSaving){stock.available=b;saveRaw();}});
   a.button(c,"Düzenle",()->editStock(stock));
   a.button(c,"Kaldır",()->new AlertDialog.Builder(a).setMessage("Stok kaydı silinsin mi?").setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(d,w)->{if(!rawSaving){inventory.remove(stock);saveRaw();}}).show());
  }
  a.button("Geri dön",inventoryBack);
 }
 private void importRaw(){
  new AlertDialog.Builder(a).setTitle("Eski ham stokları "+inventorySession.name+" ile paylaş?")
   .setMessage("Telefonunuzdaki eski ham stoklar firma çalışanlarına açılır. Aynı fiziksel stok zaten girildiyse aktarmayın.").setNegativeButton("Vazgeç",null).setPositiveButton("Aktar",(d,w)->{
    if(rawSaving)return;
    try{JSONArray merged=new JSONArray(inventorySession.doc.getJSONArray("raw").toString());JSONArray legacy=new JSONArray(prefs.getString("inventory","[]"));for(int i=0;i<legacy.length();i++)merged.put(legacy.getJSONObject(i));
     JSONObject doc=new JSONObject(inventorySession.doc.toString()).put("raw",merged);rawSaving=true;
     a.companyStock().save(inventorySession,doc,result->{rawSaving=false;prefs.edit().putBoolean("company_raw_imported",true).apply();showInventory();},error->{rawSaving=false;toast(error);showInventory();});
    }catch(Exception error){toast("Eski ham stok okunamadı.");}
   }).show();
 }
 private void editStock(PaintCutPlan.Stock old) {
  a.page("Eldeki ham profil kaydı");a.pageBack=this::showInventory;
  EditText brand=a.input("Marka",old==null?"":old.brand);
  EditText system=a.input("Sistem (eşikli / eşiksiz)",old==null?"":old.system);
  EditText code=a.input("Profil kodu",old==null?"":old.code);
  EditText name=a.input("Profil adı",old==null?"":old.name);
  a.button("Geçmişten profil seç",()->PaintProfileHistory.choose(a,brand,system,code,name));
  EditText length=a.input("Kullanılabilir uzunluk (mm)",old==null?"":ShopDimensions.mm(old.length));
  EditText qty=a.input("Kaç boy / parça var?",old==null?"1":String.valueOf(old.qty));
  EditText note=a.input("Not / raf / depo konumu",old==null?"":old.note);
  length.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  qty.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  a.button("Stok kaydet",()->{
   try {
    PaintCutPlan.Stock s=new PaintCutPlan.Stock(value(brand),PaintCutPlan.required(value(system),"Sistem"),value(code),value(name),ShopDimensions.tenths(value(length),"Kullanılabilir uzunluk"),MainActivity.cutNumber(value(qty),"Adet"),value(note));
    PaintCutPlan.validateStock(s);
    if(old==null)inventory.add(s);else{s.available=old.available;inventory.set(inventory.indexOf(old),s);}
    saveRaw();
   }catch(IllegalArgumentException error){toast(error.getMessage());}
  });
  a.button("Geri dön",this::showInventory);
 }
 private String[] archiveDocs(){List<String> docs=new ArrayList<>();for(PaintCutPlan.Order o:orders)if(o.included)docs.addAll(o.archiveDocuments);return ArchiveDocuments.bounded(docs);}
 private void optimize() {
  a.page("Firma stok kontrolü");a.pageBack=this::show;a.note("Ortak stok yükleniyor…");LinearLayout target=a.body;
  a.companyStock().load(a.historyAccount(),session->{if(a.body==target){loadRaw(session);optimizeLoaded();}},error->{if(a.body==target){a.note(error);a.button("Firma oluştur / davetler",()->new CompanyMembershipWorkshop(a,this::show).open());a.button("Stok kullanmadan optimize et",()->{inventory.clear();inventorySession=null;optimizeLoaded();});a.button("Tekrar dene",this::optimize);a.button("Geri dön",this::show);}});
 }
 private void optimizeLoaded(){optimizeLoaded(true);}
 private void optimizeLoaded(boolean checkUnknown){
  final List<PaintCutPlan.Group> groups;
  final List<PieceInventory> colored;
  try {
   groups=PaintCutPlan.combine(orders,mix);
   String account=a.historyAccount();
   colored=inventorySession==null?new ArrayList<>():new PieceInventoryWorkshop(a,this::show,account,inventorySession).snapshot();
  }catch(RuntimeException error){toast(error.getMessage());return;}
  if(checkUnknown&&inventorySession!=null){List<ProfileIdentity.Candidate> candidates=ProfileIdentity.candidates(groups,colored);if(!candidates.isEmpty()){reviewUnknown(candidates);return;}}
  List<PaintCutPlan.Stock> stocks=new ArrayList<>();
  for(PaintCutPlan.Stock s:inventory){PaintCutPlan.Stock copy=new PaintCutPlan.Stock(s.brand,s.system,s.code,s.name,s.length,s.qty,s.note);copy.available=s.available;stocks.add(copy);}
  boolean mixed=mix;
  a.page("Boyaya hazırlık · Stok kontrolü");a.pageBack=this::show;
  a.note("Elinizdeki renkli parçalar firesiz kullanım için kontrol ediliyor…");
  LinearLayout target=a.body;
  new Thread(()->{
   try{
    List<PaintCutPlan.Reuse> choices=PaintCutPlan.proposeReuse(groups,colored);
    a.runOnUiThread(()->{
     if(a.isFinishing()||a.isDestroyed()||a.body!=target)return;
     if(choices.isEmpty()){calculate(groups,stocks,mixed,new ArrayList<>());return;}
     reviewReuse(groups,stocks,mixed,choices);
    });
   }catch(RuntimeException error){a.runOnUiThread(()->{if(!a.isFinishing()&&!a.isDestroyed()&&a.body==target){toast(error.getMessage());show();}});}
  },"paint-piece-check").start();
 }
 private void reviewUnknown(List<ProfileIdentity.Candidate> candidates){
  a.page("Stokta kodu bilinmeyen parçalar");a.pageBack=this::show;
  a.note("Benzer isimli, aynı marka ve sistemde uygun boylu stok bulundu. Sadece gerçek kesitini doğrulayabildiğiniz parçaları eşleştirin; isim benzerliği yeterli değildir.");
  int limit=Math.min(candidates.size(),50);
  for(int i=0;i<limit;i++){
   ProfileIdentity.Candidate candidate=candidates.get(i);PieceInventory item=candidate.item;PaintCutPlan.Group group=candidate.group;
   LinearLayout panel=card();label(panel,item.number+" · "+item.name,18);
   label(panel,item.brand+" · "+item.system+" · "+ShopDimensions.mm(item.length)+" mm · "+item.color+" · Raf "+item.rack,14);
   label(panel,"Olası eşleşme: "+group.code+" · "+group.profileName,16);
   a.button(panel,"Kesiti doğrula ve kodu kaydet",()->new AlertDialog.Builder(a).setTitle("Profil kodu "+group.code+" doğru mu?")
    .setMessage("Fiziksel "+item.number+" parçasının kesiti, marka ve sistemi belgedeki "+group.code+" profiliyle tamamen aynı mı? Doğrulanırsa ortak firma stoğunda kalıcı güncellenir.")
    .setNegativeButton("Hayır",null).setPositiveButton("Evet, doğruladım",(d,w)->{
     new PieceInventoryWorkshop(a,this::show,a.historyAccount(),inventorySession).confirmIdentity(item,group.code,ok->{if(ok)optimize();else show();});
    }).show());
  }
  if(candidates.size()>limit)a.note("İlk 50 aday gösteriliyor. Diğerlerini stokta Kod doğrulaması bekleyenler bölümünden inceleyin.");
  a.button("Doğrulamadan devam et",()->optimizeLoaded(false));a.button("Geri dön",this::show);
 }
 private void reviewReuse(List<PaintCutPlan.Group> groups,List<PaintCutPlan.Stock> stocks,boolean mixed,List<PaintCutPlan.Reuse> choices){
  a.page("Elinizde kullanılabilir parça var");a.pageBack=this::show;
  a.note(choices.size()+" firesiz parça bulundu. Kullanılacakları seçin; onaylananlar otomatik Kesilen arşivine taşınır. Profil kesitini, markayı ve yeniden boyamaya uygunluğu doğrulayın.");
  // The dialog list is virtualized, including large inventories.
  String[] labels=new String[choices.size()];
  boolean[] selected=new boolean[choices.size()];
  for(int i=0;i<choices.size();i++){
   PaintCutPlan.Reuse reuse=choices.get(i);
   StringBuilder label=new StringBuilder(reuse.group.brand+" · "+reuse.group.system+" · "+reuse.group.code+" · "+ShopDimensions.mm(reuse.item.length)+" mm · Mevcut renk: "+reuse.item.color+(reuse.item.number.isEmpty()?"":" · Etiket: "+reuse.item.number)+(reuse.item.rack.isEmpty()?"":" · Raf: "+reuse.item.rack));
   for(PaintCutPlan.Piece piece:reuse.pieces)label.append("\n").append(ShopDimensions.mm(piece.cut)).append(" mm · ").append(piece.label);
   label.append("\nFire: 0 mm · ").append(reuse.kerf==0?"Kesim gerekmez":"5 mm/kesim testere payı dahil");
   labels[i]=label.toString();
  }
  a.button("Parçaları tek tek seç",()->new AlertDialog.Builder(a)
   .setTitle("Elinde parça var, kullanmak istiyor musun?")
   .setMultiChoiceItems(labels,selected,(d,i,checked)->selected[i]=checked)
   .setPositiveButton("Seçilenleri kullan",(d,w)->{
    List<PaintCutPlan.Reuse> accepted=new ArrayList<>();
    for(int i=0;i<selected.length;i++)if(selected[i])accepted.add(choices.get(i));
    calculate(groups,stocks,mixed,accepted);
   }).setNegativeButton("Hiçbirini kullanma",(d,w)->calculate(groups,stocks,mixed,new ArrayList<>()))
   .setNeutralButton("Vazgeç",null).show());
  a.button("Tümünü kullan",()->new AlertDialog.Builder(a)
   .setTitle("Tüm firesiz parçaları kullan?")
   .setMessage("Profil kesitleri ve yeniden boyamaya uygunluğu kontrol edildi mi? "+choices.size()+" parça kullanılacak.")
   .setPositiveButton("Evet, stoktan düş",(d,w)->calculate(groups,stocks,mixed,choices)).setNegativeButton("Vazgeç",null).show());
  a.button("Hiçbirini kullanma",()->calculate(groups,stocks,mixed,new ArrayList<>()));
  a.button("Geri dön",this::show);
 }
 private void calculate(List<PaintCutPlan.Group> groups,List<PaintCutPlan.Stock> stocks,boolean mixed,List<PaintCutPlan.Reuse> accepted){
  a.page("Boyaya hazırlık · Stok optimizasyonu");a.pageBack=this::show;
  a.note("Seçiminize göre eldeki malzemeler ve gerekli yeni boylar hesaplanıyor…");
  LinearLayout target=a.body;
  final String account=a.historyAccount();
  new Thread(()->{
   try {
    List<MainActivity.ProfileCutPlan> plans=new ArrayList<>();
    int oldBars=0,newBars=0;long oldLength=0,newLength=0,coloredLength=0;
    for(PaintCutPlan.Reuse reuse:accepted){
     MainActivity.ProfileCutPlan p=new MainActivity.ProfileCutPlan(reuse.group.code,reuse.group.name+" · ELDEKİ RENKLİ PARÇA · Mevcut renk: "+reuse.item.color+(reuse.item.number.isEmpty()?"":" · Etiket: "+reuse.item.number)+(reuse.item.rack.isEmpty()?"":" · Raf: "+reuse.item.rack),reuse.item.length,null);
     p.kerfOverride=reuse.kerf;
     p.stockBrand=reuse.item.brand;p.stockSystem=reuse.item.system;p.stockName=reuse.item.name;p.stockColor=reuse.item.color;
     p.fixedBars=java.util.Collections.singletonList(reuse.bar());
     for(PaintCutPlan.Piece piece:reuse.pieces){
      p.pieces.add(piece.cut);
      p.details.add(new TemaCutBatch.Piece(piece.label,piece.cut,"Net "+ShopDimensions.mm(piece.net)+" + 50 mm boyama · "+(reuse.kerf==0?"Hazır parça, kesim yok":"Fire 0 mm")));
     }
     coloredLength+=reuse.item.length;plans.add(p);
    }
    for(PaintCutPlan.Allocation allocation:PaintCutPlan.allocate(PaintCutPlan.remainingAfterReuse(groups,accepted),stocks)) {
     PaintCutPlan.Group group=allocation.group;
     PaintCutPlan.Stock stock=allocation.stock;
     String material=stock==null?"YENİ STOK":"ELDEKİ STOK"+(stock.note.isEmpty()?"":" · Not: "+stock.note);
     MainActivity.ProfileCutPlan p=new MainActivity.ProfileCutPlan(group.code,group.name+" · "+material,allocation.length(),null);
     p.fixedBars=allocation.bars;
     p.stockBrand=group.brand;p.stockSystem=group.system;p.stockName=group.name;p.stockColor="HAM / Boyasız";p.existingRaw=stock!=null;
     for(PaintCutPlan.Piece piece:allocation.pieces) {
      p.pieces.add(piece.cut);
      p.details.add(new TemaCutBatch.Piece(piece.label,piece.cut,"Net "+ShopDimensions.mm(piece.net)+" + 50 mm boyama"));
     }
     if(stock==null){newBars+=allocation.bars.size();newLength+=(long)allocation.length()*allocation.bars.size();}
     else{oldBars+=allocation.bars.size();oldLength+=(long)allocation.length()*allocation.bars.size();}
     plans.add(p);
    }
    String source=PaintCutPlan.TITLE+" · 50 mm/parça · Testere 5 mm/kesim (hazır parçada 0) · "+(mixed?"Renkler aynı ham profilde birleştirildi":"Renkler ayrı ham boylarda")
     +" · Onaylı renkli parça: "+accepted.size()+" adet / "+OptimizationStockUsage.metres(coloredLength)
     +" · Eldeki stok: "+oldBars+" boy / "+OptimizationStockUsage.metres(oldLength)+" · Yeni gerekli stok: "+newBars+" boy / "+OptimizationStockUsage.metres(newLength)
     +" · Onaylı renkli parçalar stoktan düşüldü; ham stok kayıtlarını kullanım sonrası güncelleyin.";
    a.runOnUiThread(()->{
     if(a.isFinishing()||a.isDestroyed()||a.body!=target)return;
     try{
      if(!accepted.isEmpty()){
       if(account==null||!account.equals(a.historyAccount()))throw new IllegalStateException("Hesap değişti; optimizasyonu yeniden başlatın.");
       new PieceInventoryWorkshop(a,this::show,account,inventorySession).consume(accepted,ok->{if(a.body!=target)return;if(!ok){show();return;}toast(accepted.size()+" adet eldeki parça Kesilen arşivine taşındı.");a.showPaintOptimization(plans,PaintCutPlan.KERF,source,this::show,archiveDocs());});return;
      }
      if(!accepted.isEmpty())toast(accepted.size()+" adet eldeki parça Kesilen arşivine taşındı.");
      a.showPaintOptimization(plans,PaintCutPlan.KERF,source,this::show,archiveDocs());
     }catch(RuntimeException error){toast(error.getMessage());show();}
    });
   }catch(RuntimeException error){a.runOnUiThread(()->{if(!a.isFinishing()&&!a.isDestroyed()&&a.body==target){toast(error.getMessage());show();}});}
  },"paint-stock-optimization").start();
 }
}
