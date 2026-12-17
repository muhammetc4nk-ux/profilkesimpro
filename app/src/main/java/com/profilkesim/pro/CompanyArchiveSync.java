package com.profilkesim.pro;
import android.webkit.CookieManager;
import android.content.SharedPreferences;
import org.json.*;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import javax.net.ssl.HttpsURLConnection;

final class CompanyArchiveSync {
 private static final ExecutorService NETWORK=Executors.newSingleThreadExecutor();
 private final MainActivity a;
 private boolean running=false;
 private int generation=0;
 CompanyArchiveSync(MainActivity a){this.a=a;}
 void clear(){generation++;running=false;}
 private SharedPreferences pending(String account){
  return a.getSharedPreferences("archive_pending_"+UUID.nameUUIDFromBytes(account.getBytes(StandardCharsets.UTF_8)),0);
 }
 int pendingCount(){String account=a.historyAccount();return account==null?0:pending(account).getAll().size();}
 void record(JSONArray events){
  if(events.length()==0)return;
  String account=a.historyAccount();
  if(account==null)return;
  CompanyStockSync.Session session=a.companyStock().current();
  if(session!=null)enqueue(session,events);
  else a.companyStock().load(account,s->enqueue(s,events),error->a.companyStock().error("Firma arşivi kaydedilemedi: "+error));
 }
 private void enqueue(CompanyStockSync.Session session,JSONArray events){
  if(!session.account.equals(a.historyAccount()))return;
  try{
   SharedPreferences.Editor edit=pending(session.account).edit();
   for(int i=0;i<events.length();i+=100){
    JSONArray batch=new JSONArray();for(int j=i;j<Math.min(events.length(),i+100);j++)batch.put(events.get(j));
    JSONObject req=new JSONObject().put("action","write").put("company",session.company).put("events",batch);
    edit.putString(String.format(java.util.Locale.ROOT,"%013d-%06d-%s",System.currentTimeMillis(),i,UUID.randomUUID()),req.toString());
   }
   if(!edit.commit()){a.companyStock().error("Arşiv kaydı cihaza yazılamadı.");return;}
   flush();
  }catch(Exception e){a.companyStock().error("Arşiv kaydı hazırlanamadı.");}
 }
 void flush(){
  String account=a.historyAccount();if(account==null||running)return;
  SharedPreferences prefs=pending(account);TreeSet<String> keys=new TreeSet<>(prefs.getAll().keySet());if(keys.isEmpty())return;
  String key=keys.first();
  try{
   JSONObject req=new JSONObject(prefs.getString(key,""));running=true;
   request(req,result->{running=false;if(prefs.edit().remove(key).commit())flush();},error->{running=false;a.companyStock().error("Firma arşivi eşitleme bekliyor: "+error);});
  }catch(Exception e){a.companyStock().error("Bekleyen arşiv kaydı okunamadı.");}
 }
 void request(JSONObject req,Consumer<JSONObject> success,Consumer<String> failure){
  String account=a.historyAccount();if(account==null){failure.accept("Giriş yapın.");return;}
  String endpoint=BuildConfig.ACCESS_ORIGIN+"/api/company-archive";
  String cookie=CookieManager.getInstance().getCookie(endpoint);
  if(cookie==null||cookie.isEmpty()){failure.accept("Oturumunuzu yenileyin.");return;}
  byte[] bytes=req.toString().getBytes(StandardCharsets.UTF_8);int token=generation;
  NETWORK.execute(()->{
   JSONObject result=null;String message="Sunucuya ulaşılamadı.";HttpsURLConnection connection=null;
   try{
    connection=(HttpsURLConnection)new URL(endpoint).openConnection();
    connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(10000);connection.setReadTimeout(25000);connection.setUseCaches(false);
    connection.setRequestMethod("POST");connection.setDoOutput(true);connection.setFixedLengthStreamingMode(bytes.length);
    connection.setRequestProperty("Origin",BuildConfig.ACCESS_ORIGIN);connection.setRequestProperty("X-ProfilX-Account",account);connection.setRequestProperty("Content-Type","application/json; charset=utf-8");connection.setRequestProperty("Cookie",cookie);
    try(OutputStream out=connection.getOutputStream()){out.write(bytes);}
    int code=connection.getResponseCode();
    if(code==200&&account.equals(connection.getHeaderField("X-ProfilX-Account"))){
     try(InputStream in=connection.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
      byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>4*1024*1024)throw new IOException();out.write(b,0,n);}
      result=new JSONObject(out.toString("UTF-8"));
     }
    }else if(code==403)message="Firma yetkiniz yok veya değişti.";else if(code==401)message="Oturum sona erdi.";else if(code==404)message="Kayıt veya arşiv hizmeti bulunamadı.";else if(code==400||code==413)message="Arşiv kaydı geçersiz veya çok büyük.";
   }catch(Exception ignored){}finally{if(connection!=null)connection.disconnect();}
   JSONObject response=result;String error=message;
   a.runOnUiThread(()->{if(token!=generation||!account.equals(a.historyAccount())||a.isFinishing()||a.isDestroyed())return;if(response!=null)success.accept(response);else failure.accept(error);});
  });
 }
}
