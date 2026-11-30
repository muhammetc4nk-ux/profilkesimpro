package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class TemaDrawingTemplate {
 static final int SCALE = 1000000;

 final int columns;
 final int rows;
 final int width;
 final int height;
 private final int sashMask;

 private TemaDrawingTemplate(int columns, int rows, int sashMask) {
  this.columns = columns;
  this.rows = rows;
  this.sashMask = sashMask;
  width = columns * 600;
  height = rows * 700;
 }

 static List<TemaDrawingTemplate> suggestions() {
  List<TemaDrawingTemplate> templates = new ArrayList<>(100);
  for (int rows = 1; rows <= 3; rows++) {
   for (int columns = 1; columns <= 5; columns++) {
    int count = Math.min(10, 1 << (columns * rows));
    for (int variant = 0; variant < count; variant++) {
     int all = (1 << (columns * rows)) - 1;
     // Alternate sparse sash layouts with mostly opening layouts.
     int mask = variant % 2 == 0 ? variant / 2 : all ^ (variant / 2);
     templates.add(new TemaDrawingTemplate(columns, rows, mask));
     if (templates.size() == 100) return templates;
    }
   }
  }
  return templates;
 }

 boolean hasSash(int cell) {
  return (sashMask & (1 << cell)) != 0;
 }

 String label() {
  int sashes = Integer.bitCount(sashMask);
  return columns + " sütun × " + rows + " sıra\n"
   + sashes + " açılır kanat · " + (columns * rows - sashes) + " sabit";
 }

 JSONObject editorDrawing(int[] profiles) throws JSONException {
  JSONArray xs = new JSONArray(), ys = new JSONArray(), openings = new JSONArray();
  for (int x = 1; x < columns; x++) xs.put(SCALE * x / columns);
  for (int y = 1; y < rows; y++) ys.put(SCALE * y / rows);
  for (int cell = 0; cell < columns * rows; cell++) {
   if (hasSash(cell)) openings.put(cell + 1);
  }
  JSONArray picks = new JSONArray();
  for (int i = 0; i < 3; i++) picks.put(profiles[i]);
  return new JSONObject().put("coordinateScale", SCALE).put("frame", true)
   .put("width", Integer.toString(width)).put("height", Integer.toString(height))
   .put("xs", xs).put("ys", ys).put("openings", openings).put("left", new JSONArray())
   .put("empty", new JSONArray()).put("lines", new JSONArray())
   .put("profiles", new JSONObject()).put("picks", picks);
 }
}
