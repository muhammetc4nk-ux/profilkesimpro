package com.profilkesim.pro;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.net.Uri;
import android.provider.MediaStore;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
 static final int DEFAULT_PROFILE_STOCK = 6000;
 static final int DEFAULT_KERF = 5;
 LinearLayout root,body;
 private FrameLayout shell;
 private BalconyBackdrop backdrop;
 private TemaWorkshop temaWorkshop;
 private SlideMasterWorkshop slideMaster;
 private TamBalkonWorkshop tamBalkon;
 private final Map<TemaCatalog.Series, TemaWorkshop> temaWorkshops = new java.util.EnumMap<>(TemaCatalog.Series.class);
 private final PhotoReview generalReview = new PhotoReview("Fotoğraflardan kesim listesi", null, null, null);
 private final PhotoReview albertReview = new PhotoReview("Albert Genau İmalat Kesim Listesi", null, null, null);
 private PhotoReview photoReview = generalReview;
 private static final int SAVE_TEMA_PDF = 48;
 private java.io.File pendingTemaPdf;
 private CompositeWorkspace compositeWorkspace;
 private boolean preparingTemaPdf;
 private boolean photoBatchRunning;
 private boolean cutVisionRunning;
 private AlertDialog geminiProgress;
 private LinearLayout scanPanel;
 private Runnable savePhotoReview;
 Runnable pageBack;

 private static final class PhotoReview {
  final String title;
  final TemaCatalog.Series series;
  final PhotoResult<Map<Integer, List<CutRow>>> accept;
  final Runnable back;
  final Map<Integer, List<CutRow>> detected = new LinkedHashMap<>();
  final Map<String, String> stockDrafts = new HashMap<>();
  final Map<Integer, String> failedPhotos = new LinkedHashMap<>(), sourceNames = new LinkedHashMap<>(),
   visionSummaries = new LinkedHashMap<>();
  final Map<Integer, Uri> photoSources = new LinkedHashMap<>();
  final Map<Integer, CutPhotoReader.Result> scans = new LinkedHashMap<>();
  String[] extraDraft = {"", "", "", String.valueOf(DEFAULT_PROFILE_STOCK), String.valueOf(DEFAULT_KERF)};
  Uri cameraUri;
  DrawingDimensions optimizationDrawing;
  Bitmap optimizationPreview;
  Runnable retryOptimization;
  int photoNumber;
  String historyId;
  boolean dealerHistory;

  PhotoReview(String title, TemaCatalog.Series series, PhotoResult<Map<Integer, List<CutRow>>> accept, Runnable back) {
   this.title = title;
   this.series = series;
   this.accept = accept;
   this.back = back;
  }

  boolean shows(CutRow row) {
   return series == null || series.insulated || !series.isBead(TemaCatalog.normalizeCode(row.code), row.name);
  }

  String profileTitle(CutRow row) {
   if (row.code.isEmpty() && row.name.isEmpty()) return "Profil seçilmedi";
   if (series == null) return row.code.isEmpty() ? row.name : row.name.isEmpty() ? row.code : row.code + "\n" + row.name;
   TemaCatalog.Profile profile = series.find(TemaCatalog.normalizeCode(row.code));
   if (profile != null) return profile.label();
   return row.name.isEmpty() ? "Özel profil" : row.name;
  }

  String sourceName(int number) {
   String name = sourceNames.get(number);
   return name == null ? "Fotoğraf " + number : name;
  }
 }
 static class CutRow {
  String code, name;
  final int length, qty;
  Bitmap icon;
  PhotoEvidence evidence;
  String[] draft;
  String readNote = "";
  CutRow(String code, String name, int length, int qty, Bitmap icon) {
   this.code = code;
   this.name = name;
   this.length = length;
   this.qty = qty;
   this.icon = icon;
  }
 }
 static final int PICK_IMAGE=41,TAKE_PHOTO=42;
 private static final int PICK_GEMINI_IMAGE=124;
 private PhotoResult<Uri> pendingGeminiImage;
 int navy=0xff173447,teal=0xff087e89;
 int dp(int n){return (int)(n*getResources().getDisplayMetrics().density);}
 TextView text(String s,int size){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);
  t.setTextColor(navy);t.setPadding(dp(12),dp(12),dp(12),dp(12));return t;
 }
 private WorkshopClock clock;
 private boolean screenResumed;
 private TextView homeTime, homeDate, homeTimeSource;
 private Button musicButton;
 private boolean musicStarted;
 private final android.os.Handler clockHandler = new android.os.Handler(android.os.Looper.getMainLooper());
 private final Runnable clockTick = this::updateHomeClock;

 private void updateHomeClock() {
  if (homeTime == null) return;
  clock.refresh();
  WorkshopClock.Reading reading = clock.read();
  homeTime.setText(WorkshopClock.format(reading.millis, "HH:mm:ss"));
  homeDate.setText(WorkshopClock.format(reading.millis, "dd.MM.yyyy"));
  homeTimeSource.setText(reading.online ? "İnternet saati" : "Telefon saati");
  clockHandler.removeCallbacks(clockTick);
  if (screenResumed) clockHandler.postDelayed(clockTick, 1000L - reading.millis % 1000L);
 }

 private UiAudit uiAudit;
 UiAudit audit() {
  if(uiAudit==null)uiAudit=new UiAudit(this);
  return uiAudit;
 }

 void auditPage(String title,String route){page(title,false,route);}

 Button auditButton(String id,String label,Runnable action) {
  Button control=button(label,()->{});
  audit().bind(id,control,action);
  return control;
 }

 private void auditTile(String id,String label,int icon,WorkshopActions.Tone tone,int color,Runnable action) {
  audit().bind(id,homeButton(label,icon,tone,color,()->{}),action);
 }

 boolean isAuditFixture(){return false;}

 void page(String title) {
  page(title, false);
 }

 void page(String title, boolean home) {
  page(title,home,home?UiAuditRules.HOME:UiAuditRules.OTHER);
 }

 private void page(String title,boolean home,String route) {
  audit().page(route);
  if (compositeWorkspace != null) {
   root.removeView(compositeWorkspace);
   compositeWorkspace.destroy();
   compositeWorkspace = null;
  }
  savePhotoReview = null;
  pageBack = null;
  scanPanel = null;
  clockHandler.removeCallbacks(clockTick);
  homeTime = homeDate = homeTimeSource = null;
  musicButton = null;
  if (shell == null) {
   shell = new FrameLayout(this);
   backdrop = new BalconyBackdrop(this);
   shell.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
   setContentView(shell);
  } else {
   shell.removeView(root);
  }
  backdrop.setScene(home?BalconyBackdrop.Scene.HOME:BalconyBackdrop.Scene.WORK);
  homeTileRow=null; homeColumns=0; homeTileCount=0;
  root=new LinearLayout(this);root.setOrientation(1);
  shell.addView(root, new FrameLayout.LayoutParams(-1, -1));
  FrameLayout header = new FrameLayout(this);
  header.setBackground(ProfilXVisuals.panel(this,0xf2172931,0xf00e1d26,0xff42616b,16));
  LinearLayout masthead = new LinearLayout(this);
  masthead.setGravity(Gravity.CENTER_VERTICAL);
  masthead.setMinimumHeight(dp(73));
  masthead.setPadding(dp(12), dp(8), dp(12), dp(8));

  ImageView appIcon = new ImageView(this);
  appIcon.setImageResource(R.drawable.cannuryapi_icon);
  appIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
  appIcon.setPadding(dp(4), dp(4), dp(4), dp(4));
  appIcon.setBackground(rgbPanel(0xff172a36, 0xff194451, 0xff62929b));
  appIcon.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  masthead.addView(appIcon, new LinearLayout.LayoutParams(dp(43), dp(43)));

  LinearLayout identity = new LinearLayout(this);
  identity.setOrientation(LinearLayout.VERTICAL);
  LinearLayout.LayoutParams identitySize = new LinearLayout.LayoutParams(0, -2, 1f);
  identitySize.setMarginStart(dp(9));
  identitySize.setMarginEnd(dp(7));
  masthead.addView(identity, identitySize);

  TextView brand = text("MUHAMMET CAN . K", 16);
  brand.setTextColor(0xffffdfa6);
  brand.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
  brand.setLetterSpacing(.055f);
  brand.setPadding(0, 0, 0, 0);
  identity.addView(brand);

  TextView tagline=new TextView(this);
  tagline.setText("CANNUR YAPI CAM SİSTEMLERİ");
  tagline.setTextSize(13);
  tagline.setTypeface(null, Typeface.BOLD);
  tagline.setTextColor(0xffc7f9ef);
  tagline.setLetterSpacing(.035f);
  tagline.setPadding(0, dp(2), 0, 0);
  identity.addView(tagline);
  TextView website=text("CANNUR YAPI web sitesi",11);
  website.setPadding(0, dp(3), 0, 0);
  website.setTextColor(0xff8cdedb);
  website.setPaintFlags(website.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
  website.setOnClickListener(v -> { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://cannuryapii.cloud.run/"))); } catch (android.content.ActivityNotFoundException e) { pdfMessage("Tarayıcı bulunamadı."); } });
  identity.addView(website);

  View light = new View(this);
  GradientDrawable lightColor = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
   new int[]{0xfff8cc8c, 0xff8cdedb, 0x008cdedb});
  lightColor.setCornerRadius(dp(2));
  light.setBackground(lightColor);
  LinearLayout.LayoutParams lightSize = new LinearLayout.LayoutParams(dp(60), dp(2));
  lightSize.topMargin = dp(5);
  identity.addView(light, lightSize);

  LinearLayout accountActions = new LinearLayout(this);
  accountActions.setOrientation(LinearLayout.VERTICAL);
  masthead.addView(accountActions, new LinearLayout.LayoutParams(-2, -2));
  android.content.res.Configuration display=getResources().getConfiguration();
  boolean compact=display.screenHeightDp<495||display.screenWidthDp<370||display.fontScale>=1.25f;
  if(compact){tagline.setVisibility(View.GONE);website.setVisibility(View.GONE);light.setVisibility(View.GONE);}
  Button account = new Button(this);
  account.setText("Hesabım");
  account.setAllCaps(false);
  account.setTextSize(12);
  WorkshopActions.style(this, account, WorkshopActions.Tone.DOCUMENT);
  account.setMinWidth(dp(76));
  account.setPadding(dp(9), 0, dp(9), 0);
  Runnable openAccount = AccessGate.accountAction(this);
  account.setOnClickListener(view -> openAccount.run());
  accountActions.addView(account, new LinearLayout.LayoutParams(-1,dp(44)));
  InterfaceMotion.buttonFeedback(account);
  Button logout = new Button(this);
  logout.setText("Hesaptan çık");
  logout.setAllCaps(false);
  logout.setTextSize(12);
  WorkshopActions.style(this, logout, WorkshopActions.Tone.DOCUMENT);
  logout.setPadding(dp(9), 0, dp(9), 0);
  Runnable exitAccount = AccessGate.logoutAction(this);
  logout.setOnClickListener(view -> exitAccount.run());
  if(compact) {
   account.setText("Hesap");
   account.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("ProfilX")
    .setItems(new String[]{"Hesabım","Hesaptan çık"},(d,i)->{if(i==0)openAccount.run();else exitAccount.run();}).show());
  } else accountActions.addView(logout,new LinearLayout.LayoutParams(-1,dp(44)));
  InterfaceMotion.buttonFeedback(logout);

  header.addView(masthead, new FrameLayout.LayoutParams(-1, -2));
  LinearLayout.LayoutParams headerSize = new LinearLayout.LayoutParams(-1, -2);
  headerSize.setMargins(dp(10), dp(7), dp(10), dp(4));
  root.addView(header, headerSize);
  android.widget.ImageButton report=new android.widget.ImageButton(this);
  report.setImageResource(android.R.drawable.ic_menu_help);
  report.setContentDescription("Ekran sorunu bildir");
  report.setBackground(WorkshopActions.surface(this,WorkshopActions.Tone.DOCUMENT,0xff80d9f5));
  report.setColorFilter(0xffe5f7ff);
  InterfaceMotion.buttonFeedback(report);
  FrameLayout.LayoutParams reportSize=new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.END|Gravity.CENTER_VERTICAL);
  reportSize.setMarginEnd(dp(4));
  masthead.setPaddingRelative(dp(12),dp(8),dp(51),dp(8));
  header.addView(report,reportSize);
  audit().bind("audit.report",report,()->audit().report());

  ScrollView scroll=new ScrollView(this);
  scroll.setFillViewport(true);
  root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
  body=new LinearLayout(this);body.setOrientation(1);
  body.setPadding(dp(14),dp(8),dp(14),dp(22));scroll.addView(body);
  if (home) {
   buildHomeIdentity(title);
   homeColumns=display.screenWidthDp>=760*Math.max(1f,display.fontScale)?2:1;
  } else {
   TextView h = text(title, 24);
   h.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
   h.setTextColor(Color.WHITE);
   addTextPanel(h, 0xff132432, 0xff173b47, 0xff548b95);
  }
  if (!home) reveal(body, 0);
 }
 private void buildHomeIdentity(String title) {
  LinearLayout card=planCard(body,0xed172b34,0xf01b4045,0xff568e8d);
  LinearLayout row = new LinearLayout(this);
  row.setGravity(Gravity.CENTER_VERTICAL);
  card.addView(row, new LinearLayout.LayoutParams(-1, -2));
  LinearLayout appIdentity = new LinearLayout(this);
  appIdentity.setOrientation(LinearLayout.VERTICAL);
  LinearLayout.LayoutParams identitySize = new LinearLayout.LayoutParams(0, -2, 1f);
  identitySize.setMarginEnd(dp(9));
  row.addView(appIdentity, identitySize);
  TextView name = planLabel(appIdentity, title, 26, 0xfff2fcff);
  name.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
  name.setLetterSpacing(-.02f);
  try {
   String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
   TextView badge = planLabel(appIdentity, "Sürüm " + version, 12, 0xffffe2a7);
   badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
  } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }

  Button guide = new Button(this);
  guide.setText("Kullanım kılavuzu");
  guide.setTextSize(12);
  guide.setAllCaps(false);
  WorkshopActions.style(this, guide, WorkshopActions.Tone.DOCUMENT);
  guide.setOnClickListener(view -> openUsageGuide(""));
  InterfaceMotion.buttonFeedback(guide);
  guide.setMinHeight(dp(48));
  appIdentity.addView(guide,new LinearLayout.LayoutParams(-1,-2));

  LinearLayout clockPanel = new LinearLayout(this);
  clockPanel.setOrientation(LinearLayout.VERTICAL);
  clockPanel.setGravity(Gravity.CENTER);
  clockPanel.setPadding(dp(6), dp(8), dp(6), dp(8));
  clockPanel.setBackground(rgbPanel(0xff122b3d, 0xff244858, 0xff7bc8ca));
  if(getResources().getConfiguration().screenWidthDp<365||getResources().getConfiguration().fontScale>=1.25f) {
   row.setOrientation(LinearLayout.VERTICAL);
   appIdentity.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
   card.addView(clockPanel,new LinearLayout.LayoutParams(-1,-2));
  }else row.addView(clockPanel,new LinearLayout.LayoutParams(dp(112),-2));
  homeTime = planLabel(clockPanel, "", 17, 0xffb9fff1);
  homeTime.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
  homeDate = planLabel(clockPanel, "", 12, 0xfff7e0b6);
  homeTimeSource = planLabel(clockPanel, "", 10, 0xffb5d8e1);
  musicButton = new Button(this);
  WorkshopActions.style(this, musicButton, WorkshopActions.Tone.PRIMARY);
  musicButton.setAllCaps(false);
  musicButton.setTextSize(11);
  musicButton.setPadding(dp(3), 0, dp(3), 0);
  clockPanel.addView(musicButton, new LinearLayout.LayoutParams(-1, dp(44)));
  musicButton.setOnClickListener(v -> {
   WorkshopMusic.setEnabled(this, !WorkshopMusic.enabled(this));
   updateMusicButton();
  });
  updateMusicButton();
  updateHomeClock();
 }

 private void updateMusicButton() {
  if (musicButton != null) musicButton.setText(WorkshopMusic.enabled(this) ? "Şarkıyı kapat" : "Şarkıyı aç");
 }

 @Override public void onWindowFocusChanged(boolean hasFocus) {
  super.onWindowFocusChanged(hasFocus);
  if (hasFocus) updateMusicButton();
 }

 void note(String s){
  TextView t = text(s, 14);
  t.setTextColor(0xffdff5ff);
  addTextPanel(t, 0xff14223a, 0xff243f5f, 0xff4f7b9b);
 }
 Button button(String s,Runnable r){ return button(body, s, r); }

 private Button button(LinearLayout target, String s, Runnable r) {
  Button b=new Button(this);b.setText(s);b.setAllCaps(false);
  WorkshopActions.Tone tone=WorkshopActions.byLabel(s);
  WorkshopActions.style(this,b,tone);
  WorkshopActions.labelIcon(b,tone);
  b.setElevation(dp(1));
  InterfaceMotion.buttonFeedback(b);
  b.setMinHeight(dp(54));
  b.setPadding(dp(12),dp(9),dp(12),dp(9));
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
  p.setMargins(0,dp(6),0,dp(6));target.addView(b,p);
  if (target.getChildCount() < 10) reveal(b, target.getChildCount() * 24);
  b.setOnClickListener(v -> r.run());
  return b;
 }

 View homeButton(String label, int iconResource, WorkshopActions.Tone tone, int accent, Runnable action) {
  LinearLayout tile = new LinearLayout(this);
  tile.setGravity(Gravity.CENTER_VERTICAL);
  tile.setMinimumHeight(dp(66));
  tile.setPaddingRelative(dp(15), dp(9), dp(15), dp(9));
  tile.setBackground(WorkshopActions.surface(this, tone,
   tone == WorkshopActions.Tone.PRODUCTION ? tone.accent : accent));
  ImageView icon = new ImageView(this);
  icon.setImageResource(iconResource);
  int iconAccent = tone == WorkshopActions.Tone.PRODUCTION ? tone.accent : accent;
  icon.setColorFilter(iconAccent);
  icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  icon.setPadding(dp(9),dp(9),dp(9),dp(9));
  icon.setBackground(ProfilXVisuals.panel(this,ProfilXVisuals.translucent(iconAccent,58),0xd90b1921,
   ProfilXVisuals.translucent(iconAccent,146),10));
  tile.addView(icon,new LinearLayout.LayoutParams(dp(38),dp(38)));
  TextView caption = text(label, 16);
  caption.setTextColor(0xfff5fbff);
  caption.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
  caption.setPaddingRelative(dp(13), 0, 0, 0);
  caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  tile.addView(caption, new LinearLayout.LayoutParams(0, -2, 1f));
  TextView arrow = text("›", 25);
  arrow.setTextColor(iconAccent);
  arrow.setPadding(0, 0, 0, 0);
  arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  tile.addView(arrow, new LinearLayout.LayoutParams(-2, -2));
  tile.setContentDescription(label);
  tile.setFocusable(true);
  tile.setAccessibilityDelegate(new View.AccessibilityDelegate() {
   @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
    super.onInitializeAccessibilityNodeInfo(host, info);
    info.setClassName(Button.class.getName());
   }
  });
  tile.setOnClickListener(view -> action.run());
  InterfaceMotion.buttonFeedback(tile);
  addHomeTile(tile);
  reveal(tile,Math.min(105,body.getChildCount()*14));
  return tile;
 }
 private LinearLayout homeTileRow;
 private int homeColumns,homeTileCount;

 private void homeSection(String title) {
  homeTileRow=null;
  homeTileCount=0;
  TextView caption=planLabel(body,title,14,0xffa9c5ca);
  caption.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  caption.setPadding(dp(2),dp(15),dp(2),dp(4));
  androidx.core.view.ViewCompat.setAccessibilityHeading(caption,true);
 }

 private void addHomeTile(View tile) {
  if(homeColumns<2) {
   LinearLayout.LayoutParams full=new LinearLayout.LayoutParams(-1,-2);
   full.setMargins(0,dp(5),0,dp(5));
   body.addView(tile,full);
   return;
  }
  if(homeTileCount%homeColumns==0) {
   homeTileRow=new LinearLayout(this);
   homeTileRow.setWeightSum(homeColumns);
   body.addView(homeTileRow,new LinearLayout.LayoutParams(-1,-2));
  }
  LinearLayout.LayoutParams col=new LinearLayout.LayoutParams(0,-1,1f);
  col.setMargins(dp(4),dp(5),dp(4),dp(5));
  homeTileRow.addView(tile,col);
  homeTileCount++;
 }

 EditText input(String hint,String val){
  return input(body, hint, val);
 }
 EditText input(LinearLayout parent, String hint, String val){
  TextView label=text(hint,15);label.setTypeface(null,Typeface.BOLD);
  label.setTextColor(0xfff0f9ff);
  addTextPanel(parent, label, 0xff19253f, 0xff254965, 0xff627ea7);
  EditText e=new EditText(this);e.setText(val);e.setHint(hint);
  e.setTextSize(17);e.setPadding(dp(12),dp(12),dp(12),dp(12));
  e.setTextColor(0xffeffaff);
  e.setHintTextColor(0xffb8cde1);
  e.setBackground(rgbPanel(0xff162440, 0xff223c59, 0xff5684a4));
  e.setOnFocusChangeListener((view, focused) -> {
   e.setBackground(focused
    ? rgbPanel(0xff123649, 0xff175865, 0xff56ffe1)
    : rgbPanel(0xff162440, 0xff223c59, 0xff5684a4));
   e.setShadowLayer(focused ? dp(4) : 0, 0, 0, 0xff4eeacc);
   if (InterfaceMotion.enabled(this)) {
    e.animate().translationZ(dp(focused ? 5 : 0)).setDuration(220).setInterpolator(InterfaceMotion.ARRIVE).start();
   } else {
    e.setTranslationZ(dp(focused ? 5 : 0));
   }
  });
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(55));
  p.setMargins(0,dp(6),0,dp(6));parent.addView(e,p);return e;
 }
 int val(EditText e){return Integer.parseInt(e.getText().toString().trim());}
 void result(String s){
  TextView t=text(s,16);t.setTextIsSelectable(true);
  t.setTextColor(0xffeffaff);
  addTextPanel(t, 0xff14233e, 0xff285575, 0xff4ecade);
  reveal(t, 0);
 }
 void bad(){Toast.makeText(this,"Ölçü veya adet hatalı",Toast.LENGTH_LONG).show();}
 @Override public void onCreate(Bundle state) {
  super.onCreate(state);
  WorkshopDiagnostics.install();
  if (!isAuditFixture()&&android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 91);
  getWindow().setStatusBarColor(0xff0b1925);
  getWindow().setNavigationBarColor(0xff081620);
  getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  rememberSlideNotification(getIntent());
  clock = new WorkshopClock(this);
  clock.refresh();
  if (state != null) {
   String cachedPdf = state.getString("pendingTemaPdf");
   if (cachedPdf != null && cachedPdf.startsWith("tema_pdf_") && cachedPdf.equals(new java.io.File(cachedPdf).getName())) {
    java.io.File candidate = new java.io.File(getCacheDir(), cachedPdf);
    if (candidate.isFile()) pendingTemaPdf = candidate;
   }
  }
  for (TemaCatalog.Series series : TemaCatalog.Series.values()) {
   TemaWorkshop workshop = new TemaWorkshop(this, series);
   temaWorkshops.put(series, workshop);
   Bundle saved = state == null ? null : state.getBundle("workshop." + series.name());
   if (saved == null && state != null) {
    int[] legacy = state.getIntArray("temaSelection");
    if (legacy != null && legacy.length > 0 && legacy[0] == series.ordinal()) saved = state;
   }
   if (workshop.restoreState(saved)) temaWorkshop = workshop;
  }
  if(temaWorkshop==null) {
   home();
   if(state==null&&getPreferences(MODE_PRIVATE).getBoolean("drawing.resume",false)) {
    getPreferences(MODE_PRIVATE).edit().remove("drawing.resume").apply();
    continueDrawing();
   }
  }
 }
 @Override protected void onSaveInstanceState(Bundle out) {
  super.onSaveInstanceState(out);
  if (pendingTemaPdf != null) out.putString("pendingTemaPdf", pendingTemaPdf.getName());
  for (Map.Entry<TemaCatalog.Series, TemaWorkshop> entry : temaWorkshops.entrySet()) {
   Bundle workshop = new Bundle();
   entry.getValue().saveState(workshop);
   out.putBundle("workshop." + entry.getKey().name(), workshop);
  }
 }
 @Override protected void onResume() {
  super.onResume();
  if(!isAuditFixture())AccessGate.resume(this);
  if (!isAuditFixture()&&!musicStarted && WorkshopMusic.enabled(this)) {
   musicStarted = true;
   WorkshopMusic.setEnabled(this, true);
  }
  updateMusicButton();
  screenResumed = true;
  clock.refresh();
  updateHomeClock();
  InterfaceMotion.redraw(root);
  refreshWorkspaceBackdrop();
 }
 void refreshWorkspaceBackdrop() {
  if(backdrop!=null)backdrop.setActive(false);
  if(screenResumed)openPendingSlideNotification();
 }
 @Override protected void onPause() {
  AccessGate.pause(this);
  screenResumed = false;
  clockHandler.removeCallbacks(clockTick);
  if (backdrop != null) backdrop.setActive(false);
  if (savePhotoReview != null) savePhotoReview.run();
  if (temaWorkshop != null) temaWorkshop.flushDrawing();
  super.onPause();
 }
 @Override protected void onDestroy() {
  finishGeminiScan();
  AccessGate.destroy(this);
  if (compositeWorkspace != null) {
   root.removeView(compositeWorkspace);
   compositeWorkspace.destroy();
   compositeWorkspace = null;
  }
  if (backdrop != null) backdrop.setActive(false);
  clockHandler.removeCallbacks(clockTick);
  super.onDestroy();
 }
 @Override public void onBackPressed(){
  audit().event("back","");
  if (photoBatchRunning) {
   Toast.makeText(this, "Fotoğraflar okunuyor, lütfen bekleyin.", Toast.LENGTH_SHORT).show();
   return;
  }
  if (savePhotoReview != null) savePhotoReview.run();
  if (pageBack != null) pageBack.run();
  else home();
 }
 static final String TAM_BALCONY_HISTORY = "Tam Balkon";
 private static final String SLIDE_MASTER_HISTORY = "Sürme İmalat · Slidemaster Twin";
 private static final String PHOTO_HISTORY = "Fotoğraftan kesim optimizasyonu";
 private static final String WORKSPACE_HISTORY = "Çizim çalışma alanı";

 private android.content.SharedPreferences historyStorage() {
  return getSharedPreferences("operation_history", MODE_PRIVATE);
 }

 void saveHistory(String id, String kind, Bundle data, boolean previous) {
  android.content.SharedPreferences prefs = historyStorage();
  if (previous && prefs.contains(id)) return;
  android.os.Parcel parcel = android.os.Parcel.obtain();
  try {
   parcel.writeBundle(data);
   long time = previous ? 0 : System.currentTimeMillis();
   String payload = android.util.Base64.encodeToString(parcel.marshall(), android.util.Base64.NO_WRAP);
   prefs.edit().putString(id, kind + "|" + time + "|" + payload).apply();
  } finally {
   parcel.recycle();
  }
 }

 private void saveFields(String id, String kind, EditText... fields) {
  Bundle data = new Bundle();
  for (int i = 0; i < fields.length; i++) data.putString("f" + i, fields[i].getText().toString());
  saveHistory(id, kind, data, false);
 }

 private void restoreFields(Bundle data, EditText... fields) {
  if (data == null) return;
  for (int i = 0; i < fields.length; i++) {
   if (data.containsKey("f" + i)) fields[i].setText(data.getString("f" + i));
  }
 }

 private static final class HistoryEntry {
  final String id, kind, payload;
  final long time;

  HistoryEntry(String id, Object raw) {
   if (!(raw instanceof String)) throw new IllegalArgumentException("Invalid history entry");
   String[] fields = ((String) raw).split("\\|", 3);
   if (fields.length != 3) throw new IllegalArgumentException("Invalid history entry");
   this.id = id;
   kind = fields[0];
   time = Long.parseLong(fields[1]);
   payload = fields[2];
  }

  Bundle read(ClassLoader loader) {
   android.os.Parcel parcel = android.os.Parcel.obtain();
   try {
    byte[] bytes = android.util.Base64.decode(payload, android.util.Base64.DEFAULT);
    parcel.unmarshall(bytes, 0, bytes.length);
    parcel.setDataPosition(0);
    return parcel.readBundle(loader);
   } finally {
    parcel.recycle();
   }
  }
 }

 private void history() {
  page("İşlem geçmişi");
  android.content.SharedPreferences prefs = historyStorage();
  if (!prefs.getBoolean("positions_imported", false)) {
   for (TemaWorkshop workshop : temaWorkshops.values()) workshop.importPositionHistory();
   tamBalkon().importPositionHistory();
   prefs.edit().putBoolean("positions_imported", true).apply();
  }
  List<HistoryEntry> entries = new ArrayList<>();
  Set<String> currentPositionKeys = new HashSet<>();
  for (Map.Entry<String, ?> item : prefs.getAll().entrySet()) {
   if (item.getKey().equals("positions_imported")) continue;
   if (item.getKey().startsWith("tema:")) currentPositionKeys.add(item.getKey());
   try { entries.add(new HistoryEntry(item.getKey(), item.getValue())); }
   catch (IllegalArgumentException ignored) { }
  }
  entries.sort(Comparator.comparingLong((HistoryEntry item) -> item.time).reversed());
  java.text.SimpleDateFormat date = new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
  int visible = 0;
  for (HistoryEntry entry : entries) {
   Bundle data;
   try { data = entry.read(getClassLoader()); }
   catch (RuntimeException error) { continue; }
   if (data == null) continue;
   String oldPosition = data.getString("temaPositionId");
   if (oldPosition != null) {
    boolean duplicate = false;
    for (TemaCatalog.Series series : TemaCatalog.Series.values()) {
     if (series.label.equals(entry.kind) && currentPositionKeys.contains("tema:" + series.name() + ":" + oldPosition)) {
      duplicate = true;
      prefs.edit().remove(entry.id).apply();
      break;
     }
    }
    if (duplicate) continue;
   }
   visible++;
   String title = data.getString("historyTitle", entry.kind);
   String stamp = entry.time == 0 ? "Önceki kayıt" : date.format(new Date(entry.time));
   LinearLayout card = planCard(body, 0xff172b44, 0xff254662, 0xff597d9b);
   planLabel(card, title + " · " + stamp, 16, Color.WHITE);
   button(card, "Düzenle", () -> {
    try { openHistory(entry, data); }
    catch (RuntimeException error) {
     Toast.makeText(this, "Bu işlem açılamadı.", Toast.LENGTH_LONG).show();
    }
   });
   button(card, "Sil", () -> new AlertDialog.Builder(this).setMessage("Bu işlem geçmişten silinsin mi?")
    .setNegativeButton("Vazgeç", null).setPositiveButton("Sil", (dialog, which) -> {
     prefs.edit().remove(entry.id).apply();
     history();
    }).show());
  }
  if (visible == 0) note("Henüz kayıt yok.");
  button("Ana menü", this::home);
 }

 private void openHistory(HistoryEntry entry, Bundle data) {
  switch (entry.kind) {
   case "Optimizasyon": opt(entry.id, data); return;
   case "Kanat bölme": panels(entry.id, data); return;
   case "Cam m²": glass(entry.id, data); return;
   case PHOTO_HISTORY:
    if (data.getBoolean("albert")) openDealerGate(() -> restorePhotoHistory(entry.id, data));
    else restorePhotoHistory(entry.id, data);
    return;
   case SLIDE_MASTER_HISTORY: openDealerGate(() -> slideMaster().restore(entry.id, data)); return;
   case TAM_BALCONY_HISTORY: openDealerGate(() -> tamBalkon().restoreHistory(data)); return;
   case WORKSPACE_HISTORY: openWorkspaceHistory(entry.id, data); return;
   default:
    for (TemaCatalog.Series series : TemaCatalog.Series.values()) {
     if (series.name().equals(entry.kind) || series.label.equals(entry.kind)) {
      temaWorkshop = temaWorkshops.get(series);
      temaWorkshop.restoreHistory(data);
      return;
     }
    }
  }
 }

 private ProductionBoard productionBoard;

 ProductionBoard production() {
  if (productionBoard == null) productionBoard = new ProductionBoard(this);
  return productionBoard;
 }

 void createFromSurvey(String job, Bitmap bitmap, int width, int height, String notes) {
  TemaCatalog.Series[] systems = TemaCatalog.Series.values();
  String[] names = new String[systems.length];
  for (int i = 0; i < names.length; i++) names[i] = systems[i].displayTitle();
  new AlertDialog.Builder(this).setTitle("Çizim sistemi seç").setItems(names, (dialog, i) -> {
   temaWorkshop = temaWorkshops.get(systems[i]);
   if (temaWorkshop != null) temaWorkshop.createFromSurvey(job, bitmap, width, height, notes);
  }).setNegativeButton("Vazgeç", null).show();
 }

 boolean duplicateProductionPosition(String key, String job) {
  int split = key.indexOf(':');
  if (split < 1 || split == key.length() - 1) return false;
  String module = key.substring(0, split), id = key.substring(split + 1);
  if ("TAM".equals(module)) {
   openDealerGate(() -> tamBalkon().duplicateProductionPosition(id, job));
   return true;
  }
  if ("SLIDE".equals(module)) {
   try {
    HistoryEntry saved = new HistoryEntry(id, historyStorage().getAll().get(id));
    if (!SLIDE_MASTER_HISTORY.equals(saved.kind)) return false;
    Bundle copy = saved.read(getClassLoader());
    String newId = UUID.randomUUID().toString();
    copy.putString("name", copy.getString("name", "Poz") + " (kopya)");
    openDealerGate(() -> {
     production().attach(job, "SLIDE:" + newId, copy.getString("name"));
     saveHistory(newId, SLIDE_MASTER_HISTORY, copy, false);
     slideMaster().restore(newId, copy);
    });
    return true;
   } catch (RuntimeException error) { return false; }
  }
  try {
   TemaWorkshop found = temaWorkshops.get(TemaCatalog.Series.valueOf(module));
   if (found == null) return false;
   return found.duplicateProductionPosition(id, job);
  } catch (IllegalArgumentException error) { return false; }
 }

 boolean openProductionPosition(String key) {
  int split = key.indexOf(':');
  if (split < 1 || split == key.length() - 1) return false;
  String module = key.substring(0, split), id = key.substring(split + 1);
  if (module.equals("TAM")) { openDealerGate(() -> tamBalkon().openProductionPosition(id)); return true; }
  if (module.equals("SLIDE")) {
   try {
    HistoryEntry slide = new HistoryEntry(id, historyStorage().getAll().get(id));
    if (!SLIDE_MASTER_HISTORY.equals(slide.kind)) return false;
    openDealerGate(() -> slideMaster().restore(id, slide.read(getClassLoader())));
    return true;
   } catch (RuntimeException error) { return false; }
  }
  try {
   TemaWorkshop found = temaWorkshops.get(TemaCatalog.Series.valueOf(module));
   if (found == null || !found.openProductionPosition(id)) return false;
   temaWorkshop = found;
   return true;
  } catch (IllegalArgumentException error) { return false; }
 }

 private WorkshopExtras workshopExtras;
 WorkshopExtras extras() {
  if (workshopExtras == null) workshopExtras = new WorkshopExtras(this);
  return workshopExtras;
 }

 org.json.JSONObject workshopPositions() throws org.json.JSONException {
  org.json.JSONObject groups = new org.json.JSONObject();
  for (Map.Entry<TemaCatalog.Series, TemaWorkshop> entry : temaWorkshops.entrySet()) {
   org.json.JSONArray rows = entry.getValue().portablePositions();
   if (rows.length() > 0) groups.put(entry.getKey().name(), rows);
  }
  return new org.json.JSONObject().put("positions", groups).put("tamBalkon", tamBalkon().portablePositions())
   .put("slideMaster", portableSlides());
 }

 private static final String[] SLIDE_PROJECT_TEXT = {"name", "width", "height", "innerWidth",
  "innerHeight", "jointDeduction", "workshopCatalogue"};

 private org.json.JSONArray portableSlides() throws org.json.JSONException {
  org.json.JSONArray rows = new org.json.JSONArray();
  for (Map.Entry<String,?> item : historyStorage().getAll().entrySet()) {
   if (!(item.getValue() instanceof String) || !((String) item.getValue()).startsWith(SLIDE_MASTER_HISTORY + "|")) continue;
   try {
    HistoryEntry entry = new HistoryEntry(item.getKey(), item.getValue());
    Bundle data = entry.read(getClassLoader());
    org.json.JSONObject row = new org.json.JSONObject().put("id", entry.id);
    for (String key : SLIDE_PROJECT_TEXT) row.put(key, data.getString(key, ""));
    rows.put(row.put("panelCount", data.getInt("panelCount", 3)).put("color", data.getInt("color"))
     .put("stackLeft", data.getBoolean("stackLeft")));
   } catch (RuntimeException error) { android.util.Log.w("ProfilX", "Sürme pozu aktarımda okunamadı.", error); }
  }
  return rows;
 }

 private void mergeSlides(org.json.JSONArray rows) throws org.json.JSONException {
  if (rows == null) return;
  if (rows.length() > 2000) throw new org.json.JSONException("Sürme poz sınırı aşıldı.");
  Map<String, String> existing = new HashMap<>();
  org.json.JSONArray saved = portableSlides();
  for (int i = 0; i < saved.length(); i++) {
   org.json.JSONObject row = saved.getJSONObject(i);
   existing.put(row.getString("id"), row.toString());
  }
  for (int i = 0; i < rows.length(); i++) {
   org.json.JSONObject row = rows.getJSONObject(i);
   String id = UUID.fromString(row.getString("id")).toString();
   Bundle data = new Bundle();
   org.json.JSONObject canonical = new org.json.JSONObject().put("id", id);
   for (String key : SLIDE_PROJECT_TEXT) {
    String value = row.optString(key);
    if (value.length() > (key.equals("workshopCatalogue") ? 15000 : 64)) throw new org.json.JSONException("Sürme poz verisi geçersiz.");
    data.putString(key, value);
    canonical.put(key, value);
   }
   int panelCount = Math.max(2, Math.min(4, row.optInt("panelCount", 3)));
   int color = Math.max(0, Math.min(SlideMasterWorkshop.COLORS.length - 1, row.optInt("color")));
   boolean stackLeft = row.optBoolean("stackLeft");
   canonical.put("panelCount", panelCount).put("color", color).put("stackLeft", stackLeft);
   if (canonical.toString().equals(existing.get(id))) continue;
   if (existing.containsKey(id)) {
    id = UUID.nameUUIDFromBytes(canonical.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    if (existing.containsKey(id)) continue;
   }
   data.putInt("panelCount", panelCount);
   data.putInt("color", color);
   data.putBoolean("stackLeft", stackLeft);
   saveSlideMasterHistory(id, data);
   existing.put(id, canonical.toString());
  }
 }

 void mergeWorkshopPositions(org.json.JSONObject payload) throws org.json.JSONException, java.io.IOException {
  org.json.JSONObject groups = payload.getJSONObject("positions");
  Map<TemaWorkshop, List<TemaPosition>> imports = new LinkedHashMap<>();
  for (Map.Entry<TemaCatalog.Series, TemaWorkshop> entry : temaWorkshops.entrySet()) {
   org.json.JSONArray rows = groups.optJSONArray(entry.getKey().name());
   if (rows == null) continue;
   if (rows.length() > 3000) throw new org.json.JSONException("Projedeki poz sayısı çok yüksek.");
   List<TemaPosition> positions = new ArrayList<>();
   for (int i = 0; i < rows.length(); i++) positions.add(TemaPosition.fromPortable(rows.getJSONObject(i), entry.getKey()));
   imports.put(entry.getValue(), positions);
  }
  org.json.JSONArray balcony = payload.optJSONArray("tamBalkon");
  if (balcony != null) tamBalkon().mergePortable(balcony);
  mergeSlides(payload.optJSONArray("slideMaster"));
  for (Map.Entry<TemaWorkshop, List<TemaPosition>> item : imports.entrySet())
   item.getKey().mergePortable(item.getValue(), groups.getJSONArray(item.getKey().seriesName()));
 }

 void markWorkshopSynced(org.json.JSONObject payload) throws org.json.JSONException {
  org.json.JSONObject groups = payload.getJSONObject("positions");
  for (Map.Entry<TemaCatalog.Series, TemaWorkshop> entry : temaWorkshops.entrySet()) {
   org.json.JSONArray rows = groups.optJSONArray(entry.getKey().name());
   if (rows != null) entry.getValue().markSynced(rows);
  }
 }

 interface WorkshopPdf { void write(java.io.OutputStream out) throws java.io.IOException; }

 void exportWorkshopPdf(String name, WorkshopPdf writer) {
  if (preparingTemaPdf || pendingTemaPdf != null) {
   pdfMessage("Önce açık PDF işlemini tamamlayın.");
   return;
  }
  preparingTemaPdf = true;
  new Thread(() -> {
   java.io.File file = null;
   try {
    file = java.io.File.createTempFile("tema_pdf_", ".pdf", getCacheDir());
    try (java.io.OutputStream out = new java.io.FileOutputStream(file)) { writer.write(out); }
   } catch (java.io.IOException | RuntimeException failure) {
    if (file != null) file.delete();
    completePdfWrite(false, name, false);
    return;
   }
   java.io.File prepared = file;
   runOnUiThread(() -> {
    preparingTemaPdf = false;
    if (isFinishing() || isDestroyed()) { prepared.delete(); return; }
    pendingTemaPdf = prepared;
    try {
     startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf")
      .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, name), SAVE_TEMA_PDF);
    } catch (RuntimeException failure) {
     pendingTemaPdf = null;
     prepared.delete();
     pdfMessage("PDF kaydetme ekranı açılamadı.");
    }
   });
  }, "atolye-pdf").start();
 }

 void workshopCutSource(String name, List<TemaCutBatch.Line> lines, int stock, int kerf, String color, Runnable back) {
  try {
   TemaCutBatch.Result packed = TemaCutBatch.pack(Collections.singletonMap(name, lines), stock, kerf, color, extras().remnants());
   extras().cutMode(name, packed, kerf, color, back);
  } catch (IllegalArgumentException error) { pdfMessage(error.getMessage()); }
 }

 private TemaCutBatch.Result workshopPhotoPlan(String name, Map<ProfileCutPlan,List<CutPacking.Bar>> packed,
                                                int kerf, String color) {
  TemaCutBatch.Result combined = new TemaCutBatch.Result();
  List<WorkshopStock.Remnant> available = extras().remnants();
  for (Map.Entry<ProfileCutPlan,List<CutPacking.Bar>> entry : packed.entrySet()) {
   ProfileCutPlan group = entry.getKey();
   String code = group.code.isEmpty() ? group.name : group.code;
   List<TemaCutBatch.Line> lines = new ArrayList<>();
   for (int piece : group.pieces) lines.add(new TemaCutBatch.Line(code, group.name, piece, 1, ""));
   TemaCutBatch.Result result = TemaCutBatch.pack(Collections.singletonMap(name, lines), group.stock, kerf,
    color, available);
   for (TemaCutBatch.Profile profile : result.profiles.values()) {
    for (TemaCutBatch.Bar bar : profile.bars) if (bar.remnant != null)
     available.removeIf(remnant -> remnant.id.equals(bar.remnant.id));
    TemaCutBatch.Profile target = combined.profiles.computeIfAbsent(profile.key, key -> new TemaCutBatch.Profile(key, profile.label));
    target.bars.addAll(profile.bars);
   }
   combined.pieceCount += result.pieceCount;
   combined.barCount += result.barCount;
   combined.net += result.net;
   combined.remaining += result.remaining;
  }
  return combined;
 }

 private void pickWorkshopColor(String title, java.util.function.Consumer<String> selected) {
  EditText color = new EditText(this);
  color.setHint("Renk");
  new AlertDialog.Builder(this).setTitle(title).setView(color).setNegativeButton("Vazgeç", null)
   .setPositiveButton("Aç", (d, i) -> selected.accept(color.getText().toString().trim())).show();
 }

 List<Runnable> workshopDrawings(String name, List<String> labels) {
  List<Runnable> found = new ArrayList<>();
  for (TemaWorkshop workshop : temaWorkshops.values()) if (workshop.hasWorkshopDrawing(name)) {
   labels.add(workshop.seriesLabel());
   found.add(() -> workshop.openWorkshopDrawing(name));
  }
  return found;
 }

 boolean fieldDrawingMode() { return getPreferences(MODE_PRIVATE).getBoolean("drawing.fieldMode",false); }

 void toggleFieldDrawingMode() {
  getPreferences(MODE_PRIVATE).edit().putBoolean("drawing.fieldMode",!fieldDrawingMode()).apply();
 }

 void rememberActiveDrawing(String series,String id) {
  getPreferences(MODE_PRIVATE).edit().putString("drawing.lastSeries",series).putString("drawing.lastId",id)
   .putBoolean("drawing.resume",true).apply();
 }

 void finishActiveDrawing(String series,String id) {
  android.content.SharedPreferences prefs=getPreferences(MODE_PRIVATE);
  if(!isChangingConfigurations()&&!isFinishing()&&series.equals(prefs.getString("drawing.lastSeries",""))
   &&id.equals(prefs.getString("drawing.lastId","")))prefs.edit().remove("drawing.resume").apply();
 }

 private void continueDrawing() {
  String series=getPreferences(MODE_PRIVATE).getString("drawing.lastSeries","");
  String id=getPreferences(MODE_PRIVATE).getString("drawing.lastId","");
  if (!openProductionPosition(series+":"+id)) pdfMessage("Son çizim taslağı bulunamadı.");
 }

 TemaWorkshop drawingWorkshop(TemaCatalog.Series series) { return temaWorkshops.get(series); }

 void openReviewedDrawing(TemaCatalog.Series series,String id) {
  temaWorkshop=temaWorkshops.get(series);
  if(temaWorkshop!=null)temaWorkshop.openProductionPosition(id);
 }

 void home(){
  page(getApplicationInfo().loadLabel(getPackageManager()).toString(), true);
  body.addView(new InterfaceMotion.BeatStrip(this),new LinearLayout.LayoutParams(-1,dp(14)));
  homeSearch();
  homeSection("Atölye");
  if (!getPreferences(MODE_PRIVATE).getString("drawing.lastId","").isEmpty())
   homeButton("Son çizim taslağına devam et",android.R.drawable.ic_menu_edit,WorkshopActions.Tone.EDIT,0xff70eadd,this::continueDrawing);
  homeButton("İmalat iş panosu", android.R.drawable.ic_menu_agenda, WorkshopActions.Tone.PRODUCTION, 0xffffd48f, () -> production().board());
  homeButton("Atölye araçları", android.R.drawable.ic_menu_manage, WorkshopActions.Tone.PRIMARY, 0xff70eadd, () -> extras().home());
  homeButton("İşlem geçmişi", android.R.drawable.ic_menu_recent_history, WorkshopActions.Tone.NAVIGATION, 0xffa9c4e1, this::history);
  homeSection("İmalat sistemleri");
  temaMenu(TemaCatalog.Series.ALDOKS);
  temaMenu(TemaCatalog.Series.C60);
  auditTile("home.thermal","Isı Yalıtım Sistemleri İmalat", android.R.drawable.ic_menu_agenda,
   WorkshopActions.Tone.PRODUCTION, 0xff70e7e0, this::openInsulatedSystems);
  auditTile("home.pvc","PVC Doğrama İmalat", android.R.drawable.ic_menu_crop,
   WorkshopActions.Tone.PRODUCTION, 0xff74d7ff, this::openPvcSystems);
  auditTile("home.balcony","Cam Balkon İmalatları", android.R.drawable.ic_menu_crop,
   WorkshopActions.Tone.PRODUCTION, 0xff70e7e0, this::openBalconySystems);
  homeButton("Albert Genau İmalat Kesim Listesi",android.R.drawable.ic_lock_lock,WorkshopActions.Tone.PRODUCTION,0xffffd192,this::openDealerGate);
  homeSection("Çizim ve hesap araçları");
  homeButton("Fotoğraftan kesim listesi oku", android.R.drawable.ic_menu_camera, WorkshopActions.Tone.IMPORT, 0xff96c0ff,
   () -> showPhotoActions(generalReview, this::home));
  auditTile("home.composite","Kompozit Fire Optimizasyonu", android.R.drawable.ic_menu_sort_by_size,
   WorkshopActions.Tone.PRIMARY, 0xff70eadd, this::openCompositeWorkspace);
  homeButton("Profil kesim optimizasyonu", android.R.drawable.ic_menu_sort_by_size, WorkshopActions.Tone.PRIMARY, 0xff6bedae, this::opt);
  homeButton("Motor kumanda tanıtımları", android.R.drawable.ic_lock_lock,
   WorkshopActions.Tone.DOCUMENT, 0xffffd192, this::openMotorGate);
  homeButton("Cam m² hesaplama",android.R.drawable.ic_menu_crop,WorkshopActions.Tone.EDIT,0xffd7b7ff,this::glass);
  homeButton("Görünüm ve efektler",android.R.drawable.ic_menu_preferences,WorkshopActions.Tone.NAVIGATION,0xffa9d8d5,this::appearance);

 }

 private void appearance() {
  page("Görünüm ve efektler");
  pageBack=this::home;
  note("Ana menü arka planı");
  BalconyBackdrop.HomeStyle background = BalconyBackdrop.HomeStyle.saved(this);
  for (BalconyBackdrop.HomeStyle style : BalconyBackdrop.HomeStyle.values()) {
   appearanceOption(style.label, style == background, () -> {
    style.save(this);
    appearance();
   });
  }
  note("Hareket efektleri");
  InterfaceMotion.Mode motion = InterfaceMotion.mode(this);
  appearanceOption("Canlı · Hareketli giriş ve müziğe uyumlu RGB", motion == InterfaceMotion.Mode.LIVE,
   () -> changeMotion(InterfaceMotion.Mode.LIVE));
  appearanceOption("Yumuşak · Kısa buton ve ekran animasyonları", motion == InterfaceMotion.Mode.SOFT,
   () -> changeMotion(InterfaceMotion.Mode.SOFT));
  appearanceOption("Kapalı · Sabit görünüm", motion == InterfaceMotion.Mode.STILL,
   () -> changeMotion(InterfaceMotion.Mode.STILL));
  button("Ana menüye dön",this::home);
 }

 private void appearanceOption(String label, boolean selected, Runnable change) {
  Button option = button(selected ? "✓  " + label : label, change);
  WorkshopActions.style(this, option, selected ? WorkshopActions.Tone.ACTIVE : WorkshopActions.Tone.NAVIGATION);
  option.setSelected(selected);
  if (selected) option.setContentDescription(label);
 }

 private void changeMotion(InterfaceMotion.Mode mode) {
  InterfaceMotion.setMode(this,mode);
  appearance();
 }

 private void openUsageGuide(String query) {
  page("Uygulama kullanım kılavuzu");
  pageBack = this::home;
  EditText question = input("Uygulama hakkında soru sor", query);
  question.setHint("Örnek: Fotoğraftan toplu PDF nasıl alırım?");
  question.setSingleLine(true);
  question.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(240)});
  question.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
  Runnable search = () -> {
   String q = question.getText().toString().trim();
   if (q.isEmpty()) { question.setError("Uygulamayla ilgili bir soru yaz."); return; }
   android.view.inputmethod.InputMethodManager keyboard =
    (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
   if (keyboard != null) keyboard.hideSoftInputFromWindow(question.getWindowToken(), 0);
   openUsageGuide(q);
  };
  question.setOnEditorActionListener((field, action, event) -> {
   if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) return false;
   search.run();
   return true;
  });
  button("Yanıtı bul", search);
  if (!query.isEmpty()) {
   List<UsageGuide.Topic> results = UsageGuide.find(query);
   if (results.isEmpty()) note("Kılavuzda eşleşme bulunamadı. Özelliğin adını veya aşağıdaki klasörlerden birini seç.");
   else for (UsageGuide.Topic topic : results) {
    note(topic.title + "\n" + topic.answer);
    button(topic.title + " · Ekrana git", () -> openGuideDestination(topic));
   }
  }
  for (UsageGuide.Folder folder : UsageGuide.Folder.values()) {
   homeButton(folder.title, android.R.drawable.ic_menu_agenda, WorkshopActions.Tone.DOCUMENT, 0xffa1eae7,
    () -> openGuideFolder(folder, query));
  }
  button("Ana menü", this::home);
 }

 private void openGuideFolder(UsageGuide.Folder folder, String query) {
  page("Kılavuz · " + folder.title);
  pageBack = () -> openUsageGuide(query);
  for (UsageGuide.Topic topic : UsageGuide.Topic.values()) {
   if (topic.folder != folder) continue;
   button(topic.title, () -> {
    page(topic.title);
    pageBack = () -> openGuideFolder(folder, query);
    note(topic.answer);
    button("İlgili ekranı aç", () -> openGuideDestination(topic));
    button("Klasöre dön", () -> openGuideFolder(folder, query));
   });
  }
  button("Kılavuza dön", () -> openUsageGuide(query));
 }

 private void openGuideDestination(UsageGuide.Topic topic) {
  switch (topic) {
   case ALDOX: chooseBrand(TemaCatalog.Series.ALDOKS, this::openSavedWorkshop); break;
   case C60: chooseBrand(TemaCatalog.Series.C60, this::openSavedWorkshop); break;
   case THERMAL: openInsulatedSystems(); break;
   case PVC: openPvcSystems(); break;
   case BALCONY: openBalconySystems(); break;
   case ALBERT: openDealerGate(); break;
   case PHOTO_LIST: case GEMINI: case EXPORT: showPhotoActions(generalReview, this::home); break;
   case STOCK: opt(); break;
   case COMPOSITE: openCompositeWorkspace(); break;
   case GLASS: glass(); break;
   case MOTOR: openMotorGate(); break;
   case HISTORY: history(); break;
   case ACCESS: AccessGate.accountAction(this).run(); break;
   case MUSIC: home(); break;
  }
 }

 private void openCompositeWorkspace() {
  openDrawingWorkspace("Kompozit Fire Optimizasyonu", "opt", this::home);
 }

 private void openDrawingWorkspace(String title, String mode, Runnable back) {
  openDrawingWorkspace(title, mode, back, null, null);
 }

 private void openDrawingWorkspace(String title, String mode, Runnable back, String entryId, String state) {
  auditPage(title,UiAuditRules.WORKSPACE);
  pageBack=back;
  try {
   compositeWorkspace = new CompositeWorkspace(this, mode, entryId, state);
   root.removeView((View) body.getParent());
   root.getChildAt(0).setVisibility(View.GONE);
   LinearLayout tools=new LinearLayout(this);
   tools.setGravity(Gravity.CENTER_VERTICAL);
   root.addView(tools,new LinearLayout.LayoutParams(-1,-2));
   Button backControl=new Button(this);
   backControl.setText("Geri");backControl.setAllCaps(false);
   WorkshopActions.style(this,backControl,WorkshopActions.Tone.NAVIGATION);
   tools.addView(backControl,new LinearLayout.LayoutParams(-2,dp(48)));
   audit().bind("workspace.back",backControl,this::onBackPressed);
   TextView heading=text(title,16);heading.setTextColor(Color.WHITE);
   tools.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
   Button report=new Button(this);
   report.setText("?");report.setContentDescription("Ekran sorunu bildir");
   WorkshopActions.style(this,report,WorkshopActions.Tone.DOCUMENT);
   tools.addView(report,new LinearLayout.LayoutParams(-2,dp(48)));
   audit().bind("audit.report",report,()->audit().report());
   root.addView(compositeWorkspace,new LinearLayout.LayoutParams(-1,0,1));
  } catch (java.io.IOException error) {
   note("Çizim çalışma alanı açılamadı.");
   auditButton("workspace.back","Geri",back);
  }
 }

 void saveWorkspaceHistory(String id, String mode, String state) {
  Bundle data = new Bundle();
  data.putString("mode", mode);
  data.putString("state", state);
  data.putString("historyTitle", workspaceHistoryTitle(mode));
  saveHistory("web:" + id, WORKSPACE_HISTORY, data, false);
 }

 private void openWorkspaceHistory(String id, Bundle data) {
  String mode = data.getString("mode");
  openDrawingWorkspace(workspaceHistoryTitle(mode), mode, this::history,
   id.substring("web:".length()), data.getString("state"));
 }

 private static String workspaceHistoryTitle(String mode) {
  switch (mode) {
   case "draw": return "Kompozit çizimi";
   case "opt": return "Kompozit kesim planı";
   case "balcony": return "Cam Balkon çizimi";
   case "pvc": return "PVC Doğrama çizimi";
   case "thermal": return "Isı Yalıtımlı Doğrama çizimi";
   default: throw new IllegalArgumentException("Çalışma alanı bulunamadı.");
  }
 }

 private void homeSearch() {
  EditText search = input("Ne yapmak istiyorsun?", "");
  search.setSingleLine(true);
  search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
  LinearLayout results = new LinearLayout(this);
  results.setOrientation(LinearLayout.VERTICAL);
  body.addView(results);
  String[] labels = {"ALDOX · Kendin çiz", "C60 · Kendin çiz", "ALDOX · Çizim fotoğrafı tara",
   "C60 · Çizim fotoğrafı tara", "Fotoğraftan kesim listesi oku", "Profil kesim optimizasyonu",
   "Cam m² hesaplama", "İşlem geçmişi", "Motor kumanda tanıtımları", "Albert Genau imalat"};
  String drawingKeywords = "kasa kanat profil açı derece 45 90 imalat pdf çizim tema asistal saray asaş etek";
  String scanKeywords = "fotoğrafla kağıt resim el yazısı eskiz ölçü al kamera tema asistal saray asaş";
  String[] keywords = {drawingKeywords + " aldoks al45", drawingKeywords + " rw60",
   scanKeywords + " aldoks al45", scanKeywords + " rw60",
   "liste tarama kamera ocr", "fire stok testere hesap", "cam metrekare alan", "kayıt geçmiş",
   "motor kumanda şifre", "albert bayi kesim listesi"};
  Runnable[] routes = {() -> openSearchTema(TemaCatalog.Series.ALDOKS, false),
   () -> openSearchTema(TemaCatalog.Series.C60, false), () -> openSearchTema(TemaCatalog.Series.ALDOKS, true),
   () -> openSearchTema(TemaCatalog.Series.C60, true), () -> showPhotoActions(generalReview, this::home), this::opt,
   this::glass, this::history, this::openMotorGate, this::openDealerGate};
  List<Runnable> matches = new ArrayList<>();
  search.addTextChangedListener(new android.text.TextWatcher() {
   @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
   @Override public void afterTextChanged(android.text.Editable s) {}
   @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
    results.removeAllViews();
    matches.clear();
    String query = searchText(s.toString()).trim();
    if (query.isEmpty()) return;
    String[] words = query.split("\\s+");
    for (int i = 0; i < labels.length; i++) {
     String terms = searchText(labels[i] + " " + keywords[i]);
     boolean match = true;
     for (String word : words) if (!terms.contains(word)) { match = false; break; }
     if (!match) continue;
     Runnable route = routes[i];
     matches.add(route);
     Button result = new Button(MainActivity.this);
     result.setText(labels[i]);
     result.setAllCaps(false);
     WorkshopActions.style(MainActivity.this, result, WorkshopActions.Tone.NAVIGATION);
     results.addView(result, new LinearLayout.LayoutParams(-1, dp(48)));
     result.setOnClickListener(v -> route.run());
    }
    if (matches.isEmpty()) planLabel(results, "Sonuç bulunamadı", 14, 0xffd2e8f4);
   }
  });
  search.setOnEditorActionListener((v, action, event) -> {
   if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH || matches.size() != 1) return false;
   matches.get(0).run();
   return true;
  });
 }

 private static String searchText(String value) {
  return java.text.Normalizer.normalize(value.toLowerCase(Locale.ROOT).replace('ı', 'i'),
   java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
 }

 private void openSearchTema(TemaCatalog.Series series, boolean scan) {
  if (series == TemaCatalog.Series.C60 || series == TemaCatalog.Series.ALDOKS) {
   chooseBrand(series, selected -> { temaWorkshop = temaWorkshops.get(selected); if (scan) temaWorkshop.openDrawingScan(); else temaWorkshop.openNewDrawing(); });
   return;
  }
  temaWorkshop = temaWorkshops.get(series);
  if (scan) temaWorkshop.openDrawingScan();
  else temaWorkshop.openNewDrawing();
 }

 private void openMotorGate() {
  page("Motor kumanda tanıtımları");
  LinearLayout card = planCard(body, 0xff162b40, 0xff24445b, 0xff93daea);
  planLabel(card, "Kilitli klasör", 23, 0xffe5faff);
  EditText password = input(card, "Klasör şifresi", "");
  password.setSingleLine(true);
  password.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
  password.setSaveEnabled(false);
  if (android.os.Build.VERSION.SDK_INT >= 26) password.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  CheckBox visible = new CheckBox(this);
  visible.setText("Şifreyi göster");
  visible.setTextColor(0xffe5faff);
  card.addView(visible);
  visible.setOnCheckedChangeListener((view, checked) -> {
   password.setTransformationMethod(checked ? null : android.text.method.PasswordTransformationMethod.getInstance());
   password.setSelection(password.length());
  });
  button("Klasörü aç", () -> {
   if (!AlbertDealerAccess.accepts(password.getText(), BuildConfig.FOLDER_GATE_SHA256)) {
    password.setError("Şifre yanlış");
    return;
   }
   page("Motor kumanda tanıtımları");
   note("Saha notlarıdır. Motor modelini ve resmi üretici kılavuzunu doğrulayın. Hareket alanını boş tutun.");
   button("Albert Genau – Eski Sistem", () -> {
    page("Albert Genau – Eski Sistem");
    note("Yalnız uyumlu motor modellerinde uygulayın; hareket alanını boş tutun.");
    button("Kumanda sıfırlama", () -> new android.app.AlertDialog.Builder(this).setTitle("Kumanda sıfırlama").setMessage("1. Elektriği kes.\n\n2. 10 saniye bekle.\n\n3. Elektriği tekrar ver.\n\n4. Üç tuşa aynı anda 5 saniye bas.\n\n5. Motor kısa hareket yapınca arka tuşa basılı tut.\n\n6. Motor tekrar hareket edince fişi çek.\n\n7. Tanıtma aşamasına geç.").setPositiveButton("Kapat", null).show());
    button("Kumanda tanıtma", () -> new android.app.AlertDialog.Builder(this).setTitle("Kumanda tanıtma").setMessage("1. Albert tanıtma kumandasını kullan.\n\n2. Aşağı ve Alt-Üst tuşlarına bas.\n\n3. Alt-Üst seç.\n\n4. Tanıtmayı tamamla.").setPositiveButton("Kapat", null).show());
    button("Alt limit", () -> new android.app.AlertDialog.Builder(this).setTitle("Alt limit").setMessage("1. Sistemi alt noktaya indir.\n\n2. Üst ve alt tuşa bas, onay sesini bekle.\n\n3. Orta tuşa basılı tut, onay sesini bekle.").setPositiveButton("Kapat", null).show());
    button("Üst limit", () -> new android.app.AlertDialog.Builder(this).setTitle("Üst limit").setMessage("1. Sistemi üst noktaya çıkar.\n\n2. Orta tuşa bas, onay sesini bekle.").setPositiveButton("Kapat", null).show());
    button("Son kontrol", () -> new android.app.AlertDialog.Builder(this).setTitle("Son kontrol").setMessage("1. Yukarı ve aşağı hareketleri ve durma noktalarını kontrol et.").setPositiveButton("Kapat", null).show());
   });
   button("Albert Genau – Güncel Sistem", () -> {
    page("Albert Genau – Güncel Sistem");
    note("Yalnız uyumlu motor modellerinde uygulayın; hareket alanını boş tutun.");
    button("Kumanda tanıtma", () -> new android.app.AlertDialog.Builder(this).setTitle("Kumanda tanıtma").setMessage("1. Elektrik ver.\n\n2. Alt ve üst tuşlara aynı anda bas.\n\n3. Onay sesini bekle.").setPositiveButton("Kapat", null).show());
    button("Motor yönü", () -> new android.app.AlertDialog.Builder(this).setTitle("Motor yönü").setMessage("1. Yönü kontrol et.\n\n2. Yanlışsa orta tuşa onay sesi gelene kadar bas.\n\n3. Yönü tekrar kontrol et.").setPositiveButton("Kapat", null).show());
    button("Üst limit", () -> new android.app.AlertDialog.Builder(this).setTitle("Üst limit").setMessage("1. Camı üst noktaya getir.\n\n2. Orta tuşa onay sesi gelene kadar bas.\n\n3. Ses gelmezse P2 tuşuna onay sesi gelene kadar bas.").setPositiveButton("Kapat", null).show());
    button("Alt limit", () -> new android.app.AlertDialog.Builder(this).setTitle("Alt limit").setMessage("1. Camı alt noktaya getir.\n\n2. Orta tuşa onay sesi gelene kadar bas.\n\n3. Ses gelmezse P2 tuşuna onay sesi gelene kadar bas.").setPositiveButton("Kapat", null).show());
    button("Sistem kontrolü", () -> new android.app.AlertDialog.Builder(this).setTitle("Sistem kontrolü").setMessage("1. Yönü ve iki limiti kontrol et.").setPositiveButton("Kapat", null).show());
    button("Üst limit sıfırlama", () -> new android.app.AlertDialog.Builder(this).setTitle("Üst limit sıfırlama").setMessage("1. Üst ve orta tuşa 7 saniye bas.\n\n2. Üst ve alt tuşa 7 saniye bas, onay sesini bekle.\n\n3. Üst noktaya getir.\n\n4. Orta tuşa, ses gelmezse P2 tuşuna onay sesi gelene kadar bas.\n\n5. Üst limiti kontrol et.").setPositiveButton("Kapat", null).show());
   });
   button("Somfy RTS", () -> {
    page("Somfy RTS");
    note("Yalnız uyumlu motor modellerinde uygulayın; hareket alanını boş tutun.");
    button("İlk kurulumda ters yön", () -> new android.app.AlertDialog.Builder(this).setTitle("İlk kurulumda ters yön").setMessage("1. Programlama modunda yukarı tuşuyla yönü kontrol et.\n\n2. Tersse MY tuşuna yaklaşık 2 saniye bas.\n\n3. Kısa hareketten sonra bırak.\n\n4. Yönü kontrol et.").setPositiveButton("Kapat", null).show());
    button("Sonradan yön değiştirme", () -> new android.app.AlertDialog.Builder(this).setTitle("Sonradan yön değiştirme").setMessage("1. Motoru iki limit arasına getir.\n\n2. Yukarı ve aşağı tuşlarına kısa hareket olana kadar bas.\n\n3. MY tuşuna kısa hareket olana kadar bas.\n\n4. Yönü kontrol et.").setPositiveButton("Kapat", null).show());
    button("Komple sıfırlama", () -> new android.app.AlertDialog.Builder(this).setTitle("Komple sıfırlama").setMessage("1. Sadece ilgili motorun elektriğini 2 saniye kes.\n\n2. Elektriği ver, 8 saniye bekle.\n\n3. 2 saniye tekrar kes.\n\n4. Elektriği ver.\n\n5. PROG tuşuna yaklaşık 7 saniye bas.\n\n6. İkinci kısa hareketten sonra bırak.").setPositiveButton("Kapat", null).show());
    button("Limit tanıtma", () -> new android.app.AlertDialog.Builder(this).setTitle("Limit tanıtma").setMessage("1. Yukarı ve aşağı tuşlarına birlikte bas.\n\n2. Yönü kontrol et.\n\n3. Üst noktaya getir.\n\n4. MY ve aşağı tuşlarına birlikte bas.\n\n5. Alt noktada MY ile durdur.\n\n6. MY ve yukarı tuşlarına birlikte bas.\n\n7. Üst noktada MY tuşuna kısa hareket olana kadar bas.\n\n8. PROG tuşuna kısa bas.").setPositiveButton("Kapat", null).show());
    button("Üst limit değiştirme", () -> new android.app.AlertDialog.Builder(this).setTitle("Üst limit değiştirme").setMessage("1. Mevcut üst limite getir.\n\n2. Yukarı ve aşağı tuşlarına kısa hareket olana kadar bas.\n\n3. Yeni konumu ayarla.\n\n4. MY tuşuna kısa hareket olana kadar bas.").setPositiveButton("Kapat", null).show());
    button("Alt limit değiştirme", () -> new android.app.AlertDialog.Builder(this).setTitle("Alt limit değiştirme").setMessage("1. Mevcut alt limite getir.\n\n2. Yukarı ve aşağı tuşlarına kısa hareket olana kadar bas.\n\n3. Yeni konumu ayarla.\n\n4. MY tuşuna kısa hareket olana kadar bas.").setPositiveButton("Kapat", null).show());
   });

  });
 }

 private void chooseBrand(TemaCatalog.Series series, java.util.function.Consumer<TemaCatalog.Series> action) {
  boolean c60 = series == TemaCatalog.Series.C60;
  TemaCatalog.Series[] choices = {
   series,
   c60 ? TemaCatalog.Series.ASISTAL_C60 : TemaCatalog.Series.ASISTAL_AL45,
   c60 ? TemaCatalog.Series.SARAY_C60 : TemaCatalog.Series.SARAY_ALDOKS,
   c60 ? TemaCatalog.Series.ASAS_RW60 : TemaCatalog.Series.ASAS_ALDOKS
  };
  String[] labels = new String[choices.length];
  for (int i = 0; i < choices.length; i++) labels[i] = choices[i].displayTitle();
  new android.app.AlertDialog.Builder(this)
   .setTitle(c60 ? "C60 · Marka seçin" : "ALDOX · Marka seçin")
   .setItems(labels, (dialog, index) -> action.accept(choices[index]))
   .show();
 }

 void openInsulatedSystems() {
  auditPage("Isı Yalıtım Sistemleri İmalat",UiAuditRules.THERMAL);
  pageBack = this::home;
  auditTile("thermal.drawing","Çizim ve İmalat", android.R.drawable.ic_menu_crop, WorkshopActions.Tone.PRIMARY,
   0xff70e7e0, () -> openDrawingWorkspace("Isı Yalıtımlı Doğrama", "thermal", this::openInsulatedSystems));
  savedWorkshopButton(TemaCatalog.Series.ASAS_RST116, TemaCatalog.Series.ASAS_RWT55, TemaCatalog.Series.ASAS_RWT64);
  auditButton("nav.home","Ana menü",this::home);
 }

 void openPvcSystems() {
  auditPage("PVC Doğrama İmalat",UiAuditRules.PVC);
  pageBack = this::home;
  auditTile("pvc.drawing","Çizim ve İmalat",android.R.drawable.ic_menu_crop,WorkshopActions.Tone.PRIMARY,
   0xff70e7e0, () -> openDrawingWorkspace("PVC Doğrama", "pvc", this::openPvcSystems));
  auditTile("pvc.photo","Fotoğraftan Çizim Oku · Zendow", android.R.drawable.ic_menu_camera, WorkshopActions.Tone.IMPORT,
   0xff96c0ff, () -> {
    temaWorkshop = temaWorkshops.get(TemaCatalog.Series.ZENDOW70);
    temaWorkshop.openDrawingScan();
   });
  auditButton("pvc.scan","Gemini ile çizim tara · Zendow", () -> {
   temaWorkshop = temaWorkshops.get(TemaCatalog.Series.ZENDOW70);
   temaWorkshop.open();
   temaWorkshop.pickGeminiDrawing();
  });
  savedWorkshopButton(TemaCatalog.Series.ZENDOW70);
  auditButton("nav.home","Ana menü",this::home);
 }

 void openBalconySystems() {
  auditPage("Cam Balkon İmalatları",UiAuditRules.BALCONY);
  pageBack = this::home;
  auditTile("balcony.drawing","Çizim ve İmalat",android.R.drawable.ic_menu_crop,WorkshopActions.Tone.PRIMARY,
   0xff70e7e0, () -> openDrawingWorkspace("Cam Balkon Çizimi", "balcony", this::openBalconySystems));
  auditButton("balcony.albert","Albert Genau imalatları",()->{
   albertBack=this::openBalconySystems;
   openDealerGate(this::openAlbertReports);
  });
  savedWorkshopButton(TemaCatalog.Series.AB40, TemaCatalog.Series.AB40T, TemaCatalog.Series.RFG46_PLUS);
  auditButton("nav.home","Ana menü",this::home);
 }

 private void savedWorkshopButton(TemaCatalog.Series... choices) {
  homeButton("Kayıtlı pozlar", android.R.drawable.ic_menu_manage, WorkshopActions.Tone.DOCUMENT,
   0xff96c0ff, () -> {
    if (choices.length == 1) {
     openSavedWorkshop(choices[0]);
     return;
    }
    String[] labels = new String[choices.length];
    for (int i = 0; i < choices.length; i++) labels[i] = choices[i].displayTitle();
    new android.app.AlertDialog.Builder(this).setTitle("Kayıtlı pozlar · Marka ve seri")
     .setItems(labels, (dialog, i) -> openSavedWorkshop(choices[i])).setNegativeButton("Geri", null).show();
   });
 }

 private void openSavedWorkshop(TemaCatalog.Series series) {
  temaWorkshop = temaWorkshops.get(series);
  temaWorkshop.open();
 }

 private void temaMenu(TemaCatalog.Series series) {
  auditTile(series==TemaCatalog.Series.C60?"home.c60":"home.aldox",series.label+" imalat",android.R.drawable.ic_menu_manage,
   WorkshopActions.Tone.PRODUCTION,WorkshopActions.Tone.PRODUCTION.accent,()->{
   if (series == TemaCatalog.Series.C60 || series == TemaCatalog.Series.ALDOKS) { chooseBrand(series, selected -> { temaWorkshop = temaWorkshops.get(selected); temaWorkshop.open(); }); return; }
   temaWorkshop = temaWorkshops.get(series);
   temaWorkshop.open();
  });
 }

 private Runnable albertBack=this::home;

 private void openDealerGate() { albertBack=this::home;openDealerGate(this::openAlbertReports); }

 private void openDealerGate(Runnable destination) {
  if(isAuditFixture()){destination.run();return;}
  auditPage(albertReview.title,UiAuditRules.ALBERT_LOCK);
  pageBack=albertBack;
  LinearLayout card = planCard(body, 0xff162b40, 0xff24445b, 0xff93daea);
  lightPanel(card);
  planLabel(card, "Bayilere özel", 23, 0xffe5faff).setTypeface(null, Typeface.BOLD);
  EditText password = input(card, "Bayi şifresi", "");
  password.setContentDescription("Bayi şifresi");
  password.setSingleLine(true);
  password.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
  password.setSaveEnabled(false);
  if (android.os.Build.VERSION.SDK_INT >= 26) password.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  password.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
  Button toggle = new Button(this);
  toggle.setText("Şifreyi göster");
  WorkshopActions.style(this, toggle, WorkshopActions.Tone.EDIT);
  card.addView(toggle, new LinearLayout.LayoutParams(-1, dp(46)));
  InterfaceMotion.buttonFeedback(toggle);
  toggle.setOnClickListener(view -> {
   boolean hidden = password.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod;
   password.setTransformationMethod(hidden ? null : android.text.method.PasswordTransformationMethod.getInstance());
   password.setSelection(password.length());
   toggle.setText(hidden ? "Şifreyi gizle" : "Şifreyi göster");
  });
  Runnable enter = () -> {
   if (!AlbertDealerAccess.accepts(password.getText(), BuildConfig.FOLDER_GATE_SHA256)) {
    password.setError("Şifre hatalı.");
    return;
   }
   android.view.inputmethod.InputMethodManager keyboard =
    (android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
   if (keyboard != null) keyboard.hideSoftInputFromWindow(password.getWindowToken(), 0);
   password.setText("");
   destination.run();
  };
  auditButton("albert.enter","Giriş yap",enter);
  password.setOnEditorActionListener((view, action, event) -> {
   if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
   enter.run();
   return true;
  });
  button("Ana menü", this::home);
 }

 private static final String[] ALBERT_REPORTS = {"08 Optima Cam Balkon İmalat Raporu","Tiara Twin Cam Balkon İmalat Raporu","Sürme Sistemi İmalat Raporu","Giyotin Sistemi İmalat Raporu","Tam Balkon İmalat Raporu"};
 private static final int ALBERT_IMPORT = 100, ALBERT_EXPORT = 110;
 private static final int SLIDE_MASTER_REPORT = 2;
 private static final int TAM_BALKON_REPORT = ALBERT_REPORTS.length - 1;
 private java.io.File albertReportFile(int i) { return new java.io.File(new java.io.File(getFilesDir(),"albert_reports"),"report_"+i+".pdf"); }
 private void openAlbertReports() {
  auditPage(albertReview.title,UiAuditRules.ALBERT);
  pageBack=albertBack;
  note("ProfilX " + BuildConfig.VERSION_NAME + " · Tam Balkon Çizim ve İmalat");
  button("Tam Balkon · Çizim yap", () -> tamBalkon().startDrawing());
  button("Tam Balkon · Fotoğraftan çizim oku", () -> tamBalkon().pickPhoto());
  button("Tam Balkon · Gemini ile çizim tara", () -> tamBalkon().pickGeminiPhoto());
  button("Tam Balkon · Pozlar ve toplu imalat PDF’si", () -> tamBalkon().open());
  button("Fotoğraftan kesim listesi oku", () -> showPhotoActions(albertReview, this::openAlbertReports));
  for(int i=0;i<ALBERT_REPORTS.length;i++){
   final int index=i;
   if(i==SLIDE_MASTER_REPORT)auditButton("albert.slide",ALBERT_REPORTS[i],()->openAlbertReport(index));
   else button(ALBERT_REPORTS[i],()->openAlbertReport(index));
   if(albertReportFile(i).isFile()) note("PDF hazır · Çevrimdışı erişim");
   else if(i != TAM_BALKON_REPORT && i != SLIDE_MASTER_REPORT) note("PDF henüz yüklenmedi");
  }
  auditButton("nav.home","Ana menü",this::home);
 }
 private TamBalkonWorkshop tamBalkon() {
  if (tamBalkon == null) tamBalkon = new TamBalkonWorkshop(this);
  return tamBalkon;
 }
 SlideMasterWorkshop slideMaster() {
  if (slideMaster == null) slideMaster = new SlideMasterWorkshop(this);
  return slideMaster;
 }

 void openSlideMasterFolder() { openAlbertReport(SLIDE_MASTER_REPORT); }

 void saveSlideMasterHistory(String id, Bundle state) {
  saveHistory(id, SLIDE_MASTER_HISTORY, state, false);
 }

 private void openAlbertReport(int i){
  auditPage("Albert Genau · "+ALBERT_REPORTS[i],i==SLIDE_MASTER_REPORT?UiAuditRules.SLIDE_FOLDER:UiAuditRules.OTHER);
  pageBack=this::openAlbertReports;
  if (i == SLIDE_MASTER_REPORT) {
   note(SlideMasterPlan.SYSTEM);
   auditButton("slide.new","Yeni sürme pozu çiz",()->slideMaster().open(false));
   if(slideMaster().hasDraft())auditButton("slide.resume","Son sürme taslağına dön",()->slideMaster().resume());
   auditButton("slide.scan.new","Gemini ile fotoğraftan ölçü tara",()->slideMaster().open(true));
   button("Gemini ile kesim listesi tara", () -> showPhotoActions(albertReview, this::openSlideMasterFolder));
  }
  if (i == TAM_BALKON_REPORT) {
   button("Çizim yap", tamBalkon()::startDrawing);
   button("Fotoğraftan çizim oku", tamBalkon()::pickPhoto);
   button("Gemini ile çizim tara", tamBalkon()::pickGeminiPhoto);
   button("Pozlar ve toplu imalat PDF’si", tamBalkon()::open);
   button("Fotoğraftan kesim listesi oku", () -> showPhotoActions(albertReview, this::openAlbertReports));
  }
  java.io.File file=albertReportFile(i);
  if(file.isFile()){
   button("PDF görüntüle",()->{try{TemaPdfPreview.showSavedReport(this,file,()->exportAlbertReport(i));}catch(Exception e){pdfMessage("PDF açılamadı.");}});
   button("PDF indir",()->exportAlbertReport(i));
   button("PDF paylaş",()->{Uri uri=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".photos",file); Intent share=new Intent(Intent.ACTION_SEND).setType("application/pdf");share.putExtra(Intent.EXTRA_STREAM,uri);share.setClipData(android.content.ClipData.newRawUri("PDF",uri));share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(share,"İmalat raporunu paylaş"));});
  }else if(i != TAM_BALKON_REPORT && i != SLIDE_MASTER_REPORT) note("İmalat dosyası henüz yüklenmedi.");
  button(file.isFile()?"PDF değiştir":(i == TAM_BALKON_REPORT || i == SLIDE_MASTER_REPORT)?"Hazır PDF yükle (isteğe bağlı)":"PDF yükle",()->{Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/pdf");pick.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(pick,ALBERT_IMPORT+i);});
  if(i==SLIDE_MASTER_REPORT)auditButton("slide.folder.back","İmalat raporlarına dön",this::openAlbertReports);
  else button("İmalat raporlarına dön",this::openAlbertReports);
 }
 void openTamBalkonFolder() { openAlbertReport(TAM_BALKON_REPORT); }
 private void exportAlbertReport(int i){Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf");save.addCategory(Intent.CATEGORY_OPENABLE);save.putExtra(Intent.EXTRA_TITLE,"Albert Genau "+ALBERT_REPORTS[i]+".pdf");startActivityForResult(save,ALBERT_EXPORT+i);}
 private void handleAlbertReport(int i,boolean importing,int result,Intent data){
  if(result!=RESULT_OK||data==null||data.getData()==null)return;
  java.io.File file=albertReportFile(i),temp=null;Uri uri=data.getData();
  try{
   if(importing){java.io.File folder=file.getParentFile();if(!folder.isDirectory()&&!folder.mkdirs())throw new java.io.IOException();temp=java.io.File.createTempFile("import_",".pdf",folder);
    try(java.io.InputStream in=getContentResolver().openInputStream(uri);java.io.OutputStream out=new java.io.FileOutputStream(temp)){copyAlbertPdf(in,out);}
    try(android.graphics.pdf.PdfRenderer renderer=new android.graphics.pdf.PdfRenderer(android.os.ParcelFileDescriptor.open(temp,android.os.ParcelFileDescriptor.MODE_READ_ONLY))){if(renderer.getPageCount()==0)throw new java.io.IOException();}
    android.system.Os.rename(temp.getAbsolutePath(),file.getAbsolutePath());pdfMessage("PDF yüklendi.");openAlbertReport(i);
   }else{try(java.io.InputStream in=new java.io.FileInputStream(file);java.io.OutputStream out=getContentResolver().openOutputStream(uri)){copyAlbertPdf(in,out);}pdfMessage("PDF kaydedildi.");pdfNotification("PDF başarıyla indirildi",ALBERT_REPORTS[i],false,uri);}
  }catch(Exception e){pdfMessage(importing?"Geçerli PDF yüklenemedi.":"PDF kaydedilemedi.");}finally{if(temp!=null)temp.delete();}
 }
 private static void copyAlbertPdf(java.io.InputStream in,java.io.OutputStream out)throws java.io.IOException{if(in==null||out==null)throw new java.io.IOException();byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
 private void showPhotoActions(PhotoReview review, Runnable back) {
  new AlertDialog.Builder(this).setTitle("Ne yapmak istiyorsun?")
   .setItems(new String[]{"Çizimdeki ölçüleri optimize et", "Fotoğraftan kesim listesi oku"}, (dialog, index) -> {
    if (index == 0) pickDrawingOptimization(review, back);
    else openPhotoReview(review);
   }).setNegativeButton("Vazgeç", null).show();
 }

 private void pickDrawingOptimization(PhotoReview previous, Runnable back) {
  if (savePhotoReview != null) savePhotoReview.run();
  pickGeminiPhoto(uri -> prepareGeminiImage(uri, null,
   (image, cookies) -> scanDrawingOptimization(uri, image, cookies, previous, back)));
 }

 private void scanDrawingOptimization(Uri uri, Bitmap image, String cookies, PhotoReview previous, Runnable back) {
  if (cutVisionRunning) return;
  LinearLayout target = body;
  beginGeminiScan();
  new Thread(() -> {
   try {
    CutVisionClient.Report report = readDrawingCuts(image, cookies);
    PhotoEvidence.locate(image, report.rows);
    Bitmap preview = CutPhotoReader.thumbnail(image, 1040);
    runOnUiThread(() -> {
     finishGeminiScan();
     if (isDestroyed() || isFinishing() || body != target) return;
     String title = report.drawing == null && !report.rows.isEmpty()
      ? "Fotoğraftan ölçü listesi" : "Çizimden kesim optimizasyonu";
     PhotoReview draft = new PhotoReview(title, null, null, () -> {
      photoReview = previous;
      back.run();
     });
     draft.optimizationDrawing = report.drawing == null ? new DrawingDimensions(-1, -1) : report.drawing;
     draft.optimizationPreview = preview;
     draft.retryOptimization = () -> prepareGeminiImage(uri, null,
      (crop, retryCookies) -> scanDrawingOptimization(uri, crop, retryCookies, previous, back));
     draft.visionSummaries.put(1, report.summary);
     draft.sourceNames.put(1, report.drawing == null ? "Okunan ölçü listesi" : "Çizimden kesim taslağı");
     if (!report.rows.isEmpty()) draft.detected.put(1, new ArrayList<>(report.rows));
     photoReview = draft;
     showDetected();
    });
   } catch (java.io.IOException | org.json.JSONException | RuntimeException error) {
    showGeminiError(target, error);
   }
  }, "drawing-cut-optimization").start();
 }

 private CutVisionClient.Report readDrawingCuts(Bitmap image, String cookies)
   throws java.io.IOException, org.json.JSONException {
  CutVisionClient.Report cloud = null;
  String reason = "";
  try {
   cloud = CutVisionClient.scanDrawingCuts(image, cookies);
   if (cloud.drawing == null && cloud.rows.stream().anyMatch(row -> row.length > 0)
       && cloud.rows.stream().noneMatch(row -> row.qty < 0)) return cloud;
  } catch (java.io.IOException | org.json.JSONException error) {
   reason = error instanceof CutVisionClient.Unavailable ? error.getMessage() : "Bulut taraması tamamlanamadı.";
  }
  try (com.google.mlkit.vision.text.TextRecognizer model =
       TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
   List<CutRow> rows = cloud == null ? Collections.emptyList() : cloud.rows;
   DrawingDimensions cloudDrawing = cloud == null ? null : cloud.drawing;
   CutPhotoReader.Result local = readCutsOnDevice(image, model);
   if (!local.rows.isEmpty() && local.rows.stream().allMatch(row -> row.code.isEmpty() && row.name.isEmpty())
       && !rows.stream().anyMatch(row -> row.length > 0) && !usableSketch(local.drawing)) {
    return new CutVisionClient.Report(local.rows,
     "Fotoğrafta ölçü listesi bulundu. Okunmayan adetleri yazıp profilleri seçin.", null);
   }
   if (cloud != null && !rows.stream().anyMatch(row -> row.length > 0)
       && !usableSketch(local.drawing) && !credibleCloudOutline(cloudDrawing)) {
    Bitmap contrast = CutPhotoReader.localContrast(image);
    try {
     CutVisionClient.Report second = CutVisionClient.scan(contrast, cookies);
     if (second.rows.stream().anyMatch(row -> row.length > 0)) {
      rows = second.rows;
      cloudDrawing = second.drawing;
     } else if (credibleCloudOutline(second.drawing)) cloudDrawing = second.drawing;
    } catch (java.io.IOException | org.json.JSONException ignored) {
     // Keep the original proposal and on-device evidence when the alternate view is unavailable.
    } finally {
     if (contrast != image) contrast.recycle();
    }
   }
   if (rows.isEmpty() || rows.stream().noneMatch(row -> row.length > 0) && !local.rows.isEmpty()) rows = local.rows;
   else if (!local.rows.isEmpty()) rows = fillMatchingQuantities(rows, local.rows);
   boolean onlyList = !rows.isEmpty() && rows.stream().allMatch(row -> row.code.isEmpty() && row.name.isEmpty());
   DrawingDimensions drawing = onlyList && !usableSketch(local.drawing) ? null
     : credibleCloudOutline(cloudDrawing) ? expandDrawingPositions(cloudDrawing,image,cookies) : local.drawing;
   if (!usableSketch(drawing)) drawing = null;
   String summary = drawing != null ? "Çizimi, pozları ve okunabilen adetleri kaynakla karşılaştırın."
    : !rows.isEmpty() ? "Her kesim ölçüsünü, birimi ve adedi fotoğrafla karşılaştırın."
    : (reason.isEmpty() ? "" : reason + " ") + "Ölçü veya çizim doğrulanamadı. Alanı döndürüp yeniden tarayın.";
   return new CutVisionClient.Report(rows, summary, drawing);
  } catch (InterruptedException interrupted) {
   Thread.currentThread().interrupt();
   throw new java.io.IOException("Cihaz taraması kesildi.", interrupted);
  }
 }

 private static List<CutRow> fillMatchingQuantities(List<CutRow> cloud, List<CutRow> local) {
  Map<Integer,Integer> counts = new HashMap<>();
  Map<Integer,Integer> cloudMatches = new HashMap<>();
  for (CutRow row : cloud) cloudMatches.merge(row.length, 1, Integer::sum);
  for (CutRow row : local) {
   if (row.length <= 0) continue;
   if (counts.containsKey(row.length)) counts.put(row.length,-1);
   else counts.put(row.length,row.qty);
  }
  List<CutRow> merged = new ArrayList<>(cloud.size());
  for (CutRow row : cloud) {
   int quantity = counts.getOrDefault(row.length,-1);
   boolean exactMatch = local.stream().anyMatch(item -> item.length == row.length
    && (item.code.isEmpty() && item.name.isEmpty()
     || CutSheet.identity(item.code + " " + item.name).equals(CutSheet.identity(row.code + " " + row.name))));
   if (row.qty >= 0 || quantity < 0 || cloudMatches.get(row.length) != 1 || !exactMatch) {
    merged.add(row);
    continue;
   }
   CutRow confirmed = new CutRow(row.code,row.name,row.length,quantity,row.icon);
   confirmed.readNote = row.readNote + " Adet cihazda okundu. Fotoğrafla doğrulayın.";
   confirmed.evidence = row.evidence;
   merged.add(confirmed);
  }
  return merged;
 }

 private static boolean credibleCloudOutline(DrawingDimensions drawing) {
  return drawing != null && (drawing.width > 0 && drawing.height > 0 || drawing.hasGeometry()
   || drawing.positions().stream().anyMatch(position -> position.drawing.hasGeometry()
    || position.drawing.width > 0 && position.drawing.height > 0));
 }

 private static boolean usableSketch(DrawingDimensions drawing) {
  return drawing != null && (!drawing.positions().isEmpty() || drawing.hasGeometry() || drawing.outlineDetected);
 }

 private CutPhotoReader.Result readCutsOnDevice(Bitmap image, com.google.mlkit.vision.text.TextRecognizer model)
   throws InterruptedException {
  CutPhotoReader.Result local = CutPhotoReader.scan(image, null, null, model);
  if (!local.rows.isEmpty()) return local;
  List<CutRow> rows = new ArrayList<>();
  for (LooseCutLengths.Entry entry : LooseCutPhotoReader.scan(image, model)) {
   CutRow row = new CutRow("", "", entry.length, entry.quantity, null);
   row.readNote = "Cihazda okunan el yazısı. Ölçüyü ve adedi fotoğrafla karşılaştır.";
   rows.add(row);
  }
  if (!rows.isEmpty()) return new CutPhotoReader.Result(rows, local.original, local.preview, Collections.emptyList());
  return lookForDrawing(local, image, model);
 }

 private void chooseRectangleCuts(DrawingDimensions drawing) {
  List<DrawingDimensions.Position> positions = drawing.positions();
  if (positions.isEmpty()) {
   addRectangleCuts(drawing);
   return;
  }
  String[] names = new String[positions.size()];
  for (int i = 0; i < names.length; i++) {
   DrawingDimensions.Position item = positions.get(i);
   names[i] = (item.label.isEmpty() ? "Poz " + (i + 1) : item.label)
    + " · " + SlideMasterWorkshop.size(item.drawing.width, item.drawing.height);
  }
  new AlertDialog.Builder(this).setTitle("Kesime eklenecek poz")
   .setItems(names, (dialog, index) -> addRectangleCuts(positions.get(index).drawing))
   .setNegativeButton("Vazgeç", null).show();
 }

 private void addRectangleCuts(DrawingDimensions drawing) {
  LinearLayout form = new LinearLayout(this);
  form.setOrientation(LinearLayout.VERTICAL);
  form.setPadding(dp(20), dp(8), dp(20), 0);
  EditText profile = input(form, "Profil kodu veya adı", "");
  EditText width = input(form, "Yatay kesim (mm)", drawing.width > 0 ? ShopDimensions.mm(drawing.width) : "");
  EditText height = input(form, "Dikey kesim (mm)", drawing.height > 0 ? ShopDimensions.mm(drawing.height) : "");
  int decimal = android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL;
  width.setInputType(decimal);
  height.setInputType(decimal);
  AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Dört kenarı kesim taslağına ekle")
   .setMessage("Aynı profilden iki yatay ve iki dikey parça eklenir. Dış ölçüleri ve birleşim paylarını kontrol edip gerçek kesim ölçülerini yazın.")
   .setView(form).setNegativeButton("Vazgeç", null).setPositiveButton("Taslağa ekle", null).create();
  dialog.setOnShowListener(event -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
   try {
    String name = profile.getText().toString().trim();
    if (name.isEmpty()) throw new IllegalArgumentException("Profil adını veya kodunu yazın.");
    int w = ShopDimensions.tenths(width.getText().toString(), "Yatay kesim");
    int h = ShopDimensions.tenths(height.getText().toString(), "Dikey kesim");
    if (w <= 0 || h <= 0) throw new IllegalArgumentException("Kesim ölçüleri sıfırdan büyük olmalı.");
    if (savePhotoReview != null) savePhotoReview.run();
    appendDrawingCut(new CutRow("", name, w, 2, null));
    appendDrawingCut(new CutRow("", name, h, 2, null));
    dialog.dismiss();
    showDetected();
   } catch (IllegalArgumentException error) {
    pdfMessage(error.getMessage());
   }
  }));
  dialog.show();
 }

 private void appendDrawingCut(CutRow row) {
  List<CutRow> rows = photoReview.detected.get(1);
  if (rows == null) {
   rows = new ArrayList<>();
   photoReview.detected.put(1, rows);
  }
  rows.add(row);
 }

 private void openPhotoReview(PhotoReview review) {
  photoReview = review;
  photo();
 }

 void openTemaCutReview(TemaCatalog.Series series, PhotoResult<Map<Integer, List<CutRow>>> accept, Runnable back) {
  openPhotoReview(new PhotoReview(series.displayTitle() + (series.insulated ? " · Fotoğraftan liste oku" : " · Kesim listesi tara"), series, accept, back));
 }

 private void photo() {
  if (photoReview.photoNumber > 0) {
   showDetected();
   return;
  }
  page(photoReview.title);
  pageBack = photoReview.back == null ? null : this::closeTemaCutReview;
  note("Kesim föyü, el yazılı liste veya PDF ekleyin. İlk tarama cihazda yapılır. Her kaynağın profil kodlarını, ölçülerini ve adetlerini kontrol edin.");
  addPhotoButtons(() -> {});
  if (photoReview.accept == null) button("Elle satır ekle", this::showDetected);
  addPhotoBackButton();
 }

 private void closeTemaCutReview() {
  Runnable back = photoReview.back;
  releaseTemaCutReview();
  if (back != null) back.run();
 }

 private void releaseTemaCutReview() {
  if (photoReview.back == null) return;
  for (Uri source : photoReview.photoSources.values()) CutDocumentPages.deleteRendered(this, source);
  photoReview = generalReview;
 }

 private void addPhotoBackButton() {
  Runnable back = photoReview.back;
  button(back == null ? "Ana menü" : photoReview.accept == null ? "Önceki ekrana dön" : "Pozlara dön", () -> {
   if (savePhotoReview != null) savePhotoReview.run();
   if (back != null) closeTemaCutReview();
   else home();
  });
 }

 void addPhotoButtons(Runnable saveDraft) {
  button("Gemini ile kesim listesi tara", () -> {
   saveDraft.run();
   PhotoReview review = photoReview;
   pickGeminiPhoto(uri -> {
    if (photoReview != review) return;
    int number = ++review.photoNumber;
    review.photoSources.put(number, uri);
    review.failedPhotos.put(number, "Gemini taraması bekliyor.");
    showDetected();
    prepareGeminiCrop(number);
   });
  });
  button("Fotoğraf veya PDF ekle", () -> {
   saveDraft.run();
   Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
   picker.setType("*/*");
   picker.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "application/pdf"});
   picker.addCategory(Intent.CATEGORY_OPENABLE);
   picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
   picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
   startActivityForResult(picker, PICK_IMAGE);
  });
  button("Kameradan fotoğraf ekle", () -> {
   saveDraft.run();
   try {
    photoReview.cameraUri = cameraFile();
    capturePhoto(photoReview.cameraUri, TAKE_PHOTO);
   } catch (Exception e) {
    Toast.makeText(this, "Kamera açılamadı: " + e.getMessage(), Toast.LENGTH_LONG).show();
   }
  });
 }

 Uri cameraFile() throws java.io.IOException {
  java.io.File folder = new java.io.File(getCacheDir(), "camera");
  if (!folder.isDirectory() && !folder.mkdirs()) throw new java.io.IOException("Kamera klasörü açılamadı.");
  java.io.File photo = java.io.File.createTempFile("cizim_", ".jpg", folder);
  return androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".photos", photo);
 }

 void capturePhoto(Uri uri, int request) {
  Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
  camera.putExtra(MediaStore.EXTRA_OUTPUT, uri);
  camera.setClipData(android.content.ClipData.newRawUri("Çizim fotoğrafı", uri));
  camera.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
  startActivityForResult(camera, request);
 }

 void previewSlideMasterPdf(String name, SlideMasterPlan plan, Map<ProfileCutPlan, List<CutPacking.Bar>> packed) {
  prepareSlideMasterPdf(name, plan, packed, true);
 }

 private void prepareSlideMasterPdf(String name, SlideMasterPlan plan,
                                    Map<ProfileCutPlan, List<CutPacking.Bar>> packed, boolean preview) {
  if (preparingTemaPdf || pendingTemaPdf != null) {
   pdfMessage("Önce açık PDF işlemini tamamlayın.");
   return;
  }
  preparingTemaPdf = true;
  LinearLayout target = body;
  pdfMessage("Sürme imalat PDF’si hazırlanıyor…");
  new Thread(() -> {
   java.io.File file = null;
   try {
    file = java.io.File.createTempFile("tema_pdf_", ".pdf", getCacheDir());
    try (java.io.OutputStream stream = new java.io.FileOutputStream(file)) {
     TamBalkonPdf.writeSlideMaster(stream, name, plan, packed);
    }
   } catch (java.io.IOException | RuntimeException error) {
    WorkshopDiagnostics.send("production-pdf");
    if (file != null) file.delete();
    runOnUiThread(() -> {
     preparingTemaPdf = false;
     if (!isDestroyed()) pdfMessage("Sürme imalat PDF’si hazırlanamadı.");
    });
    return;
   }
   java.io.File prepared = file;
   runOnUiThread(() -> {
    preparingTemaPdf = false;
    if (isDestroyed() || isFinishing() || body != target) {
     prepared.delete();
     return;
    }
    try {
     if (preview) {
      TemaPdfPreview.show(this, prepared, () -> prepareSlideMasterPdf(name, plan, packed, false));
     } else {
      String safeName = name.replaceAll("[^\\p{L}\\p{N} ._()-]", "_");
      Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf")
       .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "Slidemaster Twin - " + safeName + ".pdf");
      pendingTemaPdf = prepared;
      startActivityForResult(save, SAVE_TEMA_PDF);
     }
    } catch (java.io.IOException | RuntimeException error) {
     pendingTemaPdf = null;
     prepared.delete();
     pdfMessage(preview ? "PDF önizleme açılamadı." : "PDF kaydetme ekranı açılamadı.");
    }
   });
  }, "slidemaster-report").start();
 }

 void previewTemaPdf(String name, TemaCatalog.Series series, TemaJoinery.Order order,
                     TemaJoinery.Plan plan, Set<Integer> leftHinges, int stock, int kerf) {
  if (preparingTemaPdf || pendingTemaPdf != null) {
   pdfMessage("Önce açık PDF işlemini tamamlayın.");
   return;
  }
  preparingTemaPdf = true;
  pdfMessage("PDF önizleme hazırlanıyor…");
  Runnable download = () -> exportTemaPdf(name, series, order, plan, leftHinges, stock, kerf);
  new Thread(() -> {
   java.io.File file = null;
   try {
    file = java.io.File.createTempFile("tema_preview_", ".pdf", getCacheDir());
    try (java.io.OutputStream output = new java.io.FileOutputStream(file)) {
     TemaPdfExport.write(output, getResources(), name, series, order, plan, leftHinges, clock.forDocument(), stock, kerf);
    }
   } catch (java.io.IOException | RuntimeException error) {
    WorkshopDiagnostics.send("production-pdf");
    if (file != null) file.delete();
    runOnUiThread(() -> {
     preparingTemaPdf = false;
     if (!isDestroyed() && !isFinishing()) pdfMessage("PDF önizleme hazırlanamadı.");
    });
    return;
   }
   java.io.File prepared = file;
   runOnUiThread(() -> {
    preparingTemaPdf = false;
    if (!isDestroyed() && !isFinishing()) {
     try {
      TemaPdfPreview.show(this, prepared, download);
      return;
     } catch (java.io.IOException | RuntimeException error) {
      pdfMessage("PDF önizleme açılamadı.");
     }
    }
    prepared.delete();
   });
  }, "tema-pdf-preview").start();
 }

 void exportTemaPdf(String name, TemaCatalog.Series series, TemaJoinery.Order order,
                     TemaJoinery.Plan plan, Set<Integer> leftHinges, int stock, int kerf) {
  if (preparingTemaPdf || pendingTemaPdf != null) {
   pdfMessage("Önce açık PDF kaydetme işlemini tamamlayın.");
   return;
  }
  preparingTemaPdf = true;
  String safeName = name.replaceAll("[^\\p{L}\\p{N} ._()-]", "_").trim();
  String fileName = series.displayTitle().replace(" · ", "-").replace(" / ", "-") + "-" + (safeName.isEmpty() ? "Poz" : safeName) + ".pdf";
  pdfMessage("PDF hazırlanıyor…");
  pdfNotification("PDF indiriliyor…", fileName, true, null);
  new Thread(() -> {
   long timestamp = clock.forDocument();
   if (android.os.Build.VERSION.SDK_INT >= 29) {
    saveTemaPdfToDownloads(fileName, name, series, order, plan, leftHinges, timestamp, stock, kerf);
    return;
   }
   java.io.File file = null;
   try {
    file = java.io.File.createTempFile("tema_pdf_", ".pdf", getCacheDir());
    try (java.io.OutputStream output = new java.io.FileOutputStream(file)) {
     TemaPdfExport.write(output, getResources(), name, series, order, plan, leftHinges, timestamp, stock, kerf);
    }
   } catch (java.io.IOException | RuntimeException error) {
    if (file != null) file.delete();
    completePdfWrite(false, fileName, false);
    return;
   }
   java.io.File prepared = file;
   runOnUiThread(() -> {
    preparingTemaPdf = false;
    if (isDestroyed() || isFinishing()) {
     prepared.delete();
     return;
    }
    pendingTemaPdf = prepared;
    Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf")
     .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, fileName);
    try {
     startActivityForResult(save, SAVE_TEMA_PDF);
    } catch (android.content.ActivityNotFoundException error) {
     pendingTemaPdf = null;
     prepared.delete();
     pdfMessage("PDF kaydetme ekranı açılamadı.");
     pdfNotification("PDF kaydedilemedi", "", false, null);
    }
   });
  }, "tema-pdf").start();
 }

 @android.annotation.TargetApi(29)
 private void saveTemaPdfToDownloads(String fileName, String name, TemaCatalog.Series series, TemaJoinery.Order order,
                                    TemaJoinery.Plan plan, Set<Integer> leftHinges, long timestamp, int stock, int kerf) {
  android.content.ContentValues metadata = new android.content.ContentValues();
  metadata.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
  metadata.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
  metadata.put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS);
  metadata.put(MediaStore.MediaColumns.IS_PENDING, 1);
  Uri uri = null;
  try {
   uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, metadata);
   if (uri == null) throw new java.io.IOException("İndirilenler klasörü açılamadı.");
   try (java.io.OutputStream output = getContentResolver().openOutputStream(uri)) {
    if (output == null) throw new java.io.IOException("PDF dosyası açılamadı.");
    TemaPdfExport.write(output, getResources(), name, series, order, plan, leftHinges, timestamp, stock, kerf);
   }
   android.content.ContentValues completed = new android.content.ContentValues();
   completed.put(MediaStore.MediaColumns.IS_PENDING, 0);
   if (getContentResolver().update(uri, completed, null, null) != 1) {
    throw new java.io.IOException("PDF kaydedilemedi.");
   }
   completePdfWrite(true, fileName, true, uri);
  } catch (java.io.IOException | RuntimeException error) {
   if (uri != null) {
    try { getContentResolver().delete(uri, null, null); } catch (RuntimeException ignored) { }
   }
   completePdfWrite(false, fileName, true);
  }
 }

 private void finishTemaPdf(int result, Intent data) {
  java.io.File file = pendingTemaPdf;
  pendingTemaPdf = null;
  if (file == null) return;
  Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
  if (uri == null) { file.delete(); ((android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(48); return; }
  preparingTemaPdf = true;
  new Thread(() -> {
   boolean saved = false;
   try (java.io.InputStream input = new java.io.FileInputStream(file);
        java.io.OutputStream output = getContentResolver().openOutputStream(uri)) {
    if (output == null) throw new java.io.IOException("PDF dosyası açılamadı.");
    byte[] buffer = new byte[8192];
    for (int count; (count = input.read(buffer)) != -1;) output.write(buffer, 0, count);
    output.flush();
    saved = true;
   } catch (java.io.IOException | RuntimeException error) {
    saved = false;
   } finally {
    file.delete();
   }
   completePdfWrite(saved, "", false, uri);
  }, "tema-pdf-save").start();
 }

 private void completePdfWrite(boolean saved, String fileName, boolean downloads) { completePdfWrite(saved, fileName, downloads, null); }
 private void completePdfWrite(boolean saved, String fileName, boolean downloads, Uri uri) {
  pdfNotification(saved ? "PDF başarıyla indirildi" : "PDF kaydedilemedi", fileName, false, saved ? uri : null);
  runOnUiThread(() -> {
   preparingTemaPdf = false;
   pdfMessage(saved ? downloads ? "İndirilenler’e kaydedildi · " + fileName : "PDF kaydedildi."
    : "PDF kaydedilemedi. Çizimi yeniden dışa aktarın.");
  });
 }

 private static final String SLIDE_SCAN_NOTICE="com.profilkesim.pro.OPEN_SLIDE_SCAN";
 private String pendingSlideNotification;

 @Override protected void onNewIntent(Intent intent) {
  super.onNewIntent(intent);
  setIntent(intent);
  rememberSlideNotification(intent);
  openPendingSlideNotification();
 }

 private void rememberSlideNotification(Intent intent) {
  if(intent==null||!SLIDE_SCAN_NOTICE.equals(intent.getAction()))return;
  String id=intent.getStringExtra("slideDraft");
  if(id!=null&&id.matches("[0-9a-f-]{36}"))pendingSlideNotification=id;
  intent.removeExtra("slideDraft");
 }

 private void openPendingSlideNotification() {
  if(pendingSlideNotification==null||!AccessGate.isUnlocked(this))return;
  String id=pendingSlideNotification;
  pendingSlideNotification=null;
  if(slideMaster().hasScan(id))openDealerGate(()->slideMaster().resume(id));
 }

 void slideScanNotification(String id) {
  if(isAuditFixture())return;
  try {
   android.app.NotificationManager manager=getSystemService(android.app.NotificationManager.class);
   if(manager==null)return;
   String channel="slide_scan";
   if(android.os.Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(new android.app.NotificationChannel(
    channel,"Sürme ölçü taraması",android.app.NotificationManager.IMPORTANCE_DEFAULT));
   Intent open=new Intent(this,MainActivity.class).setAction(SLIDE_SCAN_NOTICE).putExtra("slideDraft",id)
    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
   android.app.PendingIntent tap=android.app.PendingIntent.getActivity(this,id.hashCode(),open,
    android.app.PendingIntent.FLAG_UPDATE_CURRENT|android.app.PendingIntent.FLAG_IMMUTABLE);
   android.app.Notification.Builder notice=android.os.Build.VERSION.SDK_INT>=26?
    new android.app.Notification.Builder(this,channel):new android.app.Notification.Builder(this);
   manager.notify(id.hashCode(),notice.setSmallIcon(android.R.drawable.ic_menu_camera).setAutoCancel(true)
    .setContentTitle("Sürme ölçü taraması hazır").setContentText("Önerilen ölçüleri ilgili pozda kontrol et.")
    .setVisibility(android.app.Notification.VISIBILITY_PRIVATE).setContentIntent(tap).build());
  }catch(RuntimeException ignored){}
 }

 private void pdfNotification(String title, String fileName, boolean running, Uri uri) {
  try {
   android.app.NotificationManager manager = (android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE);
   if (android.os.Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(new android.app.NotificationChannel("pdf_downloads", "PDF indirmeleri", android.app.NotificationManager.IMPORTANCE_DEFAULT));
   android.app.Notification.Builder b = android.os.Build.VERSION.SDK_INT >= 26 ? new android.app.Notification.Builder(this, "pdf_downloads") : new android.app.Notification.Builder(this);
   b.setSmallIcon(running ? android.R.drawable.stat_sys_download : android.R.drawable.stat_sys_download_done).setContentTitle(title).setContentText(fileName).setOngoing(running).setAutoCancel(!running).setProgress(0, 0, running);
   if (uri != null) {
    Intent open = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    b.setContentIntent(android.app.PendingIntent.getActivity(this, 48, open, android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE));
   }
   manager.notify(48, b.build());
  } catch (RuntimeException ignored) { }
 }
 void pdfMessage(String text) {
  Toast.makeText(getApplicationContext(), text, Toast.LENGTH_LONG).show();
 }

 @Override protected void onActivityResult(int request, int result, Intent data) {
  super.onActivityResult(request, result, data);
  if(request==UiAudit.EXPORT){audit().result(result,data);return;}
  if (request >= 141 && request <= 146 && extras().result(request, result, data)) return;
  if (request >= 147 && request <= 150 && production().result(request, result, data)) return;
  if ((request == CatalogComparison.OLD || request == CatalogComparison.NEW) && extras().comparison().result(request, result, data)) return;
  if (request == PICK_GEMINI_IMAGE) {
   PhotoResult<Uri> selected = pendingGeminiImage;
   pendingGeminiImage = null;
   if (selected != null && result == RESULT_OK && data != null && data.getData() != null) {
    Uri source = data.getData();
    try { getContentResolver().takePersistableUriPermission(source, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
    catch (SecurityException ignored) { }
    selected.accept(source);
   }
   return;
  }
  if(request>=ALBERT_IMPORT&&request<ALBERT_IMPORT+ALBERT_REPORTS.length){handleAlbertReport(request-ALBERT_IMPORT,true,result,data);return;}
  if(request>=ALBERT_EXPORT&&request<ALBERT_EXPORT+ALBERT_REPORTS.length){handleAlbertReport(request-ALBERT_EXPORT,false,result,data);return;}
  if (tamBalkon != null && tamBalkon.result(request, result, data)) return;
  if (request == SAVE_TEMA_PDF) {
   finishTemaPdf(result, data);
   return;
  }
  if (temaWorkshop != null && temaWorkshop.handlePhotoResult(request, result, data)) return;
  if (result != RESULT_OK || photoBatchRunning) return;
  LinkedHashSet<Uri> selected = new LinkedHashSet<>();
  if (request == TAKE_PHOTO && photoReview.cameraUri != null) {
   selected.add(photoReview.cameraUri);
  } else if (request == PICK_IMAGE && data != null) {
   android.content.ClipData clips = data.getClipData();
   if (clips != null) {
    for (int i = 0; i < clips.getItemCount(); i++) {
     Uri uri = clips.getItemAt(i).getUri();
     if (uri != null) selected.add(uri);
    }
   }
   if (data.getData() != null) selected.add(data.getData());
  }
  if (selected.isEmpty()) return;
  if (request == PICK_IMAGE) for (Uri uri : selected) {
   try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
   catch (SecurityException ignored) { }
  }
  photoBatchRunning = true;
  TextView progress = scanningPage("Dosyalar hazırlanıyor…");
  PhotoReview review = photoReview;
  new Thread(() -> {
   List<CutDocumentPages.Page> pages = new ArrayList<>();
   int invalid = 0;
   for (Uri uri : selected) {
    try {
     pages.addAll(CutDocumentPages.read(this, uri));
    } catch (java.io.IOException | RuntimeException error) {
     invalid++;
    }
   }
   int unreadable = invalid;
   runOnUiThread(() -> {
    if (isDestroyed() || isFinishing()) {
     for (CutDocumentPages.Page page : pages) CutDocumentPages.deleteRendered(this, page.uri);
     return;
    }
    for (int i = 0; i < unreadable; i++) {
     int number = ++review.photoNumber;
     review.sourceNames.put(number, "Dosya " + number);
     review.failedPhotos.put(number, "Dosya açılamadı. Görüntüyü veya PDF dosyasını yeniden ekleyin.");
    }
    readPhotoBatch(pages, 0, progress, TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS));
   });
  }, "cut-document-pages").start();
 }

 private void readPhotoBatch(List<CutDocumentPages.Page> pages, int index, TextView progress,
                             com.google.mlkit.vision.text.TextRecognizer recognizer) {
  if (isDestroyed() || isFinishing()) {
   recognizer.close();
   return;
  }
  if (index == pages.size()) {
   recognizer.close();
   photoBatchRunning = false;
   showDetected();
   if (pages.size() == 1) {
    CutPhotoReader.Result scanned = photoReview.scans.get(photoReview.photoNumber);
    if (scanned != null && scanned.drawing != null) chooseDrawingDestination(scanned.drawing, scanned.preview);
   }
   return;
  }
  CutDocumentPages.Page page = pages.get(index);
  int number = ++photoReview.photoNumber;
  if (page.label != null) photoReview.sourceNames.put(number, page.label);
  progress.setText(photoReview.sourceName(number) + " · " + (index + 1) + " / " + pages.size());
  Runnable next = () -> readPhotoBatch(pages, index + 1, progress, recognizer);
  photoReview.photoSources.put(number, page.uri);
  readPhoto(page.uri, number, null, recognizer, reason -> {
   photoReview.failedPhotos.put(number, reason);
   next.run();
  }, result -> {
   acceptScan(number, result);
   next.run();
  });
 }

 interface PhotoResult<T> { void accept(T result); }

 void readPhoto(Uri uri, int number, CutPhotoReader.Selection selection, com.google.mlkit.vision.text.TextRecognizer recognizer,
                PhotoResult<String> failed, PhotoResult<CutPhotoReader.Result> finished) {
  new Thread(() -> {
   Bitmap decoded = null;
   InputImage original = null;
   if (android.os.Build.VERSION.SDK_INT >= 28) {
    try {
     decoded = android.graphics.ImageDecoder.decodeBitmap(
      android.graphics.ImageDecoder.createSource(getContentResolver(), uri),
      (decoder, info, source) -> {
       decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
       int width = info.getSize().getWidth(), height = info.getSize().getHeight();
       float scale = 3200f / Math.max(width, height);
       if (scale < 1) decoder.setTargetSize(Math.max(1, Math.round(width * scale)),
        Math.max(1, Math.round(height * scale)));
      });
    } catch (java.io.IOException | RuntimeException e) {
     android.util.Log.w("ProfilKesimOCR", "ImageDecoder could not open photo " + number, e);
    }
   }
   if (decoded == null) {
    try {
     decoded = decodeSampledPhoto(uri);
    } catch (java.io.IOException | RuntimeException e) {
     android.util.Log.w("ProfilKesimOCR", "Legacy bitmap decode failed for photo " + number, e);
    }
   }
   if (decoded == null) {
    try {
     original = InputImage.fromFilePath(this, uri);
    } catch (java.io.IOException | RuntimeException e) {
     android.util.Log.w("ProfilKesimOCR", "URI OCR input unavailable for photo " + number, e);
    }
   }
   Bitmap sourcePreview = CutPhotoReader.thumbnail(decoded, 840);
   if (sourcePreview != null) runOnUiThread(() -> {
    if (!isDestroyed() && photoBatchRunning) showScanImage(sourcePreview);
   });
   CutPhotoReader.Result parsed = null;
   String fault = "Dosya açılamadı.";
   boolean mapped = selection != null && selection.usesDividers();
   if (decoded != null || (original != null && !mapped)) {
    try {
     parsed = mapped ? CutPhotoReader.scanColumns(decoded, selection, recognizer)
      : CutPhotoReader.scan(decoded, original, selection == null ? null : selection.area, recognizer);
    } catch (InterruptedException e) {
     Thread.currentThread().interrupt();
     fault = "Fotoğraf taraması kesildi.";
    } catch (RuntimeException e) {
     android.util.Log.w("ProfilKesimOCR", "Cut table scan failed for photo " + number, e);
     parsed = new CutPhotoReader.Result(Collections.emptyList(), sourcePreview, sourcePreview, Collections.emptyList());
    }
   }
   if (parsed != null && parsed.rows.isEmpty() && parsed.original != null && !mapped)
    parsed = lookForDrawing(parsed, parsed.original, recognizer);
   CutPhotoReader.Result result = parsed;
   String reason = fault;
   runOnUiThread(() -> {
    if (isDestroyed() || isFinishing()) recognizer.close();
    else if (result == null) failed.accept(reason);
    else finished.accept(result);
   });
  }, "photo-decoder").start();
 }

 Bitmap decodeSampledPhoto(Uri uri) throws java.io.IOException {
  android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
  options.inJustDecodeBounds = true;
  try (java.io.InputStream input = getContentResolver().openInputStream(uri)) {
   android.graphics.BitmapFactory.decodeStream(input, null, options);
  }
  if (options.outWidth <= 0 || options.outHeight <= 0) return null;
  options.inJustDecodeBounds = false;
  options.inSampleSize = 1;
  int longest = Math.max(options.outWidth, options.outHeight);
  while (longest / options.inSampleSize > 3200) options.inSampleSize *= 2;
  try (java.io.InputStream input = getContentResolver().openInputStream(uri)) {
   return android.graphics.BitmapFactory.decodeStream(input, null, options);
  }
 }

 private void acceptScan(int number, CutPhotoReader.Result result) {
  photoReview.scans.put(number, result);
  photoReview.visionSummaries.remove(number);
  if (result.drawing != null) {
   photoReview.detected.remove(number);
   photoReview.failedPhotos.remove(number);
  } else if (result.rows.isEmpty()) {
   photoReview.failedPhotos.put(number, "Kesim satırı bulunamadı. Liste alanını seçip yeniden tarayabilirsiniz.");
  } else {
   photoReview.detected.put(number, result.rows);
   photoReview.failedPhotos.remove(number);
  }
 }

 private CutPhotoReader.Result lookForDrawing(CutPhotoReader.Result result, Bitmap image,
   com.google.mlkit.vision.text.TextRecognizer recognizer) {
  try {
   DrawingDimensions drawing = DrawingPhotoReader.scan(image, recognizer);
   if (drawing.outlineDetected || drawing.width > 0 && drawing.height > 0)
    return new CutPhotoReader.Result(result.rows, result.original, result.preview, result.highlights, drawing);
  } catch (InterruptedException error) {
   Thread.currentThread().interrupt();
  } catch (java.util.concurrent.ExecutionException | RuntimeException error) {
   android.util.Log.w("ProfilKesimOCR", "Çizim tanıma tamamlanamadı.", error);
  }
  return result;
 }

 private void chooseDrawingDestination(DrawingDimensions drawing, Bitmap photo) {
  TemaCatalog.Series[] all = TemaCatalog.Series.values();
  List<TemaCatalog.Series> series = new ArrayList<>(Arrays.asList(all));
  String words = CutSheet.identity(drawing.sourceText);
  series.sort(Comparator.comparingInt((TemaCatalog.Series entry) -> {
   String name = CutSheet.identity(entry.displayTitle());
   return words.contains(name) || words.contains(entry.name()) ? 0 : 1;
  }));
  String[] choices = new String[series.size() + (drawing.positions().isEmpty() ? 1 : 0)];
  for (int i = 0; i < series.size(); i++) choices[i] = series.get(i).displayTitle();
  if (choices.length > series.size()) choices[series.size()] = "Albert Genau · Tam Balkon";
  String size = (drawing.width > 0 ? ShopDimensions.mm(drawing.width) + " mm" : "—")
   + " × " + (drawing.height > 0 ? ShopDimensions.mm(drawing.height) + " mm" : "—");
  LinearLayout info = new LinearLayout(this);
  info.setPadding(dp(20), dp(8), dp(20), dp(8));
  info.setOrientation(LinearLayout.VERTICAL);
  int count = drawing.positions().size();
  planLabel(info, (count > 1 ? count + " ayrı poz bulundu" : "Çizim bulundu") + " · Sistemi seç", 18, android.graphics.Color.DKGRAY);
  if (count == 0) planLabel(info, "Dış ölçü " + size, 16, android.graphics.Color.DKGRAY);
  if (!drawing.sourceText.isEmpty()) {
   TextView transcript = planLabel(info, drawing.sourceText, 14, android.graphics.Color.DKGRAY);
   transcript.setMaxLines(4);
   transcript.setEllipsize(android.text.TextUtils.TruncateAt.END);
  }
  new AlertDialog.Builder(this).setCustomTitle(info)
   .setItems(choices, (dialog, index) -> {
    if (index == series.size()) {
     openDealerGate(() -> tamBalkon().importDrawing(drawing, photo));
    } else {
     temaWorkshop = temaWorkshops.get(series.get(index));
     temaWorkshop.importDrawing(drawing, photo);
    }
   }).setNegativeButton("Taramaya dön", null).show();
 }

 private TextView scanningPage(String message) {
  page("Kesim tablosu taranıyor");
  scanPanel = planCard(body, 0xff122435, 0xff1d4c4d, 0xff62f4d1);
  lightPanel(scanPanel);
  TextView progress = planLabel(scanPanel, message, 16, Color.WHITE);
  showScanImage(null);
  return progress;
 }

 private void showScanImage(Bitmap image) {
  if (scanPanel == null) return;
  if (scanPanel.getChildCount() > 1) scanPanel.removeViewAt(1);
  scanPanel.addView(new PhotoScanView(this, image, null, true), new LinearLayout.LayoutParams(-1, dp(image == null ? 70 : 225)));
 }

 private void retryPhoto(int number, CutPhotoReader.Selection selection) {
  Uri source = photoReview.photoSources.get(number);
  if (source == null || photoBatchRunning) return;
  savePhotoReview.run();
  photoBatchRunning = true;
  scanningPage("Fotoğraf " + number + " · Seçilen tablo okunuyor…");
  com.google.mlkit.vision.text.TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
  readPhoto(source, number, selection, recognizer, reason -> {
   recognizer.close();
   photoBatchRunning = false;
   if (!photoReview.detected.containsKey(number)) photoReview.failedPhotos.put(number, reason);
   Toast.makeText(this, reason, Toast.LENGTH_LONG).show();
   showDetected();
  }, result -> {
   recognizer.close();
   photoBatchRunning = false;
   if (result.rows.isEmpty() && photoReview.detected.containsKey(number)) {
    Toast.makeText(this, "Seçilen alanda tablo bulunamadı. Mevcut satırlar saklandı.", Toast.LENGTH_LONG).show();
   } else acceptScan(number, result);
   showDetected();
  });
 }

 private void selectCutArea(int number, Bitmap image, DrawingMeasureView.Mode mode) {
  if (image == null) return;
  LinearLayout content = new LinearLayout(this);
  content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(dp(15), dp(3), dp(15), dp(8));
  boolean columns = mode == DrawingMeasureView.Mode.COLUMNS;
  String corners = columns ? "Tablonun iki karşı köşesini seçin. Sütunlar soldan sağa profil, ölçü ve adet olmalı."
   : "Listenin iki karşı köşesini seçin. Varsa başlığı dahil edin. İki parmakla yakınlaştırabilirsiniz.";
  TextView directions = planLabel(content, corners, 14, Color.DKGRAY);
  DrawingMeasureView[] view = new DrawingMeasureView[1];
  DrawingMeasureView picker = new DrawingMeasureView(this, image, () -> {
   int count = view[0].pointCount();
   if (count < 2) directions.setText(corners);
   else if (columns && count == 2) directions.setText("Profil ve ölçü sütunlarının arasına dokunun.");
   else if (columns && count == 3) directions.setText("Ölçü ve adet sütunlarının arasına dokunun.");
   else directions.setText("Seçimi kontrol edip taramayı başlatın.");
  }, mode);
  view[0] = picker;
  content.addView(picker, new LinearLayout.LayoutParams(-1, dp(274)));
  Button undo = new Button(this);
  undo.setText("Son noktayı geri al");
  undo.setOnClickListener(v -> picker.undo());
  content.addView(undo);
  android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this).setTitle(columns ? "Profil, ölçü ve adet sütunları" : "Kesim tablosunun alanı")
   .setView(content).setNegativeButton("Vazgeç", null).setPositiveButton("Alanı tara", null).create();
  dialog.setOnShowListener(ignored -> dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   try {
    CutPhotoReader.Selection selection = picker.tableSelection();
    dialog.dismiss();
    retryPhoto(number, selection);
   } catch (IllegalArgumentException error) {
    Toast.makeText(this, error.getMessage(), Toast.LENGTH_SHORT).show();
   }
  }));
  dialog.show();
 }

 private void showPhotoSource(int number, String status) {
  LinearLayout card = planCard(body, 0xff13283a, 0xff20414d, 0xff55ddd5);
  planLabel(card, photoReview.sourceName(number), 19, Color.WHITE).setTypeface(null, Typeface.BOLD);
  if (status != null) planLabel(card, status, 14, 0xffffcc8b);
  String summary = photoReview.visionSummaries.get(number);
  if (summary != null) planLabel(card, "Yapay zekâ önerisi · " + summary, 14, 0xff9fecea);
  List<CutRow> rows = photoReview.detected.get(number);
  if (rows != null) {
   int missing = 0;
   for (CutRow row : rows) {
    if (row.draft == null ? row.length < 0 || row.qty < 0
     : row.draft[0].trim().isEmpty() || row.draft[1].trim().isEmpty()) missing++;
   }
   planLabel(card, rows.size() + " satır · " + missing + " satırda ölçü veya adet eksik", 13,
    missing > 0 ? 0xffffcc8b : 0xff9fecea);
   if (rows.stream().anyMatch(row -> row.code.isEmpty() && row.name.isEmpty())) {
    planLabel(card, "Profil yazmayan satırlara aynı profili verebilirsin. Yazılmamış adetler için 1 önerilir.", 13, 0xff9fecea);
    photoSelectionButton(card, "Adsız satırlara profil seç", () -> assignLooseCutProfile(rows));
   }
  }
  CutPhotoReader.Result scan = photoReview.scans.get(number);
  if (scan != null && scan.drawing != null) {
   int count = scan.drawing.positions().size();
   planLabel(card, count > 1 ? count + " ayrı çizim pozu bulundu." : "Bu kaynak çizim olarak okundu.", 14, 0xff9fecea);
   photoSelectionButton(card, "Sistem ve profilleri seç · Çizime aktar",
    () -> chooseDrawingDestination(scan.drawing, scan.preview));
  }
  if (scan != null && scan.preview != null) {
   if (scan.drawing == null && status != null)
    photoSelectionButton(card, "Çizim olarak aç", () -> chooseDrawingDestination(
     new DrawingDimensions(-1, -1), scan.preview));
   card.addView(new PhotoScanView(this, scan.preview, scan.highlights, false), new LinearLayout.LayoutParams(-1, dp(167)));
   photoSelectionButton(card, "Liste alanını seç ve yeniden tara", () -> selectCutArea(number, scan.original, DrawingMeasureView.Mode.AREA));
   if (status != null) photoSelectionButton(card, "Profil, ölçü ve adet sütunlarını seç", () ->
    selectCutArea(number, scan.original, DrawingMeasureView.Mode.COLUMNS));
  }
  if (photoReview.photoSources.containsKey(number))
   photoSelectionButton(card, "Gemini ile ayrıntılı oku · El yazısı ve çizim", () -> prepareGeminiCrop(number));
  Button remove = new Button(this);
  remove.setAllCaps(false);
  remove.setText("Kaynağı plandan çıkar");
  remove.setTextColor(0xffffddae);
  remove.setBackground(rgbPanel(0xff1b273b, 0xff413447, 0xffe4a26d));
  remove.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
   .setMessage(photoReview.sourceName(number) + " bu kesim planından çıkarılsın mı?")
   .setNegativeButton("Vazgeç", null).setPositiveButton("Plandan çıkar", (d, w) -> {
    savePhotoReview.run();
    photoReview.detected.remove(number);
    photoReview.failedPhotos.remove(number);
    CutDocumentPages.deleteRendered(this, photoReview.photoSources.remove(number));
    photoReview.scans.remove(number);
    photoReview.sourceNames.remove(number);
    photoReview.visionSummaries.remove(number);
    showDetected();
   }).show());
  card.addView(remove, new LinearLayout.LayoutParams(-1, dp(48)));
 }

 private void assignLooseCutProfile(List<CutRow> rows) {
  LinearLayout form = new LinearLayout(this);
  form.setOrientation(LinearLayout.VERTICAL);
  form.setPadding(dp(20), dp(8), dp(20), 0);
  EditText field = input(form, "Profil kodu veya adı", "");
  AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Adsız satırların profili")
   .setView(form).setNegativeButton("Vazgeç", null).setPositiveButton("Uygula", null).create();
  dialog.setOnShowListener(event -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
   String profile = field.getText().toString().trim();
   if (profile.isEmpty()) {
    field.setError("Profil kodu veya adı girin.");
    return;
   }
   if (savePhotoReview != null) savePhotoReview.run();
   for (CutRow row : rows) {
    if (row.code.isEmpty() && row.name.isEmpty()) row.name = profile;
   }
   dialog.dismiss();
   showDetected();
  }));
  dialog.show();
 }

 private void prepareGeminiCrop(int number) {
  prepareGeminiImage(photoReview.photoSources.get(number), null, (crop, cookies) -> runCutVision(number, crop, cookies));
 }

 void pickGeminiPhoto(PhotoResult<Uri> onPhoto) {
  if (pendingGeminiImage != null || cutVisionRunning) return;
  pendingGeminiImage = onPhoto;
  Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
   .addCategory(Intent.CATEGORY_OPENABLE)
   .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
  try {
   startActivityForResult(picker, PICK_GEMINI_IMAGE);
  } catch (RuntimeException error) {
   pendingGeminiImage = null;
   WorkshopDiagnostics.send("photo-picker");
   pdfMessage("Fotoğraf seçici açılamadı.");
  }
 }

 private interface GeminiUpload { void send(Bitmap crop, String cookies); }

 void scanGeminiDrawing(Uri uri, Bitmap image, PhotoResult<DrawingDimensions> onResult) {
  scanGeminiDrawingWithPhoto(uri, image, (result, crop) -> onResult.accept(result));
 }

 void scanGeminiDrawingWithPhoto(Uri uri, Bitmap image, java.util.function.BiConsumer<DrawingDimensions, Bitmap> onResult) {
  prepareGeminiImage(uri, image, (crop, cookies) -> {
   if (cutVisionRunning) return;
   LinearLayout target = body;
   beginGeminiScan();
   new Thread(() -> {
    try {
     DrawingDimensions result = readGeminiDrawing(crop, cookies);
     runOnUiThread(() -> {
      finishGeminiScan();
      if (!isDestroyed() && !isFinishing() && body == target) onResult.accept(result, crop);
     });
    } catch (java.io.IOException | org.json.JSONException | RuntimeException error) {
     showGeminiError(target, error);
    }
   }, "gemini-drawing").start();
  });
 }

 void requestSlideMasterScan(Runnable started,PhotoResult<DrawingDimensions> onResult,Runnable failed) {
  pickGeminiPhoto(uri->scanSlideMasterPhoto(uri,started,onResult,failed));
 }

 private void scanSlideMasterPhoto(Uri uri,Runnable started,PhotoResult<DrawingDimensions> onResult,Runnable failed) {
  prepareGeminiImage(uri, null, (image, cookies) -> {
   if (cutVisionRunning) return;
   cutVisionRunning=true;
   started.run();
   pdfMessage("Yapay zekâ fotoğrafı tarıyor. Bu sırada başka bir ekranı açabilirsiniz.");
   new Thread(() -> {
    try {
     DrawingDimensions found = null;
     try {
      CutVisionClient.Report cloud = CutVisionClient.scan(image, cookies);
      found = slideSheetDimensions(cloud.rows);
      if (found == null) found = cloud.drawing;
     } catch (CutVisionClient.Unavailable | java.net.SocketTimeoutException ignored) { }
     if (found == null || found.width <= 0 || found.height <= 0) {
      try (com.google.mlkit.vision.text.TextRecognizer model =
           TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
       CutPhotoReader.Result local = readCutsOnDevice(image, model);
       DrawingDimensions measured = slideSheetDimensions(local.rows);
       if (measured == null) measured = local.drawing;
       if (measured == null) measured = DrawingPhotoReader.scan(image, model);
       found = found == null ? measured : found.withFallback(measured);
      }
     }
     DrawingDimensions result = found;
     runOnUiThread(() -> {
      finishGeminiScan();
      if (!isDestroyed()&&!isFinishing())onResult.accept(result);
     });
    } catch (InterruptedException interrupted) {
     Thread.currentThread().interrupt();
     runOnUiThread(()->{finishGeminiScan();if(!isDestroyed()&&!isFinishing())failed.run();});
    } catch (java.io.IOException | org.json.JSONException | java.util.concurrent.ExecutionException | RuntimeException error) {
     runOnUiThread(()->{finishGeminiScan();if(!isDestroyed()&&!isFinishing())failed.run();});
    }
   }, "slidemaster-scan").start();
  });
 }

 private static DrawingDimensions slideSheetDimensions(List<CutRow> rows) {
  Map<String, int[]> values = new HashMap<>();
  for (CutRow row : rows) {
   String code = TemaCatalog.normalizeCode(row.code);
   if (code.isEmpty() || row.length < 0 || row.qty < 0) continue;
   int[] previous = values.put(code, new int[]{row.length, row.qty});
   if (previous != null && (previous[0] != row.length || previous[1] != row.qty)) return null;
  }
  int[] size = SlideMasterPlan.dimensionsFromReferenceRows(values);
  if (size == null) return null;
  return new DrawingDimensions(size[0], size[1]).withSource(
   "Kesim satırlarıyla eşleşen imalat eni önerildi. Dış eni fotoğrafla karşılaştırın.",
   Collections.emptyList(), Collections.emptyList());
 }

 private DrawingDimensions readGeminiDrawing(Bitmap photo, String cookies) throws java.io.IOException, org.json.JSONException {
  try {
   return expandDrawingPositions(CutVisionClient.scanDrawing(photo, cookies), photo, cookies);
  } catch (CutVisionClient.Unavailable | java.net.SocketTimeoutException error) {
   try (com.google.mlkit.vision.text.TextRecognizer recognizer =
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
    DrawingDimensions result = DrawingPhotoReader.scan(photo, recognizer);
    return result.withSource("Gemini kullanılamadı. Dış ölçüler cihazda tarandı.",
     result.xRecords, result.yRecords);
   } catch (InterruptedException interrupted) {
    Thread.currentThread().interrupt();
    throw new java.io.IOException("Cihaz taraması kesildi.", interrupted);
   } catch (java.util.concurrent.ExecutionException failure) {
    throw new java.io.IOException("Cihazda çizim taranamadı.", failure);
   }
  }
 }

 private DrawingDimensions expandDrawingPositions(DrawingDimensions cloud, Bitmap photo, String cookies) {
  List<DrawingDimensions.Position> cloudPositions = cloud == null ? Collections.emptyList() : cloud.positions();
  List<DrawingDimensions.Position> localPositions = Collections.emptyList();
  DrawingDimensions single = cloud;
  try (com.google.mlkit.vision.text.TextRecognizer recognizer =
       TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
   if (cloud != null && cloudPositions.isEmpty() && (cloud.sketch == null || cloud.sketch.frames <= 1)) {
    DrawingDimensions local = DrawingPhotoReader.scan(photo, recognizer);
    localPositions = local.positions();
    if (localPositions.isEmpty()) {
     if (cloud.hasGeometry()) single = cloud.enrichPosition(local);
     else if (usableSketch(local)) single = local.enrichPosition(cloud);
     else single = credibleCloudOutline(cloud) ? cloud : local;
     single = DrawingBatch.withReadingComparison(single, local, cloud);
    }
   } else {
    DrawingDimensions local = DrawingPhotoReader.scanPositions(photo, recognizer);
    if (local != null) localPositions = local.positions();
   }
  } catch (InterruptedException interrupted) {
   Thread.currentThread().interrupt();
   return cloud;
  } catch (java.util.concurrent.ExecutionException | RuntimeException error) {
   android.util.Log.w("ProfilKesimOCR", "Poz alanları ayrılamadı.", error);
  }
  List<DrawingDimensions.Position> regions = DrawingBatch.reconcile(localPositions, cloudPositions);
  if (regions.isEmpty()) return single;
  if (cookies != null && !cookies.isEmpty()) enrichDrawingRegions(regions, photo, cookies);
  return DrawingDimensions.batch(regions, regions.size() + " ayrı poz · Kayıtları, kanatları ve ölçüleri fotoğrafla karşılaştırın.");
 }

 private void enrichDrawingRegions(List<DrawingDimensions.Position> regions, Bitmap photo, String cookies) {
  java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
  Map<Integer, java.util.concurrent.Future<DrawingDimensions>> pending = new LinkedHashMap<>();
  try {
   for (int i = 0; i < regions.size() && pending.size() < 3; i++) {
    DrawingDimensions.Position region = regions.get(i);
    DrawingDimensions drawing = region.drawing;
    if (region.clipped || region.crossedOut || region.bounds == null || drawing.width > 0 && drawing.height > 0
     && drawing.sketch != null && !drawing.sketch.panels.isEmpty() && !drawing.sketch.records.isEmpty()) continue;
    pending.put(i, pool.submit(() -> {
     Bitmap crop = DrawingPhotoReader.positionCrop(photo, region);
     try {
      DrawingDimensions result = CutVisionClient.scanDrawing(crop, cookies);
      if (result.positions().size() == 1) result = result.positions().get(0).drawing;
      return DrawingBatch.withReadingComparison(drawing.enrichPosition(result), drawing, result);
     } finally {
      if (crop != photo) crop.recycle();
     }
    }));
   }
   long deadline = android.os.SystemClock.elapsedRealtime() + 70_000;
   for (Map.Entry<Integer, java.util.concurrent.Future<DrawingDimensions>> task : pending.entrySet()) {
    try {
     long left = Math.max(0, deadline - android.os.SystemClock.elapsedRealtime());
     DrawingDimensions drawing = task.getValue().get(left, java.util.concurrent.TimeUnit.MILLISECONDS);
     int index = task.getKey();
     regions.set(index, regions.get(index).withDrawing(drawing));
    } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException ignored) {
     // Keep the independently detected position even if its detailed Gemini request fails.
    }
   }
  } catch (InterruptedException interrupted) {
   Thread.currentThread().interrupt();
  } finally {
   pool.shutdownNow();
  }
 }

 private void beginGeminiScan() {
  cutVisionRunning = true;
  LinearLayout status=new LinearLayout(this);
  status.setGravity(Gravity.CENTER_VERTICAL);
  status.setPadding(dp(20),dp(19),dp(20),dp(19));
  status.setBackground(ProfilXVisuals.panel(this,0xff122630,0xff1c3941,0xff548c91,16));
  android.widget.ProgressBar spinner = new android.widget.ProgressBar(this);
  spinner.setIndeterminate(true);
  spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ProfilXVisuals.ACCENT));
  spinner.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  status.addView(spinner,new LinearLayout.LayoutParams(dp(38),dp(38)));
  TextView label = new TextView(this);
  label.setText("Yapay zekâ fotoğrafı tarıyor…");
  label.setTextColor(ProfilXVisuals.INK);
  label.setTextSize(16);
  label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  if (!InterfaceMotion.enabled(this)) spinner.setVisibility(View.GONE);
  LinearLayout.LayoutParams textSize = new LinearLayout.LayoutParams(0, -2, 1);
  if (spinner.getVisibility() == View.VISIBLE) textSize.setMarginStart(dp(16));
  status.addView(label, textSize);
  geminiProgress = new AlertDialog.Builder(this).setView(status).setCancelable(false).create();
  geminiProgress.show();
 }

 private void finishGeminiScan() {
  cutVisionRunning = false;
  if (geminiProgress == null) return;
  geminiProgress.dismiss();
  geminiProgress = null;
 }

 private void showGeminiError(LinearLayout target, Exception error) {
  WorkshopDiagnostics.send("photo-scan");
  runOnUiThread(() -> {
   finishGeminiScan();
   if (!isDestroyed() && !isFinishing() && body == target)
    pdfMessage(error instanceof java.io.IOException ? error.getMessage() : "Gemini sonucu okunamadı.");
  });
 }

 private Bitmap decodeGeminiPhoto(Uri uri) throws java.io.IOException {
  if (android.os.Build.VERSION.SDK_INT < 28) return decodeSampledPhoto(uri);
  android.graphics.ImageDecoder.Source source = android.graphics.ImageDecoder.createSource(getContentResolver(), uri);
  return android.graphics.ImageDecoder.decodeBitmap(source, (decoder, info, ignored) -> {
   decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
   int width = info.getSize().getWidth(), height = info.getSize().getHeight();
   int longest = Math.max(width, height);
   if (longest > 3600) decoder.setTargetSize(Math.max(1, width * 3600 / longest), Math.max(1, height * 3600 / longest));
  });
 }

 private void prepareGeminiImage(Uri source, Bitmap existing, GeminiUpload upload) {
  if ((source == null && existing == null) || cutVisionRunning) return;
  LinearLayout target = body;
  String cookies = BuildConfig.ACCESS_ORIGIN.isEmpty() ? null
   : android.webkit.CookieManager.getInstance().getCookie(CutVisionClient.ENDPOINT);
  cutVisionRunning = true;
  new Thread(() -> {
   try {
    Bitmap image = existing == null ? decodeGeminiPhoto(source) : existing;
    if (image == null) throw new java.io.IOException("Fotoğraf açılamadı.");
    runOnUiThread(() -> {
     finishGeminiScan();
     if (!isDestroyed() && !isFinishing() && target == body) {
      showGeminiFrame(image, cookies, upload);
     } else if (existing == null) image.recycle();
    });
   } catch (java.io.IOException | RuntimeException error) {
    runOnUiThread(() -> {
     finishGeminiScan();
     if (!isDestroyed() && !isFinishing() && target == body)
      pdfMessage(error instanceof java.io.IOException ? error.getMessage() : "Fotoğraf açılamadı.");
    });
   }
  }, "gemini-crop").start();
 }

 private void showGeminiFrame(Bitmap image, String cookies, GeminiUpload upload) {
  LinearLayout controls = new LinearLayout(this);
  controls.setOrientation(LinearLayout.VERTICAL);
  controls.setPadding(dp(12), 0, dp(12), dp(6));
  GeminiCropView frame = new GeminiCropView(this, image);
  frame.selectWholePhoto();
  int height = Math.min(dp(420), getResources().getDisplayMetrics().heightPixels / 2);
  controls.addView(frame, new LinearLayout.LayoutParams(-1, height));
  Button reset = new Button(this);
  reset.setText("Fotoğrafın tamamı");
  reset.setOnClickListener(view -> frame.selectWholePhoto());
  controls.addView(reset);
  new AlertDialog.Builder(this).setTitle("Okunacak alanı çerçevele")
   .setMessage("Birden fazla poz için tüm çizimleri ve ölçüleri çerçevede tut. Müşteri bilgilerini dışarıda bırak.")
   .setView(controls).setNegativeButton("Vazgeç", null)
   .setPositiveButton("Önizle", (dialog, which) -> confirmGeminiCrop(image, frame.selection(), cookies, upload)).show();
 }

 private void confirmGeminiCrop(Bitmap image, android.graphics.RectF area, String cookies, GeminiUpload upload) {
  int width = image.getWidth(), height = image.getHeight();
  int left = Math.max(0, (int) Math.ceil(area.left * width));
  int top = Math.max(0, (int) Math.ceil(area.top * height));
  int right = Math.min(width, (int) Math.floor(area.right * width));
  int bottom = Math.min(height, (int) Math.floor(area.bottom * height));
  if (right <= left || bottom <= top) {
   pdfMessage("Seçilen alan çok küçük.");
   return;
  }
  Bitmap cropped = Bitmap.createBitmap(image, left, top, right - left, bottom - top);
  Bitmap[] selection = {cropped};
  ImageView preview = new ImageView(this);
  preview.setImageBitmap(cropped);
  preview.setAdjustViewBounds(true);
  preview.setMaxHeight(dp(290));
  preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
  preview.setContentDescription("Gemini’ye gönderilecek fotoğraf alanı");
  LinearLayout previewPanel = new LinearLayout(this);
  previewPanel.setOrientation(LinearLayout.VERTICAL);
  previewPanel.addView(preview,new LinearLayout.LayoutParams(-1,-2));
  button(previewPanel,"90° döndür", () -> {
   Bitmap before = selection[0];
   selection[0] = CutPhotoReader.rotate(before,90);
   preview.setImageBitmap(selection[0]);
   if (before != image && before != cropped && before != selection[0]) before.recycle();
  });
  new AlertDialog.Builder(this).setTitle("Gemini’ye gönderilecek alan")
   .setMessage("Google’a yalnızca bu görüntü gönderilir. Müşteri adı, telefon veya gizli bilgiler görünüyorsa geri dön ve alanı yeniden seç.")
   .setView(previewPanel)
   .setNegativeButton("Yeniden seç", (dialog, which) -> showGeminiFrame(image, cookies, upload))
   .setPositiveButton("Gemini’ye gönder", (dialog, which) -> upload.send(selection[0], cookies)).show();
 }

 private void runCutVision(int number, Bitmap image, String cookies) {
  if (!photoReview.photoSources.containsKey(number) || cutVisionRunning) return;
  if (savePhotoReview != null) savePhotoReview.run();
  PhotoReview review = photoReview;
  LinearLayout target = body;
  beginGeminiScan();
  new Thread(() -> {
   try {
    CutVisionClient.Report cloud = null;
    try { cloud = CutVisionClient.scan(image, cookies); }
    catch (CutVisionClient.Unavailable | java.net.SocketTimeoutException ignored) { }
    DrawingDimensions combined = cloud == null ? null : cloud.drawing;
    if (cloud != null && (combined != null || cloud.rows.isEmpty())) {
     combined = expandDrawingPositions(combined, image, combined == null ? null : cookies);
     if (cloud.drawing == null && cloud.rows.isEmpty()) {
      DrawingDimensions rescanned = readGeminiDrawing(image, cookies);
      if (usableSketch(rescanned) || combined == null) combined = rescanned;
     }
    }
    if (cloud != null && combined != null && (cloud.rows.isEmpty() || !combined.positions().isEmpty())
     && (usableSketch(combined) || combined.hasValues())) {
     DrawingDimensions drawing = combined;
     runOnUiThread(() -> {
      finishGeminiScan();
      if (isDestroyed() || isFinishing() || target != body || review != photoReview) return;
      CutPhotoReader.Result previous = review.scans.get(number);
      Bitmap original = previous == null || previous.original == null ? image : previous.original;
      Bitmap preview = CutPhotoReader.thumbnail(image, 840);
      List<CutRow> rows = review.detected.get(number);
      if (!drawing.positions().isEmpty()) {
       review.detected.remove(number);
       rows = null;
      }
      review.scans.put(number, new CutPhotoReader.Result(
       rows == null ? Collections.emptyList() : rows, original, preview, Collections.emptyList(), drawing));
      review.failedPhotos.remove(number);
      review.visionSummaries.put(number, drawing.sourceText);
      showDetected();
      chooseDrawingDestination(drawing, preview);
     });
     return;
    }
    if (cloud != null && !cloud.rows.isEmpty()) {
     PhotoEvidence.locate(image, cloud.rows);
     CutVisionClient.Report result = cloud;
     runOnUiThread(() -> {
      finishGeminiScan();
      if (!isDestroyed() && !isFinishing() && target == body && review == photoReview)
       showCutVision(number, result, "Gemini");
     });
     return;
    }
    boolean unavailable = cloud == null;
    try (com.google.mlkit.vision.text.TextRecognizer model =
         TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
     CutPhotoReader.Result result = readCutsOnDevice(image, model);
     runOnUiThread(() -> {
      finishGeminiScan();
      if (isDestroyed() || isFinishing() || target != body || review != photoReview) return;
      if (result.drawing != null) {
       if (!review.detected.containsKey(number)) acceptScan(number, result);
       showDetected();
       chooseDrawingDestination(result.drawing, result.preview);
      } else if (!result.rows.isEmpty()) {
       showCutVision(number, new CutVisionClient.Report(result.rows, unavailable
        ? "Gemini kullanılamadı. Bu satırlar telefonda okundu."
        : "Gemini kesim satırı bulamadı. Bu satırlar telefonda okundu."), "Cihaz taraması");
      } else {
       if (!review.detected.containsKey(number)) {
        acceptScan(number, result);
        showDetected();
       }
       pdfMessage("Kesim satırı veya dış ölçü okunamadı. Kaynağı çizim olarak açıp ölçüleri girebilirsin.");
      }
     });
    }
   } catch (InterruptedException interrupted) {
    Thread.currentThread().interrupt();
    showGeminiError(target, new java.io.IOException("Tarama kesildi.", interrupted));
   } catch (java.io.IOException | org.json.JSONException | RuntimeException error) {
    showGeminiError(target, error);
   }
  }, "cut-vision").start();
 }

 private void showCutVision(int number, CutVisionClient.Report report, String sourceLabel) {
  List<CutRow> previous = photoReview.detected.get(number);
  ScrollView scroll = new ScrollView(this);
  LinearLayout list = new LinearLayout(this);
  list.setOrientation(LinearLayout.VERTICAL);
  list.setPadding(dp(12), dp(8), dp(12), dp(8));
  scroll.addView(list);
  TextView summary = new TextView(this);
  summary.setText("Cihaz okuması: " + (previous == null ? 0 : previous.size())
   + " satır · " + sourceLabel + ": " + report.rows.size() + " satır\n" + report.summary);
  list.addView(summary);
  Map<String, Bitmap> localIcons = new HashMap<>();
  Set<String> ambiguous = new HashSet<>();
  if (previous != null) for (CutRow row : previous) {
   if (row.code.isEmpty() || row.icon == null) continue;
   String code = row.code.trim().toUpperCase(Locale.ROOT);
   Bitmap earlier = localIcons.get(code);
   if (earlier == null) localIcons.put(code, row.icon);
   else if (earlier != row.icon) ambiguous.add(code);
  }
  for (CutRow row : report.rows) {
   String code = row.code.trim().toUpperCase(Locale.ROOT);
   if (row.icon == null && !ambiguous.contains(code)) row.icon = localIcons.get(code);
   LinearLayout card = planCard(list, 0xff13283a, 0xff20414d, 0xff55ddd5);
   boolean unnamed = row.code.isEmpty() && row.name.isEmpty();
   profileHeading(card, unnamed ? "Profil seçilmedi" : (row.code + " " + row.name).trim(), row.icon);
   if (!unnamed && row.icon == null) planLabel(card, "Kesit görseli okunamadı.", 13, 0xffffcc8b);
   planLabel(card, (row.length < 0 ? "Ölçü belirsiz" : ShopDimensions.mm(row.length) + " mm")
    + " · " + (row.qty < 0 ? "Adet belirsiz" : row.qty + " adet"), 14, 0xffd2e8f4);
   if (!row.readNote.isEmpty()) planLabel(card, row.readNote, 13, 0xffffcc8b);
  }
  new AlertDialog.Builder(this).setTitle("Yapay zekâ önerilerini karşılaştır")
   .setView(scroll).setNegativeButton("Cihaz okumasını koru", null)
   .setPositiveButton("Önerileri düzenlemeye al", (dialog, which) -> {
    photoReview.detected.put(number, report.rows);
    photoReview.failedPhotos.remove(number);
    photoReview.visionSummaries.put(number, report.summary.isEmpty() ? "Satırları belgeden kontrol et." : report.summary);
    showDetected();
   }).show();
 }

 String cutSourceName(int number) { return photoReview.sourceName(number); }

 private void photoSelectionButton(LinearLayout card, String label, Runnable select) {
  Button button = new Button(this);
  button.setAllCaps(false);
  button.setText(label);
  button.setTextColor(Color.WHITE);
  button.setBackground(rgbPanel(0xff172a3b, 0xff24505b, 0xff59e8ce));
  button.setOnClickListener(v -> select.run());
  InterfaceMotion.buttonFeedback(button);
  LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
  size.topMargin = dp(5);
  button.setMinHeight(dp(48));
  card.addView(button, size);
 }

 LinearLayout profileHeading(LinearLayout card, String name, Bitmap icon) {
  LinearLayout heading = new LinearLayout(this);
  heading.setGravity(Gravity.CENTER_VERTICAL);
  card.addView(heading, new LinearLayout.LayoutParams(-1, -2));
  if (icon != null) {
   ImageView preview = new ImageView(this);
   preview.setImageBitmap(icon);
   preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
   preview.setPadding(dp(5), dp(5), dp(5), dp(5));
   preview.setBackground(rgbPanel(0xffe5fbff, 0xffd4eafa, 0xff398ea0));
   preview.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   LinearLayout.LayoutParams iconSize = new LinearLayout.LayoutParams(dp(104), dp(72));
   iconSize.setMarginEnd(dp(12));
   heading.addView(preview, iconSize);
  }
  TextView label = text(name, 16);
  label.setTextColor(Color.WHITE);
  label.setTypeface(null, Typeface.BOLD);
  label.setPadding(0, dp(5), 0, dp(5));
  heading.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
  return heading;
 }

 private void editPhotoProfile(CutRow row) {
  LinearLayout form = new LinearLayout(this);
  form.setOrientation(LinearLayout.VERTICAL);
  form.setPadding(dp(20), dp(8), dp(20), 0);
  EditText name = new EditText(this), code = new EditText(this);
  name.setHint("Profil adı");
  name.setText(row.name);
  code.setHint("Profil kodu (varsa)");
  code.setText(row.code);
  name.setSingleLine(true);
  code.setSingleLine(true);
  form.addView(name, new LinearLayout.LayoutParams(-1, -2));
  form.addView(code, new LinearLayout.LayoutParams(-1, -2));
  android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
   .setTitle("Profili düzenle").setView(form).setNegativeButton("Vazgeç", null).setPositiveButton("Kaydet", null).create();
  dialog.setOnShowListener(d -> dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   String newName = name.getText().toString().trim();
   String newCode = code.getText().toString().trim().toUpperCase(Locale.ROOT);
   if (newName.isEmpty() && newCode.isEmpty()) {
    name.setError("Profil adını veya kodunu yazın.");
    return;
   }
   savePhotoReview.run();
   row.name = newName;
   row.code = newCode;
   dialog.dismiss();
   showDetected();
  }));
  dialog.show();
 }

 static final class ProfileCutPlan {
  final String code;
  String name;
  final int stock;
  final ArrayList<Integer> pieces = new ArrayList<>();
  Bitmap icon;

  ProfileCutPlan(String name, int stock, Bitmap icon) { this("", name, stock, icon); }

  ProfileCutPlan(String code, String name, int stock, Bitmap icon) {
   this.code = code;
   this.name = name;
   this.stock = stock;
   this.icon = icon;
  }

  List<CutPacking.Bar> pack(int kerf) {
   return CutPacking.pack(pieces, Collections.singletonList(stock), kerf);
  }
 }

 void showDetected() {
  page(photoReview.title + " · Kontrol");
  pageBack = photoReview.back == null ? null : this::closeTemaCutReview;
  int rowCount = 0;
  for (List<CutRow> rows : photoReview.detected.values()) {
   for (CutRow row : rows) if (photoReview.shows(row)) rowCount++;
  }
  note(photoReview.detected.size() + " kaynak okundu · " + rowCount + " profil satırı");
  for (Map.Entry<Integer, String> failed : photoReview.failedPhotos.entrySet()) showPhotoSource(failed.getKey(), failed.getValue());
  for (Map.Entry<Integer, CutPhotoReader.Result> scanned : photoReview.scans.entrySet()) {
   int number = scanned.getKey();
   if (scanned.getValue().drawing != null && !photoReview.detected.containsKey(number))
    showPhotoSource(number, null);
  }

  Map<CutRow, EditText[]> fields = new LinkedHashMap<>();
  Map<String, List<EditText>> stocks = new HashMap<>();
  Map<Integer, CheckBox> confirmations = new LinkedHashMap<>();
  boolean drawingOptimization = photoReview.optimizationDrawing != null;
  if (drawingOptimization) {
   DrawingDimensions drawing = photoReview.optimizationDrawing;
   Bitmap preview = photoReview.optimizationPreview;
   if (preview != null) body.addView(new PhotoScanView(this, preview, null, false), new LinearLayout.LayoutParams(-1, dp(160)));
   int positions = drawing.positions().size();
   if (positions > 0) {
    note(positions + " ayrı çizim alanı bulundu.");
    for (int index = 0; index < positions; index++) {
     DrawingDimensions.Position item = drawing.positions().get(index);
     String label = item.label.isEmpty() ? "Poz " + (index + 1) : item.label;
     if (preview != null && item.bounds != null) {
      button(label + " · Fotoğraftaki yeri", () -> {
       Bitmap crop = DrawingPhotoReader.positionCrop(preview, item);
       showPhotoEvidence(label, crop, null, () -> { if (crop != preview) crop.recycle(); });
      });
     }
    }
   }
   else if (usableSketch(drawing)) {
    String width = drawing.width > 0 ? ShopDimensions.mm(drawing.width) + " mm" : "okunamadı";
    String height = drawing.height > 0 ? ShopDimensions.mm(drawing.height) + " mm" : "okunamadı";
    note("Dış en: " + width + " · Dış boy: " + height);
   }
   String summary = photoReview.visionSummaries.get(1);
   if (summary != null && !summary.isEmpty()) note(summary);
   if (preview != null && usableSketch(drawing)) button(positions > 0 ? "Pozları çizim ekranında aç" : "Çizim ekranında aç",
    () -> chooseDrawingDestination(drawing, preview));
   if (photoReview.retryOptimization != null) button("Alanı yeniden seç ve tara", photoReview.retryOptimization);
   if (positions > 0 || drawing.width > 0 && drawing.height > 0) {
    button(positions > 0 ? "Poz seç ve dört kenarı taslağa ekle" : "Dört kenarı kesim taslağına ekle",
     () -> chooseRectangleCuts(drawing));
   }
  } else {
   addPhotoButtons(() -> { if (savePhotoReview != null) savePhotoReview.run(); });
  }
  boolean tema = photoReview.accept != null;
  if (rowCount > 0) note("Her kaynağın satırlarını kontrol edip onaylayın.");
  if (tema) note("Onaylanan her kaynak bir poz olur. Stok boyu ve testere payı Tema ekranından alınır.");

  for (Map.Entry<Integer, List<CutRow>> photo : photoReview.detected.entrySet()) {
   int number = photo.getKey();
   showPhotoSource(number, null);
   CheckBox confirmed = new CheckBox(this);
   boolean visible = false;
   for (CutRow row : photo.getValue()) {
    if (!photoReview.shows(row)) continue;
    visible = true;
    LinearLayout profile = planCard(body, 0xff121f38, 0xff244361, 0xff5685a4);
    LinearLayout profileHeader = profileHeading(profile, photoReview.profileTitle(row), row.icon);
    if (!row.readNote.isEmpty()) planLabel(profile, row.readNote, 13, 0xffffcc8b);
    if (row.evidence != null) {
     button(profile, "Ölçünün fotoğraftaki yerini göster", () -> {
      PhotoEvidence evidence = row.evidence;
      Bitmap crop = evidence.crop();
      showPhotoEvidence("Fotoğraftaki ölçü", crop, evidence, () -> evidence.releaseCrop(crop));
     });
    } else {
     CutPhotoReader.Result scan = photoReview.scans.get(number);
     Bitmap original = drawingOptimization ? photoReview.optimizationPreview : scan == null ? null : scan.preview;
     if (original != null) button(profile, "Kaynak fotoğrafı aç", () ->
      showPhotoEvidence("Kaynak fotoğraf", original, null, null));
    }
    TextView edit = text("Düzelt", 13);
    edit.setTextColor(0xff9deef1);
    edit.setMinHeight(dp(48));
    edit.setGravity(Gravity.CENTER);
    edit.setContentDescription("Profil adını ve kodunu düzelt");
    edit.setOnClickListener(v -> editPhotoProfile(row));
    profileHeader.addView(edit, new LinearLayout.LayoutParams(-2, -2));
    if (!tema) addProfileStockInput(profile, profileStockKey(row), stocks);
    String[] values = row.draft != null ? row.draft : new String[]{
     row.length < 0 ? "" : ShopDimensions.mm(row.length),
     row.qty < 0 ? (!drawingOptimization && row.code.isEmpty() && row.name.isEmpty() ? "1" : "") : String.valueOf(row.qty)};
    EditText measure = input(profile, "KESİM ÖLÇÜSÜ (mm)", values[0]);
    EditText quantity = input(profile, "KESİM ADEDİ", values[1]);
    measure.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
    quantity.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    if (values[0].trim().isEmpty()) measure.setError("Kesim ölçüsü okunamadı");
    if (values[1].trim().isEmpty()) quantity.setError("Kesim adedi okunamadı");
    if (row.qty == 0) planLabel(profile, "Adedi 0 olan satırlar kesime katılmaz.", 14, REMAIN_GREEN);
    android.text.TextWatcher invalidateConfirmation = new android.text.TextWatcher() {
     @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
     @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
      confirmed.setChecked(false);
     }
     @Override public void afterTextChanged(android.text.Editable text) {}
    };
    measure.addTextChangedListener(invalidateConfirmation);
    quantity.addTextChangedListener(invalidateConfirmation);
    fields.put(row, new EditText[]{measure, quantity});
   }
   if (!visible) {
    note("Bu kaynakta aktarılacak profil satırı yok.");
    continue;
   }
   confirmed.setText(photoReview.sourceName(number) + " için ölçüleri ve adetleri kontrol ettim.");
   confirmed.setTextColor(0xffeffaff);
   confirmed.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff5af4ca));
   addTextPanel(confirmed, 0xff15283b, 0xff244d5a, 0xff51cfc0);
   confirmations.put(number, confirmed);
  }

  if (rowCount > 0) button(tema ? "Onayla ve pozlara ekle"
   : drawingOptimization ? "Ölçüleri optimize et" : "Tüm kaynakları birlikte optimize et", () -> {
   if (!photoReview.failedPhotos.isEmpty()) {
    Toast.makeText(this, "Okunamayan listeyi yeniden tarayın veya kaynağı plandan çıkarın.", Toast.LENGTH_LONG).show();
    return;
   }
   for (Map.Entry<Integer, CheckBox> entry : confirmations.entrySet()) {
    if (!entry.getValue().isChecked()) {
     Toast.makeText(this, "Önce " + photoReview.sourceName(entry.getKey()) + " için ölçü ve adetleri onaylayın.", Toast.LENGTH_LONG).show();
     return;
    }
   }
   savePhotoReview.run();
   try {
    for (CutRow row : fields.keySet()) {
     if (row.code.isEmpty() && row.name.isEmpty() && !"0".equals(row.draft[1].trim()))
      throw new IllegalArgumentException("Kesime geçmeden önce her ölçünün profilini seçin.");
    }
    if (tema) {
     photoReview.accept.accept(photoReview.detected);
     releaseTemaCutReview();
    } else {
     int kerf = readKerf();
     Collection<ProfileCutPlan> plans = combinePhotoCuts(photoReview.detected, photoReview.stockDrafts);
     String title = drawingOptimization ? "Çizimdeki ölçülerden kesim planı"
      : photoReview.detected.size() + " kaynaktan birleşik kesim planı";
     showPhotoOptimization(plans, kerf, title);
    }
   } catch (IllegalArgumentException e) {
    Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
   }
  });

  if (tema) {
   savePhotoReview = () -> saveCutReviewFields(fields);
   addPhotoBackButton();
   return;
  }
  EditText saw = input("TESTERE PAYI (mm / kesim)", photoReview.extraDraft[4]);
  saw.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  note("Elle kesim ekle");
  EditText extraName = input("Profil kodu / adı", photoReview.extraDraft[0]);
  EditText extraMeasure = input("Kesim ölçüsü (mm)", photoReview.extraDraft[1]);
  EditText extraQuantity = input("Kesim adedi", photoReview.extraDraft[2]);
  EditText extraStock = input("Profil stok boyu (mm)", photoReview.extraDraft[3]);
  extraMeasure.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  extraQuantity.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  extraStock.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  EditText[] extraFields = {extraName, extraMeasure, extraQuantity, extraStock, saw};
  savePhotoReview = () -> {
   saveCutReviewFields(fields);
   for (Map.Entry<String, List<EditText>> entry : stocks.entrySet()) {
    String value = entry.getValue().get(0).getText().toString().trim();
    photoReview.stockDrafts.put(entry.getKey(), value);
    try {
     int length = Integer.parseInt(value);
     if (length > 0) getPreferences(MODE_PRIVATE).edit().putInt("stock_" + entry.getKey(), length).apply();
    } catch (NumberFormatException ignored) {}
   }
   photoReview.extraDraft = fieldValues(extraFields);
  };

  button(drawingOptimization ? "Kesimi taslağa ekle" : "Elle girilen kesim için plan oluştur", () -> {
   savePhotoReview.run();
   try {
    String name = photoReview.extraDraft[0].trim();
    if (name.isEmpty()) throw new IllegalArgumentException("Profilin kodunu veya adını yazın.");
    int size = ShopDimensions.tenths(photoReview.extraDraft[1], "Kesim ölçüsü");
    int quantity = cutNumber(photoReview.extraDraft[2], "Kesim adedi");
    int stock = ShopDimensions.tenths(photoReview.extraDraft[3], "Stok boyu");
    int kerf = readKerf();
    if (quantity == 0) throw new IllegalArgumentException("Kesim adedi en az 1 olmalı.");
    validateCut(size, quantity, stock, name);
    if (drawingOptimization) {
     CutRow row = new CutRow("", name, size, quantity, null);
     photoReview.stockDrafts.put(profileStockKey(row), photoReview.extraDraft[3]);
     photoReview.extraDraft[0] = photoReview.extraDraft[1] = photoReview.extraDraft[2] = "";
     appendDrawingCut(row);
     showDetected();
     return;
    }
    ProfileCutPlan plan = new ProfileCutPlan(name, stock, null);
    for (int i = 0; i < quantity; i++) plan.pieces.add(size);
    if (photoReview == generalReview || photoReview == albertReview) photoReview.historyId = null;
    showPhotoOptimization(Collections.singletonList(plan), kerf, "Elle girilen kesim");
   } catch (IllegalArgumentException e) {
    Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
   }
  });

  if (photoReview.photoNumber > 0) button("Yeni fotoğraf planı başlat", () -> new android.app.AlertDialog.Builder(this)
   .setMessage("Bu plandaki fotoğraflar ve düzenlenen kesim satırları temizlensin mi? Profil stok boyları saklanır.")
   .setNegativeButton("Vazgeç", null)
   .setPositiveButton("Yeni plan", (dialog, which) -> {
    savePhotoReview.run();
    photoReview.detected.clear();
    photoReview.stockDrafts.clear();
    photoReview.photoNumber = 0;
    photoReview.failedPhotos.clear();
    for (Uri source : photoReview.photoSources.values()) CutDocumentPages.deleteRendered(this, source);
    photoReview.historyId = null;
    photoReview.photoSources.clear();
    photoReview.scans.clear();
    photoReview.sourceNames.clear();
    photoReview.visionSummaries.clear();
    photoReview.extraDraft = new String[]{"", "", "", String.valueOf(DEFAULT_PROFILE_STOCK), String.valueOf(DEFAULT_KERF)};
    photo();
   }).show());
  addPhotoBackButton();
 }

 private void showPhotoEvidence(String title, Bitmap image, PhotoEvidence evidence, Runnable cleanup) {
  PhotoScanView preview = new PhotoScanView(this, image, evidence == null ? null : evidence.highlights(), false);
  preview.setContentDescription(title);
  FrameLayout frame = new FrameLayout(this);
  frame.addView(preview, new FrameLayout.LayoutParams(-1, dp(300)));
  AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(frame)
   .setPositiveButton("Kapat", null).create();
  if (cleanup != null) dialog.setOnDismissListener(ignored -> cleanup.run());
  dialog.show();
 }

 private void saveCutReviewFields(Map<CutRow, EditText[]> fields) {
  for (Map.Entry<CutRow, EditText[]> entry : fields.entrySet()) {
   entry.getKey().draft = fieldValues(entry.getValue());
  }
 }

 int readKerf() {
  int kerf = ShopDimensions.tenths(photoReview.extraDraft[4], "Testere payı");
  if (kerf < 0) throw new IllegalArgumentException("Testere payı negatif olamaz.");
  return kerf;
 }

 static Collection<ProfileCutPlan> combinePhotoCuts(Map<Integer, List<CutRow>> photos,
                                                    Map<String, String> stocks) {
  Map<String, ProfileCutPlan> plans = new LinkedHashMap<>();
  for (Map.Entry<Integer, List<CutRow>> photo : photos.entrySet()) {
   for (CutRow row : photo.getValue()) {
    String label = (row.code + " " + row.name).trim();
    String context = label + " · Fotoğraf " + photo.getKey();
    int quantity = cutNumber(row.draft[1], context + " kesim adedi");
    if (quantity == 0) continue;
    int size = ShopDimensions.tenths(row.draft[0], context + " kesim ölçüsü");
    String key = profileStockKey(row);
    int stock = ShopDimensions.tenths(stocks.get(key), label + " stok boyu");
    validateCut(size, quantity, stock, context);
    ProfileCutPlan plan = plans.get(key);
    if (plan == null) {
     plan = new ProfileCutPlan(row.code, row.name, stock, row.icon);
     plans.put(key, plan);
    } else {
     if (plan.icon == null) plan.icon = row.icon;
     if (plan.name.isEmpty()) plan.name = row.name;
    }
    for (int i = 0; i < quantity; i++) plan.pieces.add(size);
   }
  }
  if (plans.isEmpty()) throw new IllegalArgumentException("En az bir geçerli kesim girin.");
  return plans.values();
 }

 static String profileStockKey(CutRow row) {
  return row.code.isEmpty() ? "NAME:" + CutSheet.identity(row.name) : row.code;
 }

 void addProfileStockInput(LinearLayout card, String code, Map<String, List<EditText>> stocks) {
  int saved = getPreferences(MODE_PRIVATE).getInt("stock_" + code, DEFAULT_PROFILE_STOCK);
  String length = photoReview.stockDrafts.get(code);
  if (length == null) length = String.valueOf(saved);
  EditText stock = input(card, "PROFİL STOK BOYU (mm)", length);
  stock.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  List<EditText> peers = stocks.get(code);
  if (peers == null) {
   peers = new ArrayList<>();
   stocks.put(code, peers);
  }
  List<EditText> matchingFields = peers;
  matchingFields.add(stock);
  stock.addTextChangedListener(new android.text.TextWatcher() {
   @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
   @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
    String value = text.toString();
    if (value.equals(photoReview.stockDrafts.put(code, value))) return;
    for (EditText field : matchingFields) {
     if (field != stock && !value.contentEquals(field.getText())) field.setText(value);
    }
   }
   @Override public void afterTextChanged(android.text.Editable text) {}
  });
 }

 String[] fieldValues(EditText[] fields) {
  String[] values = new String[fields.length];
  for (int i = 0; i < fields.length; i++) values[i] = fields[i].getText().toString();
  return values;
 }

 static int cutNumber(String value, String label) {
  try {
   return Integer.parseInt(value == null ? "" : value.trim());
  } catch (NumberFormatException e) {
   throw new IllegalArgumentException(label + ": geçerli bir sayı girin.");
  }
 }

 static void validateCut(int size, int quantity, int stock, String label) {
  if (size <= 0 || quantity < 0 || quantity > 1000 || stock <= 0) {
   throw new IllegalArgumentException(label + ": ölçüyü, adedi ve stok boyunu kontrol edin.");
  }
  if (size > stock) {
   throw new IllegalArgumentException(label + ": kesim " + ShopDimensions.mm(stock) + " mm stoğa sığmıyor.");
  }
 }

 private void savePhotoHistory(Collection<ProfileCutPlan> profiles, int kerf, String source) {
  if (photoReview.historyId == null) photoReview.historyId = UUID.randomUUID().toString();
  Bundle data = new Bundle();
  data.putInt("kerf", kerf);
  boolean dealer = photoReview == albertReview || photoReview.dealerHistory;
  data.putString("historyTitle", dealer ? "Albert Genau · Kesim optimizasyonu" : source);
  data.putBoolean("albert", dealer);
  ArrayList<Bundle> stored = new ArrayList<>();
  for (ProfileCutPlan plan : profiles) {
   Bundle profile = new Bundle();
   profile.putString("code", plan.code);
   profile.putString("name", plan.name);
   profile.putInt("stock", plan.stock);
   profile.putIntegerArrayList("pieces", plan.pieces);
   stored.add(profile);
  }
  data.putParcelableArrayList("profiles", stored);
  saveHistory(photoReview.historyId, PHOTO_HISTORY, data, false);
 }

 private void restorePhotoHistory(String id, Bundle data) {
  PhotoReview review = new PhotoReview(PHOTO_HISTORY, null, null, this::history);
  review.historyId = id;
  review.dealerHistory = data.getBoolean("albert");
  review.extraDraft[4] = ShopDimensions.mm(data.getInt("kerf"));
  List<CutRow> rows = new ArrayList<>();
  ArrayList<Bundle> profiles = data.getParcelableArrayList("profiles");
  if (profiles == null || profiles.isEmpty()) throw new IllegalArgumentException("Kesim bulunamadı.");
  for (Bundle profile : profiles) {
   Map<Integer, Integer> counts = new LinkedHashMap<>();
   for (int length : profile.getIntegerArrayList("pieces")) counts.merge(length, 1, Integer::sum);
   for (Map.Entry<Integer, Integer> cut : counts.entrySet()) {
    for (int remaining = cut.getValue(); remaining > 0; remaining -= 1000) {
     int quantity = Math.min(1000, remaining);
     CutRow row = new CutRow(profile.getString("code", ""), profile.getString("name", ""), cut.getKey(), quantity, null);
     row.draft = new String[]{ShopDimensions.mm(row.length), String.valueOf(row.qty)};
     review.stockDrafts.put(profileStockKey(row), ShopDimensions.mm(profile.getInt("stock")));
     rows.add(row);
    }
   }
  }
  review.detected.put(1, rows);
  review.sourceNames.put(1, data.getString("historyTitle", PHOTO_HISTORY));
  review.photoNumber = 1;
  photoReview = review;
  showDetected();
 }

 void showPhotoOptimization(Collection<ProfileCutPlan> profiles, int kerf, String source) {
  LinearLayout cards = new LinearLayout(this);
  cards.setOrientation(LinearLayout.VERTICAL);
  int allBars = 0, allPieces = 0;
  Map<ProfileCutPlan, List<CutPacking.Bar>> packed = new LinkedHashMap<>();
  long remaining = 0, net = 0;
  int commonLength = profiles.iterator().next().stock;
  for (ProfileCutPlan plan : profiles) {
   if (commonLength != plan.stock) commonLength = 0;
   List<CutPacking.Bar> bars = plan.pack(kerf);
   LinearLayout group = planCard(cards, 0xff172b44, 0xff254662, 0xff597d9b);
   packed.put(plan, bars);
   profileHeading(group, (plan.code + " " + plan.name).trim(), plan.icon);
   planLabel(group, "Stok " + ShopDimensions.mm(plan.stock) + " mm  ·  " + plan.pieces.size() + " parça", 14, 0xffd2e8f4);
   allPieces += plan.pieces.size();
   for (int i = 0; i < bars.size(); i++) {
    CutPacking.Bar bar = bars.get(i);
    int waste = plan.stock - bar.used;
    remaining += waste;
    net += bar.used - (long) kerf * bar.pieces.size();
    planBar(group, i + 1, bar.pieces, plan.stock, kerf, waste, allBars < 12, ShopDimensions.PER_MM);
    allBars++;
   }
  }
  savePhotoHistory(profiles, kerf, source);
  page(photoReview == albertReview ? "Albert Genau · Kesim optimizasyonu" : "Kesim optimizasyon sonucu");
  boolean fromDrawing = photoReview.optimizationDrawing != null;
  if (fromDrawing) pageBack = this::showDetected;
  note(source);
  planSummary(commonLength, kerf, allBars, allPieces, net, remaining, ShopDimensions.PER_MM);
  button("Toplu optimizasyon PDF’sini indir", () -> exportPhotoOptimization(source, packed, kerf));
  button("Atölye kesim modu ve artık stok", () -> pickWorkshopColor("Profil rengi · isteğe bağlı", color -> {
   try {
    extras().cutMode(source, workshopPhotoPlan(source, packed, kerf, color), kerf, color,
     () -> showPhotoOptimization(profiles, kerf, source));
   } catch (IllegalArgumentException error) { pdfMessage(error.getMessage()); }
  }));
  body.addView(cards);
  button(fromDrawing ? "Kesimleri ve stok boylarını düzenle" : "Fotoğrafları ve stok boylarını düzenle", this::showDetected);
  button("Ana menü", () -> home());
 }

 private void exportPhotoOptimization(String source, Map<ProfileCutPlan, List<CutPacking.Bar>> plans, int kerf) {
  if (preparingTemaPdf || pendingTemaPdf != null) {
   pdfMessage("Önce açık PDF kaydetme işlemini tamamlayın.");
   return;
  }
  preparingTemaPdf = true;
  pdfMessage("Toplu optimizasyon PDF’si hazırlanıyor…");
  new Thread(() -> {
   java.io.File file = null;
   try {
    file = java.io.File.createTempFile("photo_cut_", ".pdf", getCacheDir());
    try (java.io.OutputStream out = new java.io.FileOutputStream(file)) {
     TamBalkonPdf.writePhotoPlan(out, source, plans, kerf);
    }
   } catch (java.io.IOException | RuntimeException error) {
    if (file != null) file.delete();
    completePdfWrite(false, "", false);
    return;
   }
   java.io.File saved = file;
   runOnUiThread(() -> {
    preparingTemaPdf = false;
    if (isDestroyed() || isFinishing()) { saved.delete(); return; }
    pendingTemaPdf = saved;
    Intent destination = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf")
     .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "ProfilX - Toplu Kesim Optimizasyonu.pdf");
    try {
     startActivityForResult(destination, SAVE_TEMA_PDF);
    } catch (RuntimeException error) {
     pendingTemaPdf = null;
     saved.delete();
     pdfMessage("PDF kaydetme ekranı açılamadı.");
    }
   });
  }, "photo-cut-pdf").start();
 }

 static final int CUT_RED = 0xffef4963;
 static final int REMAIN_GREEN = 0xff2ddd9e;
 static final int KERF_GOLD = 0xfff3bf60;

 GradientDrawable gradient(int start, int end, int border) {
  GradientDrawable background = new GradientDrawable(
   GradientDrawable.Orientation.TL_BR, new int[]{start, end});
  background.setCornerRadius(dp(16));
  background.setStroke(dp(1), border);
  return background;
 }

 android.graphics.drawable.Drawable rgbPanel(int start,int end,int edge) {
  return ProfilXVisuals.panel(this,start,end,ProfilXVisuals.translucent(edge,142),14);
 }

 void addTextPanel(TextView view, int start, int end, int edge) {
  addTextPanel(body, view, start, end, edge);
 }

 void addTextPanel(LinearLayout parent, TextView view, int start, int end, int edge) {
  view.setBackground(rgbPanel(start, end, edge));
  view.setPadding(dp(14), dp(12), dp(14), dp(12));
  LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
  params.setMargins(0, dp(7), 0, dp(3));
  parent.addView(view, params);
 }

 void reveal(android.view.View view, int delay) {
  if (!InterfaceMotion.enabled(this)) return;
  view.setAlpha(.84f);
  view.setTranslationY(dp(5));
  view.animate().alpha(1f).translationY(0f).setStartDelay(Math.min(100,delay))
   .setDuration(160).setInterpolator(InterfaceMotion.ARRIVE).start();
 }

 LinearLayout planCard(LinearLayout parent, int start, int end, int border) {
  LinearLayout card = new LinearLayout(this);
  card.setOrientation(LinearLayout.VERTICAL);
  card.setPadding(dp(14), dp(12), dp(14), dp(12));
  card.setBackground(rgbPanel(start, end, border));
  card.setElevation(dp(3));
  LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
  params.setMargins(0, dp(10), 0, 0);
  parent.addView(card, params);
  return card;
 }

 void lightPanel(LinearLayout panel) {
  LedTrace trace = new LedTrace(this);
  panel.getOverlay().add(trace);
  panel.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
   trace.layout(0, 0, right - left, bottom - top);
   if(InterfaceMotion.ambient(this))trace.lightUp();
  });
  panel.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
   @Override public void onViewAttachedToWindow(View view) { }
   @Override public void onViewDetachedFromWindow(View view) { trace.setActive(false); }
  });
 }

 TextView planLabel(LinearLayout card, String value, int size, int color) {
  TextView label = text(value, size);
  label.setPadding(0, dp(3), 0, dp(3));
  label.setTextColor(color);
  card.addView(label);
  return label;
 }

 void planSummary(int length, int kerf, int bars, int count, long net, long remaining) {
  planSummary(length, kerf, bars, count, net, remaining, 1);
 }

 void planSummary(int length, int kerf, int bars, int count, long net, long remaining, int unitsPerMm) {
  LinearLayout card = planCard(body, 0xff10233e, 0xff17485a, 0xff46dfdb);
  planLabel(card, bars + " stok profili  ·  " + count + " parça", 23, Color.WHITE)
   .setTypeface(null, Typeface.BOLD);
  String stockLabel = length > 0 ? "Stok " + formatMm(length, unitsPerMm) + " mm" : "Karma stok boyları";
  planLabel(card, stockLabel + "  ·  Testere payı " + formatMm(kerf, unitsPerMm) + " mm/kesim", 14, 0xffd2e8f4);
  planLabel(card, "Kesim " + formatMm(net, unitsPerMm) + " mm", 16, 0xffff8c9d);
  planLabel(card, "Kalan " + formatMm(remaining, unitsPerMm) + " mm", 16, 0xff6af5c0);
  long sawUsed = (long) kerf * count;
  if (kerf > 0) planLabel(card, "Toplam testere payı " + formatMm(sawUsed, unitsPerMm) + " mm", 14, KERF_GOLD);
  long stockTotal = net + remaining + sawUsed;
  if (stockTotal > 0) planLabel(card, String.format(new Locale("tr", "TR"), "Kalan stok %% %.1f", 100d * remaining / stockTotal), 14, 0xffb4e3e3);
  reveal(card, 0);
 }

 void planBar(LinearLayout parent, int number, List<Integer> cuts, int length, int kerf,
              int remaining, boolean animated) {
  planBar(parent, number, cuts, length, kerf, remaining, animated, 1);
 }

 void planBar(LinearLayout parent, int number, List<Integer> cuts, int length, int kerf,
              int remaining, boolean animated, int unitsPerMm) {
  planBar(parent, number, cuts, length, kerf, remaining, animated, unitsPerMm, null);
 }

 void planBar(LinearLayout parent, int number, List<Integer> cuts, int length, int kerf,
              int remaining, boolean animated, int unitsPerMm, List<TemaCutBatch.Piece> positions) {
  LinearLayout card = planCard(parent, 0xff121c33, 0xff203453, 0xff557b9b);
  planLabel(card, "Stok profil " + number + "  ·  " + formatMm(length, unitsPerMm) + " mm", 17, Color.WHITE)
   .setTypeface(null, Typeface.BOLD);
  StockBar bar = new StockBar(cuts, length, kerf);
  LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(27));
  params.setMargins(0, dp(9), 0, dp(9));
  card.addView(bar, params);
  StringBuilder sizes = new StringBuilder();
  for (int i = 0; i < cuts.size(); i++) {
   if (i > 0) sizes.append(positions == null ? "  ·  " : "\n");
   sizes.append(formatMm(cuts.get(i), unitsPerMm));
   if (positions != null) {
    TemaCutBatch.Piece piece = positions.get(i);
    sizes.append(" [").append(piece.position);
    if (!piece.ends.isEmpty()) sizes.append(" / ").append(piece.ends);
    sizes.append(']');
   }
  }
  planLabel(card, "Kesilen (mm)  " + sizes, 14, 0xffff8c9d);
  planLabel(card, "Kalan  " + formatMm(remaining, unitsPerMm) + " mm", 15, 0xff6af5c0);
  if (animated) {
   reveal(card, Math.min(160, number * 35));
   bar.animateFill();
  }
 }

 static String formatMm(long value, int unitsPerMm) {
  if (unitsPerMm == 1) return Long.toString(value);
  return ShopDimensions.roundedMm(value);
 }

 final class StockBar extends android.view.View {
  private final List<Integer> cuts;
  private final int length;
  private final int kerf;
  private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
  private final android.graphics.RectF bounds = new android.graphics.RectF();
  private final android.graphics.Path outline = new android.graphics.Path();
  private android.graphics.LinearGradient bevel;
  private float fill = 1f;
  private ValueAnimator animator;

  StockBar(List<Integer> cuts, int length, int kerf) {
   super(MainActivity.this);
   this.cuts = cuts;
   this.length = length;
   this.kerf = kerf;
   setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }

  void animateFill() {
   if (!InterfaceMotion.enabled(MainActivity.this)) return;
   fill = 0f;
   animator = ValueAnimator.ofFloat(0f, 1f);
   animator.setDuration(740);
   animator.setInterpolator(InterfaceMotion.ARRIVE);
   animator.addUpdateListener(value -> {
    fill = (float) value.getAnimatedValue();
    invalidate();
   });
   animator.start();
  }

  @Override protected void onDetachedFromWindow() {
   if (animator != null) animator.cancel();
   animator = null;
   fill = 1f;
   super.onDetachedFromWindow();
  }

  @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
   super.onSizeChanged(width, height, oldWidth, oldHeight);
   bounds.set(0, 0, width, height);
   outline.reset();
   outline.addRoundRect(bounds, dp(9), dp(9), android.graphics.Path.Direction.CW);
   bevel = new android.graphics.LinearGradient(0f, 0f, 0f, Math.max(1, height),
    new int[]{0x75ffffff, 0x16ffffff, 0x38031119},
    new float[]{0f, .40f, 1f}, android.graphics.Shader.TileMode.CLAMP);
  }

  @Override protected void onDraw(android.graphics.Canvas canvas) {
   super.onDraw(canvas);
   canvas.save();
   canvas.clipPath(outline);
   canvas.drawColor(0xff263d4b);
   canvas.clipRect(0, 0, getWidth() * fill, getHeight());
   float scale = getWidth() / (float) length;
   long offset = 0;
   for (int i = 0; i < cuts.size(); i++) {
    int cut = cuts.get(i);
    paint.setColor(REMAIN_GREEN);
    canvas.drawRect(offset * scale, 0, (offset + cut) * scale, getHeight(), paint);
    offset += cut;
    paint.setColor(KERF_GOLD);
    canvas.drawRect(offset * scale, 0, (offset + kerf) * scale, getHeight(), paint);
    offset += kerf;
    if (offset < length) {
     paint.setColor(0xff66263b);
     canvas.drawLine(offset * scale, 0, offset * scale, getHeight(), paint);
    }
   }
   paint.setColor(CUT_RED);
   canvas.drawRect(offset * scale, 0, getWidth(), getHeight(), paint);
   paint.setShader(bevel);
   canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
   paint.setShader(null);
   if (fill > 0f && fill < 1f) {
    float endpoint = getWidth() * fill;
    paint.setColor(0x64fbfff6);
    canvas.drawRect(Math.max(0, endpoint - dp(2)), 0, endpoint, getHeight(), paint);
   }
   canvas.restore();
   paint.setColor(0x8ab0d6d6);
   paint.setStrokeWidth(dp(1));
   paint.setStyle(android.graphics.Paint.Style.STROKE);
   canvas.drawRoundRect(.5f, .5f, getWidth() - .5f, getHeight() - .5f, dp(9), dp(9), paint);
   paint.setStyle(android.graphics.Paint.Style.FILL);
  }
 }

 private void addOptimizationRow(LinearLayout panel, List<EditText[]> rows, String size, String count) {
  LinearLayout row = new LinearLayout(this);
  row.setOrientation(LinearLayout.HORIZONTAL);
  panel.addView(row);
  EditText length = input(row, "Ölçü (mm)", size);
  EditText quantity = input(row, "Adet", count);
  length.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  quantity.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  length.setLayoutParams(new LinearLayout.LayoutParams(0, dp(58), 2));
  quantity.setLayoutParams(new LinearLayout.LayoutParams(0, dp(58), 1));
  EditText[] fields = {length, quantity};
  rows.add(fields);
  Button remove = new Button(this);
  remove.setText("×");
  remove.setContentDescription("Kesim satırını kaldır");
  row.addView(remove, new LinearLayout.LayoutParams(dp(48), dp(58)));
  remove.setOnClickListener(v -> {
   rows.remove(fields);
   panel.removeView(row);
  });
 }

 void opt() { opt(UUID.randomUUID().toString(), null); }

 private void opt(String historyId, Bundle restored) {
  page("Profil kesim optimizasyonu");
  button("Fotoğrafla tara", () -> showPhotoActions(generalReview, this::opt));
  EditText profileName = input("PROFİL İSMİ", "");
  profileName.setSingleLine(true);
  note("Her satıra ölçü × adet girin. Stok boylarını noktalı virgülle ayırabilirsiniz. Testere payı her kesimde stok boyundan düşülür.");
  EditText stock = input("HAM PROFİL BOYU (mm)", String.valueOf(DEFAULT_PROFILE_STOCK));
  EditText kerf = input("TESTERE PAYI (mm / kesim)", String.valueOf(DEFAULT_KERF));
  kerf.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  EditText cuts = new EditText(this);
  restoreFields(restored, profileName, stock, kerf, cuts);
  List<EditText[]> rows = new ArrayList<>();
  LinearLayout fieldsPanel = planCard(body, 0xff172b44, 0xff254662, 0xff597d9b);
  for (String saved : cuts.getText().toString().split("[\\n;]+")) {
   if (saved.trim().isEmpty()) continue;
   String[] pair = saved.split("(?i)\\s*[x×*]\\s*", 2);
   addOptimizationRow(fieldsPanel, rows, pair[0], pair.length > 1 ? pair[1] : "1");
  }
  if (rows.isEmpty()) addOptimizationRow(fieldsPanel, rows, "", "1");
  button("+ Kesim satırı ekle", () -> addOptimizationRow(fieldsPanel, rows, "", "1"));
  button("Kesim planı oluştur", () -> {
   try {
    List<Integer> stocks = ShopDimensions.stocks(stock.getText().toString());
    int saw = ShopDimensions.tenths(kerf.getText().toString(), "Testere payı");
    List<Integer> pieces = new ArrayList<>();
    StringBuilder entries = new StringBuilder();
    for (EditText[] row : rows) {
     String length = row[0].getText().toString().trim();
     if (length.isEmpty()) continue;
     if (entries.length() > 0) entries.append('\n');
     entries.append(length).append('×').append(row[1].getText().toString().trim());
    }
    cuts.setText(entries);
    for (String row : cuts.getText().toString().split("[\\n;]+")) {
     if (row.trim().isEmpty()) continue;
     String[] fields = row.split("(?i)\\s*[x×*]\\s*", -1);
     if (fields.length > 2) throw new IllegalArgumentException("Her satıra ölçü × adet girin.");
     int size = ShopDimensions.tenths(fields[0], "Kesim ölçüsü");
     int quantity = fields.length == 1 ? 1 : cutNumber(fields[1], "Kesim adedi");
     if (quantity < 1 || quantity > 1000 || pieces.size() + quantity > 3000) {
      throw new IllegalArgumentException("Kesim adetlerini kontrol edin. Bir plana en fazla 3000 parça ekleyebilirsiniz.");
     }
     for (int i = 0; i < quantity; i++) pieces.add(size);
    }
    if (pieces.isEmpty()) throw new IllegalArgumentException("En az bir kesim ölçüsü girin.");
    List<CutPacking.Bar> bars = CutPacking.pack(pieces, stocks, saw);
    long net = 0, remaining = 0;
    for (int piece : pieces) net += piece;
    int common = bars.get(0).stock;
    for (CutPacking.Bar bar : bars) {
     remaining += bar.remaining();
     if (common != bar.stock) common = 0;
    }
    saveFields(historyId, "Optimizasyon", profileName, stock, kerf, cuts);
    page(photoReview == albertReview ? "Albert Genau · Kesim optimizasyonu" : "Kesim optimizasyon sonucu");
    planSummary(common, saw, bars.size(), pieces.size(), net, remaining, ShopDimensions.PER_MM);
    String name = profileName.getText().toString().trim();
    LinearLayout profile = planCard(body, 0xff172b44, 0xff254662, 0xff597d9b);
    profileHeading(profile, name.isEmpty() ? "Profil" : name, null);
    for (int i = 0; i < bars.size(); i++) {
     CutPacking.Bar bar = bars.get(i);
     planBar(profile, i + 1, bar.pieces, bar.stock, saw, bar.remaining(), i < 12, ShopDimensions.PER_MM);
    }
    button("Atölye kesim modunu aç", () -> {
     TemaCutBatch.Result workshop = new TemaCutBatch.Result();
     String code = name.isEmpty() ? "Profil" : name;
     TemaCutBatch.Profile group = new TemaCutBatch.Profile(code, code);
     workshop.profiles.put(code, group);
     for (CutPacking.Bar bar : bars) {
      List<TemaCutBatch.Piece> steps = new ArrayList<>();
      for (int length : bar.pieces) steps.add(new TemaCutBatch.Piece(code, length, ""));
      group.bars.add(new TemaCutBatch.Bar(bar, steps, null));
     }
     workshop.barCount = bars.size();
     workshop.pieceCount = pieces.size();
     extras().cutMode(code, workshop, saw, "", () -> opt(historyId, null));
    });
    button("Yeni kesim planı", this::opt);
    button("Ana menü", () -> home());
   } catch (IllegalArgumentException error) {
    Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show();
   }
  });
  button("Ana menü", () -> home());
 }
 static final class GlassRow {
  final TextView heading, result;
  final EditText width, height, quantity;

  GlassRow(TextView heading, TextView result, EditText width, EditText height, EditText quantity) {
   this.heading = heading;
   this.result = result;
   this.width = width;
   this.height = height;
   this.quantity = quantity;
  }
 }

 void glass() { glass(UUID.randomUUID().toString(), null); }

 private void glass(String historyId, Bundle restored) {
  page("Cam m² Hesaplama");
  LinearLayout cards = new LinearLayout(this);
  cards.setOrientation(LinearLayout.VERTICAL);
  body.addView(cards, new LinearLayout.LayoutParams(-1, -2));
  ArrayList<GlassRow> rows = new ArrayList<>();
  TextView total = text("", 21);
  Runnable clearResults = () -> {
   if (total.getVisibility() != android.view.View.VISIBLE) return;
   total.setVisibility(android.view.View.GONE);
   for (GlassRow row : rows) row.result.setVisibility(android.view.View.GONE);
  };
  addGlassRow(cards, rows, clearResults);
  if (restored != null) {
   int count = restored.getInt("count", 1);
   while (rows.size() < count) addGlassRow(cards, rows, clearResults);
   for (int i = 0; i < rows.size(); i++) {
    GlassRow row = rows.get(i);
    row.width.setText(restored.getString("w" + i, ""));
    row.height.setText(restored.getString("h" + i, ""));
    row.quantity.setText(restored.getString("q" + i, "1"));
   }
  }
  button("Cam ekle", () -> {
   clearResults.run();
   addGlassRow(cards, rows, clearResults);
  });
  button("Toplam m² hesapla", () -> {
   calculateGlass(rows, total);
   if (total.getVisibility() != View.VISIBLE) return;
   Bundle data = new Bundle();
   data.putInt("count", rows.size());
   for (int i = 0; i < rows.size(); i++) {
    GlassRow row = rows.get(i);
    data.putString("w" + i, row.width.getText().toString());
    data.putString("h" + i, row.height.getText().toString());
    data.putString("q" + i, row.quantity.getText().toString());
   }
   saveHistory(historyId, "Cam m²", data, false);
  });
  total.setTypeface(null, Typeface.BOLD);
  total.setTextColor(0xffa7ffdd);
  addTextPanel(total, 0xff122a42, 0xff17525a, 0xff4cf0c2);
  total.setVisibility(android.view.View.GONE);
  total.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
  button("Ana menü", () -> home());
 }

 void addGlassRow(LinearLayout cards, List<GlassRow> rows, Runnable clearResults) {
  boolean first = rows.isEmpty();
  LinearLayout card = planCard(cards, 0xff13233f, 0xff263f62, 0xff58aec6);
  TextView heading = planLabel(card, "Cam " + (rows.size() + 1), 18, Color.WHITE);
  heading.setTypeface(null, Typeface.BOLD);
  EditText width = input(card, "En (mm)", "");
  EditText height = input(card, "Yükseklik (mm)", "");
  EditText quantity = input(card, "Cam adedi", "1");
  TextView result = planLabel(card, "", 15, 0xff88f9d0);
  result.setVisibility(android.view.View.GONE);
  GlassRow row = new GlassRow(heading, result, width, height, quantity);
  rows.add(row);
  android.text.TextWatcher watcher = new android.text.TextWatcher() {
   @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
   @Override public void onTextChanged(CharSequence text, int start, int before, int count) { clearResults.run(); }
   @Override public void afterTextChanged(android.text.Editable text) {}
  };
  for (EditText field : new EditText[]{width, height, quantity}) {
   field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
    | (field == quantity ? 0 : android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL));
   field.addTextChangedListener(watcher);
  }
  if (!first) {
   Button remove = new Button(this);
   remove.setAllCaps(false);
   remove.setText("Camı kaldır");
   remove.setTextColor(0xffffd5df);
   remove.setBackground(rgbPanel(0xff34243e, 0xff51354f, 0xffaa719b));
   card.addView(remove, new LinearLayout.LayoutParams(-1, dp(48)));
   remove.setOnClickListener(view -> {
    clearResults.run();
    rows.remove(row);
    cards.removeView(card);
    for (int i = 0; i < rows.size(); i++) rows.get(i).heading.setText("Cam " + (i + 1));
   });
   reveal(card, 0);
  }
 }

 void calculateGlass(List<GlassRow> rows, TextView total) {
  ArrayList<String> results = new ArrayList<>();
  java.math.BigDecimal area = java.math.BigDecimal.ZERO;
  long pieces = 0;
  for (GlassRow row : rows) {
   int width = positiveGlassLength(row.width, "Cam eni");
   int height = positiveGlassLength(row.height, "Cam yüksekliği");
   int quantity;
   try {
    quantity = val(row.quantity);
    if (quantity <= 0) throw new NumberFormatException();
   } catch (NumberFormatException e) {
    row.quantity.setError("Sıfırdan büyük bir adet girin.");
    quantity = 0;
   }
   if (width == 0 || height == 0 || quantity == 0) {
    (width == 0 ? row.width : height == 0 ? row.height : row.quantity).requestFocus();
    return;
   }
   java.math.BigDecimal single = ShopDimensions.area(width, height, 1);
   java.math.BigDecimal subtotal = ShopDimensions.area(width, height, quantity);
   pieces += quantity;
   area = area.add(subtotal);
   results.add(ShopDimensions.mm(width) + " × " + ShopDimensions.mm(height) + " mm  ·  " + quantity
    + " adet\nTek cam " + ShopDimensions.squareMeters(single) + " m²  ·  Toplam "
    + ShopDimensions.squareMeters(subtotal) + " m²");
  }
  for (int i = 0; i < rows.size(); i++) {
   TextView result = rows.get(i).result;
   result.setText(results.get(i));
   result.setVisibility(android.view.View.VISIBLE);
  }
  total.setText("Genel toplam " + ShopDimensions.squareMeters(area) + " m²\n" + pieces + " adet cam");
  total.setVisibility(android.view.View.VISIBLE);
  reveal(total, 0);
 }

 int positiveGlassLength(EditText field, String label) {
  try {
   int value = ShopDimensions.tenths(field.getText().toString(), label);
   if (value > 0) return value;
   field.setError("Sıfırdan büyük bir ölçü girin.");
  } catch (IllegalArgumentException e) {
   field.setError(e.getMessage());
  }
  return 0;
 }

 void panels(){ panels(UUID.randomUUID().toString(), null); }

 private void panels(String historyId, Bundle restored) {
  page("Kanat bölme hesabı");
  note("Net açıklığı seçilen kanat adedine böler. Profil ve montaj paylarını toplam düşüm alanına girin.");
  EditText w=input("AÇIKLIK ENİ (mm)","");
  EditText n=input("KANAT ADEDİ","");
  EditText ded=input("TOPLAM DÜŞÜM (mm)","0");
  int decimal = android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL;
  w.setInputType(decimal);
  ded.setInputType(decimal);
  n.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  restoreFields(restored, w, n, ded);
  TextView answer = text("", 16);
  answer.setTextColor(0xffeffaff);
  answer.setVisibility(View.GONE);
  addTextPanel(answer, 0xff14233e, 0xff285575, 0xff4ecade);
  button("Hesapla",()->{
   try{
    int width = ShopDimensions.tenths(w.getText().toString(), "Açıklık eni");
    int count = cutNumber(n.getText().toString(), "Kanat adedi");
    int deduction = ShopDimensions.tenths(ded.getText().toString(), "Toplam düşüm");
    int net = width - deduction;
    if (width <= 0 || count <= 0 || deduction < 0 || net < count) {
     throw new IllegalArgumentException("Net açıklık, düşüm ve kanat adedini kontrol edin.");
    }
    int base = net / count, extra = net % count;
    String widths = extra == 0 ? count + " × " + ShopDimensions.mm(base) + " mm"
     : extra + " × " + ShopDimensions.mm(base + 1) + " mm  ·  " + (count - extra) + " × " + ShopDimensions.mm(base) + " mm";
    saveFields(historyId, "Kanat bölme", w, n, ded);
    answer.setText("Net açıklık " + ShopDimensions.mm(net) + " mm\n" + widths);
    answer.setVisibility(View.VISIBLE);
   } catch (IllegalArgumentException e) {
    answer.setVisibility(View.GONE);
    Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
   }
  });
  button("Ana menü",()->home());
 }
}
