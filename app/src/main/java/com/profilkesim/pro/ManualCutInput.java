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

 /** Converts unambiguous Turkish dictation to editable batch lines; never silently guesses a quantity. */
 private static final String[] ONES={"","bir","iki","uc","dort","bes","alti","yedi","sekiz","dokuz"};
 private static final String[] TENS={"","on","yirmi","otuz","kirk","elli","altmis","yetmis","seksen","doksan"};
 private static String words(int n){
  if(n==0)return "sifir";
  StringBuilder b=new StringBuilder();
  if(n>=1000){int k=n/1000;if(k>1)b.append(words(k)).append(" ");b.append("bin ");n%=1000;}
  if(n>=100){int k=n/100;if(k>1)b.append(ONES[k]).append(" ");b.append("yuz ");n%=100;}
  if(n>=10)b.append(TENS[n/10]).append(" ");
  if(n%10>0)b.append(ONES[n%10]);
  return b.toString().trim();
 }
 private static int wordNumber(String phrase){
  int total=0,part=0;
  for(String w:phrase.split(" ")){
   if(w.equals("bin")){total+=(part==0?1:part)*1000;part=0;}
   else if(w.equals("yuz"))part=(part==0?1:part)*100;
   else if(w.equals("sifir")){}
   else{int a=java.util.Arrays.asList(ONES).indexOf(w),b=java.util.Arrays.asList(TENS).indexOf(w);if(a>0)part+=a;else if(b>0)part+=b*10;else throw new IllegalArgumentException("Sayı anlaşılmadı.");}
  }
  int n=total+part;
  if(n<0||n>100000||!words(n).equals(phrase))throw new IllegalArgumentException("Sayıyı açık şekilde tekrar söyleyin.");
  return n;
 }
 static String speechBatch(String speech){
  if(speech==null||speech.length()>1000)throw new IllegalArgumentException("Kısa bir ölçü grubu söyleyin.");
  String s=java.text.Normalizer.normalize(speech.toLowerCase(java.util.Locale.forLanguageTag("tr")).replace('ı','i'),java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","");
  s=s.replaceAll("(?<!\\d),(?!\\d)|[,](?=\\s)|[.!?]+$",";").replaceAll("\\b(?:ve|sonra|yeni satir|noktali virgul)\\b",";").replaceAll("\\bcarpi\\b","x").replaceAll("\\b(?:milimetre|milim)\\b","mm").replaceAll("\\b(?:tane|parca)\\b","adet");
  String vocab="sifir|bir|iki|uc|dort|bes|alti|yedi|sekiz|dokuz|on|yirmi|otuz|kirk|elli|altmis|yetmis|seksen|doksan|yuz|bin";
  java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("\\b(?:"+vocab+")(?:\\s+(?:"+vocab+"))*\\b").matcher(s);
  StringBuffer buf=new StringBuffer();
  while(matcher.find())matcher.appendReplacement(buf,String.valueOf(wordNumber(matcher.group().replaceAll("\\s+"," "))));
  matcher.appendTail(buf);
  s=buf.toString().replaceAll("(\\d)\\s+virgul\\s+(\\d)","$1.$2").replaceAll("(\\d),(\\d)","$1.$2");
  String num="(\\d+(?:\\.\\d+)?)";
  StringBuilder result=new StringBuilder();
  for(String line:s.split("[;\\r\\n]+")){
   line=line.trim();if(line.isEmpty())continue;
   java.util.regex.Matcher a=java.util.regex.Pattern.compile("^"+num+"\\s*adet\\s+"+num+"\\s*(?:mm)?$").matcher(line);
   java.util.regex.Matcher b=java.util.regex.Pattern.compile("^"+num+"\\s*(?:mm)?\\s*(?:x|×|\\*)?\\s+(\\d+)\\s*(?:adet)?$").matcher(line);
   java.util.regex.Matcher c=java.util.regex.Pattern.compile("^"+num+"\\s*(?:mm)?\\s*[x×*]\\s*(\\d+)\\s*(?:adet)?$").matcher(line);
   java.util.regex.Matcher d=java.util.regex.Pattern.compile("^"+num+"\\s*(?:mm)?$").matcher(line);
   String row;
   if(a.matches())row=a.group(2)+" x "+a.group(1);
   else if(b.matches())row=b.group(1)+" x "+b.group(2);
   else if(c.matches())row=c.group(1)+" x "+c.group(2);
   else if(d.matches())row=d.group(1)+" x 1";
   else throw new IllegalArgumentException("Örnek: 1200 milimetre 4 adet, sonra 850 milimetre 2 adet.");
   if(result.length()>0)result.append("\n");result.append(row);
  }
  if(result.length()==0||parse(result.toString()).isEmpty())throw new IllegalArgumentException("Ölçü anlaşılmadı.");
  return result.toString();
 }
 private ManualCutInput(){}
}
