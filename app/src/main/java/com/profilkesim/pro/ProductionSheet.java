package com.profilkesim.pro;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class ProductionSheet {
 final String key, title, system;
 final int width, height, stock, kerf;
 final List<Part> parts = new ArrayList<>();
 final List<Supply> supplies = new ArrayList<>();
 final List<String> fitWarnings = new ArrayList<>();
 final List<ProductionFiles.Segment> geometry = new ArrayList<>();

 static final class Part {
  final String code, name, slot, angles, finish;
  final int length, count, stock;
  Part(String code, String name, String slot, String angles, String finish, int length, int count, int stock) {
   this.code = code; this.name = name; this.slot = slot; this.angles = angles; this.finish = finish;
   this.length = length; this.count = count; this.stock = stock;
  }

  String reusable() { return code + "\u001f" + finish + "\u001f" + length + "\u001f" + angles; }
  String display() { return name + " · " + ShopDimensions.mm(length) + " mm" + (angles.isEmpty() ? "" : " · " + angles); }
 }

 static final class Supply {
  final String name, size, unit;
  final BigDecimal count;
  Supply(String name, String size, String unit, BigDecimal count) {
   this.name = name; this.size = size; this.unit = unit; this.count = count;
  }
 }

 ProductionSheet(String key, String title, String system, int width, int height, int stock, int kerf) {
  this.key = key; this.title = title; this.system = system; this.width = width; this.height = height;
  this.stock = stock; this.kerf = kerf;
 }

 void add(String code, String name, String slot, String angles, String finish, int length, int count, int stock) {
  parts.add(new Part(code, name, slot, angles, finish, length, count, stock));
 }

 void addSupply(String name, String size, String unit, int count) {
  if (count > 0) supplies.add(new Supply(name, size, unit, BigDecimal.valueOf(count)));
 }

 void glass(String slot, int w, int h, int count) {
  addSupply("Cam · " + slot, dimensions(w, h), "adet", count);
 }

 static String dimensions(int w, int h) { return ShopDimensions.mm(w) + " × " + ShopDimensions.mm(h) + " mm"; }

 void rect(String layer, double left, double top, double right, double bottom) {
  polygon(layer, new double[]{left, top, right, top, right, bottom, left, bottom});
 }

 void polygon(String layer, double[] points) {
  for (int i = 0; i < points.length; i += 2) {
   int next = (i + 2) % points.length;
   geometry.add(new ProductionFiles.Segment(layer, points[i] / 10, -points[i + 1] / 10, points[next] / 10, -points[next + 1] / 10));
  }
 }

 void quad(String layer, TemaAngledLayout.Quad quad) {
  double[] points = new double[8];
  for (int i = 0; i < 4; i++) { points[i * 2] = quad.p[i].x; points[i * 2 + 1] = quad.p[i].y; }
  polygon(layer, points);
 }

 List<String> check() {
  List<String> findings = blockingIssues();
  findings.addAll(reviewIssues());
  return findings;
 }

 List<String> reviewIssues() {
  List<String> issues = new ArrayList<>();
  for (Part piece : parts) {
   String item = piece.name + " · " + piece.slot;
   if (piece.angles.isEmpty()) issues.add(item + " · Uç açıları belirtilmemiş.");
  }
  return issues;
 }

 List<String> blockingIssues() {
  List<String> faults = new ArrayList<>(fitWarnings);
  if (width <= 0 || height <= 0) faults.add("Pozun dış ölçülerini tamamlayın.");
  if (parts.isEmpty()) faults.add("Kesim listesi henüz oluşturulmamış.");
  if (kerf < 0) faults.add("Testere payını kontrol edin.");
  for (Part piece : parts) {
   String item = piece.name + " · " + piece.slot;
   if (piece.code.trim().isEmpty()) faults.add(item + " · Profil kodu eksik.");
   if (piece.length <= 0 || piece.count <= 0) faults.add(item + " · Kesim boyu veya adet geçersiz.");
   if (piece.stock <= 0) faults.add(item + " · Stok boyu eksik.");
   else if ((long) piece.length + kerf > piece.stock)
    faults.add(item + " · Kesim ve testere payı, " + ShopDimensions.mm(piece.stock) + " mm stoğa sığmıyor.");
  }
  return faults;
 }

 JSONObject json() throws JSONException {
  JSONArray cuts = new JSONArray(), goods = new JSONArray(), drawing = new JSONArray();
  for (Part p : parts) cuts.put(new JSONArray().put(p.code).put(p.name).put(p.slot).put(p.angles).put(p.finish)
   .put(p.length).put(p.count).put(p.stock));
  for (Supply g : supplies) goods.put(new JSONArray().put(g.name).put(g.size).put(g.unit).put(g.count.toPlainString()));
  for (ProductionFiles.Segment e : geometry) drawing.put(new JSONArray().put(e.layer).put(e.x1).put(e.y1).put(e.x2).put(e.y2));
  return new JSONObject().put("key", key).put("title", title).put("system", system).put("w", width).put("h", height)
   .put("stock", stock).put("kerf", kerf).put("warnings", new JSONArray(fitWarnings)).put("parts", cuts).put("supplies", goods).put("geometry", drawing);
 }

 static ProductionSheet read(JSONObject o) throws JSONException {
  ProductionSheet sheet = new ProductionSheet(o.getString("key"), o.getString("title"), o.getString("system"),
   o.getInt("w"), o.getInt("h"), o.getInt("stock"), o.getInt("kerf"));
  JSONArray warnings = o.optJSONArray("warnings");
  if (warnings != null) for (int i = 0; i < warnings.length(); i++) sheet.fitWarnings.add(warnings.getString(i));
  JSONArray cuts = o.getJSONArray("parts"), goods = o.getJSONArray("supplies"), drawing = o.getJSONArray("geometry");
  for (int i = 0; i < cuts.length(); i++) {
   JSONArray x = cuts.getJSONArray(i);
   sheet.add(x.getString(0), x.getString(1), x.getString(2), x.getString(3), x.getString(4), x.getInt(5), x.getInt(6), x.getInt(7));
  }
  for (int i = 0; i < goods.length(); i++) {
   JSONArray x = goods.getJSONArray(i);
   sheet.supplies.add(new Supply(x.getString(0), x.getString(1), x.getString(2), new BigDecimal(x.getString(3))));
  }
  for (int i = 0; i < drawing.length(); i++) {
   JSONArray x = drawing.getJSONArray(i);
   sheet.geometry.add(new ProductionFiles.Segment(x.getString(0), x.getDouble(1), x.getDouble(2), x.getDouble(3), x.getDouble(4)));
  }
  return sheet;
 }

 static List<String[]> compare(ProductionSheet before, ProductionSheet after) {
  List<String[]> result = new ArrayList<>();
  Map<String, Integer> older = new LinkedHashMap<>(), newer = new LinkedHashMap<>();
  Map<String, Part> descriptions = new LinkedHashMap<>();
  for (Part p : before.parts) { older.merge(p.reusable(), p.count, Integer::sum); descriptions.put(p.reusable(), p); }
  for (Part p : after.parts) { newer.merge(p.reusable(), p.count, Integer::sum); descriptions.put(p.reusable(), p); }
  for (Map.Entry<String, Part> item : descriptions.entrySet()) {
   int oldCount = older.getOrDefault(item.getKey(), 0), newCount = newer.getOrDefault(item.getKey(), 0);
   String label = item.getValue().display();
   if (Math.min(oldCount, newCount) > 0) result.add(new String[]{"Yeniden değerlendirilebilir", label, String.valueOf(Math.min(oldCount, newCount))});
   if (newCount > oldCount) result.add(new String[]{"Yeni kesim", label, String.valueOf(newCount - oldCount)});
   if (oldCount > newCount) result.add(new String[]{"Önceki fazla parça", label, String.valueOf(oldCount - newCount)});
  }
  Map<String, Part> oldSlots = uniqueSlots(before.parts), newSlots = uniqueSlots(after.parts);
  for (Map.Entry<String, Part> entry : oldSlots.entrySet()) {
   Part old = entry.getValue(), now = newSlots.get(entry.getKey());
   if (now == null || old.length == now.length && old.angles.equals(now.angles)) continue;
   result.add(new String[]{"Ölçüsü veya açısı değişti", old.slot + " · " + old.display() + " → " + now.display(),
    String.valueOf(Math.min(old.count, now.count))});
  }
  Map<String, BigDecimal> glass = new LinkedHashMap<>();
  for (Supply item : before.supplies) if (item.name.startsWith("Cam"))
   glass.merge(item.name + " · " + item.size, item.count.negate(), BigDecimal::add);
  for (Supply item : after.supplies) if (item.name.startsWith("Cam"))
   glass.merge(item.name + " · " + item.size, item.count, BigDecimal::add);
  for (Map.Entry<String, BigDecimal> item : glass.entrySet()) if (item.getValue().signum() != 0)
   result.add(new String[]{item.getValue().signum() < 0 ? "Önceki cam" : "Yeni cam", item.getKey(), item.getValue().abs().toPlainString()});
  return result;
 }
 private static Map<String, Part> uniqueSlots(List<Part> parts) {
  Map<String, Part> once = new LinkedHashMap<>();
  java.util.Set<String> repeated = new java.util.HashSet<>();
  for (Part part : parts) {
   if (part.slot.isEmpty()) continue;
   String key = part.code + "\u001f" + part.slot;
   if (once.putIfAbsent(key, part) != null) repeated.add(key);
  }
  for (String key : repeated) once.remove(key);
  return once;
 }

}
