package com.profilkesim.pro;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;

public final class PaintCellInkTest {
 @Test public void palePrintedZeroIsNotAnEmptyCell() {
  int[][] image=new int[120][160];
  for(int[] row:image)Arrays.fill(row,205);
  assertFalse(PaintCellInk.zero(image));
  oval(image,80,60);
  assertTrue(PaintCellInk.zero(image));
  // A tiny peripheral dust mark is not a digit.
  image[100][145]=170;
  assertTrue(PaintCellInk.zero(image));
 }
 @Test public void eightAndAnAdjacentDigitAreNotZero(){
  int[][] image=new int[120][160];
  for(int[] row:image)Arrays.fill(row,205);
  oval(image,70,60);
  for(int x=62;x<=78;x++)image[60][x]=165;
  assertFalse(PaintCellInk.zero(image));
  for(int[] row:image)Arrays.fill(row,205);
  oval(image,70,60);
  for(int y=48;y<=72;y++)for(int x=91;x<=95;x++)image[y][x]=165;
  assertFalse(PaintCellInk.zero(image));
 }
 private static void oval(int[][] a,int cx,int cy){
  for(int y=cy-16;y<=cy+16;y++)for(int x=cx-10;x<=cx+10;x++){
   double o=Math.pow((x-cx)/10.0,2)+Math.pow((y-cy)/16.0,2);
   double i=Math.pow((x-cx)/6.0,2)+Math.pow((y-cy)/11.0,2);
   if(o<=1&&i>=1)a[y][x]=165;
  }
 }
}
