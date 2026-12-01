package com.profilkesim.pro;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class TamBalkonPdf {
 private static final int PAGE_WIDTH = 595, PAGE_HEIGHT = 842, MARGIN = 24;
 private static final int INK = 0xff182831, RULE = 0xffa4b1b5, FILL = 0xffdfebed;
 static final String REVIEW = "Örnek föylerden çıkarılan paylar. Kesim ve cam siparişinden önce üretici föyüyle karşılaştırın.";

 private TamBalkonPdf() {}

 static void write(OutputStream stream, String customer, List<TamBalkon.Position> positions, int stock, int kerf,
                   Map<Integer, TemaCutBatch.Result> batches) throws IOException {
  PdfDocument document = new PdfDocument();
  try {
   Writer writer = new Writer(document);
   try {
    for (TamBalkon.Position position : positions) writer.position(customer, position, stock);
    writer.optimization(batches, kerf);
   } finally {
    writer.finish();
   }
   document.writeTo(stream);
  } finally {
   document.close();
  }
 }

 static void elevation(Canvas canvas, TamBalkon.Position p, float x, float y, float w, float h, boolean labels) {
  Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
  pen.setColor(0xffd9eef3);
  canvas.drawRect(x, y, x + w, y + h, pen);
  int profileColor = TamBalkon.SWATCHES[p.color];
  float edge = Math.max(3, w * .045f);
  pen.setColor(profileColor);
  float sum = p.glassHeight(0) + p.glassHeight(1) + p.glassHeight(2);
  float rowY = y;
  for (int i = 0; i < 3; i++) {
   float lower = rowY + h * p.glassHeight(i) / sum;
   pen.setColor(profileColor);
   canvas.drawRect(x, rowY, x + w, rowY + edge * .75f, pen);
   if (labels) {
    pen.setColor(INK);
    pen.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    pen.setTextSize(Math.min(12, w * .078f));
    pen.setTextAlign(Paint.Align.CENTER);
    canvas.drawText(TamBalkon.GLASS_NAMES[i], x + w / 2, (rowY + lower) / 2 + 2, pen);
    if (i < 2) {
     float arrowX = x + w - edge * 2.3f, arrowY = (rowY + lower) / 2;
     canvas.drawLine(arrowX, arrowY - 6, arrowX, arrowY + 6, pen);
     canvas.drawLine(arrowX, arrowY + 6, arrowX - 3, arrowY + 2, pen);
     canvas.drawLine(arrowX, arrowY + 6, arrowX + 3, arrowY + 2, pen);
    }
   }
   rowY = lower;
  }
  pen.setColor(profileColor);
  canvas.drawRect(x, y, x + edge, y + h, pen);
  canvas.drawRect(x + w - edge, y, x + w, y + h, pen);
  canvas.drawRect(x, y + h - edge, x + w, y + h, pen);
  if (p.color == 0) {
   pen.setColor(0xff899397);
   for (int i = 1; i < 32; ++i) {
    float dot = i * h / 32;
    canvas.drawCircle(x + edge * (i % 3 + 1) / 4, y + dot, .55f, pen);
    canvas.drawCircle(x + w - edge * (i % 3 + 1) / 4, y + dot, .55f, pen);
   }
  }
 }

 private static final class Writer {
  private final PdfDocument document;
  private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Typeface normal = Typeface.create("sans-serif", Typeface.NORMAL);
  private final Typeface bold = Typeface.create("sans-serif", Typeface.BOLD);
  private PdfDocument.Page page;
  private Canvas canvas;
  private int number;
  private float y;

  Writer(PdfDocument document) { this.document = document; }

  void page(String title) {
   finish();
   page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, ++number).create());
   canvas = page.getCanvas();
   canvas.drawColor(Color.WHITE);
   text("ALBERT GENAU · TAM BALKON", MARGIN, 37, 15, true);
   text(title, MARGIN, 55, 10, true);
   text("Üretim öncesi ölçü ve pay kontrolü gerekir.", MARGIN, PAGE_HEIGHT - 16, 8, false);
   text("ProfilX   /   " + number, PAGE_WIDTH - 84, PAGE_HEIGHT - 16, 8, false);
   y = 69;
  }

  void finish() {
   if (page != null) document.finishPage(page);
   page = null;
  }

  void position(String customer, TamBalkon.Position p, int stock) {
   page("VERTIFLEX CLEAN TWIN · Üç panelli imalat föyü");
   y = cells(MARGIN, y, 9, true, new int[]{150, 217}, "Poz · " + p.name, "Müşteri · " + customer);
   y = cells(MARGIN, y, 8, false, new int[]{367}, TamBalkon.COLORS[p.color] + "   |   " + TamBalkon.MOTORS[p.motor]);
   y += 5;
   y = cells(MARGIN, y, 8, true, new int[]{367}, "BÖLÜM ÖLÇÜLERİ");
   int[] sizes = {87, 87, 102, 91};
   y = cells(MARGIN, y, 7.5f, true, sizes, "Dış en (mm)", "Dış yükseklik (mm)", "Yuvarlanan yükseklik", "Cam sayısı");
   y = cells(MARGIN, y, 8, false, sizes, String.valueOf(p.width), String.valueOf(p.height),
    String.valueOf(p.roundedHeight()), "3");
   y += 5;
   y = cells(MARGIN, y, 8, true, new int[]{367}, "CAM ÖLÇÜLERİ");
   int[] glass = {75, 177, 67, 48};
   y = cells(MARGIN, y, 7.5f, true, glass, "En × Boy (mm)", "Cam tanımı", "Panel", "Miktar");
   for (int i = 0; i < 3; i++) {
    y = cells(MARGIN, y, 7.5f, false, glass, p.glassWidth(i) + " × " + p.glassHeight(i),
     TamBalkon.GLASS_TYPES[i], TamBalkon.GLASS_NAMES[i], "1 adet");
   }
   y = cells(MARGIN, y, 7, false, new int[]{367}, "Cam en payı · Dış −141 mm  /  Orta ve iç −145 mm  |  Cam boyu · T−92 / T−83 / T−81");
   y += 5;
   y = cells(MARGIN, y, 8, true, new int[]{367}, "PROFİL KESİM ÖLÇÜLERİ");
   int[] profileColumns = {217, 48, 32, 70};
   y = cells(MARGIN, y, 7.5f, true, profileColumns, "Profil / Yeri", "Ölçü mm", "Adet", "Pay / Referans");
   for (int i = 0; i < TamBalkon.PROFILES.size(); i++) {
    TamBalkon.Profile row = TamBalkon.PROFILES.get(i);
    String title = row.title() + (row.section.isEmpty() ? "" : " · " + row.section);
    y = cells(MARGIN, y, 7.2f, false, profileColumns, title, String.valueOf(p.cut(i)),
     String.valueOf(row.quantity), p.adjusted.containsKey(i) ? "Elle · " + row.formula() : row.formula());
   }
   y += 5;
   y = cells(MARGIN, y, 8, true, new int[]{367}, "AKSESUAR, CONTA VE FIRÇA");
   for (int i = 0; i < TamBalkon.ACCESSORIES.length; i++) {
    y = cells(MARGIN, y, 7.2f, false, new int[]{277, 90}, TamBalkon.ACCESSORIES[i], TamBalkon.accessory(p, i));
   }
   y += 4;
   y = cells(MARGIN, y, 7, false, new int[]{367}, "Uygun kanal sayılı AG kumandayı siparişte belirtin. Stok 5/6 m grubu · " + stock + " mm.");
   cells(MARGIN, y, 7, false, new int[]{367}, REVIEW);

   float x = 415, w = 139, h = Math.min(218, w * p.height / p.width);
   text("ÖN GÖRÜNÜŞ · " + p.name, x, 96, 8, true);
   elevation(canvas, p, x, 114, w, h, true);
   line(x, 108, x + w, 108);
   text(p.width + " mm", x + 45, 105, 8, false);
   text("Yükseklik " + p.height + " mm", x, 127 + h, 8, false);
   cells(x, 140 + h, 7.5f, true, new int[]{146}, p.reference() ? "Fotoğraf örneğiyle karşılaştırıldı" : "TASLAK · Üretici payları doğrulanmalı");
   cells(x, 171 + h, 7.5f, false, new int[]{146}, "T = ⌊(dış yükseklik − 1) / 3⌋ = " + p.module() + " mm. Çizim şematiktir.");
   drive(x, 216 + h);
  }

  void drive(float x, float top) {
   text("MOTOR TARAFI / BORU BAŞI", x, top, 8, true);
   pen.setColor(RULE);
   pen.setStyle(Paint.Style.STROKE);
   pen.setStrokeWidth(1);
   Path section = new Path();
   for (int k = 0; k < 8; k++) {
    double angle = (k + .5) * Math.PI / 4;
    float sx = x + 69 + (float) Math.cos(angle) * 16;
    float sy = top + 33 + (float) Math.sin(angle) * 16;
    if (k == 0) section.moveTo(sx, sy); else section.lineTo(sx, sy);
   }
   section.close();
   canvas.drawPath(section, pen);
   canvas.drawRoundRect(x + 45, top + 10, x + 93, top + 141, 24, 24, pen);
   pen.setStyle(Paint.Style.FILL);
   text("TS85003201 · Ø70×1,2 mm", x, top + 159, 8, false);
   text("Zincir ve koruma borusu şeması", x, top + 173, 7, false);
  }

  void optimization(Map<Integer, TemaCutBatch.Result> batches, int kerf) {
   page("TOPLU KESİM OPTİMİZASYONU");
   int bars = 0, pieces = 0;
   for (TemaCutBatch.Result result : batches.values()) { bars += result.barCount; pieces += result.pieceCount; }
   y = cells(MARGIN, y, 9, true, new int[]{547}, bars + " çubuk · " + pieces + " profil parçası · Testere payı " + ShopDimensions.mm(kerf) + " mm / kesim");
   y = cells(MARGIN, y, 8, false, new int[]{547}, "Stoklar profil koduna, stok boyuna ve renge göre ayrı planlanır. Cam, zincir ve sarf malzemeleri stok planına dahil değildir.");
   for (Map.Entry<Integer, TemaCutBatch.Result> batch : batches.entrySet()) {
    for (TemaCutBatch.Profile profile : batch.getValue().profiles.values()) {
     int index = 0;
     for (TemaCutBatch.Bar bar : profile.bars) {
      List<String> cuts = new ArrayList<>();
      for (TemaCutBatch.Piece piece : bar.pieces) {
       cuts.add(piece.position + " · " + ShopDimensions.mm(piece.length));
      }
      index++;
      for (int start = 0; start < cuts.size(); start += 8) {
       if ((index == 1 && start == 0) || y > 705) {
        if (y > 705) page("TOPLU KESİM OPTİMİZASYONU · Devam");
        y += 5;
        y = cells(MARGIN, y, 8, true, new int[]{547}, profile.label + " · Stok " + batch.getKey() + " mm");
       }
       int end = Math.min(start + 8, cuts.size());
       y = cells(MARGIN, y, 8, false, new int[]{60, 393, 94}, "Çubuk " + index,
        String.join("  /  ", cuts.subList(start, end)) + " mm",
        end == cuts.size() ? "Kalan " + ShopDimensions.mm(bar.layout.remaining()) + " mm" : "Devam");
      }
     }
    }
   }
  }

  float cells(float x, float top, float size, boolean header, int[] widths, String... contents) {
   List<List<String>> groups = new ArrayList<>();
   int count = 1, total = 0;
   pen.setTypeface(header ? bold : normal);
   pen.setTextSize(size);
   for (int i = 0; i < contents.length; i++) {
    List<String> lines = wrap(contents[i], widths[i] - 7);
    groups.add(lines);
    count = Math.max(count, lines.size());
    total += widths[i];
   }
   float bottom = top + Math.max(14, count * (size + 2) + 4);
   if (header) {
    pen.setColor(FILL);
    canvas.drawRect(x, top, x + total, bottom, pen);
   }
   line(x, top, x + total, top);
   line(x, bottom, x + total, bottom);
   line(x + total, top, x + total, bottom);
   for (int i = 0; i < groups.size(); i++) {
    line(x, top, x, bottom);
    float baseline = top + size + 2;
    for (String value : groups.get(i)) {
     text(value, x + 3.5f, baseline, size, header);
     baseline += size + 2;
    }
    x += widths[i];
   }
   return bottom;
  }

  List<String> wrap(String value, float width) {
   List<String> lines = new ArrayList<>();
   while (!value.isEmpty()) {
    int take = pen.breakText(value, true, width, null);
    if (take == 0) take = 1;
    int breakAt = take == value.length() ? -1 : value.lastIndexOf(' ', take - 1);
    if (breakAt > 0) take = breakAt;
    lines.add(value.substring(0, take).trim());
    value = value.substring(take).trim();
   }
   return lines;
  }

  void line(float x, float y, float x2, float y2) {
   pen.setColor(RULE);
   pen.setStrokeWidth(.45f);
   canvas.drawLine(x, y, x2, y2, pen);
  }

  void text(String value, float x, float y, float size, boolean strong) {
   pen.setColor(INK);
   pen.setTypeface(strong ? bold : normal);
   pen.setTextSize(size);
   canvas.drawText(value, x, y, pen);
  }
 }
}
