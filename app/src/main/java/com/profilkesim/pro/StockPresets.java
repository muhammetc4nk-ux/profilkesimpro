package com.profilkesim.pro;

import java.util.Map;

/** A global full-length stock choice is separate from finite measured inventory. */
final class StockPresets {
 private StockPresets(){}
 static int normalize(int mm){return mm==7000?7000:6000;}
 static void require(int mm){
  if(mm!=6000&&mm!=7000)throw new IllegalArgumentException("Stok boyu 6000 veya 7000 mm olmalıdır.");
 }
 static void apply(Map<String,String> drafts,int mm){
  require(mm);
  drafts.replaceAll((key,value)->String.valueOf(mm));
 }
}
