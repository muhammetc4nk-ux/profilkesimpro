package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.List;

/** Match page-wide Gemini results to detected regions without assigning dimensions by array order. */
final class DrawingBatch {
 private DrawingBatch() {}

 static List<DrawingDimensions.Position> reconcile(List<DrawingDimensions.Position> local,
                                                    List<DrawingDimensions.Position> remote) {
  List<DrawingDimensions.Position> merged = new ArrayList<>(local.size() + remote.size());
  boolean[] used = new boolean[remote.size()];
  for (DrawingDimensions.Position position : local) {
   int match = -1, best = 0;
   for (int i = 0; i < remote.size(); i++) {
    if (used[i]) continue;
    DrawingDimensions.Position candidate = remote.get(i);
    int score = overlap(position.bounds, candidate.bounds);
    boolean sameLabel = !position.label.isEmpty() && position.label.equalsIgnoreCase(candidate.label);
    if (!sameLabel && !candidate.label.isEmpty() && local.stream().anyMatch(other ->
     other != position && other.label.equalsIgnoreCase(candidate.label))) continue;
    if (sameLabel && (score >= 15 || position.bounds == null || candidate.bounds == null)) score += 100;
    if (score >= 46 && score > best) { best = score; match = i; }
   }
   if (match < 0) { merged.add(position); continue; }
   used[match] = true;
   DrawingDimensions.Position info = remote.get(match);
   merged.add(new DrawingDimensions.Position(position.label.isEmpty() ? info.label : position.label,
    position.clipped ? position.drawing : withReadingComparison(
     position.drawing.enrichPosition(info.drawing), position.drawing, info.drawing),
    position.bounds, position.clipped || info.clipped, position.crossedOut || info.crossedOut));
  }
  for (int i = 0; i < remote.size(); i++) {
   DrawingDimensions.Position item = remote.get(i);
   if (used[i] || !local.isEmpty() && item.bounds == null && item.label.isEmpty()) continue;
   // A named unlocated result could describe an already detected but unread label. Keep it
   // reviewable; the user can deselect that row before saving.
   merged.add(item);
  }
  return merged;
 }

 static DrawingDimensions withReadingComparison(DrawingDimensions result, DrawingDimensions local, DrawingDimensions cloud) {
  if (result == null || local == null || cloud == null) return result;
  List<String> differences = new ArrayList<>();
  DrawingDimensions.ReadingDifference width = compare(differences, "Dış en", local.width, cloud.width);
  DrawingDimensions.ReadingDifference height = compare(differences, "Dış boy", local.height, cloud.height);
  if (differences.isEmpty()) return result;
  String note = "Ölçü farkı · Fotoğraftan doğrulayın\n" + String.join("\n", differences);
  if (!result.sourceText.isEmpty()) note += "\n\n" + result.sourceText;
  return result.withSource(note, result.xRecords, result.yRecords)
   .withDifferences(width == null ? result.widthDifference : width, height == null ? result.heightDifference : height);
 }

 private static DrawingDimensions.ReadingDifference compare(List<String> differences, String label, int local, int cloud) {
  if (local <= 0 || cloud <= 0 || local == cloud) return null;
  differences.add(label + " · ML Kit " + ShopDimensions.mm(local) + " mm · Gemini " + ShopDimensions.mm(cloud) + " mm");
  return new DrawingDimensions.ReadingDifference(local, cloud);
 }

 private static int overlap(CutSheet.Bounds a, CutSheet.Bounds b) {
  if (a == null || b == null) return 0;
  int width = Math.max(0, Math.min(a.right, b.right) - Math.max(a.left, b.left));
  int height = Math.max(0, Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top));
  int intersection = width * height;
  int areaA = (a.right - a.left) * a.height(), areaB = (b.right - b.left) * b.height();
  int smaller = Math.min(areaA, areaB), larger = Math.max(areaA, areaB);
  if (smaller <= 0 || larger > 3 * smaller) return 0;
  int union = larger + smaller - intersection;
  // Crop margins differ, but a marginal corner overlap alone is never a match.
  return (70 * intersection / union) + (30 * intersection / smaller);
 }
}
