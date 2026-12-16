package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Conservative local reader for printed LogiKal bars, not a generic number extractor. */
final class LogikalLocalReader {
 private static final Pattern PIECE = Pattern.compile("([0-9]{2,5}(?:[.,][0-9])?)\\*?\\s*\\(([0-9]{1,3})\\)");
 private static final Pattern LENGTH = Pattern.compile("[0-9]{2,5}(?:[.,][0-9])?\\*?");
 private static final Pattern POSITION = Pattern.compile("[0-9]{3}");
 private static final Pattern REPEAT = Pattern.compile("([1-9][0-9]?)\\s*[xX×]");
 private LogikalLocalReader() {}

 static final class Document {
  String reference = "";
  int page = -1, pages = -1;
  boolean logikal;
 }
 static final class Piece {
  final int length, quantity;
  final String position, code;
  final boolean continuation;
  final int[] positionBox;
  Piece(int length, int quantity, String position, String code, boolean continuation, int[] box) {
   this.length = length; this.quantity = quantity; this.position = position; this.code = code;
   this.continuation = continuation; this.positionBox = box;
  }
 }
 static final class Report {
  final Document document;
  final List<Piece> pieces;
  Report(Document document, List<Piece> pieces) { this.document = document; this.pieces = pieces; }
 }
 private static String clean(String text) { return text == null ? "" : text.replaceAll("\\s+", ""); }
 private static boolean sameLine(CutSheet.Word a, CutSheet.Word b) {
  return Math.abs(a.box.y() - b.box.y()) <= Math.max(a.box.height(), b.box.height()) * .65;
 }
 private static String nearbyLine(List<CutSheet.Word> words, CutSheet.Word center) {
  List<CutSheet.Word> line = new ArrayList<>();
  for (CutSheet.Word word : words) if (sameLine(center, word)) line.add(word);
  line.sort(Comparator.comparingInt(w -> w.box.left));
  StringBuilder text = new StringBuilder();
  for (CutSheet.Word word : line) text.append(word.text).append(' ');
  return text.toString();
 }
 static Document document(List<CutSheet.Word> words) {
  Document result = new Document();
  for (CutSheet.Word word : words) {
   String key = ProfileScanDetails.key(word.text);
   if (key.contains("ORGADATA") || key.contains("LOGIKAL") || key.contains("OPTIMIZASYONU")) result.logikal = true;
   if (key.startsWith("SAYFA")) {
    Matcher page = Pattern.compile("(?i)sayfa\\s*[:.]?\\s*([0-9]{1,3})\\s*(?:min|of|/|von)\\s*([0-9]{1,3})")
     .matcher(nearbyLine(words, word));
    if (page.find()) {
     int p = Integer.parseInt(page.group(1)), n = Integer.parseInt(page.group(2));
     if (p > 0 && p <= n) { result.page = p; result.pages = n; }
    }
   }
   if (key.contains("NUMARAS")) {
    String line = java.text.Normalizer.normalize(nearbyLine(words, word),java.text.Normalizer.Form.NFD)
     .replaceAll("\\p{M}+","").replace('ı','i').toUpperCase(java.util.Locale.ROOT);
    Matcher ref = Pattern.compile("\\bIS\\s+NUMARAS[ILT]\\s*[:.]?\\s*([0-9]{3,24})(?![0-9])").matcher(line);
    if (ref.find()) result.reference = ref.group(1);
   }
  }
  return result;
 }
 static Report read(List<CutSheet.Word> input, int width, int height) {
  Document doc = document(input);
  List<Piece> result = new ArrayList<>();
  if (!doc.logikal || width <= 0 || height <= 0) return new Report(doc, result);
  List<CutSheet.Word> words = new ArrayList<>(input);
  words.sort(Comparator.comparingInt((CutSheet.Word w) -> w.box.y()).thenComparingInt(w -> w.box.x()));
  List<LogikalHeaders.Header> headers = LogikalHeaders.read(words, height);
  Set<CutSheet.Word> usedPositions = new HashSet<>();
  for (CutSheet.Word word : words) {
   if (word.confidence < .65f) continue;
   String token = clean(word.text);
   Matcher piece = PIECE.matcher(token);
   if (!piece.matches() && LENGTH.matcher(token).matches()) {
    // OCR often returns length and parenthesized piece number as two words.
    for (CutSheet.Word next : words) {
     if (next.confidence < .65f || !sameLine(word, next) || next.box.left < word.box.right - 2
       || next.box.left - word.box.right > Math.max(8, word.box.height() * 2)) continue;
     Matcher candidate = PIECE.matcher(token + clean(next.text));
     if (candidate.matches()) { piece = candidate; break; }
    }
   }
   if (!piece.matches()) continue;
   int length;
   try { length = ShopDimensions.tenths(piece.group(1), "Kesim"); }
   catch (IllegalArgumentException invalid) { continue; }
   if (length <= 0) continue;
   // A length with a piece index AND a separately printed position above it.
   // Do not treat an isolated leftover or angle as a cut.
   CutSheet.Word position = null;
   int h = Math.max(4, word.box.height());
   for (CutSheet.Word candidate : words) {
    if (usedPositions.contains(candidate) || candidate.confidence < .65f
      || !POSITION.matcher(clean(candidate.text)).matches() || clean(candidate.text).equals("000")) continue;
    int dy = word.box.y() - candidate.box.y();
    if (dy < h * .55 || dy > h * 4 || candidate.box.x() > word.box.x() + h) continue;
    if (word.box.x() - candidate.box.x() > width / 3) continue;
    if (position == null || candidate.box.x() > position.box.x()) position = candidate;
   }
   if (position == null) continue;
   usedPositions.add(position);
   int quantity = -1;
   for (CutSheet.Word candidate : words) {
    if (candidate.confidence < .65f || candidate.box.x() >= position.box.x()
     || Math.abs(candidate.box.y() - word.box.y()) > h * 2) continue;
    Matcher repeat = REPEAT.matcher(clean(candidate.text));
    if (!repeat.matches()) {
     for (CutSheet.Word x : words) if (sameLine(candidate, x) && x.box.left >= candidate.box.right - 2
      && x.box.left - candidate.box.right < h * 2 && clean(x.text).matches("[xX×]")) {
      repeat = REPEAT.matcher(clean(candidate.text) + clean(x.text)); break;
     }
    }
    if (repeat.matches()) { quantity = Integer.parseInt(repeat.group(1)); break; }
   }
   int y = position.box.y() * 1000 / height;
   LogikalHeaders.Header last = null;
   for (LogikalHeaders.Header header : headers) if (header.y < y
    && (last == null || header.y > last.y)) last = header;
   // If a later ASAŞ heading is present but its code is not legible, do not carry a prior code.
   int lastMaker = -1;
   for (CutSheet.Word candidate : words) if (ProfileScanDetails.key(candidate.text).startsWith("ASAS")
    && candidate.box.y() < position.box.y()) lastMaker = Math.max(lastMaker,candidate.box.top * 1000 / height);
   String code = last != null && lastMaker <= last.y + 8 ? last.code : "";
   boolean continuation = code.isEmpty() && lastMaker < 0 && doc.page > 1 && !doc.reference.isEmpty();
   int[] box = {position.box.top * 1000 / height, position.box.left * 1000 / width,
    position.box.bottom * 1000 / height, position.box.right * 1000 / width};
   result.add(new Piece(length, quantity, clean(position.text), code, continuation, box));
  }
  return new Report(doc, result);
 }
}
