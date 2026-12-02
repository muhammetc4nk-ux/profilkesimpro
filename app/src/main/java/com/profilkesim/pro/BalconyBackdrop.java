package com.profilkesim.pro;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Matrix;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import java.io.IOException;

final class BalconyBackdrop extends FrameLayout implements TextureView.SurfaceTextureListener {
 enum Scene { LOGIN, HOME, WORK }
 enum HomeStyle {
  WORKSHOP("Alüminyum atölyesi"), SEA("Cam balkon ve deniz"), PLAIN("Sade koyu arka plan");

  final String label;
  HomeStyle(String label) { this.label = label; }

  static HomeStyle saved(Context context) {
   String value = context.getSharedPreferences("workshop-appearance", Context.MODE_PRIVATE)
    .getString("home-background", WORKSHOP.name());
   try { return valueOf(value); }
   catch (IllegalArgumentException error) { return WORKSHOP; }
  }

  void save(Context context) {
   context.getSharedPreferences("workshop-appearance", Context.MODE_PRIVATE)
    .edit().putString("home-background", name()).apply();
  }
 }
 private final TextureView video;
 private final ImageView poster;
 private Bitmap seaPoster,workshopPoster;
 private Scene scene;
 private HomeStyle homeStyle;
 private final View tint;
 private MediaPlayer player;
 private Surface surface;
 private int videoWidth, videoHeight, resumePosition;
 private boolean active, prepared, unavailable;

 BalconyBackdrop(Context context) {
  super(context);
  setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
  setBackground(ProfilXVisuals.panel(context,ProfilXVisuals.NIGHT,ProfilXVisuals.STEEL,0,0));
  poster=new ImageView(context);
  poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
  addView(poster,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
  video = new TextureView(context);
  video.setSurfaceTextureListener(this);
  video.setAlpha(0f);
  video.setVisibility(View.GONE);
  addView(video, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
  tint = new View(context);
  addView(tint, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
  setScene(Scene.WORK);
 }

 void setScene(Scene next) {
  HomeStyle style = next == Scene.HOME ? HomeStyle.saved(getContext()) : null;
  if (scene == next && homeStyle == style) return;
  scene=next;
  homeStyle=style;
  if (next == Scene.LOGIN || style == HomeStyle.SEA) {
   if(seaPoster==null)seaPoster=load("ProfilX-Deniz.webp");
   poster.setImageBitmap(seaPoster);
  } else if (style == HomeStyle.WORKSHOP) {
   if(workshopPoster==null)workshopPoster=load("ProfilX-Atolye.webp");
   poster.setImageBitmap(workshopPoster);
  }else poster.setImageDrawable(null);
  int[] colors=next==Scene.LOGIN?new int[]{0x70051219,0x22071922,0x98071019}
   :style!=null&&style!=HomeStyle.PLAIN?new int[]{0x8209151b,0x38091620,0xc509151e}
   :new int[]{0x440a1820,0xaa0b1924,0xdd0a161e};
  tint.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,colors));
  if(next!=Scene.LOGIN){
   releaseVideo();
   video.setVisibility(View.GONE);
  }else{
   video.setVisibility(View.VISIBLE);
   if(active)startVideo();
  }
 }

 private Bitmap load(String name) {
  try(java.io.InputStream stream=getResources().getAssets().open(name)){
   return BitmapFactory.decodeStream(stream);
  }catch(IOException error){Log.w("BalconyBackdrop","Background asset missing",error);return null;}
 }

 void setActive(boolean active) {
  this.active = active;
  if (active) startVideo();
  else releaseVideo();
 }

 private void startVideo() {
  SurfaceTexture texture = video.getSurfaceTexture();
  if (scene!=Scene.LOGIN||!active || unavailable || player != null || !video.isAvailable() || texture == null) return;
  try (AssetFileDescriptor movie = getResources().openRawResourceFd(R.raw.balcony_seascape)) {
   if (movie == null) throw new IOException("Video resource is missing");
   surface = new Surface(texture);
   player = new MediaPlayer();
   player.setSurface(surface);
   player.setDataSource(movie.getFileDescriptor(), movie.getStartOffset(), movie.getLength());
   player.setVolume(0f, 0f);
   player.setOnVideoSizeChangedListener((source, width, height) -> {
    if (source != player) return;
    videoWidth = width;
    videoHeight = height;
    fillView();
   });
   player.setOnPreparedListener(source -> {
    if (source != player || !active) return;
    try {
     prepared = true;
     source.setLooping(true);
     if (resumePosition > 0) source.seekTo(resumePosition);
     source.start();
    } catch (RuntimeException e) {
     videoUnavailable("Could not start balcony background", e);
    }
   });
   player.setOnInfoListener((source, what, extra) -> {
    if (source != player || what != MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) return false;
    video.animate().alpha(1f).setDuration(440).start();
    return true;
   });
   player.setOnErrorListener((source, what, extra) -> {
    if (source == player) videoUnavailable("Decoder error " + what + "/" + extra, null);
    return true;
   });
   player.prepareAsync();
  } catch (IOException | RuntimeException e) {
   videoUnavailable("Could not load balcony background", e);
  }
 }

 private void videoUnavailable(String message, Throwable cause) {
  Log.w("BalconyBackdrop", message, cause);
  unavailable = true;
  releaseVideo();
 }

 private void fillView() {
  int width = video.getWidth(), height = video.getHeight();
  if (width == 0 || height == 0 || videoWidth == 0 || videoHeight == 0) return;
  float scale = Math.max((float) width / videoWidth, (float) height / videoHeight);
  Matrix transform = new Matrix();
  transform.setScale(videoWidth * scale / width, videoHeight * scale / height, width / 2f, height / 2f);

  video.setTransform(transform);
 }

 private void releaseVideo() {
  video.animate().cancel();
  video.setAlpha(0f);
  if (player != null) {
   if (prepared && !unavailable) {
    try {
     resumePosition = player.getCurrentPosition();
    } catch (IllegalStateException ignored) {
     resumePosition = 0;
    }
   }
   prepared = false;
   player.release();
   player = null;
  }
  if (surface != null) {
   surface.release();
   surface = null;
  }
 }

 @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
  startVideo();
 }

 @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
  fillView();
 }

 @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
  releaseVideo();
  return true;
 }

 @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {}
}
