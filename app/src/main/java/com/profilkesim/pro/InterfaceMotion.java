package com.profilkesim.pro;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

final class InterfaceMotion {
 static final PathInterpolator ARRIVE = new PathInterpolator(.20f, .75f, .22f, 1f);
 private static final PathInterpolator RELEASE = new PathInterpolator(.20f, .72f, .28f, 1f);

 private InterfaceMotion() {}

 enum Mode {
  LIVE("Canlı"), SOFT("Yumuşak"), STILL("Kapalı");
  final String label;
  Mode(String label){this.label=label;}
 }

 static Mode mode(Context context) {
  String saved=context.getSharedPreferences("workshop-appearance",Context.MODE_PRIVATE).getString("motion",Mode.LIVE.name());
  try{return Mode.valueOf(saved);}catch(IllegalArgumentException error){return Mode.LIVE;}
 }

 static void setMode(Context context,Mode value) {
  context.getSharedPreferences("workshop-appearance",Context.MODE_PRIVATE).edit().putString("motion",value.name()).apply();
 }

 static boolean ambient(Context context) {return mode(context)==Mode.LIVE&&systemMotion(context);}

 private static boolean systemMotion(Context context){
  PowerManager power=(PowerManager)context.getSystemService(Context.POWER_SERVICE);
  if(power!=null&&power.isPowerSaveMode())return false;
  if(Build.VERSION.SDK_INT>=26)return ValueAnimator.areAnimatorsEnabled();
  return Settings.Global.getFloat(context.getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0;
 }

 static final class BeatStrip extends View {
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final float density;
  private final float[] hsv = {0, .79f, 1};
  private final boolean reactive;
  private float phase;

  BeatStrip(Context context){this(context,false);}

  BeatStrip(Context context,boolean reactive) {
   super(context);
   this.reactive=reactive;
   density = getResources().getDisplayMetrics().density;
   setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }

  @Override protected void onDraw(Canvas canvas) {
   if(!reactive){
    paint.setColor(0xff294950);
    float y=getHeight()/2f;
    canvas.drawRect(0,y-density/2,getWidth(),y+density/2,paint);
    paint.setColor(0xff75dccb);
    canvas.drawRoundRect(0,y-density,Math.min(70*density,getWidth()),y+density,density,density,paint);
    return;
   }
   boolean animate=getWindowVisibility()==VISIBLE&&isShown()&&ambient(getContext());
   float beat = animate ? WorkshopMusic.pulse() : 0;
   if (animate) phase = (phase + .75f + beat * 6f) % 360;
   int leds = Math.max(28, Math.min(76, Math.round(getWidth() / (8 * density))));
   float step = getWidth() / (float) leds;
   float middle = getHeight() / 2f;
   for (int i = 0; i < leds; i++) {
    float wave = (float) (.5 + .5 * Math.sin(i * .44 - phase * Math.PI / 90));
    float height = Math.min(getHeight() * .83f, density * (4 + 5 * wave + beat * (6 + 14 * wave)));
    float x = step * (i + .5f);
    hsv[0] = (phase + i * 10f) % 360;
    paint.setColor(android.graphics.Color.HSVToColor(hsv));
    paint.setAlpha((int) (205 + 50 * beat));
    if (beat > .03f) {
     paint.setAlpha(Math.round(85 * beat));
     canvas.drawRoundRect(x - step * .46f, middle - height / 2 - 2 * density,
      x + step * .46f, middle + height / 2 + 2 * density, density * 3, density * 3, paint);
     paint.setAlpha((int) (205 + 50 * beat));
    }
    canvas.drawRoundRect(x - step * .31f, middle - height / 2, x + step * .31f,
     middle + height / 2, density * 2, density * 2, paint);
   }
   if (animate) postInvalidateDelayed(33);
  }

  @Override protected void onWindowVisibilityChanged(int visibility) {
   super.onWindowVisibilityChanged(visibility);
   if (visibility == VISIBLE) invalidate();
  }
 }

 static boolean enabled(Context context) {
  return mode(context)!=Mode.STILL&&systemMotion(context);
 }

 static void buttonFeedback(View view) {
  if (!enabled(view.getContext())) {
   view.setStateListAnimator(null);
   view.setScaleX(1f);view.setScaleY(1f);
   return;
  }
  StateListAnimator states = new StateListAnimator();
  states.addState(new int[]{android.R.attr.state_enabled, android.R.attr.state_pressed}, scaleTo(view,.981f,85));
  states.addState(new int[]{}, scaleTo(view,1f,150));
  view.setStateListAnimator(states);
 }

 private static ObjectAnimator scaleTo(View view, float scale, int duration) {
  ObjectAnimator animator = ObjectAnimator.ofPropertyValuesHolder(view,
   PropertyValuesHolder.ofFloat(View.SCALE_X, scale), PropertyValuesHolder.ofFloat(View.SCALE_Y, scale));
  animator.setDuration(duration);
  animator.setInterpolator(RELEASE);
  return animator;
 }

 static void redraw(View view) {
  if (view == null) return;
  view.invalidate();
  if (view instanceof ViewGroup) {
   ViewGroup group = (ViewGroup) view;
   for (int i = 0; i < group.getChildCount(); i++) redraw(group.getChildAt(i));
  }
 }
}
