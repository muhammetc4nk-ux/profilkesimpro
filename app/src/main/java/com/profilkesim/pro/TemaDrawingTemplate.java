package com.profilkesim.pro;

import java.util.Arrays;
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

 private TemaDrawingTemplate(int columns, int rows, int width, int height, int sashMask) {
  this.columns = columns;
  this.rows = rows;
  this.sashMask = sashMask;
  this.width = width;
  this.height = height;
 }

 static List<TemaDrawingTemplate> suggestions(TemaCatalog.Series series) {
  TemaDrawingTemplate single = new TemaDrawingTemplate(1, 1, 920, 1340, 1);
  TemaDrawingTemplate door = new TemaDrawingTemplate(2, 1, 1620, 2180, 2);
  TemaDrawingTemplate fanlight = new TemaDrawingTemplate(2, 2, 1810, 2150, 12);
  TemaDrawingTemplate wide = new TemaDrawingTemplate(3, 1, 2400, 1450, 5);
  if (series.pvc != null) return Arrays.asList(single, wide, fanlight, door);
  if (series == TemaCatalog.Series.C60 || series.insulated) {
   return Arrays.asList(door, new TemaDrawingTemplate(2, 1, 2080, 2360, 3), fanlight, single);
  }
  return Arrays.asList(single, door, fanlight, new TemaDrawingTemplate(4, 1, 2960, 2050, 10));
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
