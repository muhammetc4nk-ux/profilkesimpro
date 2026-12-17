package com.profilkesim.pro;

/** A piece inventory lot is already cut to length and has a recorded colour.
 * It stays separate from raw stock and may be proposed for approved zero-waste reuse. */
final class PieceInventory {
 final String profile, color, id, brand, system, name, rack, number;
 final int length, quantity;
 final boolean cut;

 PieceInventory(String profile, String color, int length, int quantity) {
  this(profile,color,length,quantity,java.util.UUID.randomUUID().toString(),false);
 }
 PieceInventory(String profile,String color,int length,int quantity,String id,boolean cut) {
  this(profile,color,length,quantity,id,cut,"","","");
 }
 PieceInventory(String profile,String color,int length,int quantity,String id,boolean cut,String brand,String system,String name){
  this(profile,color,length,quantity,id,cut,brand,system,name,"");
 }
 PieceInventory(String profile,String color,int length,int quantity,String id,boolean cut,String brand,String system,String name,String rack){
  this(profile,color,length,quantity,id,cut,brand,system,name,rack,"");
 }
 PieceInventory(String profile,String color,int length,int quantity,String id,boolean cut,String brand,String system,String name,String rack,String number){
  this.number=number==null?"":number;
  this.brand=brand;this.system=system;this.name=name;this.rack=rack==null?"":rack.trim();
  if(this.rack.length()>60)throw new IllegalArgumentException("Raf adı en fazla 60 karakter olabilir.");
  this.id=required(id,"Stok kimliği");this.cut=cut;
  this.profile=required(profile,"Profil adı");
  this.color=required(color,"Renk");
  if(length<=0||length>ShopDimensions.MAX_TENTHS)throw new IllegalArgumentException("Geçerli bir pozitif parça boyu girin.");
  if(quantity<=0)throw new IllegalArgumentException("Adet en az 1 olmalı.");
  this.length=length;this.quantity=quantity;
 }
 /** Split a lot without deleting the consumed history. Reject stale/overdrawn approvals. */
 static java.util.List<PieceInventory> consume(java.util.List<PieceInventory> items,java.util.Map<String,Integer> used){
  java.util.List<PieceInventory> next=new java.util.ArrayList<>();
  java.util.Map<String,Integer> remaining=new java.util.HashMap<>(used);
  for(PieceInventory item:items){
   Integer amount=remaining.get(item.id);
   if(amount==null||item.cut){next.add(item);continue;}
   if(amount<=0||amount>item.quantity)throw new IllegalArgumentException("Stok adedi değişmiş. Optimizasyonu tekrar başlatın.");
   remaining.remove(item.id);
   if(amount<item.quantity)next.add(new PieceInventory(item.profile,item.color,item.length,item.quantity-amount,item.id,false,item.brand,item.system,item.name,item.rack,item.number));
   next.add(new PieceInventory(item.profile,item.color,item.length,amount,amount==item.quantity?item.id:java.util.UUID.randomUUID().toString(),true,item.brand,item.system,item.name,item.rack,amount==item.quantity?item.number:""));
  }
  if(!remaining.isEmpty())throw new IllegalArgumentException("Stok kaydı değişmiş. Optimizasyonu tekrar başlatın.");
  return next;
 }
 /** Restore only a specifically selected archived lot; never silently reuse depleted stock. */
 static java.util.List<PieceInventory> restore(java.util.List<PieceInventory> items,String id){
  java.util.List<PieceInventory> next=new java.util.ArrayList<>();
  boolean restored=false;
  for(PieceInventory item:items){
   if(item.id.equals(id)&&item.cut&&!restored){
    next.add(new PieceInventory(item.profile,item.color,item.length,item.quantity,item.id,false,item.brand,item.system,item.name,item.rack,item.number));
    restored=true;
   }else next.add(item);
  }
  if(!restored)throw new IllegalArgumentException("Kesilen parça kaydı bulunamadı.");
  return next;
 }
 static PieceInventory parse(String profile,String color,String length,String quantity) {
  int qty;
  try {qty=Integer.parseInt(quantity.trim());}
  catch(NumberFormatException error){throw new IllegalArgumentException("Adet tam sayı olmalı.");}
  return new PieceInventory(profile,color,ShopDimensions.tenths(length,"Parça boyu"),qty);
 }
 private static String required(String raw,String label) {
  String value=raw==null?"":raw.trim();
  if(value.isEmpty())throw new IllegalArgumentException(label+" boş bırakılamaz.");
  if(value.length()>100)throw new IllegalArgumentException(label+" en fazla 100 karakter olabilir.");
  return value;
 }
}
