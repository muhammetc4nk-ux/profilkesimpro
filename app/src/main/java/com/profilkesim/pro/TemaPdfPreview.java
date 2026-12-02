package com.profilkesim.pro;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.widget.ImageView;
import android.widget.LinearLayout;
import java.io.File;
import java.io.IOException;

final class TemaPdfPreview {
 private TemaPdfPreview() {}

 static void show(MainActivity activity,File file,Runnable download)throws IOException {
  show(activity,file,download,true);
 }

 static void showSavedReport(MainActivity activity,File file,Runnable download)throws IOException {
  show(activity,file,download,false);
 }

 private static void show(MainActivity activity, File file, Runnable download,boolean temporary) throws IOException {
  ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
  PdfRenderer renderer;
  try {
   renderer = new PdfRenderer(descriptor);
  } catch (IOException | RuntimeException error) {
   descriptor.close();
   throw error;
  }
  int pageCount = renderer.getPageCount();
  if (pageCount == 0) {
   renderer.close();
   throw new IOException("PDF boş.");
  }
  LinearLayout view = new LinearLayout(activity);
  view.setOrientation(LinearLayout.VERTICAL);
  view.setBackgroundColor(0xff0d1c2c);
  view.addView(new InterfaceMotion.BeatStrip(activity), new LinearLayout.LayoutParams(-1, activity.dp(20)));
  ImageView image = new ImageView(activity);
  image.setScaleType(ImageView.ScaleType.FIT_CENTER);
  boolean compact=activity.getResources().getConfiguration().screenHeightDp<495;
  int viewport = Math.min(activity.dp(490),(int)(activity.getResources().getDisplayMetrics().heightPixels*(compact?.34f:.50f)));
  view.addView(image, new LinearLayout.LayoutParams(-1, viewport));
  android.widget.Button report=new android.widget.Button(activity);
  report.setText("Ekran sorunu bildir");report.setAllCaps(false);
  WorkshopActions.style(activity,report,WorkshopActions.Tone.DOCUMENT);
  view.addView(report,new LinearLayout.LayoutParams(-1,-2));
  int[] index = {0};
  Bitmap[] visible = {null};
  AlertDialog dialog = new AlertDialog.Builder(activity).setView(view)
   .setNegativeButton("Kapat", null).setNeutralButton("Sonraki sayfa", null)
   .setPositiveButton("PDF indir", (d, which) -> download.run()).create();
  Runnable render = () -> {
   try (PdfRenderer.Page page = renderer.openPage(index[0])) {
    float scale = 1250f / Math.max(page.getWidth(), page.getHeight());
    Bitmap frame = Bitmap.createBitmap(Math.round(page.getWidth() * scale),
     Math.round(page.getHeight() * scale), Bitmap.Config.ARGB_8888);
    try {
     page.render(frame, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
    } catch (RuntimeException error) {
     frame.recycle();
     throw error;
    }
    image.setImageBitmap(frame);
    if (visible[0] != null) visible[0].recycle();
    visible[0] = frame;
    dialog.setTitle("PDF önizleme · " + (index[0] + 1) + "/" + pageCount);
   } catch (RuntimeException error) {
    dialog.setTitle("PDF sayfası gösterilemedi");
   }
  };
  long origin=activity.audit().generation();
  dialog.setOnDismissListener(d -> {
   activity.audit().closeModal(UiAuditRules.PDF,origin);
   image.setImageDrawable(null);
   if (visible[0] != null) visible[0].recycle();
   renderer.close();
   if(temporary)file.delete();
  });
  dialog.setOnShowListener(d -> {
   activity.audit().modal(UiAuditRules.PDF,dialog::dismiss);
   activity.audit().bind("audit.report",report,()->activity.audit().report());
   activity.audit().bind("pdf.close",dialog.getButton(AlertDialog.BUTTON_NEGATIVE),dialog::dismiss);
   activity.audit().bind("pdf.download",dialog.getButton(AlertDialog.BUTTON_POSITIVE),()->{try{download.run();}finally{dialog.dismiss();}});
   dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(pageCount>1);
   activity.audit().bind("pdf.next",dialog.getButton(AlertDialog.BUTTON_NEUTRAL),()->{
    index[0] = (index[0] + 1) % pageCount;
    render.run();
   });
   render.run();
  });
  dialog.show();
 }
}

