package com.profilkesim.pro;

import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

final class CutInspector extends View {
 private static final class Line {
  final float x,y,endX,endY;
  final TemaJoinery.Cut cut;
  Line(double x,double y,double endX,double endY,TemaJoinery.Cut cut) {
   this.x=(float)x;this.y=(float)y;this.endX=(float)endX;this.endY=(float)endY;this.cut=cut;
  }
 }

 private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final List<Line> lines=new ArrayList<>();
 private final float density;
 private float scale,left,top,minX,minY,maxX,maxY;
 private Predicate<TemaJoinery.Cut> highlighted=cut->false;
 private java.util.function.Consumer<TemaJoinery.Cut> selected=cut->{};

 CutInspector(MainActivity app,TemaJoinery.Plan plan) {
  super(app);
  density=app.getResources().getDisplayMetrics().density;
  maxX=plan.layout.width; maxY=plan.layout.height;
  if(plan.angled!=null) {
   minX=minY=Float.POSITIVE_INFINITY;
   maxX=maxY=Float.NEGATIVE_INFINITY;
   for(TemaAngledLayout.Point p:plan.angled.outside.p) bound((float)p.x,(float)p.y);
   for(TemaAngledLayout.EndDetail detail:plan.angled.endDetails) {
    Line line=new Line((detail.start.x+detail.innerStart.x)/2,(detail.start.y+detail.innerStart.y)/2,
     (detail.end.x+detail.innerEnd.x)/2,(detail.end.y+detail.innerEnd.y)/2,detail.cut);
    bound(line.x,line.y);bound(line.endX,line.endY);
    lines.add(line);
   }
  } else for(TemaJoinery.ProfileMark mark:plan.profileMarks) if(mark.cut!=null)
   lines.add(mark.vertical?new Line(mark.axis,mark.start,mark.axis,mark.end,mark.cut)
    :new Line(mark.start,mark.axis,mark.end,mark.axis,mark.cut));
  setContentDescription("Kesim parçalarının seçilebilir çizimi");
  setClickable(true);
 }

 private void bound(float x,float y) {
  minX=Math.min(minX,x);minY=Math.min(minY,y);maxX=Math.max(maxX,x);maxY=Math.max(maxY,y);
 }

 @Override protected void onDraw(Canvas canvas) {
  canvas.drawColor(0xff102940);
  float padding=18*density;
  scale=Math.min((getWidth()-padding*2)/Math.max(1,maxX-minX),(getHeight()-padding*2)/Math.max(1,maxY-minY));
  if(scale<=0)return;
  left=(getWidth()-(maxX-minX)*scale)/2-minX*scale;
  top=(getHeight()-(maxY-minY)*scale)/2-minY*scale;
  pen.setStrokeCap(Paint.Cap.ROUND);
  for(int pass=0;pass<2;pass++) for(Line line:lines) {
   boolean active=highlighted.test(line.cut);
   if(active!=(pass==1))continue;
   pen.setColor(active?0xffffc466:0xff8dc5db);
   pen.setStrokeWidth((active?6:2.5f)*density);
   canvas.drawLine(left+line.x*scale,top+line.y*scale,left+line.endX*scale,top+line.endY*scale,pen);
  }
 }

 void highlight(Predicate<TemaJoinery.Cut> filter) { highlighted=filter;invalidate(); }

 @Override public boolean onTouchEvent(MotionEvent event) {
  if(event.getActionMasked()==MotionEvent.ACTION_UP && scale>0) {
   Line hit=null;
   double best=18*density;
   float x=(event.getX()-left)/scale,y=(event.getY()-top)/scale;
   for(Line line:lines) {
    double dx=line.endX-line.x,dy=line.endY-line.y;
    double length=dx*dx+dy*dy;
    if(length<=0)continue;
    double t=Math.max(0,Math.min(1,((x-line.x)*dx+(y-line.y)*dy)/length));
    double distance=Math.hypot(x-line.x-t*dx,y-line.y-t*dy)*scale;
    if(distance<best) { best=distance;hit=line; }
   }
   if(hit!=null) {performClick();selected.accept(hit.cut);}
  }
  return true;
 }

 @Override public boolean performClick() { super.performClick();return true; }

 static void show(MainActivity app,TemaJoinery.Plan plan,TemaJoinery.Cut initial) {
  CutInspector view=new CutInspector(app,plan);
  LinearLayout content=new LinearLayout(app);
  content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(app.dp(10),app.dp(8),app.dp(10),app.dp(5));
  content.addView(view,new LinearLayout.LayoutParams(-1,app.dp(255)));
  TextView status=app.planLabel(content,"Çizimde bir profile veya kesim satırına dokunun.",16,0xffd9efff);
  ScrollView scroll=new ScrollView(app);
  LinearLayout rows=new LinearLayout(app);
  rows.setOrientation(LinearLayout.VERTICAL);
  scroll.addView(rows);
  content.addView(scroll,new LinearLayout.LayoutParams(-1,app.dp(182)));
  java.util.Map<TemaJoinery.Cut,View> buttons=new java.util.IdentityHashMap<>();
  view.selected=cut->{
   view.highlight(piece->piece==cut);
   boolean located=view.lines.stream().anyMatch(line->line.cut==cut);
   status.setText(cut.code+" · "+cut.role+" · "+ShopDimensions.mm(cut.length)+" mm × "+cut.quantity
    +" adet · "+cut.endAngles()+(located?"":"\nBu kesim için çizimde konum kaydı yok."));
   for(View button:buttons.values())button.setSelected(button==buttons.get(cut));
   View row=buttons.get(cut);
   if(row!=null)scroll.smoothScrollTo(0,row.getTop());
  };
  for(TemaJoinery.Cut cut:plan.cuts) {
   android.widget.Button button=new android.widget.Button(app);
   WorkshopActions.style(app,button,WorkshopActions.Tone.EDIT);
   button.setText(cut.code+" · "+cut.role+" · "+ShopDimensions.mm(cut.length)+" mm · "+cut.endAngles());
   rows.addView(button,new LinearLayout.LayoutParams(-1,-2));
   buttons.put(cut,button);
   button.setOnClickListener(v->view.selected.accept(cut));
  }
  AlertDialog dialog=new AlertDialog.Builder(app).setTitle("Çizim ve kesim satırları").setView(content)
   .setPositiveButton("Kapat",null).create();
  dialog.setOnShowListener(d->{if(initial!=null)view.post(()->view.selected.accept(initial));});
  dialog.show();
 }

 static String signature(TemaJoinery.Cut cut) {
  return cut.code+"\u001f"+cut.role+"\u001f"+cut.length+"\u001f"+cut.endAngles();
 }
}
