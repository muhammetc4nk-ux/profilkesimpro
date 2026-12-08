package com.profilkesim.pro;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.widget.Button;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class WorkshopMusic {
 private static final String PREFERENCES = "workshop_music";
 private static final Handler MAIN = new Handler(Looper.getMainLooper());
 private static final ExecutorService ANALYSIS = Executors.newSingleThreadExecutor();
 private static final WorkshopMusic MUSIC = new WorkshopMusic();

 private MediaPlayer player;
 private byte[] energy;
 private boolean foreground;
 private boolean callAudioActive;
 private int generation;
 private int resumeAt;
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
 static boolean hasPersonalTrack(Context context) {
  return personalTrack(context).isFile();
 }

 private static File personalTrack(Context context) {
  return new File(context.getNoBackupFilesDir(), "profilx-opening-music.mp3");
 }

 static void importPersonalTrack(Context context, Uri source) throws IOException {
  File target = personalTrack(context);
  File temporary = File.createTempFile("opening-music-", ".mp3", target.getParentFile());
  try {
   try (InputStream input = context.getContentResolver().openInputStream(source);
        FileOutputStream output = new FileOutputStream(temporary)) {
    if (input == null) throw new IOException("Unable to open selected track");
    byte[] buffer = new byte[16384];
    for (int read; (read = input.read(buffer)) != -1;) output.write(buffer, 0, read);
   }
   MediaMetadataRetriever metadata = new MediaMetadataRetriever();
   try {
    metadata.setDataSource(temporary.getAbsolutePath());
    if (!"yes".equals(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))) {
     throw new IOException("Selected file has no audio");
    }
   } finally {
    metadata.release();
   }
   synchronized (WorkshopMusic.class) {
    Os.rename(temporary.getAbsolutePath(), target.getAbsolutePath());
    bassFile(context).delete();
   }
  } catch (ErrnoException | RuntimeException error) {
   throw new IOException("Unable to import opening music", error);
  } finally {
   temporary.delete();
  }
 }

 static void clearPersonalTrack(Context context) {
  synchronized (WorkshopMusic.class) {
   personalTrack(context).delete();
   bassFile(context).delete();
  }
  reload(context);
 }


 static void reload(Context context) {
  MUSIC.release(false);
  if (MUSIC.foreground && enabled(context)) MUSIC.play(context.getApplicationContext());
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
  File file = personalTrack(context);
  boolean personal = file.isFile();
  AudioAttributes attributes = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
   .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
  try {
   player = personal ? MediaPlayer.create(context, Uri.fromFile(file))
    : MediaPlayer.create(context, R.raw.workshop_track, attributes, 0);
   if (player == null) throw new IllegalStateException("Audio unavailable");
   player.setOnErrorListener((failed, what, extra) -> {
    if (player == failed) release(false);
    return true;
   });
   player.setLooping(true);
   if (resumeAt > 0) player.seekTo(Math.min(resumeAt, Math.max(0, player.getDuration() - 1)));
   player.start();
   if (personal) analyzePersonal(context, file);
   else energy = readEnergy(context);
  } catch (RuntimeException failed) {
   release(false);
   android.widget.Toast.makeText(context, "Açılış müziği açılamadı. Dosyayı yeniden seçin.",
    android.widget.Toast.LENGTH_LONG).show();
  }
 }

 private static File bassFile(Context context) {
  return new File(context.getNoBackupFilesDir(), "profilx-opening-bass-v1.bin");
 }

 private void analyzePersonal(Context context, File file) {
  int request = generation;
  long length = file.length(), modified = file.lastModified();
  ANALYSIS.execute(() -> {
   byte[] result;
   try {
    File cache = bassFile(context);
    if (cache.isFile() && cache.lastModified() >= modified) {
     result = readEnergy(new java.io.FileInputStream(cache));
    } else {
     result = WorkshopBass.analyze(file);
     if (result.length > 0 && file.length() == length && file.lastModified() == modified) {
      File temporary = File.createTempFile("opening-bass-", ".bin", cache.getParentFile());
      try {
       try (FileOutputStream out = new FileOutputStream(temporary)) { out.write(result); }
       synchronized (WorkshopMusic.class) {
        if (file.length() == length && file.lastModified() == modified) {
         Os.rename(temporary.getAbsolutePath(), cache.getAbsolutePath());
        }
       }
      } finally {
       temporary.delete();
      }
     }
    }
   } catch (IOException | ErrnoException | RuntimeException error) {
    return;
   }
   byte[] ready = result;
   MAIN.post(() -> {
    if (generation == request && player != null) energy = ready;
   });
  });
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
  generation++;
  if (!keepPosition) resumeAt = 0;
  if (player != null) {
   if (keepPosition) {
    try { resumeAt = player.getCurrentPosition(); }
    catch (IllegalStateException ignored) { resumeAt = 0; }
   }
   player.release();
  }
  player = null;
  energy = null;
  nextRead = 0;
  strength = 0;
 }
}
