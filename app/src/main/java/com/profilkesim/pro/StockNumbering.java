package com.profilkesim.pro;
import java.util.*;
import java.util.regex.*;
final class StockNumbering {
 static String format(int n){return String.format(Locale.ROOT,"P%04d",n);}
 static String manual(String raw){String value=raw.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+","");if(!value.matches("P?[0-9]{1,9}"))return "";try{int n=Integer.parseInt(value.startsWith("P")?value.substring(1):value);return n>0?format(n):"";}catch(NumberFormatException e){return "";}}
 static String fromText(String text){Matcher m=Pattern.compile("(?i)(?<![A-Z0-9])P\\s*([0-9]{4,9})(?![0-9])").matcher(text);Set<String> found=new HashSet<>();while(m.find())found.add(manual(m.group()));found.remove("");return found.size()==1?found.iterator().next():"";}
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
