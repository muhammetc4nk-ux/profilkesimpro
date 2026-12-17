package com.profilkesim.pro;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;
public class ManualCutInputTest {
 @Test public void pastesMultipleCutsAndDefaultsToZero() {
  List<ManualCutInput.Cut> cuts=ManualCutInput.parse("1200 x 4\n850,5\t2;1000 × 1 45 -30\n750");
  assertEquals(4,cuts.size());
  assertEquals(12000,cuts.get(0).length);assertEquals(4,cuts.get(0).quantity);
  assertEquals("0",cuts.get(0).left);assertEquals("0",cuts.get(0).right);
  assertEquals(8505,cuts.get(1).length);assertEquals(2,cuts.get(1).quantity);
  assertEquals("45",cuts.get(2).left);assertEquals("-30",cuts.get(2).right);
  assertEquals(1,cuts.get(3).quantity);
 }
 @Test(expected=IllegalArgumentException.class) public void rejectsInvalidAngle(){ManualCutInput.parse("1000 x 2 91 0");}
 @Test(expected=IllegalArgumentException.class) public void rejectsZeroQuantity(){ManualCutInput.parse("1000 x 0");}
 @Test(expected=IllegalArgumentException.class) public void rejectsExcessPieces(){ManualCutInput.parse("1000 x 1000;1000 x 1000;1000 x 1000;1000 x 1");}
}
