package com.profilkesim.pro;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import java.io.*;
import java.util.*;
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.QRCodeWriter;

/** QR payloads are identifiers, not commands. Labels remain valid after edits. */
final class StockQr {
 static final String PIECE="OPTIPROFIL:PIECE:", RACK="OPTIPROFIL:RACK:";
 static String piece(String id){return PIECE+id;}
 static String rack(String name){return RACK+Uri.encode(name);}
 static String read(MainActivity a,Uri uri)throws Exception{
  BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
  try(InputStream in=a.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,options);}
  int sample=1;while(Math.max(options.outWidth,options.outHeight)/sample>2200)sample*=2;
  options.inJustDecodeBounds=false;options.inSampleSize=sample;
  Bitmap b;try(InputStream in=a.getContentResolver().openInputStream(uri)){b=BitmapFactory.decodeStream(in,null,options);}
  if(b==null)throw new IOException("Fotoğraf okunamadı.");
  try{
   int w=b.getWidth(),h=b.getHeight();int[] px=new int[w*h];b.getPixels(px,0,w,0,0,w,h);
   RGBLuminanceSource source=new RGBLuminanceSource(w,h,px);
   Map<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);hints.put(DecodeHintType.POSSIBLE_FORMATS,Collections.singletonList(BarcodeFormat.QR_CODE));hints.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);
   return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(source)),hints).getText();
  }finally{b.recycle();}
 }
 static final class Label{
  final String payload,code,name,detail,location;
  Label(String payload,String code,String name,String detail,String location){this.payload=payload;this.code=code;this.name=name;this.detail=detail;this.location=location;}
 }
 static Label label(PieceInventory item){return new Label(piece(item.id),(item.number.isEmpty()?ProfileIdentity.display(item.profile):item.number+" · "+ProfileIdentity.display(item.profile)),item.name,ShopDimensions.mm(item.length)+" mm · "+item.color,"Raf: "+(item.rack.isEmpty()?"Belirtilmedi":item.rack));}
 static Label rackLabel(String rack){return new Label(rack(rack),"RAF "+rack,"Stok konumu","","Raf QR kodu");}
 static void print(MainActivity a,List<Label> labels){
  if(labels.isEmpty()){android.widget.Toast.makeText(a,"Etiketlenecek kayıt yok.",android.widget.Toast.LENGTH_LONG).show();return;}
  String[] options={"12 etiket / A4","24 etiket / A4","40 etiket / A4"};
  new AlertDialog.Builder(a).setTitle("A4 QR etiketi").setItems(options,(d,w)->{
   int size=new int[]{12,24,40}[w];
   new Thread(()->{try{File f=pdf(a,labels,size);a.runOnUiThread(()->offer(a,f));}catch(Exception e){a.runOnUiThread(()->android.widget.Toast.makeText(a,"Etiket PDF oluşturulamadı.",android.widget.Toast.LENGTH_LONG).show());}},"stock-labels").start();
  }).setNegativeButton("Vazgeç",null).show();
 }
 static File pdf(MainActivity a,List<Label> labels,int size)throws Exception{
  int cols=size==12?3:size==24?4:5,rows=size/cols;
  File folder=new File(a.getCacheDir(),"camera");if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException();
  File out=File.createTempFile("OptiProfil-A4-QR-",".pdf",folder);
  PdfDocument pdf=new PdfDocument();
  try{
   for(int start=0;start<labels.size();start+=size){
    PdfDocument.Page page=pdf.startPage(new PdfDocument.PageInfo.Builder(595,842,start/size+1).create());
    Canvas c=page.getCanvas();c.drawColor(Color.WHITE);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    float width=565f/cols,height=812f/rows;
    for(int k=0;k<size&&start+k<labels.size();k++){
     Label label=labels.get(start+k);float x=15+(k%cols)*width,y=15+(k/cols)*height;
     paint.setColor(0xffaaaaaa);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.5f);c.drawRect(x,y,x+width,y+height,paint);paint.setStyle(Paint.Style.FILL);
     BitMatrix matrix=new QRCodeWriter().encode(label.payload,BarcodeFormat.QR_CODE,1,1);
     float qr=Math.min(width-12,height-46);float step=qr/matrix.getWidth(),left=x+(width-qr)/2,top=y+4;
     paint.setColor(Color.BLACK);paint.setAntiAlias(false);
     for(int row=0;row<matrix.getHeight();row++)for(int col=0;col<matrix.getWidth();col++)if(matrix.get(col,row))c.drawRect(left+col*step,top+row*step,left+(col+1)*step,top+(row+1)*step,paint);
     paint.setAntiAlias(true);
     float line=top+qr+10;draw(c,paint,label.code,x,width,line,9,true);draw(c,paint,label.name,x,width,line+9,7,false);draw(c,paint,label.detail,x,width,line+18,8,true);draw(c,paint,label.location,x,width,line+28,7,false);
    }
    pdf.finishPage(page);
   }
   try(FileOutputStream stream=new FileOutputStream(out)){pdf.writeTo(stream);}return out;
  }finally{pdf.close();}
 }
 private static void draw(Canvas c,Paint p,String text,float x,float w,float y,float size,boolean bold){
  p.setColor(Color.BLACK);p.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);p.setTextSize(size);p.setTextAlign(Paint.Align.CENTER);
  String shown=text;while(shown.length()>1&&p.measureText(shown)>w-8)shown=shown.substring(0,shown.length()-1);
  if(!shown.equals(text)&&shown.length()>2)shown=shown.substring(0,shown.length()-1)+"…";c.drawText(shown,x+w/2,y,p);
 }
 private static void offer(MainActivity a,File f){
  Uri uri=androidx.core.content.FileProvider.getUriForFile(a,a.getPackageName()+".photos",f);
  new AlertDialog.Builder(a).setTitle("A4 QR etiketleri hazır").setMessage("PDF'yi açıp yazdırabilir veya paylaşabilirsiniz. Yazdırırken gerçek boyut / A4 seçin.")
   .setPositiveButton("PDF aç / yazdır",(d,w)->{try{a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(RuntimeException e){share(a,uri);}})
   .setNeutralButton("PDF paylaş",(d,w)->share(a,uri)).setNegativeButton("Kapat",null).show();
 }
 private static void share(MainActivity a,Uri uri){Intent i=new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(android.content.ClipData.newRawUri("QR etiketleri",uri));a.startActivity(Intent.createChooser(i,"A4 QR etiketleri"));}
}
