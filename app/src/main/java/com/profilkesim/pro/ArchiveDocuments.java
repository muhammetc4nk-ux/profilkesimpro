package com.profilkesim.pro;
import android.graphics.*;
import android.net.Uri;
import android.util.Base64;
import java.io.*;
import java.util.*;

final class ArchiveDocuments {
 private ArchiveDocuments(){}
 static String capture(MainActivity a,Uri uri){
  if(uri==null)return "";
  try{
   BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
   try(InputStream in=a.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,options);}
   if(options.outWidth<=0||options.outHeight<=0)return "";
   options.inJustDecodeBounds=false;options.inSampleSize=1;
   while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>1800)options.inSampleSize*=2;
   Bitmap bitmap;try(InputStream in=a.getContentResolver().openInputStream(uri)){bitmap=BitmapFactory.decodeStream(in,null,options);}
   if(bitmap==null)return "";
   try{for(int quality=80;quality>=30;quality-=10){ByteArrayOutputStream out=new ByteArrayOutputStream();bitmap.compress(Bitmap.CompressFormat.JPEG,quality,out);String s=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);if(s.length()<=260000)return s;}}finally{bitmap.recycle();}
  }catch(Exception ignored){}
  return "";
 }
 static String[] bounded(Collection<String> values){
  LinkedHashSet<String> docs=new LinkedHashSet<>();int total=0;
  for(String s:values)if(s!=null&&!s.isEmpty()&&!docs.contains(s)&&docs.size()<40&&total+s.length()<=1200000){docs.add(s);total+=s.length();}
  return docs.toArray(new String[0]);
 }
}
