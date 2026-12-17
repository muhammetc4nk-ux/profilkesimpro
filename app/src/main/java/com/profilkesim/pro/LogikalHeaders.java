package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Set;

/** Independent OCR evidence: only explicit ASAŞ + code on the same heading line. */
final class LogikalHeaders {
 private LogikalHeaders() {}
 static final class Header {
  final String code;
  final int y;
  Header(String code, int y) { this.code = code; this.y = y; }
 }
 static List<Header> read(List<CutSheet.Word> words, int height) {
  List<Header> result = new ArrayList<>();
  if (height <= 0) return result;
  for (CutSheet.Word word : words) {
   String maker = ProfileScanDetails.key(word.text);
   if (word.confidence < .55f || !maker.startsWith("ASAS")) continue;
   boolean bead=beadHeading(words,word);
   Set<String> codes=new LinkedHashSet<>();
   String attached=maker.substring(4);
   addCode(codes,attached,bead);
   // ML Kit occasionally splits the printed code into "25", "G", "37"
   // or reads the G as 6. Join only closely adjacent heading fragments.
   List<CutSheet.Word> near=new ArrayList<>();
   for (CutSheet.Word next:words) if (next!=word && next.confidence>=.55f
     && next.box.left>=word.box.right-2 && next.box.left-word.box.right<=word.box.height()*9
     && Math.abs(next.box.y()-word.box.y())<=Math.max(word.box.height(),next.box.height())) near.add(next);
   near.sort(Comparator.comparingInt(w->w.box.left));
   String joined=attached;
   int edge=word.box.right;
   for (CutSheet.Word next:near) {
    if (next.box.left<edge-2) continue;
    if (next.box.left-edge>Math.max(4,word.box.height()*2)) break;
    String fragment=ProfileScanDetails.key(next.text);
    if (fragment.isEmpty() || joined.length()+fragment.length()>10) break;
    joined+=fragment;edge=next.box.right;
    addCode(codes,joined,bead);
   }
   // A conflict on a single printed heading is not reliable identity.
   if (codes.size()==1) result.add(new Header(codes.iterator().next(),word.box.top*1000/height));
  }
  // Merge repeated OCR reads of the same physical header, rejecting conflicts.
  result.sort(Comparator.comparingInt(h->h.y));
  List<Header> unique=new ArrayList<>();
  for (int i=0;i<result.size();) {
   Header first=result.get(i);int j=i+1;boolean conflict=false;
   while(j<result.size() && result.get(j).y-first.y<=6) {
    if(!sameCode(first.code,result.get(j).code))conflict=true;
    j++;
   }
   if(!conflict)unique.add(first);
   i=j;
  }
  return unique;
 }
 private static boolean beadHeading(List<CutSheet.Word> words,CutSheet.Word maker) {
  boolean cam=false,cita=false;
  for(CutSheet.Word w:words) if(w.confidence>=.50f && w.box.left>maker.box.right
     && Math.abs(w.box.y()-maker.box.y())<=Math.max(maker.box.height(),w.box.height())*2.0) {
   String key=ProfileScanDetails.key(w.text);
   cam|=key.contains("CAM");cita|=key.contains("CIT")||key.contains("ÇIT");
  }
  return cam&&cita;
 }
 private static void addCode(Set<String> codes,String raw,boolean bead) {
  String normalized=headerCode(raw);
  if(normalized.isEmpty() && bead && raw.matches("256(?:12|14|37)")) normalized="25G"+raw.substring(3);
  if(!normalized.isEmpty())codes.add(normalized);
 }
 // Restrict independent contradiction checking to recognizable catalogue code formats.
 private static String headerCode(String value) {
  // Numeric character substitutions ONLY in numeric slots of a recognized family.
  java.util.regex.Matcher code = java.util.regex.Pattern.compile("(A?T)([0-9OIL]{2,3})([A-Z])([0-9OIL]{2})").matcher(value);
  if (code.matches()) {
   String family = digits(code.group(2));
   if (family.equals("64") || family.equals("116"))
    return code.group(1) + family + code.group(3) + digits(code.group(4));
  }
  java.util.regex.Matcher bead=java.util.regex.Pattern.compile("25G([0-9OIL]{2})").matcher(value);
  return bead.matches() ? "25G"+digits(bead.group(1)) : "";
 }
 private static String digits(String text) {
  return text.replace('O','0').replace('I','1').replace('L','1');
 }
 static String near(List<Header> headers, int top) {
  String result = "";
  for (Header header : headers) if (Math.abs(header.y - top) <= 18) {
   if (!result.isEmpty() && !sameCode(result, header.code)) return "";
   result = header.code;
  }
  return result;
 }
 // A distinct locally read header before the piece is evidence that the group
 // boundaries supplied by the first pass may be wrong.
 static String intervening(List<Header> headers, int top, int pieceY) {
  Header last = null;
  for (Header header : headers)
   if (header.y > top + 18 && header.y < pieceY && (last == null || header.y > last.y)) last = header;
  return last == null ? "" : last.code;
 }
 static boolean sameCode(String a, String b) {
  String x = ProfileScanDetails.key(a).replaceFirst("^ASAS", "").replaceFirst("^AT", "T");
  String y = ProfileScanDetails.key(b).replaceFirst("^ASAS", "").replaceFirst("^AT", "T");
  String nx = headerCode(x), ny = headerCode(y);
  return !nx.isEmpty() && !ny.isEmpty() ? nx.equals(ny) : x.equals(y);
 }
}
