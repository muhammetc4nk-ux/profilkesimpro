package com.profilkesim.pro;
import java.util.Locale;
import org.json.JSONObject;
/** Thresholds are in tenths of a millimetre, scoped to the company's physical profile identity. */
final class RemnantRules {
 static final String DEFAULT="DEFAULT", SEP=String.valueOf((char)31);
 static final int FALLBACK=300*ShopDimensions.PER_MM;
 static String key(String brand,String system,String code,String name){
  String b=part(brand),s=part(system),id=part(ProfileIdentity.unknown(code)?name:code);
  if(b.isEmpty()||s.isEmpty()||id.isEmpty()||b.length()>100||s.length()>100||id.length()>100)return "";
  if(b.indexOf(31)>=0||s.indexOf(31)>=0||id.indexOf(31)>=0)return "";
  return b+SEP+s+SEP+(ProfileIdentity.unknown(code)?"NAME":"CODE")+SEP+id;
 }
 private static String part(String value){return value==null?"":value.trim().replaceAll("\\s+"," ").toUpperCase(Locale.ROOT);}
 static int minimum(JSONObject rules,String brand,String system,String code,String name){
  if(rules==null)return FALLBACK;
  int named=rules.optInt(key(brand,system,"",name),rules.optInt(DEFAULT,FALLBACK));
  return Math.max(1,rules.optInt(key(brand,system,code,name),named));
 }
 static int defaultMinimum(JSONObject rules){return rules==null?FALLBACK:Math.max(1,rules.optInt(DEFAULT,FALLBACK));}
 static boolean eligible(int length,int minimum){return length>0&&length>=minimum;}
 static String label(String key){
  if(DEFAULT.equals(key))return "Varsayılan (özel kuralı olmayanlar)";
  String[] parts=key.split(SEP,-1);
  return parts.length==4?parts[0]+" · "+parts[1]+" · "+(parts[2].equals("NAME")?"Ad: ":"Kod: ")+parts[3]:key;
 }
}
