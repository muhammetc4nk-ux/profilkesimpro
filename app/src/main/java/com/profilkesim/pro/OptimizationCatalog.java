package com.profilkesim.pro;

import java.util.Locale;

/** Exact catalog mapping, including the documented LogiKal aliases for ASAŞ. */
final class OptimizationCatalog {
 private OptimizationCatalog() {}
 static final class Entry {
  final String code, name, system, file;
  Entry(String code, String name, String system) {
   this.code = code; this.name = name; this.system = system;
   file = "profile_section_" + code.toLowerCase(Locale.ROOT) + ".webp";
  }
 }
 private static final Entry[] ENTRIES = {
  new Entry("AT64F07", "Kasa Profili", "RWT64"),
  new Entry("AT116F03", "Kasa Profili", "RST116"),
  new Entry("AT116F16", "Tek raylı kasa profili", "RST116"),
  new Entry("AT116V02", "Kanat Profili", "RST116"),
  new Entry("T116A06", "Adaptör Profili", "RST116"),
  new Entry("T116A09", "Kenet profili", "RST116"),
  new Entry("25G12", "Cam Çıtası", "RST116 / RWT64"),
  new Entry("25G37", "Cam Çıtası", "RST116 / RWT64"),
  new Entry("25G14", "Cam Çıtası", "RST116 / RWT64")
 };
 static Entry[] entries(){return ENTRIES.clone();}
 static Entry find(String code, String manufacturer, String system, String name) {
  String key = ProfileScanDetails.key(code), maker = ProfileScanDetails.key(manufacturer);
  if (key.startsWith("ASAS")) {key = key.substring(4); maker = "ASAS";}
  if (!maker.isEmpty() && !maker.equals("ASAS") && !maker.equals("RESCARA") && !maker.equals("ASASRESCARA")) return null;
  String series = ProfileScanDetails.key(system);
  boolean knownSeries = series.contains("RST116") || series.contains("RWT64");
  // LogiKal uses T64/T116 instead of the catalog's AT64/AT116 identifiers.
  if (key.matches("T(?:64|116)[FV]\\d{2}")) key = "A" + key;
  // In faint print the G of 25 G xx resembles a 6. Require independent brand/system
  // context AND the bead label; never reinterpret an arbitrary numeric profile code.
  if (key.matches("256(?:12|14|37)") && (maker.startsWith("ASAS") || knownSeries)
      && ProfileScanDetails.key(name).contains("CAMCIT")) key = "25G" + key.substring(3);
  for (Entry entry : ENTRIES) if (entry.code.equals(key)) return entry;
  return null;
 }
 static boolean sameProfileKind(String printed, String catalog) {
  String a = ProfileScanDetails.key(printed), b = ProfileScanDetails.key(catalog);
  for (String kind : new String[]{"CAMCIT", "KASA", "KANAT", "ADAPTOR", "KENET"})
   if (b.contains(kind)) return a.contains(kind);
  return a.equals(b);
 }
 static String position(String value, boolean logikal) {
  String v = value == null ? "" : value.trim();
  if (!logikal) return v;
  java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)(?:poz\\s*[:.-]?\\s*)?([0-9]{1,3})").matcher(v);
  return m.matches() ? String.format(Locale.ROOT, "%03d", Integer.parseInt(m.group(1))) : "";
 }
 static boolean previousPage(String reference, int page, int pages, String priorRef, int priorPage, int priorPages) {
  return reference != null && priorRef != null && reference.matches("[0-9]{3,24}") && priorRef.matches("[0-9]{3,24}")
   && reference.replaceFirst("^0+(?!$)", "").equals(priorRef.replaceFirst("^0+(?!$)", ""))
   && (pages < 1 || priorPages < 1 || pages == priorPages) && page > 1 && priorPage == page - 1;
 }
}
