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
 private static final String WORKSPACE_PAGE = ORIGIN + "workspace.html";
 private static final String TAMBALKON_LANDSCAPE = "ProfilX-Tambalkon-DisMekan.webp";
 private static final java.util.regex.Pattern WORKSPACE_SCRIPT =
  java.util.regex.Pattern.compile("<script src=\"(ProfilX-[A-Za-z]+\\.js)\"></script>");
 private final MainActivity app;
 private static final java.util.concurrent.ExecutorService PROJECT_REQUESTS = java.util.concurrent.Executors.newSingleThreadExecutor();
 private int activeCount = -1;
 private android.webkit.PermissionRequest cameraRequest;
 private final Runnable animate = new Runnable() {
  @Override public void run() {
   if (!isAttachedToWindow() || getWindowVisibility() != VISIBLE) return;
   float bass = InterfaceMotion.enabled(app) ? WorkshopMusic.pulse() : 0;
   evaluateJavascript("window.setBass && window.setBass(" + bass + ")", null);
   postDelayed(this, 80);
  }
 };

 void pdfStatus(String message, boolean running, boolean failed) {
  if (isAttachedToWindow()) evaluateJavascript("window.showProfilXPdfStatus && window.showProfilXPdfStatus("
   + org.json.JSONObject.quote(message) + "," + running + "," + failed + ")", null);
 }

 CompositeWorkspace(MainActivity app, String mode, String snapshot) throws IOException {
  super(app);
  this.app = app;
  String html = readAsset("ProfilX-Kompozit.html");
  java.util.regex.Matcher scripts = WORKSPACE_SCRIPT.matcher(html);
  StringBuffer workspace = new StringBuffer(html.length());
  while (scripts.find()) {
   String script = readAsset(scripts.group(1));
   scripts.appendReplacement(workspace, java.util.regex.Matcher.quoteReplacement("<script>\n" + script + "\n</script>"));
  }
  scripts.appendTail(workspace);
  html = workspace.toString();
  html = html.replace("</html>", "<script>window.openProfilXWorkspace(" + org.json.JSONObject.quote(mode) + ");</script></html>");
  getSettings().setJavaScriptEnabled(true);
  getSettings().setDomStorageEnabled(true);
  getSettings().setAllowContentAccess(false);
  getSettings().setAllowFileAccess(false);
  final byte[] page = html.getBytes(StandardCharsets.UTF_8);
  setBackgroundColor(0xff091625);
  setWebChromeClient(new WebChromeClient() {
   @Override public void onPermissionRequest(android.webkit.PermissionRequest request) {
    app.runOnUiThread(() -> {
     Uri origin = request.getOrigin();
     String video = android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE;
     if (!mode.matches("project|screen-project|zip-project|drawing-setup|optimization-setup") || !isAttachedToWindow() || !AccessGate.isUnlocked(app)
      || !"https".equals(origin.getScheme()) || !"composite.profilx.invalid".equals(origin.getAuthority())
      || request.getResources().length != 1 || !video.equals(request.getResources()[0])
      || cameraRequest != null) {
      request.deny();
      return;
     }
     cameraRequest = request;
     app.requestMontageCameraPermission(granted -> {
      if (cameraRequest != request) return;
      cameraRequest = null;
      if (granted && isAttachedToWindow() && AccessGate.isUnlocked(app)) request.grant(new String[]{video});
      else request.deny();
     });
    });
   }

   @Override public void onPermissionRequestCanceled(android.webkit.PermissionRequest request) {
    if (cameraRequest == request) cameraRequest = null;
   }
  });
  setWebViewClient(new WebViewClient() {
   private boolean restored;

   @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
    if (request.isForMainFrame() && "GET".equals(request.getMethod()) && WORKSPACE_PAGE.equals(request.getUrl().toString())) {
     return new android.webkit.WebResourceResponse("text/html", "UTF-8", new java.io.ByteArrayInputStream(page));
    }
    if (!request.isForMainFrame() && "GET".equals(request.getMethod())
       && (ORIGIN + TAMBALKON_LANDSCAPE).equals(request.getUrl().toString())) {
     try {
      return new android.webkit.WebResourceResponse("image/webp", null, app.getAssets().open(TAMBALKON_LANDSCAPE));
     } catch (IOException ignored) {}
    }
    return new android.webkit.WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden",
     java.util.Collections.emptyMap(), new java.io.ByteArrayInputStream(new byte[0]));
   }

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
  loadUrl(WORKSPACE_PAGE);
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

 void stopMontageCamera() {
  if (cameraRequest == null) evaluateJavascript("typeof ProfilXProjects!=='undefined' && ProfilXProjects.leave()", null);
 }

 @Override protected void onDetachedFromWindow() {
  if (cameraRequest != null) {
   cameraRequest.deny();
   cameraRequest = null;
  }
  removeCallbacks(animate);
  super.onDetachedFromWindow();
 }

 private String historyKind(String mode) {
  if (mode == null) return null;
  switch (mode) {
   case "project": return "Proje ve montaj";
   case "opt": return "Kompozit optimizasyonu";
   case "draw": return "Kompozit çizimi";
   case "balcony": return "Cam balkon çizimi";
   case "pvc": return "PVC çizimi";
   case "thermal": return "Isı yalıtımlı doğrama çizimi";
   default: return null;
  }
 }

 private final class Actions {
  @JavascriptInterface public void saveProjectDraft(String folder, String snapshot) {
   saveWorkspaceOperation("project", folder, snapshot, true);
  }

  @JavascriptInterface public void saveOperation(String mode, String folder, String snapshot) {
   saveWorkspaceOperation(mode, folder, snapshot, false);
  }

  private void saveWorkspaceOperation(String mode, String folder, String snapshot, boolean quiet) {
   String kind = historyKind(mode);
   if (kind == null || snapshot == null) return;
   final String historyId;
   try {
    org.json.JSONObject state = new org.json.JSONObject(snapshot);
    String id = state.optString("id");
    if ("project".equals(mode) && !id.matches("[0-9a-f-]{36}")) return;
    historyId = "project".equals(mode) ? "project:" + id : null;
   } catch (org.json.JSONException error) { return; }
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    android.os.Bundle state = new android.os.Bundle();
    state.putString("workspaceMode", mode);
    state.putString("workspaceSnapshot", snapshot);
    app.saveNamedHistory(historyId, kind, folder == null ? "" : folder, state);
    if (!quiet) Toast.makeText(app, "Geçmişe kaydedildi.", Toast.LENGTH_SHORT).show();
   });
  }

  @JavascriptInterface public void pickShopPhoto() { choosePhoto(false, false); }
  @JavascriptInterface public void pickStudioPhoto() { choosePhoto(true, false); }
  @JavascriptInterface public void captureStudioPhoto() { choosePhoto(true, true); }

  private void choosePhoto(boolean studio, boolean camera) {
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    MainActivity.PhotoResult<Uri> picked = uri -> new Thread(() -> {
     String result = "null";
     try {
      android.graphics.Bitmap photo = app.decodeSampledPhoto(uri);
      if (photo == null) throw new IOException("Could not decode image");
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
      if (isAttachedToWindow()) evaluateJavascript((studio ? "ProfilXProjects.photo(" : "window.loadProfilXShopPhoto(")
       + payload + ")", null);
     });
    }, "OptiProfil project photo").start();
    if (camera) app.captureProjectPhoto(picked);
    else app.pickGeminiPhoto(picked);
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

  @JavascriptInterface public String joineryDrawingBrands(String system) {
   TemaCatalog.Series[] choices = MainActivity.joineryDrawingChoices(system);
   if (choices.length == 0) return "";
   org.json.JSONArray result = new org.json.JSONArray();
   for (TemaCatalog.Series choice : choices) {
    org.json.JSONObject item = new org.json.JSONObject();
    try {
     item.put("name", choice.displayTitle());
     item.put("value", choice.name());
    } catch (org.json.JSONException impossible) {
     throw new IllegalStateException(impossible);
    }
    result.put(item);
   }
   return result.toString();
  }

  @JavascriptInterface public void openConfiguredJoineryDrawing(String system, String brand) {
   app.runOnUiThread(() -> {
    if (isAttachedToWindow() && AccessGate.isUnlocked(app)) app.openConfiguredJoineryDrawing(system, brand);
   });
  }

  @JavascriptInterface public void openDealerManufacturing() {
   app.runOnUiThread(() -> {
    if (isAttachedToWindow() && AccessGate.isUnlocked(app)) app.openDealerManufacturingFromDrawing();
   });
  }

  @JavascriptInterface public void openCutOptimization(boolean fromPhoto) {
   app.runOnUiThread(() -> {
    if (isAttachedToWindow() && AccessGate.isUnlocked(app)) app.openCutOptimization(fromPhoto);
   });
  }

  @JavascriptInterface public void openDrawingEditor(String system) {
   app.runOnUiThread(() -> {
    if (isAttachedToWindow() && AccessGate.isUnlocked(app)) {
     app.openSelectedDrawingEditor(system, () -> app.openProjectStudio(null, app::home));
    }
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
     pdfStatus("PDF kaydetme ekranı açılamadı.", false, true);
     Toast.makeText(app, "PDF kaydetme ekranı açılamadı.", Toast.LENGTH_SHORT).show();
     return;
    }
    String document;
    switch (name == null ? "" : name) {
     case "OptiProfil Kompozit Kesim Planı":
     case "OptiProfil Kompozit İmalat Raporu":
     case "OptiProfil 1-1 Şablon":
     case "OptiProfil Cam Balkon":
     case "OptiProfil PVC Doğrama":
     case "OptiProfil Isı Yalıtımlı Doğrama":
     case "OptiProfil Montaj Önizlemesi":
     case "OptiProfil Fiyat Teklifi":
     case "OptiProfil Cam Siparişi":
     case "OptiProfil İmalat ve Kesim Planı":
      document = name;
      break;
     default:
      document = "OptiProfil Kompozit Derz Çizimi";
    }
    boolean[] finished = {false};
    try {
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
      pdfStatus("PDF oluşturuluyor…", true, false);
      delegate.onWrite(pages, destination, signal, callback);
     }
     @Override public void onFinish() {
      finished[0] = true;
      delegate.onFinish();
      pdfStatus("", false, false);
      evaluateJavascript("window.clearProfilXPrint && window.clearProfilXPrint()", null);
     }
    }, "OptiProfil 1-1 Şablon".equals(document)
      ? new android.print.PrintAttributes.Builder()
         .setMediaSize(android.print.PrintAttributes.MediaSize.ISO_A4).build() : null);
    if (!finished[0]) pdfStatus("PDF kaydetme ekranı açıldı.", false, false);
    } catch (RuntimeException error) {
     pdfStatus("PDF kaydetme ekranı açılamadı.", false, true);
     evaluateJavascript("window.clearProfilXPrint && window.clearProfilXPrint()", null);
    }
   });
  }

  @JavascriptInterface public void saveMeasureSvg(String request, String name, String content) {
   if (request == null || !request.matches("[0-9]{1,16}")) return;
   app.runOnUiThread(() -> {
    if (isAttachedToWindow() && AccessGate.isUnlocked(app)) {
     app.saveMeasureSvg(name, content, (message, failed) -> {
      if (!isAttachedToWindow()) return;
      evaluateJavascript("window.showProfilXMeasureExport && window.showProfilXMeasureExport("
       + org.json.JSONObject.quote(request) + "," + org.json.JSONObject.quote(message) + "," + failed + ")", null);
     });
    }
   });
  }

  @JavascriptInterface public void saveWorkspacePdf(String name, String encoded) {
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    app.saveWorkspacePdf(name, encoded, CompositeWorkspace.this);
   });
  }

  @JavascriptInterface public void studioDealerAccess(String request) {
   if (request == null || !request.matches("[0-9]{1,12}")) return;
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    String account = app.historyAccount();
    app.verifyStudioDealer("Albert Genau 3B tasarım", "Çizime devam et", () -> {
     boolean valid = isAttachedToWindow() && AccessGate.isUnlocked(app)
      && java.util.Objects.equals(account, app.historyAccount());
     deliverProjectResult(request, valid ? "true" : "false", null);
    }, () -> deliverProjectResult(request, "false", null));
   });
  }

  @JavascriptInterface public void studioDrawingOptions(String request) {
   if (request == null || !request.matches("[0-9]{1,12}")) return;
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    try {
     deliverProjectResult(request, app.studioDrawingOptions().toString(), null);
    } catch (org.json.JSONException error) {
     deliverProjectResult(request, "null", "Kayıtlı çizimler okunamadı.");
    }
   });
  }

  @JavascriptInterface public void studioDrawingImport(String request, String id) {
   if (request == null || !request.matches("[0-9]{1,12}") || id == null) return;
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    app.importStudioDrawing(id, drawing -> deliverProjectResult(request, drawing.toString(), null),
     message -> deliverProjectResult(request, "null", message));
   });
  }

  @JavascriptInterface public void studioApprovedProject(String request, String token) {
   if (request == null || !request.matches("[0-9]{1,12}") || token == null || !token.matches("[A-Za-z0-9_-]{32}")) return;
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    String snapshot = app.approvedProjectSnapshot(token);
    deliverProjectResult(request, snapshot == null ? "null" : org.json.JSONObject.quote(snapshot), null);
   });
  }

  @JavascriptInterface public void projectRequest(String id, String raw) {
   accountRequest(id, raw, false);
  }

  @JavascriptInterface public void customerRequest(String id, String raw) {
   accountRequest(id, raw, true);
  }

  @JavascriptInterface public void openCustomerWhatsApp(String digits) {
   openCustomerQuoteWhatsApp(digits, "");
  }

  @JavascriptInterface public void openCustomerQuoteWhatsApp(String digits, String message) {
   if (digits == null || !digits.matches("[1-9][0-9]{7,14}") || message == null || message.length() > 1800) return;
   Uri.Builder target = new Uri.Builder().scheme("https").authority("wa.me").appendPath(digits);
   if (!message.isEmpty()) target.appendQueryParameter("text", message);
   app.runOnUiThread(() -> {
    if (isAttachedToWindow() && AccessGate.isUnlocked(app)) {
     openExternal(target.build());
    }
   });
  }

  private void accountRequest(String id, String raw, boolean customers) {
   if (id == null || !id.matches("[0-9]{1,12}") || raw == null) return;
   byte[] request = raw.getBytes(StandardCharsets.UTF_8);
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    String account = app.historyAccount();
    String origin = BuildConfig.ACCESS_ORIGIN;
    String endpoint = origin + (customers ? "/api/customers" : "/api/project-share");
    String cookies = android.webkit.CookieManager.getInstance().getCookie(endpoint);
    if (account == null || cookies == null) {
     deliverAccountResult(id, "null", "OptiProfil hesabınızla giriş yapın.", customers);
     return;
    }
    if (request.length > (customers ? 16384 : 8 * 1024 * 1024)) {
     deliverAccountResult(id, "null", customers ? "Kayıt bilgileri çok uzun." : "Önizleme veya video dosyası çok büyük.", customers);
     return;
    }
    PROJECT_REQUESTS.execute(() -> {
     javax.net.ssl.HttpsURLConnection connection = null;
     String data = "null", error = null;
     try {
      connection = (javax.net.ssl.HttpsURLConnection) new java.net.URL(endpoint).openConnection();
      connection.setInstanceFollowRedirects(false);
      connection.setConnectTimeout(10000);
      connection.setReadTimeout(75000);
      connection.setRequestMethod("POST");
      connection.setDoOutput(true);
      connection.setFixedLengthStreamingMode(request.length);
      connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
      connection.setRequestProperty("Origin", origin);
      connection.setRequestProperty("Cookie", cookies);
      connection.setRequestProperty("X-ProfilX-Account", account);
      try (java.io.OutputStream output = connection.getOutputStream()) { output.write(request); }
      int code = connection.getResponseCode();
      if (code == 200) {
       try (InputStream input = connection.getInputStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
        byte[] buffer = new byte[4096];
        for (int n; (n = input.read(buffer)) != -1;) {
         if (bytes.size() + n > 512 * 1024) throw new IOException("Account response too large");
         bytes.write(buffer, 0, n);
        }
        data = new org.json.JSONObject(bytes.toString("UTF-8")).toString();
       }
      } else if (customers) {
       error = customerRequestError(code);
      } else {
       switch (code) {
        case 401: case 403: error = "OptiProfil oturumu doğrulanamadı."; break;
        case 404: error = "Bağlantı bulunamadı veya süresi doldu."; break;
        case 413: error = "Önizleme veya video dosyası çok büyük."; break;
        case 429: error = "Çok sık bağlantı oluşturuldu."; break;
        case 507: error = "Aktif bağlantı kotası doldu."; break;
        default: error = "Proje bağlantısı hazırlanamadı.";
       }
      }
     } catch (IOException | org.json.JSONException | RuntimeException problem) {
      error = customers ? "Kayıt sunucusuna ulaşılamadı." : "Proje sunucusuna ulaşılamadı.";
     } finally {
      if (connection != null) connection.disconnect();
     }
     String result = data, message = error;
     app.runOnUiThread(() -> {
      if (account.equals(app.historyAccount()) && AccessGate.isUnlocked(app)) {
       deliverAccountResult(id, result, message, customers);
      } else {
       deliverAccountResult(id, "null", "OptiProfil oturumu değişti. Tekrar giriş yapın.", customers);
      }
     });
    });
   });
  }

  private String customerRequestError(int code) {
   switch (code) {
    case 400: return "Ad ve telefon bilgilerini kontrol edin.";
    case 401: case 403: return "OptiProfil oturumu doğrulanamadı.";
    case 404: return "Kayıtlı müşteri bulunamadı.";
    case 409: return "Kayıt başka bir cihazda güncellendi. Listeyi yenileyip yeniden açın.";
    case 413: return "Kayıt bilgileri çok uzun.";
    case 429: return "Çok sık kayıt yapıldı. Bir süre sonra tekrar deneyin.";
    case 503: return "Kayıt sunucusu şu anda kullanılamıyor.";
    case 507: return "Hesabınızın kayıt kapasitesi doldu.";
    default: return "Kayıt işlemi tamamlanamadı.";
   }
  }

  private void deliverAccountResult(String id, String json, String error, boolean customers) {
   if (!customers) {
    deliverProjectResult(id, json, error);
    return;
   }
   if (!isAttachedToWindow()) return;
   evaluateJavascript("ProfilXCustomers.response(" + org.json.JSONObject.quote(id) + "," + json
    + "," + (error == null ? "null" : org.json.JSONObject.quote(error)) + ")", null);
  }

  private void deliverProjectResult(String id, String json, String error) {
   if (!isAttachedToWindow()) return;
   evaluateJavascript("ProfilXProjects.response(" + org.json.JSONObject.quote(id) + "," + json
    + "," + (error == null ? "null" : org.json.JSONObject.quote(error)) + ")", null);
  }

  @JavascriptInterface public void saveStudioClip(String mime, String encoded) {
   if (!("video/webm".equals(mime) || "video/mp4".equals(mime)) || encoded == null || encoded.length() > 20 * 1024 * 1024) {
    app.runOnUiThread(() -> Toast.makeText(app, "Video biçimi veya dosya boyutu desteklenmiyor.", Toast.LENGTH_LONG).show());
    return;
   }
   try {
    byte[] clip = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT);
    boolean valid = clip.length >= 12 && ("video/webm".equals(mime)
     ? (clip[0] & 255) == 0x1a && (clip[1] & 255) == 0x45 && (clip[2] & 255) == 0xdf && (clip[3] & 255) == 0xa3
     : clip[4] == 'f' && clip[5] == 't' && clip[6] == 'y' && clip[7] == 'p');
    if (!valid) throw new IllegalArgumentException("Invalid montage clip");
    app.runOnUiThread(() -> {
     if (isAttachedToWindow() && AccessGate.isUnlocked(app)) app.saveMontageClip(mime, clip);
    });
   } catch (IllegalArgumentException error) {
    app.runOnUiThread(() -> Toast.makeText(app, "Video dosyası doğrulanamadı.", Toast.LENGTH_LONG).show());
   }
  }

  @JavascriptInterface public void shareStudioLink(String url) {
   if (!validProjectUrl(url, "/project-share/[A-Za-z0-9_-]{32}")) return;
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
     .putExtra(Intent.EXTRA_TEXT, url);
    app.startActivity(Intent.createChooser(send, "Proje onay bağlantısını paylaş"));
   });
  }

  @JavascriptInterface public void openStudioAr(String url) {
   if (!validProjectUrl(url, "/project-model/[A-Za-z0-9_-]{32}\\.glb")) return;
   app.runOnUiThread(() -> {
    if (!isAttachedToWindow() || !AccessGate.isUnlocked(app)) return;
    if (launchSceneViewer(url, "ar_only", "com.google.ar.core")) {
     evaluateJavascript("ProfilXProjects.arResult('ar')", null);
    } else if (launchSceneViewer(url, "ar_preferred", "com.google.android.googlequicksearchbox")) {
     evaluateJavascript("ProfilXProjects.arResult('3d')", null);
    } else {
     evaluateJavascript("ProfilXProjects.arResult('unavailable')", null);
     Toast.makeText(app, "AR görüntüleyici kullanılamıyor. Kamerada göster seçeneğiyle devam edebilirsiniz.", Toast.LENGTH_LONG).show();
    }
   });
  }

  private boolean launchSceneViewer(String url, String mode, String packageName) {
   Uri viewer = new Uri.Builder().scheme("https").authority("arvr.google.com")
    .path("/scene-viewer/1.0").appendQueryParameter("file", url).appendQueryParameter("mode", mode)
    .appendQueryParameter("enable_vertical_placement", "true").build();
   try {
    app.startActivity(new Intent(Intent.ACTION_VIEW, viewer).setPackage(packageName));
    return true;
   } catch (ActivityNotFoundException | SecurityException unavailable) {
    return false;
   }
  }

  private boolean validProjectUrl(String url, String pattern) {
   if (url == null) return false;
   Uri origin = Uri.parse(BuildConfig.ACCESS_ORIGIN), target = Uri.parse(url);
   String path = target.getPath();
   return "https".equals(target.getScheme()) && java.util.Objects.equals(origin.getAuthority(), target.getAuthority())
    && target.getUserInfo() == null && target.getQuery() == null && target.getFragment() == null
    && path != null && path.matches(pattern);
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
