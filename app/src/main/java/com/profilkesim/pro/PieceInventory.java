package com.profilkesim.pro;

/** A piece inventory lot is already cut to length and has a recorded colour.
 * It stays separate from raw stock and may be proposed for approved zero-waste reuse. */
final class PieceInventory {
 final String profile, color;
 final int length, quantity;

 PieceInventory(String profile, String color, int length, int quantity) {
  this.profile=required(profile,"Profil adı");
  this.color=required(color,"Renk");
  if(length<=0||length>ShopDimensions.MAX_TENTHS)throw new IllegalArgumentException("Geçerli bir pozitif parça boyu girin.");
  if(quantity<=0)throw new IllegalArgumentException("Adet en az 1 olmalı.");
  this.length=length;this.quantity=quantity;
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
