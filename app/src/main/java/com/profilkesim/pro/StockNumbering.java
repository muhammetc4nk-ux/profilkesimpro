package com.profilkesim.pro;
import java.util.*;
import java.util.regex.*;
final class StockNumbering {
 static String format(int n){return String.format(Locale.ROOT,"P%04d",n);}
 static String manual(String raw){String value=raw.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+","");if(!value.matches("P?[0-9]{1,9}"))return "";try{int n=Integer.parseInt(value.startsWith("P")?value.substring(1):value);return n>0?format(n):"";}catch(NumberFormatException e){return "";}}
 static String fromText(String text){Set<String> found=readCandidates(text);return found.size()==1?found.iterator().next():"";}
 static Set<String> readCandidates(String text){
  Set<String> found=new LinkedHashSet<>();if(text==null)return found;
  Pattern token=Pattern.compile("(?i)(?<![\\p{L}\\p{N}])P[ \\t]*([0-9OIl|]{1,9})(?![\\p{L}\\p{N}|])");
  for(String line:text.split("\\R")){
   String trimmed=line.trim();
   if(trimmed.matches("(?i)P[ \\t]*[0-9OIl|](?:[ \\t]+[0-9OIl|]){1,8}")&&trimmed.matches(".*[0-9].*")){
    String n=ocrDigits(trimmed.substring(1));if(!n.isEmpty())found.add(n);continue;
   }
   Matcher m=token.matcher(trimmed);
   while(m.find()){
    String digits=m.group(1);
    if(!digits.matches(".*[0-9].*"))continue;
    if(digits.length()<3&&!trimmed.equalsIgnoreCase(m.group()))continue;
    String n=ocrDigits(digits);if(!n.isEmpty())found.add(n);
   }
  }
  return found;
 }
 private static String ocrDigits(String digits){return manual("P"+digits.toUpperCase(Locale.ROOT).replace("O","0").replace("I","1").replace("L","1").replace("|","1"));}
 /** Conservative shape fallback for separated blue handwritten P/0/1 glyphs. Never guesses other digits. */
 static String fromInk(boolean[] ink,int w,int h){
  if(w<20||h<12||ink.length!=w*h)return "";
  List<int[]> spans=new ArrayList<>();int start=-1,threshold=Math.max(2,h/70);
  for(int x=0;x<=w;x++){
   int count=0;if(x<w)for(int y=0;y<h;y++)if(ink[y*w+x])count++;
   if(count>=threshold){if(start<0)start=x;}else if(start>=0){if(x-start>=4)spans.add(new int[]{start,x});start=-1;}
  }
  if(spans.size()<3||spans.size()>10)return "";
  StringBuilder result=new StringBuilder("P");
  int heightRef=0;
  for(int i=0;i<spans.size();i++){
   int[] span=spans.get(i);int top=h,bottom=-1,left=w,right=-1;
   for(int y=0;y<h;y++)for(int x=span[0];x<span[1];x++)if(ink[y*w+x]){top=Math.min(top,y);bottom=Math.max(bottom,y);left=Math.min(left,x);right=Math.max(right,x);}
   int gh=bottom-top+1,gw=right-left+1;if(gh<12||gw<3)return "";
   if(i==0)heightRef=gh;
   if(gh<heightRef*.5||gh>heightRef*1.6)return "";
   boolean[] seen=new boolean[gw*gh];int[] queue=new int[seen.length];int holes=0;double center=0,area=0;
   int upper=0,lower=0;double ratio=(double)gw/gh;
   for(int y=0;y<gh;y++)for(int x=0;x<gw;x++){
    int pos=y*gw+x;
    if(ink[(top+y)*w+left+x]){if(y<gh/3)upper++;if(y>=2*gh/3)lower++;continue;}
    if(seen[pos])continue;
    int head=0,tail=1;queue[0]=pos;seen[pos]=true;long sumY=0;boolean edge=false;
    while(head<tail){
     int k=queue[head++],cy=k/gw,cx=k%gw;sumY+=cy;
     if(cx==0||cx==gw-1||cy==0||cy==gh-1)edge=true;
     for(int d=0;d<4;d++){
      int nx=cx+(d==0?-1:d==1?1:0),ny=cy+(d==2?-1:d==3?1:0);
      if(nx<0||nx>=gw||ny<0||ny>=gh)continue;int np=ny*gw+nx;
      if(!seen[np]&&!ink[(top+ny)*w+left+nx]){seen[np]=true;queue[tail++]=np;}
     }
    }
    if(!edge&&tail>gw*gh*.025){holes++;center=(double)sumY/tail/gh;area=(double)tail/(gw*gh);}
   }
   if(i==0){if(holes!=1||center>.43||area<.035||ratio<.25||ratio>.9||upper<lower*1.25)return "";}
   else if(holes==1&&center>=.35&&center<=.66&&area>=.09&&ratio>=.50&&ratio<=1.25)result.append('0');
   else if(holes==0&&ratio<=.46&&ratio>=.10&&lower>0){
    // A one has a continuous vertical stem and no crossbar at the bottom.
    int rows=0;for(int y=gh/3;y<gh;y++){int n=0;for(int x=0;x<gw;x++)if(ink[(top+y)*w+left+x])n++;if(n>=2)rows++;}
    if(rows<(gh-gh/3)*.96)return "";result.append('1');
   }else return "";
  }
  return manual(result.toString());
 }
 static final class Result{final List<PieceInventory> items;final int last;Result(List<PieceInventory> items,int last){this.items=items;this.last=last;}}
 static Result assign(List<PieceInventory> input,int last){
  Set<String> used=new HashSet<>();
  for(PieceInventory item:input)if(!item.number.isEmpty()){String n=manual(item.number);if(!n.equals(item.number)||!used.add(n))throw new IllegalArgumentException("Çakışan veya geçersiz stok numarası.");last=Math.max(last,Integer.parseInt(n.substring(1)));}
  List<PieceInventory> out=new ArrayList<>();
  for(PieceInventory item:input){if(!item.cut&&item.quantity==1&&item.number.isEmpty()){if(last>=999999999)throw new IllegalArgumentException("Stok numarası sınırına ulaşıldı.");out.add(copy(item,item.id,1,format(++last)));}else out.add(item);}
  return new Result(out,last);
 }
 static List<PieceInventory> individualize(List<PieceInventory> input){
  long count=0;for(PieceInventory item:input)if(!item.cut)count+=item.quantity;
  if(count>20000)throw new IllegalArgumentException("Bir sayımda en fazla 20.000 aktif parça numaralandırılabilir.");
  List<PieceInventory> out=new ArrayList<>();
  for(PieceInventory item:input){if(item.cut||item.quantity==1)out.add(item);else for(int n=0;n<item.quantity;n++)out.add(copy(item,n==0?item.id:UUID.randomUUID().toString(),1,n==0?item.number:""));}
  return out;
 }
 static PieceInventory copy(PieceInventory i,String id,int qty,String number){return new PieceInventory(i.profile,i.color,i.length,qty,id,i.cut,i.brand,i.system,i.name,i.rack,number);}
}
