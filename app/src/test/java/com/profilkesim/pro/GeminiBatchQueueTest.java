package com.profilkesim.pro;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public final class GeminiBatchQueueTest {
 @Test public void mergesClipDataAndSingleUriWithoutDuplicates() {
  assertEquals(Arrays.asList("first","second","third"), GeminiBatchQueue.unique(
   Arrays.asList("first","second","third","first",null,"second")));
 }
 @Test public void preservesSelectionOrderAndFinishes() {
  GeminiBatchQueue<String> queue = new GeminiBatchQueue<>(Arrays.asList("page3","page1","page2"));
  assertEquals("page3",queue.poll());
  assertEquals("page1",queue.poll());
  assertEquals("page2",queue.poll());
  assertNull(queue.poll());
 }
 @Test public void stoppingKeepsRemainingSourcesUnprocessed() {
  GeminiBatchQueue<String> queue = new GeminiBatchQueue<>(Arrays.asList("one","two","three"));
  assertEquals("one",queue.poll());
  queue.stop();
  assertTrue(queue.stopped());
  assertNull(queue.poll());
 }
 @Test public void emptySelectionDoesNotStartScan() {
  GeminiBatchQueue<String> queue = new GeminiBatchQueue<>(Arrays.asList(null,null));
  assertNull(queue.poll());
 }
}
