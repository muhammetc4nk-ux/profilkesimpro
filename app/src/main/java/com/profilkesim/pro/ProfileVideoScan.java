package com.profilkesim.pro;

import android.app.AlertDialog;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.util.Base64;
import android.widget.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import org.json.*;
import java.io.ByteArrayOutputStream;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Multi-view video inspection. Frames are observations, not a reconstructed 3-D model. */
final class ProfileVideoScan {
 static final int SAMPLES=8;
 static final class Result {
  final List<Bitmap> frames;final List<Long> timestamps;String evidence;
  Result(List<Bitmap> f,List<Long> t,String text){frames=f;timestamps=t;evidence=text;}

 }
 interface Selected{void accept(Result video,Bitmap selected);}
 // Existing rack-photo storage accepts one bounded JPEG. Use a recognizable, compact
 // image strip to persist multiple real video frames without changing server schemas.
 private static final int TILE=200, HEADER=20, MARK=0xff0b7766;
 static String capturedViews(Result result){
  int count=result.frames.size(),w=count*TILE,h=TILE+HEADER;Bitmap sheet=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(sheet);canvas.drawColor(Color.WHITE);Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);
  p.setColor(MARK);canvas.drawRect(0,0,w,HEADER,p);p.setColor(Color.WHITE);p.setTextSize(13);canvas.drawText("OptiProfil 360 · "+count+" kare",8,15,p);
  for(int i=0;i<count;i++){Bitmap b=result.frames.get(i);float scale=Math.min((TILE-4f)/b.getWidth(),(TILE-4f)/b.getHeight());int bw=Math.round(b.getWidth()*scale),bh=Math.round(b.getHeight()*scale),x=i*TILE+(TILE-bw)/2,y=HEADER+(TILE-bh)/2;canvas.drawBitmap(b,null,new Rect(x,y,x+bw,y+bh),p);}
  try{ByteArrayOutputStream out=new ByteArrayOutputStream();for(int q=80;q>=20;q-=10){out.reset();sheet.compress(Bitmap.CompressFormat.JPEG,q,out);if(out.size()<=85000)return Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);}return "";}finally{sheet.recycle();}
 }
 private static Bitmap decode(String encoded){try{byte[] bytes=Base64.decode(encoded,Base64.DEFAULT);return BitmapFactory.decodeByteArray(bytes,0,bytes.length);}catch(RuntimeException e){return null;}}
 private static boolean isStrip(Bitmap bitmap){if(bitmap.getHeight()!=TILE+HEADER||bitmap.getWidth()%TILE!=0||bitmap.getWidth()/TILE<1||bitmap.getWidth()/TILE>SAMPLES)return false;int pixel=bitmap.getPixel(bitmap.getWidth()-8,8);return Math.abs(Color.red(pixel)-Color.red(MARK))<30&&Math.abs(Color.green(pixel)-Color.green(MARK))<30&&Math.abs(Color.blue(pixel)-Color.blue(MARK))<30;}
 static boolean isSaved(String encoded){
  if(encoded==null||encoded.isEmpty())return false;
  try{Bitmap b=decode(encoded);if(b==null)return false;try{return isStrip(b);}finally{b.recycle();}}catch(RuntimeException e){return false;}
 }
 static void start(MainActivity a,Selected selected){
  new AlertDialog.Builder(a).setTitle("360° video ile profil tara")
   .setItems(new String[]{"Video çek","Galeriden video seç"},(d,w)->a.openProfileVideo(w==0,uri->scan(a,uri,selected))).setNegativeButton("Geri",null).show();
 }
 private static void scan(MainActivity a,Uri uri,Selected selected){
  LinearLayout target=a.body;ProgressBar bar=new ProgressBar(a);bar.setIndeterminate(true);LinearLayout panel=new LinearLayout(a);panel.setPadding(a.dp(16),a.dp(16),a.dp(16),a.dp(16));panel.addView(bar);TextView status=new TextView(a);status.setText("Video kareleri taranıyor…");panel.addView(status);
  AlertDialog wait=new AlertDialog.Builder(a).setTitle("360° profil taraması").setView(panel).setCancelable(false).create();wait.show();
  new Thread(()->{
   MediaMetadataRetriever retriever=new MediaMetadataRetriever();TextRecognizer reader=null;List<Bitmap> frames=new ArrayList<>();List<Long> times=new ArrayList<>();Set<String> observed=new LinkedHashSet<>();
   try{
    retriever.setDataSource(a,uri);String raw=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);long duration=Long.parseLong(raw);if(duration<500||duration>180000)throw new IllegalArgumentException("0,5 saniye – 3 dakika arası video seçin.");
    reader=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    for(int i=0;i<SAMPLES;i++){
     long ms=Math.min(duration-1,((2L*i+1)*duration)/(2*SAMPLES));Bitmap b;
     if(android.os.Build.VERSION.SDK_INT>=27)b=retriever.getScaledFrameAtTime(ms*1000,MediaMetadataRetriever.OPTION_CLOSEST,900,900);
     else b=retriever.getFrameAtTime(ms*1000,MediaMetadataRetriever.OPTION_CLOSEST);
     if(b==null)continue;
     float scale=Math.min(1f,900f/Math.max(b.getWidth(),b.getHeight()));Bitmap small=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*scale)),Math.max(1,Math.round(b.getHeight()*scale)),true);if(small!=b)b.recycle();frames.add(small);times.add(ms);
     try{String text=Tasks.await(reader.process(InputImage.fromBitmap(small,0)),10,TimeUnit.SECONDS).getText();if(!text.trim().isEmpty())observed.add(text.trim());}catch(Exception ignored){}
     final int n=i+1;a.runOnUiThread(()->status.setText(n+"/"+SAMPLES+" açı tarandı…"));
    }
    if(frames.isEmpty())throw new IllegalArgumentException("Videodan görüntü alınamadı.");
    String evidence=android.text.TextUtils.join("\n",observed);if(evidence.length()>6000)evidence=evidence.substring(0,6000);
    Result result=new Result(frames,times,evidence);
    a.runOnUiThread(()->{wait.dismiss();if(a.body==target&&!a.isFinishing())inspect(a,result,selected);else for(Bitmap b:frames)b.recycle();});
   }catch(Exception e){for(Bitmap b:frames)b.recycle();a.runOnUiThread(()->{wait.dismiss();if(a.body==target)Toast.makeText(a,"Video taranamadı. Daha kısa video deneyin.",Toast.LENGTH_LONG).show();});}
   finally{if(reader!=null)reader.close();try{retriever.release();}catch(Exception ignored){}}
  },"profile-video-scan").start();
 }
 private static LinearLayout viewer(MainActivity a,List<Bitmap> frames,List<Long> times,int[] position){
  LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(a.dp(12),a.dp(8),a.dp(12),a.dp(8));
  ImageView image=new ImageView(a);image.setScaleType(ImageView.ScaleType.FIT_CENTER);box.addView(image,new LinearLayout.LayoutParams(-1,a.dp(250)));
  TextView index=new TextView(a);box.addView(index);SeekBar seek=new SeekBar(a);seek.setMax(Math.max(0,frames.size()-1));box.addView(seek);
  Runnable refresh=()->{image.setImageBitmap(frames.get(position[0]));index.setText("Açı / kare "+(position[0]+1)+" / "+frames.size()+(times.isEmpty()?"":String.format(Locale.ROOT," · %.1f sn",times.get(position[0])/1000.0)));};refresh.run();
  seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean fromUser){position[0]=p;refresh.run();}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  final float[] down={0};image.setOnTouchListener((v,e)->{if(e.getAction()==android.view.MotionEvent.ACTION_DOWN){down[0]=e.getX();return true;}if(e.getAction()==android.view.MotionEvent.ACTION_UP){float dx=e.getX()-down[0];if(Math.abs(dx)>a.dp(30))seek.setProgress(Math.max(0,Math.min(frames.size()-1,position[0]+(dx<0?1:-1))));v.performClick();return true;}return true;});
  return box;
 }
 private static void inspect(MainActivity a,Result r,Selected selected){
  int[] position={0};LinearLayout box=viewer(a,r.frames,r.timestamps,position);
  TextView details=new TextView(a);details.setMaxLines(5);details.setText(r.evidence.isEmpty()?"Görünen kod okunamadı. Profilin kesitini katalogdan karşılaştırın.":"Videodan okunan yazılar:\n"+r.evidence);box.addView(details);
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("360° profil kareleri").setView(box).setNegativeButton("Geri",null).setNeutralButton("3B kesit",null).setPositiveButton("Katalog / kaydet",(d,w)->selected.accept(r,r.frames.get(position[0]))).create();
  dialog.show();dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->ProfileSectionPreview.show(a,r.frames.get(position[0])));
 }
 static void showSaved(MainActivity a,String encoded){
  Bitmap strip=decode(encoded);if(strip==null||!isStrip(strip)){if(strip!=null)strip.recycle();Toast.makeText(a,"Çok açılı görüntü bulunamadı.",Toast.LENGTH_LONG).show();return;}
  List<Bitmap> frames=new ArrayList<>();for(int i=0;i<strip.getWidth()/TILE;i++)frames.add(Bitmap.createBitmap(strip,i*TILE,HEADER,TILE,TILE));strip.recycle();
  int[] position={0};AlertDialog d=new AlertDialog.Builder(a).setTitle("Kaydedilen 360° profil kareleri").setView(viewer(a,frames,Collections.emptyList(),position)).setNeutralButton("3B kesit",null).setPositiveButton("Kapat",null).create();d.setOnDismissListener(v->{for(Bitmap b:frames)b.recycle();});d.show();d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->ProfileSectionPreview.show(a,frames.get(position[0])));
 }
}
