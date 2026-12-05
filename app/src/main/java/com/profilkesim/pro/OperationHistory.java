package com.profilkesim.pro;

import android.os.Bundle;
import android.os.Parcel;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Iterator;

final class OperationHistory {
 final String id;
 final String kind;
 final String folder;
 final long savedAt;
 private final String payload;
 private final JSONObject fields;

 private OperationHistory(String id, String kind, String folder, long savedAt, String payload, JSONObject fields) {
  this.id = id;
  this.kind = kind;
  this.folder = folder;
  this.savedAt = savedAt;
  this.payload = payload;
  this.fields = fields;
 }

 static OperationHistory create(String id, String kind, String folder, Bundle data) {
  try {
   return new OperationHistory(id, kind, folder.trim(), System.currentTimeMillis(), null, writeFields(data));
  } catch (JSONException error) {
   throw new IllegalArgumentException("İşlem verisi kaydedilemedi.", error);
  }
 }

 static OperationHistory read(String id, String stored) throws JSONException {
  if (stored.startsWith("{")) {
   JSONObject values = new JSONObject(stored);
   JSONObject fields = values.optJSONObject("fields");
   return new OperationHistory(id, values.getString("kind"), values.optString("folder"),
    values.getLong("savedAt"), fields == null ? values.getString("payload") : null, fields);
  }
  String[] legacy = stored.split("\\|", 3);
  if (legacy.length != 3) throw new IllegalArgumentException("Invalid operation history");
  OperationHistory entry = new OperationHistory(id, legacy[0], "", Long.parseLong(legacy[1]), legacy[2], null);
  if ("Optimizasyon".equals(entry.kind)) {
   try {
    String profile = entry.data().getString("f0", "").trim();
    if (!profile.isEmpty()) return entry.withFolder(profile);
   } catch (RuntimeException ignored) {
    // Keep the old entry visible even when its stored profile cannot be read.
   }
  }
  return entry;
 }

 OperationHistory withFolder(String name) {
  return new OperationHistory(id, kind, name.trim(), savedAt, payload, fields);
 }

 String folderName() { return folder.isEmpty() ? kind : folder; }

 String encode() {
  try {
   return new JSONObject().put("kind", kind).put("folder", folder)
    .put("savedAt", savedAt).put("fields", fields == null ? writeFields(data()) : fields).toString();
  } catch (JSONException error) {
   throw new IllegalArgumentException("İşlem kaydı hazırlanamadı.", error);
  }
 }

 Bundle data() {
  if (fields != null) {
   try {
    return readFields(fields);
   } catch (JSONException error) {
    throw new IllegalArgumentException("İşlem kaydı okunamadı.", error);
   }
  }
  Parcel parcel = Parcel.obtain();
  try {
   byte[] bytes = Base64.decode(payload, Base64.DEFAULT);
   parcel.unmarshall(bytes, 0, bytes.length);
   parcel.setDataPosition(0);
   Bundle data = parcel.readBundle(OperationHistory.class.getClassLoader());
   if (data == null) throw new IllegalArgumentException("Missing operation data");
   return data;
  } finally {
   parcel.recycle();
  }
 }

 private static JSONObject writeFields(Bundle data) throws JSONException {
  JSONObject object = new JSONObject();
  for (String key : data.keySet()) {
   Object value = data.get(key);
   if (value == null) object.put(key, JSONObject.NULL);
   else if (value instanceof String || value instanceof Integer || value instanceof Boolean) object.put(key, value);
   else if (value instanceof Long) object.put(key, tagged("long", value));
   else if (value instanceof Bundle) object.put(key, tagged("bundle", writeFields((Bundle) value)));
   else if (value instanceof int[]) {
    JSONArray array = new JSONArray();
    for (int item : (int[]) value) array.put(item);
    object.put(key, tagged("ints", array));
   } else if (value instanceof String[]) {
    JSONArray array = new JSONArray();
    for (String item : (String[]) value) array.put(item == null ? JSONObject.NULL : item);
    object.put(key, tagged("strings", array));
   } else if (value instanceof ArrayList<?>) {
    JSONArray array = new JSONArray();
    for (Object item : (ArrayList<?>) value) {
     if (!(item instanceof Bundle)) throw new JSONException("Unsupported history list value");
     array.put(writeFields((Bundle) item));
    }
    object.put(key, tagged("bundles", array));
   } else throw new JSONException("Unsupported history field");
  }
  return object;
 }

 private static JSONObject tagged(String type, Object value) throws JSONException {
  return new JSONObject().put("type", type).put("value", value);
 }

 private static Bundle readFields(JSONObject object) throws JSONException {
  Bundle result = new Bundle();
  for (Iterator<String> keys = object.keys(); keys.hasNext();) {
   String key = keys.next();
   Object value = object.get(key);
   if (value == JSONObject.NULL) result.putString(key, null);
   else if (value instanceof String) result.putString(key, (String) value);
   else if (value instanceof Integer) result.putInt(key, (Integer) value);
   else if (value instanceof Boolean) result.putBoolean(key, (Boolean) value);
   else if (value instanceof JSONObject) readTagged(result, key, (JSONObject) value);
   else throw new JSONException("Unsupported history field");
  }
  return result;
 }

 private static void readTagged(Bundle result, String key, JSONObject value) throws JSONException {
  switch (value.getString("type")) {
   case "long":
    result.putLong(key, value.getLong("value"));
    return;
   case "bundle":
    result.putBundle(key, readFields(value.getJSONObject("value")));
    return;
   default:
    break;
  }
  JSONArray array = value.getJSONArray("value");
  switch (value.getString("type")) {
   case "ints":
    int[] ints = new int[array.length()];
    for (int i = 0; i < ints.length; i++) ints[i] = array.getInt(i);
    result.putIntArray(key, ints);
    break;
   case "strings":
    String[] strings = new String[array.length()];
    for (int i = 0; i < strings.length; i++) strings[i] = array.isNull(i) ? null : array.getString(i);
    result.putStringArray(key, strings);
    break;
   case "bundles":
    ArrayList<Bundle> bundles = new ArrayList<>();
    for (int i = 0; i < array.length(); i++) bundles.add(readFields(array.getJSONObject(i)));
    result.putParcelableArrayList(key, bundles);
    break;
   default:
    throw new JSONException("Unsupported history field type");
  }
 }
}
