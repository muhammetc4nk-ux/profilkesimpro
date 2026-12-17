package com.profilkesim.pro;
import android.app.AlertDialog;
import android.graphics.BitmapFactory;
import android.util.Base64;
import android.widget.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;

final class CompanyArchiveWorkshop {
 private final MainActivity a;private final Runnable back;
 private String kind="production",company="";private int offset=0;
 CompanyArchiveWorkshop(MainActivity a,Runnable back){this.a=a;this.back=back;}
 void open(){a.companyArchive().flush();list();}
 private JSONObject req(String action){try{return new JSONObject().put("action",action).put("company",company);}catch(JSONException e){throw new IllegalStateException(e);}}
 private void list(){
  a.page("Firma İmalat ve Kesim Arşivi");a.pageBack=back;
  a.button((kind.equals("production")?"✓ ":"")+"Tamamlanan imalatlar",()->{kind="production";offset=0;list();});
  a.button((kind.equals("cut")?"✓ ":"")+"Kesilen parçalar",()->{kind="cut";offset=0;list();});
  a.button("Yenile",this::open);
  if(a.companyArchive().pendingCount()>0)a.note("Gönderilmeyi bekleyen arşiv kayıtları var. Yenileyerek kontrol edin.");
  LinearLayout target=a.body;a.note("Firma kayıtları yükleniyor…");
  try{a.companyArchive().request(req("list").put("kind",kind).put("offset",offset),result->{
   if(a.body!=target)return;
   company=result.optString("company");a.note("Firma: "+result.optString("name")+" · Silinene kadar saklanır");
   JSONArray data=result.optJSONArray("records");if(data==null||data.length()==0)a.note("Henüz kayıt yok.");
   else for(int i=0;i<data.length();i++){
    JSONObject event=data.optJSONObject(i);if(event==null)continue;JSONObject d=event.optJSONObject("data");if(d==null)continue;
    a.note(d.optString("name")+" · "+date(event.optLong("created")));
    a.note(summary(d));
    a.button("Kaydı aç",()->detail(event.optString("id")));
    a.button("Arşivden sil",()->delete(event.optString("id")));
   }
   if(offset>0)a.button("Önceki sayfa",()->{offset=Math.max(0,offset-25);list();});
   if(result.optBoolean("more"))a.button("Sonraki sayfa",()->{offset+=25;list();});
   a.button("Geri dön",back);
  },error->{if(a.body==target){a.note(error);a.button("Geri dön",back);}});}catch(JSONException e){a.note("Arşiv isteği hazırlanamadı.");}
 }
 private String date(long value){SimpleDateFormat fmt=new SimpleDateFormat("dd.MM.yyyy · HH:mm:ss",new Locale("tr","TR"));fmt.setTimeZone(TimeZone.getTimeZone("Europe/Istanbul"));return fmt.format(new Date(value));}
 private String summary(JSONObject d){
  StringBuilder b=new StringBuilder();
  String[][] keys={{"brand","Marka"},{"system","Sistem"},{"color","Renk"},{"code","Kod"},{"position","Poz / müşteri"},{"number","Etiket"},{"rack","Raf"},{"status","Durum"}};
  for(String[] k:keys){String v=d.optString(k[0]);if(!v.isEmpty())b.append(k[1]).append(": ").append(v).append("\n");}
  if(d.has("length"))b.append("Boy: ").append(ShopDimensions.mm(d.optInt("length"))).append(" mm · ").append(d.optInt("quantity")).append(" adet\n");
  if(d.has("total"))b.append("Toplam: ").append(d.optInt("total")).append(" parça\n");
  if(d.has("document_count"))b.append("Belge: ").append(d.optInt("document_count")).append(" görsel\n");
  return b.toString().trim();
 }
 private void detail(String id){
  a.page("Arşiv kaydı");a.pageBack=this::list;LinearLayout target=a.body;
  try{a.companyArchive().request(req("detail").put("id",id),result->{
   if(a.body!=target)return;JSONObject d=result.optJSONObject("data");if(d==null)return;
   a.note(d.optString("name")+" · "+date(result.optLong("created")));a.note(summary(d));
   if(!d.optString("source").isEmpty())a.note(d.optString("source"));
   if(!d.optString("details").isEmpty())a.note(d.optString("details"));
   JSONArray docs=d.optJSONArray("documents");
   if(kind.equals("production")&&(docs==null||docs.length()==0))a.note("Bu kayda bağlı belge görseli yok.");
   if(docs!=null)for(int i=0;i<docs.length();i++)try{byte[] bytes=Base64.decode(docs.getString(i),Base64.DEFAULT);ImageView image=new ImageView(a);image.setAdjustViewBounds(true);image.setImageBitmap(BitmapFactory.decodeByteArray(bytes,0,bytes.length));a.body.addView(image);}catch(Exception ignored){}
   a.button("Arşivden sil",()->delete(id));a.button("Listeye dön",this::list);
  },error->{if(a.body==target){a.note(error);a.button("Listeye dön",this::list);}});}catch(JSONException e){a.note("Kayıt açılamadı.");}
 }
 private void delete(String id){
  new AlertDialog.Builder(a).setTitle("Firma arşivinden sil?").setMessage("Bu kayıt tüm firma çalışanlarının arşivinden kalıcı kaldırılır. Mevcut stok değişmez.")
   .setNegativeButton("Vazgeç",null).setPositiveButton("Sil",(d,w)->{
    try{a.companyArchive().request(req("delete").put("id",id),r->{offset=0;list();},a.companyStock()::error);}catch(JSONException e){a.note("Silme isteği hazırlanamadı.");}
   }).show();
 }
}
