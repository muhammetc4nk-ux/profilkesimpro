package com.profilkesim.pro;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.os.SystemClock;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.widget.Button;
import java.util.Locale;

final class WorkshopActions {
 enum Tone {
  PRIMARY(0xff173f44,0xff1b5856,0xff81e6d2,0),
  ACTIVE(0xff205454,0xff236962,0xffa0f6df,0),
  IMPORT(0xff203744,0xff264d61,0xff99d4f2,android.R.drawable.ic_menu_camera),
  DOCUMENT(0xff392d56,0xff504169,0xffe4c9ff,android.R.drawable.ic_menu_save),
  PRODUCTION(0xff3e2e23,0xff644321,0xffffd48f,android.R.drawable.ic_menu_agenda),
  EDIT(0xff292f44,0xff3d3c54,0xffcfc1f2,android.R.drawable.ic_menu_edit),
  DELETE(0xff3d2a32,0xff552e3e,0xffffb6bf,android.R.drawable.ic_menu_delete),
  NAVIGATION(0xff20313a,0xff293c46,0xffb7d4dc,0);

  final int start,end,accent,icon;
  Tone(int start,int end,int accent,int icon){
   this.start=start;this.end=end;this.accent=accent;this.icon=icon;
  }
 }

 private WorkshopActions(){}

 static Tone byLabel(CharSequence label) {
  String text=label.toString().toLowerCase(Locale.forLanguageTag("tr-TR"));
  if(text.startsWith("sil")||text.contains("çıkar")||text.contains("temizle")||text.contains("kaldır"))return Tone.DELETE;
  if(text.contains("pdf")||text.contains("indir")||text.contains("föyü aç")||text.startsWith("kaydet")||text.contains("aktarım"))return Tone.DOCUMENT;
  if(text.contains("imalat")||text.contains("üretim"))return Tone.PRODUCTION;
  if(text.contains("tara")||text.contains("kamera")||text.contains("fotoğraf")||text.contains("dosya"))return Tone.IMPORT;
  if(text.contains("düzenle")||text.contains("seç")||text.contains("hizala")||text.contains("ölçü")
   ||text.contains("geri al")||text.contains("ileri al")||text.contains("göster")||text.contains("gizle"))return Tone.EDIT;
  if(text.contains("menü")||text.endsWith("dön")||text.equals("kapat")||text.equals("vazgeç")||text.equals("geri"))return Tone.NAVIGATION;
  return Tone.PRIMARY;
 }

 static Drawable surface(Context app,Tone tone,int accent) {
  StateListDrawable content=new StateListDrawable();
  content.addState(new int[]{-android.R.attr.state_enabled},ProfilXVisuals.panel(app,0xff233039,0xff202a32,0xff435058,13));
  content.addState(new int[]{android.R.attr.state_pressed},ProfilXVisuals.panel(app,tone.end,tone.start,accent,13));
  content.addState(new int[]{android.R.attr.state_focused},ProfilXVisuals.panel(app,tone.start,tone.end,accent,13));
  content.addState(new int[]{},ProfilXVisuals.panel(app,tone.start,tone.end,ProfilXVisuals.translucent(accent,120),13));
  Drawable fill = new RippleDrawable(ColorStateList.valueOf(ProfilXVisuals.translucent(accent,55)),content,
   ProfilXVisuals.panel(app,Color.WHITE,Color.WHITE,0,13));
  return new LayerDrawable(new Drawable[]{fill, new BeatBorder(app)});
 }

 static void style(Context app,Button button,Tone tone) {
  button.setAllCaps(false);
  button.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  button.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
   new int[]{0xffb2c0c7,ProfilXVisuals.INK}));
  button.setBackgroundTintList(null);
  button.setBackground(surface(app,tone,tone.accent));
 }

 private static final class BeatBorder extends Drawable {
  private final Context context;
  private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF edge = new RectF();
  private final Matrix rotation = new Matrix();
  private final Runnable frame = this::invalidateSelf;
  private SweepGradient colors;
  private boolean enabled = true;
  private final float density;

  BeatBorder(Context context) {
   this.context = context;
   density = context.getResources().getDisplayMetrics().density;
   glow.setStyle(Paint.Style.STROKE);
  }

  @Override protected void onBoundsChange(Rect bounds) {
   edge.set(bounds);
   edge.inset(2.5f * density, 2.5f * density);
   colors = new SweepGradient(edge.centerX(),edge.centerY(),
    new int[]{0xffff72c6,0xffb59dff,0xff73deff,0xff63f5b9,0xffffd16f,0xffff72c6},null);
   glow.setShader(colors);
  }

  @Override public void draw(Canvas canvas) {
   unscheduleSelf(frame);
   if (!enabled || colors == null || edge.isEmpty() || canvas.quickReject(edge,Canvas.EdgeType.AA)
     || !InterfaceMotion.ambient(context)) return;
   long now = SystemClock.uptimeMillis();
   float bass = WorkshopMusic.pulse();
   rotation.setRotate((now % 4800L) * .075f,edge.centerX(),edge.centerY());
   colors.setLocalMatrix(rotation);
   float radius = 11f * density;
   glow.setStrokeWidth((3.0f + bass * 2.2f) * density);
   glow.setAlpha(25 + Math.round(70 * bass));
   canvas.drawRoundRect(edge,radius,radius,glow);
   glow.setStrokeWidth((.85f + bass * .8f) * density);
   glow.setAlpha(122 + Math.round(118 * bass));
   canvas.drawRoundRect(edge,radius,radius,glow);
   scheduleSelf(frame,now + 48);
  }

  @Override public boolean isStateful() { return true; }

  @Override protected boolean onStateChange(int[] state) {
   boolean before = enabled;
   enabled = false;
   for (int item : state) if (item == android.R.attr.state_enabled) enabled = true;
   if (before != enabled) invalidateSelf();
   return before != enabled;
  }

  @Override public void setAlpha(int alpha) { }
  @Override public void setColorFilter(ColorFilter filter) { }
  @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
 }

 static void labelIcon(Button button,Tone tone) {
  if(tone.icon==0)return;
  Drawable icon=androidx.core.content.ContextCompat.getDrawable(button.getContext(),tone.icon);
  if(icon==null)return;
  int side=ProfilXVisuals.dp(button.getContext(),19);
  icon=icon.mutate();
  icon.setTint(tone.accent);
  icon.setBounds(0,0,side,side);
  button.setCompoundDrawablePadding(ProfilXVisuals.dp(button.getContext(),10));
  button.setCompoundDrawablesRelative(icon,null,null,null);
 }
}
