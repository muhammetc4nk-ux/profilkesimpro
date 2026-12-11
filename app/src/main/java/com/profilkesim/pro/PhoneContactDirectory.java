package com.profilkesim.pro;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.provider.ContactsContract.Contacts;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;

final class PhoneContactDirectory {
 static final class Number {
  final String display;
  final String international;

  Number(String display, String international) {
   this.display = display;
   this.international = international;
  }
 }

 static final class Entry {
  final String name;
  final Map<String, Number> numbers = new LinkedHashMap<>();

  Entry(String name) {
   this.name = name;
  }

  void addNumber(Number number) {
   String key = number.international.isEmpty() ? number.display : number.international;
   if (!numbers.containsKey(key)) numbers.put(key, number);
  }
 }

 private PhoneContactDirectory() {}

 static List<Entry> sync(Context context, String account) throws IOException {
  ContentResolver resolver = context.getContentResolver();
  Map<Long, Entry> entries = new LinkedHashMap<>();
  String country = country(context);
  try (Cursor contacts = resolver.query(Contacts.CONTENT_URI,
    new String[]{Contacts._ID, Contacts.DISPLAY_NAME_PRIMARY}, null, null, null)) {
   if (contacts == null) throw new IOException("Contacts unavailable");
   while (contacts.moveToNext()) {
    entries.put(contacts.getLong(0), new Entry(name(contacts.getString(1))));
   }
  }
  try (Cursor numbers = resolver.query(Phone.CONTENT_URI,
    new String[]{Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER, Phone.NORMALIZED_NUMBER},
    null, null, null)) {
   if (numbers == null) throw new IOException("Phone numbers unavailable");
   while (numbers.moveToNext()) {
    String display = numbers.getString(2);
    if (display == null || display.trim().isEmpty()) continue;
    long id = numbers.getLong(0);
    Entry entry = entries.get(id);
    if (entry == null) {
     entry = new Entry(name(numbers.getString(1)));
     entries.put(id, entry);
    }
    entry.addNumber(new Number(display, internationalNumber(display, numbers.getString(3), country)));
   }
  }
  Collator collator = Collator.getInstance(new Locale("tr", "TR"));
  List<Entry> sorted = new ArrayList<>(entries.values());
  Collections.sort(sorted, (left, right) -> collator.compare(left.name, right.name));
  save(file(context, account), sorted);
  return sorted;
 }

 static List<Entry> load(Context context, String account) throws IOException, JSONException {
  byte[] contents;
  try {
   contents = file(context, account).readFully();
  } catch (FileNotFoundException missing) {
   return new ArrayList<>();
  }
  JSONArray rows = new JSONArray(new String(contents, StandardCharsets.UTF_8));
  List<Entry> entries = new ArrayList<>(rows.length());
  for (int i = 0; i < rows.length(); i++) {
   JSONArray row = rows.getJSONArray(i);
   Entry entry = new Entry(row.getString(0));
   for (int n = 1; n < row.length(); n++) {
    JSONArray number = row.getJSONArray(n);
    entry.addNumber(new Number(number.getString(0), number.getString(1)));
   }
   entries.add(entry);
  }
  return entries;
 }

 private static String name(String value) {
  return value == null || value.trim().isEmpty() ? "İsimsiz kişi" : value;
 }

 private static String country(Context context) {
  TelephonyManager phone = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
  String country = phone == null ? "" : phone.getSimCountryIso();
  if (country == null || country.isEmpty()) country = Locale.getDefault().getCountry();
  return country.isEmpty() ? "TR" : country.toUpperCase(Locale.ROOT);
 }

 private static String internationalNumber(String display, String normalized, String country) {
  if (normalized != null && normalized.matches("\\+[1-9][0-9]{6,14}")) return normalized.substring(1);
  String compact = display.replaceAll("[\\s().-]", "");
  if (compact.startsWith("00")) compact = "+" + compact.substring(2);
  if (compact.matches("\\+[1-9][0-9]{6,14}")) return compact.substring(1);
  if (!compact.matches("[0-9]+")) return "";
  String formatted = PhoneNumberUtils.formatNumberToE164(compact, country);
  return formatted != null && formatted.matches("\\+[1-9][0-9]{6,14}") ? formatted.substring(1) : "";
 }

 private static AtomicFile file(Context context, String account) {
  UUID key = UUID.nameUUIDFromBytes(account.getBytes(StandardCharsets.UTF_8));
  return new AtomicFile(new File(context.getNoBackupFilesDir(), "phone-contacts-" + key + ".json"));
 }

 private static void save(AtomicFile file, List<Entry> entries) throws IOException {
  JSONArray rows = new JSONArray();
  for (Entry entry : entries) {
   JSONArray row = new JSONArray().put(entry.name);
   for (Number number : entry.numbers.values()) {
    row.put(new JSONArray().put(number.display).put(number.international));
   }
   rows.put(row);
  }
  FileOutputStream output = file.startWrite();
  try {
   output.write(rows.toString().getBytes(StandardCharsets.UTF_8));
   file.finishWrite(output);
  } catch (IOException | RuntimeException error) {
   file.failWrite(output);
   throw error;
  }
 }
}
