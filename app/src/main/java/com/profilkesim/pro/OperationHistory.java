package com.profilkesim.pro;

import android.os.Bundle;
import android.os.Parcel;
import android.util.Base64;
import org.json.JSONException;
import org.json.JSONObject;

final class OperationHistory {
 final String id;
 final String kind;
 final String folder;
 final long savedAt;
 private final String payload;

 private OperationHistory(String id, String kind, String folder, long savedAt, String payload) {
  this.id = id;
  this.kind = kind;
  this.folder = folder;
  this.savedAt = savedAt;
  this.payload = payload;
 }

 static OperationHistory create(String id, String kind, String folder, Bundle data) {
  Parcel parcel = Parcel.obtain();
  try {
   parcel.writeBundle(data);
   String encoded = Base64.encodeToString(parcel.marshall(), Base64.NO_WRAP);
   return new OperationHistory(id, kind, folder.trim(), System.currentTimeMillis(), encoded);
  } finally {
   parcel.recycle();
  }
 }

 static OperationHistory read(String id, String stored) throws JSONException {
  if (stored.startsWith("{")) {
   JSONObject values = new JSONObject(stored);
   return new OperationHistory(id, values.getString("kind"), values.optString("folder"),
    values.getLong("savedAt"), values.getString("payload"));
  }
  String[] legacy = stored.split("\\|", 3);
  if (legacy.length != 3) throw new IllegalArgumentException("Invalid operation history");
  OperationHistory entry = new OperationHistory(id, legacy[0], "", Long.parseLong(legacy[1]), legacy[2]);
  if ("Optimizasyon".equals(entry.kind)) {
   try {
    String profile = entry.data().getString("f0", "").trim();
    if (!profile.isEmpty()) return entry.withFolder(profile);
   } catch (RuntimeException ignored) {
    // Keep the timestamp and entry visible even if its old profile cannot be read.
   }
  }
  return entry;
 }

 OperationHistory withFolder(String name) {
  return new OperationHistory(id, kind, name.trim(), savedAt, payload);
 }

 String folderName() { return folder.isEmpty() ? kind : folder; }

 String encode() {
  try {
   return new JSONObject().put("kind", kind).put("folder", folder)
    .put("savedAt", savedAt).put("payload", payload).toString();
  } catch (JSONException error) {
   throw new IllegalStateException("İşlem kaydı hazırlanamadı.", error);
  }
 }

 Bundle data() {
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
}
