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
 private StockLabelPhoto(){}
}
