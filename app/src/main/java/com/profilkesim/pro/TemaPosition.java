package com.profilkesim.pro;

import android.os.Bundle;
import android.os.Parcel;
import android.util.Base64;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class TemaPosition {
 final String id;
 String name;
 String source = "";
 Bundle drawing;
 List<TemaCutBatch.Line> cuts = Collections.emptyList();

 TemaPosition(String name) { this(java.util.UUID.randomUUID().toString(), name); }

 TemaPosition(String id, String name) {
  this.id = id;
  this.name = name;
 }

 JSONObject toJson() throws JSONException {
  JSONObject saved = new JSONObject().put("id", id).put("name", name).put("source", source);
  if (drawing != null) {
   Parcel parcel = Parcel.obtain();
   try {
    parcel.writeBundle(drawing);
    saved.put("drawing", Base64.encodeToString(parcel.marshall(), Base64.NO_WRAP));
   } finally {
    parcel.recycle();
   }
  }
  JSONArray lines = new JSONArray();
  for (TemaCutBatch.Line cut : cuts) {
   lines.put(new JSONArray().put(cut.key).put(cut.label).put(cut.length).put(cut.quantity).put(cut.ends));
  }
  return saved.put("cuts", lines);
 }

 JSONObject portable() throws JSONException {
  JSONObject result = toJson();
  result.remove("drawing");
  if (drawing == null) return result;
  JSONObject state = new JSONObject();
  Bundle values = drawing.getBundle("temaDraft");
  if (values != null) for (String key : new java.util.TreeSet<>(values.keySet())) state.put(key, values.getString(key, ""));
  return result.put("values", state).put("selection", ints(drawing.getIntArray("temaSelection")))
   .put("sashes", ints(drawing.getIntArray("temaSashes")));
 }

 String portableRevision() throws JSONException {
  return java.util.UUID.nameUUIDFromBytes(portable().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
 }

 static TemaPosition fromPortable(JSONObject saved, TemaCatalog.Series system) throws JSONException {
  String id = java.util.UUID.fromString(saved.getString("id")).toString();
  String name = saved.getString("name");
  if (name.trim().isEmpty() || name.length() > 64) throw new JSONException("Poz adı geçersiz.");
  JSONObject safe = new JSONObject().put("id", id).put("name", name).put("source", saved.optString("source"))
   .put("cuts", saved.getJSONArray("cuts"));
  TemaPosition restored = fromJson(safe, TemaPosition.class.getClassLoader());
  if (restored.cuts.size() > TemaCutBatch.MAX_PIECES) throw new JSONException("Kesim satırı sayısı çok yüksek.");
  for (TemaCutBatch.Line cut : restored.cuts)
   if (cut.key.isEmpty() || cut.length < 0 || cut.length > ShopDimensions.MAX_TENTHS
    || cut.quantity < 0 || cut.quantity > TemaCutBatch.MAX_PIECES) throw new JSONException("Kesim satırı geçersiz.");
  JSONObject fields = saved.optJSONObject("values");
  if (fields == null) return restored;
  if (fields.length() > 250) throw new JSONException("Çizim özellikleri çok uzun.");
  Bundle state = new Bundle();
  java.util.Iterator<String> keys = fields.keys();
  while (keys.hasNext()) {
   String key = keys.next();
   if (key.length() > 100 || !(fields.get(key) instanceof String) || fields.getString(key).length() > 250_000)
    throw new JSONException("Çizim özelliği geçersiz.");
   state.putString(key, fields.getString(key));
  }
  restored.drawing = new Bundle();
  restored.drawing.putBundle("temaDraft", state);
  int[] settings = ints(saved.optJSONArray("selection"), 12);
  if (settings.length >= 7) {
   settings[0] = system.ordinal();
   int[] limits = {0, TemaJoinery.Corner.values().length, TemaJoinery.Continuous.values().length,
    system.frames.length, system.mullions.length, system.sashes.length, TemaJoinery.Corner.values().length,
    system.beads.length, system.beads.length};
   for (int i = 1; i < Math.min(limits.length, settings.length); i++)
    if (settings[i] < 0 || settings[i] >= limits[i]) settings[i] = 0;
  }
  restored.drawing.putIntArray("temaSelection", settings);
  restored.drawing.putIntArray("temaSashes", ints(saved.optJSONArray("sashes"), 2000));
  return restored;
 }

 private static JSONArray ints(int[] values) {
  JSONArray result = new JSONArray();
  if (values != null) for (int value : values) result.put(value);
  return result;
 }

 private static int[] ints(JSONArray values, int limit) throws JSONException {
  if (values == null) return new int[0];
  if (values.length() > limit) throw new JSONException("Çizim seçenekleri çok uzun.");
  int[] result = new int[values.length()];
  for (int i = 0; i < result.length; i++) result[i] = values.getInt(i);
  return result;
 }

 static TemaPosition fromJson(JSONObject saved, ClassLoader loader) throws JSONException {
  TemaPosition position = new TemaPosition(saved.getString("id"), saved.getString("name"));
  position.source = saved.optString("source");
  if (saved.has("drawing")) {
   byte[] bytes = Base64.decode(saved.getString("drawing"), Base64.DEFAULT);
   Parcel parcel = Parcel.obtain();
   try {
    parcel.unmarshall(bytes, 0, bytes.length);
    parcel.setDataPosition(0);
    position.drawing = parcel.readBundle(loader);
   } finally {
    parcel.recycle();
   }
  }
  JSONArray rows = saved.getJSONArray("cuts");
  List<TemaCutBatch.Line> cuts = new ArrayList<>(rows.length());
  for (int i = 0; i < rows.length(); i++) {
   JSONArray row = rows.getJSONArray(i);
   cuts.add(new TemaCutBatch.Line(row.getString(0), row.getString(1), row.getInt(2), row.getInt(3), row.getString(4)));
  }
  position.cuts = cuts;
  return position;
 }
}
