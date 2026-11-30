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
 private final Runnable animate = new Runnable() {
  @Override public void run() {
   if (!isAttachedToWindow() || getWindowVisibility() != VISIBLE) return;
   float bass = InterfaceMotion.enabled(app) ? WorkshopMusic.pulse() : 0;
   evaluateJavascript("window.setBass && window.setBass(" + bass + ")", null);
   postDelayed(this, 80);
  }
 };

 CompositeWorkspace(MainActivity app) throws IOException {
  super(app);
  this.app = app;
  String html;
  try (InputStream input = app.getAssets().open("ProfilX-Kompozit.html");
       ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
   byte[] buffer = new byte[8192];
   for (int length; (length = input.read(buffer)) != -1;) bytes.write(buffer, 0, length);
   html = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
  }
  getSettings().setJavaScriptEnabled(true);
  getSettings().setDomStorageEnabled(true);
  getSettings().setAllowContentAccess(false);
  getSettings().setAllowFileAccess(false);
  getSettings().setBlockNetworkLoads(true);
  setBackgroundColor(0xff091625);
  setWebChromeClient(new WebChromeClient());
  setWebViewClient(new WebViewClient() {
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
  @JavascriptInterface public void print(String name) {
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow()) return;
    PrintManager manager = app.getSystemService(PrintManager.class);
    if (manager == null) {
     Toast.makeText(app, "PDF kaydetme ekranı açılamadı.", Toast.LENGTH_SHORT).show();
     return;
    }
    String document = "ProfilX Kompozit Kesim Planı".equals(name) ? name : "ProfilX Kompozit Derz Çizimi";
    manager.print(document, createPrintDocumentAdapter(document), null);
   });
  }

  @JavascriptInterface public void catalog(String url) {
   Uri target = Uri.parse(url);
   String host = target.getHost();
   if (!"https".equals(target.getScheme())
    || !("www.astareklam.com.tr".equals(host) || "saray.com".equals(host))) return;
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
