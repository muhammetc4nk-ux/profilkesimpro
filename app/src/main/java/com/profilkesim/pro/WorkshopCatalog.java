package com.profilkesim.pro;

import android.content.SharedPreferences;
import org.json.JSONException;
import org.json.JSONObject;

final class WorkshopCatalog {
 private final SharedPreferences prefs;
 WorkshopCatalog(SharedPreferences prefs) { this.prefs = prefs; }

 JSONObject current(String series) {
  try { return new JSONObject(prefs.getString("workshop.catalog." + series, "{}")); }
  catch (JSONException error) { return new JSONObject(); }
 }

 static JSONObject snapshot(String value) {
  try { return new JSONObject(value); }
  catch (JSONException error) { return new JSONObject(); }
 }

 void save(String series, String code, String alias, Integer pay) throws JSONException {
  save(series, code, alias, pay, "");
 }

 void save(String series, String code, String alias, Integer pay, String source) throws JSONException {
  JSONObject version = current(series);
  if (pay == null && alias.isEmpty()) version.remove(code);
  else {
   JSONObject data = new JSONObject().put("name", alias);
   if (pay != null) data.put("pay", pay);
   if (!source.isEmpty()) data.put("source", source);
   version.put(code, data);
  }
  version.put("_version", version.optInt("_version", 0) + 1);
  if (!prefs.edit().putString("workshop.catalog." + series, version.toString()).commit()) {
   throw new IllegalArgumentException("Katalog değişikliği kaydedilemedi.");
  }
 }

 static java.util.Map<String, Integer> corrections(JSONObject version, int units) {
  java.util.Map<String, Integer> values = new java.util.LinkedHashMap<>();
  java.util.Iterator<String> keys = version.keys();
  while (keys.hasNext()) {
   String key = keys.next();
   int value = pay(version, key, 0);
   if (value != 0 && Math.abs((long) value) <= 1000 && value % units == 0) values.put(key, value / units);
  }
  return values;
 }

 static java.util.Map<String, String> aliases(JSONObject version) {
  java.util.Map<String, String> values = new java.util.LinkedHashMap<>();
  java.util.Iterator<String> keys = version.keys();
  while (keys.hasNext()) {
   String key = keys.next(), alias = name(version, key, "");
   if (!alias.isEmpty()) values.put(key, alias);
  }
  return values;
 }

 static int pay(JSONObject version, String code, int builtIn) {
  JSONObject entry = version.optJSONObject(code);
  return entry == null ? builtIn : entry.optInt("pay", builtIn);
 }

 static String source(JSONObject version, String code) {
  JSONObject entry = version.optJSONObject(code);
  return entry == null ? "" : entry.optString("source");
 }

 static String name(JSONObject version, String code, String builtIn) {
  JSONObject entry = version.optJSONObject(code);
  return entry == null || entry.optString("name").isEmpty() ? builtIn : entry.optString("name");
 }
}
