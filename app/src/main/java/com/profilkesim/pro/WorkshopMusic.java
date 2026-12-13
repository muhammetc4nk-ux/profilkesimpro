package com.profilkesim.pro;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.SystemClock;
import android.widget.Button;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

final class WorkshopMusic {
 private static final String PREFERENCES = "workshop_music";
 private static final int INTRO_CUE_MS = 48_150;
 private static final WorkshopMusic MUSIC = new WorkshopMusic();

 private MediaPlayer player;
 private byte[] energy;
 private boolean foreground;
 private boolean callAudioActive;
 private int resumeAt = INTRO_CUE_MS;
 private long nextRead;
 private float strength;

 private WorkshopMusic() {}

 static boolean enabled(Context context) {
  return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean("enabled", true);
 }

 static Button toggleButton(Context context) {
  Button control = new Button(context);
  control.setAllCaps(false);
  control.setText(enabled(context) ? "Müziği kapat" : "Müziği aç");
  control.setOnClickListener(view -> {
   boolean next = !enabled(context);
   setEnabled(context, next);
   control.setText(next ? "Müziği kapat" : "Müziği aç");
  });
  return control;
 }

 static void setEnabled(Context context, boolean enabled) {
  context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean("enabled", enabled).apply();
  if (enabled && MUSIC.foreground) MUSIC.play(context.getApplicationContext());
  else if (!enabled) MUSIC.release(false);
 }

 static void enterForeground(Context context) {
  MUSIC.foreground = true;
  if (enabled(context)) MUSIC.play(context.getApplicationContext());
 }

 static void setCallAudioActive(Context context, boolean active) {
  if (MUSIC.callAudioActive == active) return;
  MUSIC.callAudioActive = active;
  if (active) MUSIC.release(true);
  else if (MUSIC.foreground && enabled(context)) MUSIC.play(context.getApplicationContext());
 }

 static void leaveForeground() {
  MUSIC.foreground = false;
  MUSIC.release(true);
 }
 static float pulse() {
  if (MUSIC.player == null || MUSIC.energy == null || !MUSIC.player.isPlaying()) return 0;
  long now = SystemClock.uptimeMillis();
  if (now >= MUSIC.nextRead) {
   int position = MUSIC.player.getCurrentPosition() / 50;
   float bass = position >= MUSIC.energy.length ? 0 : (MUSIC.energy[position] & 255) / 255f;
   MUSIC.strength = (float) Math.pow(bass, .73);
   MUSIC.nextRead = now + 32;
  }
  return MUSIC.strength;
 }

 private void play(Context context) {
  if (player != null || callAudioActive) return;
  AudioAttributes attributes = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
   .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
  try {
   player = MediaPlayer.create(context, R.raw.workshop_track, attributes, 0);
   if (player == null) throw new IllegalStateException("Audio unavailable");
   player.setOnErrorListener((failed, what, extra) -> {
    if (player == failed) release(false);
    return true;
   });
   player.setLooping(true);
   energy = readEnergy(context);
   int startAt = Math.min(resumeAt, Math.max(0, player.getDuration() - 1));
   if (startAt == 0) player.start();
   else {
    player.setOnSeekCompleteListener(ready -> {
     if (player != ready) return;
     ready.setOnSeekCompleteListener(null);
     ready.start();
    });
    if (android.os.Build.VERSION.SDK_INT >= 26) player.seekTo(startAt, MediaPlayer.SEEK_CLOSEST);
    else player.seekTo(startAt);
   }
  } catch (RuntimeException failed) {
   release(false);
   android.widget.Toast.makeText(context, "Açılış müziği açılamadı.",
    android.widget.Toast.LENGTH_LONG).show();
  }
 }

 private static byte[] readEnergy(Context context) {
  try {
   return readEnergy(context.getResources().openRawResource(R.raw.workshop_energy));
  } catch (IOException ignored) {
   return null;
  }
 }

 private static byte[] readEnergy(InputStream source) throws IOException {
  try (InputStream in = source; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
   byte[] buffer = new byte[4096];
   for (int size; (size = in.read(buffer)) != -1;) out.write(buffer, 0, size);
   return out.toByteArray();
  }
 }

 private void release(boolean keepPosition) {
  if (!keepPosition) resumeAt = INTRO_CUE_MS;
  if (player != null) {
   if (keepPosition) {
    try { if (player.isPlaying()) resumeAt = player.getCurrentPosition(); }
    catch (IllegalStateException ignored) { resumeAt = INTRO_CUE_MS; }
   }
   player.release();
  }
  player = null;
  energy = null;
  nextRead = 0;
  strength = 0;
 }
}
