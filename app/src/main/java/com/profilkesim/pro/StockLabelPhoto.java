package com.profilkesim.pro;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.net.Uri;
import java.io.InputStream;

/** Handwritten blue-ink label isolation, used only after the original OCR pass fails. */
final class StockLabelPhoto {
 static final class Result {
  final Bitmap bitmap;final String shape;
  Result(Bitmap bitmap,String shape){this.bitmap=bitmap;this.shape=shape;}
 }
 static Result enhance(MainActivity a,Uri uri)throws Exception{
  Bitmap source=decode(a,uri);
  if(source==null)return null;
  try{
   int w=source.getWidth(),h=source.getHeight();int[] px=new int[w*h];source.getPixels(px,0,w,0,0,w,h);
   int left=w,right=-1,top=h,bottom=-1,count=0;boolean[] mask=new boolean[px.length];
   for(int y=0;y<h;y++)for(int x=0;x<w;x++){
    int p=px[y*w+x],r=Color.red(p),g=Color.green(p),b=Color.blue(p);
    // Strong blue ink, rather than the cool tint of white labels or reflections.
    if(b>=100&&b>r+80&&b>g+50){mask[y*w+x]=true;left=Math.min(left,x);right=Math.max(right,x);top=Math.min(top,y);bottom=Math.max(bottom,y);count++;}
   }
   if(count<100||right-left<20||bottom-top<12||count>px.length/4)return null;
   int pad=Math.max(12,(bottom-top+1)/6),cw=right-left+1+2*pad,ch=bottom-top+1+2*pad;
   if(cw>ch*12||ch>cw*2)return null;
   boolean[] crop=new boolean[cw*ch];int[] blackWhite=new int[crop.length];
   java.util.Arrays.fill(blackWhite,Color.WHITE);
   for(int y=top;y<=bottom;y++)for(int x=left;x<=right;x++)if(mask[y*w+x]){
    int i=(y-top+pad)*cw+x-left+pad;crop[i]=true;blackWhite[i]=Color.BLACK;
   }
   String shape=StockNumbering.fromInk(crop,cw,ch);
   Bitmap cleaned=Bitmap.createBitmap(blackWhite,cw,ch,Bitmap.Config.ARGB_8888);
   if(cw<850){Bitmap enlarged=Bitmap.createScaledBitmap(cleaned,850,Math.max(1,850*ch/cw),true);if(enlarged!=cleaned)cleaned.recycle();cleaned=enlarged;}
   return new Result(cleaned,shape);
  }finally{source.recycle();}
 }
 /** Decode once, preserving EXIF orientation where available. */
 static Bitmap decode(MainActivity a,Uri uri)throws Exception{
  Bitmap source;
  if(android.os.Build.VERSION.SDK_INT>=28){
   source=ImageDecoder.decodeBitmap(ImageDecoder.createSource(a.getContentResolver(),uri),(decoder,info,src)->{
    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
    int longest=Math.max(info.getSize().getWidth(),info.getSize().getHeight());
    if(longest>1800){double scale=1800.0/longest;decoder.setTargetSize(Math.max(1,(int)(info.getSize().getWidth()*scale)),Math.max(1,(int)(info.getSize().getHeight()*scale)));}
   });
  }else{
   BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
   try(InputStream in=a.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opt);}
   opt.inSampleSize=1;while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>1800)opt.inSampleSize*=2;
   opt.inJustDecodeBounds=false;
   try(InputStream in=a.getContentResolver().openInputStream(uri)){source=BitmapFactory.decodeStream(in,null,opt);}
  }
  return source;
 }
 static Bitmap center(Bitmap source){
  int w=source.getWidth(),h=source.getHeight(),cw=Math.max(1,w*3/4),ch=Math.max(1,h*3/4);
  return Bitmap.createBitmap(source,(w-cw)/2,(h-ch)/2,cw,ch);
 }
 /** Local chroma contrast removes cool metal reflections and brings out thin, pale cyan ink.
     The original pixels are also scanned; this is not a replacement for normal OCR. */
 static Bitmap paleInk(Bitmap source){
  int w=source.getWidth(),h=source.getHeight(),stride=w+1;
  int[] pixels=new int[w*h],chroma=new int[w*h],sum=new int[stride*(h+1)];
  source.getPixels(pixels,0,w,0,0,w,h);
  for(int y=0;y<h;y++){
   int row=0;
   for(int x=0;x<w;x++){
    int i=y*w+x,p=pixels[i];
    int c=(Color.blue(p)+Color.green(p))/2-Color.red(p);
    chroma[i]=c;row+=c;sum[(y+1)*stride+x+1]=sum[y*stride+x+1]+row;
   }
  }
  int radius=Math.max(10,Math.min(w,h)/24);
  for(int y=0;y<h;y++)for(int x=0;x<w;x++){
   int l=Math.max(0,x-radius),r=Math.min(w,x+radius+1),t=Math.max(0,y-radius),b=Math.min(h,y+radius+1);
   float local=(float)(sum[b*stride+r]-sum[b*stride+l]-sum[t*stride+r]+sum[t*stride+l])/((r-l)*(b-t));
   float contrast=chroma[y*w+x]-local;
   int v=chroma[y*w+x]<4?255:Math.max(0,Math.min(255,255-Math.round((contrast-1)*45)));
   pixels[y*w+x]=Color.rgb(v,v,v);
  }
  return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
 }
 private StockLabelPhoto(){}
}
