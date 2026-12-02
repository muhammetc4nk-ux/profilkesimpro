package com.profilkesim.pro;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class ProductionFiles {
 private static final String MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
 private static final String REL = "http://schemas.openxmlformats.org/package/2006/relationships";
 private static final String OFFICE = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
 private ProductionFiles() {}

 static final class Segment {
  final String layer;
  final double x1, y1, x2, y2;
  Segment(String layer, double x1, double y1, double x2, double y2) {
   this.layer = layer; this.x1 = x1; this.y1 = y1; this.x2 = x2; this.y2 = y2;
  }
 }

 static byte[] dxf(List<Segment> geometry) {
  StringBuilder data = new StringBuilder("0\nSECTION\n2\nHEADER\n9\n$ACADVER\n1\nAC1015\n9\n$INSUNITS\n70\n4\n0\nENDSEC\n");
  java.util.Set<String> layers = new java.util.LinkedHashSet<>();
  layers.add("0");
  for (Segment line : geometry) layers.add(layer(line.layer));
  data.append("0\nSECTION\n2\nTABLES\n0\nTABLE\n2\nLAYER\n70\n").append(layers.size()).append('\n');
  for (String name : layers) data.append("0\nLAYER\n100\nAcDbSymbolTableRecord\n100\nAcDbLayerTableRecord\n2\n")
   .append(name).append("\n70\n0\n62\n7\n6\nCONTINUOUS\n");
  data.append("0\nENDTAB\n0\nENDSEC\n0\nSECTION\n2\nENTITIES\n");
  for (Segment line : geometry) {
   data.append("0\nLINE\n100\nAcDbEntity\n8\n").append(layer(line.layer)).append("\n100\nAcDbLine\n");
   data.append("10\n").append(line.x1).append("\n20\n").append(line.y1).append("\n30\n0\n");
   data.append("11\n").append(line.x2).append("\n21\n").append(line.y2).append("\n31\n0\n");
  }
  return data.append("0\nENDSEC\n0\nEOF\n").toString().getBytes(StandardCharsets.US_ASCII);
 }

 private static String layer(String raw) { return raw.replaceAll("[^A-Za-z0-9_.-]", "_"); }

 static byte[] excel(String name, List<Object[]> rows) throws IOException {
  StringBuilder sheet = new StringBuilder("<worksheet xmlns=\"").append(MAIN).append("\"><sheetData>");
  for (Object[] row : rows) {
   sheet.append("<row>");
   for (Object cell : row) {
    if (cell instanceof Number) sheet.append("<c><v>").append(cell).append("</v></c>");
    else sheet.append("<c t=\"inlineStr\"><is><t xml:space=\"preserve\">").append(xml(String.valueOf(cell))).append("</t></is></c>");
   }
   sheet.append("</row>");
  }
  sheet.append("</sheetData></worksheet>");
  ByteArrayOutputStream out = new ByteArrayOutputStream();
  try (ZipOutputStream zip = new ZipOutputStream(out)) {
   put(zip, "[Content_Types].xml", "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
    + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
    + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
    + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
    + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>");
   put(zip, "_rels/.rels", relationships("officeDocument", "xl/workbook.xml"));
   put(zip, "xl/workbook.xml", "<workbook xmlns=\"" + MAIN + "\" xmlns:r=\"" + OFFICE + "\">"
    + "<sheets><sheet name=\"" + xml(name) + "\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
   put(zip, "xl/_rels/workbook.xml.rels", relationships("worksheet", "worksheets/sheet1.xml"));
   put(zip, "xl/worksheets/sheet1.xml", sheet.toString());
  }
  return out.toByteArray();
 }

 private static String relationships(String type, String target) {
  return "<Relationships xmlns=\"" + REL + "\"><Relationship Id=\"rId1\" Type=\"" + OFFICE + "/" + type
   + "\" Target=\"" + target + "\"/></Relationships>";
 }

 private static void put(ZipOutputStream out, String name, String data) throws IOException {
  out.putNextEntry(new ZipEntry(name));
  out.write(data.getBytes(StandardCharsets.UTF_8));
  out.closeEntry();
 }

 private static String xml(String text) {
  return text.replaceAll("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]", "")
   .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
 }
}
