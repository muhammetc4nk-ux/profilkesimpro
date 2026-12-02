package com.profilkesim.pro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.net.Uri;
import android.view.View;
import android.widget.TextView;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class UiAudit {
 static final int EXPORT=156;
 private static final int LIMIT=40;
 private static final String PENDING="uiAudit.pending";
 private final MainActivity app;
 private final ArrayDeque<Event> events=new ArrayDeque<>();
 private final Map<String,View> controls=new LinkedHashMap<>();
 private final Map<String,View> overlayControls=new LinkedHashMap<>();
 private String route=UiAuditRules.OTHER, overlay="";
 private Runnable dismissOverlay;
 private long lastClick;
 private String lastControl="";
 private long lastGeneration=-1;
 private long generation;

 UiAudit(MainActivity app){this.app=app;}

 private static final class Event {
  final String screen,type,control;
  Event(String screen,String type,String control){this.screen=screen;this.type=type;this.control=control;}
 }

 String screen(){return overlay.isEmpty()?route:overlay;}
 long generation(){return generation;}

 void page(String id) {
  if(!UiAuditRules.knownRoute(id))throw new IllegalArgumentException("Unknown screen");
  Runnable previous=dismissOverlay;
  dismissOverlay=null;
  if(previous!=null)previous.run();
  route=id;
  overlay="";
  overlayControls.clear();
  controls.clear();
  generation++;
  event("screen","");
 }

 void modal(String id,Runnable dismiss) {
  if(!UiAuditRules.knownRoute(id))throw new IllegalArgumentException("Unknown overlay");
  overlay=id;dismissOverlay=dismiss;overlayControls.clear();
  event("overlay_open","");
 }

 void closeModal(String id,long origin) {
  if(generation!=origin||!id.equals(overlay))return;
  event("overlay_close","");
  overlayControls.clear();
  overlay="";
  dismissOverlay=null;
 }

 <T extends View>T mark(String id,T view) {
  if(!UiAuditRules.knownControl(id))throw new IllegalArgumentException("Unknown control");
  (overlay.isEmpty()?controls:overlayControls).put(id,view);
  return view;
 }

 View view(String id){return (overlay.isEmpty()?controls:overlayControls).get(id);}

 void bind(String id,View view,Runnable action) {
  mark(id,view);
  view.setOnClickListener(v->{
   if(view(id)!=view||!attached(view)||!view.isEnabled())return;
   long now=android.os.SystemClock.elapsedRealtime();
   if(generation==lastGeneration&&lastControl.equals(id)&&now-lastClick<325)return;
   lastGeneration=generation;lastControl=id;lastClick=now;
   event("tap",id);action.run();
  });
 }

 void event(String kind,String control) {
  if(!UiAuditRules.knownEvent(kind)||!control.isEmpty()&&!UiAuditRules.knownControl(control))return;
  if(events.size()==LIMIT)events.removeFirst();
  events.addLast(new Event(screen(),kind,control));
 }

 private static boolean attached(View view) {return view!=null&&view.isAttachedToWindow()&&view.isShown();}

 private static boolean cutText(View view) {
  if(!(view instanceof TextView)||view instanceof android.widget.EditText)return false;
  android.text.Layout layout=((TextView)view).getLayout();
  if(layout==null)return false;
  for(int line=0;line<layout.getLineCount();line++)if(layout.getEllipsisCount(line)>0)return true;
  return layout.getHeight()>view.getHeight()-view.getPaddingTop()-view.getPaddingBottom()+2;
 }

 private static Rect visible(View view) {
  Rect r=new Rect();
  if(!attached(view)||!view.getGlobalVisibleRect(r))r.setEmpty();
  return r;
 }

 JSONObject snapshot() throws JSONException {
  Map<String,View> source=overlay.isEmpty()?controls:overlayControls;
  JSONObject found=new JSONObject();
  JSONArray issues=new JSONArray(), sequence=new JSONArray();
  String active=screen();
  for(String required:UiAuditRules.required(active))
   if(!attached(source.get(required)))issues.put(new JSONObject().put("kind","missing").put("control",required));
  List<Map.Entry<String,View>> list=new ArrayList<>(source.entrySet());
  for(int index=0;index<list.size();index++) {
   Map.Entry<String,View> entry=list.get(index);
   String id=entry.getKey();View view=entry.getValue();
   if(!attached(view))continue;
   Rect bounds=visible(view);
   boolean clippedText=cutText(view);
   JSONObject item=new JSONObject().put("visible",!bounds.isEmpty()).put("textClipped",clippedText)
    .put("bounds",new JSONArray(new int[]{bounds.left,bounds.top,bounds.right,bounds.bottom}));
   found.put(id,item);
   if(!UiAuditRules.belongs(active,id))issues.put(new JSONObject().put("kind","wrong_screen").put("control",id));
   if(clippedText&&!bounds.isEmpty())issues.put(new JSONObject().put("kind","text_clipped").put("control",id));
   if(bounds.isEmpty())continue;
   for(int other=index+1;other<list.size();other++) {
    Map.Entry<String,View> peer=list.get(other);
    Rect overlap=visible(peer.getValue());
    if(overlap.intersect(bounds)&&overlap.width()>3&&overlap.height()>3)
     issues.put(new JSONObject().put("kind","overlap").put("control",id).put("with",peer.getKey()));
   }
  }
  for(Event e:events)sequence.put(new JSONObject().put("screen",e.screen).put("event",e.type).put("control",e.control));
  Configuration config=app.getResources().getConfiguration();
  return new JSONObject().put("schema","profilx-ui-audit-v1").put("version",BuildConfig.VERSION_NAME)
   .put("screen",active).put("parentScreen",route).put("widthDp",config.screenWidthDp).put("heightDp",config.screenHeightDp)
   .put("api",android.os.Build.VERSION.SDK_INT).put("fontScale",config.fontScale)
   .put("orientation",config.orientation==Configuration.ORIENTATION_LANDSCAPE?"landscape":"portrait")
   .put("controls",found).put("issues",issues).put("events",sequence);
 }

 void report() {
  event("report","audit.report");
  try {
   String data=snapshot().toString(2);
   TextView text=new TextView(app);
   text.setPadding(app.dp(18),app.dp(12),app.dp(18),app.dp(12));
   JSONObject captured=new JSONObject(data);
   text.setText("Ekran: "+screen()+"\n"+captured.getJSONArray("events").length()+" gezinme adımı · "
    +captured.getJSONArray("issues").length()+" işaretlenen yerleşim sorunu\n\n"
    +"Dosyada yalnızca ekran ve düğme kimlikleri ile yerleşim bilgisi bulunur. Şifre, müşteri bilgisi, ölçü, fotoğraf ve ekran görüntüsü alınmaz.");
   new AlertDialog.Builder(app).setTitle("Ekran sorunu bildir").setView(text).setNegativeButton("Kapat",null)
    .setPositiveButton("Raporu kaydet",(d,i)->save(data)).show();
  }catch(JSONException error){app.pdfMessage("Ekran raporu oluşturulamadı.");}
 }

 private void save(String data) {
  app.getPreferences(Activity.MODE_PRIVATE).edit().putString(PENDING,data).apply();
  try {
   app.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"ProfilX-Ekran-Sorunu.json"),EXPORT);
  }catch(RuntimeException error){
   app.getPreferences(Activity.MODE_PRIVATE).edit().remove(PENDING).apply();
   app.pdfMessage("Rapor dosyası seçicisi açılamadı.");
  }
 }

 void result(int status,Intent data) {
  android.content.SharedPreferences prefs=app.getPreferences(Activity.MODE_PRIVATE);
  String pending=prefs.getString(PENDING,"");
  prefs.edit().remove(PENDING).apply();
  Uri uri=data==null?null:data.getData();
  if(status!=Activity.RESULT_OK||uri==null||pending.isEmpty())return;
  try(OutputStream stream=app.getContentResolver().openOutputStream(uri)){
   if(stream==null)throw new java.io.IOException();
   stream.write(pending.getBytes(StandardCharsets.UTF_8));
   app.pdfMessage("Ekran raporu kaydedildi.");
  }catch(java.io.IOException|RuntimeException error){app.pdfMessage("Ekran raporu kaydedilemedi.");}
 }
}
