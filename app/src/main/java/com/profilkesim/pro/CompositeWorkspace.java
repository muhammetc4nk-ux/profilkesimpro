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

 CompositeWorkspace(MainActivity app, String mode, String snapshot) throws IOException {
  super(app);
  this.app = app;
  String html = readAsset("ProfilX-Kompozit.html");
  for (String script : new String[]{"ProfilX-Sections.js", "ProfilX-ExtraSections.js", "ProfilX-ProjectTools.js", "ProfilX-ShopTools.js", "ProfilX-Workshop.js"}) {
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
   private boolean restored;

   @Override public void onPageFinished(WebView view, String url) {
    setActiveCount(activeCount);
    if (snapshot == null || restored) return;
    restored = true;
    evaluateJavascript("window.restoreProfilXHistory("
     + org.json.JSONObject.quote(mode) + "," + org.json.JSONObject.quote(snapshot) + ")", null);
   }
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

 private String historyKind(String mode) {
  if (mode == null) return null;
  switch (mode) {
   case "opt": return "Kompozit optimizasyonu";
   case "draw": return "Kompozit çizimi";
   case "balcony": return "Cam balkon çizimi";
   case "pvc": return "PVC çizimi";
   case "thermal": return "Isı yalıtımlı doğrama çizimi";
   default: return null;
  }
 }

 private final class Actions {
  @JavascriptInterface public void saveOperation(String mode, String folder, String snapshot) {
   String kind = historyKind(mode);
   if (kind == null || snapshot == null) return;
   try { new org.json.JSONObject(snapshot); }
   catch (org.json.JSONException error) { return; }
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    android.os.Bundle state = new android.os.Bundle();
    state.putString("workspaceMode", mode);
    state.putString("workspaceSnapshot", snapshot);
    app.saveNamedHistory(null, kind, folder == null ? "" : folder, state);
    Toast.makeText(app, "Son işlemlere kaydedildi.", Toast.LENGTH_SHORT).show();
   });
  }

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
