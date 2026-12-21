package com.profilkesim.pro;
import android.webkit.CookieManager;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.function.Consumer;
import javax.net.ssl.HttpsURLConnection;

/** No device cache: all reads and writes are scoped by authenticated server membership. */
final class CompanyStockSync {
 private static final ExecutorService NETWORK=Executors.newSingleThreadExecutor();
 private final MainActivity a;
 private Session current;
 private int generation;
 CompanyStockSync(MainActivity a){this.a=a;}
 static final class Session {
  final String account,company,name; final long revision; final JSONObject doc; final boolean owner; final org.json.JSONArray members;
  Session(String account,JSONObject result)throws org.json.JSONException{
   this.account=account;company=result.getString("company");name=result.getString("name");revision=result.getLong("revision");doc=result.getJSONObject("stock");owner=result.optBoolean("factory_owner");members=result.optJSONArray("factory_members")==null?new org.json.JSONArray():result.optJSONArray("factory_members");
  }
 }
 void clear(){++generation;current=null;}
 Session current(){return current!=null&&current.account.equals(a.historyAccount())?current:null;}
 void load(String account,Consumer<Session> success,Consumer<String> failure){request(account,null,null,"stock",success,failure);}
 void save(Session base,JSONObject doc,Consumer<Session> success,Consumer<String> failure){
  save(base,doc,"stock",success,failure);
 }
 void save(Session base,JSONObject doc,String reason,Consumer<Session> success,Consumer<String> failure){
  if(base==null){failure.accept("Firma stok yetkiniz yok.");return;}
  request(base.account,base,doc,reason,success,failure);
 }
 private void request(String account,Session base,JSONObject doc,String reason,Consumer<Session> success,Consumer<String> failure){
  if(account==null||!account.equals(a.historyAccount())){failure.accept("Stok için giriş yapın.");return;}
  String endpoint=BuildConfig.ACCESS_ORIGIN+"/api/company-stock";
  String cookie=CookieManager.getInstance().getCookie(endpoint);
  if(cookie==null||cookie.isEmpty()){failure.accept("Oturumunuzu yenileyin.");return;}
  final byte[] bytes;
  try{
   JSONObject req=new JSONObject().put("action",base==null?"read":"write");
   if(base!=null)req.put("company",base.company).put("revision",base.revision).put("stock",doc).put("reason",reason);
   bytes=req.toString().getBytes(StandardCharsets.UTF_8);
  }catch(Exception error){failure.accept("Stok isteği hazırlanamadı.");return;}
  int token=generation;
  NETWORK.execute(()->{
   HttpsURLConnection connection=null;Session result=null;int code=0;String message="Firma stoğuna ulaşılamadı. İnternet bağlantısını kontrol edin.";
   try{
    connection=(HttpsURLConnection)new URL(endpoint).openConnection();
    connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(10000);connection.setReadTimeout(25000);connection.setUseCaches(false);
    connection.setRequestMethod("POST");connection.setDoOutput(true);connection.setFixedLengthStreamingMode(bytes.length);
    connection.setRequestProperty("Origin",BuildConfig.ACCESS_ORIGIN);connection.setRequestProperty("X-ProfilX-Account",account);connection.setRequestProperty("Content-Type","application/json; charset=utf-8");connection.setRequestProperty("Cookie",cookie);
    try(OutputStream out=connection.getOutputStream()){out.write(bytes);}
    code=connection.getResponseCode();
    if((code==200||code==409)&&account.equals(connection.getHeaderField("X-ProfilX-Account"))){
     try(InputStream in=code==200?connection.getInputStream():connection.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
      byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>16*1024*1024)throw new IOException();out.write(b,0,n);}
      result=new Session(account,new JSONObject(out.toString("UTF-8")));
     }
    }
    if(code==403)message="Firma stok yetkiniz yok veya değişti. Yöneticiye başvurun.";
    else if(code==401)message="Oturumunuz sona erdi. Yeniden giriş yapın.";
    else if(code==409)message="Stok başka bir çalışan tarafından değiştirildi. Yenileyip tekrar deneyin.";
    else if(code==400||code==413)message="Stok kaydı geçersiz veya çok büyük.";
   }catch(Exception ignored){}finally{if(connection!=null)connection.disconnect();}
   final Session response=result;final int status=code;final String error=message;
   a.runOnUiThread(()->{
    if(token!=generation||!account.equals(a.historyAccount())||a.isFinishing()||a.isDestroyed())return;
    current=response;
    if(status==200&&response!=null)success.accept(response);else failure.accept(error);
   });
  });
 }
 void error(String message){Toast.makeText(a,message,Toast.LENGTH_LONG).show();}
}
