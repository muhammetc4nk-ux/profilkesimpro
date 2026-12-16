package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Ordered and cancellable source queue; cancellation is visible across UI and worker threads. */
final class GeminiBatchQueue<T> {
 private final List<T> sources;
 private int index;
 private volatile boolean stopped;

 GeminiBatchQueue(List<T> sources) { this.sources = unique(sources); }

 static <T> List<T> unique(List<T> selected) {
  LinkedHashSet<T> values = new LinkedHashSet<>();
  for (T source : selected) if (source != null) values.add(source);
  return new ArrayList<>(values);
 }

 T poll() {
  if (stopped || index >= sources.size()) return null;
  return sources.get(index++);
 }
 boolean stopped() { return stopped; }
 void stop() { stopped = true; }
}
