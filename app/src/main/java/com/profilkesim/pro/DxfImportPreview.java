package com.profilkesim.pro;

import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

final class DxfImportPreview {
 static void show(MainActivity app, DrawingDxf drawing, MainActivity.PhotoResult<DrawingDimensions> accept) {
  List<String> layers=new ArrayList<>(drawing.layers);
  List<String> optional=new ArrayList<>();
  optional.add(DrawingDxf.IGNORE); optional.addAll(layers);
  String[] chosen={layers.contains("KASA")?"KASA":layers.get(0),
   layers.contains("KAYIT_EKSEN")?"KAYIT_EKSEN":layers.contains("KAYIT")?"KAYIT":DrawingDxf.IGNORE,layers.contains("KANAT")?"KANAT":DrawingDxf.IGNORE};
  LinearLayout form=new LinearLayout(app);
  form.setOrientation(LinearLayout.VERTICAL);
  form.setPadding(app.dp(15),app.dp(6),app.dp(15),app.dp(8));
  ScrollView scroll=new ScrollView(app);
  scroll.addView(form);
  View preview=new View(app) {
   private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
   @Override protected void onDraw(Canvas canvas) {
    canvas.drawColor(0xff12283d);
    try {
     double[] range=drawing.bounds(chosen[0]);
     double scale=Math.min((getWidth()-24d)/(range[2]-range[0]),(getHeight()-24d)/(range[3]-range[1]));
     if(scale<=0)return;
     double x=(getWidth()-(range[2]-range[0])*scale)/2, y=(getHeight()-(range[3]-range[1])*scale)/2;
     pen.setStrokeWidth(3);
     for(ProductionFiles.Segment line:drawing.lines) {
      int color=line.layer.equals(chosen[0])?0xffecf5ff:line.layer.equals(chosen[1])?0xff61f2d2:line.layer.equals(chosen[2])?0xfff5b577:0;
      if(color==0)continue;
      pen.setColor(color);
      canvas.drawLine((float)(x+(line.x1-range[0])*scale),(float)(y+(range[3]-line.y1)*scale),
       (float)(x+(line.x2-range[0])*scale),(float)(y+(range[3]-line.y2)*scale),pen);
     }
    } catch(IllegalArgumentException ignored) { }
   }
  };
  form.addView(preview,new LinearLayout.LayoutParams(-1,app.dp(210)));
  String[] roles={"Kasa","Kayıt eksenleri","Açılır kanat"};
  TextView summary=new TextView(app);
  form.addView(summary);
  if(drawing.unsupported>0) summary.setText(drawing.unsupported+" desteklenmeyen öğe aktarım dışında.");
  EditText width=app.input(form,"Doğrulanmış dış en (mm)","");
  EditText height=app.input(form,"Doğrulanmış dış boy (mm)","");
  Runnable scale=()->{
   if(drawing.mmPerUnit<=0)return;
   try {
    double[] range=drawing.bounds(chosen[0]);
    int w=(int)Math.round((range[2]-range[0])*drawing.mmPerUnit*10);
    int h=(int)Math.round((range[3]-range[1])*drawing.mmPerUnit*10);
    if(w>0&&h>0&&w<=ShopDimensions.MAX_TENTHS&&h<=ShopDimensions.MAX_TENTHS) {
     width.setText(ShopDimensions.mm(w)); height.setText(ShopDimensions.mm(h));
    }
   } catch(IllegalArgumentException ignored) { }
  };
  scale.run();
  for(int i=0;i<3;i++) {
   int role=i;
   android.widget.Button button=new android.widget.Button(app);
   WorkshopActions.style(app,button,WorkshopActions.Tone.EDIT);
   button.setText(roles[i]+" · "+chosen[i]);
   form.addView(button);
   button.setOnClickListener(view->{
    List<String> options=role==0?layers:optional;
    new AlertDialog.Builder(app).setTitle(roles[role]).setItems(options.toArray(new String[0]),(d, selection)->{
     chosen[role]=options.get(selection);
     button.setText(roles[role]+" · "+chosen[role]);
     if(role==0) scale.run();
     preview.invalidate();
    }).show();
   });
  }
  app.planLabel(form,"Beyaz kasa · Turkuaz kayıt · Turuncu kanat. Ölçüleri sahadaki veya föydeki dış ölçüyle doğrulayın.",14,0xffa5c8e0);
  AlertDialog dialog=new AlertDialog.Builder(app).setTitle("DXF çizimini eşleştir")
   .setView(scroll).setPositiveButton("Ölçüleri doğrula ve çiz",null).setNegativeButton("Vazgeç",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view->{
   try {
    int w=ShopDimensions.tenths(width.getText().toString(),"Dış en"),h=ShopDimensions.tenths(height.getText().toString(),"Dış boy");
    if(w<=0||h<=0)throw new IllegalArgumentException("Dış ölçüler pozitif olmalı.");
    DrawingDimensions result=drawing.model(chosen[0],chosen[1],chosen[2],w,h);
    dialog.dismiss();accept.accept(result);
   } catch(IllegalArgumentException e) { app.pdfMessage(e.getMessage()); }
  }));
  dialog.show();
 }
}
