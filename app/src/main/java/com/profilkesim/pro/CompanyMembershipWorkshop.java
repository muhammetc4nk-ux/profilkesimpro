package com.profilkesim.pro;

import android.app.AlertDialog;
import android.webkit.CookieManager;
import android.widget.*;
import android.text.InputType;
import org.json.*;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

final class CompanyMembershipWorkshop {
 private static final ExecutorService NETWORK=Executors.newSingleThreadExecutor();
 private final MainActivity a;private final Runnable back;
 CompanyMembershipWorkshop(MainActivity a,Runnable back){this.a=a;this.back=back;}
 void open(){
  a.page("Firma ve stok paylaşımı");a.pageBack=back;
  a.note("Firma üyeliğiniz ve davetleriniz yükleniyor…");
  request("status","","","");
 }
 private void show(JSONObject response){
  a.page("Firma ve stok paylaşımı");a.pageBack=back;
  JSONObject firm=response.optJSONObject("firm");
  if(firm==null){
   a.note("Kendi firma stoğunuzu oluşturabilir veya firma arkadaşınızın davetini kabul edebilirsiniz. Firma adını yazmak, başka firmanın stoklarına erişim vermez.");
   EditText name=a.input("Firma adı (örn. Temiz İş Mimarlık)","");
   a.button("Firma stoğumu oluştur",()->{
    String value=name.getText().toString().trim();if(value.isEmpty()){name.setError("Firma adını yazın.");return;}
    new AlertDialog.Builder(a).setTitle("Firma stoğu oluştur").setMessage(value+" adına yeni, boş ve özel bir stok açılacak. Stok sahibi siz olacaksınız.")
     .setNegativeButton("Vazgeç",null).setPositiveButton("Oluştur",(d,w)->request("create","",value,"")).show();
   });
  }else{
   String id=firm.optString("id"),name=firm.optString("name");
   boolean owner=firm.optBoolean("owner"),managed=firm.optBoolean("managed");
   a.note(name+" · "+(owner?"Firma sahibi":"Firma çalışanı"));
   a.button("Firma stoğuna gir",()->a.openPieceInventory(back));
   if(owner){
    a.note("Yalnızca davet ettiğiniz ve daveti kabul eden hesaplar ortak stok ve imalat arşivinizi kullanabilir.");
    EditText email=a.input("Çalışanın uygulamaya giriş e-postası","");
    email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);email.setSingleLine(true);
    a.button("Stok paylaşım daveti oluştur",()->{
     String target=email.getText().toString().trim();if(target.isEmpty()){email.setError("E-posta adresini yazın.");return;}
     new AlertDialog.Builder(a).setTitle("Firma stoğunu paylaş?").setMessage(target+" daveti kabul ederse "+name+" stoğunu ve arşivini görebilir, stok kayıtlarını düzenleyebilir.")
      .setNegativeButton("Vazgeç",null).setPositiveButton("Davet et",(d,w)->request("invite",id,"",target)).show();
    });
    a.note("Davet, çalışan uygulamada Firma ve stok paylaşımı ekranını açtığında görünür; e-posta gönderilmez.");
    JSONArray members=firm.optJSONArray("members");
    a.note("Yetkili çalışanlar");
    if(members!=null)for(int i=0;i<members.length();i++){
     String member=members.optString(i);if(member.isEmpty())continue;
     if(member.equals(a.historyAccount())){a.note(member+" · Firma sahibi");continue;}
     a.note(member);a.button("Bu çalışanın stok yetkisini kaldır",()->confirm("remove",id,member,"Stok yetkisini kaldır?",member+" artık firma stoğuna ve arşivine erişemez."));
    }
    JSONArray pending=firm.optJSONArray("pending");
    if(pending!=null&&pending.length()>0){a.note("Kabul bekleyen davetler");
     for(int i=0;i<pending.length();i++){String member=pending.optString(i);if(member.isEmpty())continue;a.note(member);
      a.button("Daveti geri çek",()->confirm("cancel_invite",id,member,"Daveti geri çek?",member+" artık bu daveti kabul edemez."));}
    }
   }else{
    a.note(managed?"Paylaşım ve çalışan yetkilerini firma sahibi yönetir.":"Bu eski firma kaydında henüz sahip tanımlı değil. Mevcut stok korunur; uygulama yöneticisi bir firma sahibi atayabilir.");
    a.button("Firma üyeliğinden ayrıl",()->confirm("leave",id,"","Firmadan ayrıl?","Ortak stok silinmez; bu hesabın erişimi kaldırılır. Başka firmaya davet kabul edebilirsiniz."));
   }
  }
  JSONArray invitations=response.optJSONArray("invitations");
  a.note("Firma davetlerim");
  if(invitations==null||invitations.length()==0)a.note("Bekleyen davet yok.");
  else for(int i=0;i<invitations.length();i++){
   JSONObject invite=invitations.optJSONObject(i);if(invite==null)continue;String id=invite.optString("id"),name=invite.optString("name");
   a.note(name+" · Stok paylaşım daveti");
   a.button("Daveti kabul et",()->confirm("accept",id,"","Firma davetini kabul et?",name+" ortak stoğuna erişim açılacak. Mevcut başka firma stoğunuz varsa önce üyeliğinizden ayrılmalısınız."));
   a.button("Daveti reddet",()->confirm("decline",id,"","Daveti reddet?",name+" daveti kaldırılacak."));
  }
  a.button("Yenile",this::open);a.button("Geri dön",back);
 }
 private void confirm(String action,String company,String email,String title,String message){
  new AlertDialog.Builder(a).setTitle(title).setMessage(message).setNegativeButton("Vazgeç",null)
   .setPositiveButton("Onayla",(d,w)->request(action,company,"",email)).show();
 }
 private void request(String action,String company,String name,String member){
  String account=a.historyAccount();LinearLayout target=a.body;
  if(account==null){a.note("Önce uygulamaya giriş yapın.");return;}
  String endpoint=BuildConfig.ACCESS_ORIGIN+"/api/company-membership";
  String cookie=CookieManager.getInstance().getCookie(endpoint);if(cookie==null||cookie.isEmpty()){a.note("Oturumunuzu yenileyin.");return;}
  final byte[] bytes;
  try{JSONObject req=new JSONObject().put("action",action);if(!company.isEmpty())req.put("company",company);if(!name.isEmpty())req.put("name",name);if(!member.isEmpty())req.put("email",member);bytes=req.toString().getBytes(StandardCharsets.UTF_8);}
  catch(JSONException e){a.note("Firma isteği hazırlanamadı.");return;}
  NETWORK.execute(()->{
   HttpsURLConnection conn=null;JSONObject result=null;String message="Firma yönetimine ulaşılamadı. İnternetinizi kontrol edin.";int code=0;
   try{
    conn=(HttpsURLConnection)new URL(endpoint).openConnection();conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(10000);conn.setReadTimeout(25000);conn.setUseCaches(false);
    conn.setRequestMethod("POST");conn.setDoOutput(true);conn.setFixedLengthStreamingMode(bytes.length);
    conn.setRequestProperty("Origin",BuildConfig.ACCESS_ORIGIN);conn.setRequestProperty("X-ProfilX-Account",account);conn.setRequestProperty("Content-Type","application/json; charset=utf-8");conn.setRequestProperty("Cookie",cookie);
    try(OutputStream out=conn.getOutputStream()){out.write(bytes);}
    code=conn.getResponseCode();
    if(account.equals(conn.getHeaderField("X-ProfilX-Account"))){
     try(InputStream in=code==200?conn.getInputStream():conn.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
      if(in!=null){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>1024*1024)throw new IOException();out.write(b,0,n);}result=new JSONObject(out.toString("UTF-8"));}
     }
    }
    if(code==401)message="Oturumunuz sona erdi. Tekrar giriş yapın.";
    else if(code==404)message="Firma yönetimi henüz canlı sunucuda etkin değil.";
    else if(code==403)message="Bu firma işlemi için yetkiniz yok.";
    else if(code==503)message="Firma veri tabanı geçici olarak kullanılamıyor.";
    if(code!=200&&result!=null)message=result.optString("error",message);
   }catch(Exception ignored){}finally{if(conn!=null)conn.disconnect();}
   JSONObject response=result;String error=message;int status=code;
   a.runOnUiThread(()->{
    if(a.body!=target||!account.equals(a.historyAccount())||a.isFinishing()||a.isDestroyed())return;
    if(status==200&&response!=null){if(!action.equals("status")){a.companyStock().clear();a.companyArchive().clear();Toast.makeText(a,"Firma işlemi kaydedildi.",Toast.LENGTH_SHORT).show();}show(response);}
    else{a.note(error);a.button("Firma yönetimini yenile",this::open);a.button("Geri dön",back);}
   });
  });
 }
}
