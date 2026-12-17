package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Net dimensions are stored unchanged; the paint allowance is applied exactly once. */
final class PaintCutPlan {
 static final int ALLOWANCE = 50 * ShopDimensions.PER_MM, KERF = 5 * ShopDimensions.PER_MM;
 static final String TITLE = "Boyaya hazırlık";
 static final class Order {
  String customer = "", brand = "", system = "", color = "";
  final List<Row> rows = new ArrayList<>();
  boolean included = true;
 }
 static final class Row {
  String code, name;
  int net, qty, stock;
  Row(String code, String name, int net, int qty, int stock) {
   this.code=code; this.name=name; this.net=net; this.qty=qty; this.stock=stock;
  }
 }
 static final class Group {
  final String code, name, brand;
  final int stock;
  final List<Piece> pieces = new ArrayList<>();
  Group(String code,String name,String brand,int stock) { this.code=code; this.name=name; this.brand=brand; this.stock=stock; }
 }
 static final class Piece {
  final String label;
  final int net, cut;
  Piece(String label,int net) { this.label=label; this.net=net; this.cut=net+ALLOWANCE; }
 }

 /** An inventory lot consists of a finite number of verified unpainted lengths. */
 static final class Stock {
  final String brand,code,note;
  final int length,qty;
  boolean available=true;
  Stock(String brand,String code,int length,int qty,String note) {
   this.brand=brand;this.code=code;this.length=length;this.qty=qty;this.note=note;
  }
 }
 static void validateStock(Stock s) {
  required(s.brand,"Marka"); required(s.code,"Profil kodu");
  if(s.code.trim().matches("[0-9]{3}")) throw new IllegalArgumentException("Poz yerine gerçek profil kodunu girin.");
  if(s.length<=0 || s.qty<=0 || s.qty>1000) throw new IllegalArgumentException("Stok uzunluğu ve adedi geçersiz.");
  if(s.note.length()>100) throw new IllegalArgumentException("Stok notu en fazla 100 karakter olabilir.");
 }
 static final class Allocation {
  final Group group;
  final Stock stock; // null = new full-length stock
  final List<CutPacking.Bar> bars=new ArrayList<>();
  final List<Piece> pieces=new ArrayList<>();
  Allocation(Group group,Stock stock){this.group=group;this.stock=stock;}
  int length(){return stock==null?group.stock:stock.length;}
 }
 /** Use actual finite compatible inventory before buying full lengths, never double count a lot.
  * Compare alternative inventory orders and retain the result with least new stock length. */
 static List<Allocation> allocate(List<Group> groups,List<Stock> inventory) {
  List<Allocation> best=null;
  long bestNew=Long.MAX_VALUE,bestReused=-1,bestWaste=Long.MAX_VALUE;
  for(int trial=0;trial<3;trial++) {
   List<Stock> lots=new ArrayList<>();
   for(Stock s:inventory) if(s.available){validateStock(s);lots.add(s);}
   if(trial==0) lots.sort(java.util.Comparator.comparingInt(s->s.length));
   if(trial==1) lots.sort(java.util.Comparator.comparingInt((Stock s)->s.length).reversed());
   if(trial==2) lots.clear(); // No-inventory baseline: do not increase newly purchased material.
   int[] used=new int[lots.size()];
   List<Allocation> candidate=new ArrayList<>();
   List<Group> ordered=new ArrayList<>(groups);
   ordered.sort(java.util.Comparator.comparingInt((Group g)->g.stock).reversed());
   for(Group group:ordered) {
    List<Piece> remaining=new ArrayList<>(group.pieces);
    remaining.sort(java.util.Comparator.comparingInt((Piece p)->p.cut).reversed());
    for(int i=0;i<lots.size()&&!remaining.isEmpty();i++) {
     Stock s=lots.get(i);
     if(!key(s.brand).equals(group.brand)||!key(s.code).equals(group.code)) continue;
     Allocation reused=new Allocation(group,s);
     while(used[i]<s.qty&&!remaining.isEmpty()) {
      List<Piece> chosen=fit(remaining,s.length);
      if(chosen.isEmpty()) break;
      CutPacking.Bar bar=new CutPacking.Bar(s.length);
      for(Piece p:chosen){bar.pieces.add(p.cut);bar.used+=p.cut+KERF;reused.pieces.add(p);}
      reused.bars.add(bar);remaining.removeAll(chosen);used[i]++;
     }
     if(!reused.bars.isEmpty())candidate.add(reused);
    }
    if(!remaining.isEmpty()) {
     Allocation fresh=new Allocation(group,null);
     fresh.pieces.addAll(remaining);
     List<Integer> cuts=new ArrayList<>();
     for(Piece p:remaining)cuts.add(p.cut);
     fresh.bars.addAll(CutPacking.pack(cuts,java.util.Collections.singletonList(group.stock),KERF));
     candidate.add(fresh);
    }
   }
   long newlyBought=0,reusedLength=0,waste=0;
   for(Allocation a:candidate)for(CutPacking.Bar bar:a.bars) {
    if(a.stock==null)newlyBought+=bar.stock;else reusedLength+=bar.used;
    waste+=bar.remaining();
   }
   if(best==null||newlyBought<bestNew||newlyBought==bestNew&&(reusedLength>bestReused||reusedLength==bestReused&&waste<bestWaste)) {
    best=candidate;bestNew=newlyBought;bestReused=reusedLength;bestWaste=waste;
   }
  }
  return best;
 }
 private static List<Piece> fit(List<Piece> pieces,int capacity) {
  // Exact subset fill for small sets, descending fill for larger sets.
  List<Piece> candidates=new ArrayList<>();
  for(Piece p:pieces)if(p.cut+KERF<=capacity)candidates.add(p);
  List<Piece> chosen=new ArrayList<>();
  if(candidates.size()<=13) {
   int best=0,maskBest=0;
   int[] sums=new int[1<<candidates.size()];
   for(int mask=1;mask<sums.length;mask++) {
    int bit=Integer.numberOfTrailingZeros(mask);
    sums[mask]=sums[mask&(mask-1)]+candidates.get(bit).cut+KERF;
    if(sums[mask]<=capacity&&sums[mask]>best){best=sums[mask];maskBest=mask;}
   }
   for(int i=0;i<candidates.size();i++)if((maskBest&(1<<i))!=0)chosen.add(candidates.get(i));
  } else {
   int left=capacity;
   for(Piece p:candidates)if(p.cut+KERF<=left){chosen.add(p);left-=p.cut+KERF;}
  }
  return chosen;
 }

 static String key(String value) { return value.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", " "); }
 static String required(String value,String label) {
  String v=value.trim();
  if(v.isEmpty()) throw new IllegalArgumentException(label+" boş bırakılamaz.");
  if(v.length()>100) throw new IllegalArgumentException(label+" en fazla 100 karakter olabilir.");
  return v;
 }
 /** Change only planned new full stock; inventory lots retain manufactured lengths. */
 static int applyStockPreset(List<Order> orders,int mm){
  StockPresets.require(mm);
  int count=0;
  for(Order order:orders)for(Row row:order.rows){row.stock=mm*ShopDimensions.PER_MM;count++;}
  return count;
 }
 static void validate(Row row) {
  required(row.code,"Profil kodu");
  if(row.code.trim().matches("[0-9]{3}")) throw new IllegalArgumentException("Poz yerine gerçek profil kodunu girin.");
  if(row.net<=0 || row.qty<=0 || row.qty>1000 || row.stock<=0) throw new IllegalArgumentException("Ölçü, adet ve stok boyunu kontrol edin.");
  if((long)row.net+ALLOWANCE+KERF>row.stock) throw new IllegalArgumentException(row.code+" · "+ShopDimensions.mm(row.net)+" mm + 50 mm boyama + 5 mm testere stoğa sığmıyor.");
 }
 static List<Group> combine(List<Order> orders,boolean mixColors) {
  Map<List<String>,Group> groups=new LinkedHashMap<>();
  int total=0;
  for(Order o:orders) {
   if(!o.included) continue;
   required(o.customer,"Müşteri adı"); required(o.brand,"Marka"); required(o.system,"Sistem"); required(o.color,"Renk kodu");
   if(o.rows.isEmpty()) throw new IllegalArgumentException(o.customer+" · "+o.system+": kesim satırı ekleyin.");
   for(Row r:o.rows) {
    validate(r);
    total+=r.qty;
    if(total>10000) throw new IllegalArgumentException("Bir plan en fazla 10.000 parça içerebilir.");
    // Brand + exact code identifies the raw extrusion independently of its system and final color.
    List<String> id=java.util.Arrays.asList(key(o.brand),key(r.code),String.valueOf(r.stock),mixColors?"":key(o.color));
    Group g=groups.computeIfAbsent(id,k->new Group(key(r.code),o.brand+" · "+(r.name.trim().isEmpty()?r.code:r.name)+(mixColors?" · Ham profil":" · Renk "+o.color),key(o.brand),r.stock));
    String label=o.customer+" · "+o.system+" · Renk "+o.color;
    for(int i=0;i<r.qty;i++) g.pieces.add(new Piece(label,r.net));
   }
  }
  if(groups.isEmpty()) throw new IllegalArgumentException("En az bir müşteri listesi seçin.");
  return new ArrayList<>(groups.values());
 }
}
