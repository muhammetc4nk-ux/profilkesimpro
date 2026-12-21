package com.profilkesim.pro;

import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Approximate extrusion of a user-adjusted photo mask, not metrology or photogrammetry. */
final class ProfileSectionPreview {
 private static final int N=32;
 static void show(MainActivity a,Bitmap photo){
  Bitmap cropped=ProfileVisualMemory.center(photo,128);
  LinearLayout form=new LinearLayout(a);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(a.dp(12),a.dp(8),a.dp(12),a.dp(8));
  TextView note=new TextView(a);note.setText("Kesiti önden ve ortada çekin. Bu görüntüden yaklaşık bir 3B kesit oluşturulur; ölçü veya imalat modeli değildir.");form.addView(note);
  ImageView image=new ImageView(a);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImageBitmap(cropped);form.addView(image,new LinearLayout.LayoutParams(-1,a.dp(100)));
  Model model=new Model(a,cropped);form.addView(model,new LinearLayout.LayoutParams(-1,a.dp(245)));
  TextView guide=new TextView(a);guide.setText("Parmağınızla sürükleyerek her yönde döndürün.");form.addView(guide);
  Switch inverse=new Switch(a);inverse.setText("Açık renkli profil (koyu zemin)");form.addView(inverse);
  inverse.setOnCheckedChangeListener((v,on)->{model.dark=!on;model.invalidate();});
  TextView thresholdLabel=new TextView(a);thresholdLabel.setText("Kesit ayırma eşiği");form.addView(thresholdLabel);
  SeekBar threshold=new SeekBar(a);threshold.setMax(255);threshold.setProgress(128);form.addView(threshold);
  threshold.setOnSeekBarChangeListener(listener(p->{model.threshold=p;model.invalidate();}));
  TextView depthLabel=new TextView(a);depthLabel.setText("Görsel profil uzunluğu (ölçeksiz)");form.addView(depthLabel);
  SeekBar depth=new SeekBar(a);depth.setMax(90);depth.setProgress(42);form.addView(depth);
  depth.setOnSeekBarChangeListener(listener(p->{model.length=10+p;model.invalidate();}));
  ScrollView scroll=new ScrollView(a);scroll.addView(form);
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Yaklaşık 3B kesit").setView(scroll).setPositiveButton("Kapat",null).create();
  dialog.setOnDismissListener(d->{image.setImageDrawable(null);if(cropped!=photo)cropped.recycle();});dialog.show();
 }
 interface Change{void accept(int p);}
 private static SeekBar.OnSeekBarChangeListener listener(Change c){return new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean user){c.accept(p);}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}};}
 private static final class Face{
  final float[] xy=new float[8];float depth;int color;
 }
 private static final class Model extends View{
  final int[] intensity=new int[N*N];final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final Path path=new Path();
  float yaw=.63f,pitch=-.43f,length=52,lastX,lastY;int threshold=128;boolean dark=true;
  Model(MainActivity a,Bitmap source){super(a);Bitmap b=Bitmap.createScaledBitmap(source,N,N,true);for(int y=0;y<N;y++)for(int x=0;x<N;x++){int c=b.getPixel(x,y);intensity[y*N+x]=(Color.red(c)*77+Color.green(c)*150+Color.blue(c)*29)>>8;}if(b!=source)b.recycle();setContentDescription("Döndürülebilir yaklaşık profil modeli");}
  boolean solid(int x,int y){return x>=0&&y>=0&&x<N&&y<N&&(dark?intensity[y*N+x]<threshold:intensity[y*N+x]>threshold);}
  void face(List<Face> out,float[] p,int color,float scale,float cy,float sy,float cp,float sp){
   Face f=new Face();f.color=color;
   for(int i=0;i<4;i++){float x=p[i*3]-N/2f,y=p[i*3+1]-N/2f,z=p[i*3+2]-length/2f;float xx=x*cy+z*sy,zz=-x*sy+z*cy,yy=y*cp-zz*sp;f.xy[i*2]=getWidth()/2f+xx*scale;f.xy[i*2+1]=getHeight()/2f+yy*scale;f.depth+=y*sp+zz*cp;}
   out.add(f);
  }
  @Override protected void onDraw(Canvas c){super.onDraw(c);c.drawColor(0xff102131);
   float scale=Math.min(getWidth(),getHeight())*.88f/(float)Math.sqrt(2*N*N+length*length),cy=(float)Math.cos(yaw),sy=(float)Math.sin(yaw),cp=(float)Math.cos(pitch),sp=(float)Math.sin(pitch);
   List<Face> faces=new ArrayList<>();int count=0;
   for(int y=0;y<N;y++)for(int x=0;x<N;x++){if(!solid(x,y))continue;count++;float X=x+1,Y=y+1,L=length;
    face(faces,new float[]{x,y,0,X,y,0,X,Y,0,x,Y,0},0xffb6c7d0,scale,cy,sy,cp,sp);
    face(faces,new float[]{x,y,L,X,y,L,X,Y,L,x,Y,L},0xffdce8ee,scale,cy,sy,cp,sp);
    if(!solid(x-1,y))face(faces,new float[]{x,y,0,x,Y,0,x,Y,L,x,y,L},0xff708d9c,scale,cy,sy,cp,sp);
    if(!solid(x+1,y))face(faces,new float[]{X,y,0,X,Y,0,X,Y,L,X,y,L},0xff8fa9b7,scale,cy,sy,cp,sp);
    if(!solid(x,y-1))face(faces,new float[]{x,y,0,X,y,0,X,y,L,x,y,L},0xffa9bfca,scale,cy,sy,cp,sp);
    if(!solid(x,y+1))face(faces,new float[]{x,Y,0,X,Y,0,X,Y,L,x,Y,L},0xff536f80,scale,cy,sy,cp,sp);
   }
   faces.sort(Comparator.comparingDouble(f->f.depth));paint.setStyle(Paint.Style.FILL);
   for(Face f:faces){path.reset();path.moveTo(f.xy[0],f.xy[1]);for(int i=1;i<4;i++)path.lineTo(f.xy[2*i],f.xy[2*i+1]);path.close();paint.setColor(f.color);c.drawPath(path,paint);}
   if(count==0||count==N*N){paint.setColor(Color.WHITE);paint.setTextSize(14*getResources().getDisplayMetrics().scaledDensity);paint.setTextAlign(Paint.Align.CENTER);c.drawText("Eşiği değiştirin",getWidth()/2f,getHeight()-18,paint);}
  }
  @Override public boolean onTouchEvent(android.view.MotionEvent e){
   switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:lastX=e.getX();lastY=e.getY();getParent().requestDisallowInterceptTouchEvent(true);return true;case MotionEvent.ACTION_MOVE:yaw+=(e.getX()-lastX)*.012f;pitch+=(e.getY()-lastY)*.012f;lastX=e.getX();lastY=e.getY();invalidate();return true;case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:getParent().requestDisallowInterceptTouchEvent(false);performClick();return true;default:return true;}
  }
  @Override public boolean performClick(){super.performClick();return true;}
 }
}
