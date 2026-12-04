package com.profilkesim.pro;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.print.PrintManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

final class CompositeWorkspace extends WebView {
 private static final String ORIGIN = "https://composite.profilx.invalid/";
 private final MainActivity app;
 private int activeCount = -1;
 private final Runnable animate = new Runnable() {
  @Override public void run() {
   if (!isAttachedToWindow() || getWindowVisibility() != VISIBLE) return;
   float bass = InterfaceMotion.enabled(app) ? WorkshopMusic.pulse() : 0;
   evaluateJavascript("window.setBass && window.setBass(" + bass + ")", null);
   postDelayed(this, 80);
  }
 };

 CompositeWorkspace(MainActivity app, String mode) throws IOException {
  super(app);
  this.app = app;
  String html = readAsset("ProfilX-Kompozit.html");
  for (String script : new String[]{"ProfilX-Sections.js", "ProfilX-ExtraSections.js", "ProfilX-ProjectTools.js", "ProfilX-ShopTools.js", "ProfilX-Sliding.js", "ProfilX-Workshop.js"}) {
   html = html.replace("<script src=\"" + script + "\"></script>", "<script>\n" + readAsset(script) + "\n</script>");
  }
  html = html.replace("</html>", "<script>window.openProfilXWorkspace(" + org.json.JSONObject.quote(mode) + ");</script></html>");
  getSettings().setJavaScriptEnabled(true);
  getSettings().setDomStorageEnabled(true);
  getSettings().setAllowContentAccess(false);
  getSettings().setAllowFileAccess(false);
  getSettings().setBlockNetworkLoads(true);
  setBackgroundColor(0xff091625);
  setWebChromeClient(new WebChromeClient());
  setWebViewClient(new WebViewClient() {
   @Override public void onPageFinished(WebView view, String url) { setActiveCount(activeCount); }
   @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
    return true;
   }
   @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
    return true;
   }
  });
  addJavascriptInterface(new Actions(), "ProfilX");
  loadDataWithBaseURL(ORIGIN, html, "text/html", "UTF-8", null);
 }

 void setActiveCount(int count) {
  activeCount = count;
  evaluateJavascript("window.setProfilXPresence && window.setProfilXPresence(" + count + ")", null);
 }

 private String readAsset(String name) throws IOException {
  return new String(readBytes(name), StandardCharsets.UTF_8);
 }

 private byte[] readBytes(String name) throws IOException {
  try (InputStream input = app.getAssets().open(name);
       ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
   byte[] buffer = new byte[8192];
   for (int length; (length = input.read(buffer)) != -1;) bytes.write(buffer, 0, length);
   return bytes.toByteArray();
  }
 }

 @Override protected void onAttachedToWindow() {
  super.onAttachedToWindow();
  updateLights(getWindowVisibility());
 }

 @Override protected void onWindowVisibilityChanged(int visibility) {
  super.onWindowVisibilityChanged(visibility);
  if (animate != null) updateLights(visibility);
 }

 private void updateLights(int visibility) {
  removeCallbacks(animate);
  if (isAttachedToWindow() && visibility == VISIBLE) post(animate);
 }

 @Override protected void onDetachedFromWindow() {
  removeCallbacks(animate);
  super.onDetachedFromWindow();
 }

 private final class Actions {
  @JavascriptInterface public void pickShopPhoto() {
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    app.pickGeminiPhoto(uri -> new Thread(() -> {
     String result = "null";
     try {
      android.graphics.Bitmap photo = app.decodeSampledPhoto(uri);
      float ratio = Math.min(1f, 950f / Math.max(photo.getWidth(), photo.getHeight()));
      android.graphics.Bitmap preview = android.graphics.Bitmap.createScaledBitmap(photo,
       Math.max(1, Math.round(photo.getWidth() * ratio)), Math.max(1, Math.round(photo.getHeight() * ratio)), true);
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      preview.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, bytes);
      result = org.json.JSONObject.quote(android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP));
     } catch (IOException | RuntimeException error) {
      app.runOnUiThread(() -> Toast.makeText(app, "Fotoğraf okunamadı.", Toast.LENGTH_SHORT).show());
     }
     String payload = result;
     app.runOnUiThread(() -> {
      if (isAttachedToWindow()) evaluateJavascript("window.loadProfilXShopPhoto(" + payload + ")", null);
     });
    }, "ProfilX shop photo").start());
   });
  }

  @JavascriptInterface public void scanSliding(boolean ai) {
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    app.pickGeminiPhoto(uri -> {
     if (ai) app.prepareGeminiImage(uri, null, (photo, cookies) -> scanSlidingPhoto(photo, cookies, true));
     else new Thread(() -> {
      try { scanSlidingPhoto(app.decodeSampledPhoto(uri), null, false); }
      catch (IOException error) { deliverSliding(null, error.getMessage()); }
     }, "ProfilX sliding photo").start();
    });
   });
  }

  private void scanSlidingPhoto(android.graphics.Bitmap photo, String cookies, boolean ai) {
   Runnable scan = () -> {
    try {
     if (photo == null) throw new IOException("Fotoğraf açılamadı.");
     org.json.JSONObject report;
     if (ai) {
      report = CutVisionClient.scanSliding(photo, cookies);
      org.json.JSONArray rows = report.getJSONArray("rows");
      for (int n = 0; n < rows.length(); n++) {
       org.json.JSONObject row = rows.getJSONObject(n);
       attachSlidingSection(row, CutVisionClient.sectionIcon(photo, row.optJSONArray("section_box")));
      }
     } else try (com.google.mlkit.vision.text.TextRecognizer recognizer =
       com.google.mlkit.vision.text.TextRecognition.getClient(
        com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)) {
      com.google.mlkit.vision.common.InputImage image = com.google.mlkit.vision.common.InputImage.fromBitmap(photo, 0);
      CutPhotoReader.Result parsed = CutPhotoReader.scan(photo, image, null, recognizer);
      org.json.JSONArray rows = new org.json.JSONArray();
      for (MainActivity.CutRow cut : parsed.rows) {
       org.json.JSONObject row = new org.json.JSONObject();
       row.put("code", cut.code).put("name", cut.name).put("length_tenths_mm", cut.length < 0 ? org.json.JSONObject.NULL : cut.length)
        .put("quantity", cut.qty < 0 ? org.json.JSONObject.NULL : cut.qty).put("note", cut.readNote);
       attachSlidingSection(row, cut.icon);
       rows.put(row);
      }
      String text = com.google.android.gms.tasks.Tasks.await(recognizer.process(image)).getText();
      report = new org.json.JSONObject().put("rows", rows).put("local_text", text);
      if (parsed.drawing != null) report.put("width_tenths_mm", parsed.drawing.width)
       .put("height_tenths_mm", parsed.drawing.height);
     }
     deliverSliding(report, "");
    } catch (InterruptedException error) {
     Thread.currentThread().interrupt();
     deliverSliding(null, "Fotoğraf taraması kesildi.");
    } catch (Exception error) {
     deliverSliding(null, error instanceof IOException ? error.getMessage() : "Fotoğraf okunamadı. Daha net bir rapor fotoğrafı deneyin.");
    }
   };
   if (ai) new Thread(scan, "ProfilX sliding Gemini").start();
   else scan.run();
  }

  private void attachSlidingSection(org.json.JSONObject row, android.graphics.Bitmap image) throws org.json.JSONException {
   if (image == null) return;
   android.graphics.Bitmap preview = CutPhotoReader.thumbnail(image, 140);
   ByteArrayOutputStream bytes = new ByteArrayOutputStream();
   if (preview.compress(android.graphics.Bitmap.CompressFormat.JPEG, 74, bytes))
    row.put("section", "data:image/jpeg;base64," + android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP));
   if (preview != image) preview.recycle();
  }

  private void deliverSliding(org.json.JSONObject report, String error) {
   String payload = report == null ? "null" : report.toString();
   app.runOnUiThread(() -> {
    if (isAttachedToWindow()) evaluateJavascript("window.receiveProfilXSliding(" + payload + ","
     + org.json.JSONObject.quote(error == null ? "" : error) + ")", null);
   });
  }

  @JavascriptInterface public void scanDrawing(String target) {
   if (target == null || !target.matches("pvc|balcony|thermal")) return;
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    app.pickGeminiPhoto(uri -> {
     if (!isAttachedToWindow()) return;
     app.scanGeminiDrawing(uri, null, result -> {
      if (!isAttachedToWindow()) return;
      evaluateJavascript("window.profilxGeminiDimensions(" +
       org.json.JSONObject.quote(target) + "," + result.width + "," + result.height + "," +
       org.json.JSONObject.quote(result.sourceText) + ")", null);
     });
    });
   });
  }

  @JavascriptInterface public void back() {
   app.runOnUiThread(() -> {
    if (isAttachedToWindow()) app.onBackPressed();
   });
  }

  @JavascriptInterface public void print(String name) {
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow()) return;
    PrintManager manager = app.getSystemService(PrintManager.class);
    if (manager == null) {
     Toast.makeText(app, "PDF kaydetme ekranı açılamadı.", Toast.LENGTH_SHORT).show();
     return;
    }
    String document;
    switch (name == null ? "" : name) {
     case "ProfilX Kompozit Kesim Planı":
     case "ProfilX Kompozit İmalat Raporu":
     case "Albert Genau Sürme İmalat Raporu":
     case "ProfilX 1-1 Şablon":
     case "ProfilX Cam Balkon":
     case "ProfilX PVC Doğrama":
     case "ProfilX Isı Yalıtımlı Doğrama":
      document = name;
      break;
     default:
      document = "ProfilX Kompozit Derz Çizimi";
    }
    android.print.PrintDocumentAdapter delegate = createPrintDocumentAdapter(document);
    manager.print(document, new android.print.PrintDocumentAdapter() {
     @Override public void onStart() { delegate.onStart(); }
     @Override public void onLayout(android.print.PrintAttributes oldAttributes,
       android.print.PrintAttributes newAttributes, android.os.CancellationSignal signal,
       LayoutResultCallback callback, android.os.Bundle extras) {
      delegate.onLayout(oldAttributes, newAttributes, signal, callback, extras);
     }
     @Override public void onWrite(android.print.PageRange[] pages, android.os.ParcelFileDescriptor destination,
       android.os.CancellationSignal signal, WriteResultCallback callback) {
      delegate.onWrite(pages, destination, signal, callback);
     }
     @Override public void onFinish() {
      delegate.onFinish();
      evaluateJavascript("window.clearProfilXPrint && window.clearProfilXPrint()", null);
     }
    }, "ProfilX 1-1 Şablon".equals(document)
      ? new android.print.PrintAttributes.Builder()
         .setMediaSize(android.print.PrintAttributes.MediaSize.ISO_A4).build() : null);
   });
  }

  @JavascriptInterface public void serviceManual(String url) {
   if (url == null) return;
   Uri target = Uri.parse(url);
   if (!"https".equals(target.getScheme()) || target.getHost() == null || target.getUserInfo() != null) return;
   openExternal(target);
  }

  @JavascriptInterface public void catalog(String url) {
   Uri target = Uri.parse(url);
   String host = target.getHost();
   if (!"https".equals(target.getScheme()) || host == null) return;
   switch (host) {
    case "www.astareklam.com.tr": case "saray.com": case "asistal.com":
    case "www.yavuzaluminyum.com": case "www.marmarapen.com": case "www.rescara.com.tr":
    case "drive.temaaluminyum.com.tr": case "akpaas.com.tr": case "pendor.com.tr":
     break;
    default:
     return;
   }
   openExternal(target);
  }

  private void openExternal(Uri target) {
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow()) return;
    try {
     app.startActivity(new Intent(Intent.ACTION_VIEW, target));
    } catch (ActivityNotFoundException error) {
     Toast.makeText(app, "Katalog açılabilecek uygulama bulunamadı.", Toast.LENGTH_SHORT).show();
    }
   });
  }
 }
}
