package com.profilkesim.pro;

import java.text.Normalizer;
import java.util.Locale;

/** Geometry and identity helpers for scanned profile images; never invent labels. */
final class ProfileScanDetails {
 private ProfileScanDetails() {}

 static String key(String text) {
  return Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
   .replaceAll("\\p{M}+", "").toUpperCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
 }

 static String name(String code, String name) {
  String value = name == null ? "" : name.trim();
  if (key(value).isEmpty() || key(value).equals(key(code)) || !value.matches(".*\\p{L}.*")) return "";
  return value;
 }

 static String title(String code, String name) {
  String label = name(code, name);
  String id = code == null ? "" : code.trim();
  if (id.isEmpty() && label.isEmpty()) return "Profil seçilmedi";
  return (label.isEmpty() ? "Profil adı okunamadı" : label) + (id.isEmpty() ? "" : "\nKod: " + id);
 }

 // Convert [top,left,bottom,right] in normalized coordinates to pixel bounds with a
 // small margin. Round outward so the last profile edge isn't truncated.
 static int[] cropBounds(int[] box, int width, int height, boolean pad) {
  if (box == null || box.length != 4 || width <= 0 || height <= 0) return null;
  int t=box[0], l=box[1], b=box[2], r=box[3];
  if (t<0 || l<0 || b>1000 || r>1000 || b-t<8 || r-l<8 || (b-t)*(r-l)>160000) return null;
  int px=pad ? Math.max(2, (r-l)/12) : 0, py=pad ? Math.max(2, (b-t)/12) : 0;
  int x1=(int)Math.floor(Math.max(0,l-px)*width/1000d);
  int y1=(int)Math.floor(Math.max(0,t-py)*height/1000d);
  int x2=(int)Math.ceil(Math.min(1000,r+px)*width/1000d);
  int y2=(int)Math.ceil(Math.min(1000,b+py)*height/1000d);
  return x2-x1<4 || y2-y1<4 ? null : new int[]{x1,y1,x2,y2};
 }
}
