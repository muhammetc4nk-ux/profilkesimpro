package com.profilkesim.pro;

import android.graphics.Canvas;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.Editable;
import android.widget.Button;
import android.widget.TextView;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

final class SlideMasterWorkshop {
 static final String[] COLORS = TamBalkon.COLORS.clone();
 static { COLORS[2] = "Antrasit gri"; }
 private final MainActivity app;
 private final SlideDrafts drafts;
 private String scanningId;
 private Runnable refreshSuggestion=()->{};

 SlideMasterWorkshop(MainActivity app){this.app=app;drafts=new SlideDrafts(app);}

 boolean hasDraft(){return drafts.read(drafts.latest())!=null;}
 boolean hasScan(String id){return drafts.scan(id)!=null;}
 void resume(){resume(drafts.latest());}
 void resume(String id){Bundle draft=drafts.read(id);if(draft!=null)form(id,draft,false);}

 void open(boolean photo) {
  form(UUID.randomUUID().toString(), new Bundle(), photo);
 }

 void restore(String id,Bundle state){Bundle saved=drafts.read(id);form(id,saved==null?state:saved,false);}

 private void form(String id, Bundle draft, boolean photo) {
  app.auditPage("Albert Genau · Sürme İmalat",UiAuditRules.SLIDE_FORM);
  long screenGeneration=app.audit().generation();
  app.pageBack=app::openSlideMasterFolder;
  org.json.JSONObject catalogue = draft.containsKey("width")
   ? WorkshopCatalog.snapshot(draft.getString("workshopCatalogue", "{}")) : app.extras().catalog().current("ALBERT_SLIDE");
  app.note(SlideMasterPlan.SYSTEM + " · Kasa 42×123 mm · Katalog " + catalogue.optInt("_version"));
  if (draft.getBoolean("middle") || draft.getBoolean("adjustment") || draft.getBoolean("screen")
   || !"0".equals(draft.getString("rails", "0"))) {
   app.note("Bu eski poz farklı bir konfigürasyona ait. Bu ekranda eşikli yan birleşim föyü hazırlanır.");
  }
  EditText name = app.input("Poz adı", draft.getString("name", "P1"));
  name.setSingleLine(true);
  EditText width=app.audit().mark("slide.width",measure("Dış en (mm)",draft.getString("width","")));
  EditText height=app.audit().mark("slide.height",measure("Dış yükseklik (mm)",draft.getString("height","")));
  EditText innerWidth = measure("İç net en (mm) · isteğe bağlı", draft.getString("innerWidth", ""));
  EditText innerHeight = measure("İç net yükseklik (mm) · isteğe bağlı", draft.getString("innerHeight", ""));
  app.note("İç ölçü boşsa dış ölçüden hesaplanır. Cam ölçüleri otomatik çıkar.");
  int savedPanels = draft.getInt("panelCount", SlideMasterPlan.PANELS);
  int[] panels = {Math.max(SlideMasterPlan.MIN_PANELS, Math.min(savedPanels, SlideMasterPlan.MAX_PANELS))};
  SlideMasterPlan.StackSide[] side = {draft.getBoolean("stackLeft")
   ? SlideMasterPlan.StackSide.LEFT : SlideMasterPlan.StackSide.RIGHT};
  int savedColor = draft.getInt("color");
  int[] color = {savedColor >= 0 && savedColor < COLORS.length ? savedColor : 0};
  SlideMasterPlan[] current = {null};
  View drawing = new View(app) {
   @Override protected void onMeasure(int widthSpec, int heightSpec) {
    int w = MeasureSpec.getSize(widthSpec);
    setMeasuredDimension(w, Math.round(w * SlideMasterDrawing.HEIGHT / SlideMasterDrawing.WIDTH));
   }

   @Override protected void onDraw(Canvas canvas) {
    if (current[0] != null) SlideMasterDrawing.draw(canvas, current[0], 0, 0, getWidth());
   }
  };
  TextView status = app.text("", 14);
  status.setTextColor(0xffe5f5ff);
  EditText joint = measure("Toplam yatay kanat payı (mm) · isteğe bağlı", draft.getString("jointDeduction", ""));
  java.util.function.Supplier<Bundle> snapshot=()->{
   Bundle item=new Bundle();
   item.putString("name",name.getText().toString().trim());
   item.putString("width",width.getText().toString().trim());
   item.putString("height",height.getText().toString().trim());
   item.putString("innerWidth",innerWidth.getText().toString().trim());
   item.putString("innerHeight",innerHeight.getText().toString().trim());
   item.putString("jointDeduction",joint.getText().toString().trim());
   item.putInt("panelCount",panels[0]);
   item.putBoolean("stackLeft",side[0]==SlideMasterPlan.StackSide.LEFT);
   item.putInt("color",color[0]);
   item.putString("workshopCatalogue",catalogue.toString());
   return item;
  };
  Runnable save=()->drafts.save(id,snapshot.get());
  Runnable refresh = () -> {
   save.run();
   try {
    current[0] = makePlan(width, height, innerWidth, innerHeight, joint, panels[0], side[0], color[0], catalogue);
    SlideMasterPlan plan = current[0];
    String dimensions = "Cam · " + size(plan.glassWidth, plan.glassHeight) + " · " + panels[0]
     + " adet\nYatay kanat payı " + ShopDimensions.mm(plan.order.jointDeduction) + " mm";
    status.setText(dimensions + (plan.order.referenceConfiguration() ? ""
     : "\nBu yerleşimin kesim payları ve profil adetleri referans föyden uyarlanmıştır."));
    drawing.setContentDescription(plan.order.configuration() + ". Dış " + size(plan.order.width, plan.order.height)
     + ". İç " + size(plan.order.innerWidth, plan.order.innerHeight));
    drawing.setVisibility(View.VISIBLE);
   } catch (IllegalArgumentException error) {
    current[0] = null;
    status.setText(width.length() == 0 || height.length() == 0
     ? "Çizimi görmek için dış eni ve yüksekliği girin." : error.getMessage());
    drawing.setVisibility(View.GONE);
   }
   drawing.invalidate();
  };
  Button countButton = app.button("Cam adedi · " + panels[0], () -> {});
  countButton.setOnClickListener(view -> new android.app.AlertDialog.Builder(app).setTitle("Cam adedi")
   .setSingleChoiceItems(new String[]{"2 cam", "3 cam", "4 cam"}, panels[0] - SlideMasterPlan.MIN_PANELS, (dialog, which) -> {
    panels[0] = SlideMasterPlan.MIN_PANELS + which;
    countButton.setText("Cam adedi · " + panels[0]);
    dialog.dismiss();
    refresh.run();
   }).setNegativeButton("Kapat", null).show());
  Button sideButton = app.button(side[0].label, () -> {});
  sideButton.setOnClickListener(view -> new android.app.AlertDialog.Builder(app).setTitle("İç bakışta cam sırası")
   .setSingleChoiceItems(new String[]{SlideMasterPlan.StackSide.LEFT.label, SlideMasterPlan.StackSide.RIGHT.label},
    side[0].ordinal(), (dialog, which) -> {
     side[0] = SlideMasterPlan.StackSide.values()[which];
     sideButton.setText(side[0].label);
     dialog.dismiss();
     refresh.run();
    }).setNegativeButton("Kapat", null).show());
  ProfileColorPalette.add(app, COLORS, TamBalkon.SWATCHES, color, refresh);
  app.body.addView(status, new LinearLayout.LayoutParams(-1, -2));
  app.body.addView(drawing, new LinearLayout.LayoutParams(-1, -2));
  TextWatcher watcher = new TextWatcher() {
   @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
   @Override public void onTextChanged(CharSequence value, int start, int before, int count) { refresh.run(); }
   @Override public void afterTextChanged(Editable value) {}
  };
  for (EditText input : new EditText[]{name,width,height,innerWidth,innerHeight,joint}) input.addTextChangedListener(watcher);
  refresh.run();
  app.button("Albert Genau renk kartelasını aç", () -> {
   try {
    app.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
     android.net.Uri.parse("https://www.albertgenau.com/tr/28584/Renk-Kartelasi")));
   } catch (android.content.ActivityNotFoundException error) {
    message("Renk kartelasını açacak bir tarayıcı bulunamadı.");
   }
  });
  TextView state=app.text("",14);
  state.setTextColor(0xffdff6ff);
  LinearLayout scanStatus=new LinearLayout(app);
  scanStatus.setGravity(android.view.Gravity.CENTER_VERTICAL);
  scanStatus.setPadding(app.dp(12),app.dp(9),app.dp(12),app.dp(9));
  scanStatus.setBackground(ProfilXVisuals.panel(app,0xff172b36,0xff1d4047,0xff548c91,13));
  android.widget.ProgressBar spinner=new android.widget.ProgressBar(app);
  spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ProfilXVisuals.ACCENT));
  spinner.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  scanStatus.addView(spinner,new LinearLayout.LayoutParams(app.dp(24),app.dp(24)));
  state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  LinearLayout.LayoutParams statusText=new LinearLayout.LayoutParams(0,-2,1);
  statusText.setMarginStart(app.dp(10));
  scanStatus.addView(state,statusText);
  app.body.addView(scanStatus,new LinearLayout.LayoutParams(-1,-2));
  Button apply=app.auditButton("slide.scan.apply","Taranan ölçüleri kontrol et",()->{
   DrawingDimensions proposed=drafts.scan(id);
   if(proposed==null)return;
   new android.app.AlertDialog.Builder(app).setTitle("Önerilen sürme ölçüleri")
    .setMessage("Fotoğraftan okunan dış ölçü "+size(proposed.width,proposed.height)
     +"\nMevcut dış ölçü "+width.getText()+" × "+height.getText()+" mm")
    .setNegativeButton("Daha sonra",null).setPositiveButton("Ölçüleri uygula",(d,which)->{
     if(proposed.width>0)width.setText(ShopDimensions.mm(proposed.width));
     if(proposed.height>0)height.setText(ShopDimensions.mm(proposed.height));
     drafts.clearScan(id);
     app.audit().event("scan_applied","slide.scan.apply");
     refreshSuggestion.run();
    }).show();
  });
  refreshSuggestion=()->{
   if(app.audit().generation()!=screenGeneration)return;
   boolean ready=drafts.scan(id)!=null;
   apply.setVisibility(ready?View.VISIBLE:View.GONE);
   state.setText(id.equals(scanningId)?"Yapay zekâ fotoğrafı tarıyor…":ready?"Bu pozun fotoğraf ölçüleri hazır.":"");
   spinner.setVisibility(id.equals(scanningId)?View.VISIBLE:View.GONE);
   scanStatus.setVisibility(ready||id.equals(scanningId)?View.VISIBLE:View.GONE);
  };
  refreshSuggestion.run();
  Runnable scan=()->{
   save.run();
   app.requestSlideMasterScan(()->{
    scanningId=id;
    app.audit().event("scan_started","slide.scan");
    refreshSuggestion.run();
   },result->{
    scanningId=null;
    if(result==null||result.width<=0&&result.height<=0){
     app.audit().event("scan_empty","slide.scan");
     if(app.audit().generation()==screenGeneration)message("Dış ölçü okunamadı.");
    }else{
     drafts.saveScan(id,result);
     app.audit().event("scan_ready","slide.scan");
     app.slideScanNotification(id);
    }
    refreshSuggestion.run();
   },()->{
    scanningId=null;
    app.audit().event("scan_failed","slide.scan");
    if(app.audit().generation()==screenGeneration)message("Fotoğraf ölçüleri okunamadı. Yeniden deneyin.");
    refreshSuggestion.run();
   });
  };
  app.auditButton("slide.scan","Gemini ile fotoğraftan ölçü tara",scan);
  app.auditButton("slide.calculate","Kesim listesini ve optimizasyonu aç",()->{
   try {
    String position = name.getText().toString().trim();
    if (position.isEmpty() || position.length() > 40) throw new IllegalArgumentException("Poz adını 1–40 karakterle yazın.");
    SlideMasterPlan plan = makePlan(width, height, innerWidth, innerHeight, joint, panels[0], side[0], color[0], catalogue);
    Bundle settings=snapshot.get();
    settings.putString("name",position);
    settings.putString("width", ShopDimensions.mm(plan.order.width));
    settings.putString("height", ShopDimensions.mm(plan.order.height));
    settings.putString("innerWidth", innerWidth.getText().toString().trim());
    settings.putString("innerHeight", innerHeight.getText().toString().trim());
    settings.putString("jointDeduction", joint.getText().toString().trim());
    settings.putInt("panelCount", panels[0]);
    settings.putBoolean("stackLeft", side[0] == SlideMasterPlan.StackSide.LEFT);
    settings.putInt("color", color[0]);
    settings.putString("workshopCatalogue", catalogue.toString());
    drafts.save(id,settings);
    result(id,settings,plan);
   } catch (IllegalArgumentException error) { message(error.getMessage()); }
  });
  app.auditButton("slide.form.back","Sürme imalat klasörüne dön",app::openSlideMasterFolder);
  if (photo) scan.run();
 }

 private void result(String id, Bundle draft, SlideMasterPlan plan) {
  Map<String, MainActivity.ProfileCutPlan> profiles = new LinkedHashMap<>();
  for (SlideMasterPlan.Cut cut : plan.cuts) {
   if (cut.quantity == 0) continue;
   SlideMasterPlan.Profile profile = cut.profile;
   MainActivity.ProfileCutPlan group = profiles.get(profile.code);
   if (group == null) {
    group = new MainActivity.ProfileCutPlan(profile.code, plan.profileName(profile) + (profile.miter ? " · 45°/45°" : ""),
     SlideMasterPlan.STOCK, null);
    profiles.put(profile.code, group);
   }
   for (int i = 0; i < cut.quantity; i++) group.pieces.add(cut.length);
  }
  Map<MainActivity.ProfileCutPlan, java.util.List<CutPacking.Bar>> packed = new LinkedHashMap<>();
  for (MainActivity.ProfileCutPlan group : profiles.values()) packed.put(group, group.pack(SlideMasterPlan.KERF));
  app.saveSlideMasterHistory(id, draft);
  String name = draft.getString("name", "P1");
  app.auditPage("Sürme İmalat · "+name,UiAuditRules.SLIDE_RESULT);
  app.pageBack = () -> restore(id, draft);
  app.production().controls(ProductionSheets.slide(id, name, plan), () -> result(id, draft, plan));
  app.note(plan.order.configuration() + "\nDış " + size(plan.order.width, plan.order.height)
   + " · İç " + size(plan.order.innerWidth, plan.order.innerHeight) + " · " + COLORS[plan.color]);
  app.note("Isıcam 4+12+4 · " + plan.order.panels + " adet · " + size(plan.glassWidth, plan.glassHeight));
  app.button("Atölye kesim modu ve artık stok", () -> app.workshopCutSource(name, lines(plan), SlideMasterPlan.STOCK,
   SlideMasterPlan.KERF, COLORS[plan.color], () -> result(id, draft, plan)));
  app.button("Teklif ve maliyet", () -> {
   long net = 0, waste = 0;
   for (java.util.List<CutPacking.Bar> group : packed.values()) for (CutPacking.Bar bar : group) {
    int loss = bar.remaining() + bar.pieces.size() * SlideMasterPlan.KERF;
    net += bar.stock - loss;
    waste += loss;
   }
   app.extras().quote(name, net, waste, ShopDimensions.area(plan.glassWidth, plan.glassHeight, plan.order.panels),
    () -> result(id, draft, plan));
  });
  app.auditButton("slide.pdf","İmalat + optimizasyon PDF’si", () -> app.production().verifyBeforePdf(
   java.util.Collections.singletonList(ProductionSheets.slide(id, name, plan)), java.util.Collections.emptyList(),
   () -> app.previewSlideMasterPdf(name, plan, packed)));
  for (SlideMasterPlan.Cut row : plan.cuts) {
   LinearLayout card = section(row.profile, plan.profileTitle(row.profile));
   app.planLabel(card, ShopDimensions.mm(row.length) + " mm · " + row.quantity + " adet · " + row.basis,
    14, 0xffdff6ff);
  }
  int bars = 0;
  for (java.util.List<CutPacking.Bar> group : packed.values()) bars += group.size();
  app.note("Optimizasyon · " + bars + " stok çubuğu · Testere payı " + ShopDimensions.mm(SlideMasterPlan.KERF) + " mm/kesim");
  app.auditButton("slide.edit","Ölçüleri ve çizimi düzenle", () -> restore(id, draft));
 }

 private static java.util.List<TemaCutBatch.Line> lines(SlideMasterPlan plan) {
  java.util.List<TemaCutBatch.Line> result = new java.util.ArrayList<>();
  for (SlideMasterPlan.Cut cut : plan.cuts) result.add(new TemaCutBatch.Line(cut.profile.code,
   plan.profileName(cut.profile), cut.length, cut.quantity, cut.profile.miter ? "45° / 45°" : "90° / 90°"));
  return result;
 }

 static String size(int width, int height) {
  return (width > 0 ? ShopDimensions.mm(width) : "—") + " × " + (height > 0 ? ShopDimensions.mm(height) : "—") + " mm";
 }

 private LinearLayout section(SlideMasterPlan.Profile profile, String title) {
  LinearLayout card = app.planCard(app.body, 0xff172b44, 0xff254662, 0xff597d9b);
  app.planLabel(card, title + (profile.miter ? " · 45°/45°" : ""), 15, 0xffe8f8ff);
  if (TamBalkonSections.hasShape(profile.code)) {
   View image = new View(app) {
    @Override protected void onDraw(Canvas canvas) {
     super.onDraw(canvas);
     TamBalkonSections.draw(canvas, profile.code, app.dp(10), 0, app.dp(95), getHeight(), 0xff9fecea);
    }
   };
   image.setContentDescription(profile.code + " şematik kesiti");
   card.addView(image, new LinearLayout.LayoutParams(-1, app.dp(42)));
  }
  return card;
 }

 private EditText measure(String title, String initial) {
  EditText field = app.input(title, initial);
  field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
  return field;
 }

 private static SlideMasterPlan makePlan(EditText width, EditText height, EditText innerWidth, EditText innerHeight,
                                         EditText joint, int panels, SlideMasterPlan.StackSide side, int color, org.json.JSONObject catalogue) {
  SlideMasterPlan.Order order = new SlideMasterPlan.Order(
   value(width, "Dış en", 0), value(height, "Dış yükseklik", 0),
   value(innerWidth, "İç en", 0), value(innerHeight, "İç yükseklik", 0), panels, side,
   value(joint, "Yatay kanat payı", -1));
  return new SlideMasterPlan(order, color, WorkshopCatalog.corrections(catalogue, 1), WorkshopCatalog.aliases(catalogue));
 }

 private static int value(EditText field, String label, int whenEmpty) {
  String text = field.getText().toString().trim();
  return text.isEmpty() ? whenEmpty : ShopDimensions.tenths(text, label);
 }

 private void message(String text) { Toast.makeText(app, text, Toast.LENGTH_LONG).show(); }
}
