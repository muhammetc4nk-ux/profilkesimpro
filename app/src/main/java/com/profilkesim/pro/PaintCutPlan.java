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
  final List<String> archiveDocuments=new ArrayList<>();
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
  final String code, name, brand, system;
  String profileName="";
  final int stock;
  final List<Piece> pieces = new ArrayList<>();
  Group(String code,String name,String brand,String system,int stock) { this.code=code; this.name=name; this.brand=brand; this.system=system; this.stock=stock; }
 }
 static final class Piece {
  final String label;
  final int net, cut;
  Piece(String label,int net) { this.label=label; this.net=net; this.cut=net+ALLOWANCE; }
 }

 /** An inventory lot consists of a finite number of verified unpainted lengths. */
 static final class Stock {
  final String brand,system,code,name,note;
  final int length,qty;
  boolean available=true;
  Stock(String brand,String code,int length,int qty,String note) {
   this(brand,"",code,"",length,qty,note);
  }
  Stock(String brand,String system,String code,String name,int length,int qty,String note){this.brand=brand;this.system=system;this.code=code;this.name=name;this.length=length;this.qty=qty;this.note=note;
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
     if(!matches(group,s.brand,s.system,s.code)) continue;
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

 /** Coloured remnants are separate from raw stock; only zero-remainder matches are proposed. */
 static final class Reuse {
  final Group group;
  final PieceInventory item;
  final List<Piece> pieces;
  final int kerf;
  Reuse(Group group,PieceInventory item,List<Piece> pieces,int kerf){
   this.group=group;this.item=item;this.pieces=pieces;this.kerf=kerf;
  }
  CutPacking.Bar bar(){
   CutPacking.Bar bar=new CutPacking.Bar(item.length);
   for(Piece piece:pieces){bar.pieces.add(piece.cut);bar.used+=piece.cut+kerf;}
   return bar;
  }
 }
 static List<Reuse> proposeReuse(List<Group> groups,List<PieceInventory> items){
  Map<Group,List<Piece>> pending=new LinkedHashMap<>();
  for(Group group:groups){
   List<Piece> sorted=new ArrayList<>(group.pieces);
   sorted.sort(java.util.Comparator.comparingInt((Piece p)->p.cut).reversed());
   pending.put(group,sorted);
  }
  List<Reuse> result=new ArrayList<>();
  // Prefer already cut exact pieces first, then exact combinations including saw allowance.
  Map<PieceInventory,Integer> counts=new java.util.IdentityHashMap<>();
  for(int pass=0;pass<2;pass++)for(PieceInventory item:items){
   if(item.cut)continue;
   for(Map.Entry<Group,List<Piece>> entry:pending.entrySet()){
    if(!matches(entry.getKey(),item.brand,item.system,item.profile))continue;
    List<Piece> left=entry.getValue();
    while(counts.getOrDefault(item,0)<item.quantity&&!left.isEmpty()){
     List<Piece> chosen=new ArrayList<>();
     if(pass==0){
      for(Piece p:left)if(p.cut==item.length){chosen.add(p);break;}
     }else{
      chosen=exactReuseFit(left,item.length);
     }
     if(chosen.isEmpty())break;
     result.add(new Reuse(entry.getKey(),item,chosen,pass==0?0:KERF));
     left.removeAll(chosen);
     counts.put(item,counts.getOrDefault(item,0)+1);
    }
   }
  }
  return result;
 }
 private static List<Piece> exactReuseFit(List<Piece> pieces,int capacity){
  // Quick exact one/two-piece match, followed by bounded subset search.
  Map<Integer,Piece> seen=new java.util.HashMap<>();
  for(Piece p:pieces){
   int needed=p.cut+KERF;
   if(needed==capacity)return java.util.Collections.singletonList(p);
   Piece other=seen.get(capacity-needed);
   if(other!=null)return java.util.Arrays.asList(other,p);
   if(needed<capacity)seen.putIfAbsent(needed,p);
  }
  List<Piece> greedy=fit(pieces,capacity);
  long used=0;for(Piece p:greedy)used+=(long)p.cut+KERF;
  if(used==capacity)return greedy;
  if(pieces.size()<=13)return java.util.Collections.emptyList();
  // Sparse subset sums with a work bound to avoid hanging on very large lists.
  final class Node {
   final Piece piece; final Node previous;
   Node(Piece piece,Node previous){this.piece=piece;this.previous=previous;}
  }
  Map<Integer,Node> sums=new LinkedHashMap<>();
  sums.put(0,null);
  int budget=150000;
  for(Piece p:pieces){
   int need=p.cut+KERF;if(need>=capacity)continue;
   for(int sum:new ArrayList<>(sums.keySet())){
    if(--budget<0)return java.util.Collections.emptyList();
    int next=sum+need;if(next>capacity||sums.containsKey(next))continue;
    Node node=new Node(p,sums.get(sum));
    if(next==capacity){
     List<Piece> chosen=new ArrayList<>();
     for(Node n=node;n!=null;n=n.previous)chosen.add(n.piece);
     return chosen;
    }
    sums.put(next,node);
   }
  }
  return java.util.Collections.emptyList();
 }
 static List<Group> remainingAfterReuse(List<Group> groups,List<Reuse> accepted){
  List<Group> result=new ArrayList<>();
  for(Group g:groups){
   Group copy=new Group(g.code,g.name,g.brand,g.system,g.stock);
   copy.profileName=g.profileName;copy.pieces.addAll(g.pieces);
   for(Reuse reuse:accepted)if(reuse.group==g)copy.pieces.removeAll(reuse.pieces);
   if(!copy.pieces.isEmpty())result.add(copy);
  }
  return result;
 }

 static boolean matches(Group g,String brand,String system,String code){return !ProfileIdentity.unknown(code)&&!ProfileIdentity.unknown(g.code)&&!key(brand).isEmpty()&&!key(system).isEmpty()&&g.brand.equals(key(brand))&&g.system.equals(key(system))&&g.code.equals(key(code));}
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
  required(row.code,"Profil kodu");if(ProfileIdentity.unknown(row.code))throw new IllegalArgumentException("Kesim planındaki profil kodu doğrulanmalı.");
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
    // Keep physical system variants separate even when their printed codes coincide.
    List<String> id=java.util.Arrays.asList(key(o.brand),key(o.system),key(r.code),String.valueOf(r.stock),mixColors?"":key(o.color));
    Group g=groups.computeIfAbsent(id,k->new Group(key(r.code),o.brand+" · "+o.system+" · "+(r.name.trim().isEmpty()?r.code:r.name)+(mixColors?" · Ham profil":" · Renk "+o.color),key(o.brand),key(o.system),r.stock));
    g.profileName=r.name;
    String label=o.customer+" · "+o.system+" · Renk "+o.color;
    for(int i=0;i<r.qty;i++) g.pieces.add(new Piece(label,r.net));
   }
  }
  if(groups.isEmpty()) throw new IllegalArgumentException("En az bir müşteri listesi seçin.");
  return new ArrayList<>(groups.values());
 }
}
