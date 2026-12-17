package com.profilkesim.pro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

final class TemaWorkshop {
 private static final int DRAWING_FILE = 46, DRAWING_CAMERA = 47;
 private static final int DRAWING_SCALE = TemaDrawingTemplate.SCALE;
 private static final String[] FRAME_EDGES = {"frameLeft", "frameTop", "frameRight", "frameBottom"};
 private static final int DECIMAL = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
 private static final int SIGNED = DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED;
 private final MainActivity app;
 private final Map<String, String> draft = new LinkedHashMap<>();
 private final Map<String, EditText> fields = new LinkedHashMap<>();
 private final int[] profileIndices = new int[5];
 private final TemaCatalog.Series series;
 private final Set<Integer> chosenSashes = new LinkedHashSet<>();
 private final List<TemaPosition> positions = new ArrayList<>();
 private final SharedPreferences preferences;
 private LinearLayout photoCard, form;
 private CheckBox adapter;
 private TemaPosition activePosition;
 private Runnable saveOpenEditor;
 private String stockText, kerfText;
 private boolean drawingReading, handwrittenCamera;
 private int corner, sashCorner, continuous, photoRequest;
 private Uri cameraUri;
 private Uri drawingUri;
 private Bitmap drawing;
 private DrawingDimensions recognized = new DrawingDimensions(-1, -1);

 TemaWorkshop(MainActivity app, TemaCatalog.Series series) {
  this(app, series, true);
 }

 TemaWorkshop(MainActivity app, TemaCatalog.Series series, boolean loadSavedPositions) {
  this.app = app;
  this.series = series;
  preferences = app.getPreferences(Activity.MODE_PRIVATE);
  stockText = preferences.getString(batchKey("stock"), "6000");
  kerfText = preferences.getString(batchKey("kerf"), String.valueOf(MainActivity.DEFAULT_KERF));
  if (loadSavedPositions) loadPositions();
  selectDefaultProfiles();
 }

 private String batchKey(String suffix) { return "tema.batch." + series.name() + "." + suffix; }

 private void selectDefaultProfiles() {
  TemaCatalog.Profile[][] groups = {series.frames, series.mullions, series.sashes, series.beads, series.beads};
  for (int i = 0; i < groups.length; i++) {
   profileIndices[i] = 0;
   String saved = preferences.getString(preference(i), "");
   for (int j = 0; j < groups[i].length; j++) if (groups[i][j].code.equals(saved)) profileIndices[i] = j;
  }
 }

 private static TemaLayout.Section section(TemaCatalog.Profile profile) {
  return new TemaLayout.Section(profile.code, profile.face);
 }

 private TemaLayout.Frame frame(TemaLayout.Section fallback, Map<String,Integer> selections) {
  TemaLayout.Section[] sides = new TemaLayout.Section[4];
  for (int i = 0; i < sides.length; i++) {
   Integer index = selections.get(FRAME_EDGES[i]);
   if (index == null) index = selections.get("frame");
   sides[i] = index == null ? fallback : section(series.frames[index]);
  }
  TemaJoinery.Corner[] corners = new TemaJoinery.Corner[4];
  for (int i = 0; i < corners.length; i++) {
   Integer index = selections.get("corner" + i);
   if (index != null) corners[i] = TemaJoinery.Corner.values()[index];
  }
  int[][] angles = new int[4][2];
  for (int side = 0; side < angles.length; side++) {
   for (int end = 0; end < angles[side].length; end++) {
    angles[side][end] = selections.getOrDefault(frameAngleKey(side, end), 0);
   }
  }
  Map<String,Integer> rails = new LinkedHashMap<>();
  for (Map.Entry<String,Integer> entry : selections.entrySet()) {
   if (entry.getKey().startsWith("a:rail:")) rails.put(entry.getKey(), entry.getValue());
  }
  return new TemaLayout.Frame(sides[0], sides[1], sides[2], sides[3], corners, angles, rails);
 }

 private static String frameAngleKey(int side, int end) {
  return "a:frame:" + side + ":" + end;
 }

 private List<TemaLayout.Record> layoutRecords(List<int[]> lines) {
  return layoutRecords(lines, null);
 }

 private List<TemaLayout.Record> layoutRecords(List<int[]> lines, TemaLayout.Section defaultProfile) {
  List<TemaLayout.Record> records = new ArrayList<>();
  for (int[] line : lines) {
   TemaLayout.Section profile = line[4] == -1 ? defaultProfile
    : line[4] >= 0 && line[4] < series.mullions.length ? section(series.mullions[line[4]]) : null;
   if (profile == null) throw new IllegalArgumentException("Kayıt profilini yeniden seçin.");
   records.add(new TemaLayout.Record(line[0], line[1], line[2], line[3], profile));
  }
  return records;
 }

 private void migrateCatalogueFaces() {
  if (series == TemaCatalog.Series.ALDOKS && !draft.containsKey("catalogueFaces")) {
   if ("T.3004".equals(value("code0")) && "58,5".equals(value("face0"))) draft.put("face0", "42");
   draft.put("catalogueFaces", "1");
  }
  if (series == TemaCatalog.Series.ALDOKS) {
   updateOldCatalogueFace(0, "T.3007", 907);
   updateOldCatalogueFace(1, "T.3009", 1100);
   updateOldCatalogueFace(2, "T.3002", 590);
   updateOldCatalogueFace(2, "T.3002", 600);
   updateOldCatalogueFace(2, "T.3008", 1100);
  }
  if (series == TemaCatalog.Series.ALDOKS && "T.3005".equals(value("code2"))) {
   draft.put("face2", mm(series.find("T.3005").face));
  }
 }

 private void updateOldCatalogueFace(int role, String code, int oldFace) {
  if (!code.equals(value("code" + role))) return;
  String key = "face" + role;
  try {
   if (ShopDimensions.tenths(value(key), "Profil payı") == oldFace) draft.put(key, mm(series.find(code).face));
  } catch (IllegalArgumentException ignored) {
   // Leave incomplete or manually entered values available in the editor.
  }
 }

 private String preference(int role) { return "tema.profile." + series.name() + "." + role; }

 void open() {
  app.page(series.displayTitle() + " · İmalat");
  TemaCatalog.Series manufacturingFamily = MainActivity.joineryManufacturingFamily(series);
  if (manufacturingFamily != null) app.pageBack = () -> app.openJoineryManufacturingFolder(manufacturingFamily);
  else if (series.pvc != null) app.pageBack = app::openPvcSystems;
  else if (series.insulated) app.pageBack = app::openInsulatedSystems;
  if (series.balcony != null) app.pageBack = app::openBalconySystems;
  form = app.body;
  LinearLayout material = section("Stok ve testere");
  LinearLayout row = horizontal(material);
  EditText stock = app.input(column(row), "Stok boyu (mm)", stockText);
  EditText kerf = app.input(column(row), "Testere payı (mm/kesim)", kerfText);
  stock.setInputType(DECIMAL);
  kerf.setInputType(DECIMAL);
  Runnable save = () -> {
   stockText = stock.getText().toString();
   kerfText = kerf.getText().toString();
   preferences.edit().putString(batchKey("stock"), stockText).putString(batchKey("kerf"), kerfText).apply();
  };
  stock.addTextChangedListener(watcher(save));
  kerf.addTextChangedListener(watcher(save));

  LinearLayout jobs = section("Doğrama pozları");
  chooseButton(jobs, series.insulated || series.balcony != null ? "Kendin Çiz" : "+ Yeni poz çiz", () -> newPosition(null));
  if (MainActivity.joineryManufacturingFamily(series)!=null) chooseButton(jobs, "El yazısı çizimi tara ve imalata hazırla", this::openHandwrittenScan);
  else chooseButton(jobs, "Gemini ile çizim tara", this::pickGeminiDrawing);
  if (series.balcony != null) {
   chooseButton(jobs, "Fotoğraftan çizim oku", this::pickDrawingPhoto);
   chooseButton(jobs, "Üretici teknik dokümanı", () -> openUrl(series.url));
   String description = series.balcony == BalconyPlan.Rules.OUTLINE
    ? "Yerleşim çizimi ve PDF kullanılabilir. Otomatik kesim payı için seri imalat tablosu gerekir."
    : "Düz, tek cephe ve eşit kanatlı sistem için katalog hesabı.";
   app.planLabel(jobs, description, 14, 0xffc9dbe3);
  }
  if (series.pvc != null) {
   chooseButton(jobs, "Fotoğraftan Çizim Oku", this::pickDrawingPhoto);
   chooseButton(jobs, "Üretici teknik dokümanı", () -> openUrl(series.url));
  }
  if (series.insulated && series.pvc == null) {
   app.planLabel(jobs, "Çizim PDF’i alınabilir. İmalat listesi için mevcut kesim föyünü tarayın.", 14, 0xffc9dbe3);
   if (!series.url.isEmpty()) chooseButton(jobs, "Teknik katalog PDF’i", () -> openUrl(series.url));
  }
  chooseButton(jobs, series.insulated ? "Fotoğraftan liste oku" : "Kesim listesi tara", () -> app.openTemaCutReview(series, this::acceptScannedCuts, this::open));
  if (positions.isEmpty()) app.planLabel(jobs, "Poz ekleyerek çizime başlayın veya bir kesim föyü tarayın.", 14, 0xffc9dbe3);
  for (TemaPosition position : positions) {
   LinearLayout card = app.planCard(jobs, 0xff183447, 0xff214951, series.accent);
   String state = position.cuts.isEmpty() ? "Çizim taslağı" : position.drawing == null ? "Onaylı tarama" : "Onaylı çizim";
   app.planLabel(card, position.name + " · " + state, 16, Color.WHITE)
    .setTypeface(null, android.graphics.Typeface.BOLD);
   if (!position.source.isEmpty()) app.planLabel(card, position.source, 13, 0xffc9dbe3);
   LinearLayout actions = horizontal(card);
   if (position.drawing != null || position.cuts.isEmpty()) {
    chooseButton(column(actions), "Çizimi aç", () -> editPosition(position, null));
   }
   if (!position.cuts.isEmpty()) chooseButton(column(actions), "Föyü aç", () -> openPositionSheet(position));
   chooseButton(column(actions), "Poz ayarları", () -> positionOptions(position));
   if (position.drawing != null) chooseButton(card, "Çizimi PDF al", () -> exportSavedDrawing(position));
  }
  if (!readyCuts().isEmpty()) app.button("Birleşik stok planını aç", () -> openOptimization(null));
  photoCard = section("Çizim dosyasından ölçü al");
  showPhotoCard();
  if (manufacturingFamily != null) app.button("İmalat klasörüne dön", () -> app.openJoineryManufacturingFolder(manufacturingFamily));
  else if (series.pvc != null) app.button("PVC markaları", app::openPvcSystems);
  else if (series.insulated) app.button("Isı yalıtım sistemleri", app::openInsulatedSystems);
  if (series.balcony != null) app.button("Cam balkon markaları", app::openBalconySystems);
  app.button("Ana menü", app::home);
 }

 private void buildAdvanced(LinearLayout panel) {
  if (!series.url.isEmpty()) chooseButton(panel, "Marka kataloğunu aç", () -> openUrl(series.url));
  String[] corners = {"45° gönye · uzun uç", "90° düz · dikeyler tam boy", "90° düz · yataylar tam boy"};
  choiceControl(panel, "Kasa köşesi", corners, corner, i -> corner = i);
  choiceControl(panel, "Kanat köşesi", corners, sashCorner, i -> sashCorner = i);
  choiceControl(panel, "Kayıt birleşimi", new String[]{"Dikey kayıtlar sürekli", "Yatay kayıtlar sürekli"},
   continuous, i -> continuous = i);
  if (!series.insulated) app.note("Cam çıtaları standartta 90° düz kesilir. 45° yalnız kasa/kanat gönye birleşimi içindir; açılı çizim seçerseniz çıta açıları şekilden ayrıca gösterilir.");
  if (series == TemaCatalog.Series.ALDOKS) {
   chooseBead(panel, 3, "Sabit cam çıtası");
   chooseBead(panel, 4, "Kanat cam çıtası");
  }
  if (series == TemaCatalog.Series.C60) {
   adapter = new CheckBox(app);
   adapter.setText(TemaCatalog.C60_ADAPTER.label());
   adapter.setTextColor(0xffeefbff);
   adapter.setChecked(true);
   adapter.setEnabled(false);
   panel.addView(adapter);
  }
  EditText extra = field(panel, "extraCuts", "Ek kesimler · kod;ölçü;adet;açı", "", InputType.TYPE_CLASS_TEXT);
  extra.setSingleLine(false);
  extra.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
 }

 private void chooseBead(LinearLayout panel, int role, String label) {
  String[] choices = new String[series.beads.length];
  for (int i = 0; i < choices.length; i++) choices[i] = series.beads[i].label();
  choiceControl(panel, label, choices, profileIndices[role], index -> profileIndices[role] = index);
 }

 private void choiceControl(LinearLayout parent, String name, String[] choices, int initial, Option selected) {
  Button button = chooseButton(parent, name + " · " + choices[initial], null);
  int[] current = {initial};
  button.setOnClickListener(v -> choose(name, choices, current[0], index -> {
   current[0] = index;
   selected.selected(index);
   button.setText(name + " · " + choices[index]);
  }));
 }

 private LinearLayout horizontal(LinearLayout parent) {
  LinearLayout row = new LinearLayout(app);
  parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
  return row;
 }

 private LinearLayout column(LinearLayout row) {
  LinearLayout column = new LinearLayout(app);
  column.setOrientation(LinearLayout.VERTICAL);
  LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1);
  size.setMargins(app.dp(3), 0, app.dp(3), 0);
  row.addView(column, size);
  return column;
 }

 private static TextWatcher watcher(Runnable action) {
  return new TextWatcher() {
   @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
   @Override public void onTextChanged(CharSequence s, int start, int before, int count) { action.run(); }
   @Override public void afterTextChanged(Editable s) {}
  };
 }

 private void drawEditor(DrawingDimensions imported) {
  try { if (series.balcony != null) openBalconyEditor(imported); else openDrawEditor(imported); } catch (RuntimeException ex) { android.util.Log.e("TemaWorkshop", "Drawing editor initialization", ex); toast("Çizim açılamadı: "+ex.getClass().getSimpleName()); }
 }
 private void openBalconyEditor(DrawingDimensions imported) {
  TemaPosition position = activePosition;
  ScrollView scroll = new ScrollView(app);
  LinearLayout panel = new LinearLayout(app);
  panel.setOrientation(LinearLayout.VERTICAL);
  panel.setPadding(app.dp(12), app.dp(8), app.dp(12), app.dp(12));
  panel.setBackgroundColor(0xff10263b);
  scroll.addView(panel);
  LinearLayout row = horizontal(panel);
  EditText width = app.input(column(row), "Dış en (mm)", imported == null ? value("width") : mm(imported.width));
  EditText height = app.input(column(row), "Dış boy (mm)", imported == null ? value("height") : mm(imported.height));
  String initialPanels = value("balconyPanels");
  if (imported != null && imported.vertical >= 1 && imported.horizontal <= 0) {
   initialPanels = String.valueOf(imported.vertical + 1);
  }
  EditText count = app.input(panel, "Kanat adedi", initialPanels.isEmpty() ? "3" : initialPanels);
  width.setInputType(DECIMAL);
  height.setInputType(DECIMAL);
  count.setInputType(InputType.TYPE_CLASS_NUMBER);
  CheckBox left = new CheckBox(app);
  left.setText("Kanatlar solda toplansın");
  left.setTextColor(0xffdcf6ff);
  left.setChecked("1".equals(value("balconyLeft")));
  panel.addView(left);
  if (imported != null) app.planLabel(panel, "Fotoğraftan gelen dış ölçüleri ve kanat adedini kontrol edin. Çizim düz tek cepheyi gösterir.", 14, 0xffcfe9ff);
  BalconyPlan[] outline = {null}, calculated = {null};
  View preview = new View(app) {
   private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
   @Override protected void onDraw(Canvas canvas) {
    if (outline[0] != null) BalconyElevation.draw(canvas, paint, outline[0], 0, 0, getWidth(), getHeight());
   }
  };
  preview.setBackgroundColor(0xfff3f9fc);
  panel.addView(preview, new LinearLayout.LayoutParams(-1, app.dp(240)));
  LinearLayout results = new LinearLayout(app);
  results.setOrientation(LinearLayout.VERTICAL);
  panel.addView(results);
  Runnable refresh = () -> {
   results.removeAllViews();
   outline[0] = calculated[0] = null;
   try {
    String w = width.getText().toString(), h = height.getText().toString(), n = count.getText().toString();
    outline[0] = balconyPlan(BalconyPlan.Rules.OUTLINE, w, h, n, left.isChecked());
    calculated[0] = balconyPlan(series.balcony, w, h, n, left.isChecked());
    BalconyPlan plan = calculated[0];
    outline[0] = plan;
    if (!plan.cuts.isEmpty()) {
     app.planLabel(results, "Cam · " + plan.glassSize() + " · " + plan.panels + " adet", 16, 0xff80f6dc);
     if (plan.sashHeight > 0) app.planLabel(results, "Kanat yüksekliği · " + BalconyPlan.mm(plan.sashHeight), 14, 0xffdff6ff);
     for (String allowance : plan.allowances) app.planLabel(results, allowance, 13, 0xffc6ddeb);
     for (BalconyPlan.Cut cut : plan.cuts) {
      app.planLabel(results, cut.code + " · " + cut.part + " · " + BalconyPlan.mm(cut.length)
       + " × " + cut.quantity, 14, 0xffdff6ff);
     }
    }
   } catch (IllegalArgumentException error) {
    app.planLabel(results, error.getMessage(), 14, 0xffffc389);
   }
   preview.invalidate();
  };
  for (EditText field : new EditText[]{width, height, count}) field.addTextChangedListener(watcher(refresh));
  left.setOnCheckedChangeListener((button, checked) -> refresh.run());
  Runnable save = () -> {
   draft.put("width", width.getText().toString());
   draft.put("height", height.getText().toString());
   draft.put("balconyPanels", count.getText().toString());
   draft.put("balconyLeft", left.isChecked() ? "1" : "0");
   position.drawing = snapshotDraft();
   savePositions();
   if (outline[0] != null) recordDrawing(position);
  };
  AlertDialog dialog = new AlertDialog.Builder(app).setTitle(position.name + " · " + series.displayTitle())
   .setView(scroll).setNegativeButton("Taslağı kaydet", null).setPositiveButton("Çizimi PDF al", null).create();
  dialog.setOnShowListener(view -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
   if (calculated[0] == null) {
    toast("PDF için ölçüleri ve kanat adedini kontrol edin.");
    return;
   }
   save.run();
   previewBalcony(position, calculated[0]);
  }));
  dialog.setOnDismissListener(view -> {
   saveOpenEditor = null;
   save.run();
   if (!app.isFinishing() && !app.isDestroyed()) open();
  });
  refresh.run();
  saveOpenEditor = save;
  dialog.show();
  if (dialog.getWindow() != null) dialog.getWindow().setSoftInputMode(
   android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
 }

 private BalconyPlan balconyPlan(BalconyPlan.Rules rules, String width, String height, String panels, boolean left) {
  return new BalconyPlan(rules, ShopDimensions.tenths(width, "Dış en"),
   ShopDimensions.tenths(height, "Dış boy"), MainActivity.cutNumber(panels, "Kanat adedi"), left);
 }

 private void previewBalcony(TemaPosition position, BalconyPlan balcony) {
  TemaJoinery.Order order = new TemaJoinery.Order();
  order.width = balcony.width;
  order.height = balcony.height;
  order.balcony = balcony;
  try {
   int stock = ShopDimensions.tenths(stockText, "Stok boyu");
   int kerf = ShopDimensions.tenths(kerfText, "Testere payı");
   app.previewTemaPdf(position.name, series, order, null, java.util.Collections.emptySet(), stock, kerf);
  } catch (IllegalArgumentException error) {
   toast(error.getMessage());
  }
 }

 private void openDrawEditor(DrawingDimensions imported) {
  TemaPosition editingPosition = activePosition;
  ScrollView scroll = new ScrollView(app);
  LinearLayout panel = new LinearLayout(app);
  panel.setOrientation(LinearLayout.VERTICAL);
  panel.setPadding(app.dp(12), app.dp(8), app.dp(12), app.dp(8));
  scroll.addView(panel);
  EditText[] sizes = new EditText[2];
  String[] sizeKeys = {"width", "height"};
  LinearLayout dimensions = new LinearLayout(app);
  for (int i = 0; i < 2; i++) {
   LinearLayout cell = column(dimensions);
   sizes[i] = app.input(cell, i == 0 ? "Dış en (mm)" : "Dış boy (mm)", value(sizeKeys[i]));
   sizes[i].setInputType(DECIMAL);
   sizes[i].setSingleLine(true);
  }
  EditText scannedQty=field(column(dimensions), "qty", "Adet", "1", InputType.TYPE_CLASS_NUMBER);
  if(imported!=null&&imported.quantity>0)scannedQty.setText(String.valueOf(imported.quantity));
  TemaCatalog.Profile[][] groups = {series.frames,series.mullions,series.sashes};
  Map<String,Integer> lineProfiles = new LinkedHashMap<>();
  int[] picks = profileIndices.clone();
  Runnable[] refreshDrawing={()->{}};
  Runnable[] beforeProfileChange={()->{}};
  Button[] profileButtons=new Button[3];
  String[] names = {"Kasa","Orta kayıt","Kanat"};
  for(int i=0;i<3;i++){
   final int role=i;
   Button b=new Button(app); b.setAllCaps(false); b.setText(names[i]+" · "+groups[i][picks[i]].label()); WorkshopActions.style(app, b, WorkshopActions.Tone.EDIT); panel.addView(b);profileButtons[i]=b;
   b.setOnClickListener(v->chooseProfile(names[role],groups[role],picks[role],index->{beforeProfileChange[0].run();picks[role]=index;if(role==0)lineProfiles.remove("frame");b.setText(names[role]+" · "+groups[role][index].label());refreshDrawing[0].run();}));
  }
  java.util.TreeSet<Integer> xs=new java.util.TreeSet<>(), ys=new java.util.TreeSet<>();
  java.util.Set<Integer> openings=new java.util.HashSet<>();
  java.util.Set<Integer> leftCells=new java.util.HashSet<>(), emptyCells=new java.util.HashSet<>();
  java.util.ArrayDeque<Runnable> undo=new java.util.ArrayDeque<>();
  java.util.ArrayList<int[]> localLines=new java.util.ArrayList<>();
  java.util.function.Supplier<java.util.ArrayList<int[]>> bays = () ->
   TemaRecordPlacement.bays(xs, ys, localLines, DRAWING_SCALE);
  MainActivity.PhotoResult<List<int[]>> keepBays = before ->
   retainBays(before, bays.get(), openings, leftCells, emptyCells, lineProfiles);
  java.util.function.BiFunction<Integer,Integer,Integer> hit=(x,y)->{java.util.ArrayList<int[]> cells=bays.get();for(int i=0;i<cells.size();i++){int[] z=cells.get(i);if(x>=z[0]&&x<=z[2]&&y>=z[1]&&y<=z[3])return i+1;}return 0;};
  int[] mode={8};
  int[] placementProfile={0};
  TemaRecordPlacement.Start[] pendingRecord = {null};
  boolean[] frameAdded={editingPosition.drawing != null};
  try {
   org.json.JSONObject saved=new org.json.JSONObject(value("editorDrawing"));
   frameAdded[0]=saved.optBoolean("frame");
    int scale=saved.optInt("coordinateScale",1000)==1000?1000:1;
   for(String key:new String[]{"xs","ys","openings","left","empty"}){
    org.json.JSONArray a=saved.getJSONArray(key);
    java.util.Set<Integer> target=key.equals("xs")?xs:key.equals("ys")?ys:key.equals("openings")?openings:key.equals("left")?leftCells:emptyCells;
    for(int i=0;i<a.length();i++)target.add(a.getInt(i)*(key.equals("xs")||key.equals("ys")?scale:1));
   }
   org.json.JSONArray lines=saved.getJSONArray("lines");
   for(int i=0;i<lines.length();i++){org.json.JSONArray a=lines.getJSONArray(i);int[] q=new int[5];for(int j=0;j<5;j++)q[j]=a.getInt(j)*(j<4?scale:1);localLines.add(q);}
   org.json.JSONObject p=saved.getJSONObject("profiles");java.util.Iterator<String> keys=p.keys();while(keys.hasNext()){String k=keys.next();lineProfiles.put(scale!=1&&(k.startsWith("v")||k.startsWith("h"))?k.substring(0,1)+(Integer.parseInt(k.substring(1))*scale):k,p.getInt(k));}
   org.json.JSONArray a=saved.getJSONArray("picks");for(int i=0;i<3;i++)picks[i]=a.getInt(i);
   for(int i=0;i<2;i++)sizes[i].setText(saved.getString(sizeKeys[i]));
  }catch(org.json.JSONException | RuntimeException ignored){}

  if (editingPosition.drawing != null && value("editorDrawing").isEmpty()) {
   restoreLegacyGrid(xs, ys, openings, leftCells, emptyCells, localLines, lineProfiles);
  }

  for(int i=0;i<3;i++){ if(picks[i]<0||picks[i]>=groups[i].length)picks[i]=0; profileButtons[i].setText(names[i]+" · "+groups[i][picks[i]].label()); }
  lineProfiles.entrySet().removeIf(e->{if(e.getKey().startsWith(TemaMiterGeometry.PREFIX))return e.getValue()<=0||e.getValue()>=1800;if(e.getKey().equals(TemaAngledLayout.TOP)||e.getKey().equals(TemaAngledLayout.BOTTOM))return Math.abs(e.getValue())>=900;if(e.getKey().startsWith("a:"))return !TemaLayout.isCutAngle(e.getValue());int role=e.getKey().startsWith("frame")?0:e.getKey().startsWith("s")?2:1;return e.getValue()<0||e.getValue()>=(e.getKey().startsWith("corner")?TemaJoinery.Corner.values().length:groups[role].length);});
  localLines.removeIf(q->q[4]<0||q[4]>=groups[1].length);
  if(imported!=null){
   draft.put("drawingScanText", imported.sourceText);
   frameAdded[0]=true;xs.clear();ys.clear();localLines.clear();openings.clear();leftCells.clear();emptyCells.clear();lineProfiles.clear();
   if(imported.width>0)sizes[0].setText(mm(imported.width));
   if(imported.height>0)sizes[1].setText(mm(imported.height));
   if (imported.sketch != null && imported.sketch.frames == 1) {
    localLines.addAll(TemaRecordPlacement.orderScannedSegments(imported.sketch.records, DRAWING_SCALE, picks[1]));
    if (localLines.size() < imported.sketch.records.size()) {
     toast("Bazı kayıt uçları kasaya veya başka bir kayda bağlanamadı. Krokiyle karşılaştırıp tamamlayın.");
    }
    applyScannedPanels(bays.get(), imported.sketch.panels, openings, leftCells, emptyCells);
   } else {
    xs.addAll(imported.xRecords);
    ys.addAll(imported.yRecords);
   }

  }
  java.util.ArrayDeque<Runnable> redo=new java.util.ArrayDeque<>();
  java.util.function.Supplier<Runnable> snapshot=()->{
   java.util.TreeSet<Integer> oldX=new java.util.TreeSet<>(xs),oldY=new java.util.TreeSet<>(ys);
   java.util.Set<Integer> oldO=new java.util.HashSet<>(openings),oldL=new java.util.HashSet<>(leftCells),oldE=new java.util.HashSet<>(emptyCells);
   java.util.Map<String,Integer> oldP=new java.util.HashMap<>(lineProfiles);
   java.util.ArrayList<int[]> oldLines=new java.util.ArrayList<>();for(int[] q:localLines)oldLines.add(q.clone());
   boolean oldFrame=frameAdded[0];int[] oldPicks=picks.clone();
   String[] oldSizes={sizes[0].getText().toString(),sizes[1].getText().toString()};
   return ()->{xs.clear();xs.addAll(oldX);ys.clear();ys.addAll(oldY);openings.clear();openings.addAll(oldO);leftCells.clear();leftCells.addAll(oldL);emptyCells.clear();emptyCells.addAll(oldE);lineProfiles.clear();lineProfiles.putAll(oldP);localLines.clear();localLines.addAll(oldLines);frameAdded[0]=oldFrame;System.arraycopy(oldPicks,0,picks,0,picks.length);for(int i=0;i<3;i++)profileButtons[i].setText(names[i]+" · "+groups[i][picks[i]].label());for(int i=0;i<2;i++)sizes[i].setText(oldSizes[i]);};
  };
  Runnable checkpoint=()->{undo.push(snapshot.get());redo.clear();};
  beforeProfileChange[0]=checkpoint;
  TextView drawingStatus=new TextView(app);drawingStatus.setText(imported!=null?"Fotoğraf taslağı: kayıt yerlerini, kanatları ve ölçüleri doğrulayın.":frameAdded[0]?"Araç seçin ve çizime dokunun.":"Önce kasa ekleyin.");panel.addView(drawingStatus);
  EditText jointEdit=new EditText(app); jointEdit.setInputType(SIGNED); jointEdit.setText(value("joint"));
  app.planLabel(panel,"Kasa bağlantı payı (mm/uç)",14,Color.DKGRAY);panel.addView(jointEdit);
  EditText recordJoint=new EditText(app);recordJoint.setInputType(SIGNED);recordJoint.setText(value("mullionJoint"));panel.addView(recordJoint);recordJoint.setHint("Orta kayda bağlantı payı (mm/uç)");
  Runnable persistDrawing=()->{
   try{
    org.json.JSONObject o=new org.json.JSONObject();
    o.put("coordinateScale",1000000);o.put("frame",frameAdded[0]);o.put("xs",new org.json.JSONArray(xs));o.put("ys",new org.json.JSONArray(ys));o.put("openings",new org.json.JSONArray(openings));o.put("left",new org.json.JSONArray(leftCells));o.put("empty",new org.json.JSONArray(emptyCells));
    org.json.JSONArray lines=new org.json.JSONArray();for(int[] q:localLines){org.json.JSONArray a=new org.json.JSONArray();for(int n:q)a.put(n);lines.put(a);}o.put("lines",lines);
    o.put("profiles",new org.json.JSONObject(lineProfiles));
    org.json.JSONArray p=new org.json.JSONArray();for(int n:picks)p.put(n);o.put("picks",p);
    for(int i=0;i<2;i++)o.put(sizeKeys[i],sizes[i].getText().toString());
    o.put("joint",jointEdit.getText().toString());o.put("recordJoint",recordJoint.getText().toString());
    draft.put("editorDrawing",o.toString());
   }catch(org.json.JSONException ex){toast("Çizim kaydedilemedi.");}
  };
  try{org.json.JSONObject o=new org.json.JSONObject(value("editorDrawing"));jointEdit.setText(o.optString("joint",jointEdit.getText().toString()));recordJoint.setText(o.optString("recordJoint",recordJoint.getText().toString()));}catch(org.json.JSONException ignored){}
  java.util.function.Supplier<java.util.ArrayList<int[]>> records=()->{
   java.util.ArrayList<int[]> all=new java.util.ArrayList<>(localLines);
   for(int x:xs)all.add(new int[]{x,0,x,1000000,lineProfiles.getOrDefault("v"+x,picks[1])});
   for(int y:ys)all.add(new int[]{0,y,1000000,y,lineProfiles.getOrDefault("h"+y,picks[1])});
   return all;
  };
  java.util.function.Supplier<TemaLayout.Frame> editorFrame = () -> frame(section(groups[0][picks[0]]), lineProfiles);
  java.util.function.Supplier<TemaLayout> geometry = () -> new TemaLayout(
   ShopDimensions.tenths(sizes[0].getText().toString(),"En"), ShopDimensions.tenths(sizes[1].getText().toString(),"Boy"),
   editorFrame.get(), DRAWING_SCALE, bays.get(), layoutRecords(records.get()), floorOpenings(openings));
  TemaOpeningResize.Resolver resizeLayout = drawing -> new TemaLayout(drawing.width, drawing.height,
   frame(section(groups[0][picks[0]]), drawing.profiles), DRAWING_SCALE,
   drawing.cells(), layoutRecords(drawing.records(picks[1])), floorOpenings(openings));
  java.util.function.Supplier<TemaOpeningResize.Drawing> resizeDrawing = () -> new TemaOpeningResize.Drawing(
   ShopDimensions.tenths(sizes[0].getText().toString(), "Dış en"),
   ShopDimensions.tenths(sizes[1].getText().toString(), "Dış boy"), DRAWING_SCALE, xs, ys, localLines, lineProfiles);
  java.util.function.IntFunction<TemaLayout.Section> selectedSash = number -> openings.contains(number)
   ? section(groups[2][lineProfiles.getOrDefault("s" + number, picks[2])]) : null;
  TemaLayout.Section skirtProfile = section(series.skirt());
  int skirtOption = groups[2].length;
  TemaCatalog.Profile[] sashOptions = java.util.Arrays.copyOf(groups[2], skirtOption + 1);
  sashOptions[skirtOption] = series.skirt();
  java.util.function.BiConsumer<Integer,Integer> applySashProfile = (number, index) -> {
   if (index == skirtOption) {
    lineProfiles.putIfAbsent("s" + number, picks[2]);
    lineProfiles.put("e" + number, 0);
   } else {
    lineProfiles.put("s" + number, index);
    lineProfiles.remove("e" + number);
   }
  };
  java.util.function.IntFunction<TemaLayout.Section> selectedSkirt = number ->
   openings.contains(number) && lineProfiles.containsKey("e" + number) ? skirtProfile : null;
  java.util.function.Supplier<TemaJoinery.Order> editorOrder = () ->
   angledEditorOrder(geometry.get(), lineProfiles, openings, emptyCells, selectedSash, selectedSkirt);
  java.util.function.IntFunction<int[]> allowances = count -> {
   int[] deductions = new int[count];
   for (int i = 0; i < count; i++) {
    int number = i + 1;
    if (emptyCells.contains(number)) continue;
    int[] glass = glassDeductions(selectedSash.apply(number), selectedSkirt.apply(number));
    deductions[i] = Math.min(glass[0], glass[1]);
   }
   return deductions;
  };
  MainActivity.PhotoResult<TemaOpeningResize.Drawing> applyDrawing = model -> {
   TemaLayout updated = resizeLayout.layout(model);
   for (int i = 0; i < updated.bays.size(); i++) {
    int number = i + 1;
    if (emptyCells.contains(number)) continue;
    TemaLayout.Section sash = openings.contains(number)
     ? section(groups[2][model.profiles.getOrDefault("s" + number, picks[2])]) : null;
    TemaLayout.Section skirt = sash != null && model.profiles.containsKey("e" + number) ? skirtProfile : null;
    if (glassSize(updated.bays.get(i), sash, skirt) == null) {
     throw new IllegalArgumentException(number + ". bölmede cam açıklığı yetersiz.");
    }
   }
   checkpoint.run();
   xs.clear(); xs.addAll(model.columns);
   ys.clear(); ys.addAll(model.rows);
   localLines.clear(); localLines.addAll(model.local);
   lineProfiles.clear(); lineProfiles.putAll(model.profiles);
   sizes[0].setText(mm(model.width));
   sizes[1].setText(mm(model.height));
   persistDrawing.run();
  };
  java.util.function.Function<int[],int[]> net = cell -> {
   TemaLayout layout = geometry.get();
   List<int[]> coordinates = bays.get();
   for (int i = 0; i < coordinates.size(); i++) {
    if (!java.util.Arrays.equals(cell, coordinates.get(i))) continue;
    TemaLayout.Opening opening = layout.bays.get(i);
    return new int[]{opening.width(), opening.height(), layout.innerWidth, layout.innerHeight};
   }
   throw new IllegalArgumentException("Bölme sınırı bulunamadı.");
  };
  TemaDrawingViewport board = new TemaDrawingViewport(app) {
   android.graphics.Paint paint=new android.graphics.Paint(3);
   float left=24,top=24,right,bottom, innerLeft,innerRight,innerTop,innerBottom;
   TemaAngledLayout angled;
   final TemaAngledDiagram angledDiagram = new TemaAngledDiagram();
   final android.graphics.Paint dim=new android.graphics.Paint(3);
   final TemaElevation elevation = new TemaElevation(series, app.getResources().getDisplayMetrics().density);
   final TemaBayDimensions bayDimensions = new TemaBayDimensions();
   private void measure(android.graphics.Canvas c,float x,float y,float X,float Y,String label){
    dim.setColor(0xffc5eaff);dim.setStrokeWidth(app.dp(1));dim.setStyle(android.graphics.Paint.Style.STROKE);c.drawLine(x,y,X,Y,dim);
    float dx=X-x,dy=Y-y,len=(float)Math.hypot(dx,dy);if(len<1)return;dx/=len;dy/=len;float k=app.dp(5);
    for(int i=0;i<2;i++){float px=i==0?x:X,py=i==0?y:Y,sign=i==0?1:-1;c.drawLine(px-dy*k,py+dx*k,px+dy*k,py-dx*k,dim);c.drawLine(px,py,px+sign*dx*k-dy*k/2,py+sign*dy*k+dx*k/2,dim);c.drawLine(px,py,px+sign*dx*k+dy*k/2,py+sign*dy*k-dx*k/2,dim);}
    c.save();c.translate((x+X)/2,(y+Y)/2);if(Math.abs(dy)>Math.abs(dx))c.rotate(-90);dim.setStyle(android.graphics.Paint.Style.FILL);dim.setTextSize(app.dp(8));dim.setTextAlign(android.graphics.Paint.Align.CENTER);float w=dim.measureText(label)/2+app.dp(3);dim.setColor(0xfff8fafc);c.drawRoundRect(-w,-app.dp(8),w,app.dp(8),4,4,dim);dim.setColor(0xff075985);c.drawText(label,0,app.dp(3),dim);c.restore();
   }
   @Override protected void drawBoard(android.graphics.Canvas c){ if(getWidth()<=app.dp(54)||getHeight()<=app.dp(70))return; left=app.dp(42);top=app.dp(52);right=getWidth()-app.dp(42);bottom=getHeight()-app.dp(42);if(right<=left||bottom<=top)return;try{float ratio=Float.parseFloat(sizes[0].getText().toString().replace(',','.'))/Float.parseFloat(sizes[1].getText().toString().replace(',','.'));if(ratio>0&&Float.isFinite(ratio)){float w=right-left,h=bottom-top;if(w/h>ratio){float d=(w-h*ratio)/2;left+=d;right-=d;}else{float d=(h-w/ratio)/2;top+=d;bottom-=d;}}}catch(RuntimeException ignored){} paint.setStyle(android.graphics.Paint.Style.FILL);
    c.drawColor(0xff061426);paint.setShader(new android.graphics.LinearGradient(0,0,getWidth(),getHeight(),0xff07192e,0xff020b18,android.graphics.Shader.TileMode.CLAMP));c.drawRect(0,0,getWidth(),getHeight(),paint);paint.setShader(null); paint.setColor(0xff18334d);paint.setStrokeWidth(1);for(int x=0;x<getWidth();x+=app.dp(20))c.drawLine(x,0,x,getHeight(),paint);for(int y=0;y<getHeight();y+=app.dp(20))c.drawLine(0,y,getWidth(),y,paint); paint.setColor(0xff34495e); paint.setStrokeWidth(7);paint.setStyle(android.graphics.Paint.Style.STROKE);
    angled = null;
    if(!frameAdded[0])return;
    TemaLayout layout;
    boolean measured = true;
    try {
     layout = geometry.get();
    } catch (IllegalArgumentException error) {
     measured = false;
     if (sizes[0].length() > 0 && sizes[1].length() > 0) return;
     try { layout = new TemaLayout(20000, 20000, editorFrame.get(), DRAWING_SCALE, bays.get(), layoutRecords(records.get()), floorOpenings(openings)); }
     catch (IllegalArgumentException ignored) { return; }
    }
    float sx = (right-left)/layout.width, sy = (bottom-top)/layout.height;
    innerLeft = left + layout.frame.left.face * sx;
    innerTop = top + layout.frame.top.face * sy;
    innerRight = right - layout.frame.right.face * sx;
    innerBottom = bottom - layout.bottomFace * sy;
    if (hasOutlineSlope(lineProfiles)) {
     try {
      TemaJoinery.Order order = angledEditorOrder(layout, lineProfiles, openings, emptyCells, selectedSash, selectedSkirt);
      boolean[] status = null;
      if (TemaMiterGeometry.active(lineProfiles)) {
       TemaMiterGeometry.Result fit = TemaMiterGeometry.solve(layout, lineProfiles, order.continuous);
       status = fit.green.clone();
       angled = fit.shape == null ? new TemaAngledLayout(layout, 0, 0, order.continuous) : fit.shape;
       if (fit.error != null) drawingStatus.setText(fit.error);
       angled.makeCuts(order, new TemaJoinery.Plan(java.util.Collections.emptyList(),
        java.util.Collections.emptyList(), layout));
      } else angled = TemaJoinery.calculate(order).angled;
      angledDiagram.structure(c, angled, left - 31, top - 31, right - left + 62, bottom - top + 62, false, status, 0);
     } catch (IllegalArgumentException error) {
      drawingStatus.setText(error.getMessage());
     }
     return;
    }
    List<TemaLayout.Member> members = layout.members(TemaJoinery.Continuous.values()[continuous], lineProfiles);
    elevation.setAnnotationDensity(drawingPixels(app.getResources().getDisplayMetrics().density));
    elevation.structure(c, layout, members, TemaJoinery.Corner.values()[corner], left, top, sx, sy);
    if (measured) {
     float off = app.dp(22);
     measure(c, left, top - off, right, top - off, ShopDimensions.roundedMm(layout.width) + " mm");
     measure(c, left - off, top, left - off, bottom, ShopDimensions.roundedMm(layout.height) + " mm");
    }
    float annotation = drawingPixels(app.getResources().getDisplayMetrics().density);
    for (int i = 0; i < layout.bays.size(); i++) {
     TemaLayout.Opening bay = layout.bays.get(i);
     int number = i + 1;
     boolean empty = emptyCells.contains(number), opening = openings.contains(number);
     TemaLayout.Section sash = selectedSash.apply(number), skirt = selectedSkirt.apply(number);
     Map<String,Integer> visibleAngles = lineProfiles;
     if (sash != null) {
      int[][] inherited = TemaJoinery.openingFrameAngles(layout, bay);
      visibleAngles = new LinkedHashMap<>();
      for (int side = 0; side < inherited.length; side++) {
       for (int end = 0; end < inherited[side].length; end++) {
        String key = TemaJoinery.sashAngleKey(number, side, end);
        visibleAngles.put(key, lineProfiles.getOrDefault(key, inherited[side][end]));
       }
      }
     }
     if (!empty && opening && series.sliding()) {
      elevation.sliding(c, bay, sash, leftCells.contains(number), left, top, sx, sy);
     } else if (!empty) {
      elevation.opening(c, bay, sash, skirt, leftCells.contains(number),
       TemaJoinery.Corner.values()[sashCorner], number, visibleAngles, left, top, sx, sy);
     }
     android.graphics.RectF bounds = new android.graphics.RectF(left + bay.left * sx, top + bay.top * sy,
      left + bay.right * sx, top + bay.bottom * sy);
     String glass = measured && !empty && !series.insulated ? glassSize(bay, sash, skirt) : null;
     bayDimensions.draw(c, bounds, bay, number, TemaBayDimensions.kind(bay, opening, empty), measured, annotation, glass);
     if (!empty && !series.sliding()) elevation.openingAngles(c, bay, sash, skirt, TemaJoinery.Corner.values()[sashCorner], number, visibleAngles, left, top, sx, sy);
    }
    elevation.structureAngles(c, layout, members, TemaJoinery.Corner.values()[corner], left, top, sx, sy);
    labelStructure(c, layout, members, sx, sy);
    drawRecordGuide(c);
   }

   private void labelStructure(android.graphics.Canvas c, TemaLayout layout, List<TemaLayout.Member> members, float sx, float sy) {
    int frameColor = 0xee284756, recordColor = 0xee154a51;
    float x = (left + right) / 2, y = (top + bottom) / 2;
    float inset = drawingPixels(app.dp(9));
    elevation.profileLeader(c, x, top - inset, x, top + layout.frame.top.face * sy / 2);
    elevation.profileLeader(c, left - inset, y, left + layout.frame.left.face * sx / 2, y);
    elevation.profileLeader(c, right + inset, y, right - layout.frame.right.face * sx / 2, y);
    labelProfile(c, layout.frame.top, false, x, top - inset, right - left, frameColor);
    labelProfile(c, layout.frame.left, true, left - inset, y, bottom - top, frameColor);
    labelProfile(c, layout.frame.right, true, right + inset, y, bottom - top, frameColor);
    for (TemaLayout.Span span : layout.rails) {
     float center = left + (span.start + span.end) * sx / 2;
     elevation.profileLeader(c, center, bottom + inset, center, bottom - layout.bottomFace * sy / 2);
     labelProfile(c, layout.frame.bottom, false, center, bottom + inset, (span.end - span.start) * sx, frameColor);
    }
    for (TemaLayout.Member record : members) {
     float at = (record.start + record.end) / 2f;
     float rx = left + (record.vertical ? record.axis : at) * sx;
     float ry = top + (record.vertical ? at : record.axis) * sy;
     labelProfile(c, record.section, record.vertical, rx, ry,
      (record.end - record.start) * (record.vertical ? sy : sx), recordColor);
    }
   }

   private void labelProfile(android.graphics.Canvas c, TemaLayout.Section section, boolean vertical,
                             float x, float y, float span, int color) {
    elevation.profileLabel(c, section.code, section.face, vertical, x, y, span, color);
   }

   private void drawRecordGuide(android.graphics.Canvas canvas) {
    TemaRecordPlacement.Start start = pendingRecord[0];
    if (start == null) return;
    float x = innerLeft + (innerRight - innerLeft) * (start.vertical ? start.axis : start.support) / DRAWING_SCALE;
    float y = innerTop + (innerBottom - innerTop) * (start.vertical ? start.support : start.axis) / DRAWING_SCALE;
    dim.setColor(0xff70ffe1);
    dim.setStyle(android.graphics.Paint.Style.FILL);
    dim.setStrokeWidth(drawingPixels(app.dp(2)));
    for (int end : TemaRecordPlacement.oppositeSupports(bays.get(), start)) {
     float targetX = start.vertical ? x : innerLeft + (innerRight - innerLeft) * end / DRAWING_SCALE;
     float targetY = start.vertical ? innerTop + (innerBottom - innerTop) * end / DRAWING_SCALE : y;
     dim.setPathEffect(new android.graphics.DashPathEffect(new float[]{drawingPixels(app.dp(5)), drawingPixels(app.dp(4))}, 0));
     canvas.drawLine(x, y, targetX, targetY, dim);
     dim.setPathEffect(null);
     canvas.drawCircle(targetX, targetY, drawingPixels(app.dp(4)), dim);
    }
    canvas.drawCircle(x, y, drawingPixels(app.dp(6)), dim);
   }

   private void placeRecord(int x, int y, int tolX, int tolY) {
    boolean vertical = mode[0] == 0;
    int across = vertical ? tolX : tolY, along = vertical ? tolY : tolX;
    int snappedX = vertical ? x : Math.max(0, Math.min(DRAWING_SCALE, x));
    int snappedY = vertical ? Math.max(0, Math.min(DRAWING_SCALE, y)) : y;
    List<int[]> before = bays.get();
    TemaRecordPlacement.Start start = pendingRecord[0];
    if (start == null) {
     pendingRecord[0] = TemaRecordPlacement.start(before, vertical, snappedX, snappedY, along);
     drawingStatus.setText(pendingRecord[0] == null ? "Bir profil kenarına dokunarak başlangıcı seçin."
      : "Çizgiyi bitirmek için işaretli karşı kenara dokunun.");
     invalidate();
     return;
    }
    int[] segment = TemaRecordPlacement.finish(before, start, snappedX, snappedY, across, along, placementProfile[0]);
    if (segment == null) {
     drawingStatus.setText("Aynı bölmede işaretli karşı ucu seçin.");
     return;
    }
    Runnable restore = snapshot.get();
    int axis = segment[vertical ? 0 : 1];
    int alongIndex = vertical ? 1 : 0;
    if (segment[alongIndex] == 0 && segment[alongIndex + 2] == DRAWING_SCALE && (vertical ? xs : ys).size() < 12) {
     (vertical ? xs : ys).add(axis);
     lineProfiles.put((vertical ? "v" : "h") + axis, placementProfile[0]);
    } else {
     localLines.add(segment);
    }
    if (bays.get().size() != before.size() + 1) {
     restore.run();
     drawingStatus.setText("Seçilen kayıt bir bölmeye sığmalı.");
     return;
    }
    int previousSashes = openings.size();
    keepBays.accept(before);
    try {
     if (sizes[0].length() > 0 && sizes[1].length() > 0) geometry.get();
    } catch (IllegalArgumentException error) {
     restore.run();
     drawingStatus.setText(error.getMessage());
     return;
    }
    undo.push(restore);
    redo.clear();
    pendingRecord[0] = null;
    drawingStatus.setText(previousSashes > openings.size()
     ? "Kayıt eklendi. Bölünen bölmenin kanadını yeniden seçin."
     : "Kayıt eklendi. Yeni kayıt için başlangıç ucunu seçin.");
    persistDrawing.run();
    invalidate();
   }

   private void deleteRecord(int x, int y, int tolX, int tolY) {
    int[] line = TemaRecordPlacement.nearest(records.get(), x, y, tolX, tolY);
    if (line == null) {
     drawingStatus.setText("Silmek istediğiniz kayda dokunun.");
     return;
    }
    List<int[]> before = bays.get();
    Runnable restore = snapshot.get();
    if (!localLines.remove(line)) {
     boolean vertical = line[0] == line[2];
     int axis = line[vertical ? 0 : 1];
     (vertical ? xs : ys).remove(axis);
     lineProfiles.remove((vertical ? "v" : "h") + axis);
    }
    if (!TemaRecordPlacement.connected(records.get(), DRAWING_SCALE)) {
     restore.run();
     drawingStatus.setText("Bu kayda bağlanan kayıtları önce kaldırın.");
     invalidate();
     return;
    }
    keepBays.accept(before);
    undo.push(restore);
    redo.clear();
    drawingStatus.setText("Kayıt kaldırıldı.");
    persistDrawing.run();
    invalidate();
   }
   private void editOpening(int index) {
    try {
     TemaOpeningResize.Drawing current = resizeDrawing.get();
     TemaLayout layout = resizeLayout.layout(current);
     TemaLayout.Opening bay = layout.bays.get(index);
     int[] deductions = allowances.apply(layout.bays.size());
     int[] glassPay = glassDeductions(selectedSash.apply(index + 1), selectedSkirt.apply(index + 1));
     LinearLayout form = new LinearLayout(app);
     form.setOrientation(LinearLayout.VERTICAL);
     form.setPadding(app.dp(18), app.dp(8), app.dp(18), app.dp(8));
     CheckBox glass = new CheckBox(app);
     glass.setText("Cam kesim ölçüsü gir");
     if (series.insulated) glass.setVisibility(View.GONE);
     if (deductions[index] > 0) form.addView(glass);
     EditText en = new EditText(app), boy = new EditText(app);
     addDimensionFields(form, en, boy, bay.width(), bay.height());
     glass.setOnCheckedChangeListener((button, checked) -> {
      int widthPay = checked ? glassPay[0] : 0;
      int heightPay = checked ? glassPay[1] : 0;
      en.setHint(checked ? "Cam kesim eni (mm)" : "İç en (mm)");
      boy.setHint(checked ? "Cam kesim boyu (mm)" : "İç boy (mm)");
      en.setText(bay.width() > widthPay ? mm(bay.width() - widthPay) : "");
      boy.setText(bay.height() > heightPay ? mm(bay.height() - heightPay) : "");
     });
     showResizeDialog(index, current, deductions, glassPay, form, en, boy, glass);
    } catch (IllegalArgumentException error) {
     toast(error.getMessage());
    }
   }

   private void showResizeDialog(int index, TemaOpeningResize.Drawing current, int[] deductions, int[] glassPay,
                                 LinearLayout form, EditText en, EditText boy, CheckBox glass) {
    TextView feedback = app.planLabel(form, "", 13, 0xffa92843);
    AlertDialog dialog = new AlertDialog.Builder(app).setTitle((index + 1) + ". bölme ölçüsü")
     .setView(form).setNegativeButton("Vazgeç", null).setPositiveButton("Uygula", null).create();
    dialog.setOnShowListener(d -> {
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(0xFFFFFFFF);
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF087F5B));
   dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(0xFFB91C1C);
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
     try {
      int width = ShopDimensions.tenths(en.getText().toString(), "En");
      int height = ShopDimensions.tenths(boy.getText().toString(), "Boy");
      if (width <= 0 || height <= 0) throw new IllegalArgumentException("Ölçüler sıfırdan büyük olmalı.");
      int insideWidth = width + (glass.isChecked() ? glassPay[0] : 0);
      int insideHeight = height + (glass.isChecked() ? glassPay[1] : 0);
      if (insideWidth <= glassPay[0] || insideHeight <= glassPay[1]) {
       throw new IllegalArgumentException("Cam açıklığı yetersiz.");
      }
      TemaOpeningResize.Drawing changed = TemaOpeningResize.resize(current, index, insideWidth,
       insideHeight, deductions, resizeLayout);
      applyDrawing.accept(changed);
      drawingStatus.setText("Ölçüler güncellendi · Dış kasa " + ShopDimensions.roundedMm(changed.width) + " × " + ShopDimensions.roundedMm(changed.height) + " mm");
      dialog.dismiss();
      invalidate();
     } catch (IllegalArgumentException error) {
      feedback.setText(error.getMessage());
     }
     });
     });
    dialog.show();
   }

   private int sashBottomAt(float touchX, float touchY) {
    TemaLayout layout;
    try { layout = geometry.get(); }
    catch (IllegalArgumentException error) { return 0; }
    float sx = (right - left) / layout.width, sy = (bottom - top) / layout.height;
    float tolerance = drawingPixels(app.dp(5));
    for (int number : openings) {
     TemaLayout.Opening bay = layout.bays.get(number - 1);
     TemaLayout.Section sash = selectedSash.apply(number), skirt = selectedSkirt.apply(number);
     float lowest = top + (bay.bottom - TemaJoinery.SASH_GAP) * sy;
     float face = (skirt == null ? sash.face : skirt.face) * sy;
     float inset = (TemaJoinery.SASH_GAP + sash.face) * sx;
     if (touchX >= left + bay.left * sx + inset && touchX <= left + bay.right * sx - inset
      && touchY >= lowest - Math.max(face, tolerance) && touchY <= lowest) return number;
    }
    return 0;
   }

   private void chooseBottomProfile(int number) {
    TemaLayout.Opening bay;
    try { bay = geometry.get().bays.get(number - 1); }
    catch (IllegalArgumentException error) { toast(error.getMessage()); return; }
    TemaLayout.Section sash = selectedSash.apply(number);
    String key = "e" + number;
    int current = lineProfiles.containsKey(key) ? 1 : 0;
    String[] choices = {"Kanatla aynı profil", series.skirt().code + " · " + series.skirt().label()};
    choose("Kanat alt profili", choices, current, index -> {
     if (index == current) return;
     if (glassSize(bay, sash, index == 1 ? skirtProfile : null) == null) {
      toast("Seçilen alt profil cam açıklığına sığmıyor.");
      return;
     }
     checkpoint.run();
     if (index == 1) lineProfiles.put(key, 0);
     else lineProfiles.remove(key);
     drawingStatus.setText(index == 1 ? "Kanat altına etek profili eklendi." : "Kanat alt profili değiştirildi.");
     persistDrawing.run();
     invalidate();
    });
   }

   @Override protected void tap(float touchX, float touchY){
    if(!frameAdded[0]){toast("Önce kasa ekleyin.");return;}
    if (innerRight <= innerLeft || innerBottom <= innerTop
     || touchX < left || touchX > right || touchY < top || touchY > bottom) return;
    if (angled != null) {
     if (mode[0] == 10) {
      editMiterGeometry(editorOrder, lineProfiles, checkpoint, persistDrawing, this::invalidate, null);
      return;
     }
     double modelX = (touchX - left) * angled.outside.width() / (right - left);
     double modelY = (touchY - top) * angled.outside.height() / (bottom - top);
     double north = angled.inside.edge(0).yAt(modelX), south = angled.inside.edge(2).yAt(modelX);
     touchY = innerTop + (float) ((modelY - north) / (south - north)) * (innerBottom - innerTop);
    }
    if (mode[0] == 10) {
     float[] distance = {touchY - top, bottom - touchY, touchX - left, right - touchX};
     int side = 0;
     for (int i = 1; i < distance.length; i++) if (distance[i] < distance[side]) side = i;
     try {
      TemaLayout layout = geometry.get();
      float sx = (right - left) / layout.width, sy = (bottom - top) / layout.height;
      float best = Math.min(distance[side], drawingPixels(app.dp(19)));
      TemaLayout.Member selected = null;
      for (TemaLayout.Member member : layout.members(TemaJoinery.Continuous.values()[continuous], lineProfiles)) {
       float along = member.vertical ? touchY - top : touchX - left;
       float scale = member.vertical ? sy : sx;
       float cross = member.vertical ? touchX - left : touchY - top;
       float crossScale = member.vertical ? sx : sy;
       float gap = Math.abs(cross - member.axis * crossScale);
       if (along >= member.start * scale - best && along <= member.end * scale + best && gap < best) {
        selected = member;
        best = gap;
       }
      }
      for (int number : openings) {
       if (number < 1 || number > layout.bays.size()) continue;
       TemaLayout.Opening bay = layout.bays.get(number - 1);
       TemaLayout.Section sash = selectedSash.apply(number);
       if (sash == null) continue;
       float x = left + (bay.left + TemaJoinery.SASH_GAP) * sx;
       float y = top + (bay.top + TemaJoinery.SASH_GAP) * sy;
       int width = bay.width() - 2 * TemaJoinery.SASH_GAP, height = bay.height() - 2 * TemaJoinery.SASH_GAP;
       float localX = (touchX - x) / sx, localY = (touchY - y) / sy;
       if (localX < 0 || localX > width || localY < 0 || localY > height) continue;
       int edge = -1;
       List<TemaJoinery.FramePiece> pieces = TemaJoinery.sashPieces(number, sash, selectedSkirt.apply(number),
        TemaJoinery.Corner.values()[sashCorner], width, height, lineProfiles);
       for (TemaJoinery.FramePiece piece : pieces) {
        float gap = piece.side == 0 ? localY : piece.side == 1 ? height - localY
         : piece.side == 2 ? localX : width - localX;
        float screenGap = Math.abs(gap - piece.section.face / 2f) * (piece.side < 2 ? sy : sx);
        if (gap <= piece.section.face && screenGap < best) {
         best = screenGap;
         edge = piece.side;
        }
       }
       if (edge >= 0) {
        TemaJoinery.FramePiece piece = pieces.get(edge);
        TemaJoinery.FramePiece automatic = TemaJoinery.sashPieces(number, sash, selectedSkirt.apply(number),
         TemaJoinery.Corner.values()[sashCorner], width, height, java.util.Collections.emptyMap()).get(edge);
        int[] defaults = {automatic.startAngle, automatic.endAngle};
        int[] inherited = TemaJoinery.openingFrameAngles(layout, bay)[edge];
        for (int end = 0; end < defaults.length; end++) {
         if (inherited[end] != 0) defaults[end] = inherited[end];
        }
        editProfileCuts("Kanat " + number, edge, defaults, end -> TemaJoinery.sashAngleKey(number, piece.side, end),
         lineProfiles, checkpoint, persistDrawing, this::invalidate, null);
        return;
       }
      }
      if (selected != null) {
       editRecordCuts(selected, lineProfiles, checkpoint, persistDrawing, this::invalidate);
       return;
      }
      if (side == 1) {
       float along = (touchX - left) / sx;
       for (int index = 0; index < layout.rails.size(); index++) {
        TemaLayout.Span railSpan = layout.rails.get(index);
        if (along < railSpan.start || along > railSpan.end) continue;
        if (railSpan.start == 0 && railSpan.end == layout.width) {
         editMiterGeometry(editorOrder, lineProfiles, checkpoint, persistDrawing, this::invalidate,
          () -> editFrameCuts(1, layout, lineProfiles, checkpoint, persistDrawing, this::invalidate));
         return;
        }
        final int rail = index;
        TemaJoinery.Corner setting = TemaJoinery.Corner.values()[corner];
        int[] defaults = {TemaJoinery.defaultFrameAngle(layout, setting, side, 0),
         TemaJoinery.defaultFrameAngle(layout, setting, side, 1)};
        if (railSpan.start != 0) defaults[0] = 90;
        if (railSpan.end != layout.width) defaults[1] = 90;
        editProfileCuts("Kasa", side, defaults, end -> (end == 0 ? railSpan.start == 0 : railSpan.end == layout.width)
          ? frameAngleKey(1, end) : TemaLayout.railAngleKey(rail, end),
         lineProfiles, checkpoint, persistDrawing, this::invalidate, (end, angle) ->
          (end == 0 ? railSpan.start == 0 : railSpan.end == layout.width)
           ? frameEndColor(layout, setting, 1, end, angle) : squareEndColor(angle));
        return;
       }
       toast("Kesim açısını değiştirmek için bir profile dokunun.");
       return;
      }
      final int pickedSide = side;
      editMiterGeometry(editorOrder, lineProfiles, checkpoint, persistDrawing, this::invalidate,
       () -> editFrameCuts(pickedSide, layout, lineProfiles, checkpoint, persistDrawing, this::invalidate));
     } catch (IllegalArgumentException error) {
      toast(error.getMessage());
     }
     return;
    }
    int x=Math.round(DRAWING_SCALE*(touchX-innerLeft)/(innerRight-innerLeft));
    int y=Math.round(DRAWING_SCALE*(touchY-innerTop)/(innerBottom-innerTop));
    int tolX = Math.max(1, Math.round(DRAWING_SCALE * drawingPixels(app.dp(16)) / (innerRight - innerLeft)));
    int tolY = Math.max(1, Math.round(DRAWING_SCALE * drawingPixels(app.dp(16)) / (innerBottom - innerTop)));
    if (mode[0] == 0 || mode[0] == 1) { placeRecord(x, y, tolX, tolY); return; }
    if (mode[0] == 3) { deleteRecord(x, y, tolX, tolY); return; }
    if(y>DRAWING_SCALE && touchY<=bottom && mode[0]!=7)y=DRAWING_SCALE-1;
    if (mode[0] == 8) {
     int cell = hit.apply(x, y);
     if (cell != 0) {
      if (angled != null) {
       LinearLayout data = new LinearLayout(app);
       data.setOrientation(LinearLayout.VERTICAL);
       showMeasuredShape(data, cell + ". bölme", angled.openings.get(cell - 1), 0xff1b4154);
       new AlertDialog.Builder(app).setTitle("Net açıklık").setView(data).setPositiveButton("Kapat", null).show();
      } else editOpening(cell - 1);
     }
     return;
    }
    if (mode[0] == 9) {
     int number = hit.apply(x, y);
     if (openings.contains(number)) chooseBottomProfile(number);
     else toast("Alt profili değiştirilecek kanada dokunun.");
     return;
    }
    if(mode[0]==7){
     int bottomSash = sashBottomAt(touchX, touchY);
     if (bottomSash != 0) { chooseBottomProfile(bottomSash); return; }
     String key=null;int role=1;int best=65000;
     for(int q:xs)if(Math.abs(q-x)<best){best=Math.abs(q-x);key="v"+q;}
     for(int q:ys)if(Math.abs(q-y)<best){best=Math.abs(q-y);key="h"+q;}
     int[] edges={Math.abs(x),Math.abs(y),Math.abs(DRAWING_SCALE-x),Math.abs(DRAWING_SCALE-y)};
     for(int side=0;side<edges.length;side++)if(edges[side]<best){best=edges[side];role=0;key=FRAME_EDGES[side];}
     int[] local=null;
     for(int[] q:localLines){
      boolean vertical=q[0]==q[2];
      int pos=vertical?y:x, at=vertical?x:y, axis=vertical?q[0]:q[1];
      if(pos>=q[vertical?1:0] && pos<=q[vertical?3:2] && Math.abs(at-axis)<best){
       best=Math.abs(at-axis);local=q;role=1;key=null;
      }
     }
     if(local!=null){
      int[] line=local;
      chooseProfile("Kayıt profili",groups[1],line[4],index->{checkpoint.run();line[4]=index;persistDrawing.run();invalidate();});
      return;
     }
     if(key==null){int cell=hit.apply(x,y);if(openings.contains(cell)){role=2;key="s"+cell;}}
     if(key==null){toast("Bir profil çizgisine dokunun.");return;}
     final String selectedKey=key;final int selectedRole=role;
     int initial=lineProfiles.getOrDefault(key,role==0?lineProfiles.getOrDefault("frame",picks[0]):picks[role]);
     int sashNumber = selectedRole == 2 ? Integer.parseInt(selectedKey.substring(1)) : 0;
     if (sashNumber > 0 && lineProfiles.containsKey("e" + sashNumber)) initial = skirtOption;
     chooseProfile("Profil değiştir", selectedRole == 2 ? sashOptions : groups[selectedRole], initial, index -> {
      Runnable restore=snapshot.get();
      try {
       TemaLayout prior=geometry.get();
       if (selectedRole == 2) {
        applySashProfile.accept(sashNumber, index);
        TemaLayout.Opening bay = prior.bays.get(sashNumber - 1);
        TemaLayout.Section sash = selectedSash.apply(sashNumber);
        if (glassSize(bay, sash, selectedSkirt.apply(sashNumber)) == null) {
         throw new IllegalArgumentException("Seçilen profil cam açıklığına sığmıyor.");
        }
       } else {
        lineProfiles.put(selectedKey, index);
       }
       if (selectedRole == 0) {
        TemaLayout updated = geometry.get();
        for (int i = 0; i < updated.bays.size(); i++) {
         int number = i + 1;
         if (emptyCells.contains(number)) continue;
         TemaLayout.Opening bay = updated.bays.get(i);
         TemaLayout.Section sash = selectedSash.apply(number);
         if (glassSize(bay, sash, selectedSkirt.apply(number)) == null) {
          throw new IllegalArgumentException(number + ". bölmede cam açıklığı yetersiz.");
         }
        }
       } else if (selectedRole == 1) {
        TemaOpeningResize.Drawing model=resizeDrawing.get();
        for(int i=0;i<prior.bays.size();i++)if(openings.contains(i+1)){
         TemaLayout.Opening target=prior.bays.get(i);
         model=TemaOpeningResize.resize(model,i,target.width(),target.height(),allowances.apply(prior.bays.size()),resizeLayout);
        }
        if(model.width!=prior.width||model.height!=prior.height)throw new IllegalArgumentException("Dış kasa ölçüsü korunamadı.");
        applyDrawing.accept(model);
       }
       undo.push(restore);redo.clear();persistDrawing.run();invalidate();
      }catch(RuntimeException ex){restore.run();invalidate();toast(ex.getMessage());}
     });return;
    }
    if(x<=0||x>=1000000||y<=0||y>=1000000)return;
    int cell = hit.apply(x, y);
    if (cell == 0) return;
    Runnable restore = snapshot.get();
    if (mode[0] == 4 || mode[0] == 5) {
     openings.remove(cell);
     lineProfiles.remove("s"+cell);
     lineProfiles.remove("e"+cell);
     lineProfiles.keySet().removeIf(key -> key.startsWith("a:sash:" + cell + ":"));
     leftCells.remove(cell);
     if (mode[0] == 4) emptyCells.add(cell);
     else emptyCells.remove(cell);
    } else {
     emptyCells.remove(cell);
     openings.add(cell);
     applySashProfile.accept(cell, placementProfile[0]);
     try {
      TemaLayout.Opening bay = geometry.get().bays.get(cell - 1);
      TemaLayout.Section sash = selectedSash.apply(cell);
      if (glassSize(bay, sash, selectedSkirt.apply(cell)) == null) {
       throw new IllegalArgumentException("Seçilen profil cam açıklığına sığmıyor.");
      }
     } catch (IllegalArgumentException error) {
      restore.run();
      toast(error.getMessage());
      return;
     }
     if (mode[0] == 2) leftCells.add(cell);
     else leftCells.remove(cell);
    }
    undo.push(restore);
    redo.clear();
    drawingStatus.setText("Kasa: 1 | Dikey: "+xs.size()+" | Yatay: "+ys.size()+" | Kanat: "+openings.size());persistDrawing.run();invalidate();return;
   }
  };
  if (imported != null && drawing != null) {
   Bitmap originalSketch = CutPhotoReader.thumbnail(drawing, 1000);
   Button reference = new Button(app);
   reference.setAllCaps(false);
   reference.setText("Orijinal krokiyi göster");
   WorkshopActions.style(app, reference, WorkshopActions.Tone.IMPORT);
   panel.addView(reference, new LinearLayout.LayoutParams(-1, -2));
   reference.setOnClickListener(view -> {
    PhotoScanView preview = new PhotoScanView(app, originalSketch, null, false);
    android.widget.FrameLayout container = new android.widget.FrameLayout(app);
    container.addView(preview, new android.widget.FrameLayout.LayoutParams(-1, app.dp(360)));
    new AlertDialog.Builder(app).setTitle("Orijinal kroki").setView(container)
     .setPositiveButton("Çizime dön", null).show();
   });
  }
  refreshDrawing[0]=board::invalidate;
  LinearLayout historyTools=new LinearLayout(app);panel.addView(historyTools);
  Button undoButton=new Button(app);undoButton.setText("↶ Geri al");historyTools.addView(undoButton,new LinearLayout.LayoutParams(0,app.dp(52),1));
  Button redoButton=new Button(app);redoButton.setText("↷ İleri al");historyTools.addView(redoButton,new LinearLayout.LayoutParams(0,app.dp(52),1));
  redoButton.setOnClickListener(v->{pendingRecord[0]=null;board.invalidate();if(redo.isEmpty()){toast("İleri alınacak işlem yok.");return;}undo.push(snapshot.get());redo.pop().run();persistDrawing.run();board.invalidate();});
  undoButton.setOnClickListener(v->{pendingRecord[0]=null;board.invalidate();if(undo.isEmpty()){toast("Geri alınacak işlem yok.");return;}redo.push(snapshot.get());undo.pop().run();persistDrawing.run();drawingStatus.setText("Son işlem geri alındı.");board.invalidate();});
  Button frameButton=new Button(app);frameButton.setText("+ Kasa ekle");panel.addView(frameButton);frameButton.setOnClickListener(v->{try { if(ShopDimensions.tenths(sizes[0].getText().toString(),"Dış en")<=0 || ShopDimensions.tenths(sizes[1].getText().toString(),"Dış boy")<=0) throw new IllegalArgumentException("Önce dış ölçüleri girin."); } catch(IllegalArgumentException ex){toast(ex.getMessage());return;} chooseProfile("Kasa",groups[0],picks[0],index->{checkpoint.run();frameAdded[0]=true;picks[0]=index;lineProfiles.put("frame",index);profileButtons[0].setText(names[0]+" · "+groups[0][index].label());drawingStatus.setText("Kasa eklendi: "+groups[0][index].label());persistDrawing.run();board.invalidate();});});
  Button cornerButton = new Button(app);
  cornerButton.setText("Profil kesim açısı");
  cornerButton.setAllCaps(false);
  cornerButton.setTextColor(0xffff696f);
  cornerButton.setTypeface(null, android.graphics.Typeface.BOLD);
  cornerButton.setOnClickListener(v -> {
   if (!frameAdded[0]) { toast("Önce kasa ekleyin."); return; }
   mode[0] = 10;
   pendingRecord[0] = null;
   drawingStatus.setText("Kesim açısını değiştirmek için kasa, kanat veya orta kayda dokunun.");
   board.invalidate();
  });
  Button miterButton = new Button(app);
  miterButton.setText("Açıyla şekillendir");
  miterButton.setOnClickListener(v -> {
   if (!frameAdded[0]) { toast("Önce kasa ekleyin."); return; }
   editMiterGeometry(editorOrder, lineProfiles, checkpoint, persistDrawing, board::invalidate, null);
  });
  Button slopeButton = new Button(app);
  slopeButton.setText("Kenar eğimi");
  slopeButton.setOnClickListener(v -> {
   if (!frameAdded[0]) { toast("Önce kasa ekleyin."); return; }
   editOutlineSlope(geometry, lineProfiles, checkpoint, persistDrawing, board::invalidate);
  });
  Button sashButton=new Button(app);sashButton.setText("+ Kanat ekle");panel.addView(sashButton);sashButton.setOnClickListener(v->{if(!frameAdded[0]){toast("Önce kasa ekleyin.");return;}chooseProfile("Kanat",sashOptions,picks[2],index->{placementProfile[0]=index;mode[0]=2;pendingRecord[0]=null;drawingStatus.setText(sashOptions[index].label()+" · Kanat için bölmeye dokunun.");board.invalidate();});});
  String[] modes = {"↕ Dikey kayıt", "↔ Yatay kayıt", "Sol kanat", "Kaydı sil", "Boş kasa",
   "Sabit cam", "Sağ kanat", "Profil seç", "Net ölçü"};
  Button[] toolButtons = new Button[modes.length];
  for (int i = 0; i < modes.length; i++) {
   final int tool = i;
   Button button = new Button(app);
   toolButtons[i] = button;
   button.setText(modes[i]);
   button.setOnClickListener(v -> {
    Runnable activate = () -> {
     mode[0] = tool;
     pendingRecord[0] = null;
     for (int j = 0; j < toolButtons.length; j++) if(toolButtons[j]!=null) styleTool(toolButtons[j], j == tool);
     drawingStatus.setText(tool < 2 ? modes[tool] + " · Önce başlangıç kenarına dokunun."
      : modes[tool] + " · çizime dokunun.");
     board.invalidate();
    };
    if(tool<2 || tool==2 || tool==6){
     if(!frameAdded[0]){toast("Önce kasa ekleyin.");return;}
     int role=tool<2?1:2;
     chooseProfile(names[role], role == 2 ? sashOptions : groups[role], picks[role],
      index -> {placementProfile[0]=index;activate.run();});
    }else activate.run();
   });
  }
  java.util.function.Consumer<Boolean> equalizeHorizontal = protect -> {
   try {
    if (!frameAdded[0]) throw new IllegalArgumentException("Önce kasa ekleyin.");
    TemaOpeningResize.Drawing original = resizeDrawing.get();
    TemaLayout layout = resizeLayout.layout(original);
    Set<Integer> protectedBays = new LinkedHashSet<>();
    if (protect) { protectedBays.addAll(openings); protectedBays.addAll(emptyCells); }
    TemaOpeningResize.Drawing result = TemaHorizontalEqualize.apply(original, layout, protectedBays, picks[1]);
    if (result == original) {
     drawingStatus.setText("Taşınacak yatay kayıt yok veya boşluklar zaten eşit.");
     return;
    }
    TemaLayout updated = resizeLayout.layout(result);
    for (int i = 0; i < updated.bays.size(); i++) {
     int number = i + 1;
     TemaLayout.Opening bay = updated.bays.get(i);
     TemaLayout.Section sash = selectedSash.apply(number);
     if (!emptyCells.contains(number)
      && glassSize(bay, sash, selectedSkirt.apply(number)) == null) {
      throw new IllegalArgumentException(number + ". bölmede cam açıklığı yetersiz.");
     }
     if (protectedBays.contains(number)) {
      TemaLayout.Opening before = layout.bays.get(i);
      if (before.top != bay.top || before.bottom != bay.bottom) {
       throw new IllegalArgumentException("Seçili kapı veya kanadın ölçüsü korunamadı.");
      }
     }
    }
    applyDrawing.accept(result);
    pendingRecord[0] = null;
    drawingStatus.setText("Yatay kayıtlar arasındaki net boşluklar eşitlendi.");
    board.invalidate();
   } catch (IllegalArgumentException error) {
    toast(error.getMessage());
   }
  };
  java.util.function.IntConsumer equalize = option -> {
   if (option >= 2) { equalizeHorizontal.accept(option % 2 == 1); return; }
   final int axis=option/2;
   final boolean protectDoors=option%2==1;
    if(!frameAdded[0]){toast("Önce kasa ekleyin.");return;}
    Runnable restore=snapshot.get();
    try{
     int originalCount=bays.get().size();
     java.util.TreeSet<Integer> set=axis==0?xs:ys;
     java.util.ArrayList<Integer> pts=new java.util.ArrayList<>(set);pts.add(0,0);pts.add(1000000);
     java.util.TreeSet<Integer> fixed=new java.util.TreeSet<>();fixed.add(0);fixed.add(1000000);
     java.util.ArrayList<int[]> cells=bays.get();
     for(int i=0;i<cells.size();i++)if(protectDoors&&(openings.contains(i+1)||emptyCells.contains(i+1))){int[] protectedCell=cells.get(i);for(int p:pts)if(p>=protectedCell[axis]&&p<=protectedCell[axis+2])fixed.add(p);Integer lower=set.floor(protectedCell[axis]),upper=set.ceiling(protectedCell[axis+2]);if(lower!=null)fixed.add(lower);if(upper!=null)fixed.add(upper);}
     int total=net.apply(cells.get(0))[axis+2];if(total<=0)throw new IllegalArgumentException("Kasa ölçüsünü kontrol edin.");
     String prefix=axis==0?"v":"h";
     java.util.HashMap<Integer,Integer> faces=new java.util.HashMap<>();
     for(int p:pts)faces.put(p,p==0||p==1000000?0:groups[1][lineProfiles.getOrDefault(prefix+p,picks[1])].face);
     java.util.HashMap<Integer,Integer> moves=new java.util.HashMap<>();
     int start=0;
     for(int end:fixed){if(end==0)continue;
      int l=pts.indexOf(start),h=pts.indexOf(end);
      if(l<0||h<=l)throw new IllegalArgumentException("Bölme sınırı bulunamadı.");
      double available=(double)total*(end-start)/1000000.0-(faces.get(start)-faces.get(start)/2)-faces.get(end)/2;
      for(int j=l+1;j<h;j++)available-=faces.get(pts.get(j));
      double gap=available/(h-l);if(gap<=0)throw new IllegalArgumentException("Net boşluk yetersiz.");
      double cursor=(double)total*start/1000000.0+(faces.get(start)-faces.get(start)/2);
      int previous=start;
      for(int j=l+1;j<h;j++){int p=pts.get(j);cursor+=gap+faces.get(p)/2;int next=(int)Math.round(cursor*1000000/total);if(next<=previous||next>=end)throw new IllegalArgumentException("Kayıt çakışması.");moves.put(p,next);previous=next;cursor+=faces.get(p)-faces.get(p)/2;}
      start=end;
     }
     java.util.HashMap<Integer,Integer> profiles=new java.util.HashMap<>();
     for(int p:set){Integer profile=lineProfiles.remove(prefix+p);if(profile!=null)profiles.put(moves.getOrDefault(p,p),profile);}
     java.util.TreeSet<Integer> updated=new java.util.TreeSet<>();for(int p:set)updated.add(moves.getOrDefault(p,p));set.clear();set.addAll(updated);
     for(java.util.Map.Entry<Integer,Integer> e:profiles.entrySet())lineProfiles.put(prefix+e.getKey(),e.getValue());
     for(int[] q:localLines){q[axis]=moves.getOrDefault(q[axis],q[axis]);q[axis+2]=moves.getOrDefault(q[axis+2],q[axis+2]);}
     if(bays.get().size()!=originalCount)throw new IllegalArgumentException("Kayıt bağlantıları korunamadı; işlem geri alındı.");
     for(int[] cell:bays.get()){int[] n=net.apply(cell);if(n[0]<=0||n[1]<=0)throw new IllegalArgumentException("Net boşluk yetersiz.");}
     undo.push(restore);redo.clear();persistDrawing.run();board.invalidate();drawingStatus.setText(protectDoors?"Net boşluklar eşitlendi; kapı ve kanatlar korundu.":"Tüm net boşluklar eşitlendi.");
    }catch(RuntimeException ex){restore.run();board.invalidate();toast(ex.getMessage());}
  };
  boolean[] framePickerPending={false};
  Runnable promptFrame=()->{
   if(frameAdded[0] || framePickerPending[0])return;
   try { if(ShopDimensions.tenths(sizes[0].getText().toString(),"Dış en")<=0 || ShopDimensions.tenths(sizes[1].getText().toString(),"Dış boy")<=0)return; }catch(IllegalArgumentException ex){return;}
   frameButton.performClick();
  };
  Runnable delayedFrame=()->{framePickerPending[0]=false;promptFrame.run();};
  for (EditText size : sizes) size.addTextChangedListener(watcher(() -> {
   pendingRecord[0] = null;
   board.invalidate();
   if(!frameAdded[0]){board.removeCallbacks(delayedFrame);framePickerPending[0]=true;board.postDelayed(delayedFrame,1000);}
  }));
  Button netSizes = new Button(app);
  netSizes.setText("Kasa içi net en ve boy gir");
  panel.addView(netSizes);
  netSizes.setOnClickListener(v -> {
   if (hasOutlineSlope(lineProfiles)) {
    toast("Eğimli kasada net kenar boyları dış ölçüler ve kenar eğiminden hesaplanır.");
    return;
   }
   LinearLayout inputs = new LinearLayout(app);
   inputs.setOrientation(LinearLayout.VERTICAL);
   inputs.setPadding(app.dp(18), app.dp(8), app.dp(18), app.dp(8));
   int initialWidth = 0, initialHeight = 0;
   try {
    TemaLayout current = geometry.get();
    initialWidth = current.innerWidth;
    initialHeight = current.innerHeight;
   } catch (IllegalArgumentException ignored) { }
   EditText width = new EditText(app), height = new EditText(app);
   addDimensionFields(inputs, width, height, initialWidth, initialHeight);
   TextView feedback = app.planLabel(inputs, "", 13, 0xffa92843);
   AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Kasa yan profilleri arasındaki ölçü")
    .setView(inputs).setNegativeButton("Vazgeç", null).setPositiveButton("Uygula", null).create();
   dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
    try {
     int[] outside = TemaOpeningResize.outside(editorFrame.get(), bays.get(), openings, DRAWING_SCALE,
      ShopDimensions.tenths(width.getText().toString(), "İç en"), ShopDimensions.tenths(height.getText().toString(), "İç boy"));
     new TemaLayout(outside[0], outside[1], editorFrame.get(), DRAWING_SCALE, bays.get(), layoutRecords(records.get()), floorOpenings(openings));
     checkpoint.run();
     sizes[0].setText(mm(outside[0]));
     sizes[1].setText(mm(outside[1]));
     frameAdded[0] = true;
     persistDrawing.run();
     drawingStatus.setText("Kasa ve bölmeler yeni iç ölçüye göre güncellendi.");
     dialog.dismiss();
     board.invalidate();
    } catch (IllegalArgumentException error) {
     feedback.setText(error.getMessage());
    }
   }));
   dialog.show();
  });
  Button clear=new Button(app);clear.setText("Çizimi temizle");panel.addView(clear);clear.setOnClickListener(v->{pendingRecord[0]=null;checkpoint.run();frameAdded[0]=false;localLines.clear();lineProfiles.clear();xs.clear();ys.clear();openings.clear();leftCells.clear();emptyCells.clear();board.invalidate();});
  buildAdvanced(panel);
  LinearLayout workspace = new LinearLayout(app);
  workspace.setOrientation(LinearLayout.VERTICAL);
  workspace.setBackgroundColor(0xff061426);
  workspace.setPadding(app.dp(6), app.dp(2), app.dp(6), app.dp(4));
  workspace.addView(dimensions);
  LinearLayout shortcuts = horizontal(workspace);
  Button settings = chooseButton(column(shortcuts), "Profil ve ayarlar", () ->
   new AlertDialog.Builder(app).setTitle("Profil ve montaj ayarları").setView(scroll)
    .setPositiveButton("Uygula", (d, which) -> board.invalidate())
    .setOnDismissListener(d -> {
     if (scroll.getParent() instanceof android.view.ViewGroup) {
      ((android.view.ViewGroup) scroll.getParent()).removeView(scroll);
     }
    }).show());
  Button positionsButton = chooseButton(column(shortcuts), "Pozlar", null);
  chooseButton(column(shortcuts), "Sığdır", board::fit);
  settings.setTextSize(12);
  positionsButton.setTextSize(12);

  LinearLayout dimensionTools = horizontal(workspace);
  Runnable alignDoor = () -> {
   try {
    TemaOpeningResize.Drawing drawing = resizeDrawing.get();
    TemaLayout layout = resizeLayout.layout(drawing);
    List<Integer> references = TemaDoorAlignment.references(drawing, layout);
    if (references.isEmpty()) throw new IllegalArgumentException("Üstünde orta kayıt olan bir kapı çizin.");
    MainActivity.PhotoResult<Integer> apply = doorIndex -> {
     try {
      TemaDoorAlignment.Result result = TemaDoorAlignment.align(drawing, doorIndex, allowances.apply(layout.bays.size()), resizeLayout);
      if (result.moved == 0) {
       drawingStatus.setText("Hizalanacak ayrı yatay kayıt bulunamadı.");
       return;
      }
      applyDrawing.accept(result.drawing);
      drawingStatus.setText(result.moved + " kaydın alt kenarı kapı üst kaydına hizalandı.");
      board.invalidate();
     } catch (IllegalArgumentException error) {
      toast(error.getMessage());
     }
    };
    if (references.size() == 1) apply.accept(references.get(0));
    else {
     String[] options = new String[references.size()];
     for (int i = 0; i < references.size(); i++) {
      int index = references.get(i);
      options[i] = "Kapı " + (index + 1) + " · Üst nokta " + ShopDimensions.roundedMm(layout.bays.get(index).top) + " mm (üstten)";
     }
     new AlertDialog.Builder(app).setTitle("Referans kapıyı seç")
      .setItems(options, (dialog, index) -> apply.accept(references.get(index)))
      .setNegativeButton("Vazgeç", null).show();
    }
   } catch (IllegalArgumentException error) {
    toast(error.getMessage());
   }
  };
  Button align = chooseButton(column(dimensionTools), "↔ Hizalama Sistemi", () -> {
   String[] options={"Tüm dik orta kayıtları eşitle","Kapı/kanat hariç dik orta kayıtları eşitle","Tüm yatay orta kayıtları eşitle","Kapı/kanat hariç yatay orta kayıtları eşitle","Yatay kayıtları kapı üstüne hizala"};
   new AlertDialog.Builder(app).setTitle("Hizalama Sistemi").setItems(options,(dialog,index)->{if(index==4)alignDoor.run();else equalize.accept(index);}).setNegativeButton("Vazgeç",null).show();
  });
  align.setTextSize(13);
  Button openingsButton = chooseButton(column(dimensionTools), "Bölme iç ölçüleri", () -> {
   try {
    TemaLayout layout = geometry.get();
    if (hasOutlineSlope(lineProfiles)) {
     showAngledMeasurements(angledEditorPlan(layout, lineProfiles, openings, emptyCells,
      selectedSash, selectedSkirt).angled, false);
    } else showBayMeasurements(layout, openings, emptyCells);
   } catch (IllegalArgumentException error) {
    toast(error.getMessage());
   }
  });
  openingsButton.setTextSize(13);
  LinearLayout glassAndSashes = horizontal(workspace);
  if (!series.insulated) chooseButton(column(glassAndSashes), "Cam ölçüleri", () -> {
   try {
    TemaLayout layout = geometry.get();
    if (hasOutlineSlope(lineProfiles)) {
     showAngledMeasurements(angledEditorPlan(layout, lineProfiles, openings, emptyCells,
      selectedSash, selectedSkirt).angled, true);
    } else showGlassMeasurements(layout, selectedSash, selectedSkirt, emptyCells);
   } catch (IllegalArgumentException error) {
    toast(error.getMessage());
   }
  }).setTextSize(13);
  chooseButton(column(glassAndSashes), "Kanat boşluklarını eşitle", () -> {
   try {
    if (hasOutlineSlope(lineProfiles)) throw new IllegalArgumentException("Eğimli bölmelerde dört kenar ayrı ölçülür.");
    if (openings.size() < 2) throw new IllegalArgumentException("Çizime en az iki kanat ekleyin.");
    TemaOpeningResize.Drawing drawing = resizeDrawing.get();
    TemaLayout layout = resizeLayout.layout(drawing);
    List<Integer> sashNumbers = new ArrayList<>(new java.util.TreeSet<>(openings));
    String[] options = new String[sashNumbers.size()];
    boolean[] selected = new boolean[sashNumbers.size()];
    for (int i = 0; i < options.length; i++) {
     int number = sashNumbers.get(i);
     TemaLayout.Opening bay = layout.bays.get(number - 1);
     options[i] = "Bölme " + number + " · " + TemaBayDimensions.size(bay.width(), bay.height());
     selected[i] = true;
    }
    AlertDialog selection = new AlertDialog.Builder(app).setTitle("Eşitlenecek kanatları seç")
     .setMultiChoiceItems(options, selected, (dialog, index, checked) -> selected[index] = checked)
     .setNegativeButton("Vazgeç", null).setPositiveButton("Eşitle", null).create();
    selection.setOnShowListener(dialog -> selection.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
     try {
      List<Integer> indices = new ArrayList<>();
      for (int i = 0; i < selected.length; i++) if (selected[i]) indices.add(sashNumbers.get(i) - 1);
      TemaOpeningResize.Drawing result = TemaOpeningResize.equalize(drawing, indices,
       allowances.apply(layout.bays.size()), resizeLayout);
      if (result != drawing) applyDrawing.accept(result);
      pendingRecord[0] = null;
      drawingStatus.setText("Seçili kanatların net eni ve boyu eşit.");
      board.invalidate();
      selection.dismiss();
     } catch (IllegalArgumentException error) {
      toast(error.getMessage());
     }
    }));
    selection.show();
   } catch (IllegalArgumentException error) {
    toast(error.getMessage());
   }
  }).setTextSize(13);
  HorizontalScrollView ribbonScroll = new HorizontalScrollView(app);
  LinearLayout ribbon = new LinearLayout(app);
  ribbonScroll.addView(ribbon);
  workspace.addView(ribbonScroll, new LinearLayout.LayoutParams(-1, app.dp(46)));
  Button skirtButton = new Button(app);
  skirtButton.setText("Kanat alt profili");
  skirtButton.setOnClickListener(view -> {
   mode[0] = 9;
   pendingRecord[0] = null;
   drawingStatus.setText(skirtProfile.code + " · " + ShopDimensions.roundedMm(skirtProfile.face)
    + " mm · Alt profili değiştirmek için kanada dokunun.");
   board.invalidate();
  });
  for (Button button : new Button[]{toolButtons[0], toolButtons[1], toolButtons[8], cornerButton, miterButton, slopeButton,
   toolButtons[2], toolButtons[6], toolButtons[7], skirtButton, undoButton, redoButton, toolButtons[3], toolButtons[4], toolButtons[5],
   frameButton, sashButton, clear}) {
   if (button.getParent() instanceof android.view.ViewGroup) {
    ((android.view.ViewGroup) button.getParent()).removeView(button);
   }
   styleTool(button, false);
   if (button == cornerButton) button.setTextColor(0xffff696f);
   LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-2, app.dp(42));
   size.setMargins(app.dp(2), app.dp(2), app.dp(2), app.dp(2));
   ribbon.addView(button, size);
  }
  panel.removeView(historyTools);
  panel.removeView(drawingStatus);
  panel.setBackgroundColor(0xff0b2037);
  for (int i = 0; i < panel.getChildCount(); i++) {
   View child = panel.getChildAt(i);
   if (child instanceof Button) styleTool((Button) child, false);
   else if (child instanceof TextView) ((TextView) child).setTextColor(0xffe2f6ff);
  }
  scroll.setFillViewport(true);
  String importedText = value("drawingScanText");
  if (!importedText.isEmpty()) {
   Button notes = new Button(app);
   notes.setText("Taramadan aktarılan ölçüler ve notlar");
   styleTool(notes, false);
   notes.setOnClickListener(v -> showDrawingTranscript(importedText));
   workspace.addView(notes, new LinearLayout.LayoutParams(-1, app.dp(42)));
  }
  TextView brandHeading = new TextView(app);
  brandHeading.setText(series.displayTitle() + (series.pvc != null
   ? (series.pvc == PvcCutPlan.Rules.OUTLINE ? " · Şematik çizim" : " · PVC pencere")
   : series.insulated ? " · Şematik çizim" : ""));
  brandHeading.setTextColor(0xffe2f6ff);
  brandHeading.setTextSize(16);
  brandHeading.setTypeface(null, android.graphics.Typeface.BOLD);
  brandHeading.setPadding(app.dp(10), app.dp(6), app.dp(10), app.dp(6));
  workspace.addView(brandHeading, 0, new LinearLayout.LayoutParams(-1, -2));
  workspace.addView(new InterfaceMotion.BeatStrip(app), 1, new LinearLayout.LayoutParams(-1, app.dp(16)));
  workspace.addView(board, new LinearLayout.LayoutParams(-1, 0, 1));
  if (imported != null) {
   persistDrawing.run();
   board.post(() -> { board.requestLayout(); board.invalidate(); });
  }
  drawingStatus.setTextColor(0xff70f5be);
  drawingStatus.setPadding(app.dp(8), app.dp(3), app.dp(8), app.dp(3));
  drawingStatus.setText(frameAdded[0] ? "Araç seçin. İki parmakla yakınlaştırın." : "Önce kasa ekleyin.");
  workspace.addView(drawingStatus, new LinearLayout.LayoutParams(-1, -2));

  Runnable capture = () -> {
   persistDrawing.run();
   remember();
   for (int i = 0; i < 2; i++) draft.put(sizeKeys[i], sizes[i].getText().toString());
   for (int i = 0; i < 3; i++) {
    profileIndices[i] = picks[i];
    draft.put("code" + i, groups[i][picks[i]].code);
    draft.put("face" + i, mm(groups[i][picks[i]].face));
   }
   draft.put("vertical", String.valueOf(xs.size()));
   draft.put("horizontal", String.valueOf(ys.size()));
   draft.remove("columns");
   draft.remove("rows");
   draft.put("joint", jointEdit.getText().toString());
   draft.put("mullionJoint", recordJoint.getText().toString());
   draft.put("leftCells", cellList(leftCells));
   draft.put("emptyCells", cellList(emptyCells));
   StringBuilder bayData = new StringBuilder(), recordData = new StringBuilder();
   for (int[] cell : bays.get()) appendCoordinates(bayData, cell);
   for (int[] record : records.get()) appendCoordinates(recordData, record);
   draft.put("regionalScale", String.valueOf(DRAWING_SCALE));
   draft.put("regionalBays", bayData.toString());
   draft.put("regionalRecords", recordData.toString());
   draft.put("regionalProfiles", new org.json.JSONObject(lineProfiles).toString());
   chosenSashes.clear();
   chosenSashes.addAll(new java.util.TreeSet<>(openings));
  };
  boolean initializeSavedDrawing = editingPosition.drawing != null && value("regionalBays").isEmpty();
  capture.run();
  if (imported != null || initializeSavedDrawing) {
   editingPosition.drawing = snapshotDraft();
   savePositions();
   if (frameAdded[0]) recordDrawing(editingPosition);
  }
  Map<String, String> initial = new LinkedHashMap<>(draft);
  int initialCorner = corner, initialSashCorner = sashCorner, initialContinuous = continuous;
  int[] initialProfiles = profileIndices.clone();
  Runnable saveDraft = () -> {
   capture.run();
   boolean changed = !initial.equals(draft) || initialCorner != corner || initialSashCorner != sashCorner
    || initialContinuous != continuous || !java.util.Arrays.equals(initialProfiles, profileIndices);
   if (changed) editingPosition.cuts = java.util.Collections.emptyList();
   boolean firstSave = editingPosition.drawing == null;
   editingPosition.drawing = snapshotDraft();
   savePositions();
   if (frameAdded[0] && (changed || firstSave)) recordDrawing(editingPosition);
  };
  CheckBox scanVerified=new CheckBox(app);
  scanVerified.setText("Fotoğraftaki tüm kanat yönlerini, orta kayıtları, net bölme ölçülerini ve adetleri kontrol ettim.");
  scanVerified.setTextColor(Color.WHITE);
  boolean scanNeedsReview=MainActivity.joineryManufacturingFamily(series)!=null&&("Taranan el çizimi".equals(editingPosition.source)||imported!=null);
  if(scanNeedsReview){
   if(!editingPosition.photoPreview.isEmpty())chooseButton(workspace,"Kaynak el çizimini göster",()->{
    try{
     byte[] data=android.util.Base64.decode(editingPosition.photoPreview,android.util.Base64.DEFAULT);
     Bitmap original=BitmapFactory.decodeByteArray(data,0,data.length);
     if(original!=null){
      ImageView preview=new ImageView(app);preview.setImageBitmap(original);preview.setAdjustViewBounds(true);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
      new AlertDialog.Builder(app).setTitle("Kaynak çizim · "+editingPosition.name).setView(preview).setPositiveButton("Kapat",null).show();
     }
    }catch(RuntimeException ignored){toast("Kaynak fotoğraf açılamadı.");}
   });
   workspace.addView(scanVerified);
  }
  Button pdf = new Button(app);
  pdf.setText("Çizimi PDF al");
  styleTool(pdf, false);
  LinearLayout.LayoutParams pdfSize = new LinearLayout.LayoutParams(-2, app.dp(42));
  pdfSize.setMargins(app.dp(2), app.dp(2), app.dp(2), app.dp(2));
  ribbon.addView(pdf, 0, pdfSize);
  pdf.setOnClickListener(v -> {
   try {
    if(scanNeedsReview&&!scanVerified.isChecked())throw new IllegalArgumentException("Kesim listesi için çizimin altındaki fotoğraf kontrol kutusunu işaretleyin.");
    if (!frameAdded[0]) throw new IllegalArgumentException("Önce kasa ekleyin.");
    if (pendingRecord[0] != null) throw new IllegalArgumentException("PDF için kaydın ikinci ucunu seçin.");
    saveDraft.run();
    TemaJoinery.Order order = createOrder();
    exportDrawing(editingPosition, order, series.insulated ? null : buildPlan(order));
   } catch (IllegalArgumentException error) {
    toast(error.getMessage());
   }
  });
  if (series.pvc != null && series.pvc != PvcCutPlan.Rules.OUTLINE) {
   Button pvcCuts = new Button(app);
   pvcCuts.setText("PVC kesim ölçüleri");
   styleTool(pvcCuts, false);
   ribbon.addView(pvcCuts, 1, new LinearLayout.LayoutParams(-2, app.dp(42)));
   pvcCuts.setOnClickListener(v -> {
    try {
     if (!frameAdded[0]) throw new IllegalArgumentException("Önce kasa ekleyin.");
     capture.run();
     List<PvcCutPlan.Row> cuts = PvcCutPlan.calculate(series.pvc, createOrder());
     ScrollView list = new ScrollView(app);
     LinearLayout lines = new LinearLayout(app);
     lines.setOrientation(LinearLayout.VERTICAL);
     lines.setPadding(app.dp(12), app.dp(8), app.dp(12), app.dp(8));
     list.addView(lines);
     for (PvcCutPlan.Row cut : cuts) app.planLabel(lines, cut.part + "\n" + cut.measure, 14, 0xff173b59);
     new AlertDialog.Builder(app).setTitle("PVC katalog kesim ölçüleri").setView(list)
      .setPositiveButton("Kapat", null).show();
    } catch (IllegalArgumentException error) {
     toast(error.getMessage());
    }
   });
  }
  boolean[] handled = {false};
  AlertDialog dialog = new AlertDialog.Builder(app).setTitle(editingPosition.name + " · " + series.displayTitle())
   .setView(workspace).setNegativeButton("Taslağı kaydet", null)
   .setPositiveButton(series.insulated ? "Tamam" : "Kesim listesi oluştur", null).create();
  positionsButton.setOnClickListener(v -> {
   saveDraft.run();
   handled[0] = true;
   dialog.dismiss();
   open();
   selectEditorPosition();
  });
  dialog.setOnDismissListener(v -> {
   saveOpenEditor = null;
   if (!handled[0]) {
    saveDraft.run();
    if (!app.isFinishing() && !app.isDestroyed()) open();
   }
  });
  dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w -> {
   if (series.insulated) {
    dialog.dismiss();
    return;
   }
   try {
    if (!frameAdded[0]) throw new IllegalArgumentException("Önce kasa ekleyin.");
    if(scanNeedsReview&&!scanVerified.isChecked())throw new IllegalArgumentException("Kesim listesi için çizimin altındaki fotoğraf kontrol kutusunu işaretleyin.");
    if (pendingRecord[0] != null) throw new IllegalArgumentException("Kaydın bitiş ucunu seçin veya araç değiştirerek iptal edin.");
    geometry.get();
    capture.run();
    TemaJoinery.Order order = createOrder();
    TemaJoinery.Plan plan = buildPlan(order);
    editingPosition.drawing = snapshotDraft();
    editingPosition.cuts = planLines(plan);
    savePositions();
    recordDrawing(editingPosition);
    handled[0] = true;
    saveOpenEditor = null;
    dialog.dismiss();
    showPlan(editingPosition, order, plan);
   } catch (IllegalArgumentException error) {
    toast(error.getMessage());
   }
  }));
  saveOpenEditor = saveDraft;
  dialog.show();
  if(!frameAdded[0]) board.post(()->{if(dialog.isShowing())promptFrame.run();});
  if (dialog.getWindow() != null) {
   dialog.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT);
   dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
  }
 }

 static void retainBays(List<int[]> before, List<int[]> after, Set<Integer> sashes,
                        Set<Integer> left, Set<Integer> empty, Map<String, Integer> overrides) {
  Set<Integer> keptSashes = new LinkedHashSet<>(), keptLeft = new LinkedHashSet<>(), keptEmpty = new LinkedHashSet<>();
  Map<String, Integer> keptOverrides = new LinkedHashMap<>();
  for (int current = 0; current < after.size(); current++) {
   for (int old = 0; old < before.size(); old++) {
    if (!java.util.Arrays.equals(after.get(current), before.get(old))) continue;
    int from = old + 1, to = current + 1;
    if (sashes.contains(from)) keptSashes.add(to);
    if (left.contains(from)) keptLeft.add(to);
    if (empty.contains(from)) keptEmpty.add(to);
    Integer profile = overrides.get("s" + from);
    if (profile != null && keptSashes.contains(to)) keptOverrides.put("s" + to, profile);
    if (keptSashes.contains(to)) {
     if (overrides.containsKey("e" + from)) keptOverrides.put("e" + to, 0);
     for (int side = 0; side < 4; side++) {
      for (int end = 0; end < 2; end++) {
       Integer angle = overrides.get(TemaJoinery.sashAngleKey(from, side, end));
       if (angle != null) keptOverrides.put(TemaJoinery.sashAngleKey(to, side, end), angle);
      }
     }
    }
    break;
   }
  }
  sashes.clear();
  sashes.addAll(keptSashes);
  left.clear();
  left.addAll(keptLeft);
  empty.clear();
  empty.addAll(keptEmpty);
  overrides.keySet().removeIf(key -> key.startsWith("s") || key.startsWith("e") || key.startsWith("a:sash:"));
  overrides.putAll(keptOverrides);
 }

 private void restoreLegacyGrid(Set<Integer> xs, Set<Integer> ys, Set<Integer> openings,
                                Set<Integer> hinges, Set<Integer> empty, List<int[]> localLines,
                                Map<String, Integer> profileOverrides) {
  try {
   TemaJoinery.Order order = createOrder();
   TemaLayout layout = order.layout == null ? TemaJoinery.gridPlan(order).layout : order.layout;
   for (TemaLayout.Record record : layout.records) {
    int axis = (int)Math.round((double)record.axis * DRAWING_SCALE / layout.scale);
    int profile = profileIndices[1];
    for (int i = 0; i < series.mullions.length; i++) {
     if (series.mullions[i].code.equals(record.section.code)) profile = i;
    }
    if (record.start == 0 && record.end == layout.scale) {
     if (record.vertical) xs.add(axis);
     else ys.add(axis);
     profileOverrides.put((record.vertical ? "v" : "h") + axis, profile);
    } else {
     int start = (int)Math.round((double)record.start * DRAWING_SCALE / layout.scale);
     int end = (int)Math.round((double)record.end * DRAWING_SCALE / layout.scale);
     localLines.add(record.vertical ? new int[]{axis, start, axis, end, profile}
      : new int[]{start, axis, end, axis, profile});
    }
   }
   openings.addAll(order.openingSashes);
   empty.addAll(order.emptyCells);
   for (String cell : value("leftCells").split(";")) {
    if (!cell.trim().isEmpty()) hinges.add(Integer.parseInt(cell.trim()));
   }
  } catch (IllegalArgumentException error) {
   // Incomplete legacy forms still open with their saved outer measurements.
  }
 }

 private void styleTool(Button button, boolean selected) {
  WorkshopActions.style(app, button, selected ? WorkshopActions.Tone.ACTIVE : WorkshopActions.byLabel(button.getText()));
  button.setTextSize(12);
  button.setMaxLines(2);
  button.setMinHeight(0);
  button.setMinimumHeight(0);
  button.setPadding(app.dp(6), 0, app.dp(6), 0);
 }

 private static void appendCoordinates(StringBuilder result, int[] coordinates) {
  for (int i = 0; i < coordinates.length; i++) {
   if (i > 0) result.append(',');
   result.append(coordinates[i]);
  }
  result.append(';');
 }

 private static void addDimensionFields(LinearLayout form, EditText width, EditText height,
                                        int initialWidth, int initialHeight) {
  width.setInputType(DECIMAL);
  height.setInputType(DECIMAL);
  width.setHint("İç en (mm)");
  height.setHint("İç boy (mm)");
  if (initialWidth > 0) width.setText(mm(initialWidth));
  if (initialHeight > 0) height.setText(mm(initialHeight));
  form.addView(width);
  form.addView(height);
 }

 private String cellList(java.util.Set<Integer> cells){StringBuilder b=new StringBuilder();for(int n:cells){if(b.length()>0)b.append(";");b.append(n);}return b.toString();}

 private LinearLayout section(String heading) {
  LinearLayout card = app.planCard(app.body, 0xfa132634, 0xfa223e4a, 0xff608b94);
  app.planLabel(card, heading, 18, series.accent).setTypeface(null, android.graphics.Typeface.BOLD);
  return card;
 }

 private EditText field(LinearLayout parent, String key, String label, String fallback, int inputType) {
  String value = draft.containsKey(key) ? draft.get(key) : fallback;
  EditText edit = app.input(parent, label, value);
  edit.setInputType(inputType);
  edit.setSingleLine(true);
  fields.put(key, edit);
  return edit;
 }

 private void chooseProfile(String label, TemaCatalog.Profile[] options, int selected, Option callback) {
  android.widget.ListView choices = new android.widget.ListView(app);
  choices.setDividerHeight(app.dp(7));
  choices.setAdapter(new android.widget.BaseAdapter() {
   @Override public int getCount() { return options.length; }
   @Override public TemaCatalog.Profile getItem(int index) { return options[index]; }
   @Override public long getItemId(int index) { return index; }
   @Override public View getView(int index, View previous, android.view.ViewGroup parent) {
    TemaCatalog.Profile item = getItem(index);
    LinearLayout row = new LinearLayout(app);
    row.setGravity(android.view.Gravity.CENTER_VERTICAL);
    row.setPadding(app.dp(14), app.dp(7), app.dp(14), app.dp(7));
    row.setBackground(app.gradient(0xff142841, 0xff1e3853,
     index == selected ? 0xff68ffe0 : 0xff466884));
    if (item.image != 0) {
     ImageView section = new ImageView(app);
     section.setImageResource(item.image);
     section.setBackgroundColor(0xfff2f7fb);
     section.setScaleType(ImageView.ScaleType.FIT_CENTER);
     row.addView(section, new LinearLayout.LayoutParams(app.dp(97), app.dp(72)));
    }
    LinearLayout identity = column(row);
    app.planLabel(identity, item.code + " · " + item.label() + (index == selected ? " ✓" : ""), 16, index == selected ? 0xff79ffe0 : 0xffbfe4ff)
     .setTypeface(null, android.graphics.Typeface.BOLD);
    app.planLabel(identity, item.dimensions() + (item.page > 0 ? " · s. " + item.page : ""), 13, 0xffffd794);
    return row;
   }
  });
  AlertDialog dialog = new AlertDialog.Builder(app).setTitle(label + " kesitini seç").setView(choices)
   .setNegativeButton("Geri", null).create();
  choices.setOnItemClickListener((parent, row, index, id) -> {
   dialog.dismiss();
   callback.selected(index);
  });
  dialog.show();
 }

 private Button chooseButton(LinearLayout parent, String label, Runnable action) {
  Button button = new Button(app);
  button.setText(label);
  WorkshopActions.style(app, button, WorkshopActions.byLabel(label));
  InterfaceMotion.buttonFeedback(button);
  button.setPadding(app.dp(10), app.dp(6), app.dp(10), app.dp(6));
  button.setMinHeight(app.dp(48));
  LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
  size.topMargin = app.dp(7);
  parent.addView(button, size);
  if (action != null) button.setOnClickListener(v -> action.run());
  return button;
 }

 private interface Option { void selected(int index); }

 private void choose(String label, String[] choices, int selected, Option callback) {
  new AlertDialog.Builder(app).setTitle(label).setSingleChoiceItems(choices, selected, (dialog, index) -> {
   dialog.dismiss();
   callback.selected(index);
  }).setNegativeButton("Vazgeç", null).show();
 }

 private void openUrl(String url) {
  try {
   app.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
  } catch (android.content.ActivityNotFoundException e) {
   toast("Katalog bağlantısını açabilecek uygulama bulunamadı.");
  }
 }

 private void loadPositions() {
  try {
   org.json.JSONArray saved = new org.json.JSONArray(preferences.getString(batchKey("positions"), "[]"));
   for (int i = 0; i < saved.length(); i++) {
    try {
     positions.add(TemaPosition.fromJson(saved.getJSONObject(i), app.getClassLoader()));
    } catch (org.json.JSONException | RuntimeException error) {
     android.util.Log.w("TemaWorkshop", "Skipping an unreadable position", error);
    }
   }
  } catch (org.json.JSONException error) {
   android.util.Log.w("TemaWorkshop", "Could not read saved positions", error);
  }
 }

 private void savePositions() {
  try {
   org.json.JSONArray saved = new org.json.JSONArray();
   for (TemaPosition position : positions) saved.put(position.toJson());
   preferences.edit().putString(batchKey("positions"), saved.toString()).apply();
  } catch (org.json.JSONException error) {
   toast("Pozlar kaydedilemedi.");
  }
 }

 private String nextPositionName(List<TemaPosition> added) {
  for (int number = 1; ; number++) {
   String name = String.format(Locale.ROOT, "P%02d", number);
   if (!hasPositionName(positions, name, null) && !hasPositionName(added, name, null)) return name;
  }
 }

 private static boolean hasPositionName(List<TemaPosition> entries, String name, TemaPosition except) {
  for (TemaPosition position : entries) if (position != except && position.name.equalsIgnoreCase(name)) return true;
  return false;
 }

 void startDrawing() { newPosition(null); }

 private void newPosition(DrawingDimensions imported) {
  if (series.balcony != null) {
   if (imported == null) chooseBalconyTemplate();
   else createPosition(imported, null, null);
   return;
  }
  if (imported != null) {
   chooseProfile("Kasa", series.frames, 0, frame -> chooseProfile("Orta kayıt", series.mullions, 0, record -> chooseProfile("Kanat", series.sashes, 0, sash -> createPosition(imported, new int[]{frame, record, sash}, null))));
   return;
  }
  chooseDrawingTemplate();
 }

 private void chooseBalconyTemplate() {
  boolean fixedThree = series.balcony == BalconyPlan.Rules.RFG46_PLUS;
  int[][] sizes = fixedThree
   ? new int[][]{{3, 1620, 1940}, {3, 1800, 2180}, {3, 1740, 2530}}
   : new int[][]{{2, 980, 1660}, {4, 2140, 2070}, {6, 3300, 2120}, {8, 4160, 2240}};
  List<BalconyPlan> models = new ArrayList<>();
  for (int[] size : sizes) {
   for (boolean left : new boolean[]{true, false}) {
    models.add(new BalconyPlan(BalconyPlan.Rules.OUTLINE, size[1] * 10, size[2] * 10, size[0], left));
   }
  }
  android.widget.ListView choices = new android.widget.ListView(app);
  choices.setAdapter(new android.widget.BaseAdapter() {
   @Override public int getCount() { return models.size(); }
   @Override public BalconyPlan getItem(int index) { return models.get(index); }
   @Override public long getItemId(int index) { return index; }
   @Override public View getView(int index, View previous, android.view.ViewGroup parent) {
    BalconyPlan model = getItem(index);
    LinearLayout row = new LinearLayout(app);
    row.setGravity(android.view.Gravity.CENTER_VERTICAL);
    row.setPadding(app.dp(10), app.dp(4), app.dp(10), app.dp(4));
    row.setBackground(app.gradient(0xff122841, 0xff193651, 0xff396575));
    View preview = new View(app) {
     private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
     @Override protected void onDraw(Canvas canvas) {
      canvas.save();
      canvas.scale(getWidth() / 320f, getHeight() / 200f);
      BalconyElevation.draw(canvas, paint, model, 0, 0, 320, 200);
      canvas.restore();
     }
    };
    preview.setBackgroundColor(0xffeff8fd);
    preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    row.addView(preview, new LinearLayout.LayoutParams(app.dp(112), app.dp(70)));
    LinearLayout details = column(row);
    app.planLabel(details, "Model " + (index + 1) + " · " + model.panels + " kanat", 15, 0xffa5f9ed);
    app.planLabel(details, mm(model.width) + " × " + mm(model.height) + " mm · " + (model.opensLeft ? "Sol" : "Sağ"), 13, 0xffd8e8ff);
    return row;
   }
  });
  AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Düz cam balkon örnekleri").setView(choices)
   .setPositiveButton("Hiçbiri · Kendin çiz", (ignored, which) -> createPosition(null, null, null))
   .setNegativeButton("Geri", null).create();
  choices.setOnItemClickListener((parent, row, index, id) -> {
   dialog.dismiss();
   createPosition(null, null, null, models.get(index));
  });
  dialog.show();
 }

 private void chooseDrawingTemplate() {
  List<TemaDrawingTemplate> templates = TemaDrawingTemplate.suggestions(series);
  android.widget.ListView choices = new android.widget.ListView(app);
  choices.setDividerHeight(app.dp(5));
  choices.setAdapter(new android.widget.BaseAdapter() {
   @Override public int getCount() { return templates.size(); }
   @Override public TemaDrawingTemplate getItem(int index) { return templates.get(index); }
   @Override public long getItemId(int index) { return index; }
   @Override public View getView(int index, View previous, android.view.ViewGroup parent) {
    TemaDrawingTemplate template = getItem(index);
    LinearLayout row = new LinearLayout(app);
    row.setGravity(android.view.Gravity.CENTER_VERTICAL);
    row.setPadding(app.dp(12), app.dp(6), app.dp(12), app.dp(6));
    row.setBackground(app.gradient(0xff122841, 0xff193651, 0xff396575));
    View preview = new View(app) {
     private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
     @Override protected void onDraw(Canvas canvas) {
      float scale = Math.min((getWidth() - app.dp(8)) / (float) template.width,
       (getHeight() - app.dp(8)) / (float) template.height);
      float width = template.width * scale, height = template.height * scale;
      float cellWidth = width / template.columns, cellHeight = height / template.rows;
      float left = (getWidth() - width) / 2, top = (getHeight() - height) / 2;
      paint.setStrokeWidth(app.dp(1));
      for (int y = 0; y < template.rows; y++) {
       for (int x = 0; x < template.columns; x++) {
        float x0 = left + x * cellWidth, y0 = top + y * cellHeight;
        float x1 = x0 + cellWidth, y1 = y0 + cellHeight;
        boolean sash = template.hasSash(y * template.columns + x);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(sash ? 0xff275850 : 0xff1e405c);
        canvas.drawRect(x0, y0, x1, y1, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xffb4eaff);
        canvas.drawRect(x0, y0, x1, y1, paint);
        if (sash) {
         paint.setColor(0xff89ffbd);
         if (series.sliding()) {
          float start = x0 + cellWidth * .25f, end = x1 - cellWidth * .25f;
          float mid = (y0 + y1) / 2, head = cellWidth * .12f;
          canvas.drawLine(start, mid, end, mid, paint);
          canvas.drawLine(end, mid, end - head, mid - head, paint);
          canvas.drawLine(end, mid, end - head, mid + head, paint);
         } else {
          canvas.drawLine(x0, y0, x1, (y0 + y1) / 2, paint);
          canvas.drawLine(x0, y1, x1, (y0 + y1) / 2, paint);
         }
        }
       }
      }
     }
    };
    preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    row.addView(preview, new LinearLayout.LayoutParams(app.dp(106), app.dp(72)));
    LinearLayout details = column(row);
    app.planLabel(details, "Model " + (index + 1) + " · " + template.label(), 14, 0xffa5f9ed);
    app.planLabel(details, template.width + " × " + template.height + " mm", 13, 0xffd8e8ff);
    return row;
   }
  });
  AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Sistem için doğrama örnekleri").setView(choices)
   .setPositiveButton("Hiçbiri · Kendin çiz", (ignored, which) -> createPosition(null, null, null))
   .setNegativeButton("Geri", null).create();
  choices.setOnItemClickListener((parent, row, index, id) -> {
   dialog.dismiss();
   createPosition(null, null, templates.get(index));
  });
  dialog.show();
 }

 private void createPosition(DrawingDimensions imported, int[] selectedProfiles, TemaDrawingTemplate template) {
  createPosition(imported, selectedProfiles, template, null);
 }

 private void createPosition(DrawingDimensions imported, int[] selectedProfiles, TemaDrawingTemplate template, BalconyPlan balcony) {
  String suggested=imported!=null&&!imported.position.isEmpty()&&!hasPositionName(positions,imported.position,null)?imported.position:nextPositionName(java.util.Collections.emptyList());
  positionName("Yeni doğrama pozu", suggested, null, name -> {
   TemaPosition position = new TemaPosition(name);
   if (imported != null && MainActivity.joineryManufacturingFamily(series)!=null) {
    position.source="Taranan el çizimi"; position.photoPreview=ArchiveDocuments.captureBitmap(drawing);
   }
   if (template != null) {
    loadDraft(null);
    try {
     draft.put("editorDrawing", template.editorDrawing(profileIndices).toString());
    } catch (org.json.JSONException error) {
     toast("Doğrama şablonu açılamadı.");
     return;
    }
    position.drawing = snapshotDraft();
   }
   if (balcony != null) {
    loadDraft(null);
    draft.put("width", mm(balcony.width));
    draft.put("height", mm(balcony.height));
    draft.put("balconyPanels", String.valueOf(balcony.panels));
    draft.put("balconyLeft", balcony.opensLeft ? "1" : "0");
    position.drawing = snapshotDraft();
   }
   positions.add(position);
   savePositions();
   open();
   if (selectedProfiles == null) editPosition(position, imported);
   else {
    loadDraft(position.drawing);
    System.arraycopy(selectedProfiles, 0, profileIndices, 0, 3);
    activePosition = position;
    drawEditor(imported);
   }
  });
 }

 private void positionName(String title, String initial, TemaPosition current, MainActivity.PhotoResult<String> accept) {
  EditText name = new EditText(app);
  name.setSingleLine(true);
  name.setHint("Poz adı");
  name.setText(initial);
  name.setSelectAllOnFocus(true);
  AlertDialog dialog = new AlertDialog.Builder(app).setTitle(title).setView(name)
   .setNegativeButton("Vazgeç", null).setPositiveButton("Tamam", null).create();
  dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   String value = name.getText().toString().trim();
   if (value.isEmpty() || value.length() > 32) {
    name.setError("1–32 karakterlik poz adı girin.");
   } else if (hasPositionName(positions, value, current)) {
    name.setError("Bu poz adı zaten kullanılıyor.");
   } else {
    dialog.dismiss();
    accept.accept(value);
   }
   }));
  dialog.show();
 }

 private void positionOptions(TemaPosition position) {
  String[] options = position.drawing == null ? new String[]{"Poz adını değiştir", "Pozu kaldır"}
   : new String[]{"Poz adını değiştir", "Pozu kaldır", "Montaj projesine aktar"};
  new AlertDialog.Builder(app).setTitle(position.name)
   .setItems(options, (dialog, index) -> {
    if (index == 0) {
     positionName("Poz adı", position.name, position, name -> {
      position.name = name;
      savePositions();
      if (position.drawing != null) recordDrawing(position);
      open();
     });
    } else if (index == 2) {
     try {
      TemaWorkshop reader = new TemaWorkshop(app, series, false);
      app.openProjectStudio(reader.projectDrawing(position.drawing, position.name).toString(), this::open);
     } catch (org.json.JSONException | IllegalArgumentException error) {
      toast("Çizim montaj projesine aktarılamadı.");
     }
    } else {
     new AlertDialog.Builder(app).setMessage(position.name + " pozunun çizimi ve kesimleri kaldırılsın mı?")
      .setNegativeButton("Vazgeç", null).setPositiveButton("Kaldır", (confirm, which) -> {
       positions.remove(position);
       if (position == activePosition) activePosition = null;
       savePositions();
       open();
      }).show();
    }
   }).show();
 }

 private void editPosition(TemaPosition position, DrawingDimensions imported) {
  loadDraft(position.drawing);
  activePosition = position;
  drawEditor(imported);
 }

 private void selectEditorPosition() {
  List<TemaPosition> drawings = new ArrayList<>();
  for (TemaPosition position : positions) if (position.drawing != null || position.cuts.isEmpty()) drawings.add(position);
  String[] choices = new String[drawings.size() + 1];
  choices[0] = "+ Yeni poz çiz";
  for (int i = 0; i < drawings.size(); i++) choices[i + 1] = drawings.get(i).name;
  new AlertDialog.Builder(app).setTitle("Çizim pozları").setItems(choices, (dialog, index) -> {
   if (index == 0) newPosition(null);
   else editPosition(drawings.get(index - 1), null);
  }).setNegativeButton("Kapat", null).show();
 }

 private void remember() {
  for (Map.Entry<String, EditText> entry : fields.entrySet()) {
   draft.put(entry.getKey(), entry.getValue().getText().toString());
  }
  if (adapter != null) draft.put("adapter", adapter.isChecked() ? "1" : "0");
 }

 private Bundle snapshotDraft() {
  Bundle out = new Bundle();
  Bundle state = new Bundle();
  for (Map.Entry<String, String> entry : draft.entrySet()) state.putString(entry.getKey(), entry.getValue());
  out.putBundle("temaDraft", state);
  out.putIntArray("temaSelection", new int[]{series.ordinal(), corner, continuous,
   profileIndices[0], profileIndices[1], profileIndices[2], sashCorner, profileIndices[3], profileIndices[4]});
  int[] sashes = new int[chosenSashes.size()];
  int index = 0;
  for (int bay : chosenSashes) sashes[index++] = bay;
  out.putIntArray("temaSashes", sashes);
  return out;
 }

 private void loadDraft(Bundle in) {
  draft.clear();
  fields.clear();
  chosenSashes.clear();
  adapter = null;
  corner = sashCorner = continuous = 0;
  selectDefaultProfiles();
  if (in == null) return;
  Bundle state = in.getBundle("temaDraft");
  if (state != null) for (String key : state.keySet()) draft.put(key, state.getString(key, ""));
  for (String removed : new String[]{"sashGap", "individualSashGaps", "frameGlass", "mullionGlass", "sashGlass", "stock", "kerf"}) {
   draft.remove(removed);
  }
  int[] selection = in.getIntArray("temaSelection");
  if (selection != null && selection.length >= 7 && series.ordinal() == selection[0]) {
   corner = selection[1];
   continuous = selection[2];
   System.arraycopy(selection, 3, profileIndices, 0, 3);
   sashCorner = selection[6];
   if (selection.length >= 9) {
    profileIndices[3] = selection[7];
    profileIndices[4] = selection[8];
   }
  }
  int[] sashes = in.getIntArray("temaSashes");
  if (sashes != null) for (int bay : sashes) chosenSashes.add(bay);
  migrateCatalogueFaces();
 }

 void saveState(Bundle out) {
  if (saveOpenEditor != null) {
   saveOpenEditor.run();
   out.putString("temaActiveDrawing", activePosition.id);
  }
  out.putBoolean("temaEditing", app.body == form && form != null);
  if (cameraUri != null) out.putString("temaCamera", cameraUri.toString());
  if (drawingUri != null) out.putString("temaDrawing", drawingUri.toString());
 }

 private void recordDrawing(TemaPosition position) {
  Bundle data = new Bundle(position.drawing);
  data.putString("temaPositionId", position.id);
  data.putString("temaPositionName", position.name);
  app.saveNamedHistory("tema:" + series.name() + ":" + position.id, series.label, position.name, data);
 }

 String historyPositionName(String id) {
  for (TemaPosition position : positions) if (position.id.equals(id)) return position.name;
  return "";
 }

 org.json.JSONObject projectDrawing(Bundle saved, String name) throws org.json.JSONException {
  loadDraft(saved);
  int width = mm("width", "Dış en"), height = mm("height", "Dış yükseklik");
  String system = series.balcony != null ? "folding" : series.pvc != null ? "pvc"
   : series.insulated ? "thermal" : series.name().contains("ALDOKS") || series.name().contains("AL45") ? "aldox" : "c60";
  org.json.JSONArray glass = new org.json.JSONArray(), profiles = new org.json.JSONArray();
  org.json.JSONObject result = new org.json.JSONObject().put("name", name).put("system", system)
   .put("series", series.displayTitle()).put("width", projectMm(width)).put("height", projectMm(height))
   .put("source", series.displayTitle() + " · " + name).put("drawingName", name)
   .put("parts", profiles).put("glass", glass).put("panels", 1);
  try {
   int stock = ShopDimensions.tenths(stockText, "Stok boyu");
   result.put("kerf", projectMm(ShopDimensions.tenths(kerfText, "Testere payı")));
   if (series.balcony != null) {
    BalconyPlan plan = balconyPlan(series.balcony, value("width"), value("height"),
     value("balconyPanels"), "1".equals(value("balconyLeft")));
    result.put("panels", plan.panels);
    org.json.JSONObject setup = new org.json.JSONObject();
    for (int i = 1; i <= plan.panels; i++) {
     setup.put(Integer.toString(i), new org.json.JSONObject().put("motion", plan.opensLeft ? "foldL" : "foldR"));
    }
    result.put("panelSetup", setup);
    if (plan.glassWidth > 0 && plan.glassHeight > 0)
     glass.put(glassRow("Cam panel", plan.glassWidth, plan.glassHeight, plan.panels));
    for (BalconyPlan.Cut cut : plan.cuts)
     profiles.put(projectCut(cut.code, cut.part, cut.length, cut.quantity, stock));
   } else if (series.pvc != null && series.pvc != PvcCutPlan.Rules.OUTLINE) {
    TemaJoinery.Order order = createOrder();
    if (order.layout == null) order.layout = TemaJoinery.gridPlan(order).layout;
    result.put("panels", Math.min(48, Math.max(1, order.layout.bays.size())));
    List<TemaCutBatch.Line> cuts = new ArrayList<>();
    for (PvcCutPlan.Row row : PvcCutPlan.calculate(series.pvc, order, cuts)) {
     if (row.glassWidth > 0 && row.glassHeight > 0)
      glass.put(glassRow(row.part, projectMm(row.glassWidth), projectMm(row.glassHeight), order.quantity));
    }
    for (TemaCutBatch.Line cut : cuts) {
     if (cut.length > 0 && cut.quantity > 0)
      profiles.put(projectCut(cut.key, cut.label + (cut.ends == null || cut.ends.isEmpty() ? "" : " · " + cut.ends),
       projectMm(cut.length), cut.quantity * order.quantity, stock));
    }
   } else if (!series.insulated && series.pvc == null) {
    TemaJoinery.Order order = createOrder();
    TemaJoinery.Plan plan = buildPlan(order);
    result.put("panels", Math.min(48, Math.max(1, plan.layout.bays.size())));
    if (plan.angled == null) {
     for (TemaJoinery.Pane pane : plan.panes)
      glass.put(glassRow("Bölme " + pane.number, projectMm(pane.width), projectMm(pane.height), order.quantity));
    } else {
     for (TemaAngledLayout.Glass pane : plan.angled.glass) {
      org.json.JSONArray outline = new org.json.JSONArray();
      for (TemaAngledLayout.Point point : pane.outline.p)
       outline.put(new org.json.JSONArray().put(projectMm(point.x - pane.outline.minX()))
        .put(projectMm(point.y - pane.outline.minY())));
      glass.put(new org.json.JSONObject().put("name", "Bölme " + pane.number + " · Şekilli cam")
       .put("qty", order.quantity).put("outline", outline));
     }
    }
    for (TemaCutBatch.Line cut : planLines(plan)) {
     if (cut.length > 0 && cut.quantity > 0)
      profiles.put(projectCut(cut.key, cut.label + (cut.ends == null || cut.ends.isEmpty() ? "" : " · " + cut.ends),
       projectMm(cut.length), cut.quantity, stock));
    }
   }
  } catch (IllegalArgumentException error) {
   result.put("drawingWarning", error.getMessage());
  }
  if (glass.length() == 0 && !result.has("drawingWarning"))
   result.put("drawingWarning", "Bu çizimde siparişe hazır net cam ölçüsü yok. Cam satırlarını doğrulanmış ölçülerle doldurun.");
  return result;
 }

 private static double projectMm(double tenths) { return tenths / ShopDimensions.PER_MM; }

 private static org.json.JSONObject glassRow(String name, double width, double height, int qty)
  throws org.json.JSONException {
  return new org.json.JSONObject().put("name", name).put("width", width).put("height", height).put("qty", qty);
 }

 private static org.json.JSONObject projectCut(String code, String name, double length, int qty, int stock)
  throws org.json.JSONException {
  return new org.json.JSONObject().put("code", code).put("name", name).put("length", length)
   .put("qty", qty).put("stock", projectMm(stock));
 }

 void restoreHistory(Bundle in) {
  if (in == null) return;
  String id = in.getString("temaPositionId");
  for (TemaPosition position : positions) if (position.id.equals(id)) {
   open();
   openPositionSheet(position);
   return;
  }
  String name = in.getString("temaPositionName", "");
  if (name.isEmpty() || hasPositionName(positions, name, null))
   name = nextPositionName(java.util.Collections.emptyList());
  TemaPosition restored = new TemaPosition(name);
  loadDraft(in);
  restored.drawing = snapshotDraft();
  positions.add(restored);
  savePositions();
  open();
  editPosition(restored, null);
 }

 boolean restoreState(Bundle in) {
  if (in == null) return false;
  if (positions.isEmpty() && in.getBundle("temaDraft") != null) {
   loadDraft(in);
   if (!value("editorDrawing").isEmpty() || !value("width").isEmpty()) {
    TemaPosition restored = new TemaPosition(nextPositionName(java.util.Collections.emptyList()));
    restored.drawing = snapshotDraft();
    positions.add(restored);
    savePositions();
   }
  }
  String camera = in.getString("temaCamera"), photo = in.getString("temaDrawing");
  if (camera != null) cameraUri = Uri.parse(camera);
  if (photo != null) loadDrawing(Uri.parse(photo), false);
  if (!in.getBoolean("temaEditing")) return false;
  open();
  String drawingId = in.getString("temaActiveDrawing");
  for (TemaPosition position : positions) if (position.id.equals(drawingId)) {
   editPosition(position, null);
   break;
  }
  return true;
 }

 private String value(String key) { return draft.containsKey(key) ? draft.get(key).trim() : ""; }
 private int mm(String key, String label) { return ShopDimensions.tenths(value(key), label); }
 private int count(String key, String label) { return MainActivity.cutNumber(value(key), label); }

 private String profileCode(int role) {
  String code = TemaCatalog.normalizeCode(value("code" + role));
  if (code.isEmpty()) throw new IllegalArgumentException("Kullanılan her profilin kodunu girin.");
  return code;
 }

 private List<Integer> openings(String key) {
  List<Integer> lengths = new ArrayList<>();
  if (!value(key).isEmpty()) for (String part : value(key).split(";", -1)) {
   lengths.add(ShopDimensions.tenths(part, "Özel net açıklık"));
  }
  return lengths;
 }

 private TemaJoinery.Order createOrder() {
  TemaJoinery.Order order = new TemaJoinery.Order();
  order.width = mm("width", "Dış en");
  order.height = mm("height", "Dış yükseklik");
  order.quantity = count("qty", "Doğrama adedi");
  if (order.quantity < 1 || order.quantity > 100) throw new IllegalArgumentException("Doğrama adedi 1–100 arasında olmalı.");
  order.frameCode = profileCode(0);
  order.frameFace = mm("face0", "Kasa yüz ölçüsü");
  order.corner = TemaJoinery.Corner.values()[corner];
  order.removeDoorSills = true;
  order.vertical = value("vertical").isEmpty() ? 0 : count("vertical", "Dikey kayıt");
  order.horizontal = value("horizontal").isEmpty() ? 0 : count("horizontal", "Yatay kayıt");
  if (order.vertical < 0 || order.horizontal < 0) throw new IllegalArgumentException("Kayıt adetlerini 0–12 arasında girin.");
  order.continuous = TemaJoinery.Continuous.values()[continuous];
  boolean regional = !value("regionalBays").isEmpty();
  order.aldoksBeads = series == TemaCatalog.Series.ALDOKS;
  order.aldoksDrawing = regional && order.aldoksBeads;
  order.beadsOnlyWithAngles = regional && !order.aldoksBeads;
  if (order.aldoksBeads || regional) {
   configureBeads(order);
  }
  boolean hasRecords = order.vertical + order.horizontal > 0 || !value("regionalRecords").isEmpty();
  if (hasRecords) {
   order.mullionCode = profileCode(1);
   order.mullionFace = mm("face1", "Orta kayıt yüz ölçüsü");
   order.joint = optionalMm("joint", "Kasa bağlantı farkı", 0);
   order.frameJoint = order.joint;
   order.mullionJoint = optionalMm("mullionJoint", "Orta kayda bağlantı farkı", order.joint);
  }
  order.columnOpenings = openings("columns");
  order.rowOpenings = openings("rows");
  order.openingSashes = new LinkedHashSet<>(chosenSashes);
  if (regional) applyRegionalLayout(order);
  int cellCount = regional ? order.layout.bays.size() : (order.vertical + 1) * (order.horizontal + 1);
  boolean hasSashes = !chosenSashes.isEmpty();
  for(String cell : value("emptyCells").split(";")) if(!cell.trim().isEmpty()) {
   int n=Integer.parseInt(cell.trim()); if(n<1||n>cellCount||chosenSashes.contains(n)) throw new IllegalArgumentException("Boş kasa bölmesini kontrol edin.");
   if(order.emptyCells.isEmpty()) order.emptyCells=new LinkedHashSet<>(); order.emptyCells.add(n);
  }
  if (hasSashes) {
   order.sashCorner = TemaJoinery.Corner.values()[sashCorner];
   order.sashCode = profileCode(2);
   order.sashFace = mm("face2", "Kanat yüz ölçüsü");
   if (series == TemaCatalog.Series.C60) order.adapterCode = TemaCatalog.C60_ADAPTER.code;
  }
  return order;
 }

 private Set<Integer> floorOpenings(Set<Integer> openings) {
  return series.pvc == null ? openings : java.util.Collections.emptySet();
 }

 private void applyRegionalLayout(TemaJoinery.Order order) {
  List<int[]> cells = readDrawingCoordinates(value("regionalBays"), 4);
  List<int[]> placed = readDrawingCoordinates(value("regionalRecords"), 5);
  TemaLayout.Section defaultRecord = placed.isEmpty() ? null : new TemaLayout.Section(order.mullionCode, order.mullionFace);
  List<TemaLayout.Record> records = layoutRecords(placed, defaultRecord);
  Map<String,Integer> selections = new LinkedHashMap<>();
  try {
   org.json.JSONObject selected = value("regionalProfiles").isEmpty()
    ? new org.json.JSONObject(value("editorDrawing")).optJSONObject("profiles")
    : new org.json.JSONObject(value("regionalProfiles"));
   if (selected != null) for (java.util.Iterator<String> keys = selected.keys(); keys.hasNext();) {
    String key = keys.next();
    int index = selected.getInt(key);
    if (key.startsWith(TemaMiterGeometry.PREFIX)) {
     if (index > 0 && index < 1800) selections.put(key, index);
     continue;
    }
    if (key.equals(TemaAngledLayout.TOP) || key.equals(TemaAngledLayout.BOTTOM)) {
     if (index > -900 && index < 900) selections.put(key, index);
     continue;
    }
    if (key.startsWith("a:")) {
     if (TemaLayout.isCutAngle(index)) selections.put(key, index);
     continue;
    }
    int limit = key.startsWith("corner") ? TemaJoinery.Corner.values().length : key.startsWith("frame") ? series.frames.length : key.startsWith("s") ? series.sashes.length : series.mullions.length;
    if (index >= 0 && index < limit) selections.put(key,index);
   }
  } catch (org.json.JSONException ignored) {}
  order.recordAngles = selections;
  order.topSlope = selections.getOrDefault(TemaAngledLayout.TOP, 0);
  order.bottomSlope = selections.getOrDefault(TemaAngledLayout.BOTTOM, 0);
  order.layout = new TemaLayout(order.width, order.height,
   frame(new TemaLayout.Section(order.frameCode, order.frameFace), selections),
   "1000000".equals(value("regionalScale")) ? DRAWING_SCALE : 1000, cells, records, floorOpenings(order.openingSashes));
  Map<Integer,TemaLayout.Section> sashes = new LinkedHashMap<>(), skirts = new LinkedHashMap<>();
  for (int bay : order.openingSashes) {
   Integer index = selections.get("s" + bay);
   if (index != null) sashes.put(bay, section(series.sashes[index]));
   if (selections.containsKey("e" + bay)) skirts.put(bay, section(series.skirt()));
  }
  order.sashProfiles = sashes;
  order.skirtProfiles = skirts;
 }

 private List<int[]> readDrawingCoordinates(String drawing, int size) {
  List<int[]> rows = new ArrayList<>();
  for (String entry : drawing.split(";")) {
   if (entry.isEmpty()) continue;
   String[] coordinates = entry.split(",");
   if (coordinates.length != size) throw new IllegalArgumentException("Çizimi açıp ölçüleri yeniden aktarın.");
   int[] row = new int[size];
   for (int i = 0; i < size; i++) row[i] = Integer.parseInt(coordinates[i]);
   rows.add(row);
  }
  return rows;
 }

 private int optionalMm(String key, String label, int fallback) {
  return value(key).isEmpty() ? fallback : mm(key, label);
 }

 private boolean catalogSash(TemaJoinery.Order order, boolean hasRecords) {
  if (!(series == TemaCatalog.Series.C60 && !"0".equals(value("adapter"))
   && "T.3101".equals(order.frameCode) && order.frameFace == 490 && order.corner == TemaJoinery.Corner.MITER
   && "T.3105".equals(order.sashCode) && order.sashFace == 660 && order.sashCorner == TemaJoinery.Corner.MITER
   && (!hasRecords || ("T.3101".equals(order.mullionCode) && order.mullionFace == 490)))) return false;
  if (order.layout == null) return true;
  TemaLayout.Frame frame = order.layout.frame;
  for (TemaLayout.Section side : new TemaLayout.Section[]{frame.left,frame.top,frame.right,frame.bottom}) {
   if (!"T.3101".equals(side.code) || side.face != 490) return false;
  }
  for (TemaLayout.Member member : order.layout.members(order.continuous)) {
   if (!"T.3101".equals(member.section.code) || member.section.face != 490) return false;
  }
  return true;
 }

 private TemaJoinery.Plan buildPlan(TemaJoinery.Order order) {
  TemaJoinery.Plan plan = TemaJoinery.calculate(order);
  TemaJoinery.addManualCuts(plan, value("extraCuts"));
  if (!order.aldoksBeads) plan.cuts.removeIf(cut -> series.isBead(cut.code) && !cut.angledBead);
  return plan;
 }

 private List<TemaCutBatch.Line> planLines(TemaJoinery.Plan plan) {
  List<TemaCutBatch.Line> lines = new ArrayList<>();
  for (TemaJoinery.Cut cut : plan.cuts) TemaCutBatch.appendCut(lines, cut, series.displayOf(cut.code));
  return lines;
 }

 private void openPositionSheet(TemaPosition position) {
  if (position.drawing != null) {
   if (position.cuts.isEmpty()) {
    editPosition(position, null);
    return;
   }
   try {
    loadDraft(position.drawing);
    activePosition = position;
    TemaJoinery.Order order = createOrder();
    TemaJoinery.Plan plan = buildPlan(order);
    position.cuts = planLines(plan);
    savePositions();
    showPlan(position, order, plan);
   } catch (IllegalArgumentException error) {
    toast(error.getMessage());
   }
   return;
  }
  app.page(position.name + " · Taranan kesim föyü");
  app.pageBack = this::open;
  if (!position.source.isEmpty()) app.note(position.source);
  addOptimizationLink(section("Birleşik stok planı"), position);
  for (TemaCutBatch.Line line : position.cuts) {
   if (!series.insulated && series != TemaCatalog.Series.ALDOKS && series.isBead(line.key, line.label)) continue;
   LinearLayout row = section(cutTitle(line.key, line.label));
   app.planLabel(row, ShopDimensions.roundedMm(line.length) + " mm × " + line.quantity + " adet", 15, Color.WHITE);
  }
  app.button("Pozlara dön", this::open);
 }

 private void acceptScannedCuts(Map<Integer, List<MainActivity.CutRow>> photos) {
  List<TemaPosition> added = new ArrayList<>();
  for (Map.Entry<Integer, List<MainActivity.CutRow>> photo : photos.entrySet()) {
   TemaPosition position = new TemaPosition(nextPositionName(added));
   position.source = app.cutSourceName(photo.getKey());
   if(MainActivity.joineryManufacturingFamily(series)!=null)position.photoPreview=app.archiveDocument(photo.getKey());
   List<TemaCutBatch.Line> lines = new ArrayList<>();
   for (MainActivity.CutRow row : photo.getValue()) {
    String code = TemaCatalog.normalizeCode(row.code);
    String name = row.name.trim();
    if (!series.insulated && series != TemaCatalog.Series.ALDOKS && series.isBead(code, name)) continue;
    String label = (code + " " + name).trim();
    String context = position.source + " · " + label;
    int length = ShopDimensions.tenths(row.draft[0], context + " kesim ölçüsü");
    int quantity = MainActivity.cutNumber(row.draft[1], context + " kesim adedi");
    String key = code.isEmpty() ? "NAME:" + CutSheet.identity(name) : code;
    if (label.isEmpty() || length < 0 || quantity < 0 || quantity > 1000) {
     throw new IllegalArgumentException(context + ": profil, ölçü veya adet hatalı.");
    }
    lines.add(new TemaCutBatch.Line(key, cutTitle(key, name), length, quantity, ""));
   }
   if (!lines.isEmpty()) {
    position.cuts = lines;
    added.add(position);
   }
  }
  if (added.isEmpty()) throw new IllegalArgumentException("Bu listede aktarılacak profil kesimi yok.");
  positions.addAll(added);
  savePositions();
  openOptimization(MainActivity.joineryManufacturingFamily(series)!=null ? null : added.get(added.size() - 1));
 }

 private Map<String, List<TemaCutBatch.Line>> readyCuts() {
  Map<String, List<TemaCutBatch.Line>> ready = new LinkedHashMap<>();
  for (TemaPosition position : positions) {
   List<TemaCutBatch.Line> visible = new ArrayList<>();
   for (TemaCutBatch.Line line : position.cuts) {
    if (position.drawing != null || series.insulated || series == TemaCatalog.Series.ALDOKS || !series.isBead(line.key, line.label)) visible.add(line);
   }
   if (!visible.isEmpty()) ready.put(position.name, visible);
  }
  return ready;
 }

 private String cutTitle(String key, String label) {
  TemaCatalog.Profile profile = series.find(key);
  if (profile != null) return profile.label();
  String name = label;
  if (name.equals(key)) name = "";
  else if (name.startsWith(key + " ")) name = name.substring(key.length()).trim();
  return name.isEmpty() ? "Özel profil" : name;
 }

 private TemaCutBatch.Result optimize() {
  int stock = ShopDimensions.tenths(stockText, "Stok boyu");
  int kerf = ShopDimensions.tenths(kerfText, "Testere payı");
  return TemaCutBatch.pack(readyCuts(), stock, kerf);
 }

 private void addOptimizationLink(LinearLayout card, TemaPosition position) {
  if(MainActivity.joineryManufacturingFamily(series)!=null){
   chooseButton(card,"Firma stoğu ve kesim takibi",()->reviewTrackedJoinery(position));return;
  }
  try {
   TemaCutBatch.Result result = optimize();
   app.planLabel(card, readyCuts().size() + " poz · " + result.barCount + " çubuk · " + result.pieceCount + " kesim", 15, Color.WHITE);
   chooseButton(card, "Yerleşimi göster", () -> showOptimization(result, position));
  } catch (IllegalArgumentException error) {
   app.planLabel(card, error.getMessage(), 14, 0xffffce83);
   chooseButton(card, "Stok ve testere ayarlarına dön", this::open);
  }
 }

 private Set<Integer> leftHinges() {
  Set<Integer> hinges = new LinkedHashSet<>();
  for (String cell : value("leftCells").split(";")) {
   if (!cell.trim().isEmpty()) hinges.add(Integer.parseInt(cell.trim()));
  }
  return hinges;
 }

 private void exportSavedDrawing(TemaPosition position) {
  try {
   loadDraft(position.drawing);
   if (series.balcony != null) {
    previewBalcony(position, balconyPlan(series.balcony, value("width"), value("height"), value("balconyPanels"),
     "1".equals(value("balconyLeft"))));
    return;
   }
   String serialized = value("editorDrawing");
   if (!serialized.isEmpty() && !new org.json.JSONObject(serialized).optBoolean("frame")) {
    throw new IllegalArgumentException("PDF için önce kasa çizimini tamamlayın.");
   }
   TemaJoinery.Order order = createOrder();
   exportDrawing(position, order, series.insulated ? null : buildPlan(order));
  } catch (org.json.JSONException | IllegalArgumentException error) {
   toast(error.getMessage());
  }
 }

 private void exportDrawing(TemaPosition position, TemaJoinery.Order order, TemaJoinery.Plan plan) {
  if (series.pvc != null && series.pvc != PvcCutPlan.Rules.OUTLINE) {
   try {
    PvcCutPlan.calculate(series.pvc, order);
   } catch (IllegalArgumentException error) {
    toast(error.getMessage() + " PDF yerleşim çizimi olarak hazırlanacak.");
   }
  }
  int stock = ShopDimensions.tenths(stockText, "Stok boyu");
  int kerf = ShopDimensions.tenths(kerfText, "Testere payı");
  app.previewTemaPdf(position.name, series, order, plan, leftHinges(), stock, kerf);
 }

 private int[] glassDeductions(TemaLayout.Section sash, TemaLayout.Section skirt) {
  boolean aldoks = series == TemaCatalog.Series.ALDOKS;
  return TemaJoinery.glassDeductions(sash, skirt, TemaJoinery.Corner.values()[sashCorner], aldoks, aldoks);
 }

 private String glassSize(TemaLayout.Opening bay, TemaLayout.Section sash, TemaLayout.Section skirt) {
  int[] deductions = glassDeductions(sash, skirt);
  int width = bay.width() - deductions[0], height = bay.height() - deductions[1];
  return width > 0 && height > 0 ? TemaBayDimensions.size(width, height) : null;
 }

 private void showGlassMeasurements(TemaLayout layout, java.util.function.IntFunction<TemaLayout.Section> sash,
                                    java.util.function.IntFunction<TemaLayout.Section> skirt, Set<Integer> empty) {
  ScrollView scroll = new ScrollView(app);
  LinearLayout list = new LinearLayout(app);
  list.setOrientation(LinearLayout.VERTICAL);
  list.setPadding(app.dp(16), app.dp(8), app.dp(16), app.dp(8));
  scroll.addView(list);
  for (int i = 0; i < layout.bays.size(); i++) {
   if (empty.contains(i + 1)) continue;
   String size = glassSize(layout.bays.get(i), sash.apply(i + 1), skirt.apply(i + 1));
   app.planLabel(list, "Bölme " + (i + 1) + " · " + (size == null ? "Cam açıklığı yetersiz" : size), 14, 0xff1b4154);
  }
  if (list.getChildCount() == 0) app.planLabel(list, "Cam kesilecek bölme yok.", 14, 0xff1b4154);
  new AlertDialog.Builder(app).setTitle("Cam kesim ölçüleri · En × Boy")
   .setView(scroll).setPositiveButton("Kapat", null).show();
 }

 private void configureBeads(TemaJoinery.Order order) {
  if (series.beads.length == 0) return;
  TemaCatalog.Profile fixed = series.beads[profileIndices[3]], sash = series.beads[profileIndices[4]];
  TemaJoinery.Corner beadCorner = TemaJoinery.Corner.HORIZONTAL_FULL;
  order.fixedBead = new TemaJoinery.Bead(fixed.code, fixed.face, 0, beadCorner);
  order.sashBead = new TemaJoinery.Bead(sash.code, sash.face, 0, beadCorner);
 }

 private static boolean hasOutlineSlope(Map<String,Integer> profiles) {
  return profiles.getOrDefault(TemaAngledLayout.TOP, 0) != 0 || profiles.getOrDefault(TemaAngledLayout.BOTTOM, 0) != 0
   || TemaMiterGeometry.active(profiles);
 }

 private TemaJoinery.Plan angledEditorPlan(TemaLayout layout, Map<String,Integer> profiles,
                      Set<Integer> openings, Set<Integer> empty,
                      java.util.function.IntFunction<TemaLayout.Section> sash,
                      java.util.function.IntFunction<TemaLayout.Section> skirt) {
  return TemaJoinery.calculate(angledEditorOrder(layout, profiles, openings, empty, sash, skirt));
 }

 private TemaJoinery.Order angledEditorOrder(TemaLayout layout, Map<String,Integer> profiles,
                      Set<Integer> openings, Set<Integer> empty,
                      java.util.function.IntFunction<TemaLayout.Section> sash,
                      java.util.function.IntFunction<TemaLayout.Section> skirt) {
  TemaJoinery.Order order = new TemaJoinery.Order();
  order.layout = layout;
  order.width = layout.width;
  order.height = layout.height;
  order.frameFace = layout.frame.top.face;
  order.sashFace = series.sashes[0].face;
  order.quantity = 1;
  order.topSlope = profiles.getOrDefault(TemaAngledLayout.TOP, 0);
  order.bottomSlope = profiles.getOrDefault(TemaAngledLayout.BOTTOM, 0);
  order.continuous = TemaJoinery.Continuous.values()[continuous];
  order.aldoksBeads = series == TemaCatalog.Series.ALDOKS;
  order.aldoksDrawing = order.aldoksBeads;
  order.sashCorner = TemaJoinery.Corner.values()[sashCorner];
  order.openingSashes = openings;
  order.emptyCells = empty;
  Map<Integer,TemaLayout.Section> sashes = new LinkedHashMap<>(), skirts = new LinkedHashMap<>();
  for (int number : openings) {
   TemaLayout.Section selected = sash.apply(number), bottom = skirt.apply(number);
   if (selected != null) sashes.put(number, selected);
   if (bottom != null) skirts.put(number, bottom);
  }
  order.sashProfiles = sashes;
  order.skirtProfiles = skirts;
  order.recordAngles = profiles;
  configureBeads(order);
  return order;
 }

 private void showAngledMeasurements(TemaAngledLayout angled, boolean glass) {
  LinearLayout list = new LinearLayout(app);
  list.setOrientation(LinearLayout.VERTICAL);
  list.setPadding(app.dp(16), app.dp(8), app.dp(16), app.dp(8));
  if (glass) {
   for (TemaAngledLayout.Glass pane : angled.glass)
    showMeasuredShape(list, pane.number + ". bölme · Cam", pane.outline, 0xff1b4154);
  } else {
   for (int i = 0; i < angled.openings.size(); i++)
    showMeasuredShape(list, (i + 1) + ". bölme", angled.openings.get(i), 0xff1b4154);
  }
  new AlertDialog.Builder(app).setTitle(glass ? "Açılı cam ölçüleri" : "Net açıklıklar")
   .setView(scrollCutEditor(list)).setPositiveButton("Kapat", null).show();
 }

 private void showBayMeasurements(TemaLayout layout, Set<Integer> openings, Set<Integer> empty) {
  ScrollView scroll = new ScrollView(app);
  LinearLayout list = new LinearLayout(app);
  list.setOrientation(LinearLayout.VERTICAL);
  list.setPadding(app.dp(16), app.dp(8), app.dp(16), app.dp(8));
  scroll.addView(list);
  listBayMeasurements(list, layout, openings, empty, 0xff1b4154);
  new AlertDialog.Builder(app).setTitle("Bölme iç ölçüleri · En × Boy").setView(scroll).setPositiveButton("Kapat", null).show();
 }

 private void listBayMeasurements(LinearLayout list, TemaLayout layout, Set<Integer> openings, Set<Integer> empty, int color) {
  app.planLabel(list, "Dış ölçü ve pay kontrolü", 15, color);
  app.planLabel(list, "Turuncu: profil payı   ·   Mavi: net açıklık", 13, color);
  for (List<Integer> chain : layout.widthChains) showAllowance(list, layout, chain, false, color);
  for (List<Integer> chain : layout.heightChains) showAllowance(list, layout, chain, true, color);
  for (int i = 0; i < layout.bays.size(); i++) {
   int number = i + 1;
   TemaLayout.Opening bay = layout.bays.get(i);
   String kind = TemaBayDimensions.kind(bay, openings.contains(number), empty.contains(number));
   app.planLabel(list, TemaBayDimensions.caption(number, kind) + "  ·  "
    + TemaBayDimensions.size(bay.width(), bay.height()), 14, color);
  }
 }

 private void showAllowance(LinearLayout list, TemaLayout layout, List<Integer> chain, boolean vertical, int color) {
  View diagram = new View(app) {
   private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
   @Override protected void onDraw(android.graphics.Canvas canvas) {
    TemaElevation.allowanceChain(canvas, paint, chain, app.dp(4), app.dp(2),
     getWidth() - app.dp(8), app.dp(14));
   }
  };
  list.addView(diagram, new LinearLayout.LayoutParams(-1, app.dp(19)));
  app.planLabel(list, layout.allowanceBreakdown(chain, vertical), 14, color);
 }

 private void showPlan(TemaPosition position, TemaJoinery.Order order, TemaJoinery.Plan plan) {
  app.page(position.name + " · " + series.label + " imalat föyü");
  app.pageBack = this::open;
  LinearLayout drawingCard = section("Doğrama görünüşü");
  app.lightPanel(drawingCard);
  Set<Integer> leftHinges = leftHinges();
  drawingCard.addView(new TemaDiagramView(app, order, plan, series, leftHinges),
   new LinearLayout.LayoutParams(-1, app.dp(344)));
  if (plan.angled == null) for (int row = 0; row < 2; row++) {
   for (int col = 0; col < 2; col++) {
    boolean top = row == 0, left = col == 0;
    if (!TemaJoinery.hasFrameCorner(plan.layout, top, left)) continue;
    TemaJoinery.CornerFit fit = TemaJoinery.frameFit(plan.layout, order.corner, top, left);
    if (fit.edited) app.planLabel(drawingCard, fit.message(top, left), 14, fit.fits ? 0xff80ef9a : 0xffff9696);
   }
  }
  if (plan.angled == null) app.planLabel(drawingCard, "Profil payları en ve boy boyunca aşağıdaki ölçü zincirlerinde gösterilir.", 13, 0xffc9dbe3);
  Button expand = new Button(app);
  expand.setText("Çizimi büyüt");
  WorkshopActions.style(app, expand, WorkshopActions.Tone.EDIT);
  InterfaceMotion.buttonFeedback(expand);
  drawingCard.addView(expand, new LinearLayout.LayoutParams(-1, app.dp(48)));
  expand.setOnClickListener(view -> showDetailedDrawing(order, plan, leftHinges));
  chooseButton(drawingCard, "Çizimi PDF al", () -> exportDrawing(position, order, plan));
  app.planLabel(drawingCard, ShopDimensions.roundedMm(order.width) + " × " + ShopDimensions.roundedMm(order.height) + " mm  ·  " + order.quantity + " doğrama", 15, 0xffecf5f7);
  int open = order.openingSashes.size();
  int verticalRecords = 0;
  for (TemaLayout.Record record : plan.layout.records) if (record.vertical) verticalRecords++;
  int paneCount = plan.angled == null ? plan.panes.size() : plan.angled.glass.size();
  app.planLabel(drawingCard, (paneCount - open) + " sabit  ·  " + open + " açılır  ·  "
   + verticalRecords + " dikey, " + (plan.layout.records.size() - verticalRecords) + " yatay kayıt", 14, 0xffa7e9e3);
  if (plan.angled == null) {
   listBayMeasurements(section("Bölme iç ölçüleri · En × Boy"), plan.layout,
    order.openingSashes, order.emptyCells, 0xffecf5f7);
  } else {
   LinearLayout openings = section("Net açıklıklar");
   for (int i = 0; i < plan.angled.openings.size(); i++)
    showMeasuredShape(openings, (i + 1) + ". bölme", plan.angled.openings.get(i));
  }
  addOptimizationLink(section("Birleşik stok planı"), position);
  LinearLayout profiles = section("Profil ve orta kayıt kesimleri");
  showCuts(profiles, plan);
  app.planLabel(profiles, "Kasa köşesi " + plan.frameCorners + " · Kayıt bağlantı ucu "
   + plan.mullionEnds + " · Kanat köşesi " + open * order.quantity * 4, 14, 0xffa7e9e3);
  LinearLayout panes = section("Cam kesim ölçüleri");

  for (TemaJoinery.Pane pane : plan.panes) {
   app.planLabel(panes, "Bölme " + pane.number + (pane.sash != null ? " · Kanat" : " · Sabit") + "  ·  "
    + ShopDimensions.roundedMm(pane.width) + " × " + ShopDimensions.roundedMm(pane.height) + " mm  ·  " + order.quantity + " adet", 15, Color.WHITE);
  }
  if (plan.angled != null) for (TemaAngledLayout.Glass glass : plan.angled.glass)
   showMeasuredShape(panes, glass.number + ". bölme · " + order.quantity + " adet cam", glass.outline);
  app.planLabel(panes, "Toplam " + ShopDimensions.squareMeters(plan.glassArea)
   + " m² · " + paneCount * order.quantity + " cam", 17, 0xffa7ffdd);
  app.button("Çizimi düzenle", () -> { open(); editPosition(position, null); });
  app.button("Pozlara dön", this::open);
  app.button("Ana menü", app::home);
 }

 private void showMeasuredShape(LinearLayout panel, String name, TemaAngledLayout.Quad quad) {
  showMeasuredShape(panel, name, quad, Color.WHITE);
 }

 private void showMeasuredShape(LinearLayout panel, String name, TemaAngledLayout.Quad quad, int color) {
  app.planLabel(panel, name, 15, color);
  View view = new View(app) {
   private final TemaAngledDiagram diagram = new TemaAngledDiagram();
   @Override protected void onDraw(android.graphics.Canvas canvas) {
    diagram.measured(canvas, quad, 0, 0, getWidth(), getHeight());
   }
  };
  panel.addView(view, new LinearLayout.LayoutParams(-1, app.dp(200)));
  app.planLabel(panel, "A–C " + TemaAngledDiagram.millimetres(quad.diagonal(0))
   + " · B–D " + TemaAngledDiagram.millimetres(quad.diagonal(1)), 14, color);
 }

 private void showDetailedDrawing(TemaJoinery.Order order, TemaJoinery.Plan plan, Set<Integer> leftHinges) {
  TemaDiagramRenderer renderer = new TemaDiagramRenderer(order, plan, series, leftHinges,
   app.getResources().getDisplayMetrics().density, false);
  TemaDrawingViewport viewport = new TemaDrawingViewport(app) {
   @Override protected void drawBoard(android.graphics.Canvas canvas) {
    renderer.draw(canvas, getWidth(), getHeight());
   }
   @Override protected void tap(float x, float y) { }
  };
  viewport.setContentDescription("İmalat çizimi. İki parmakla yakınlaştırın veya yakınlaştırma düğmelerini kullanın.");
  LinearLayout content = new LinearLayout(app);
  content.setOrientation(LinearLayout.VERTICAL);
  LinearLayout controls = horizontal(content);
  chooseButton(column(controls), "Uzaklaştır", () -> viewport.zoomBy(1 / 1.4f));
  chooseButton(column(controls), "Sığdır", viewport::fit);
  chooseButton(column(controls), "Yakınlaştır", () -> viewport.zoomBy(1.4f));
  if (plan.angled != null) content.addView(angledLayerPicker(index -> {
   renderer.angledLayer = index;
   viewport.invalidate();
  }));
  int screenHeight = app.getResources().getDisplayMetrics().heightPixels;
  content.addView(viewport, new LinearLayout.LayoutParams(-1, screenHeight / 2));
  viewport.zoomBy(1.6f);
  new AlertDialog.Builder(app).setTitle("İmalat çizimi · mm").setView(content)
   .setPositiveButton("Kapat", null).show();
 }

 private void showCuts(LinearLayout parent, TemaJoinery.Plan plan) {
  int index = 0;
  for (Map.Entry<String, List<TemaJoinery.Cut>> group : plan.cutsByProfile().entrySet()) {
   LinearLayout card = app.planCard(parent, 0xff172b3c, 0xff224655, series.accent);
   TemaCatalog.Profile item = series.find(group.getKey());
   android.graphics.Bitmap bitmap = item == null || item.image == 0 ? null : BitmapFactory.decodeResource(app.getResources(), item.image);
   app.profileHeading(card, series.displayOf(group.getKey()), bitmap);
   for (TemaJoinery.Cut cut : group.getValue()) {
    String angle = cut.endAngles() + (cut.firstDegrees == 90 && cut.lastDegrees == 90 ? " · Düz"
     : plan.angled == null ? " · Uzun kenar boyu" : " · Gerekli stok boyu");
    String edges = cut.outerLength < 0 ? "" : "\nDış kenar " + ShopDimensions.mm(cut.outerLength)
     + " mm · İç kenar " + ShopDimensions.mm(cut.innerLength) + " mm";
    String length = cut.developed ? ShopDimensions.mm(cut.length) : ShopDimensions.roundedMm(cut.length);
    app.planLabel(card, cut.role + "\n" + length + " mm × " + cut.quantity
     + " adet  ·  " + angle + edges, 15, Color.WHITE);
    for (Map.Entry<String,Integer> part : cut.locations.entrySet()) {
     app.planLabel(card, cut.instructions(part.getKey()) + " · " + part.getValue() + " adet", 14, 0xffc9e8f1);
    }
   }
   app.reveal(card, Math.min(160, index++ * 35));
  }
 }

 private void openOptimization(TemaPosition recent) {
  if(MainActivity.joineryManufacturingFamily(series)!=null){reviewTrackedJoinery(recent);return;}
  try {
   showOptimization(optimize(), recent);
  } catch (IllegalArgumentException error) {
   if (recent != null) openPositionSheet(recent);
   else toast(error.getMessage());
  }
 }

 private void reviewTrackedJoinery(TemaPosition recent) {
  app.page(series.displayTitle()+" · İmalat ve kesim hazırlığı");
  app.pageBack=this::open;
  Map<String,List<TemaCutBatch.Line>> ready=readyCuts();
  if(ready.isEmpty()){app.note("Önce çizimi kontrol edin ve kesim listesini oluşturun.");app.button("Pozlara dön",this::open);return;}
  LinearLayout settings=section("Kesim ayarları");
  EditText stock=app.input(settings,"Stok boyu (mm)",stockText);stock.setInputType(DECIMAL);
  EditText kerf=app.input(settings,"Testere payı (mm)",kerfText);kerf.setInputType(DECIMAL);
  EditText folder=app.input(settings,"İmalat / müşteri adı",recent==null?"":recent.name);
  Map<TemaPosition,CheckBox> selections=new LinkedHashMap<>();
  Map<TemaPosition,EditText> colors=new LinkedHashMap<>();
  for(TemaPosition position:positions){
   if(!ready.containsKey(position.name))continue;
   LinearLayout card=section(position.name);
   CheckBox select=new CheckBox(app);select.setText("Bu pozu kesim planına ekle");select.setTextColor(Color.WHITE);
   select.setChecked(recent==position);card.addView(select);selections.put(position,select);
   EditText color=app.input(card,"Profil rengi / RAL",position.color);colors.put(position,color);
   if(!position.source.isEmpty())app.planLabel(card,position.source,13,0xffc9dbe3);
   for(TemaCutBatch.Line line:ready.get(position.name)){
    if(line.quantity==0&&line.length==0)continue;
    app.planLabel(card,line.key+" · "+line.label+" · "+mm(line.length)+" mm × "+line.quantity+" adet "+line.ends,14,Color.WHITE);
   }
  }
  CheckBox confirmed=new CheckBox(app);confirmed.setTextColor(Color.WHITE);
  confirmed.setText("Çizimi, kasa ve bölme ölçülerini, profil seçimini, rengi, adetleri ve kesim açılarını kontrol ettim.");
  app.body.addView(confirmed);
  app.button("Stoğu kontrol et ve optimize et",()->{
   try{
    if(!confirmed.isChecked())throw new IllegalArgumentException("Önce kesim listesini çizimle karşılaştırıp onaylayın.");
    int stockMm=JoineryStockCuts.exactMm(ShopDimensions.tenths(stock.getText().toString(),"Stok boyu"));
    int kerfMm=JoineryStockCuts.exactMm(ShopDimensions.tenths(kerf.getText().toString(),"Testere payı"));
    Map<String,List<TemaCutBatch.Line>> selected=new LinkedHashMap<>();
    Map<String,String> chosenColors=new LinkedHashMap<>();
    List<String> docs=new ArrayList<>();
    for(Map.Entry<TemaPosition,CheckBox> item:selections.entrySet()){
     TemaPosition p=item.getKey();if(!item.getValue().isChecked())continue;
     selected.put(p.name,ready.get(p.name));chosenColors.put(p.name,colors.get(p).getText().toString().trim());docs.add(p.photoPreview);
    }
    List<JoineryStockCuts.Group> groups=JoineryStockCuts.group(selected,chosenColors,stockMm,kerfMm);
    String[] identity=series.displayTitle().split(" · ",2);
    List<MainActivity.ProfileCutPlan> plans=new ArrayList<>();
    for(JoineryStockCuts.Group group:groups){
     TemaCatalog.Profile known=series.find(group.key);
     String code=known!=null?known.code:group.key.startsWith("NAME:")?"@UNKNOWN":group.key;
     Bitmap icon=known==null||known.image==0?null:BitmapFactory.decodeResource(app.getResources(),known.image);
     MainActivity.ProfileCutPlan plan=new MainActivity.ProfileCutPlan(code,series.displayTitle()+" · "+group.label+" · Renk "+group.color,stockMm,icon);
     plan.stockBrand=identity[0];plan.stockSystem=identity.length>1?identity[1]:series.displayTitle();plan.stockName=known==null?group.label:known.name;plan.stockColor=group.color;
     for(TemaCutBatch.Piece piece:group.pieces){plan.pieces.add(piece.length);plan.details.add(piece);}
     plans.add(plan);
    }
    for(TemaPosition p:selections.keySet())if(selections.get(p).isChecked())p.color=chosenColors.get(p.name);
    savePositions();
    stockText=stock.getText().toString();kerfText=kerf.getText().toString();
    preferences.edit().putString(batchKey("stock"),stockText).putString(batchKey("kerf"),kerfText).apply();
    String title=folder.getText().toString().trim();
    app.showJoineryTrackedOptimization(plans,kerfMm,series.displayTitle()+" · İmalat kesimi",()->reviewTrackedJoinery(recent),title,ArchiveDocuments.bounded(docs));
   }catch(IllegalArgumentException error){toast(error.getMessage());}
  });
  app.button("Pozlara dön",this::open);
 }

 private void showOptimization(TemaCutBatch.Result result, TemaPosition recent) {
  int stock = ShopDimensions.tenths(stockText, "Stok boyu");
  int kerf = ShopDimensions.tenths(kerfText, "Testere payı");
  Map<String, List<TemaCutBatch.Line>> cuts = readyCuts();
  String name = recent == null ? "" : recent.name;
  OperationHistory entry = app.saveNamedHistory(null, "Doğrama optimizasyonu", name, batchSnapshot(cuts, stock, kerf));
  renderOptimization(result, recent, stock, kerf, cuts.keySet(), this::open, entry);
 }

 private Bundle batchSnapshot(Map<String, List<TemaCutBatch.Line>> cuts, int stock, int kerf) {
  Bundle data = new Bundle();
  data.putString("series", series.name());
  data.putInt("stock", stock);
  data.putInt("kerf", kerf);
  ArrayList<Bundle> batches = new ArrayList<>();
  for (Map.Entry<String, List<TemaCutBatch.Line>> group : cuts.entrySet()) {
   Bundle batch = new Bundle();
   batch.putString("name", group.getKey());
   List<TemaCutBatch.Line> lines = group.getValue();
   String[] keys = new String[lines.size()], labels = new String[lines.size()], ends = new String[lines.size()];
   int[] lengths = new int[lines.size()], quantities = new int[lines.size()];
   for (int i = 0; i < lines.size(); i++) {
    TemaCutBatch.Line line = lines.get(i);
    keys[i] = line.key;
    labels[i] = line.label;
    ends[i] = line.ends;
    lengths[i] = line.length;
    quantities[i] = line.quantity;
   }
   batch.putStringArray("keys", keys);
   batch.putStringArray("labels", labels);
   batch.putStringArray("ends", ends);
   batch.putIntArray("lengths", lengths);
   batch.putIntArray("quantities", quantities);
   batches.add(batch);
  }
  data.putParcelableArrayList("batches", batches);
  return data;
 }

 void restoreOptimizationHistory(Bundle data, Runnable back) {
  Map<String, List<TemaCutBatch.Line>> cuts = new LinkedHashMap<>();
  List<Bundle> batches = data.getParcelableArrayList("batches");
  for (Bundle batch : batches) {
   String[] keys = batch.getStringArray("keys"), labels = batch.getStringArray("labels"), ends = batch.getStringArray("ends");
   int[] lengths = batch.getIntArray("lengths"), quantities = batch.getIntArray("quantities");
   List<TemaCutBatch.Line> rows = new ArrayList<>();
   for (int i = 0; i < keys.length; i++)
    rows.add(new TemaCutBatch.Line(keys[i], labels[i], lengths[i], quantities[i], ends[i]));
   cuts.put(batch.getString("name"), rows);
  }
  int stock = data.getInt("stock"), kerf = data.getInt("kerf");
  renderOptimization(TemaCutBatch.pack(cuts, stock, kerf), null, stock, kerf, cuts.keySet(), back, null);
 }

 private void renderOptimization(TemaCutBatch.Result result, TemaPosition recent, int stock, int kerf,
                                 Set<String> positions, Runnable back, OperationHistory entry) {
  app.page("Tema " + series.label + " · Birleşik stok planı");
  app.pageBack = back;
  app.note(android.text.TextUtils.join(" · ", positions));
  app.planSummary(stock, kerf, result.barCount, result.pieceCount, result.net, result.remaining, ShopDimensions.PER_MM);
  if (recent != null) app.button(recent.name + " imalat föyünü aç", () -> openPositionSheet(recent));
  if (entry != null) {
   EditText folder = app.input("Klasör adı (isteğe bağlı)", entry.folder);
   folder.setSingleLine(true);
   app.button("Klasör adını kaydet", () -> {
    app.renameSavedOperation(entry, folder.getText().toString());
    toast("Klasör adı kaydedildi.");
   });
  }
  int animated = 0;
  for (TemaCutBatch.Profile profile : result.profiles.values()) {
   LinearLayout group = section(cutTitle(profile.key, profile.label));
   app.planLabel(group, profile.bars.size() + " boy × " + ShopDimensions.roundedMm(stock) + " mm", 15, Color.WHITE);
   TemaCatalog.Profile item = series.find(profile.key);
   if (item != null) app.profileHeading(group, item.dimensions(),
    item.image == 0 ? null : BitmapFactory.decodeResource(app.getResources(), item.image));
   int number = 0;
   for (TemaCutBatch.Bar bar : profile.bars) {
    app.planBar(group, ++number, bar.layout.pieces, bar.layout.stock, kerf, bar.layout.remaining(),
     animated++ < 12, ShopDimensions.PER_MM, bar.pieces);
   }
  }
  app.button(entry == null ? "Klasöre dön" : "Pozlara ve stok ayarlarına dön", back);
  app.button("Ana menü", app::home);
 }

 private void editMiterGeometry(java.util.function.Supplier<TemaJoinery.Order> source,
                       Map<String,Integer> profiles, Runnable checkpoint, Runnable persist, Runnable redraw, Runnable squareEditor) {
  TemaJoinery.Order order;
  try { order = source.get(); }
  catch (IllegalArgumentException error) { toast(error.getMessage()); return; }
  LinearLayout content = new LinearLayout(app);
  content.setOrientation(LinearLayout.VERTICAL);
  TextView result = new TextView(app);
  result.setPadding(app.dp(14), app.dp(4), app.dp(14), app.dp(4));
  TemaAngledLayout[] previewShape = new TemaAngledLayout[1];
  boolean[] canApply = {false};
  boolean[][] status = new boolean[1][];
  Map<String,Integer> proposal = new LinkedHashMap<>(profiles);
  int[] layer = {0}, selectedCorner = {0};
  View drawing = new View(app) {
   private final TemaAngledDiagram diagram = new TemaAngledDiagram();
   @Override protected void onDraw(android.graphics.Canvas canvas) {
    diagram.selectedCorner = selectedCorner[0];
    if (previewShape[0] != null) diagram.structure(canvas, previewShape[0], 0, 0, getWidth(), getHeight(), false, status[0], layer[0]);
   }
  };
  content.addView(drawing, new LinearLayout.LayoutParams(-1, 0, .43f));
  content.addView(result);
  content.addView(angledLayerPicker(index -> {
   layer[0] = index;
   drawing.invalidate();
  }));
  LinearLayout entries = new LinearLayout(app);
  entries.setOrientation(LinearLayout.VERTICAL);
  entries.setPadding(app.dp(14), 0, app.dp(14), app.dp(8));
  TextView guide = new TextView(app);
   guide.setText("Önce çizimdeki harfe göre köşeyi seç. Her köşede iki uç vardır: yatay profil (üst/alt) ve dikey profil (sol/sağ). Açı, testerenin profil ucuna göre kesim açısıdır: 90° = düz, 45° = gönye. Boş bırakırsan karşı uçtan otomatik hesaplanır; kırmızı köşe birleşmiyor demektir.");
  entries.addView(guide);
  EditText[][] fields = new EditText[4][2];
  TextView[] notes = new TextView[4];
  LinearLayout[] cornerFields = new LinearLayout[4];
  Button[] pick = new Button[4];
  LinearLayout topRow = horizontal(entries), bottomRow = horizontal(entries);
  int[] buttonOrder = {0, 1, 3, 2};
  for (int index : buttonOrder) {
   LinearLayout row = index < 2 ? topRow : bottomRow;
   pick[index] = new Button(app);
   pick[index].setAllCaps(false);
   pick[index].setText((char) ('A' + index) + " · " + TemaMiterGeometry.NAMES[index]);
   row.addView(pick[index], new LinearLayout.LayoutParams(0, -2, 1));
  }
  for (int corner = 0; corner < 4; corner++) {
   boolean top = corner < 2, left = corner == 0 || corner == 3;
   LinearLayout block = new LinearLayout(app);
   block.setOrientation(LinearLayout.VERTICAL);
   cornerFields[corner] = block;
   entries.addView(block);
   LinearLayout row = horizontal(block);
   for (int edge = 0; edge < 2; edge++) {
    int current = profiles.getOrDefault(TemaMiterGeometry.key(corner, edge), 0);
    if (!hasOutlineSlope(profiles) && current == 0) {
     String prior = edge == 0 ? frameAngleKey(top ? 0 : 1, left ? 0 : 1)
      : frameAngleKey(left ? 2 : 3, top ? 0 : 1);
     int legacy = profiles.getOrDefault(prior, 0);
     if (legacy > 0 && legacy < 90) current = legacy * 10;
    }
    LinearLayout field = column(row);
    String endLabel = edge == 0
     ? (top ? "Üst profil · " : "Alt profil · ") + (left ? "sol uç" : "sağ uç")
     : (left ? "Sol profil · " : "Sağ profil · ") + (top ? "üst uç" : "alt uç");
    fields[corner][edge] = app.input(field, endLabel + " · derece (boş = otomatik)",
     current == 0 ? "" : ShopDimensions.mm(current));
    fields[corner][edge].setInputType(DECIMAL);
   }
   notes[corner] = new TextView(app);
   notes[corner].setTextSize(13);
   block.addView(notes[corner]);
   final int cornerIndex = corner;
   LinearLayout quick = horizontal(block);
   Button square = new Button(app);
   square.setAllCaps(false);
   square.setText("İki ucu 90° düz yap");
   square.setOnClickListener(v -> {
    fields[cornerIndex][0].setText("90");
    fields[cornerIndex][1].setText("90");
   });
   quick.addView(square, new LinearLayout.LayoutParams(0, -2, 1));
   Button automatic = new Button(app);
   automatic.setAllCaps(false);
   automatic.setText("Otomatik hesapla");
   automatic.setOnClickListener(v -> {
    fields[cornerIndex][0].setText("");
    fields[cornerIndex][1].setText("");
   });
   quick.addView(automatic, new LinearLayout.LayoutParams(0, -2, 1));
  }
  java.util.function.IntConsumer selectCorner = index -> {
   selectedCorner[0] = index;
   for (int i = 0; i < pick.length; i++) {
    cornerFields[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
    pick[i].setSelected(i == index);
    pick[i].setTextColor(i == index ? 0xff1a4db3 : 0xff344552);
   }
   drawing.invalidate();
  };
  for (int i = 0; i < pick.length; i++) {
   final int index = i;
   pick[i].setOnClickListener(v -> selectCorner.accept(index));
  }
  selectCorner.accept(0);
  content.addView(scrollCutEditor(entries), new LinearLayout.LayoutParams(-1, 0, .57f));
  Runnable refresh = () -> {
   proposal.keySet().removeIf(key -> key.startsWith(TemaMiterGeometry.PREFIX));
   boolean[] badInput = new boolean[4];
   for (int corner = 0; corner < 4; corner++) {
    for (int edge = 0; edge < 2; edge++) {
     String input = fields[corner][edge].getText().toString().trim();
     if (input.isEmpty()) continue;
     try {
      int value = ShopDimensions.tenths(input, "Kesim açısı");
      if (value <= 0 || value >= 1800) throw new IllegalArgumentException();
      proposal.put(TemaMiterGeometry.key(corner, edge), value);
     } catch (IllegalArgumentException error) { badInput[corner] = true; }
    }
   }
   TemaMiterGeometry.Result fit = TemaMiterGeometry.solve(order.layout, proposal, order.continuous);
   previewShape[0] = fit.shape;
   status[0] = fit.green.clone();
   boolean valid = fit.error == null;
   for (int corner = 0; corner < 4; corner++) {
    if (badInput[corner]) status[0][corner] = false;
    valid &= status[0][corner];
    notes[corner].setText(badInput[corner] ? "0° ile 180° arasında, en çok bir ondalık basamak girin." : fit.notes[corner]);

   }
   String error = fit.error;
   if (previewShape[0] != null) {
    try {
     previewShape[0].makeCuts(order, new TemaJoinery.Plan(java.util.Collections.emptyList(),
      java.util.Collections.emptyList(), order.layout));
    } catch (IllegalArgumentException failure) {
     error = failure.getMessage();
     valid = false;
     java.util.Arrays.fill(status[0], false);
    }
   } else {
    try { previewShape[0] = new TemaAngledLayout(order.layout, order.topSlope, order.bottomSlope, order.continuous); }
    catch (IllegalArgumentException ignored) { }
   }
   for (int corner = 0; corner < 4; corner++) {
    notes[corner].setTextColor(status[0][corner] ? TemaElevation.VALID_CUT : TemaElevation.INVALID_CUT);
    pick[corner].setAlpha(status[0][corner] ? 1f : .85f);
    pick[corner].setContentDescription(TemaMiterGeometry.NAMES[corner] + (status[0][corner] ? " · Uygun" : " · Uyuşmuyor"));
    pick[corner].setBackgroundTintList(android.content.res.ColorStateList.valueOf(status[0][corner] ? 0xff235345 : 0xff65383e));
   }
   result.setText(error != null ? error : (valid ? "Birleşimler uygun" : "Kırmızı köşeleri düzeltin")
    + " · Üst " + slopeLabel(fit.top) + " · Alt " + slopeLabel(fit.bottom));
   result.setTextColor(valid ? TemaElevation.VALID_CUT : TemaElevation.INVALID_CUT);
   canApply[0] = valid;
   drawing.invalidate();
  };
  for (EditText[] corner : fields) for (EditText field : corner) field.addTextChangedListener(watcher(refresh));
  AlertDialog.Builder builder = new AlertDialog.Builder(app).setTitle("Kasa açı geometrisi").setView(content)
   .setNegativeButton("Vazgeç", null).setPositiveButton("Uygula", null);
  if (squareEditor != null) builder.setNeutralButton("Dikdörtgen uç", (dialog, which) -> squareEditor.run());
  AlertDialog dialog = builder.create();
  dialog.setOnShowListener(ignored -> {
   dialog.getWindow().setLayout(-1, -1);
   dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
    | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
    if (!canApply[0]) {
     toast("Kesim listesi için önce kırmızı köşeleri düzeltin.");
     return;
    }
    checkpoint.run();
    profiles.clear();
    profiles.putAll(proposal);
    persist.run();
    redraw.run();
    dialog.dismiss();
   });
  });
  refresh.run();
  dialog.show();
 }

 private android.widget.Spinner angledLayerPicker(java.util.function.IntConsumer select) {
  android.widget.Spinner picker = new android.widget.Spinner(app);
  android.widget.ArrayAdapter<String> choices = new android.widget.ArrayAdapter<>(app, android.R.layout.simple_spinner_item,
   new String[]{"Doğrama görünüşü", "Kayıt uç açıları", "Kanat uç açıları", "Çıta uç açıları", "Net açıklık ölçüleri", "Kasa uç açıları"});
  choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
  picker.setAdapter(choices);
  picker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
   @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int index, long id) {
    select.accept(index);
   }
   @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
  });
  return picker;
 }

 private static String slopeLabel(double tenths) {
  return Math.abs(tenths) < .001 ? "Düz" : (tenths > 0 ? "sağa alçalan " : "sola alçalan ")
   + TemaJoinery.degree(Math.abs(tenths / 10));
 }

 private void editOutlineSlope(java.util.function.Supplier<TemaLayout> geometry, Map<String,Integer> profiles,
                               Runnable checkpoint, Runnable persist, Runnable redraw) {
  LinearLayout content = new LinearLayout(app);
  content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(app.dp(20), app.dp(8), app.dp(20), app.dp(8));
  TextView help = new TextView(app);
  help.setText("Pozitif eğim sağa doğru alçalır. Negatif eğim sağa doğru yükselir. Düz kenar için 0° girin. Kesim ve cam ölçüleri bu dış hattan hesaplanır.");
  content.addView(help);
  String[] keys = {TemaAngledLayout.TOP, TemaAngledLayout.BOTTOM};
  String[] names = {"Üst kenar eğimi (°)", "Alt kenar eğimi (°)"};
  EditText[] fields = new EditText[2];
  for (int i = 0; i < fields.length; i++) {
   fields[i] = app.input(content, names[i], ShopDimensions.mm(profiles.getOrDefault(keys[i], 0)));
   fields[i].setInputType(SIGNED);
  }
  AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Kasa kenar eğimi").setView(content)
   .setNegativeButton("Vazgeç", null).setPositiveButton("Uygula", null).create();
  dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   int[] slopes = new int[2];
   try {
    for (int i = 0; i < fields.length; i++) {
     slopes[i] = ShopDimensions.tenths(fields[i].getText().toString(), names[i]);
     if (slopes[i] <= -900 || slopes[i] >= 900)
      throw new IllegalArgumentException("Eğim −90° ile 90° arasında olmalı.");
    }
    if (slopes[0] != 0 || slopes[1] != 0)
     new TemaAngledLayout(geometry.get(), slopes[0], slopes[1], TemaJoinery.Continuous.values()[continuous]);
   } catch (IllegalArgumentException error) {
    toast(error.getMessage());
    return;
   }
   checkpoint.run();
   profiles.keySet().removeIf(key -> key.startsWith(TemaMiterGeometry.PREFIX));
   for (int i = 0; i < keys.length; i++) {
    if (slopes[i] == 0) profiles.remove(keys[i]); else profiles.put(keys[i], slopes[i]);
   }
   persist.run();
   redraw.run();
   dialog.dismiss();
  }));
  dialog.show();
 }

 private void editRecordCuts(TemaLayout.Member record, Map<String,Integer> profiles,
                             Runnable checkpoint, Runnable persist, Runnable redraw) {
  LinearLayout content = new LinearLayout(app);
  content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(app.dp(20), app.dp(8), app.dp(20), app.dp(8));
  TextView guide = new TextView(app);
  guide.setText("Bu profilin iki ucunu ayrı girin. 90° düz kesimdir; 45° gönye kesimidir. Boş bırakırsanız 90° kullanılır.");
  guide.setTextSize(14);
  guide.setPadding(0, 0, 0, app.dp(8));
  content.addView(guide);
  String[] names = record.vertical ? new String[]{"Üst uç", "Alt uç"} : new String[]{"Sol uç", "Sağ uç"};
  EditText[] angles = new EditText[2];
  for (int i = 0; i < angles.length; i++) {
   TextView label = new TextView(app);
   label.setText(names[i]);
   content.addView(label);
   angles[i] = app.input(content, "Açı (1–179°)", String.valueOf(i == 0 ? record.startAngle : record.endAngle));
   angles[i].setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
   if (i == 1 && record.floorEnd) angles[i].setEnabled(false);
  }
  addCutPreview(content, angles, names, new int[]{90, 90}, null);
  AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Orta kayıt · Kesim açıları").setView(scrollCutEditor(content))
   .setNegativeButton("Vazgeç", null).setPositiveButton("Uygula", null).create();
  dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
    int[] values = new int[angles.length];
    for (int i = 0; i < angles.length; i++) {
     try {
      String input = angles[i].getText().toString().trim();
      values[i] = input.isEmpty() ? 90 : Integer.parseInt(input);
      if (!TemaLayout.isCutAngle(values[i])) throw new NumberFormatException();
     } catch (NumberFormatException error) {
      angles[i].setError("1 ile 179 arasında bir tam derece girin.");
      return;
     }
    }
    checkpoint.run();
    for (int i = 0; i < angles.length; i++) {
     String key = record.angleKey + ":" + i;
     int angle = values[i];
     if (angle != 90) profiles.put(key, angle);
     else profiles.remove(key);
    }
    persist.run();
    redraw.run();
    dialog.dismiss();
   }));
  dialog.show();
 }

 private void editFrameCuts(int side, TemaLayout layout, Map<String,Integer> profiles,
                            Runnable checkpoint, Runnable persist, Runnable redraw) {
  int[] defaults = new int[2];
  for (int end = 0; end < defaults.length; end++) {
   defaults[end] = TemaJoinery.defaultFrameAngle(layout, TemaJoinery.Corner.values()[corner], side, end);
  }
  editProfileCuts("Kasa", side, defaults, end -> frameAngleKey(side, end),
   profiles, checkpoint, persist, redraw, (end, angle) ->
    frameEndColor(layout, TemaJoinery.Corner.values()[corner], side, end, angle));
 }

 private static int squareEndColor(int angle) {
  return angle == 0 || angle == 90 ? TemaElevation.VALID_CUT : TemaElevation.INVALID_CUT;
 }

 private static int frameEndColor(TemaLayout layout, TemaJoinery.Corner setting, int side, int end, int angle) {
  boolean across = side < 2, top = across ? side == 0 : end == 0, left = across ? end == 0 : side == 2;
  if (!TemaJoinery.hasFrameCorner(layout, top, left)) return squareEndColor(angle);
  int mate = layout.frame.explicitAngle(across ? (left ? 2 : 3) : (top ? 0 : 1),
   across ? (top ? 0 : 1) : (left ? 0 : 1));
  TemaJoinery.CornerFit fit = TemaJoinery.frameFit(layout, setting, top, left, across ? angle : mate, across ? mate : angle);
  return fit.fits ? TemaElevation.VALID_CUT : TemaElevation.INVALID_CUT;
 }

 private void editProfileCuts(String profile, int side, int[] defaults, java.util.function.IntFunction<String> keyForEnd,
                              Map<String,Integer> profiles, Runnable checkpoint, Runnable persist, Runnable redraw,
                              java.util.function.IntBinaryOperator endColor) {
  String[] sides = {"Üst profil", "Alt profil", "Sol profil", "Sağ profil"};
  boolean horizontal = side < 2;
  String[] labels = horizontal ? new String[]{"Sol uç", "Sağ uç"} : new String[]{"Üst uç", "Alt uç"};
  LinearLayout content = new LinearLayout(app);
  content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(app.dp(20), app.dp(8), app.dp(20), app.dp(8));
  TextView guide = new TextView(app);
  guide.setText("Soldaki alan profilin başlangıç ucunu, sağdaki alan bitiş ucunu gösterir. 90° düz kesimdir; 45° gönye kesimidir. Boş bırakırsanız otomatik değer kullanılır.");
  guide.setTextSize(14);
  guide.setPadding(0, 0, 0, app.dp(8));
  content.addView(guide);
  EditText[] fields = new EditText[2];
  for (int i = 0; i < fields.length; i++) {
   int saved = profiles.getOrDefault(keyForEnd.apply(i), 0);
   TextView label = new TextView(app);
   label.setText(labels[i]);
   content.addView(label);
   fields[i] = app.input(content, "Açı (°) · Otomatik " + defaults[i] + "°", saved == 0 ? "" : String.valueOf(saved));
   fields[i].setInputType(InputType.TYPE_CLASS_NUMBER);
  }
  addCutPreview(content, fields, labels, defaults, endColor);
  AlertDialog dialog = new AlertDialog.Builder(app).setTitle(profile + " · " + sides[side] + " kesim açıları").setView(scrollCutEditor(content))
   .setNegativeButton("Vazgeç", null).setPositiveButton("Uygula", null).create();
  dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   int[] angles = new int[fields.length];
   for (int i = 0; i < fields.length; i++) {
    String value = fields[i].getText().toString().trim();
    if (value.isEmpty()) continue;
    try {
     angles[i] = Integer.parseInt(value);
     if (!TemaLayout.isCutAngle(angles[i])) throw new NumberFormatException();
    } catch (NumberFormatException error) {
     fields[i].setError("1 ile 179 arasında bir tam derece girin.");
     return;
    }
   }
   checkpoint.run();
   for (int i = 0; i < fields.length; i++) {
    String key = keyForEnd.apply(i);
    if (angles[i] == 0) profiles.remove(key);
    else profiles.put(key, angles[i]);
   }
   persist.run();
   redraw.run();
   dialog.dismiss();
   if (endColor != null && (endColor.applyAsInt(0, angles[0]) == TemaElevation.INVALID_CUT
     || endColor.applyAsInt(1, angles[1]) == TemaElevation.INVALID_CUT)) {
    toast("Kırmızı uçta kesimler birleşime uymuyor. Çizimde iç açıyı ve karşı ucu kontrol edin.");
   }
  }));
  dialog.show();
 }

 private ScrollView scrollCutEditor(LinearLayout content) {
  ScrollView scroll = new ScrollView(app);
  scroll.addView(content);
  return scroll;
 }

 private void addCutPreview(LinearLayout content, EditText[] fields, String[] ends, int[] defaults,
                           java.util.function.IntBinaryOperator endColor) {
  int[] angles = new int[2], colors = new int[2];
  TextView summary = new TextView(app);
  summary.setTextSize(14);
  summary.setPadding(0, app.dp(5), 0, app.dp(7));
  View profile = new View(app) {
   private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
   @Override protected void onDraw(android.graphics.Canvas canvas) {
    if (angles[0] == 0 || angles[1] == 0) return;
    TemaElevation.cutPreview(canvas, paint, getWidth(), getHeight(), app.dp(10), angles[0], angles[1], colors[0], colors[1]);
   }
  };
  profile.setBackgroundColor(0xffeaf3f7);
  profile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  content.addView(profile, new LinearLayout.LayoutParams(-1, app.dp(74)));
  content.addView(summary);
  Runnable refresh = () -> {
   StringBuilder text = new StringBuilder();
   for (int i = 0; i < fields.length; i++) {
    String input = fields[i].getText().toString().trim();
    int angle = defaults[i];
    if (!input.isEmpty()) {
     try { angle = Integer.parseInt(input); }
     catch (NumberFormatException error) { angle = 0; }
    }
    angles[i] = TemaLayout.isCutAngle(angle) ? angle : 0;
    colors[i] = endColor == null ? 0xffa6521c : angles[i] == 0 ? TemaElevation.INVALID_CUT
     : endColor.applyAsInt(i, input.isEmpty() ? 0 : angle);
    if (i > 0) text.append('\n');
    text.append(ends[i]).append(" · İç açı ");
    if (angles[i] == 0) text.append("—");
    else text.append(TemaLayout.insideCutAngle(angles[i])).append('°');
    if (endColor != null && angles[i] != 0) text.append(colors[i] == TemaElevation.VALID_CUT
     ? " · Birleşime uygun" : " · Birleşime uymuyor");
   }
   summary.setText(text);
   profile.invalidate();
  };
  for (EditText field : fields) field.addTextChangedListener(watcher(refresh));
  refresh.run();
 }

 void openDrawingScan() {
  open();
  pickDrawingPhoto();
 }

 static void applyScannedPanels(List<int[]> bays, List<DrawingDimensions.Panel> panels,
   java.util.Set<Integer> openings, java.util.Set<Integer> left, java.util.Set<Integer> empty) {
  java.util.Map<Integer, String> choices = new java.util.HashMap<>();
  for (DrawingDimensions.Panel panel : panels) {
   for (int i = 0; i < bays.size(); i++) {
    int[] bay = bays.get(i);
    if (panel.x <= bay[0] || panel.x >= bay[2] || panel.y <= bay[1] || panel.y >= bay[3]) continue;
    int number = i + 1;
    String previous = choices.get(number);
    choices.put(number, previous == null || previous.equals(panel.kind) ? panel.kind : "");
    break;
   }
  }
  for (java.util.Map.Entry<Integer, String> entry : choices.entrySet()) {
   int cell = entry.getKey();
   String kind = entry.getValue();
   if ("empty".equals(kind)) empty.add(cell);
   else if ("left".equals(kind) || "right".equals(kind)) {
    openings.add(cell);
    if ("left".equals(kind)) left.add(cell);
   }
  }
 }

 void openHandwrittenScan() {
  new AlertDialog.Builder(app).setTitle("El yazısı çiziminden imalat")
   .setItems(new String[]{"Galeriden seç ve yapay zekâ ile tara", "Kamerayla çek ve yapay zekâ ile tara", "PDF veya yerel tarama"}, (dialog,index)->{
    handwrittenCamera=false;
    if(index==0)pickGeminiDrawing();
    else if(index==1){handwrittenCamera=true;takePhoto();}
    else pickDrawingPhoto();
   }).show();
 }

 void pickGeminiDrawing() {
  app.pickGeminiPhoto(uri -> app.scanGeminiDrawingWithPhoto(uri, null, this::reviewGeminiDimensions));
 }

 void importDrawing(DrawingDimensions dimensions, Bitmap photo) {
  open();
  drawing = photo;
  drawingUri = null;
  recognized = dimensions;
  if (photoCard != null && app.body == form) showPhotoCard();
  reviewDrawingImport();
 }

 private void reviewGeminiDimensions(DrawingDimensions result, Bitmap photo) {
  drawing = photo;
  drawingUri = null;
  recognized = result;
  if (photoCard != null && app.body == form) showPhotoCard();
  reviewDrawingImport();
 }

 void openNewDrawing() {
  open();
  newPosition(null);
 }

 private void pickDrawingPhoto() {
  new AlertDialog.Builder(app).setTitle("Çizim tara")
   .setItems(new String[]{"Galeriden seç", "Kamerayla çek", "PDF seç"}, (dialog, index) -> {
    if (index == 1) takePhoto();
    else {
     Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
     picker.addCategory(Intent.CATEGORY_OPENABLE);
     picker.setType(index == 2 ? "application/pdf" : "image/*");
     picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
     app.startActivityForResult(picker, DRAWING_FILE);
    }
   }).show();
 }

 private void showPhotoCard() {
  while (photoCard.getChildCount() > 1) photoCard.removeViewAt(1);
  chooseButton(photoCard, "Çizim fotoğrafı veya PDF ekle", this::pickDrawingPhoto);
  chooseButton(photoCard, "Gemini ile çizim tara", () -> {
   if (drawing == null) pickGeminiDrawing();
   else app.scanGeminiDrawingWithPhoto(null, drawing, this::reviewGeminiDimensions);
  });
  if (drawingReading) {
   app.planLabel(photoCard, "Çizim taranıyor…", 14, series.accent);
   photoCard.addView(new PhotoScanView(app, CutPhotoReader.thumbnail(drawing, 840), null, true),
    new LinearLayout.LayoutParams(-1, app.dp(drawing == null ? 50 : 152)));
   return;
  }
  if (drawing == null) return;
  photoCard.addView(new PhotoScanView(app, CutPhotoReader.thumbnail(drawing, 840), null, false),
   new LinearLayout.LayoutParams(-1, app.dp(168)));
  if (!recognized.sourceText.isEmpty()) {
   chooseButton(photoCard, "Okunan ölçüleri ve notları göster", () -> showDrawingTranscript(recognized.sourceText));
  }
  if (recognized.hasValues() || !recognized.xRecords.isEmpty() || !recognized.yRecords.isEmpty()) {
   List<String> details = new ArrayList<>();
   if (recognized.width > 0) details.add("En " + mm(recognized.width) + " mm");
   if (recognized.height > 0) details.add("Yükseklik " + mm(recognized.height) + " mm");
   if (recognized.vertical >= 0) details.add(recognized.vertical + " dikey kayıt");
   if (recognized.horizontal >= 0) details.add(recognized.horizontal + " yatay kayıt");
   if (recognized.fixed >= 0) details.add(recognized.fixed + " sabit");
   app.planLabel(photoCard, android.text.TextUtils.join(" · ", details), 14, series.accent);
  } else {
   app.planLabel(photoCard, "Okunabilir dış ölçü bulunamadı. Çizime en ve yüksekliği yazabilir veya referansla ölçebilirsiniz.", 13, 0xffffce83);
  }
  chooseButton(photoCard, "Ölçüleri kontrol et ve çizime aktar", this::reviewDrawingImport);
  chooseButton(photoCard, "Referansla çizim üzerinde ölç", this::measurePhoto);
 }

 private void showDrawingTranscript(String text) {
  TextView transcript = new TextView(app);
  transcript.setTextIsSelectable(true);
  transcript.setText(text);
  transcript.setPadding(app.dp(18), app.dp(12), app.dp(18), app.dp(12));
  ScrollView scroll = new ScrollView(app);
  scroll.addView(transcript);
  new AlertDialog.Builder(app).setTitle("Taranan metin").setView(scroll).setPositiveButton("Kapat", null).show();
 }

 private void reviewDrawingImport() {
  DrawingDimensions scanned = recognized;
  if (series.balcony == null && scanned.sketch != null && scanned.sketch.frames > 1) {
   new AlertDialog.Builder(app).setTitle("Fotoğrafta birden fazla kasa var")
    .setMessage("Her kasayı kendi dış ölçüleriyle ayrı çerçeveleyip ayrı poz olarak aktarın.")
    .setNegativeButton("Kapat", null)
    .setPositiveButton("Tek kasayı seç", (dialog, which) -> {
     if (drawing == null) pickGeminiDrawing();
     else app.scanGeminiDrawingWithPhoto(null, drawing, this::reviewGeminiDimensions);
    }).show();
   return;
  }
  boolean hasLayout = scanned.sketch != null && scanned.sketch.frames == 1
   || !scanned.xRecords.isEmpty() || !scanned.yRecords.isEmpty();
  LinearLayout fields = new LinearLayout(app);
  fields.setOrientation(LinearLayout.VERTICAL);
  fields.setPadding(app.dp(18), app.dp(8), app.dp(18), 0);
  EditText width = app.input(fields, "Dış en (mm)", scanned.width > 0 ? mm(scanned.width) : "");
  EditText height = app.input(fields, "Dış boy (mm)", scanned.height > 0 ? mm(scanned.height) : "");
  width.setInputType(DECIMAL);
  height.setInputType(DECIMAL);
  boolean joinery=MainActivity.joineryManufacturingFamily(series)!=null;
  if(joinery){
   if(!scanned.position.isEmpty())app.planLabel(fields,"Okunan poz: "+scanned.position,14,0xffdff5ff);
   if(!scanned.rawWidth.isEmpty()||!scanned.rawHeight.isEmpty()){
    app.planLabel(fields,"El yazısı: "+scanned.rawWidth+" × "+scanned.rawHeight+" · Birim yazılmadıysa seçin",14,0xffdff5ff);
    chooseButton(fields,"cm olarak kullan",()->applyRawDimensions(scanned,width,height,10));
    chooseButton(fields,"mm olarak kullan",()->applyRawDimensions(scanned,width,height,1));
   }
  }
  if (drawing != null) {
   fields.addView(new PhotoScanView(app, CutPhotoReader.thumbnail(drawing, 800), null, false),
    new LinearLayout.LayoutParams(-1, app.dp(125)));
  }
  boolean referenceOnly = series.balcony == null && !hasLayout;
  String hint = series.balcony != null
   ? "Dış ölçüleri, kanat adedini ve toplama yönünü doğrulayın."
   : referenceOnly ? "Kayıt ve kanat yerleri okunamadı. Alanı Gemini ile yeniden seçebilir veya fotoğrafı referans alarak çizebilirsiniz."
   : "Okunan kayıt ve kanat yerleri taslak olarak aktarılır. Fotoğrafla karşılaştırıp dış ölçüleri doğrulayın.";
  ScrollView reviewScroll=new ScrollView(app);reviewScroll.addView(fields);
  AlertDialog.Builder builder = new AlertDialog.Builder(app).setTitle("Çizime aktar").setMessage(hint)
   .setView(reviewScroll).setNegativeButton("Vazgeç", null)
   .setPositiveButton(referenceOnly ? "Referansla aç" : "Aktar", null);
  if (referenceOnly) builder.setNeutralButton("Gemini ile oku", (dialog, which) -> {
   if (drawing == null) pickGeminiDrawing();
   else app.scanGeminiDrawingWithPhoto(null, drawing, this::reviewGeminiDimensions);
  });
  AlertDialog dialog = builder.create();
  dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
   try {
    int w = ShopDimensions.tenths(width.getText().toString(), "Dış en");
    int h = ShopDimensions.tenths(height.getText().toString(), "Dış boy");
    if (w <= 0 || h <= 0) throw new IllegalArgumentException("Dış ölçüler sıfırdan büyük olmalı.");
    dialog.dismiss();
    DrawingDimensions checked=scanned.withOuterSize(w,h);
    if(joinery&&checked.sketch!=null&&checked.sketch.frames==1)reviewScannedBays(checked);
    else newPosition(checked);
   } catch (IllegalArgumentException error) {
    toast(error.getMessage());
   }
  }));
  dialog.show();
 }

 private void applyRawDimensions(DrawingDimensions scanned,EditText width,EditText height,int factor){
  try{
   if(scanned.width<=0&&!scanned.rawWidth.isEmpty())width.setText(new java.math.BigDecimal(scanned.rawWidth.replace(',','.')).multiply(java.math.BigDecimal.valueOf(factor)).stripTrailingZeros().toPlainString());
   if(scanned.height<=0&&!scanned.rawHeight.isEmpty())height.setText(new java.math.BigDecimal(scanned.rawHeight.replace(',','.')).multiply(java.math.BigDecimal.valueOf(factor)).stripTrailingZeros().toPlainString());
  }catch(NumberFormatException e){toast("El yazısı ölçüsünü elle doğrulayın.");}
 }

 private void reviewScannedBays(DrawingDimensions scanned){
  List<int[]> ordered=TemaRecordPlacement.orderScannedSegments(scanned.sketch.records,DRAWING_SCALE,0);
  List<int[]> bays=TemaRecordPlacement.bays(java.util.Collections.emptySortedSet(),java.util.Collections.emptySortedSet(),ordered,DRAWING_SCALE);
  List<DrawingDimensions.Panel> resolved=new ArrayList<>();
  java.util.List<android.widget.Spinner> choices=new ArrayList<>();
  LinearLayout box=new LinearLayout(app);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(app.dp(16),app.dp(8),app.dp(16),app.dp(8));
  if(drawing!=null)box.addView(new PhotoScanView(app,CutPhotoReader.thumbnail(drawing,1000),null,false),new LinearLayout.LayoutParams(-1,app.dp(190)));
  app.planLabel(box,"Okunan "+ordered.size()+" orta kayıt · "+bays.size()+" bölme. Tüm ölçü ve kayıt konumlarını çizim ekranında doğrulayın.",15,0xff607d8b);
  if(ordered.size()!=scanned.sketch.records.size())app.planLabel(box,"Bazı kayıtlar bağlanamadı; çizim ekranında eksik kayıtları tamamlayın.",14,0xffffce83);
  String[] kinds={"unknown","fixed","left","right","empty"};
  String[] options={"Seçin / belirsiz","Sabit cam","Sol menteşe kanat","Sağ menteşe kanat","Boş bölme"};
  for(int index=0;index<bays.size();index++){
   int[] bay=bays.get(index);
   String kind=scanBayKind(bay,scanned.sketch.panels);
   int cx=bay[0]+(bay[2]-bay[0])/2,cy=bay[1]+(bay[3]-bay[1])/2;
   app.planLabel(box,"Bölme "+(index+1)+" · "+(cx*100/DRAWING_SCALE)+"% soldan, "+(cy*100/DRAWING_SCALE)+"% üstten"+("opening_unknown".equals(kind)?" · Kanat var, yönü belirsiz":""),14,0xff607d8b);
   android.widget.Spinner choice=new android.widget.Spinner(app);
   android.widget.ArrayAdapter<String> adapter=new android.widget.ArrayAdapter<>(app,android.R.layout.simple_spinner_dropdown_item,options);
   choice.setAdapter(adapter);int selected=java.util.Arrays.asList(kinds).indexOf(kind);choice.setSelection(Math.max(0,selected));box.addView(choice);choices.add(choice);
  }
  ScrollView scroll=new ScrollView(app);scroll.addView(box);
  AlertDialog dialog=new AlertDialog.Builder(app).setTitle("Kanat ve kayıt kontrolü").setView(scroll)
   .setNegativeButton("Geri",(d,w)->reviewDrawingImport()).setNeutralButton("Tekrar tara",(d,w)->{if(drawing==null)pickGeminiDrawing();else app.scanGeminiDrawingWithPhoto(null,drawing,this::reviewGeminiDimensions);})
   .setPositiveButton("Çizime aktar",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   resolved.clear();
   for(int index=0;index<bays.size();index++){
    int selected=choices.get(index).getSelectedItemPosition();
    if(selected<=0){toast("Bölme "+(index+1)+" için sabit, kanat yönü veya boş seçin.");return;}
    int[] bay=bays.get(index);resolved.add(new DrawingDimensions.Panel(bay[0]+(bay[2]-bay[0])/2,bay[1]+(bay[3]-bay[1])/2,kinds[selected]));
   }
   dialog.dismiss();newPosition(scanned.withSketch(new DrawingDimensions.Sketch(1,scanned.sketch.records,resolved)));
  }));dialog.show();
 }

 static String scanBayKind(int[] bay,List<DrawingDimensions.Panel> panels){
  String result="unknown";
  for(DrawingDimensions.Panel p:panels){
   if(p.x<=bay[0]||p.x>=bay[2]||p.y<=bay[1]||p.y>=bay[3])continue;
   if("unknown".equals(p.kind))continue;
   if("unknown".equals(result))result=p.kind;
   else if(!result.equals(p.kind))return "unknown";
  }
  return result;
 }

 private void takePhoto() {
  try {
   cameraUri = app.cameraFile();
   app.capturePhoto(cameraUri, DRAWING_CAMERA);
  } catch (java.io.IOException | RuntimeException e) {
   toast("Kamera açılamadı. Çizimi galeriden seçebilirsiniz.");
  }
 }

 boolean handlePhotoResult(int request, int result, Intent data) {
  if (request != DRAWING_FILE && request != DRAWING_CAMERA) return false;
  boolean aiCamera=request==DRAWING_CAMERA && handwrittenCamera;
  handwrittenCamera=false;
  if (result != Activity.RESULT_OK) return true;
  Uri uri = request == DRAWING_CAMERA ? cameraUri : data == null ? null : data.getData();
  if (uri == null) return true;
  if (request == DRAWING_FILE) {
   try {
    app.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
   } catch (SecurityException ignored) {
    // The provider may only offer temporary access for the current activity.
   }
  }
  if (aiCamera) app.scanGeminiDrawingWithPhoto(uri,null,this::reviewGeminiDimensions);
  else if (request == DRAWING_FILE) loadDrawingDocument(uri);
  else loadDrawing(uri, true);
  return true;
 }

 private void loadDrawingDocument(Uri uri) {
  int requestId = ++photoRequest;
  drawingReading = true;
  if (photoCard != null && app.body == form) showPhotoCard();
  new Thread(() -> {
   List<CutDocumentPages.Page> pages;
   try {
    pages = CutDocumentPages.read(app, uri);
   } catch (java.io.IOException | RuntimeException error) {
    app.runOnUiThread(() -> {
     if (app.isDestroyed() || requestId != photoRequest) return;
     drawingReading = false;
     if (photoCard != null && app.body == form) showPhotoCard();
     toast("Çizim dosyası açılamadı.");
    });
    return;
   }
   app.runOnUiThread(() -> {
    if (app.isDestroyed() || requestId != photoRequest || app.body != form) {
     for (CutDocumentPages.Page page : pages) CutDocumentPages.deleteRendered(app, page.uri);
     if (requestId == photoRequest) drawingReading = false;
     return;
    }
    drawingReading = false;
    if (pages.size() == 1) {
     loadDrawing(pages.get(0).uri, true);
     return;
    }
    showPhotoCard();
    String[] labels = new String[pages.size()];
    for (int i = 0; i < labels.length; i++) labels[i] = pages.get(i).label;
    new AlertDialog.Builder(app).setTitle("Çizim içeren PDF sayfası")
     .setItems(labels, (dialog, index) -> {
      for (int i = 0; i < pages.size(); i++) if (i != index) CutDocumentPages.deleteRendered(app, pages.get(i).uri);
      loadDrawing(pages.get(index).uri, true);
     }).setOnCancelListener(dialog -> {
      for (CutDocumentPages.Page page : pages) CutDocumentPages.deleteRendered(app, page.uri);
     }).show();
   });
  }, "tema-drawing-document").start();
 }

 private void loadDrawing(Uri uri, boolean announce) {
  int requestId = ++photoRequest;
  drawingReading = true;
  if (photoCard != null && app.body == form) showPhotoCard();
  new Thread(() -> {
   Bitmap image;
   try {
    if (Build.VERSION.SDK_INT >= 28) {
     image = ImageDecoder.decodeBitmap(ImageDecoder.createSource(app.getContentResolver(), uri), (decoder, info, source) -> {
      decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
      int width = info.getSize().getWidth(), height = info.getSize().getHeight();
      float scale = Math.min(1f, 2400f / Math.max(width, height));
      decoder.setTargetSize(Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)));
     });
    } else {
     BitmapFactory.Options options = new BitmapFactory.Options();
     options.inJustDecodeBounds = true;
     try (java.io.InputStream stream = app.getContentResolver().openInputStream(uri)) {
      BitmapFactory.decodeStream(stream, null, options);
     }
     options.inSampleSize = 1;
     while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 2400) {
      options.inSampleSize *= 2;
     }
     options.inJustDecodeBounds = false;
     try (java.io.InputStream stream = app.getContentResolver().openInputStream(uri)) {
      image = BitmapFactory.decodeStream(stream, null, options);
     }
    }
    if (image == null) throw new java.io.IOException("Çizim boş");
   } catch (java.io.IOException | RuntimeException e) {
    app.runOnUiThread(() -> {
     if (app.isDestroyed() || requestId != photoRequest) return;
     drawingReading = false;
     if (photoCard != null && app.body == form) showPhotoCard();
     if (announce) toast("Çizim fotoğrafı açılamadı.");
    });
    return;
   }
   app.runOnUiThread(() -> {
    if (app.isDestroyed() || requestId != photoRequest) return;
    drawing = image;
    drawingUri = uri;
    if (photoCard != null && app.body == form) showPhotoCard();
   });
   DrawingDimensions read = new DrawingDimensions(-1, -1);
   try (TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
    read = DrawingPhotoReader.scan(image, recognizer);
   } catch (InterruptedException e) {
    Thread.currentThread().interrupt();
   } catch (java.util.concurrent.ExecutionException | RuntimeException ignored) {
    // Manual reference measurement remains available for the loaded drawing.
   }
   DrawingDimensions resultRead = read;
   app.runOnUiThread(() -> {
    if (app.isDestroyed() || requestId != photoRequest) return;
    drawing = image;
    drawingUri = uri;
    drawingReading = false;
    recognized = resultRead;
    if (photoCard != null && app.body == form) showPhotoCard();
   });
  }, "tema-drawing").start();
 }

 private void measurePhoto() {
  LinearLayout content = new LinearLayout(app);
  content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(app.dp(14), app.dp(5), app.dp(14), app.dp(12));
  ScrollView scroll = new ScrollView(app);
  scroll.addView(content);
  TextView step = new TextView(app);
  step.setText("1–2 · Ölçüsünü bildiğiniz referansın iki ucunu seçin.");
  content.addView(step);
  DrawingMeasureView[] view = new DrawingMeasureView[1];
  view[0] = new DrawingMeasureView(app, drawing, () -> {
   int count = view[0].pointCount();
   step.setText(count < 2 ? "1–2 · Referans uçları" : count < 4 ? "3–4 · Dış en uçları"
    : count < 6 ? "5–6 · Dış yükseklik uçları" : "Altı nokta seçildi. Ölçüyü önizleyin.");
  });
  content.addView(view[0], new LinearLayout.LayoutParams(-1, app.dp(290)));
  Button undo = new Button(app);
  undo.setText("Son noktayı geri al");
  undo.setOnClickListener(v -> view[0].undo());
  content.addView(undo);
  EditText reference = new EditText(app);
  reference.setInputType(DECIMAL);
  reference.setHint("Gerçek referans boyu (mm)");
  content.addView(reference);
  Button useCatalog = new Button(app);
  TemaCatalog.Profile[] choices = {series.frames[profileIndices[0]], series.mullions[profileIndices[1]], series.sashes[profileIndices[2]]};
  useCatalog.setText("Katalogdan referans ölçüsü seç");
  content.addView(useCatalog);
  useCatalog.setOnClickListener(v -> choose("İşaretlediğiniz profil yüzü",
   new String[]{"Kasa · " + choices[0].label(), "Kayıt · " + choices[1].label(), "Kanat · " + choices[2].label()},
   -1, index -> reference.setText(mm(choices[index].face))));
  CheckBox straight = new CheckBox(app);
  straight.setText("Çizim ölçekli ve karşıdan çekilmiş. Referans, ölçülen kasa ile aynı düzlemde.");
  content.addView(straight);
  AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Referansla ölçüm")
   .setView(scroll).setNegativeButton("Vazgeç", null).setPositiveButton("Önizle", null).create();
  dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
   try {
    if (!straight.isChecked()) throw new IllegalArgumentException("Çizimin ölçeğini ve referans düzlemini doğrulayın.");
    int known = ShopDimensions.tenths(reference.getText().toString(), "Referans boyu");
    DrawingDimensions measured = view[0].measurements(known);
    new AlertDialog.Builder(app).setTitle("Dış kasa ölçüsünü kontrol edin")
     .setMessage("En " + mm(measured.width) + " mm\nYükseklik " + mm(measured.height)
      + " mm\nFotoğraf ölçümünü imalat öncesi fiziksel ölçüyle doğrulayın.")
     .setNegativeButton("Geri", null).setPositiveButton("Yeni poza al", (preview, which) -> {
      dialog.dismiss();
      newPosition(measured);
     }).show();
   } catch (IllegalArgumentException error) {
    toast(error.getMessage());
   }
  }));
  dialog.show();
 }

 private void toast(String message) { Toast.makeText(app, message, Toast.LENGTH_LONG).show(); }
 private static String mm(int value) { return ShopDimensions.mm(value); }
}
