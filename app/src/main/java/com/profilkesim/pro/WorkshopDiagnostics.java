package com.profilkesim.pro;

import android.webkit.CookieManager;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONException;
import org.json.JSONObject;

final class WorkshopDiagnostics {
 private static final Set<String> reported = ConcurrentHashMap.newKeySet();
 private static boolean installed;

 private WorkshopDiagnostics() {}

 static synchronized void install() {
  if (installed || BuildConfig.ACCESS_ORIGIN.isEmpty()) return;
  Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
  if (previous == null) return;
  installed = true;
  Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
   try {
    Thread worker = send("unexpected");
    if (worker != null) worker.join(650);
   } catch (InterruptedException interrupted) {
    Thread.currentThread().interrupt();
   } finally {
    previous.uncaughtException(thread, error);
   }
  });
 }

 static Thread send(String operation) {
  if (BuildConfig.ACCESS_ORIGIN.isEmpty() || !reported.add(operation)) return null;
  Thread worker = new Thread(() -> post(operation), "profilx-diagnostic");
  worker.setDaemon(true);
  worker.start();
  return worker;
 }

 private static void post(String operation) {
  HttpURLConnection request = null;
  try {
   String origin = BuildConfig.ACCESS_ORIGIN;
   String endpoint = origin + "/api/diagnostic";
   String cookies = CookieManager.getInstance().getCookie(endpoint);
   if (cookies == null || cookies.isEmpty()) return;
   byte[] body = new JSONObject().put("platform", "android").put("operation", operation)
    .put("release", BuildConfig.VERSION_NAME).toString().getBytes(StandardCharsets.UTF_8);
   request = (HttpURLConnection) new URL(endpoint).openConnection();
   request.setInstanceFollowRedirects(false);
   request.setConnectTimeout(1800);
   request.setReadTimeout(2000);
   request.setRequestMethod("POST");
   request.setDoOutput(true);
   request.setRequestProperty("Origin", origin);
   request.setRequestProperty("Cookie", cookies);
   request.setRequestProperty("Content-Type", "application/json");
   request.setFixedLengthStreamingMode(body.length);
   try (java.io.OutputStream stream = request.getOutputStream()) { stream.write(body); }
   request.getResponseCode();
  } catch (IOException | JSONException | RuntimeException ignored) {
   // A failed diagnostic must leave the current operation unaffected.
  } finally {
   if (request != null) request.disconnect();
  }
 }
}
