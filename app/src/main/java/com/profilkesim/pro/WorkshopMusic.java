package com.profilkesim.pro;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class WorkshopMusic extends Service {
 private static final String CHANNEL = "workshop_music";
 private static final String TITLE = "This Beat";
 private static final String ARTIST = "Robbero ft. Donnie Ozone";
 private static final String STOP = "com.profilkesim.pro.STOP_MUSIC";
 private static final String RELOAD = "com.profilkesim.pro.RELOAD_MUSIC";
 private static final String TRACK_URI = "personal_track_uri";
 private static WorkshopMusic current;
 private MediaPlayer player;
 private MediaSession session;
 private byte[] energy;
 private long nextRead;
 private float strength;

 static boolean enabled(Context context) {
  return context.getSharedPreferences(CHANNEL, MODE_PRIVATE).getBoolean("enabled", true);
 }

 static void setEnabled(Context context, boolean enabled) {
  context.getSharedPreferences(CHANNEL, MODE_PRIVATE).edit().putBoolean("enabled", enabled).apply();
  Intent service = new Intent(context, WorkshopMusic.class);
  if (!enabled) context.stopService(service);
  else if (current == null) {
   if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service);
   else context.startService(service);
  }
 }

 static boolean hasPersonalTrack(Context context) {
  return personalTrack(context) != null;
 }

 private static Uri personalTrack(Context context) {
  String uri = context.getSharedPreferences(CHANNEL, MODE_PRIVATE).getString(TRACK_URI, null);
  return uri == null ? null : Uri.parse(uri);
 }

 static void setPersonalTrack(Context context, Uri uri) {
  Uri previous = personalTrack(context);
  if (uri != null) {
   context.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
  }
  context.getSharedPreferences(CHANNEL, MODE_PRIVATE).edit()
   .putString(TRACK_URI, uri == null ? null : uri.toString()).apply();
  if (previous != null && !previous.equals(uri)) {
   try {
    context.getContentResolver().releasePersistableUriPermission(previous, Intent.FLAG_GRANT_READ_URI_PERMISSION);
   } catch (SecurityException ignored) { }
  }
  if (enabled(context)) {
   Intent service = new Intent(context, WorkshopMusic.class).setAction(RELOAD);
   if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service);
   else context.startService(service);
  }
 }

 static void startForOpening(Context context) {
  if (!enabled(context)) return;
  if (current == null) {
   setEnabled(context, true);
  } else {
   current.player.seekTo(0);
   current.nextRead = 0;
   current.strength = 0;
   current.player.start();
  }
 }

 static float pulse() {
  WorkshopMusic music = current;
  if (music == null || music.player == null || music.energy == null) return 0;
  long now = SystemClock.uptimeMillis();
  if (now >= music.nextRead) {
   int position = music.player.getCurrentPosition() / 50;
   float bass = position >= music.energy.length ? 0 : (music.energy[position] & 255) / 255f;
   music.strength = (float) Math.pow(bass, .73);
   music.nextRead = now + 32;
  }
  return music.strength;
 }

 @Override public int onStartCommand(Intent intent, int flags, int startId) {
  if (intent != null && STOP.equals(intent.getAction())) {
   setEnabled(this, false);
   return START_NOT_STICKY;
  }
  if (player != null && (intent == null || !RELOAD.equals(intent.getAction()))) return START_NOT_STICKY;
  releasePlayback();
  Uri personal = personalTrack(this);
  AudioAttributes attributes = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
   .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
  String title = personal == null ? TITLE : "Kişisel açılış müziği";
  String artist = personal == null ? ARTIST : "Cihazdan seçildi";
  NotificationManager manager = getSystemService(NotificationManager.class);
  if (Build.VERSION.SDK_INT >= 26) {
   manager.createNotificationChannel(new NotificationChannel(CHANNEL, "ProfilX müzik", NotificationManager.IMPORTANCE_LOW));
  }
  session = new MediaSession(this, CHANNEL);
  session.setCallback(new MediaSession.Callback() {
   @Override public void onStop() { setEnabled(WorkshopMusic.this, false); }
   @Override public void onPause() { onStop(); }
  });
  session.setMetadata(new MediaMetadata.Builder()
   .putString(MediaMetadata.METADATA_KEY_TITLE, title)
   .putString(MediaMetadata.METADATA_KEY_ARTIST, artist).build());
  session.setPlaybackState(new PlaybackState.Builder()
   .setActions(PlaybackState.ACTION_STOP | PlaybackState.ACTION_PAUSE)
   .setState(PlaybackState.STATE_PLAYING, 0, 1).build());
  session.setActive(true);
  PendingIntent open = PendingIntent.getActivity(this, 0,
   new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
   PendingIntent.FLAG_IMMUTABLE);
  PendingIntent stop = PendingIntent.getService(this, 1,
   new Intent(this, WorkshopMusic.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
  Notification.Builder notification = Build.VERSION.SDK_INT >= 26
   ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
  startForeground(1702, notification.setSmallIcon(android.R.drawable.ic_media_play)
   .setContentTitle(title).setContentText(artist).setContentIntent(open)
   .setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true)
   .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause, "Şarkıyı kapat", stop).build())
   .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0))
   .build());
  if (personal == null) {
   energy = readEnergy();
   player = MediaPlayer.create(this, R.raw.workshop_track, attributes, 0);
  } else {
   try {
    player = MediaPlayer.create(this, personal);
   } catch (SecurityException ignored) { }
   if (player == null) {
    android.widget.Toast.makeText(this, "Açılış müziği açılamadı. Dosyayı yeniden seç.", android.widget.Toast.LENGTH_LONG).show();
   }
  }
  if (player == null) {
   stopSelf();
   return START_NOT_STICKY;
  }
  player.setOnErrorListener((failed, what, extra) -> {
   stopSelf();
   return true;
  });
  player.setLooping(true);
  player.start();
  current = this;
  return START_NOT_STICKY;
 }

 private byte[] readEnergy() {
  try (InputStream in = getResources().openRawResource(R.raw.workshop_energy);
       ByteArrayOutputStream out = new ByteArrayOutputStream()) {
   byte[] buffer = new byte[4096];
   for (int size; (size = in.read(buffer)) != -1;) out.write(buffer, 0, size);
   return out.toByteArray();
  } catch (IOException ignored) {
   return null;
  }
 }

 private void releasePlayback() {
  if (current == this) current = null;
  if (player != null) player.release();
  if (session != null) session.release();
  player = null;
  session = null;
  energy = null;
  nextRead = 0;
  strength = 0;
 }

 @Override public void onDestroy() {
  releasePlayback();
  if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
  else stopForeground(true);
  super.onDestroy();
 }

 @Override public IBinder onBind(Intent intent) { return null; }
}
