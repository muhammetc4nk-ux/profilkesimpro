package com.profilkesim.pro;

import java.util.Map;

/** A global full-length stock choice is separate from finite measured inventory. */
final class StockPresets {
 private StockPresets(){}
 static int normalize(int mm){return mm>0&&mm<=ShopDimensions.MAX_TENTHS/ShopDimensions.PER_MM?mm:6000;}
 static void require(int mm){
  if(mm<=0||mm>ShopDimensions.MAX_TENTHS/ShopDimensions.PER_MM)throw new IllegalArgumentException("Stok boyu 1 ile 100000 mm arasında olmalıdır.");
 }
 static int parse(String text){
  try{int mm=Integer.parseInt(text.trim());require(mm);return mm;}catch(NumberFormatException e){throw new IllegalArgumentException("Stok boyunu tam sayı olarak mm cinsinden girin.");}
 }
 static void apply(Map<String,String> drafts,int mm){
  require(mm);
  drafts.replaceAll((key,value)->String.valueOf(mm));
 }
}
