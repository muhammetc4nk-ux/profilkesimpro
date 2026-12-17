package com.profilkesim.pro;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.media.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import java.util.*;

/** Foreground-only QR and sound monitor. Never deducts stock without an operator's confirmation. */
@SuppressWarnings("deprecation")
final class SmartCutStation {
 private final MainActivity a;
 private final PieceInventoryWorkshop stock;
 private final String account;
 private boolean closed,foreground,readySurface,decoding,pending,cycle,lookupBusy,confirmBusy;
 private volatile int generation;
 private int warnings,confirmed,calibration;
 private double idle=Double.NaN,threshold=Double.NaN;
 private final ArrayList<Double> readings=new ArrayList<>();
 private SoundCutDetector detector;
 private PieceInventory selected,latched;
 private SurfaceView preview;
 private Camera camera;
 private AudioRecord audio;
 private volatile boolean recording;
 private long lastDecode,lastInvalidAt;
 private String lastInvalid="";
 private TextView status,selection,level,counts,calibrationStatus;
 private Button confirm,reject,clear;
 private ToneGenerator tone;
 private com.google.mlkit.vision.text.TextRecognizer numberReader;
 private long lastOcr;
 SmartCutStation(MainActivity a,PieceInventoryWorkshop stock){this.a=a;this.stock=stock;account=a.historyAccount();}
 void show(){
  a.pageBack=stock::stationBack;
  a.note("Telefonu hareketli parçalar ve talaştan uzak, güvenli bir konumda sabitleyin. Bu sistem testereyi durdurmaz ve güvenlik tertibatı değildir.");
  selection=a.planLabel(a.body,"Numara / QR bekleniyor",19,0xffdff5ff);
  status=a.planLabel(a.body,"Ortam ve testere sesini kalibre edin.",18,0xfff7d7a1);
  counts=a.planLabel(a.body,"Onaylanan: 0 · QR olmadan algılanan: 0",14,0xffdff5ff);
  preview=new SurfaceView(a);a.body.addView(preview,new LinearLayout.LayoutParams(-1,a.dp(210)));
  preview.getHolder().addCallback(new SurfaceHolder.Callback(){
   public void surfaceCreated(SurfaceHolder holder){readySurface=true;startCamera();}
   public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){startCamera();}
   public void surfaceDestroyed(SurfaceHolder holder){readySurface=false;stopCamera();}
  });
  EditText manual=a.input("Parça numarası (ör. P0042)","");
  a.button("Numarayı seç",()->acceptQr(StockNumbering.manual(manual.getText().toString())));
  a.button("Kamerayı aç / izin ver",()->a.requestMontageCameraPermission(granted->{if(!closed){if(granted)startCamera();else message("Kamera izni verilmedi.");}}));
  a.button("Numara / QR fotoğrafı seç",()->{if(cycle||pending){message("Önce mevcut işlemi sonuçlandırın.");return;}a.pickGeminiPhoto(uri->new Thread(()->{try{String text=StockQr.read(a,uri);a.runOnUiThread(()->acceptQr(text));}catch(Exception e){a.runOnUiThread(()->readNumberPhoto(uri));}},"smart-cut-photo-qr").start());});
  a.button("Mikrofonu aç / izin ver",a::requestSmartCutMic);
  level=a.planLabel(a.body,"Ses düzeyi: —",14,0xffdff5ff);
  calibrationStatus=a.planLabel(a.body,"Kalibrasyon: yapılmadı",14,0xffdff5ff);
  a.button("1. Ortam sesini ölç (3 sn)",()->calibrate(1));
  a.button("2. Testere sesini ölç (3 sn)",()->calibrate(2));
  confirm=a.button(a.body,"Kesimi onayla",this::confirm);
  reject=a.button(a.body,"Kesim olmadı / iptal",()->{if(pending){pending=false;latched=null;selected=null;update();}});
  clear=a.button(a.body,"Seçilen QR'ı temizle",()->{if(!cycle&&!pending){selected=null;update();}});
  a.button("Takibi kapat",stock::stationBack);
  update();
 }
 void resume(){
  if(closed||foreground)return;
  if(!java.util.Objects.equals(account,a.historyAccount())){stock.stationBack();return;}
  foreground=true;a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  startCamera();startAudio();
 }
 void pause(){
  if(!foreground)return;
  foreground=false;stopCamera();stopAudio();
  a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  if(calibration!=0){calibration=0;readings.clear();calibrationStatus.setText("Kalibrasyon yarıda kaldı. Tekrar ölçün.");}
  if(cycle){cycle=false;if(latched!=null)pending=true;}
  if(!Double.isNaN(threshold))detector=new SoundCutDetector(threshold);
  update();
 }
 void close(){if(closed)return;pause();closed=true;if(tone!=null){tone.release();tone=null;}if(numberReader!=null){numberReader.close();numberReader=null;}}
 void micPermission(boolean granted){if(closed)return;if(granted)startAudio();else message("Mikrofon izni verilmedi. Ses takibi kapalı.");}
 private void message(String text){if(!closed)Toast.makeText(a,text,Toast.LENGTH_LONG).show();}
 private void startCamera(){
  if(closed||!foreground||!readySurface||camera!=null||a.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
  try{
   int id=-1;Camera.CameraInfo info=new Camera.CameraInfo();
   for(int n=0;n<Camera.getNumberOfCameras();n++){Camera.getCameraInfo(n,info);if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){id=n;break;}}
   if(id<0&&Camera.getNumberOfCameras()>0)id=0;if(id<0)throw new IllegalStateException();
   Camera.getCameraInfo(id,info);camera=Camera.open(id);
   Camera.Parameters params=camera.getParameters();List<Camera.Size> sizes=params.getSupportedPreviewSizes();
   if(sizes!=null&&!sizes.isEmpty()){Camera.Size best=sizes.get(0);for(Camera.Size size:sizes)if(Math.abs(size.width*size.height-640*480)<Math.abs(best.width*best.height-640*480))best=size;params.setPreviewSize(best.width,best.height);}
   List<String> focus=params.getSupportedFocusModes();if(focus!=null&&focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
   params.setPreviewFormat(android.graphics.ImageFormat.NV21);camera.setParameters(params);
   int rotation=a.getWindowManager().getDefaultDisplay().getRotation()*90;
   final int imageRotation=(info.orientation-rotation+360)%360;
   camera.setDisplayOrientation(info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT?(360-(info.orientation+rotation)%360)%360:imageRotation);
   camera.setPreviewDisplay(preview.getHolder());
   camera.setPreviewCallback((bytes,cam)->{
    if(bytes==null||closed||!foreground||decoding||selected!=null||cycle||pending||calibration!=0||SystemClock.elapsedRealtime()-lastDecode<350)return;
    Camera.Size size=cam.getParameters().getPreviewSize();int w=size.width,h=size.height;
    if(bytes.length<w*h*3/2)return;lastDecode=SystemClock.elapsedRealtime();decoding=true;byte[] y=Arrays.copyOf(bytes,w*h*3/2);
    new Thread(()->{
     String text=null;
     try{
      PlanarYUVLuminanceSource source=new PlanarYUVLuminanceSource(y,w,h,0,0,w,h,false);
      Map<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);hints.put(DecodeHintType.POSSIBLE_FORMATS,Collections.singletonList(BarcodeFormat.QR_CODE));hints.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);
      text=new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(source)),hints).getText();
     }catch(Exception ignored){}
     String result=text;a.runOnUiThread(()->{if(result!=null){decoding=false;if(foreground&&!closed&&selected==null&&!pending&&!cycle)acceptQr(result);}else if(foreground&&!closed&&selected==null&&!pending&&!cycle&&SystemClock.elapsedRealtime()-lastOcr>=1000){lastOcr=SystemClock.elapsedRealtime();readLiveNumber(y,w,h,imageRotation);}else decoding=false;});
    },"smart-cut-live-qr").start();
   });
   camera.startPreview();
  }catch(Exception e){stopCamera();message("Canlı kamera açılamadı. QR fotoğrafı seçebilirsiniz.");}
 }
 private com.google.mlkit.vision.text.TextRecognizer numberReader(){
  if(numberReader==null)numberReader=com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS);return numberReader;
 }
 private void readLiveNumber(byte[] bytes,int w,int h,int rotation){
  try{
   com.google.mlkit.vision.common.InputImage image=com.google.mlkit.vision.common.InputImage.fromByteArray(bytes,w,h,rotation,com.google.mlkit.vision.common.InputImage.IMAGE_FORMAT_NV21);
   numberReader().process(image).addOnSuccessListener(result->{if(!closed&&foreground){String n=StockNumbering.fromText(result.getText());if(!n.isEmpty())acceptQr(n);}}).addOnCompleteListener(result->decoding=false);
  }catch(RuntimeException e){decoding=false;}
 }
 private void readNumberPhoto(android.net.Uri uri){
  if(closed)return;
  try{numberReader().process(com.google.mlkit.vision.common.InputImage.fromFilePath(a,uri)).addOnSuccessListener(result->{String n=StockNumbering.fromText(result.getText());if(n.isEmpty())message("Numara okunamadı. Elle girin.");else acceptQr(n);}).addOnFailureListener(e->message("Numara okunamadı."));}catch(Exception e){message("Fotoğraf açılamadı.");}
 }
 private void stopCamera(){Camera old=camera;camera=null;if(old!=null){try{old.setPreviewCallback(null);old.stopPreview();}catch(RuntimeException ignored){}try{old.release();}catch(RuntimeException ignored){}}}
 private void acceptQr(String payload){
  if(closed||!foreground||cycle||pending||selected!=null||lookupBusy)return;
  if(!payload.startsWith(StockQr.PIECE)&&StockNumbering.manual(payload).isEmpty())return;
  if(payload.equals(lastInvalid)&&SystemClock.elapsedRealtime()-lastInvalidAt<3000)return;
  lookupBusy=true;stock.stationLookup(payload,item->{lookupBusy=false;if(closed||!foreground||cycle||pending||selected!=null)return;
   if(item==null){lastInvalid=payload;lastInvalidAt=SystemClock.elapsedRealtime();message("Bu numara / QR firma stoğunda bulunamadı veya kesilmiş.");return;}
   selected=item;update();
  });
 }
 private void startAudio(){
  if(closed||!foreground||audio!=null||a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)return;
  try{
   int rate=16000,minimum=AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
   if(minimum<=0)throw new IllegalStateException();
   AudioRecord record=new AudioRecord(MediaRecorder.AudioSource.MIC,rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(minimum,6400));
   if(record.getState()!=AudioRecord.STATE_INITIALIZED){record.release();throw new IllegalStateException();}
   try{record.startRecording();}catch(RuntimeException e){record.release();throw e;}
   audio=record;recording=true;int token=++generation;
   new Thread(()->{
    short[] buffer=new short[1600];
    try{while(recording&&generation==token){
     int got=0;while(got<buffer.length&&recording&&generation==token){int n=record.read(buffer,got,buffer.length-got);if(n<=0)throw new IllegalStateException();got+=n;}
     if(got==buffer.length){double db=SoundCutDetector.db(buffer,got);a.runOnUiThread(()->{if(!closed&&foreground&&generation==token)sample(db);});}
    }}catch(RuntimeException error){a.runOnUiThread(()->{if(generation==token&&!closed){stopAudio();message("Mikrofon takibi durdu. Tekrar açın.");}});}
    finally{try{record.release();}catch(RuntimeException ignored){}}
   },"smart-cut-sound").start();
  }catch(RuntimeException e){stopAudio();message("Mikrofon açılamadı.");}
  update();
 }
 private void stopAudio(){recording=false;++generation;AudioRecord old=audio;audio=null;if(old!=null){try{old.stop();}catch(RuntimeException ignored){}}}
 private void calibrate(int phase){
  if(cycle||pending||calibration!=0){message("Önce mevcut işlemi tamamlayın.");return;}
  if(audio==null){message("Önce mikrofonu açın.");return;}
  if(phase==2&&Double.isNaN(idle)){message("Önce ortam sesini ölçün.");return;}
  calibration=phase;readings.clear();detector=null;threshold=Double.NaN;
  calibrationStatus.setText(phase==1?"Ortam ölçülüyor · testere kapalı olmalı":"Testere ölçülüyor · normal ve güvenli çalışma sesi");
  update();
 }
 private void sample(double db){
  level.setText(String.format(Locale.ROOT,"Ses düzeyi: %.0f dBFS",db));
  if(calibration!=0){
   readings.add(db);
   if(readings.size()==30){
    Collections.sort(readings);double value=readings.get(22);
    if(calibration==1){idle=value;calibrationStatus.setText("Ortam ölçüldü. Testere sesini ölçün.");}
    else{try{threshold=SoundCutDetector.threshold(idle,value);detector=new SoundCutDetector(threshold);calibrationStatus.setText("Kalibrasyon tamamlandı · Ses takibi hazır");}catch(IllegalArgumentException e){calibrationStatus.setText(e.getMessage());}}
    calibration=0;readings.clear();update();
   }
   return;
  }
  if(detector==null)return;
  SoundCutDetector.Event event=detector.sample(db);
  if(event==SoundCutDetector.Event.START){
   if(pending){cycle=true;warnings++;alert();update();return;}
   cycle=true;latched=selected;
   if(latched==null){warnings++;alert();}
   update();
  }else if(event==SoundCutDetector.Event.END&&cycle){
   cycle=false;if(latched!=null)pending=true;update();
  }
 }
 private void alert(){try{if(tone==null)tone=new ToneGenerator(AudioManager.STREAM_MUSIC,100);tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD,500);}catch(RuntimeException ignored){}}
 private void update(){
  if(status==null)return;
  selection.setText(selected==null?"Numara / QR bekleniyor":selected.number+" · "+ProfileIdentity.display(selected.profile)+" · "+selected.name+"\n"+selected.system+" · "+selected.color+"\n"+ShopDimensions.mm(selected.length)+" mm × "+selected.quantity+" adet · Raf: "+(selected.rack.isEmpty()?"Belirtilmedi":selected.rack));
  String label=calibration!=0?"Kalibrasyon sürüyor":pending?"Kesim sesi algılandı. Stok düşümü için onay bekleniyor.":cycle?(latched==null?"UYARI: QR okutulmadan yüksek ses algılandı!":"Kesim sesi algılanıyor…"):audio==null?"Mikrofon kapalı":detector==null?"Önce ses kalibrasyonu yapın":selected==null?"Hazır · Numara veya QR gösterin":"Hazır · Kesim sesi bekleniyor";
  status.setText(label);status.setTextColor(cycle&&latched==null?0xffff8090:pending?0xffffd18b:0xffdff5ff);
  counts.setText("Onaylanan: "+confirmed+" · QR olmadan / onaysız algılanan: "+warnings);
  confirm.setEnabled(pending&&latched!=null&&!cycle&&!confirmBusy);reject.setEnabled(pending&&!cycle&&!confirmBusy);clear.setEnabled(selected!=null&&!pending&&!cycle);
 }
 private void confirm(){
  if(!pending||latched==null||cycle||confirmBusy)return;
  PieceInventory item=latched;
  EditText qty=new EditText(a);qty.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);qty.setText("1");
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Gerçekten kaç parça kullanıldı?").setMessage(item.number+" · "+ProfileIdentity.display(item.profile)+" · "+ShopDimensions.mm(item.length)+" mm · Mevcut "+item.quantity+" adet. Ses tek başına kesim kanıtı değildir.").setView(qty).setNegativeButton("Vazgeç",null).setPositiveButton("Stoğu düş",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   int amount;try{amount=Integer.parseInt(qty.getText().toString().trim());if(amount<1||amount>item.quantity)throw new NumberFormatException();}catch(NumberFormatException e){qty.setError("1 ile "+item.quantity+" arasında adet girin.");return;}
   confirmBusy=true;dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);update();
   stock.stationConfirm(item,amount,ok->{confirmBusy=false;dialog.dismiss();if(closed)return;if(ok)confirmed+=amount;else message("Stok değişmiş veya kayıt kullanılamıyor. QR'ı yeniden okutun.");pending=false;latched=null;selected=null;update();});
  }));dialog.show();
 }
}
