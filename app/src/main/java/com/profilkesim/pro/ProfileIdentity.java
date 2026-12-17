package com.profilkesim.pro;
import java.util.*;
/** Unknown codes must never participate in automatic profile matching. */
final class ProfileIdentity {
 static final String UNKNOWN="@UNKNOWN";
 static boolean unknown(String code){return code==null||code.trim().isEmpty()||UNKNOWN.equalsIgnoreCase(code.trim());}
 static String code(String code,String name){
  if(unknown(code)){PaintCutPlan.required(name,"Profil adı (kod bilinmiyorsa zorunlu)");return UNKNOWN;}
  String value=PaintCutPlan.required(code,"Profil kodu");
  if(value.matches("[0-9]{3}"))throw new IllegalArgumentException("Poz numarası profil kodu değildir.");
  return value;
 }
 static String display(String code){return unknown(code)?"Kod doğrulanacak":code;}
 static String input(String code){return unknown(code)?"":code;}
 static PieceInventory confirmed(PieceInventory old,String code){
  if(!unknown(old.profile)||unknown(code))throw new IllegalArgumentException("Geçerli profil kodunu doğrulayın.");
  return new PieceInventory(ProfileIdentity.code(code,old.name),old.color,old.length,old.quantity,old.id,old.cut,old.brand,old.system,old.name,old.rack,old.number);
 }
 static String normalized(String raw){
  return java.text.Normalizer.normalize(raw.toUpperCase(Locale.ROOT).replace('ı','I'),java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").replaceAll("[^A-Z0-9]+"," ").trim();
 }
 static int nameScore(String left,String right){
  String a=normalized(left),b=normalized(right);if(a.isEmpty()||b.isEmpty())return 0;
  if(a.equals(b))return 100;
  Set<String> aa=new HashSet<>(Arrays.asList(a.split(" "))),bb=new HashSet<>(Arrays.asList(b.split(" ")));
  aa.removeAll(Arrays.asList("PROFIL","PROFILI","PROFILİ","PROFILIN","MM"));bb.removeAll(Arrays.asList("PROFIL","PROFILI","PROFILİ","PROFILIN","MM"));
  if(aa.isEmpty()||bb.isEmpty())return 0;
  Set<String> both=new HashSet<>(aa);both.retainAll(bb);
  return 100*both.size()/Math.max(aa.size(),bb.size());
 }
 static final class Candidate {
  final PieceInventory item; final PaintCutPlan.Group group; final int score;
  Candidate(PieceInventory i,PaintCutPlan.Group g,int s){item=i;group=g;score=s;}
 }
 static List<Candidate> candidates(List<PaintCutPlan.Group> groups,List<PieceInventory> items){
  List<Candidate> result=new ArrayList<>();Set<String> seen=new HashSet<>();
  for(PieceInventory item:items){
   if(item.cut||!unknown(item.profile)||item.brand.trim().isEmpty()||item.system.trim().isEmpty())continue;
   for(PaintCutPlan.Group g:groups){
    if(unknown(g.code)||!g.brand.equals(PaintCutPlan.key(item.brand))||!g.system.equals(PaintCutPlan.key(item.system)))continue;
    int score=nameScore(item.name,g.profileName);if(score<35)continue;
    boolean fits=false;for(PaintCutPlan.Piece p:g.pieces)if(p.cut==item.length||p.cut+PaintCutPlan.KERF<=item.length){fits=true;break;}
    if(fits&&seen.add(item.id+"|"+g.code))result.add(new Candidate(item,g,score));
    if(result.size()>=500)break;
   }
   if(result.size()>=500)break;
  }
  result.sort(Comparator.comparingInt((Candidate v)->v.score).reversed());return result;
 }
}
