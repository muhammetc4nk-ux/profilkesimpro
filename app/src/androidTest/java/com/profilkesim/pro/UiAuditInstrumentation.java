package com.profilkesim.pro;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.json.JSONArray;
import org.json.JSONObject;

public final class UiAuditInstrumentation extends Instrumentation {
 private static final long TIMEOUT=16_000;
 private Bundle arguments;
 private UiAuditFixtureActivity app;
 private File output;
 private JSONObject report;
 private final JSONArray checks=new JSONArray();
 private String current="startup";

 @Override public void onCreate(Bundle args){super.onCreate(args);arguments=args==null?new Bundle():args;start();}

 @Override public void onStart(){
  Bundle result=new Bundle();
  int status=Activity.RESULT_OK;
  try {
   output=new File(getTargetContext().getFilesDir(),"ui-audit");
   if(!output.isDirectory()&&!output.mkdirs())throw new IllegalStateException("Report folder could not be created");
   report=new JSONObject().put("schema","profilx-ui-test-v1")
    .put("version",BuildConfig.VERSION_NAME).put("profile",arguments.getString("profile","default")).put("checks",checks);
   Class<?> fixture=Class.forName("com.profilkesim.pro.UiAuditFixtureActivity");
   app=(UiAuditFixtureActivity)startActivitySync(new Intent(getTargetContext(),fixture).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
   waitForIdleSync();
   String replay=arguments.getString("replay","");
   if(replay.isEmpty())suite();else replay(replay);
   report.put("status","passed");
   result.putString("stream","\nUI audit passed.\n");
  }catch(Throwable failure){
   status=Activity.RESULT_CANCELED;
   try {
    if(report!=null)report.put("status","failed").put("failure",String.valueOf(failure.getMessage())).put("step",current);
    capture("failure");
   }catch(Exception ignored){}
   result.putString("stream","\nUI audit failed at "+current+": "+failure.getMessage()+"\n");
  }finally{
   try {
    if(report!=null)try(FileOutputStream file=new FileOutputStream(new File(output,"report.json"))){
     file.write(report.toString(2).getBytes(StandardCharsets.UTF_8));
    }
   }catch(Exception failure){
    status=Activity.RESULT_CANCELED;
    result.putString("stream","\nUI audit report could not be written.\n");
   }
   finish(status,result);
  }
 }

 private void verifyWorkshopPhoto() throws Exception {
  current = "workshop-photo";
  Bitmap photo = Bitmap.createBitmap(1240, 780, Bitmap.Config.ARGB_8888);
  android.graphics.Canvas canvas = new android.graphics.Canvas(photo);
  canvas.drawColor(android.graphics.Color.WHITE);
  android.graphics.Paint ink = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
  ink.setColor(android.graphics.Color.BLACK);
  ink.setTextSize(38);
  ink.setTypeface(android.graphics.Typeface.MONOSPACE);
  ink.setStrokeWidth(5);
  int[] lefts = {88, 735};
  String[] labels = {"P1", "P2"};
  String[] widths = {"1240", "1660"}, heights = {"1480", "1725"};
  for (int i = 0; i < lefts.length; i++) {
   int left = lefts[i];
   ink.setStyle(android.graphics.Paint.Style.STROKE);
   canvas.drawRect(left, 180, left + 410, 630, ink);
   ink.setStyle(android.graphics.Paint.Style.FILL);
   canvas.drawText(labels[i], left + 26, 257, ink);
   canvas.drawText("DIS EN " + widths[i], left + 26, 333, ink);
   canvas.drawText("DIS BOY " + heights[i], left + 26, 402, ink);
  }
  try (com.google.mlkit.vision.text.TextRecognizer recognizer =
       com.google.mlkit.vision.text.TextRecognition.getClient(
        com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)) {
   DrawingDimensions scan = DrawingPhotoReader.scan(photo, recognizer);
   check(scan.positions().size() == 2, "Workshop photo must return both positions.");
   for (int i = 0; i < labels.length; i++) {
    DrawingDimensions.Position item = scan.positions().get(i);
    check(labels[i].equals(item.label), "Position label did not match: " + item.label);
    check(item.drawing.width == Integer.parseInt(widths[i]) * 10
     && item.drawing.height == Integer.parseInt(heights[i]) * 10,
     "Workshop photo lost the outside measurements at " + labels[i] + ".");
   }
   report.put("workshopPhotoPositions", scan.positions().size());
  } finally { photo.recycle(); }
 }

 private void suite()throws Exception{
  String profile=arguments.getString("profile","default");
  if ("default".equals(profile)) verifyWorkshopPhoto();
  JSONObject initial=onMain(()->snapshot());
  if("compact".equals(profile))check(initial.getInt("widthDp")<=360&&initial.getDouble("fontScale")>=1.25,"Compact large-text profile not active");
  if("wide".equals(profile))check("landscape".equals(initial.getString("orientation")),"Landscape profile not active");
  inspect("home",UiAuditRules.HOME);
  tap("home.aldox");chooseFirstDialogItem();inspect("aldox",UiAuditRules.WORKSHOP);back(UiAuditRules.HOME);
  tap("home.c60");chooseFirstDialogItem();inspect("c60",UiAuditRules.WORKSHOP);back(UiAuditRules.HOME);
  tap("home.balcony");inspect("balcony",UiAuditRules.BALCONY);
  tap("balcony.albert");inspect("albert",UiAuditRules.ALBERT);
  tap("albert.slide");inspect("slide-folder",UiAuditRules.SLIDE_FOLDER);
  View origin=onMain(()->app.audit().view("slide.new"));
  onMain(()->{origin.requestFocus();return null;});
  tap("slide.new");onMain(()->{origin.performClick();return null;});
  expect(UiAuditRules.SLIDE_FORM);
  fillSlide();
  type("slide.width","2656");
  keyboard();
  tap("slide.scan");
  back(UiAuditRules.SLIDE_FOLDER);back(UiAuditRules.ALBERT);back(UiAuditRules.BALCONY);back(UiAuditRules.HOME);
  tap("home.pvc");inspect("pvc-during-scan",UiAuditRules.PVC);
  check(onMain(()->app.finishSyntheticScan()),"Expected a delayed scan");
  expect(UiAuditRules.PVC);
  check(onMain(()->app.audit().view("slide.scan.apply"))==null,"Slide action leaked into PVC");
  tap("pvc.drawing");inspect("pvc-editor",UiAuditRules.WORKSPACE);
  webRoute("pvc");
  tap("workspace.back");expect(UiAuditRules.PVC);
  back(UiAuditRules.HOME);
  tap("home.thermal");inspect("thermal",UiAuditRules.THERMAL);
  tap("thermal.drawing");webRoute("thermal");
  tap("workspace.back");back(UiAuditRules.HOME);
  tap("home.balcony");tap("balcony.albert");tap("albert.slide");tap("slide.resume");
  inspect("slide-restored",UiAuditRules.SLIDE_FORM);
  check("2656".equals(value("slide.width")),"Edited width was overwritten by the delayed scan");
  check(onMain(()->{View button=app.audit().view("slide.scan.apply");return button!=null&&button.isShown();}),"Scan did not return to originating draft");
  // The scan remains a suggestion until explicitly accepted.
  tap("slide.calculate");inspect("slide-result",UiAuditRules.SLIDE_RESULT);
  View pdf=onMain(()->app.audit().view("slide.pdf"));
  tap("slide.pdf");onMain(()->{pdf.performClick();return null;});
  inspect("slide-pdf",UiAuditRules.PDF);
  for(String key:UiAuditRules.required(UiAuditRules.PDF))bounds(key);
  tap("pdf.close");expect(UiAuditRules.SLIDE_RESULT);
  back(UiAuditRules.SLIDE_FORM);
  check("2656".equals(value("slide.width")),"PDF round trip changed the width");
  back(UiAuditRules.SLIDE_FOLDER);
  back(UiAuditRules.ALBERT);back(UiAuditRules.BALCONY);
 }

 private void webRoute(String id)throws Exception{
  long end=SystemClock.uptimeMillis()+TIMEOUT;
  while(SystemClock.uptimeMillis()<end) {
   AtomicReference<String> result=new AtomicReference<>();
   onMain(()->{
    for(int i=0;i<app.root.getChildCount();i++)if(app.root.getChildAt(i) instanceof CompositeWorkspace) {
     ((CompositeWorkspace)app.root.getChildAt(i)).evaluateJavascript(
      "(function(){const e=id=>document.getElementById(id);"+
      "const stage=e('drawingStage').getBoundingClientRect(),b=e('drawingBrand'),r=b.getBoundingClientRect();"+
      "const hit=document.elementFromPoint(r.x+r.width/2,r.y+r.height/2);"+
      "return [document.body.dataset.route||'',!e('joinery').hidden,e('draw').hidden,e('opt').hidden,e('compositeNav').hidden,"+
      "stage.width>=190&&stage.height>=150,!!hit&&b.contains(hit)].join('|');})()",result::set);
    }
    return null;
   });
   long deadline=SystemClock.uptimeMillis()+1800;
   while(result.get()==null&&SystemClock.uptimeMillis()<deadline)SystemClock.sleep(25);
   String raw=result.get();
   if(("\""+id+"|true|true|true|true|true|true\"").equals(raw))return;
   SystemClock.sleep(150);
  }
  throw new AssertionError("Web drawing did not isolate module "+id);
 }

 private void keyboard()throws Exception{
  current="slide-form-keyboard";
  EditText width=(EditText)onMain(()->app.audit().view("slide.width"));
  onMain(()->{
   width.requestFocus();
   width.requestRectangleOnScreen(new Rect(0,0,width.getWidth(),width.getHeight()),true);
   android.view.inputmethod.InputMethodManager ime=app.getSystemService(android.view.inputmethod.InputMethodManager.class);
   if(ime!=null)ime.showSoftInput(width,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
   return null;
  });
  if(Build.VERSION.SDK_INT>=30) {
   until(()->onMain(()->width.getRootWindowInsets()!=null&&width.getRootWindowInsets().isVisible(WindowInsets.Type.ime())),
    "Keyboard did not become visible");
  }
  bounds("slide.width");
  capture("slide-keyboard");
  onMain(()->{
   android.view.inputmethod.InputMethodManager ime=app.getSystemService(android.view.inputmethod.InputMethodManager.class);
   if(ime!=null)ime.hideSoftInputFromWindow(width.getWindowToken(),0);
   width.clearFocus();
   return null;
  });
  if(Build.VERSION.SDK_INT>=30)until(()->onMain(()->width.getRootWindowInsets()!=null&&!width.getRootWindowInsets().isVisible(WindowInsets.Type.ime())),
   "Keyboard did not close");
 }

 private void fillSlide(){
  if(value("slide.width").isEmpty())type("slide.width","2655");
  if(value("slide.height").isEmpty())type("slide.height","2100");
 }

 private void replay(String encoded)throws Exception{
  if(encoded.length()>32_000)throw new IllegalArgumentException("Replay is too large");
  byte[] decoded=android.util.Base64.decode(encoded,android.util.Base64.NO_WRAP);
  JSONObject replay=new JSONObject(new String(decoded,StandardCharsets.UTF_8));
  if(!"profilx-ui-audit-v1".equals(replay.getString("schema")))throw new IllegalArgumentException("Unsupported replay schema");
  JSONArray events=replay.getJSONArray("events");
  if(events.length()>40)throw new IllegalArgumentException("Too many replay steps");
  for(int i=0;i<events.length();i++){
   JSONObject row=events.getJSONObject(i);
   String screen=row.getString("screen"),event=row.getString("event"),control=row.optString("control","");
   if(!UiAuditRules.knownRoute(screen)||!UiAuditRules.knownEvent(event)||!control.isEmpty()&&!UiAuditRules.knownControl(control))
    throw new IllegalArgumentException("Unknown replay action");
   current="replay-"+(i+1)+"-"+screen;
   switch(event){
    case "screen": case "overlay_open":
     if(UiAuditRules.ALBERT_LOCK.equals(screen)&&UiAuditRules.ALBERT.equals(onMain(()->app.audit().screen())))break;
     expect(screen);inspect(current,screen);break;
    case "overlay_close":
     if(screen.equals(onMain(()->app.audit().screen())))pressBack();
     break;
    case "tap":
     if("audit.report".equals(control)||"pdf.download".equals(control)||"albert.enter".equals(control))break;
     expect(screen);
     if(UiAuditRules.SLIDE_FORM.equals(screen))fillSlide();
     if("slide.scan.apply".equals(control)){tap(control);pressDialogButton("Ölçüleri uygula");}
     else {tap(control);if("home.aldox".equals(control)||"home.c60".equals(control))chooseFirstDialogItem();}
     break;
    case "back": pressBack();break;
    case "scan_applied":
     check(onMain(()->{View candidate=app.audit().view("slide.scan.apply");return candidate!=null&&!candidate.isShown();}),"Scan suggestion was not applied");
     break;
    case "scan_ready":
     if(!onMain(()->app.finishSyntheticScan()))throw new AssertionError("No started scan in replay");
     break;
    default: break;
   }
  }
 }

 private void chooseFirstDialogItem()throws Exception{
  until(()->{
   AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
   if(root==null)return false;
   return clickFirstListItem(root);
  },"Brand selection dialog did not open");
 }

 private boolean clickFirstListItem(AccessibilityNodeInfo node){
  if("android.widget.ListView".contentEquals(node.getClassName()))for(int i=0;i<node.getChildCount();i++){
   AccessibilityNodeInfo child=node.getChild(i);
   if(child!=null&&child.isClickable()&&child.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
  }
  for(int i=0;i<node.getChildCount();i++){
   AccessibilityNodeInfo child=node.getChild(i);
   if(child!=null&&clickFirstListItem(child))return true;
  }
  return false;
 }

 private void pressDialogButton(String label)throws Exception{
  until(()->{
   AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
   if(root==null)return false;
   for(AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByText(label))if(node.isClickable())
    return node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
   return false;
  },"Dialog action unavailable");
 }

 private void inspect(String name,String screen)throws Exception{
  current=name;expect(screen);
  JSONObject state=onMain(()->snapshot());
  capture(name);
  checks.put(new JSONObject().put("name",name).put("snapshot",state));
  check(state.getJSONArray("issues").length()==0,"Layout rule failed: "+state.getJSONArray("issues"));
 }

 private void capture(String name)throws Exception{
  Bitmap image=getUiAutomation().takeScreenshot();
  if(image==null)throw new IllegalStateException("Screenshot unavailable");
  try(FileOutputStream file=new FileOutputStream(new File(output,name+".png"))){
   if(!image.compress(Bitmap.CompressFormat.PNG,100,file))throw new IllegalStateException("Screenshot could not be written");
  }finally{image.recycle();}
 }

 private JSONObject snapshot(){
  try{return app.audit().snapshot();}
  catch(org.json.JSONException error){throw new IllegalStateException(error);}
 }

 private void tap(String control)throws Exception{
  current=control;
  Rect target=bounds(control);
  long now=SystemClock.uptimeMillis();
  MotionEvent down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,target.centerX(),target.centerY(),0);
  MotionEvent up=MotionEvent.obtain(now,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,target.centerX(),target.centerY(),0);
  try{
   down.setSource(InputDevice.SOURCE_TOUCHSCREEN);up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
   check(getUiAutomation().injectInputEvent(down,true)&&getUiAutomation().injectInputEvent(up,true),"Could not tap "+control);
  }finally{down.recycle();up.recycle();}
  waitForIdleSync();
 }

 private Rect bounds(String control)throws Exception{
  AtomicReference<Rect> found=new AtomicReference<>();
  until(()->onMain(()->{
   View view=app.audit().view(control);
   if(view==null||!view.isShown())return false;
   view.requestRectangleOnScreen(new Rect(0,0,view.getWidth(),view.getHeight()),true);
   Rect clip=new Rect();
   if(!view.getLocalVisibleRect(clip)||clip.width()*2<view.getWidth()||clip.height()*2<view.getHeight())return false;
   int[] location=new int[2];
   view.getLocationOnScreen(location);clip.offset(location[0],location[1]);
   Rect device=new Rect();view.getWindowVisibleDisplayFrame(device);
   if(!clip.intersect(device))return false;
   found.set(clip);return true;
  }),"Control not reachable: "+control);
  return found.get();
 }

 private String value(String control){return onMain(()->((EditText)app.audit().view(control)).getText().toString());}
 private void type(String control,String value){onMain(()->{((EditText)app.audit().view(control)).setText(value);return null;});}
 private void pressBack(){sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);waitForIdleSync();}
 private void back(String route)throws Exception{pressBack();expect(route);}
 private void expect(String route)throws Exception{
  until(()->route.equals(onMain(()->app.audit().screen())),"Expected "+route+", found "+onMain(()->app.audit().screen()));
 }

 private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
 private void until(Supplier<Boolean> condition,String failure)throws Exception{
  long end=SystemClock.uptimeMillis()+TIMEOUT;
  while(SystemClock.uptimeMillis()<end){
   if(condition.get())return;
   SystemClock.sleep(120);
  }
  throw new AssertionError(failure);
 }

 private <T>T onMain(Supplier<T> work){
  AtomicReference<T> value=new AtomicReference<>();
  AtomicReference<Throwable> error=new AtomicReference<>();
  runOnMainSync(()->{try{value.set(work.get());}catch(Throwable failure){error.set(failure);}});
  if(error.get()!=null)throw new IllegalStateException(error.get());
  return value.get();
 }
}
