package com.profilkesim.pro;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class DrawingRegionsTest {
 @Test public void separatesSeveralPositionsAndKeepsConnectedBaysTogether() {
  int width = 590, height = 570;
  int[][] image = new int[height][width];
  for (int[] row : image) Arrays.fill(row, 0xffeeeeee);
  for (int x = 0; x < width; x += 21) line(image, x, 0, x, height - 1, 0xffbfbfbf);
  for (int y = 0; y < height; y += 21) line(image, 0, y, width - 1, y, 0xffbfbfbf);
  outline(image, 52, 72, 165, 227);
  // The middle position has interrupted rails.
  line(image, 287, 79, 384, 79, 0xff242424);
  line(image, 425, 79, 505, 79, 0xff242424);
  line(image, 287, 219, 384, 219, 0xff242424);
  line(image, 425, 219, 505, 219, 0xff242424);
  line(image, 287, 79, 287, 219, 0xff242424);
  line(image, 505, 79, 505, 219, 0xff242424);
  outline(image, 69, 340, 506, 507);
  line(image, 251, 340, 251, 507, 0xff242424);
  line(image, 407, 340, 407, 507, 0xff242424);
  List<DrawingRegions.Region> regions = DrawingRegions.find(
   (y, row) -> System.arraycopy(image[y], 0, row, 0, width), width, height);
  assertEquals(3, regions.size());
  assertTrue(regions.get(0).left < 80);
  assertTrue(regions.get(1).left > 250);
  assertTrue(regions.get(2).width() > 400);
  assertEquals(2, regions.get(2).divisions.size());
 }

 @Test public void ruledPaperAndSidewaysHandwrittenRowsDoNotBecomePositions() {
  int width=340,height=300;
  int[][] photo=new int[height][width];
  for (int[] row:photo) Arrays.fill(row,0xffe7e1df);
  for (int x=0;x<width;x+=17) line(photo,x,0,x,height-1,0xffb8b2b0);
  for (int y=0;y<height;y+=17) line(photo,0,y,width-1,y,0xffb8b2b0);
  for (int i=0;i<5;i++) {
   int x=40+i*49;
   for (int digit=0;digit<5;digit++) {
    int y=43+digit*12;
    line(photo,x+(digit%2)*2,y,x+6,y,0xff453958);
    line(photo,x+4,y,x+4,y+6,0xff453958);
   }
  }
  assertTrue(DrawingRegions.find((y,row)->System.arraycopy(photo[y],0,row,0,width),width,height).isEmpty());
  assertEquals(5,LooseCutLengths.read("224,5 mm\n284.4 mm\n156 mm\n243 mm\n652,3 mm").size());
 }

 @Test public void retainsTruncatedPositionAtRightEdge() {
  int width = 590, height = 570;
  int[][] image = new int[height][width];
  for (int[] row : image) Arrays.fill(row, 0xffeeeeee);
  outline(image, 52, 72, 165, 227);
  line(image, 564, 79, width - 1, 79, 0xff242424);
  line(image, 564, 79, 564, 219, 0xff242424);
  line(image, 564, 219, width - 1, 219, 0xff242424);
  List<DrawingRegions.Region> regions = DrawingRegions.find(
   (y, row) -> System.arraycopy(image[y], 0, row, 0, width), width, height);
  assertEquals(2, regions.size());
  assertFalse(regions.get(0).clipped);
  assertTrue(regions.get(1).clipped);
 }

 @Test public void reversedGeminiPositionsKeepOrderAndRequireVerificationOfMismatchedWidth() {
  CutSheet.Bounds first = new CutSheet.Bounds(10, 10, 400, 400);
  CutSheet.Bounds second = new CutSheet.Bounds(600, 10, 995, 400);
  DrawingDimensions.Position localOne = new DrawingDimensions.Position("P1", new DrawingDimensions(12400, 14800), first, false);
  DrawingDimensions.Position localTwo = new DrawingDimensions.Position("P2", new DrawingDimensions(16600, 17250), second, false);
  DrawingDimensions.Position cloudOne = new DrawingDimensions.Position("P1", new DrawingDimensions(12900, 14800), first, false);
  List<DrawingDimensions.Position> result = DrawingBatch.reconcile(Arrays.asList(localOne, localTwo),
   Arrays.asList(localTwo, cloudOne));
  assertEquals(2, result.size());
  assertEquals("P1", result.get(0).label);
  assertEquals(-1, result.get(0).drawing.width);
  assertTrue(result.get(0).drawing.sourceText.contains("ML Kit 1240 mm · Gemini 1290 mm"));
  assertEquals(17250, result.get(1).drawing.height);
  assertFalse(result.get(1).drawing.sourceText.contains("Ölçü farkı"));
 }

 private static void outline(int[][] image, int l, int t, int r, int b) {
  line(image, l, t, r, t, 0xff242424);
  line(image, l, b, r, b, 0xff242424);
  line(image, l, t, l, b, 0xff242424);
  line(image, r, t, r, b, 0xff242424);
 }

 private static void line(int[][] image, int l, int t, int r, int b, int color) {
  for (int y = t; y <= b; y++) for (int x = l; x <= r; x++) image[y][x] = color;
 }
}
