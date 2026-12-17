package com.profilkesim.pro;
import java.util.*;
/** Validate whole batches before adding anything to inventory. */
final class StockEntryParser {
 static final int MAX_ROWS=500,MAX_PIECES=5000;
 static List<PieceInventory> parse(String brand,String system,String code,String name,String color,String rack,String raw,boolean separate){
  List<PieceInventory> result=new ArrayList<>();int number=0,total=0;
  for(String line:raw.split("\\r?\\n")){
   number++;if(line.trim().isEmpty())continue;
   if(number>MAX_ROWS)throw new IllegalArgumentException("Bir seferde en fazla "+MAX_ROWS+" satır girin.");
   String[] cols=line.trim().split("(?i)\\s*[x×*;\\t]\\s*|\\s+",-1);
   if(cols.length<1||cols.length>2)throw new IllegalArgumentException(number+". satır: ölçü x adet biçimini kullanın.");
   try{
    PieceInventory item=PieceInventory.parse(code,color,cols[0],cols.length==1?"1":cols[1]);
    if(item.quantity>MAX_PIECES-total)throw new IllegalArgumentException("Toplam en fazla "+MAX_PIECES+" parça girin.");
    total+=item.quantity;
    if(separate){for(int i=0;i<item.quantity;i++)result.add(new PieceInventory(item.profile,item.color,item.length,1,UUID.randomUUID().toString(),false,brand,system,name,rack));}
    else result.add(new PieceInventory(item.profile,item.color,item.length,item.quantity,item.id,false,brand,system,name,rack));
   }catch(IllegalArgumentException e){throw new IllegalArgumentException(number+". satır: "+e.getMessage());}
  }
  if(result.isEmpty())throw new IllegalArgumentException("En az bir ölçü girin.");
  return result;
 }
 static List<PieceInventory> table(String raw,boolean separate){
  List<PieceInventory> result=new ArrayList<>();int row=0,total=0;
  for(String line:raw.replace("\uFEFF","").split("\\r?\\n")){
   row++;if(line.trim().isEmpty()||line.toLowerCase(Locale.ROOT).startsWith("marka;")||line.toLowerCase(Locale.ROOT).startsWith("marka\t"))continue;
   if(row>MAX_ROWS+1)throw new IllegalArgumentException("En fazla "+MAX_ROWS+" satır.");
   String[] fields=line.split(line.contains("\t")?"\t":";",-1);
   if(fields.length!=8)throw new IllegalArgumentException(row+". satır: Marka;Sistem;Kod;Ad;Renk;Boy(mm);Adet;Raf biçimini kullanın.");
   try{
    List<PieceInventory> items=parse(PaintCutPlan.required(fields[0],"Marka"),PaintCutPlan.required(fields[1],"Sistem"),PaintCutPlan.required(fields[2],"Profil kodu"),fields[3].trim(),fields[4].trim(),fields[7].trim(),fields[5].trim()+" x "+fields[6].trim(),separate);
    for(PieceInventory item:items){if(item.quantity>MAX_PIECES-total)throw new IllegalArgumentException("En fazla "+MAX_PIECES+" parça.");total+=item.quantity;}
    result.addAll(items);
   }catch(IllegalArgumentException e){throw new IllegalArgumentException(row+". satır: "+e.getMessage());}
  }
  if(result.isEmpty())throw new IllegalArgumentException("Stok satırı bulunamadı.");return result;
 }
}
