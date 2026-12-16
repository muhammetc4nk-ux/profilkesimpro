package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.List;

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
   if (word.confidence < .65f || !maker.startsWith("ASAS")) continue;
   String attached = maker.substring(4);
   String normalized = headerCode(attached);
   if (!normalized.isEmpty()) {
    result.add(new Header(normalized, word.box.top * 1000 / height));
    continue;
   }
   if (!attached.isEmpty()) continue;
   for (CutSheet.Word next : words) {
    if (next.confidence < .65f || next.box.left < word.box.right - 2 ||
      next.box.left - word.box.right > word.box.height() * 5 ||
      Math.abs(next.box.y() - word.box.y()) > word.box.height()) continue;
    String value = headerCode(ProfileScanDetails.key(next.text));
    if (!value.isEmpty()) result.add(new Header(value, word.box.top * 1000 / height));
   }
  }
  return result;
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
  return value.matches("25G[0-9]{2}") ? value : "";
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
