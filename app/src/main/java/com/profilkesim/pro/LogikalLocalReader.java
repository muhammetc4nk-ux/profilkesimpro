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
 private static final Pattern PIECE = Pattern.compile("([0-9]{2,5}(?:[.,][0-9])?)[\\*'’′°º]?\\s*\\(([0-9]{1,3})\\)");
 private static final Pattern LENGTH = Pattern.compile("[0-9]{2,5}(?:[.,][0-9])?[\\*'’′°º]?");
 private static final Pattern POSITION = Pattern.compile("[0-9]{3}");
 private static final Pattern REPEAT = Pattern.compile("([1-9][0-9]?)\\s*[xX×]");
 private LogikalLocalReader() {}

 static final class Document {
  String reference = "", lastHeaderCode = "";
  int page = -1, pages = -1;
  boolean logikal;
 }
 static final class Piece {
  final int length, quantity;
  final String position, code, leftAngle, rightAngle;
  final boolean continuation, leftOutline, rightOutline;
  final int[] positionBox;
  Piece(int length, int quantity, String position, String code, boolean continuation, int[] box, String leftAngle, String rightAngle) {
   this(length,quantity,position,code,continuation,box,leftAngle,rightAngle,false,false);
  }
  Piece(int length,int quantity,String position,String code,boolean continuation,int[] box,String leftAngle,String rightAngle,boolean leftOutline,boolean rightOutline) {
   this.leftOutline=leftOutline;this.rightOutline=rightOutline;
   this.length = length; this.quantity = quantity; this.position = position; this.code = code;
   this.continuation = continuation; this.positionBox = box;
   this.leftAngle = leftAngle; this.rightAngle = rightAngle;
  }
 }
 static final class Report {
  final Document document;
  final List<Piece> pieces;
  Report(Document document, List<Piece> pieces) { this.document = document; this.pieces = pieces; }
 }
 private static String clean(String text) { return text == null ? "" : text.replaceAll("\\s+", ""); }
 // OCR often confuses a leading printed zero with capital O on small labels.
 // Only allow it in the exact three-character identifier shape and never 000.
 private static String positionToken(String raw) {
  String value=clean(raw).replace('O','0').replace('o','0');
  return POSITION.matcher(value).matches() && !value.equals("000") ? value : "";
 }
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
 /** Merge separately recognized identity labels, never use selection order as page number. */
 static void mergeDocument(Document base,Document extra) {
  base.logikal|=extra.logikal;
  if (base.reference.isEmpty()) base.reference=extra.reference;
  if (base.page<1 && extra.page>0) {base.page=extra.page;base.pages=extra.pages;}
  if (base.lastHeaderCode.isEmpty()) base.lastHeaderCode=extra.lastHeaderCode;
 }

 /** Extract the actual printed section from the gap between the bar multiplier
  * and the first positioned segment, not a guessed catalogue drawing. */
 static int[] sectionRegion(List<Piece> pieces,List<CutSheet.Word> words,int width,int height,int[] positionBox) {
  if (positionBox==null || positionBox.length!=4) return null;
  int y=(positionBox[0]+positionBox[2])*height/2000;
  int h=Math.max(3,(positionBox[2]-positionBox[0])*height/1000);
  int first=positionBox[1]*width/1000;
  for (Piece piece:pieces) {
   int[] b=piece.positionBox;
   if (b!=null && Math.abs((b[0]+b[2])*height/2000-y)<=h*1.1)
    first=Math.min(first,b[1]*width/1000);
  }
  if (first>width*.40) return null;
  CutSheet.Word anchor=null;
  for (CutSheet.Word w:words) {
   if (w.confidence<.55f || w.box.right>=first || w.box.x()>width*.25
     || Math.abs(w.box.y()-y-h)>h*2 || !REPEAT.matcher(clean(w.text)).matches()) continue;
   if (anchor!=null && Math.abs(anchor.box.y()-w.box.y())>h) return null;
   anchor=w;
  }
  if (anchor==null) return null;
  int left=anchor.box.right+h, right=first-h;
  if (right-left<h*2 || right-left>width*.20) return null;
  int top=Math.max(0,y-h), bottom=Math.min(height,y+h*4);
  return new int[]{top*1000/height,left*1000/width,bottom*1000/height,right*1000/width};
 }

 // LogiKal prints end-angle labels beneath each bar; do not read length-line
 // numbers, reference indices, stock totals or angles belonging to the adjoining bar.
 static String angleToken(String raw) {
  String text = clean(raw).replace('−','-').replace('{','(').replace('}',')');
  boolean bracketed=text.startsWith("(") || text.endsWith(")");
  boolean explicit=bracketed || text.contains("°") || text.contains("º");
  text=text.replaceFirst("^\\(","").replaceFirst("\\)$","");
  if (bracketed) text=text.replaceFirst("[*%′'’]$","");
  if (explicit && text.matches("[Oo][°º]?")) text="0";
  if (text.endsWith("°") || text.endsWith("º")) text=text.substring(0,text.length()-1);
  if (!text.matches("[+-]?[0-9]{1,2}(?:[.,][0-9]{1,2})?")) return "";
  try {
   java.math.BigDecimal angle = new java.math.BigDecimal(text.replace(',', '.'));
   return angle.abs().compareTo(java.math.BigDecimal.valueOf(90)) <= 0
    ? angle.stripTrailingZeros().toPlainString() : "";
  } catch (NumberFormatException invalid) { return ""; }
 }

 /** Stock row multiplier belongs to every segment on that physical bar.
  * The printed reference in parentheses and the header's stock count are not quantities. */
 private static int barQuantity(List<CutSheet.Word> words, CutSheet.Word measure, CutSheet.Word position, int width) {
  int h = Math.max(4, measure.box.height());
  double best = Double.MAX_VALUE, second = Double.MAX_VALUE;
  int quantity = -1;
  CutSheet.Word bestWord=null;
  for (CutSheet.Word candidate : words) {
   if (candidate.confidence < .55f || candidate.box.right >= position.box.left
     || candidate.box.x() > width * .35) continue;
   Matcher repeat = REPEAT.matcher(clean(candidate.text));
   if (!repeat.matches() && clean(candidate.text).matches("[1-9][0-9]?")) {
    for (CutSheet.Word x : words) if (x.confidence >= .55f && sameLine(candidate,x)
      && x.box.left >= candidate.box.right - 2 && x.box.left - candidate.box.right < h * 3
      && clean(x.text).matches("[xX×]")) {
     repeat = REPEAT.matcher(clean(candidate.text) + clean(x.text)); break;
    }
   }
   if (!repeat.matches()) continue;
   // Estimate slant using the nearest independently printed position on this bar.
   double slope = 0;
   int span = 0;
   for (CutSheet.Word other : words) {
    int dx = other.box.x()-position.box.x(), dy = other.box.y()-position.box.y();
    if (other == position || other.confidence < .65f || positionToken(other.text).isEmpty()
      || Math.abs(dx) < h*5 || Math.abs(dy) > Math.abs(dx)*.035 || Math.abs(dy) > h*1.5) continue;
    if (Math.abs(dx) > span) { slope = (double)dy/dx; span = Math.abs(dx); }
   }
   double dx = candidate.box.x()-measure.box.x();
   double distance = Math.abs(candidate.box.y()-measure.box.y()-slope*dx);
   double tolerance = h*1.6 + (span == 0 ? Math.min(h*1.1, Math.abs(dx)*.025) : h*.35);
   if (distance > tolerance) continue;
   int count=Integer.parseInt(repeat.group(1));
   if (bestWord!=null && count==quantity && Math.abs(candidate.box.x()-bestWord.box.x())<h
      && Math.abs(candidate.box.y()-bestWord.box.y())<h*.7) continue;
   if (distance < best) { second=best; best=distance; quantity=count;bestWord=candidate; }
   else second=Math.min(second,distance);
  }
  // If two different bar anchors are equally plausible, ask rather than guess.
  return second-best < h*.6 ? -1 : quantity;
 }

 private static String endAngle(List<CutSheet.Word> words, CutSheet.Word length, CutSheet.Word position,
                                int width, boolean left) {
  int h = Math.max(4,length.box.height());
  int nextStart = width, nextBar = Integer.MAX_VALUE;
  for (CutSheet.Word other : words) {
   if (positionToken(other.text).isEmpty() || other.confidence < .65f || other == position) continue;
   if (Math.abs(position.box.y()-other.box.y()) <= Math.max(h, Math.abs(other.box.x()-position.box.x())*.025) && other.box.left > position.box.left + h)
    nextStart = Math.min(nextStart,other.box.left);
   if (other.box.y() > length.box.y() + h * 1.5
      && Math.abs(other.box.x()-position.box.x()) < Math.max(h*3,width/25))
    nextBar = Math.min(nextBar,other.box.top);
  }
  String found = "";
  CutSheet.Word foundWord = null;
  for (CutSheet.Word candidate : words) {
   if (candidate.confidence < .55f) continue;
   int dy = candidate.box.y()-length.box.y();
   double perspective = Math.min(h*1.5, Math.abs(candidate.box.x()-length.box.x())*.035);
   if (dy < Math.max(h*.35,h*.7-perspective) || dy > h*3+perspective || candidate.box.y() >= nextBar) continue;
   String angle = angleToken(candidate.text);
   if (angle.isEmpty()) continue;
   // The position label starts near the left edge of its own segment. The
   // opposite end is beyond the printed length and before the next segment.
   boolean belongs = left
    ? Math.abs(candidate.box.left-position.box.left) <= Math.max(4,h*(candidate.text.contains("°") || candidate.text.contains("(") ? 2.2 : 1.5))
       && candidate.box.x() < length.box.x()
    : candidate.box.x() > length.box.right + h*.2
       && candidate.box.right <= nextStart - (nextStart == width ? 0 : Math.max(2,h/3));
   if (!belongs) continue;
   if (!found.isEmpty()) {
    // Overlapping passes may OCR the same glyph as "(0°)" and "0".
    if (found.equals(angle) && Math.abs(candidate.box.x()-foundWord.box.x())<h
      && Math.abs(candidate.box.y()-foundWord.box.y())<h*.65) continue;
    return ""; // two distinct labels or a disagreement
   }
   found = angle; foundWord=candidate;
  }
  return found;
 }

 /** Printed footer is outside the cutting table. A marker high on the
  * page is not a footer (e.g. a logo in a header). */
 static int footerTop(List<CutSheet.Word> words,int height) {
  int bottom=height;
  for (CutSheet.Word word:words) {
   String key=ProfileScanDetails.key(word.text);
   if (word.confidence>=.55f && word.box.top>height*.60 &&
       (key.contains("ORGADATA") || key.startsWith("SAYFA")))
    bottom=Math.min(bottom,word.box.top);
  }
  return bottom;
 }

 /** Resolve a physical segment by measurement/position/profile independently
  * of AI coordinates. Return a box only if a unique segment is supported,
  * or the supplied box overlaps one matching physical label. */
 static Piece physicalPiece(List<Piece> pieces,int length,String position,String code,int[] box) {
  List<Piece> exact=new ArrayList<>(), byPosition=new ArrayList<>();
  for (Piece p:pieces) {
   if (p.length!=length || p.positionBox==null || p.position.isEmpty()) continue;
   if (!position.isEmpty() && !position.equals(p.position)) continue;
   if (position.isEmpty() && code.isEmpty()) continue;
   if (!position.isEmpty()) byPosition.add(p);
   if (code.isEmpty() || LogikalHeaders.sameCode(code,p.code) || p.continuation) exact.add(p);
  }
  List<Piece> candidates=exact.isEmpty()?byPosition:exact;
  if (candidates.size()==1) return candidates.get(0);
  Piece located=null;
  for (Piece p:candidates) if (sameLocation(box,p.positionBox)) {
   if (located!=null) return null;
   located=p;
  }
  return located;
 }

 /** Correct a misread length only if TWO independently recognized physical
  * readings agree at the same printed position, with the same exact profile. */
 static Piece verifiedMeasureCorrection(List<Piece> first,List<Piece> second,int length,String position,String code,int[] box) {
  if (box==null || position.isEmpty() || code.isEmpty()) return null;
  Piece corrected=null;
  for (Piece a:first) {
   if (a.length==length || !position.equals(a.position) || !LogikalHeaders.sameCode(code,a.code)
     || !sameLocation(box,a.positionBox)) continue;
   for (Piece b:second) if (b.length==a.length && position.equals(b.position)
     && LogikalHeaders.sameCode(a.code,b.code) && sameLocation(a.positionBox,b.positionBox)) {
    if (corrected!=null) return null;
    corrected=b;
   }
  }
  return corrected;
 }

 /** Two passes refer to the same physical label only when their boxes overlap
  * closely in both dimensions; equal lengths alone never identify a piece. */
 static boolean sameLocation(int[] a,int[] b) {
  if (a==null || b==null || a.length!=4 || b.length!=4) return false;
  return a[2]>=b[0]-5 && a[0]<=b[2]+5 && a[3]>=b[1]-7 && a[1]<=b[3]+7;
 }
 /** A misplaced AI bounding box must not erase a valid reading. Prefer the
  * independently measured physical segment; repeated identical segments may
  * supply invariant fields, never the quantity or coordinates of another bar. */
 static Piece measuredEvidence(List<Piece> pieces,int length,String position,String code,int[] box) {
  List<Piece> located=new ArrayList<>(), compatible=new ArrayList<>(), byPosition=new ArrayList<>();
  for (Piece p:pieces) {
   if (p.length!=length || p.code.isEmpty() || p.position.isEmpty() || p.continuation) continue;
   boolean sameCode=code.isEmpty() || LogikalHeaders.sameCode(code,p.code);
   boolean samePos=position.isEmpty() || position.equals(p.position);
   if (sameCode && samePos) compatible.add(p);
   if (!position.isEmpty() && samePos) byPosition.add(p);
   if (sameLocation(box,p.positionBox) && (sameCode && !code.isEmpty() || samePos && !position.isEmpty()
      || code.isEmpty() && position.isEmpty())) located.add(p);
  }
  if (located.size()==1) return located.get(0);
  Piece physical=physicalPiece(pieces,length,position,code,box);
  if (physical!=null && !physical.code.isEmpty()) return physical;
  // No reliable location: do not choose between distinct positions or profiles.
  List<Piece> pool=compatible;
  if (pool.isEmpty()) pool=byPosition;
  if (pool.isEmpty() || code.isEmpty() && position.isEmpty()) return null;
  Piece first=pool.get(0);
  String left="",right="";
  boolean leftConflict=false,rightConflict=false,allLeftOutline=true,allRightOutline=true;
  for (Piece p:pool) {
   if (!LogikalHeaders.sameCode(first.code,p.code) || !first.position.equals(p.position)) return null;
   allLeftOutline &= p.leftOutline && p.leftAngle.equals("0");
   allRightOutline &= p.rightOutline && p.rightAngle.equals("0");
   if (!p.leftAngle.isEmpty() && !p.leftOutline) {
    if (!left.isEmpty() && !left.equals(p.leftAngle)) leftConflict=true;
    left=p.leftAngle;
   }
   if (!p.rightAngle.isEmpty() && !p.rightOutline) {
    if (!right.isEmpty() && !right.equals(p.rightAngle)) rightConflict=true;
    right=p.rightAngle;
   }
  }
  return new Piece(length,-1,first.position,first.code,false,null,leftConflict?"":allLeftOutline?"0":left,rightConflict?"":allRightOutline?"0":right,allLeftOutline,allRightOutline);
 }

 /** Score horizontal, upright report evidence rather than relying on page aspect alone. */
 static int orientationScore(List<CutSheet.Word> words,int height) {
  int score=LogikalHeaders.read(words,height).size()*30;
  for (CutSheet.Word word:words) {
   String key=ProfileScanDetails.key(word.text);
   if (key.contains("OPTIMIZASYONU")) score+=80;
   else if (key.contains("ORGADATA") || key.contains("LOGIKAL")) score+=55;
   else if (key.matches("PROFIL|KESIM|ADET|OLCU|KESIT|KOD|BOY|UZUNLUK|NAME|LENGTH|QUANTITY|SAYFA|TESTERE|PAYI")) score+=12;
   else if (key.length()>=3 && key.matches(".*[A-Z].*")) score+=2;
   else if (key.matches("[0-9]{2,}")) score++;
   if (PIECE.matcher(clean(word.text)).matches()) score+=8;
   if (!positionToken(word.text).isEmpty() && word.text.startsWith("0")) score+=3;
  }
  return score;
 }

 /** Recover a missing angle only from the same independently located piece. */
 static Piece matchingPiece(List<Piece> pieces, int length, String position, String code, int[] box) {
  Piece match = null;
  for (Piece piece : pieces) {
   if (piece.length != length || (!position.isEmpty() && !piece.position.equals(position))) continue;
   if (!code.isEmpty() && !piece.code.isEmpty() && !LogikalHeaders.sameCode(code,piece.code)) continue;
   if (box == null && (code.isEmpty() || piece.code.isEmpty())) continue;
   if (box != null) {
    int[] p = piece.positionBox;
    if (p[2] < box[0]-8 || p[0] > box[2]+8 || p[3] < box[1]-8 || p[1] > box[3]+8) continue;
   }
   if (match != null) return null;
   match = piece;
  }
  return match;
 }

 /** Focused strip: separately verify the printed poz and length in the same segment,
  * even when OCR lost the piece-reference suffix. Never infer a new cut from this. */
 static Piece focusedPiece(List<CutSheet.Word> words, int width, int height,
                           int length, String position, String code, int[] box) {
  if (box == null || box.length != 4 || box[0] < 0 || box[1] < 0
    || box[2] > 1000 || box[3] > 1000 || box[2] <= box[0] || box[3] <= box[1]) return null;
  int footer=footerTop(words,height);
  CutSheet.Word anchor = null;
  for (CutSheet.Word w : words) {
   if (w.box.bottom>=footer) continue;
   if (w.confidence < .55f || positionToken(w.text).isEmpty()
     || (!position.isEmpty() && !positionToken(w.text).equals(position))) continue;
   int y = w.box.y()*1000/height, x = w.box.x()*1000/width;
   if (y < box[0]-6 || y > box[2]+6 || x < box[1]-8 || x > box[3]+8) continue;
   if (anchor != null && (Math.abs(anchor.box.x()-w.box.x())>Math.max(2,anchor.box.height()) ||
      Math.abs(anchor.box.y()-w.box.y())>Math.max(2,anchor.box.height()))) return null;
   if (anchor==null || w.confidence>anchor.confidence) anchor = w;
  }
  if (anchor == null) return null;
  CutSheet.Word measure = null;
  int h = Math.max(4,anchor.box.height());
  int next = width;
  for (CutSheet.Word other : words) if (other != anchor && other.confidence >= .65f
    && !positionToken(other.text).isEmpty() && other.box.left > anchor.box.right
    && Math.abs(other.box.y()-anchor.box.y()) <= Math.max(h,Math.abs(other.box.x()-anchor.box.x())*.025))
   next = Math.min(next,other.box.left);
  for (CutSheet.Word w : words) {
   if (w.confidence < .65f || w.box.x() < anchor.box.x() || w.box.x() >= next
     || w.box.x()-anchor.box.x() > width/3) continue;
   int dy = w.box.y()-anchor.box.y();
   if (dy < h*.4 || dy > h*4) continue;
   Matcher m=PIECE.matcher(clean(w.text));
   String text=m.matches()?m.group(1):clean(w.text).replaceFirst("[*'’′°º]$","");
   if (!LENGTH.matcher(text).matches()) continue;
   try { if (ShopDimensions.tenths(text,"Kesim") != length) continue; }
   catch (IllegalArgumentException invalid) { continue; }
   if (measure != null && (Math.abs(measure.box.x()-w.box.x())>Math.max(h,measure.box.height()*2)
       || Math.abs(measure.box.y()-w.box.y())>h)) return null;
   if (measure==null || w.confidence>measure.confidence) measure = w;
  }
  if (measure == null) return null;
  int[] exact={anchor.box.top*1000/height,anchor.box.left*1000/width,anchor.box.bottom*1000/height,anchor.box.right*1000/width};
  String actualCode="";
  int lastY=-1;
  for (LogikalHeaders.Header header:LogikalHeaders.read(words,height))
   if (header.y<exact[0] && header.y>lastY) {lastY=header.y;actualCode=header.code;}
  int lastMaker=-1;
  for (CutSheet.Word w:words) if (ProfileScanDetails.key(w.text).startsWith("ASAS") && w.box.y()<anchor.box.y())
   lastMaker=Math.max(lastMaker,w.box.top*1000/height);
  if (lastMaker>lastY+8) actualCode="";
  return new Piece(length,barQuantity(words,measure,anchor,width),positionToken(anchor.text),actualCode,false,exact,
    endAngle(words,measure,anchor,width,true),endAngle(words,measure,anchor,width,false));
 }

 /** Locate an existing read row by actual position and length, never a guessed AI box. */
 static List<Piece> locateByPrintedLength(List<CutSheet.Word> words,int width,int height,int length,String position,String code) {
  List<Piece> result=new ArrayList<>();
  if (position.isEmpty()) return result;
  for (CutSheet.Word w:words) {
   if (w.confidence<.65f || !positionToken(w.text).equals(position)) continue;
   int[] b={w.box.top*1000/height,w.box.left*1000/width,w.box.bottom*1000/height,w.box.right*1000/width};
   Piece p=focusedPiece(words,width,height,length,position,code,b);
   if (p!=null && (code.isEmpty() || LogikalHeaders.sameCode(code,p.code)) && result.stream().noneMatch(q->sameLocation(q.positionBox,p.positionBox))) result.add(p);
  }
  return result;
 }

 /** Code recovery is independent of occurrence count and AI coordinates.
  * When repeated cuts all belong to the same printed header, their code is
  * invariant. Never pick a group solely because its position numbers match. */
 static String recoverProfileCode(List<Piece> pieces,int length,String position,int groupTop,int groupBottom,List<LogikalHeaders.Header> headers) {
  if(position.isEmpty() || length<=0) return "";
  String group="";
  if(groupTop>=0 && groupBottom>groupTop && groupBottom<=1000) {
   group=LogikalHeaders.near(headers,groupTop);
   if(!group.isEmpty() && !LogikalHeaders.intervening(headers,groupTop,groupBottom-5).isEmpty())group="";
  }
  String consensus="";boolean found=false,conflict=false;
  for(Piece p:pieces) {
   if(p.length!=length || !position.equals(p.position))continue;
   if(!group.isEmpty() && (p.positionBox==null || p.positionBox[0]<groupTop-10 || p.positionBox[2]>groupBottom+10))continue;
   if(p.continuation || p.code.isEmpty())return "";
   if(!group.isEmpty() && !LogikalHeaders.sameCode(group,p.code))return "";
   if(found && !LogikalHeaders.sameCode(consensus,p.code))conflict=true;
   consensus=p.code;found=true;
  }
  return found && !conflict?consensus:"";
 }

 /** Isolated endpoint crops, in source pixels. They exclude the length/reference
  * line and stop before the next physical segment or following bar. */
 static final class EndRegion {
  final CutSheet.Bounds angle, outline;
  EndRegion(CutSheet.Bounds angle,CutSheet.Bounds outline) {this.angle=angle;this.outline=outline;}
 }
 static EndRegion endpointRegion(List<CutSheet.Word> words,int width,int height,Piece p,boolean left) {
  if (p.positionBox==null) return null;
  CutSheet.Word anchor=null,measure=null;
  int footer=footerTop(words,height);
  for (CutSheet.Word w:words) {
   if (w.confidence<.55f || !positionToken(w.text).equals(p.position) || w.box.bottom>=footer) continue;
   int[] q={w.box.top*1000/height,w.box.left*1000/width,w.box.bottom*1000/height,w.box.right*1000/width};
   if (sameLocation(p.positionBox,q)) {
    if (anchor!=null && Math.abs(anchor.box.y()-w.box.y())>Math.max(2,w.box.height())) return null;
    if (anchor==null || w.confidence>anchor.confidence) anchor=w;
   }
  }
  if (anchor==null) return null;
  int h=Math.max(3,anchor.box.height());
  int next=width,nextBar=footer;
  CutSheet.Word neighbor=null;
  for (CutSheet.Word w:words) {
   if (w==anchor || w.confidence<.55f || positionToken(w.text).isEmpty()) continue;
   int dx=w.box.x()-anchor.box.x(),dy=w.box.y()-anchor.box.y();
   if (dx>h*2 && Math.abs(dy)<=h+Math.abs(dx)*.045 && w.box.left<next) {next=w.box.left;neighbor=w;}
   if (dy>h*2 && Math.abs(dx)<h*3) nextBar=Math.min(nextBar,w.box.top);
  }
  for (CutSheet.Word w:words) {
   if (w.confidence<.55f || w.box.x()<=anchor.box.x() || w.box.x()>=next || w.box.bottom>=footer) continue;
   if (w.box.x()-anchor.box.x()>width/3 || w.box.y()-anchor.box.y()<h*.35 || w.box.y()-anchor.box.y()>h*4) continue;
   Matcher m=PIECE.matcher(clean(w.text));
   String number=m.matches()?m.group(1):clean(w.text).replaceFirst("[*'’′°º]$","");
   if (!LENGTH.matcher(number).matches()) continue;
   try {if (ShopDimensions.tenths(number,"Kesim")!=p.length) continue;}catch(IllegalArgumentException bad){continue;}
   if (measure!=null && Math.abs(measure.box.x()-w.box.x())>h*2) return null;
   if (measure==null || w.confidence>measure.confidence) measure=w;
  }
  if (measure==null) return null;
  h=Math.max(h,measure.box.height());
  // Position text is near the left end; the measure is printed at the middle.
  // When a second segment is present, its label gives an independent upper bound.
  int edgeLeft=Math.max(0,anchor.box.left-h);
  int estimatedRight=2*measure.box.x()-edgeLeft;
  int edgeRight=neighbor==null?Math.min(width-1,estimatedRight):Math.min(next-h,estimatedRight+h*2);
  if (edgeRight-edgeLeft<h*5 || edgeRight<measure.box.right) return null;
  int x=left?edgeLeft:edgeRight;
  double slope=neighbor==null?0:Math.max(-.06,Math.min(.06,(double)(neighbor.box.y()-anchor.box.y())/(neighbor.box.x()-anchor.box.x())));
  int endY=measure.box.y()+(int)Math.round(slope*(x-measure.box.x()));
  int x1=left?Math.max(0,x-h):Math.max(measure.box.right,edgeRight-h*6);
  int x2=left?Math.min(measure.box.left,anchor.box.right+h*2):Math.min(next-h/3,edgeRight+h*2);
  int y1=Math.max(0,endY+Math.max(1,h/2)),y2=Math.min(nextBar,Math.min(footer,endY+h*4));
  if (x2-x1<3 || y2-y1<3) return null;
  int ox1=Math.max(0,x-h*3),ox2=Math.min(width,x+h*3);
  int oy1=Math.max(0,endY-h*2),oy2=Math.min(footer,endY+h*2);
  return new EndRegion(new CutSheet.Bounds(x1,y1,x2,y2),new CutSheet.Bounds(ox1,oy1,ox2,oy2));
 }
 /** Positive evidence of a square end: two parallel arms extending inward
  * from the same vertical stroke. Never use a profile-code default. A diagonal,
  * text glyph, missing line, or potentially printed angle is not sufficient. */
 static boolean squareEnd(CutTableGrid.Pixels pixels,int width,int height,EndRegion end,boolean left) {
  CutSheet.Bounds b=end.outline,a=end.angle;
  int x0=Math.max(1,b.left),x1=Math.min(width-2,b.right),y0=Math.max(1,b.top),y1=Math.min(height-2,b.bottom);
  int arm=Math.max(5,Math.min(12,(x1-x0)/3));
  if (x1-x0<8 || y1-y0<5) return false;
  int startX=Math.max(0,x0-arm-2),stopX=Math.min(width,x1+arm+2);
  int startY=Math.max(0,y0-2),stopY=Math.min(height,y1+3);
  boolean[][] dark=new boolean[stopY-startY][stopX-startX];int[] line=new int[width];
  for(int y=startY;y<stopY;y++){pixels.readRow(y,line);for(int x=startX;x<stopX;x++)dark[y-startY][x-startX]=(line[x]&255)<180;}
  int dir=left?1:-1;
  for(int x=x0+1;x<x1-1;x++) for(int top=y0;top<y1-4;top++) for(int bottom=top+4;bottom<=Math.min(y1,top+14);bottom++) {
   if (x+dir*arm<startX || x+dir*arm>=stopX) continue;
   if (vertical(dark,x-startX,top-startY,bottom-startY)<.85) continue;
   int upper=0,lower=0;
   for(int i=1;i<=arm;i++){
    int xx=x+dir*i-startX;
    if(dark[top-startY][xx]||dark[top-startY-1][xx]||dark[top-startY+1][xx])upper++;
    if(dark[bottom-startY][xx]||dark[bottom-startY-1][xx]||dark[bottom-startY+1][xx])lower++;
   }
   if(upper<arm*.85||lower<arm*.85)continue;
   // A printed label below the outline must be read, not replaced by 90°.
   int labelTop=Math.max(bottom+2,a.top),labelBottom=Math.min(a.bottom,height);
   int count=0,area=0;
   for(int y=labelTop;y<labelBottom;y++){pixels.readRow(y,line);for(int xx=a.left;xx<a.right;xx++){area++;if((line[xx]&255)<180)count++;}}
   if(area>0 && count>area*.055)continue;
   return true;
  }
  return false;
 }
 private static double vertical(boolean[][] dark,int x,int top,int bottom) {
  int count=0;for(int y=top;y<=bottom;y++)if(dark[y][x])count++;
  return (double)count/(bottom-top+1);
 }

 /** A micro-crop is only allowed to supply a unique printed value. */
 static String angleFromCrop(List<CutSheet.Word> words) {
  String found="";
  for (CutSheet.Word word:words) {
   if (word.confidence<.45f) continue;
   String value=angleToken(word.text);
   if (value.isEmpty()) continue;
   if (!found.isEmpty() && !found.equals(value)) return "";
   found=value;
  }
  // MLKit may split "(" "0" "°)" into separate elements; combine only
  // on one line and only when the combined token is itself valid.
  if (found.isEmpty() && words.size()<=4 && !words.isEmpty()) {
   List<CutSheet.Word> ordered=new ArrayList<>(words);
   ordered.sort(Comparator.comparingInt(w->w.box.left));
   StringBuilder joined=new StringBuilder();
   for (CutSheet.Word w:ordered) {
    if (w.confidence<.45f || !sameLine(w,ordered.get(0))) return "";
    joined.append(w.text);
   }
   found=angleToken(joined.toString());
  }
  return found;
 }

 /** Stitch the overlapping OCR tiles in original image coordinates. */
 static List<CutSheet.Word> stitch(List<CutSheet.Word> base, List<CutSheet.Word> extra) {
  List<CutSheet.Word> result=new ArrayList<>(base);
  for (CutSheet.Word word:extra) {
   boolean duplicate=false;
   for (int i=0;i<result.size();i++) {
    CutSheet.Word old=result.get(i);
    String pos=positionToken(word.text), prior=positionToken(old.text);
    if (!clean(word.text).equals(clean(old.text)) && (pos.isEmpty() || !pos.equals(prior))) continue;
    int ix=Math.min(word.box.right,old.box.right)-Math.max(word.box.left,old.box.left);
    int iy=Math.min(word.box.bottom,old.box.bottom)-Math.max(word.box.top,old.box.top);
    if (ix<=0 || iy<=0) continue;
    long smaller=Math.min((long)(word.box.right-word.box.left)*word.box.height(),
      (long)(old.box.right-old.box.left)*old.box.height());
    if ((long)ix*iy*2<smaller) continue;
    if (word.confidence>old.confidence) result.set(i,word);
    duplicate=true; break;
   }
   if (!duplicate) result.add(word);
  }
  return result;
 }

 static boolean missingAngles(Report report) {
  return report.pieces.stream().anyMatch(p -> p.quantity <= 0 || p.leftAngle.isEmpty() || p.rightAngle.isEmpty() || p.code.isEmpty() && !p.continuation);
 }

 static Report supplementAngles(Report baseline, Report retry) {
  if (baseline.pieces.isEmpty()) return retry;
  List<Piece> pieces = new ArrayList<>();
  for (Piece p : baseline.pieces) {
   Piece q = matchingPiece(retry.pieces,p.length,p.position,p.code,p.positionBox);
   String left = p.leftAngle, right = p.rightAngle;
   int quantity = p.quantity;
   String code = p.code;
   if (q != null) {
    if (left.isEmpty()) left = q.leftAngle;
    if (right.isEmpty()) right = q.rightAngle;
    if (quantity <= 0) quantity = q.quantity;
    if (code.isEmpty() && !q.code.isEmpty()) code = q.code;
   }
   pieces.add(new Piece(p.length,quantity,p.position,code,p.continuation && code.isEmpty(),p.positionBox,left,right));
  }
  return new Report(baseline.document,pieces);
 }

 static Report read(List<CutSheet.Word> input, int width, int height) {
  Document doc = document(input);
  List<Piece> result = new ArrayList<>();
  if (!doc.logikal || width <= 0 || height <= 0) return new Report(doc, result);
  List<CutSheet.Word> words = new ArrayList<>(input);
  words.sort(Comparator.comparingInt((CutSheet.Word w) -> w.box.y()).thenComparingInt(w -> w.box.x()));
  List<LogikalHeaders.Header> headers = LogikalHeaders.read(words, height);
  LogikalHeaders.Header lastHeader=null;
  for (LogikalHeaders.Header header:headers) if (lastHeader==null || header.y>lastHeader.y) lastHeader=header;
  int finalMaker=-1;
  for (CutSheet.Word word:words) if (ProfileScanDetails.key(word.text).startsWith("ASAS"))
   finalMaker=Math.max(finalMaker,word.box.top*1000/height);
  if (lastHeader!=null && finalMaker<=lastHeader.y+8)
   doc.lastHeaderCode=lastHeader.code;
  int footer=footerTop(words,height);
  Set<CutSheet.Word> usedPositions = new HashSet<>();
  for (CutSheet.Word word : words) {
   if (word.confidence < .65f || word.box.bottom>=footer) continue;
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
   if (piece.group(1).length()<3 && (token.contains("°") || token.contains("º"))) continue;
   int length;
   try { length = ShopDimensions.tenths(piece.group(1), "Kesim"); }
   catch (IllegalArgumentException invalid) { continue; }
   if (length <= 0) continue;
   // A length with a piece index AND a separately printed position above it.
   // Do not treat an isolated leftover or angle as a cut.
   CutSheet.Word position = null;
   int h = Math.max(4, word.box.height());
   for (CutSheet.Word candidate : words) {
    if (usedPositions.contains(candidate) || candidate.box.bottom>=footer || candidate.confidence < .65f
      || positionToken(candidate.text).isEmpty()) continue;
    int dy = word.box.y() - candidate.box.y();
    if (dy < h * .55 || dy > h * 4 || candidate.box.x() > word.box.x() + h) continue;
    if (word.box.x() - candidate.box.x() > width / 3) continue;
    if (position == null || candidate.box.x() > position.box.x()) position = candidate;
   }
   if (position == null) continue;
   usedPositions.add(position);
   int quantity = barQuantity(words,word,position,width);
   int y = position.box.y() * 1000 / height;
   LogikalHeaders.Header last = null;
   for (LogikalHeaders.Header header : headers) if (header.y < y
    && (last == null || header.y > last.y)) last = header;
   // If a later ASAŞ heading is present but its code is not legible, do not carry a prior code.
   int lastMaker = -1;
   for (CutSheet.Word candidate : words) if (ProfileScanDetails.key(candidate.text).startsWith("ASAS")
    && candidate.box.y() < position.box.y()) lastMaker = Math.max(lastMaker,candidate.box.top * 1000 / height);
   String code = last != null && lastMaker <= last.y + 8 ? last.code : "";
   boolean continuation = code.isEmpty() && lastMaker < 0 && doc.page > 1;
   int[] box = {position.box.top * 1000 / height, position.box.left * 1000 / width,
    position.box.bottom * 1000 / height, position.box.right * 1000 / width};
   result.add(new Piece(length, quantity, positionToken(position.text), code, continuation, box,
    endAngle(words, word, position, width, true), endAngle(words, word, position, width, false)));
  }
  return new Report(doc, result);
 }
}
