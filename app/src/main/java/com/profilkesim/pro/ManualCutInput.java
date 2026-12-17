package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.List;

/** One profile, many cuts. A blank angle on a manually entered cut means square (0°). */
final class ManualCutInput {
 static final class Cut {
  final int length, quantity;
  final String left, right;
  Cut(int length, int quantity, String left, String right) {
   this.length=length; this.quantity=quantity; this.left=left; this.right=right;
  }
 }
 static String angle(String value) {
  String raw=value==null?"":value.trim().replace(',', '.').replace("°","");
  if(raw.isEmpty())return "0";
  try {
   double n=Double.parseDouble(raw);
   if(!Double.isFinite(n)||Math.abs(n)>90)throw new NumberFormatException();
   return java.math.BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();
  }catch(NumberFormatException invalid){throw new IllegalArgumentException("Kesim açısı -90° ile 90° arasında olmalı.");}
 }
 static List<Cut> parse(String text) {
  List<Cut> cuts=new ArrayList<>();
  int total=0, lineNo=0;
  for(String line:text.split("[\\r\\n;]+")) {
   lineNo++;
   if(line.trim().isEmpty())continue;
   try {
    String[] parts=line.trim().replaceAll("(?i)\\s*[x×*]\\s*", " ").split("\\s+");
    if(parts.length>4)throw new IllegalArgumentException("Ölçü × adet [sol açı sağ açı] biçimini kullanın.");
    int length=ShopDimensions.tenths(parts[0],"Kesim ölçüsü");
    int quantity=parts.length>1?Integer.parseInt(parts[1]):1;
    if(length<=0||quantity<1||quantity>1000||total+quantity>3000)
     throw new IllegalArgumentException("Pozitif ölçü, 1–1000 adet ve toplam en fazla 3000 parça girin.");
    cuts.add(new Cut(length,quantity,angle(parts.length>2?parts[2]:""),angle(parts.length>3?parts[3]:"")));
    total+=quantity;
   }catch(IllegalArgumentException error){throw new IllegalArgumentException(lineNo+". satır: "+error.getMessage());}
  }
  return cuts;
 }
 private ManualCutInput(){}
}
