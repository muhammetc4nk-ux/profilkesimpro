package com.profilkesim.pro;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

final class WorkshopReports {
 private WorkshopReports() {}

 static Bitmap qr(String text) {
  try {
   com.google.zxing.common.BitMatrix pixels = new com.google.zxing.qrcode.QRCodeWriter().encode(text,
    com.google.zxing.BarcodeFormat.QR_CODE, 256, 256);
   int[] colors = new int[256 * 256];
   for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++)
    colors[y * 256 + x] = pixels.get(x, y) ? Color.BLACK : Color.WHITE;
   return Bitmap.createBitmap(colors, 256, 256, Bitmap.Config.ARGB_8888);
  } catch (com.google.zxing.WriterException error) {
   throw new IllegalArgumentException("QR etiketi oluşturulamadı.", error);
  }
 }

 static String scan(Bitmap photo) throws com.google.zxing.NotFoundException {
  int width = photo.getWidth(), height = photo.getHeight();
  int[] pixels = new int[width * height];
  photo.getPixels(pixels, 0, width, 0, 0, width, height);
  com.google.zxing.LuminanceSource source = new com.google.zxing.RGBLuminanceSource(width, height, pixels);
  com.google.zxing.BinaryBitmap binary = new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(source));
  return new com.google.zxing.MultiFormatReader().decode(binary, java.util.Collections.singletonMap(
   com.google.zxing.DecodeHintType.TRY_HARDER, Boolean.TRUE)).getText();
 }

 static void labels(OutputStream out, List<WorkshopExtras.Step> steps) throws IOException {
  PdfDocument doc = new PdfDocument();
  try {
   Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
   for (int from = 0; from < steps.size(); from += 12) {
    PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(595, 842, from / 12 + 1).create());
    Canvas canvas = page.getCanvas();
    try {
     write(canvas, pen, "ProfilX · Montaj etiketleri", 28, 39, 18, true);
     for (int n = 0; n < 12 && from + n < steps.size(); n++) {
      WorkshopExtras.Step step = steps.get(from + n);
      int x = 27 + n % 3 * 180, y = 58 + n / 3 * 184;
      pen.setColor(0xffadb9c2);
      pen.setStyle(Paint.Style.STROKE);
      canvas.drawRect(x, y, x + 172, y + 173, pen);
      pen.setStyle(Paint.Style.FILL);
      Bitmap bitmap = qr(step.label);
      pen.setFilterBitmap(false);
      canvas.drawBitmap(bitmap, null, new RectF(x + 37, y + 4, x + 135, y + 102), pen);
      bitmap.recycle();
      write(canvas, pen, step.piece.position, x + 10, y + 116, 11, true);
      write(canvas, pen, step.profile, x + 10, y + 133, 10, false);
      write(canvas, pen, ShopDimensions.mm(step.piece.length) + " mm · Parça " + (from + n + 1), x + 10, y + 152, 10, false);
     }
    } finally { doc.finishPage(page); }
   }
   doc.writeTo(out);
  } finally { doc.close(); }
 }

 static void quote(OutputStream out, String title, String customer, List<String> rows) throws IOException {
  PdfDocument doc = new PdfDocument();
  try {
   PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(595, 842, 1).create());
   Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
   try {
    Canvas canvas = page.getCanvas();
    write(canvas, pen, "ProfilX · Fiyat teklifi", 36, 52, 25, true);
    write(canvas, pen, title, 36, 88, 15, true);
    if (!customer.isEmpty()) write(canvas, pen, "Müşteri · " + customer, 36, 113, 13, false);
    for (int i = 0; i < rows.size(); i++) {
     int y = 160 + i * 43;
     pen.setColor(i % 2 == 0 ? 0xffeaf3f6 : 0xfff6f9fb);
     canvas.drawRect(36, y - 21, 559, y + 13, pen);
     write(canvas, pen, rows.get(i), 49, y, 12, i == rows.size() - 1);
    }
   } finally { doc.finishPage(page); }
   doc.writeTo(out);
  } finally { doc.close(); }
 }

 private static void write(Canvas canvas, Paint pen, String value, int x, int y, int size, boolean bold) {
  pen.setColor(0xff122638);
  pen.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
  pen.setTextSize(size);
  canvas.drawText(value.length() > 85 ? value.substring(0, 82) + "…" : value, x, y, pen);
 }
}
