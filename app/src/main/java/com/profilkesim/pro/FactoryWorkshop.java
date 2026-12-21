package com.profilkesim.pro;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.*;
import android.net.Uri;
import android.util.Base64;
import android.speech.tts.TextToSpeech;
import org.json.*;
import java.io.ByteArrayOutputStream;
import java.util.*;

/** Shared, progressive workshop inventory: observations do not enter the measured stock until confirmed. */
final class FactoryWorkshop {
 private final MainActivity a;private final Runnable back;private CompanyStockSync.Session session;
 private boolean busy;private static final String[] STAGES={"Bekliyor","Malzeme hazırlanıyor","Kesim","İmalat","Cam bekleniyor","Kalite kontrol","Montaja hazır","Tamamlandı"};
 FactoryWorkshop(MainActivity a,Runnable back,CompanyStockSync.Session session){this.a=a;this.back=back;this.session=session;}
 private void toast(String s){Toast.makeText(a,s,Toast.LENGTH_LONG).show();}
 private JSONObject doc()throws JSONException{JSONObject d=new JSONObject(session.doc.toString());if(d.optJSONObject("factory")==null)d.put("factory",new JSONObject().put("groups",new JSONArray()).put("jobs",new JSONArray()));return d;}
 private JSONArray rows(String k){JSONObject f=session.doc.optJSONObject("factory");return f==null?new JSONArray():f.optJSONArray(k);}
 private JSONArray rows(JSONObject d,String k)throws JSONException{return d.getJSONObject("factory").getJSONArray(k);}
 private String s(JSONObject j,String k){return j.optString(k,"");}
 private String v(EditText e){return e.getText().toString().trim();}
 private String key(String s){return s.trim().replaceAll("\\s+"," ").toUpperCase(Locale.ROOT);}
 private boolean same(String x,String y){return key(x).equals(key(y));}
 private boolean profile(JSONObject x,JSONObject y,String codeKey){return !ProfileIdentity.unknown(s(x,"code"))&&same(s(x,"code"),s(y,codeKey))&&same(s(x,"brand"),s(y,"brand"))&&same(s(x,"system"),s(y,"system"))&&same(s(x,"color"),s(y,"color"));}
 private String label(JSONObject j){return s(j,"brand")+" · "+s(j,"system")+" · "+s(j,"name")+" · "+ProfileIdentity.display(s(j,"code"))+" · "+s(j,"color");}
 private String mm(int n){return ShopDimensions.mm(n)+" mm";}
 private int whole(EditText e,int lo,int hi){int n=Integer.parseInt(v(e));if(n<lo||n>hi)throw new IllegalArgumentException("Adet sınır dışında.");return n;}
 private int length(EditText e){int n=ShopDimensions.tenths(v(e),"Boy");if(n<=0)throw new IllegalArgumentException("Boy pozitif olmalı.");return n;}
 private String required(EditText e){String x=v(e);if(x.isEmpty())throw new IllegalArgumentException("Zorunlu alanları doldurun.");return x;}
 private void save(JSONObject d,Runnable done){
  if(busy)return;busy=true;LinearLayout target=a.body;
  a.companyStock().save(session,d,"factory",r->{busy=false;session=r;if(a.body==target)done.run();},err->{busy=false;if(a.body==target){toast(err);reload();}});
 }
 private void reload(){LinearLayout target=a.body;a.companyStock().load(session.account,r->{if(a.body==target){if(!r.company.equals(session.company)){back.run();return;}session=r;open();}},this::toast);}
 private void page(String t,Runnable previous){a.page(t);a.pageBack=previous;}
 void open(){
  page("OptiProfil Factory 360",back);
  JSONArray groups=rows("groups"),jobs=rows("jobs");int active=0,mine=0,done=0;
  for(int i=0;i<jobs.length();i++){JSONObject j=jobs.optJSONObject(i);if("Tamamlandı".equals(s(j,"stage")))done++;else{active++;if(session.account.equals(s(j,"worker")))mine++;}}
  a.note(session.name+" · "+(session.owner?"Firma yöneticisi":"Usta"));
  a.note(groups.length()+" ölçülmemiş profil grubu · "+active+" açık iş · "+mine+" benim işim · "+done+" tamamlanan");
  a.button("360° video ile profil / raf tara",()->groupForm(null,true));
  a.button("Dijital depo / fotoğraflı raflar",()->groups(""));
  a.button("Barkodsuz hızlı grup kaydı",()->groupForm(null));
  a.button("Malzeme bul · sesli / yazılı arama",()->search());
  a.button("Usta asistanı · işlerim",()->jobs(true));
  a.button("Firma iş emirleri / imalat aşamaları",()->jobs(false));
  if(session.owner)a.button("Yeni iş emri / usta ata",this::jobForm);
  a.button("Toplu ihtiyaç ve doğrulanmış stok",this::needs);
  a.button("Yenile",this::reload);a.button("Stok ve kesim optimizasyonuna dön",back);
  a.note("Telefonla raf yönlendirme ve fotoğraf kaydı. Ölçülmemiş gruplar tahminidir; gerçek boy ölçülmeden kesim önerisi yapılmaz.");
 }
 private void search(){
  page("Akıllı malzeme bulucu",this::open);EditText q=a.input("Profil kodu, sistem, renk veya raf","");
  a.button("Ara",()->groups(v(q)));a.button("Sesle ara",()->a.openStockSpeech(words->{q.setText(words);groups(words);}));
  a.button("Geri dön",this::open);
 }
 void openRack(String name){groups(name);}
 private void groups(String query){
  page("Dijital depo",this::open);a.note("Rafları fotoğraflı gruplar halinde kaydet. Adet 0 ise bilinmiyor; boy henüz ölçülmedi.");
  a.button("+ Raf / profil grubu",()->groupForm(null));a.button("Malzeme ara",this::search);
  JSONArray arr=rows("groups");int found=0;String q=ProfileIdentity.normalized(query);
  for(int i=0;i<arr.length();i++){
   JSONObject g=arr.optJSONObject(i);
   if(!q.isEmpty()&&!ProfileIdentity.normalized(label(g)+" "+s(g,"rack")+" "+s(g,"note")).contains(q))continue;
   if(++found>100){a.note("İlk 100 grup gösteriliyor; aramayla daraltın.");break;}
   LinearLayout card=a.planCard(a.body,0xff14243b,0xff26455e,0xff53d9c3);
   a.planLabel(card,"📍 "+s(g,"rack")+" · "+s(g,"name"),21,0xff8df4c9);
   a.planLabel(card,label(g)+" · "+(g.optInt("qty")==0?"Adet bilinmiyor":"Yaklaşık "+g.optInt("qty")+" adet")+" · Boy ölçülmedi",15,0xffe0f5ff);
   if(!s(g,"photo").isEmpty())try{byte[] bytes=Base64.decode(s(g,"photo"),Base64.DEFAULT);Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(b!=null){ImageView image=new ImageView(a);image.setImageBitmap(b);image.setAdjustViewBounds(true);image.setMaxHeight(a.dp(160));card.addView(image);}}catch(RuntimeException ignored){}
   if(g.optJSONArray("views")!=null&&g.optJSONArray("views").length()>0)a.button(card,"360° kayıtlı profil görüntüleri",()->ProfileVideoScan.showSaved(a,g.optJSONArray("views")));
   a.button(card,"Rafı bul / ölçülen parçayı kaydet",()->measure(g));
   a.button(card,"Grubu düzenle / fotoğraf yenile",()->groupForm(g));
   a.button(card,"Raf için QR yazdır",()->StockQr.print(a,Collections.singletonList(StockQr.rackLabel(s(g,"rack")))));
  }
  if(found==0)a.note("Ölçülmemiş grup bulunamadı.");
  JSONArray stock=session.doc.optJSONArray("pieces");int shown=0;
  for(int i=0;i<stock.length();i++){JSONObject p=stock.optJSONObject(i);if(p.optBoolean("cut"))continue;
   String desc=s(p,"brand")+" "+s(p,"system")+" "+s(p,"profile")+" "+s(p,"name")+" "+s(p,"color")+" "+s(p,"rack");
   if(q.isEmpty()||!ProfileIdentity.normalized(desc).contains(q))continue;
   if(++shown>30)break;a.note("Doğrulanmış: "+desc+" · "+mm(p.optInt("length"))+" × "+p.optInt("quantity"));
  }
  a.button("Geri dön",this::open);
 }
 private void photo(Uri uri,LinearLayout target,java.util.function.Consumer<String> done){
  toast("Fotoğraf hazırlanıyor…");
  new Thread(()->{Bitmap src=null,thumb=null;String result="";
   try{src=StockLabelPhoto.decode(a,uri);if(src!=null){float scale=Math.min(1f,480f/Math.max(src.getWidth(),src.getHeight()));thumb=Bitmap.createScaledBitmap(src,Math.max(1,Math.round(src.getWidth()*scale)),Math.max(1,Math.round(src.getHeight()*scale)),true);ByteArrayOutputStream out=new ByteArrayOutputStream();for(int quality=75;quality>=35;quality-=10){out.reset();thumb.compress(Bitmap.CompressFormat.JPEG,quality,out);if(out.size()<=85000){result=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);break;}}}}catch(Exception ignored){}finally{if(thumb!=null&&thumb!=src)thumb.recycle();if(src!=null)src.recycle();}
   final String data=result;a.runOnUiThread(()->{if(a.body==target){if(data.isEmpty())toast("Fotoğraf hazırlanamadı.");else done.accept(data);}});
  },"factory-photo").start();
 }
 private void groupForm(JSONObject old){groupForm(old,false);}
 private void groupForm(JSONObject old,boolean startVideo){
  page(old==null?"Yeni raf grubu":"Raf grubunu düzenle",()->groups(""));
  JSONObject g=old==null?new JSONObject():old;EditText rack=a.input("Raf no (A01, B02...) ",s(g,"rack")),brand=a.input("Marka (bilinmiyorsa boş)",s(g,"brand")),system=a.input("Sistem (bilinmiyorsa boş)",s(g,"system")),code=a.input("Profil kodu (bilinmiyorsa boş)",s(g,"code")),name=a.input("Profil adı / grup tarifi",s(g,"name")),color=a.input("Renk",s(g,"color")),qty=a.input("Yaklaşık adet (0 = bilinmiyor)",String.valueOf(g.optInt("qty"))),note=a.input("Raf tarifi / not",s(g,"note"));
  a.button("Katalogdan profil bul",()->PaintProfileHistory.chooseStock(a,brand,system,code,name,null));
  a.button("Kesit fotoğrafıyla profil adaylarını karşılaştır",()->a.captureProjectPhoto(uri->PaintProfileHistory.chooseStock(a,brand,system,code,name,uri)));
  final String[] picture={s(g,"photo")};final JSONArray[] views={g.optJSONArray("views")==null?new JSONArray():g.optJSONArray("views")};final TextView status=a.planLabel(a.body,picture[0].isEmpty()?"Raf fotoğrafı yok":"Raf fotoğrafı kayıtlı",15,0xffdff5ff);LinearLayout target=a.body;
  java.util.function.Consumer<Uri> pick=uri->photo(uri,target,encoded->{picture[0]=encoded;status.setText("Raf fotoğrafı hazır");});
  Runnable scanVideo=()->ProfileVideoScan.start(a,(video,selected)->{if(a.body!=target)return;views[0]=video.views();String image=ProfileVideoScan.selectedPhoto(selected);if(!image.isEmpty())picture[0]=image;status.setText(views[0].length()+" farklı video karesi hazır");PaintProfileHistory.chooseVideo(a,brand,system,code,name,selected,video.evidence);});
  a.note("360° tarama: tek profilin etrafını, uç kesitini ve varsa kodunu 8–25 saniye çekin.");
  a.button("360° video çek / galeriden tara",scanVideo);if(views[0].length()>0)a.button("Kaydedilen açılara bak",()->ProfileVideoScan.showSaved(a,views[0]));
  a.button("Raf fotoğrafı çek",()->a.captureProjectPhoto(uri->pick.accept(uri)));a.button("Galeriden raf fotoğrafı",()->a.pickGeminiPhoto(uri->pick.accept(uri)));
  a.button("Kaydet · boy ölçmeden",()->{try{
   JSONObject d=doc(),j=new JSONObject().put("id",old==null?UUID.randomUUID().toString():s(g,"id")).put("rack",required(rack)).put("brand",v(brand)).put("system",v(system)).put("code",v(code)).put("name",required(name)).put("color",v(color)).put("qty",whole(qty,0,20000)).put("note",v(note)).put("photo",picture[0]).put("views",views[0]);
   JSONArray list=rows(d,"groups");if(old==null)list.put(j);else replace(list,j);
   JSONArray racks=d.getJSONArray("racks");boolean exists=false;for(int i=0;i<racks.length();i++)if(racks.optString(i).equals(v(rack)))exists=true;if(!exists)racks.put(v(rack));
   save(d,()->groups(""));
  }catch(Exception e){toast("Raf adı, profil tarifi ve geçerli adet girin.");}});
  if(old!=null)a.button("Grubu kaldır",()->new AlertDialog.Builder(a).setTitle("Raf grubunu kaldır?").setMessage("Ölçülmüş stoklar silinmez.").setNegativeButton("Vazgeç",null).setPositiveButton("Kaldır",(d,w)->{try{JSONObject next=doc();JSONArray list=rows(next,"groups");for(int i=0;i<list.length();i++)if(s(list.getJSONObject(i),"id").equals(s(g,"id"))){list.remove(i);break;}save(next,()->groups(""));}catch(Exception e){toast("Kayıt değiştirilemedi.");}}).show());
  a.button("Geri dön",()->groups(""));if(startVideo)scanVideo.run();
 }
 private void replace(JSONArray array,JSONObject value)throws JSONException{for(int i=0;i<array.length();i++)if(s(array.getJSONObject(i),"id").equals(s(value,"id"))){array.put(i,value);return;}throw new IllegalArgumentException("Kayıt bulunamadı.");}
 private void addPiece(JSONObject d,JSONObject source,int len,int quantity)throws JSONException{
  int seq=d.getInt("number_sequence");JSONArray items=d.getJSONArray("pieces");
  for(int i=0;i<quantity;i++){if(seq>=999999999)throw new IllegalArgumentException("Etiket sınırı");items.put(new JSONObject().put("id",UUID.randomUUID().toString()).put("profile",ProfileIdentity.code(s(source,"code"),s(source,"name"))).put("brand",s(source,"brand")).put("system",s(source,"system")).put("name",s(source,"name")).put("color",s(source,"color")).put("rack",s(source,"rack")).put("length",len).put("quantity",1).put("cut",false).put("number",StockNumbering.format(++seq)));}d.put("number_sequence",seq);
 }
 private void measure(JSONObject g){
  page("Raf "+s(g,"rack")+" · gerçek boy",()->groups(""));a.note(label(g));
  EditText brand=a.input("Marka",s(g,"brand")),system=a.input("Sistem",s(g,"system")),code=a.input("Doğrulanmış profil kodu",s(g,"code")),name=a.input("Profil adı",s(g,"name")),color=a.input("Renk",s(g,"color")),len=a.input("Gerçek ölçülen boy (mm)",""),qty=a.input("Aynı boyda ölçülen adet","1");
  a.button("Katalog / profil doğrula",()->PaintProfileHistory.chooseStock(a,brand,system,code,name,null));a.button("Sesle boy gir",()->a.openStockSpeech(words->len.setText(words.replaceAll("(?i)milimetre|mm","").trim())));
  a.note("Yalnızca henüz kayıtlı olmayan fiziksel profili aktarın. Aynı parçayı ikinci kez kaydetmeyin.");
  a.button("Ölçtüm · kesin stoğa aktar",()->{try{int n=whole(qty,1,100),l=length(len);if(g.optInt("qty")>0&&n>g.optInt("qty"))throw new IllegalArgumentException("Grup adedinden fazla.");
   if(ProfileIdentity.unknown(v(code)))throw new IllegalArgumentException("Önce profil kodunu doğrulayın.");
   JSONObject d=doc(),source=new JSONObject().put("brand",required(brand)).put("system",required(system)).put("code",required(code)).put("name",required(name)).put("color",required(color)).put("rack",s(g,"rack"));
   addPiece(d,source,l,n);JSONArray gs=rows(d,"groups");
   if(g.optInt("qty")>0){for(int i=0;i<gs.length();i++)if(s(gs.getJSONObject(i),"id").equals(s(g,"id"))){if(n==g.optInt("qty"))gs.remove(i);else gs.getJSONObject(i).put("qty",g.optInt("qty")-n);break;}}
   save(d,()->{toast("Ölçülen stok kaydedildi. Her parçada QR zorunlu değil.");open();});
  }catch(Exception e){toast(e.getMessage()==null?"Ölçü ve kodu kontrol edin.":e.getMessage());}});
  a.button("Geri dön",()->groups(""));
 }
 private void jobs(boolean mine){
  page(mine?"Usta asistanı · işlerim":"Firma imalat işleri",this::open);
  if(session.owner)a.button("+ İş emri",this::jobForm);
  JSONArray arr=rows("jobs");int count=0;
  for(int i=arr.length()-1;i>=0;i--){JSONObject j=arr.optJSONObject(i);if(mine&&!session.account.equals(s(j,"worker")))continue;if(++count>100)break;
   LinearLayout card=a.planCard(a.body,0xff14243b,0xff26455e,0xff578c9e);
   a.planLabel(card,s(j,"customer")+" · "+s(j,"stage"),19,0xffe0f5ff);
   a.planLabel(card,label(j)+" · "+mm(j.optInt("length"))+" × "+j.optInt("qty")+" · "+j.optInt("done")+"/"+j.optInt("qty")+" kesildi · "+s(j,"worker"),15,0xffdff5ff);
   a.button(card,"İşi aç / sesli talimat",()->job(j));
  }if(count==0)a.note("İş emri yok.");a.button("Geri dön",this::open);
 }
 private void jobForm(){
  page("Yeni iş emri",()->jobs(false));EditText customer=a.input("Müşteri / poz",""),brand=a.input("Marka",""),system=a.input("Sistem",""),code=a.input("Profil kodu",""),name=a.input("Profil adı",""),color=a.input("Renk",""),length=a.input("Kesilecek boy (mm)",""),qty=a.input("Adet","1"),angle=a.input("Sol / sağ açı","0 / 0"),rack=a.input("Önerilen raf (isteğe bağlı)","");
  ArrayList<String> workers=new ArrayList<>();for(int i=0;i<session.members.length();i++)workers.add(session.members.optString(i));if(workers.isEmpty())workers.add(session.account);
  String[] options=workers.toArray(new String[0]);String[] worker={options[0]};TextView assigned=a.planLabel(a.body,"Usta: "+worker[0],16,0xff80f4c8);
  a.button("Usta seç",()->new AlertDialog.Builder(a).setItems(options,(d,w)->{worker[0]=options[w];assigned.setText("Usta: "+worker[0]);}).show());
  a.button("Otomatik ata · en az açık iş",()->{int best=Integer.MAX_VALUE;for(String w:options){int count=0;JSONArray js=rows("jobs");for(int i=0;i<js.length();i++){JSONObject j=js.optJSONObject(i);if(w.equals(s(j,"worker"))&&!"Tamamlandı".equals(s(j,"stage")))count++;}if(count<best){best=count;worker[0]=w;}}assigned.setText("Usta: "+worker[0]);});
  a.button("Katalogdan profil seç",()->PaintProfileHistory.chooseStock(a,brand,system,code,name,null));a.button("Sesle ölçü gir",()->a.openStockSpeech(words->length.setText(words.replaceAll("(?i)milimetre|mm","").trim())));
  a.button("İş emri oluştur",()->{try{JSONObject d=doc();JSONObject j=new JSONObject().put("id",UUID.randomUUID().toString()).put("customer",required(customer)).put("brand",required(brand)).put("system",required(system)).put("code",ProfileIdentity.code(required(code),required(name))).put("name",v(name)).put("color",required(color)).put("rack",v(rack)).put("worker",worker[0]).put("length",length(length)).put("qty",whole(qty,1,20000)).put("done",0).put("angle",v(angle)).put("stage",STAGES[0]).put("updated_by","");rows(d,"jobs").put(j);save(d,()->jobs(false));}catch(Exception e){toast("Müşteri, doğrulanmış profil, renk, boy ve adet gerekli.");}});
  a.button("Geri dön",()->jobs(false));
 }
 private void speak(String text){
  final TextToSpeech[] t={null};t[0]=new TextToSpeech(a,status->{if(status==TextToSpeech.SUCCESS&&t[0]!=null){t[0].setLanguage(new Locale("tr","TR"));t[0].setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener(){public void onStart(String id){}public void onDone(String id){a.runOnUiThread(()->t[0].shutdown());}public void onError(String id){a.runOnUiThread(()->t[0].shutdown());}});if(t[0].speak(text,TextToSpeech.QUEUE_FLUSH,null,"factory")!=TextToSpeech.SUCCESS)t[0].shutdown();}else if(t[0]!=null)t[0].shutdown();});
 }
 private List<JSONObject> candidates(JSONObject j){List<JSONObject> found=new ArrayList<>();JSONArray p=session.doc.optJSONArray("pieces");for(int i=0;i<p.length();i++){JSONObject x=p.optJSONObject(i);if(!x.optBoolean("cut")&&profile(j,x,"profile")&&x.optInt("length")>=j.optInt("length"))found.add(x);}found.sort(Comparator.comparingInt(x->x.optInt("length")));return found;}
 private boolean editable(JSONObject j){return session.owner||session.account.equals(s(j,"worker"));}
 private void job(JSONObject j){
  page("İş emri · "+s(j,"customer"),()->jobs(false));a.note(label(j)+"\n"+mm(j.optInt("length"))+" × "+j.optInt("qty")+" · Açı "+s(j,"angle")+"\nUsta "+s(j,"worker")+" · "+s(j,"stage")+" · "+j.optInt("done")+"/"+j.optInt("qty"));
  a.button("Sesli talimatı dinle",()->speak(s(j,"customer")+" imalatı. "+s(j,"name")+", "+ShopDimensions.mm(j.optInt("length"))+" milimetre, "+(j.optInt("qty")-j.optInt("done"))+" adet. Açı "+s(j,"angle")+". Kesmeden önce profili doğrula."));
  if(!s(j,"rack").isEmpty())a.note("📍 Önerilen raf: "+s(j,"rack"));
  List<JSONObject> found=candidates(j);a.note("Doğrulanmış profil adayları (en kısa uygun boy önce): "+found.size());int shown=0;
  for(JSONObject x:found){if(++shown>30)break;a.note("📍 "+s(x,"rack")+" · "+s(x,"number")+" · "+mm(x.optInt("length"))+" × "+x.optInt("quantity"));if(editable(j)&&j.optInt("done")<j.optInt("qty"))a.button("Bu stok parçasından kesimi kaydet",()->cut(j,x));}
  JSONArray gs=rows("groups");for(int i=0;i<gs.length();i++){JSONObject g=gs.optJSONObject(i);if(profile(j,g,"code")){a.note("📍 "+s(g,"rack")+" · profil eşleşti, boy bilinmiyor");a.button("Ölçüp stoğa aktar · "+s(g,"rack"),()->measure(g));}}
  if(editable(j)){a.button("İmalat aşamasını güncelle",()->new AlertDialog.Builder(a).setItems(STAGES,(d,w)->{if(w>=3&&j.optInt("done")!=j.optInt("qty")){toast("Kesim tamamlanmadan bu aşamaya geçilemez.");return;}try{JSONObject next=doc(),changed=new JSONObject(j.toString()).put("stage",STAGES[w]);replace(rows(next,"jobs"),changed);save(next,()->jobs(false));}catch(Exception e){toast("İş güncellenemedi.");}}).show());}
  if(session.owner)a.button("Başka ustaya ata",()->{String[] opts=new String[session.members.length()];for(int i=0;i<opts.length;i++)opts[i]=session.members.optString(i);new AlertDialog.Builder(a).setItems(opts,(d,w)->{try{JSONObject next=doc();replace(rows(next,"jobs"),new JSONObject(j.toString()).put("worker",opts[w]));save(next,()->jobs(false));}catch(Exception e){toast("İş güncellenemedi.");}}).show();});
  a.button("Geri dön",()->jobs(false));
 }
 private void cut(JSONObject j,JSONObject x){
  page("Kesim doğrulama",()->job(j));a.note("Profil "+s(x,"profile")+" · "+s(x,"color")+" · raf "+s(x,"rack")+" · gerçek kayıtlı boy "+mm(x.optInt("length"))+"\nKesim "+mm(j.optInt("length"))+" · Açı "+s(j,"angle"));
  EditText count=a.input("Bu boydan kesilen adet","1"),kerf=a.input("Testere payı (mm)","5"),left=a.input("Gerçek kalan boy (mm; yoksa 0)","");
  a.button("Planlanan kalanı hesapla",()->{try{int n=whole(count,1,j.optInt("qty")-j.optInt("done")),k=ShopDimensions.tenths(v(kerf),"Testere payı");long remaining=(long)x.optInt("length")-(long)n*(j.optInt("length")+k);if(k<0||remaining<0)throw new IllegalArgumentException();left.setText(ShopDimensions.mm((int)remaining));toast("Gerçek kalan boyu ölçüp doğrulayın.");}catch(Exception e){toast("Bu boy ve adet için kesim mümkün değil.");}});
  a.button("Kesimi ve kalan boyu onayla",()->{try{int n=whole(count,1,j.optInt("qty")-j.optInt("done")),k=ShopDimensions.tenths(v(kerf),"Testere payı"),r=ShopDimensions.tenths(v(left),"Kalan");long max=(long)x.optInt("length")-(long)n*(j.optInt("length")+k);if(k<0||r<0||max<0||r>max)throw new IllegalArgumentException("Kalan boy ve kesim payı uyuşmuyor.");
   new AlertDialog.Builder(a).setTitle("Kesim gerçekten tamamlandı mı?").setMessage(n+" adet kesim iş emrine kaydedilir. Kullanılan stok düşer. "+mm(r)+" kalan boy · firma minimumunun üstündeyse yeniden stoklanır.").setNegativeButton("Vazgeç",null).setPositiveButton("Onayla",(d,w)->{try{
    JSONObject next=doc();JSONArray pieces=next.getJSONArray("pieces");boolean matched=false;
    for(int i=0;i<pieces.length();i++){JSONObject p=pieces.getJSONObject(i);if(!s(p,"id").equals(s(x,"id"))||p.optBoolean("cut"))continue;matched=true;
     if(p.optInt("quantity")==1)p.put("cut",true);else{p.put("quantity",p.optInt("quantity")-1);pieces.put(new JSONObject(p.toString()).put("id",UUID.randomUUID().toString()).put("quantity",1).put("number","").put("cut",true));}break;}
    if(!matched)throw new IllegalArgumentException("Stok değişti.");
    if(r>=minimum(next,x))addPiece(next,new JSONObject(x.toString()).put("code",s(x,"profile")),r,1);
    JSONObject changed=new JSONObject(j.toString()).put("done",j.optInt("done")+n).put("stage","Kesim");replace(rows(next,"jobs"),changed);save(next,()->jobs(false));
   }catch(Exception e){toast("Kesim kaydedilemedi.");}}).show();
  }catch(Exception e){toast(e.getMessage()==null?"Ölçüleri kontrol edin.":e.getMessage());}});
  a.button("Geri dön",()->job(j));
 }
 private int minimum(JSONObject d,JSONObject x){JSONObject rules=d.optJSONObject("minimums");if(rules==null)return 3000;String sep=Character.toString((char)31),base=key(s(x,"brand"))+sep+key(s(x,"system"))+sep;return rules.optInt(base+"CODE"+sep+key(s(x,"profile")),rules.optInt(base+"NAME"+sep+key(s(x,"name")),rules.optInt("DEFAULT",3000)));}
 private String matchKey(JSONObject j,String codeKey){return key(s(j,"brand"))+"\u001f"+key(s(j,"system"))+"\u001f"+key(s(j,codeKey))+"\u001f"+key(s(j,"color"));}
 private static final class Bin {final JSONObject stock;final int unit;int remaining;final List<String> cuts=new ArrayList<>();Bin(JSONObject stock,int unit){this.stock=stock;this.unit=unit;remaining=stock.optInt("length");}}
 private void combinedPlan(int kerf){
  page("Birleşik kesim planı · önizleme",this::needs);
  a.note("En uzun parça önce, sığdığı en kısa kalan boy tercih edilir. Bu bir öneridir; stok ayırmaz ve fiziksel kesimi doğrulamaz. Testere payı: "+mm(kerf));
  JSONArray js=rows("jobs"),ps=session.doc.optJSONArray("pieces");List<JSONObject> demand=new ArrayList<>();
  for(int i=0;i<js.length();i++){JSONObject j=js.optJSONObject(i);int n=j.optInt("qty")-j.optInt("done");if(n>0&&!ProfileIdentity.unknown(s(j,"code")))demand.add(j);}
  demand.sort((x,y)->Integer.compare(y.optInt("length"),x.optInt("length")));long requested=0;for(JSONObject j:demand)requested+=j.optInt("qty")-j.optInt("done");
  if(requested>5000){a.note("Tek planda en fazla 5.000 kesim. Önce küçük bir imalat grubunu tamamlayın.");a.button("Geri",this::needs);return;}
  Map<String,Integer> needs=new HashMap<>();for(JSONObject j:demand)needs.merge(matchKey(j,"code"),j.optInt("qty")-j.optInt("done"),Integer::sum);
  Map<String,TreeMap<Integer,ArrayDeque<Bin>>> bins=new HashMap<>();
  // Measured lots stay compact until requested. At most 5000 physical pieces will be opened by the planner.
  Map<String,TreeMap<Integer,ArrayDeque<int[]>>> unopened=new HashMap<>();
  for(int i=0;i<ps.length();i++){JSONObject p=ps.optJSONObject(i);String k=matchKey(p,"profile");if(p.optBoolean("cut")||ProfileIdentity.unknown(s(p,"profile"))||!needs.containsKey(k))continue;unopened.computeIfAbsent(k,x->new TreeMap<>()).computeIfAbsent(p.optInt("length"),x->new ArrayDeque<>()).add(new int[]{i,p.optInt("quantity"),0});}
  List<Bin> used=new ArrayList<>();Map<String,Integer> missing=new LinkedHashMap<>();int placed=0;
  for(JSONObject j:demand){String k=matchKey(j,"code");TreeMap<Integer,ArrayDeque<Bin>> available=bins.computeIfAbsent(k,x->new TreeMap<>());TreeMap<Integer,ArrayDeque<int[]>> fresh=unopened.computeIfAbsent(k,x->new TreeMap<>());
   for(int i=j.optInt("done");i<j.optInt("qty");i++){int needed=j.optInt("length")+kerf;Integer live=available.ceilingKey(needed),newLen=fresh.ceilingKey(needed);Bin b;
    if(live!=null&&(newLen==null||live<=newLen)){ArrayDeque<Bin> queue=available.get(live);b=queue.removeFirst();if(queue.isEmpty())available.remove(live);}
    else if(newLen!=null){ArrayDeque<int[]> q=fresh.get(newLen);int[] lot=q.peekFirst();b=new Bin(ps.optJSONObject(lot[0]),++lot[2]);if(--lot[1]==0)q.removeFirst();if(q.isEmpty())fresh.remove(newLen);used.add(b);}
    else{missing.merge(s(j,"customer")+" · "+s(j,"name")+" · "+mm(j.optInt("length")),1,Integer::sum);continue;}
    b.remaining-=needed;b.cuts.add(s(j,"customer")+" · "+mm(j.optInt("length"))+" · "+s(j,"angle")+" · "+s(j,"worker"));placed++;if(b.remaining>0)available.computeIfAbsent(b.remaining,x->new ArrayDeque<>()).add(b);
   }
  }
  a.note(placed+" / "+requested+" kesim yerleşti · "+used.size()+" stok boyu · "+(requested-placed)+" eksik parça");
  int shown=0;for(Bin b:used){if(++shown>100){a.note("İlk 100 stok boyu gösteriliyor.");break;}LinearLayout card=a.planCard(a.body,0xff14243b,0xff26455e,0xff578c9e);a.planLabel(card,"📍 "+s(b.stock,"rack")+" · "+s(b.stock,"profile")+" · "+s(b.stock,"number")+" · "+mm(b.stock.optInt("length"))+" (parça "+b.unit+")",17,0xff8df4c9);for(String line:b.cuts)a.planLabel(card,line,14,0xffe0f5ff);a.planLabel(card,"Planlanan kalan: "+mm(b.remaining),15,0xffffd48a);}
  for(String k:missing.keySet())a.note("Eksik: "+k+" × "+missing.get(k));
  a.button("İş emirlerine dön",()->jobs(false));a.button("Geri",this::needs);
 }
 private void needs(){
  page("Toplu imalat ihtiyaçları",this::open);a.note("Aynı marka, sistem, profil ve renk için kalan işlerin toplam boyu. Testere payı ve profil yerleşimi için mevcut kesim optimizasyonunu kullanın.");
  Map<String,Long> total=new LinkedHashMap<>();Map<String,JSONObject> examples=new LinkedHashMap<>();JSONArray js=rows("jobs");
  for(int i=0;i<js.length();i++){JSONObject j=js.optJSONObject(i);int left=j.optInt("qty")-j.optInt("done");if(left<=0)continue;String k=key(s(j,"brand"))+"|"+key(s(j,"system"))+"|"+key(s(j,"code"))+"|"+key(s(j,"color"));total.merge(k,(long)left*j.optInt("length"),Long::sum);examples.put(k,j);}
  for(String k:total.keySet()){JSONObject j=examples.get(k);long stock=0;JSONArray ps=session.doc.optJSONArray("pieces");for(int i=0;i<ps.length();i++){JSONObject p=ps.optJSONObject(i);if(!p.optBoolean("cut")&&profile(j,p,"profile"))stock+=(long)p.optInt("length")*p.optInt("quantity");}a.note(label(j)+"\nİhtiyaç: "+ShopDimensions.roundedMm(total.get(k))+" mm · kayıtlı toplam: "+ShopDimensions.roundedMm(stock)+" mm · "+(stock<total.get(k)?"En az "+ShopDimensions.roundedMm(total.get(k)-stock)+" mm eksik (fire hariç)":"Boy yerleşimini kontrol et"));}
  if(total.isEmpty())a.note("Bekleyen kesim ihtiyacı yok.");else{EditText kerf=a.input("Testere payı (mm)","5");a.button("Tüm işleri birlikte planla",()->{try{int k=ShopDimensions.tenths(v(kerf),"Testere payı");if(k<0||k>1000)throw new IllegalArgumentException();combinedPlan(k);}catch(Exception error){toast("Geçerli testere payı girin.");}});}a.button("Geri dön",this::open);
 }
}
