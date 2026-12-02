package com.profilkesim.pro;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

final class ProfilXVisuals {
 static final int INK=0xffeff8fc, MUTED=0xffb2c7d1, ACCENT=0xff7be6d4;
 static final int NIGHT=0xff0a1720, STEEL=0xff162832, EDGE=0xff426570;

 private ProfilXVisuals() {}

 static int dp(Context context,float value) {
  return Math.round(value*context.getResources().getDisplayMetrics().density);
 }

 static GradientDrawable panel(Context context,int top,int bottom,int edge,float radius) {
  GradientDrawable surface=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{top,bottom});
  surface.setCornerRadius(dp(context,radius));
  if(Color.alpha(edge)>0)surface.setStroke(dp(context,1),edge);
  return surface;
 }

 static int translucent(int color,int alpha) {return (color&0xffffff)|(alpha<<24);}
}
