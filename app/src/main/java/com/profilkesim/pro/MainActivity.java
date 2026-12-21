package com.profilkesim.pro;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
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
 private LedTrace mastheadTrace;
 private int activeCount = -1;
 private TextView activeUsers;

 void setActiveCount(int count) {
  activeCount = count;
  if (activeUsers != null) activeUsers.setText(presenceLabel(count));
  if (compositeWorkspace != null) compositeWorkspace.setActiveCount(count);
 }
 private String presenceLabel(int count) {
  return count < 0 ? "Çevrimiçi sayısı bekleniyor" : count + " çevrimiçi";
 }
 private boolean rgbRunning;
 private TemaWorkshop temaWorkshop;
 private TamBalkonWorkshop tamBalkon;
 private PaintPreparationWorkshop paintPreparation;
 private void openPaintPreparation() {
  if (paintPreparation == null) paintPreparation = new PaintPreparationWorkshop(this);
  paintPreparation.show();
 }
 private static final int STOCK_IMPORT_FILE=7541, STOCK_SPEECH=7542;
 private static final int PROFILE_VIDEO=7544;
 private PhotoResult<Uri> pendingProfileVideo;
 void openProfileVideo(boolean camera,PhotoResult<Uri> callback){
  if(pendingProfileVideo!=null)return;pendingProfileVideo=callback;
  Intent intent=camera?new Intent(android.provider.MediaStore.ACTION_VIDEO_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_DURATION_LIMIT,25).putExtra(android.provider.MediaStore.EXTRA_VIDEO_QUALITY,1):new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("video/*").addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
  try{startActivityForResult(intent,PROFILE_VIDEO);}catch(RuntimeException e){pendingProfileVideo=null;Toast.makeText(this,"Video açılamadı. Galeriden kısa video seçin.",Toast.LENGTH_LONG).show();}
 }
 private PhotoResult<Uri> pendingStockImport;
 private PhotoResult<String> pendingStockSpeech;
 void openStockImport(PhotoResult<Uri> callback){
  pendingStockImport=callback;
  try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),STOCK_IMPORT_FILE);}catch(RuntimeException e){pendingStockImport=null;Toast.makeText(this,"Dosya seçici açılamadı.",Toast.LENGTH_LONG).show();}
 }
 void openStockSpeech(PhotoResult<String> callback){
  pendingStockSpeech=callback;
  try{startActivityForResult(new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,"tr-TR").putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,"Ölçü ve adet söyleyin"),STOCK_SPEECH);}catch(RuntimeException e){pendingStockSpeech=null;Toast.makeText(this,"Bu cihazda ses tanıma kullanılamıyor.",Toast.LENGTH_LONG).show();}
 }
 private SmartCutStation smartCutStation;
 private static final int SMART_CUT_MIC=7543;
 void openSmartCutStation(PieceInventoryWorkshop stock){
  page("Akıllı Kesim Takibi");
  smartCutStation=new SmartCutStation(this,stock);
  smartCutStation.show();
  WorkshopMusic.leaveForeground();
  smartCutStation.resume();
 }
 void requestSmartCutMic(){if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},SMART_CUT_MIC);else if(smartCutStation!=null)smartCutStation.micPermission(true);}
 private void closeSmartCutStation(){if(smartCutStation!=null){SmartCutStation old=smartCutStation;smartCutStation=null;old.close();if(screenResumed)WorkshopMusic.enterForeground(this);}}
 private final CompanyStockSync companyStock=new CompanyStockSync(this);
 CompanyStockSync companyStock(){return companyStock;}
 private final CompanyArchiveSync companyArchive=new CompanyArchiveSync(this);
 CompanyArchiveSync companyArchive(){return companyArchive;}
 private void openFactoryWorkshop() {
  String account=historyAccount();if(account==null){openPieceInventory(this::home);return;}
  page("Akıllı Atölye yükleniyor");pageBack=this::home;note("Firma kayıtları yükleniyor…");LinearLayout target=body;
  companyStock.load(account,session->{if(body==target)new FactoryWorkshop(this,this::home,session).open();},error->{if(body==target){page("Akıllı Atölye");pageBack=this::home;note(error);button("Firma ve stok yönetimi",this::openPieceInventory);button("Tekrar dene",this::openFactoryWorkshop);button("Geri dön",this::home);}});
 }
 private void openPieceInventory() { openPieceInventory(this::home); }
 void openPieceInventory(Runnable back) {
  String account=historyAccount();
  if(account==null){
   page("Stok ve Raf Yönetimi");pageBack=back;
   note("Malzeme kayıtlarını açmak için hesabınızla giriş yapın.");
   button("Geri dön",back);return;
  }
  page("Firma stoğu yükleniyor");pageBack=back;note("Ortak stok sunucudan alınıyor…");LinearLayout target=body;
  companyStock.load(account,session->{if(body==target)new PieceInventoryWorkshop(this,back,account,session).show();},error->{if(body==target){if(error.startsWith("Firma stok yetkiniz")){new CompanyMembershipWorkshop(this,back).open();return;}page("Firma stoğu");pageBack=back;note(error);button("Firma oluştur / davetler",()->new CompanyMembershipWorkshop(this,back).open());button("Tekrar dene",()->openPieceInventory(back));button("Geri dön",back);}});
 }
 private final Map<TemaCatalog.Series, TemaWorkshop> temaWorkshops = new java.util.EnumMap<>(TemaCatalog.Series.class);
 private final PhotoReview generalReview = new PhotoReview("Fotoğraflardan kesim listesi", null, null, null);
 private final PhotoReview albertReview = new PhotoReview("Albert Genau İmalat Kesim Listesi", null, null, null);
 private PhotoReview photoReview = generalReview;
 private static final int SAVE_TEMA_PDF = 48;
 private static final int SAVE_MEASURE_SVG = 133;
 private byte[] pendingMeasureSvg;
 interface SvgSaveStatus { void show(String message, boolean failed); }
 private SvgSaveStatus measureSvgStatus;
 private java.io.File pendingTemaPdf;
 private CompositeWorkspace compositeWorkspace;
 private boolean preparingTemaPdf;
 private boolean photoBatchRunning;
 private boolean cutVisionRunning;
 private GeminiBatchQueue<Uri> activeGeminiBatch;
 private LinearLayout scanPanel;
 private Runnable savePhotoReview;
 private CutRow reviewErrorRow;
 private String reviewErrorMessage="";
 private boolean compactCutReview;
 private static final int CUT_REVIEW_PAGE_SIZE = 8;
 Runnable pageBack;
 static final int PHONE_CONTACTS_PERMISSION = 132;
 private PhoneContactsPage phoneContacts;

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
  boolean optimizationOnly, paintPreparation;
  int manualPosition, reviewPage;
  String manualProfile="";
  int defaultStock=DEFAULT_PROFILE_STOCK;
  final Set<Integer> confirmedSources = new HashSet<>();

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
   if (optimizationOnly) return ProfileScanDetails.title(row.code, row.name);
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
  int length;
  int qty;
  Bitmap icon;
  int[] sectionBox, positionBox;
  String paintCustomer="",paintColor="";
  String manufacturer = "", system = "", reportRef = "", catalogCode = "", reportLastCode = "";
  int reportPage = -1, reportPages = -1, groupTop = -1, groupBottom = -1;
  boolean logikal, continuation, iconFromCatalog, localPartial, sourceVerified;
  boolean leftAngleFromOutline, rightAngleFromOutline;
  String[] draft;
  String readNote = "", position = "", leftAngle = "", rightAngle = "";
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
 private static final int PICK_GEMINI_IMAGES=134;
 private static final int CAPTURE_PROJECT_PHOTO=126;
 private static final int CAMERA_PERMISSION_REQUEST=127;
 private static final int SAVE_MONTAGE_CLIP=128;
 private byte[] pendingMontageClip;
 private java.util.function.Consumer<Boolean> cameraPermissionResult;
 private Uri pendingProjectCamera;
 private PhotoResult<Uri> pendingProjectPhoto;
 private PhotoResult<Uri> pendingGeminiImage;
 private PhotoResult<List<Uri>> pendingGeminiImages;
 int navy=0xff173447,teal=0xff087e89;
 int dp(int n){return (int)(n*getResources().getDisplayMetrics().density);}
 TextView text(String s,int size){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);
  t.setTextColor(navy);t.setPadding(dp(12),dp(12),dp(12),dp(12));return t;
 }
 private WorkshopClock clock;
 private boolean screenResumed;
 private boolean openingIntroShown;
 private TextView homeTime, homeDate, homeTimeSource;
 private Button musicButton;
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

 void page(String title) {
  page(title, false);
 }

 void page(String title, boolean home) {
  closeSmartCutStation();
  if (compositeWorkspace != null) {
   root.removeView(compositeWorkspace);
   compositeWorkspace.destroy();
   compositeWorkspace = null;
  }
  savePhotoReview = null;
  compactCutReview = false;
  pageBack = null;
  phoneContacts = null;
  historyStatusView = null;
  refreshHistoryView = null;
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
   if (mastheadTrace != null) mastheadTrace.setActive(false);
   shell.removeView(root);
  }
  backdrop.setHome(home);
  root=new LinearLayout(this);root.setOrientation(1);
  shell.addView(root, new FrameLayout.LayoutParams(-1, -1));
  View previousSupport = shell.findViewWithTag("profilx-support");
  if (previousSupport != null) shell.removeView(previousSupport);
  Button support = new Button(this);
  support.setTag("profilx-support");
  support.setText("?");
  support.setContentDescription("Canlı destek hattı");
  support.setTextColor(0xff083426);
  support.setTextSize(21);
  support.setPadding(0, 0, 0, 0);
  android.graphics.drawable.GradientDrawable supportBackground = new android.graphics.drawable.GradientDrawable();
  supportBackground.setShape(android.graphics.drawable.GradientDrawable.OVAL);
  supportBackground.setColor(0xff66ecc0);
  support.setBackground(supportBackground);
  support.setElevation(dp(8));
  support.setOnClickListener(view -> AccessGate.openSupport(this));
  FrameLayout.LayoutParams supportPosition = new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.BOTTOM | Gravity.END);
  supportPosition.setMarginEnd(dp(16));
  supportPosition.bottomMargin = dp(16);
  shell.addView(support, supportPosition);
  LoginLights workspaceLights = new LoginLights(this);
  root.getOverlay().add(workspaceLights);
  root.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
   workspaceLights.layout(0, 0, right - left, bottom - top));
  FrameLayout header = new FrameLayout(this);
  header.setBackground(rgbPanel(0xf9142332, 0xf9193440, 0xff58838c));
  LinearLayout masthead = new LinearLayout(this);
  masthead.setGravity(Gravity.CENTER_VERTICAL);
  masthead.setMinimumHeight(dp(61));
  masthead.setPadding(dp(12), dp(8), dp(12), dp(8));

  ImageView appIcon = new ImageView(this);
  appIcon.setImageResource(R.drawable.profilx_launcher);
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

  TextView brand = text("OptiProfil", 21);
  brand.setTextColor(0xffffdfa6);
  brand.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
  brand.setLetterSpacing(.055f);
  brand.setPadding(0, 0, 0, 0);
  identity.addView(brand);

  TextView tagline = new InterfaceMotion.Tagline(this, this::rgbRunning);
  tagline.setText("MUHAMMET CAN . K");
  tagline.setTextSize(13);
  tagline.setTypeface(null, Typeface.BOLD);
  tagline.setTextColor(0xffc7f9ef);
  tagline.setShadowLayer(dp(3), 0, 0, 0x8a995dff);
  tagline.setPadding(0, dp(2), 0, 0);
  identity.addView(tagline);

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
  accountActions.setGravity(Gravity.CENTER_HORIZONTAL);
  masthead.addView(accountActions, new LinearLayout.LayoutParams(-2, -2));
  Button account = new Button(this);
  account.setText("Hesabım");
  account.setAllCaps(false);
  account.setTextSize(12);
  WorkshopActions.style(this, account, WorkshopActions.Tone.DOCUMENT);
  account.setMinWidth(dp(76));
  account.setPadding(dp(9), 0, dp(9), 0);
  Runnable openAccount = AccessGate.accountAction(this);
  account.setOnClickListener(view -> {
   android.widget.PopupMenu menu = new android.widget.PopupMenu(this, view);
   menu.getMenu().add("Hesabım").setOnMenuItemClickListener(item -> {
    openAccount.run();
    return true;
   });
   menu.getMenu().add("Ayarlar").setOnMenuItemClickListener(item -> {
    AccessGate.openSettings(this);
    return true;
   });
   menu.getMenu().add("Güncellemeleri kontrol et · " + BuildConfig.VERSION_NAME).setOnMenuItemClickListener(item -> {
    ((ProfilXApplication)getApplication()).checkForUpdates(this);
    return true;
   });
   menu.getMenu().add("Uygulama izinleri").setOnMenuItemClickListener(item -> {
    startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
      Uri.fromParts("package", getPackageName(), null)));
    return true;
   });
   menu.getMenu().add("Tam ekran arama izni").setOnMenuItemClickListener(item -> {
    ChatNotifications.openFullScreenSettings(this);
    return true;
   });
   menu.getMenu().add("Hesaptan çık").setOnMenuItemClickListener(item -> {
    AccessGate.logoutAction(this).run();
    return true;
   });
   menu.show();
  });
  accountActions.addView(account, new LinearLayout.LayoutParams(-1, dp(44)));
  InterfaceMotion.buttonFeedback(account);
  musicButton = WorkshopMusic.toggleButton(this);
  musicButton.setTextSize(11);
  musicButton.setMinWidth(0);
  musicButton.setPadding(dp(3), 0, dp(3), 0);
  WorkshopActions.style(this, musicButton, WorkshopActions.Tone.DOCUMENT);
  accountActions.addView(musicButton, new LinearLayout.LayoutParams(-1, dp(36)));
  updateMusicButton();

  header.addView(masthead, new FrameLayout.LayoutParams(-1, -2));
  LedTrace trace = new LedTrace(this);
  mastheadTrace = trace;
  header.getOverlay().add(trace);
  header.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
   trace.layout(0, 0, right - left, bottom - top));
  LinearLayout.LayoutParams headerSize = new LinearLayout.LayoutParams(-1, -2);
  headerSize.setMargins(dp(10), dp(7), dp(10), dp(4));
  root.addView(header, headerSize);
  mastheadTrace.setActive(screenResumed && InterfaceMotion.enabled(this));
  activeUsers = null;
  if (home) {
   LinearLayout shortcuts = new LinearLayout(this);
   shortcuts.setOrientation(LinearLayout.VERTICAL);
   shortcuts.setPadding(dp(12), 0, dp(12), dp(3));
   activeUsers = text(presenceLabel(activeCount), 13);
   activeUsers.setTextColor(0xffb7f6ca);
   activeUsers.setPadding(dp(5), dp(3), dp(5), dp(3));
   activeUsers.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
   shortcuts.addView(activeUsers, new LinearLayout.LayoutParams(-1, -2));
   LinearLayout quickAccess = new LinearLayout(this);
   shortcuts.addView(quickAccess, new LinearLayout.LayoutParams(-1, -2));
   homeShortcut(quickAccess, "Bildirimler", R.drawable.ic_home_bell,
    () -> openDrawingWorkspace("Bildirimler", "feedback", this::home));
   homeShortcut(quickAccess, "Telefonumdaki Kişiler", R.drawable.ic_home_people, this::openPhoneContacts);
   homeShortcut(quickAccess, "Canlı Sohbet", R.drawable.ic_live_chat, AccessGate.chatAction(this));
   root.addView(shortcuts, new LinearLayout.LayoutParams(-1, -2));
  }

  ScrollView scroll=new ScrollView(this);
  scroll.setFillViewport(true);
  root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
  body=new LinearLayout(this);body.setOrientation(1);
  body.setPadding(dp(14),dp(8),dp(14),dp(22));scroll.addView(body);
  if (home) {
   buildHomeIdentity(title);
  } else {
   button("← Geri", this::onBackPressed);
   TextView h = text(title, 24);
   h.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
   h.setTextColor(Color.WHITE);
   addTextPanel(h, 0xff132432, 0xff173b47, 0xff548b95);
  }
  if (!home) reveal(body, 0);
 }
 private void homeShortcut(LinearLayout row, String title, int icon, Runnable action) {
  Button shortcut = new Button(this);
  shortcut.setText(title);
  shortcut.setAllCaps(false);
  shortcut.setTextSize(12);
  shortcut.setMaxLines(2);
  shortcut.setMinWidth(0);
  shortcut.setPadding(dp(3), dp(4), dp(3), dp(4));
  WorkshopActions.style(this, shortcut, WorkshopActions.Tone.PRIMARY);
  shortcut.setCompoundDrawablesWithIntrinsicBounds(0, icon, 0, 0);
  shortcut.setCompoundDrawablePadding(dp(2));
  shortcut.setOnClickListener(view -> action.run());
  InterfaceMotion.buttonFeedback(shortcut);
  LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(64), 1);
  if (row.getChildCount() > 0) size.setMarginStart(dp(5));
  row.addView(shortcut, size);
 }
 private void buildHomeIdentity(String title) {
  LinearLayout card = planCard(body, 0xf5102440, 0xfa145562, 0xff8bd9d1);
  lightPanel(card);
  LinearLayout row = new LinearLayout(this);
  row.setGravity(Gravity.CENTER_VERTICAL);
  card.addView(row, new LinearLayout.LayoutParams(-1, -2));
  LinearLayout appIdentity = new LinearLayout(this);
  appIdentity.setOrientation(LinearLayout.VERTICAL);
  LinearLayout.LayoutParams identitySize = new LinearLayout.LayoutParams(0, -2, 1f);
  identitySize.setMarginEnd(dp(9));
  row.addView(appIdentity, identitySize);
  TextView name = planLabel(appIdentity, title, 26, 0xfff2fcff);
  name.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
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
  appIdentity.addView(guide, new LinearLayout.LayoutParams(-1, dp(48)));

  LinearLayout clockPanel = new LinearLayout(this);
  clockPanel.setOrientation(LinearLayout.VERTICAL);
  clockPanel.setGravity(Gravity.CENTER);
  clockPanel.setPadding(dp(6), dp(8), dp(6), dp(8));
  clockPanel.setBackground(rgbPanel(0xff122b3d, 0xff244858, 0xff7bc8ca));
  row.addView(clockPanel, new LinearLayout.LayoutParams(dp(110), -2));
  homeTime = planLabel(clockPanel, "", 17, 0xffb9fff1);
  homeTime.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
  homeDate = planLabel(clockPanel, "", 12, 0xfff7e0b6);
  homeTimeSource = planLabel(clockPanel, "", 10, 0xffb5d8e1);
  updateHomeClock();
 }

 private void updateMusicButton() {
  if (musicButton != null) musicButton.setText(WorkshopMusic.enabled(this) ? "Müziği kapat" : "Müziği aç");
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
 Button button(String s, Runnable r) { return button(body, s, r); }

 Button button(LinearLayout parent, String s, Runnable r) {
  Button b=new Button(this);b.setText(s);b.setAllCaps(false);
  WorkshopActions.style(this, b, WorkshopActions.byLabel(s));
  b.setPadding(dp(12), 0, dp(12), 0);
  b.setElevation(dp(4));
  InterfaceMotion.buttonFeedback(b);
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(54));
  p.setMargins(0,dp(6),0,dp(6));parent.addView(b,p);
  if (parent == body && body.getChildCount() < 10) reveal(b, body.getChildCount() * 24);
  b.setOnClickListener(v -> r.run());
  return b;
 }

 void homeButton(String label, int iconResource, WorkshopActions.Tone tone, int accent, Runnable action) {
  LinearLayout tile = new LinearLayout(this);
  tile.setGravity(Gravity.CENTER_VERTICAL);
  tile.setMinimumHeight(dp(59));
  tile.setPaddingRelative(dp(15), dp(9), dp(15), dp(9));
  tile.setBackground(WorkshopActions.surface(this, tone, accent));
  ImageView icon = new ImageView(this);
  icon.setImageResource(iconResource);
  icon.setColorFilter(accent);
  icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  tile.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));
  TextView caption = text(label, 16);
  caption.setTextColor(0xfff5fbff);
  caption.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
  caption.setPaddingRelative(dp(13), 0, 0, 0);
  caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  tile.addView(caption, new LinearLayout.LayoutParams(0, -2, 1f));
  TextView arrow = text("›", 25);
  arrow.setTextColor(accent);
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
  LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
  size.setMargins(0, dp(5), 0, dp(5));
  body.addView(tile, size);
  reveal(tile, body.getChildCount() * 26);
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
  openingIntroShown = state != null && state.getBoolean("openingIntroShown");
  getWindow().setStatusBarColor(0xff0b1925);
  getWindow().setNavigationBarColor(0xff081620);
  clock = new WorkshopClock(this);
  clock.refresh();
  if (state != null) {
   String cachedPdf = state.getString("pendingTemaPdf");
   pendingWorkspacePdfName = state.getString("pendingWorkspacePdfName");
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
  if (temaWorkshop == null) home();
 }
 @Override protected void onSaveInstanceState(Bundle out) {
  super.onSaveInstanceState(out);
  out.putBoolean("openingIntroShown", openingIntroShown);
  if (pendingTemaPdf != null) {
   out.putString("pendingTemaPdf", pendingTemaPdf.getName());
   out.putString("pendingWorkspacePdfName", pendingWorkspacePdfName);
  }
  for (Map.Entry<TemaCatalog.Series, TemaWorkshop> entry : temaWorkshops.entrySet()) {
   Bundle workshop = new Bundle();
   entry.getValue().saveState(workshop);
   out.putBundle("workshop." + entry.getKey().name(), workshop);
  }
 }
 @Override protected void onResume() {
  super.onResume();
  WorkshopMusic.enterForeground(this);
  boolean incoming = incomingCallIntent();
  if (incoming) stopAcceptedRing();
  AccessGate.resume(this, !openingIntroShown && !incoming);
  openingIntroShown = true;
  updateMusicButton();
  screenResumed = true;
  if(smartCutStation!=null){WorkshopMusic.leaveForeground();smartCutStation.resume();}
  clock.refresh();
  updateHomeClock();
  boolean motion = InterfaceMotion.enabled(this);
  rgbRunning = motion;
  InterfaceMotion.redraw(root);
  refreshWorkspaceBackdrop();
  if (mastheadTrace != null) mastheadTrace.setActive(motion);
 }
 void refreshWorkspaceBackdrop() {
  if (backdrop != null) backdrop.setActive(screenResumed && InterfaceMotion.enabled(this) && AccessGate.isUnlocked(this));
 }
 @Override protected void onPause() {
  if(smartCutStation!=null)smartCutStation.pause();
  WorkshopMusic.leaveForeground();
  AccessGate.pause(this);
  screenResumed = false;
  clockHandler.removeCallbacks(clockTick);
  rgbRunning = false;
  if (backdrop != null) backdrop.setActive(false);
  if (mastheadTrace != null) mastheadTrace.setActive(false);
  if (savePhotoReview != null) savePhotoReview.run();
  super.onPause();
 }
 @Override protected void onStop() {
  if (compositeWorkspace != null) compositeWorkspace.stopMontageCamera();
  AccessGate.stop(this);
  super.onStop();
 }
 @Override protected void onDestroy() {
  closeSmartCutStation();
  if (activeGeminiBatch != null) activeGeminiBatch.stop();
  AccessGate.destroy(this);
  if (historySync != null) historySync.close();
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
  if (photoBatchRunning) {
   Toast.makeText(this, "Fotoğraflar okunuyor, lütfen bekleyin.", Toast.LENGTH_SHORT).show();
   return;
  }
  if (savePhotoReview != null) savePhotoReview.run();
  if (pageBack != null) pageBack.run();
  else home();
 }
 private android.os.Bundle historyRestore;
 private HistorySync historySync;
 private TextView historyStatusView;
 private Runnable refreshHistoryView;

 private HistorySync historySync() {
  if (historySync == null) historySync = new HistorySync(this, recordsChanged -> {
   if (historyStatusView != null) historyStatusView.setText(historySync.status());
   if (recordsChanged && refreshHistoryView != null) refreshHistoryView.run();
  });
  return historySync;
 }

 String historyAccount() { return historySync().account(); }

 void setHistoryAccount(String account) {
  HistorySync sync = historySync();
  String current = sync.account();
  if (current != null && !current.equals(account)) home();
  if (!java.util.Objects.equals(current,account)) {paintPreparation=null;companyStock.clear();companyArchive.clear();}
  sync.bind(account);
  if (account != null) {openPendingFeedback();companyArchive.flush();}
 }

 @Override protected void onNewIntent(Intent intent) {
  super.onNewIntent(intent);
  setIntent(intent);
  if (incomingCallIntent()) stopAcceptedRing();
  ((ProfilXApplication) getApplication()).openUpdateFromIntent(this);
  openPendingFeedback();
 }

 private boolean incomingCallIntent() {
  Intent intent = getIntent();
  return intent != null && intent.getBooleanExtra(ChatNotifications.OPEN_CHAT, false)
   && intent.getBooleanExtra(ChatNotifications.ANSWER, false)
   && intent.getLongExtra(ChatNotifications.CALL_EXPIRES, 0) > System.currentTimeMillis();
 }

 private void stopAcceptedRing() {
  ChatNotifications.cancelCallNotice(this, getIntent().getIntExtra(ChatNotifications.CALL_NOTICE, 0));
 }

 private void openPendingFeedback() {
  Intent intent = getIntent();
  if (intent != null && intent.getBooleanExtra(ChatNotifications.OPEN_CHAT, false) && AccessGate.isUnlocked(this)) {
   boolean answerCall = incomingCallIntent();
   intent.removeExtra(ChatNotifications.OPEN_CHAT);
   AccessGate.chatFromNotice(this, intent.getStringExtra(ChatNotifications.PEER),
    intent.getStringExtra(ChatNotifications.CALL), intent.getStringExtra(ChatNotifications.TARGET),
    answerCall);
   return;
  }
  if (intent != null && intent.getBooleanExtra(FeedbackNotifications.OPEN_FEEDBACK, false) && AccessGate.isUnlocked(this)) {
   intent.removeExtra(FeedbackNotifications.OPEN_FEEDBACK);
   openDrawingWorkspace("Bildirimler", "feedback", this::home);
  }
 }

 void saveHistory(String kind, android.os.Bundle data) {
  saveNamedHistory(null, kind, "", data);
 }

 OperationHistory saveNamedHistory(String id, String kind, String folder, android.os.Bundle data) {
  String key = id == null ? java.util.UUID.randomUUID().toString() : id;
  OperationHistory entry = OperationHistory.create(key, kind, folder, data);
  if (!historySync().save(entry)) {
   Toast.makeText(this, "Geçmişi kaydetmek için hesabınıza giriş yapın.", Toast.LENGTH_SHORT).show();
  }
  return entry;
 }

 private void saveFields(String kind, String folder, EditText... fields) {
  android.os.Bundle data = new android.os.Bundle();
  for (int i = 0; i < fields.length; i++) data.putString("f" + i, fields[i].getText().toString());
  saveNamedHistory(null, kind, folder, data);
 }

 private void restoreFields(EditText... fields) {
  if (historyRestore == null) return;
  for (int i = 0; i < fields.length; i++) {
   if (historyRestore.containsKey("f" + i)) fields[i].setText(historyRestore.getString("f" + i));
  }
  historyRestore = null;
 }

 private List<OperationHistory> historyEntries() {
  List<OperationHistory> entries = new ArrayList<>();
  for (Map.Entry<String, String> stored : historySync().entries().entrySet()) {
   try {
    String encoded = stored.getValue();
    OperationHistory entry = OperationHistory.read(stored.getKey(), encoded);
    if (!encoded.startsWith("{") && entry.folder.isEmpty()) entry = findLegacyDrawingName(entry);
    entries.add(entry);
   } catch (org.json.JSONException | IllegalArgumentException ignored) {
    // One malformed record must not prevent the remaining folders from opening.
   }
  }
  entries.sort(java.util.Comparator.comparingLong((OperationHistory entry) -> entry.savedAt).reversed());
  return entries;
 }

 private OperationHistory findLegacyDrawingName(OperationHistory entry) {
  for (TemaCatalog.Series series : TemaCatalog.Series.values()) {
   if (!entry.kind.equals(series.label)) continue;
   try {
    String id = entry.data().getString("temaPositionId", "");
    String name = temaWorkshops.get(series).historyPositionName(id);
    if (!name.isEmpty()) return entry.withFolder(name);
   } catch (RuntimeException ignored) {
    // Corrupt snapshots remain visible under their operation type.
   }
   break;
  }
  return entry;
 }

 private String historyDate(OperationHistory entry) {
  return new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault())
   .format(new java.util.Date(entry.savedAt));
 }

 private void history() { history(""); }

 private void history(String query) {
  page("Geçmiş");
  pageBack = this::home;
  HistorySync sync = historySync();
  historyStatusView = text(sync.status(), 14);
  historyStatusView.setTextColor(0xffdff5ff);
  historyStatusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  addTextPanel(historyStatusView, 0xff14223a, 0xff243f5f, 0xff4f7b9b);
  if (sync.canImportLegacy()) button("Cihazdaki eski kayıtları hesabıma aktar", () -> importHistory(query));
  button("Şimdi eşitle", sync::request);
  button("Geçmişin tümünü sil", () -> {
   String account = historyAccount();
   if (account == null) return;
   new AlertDialog.Builder(this).setMessage("Bu hesaptaki tüm işlem geçmişi silinsin mi?")
    .setNegativeButton("Vazgeç", null).setPositiveButton("Tümünü sil", (dialog, which) -> {
     if (!account.equals(historyAccount())) return;
     sync.deleteAll();
     history(query);
    }).show();
  });
  EditText search = input("Klasör adına göre ara", query);
  search.setSingleLine(true);
  LinearLayout results = new LinearLayout(this);
  results.setOrientation(LinearLayout.VERTICAL);
  body.addView(results);
  Runnable render = () -> {
   Map<String, List<OperationHistory>> folders = new LinkedHashMap<>();
   for (OperationHistory entry : historyEntries()) {
    folders.computeIfAbsent(searchText(entry.folderName()), name -> new ArrayList<>()).add(entry);
   }
   results.removeAllViews();
   String current = search.getText().toString();
   String term = searchText(current.trim());
   for (Map.Entry<String, List<OperationHistory>> folder : folders.entrySet()) {
    if (!folder.getKey().contains(term)) continue;
    List<OperationHistory> records = folder.getValue();
    OperationHistory latest = records.get(0);
    button(results, latest.folderName() + "\n" + records.size() + " işlem · " + historyDate(latest),
     () -> historyFolder(folder.getKey(), current));
   }
   if (results.getChildCount() == 0) {
    TextView empty = text(folders.isEmpty() ? "Henüz kayıt yok." : "Bu ada uygun klasör bulunamadı.", 14);
    empty.setTextColor(0xffdff5ff);
    results.addView(empty);
   }
  };
  search.addTextChangedListener(new android.text.TextWatcher() {
   @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
   @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
   @Override public void afterTextChanged(android.text.Editable s) {}
  });
  refreshHistoryView = render;
  render.run();
  button("Ana menü", this::home);
  sync.request();
 }

 private void importHistory(String query) {
  HistorySync sync = historySync();
  String account = sync.account();
  if (account == null) return;
  new AlertDialog.Builder(this).setTitle("Cihazdaki geçmişi aktar")
   .setMessage("Önceki sürüm bu kayıtları bir hesaba bağlamadı. Kayıtlar size aitse "
    + account + " hesabına aktarabilirsiniz.")
   .setNegativeButton("Vazgeç", null).setPositiveButton("Hesabıma aktar", (dialog, which) -> {
    if (!account.equals(sync.account())) return;
    int count = sync.importLegacy(entry -> entry.folder.isEmpty() ? findLegacyDrawingName(entry) : entry);
    Toast.makeText(this, count + " kayıt hesabın geçmişine eklendi.", Toast.LENGTH_LONG).show();
    history(query);
   }).show();
 }

 private void historyFolder(String folderKey, String query) {
  List<OperationHistory> records = new ArrayList<>();
  for (OperationHistory entry : historyEntries()) {
   if (searchText(entry.folderName()).equals(folderKey)) records.add(entry);
  }
  if (records.isEmpty()) {
   history(query);
   return;
  }
  page(records.get(0).folderName());
  pageBack = () -> history(query);
  Runnable refresh = () -> historyFolder(folderKey, query);
  String account = historyAccount();
  button("Klasörü yeniden adlandır", () -> nameHistoryFolder(records));
  for (OperationHistory entry : records) {
   note(entry.kind + "\n" + historyDate(entry));
   button("İşlemi aç", () -> openHistoryEntry(entry, refresh));
   try {
    android.os.Bundle drawing = entry.data();
    if (isStudioDrawing(entry, drawing)) button("Çizim yap", () -> openDrawingFromHistory(entry, drawing, refresh));
   } catch (RuntimeException ignored) {
    // Keep older unreadable records visible in history.
   }
   button("Geçmişten sil", () -> new AlertDialog.Builder(this).setMessage("Bu işlem geçmişten silinsin mi?")
    .setNegativeButton("Vazgeç", null).setPositiveButton("Sil", (dialog, which) -> {
     if (account == null || !account.equals(historyAccount())) return;
     historySync().delete(entry.id);
     refresh.run();
    }).show());
  }
  button("Klasörlere dön", () -> history(query));
 }

 private void nameHistoryFolder(List<OperationHistory> records) {
  String account = historyAccount();
  if (account == null) return;
  EditText name = new EditText(this);
  name.setSingleLine(true);
  name.setText(records.get(0).folderName());
  name.setSelectAllOnFocus(true);
  AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Klasör adı").setView(name)
   .setNegativeButton("Vazgeç", null).setPositiveButton("Kaydet", null).create();
  dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
   String label = name.getText().toString().trim();
   if (label.isEmpty()) {
    name.setError("Klasör adı yazın.");
    return;
   }
   if (!account.equals(historyAccount())) {
    dialog.dismiss();
    return;
   }
   List<OperationHistory> renamed = new ArrayList<>();
   for (OperationHistory entry : records) renamed.add(entry.withFolder(label));
   historySync().saveAll(renamed);
   dialog.dismiss();
   historyFolder(searchText(label), label);
  }));
  dialog.show();
 }

 void openSelectedDrawingEditor(String system, Runnable back) {
  if ("tam".equals(system)) {
   openDealerGate(() -> {
    tamBalkon().startDrawing();
    pageBack = back;
   });
   pageBack = back;
  } else if ("aldox".equals(system) || "c60".equals(system)) {
   TemaCatalog.Series series = "aldox".equals(system) ? TemaCatalog.Series.ALDOKS : TemaCatalog.Series.C60;
   chooseBrand(series, selected -> {
    openSavedWorkshop(selected);
    pageBack = back;
    temaWorkshop.startDrawing();
   });
  }
 }

 private void openDrawingFromHistory(OperationHistory entry, android.os.Bundle data, Runnable back) {
  String mode = data.getString("workspaceMode", "");
  if (!mode.isEmpty()) {
   openDrawingWorkspace(entry.kind, mode, back, historyWorkspaceSnapshot(entry, data, mode));
  } else if ("Tam Balkon çizimi".equals(entry.kind)) {
   openDealerGate(() -> {
    tamBalkon().startDrawing();
    pageBack = back;
   });
   pageBack = back;
  } else {
   TemaCatalog.Series series = studioDrawingSeries(entry.kind);
   if (series == null) return;
   temaWorkshop = temaWorkshops.get(series);
   temaWorkshop.open();
   pageBack = back;
   temaWorkshop.startDrawing();
  }
 }

 private void openHistoryEntry(OperationHistory entry, Runnable back) {
  try {
   android.os.Bundle data = entry.data();
   String mode = data.getString("workspaceMode");
   if (mode != null) {
    openDrawingWorkspace(entry.kind, mode, back, historyWorkspaceSnapshot(entry, data, mode));
    return;
   }
   switch (entry.kind) {
    case "Tam Balkon çizimi":
    case "Tam Balkon optimizasyonu":
     openDealerGate(() -> tamBalkon().openHistory(data, back));
     pageBack = back;
     return;
    case "Doğrama optimizasyonu":
     TemaCatalog.Series savedSeries = TemaCatalog.Series.valueOf(data.getString("series"));
     temaWorkshop = temaWorkshops.get(savedSeries);
     temaWorkshop.restoreOptimizationHistory(data, back);
     return;
    case "Toplu kesim optimizasyonu":
     if (data.getBoolean("dealer")) {
      openDealerGate(() -> openPhotoOptimizationHistory(entry, data, back));
      pageBack = back;
     } else openPhotoOptimizationHistory(entry, data, back);
     return;
    case "Optimizasyon":
     data.putString("f4", entry.folder);
     historyRestore = data;
     opt();
     break;
    case "Kanat bölme": historyRestore = data; panels(); break;
    case "Cam m²": historyRestore = data; glass(); break;
    default:
     for (TemaCatalog.Series series : TemaCatalog.Series.values()) {
      if (entry.kind.equals(series.label)) {
       temaWorkshop = temaWorkshops.get(series);
       temaWorkshop.restoreHistory(data);
       pageBack = back;
       return;
      }
     }
     throw new IllegalArgumentException("Unknown operation");
   }
   pageBack = back;
  } catch (RuntimeException error) {
   historyRestore = null;
   Toast.makeText(this, "Bu işlem kaydı açılamadı.", Toast.LENGTH_LONG).show();
  }
 }

 private String historyWorkspaceSnapshot(OperationHistory entry, android.os.Bundle data, String mode) {
  try {
   org.json.JSONObject snapshot = new org.json.JSONObject(data.getString("workspaceSnapshot"));
   switch (mode) {
    case "opt":
     snapshot.put(snapshot.optBoolean("fromDrawing") ? "drawFolder" : "optFolder", entry.folder);
     break;
    case "draw":
     snapshot.put("drawFolder", entry.folder);
     break;
    case "project":
     snapshot.put("name", entry.folder);
     break;
    default:
     snapshot.put("title", entry.folder);
   }
   return snapshot.toString();
  } catch (org.json.JSONException error) {
   throw new IllegalArgumentException("Invalid workspace snapshot", error);
  }
 }

 void home(){
  historyRestore = null;
  page(getApplicationInfo().loadLabel(getPackageManager()).toString(), true);
  body.addView(new InterfaceMotion.BeatStrip(this), new LinearLayout.LayoutParams(-1, dp(22)));

  homeSearch();
  planLabel(body, "Çalışma alanları", 16, 0xffdff5ff);
  homeButton("Çizimi 3B Görsele Çevir", android.R.drawable.ic_menu_edit,
   WorkshopActions.Tone.PRIMARY, 0xff70e7e0, this::openDrawingSetup);
  homeButton("Kesim Optimizasyonu Yap", android.R.drawable.ic_menu_sort_by_size,
   WorkshopActions.Tone.PRIMARY, 0xffffce8f, this::openOptimizationSetup);

  homeButton("Kompozit Fire Optimizasyonu · Derz Çizimi", android.R.drawable.ic_menu_crop,
   WorkshopActions.Tone.PRIMARY, 0xfff6b8ff, this::openCompositeWorkspace);

  homeButton("Boyaya Hazırlanacak Malzemeler", android.R.drawable.ic_menu_sort_by_size,
   WorkshopActions.Tone.PRIMARY, 0xff85e6b8, this::openPaintPreparation);

  homeButton("Factory 360 · Akıllı Atölye", android.R.drawable.ic_menu_compass,
   WorkshopActions.Tone.PRIMARY, 0xff80f4c8, this::openFactoryWorkshop);
  homeButton("Stok ve Raf Yönetimi", android.R.drawable.ic_menu_agenda,
   WorkshopActions.Tone.PRIMARY, 0xff91d5ff, this::openPieceInventory);

  planLabel(body, "İmalat klasörleri", 16, 0xffdff5ff);
  temaMenu(TemaCatalog.Series.ALDOKS);
  temaMenu(TemaCatalog.Series.C60);

  planLabel(body, "Projeler ve kayıtlar", 16, 0xffdff5ff);
  homeButton("Geçmiş", android.R.drawable.ic_menu_recent_history, WorkshopActions.Tone.NAVIGATION,
   0xffa9c4e1, this::history);

  planLabel(body, "Hesap ve atölye araçları", 16, 0xffdff5ff);
  homeButton("Katalog ve Atölye Araçları", android.R.drawable.ic_menu_manage, WorkshopActions.Tone.NAVIGATION,
   0xff70eadd, () -> openDrawingWorkspace("Katalog ve Atölye Araçları", "tools", this::home));
  homeButton("Cam m² hesaplama", android.R.drawable.ic_menu_crop, WorkshopActions.Tone.EDIT, 0xffd7b7ff, this::glass);
  homeButton("Gelişmiş Hesap Makinesi", android.R.drawable.ic_menu_manage,
   WorkshopActions.Tone.PRIMARY, 0xffa78bfa, this::openAdvancedCalculator);
 }

 private void openPhoneContacts() {
  page("Telefonumdaki Kişiler");
  pageBack = this::home;
  phoneContacts = new PhoneContactsPage(this, this::openPeople);
  phoneContacts.load();
 }

 private void openPeople() {
  page("Firma ve müşteri rehberleri");
  pageBack = this::openPhoneContacts;
  homeButton("Müşterilerimiz", android.R.drawable.ic_menu_myplaces, WorkshopActions.Tone.PRIMARY,
   0xff78ddae, () -> openDrawingWorkspace("Müşterilerimiz", "customers", this::openPeople));
  homeButton("Cam Firmalarımız", android.R.drawable.ic_menu_agenda, WorkshopActions.Tone.DOCUMENT,
   0xff78ddae, () -> openDrawingWorkspace("Cam Firmalarımız", "glass-firms", this::openPeople));
  homeButton("ZIP Perde Firmalarımız", android.R.drawable.ic_menu_agenda, WorkshopActions.Tone.DOCUMENT,
   0xff78ddae, () -> openDrawingWorkspace("ZIP Perde Firmalarımız", "zip-firms", this::openPeople));
  homeButton("Sineklik Firmalarımız", android.R.drawable.ic_menu_agenda, WorkshopActions.Tone.DOCUMENT,
   0xff78ddae, () -> openDrawingWorkspace("Sineklik Firmalarımız", "screen-firms", this::openPeople));
  homeButton("Bayilerimiz", android.R.drawable.ic_menu_myplaces, WorkshopActions.Tone.DOCUMENT,
   0xff78ddae, () -> openDrawingWorkspace("Bayilerimiz", "dealers", this::openPeople));
  homeButton("Malzeme Tedarikçimiz", android.R.drawable.ic_menu_call, WorkshopActions.Tone.NAVIGATION,
   0xff78ddae, () -> openDrawingWorkspace("Malzeme Tedarikçimiz", "suppliers", this::openPeople));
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
   case ALDOX: openJoineryManufacturingFolder(TemaCatalog.Series.ALDOKS); break;
   case C60: openJoineryManufacturingFolder(TemaCatalog.Series.C60); break;
   case THERMAL: openInsulatedSystems(); break;
   case PVC: openPvcSystems(); break;
   case BALCONY: openBalconySystems(); break;
   case ALBERT: openDealerGate(); break;
   case PROJECT: openProjectStudio(null, this::home); break;
   case PHOTO_LIST: case GEMINI: case EXPORT: showPhotoActions(generalReview, this::home); break;
   case STOCK: opt(); break;
   case COMPOSITE: openCompositeWorkspace(); break;
   case GLASS: glass(); break;
   case MOTOR: openMotorGuides(); break;
   case HISTORY: history(); break;
   case ACCESS: AccessGate.accountAction(this).run(); break;
   case MUSIC: home(); break;
  }
 }

 String approvedProjectSnapshot(String token) {
  for (OperationHistory entry : historyEntries()) {
   try {
    Bundle data = entry.data();
    if (!"project".equals(data.getString("workspaceMode"))) continue;
    org.json.JSONObject state = new org.json.JSONObject(data.getString("workspaceSnapshot", "{}"));
    org.json.JSONObject approval = state.optJSONObject("approval");
    if (approval != null && token.equals(approval.optString("token"))) {
     String snapshot = approval.optString("fingerprint");
     if (!snapshot.isEmpty()) return snapshot;
    }
   } catch (org.json.JSONException | RuntimeException ignored) {
    // Skip incomplete legacy records.
   }
  }
  return null;
 }

 org.json.JSONArray studioDrawingOptions() throws org.json.JSONException {
  org.json.JSONArray choices = new org.json.JSONArray();
  for (OperationHistory entry : historyEntries()) {
   try {
    android.os.Bundle data = entry.data();
    if ("project".equals(data.getString("workspaceMode", ""))) {
     org.json.JSONArray layers = new org.json.JSONObject(data.getString("workspaceSnapshot", "{}")).optJSONArray("layers");
     if (layers != null && choices.length() < 120) for (int i = 0; i < layers.length(); i++) {
      org.json.JSONObject layer = layers.optJSONObject(i);
      if (layer == null || !layer.optString("id").matches("[0-9a-f-]{36}")) continue;
      choices.put(new org.json.JSONObject().put("id", entry.id + "|" + layer.optString("id"))
       .put("name", entry.folderName() + " · " + layer.optString("name", "Sineklik / ZIP perde"))
       .put("accessory", true));
     }
    }
    if (!isStudioDrawing(entry, data)) continue;
    choices.put(new org.json.JSONObject().put("id", entry.id).put("name", entry.folderName())
     .put("detail", entry.kind + " · " + historyDate(entry)));
   } catch (org.json.JSONException | RuntimeException ignored) {
    // Skip incomplete history records while populating the drawing chooser.
   }
  }
  return choices;
 }

 private boolean isStudioDrawing(OperationHistory entry, android.os.Bundle data) {
  String mode = data.getString("workspaceMode", "");
  return mode.matches("balcony|pvc|thermal|draw")
   || ("Tam Balkon çizimi".equals(entry.kind) && data.containsKey("position"))
   || (data.containsKey("temaDraft") && studioDrawingSeries(entry.kind) != null);
 }

 private TemaCatalog.Series studioDrawingSeries(String kind) {
  for (TemaCatalog.Series series : TemaCatalog.Series.values()) if (series.label.equals(kind)) return series;
  return null;
 }

 void importStudioDrawing(String id, PhotoResult<org.json.JSONObject> success, PhotoResult<String> failure) {
  try {
   int separator = id.indexOf('|');
   String entryId = separator < 0 ? id : id.substring(0, separator);
   String stored = historySync().entries().get(entryId);
   if (stored == null) throw new IllegalArgumentException("Bu çizim hesabınızda bulunamadı.");
   OperationHistory entry = OperationHistory.read(entryId, stored);
   android.os.Bundle data = entry.data();
   if (separator >= 0) {
    if (!"project".equals(data.getString("workspaceMode", ""))) throw new IllegalArgumentException("Bu kayıt bir montaj projesi içermiyor.");
    String layerId = id.substring(separator + 1);
    org.json.JSONArray layers = new org.json.JSONObject(data.getString("workspaceSnapshot", "{}")).optJSONArray("layers");
    if (layers != null) for (int i = 0; i < layers.length(); i++) {
     org.json.JSONObject layer = layers.optJSONObject(i);
     if (layer != null && layerId.equals(layer.optString("id"))) {
      success.accept(new org.json.JSONObject().put("layer", layer));
      return;
     }
    }
    throw new IllegalArgumentException("Sineklik veya ZIP perde çizimi bulunamadı.");
   }
   if (!isStudioDrawing(entry, data)) throw new IllegalArgumentException("Bu kayıt bir çizim içermiyor.");
   String mode = data.getString("workspaceMode", "");
   if (!mode.isEmpty()) {
    success.accept(new org.json.JSONObject().put("drawingMode", mode).put("name", entry.folderName())
     .put("snapshot", new org.json.JSONObject(data.getString("workspaceSnapshot"))));
    return;
   }
   if ("Tam Balkon çizimi".equals(entry.kind)) {
    String account = historyAccount();
    verifyStudioDealer("Tam Balkon çizimi", "Çizimi aktar", () -> {
     try {
      if (account == null || !account.equals(historyAccount())) {
       failure.accept("OptiProfil hesabınız değişti. Çizimi yeniden seçin.");
       return;
      }
      success.accept(new org.json.JSONObject().put("dealerDrawing", tamBalkon().projectDrawing(data)));
     } catch (org.json.JSONException | RuntimeException error) {
      failure.accept("Tam Balkon çizimi okunamadı.");
     }
    }, () -> failure.accept("Çizim aktarımı iptal edildi."));
    return;
   }
   TemaCatalog.Series series = studioDrawingSeries(entry.kind);
   success.accept(new TemaWorkshop(this, series, false).projectDrawing(data, entry.folderName()));
  } catch (org.json.JSONException | RuntimeException error) {
   failure.accept(error instanceof IllegalArgumentException && error.getMessage() != null
    ? error.getMessage() : "Çizim okunamadı.");
  }
 }

 void verifyStudioDealer(String title, String action, Runnable accept, Runnable cancel) {
  EditText password = new EditText(this);
  password.setSingleLine(true);
  password.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
  password.setHint("Albert klasör şifresi");
  password.setSaveEnabled(false);
  if (android.os.Build.VERSION.SDK_INT >= 26) password.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(password)
   .setNegativeButton("Vazgeç", (ignored, button) -> cancel.run()).setPositiveButton(action, null).create();
  dialog.setOnCancelListener(ignored -> cancel.run());
  dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
   if (!AlbertDealerAccess.accepts(password.getText(), BuildConfig.FOLDER_GATE_SHA256)) {
    password.setError("Şifre hatalı.");
    return;
   }
   password.setText("");
   dialog.dismiss();
   accept.run();
  }));
  dialog.show();
 }

 void openProjectStudio(String project, Runnable back) {
  openDrawingWorkspace("Projeler ve Montaj 3B Çizim", "project", back, project);
 }

 private void openOptimizationSetup() {
  PhotoReview review = new PhotoReview("Kesim Optimizasyonu Yap", null, null, this::home);
  review.optimizationOnly = true;
  review.defaultStock=optimizationStockPreset();
  photoReview = review;
  showDetected();
 }

 void openCutOptimization(boolean fromPhoto) {
  openOptimizationSetup();
 }

 private void openDrawingSetup() {
  openDrawingWorkspace("Çizimi 3B Görsele Çevir", "drawing-setup", this::home);
 }

 void openConfiguredJoineryDrawing(String system, String brand) {
  for (TemaCatalog.Series choice : joineryDrawingChoices(system)) {
   if (!choice.name().equals(brand)) continue;
   temaWorkshop = temaWorkshops.get(choice);
   temaWorkshop.startDrawing();
   pageBack = this::openDrawingSetup;
   return;
  }
 }

 static TemaCatalog.Series[] joineryDrawingChoices(String system) {
  if ("c60".equals(system)) return new TemaCatalog.Series[]{TemaCatalog.Series.C60,
   TemaCatalog.Series.ASISTAL_C60, TemaCatalog.Series.SARAY_C60, TemaCatalog.Series.ASAS_RW60};
  if ("aldox".equals(system)) return new TemaCatalog.Series[]{TemaCatalog.Series.ALDOKS,
   TemaCatalog.Series.ASISTAL_AL45, TemaCatalog.Series.SARAY_ALDOKS, TemaCatalog.Series.ASAS_ALDOKS};
  return new TemaCatalog.Series[0];
 }

 private void openAdvancedCalculator() {
  openDrawingWorkspace("Gelişmiş Hesap Makinesi", "calculator", this::home);
 }

 private void openCompositeWorkspace() {
  openDrawingWorkspace("Kompozit Fire Optimizasyonu", "opt", this::home);
 }

 private void openDrawingWorkspace(String title, String mode, Runnable back) {
  openDrawingWorkspace(title, mode, back, null);
 }

 private void openDrawingWorkspace(String title, String mode, Runnable back, String snapshot) {
  page(title);
  pageBack = back;
  try {
   compositeWorkspace = new CompositeWorkspace(this, mode, snapshot);
   root.removeView((View) body.getParent());
   root.getChildAt(0).setVisibility(View.GONE);
   if (mastheadTrace != null) mastheadTrace.setActive(false);
   root.addView(compositeWorkspace, new LinearLayout.LayoutParams(-1, 0, 1));
   compositeWorkspace.setActiveCount(activeCount);
  } catch (java.io.IOException error) {
   note("Çizim çalışma alanı açılamadı.");
   button("Geri", back);
  }
 }

 private void homeSearch() {
  EditText search = input("Ne yapmak istiyorsun?", "");
  search.setSingleLine(true);
  search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
  LinearLayout results = new LinearLayout(this);
  results.setOrientation(LinearLayout.VERTICAL);
  body.addView(results);
  String[] labels = {"Çizimi 3B Görsele Çevir", "Aldox İmalat · Çizim yap", "C60 İmalat · Çizim yap", "ALDOX · Çizim fotoğrafı tara",
   "C60 · Çizim fotoğrafı tara", "Kesim Optimizasyonu Yap",
   "Cam m² hesaplama", "Geçmiş", "Gelişmiş Hesap Makinesi", "Albert Genau imalat", "Boyaya Hazırlanacak Malzemeler", "Stok ve Raf Yönetimi", "Kompozit Fire Optimizasyonu · Derz Çizimi", "Factory 360 · Akıllı Atölye"};
  String drawingKeywords = "kasa kanat profil açı derece 45 90 imalat pdf çizim tema asistal saray asaş etek";
  String scanKeywords = "fotoğrafla kağıt resim el yazısı eskiz ölçü al kamera tema asistal saray asaş";
  String[] keywords = {drawingKeywords + " aldoks al45 c60 rw60 ısı yalıtımlı doğrama pvc cam balkon sürme sineklik zip giyotin pergola tambalkon",
   drawingKeywords + " aldox aldoks al45", drawingKeywords + " c60 rw60",
   scanKeywords + " aldoks al45", scanKeywords + " rw60",
   "profil çubuk fotoğraf liste tarama kamera ocr fire stok testere hesap sesli mikrofon", "cam metrekare alan", "kayıt geçmiş işlem klasör arama",
   "hesap makinesi matematik bilimsel metrekare alan köşegen çevre uzunluk birim dönüşüm", "albert albertgenau bayi kesim listesi motor kumanda limit ayarı ayarları eski yeni güncel", "boyama boya ral ham profil müşteri renk optimizasyon", "parça artık malzeme stok boy adet renk ral profil depo envanter", "kompozit derz levha panel plaka çizim ızgara fire optimizasyon","dijital depo raf profil usta iş emri sesli fabrika imalat atölye"};
  Runnable[] routes = {this::openDrawingSetup, () -> openJoineryManufacturingFolder(TemaCatalog.Series.ALDOKS),
   () -> openJoineryManufacturingFolder(TemaCatalog.Series.C60), () -> openSearchTema(TemaCatalog.Series.ALDOKS, true),
   () -> openSearchTema(TemaCatalog.Series.C60, true), this::openOptimizationSetup,
   this::glass, this::history, this::openAdvancedCalculator, this::openDealerGate, this::openPaintPreparation, this::openPieceInventory, this::openCompositeWorkspace,this::openFactoryWorkshop};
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

 private void openMotorGuides() {
  page("Motor kumanda tanıtımları");
  pageBack = this::home;
  note("Saha notlarıdır. Motor modelini ve resmi üretici kılavuzunu doğrulayın. Hareket alanını boş tutun.");
  button("Somfy RTS", () -> {
   page("Somfy RTS");
   pageBack = this::openMotorGuides;
   note("Yalnız uyumlu motor modellerinde uygulayın; hareket alanını boş tutun.");
   button("İlk kurulumda ters yön", () -> new android.app.AlertDialog.Builder(this).setTitle("İlk kurulumda ters yön").setMessage("1. Programlama modunda yukarı tuşuyla yönü kontrol et.\n\n2. Tersse MY tuşuna yaklaşık 2 saniye bas.\n\n3. Kısa hareketten sonra bırak.\n\n4. Yönü kontrol et.").setPositiveButton("Kapat", null).show());
   button("Sonradan yön değiştirme", () -> new android.app.AlertDialog.Builder(this).setTitle("Sonradan yön değiştirme").setMessage("1. Motoru iki limit arasına getir.\n\n2. Yukarı ve aşağı tuşlarına kısa hareket olana kadar bas.\n\n3. MY tuşuna kısa hareket olana kadar bas.\n\n4. Yönü kontrol et.").setPositiveButton("Kapat", null).show());
   button("Komple sıfırlama", () -> new android.app.AlertDialog.Builder(this).setTitle("Komple sıfırlama").setMessage("1. Sadece ilgili motorun elektriğini 2 saniye kes.\n\n2. Elektriği ver, 8 saniye bekle.\n\n3. 2 saniye tekrar kes.\n\n4. Elektriği ver.\n\n5. PROG tuşuna yaklaşık 7 saniye bas.\n\n6. İkinci kısa hareketten sonra bırak.").setPositiveButton("Kapat", null).show());
   button("Limit tanıtma", () -> new android.app.AlertDialog.Builder(this).setTitle("Limit tanıtma").setMessage("1. Yukarı ve aşağı tuşlarına birlikte bas.\n\n2. Yönü kontrol et.\n\n3. Üst noktaya getir.\n\n4. MY ve aşağı tuşlarına birlikte bas.\n\n5. Alt noktada MY ile durdur.\n\n6. MY ve yukarı tuşlarına birlikte bas.\n\n7. Üst noktada MY tuşuna kısa hareket olana kadar bas.\n\n8. PROG tuşuna kısa bas.").setPositiveButton("Kapat", null).show());
   button("Üst limit değiştirme", () -> new android.app.AlertDialog.Builder(this).setTitle("Üst limit değiştirme").setMessage("1. Mevcut üst limite getir.\n\n2. Yukarı ve aşağı tuşlarına kısa hareket olana kadar bas.\n\n3. Yeni konumu ayarla.\n\n4. MY tuşuna kısa hareket olana kadar bas.").setPositiveButton("Kapat", null).show());
   button("Alt limit değiştirme", () -> new android.app.AlertDialog.Builder(this).setTitle("Alt limit değiştirme").setMessage("1. Mevcut alt limite getir.\n\n2. Yukarı ve aşağı tuşlarına kısa hareket olana kadar bas.\n\n3. Yeni konumu ayarla.\n\n4. MY tuşuna kısa hareket olana kadar bas.").setPositiveButton("Kapat", null).show());
  });
  button("Mosel motor kumanda ayarı", () -> {
   page("Mosel motor kumanda ayarı");
   pageBack = this::openMotorGuides;
   note("Farklı Mosel motor ve kumanda modellerinde işlem sırası değişebilir.");
   motorGuideTopic("Motor ile kumandayı eşleştirme",
    "Motorun üzerindeki ayar düğmesine basın.",
    "Kumandanın arkasındaki tanıtma tuşuna iki kez basın.",
    "Kumandanın ALT veya ÜST tuşuna bir kez basın.",
    "Motor kısa bir hareket yaptığında kumanda eşleşmiş olur.",
    "Kumandanın hareket yönlerini kontrol edin.");
   motorGuideTopic("Motorun dönüş yönünü değiştirme",
    "ALT tuşu motoru yukarı, ÜST tuşu aşağı hareket ettiriyorsa aşağıdaki adımları uygulayın.",
    "Motorun üzerindeki ayar düğmesine basın.",
    "Kumandanın arkasındaki tanıtma tuşuna iki kez basın.",
    "ÜST tuşuna bir kez basın.",
    "Motor kısa bir hareket yaptığında dönüş yönü değişir.");
   motorGuideTopic("Üst limit ayarı",
    "Arka tanıtma tuşuna bir kez basın.",
    "ÜST tuşuna bir kez basın.",
    "Arka tanıtma tuşuna tekrar bir kez basın.",
    "ÜST tuşuyla motoru istediğiniz üst durma noktasına getirin.",
    "Kademeli ayara geçmek için sırasıyla ARKA → ÜST → ALT tuşlarına birer kez basın.",
    "Motor kademeli çalışırken kısa bir hareket yapana kadar orta (STOP) tuşa basılı tutun.",
    "Üst limit kaydedilir.");
   motorGuideTopic("Alt limit ayarı",
    "ALT tuşuyla motoru istediğiniz alt durma noktasına getirin.",
    "Motoru STOP tuşuyla durdurun.",
    "Motor kısa bir hareket yapana kadar STOP tuşuna basılı tutun.",
    "Alt limit kaydedilir.",
    "Kademeli ayar modundan çıkmak için sırasıyla ARKA → ÜST → ALT tuşlarına birer kez basın.");
   motorGuideTopic("Alt ve üst limitleri silme",
    "Arka tanıtma tuşuna bir kez basın.",
    "ALT tuşuna bir kez basın.",
    "Arka tanıtma tuşuna tekrar bir kez basın.",
    "Motor kısa bir hareket yaptığında limit ayarları silinir.");
   motorGuideTopic("Silinen limitleri yeniden ayarlama",
    "Sırasıyla ARKA → ÜST → ARKA tuşlarına birer kez basın.",
    "Motoru üst noktaya getirin ve STOP ile durdurun.",
    "Motor hareket edene kadar STOP tuşuna basılı tutun. Üst limit kaydedilir.",
    "Motoru alt noktaya getirin ve STOP ile durdurun.",
    "Motor hareket edene kadar STOP tuşuna basılı tutun. Alt limit kaydedilir.");
   motorGuideTopic("Kumandayı tamamen sıfırlama",
    "Arka tanıtma tuşuna bir kez basın.",
    "Orta (STOP) tuşa bir kez basın.",
    "Arka tanıtma tuşuna tekrar bir kez basın.",
    "Motor kısa bir hareket yaptığında motor ile kumanda arasındaki eşleşme silinir.",
    "Kumandayı yeniden kullanmak için eşleştirme işlemini tekrarlayın.");
   note("Önemli notlar");
   note("• ARKA tuşu, kumandanın arkasındaki tanıtma ve programlama düğmesidir.");
   note("• ÜST ve ALT tuşları motoru hareket ettirir. STOP tuşu motoru durdurur ve limit kaydında kullanılır.");
   note("• Motorun kısa hareketi işlemin kabul edildiğini gösterir.");
   note("• Ayar sırasında hareket alanını boş tutun.");
  });
 }

 private static final String ALBERT_MOTOR_GUIDES_TITLE = "Albertgenau Motor Kumanda Limit Ayarları";

 private void openAlbertMotorGuides() {
  page(ALBERT_MOTOR_GUIDES_TITLE);
  pageBack = this::openAlbertReports;
  note("Saha notlarıdır. Motor modelini ve resmi üretici kılavuzunu doğrulayın. Hareket alanını boş tutun.");
  button("albertgenau eski motor kumanda limi ayarı", () -> {
   page("albertgenau eski motor kumanda limi ayarı");
   pageBack = this::openAlbertMotorGuides;
   note("Yalnız uyumlu motor modellerinde uygulayın; hareket alanını boş tutun.");
   motorGuideTopic("Kumandayı tanıtma",
    "Alt ve üst tuşlara aynı anda basılı tutun.",
    "“Tık tık” sesi duyulunca kumanda tanıtılmış olur.",
    "Motorun hareket yönünü kontrol edin.");
   motorGuideTopic("Motorun yönünü değiştirme",
    "Yön tersse orta (STOP) tuşa “tık tık tık” sesi duyulana kadar basılı tutun.",
    "Ses duyulunca motorun yönü değişir.",
    "Yeni yönü onaylamak için alt ve üst tuşlara birlikte basılı tutun.",
    "“Tık tık” sesiyle yeni yön onaylanır.");
   motorGuideTopic("Alt limiti ayarlama",
    "Motoru istediğiniz alt noktaya getirin.",
    "Orta (STOP) tuşa “tık tık” sesi duyulana kadar basılı tutun.",
    "Ses duyulunca alt limit kaydedilir.");
   motorGuideTopic("Üst limiti ayarlama",
    "Motoru istediğiniz üst noktaya getirin.",
    "Orta (STOP) tuşa “tık tık” sesi duyulana kadar basılı tutun.",
    "Ses duyulunca üst limit kaydedilir.");
   motorGuideTopic("Üçüncü limiti ayarlama",
    "Sistemi orta konuma getirin ve durdurun.",
    "Üst ve orta (STOP) tuşlara birlikte, “tık tık” sesi duyulana kadar basılı tutun.",
    "Ses duyulunca üçüncü limit kaydedilir.");
   motorGuideTopic("Mevcut alt limiti yeniden ayarlama",
    "Sistemi en alt noktaya indirin ve motorun kendiliğinden durmasını bekleyin.",
    "Alt ve üst tuşlara birlikte, “tık tık” sesi duyulana kadar basılı tutun.",
    "Sistemi yeni alt limit noktasına getirin.",
    "Orta (STOP) tuşa “tık tık” sesi duyulana kadar basılı tutun.",
    "Ses duyulunca yeni alt limit kaydedilir.");
   motorGuideTopic("Mevcut üst limiti yeniden ayarlama",
    "Sistemi en üst noktaya çıkarın ve motorun kendiliğinden durmasını bekleyin.",
    "Alt ve üst tuşlara birlikte, “tık tık” sesi duyulana kadar basılı tutun.",
    "Sistemi yeni üst limit noktasına getirin.",
    "Orta (STOP) tuşa “tık tık” sesi duyulana kadar basılı tutun.",
    "Ses duyulunca yeni üst limit kaydedilir.");
   motorGuideTopic("Kumanda eşleştirmesini ve limitleri silme",
    "Elektriği kesin ve 10 saniye bekleyin.",
    "Elektriği yeniden verin.",
    "Kumandanın üç tuşuna birlikte, “tık tık” sesi duyulana kadar basılı tutun.",
    "Kumandanın arkasındaki tuşa basılı tutun. “Tık tık” sesinin iki kez gelmesini bekleyin.",
    "Elektriği kesin, ardından yeniden verin.",
    "Kumanda eşleştirmesi silinmiş olur.");
  });
  button("Albert Genau – Güncel Sistem", () -> {
   page("Albert Genau – Güncel Sistem");
   pageBack = this::openAlbertMotorGuides;
   note("Yalnız uyumlu motor modellerinde uygulayın; hareket alanını boş tutun.");
   note("Vertiflex ve Bioklimatik sistemlerde programlamaya paneller açık konumdayken başlayın.");
   motorGuideTopic("Kumandayı motora tanıtma",
    "Kumandanın alt ve üst tuşlarına aynı anda 0,5 saniye basın.",
    "Motorun tepki vermesini bekleyin.");
   motorGuideTopic("Hareket yönünü kontrol etme",
    "Kumandanın üst tuşuna basın.",
    "Sistem yukarı hareket ediyorsa yön doğrudur.",
    "Sistem aşağı hareket ediyorsa yönü değiştirmek için orta tuşa 2 saniye basın.");
   motorGuideTopic("Alt limiti ayarlama",
    "Sistemi durmasını istediğiniz alt noktaya getirin.",
    "Orta ve üst tuşlara aynı anda 0,5 saniye basın.",
    "Alt limit kaydedilir ve sistem otomatik olarak yukarı hareket eder.");
   motorGuideTopic("Üst limiti ayarlama",
    "Sistemi durmasını istediğiniz üst noktaya getirin.",
    "Orta ve alt tuşlara aynı anda 0,5 saniye basın.",
    "Üst limit kaydedilir ve sistem otomatik olarak aşağı hareket eder.");
   motorGuideTopic("Limitleri onaylama",
    "Motor yukarı ve aşağı hareket edene kadar orta tuşa yaklaşık 2 saniye basın.",
    "Motorun bu hareketiyle iki limit onaylanır.");
   motorGuideTopic("Kumandayı hafızaya alma",
    "Kumandanın PROG tuşuna 0,5 saniye basın.",
    "Motor yukarı ve aşağı hareket ederek tepki verir.");
   motorGuideTopic("Kayıtlı bir limiti değiştirme",
    "Üst veya alt tuşla sistemi değiştirmek istediğiniz mevcut limite getirin.",
    "Üst ve alt tuşlara aynı anda basın. Bu adım için kılavuzun metni 5 saniye, şeması 0,5 saniye gösteriyor. Uygulamadan önce motor modelinizin kılavuzundan süreyi doğrulayın.",
    "Motorun yukarı ve aşağı hareket etmesini bekleyin.",
    "Üst veya alt tuşla sistemi istediğiniz yeni limit noktasına getirin.",
    "Yeni limiti kaydetmek için motor tekrar yukarı ve aşağı hareket edene kadar orta tuşa yaklaşık 2 saniye basın.");
   motorGuideTopic("Motor hafızasını silme",
    "Motorun elektriğini kesin ve 2 saniye bekleyin.",
    "Elektriği verin ve 10 saniye bekleyin.",
    "Elektriği tekrar kesin ve 2 saniye bekleyin.",
    "Elektriği yeniden verin.",
    "Motorun tepki vermesini bekleyin. Motor son konumundaysa kısa süre yukarı ve aşağı hareket eder. Başka bir konumdaysa bu hareket yaklaşık 5 saniye sürer.",
    "Motor iki kez tepki verene kadar PROG tuşuna yaklaşık 7 saniye basılı tutun.",
    "İkinci tepkiden sonra motor hafızası silinmiş olur.");
  });
 }

 private void motorGuideTopic(String title, String... steps) {
  StringBuilder message = new StringBuilder();
  for (int i = 0; i < steps.length; i++) {
   if (i > 0) message.append("\n\n");
   message.append(i + 1).append(". ").append(steps[i]);
  }
  button(title, () -> new AlertDialog.Builder(this)
   .setTitle(title)
   .setMessage(message.toString())
   .setPositiveButton("Kapat", null)
   .show());
 }

 private void chooseBrand(TemaCatalog.Series series, java.util.function.Consumer<TemaCatalog.Series> action) {
  boolean c60 = series == TemaCatalog.Series.C60;
  TemaCatalog.Series[] choices = joineryDrawingChoices(c60 ? "c60" : "aldox");
  String[] labels = new String[choices.length];
  for (int i = 0; i < choices.length; i++) labels[i] = choices[i].displayTitle();
  new android.app.AlertDialog.Builder(this)
   .setTitle(c60 ? "C60 · Marka seçin" : "ALDOX · Marka seçin")
   .setItems(labels, (dialog, index) -> action.accept(choices[index]))
   .show();
 }

 void openInsulatedSystems() {
  page("Isı Yalıtım Sistemleri İmalat");
  pageBack = this::home;
  homeButton("Çizim ve İmalat", android.R.drawable.ic_menu_crop, WorkshopActions.Tone.PRIMARY,
   0xff70e7e0, () -> openDrawingWorkspace("Isı Yalıtımlı Doğrama", "thermal", this::openInsulatedSystems));
  savedWorkshopButton(TemaCatalog.Series.ASAS_RST116, TemaCatalog.Series.ASAS_RWT55, TemaCatalog.Series.ASAS_RWT64);
  button("Ana menü", this::home);
 }

 void openPvcSystems() {
  page("PVC Doğrama İmalat");
  pageBack = this::home;
  homeButton("Çizim ve İmalat", android.R.drawable.ic_menu_crop, WorkshopActions.Tone.PRIMARY,
   0xff70e7e0, () -> openDrawingWorkspace("PVC Doğrama", "pvc", this::openPvcSystems));
  homeButton("Fotoğraftan Çizim Oku · Zendow", android.R.drawable.ic_menu_camera, WorkshopActions.Tone.IMPORT,
   0xff96c0ff, () -> {
    temaWorkshop = temaWorkshops.get(TemaCatalog.Series.ZENDOW70);
    temaWorkshop.openDrawingScan();
   });
  button("Gemini ile çizim tara · Zendow", () -> {
   temaWorkshop = temaWorkshops.get(TemaCatalog.Series.ZENDOW70);
   temaWorkshop.open();
   temaWorkshop.pickGeminiDrawing();
  });
  savedWorkshopButton(TemaCatalog.Series.ZENDOW70);
  button("Ana menü", this::home);
 }

 void openBalconySystems() {
  page("Cam Balkon İmalatları");
  pageBack = this::home;
  homeButton("Çizim ve İmalat", android.R.drawable.ic_menu_crop, WorkshopActions.Tone.PRIMARY,
   0xff70e7e0, () -> openDrawingWorkspace("Cam Balkon Çizimi", "balcony", this::openBalconySystems));
  savedWorkshopButton(TemaCatalog.Series.AB40, TemaCatalog.Series.AB40T, TemaCatalog.Series.RFG46_PLUS);
  button("Ana menü", this::home);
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

 /** Keep the original native manufacturing workspaces reachable without the generic drawing selector. */
 private void temaMenu(TemaCatalog.Series series) {
  boolean c60 = series == TemaCatalog.Series.C60;
  homeButton(c60 ? "C60 İmalat" : "Aldox İmalat", android.R.drawable.ic_menu_manage,
   WorkshopActions.Tone.DOCUMENT, series.accent, () -> openJoineryManufacturingFolder(series));
 }

 static TemaCatalog.Series joineryManufacturingFamily(TemaCatalog.Series series) {
  for (TemaCatalog.Series choice : joineryDrawingChoices("aldox"))
   if (choice == series) return TemaCatalog.Series.ALDOKS;
  for (TemaCatalog.Series choice : joineryDrawingChoices("c60"))
   if (choice == series) return TemaCatalog.Series.C60;
  return null;
 }

 void openJoineryManufacturingFolder(TemaCatalog.Series series) {
  TemaCatalog.Series family = joineryManufacturingFamily(series);
  if (family == null) return;
  boolean c60 = family == TemaCatalog.Series.C60;
  page(c60 ? "C60 İmalat" : "Aldox İmalat");
  pageBack = this::home;
  homeButton("Çizim yap", android.R.drawable.ic_menu_edit, WorkshopActions.Tone.PRIMARY,
   family.accent, () -> chooseBrand(family, selected -> {
    openSavedWorkshop(selected);
    temaWorkshop.startDrawing();
   }));
  homeButton("El yazısı çizimi tara", android.R.drawable.ic_menu_camera, WorkshopActions.Tone.DOCUMENT,
   family.accent, () -> chooseBrand(family, selected -> {
    openSavedWorkshop(selected);
    temaWorkshop.openHandwrittenScan();
   }));
  planLabel(body, "Marka ve seri", 16, 0xffdff5ff);
  for (TemaCatalog.Series choice : joineryDrawingChoices(c60 ? "c60" : "aldox"))
   homeButton(choice.displayTitle(), android.R.drawable.ic_menu_manage, WorkshopActions.Tone.DOCUMENT,
    choice.accent, () -> openSavedWorkshop(choice));
  button("Ana menü", this::home);
 }

 void openDealerManufacturingFromDrawing() {
  openDealerGate(this::openAlbertReports);
  pageBack = this::openDrawingSetup;
 }

 private void openDealerGate() { openDealerGate(this::openAlbertReports); }

 private void openDealerGate(Runnable destination) {
  page(albertReview.title);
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
  button("Giriş yap", enter);
  password.setOnEditorActionListener((view, action, event) -> {
   if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
   enter.run();
   return true;
  });
  button("Ana menü", this::home);
 }

 private static final String[] ALBERT_REPORTS = {"08 Optima Cam Balkon İmalat Raporu","Tiara Twin Cam Balkon İmalat Raporu","Sürme Sistemi İmalat Raporu","Giyotin Sistemi İmalat Raporu","Tam Balkon İmalat Raporu"};
 private static final int ALBERT_IMPORT = 100, ALBERT_EXPORT = 110;
 private static final int TAM_BALKON_REPORT = ALBERT_REPORTS.length - 1;
 private java.io.File albertReportFile(int i) { return new java.io.File(new java.io.File(getFilesDir(),"albert_reports"),"report_"+i+".pdf"); }
 private void openAlbertReports() {
  page(albertReview.title);
  note("OptiProfil " + BuildConfig.VERSION_NAME + " · Tam Balkon Çizim ve İmalat");
  button(ALBERT_MOTOR_GUIDES_TITLE, this::openAlbertMotorGuides);
  button("Tam Balkon · Çizim yap", () -> tamBalkon().startDrawing());
  button("Tam Balkon · Fotoğraftan çizim oku", () -> tamBalkon().pickPhoto());
  button("Tam Balkon · Gemini ile çizim tara", () -> tamBalkon().pickGeminiPhoto());
  button("Tam Balkon · Pozlar ve toplu imalat PDF’si", () -> tamBalkon().open());
  button("Fotoğraftan kesim listesi oku", () -> showPhotoActions(albertReview, this::openAlbertReports));
  for(int i=0;i<ALBERT_REPORTS.length;i++){
   final int index=i;
   button(ALBERT_REPORTS[i],()->openAlbertReport(index));
   if(albertReportFile(i).isFile()) note("PDF hazır · Çevrimdışı erişim");
   else if(i != TAM_BALKON_REPORT) note("PDF henüz yüklenmedi");
  }
  button("Ana menü",this::home);
 }
 private TamBalkonWorkshop tamBalkon() {
  if (tamBalkon == null) tamBalkon = new TamBalkonWorkshop(this);
  return tamBalkon;
 }
 private void openAlbertReport(int i){
  page("Albert Genau · "+ALBERT_REPORTS[i]); pageBack=this::openAlbertReports;
  if (i == TAM_BALKON_REPORT) {
   button("Çizim yap", tamBalkon()::startDrawing);
   button("Fotoğraftan çizim oku", tamBalkon()::pickPhoto);
   button("Gemini ile çizim tara", tamBalkon()::pickGeminiPhoto);
   button("Pozlar ve toplu imalat PDF’si", tamBalkon()::open);
   button("Fotoğraftan kesim listesi oku", () -> showPhotoActions(albertReview, this::openAlbertReports));
  }
  java.io.File file=albertReportFile(i);
  if(file.isFile()){
   button("PDF görüntüle",()->{try{TemaPdfPreview.show(this,file,()->exportAlbertReport(i));}catch(Exception e){pdfMessage("PDF açılamadı.");}});
   button("PDF indir",()->exportAlbertReport(i));
   button("PDF paylaş",()->{Uri uri=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".photos",file); Intent share=new Intent(Intent.ACTION_SEND).setType("application/pdf");share.putExtra(Intent.EXTRA_STREAM,uri);share.setClipData(android.content.ClipData.newRawUri("PDF",uri));share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(share,"İmalat raporunu paylaş"));});
  }else if(i != TAM_BALKON_REPORT) note("İmalat dosyası henüz yüklenmedi.");
  button(file.isFile()?"PDF değiştir":i == TAM_BALKON_REPORT?"Hazır PDF yükle (isteğe bağlı)":"PDF yükle",()->{Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/pdf");pick.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(pick,ALBERT_IMPORT+i);});
  button("İmalat raporlarına dön",this::openAlbertReports);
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
  cutVisionRunning = true;
  pdfMessage("Çizimdeki profil ve ölçüler okunuyor…");
  new Thread(() -> {
   try {
    CutVisionClient.Report report = readDrawingCuts(image, cookies);
    Bitmap preview = CutPhotoReader.thumbnail(image, 840);
    runOnUiThread(() -> {
     cutVisionRunning = false;
     if (isDestroyed() || isFinishing() || body != target) return;
     PhotoReview draft = new PhotoReview("Çizimden kesim optimizasyonu", null, null, () -> {
      photoReview = previous;
      back.run();
     });
     draft.optimizationDrawing = report.drawing == null ? new DrawingDimensions(-1, -1) : report.drawing;
     draft.optimizationPreview = preview;
     draft.retryOptimization = () -> prepareGeminiImage(uri, null,
      (crop, retryCookies) -> scanDrawingOptimization(uri, crop, retryCookies, previous, back));
     draft.visionSummaries.put(1, report.summary);
     draft.sourceNames.put(1, "Çizimden kesim taslağı");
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
  String reason = "Gemini kesim satırı bulamadı.";
  try {
   cloud = CutVisionClient.scanDrawingCuts(image, cookies);
   if (!cloud.rows.isEmpty()) return cloud;
  } catch (CutVisionClient.Unavailable | java.net.SocketTimeoutException unavailable) {
   reason = unavailable.getMessage() == null ? "Gemini zamanında yanıt vermedi." : unavailable.getMessage();
  }
  try (com.google.mlkit.vision.text.TextRecognizer model =
       TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
   CutPhotoReader.Result local = readCutsOnDevice(image, model);
   DrawingDimensions dimensions = cloud == null ? null : cloud.drawing;
   if (dimensions == null) dimensions = local.drawing;
   if (local.rows.isEmpty() && cloud != null && dimensions == cloud.drawing) return cloud;
   String detail = local.rows.isEmpty() && dimensions == null
    ? " Cihaz taramasında da bir ölçü okunamadı. Alanı kırpıp yeniden tara veya ölçüleri elle ekle."
    : " Ölçüler cihazda arandı. Okunan değerleri kontrol et.";
   return new CutVisionClient.Report(local.rows, reason + detail, dimensions);
  } catch (InterruptedException interrupted) {
   Thread.currentThread().interrupt();
   throw new java.io.IOException("Cihaz taraması kesildi.", interrupted);
  }
 }

 private CutPhotoReader.Result readCutsOnDevice(Bitmap image, com.google.mlkit.vision.text.TextRecognizer model)
   throws InterruptedException {
  CutPhotoReader.Result local = CutPhotoReader.scan(image, null, null, model);
  if (!local.rows.isEmpty()) return local;
  List<CutRow> rows = new ArrayList<>();
  for (LooseCutLengths.Entry entry : LooseCutPhotoReader.scan(image, model)) {
   CutRow row = new CutRow("", "", entry.length, entry.quantity, null);
   row.readNote = "Cihazda okunan el yazısı. Ölçüyü fotoğrafla karşılaştır.";
   rows.add(row);
  }
  if (!rows.isEmpty()) return new CutPhotoReader.Result(rows, local.original, local.preview, Collections.emptyList());
  return lookForDrawing(local, image, model);
 }

 private void addRectangleCuts() {
  DrawingDimensions drawing = photoReview.optimizationDrawing;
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

 void openPaintCutReview(PhotoResult<Map<Integer,List<CutRow>>> accept,Runnable back) {
  PhotoReview review=new PhotoReview("Boyaya hazırlık · Profil listesi tara",null,accept,back);
  review.paintPreparation=true;
  openPhotoReview(review);
 }

 private void photo() {
  if (photoReview.photoNumber > 0) {
   showDetected();
   return;
  }
  page(photoReview.title);
  pageBack = photoReview.back == null ? null : this::closeTemaCutReview;
  note("Kesim föyü, el yazılı liste veya PDF ekleyin. İlk tarama cihazda yapılır. Her kaynağın profil kodlarını, ölçülerini ve adetlerini kontrol edin.");
  if (photoReview.paintPreparation) note("Albert Genau imalat föyü veya iş emrinin tamamını ekleyin. Cihaz belgeyi döndürür; müşteri, sistem, RAL ve profil tablosunu okumaya çalışır. Cam ve donanım kesime eklenmez. Eksikleri kontrol edin.");
  addPhotoButtons(() -> {});
  if (photoReview.accept == null) button("Elle satır ekle", this::showDetected);
  addPhotoBackButton();
 }

 private void closeTemaCutReview() {
  Runnable back = photoReview.back;
  releaseTemaCutReview();
  if (back != null) back.run();
 }

 String archiveDocument(int number){return ArchiveDocuments.capture(this,photoReview.photoSources.get(number));}
 private void releaseTemaCutReview() {
  if (photoReview.back == null) return;
  for (Uri source : photoReview.photoSources.values()) CutDocumentPages.deleteRendered(this, source);
  photoReview = generalReview;
 }

 private void addPhotoBackButton() {
  Runnable back = photoReview.back;
  button(back == null ? "Ana menü" : photoReview.accept == null || photoReview.paintPreparation ? "Önceki ekrana dön" : "Pozlara dön", () -> {
   if (savePhotoReview != null) savePhotoReview.run();
   if (back != null) closeTemaCutReview();
   else home();
  });
 }

 void addPhotoButtons(Runnable saveDraft) {
  if(!photoReview.paintPreparation) button("Gemini ile fotoğrafları tara (çoklu seçim)", () -> {
   if (photoBatchRunning || cutVisionRunning) return;
   saveDraft.run();
   PhotoReview review = photoReview;
   pickGeminiPhotos(uris -> {
    if (photoReview != review || uris.isEmpty()) return;
    if (uris.size() == 1) {
     int number = ++review.photoNumber;
     review.photoSources.put(number, uris.get(0));
     review.failedPhotos.put(number, "Gemini taraması bekliyor.");
     showDetected();
     prepareGeminiCrop(number);
    } else confirmGeminiBatch(review, uris);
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

 void requestMontageCameraPermission(java.util.function.Consumer<Boolean> callback) {
  if (checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
   callback.accept(true);
   return;
  }
  if (cameraPermissionResult != null) {
   callback.accept(false);
   return;
  }
  cameraPermissionResult = callback;
  requestPermissions(new String[]{android.Manifest.permission.CAMERA}, CAMERA_PERMISSION_REQUEST);
 }

 @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
  super.onRequestPermissionsResult(request, permissions, results);
  if(request==SMART_CUT_MIC){if(smartCutStation!=null)smartCutStation.micPermission(results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED);return;}
  if (request == PHONE_CONTACTS_PERMISSION) {
   if (phoneContacts != null) phoneContacts.permissionResult(results.length > 0
    && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED);
   return;
  }
  if (AccessGate.onRequestPermissionsResult(this, request, results)) return;
  if (request == FeedbackNotifications.PERMISSION_REQUEST) {
   if (results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
    FeedbackNotifications.bind(this, historyAccount());
    ((ProfilXApplication) getApplication()).updateNotificationPermissionGranted(this);
   }
   return;
  }
  if (request != CAMERA_PERMISSION_REQUEST) return;
  java.util.function.Consumer<Boolean> callback = cameraPermissionResult;
  cameraPermissionResult = null;
  if (callback != null) callback.accept(results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED);
 }

 void capturePhoto(Uri uri, int request) {
  if (checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
   launchCamera(uri, request);
   return;
  }
  requestMontageCameraPermission(granted -> {
   if (granted) {
    try {
     launchCamera(uri, request);
     return;
    } catch (RuntimeException error) {
     Toast.makeText(this, "Kamera açılamadı. Galeriden fotoğraf seçebilirsiniz.", Toast.LENGTH_LONG).show();
    }
   } else {
    Toast.makeText(this, "Kamera izni verilmedi. Galeriden fotoğraf seçebilirsiniz.", Toast.LENGTH_LONG).show();
   }
   onActivityResult(request, RESULT_CANCELED, null);
  });
 }

 private void launchCamera(Uri uri, int request) {
  Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
  camera.putExtra(MediaStore.EXTRA_OUTPUT, uri);
  camera.setClipData(android.content.ClipData.newRawUri("Çizim fotoğrafı", uri));
  camera.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
  startActivityForResult(camera, request);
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
  if (uri == null) {
   file.delete();
   ((android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(48);
   if (pendingWorkspacePdfView != null) pendingWorkspacePdfView.pdfStatus("PDF kaydetme iptal edildi.", false, false);
   pendingWorkspacePdfName = null;
   pendingWorkspacePdfView = null;
   return;
  }
  final String documentName = pendingWorkspacePdfName == null ? "" : pendingWorkspacePdfName;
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
   completePdfWrite(saved, documentName, false, uri);
  }, "tema-pdf-save").start();
 }

 private String pendingWorkspacePdfName;
 private CompositeWorkspace pendingWorkspacePdfView;

 void saveMeasureSvg(String name, String content, SvgSaveStatus status) {
  if (measureSvgStatus != null) {
   status.show("Açık SVG kaydetme işlemini tamamlayın.", true);
   return;
  }
  if (name == null || name.length() > 94 || !name.endsWith(".svg") || name.length() <= 4
    || name.contains("/") || name.indexOf('\\') >= 0 || name.matches("(?s).*\\p{Cntrl}.*")
    || content == null || content.length() > 8 * 1024 * 1024
    || !content.startsWith("<svg ") || !content.endsWith("</svg>")) {
   status.show("SVG dosyası geçersiz veya çok büyük.", true);
   return;
  }
  measureSvgStatus = status;
  byte[] bytes = content.getBytes(java.nio.charset.StandardCharsets.UTF_8);
  if (android.os.Build.VERSION.SDK_INT >= 29) {
   writeMeasureSvg(bytes, null, name);
   return;
  }
  pendingMeasureSvg = bytes;
  try {
   Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("image/svg+xml")
    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, name);
   startActivityForResult(save, SAVE_MEASURE_SVG);
  } catch (RuntimeException error) {
   completeMeasureSvg("SVG kaydetme ekranı açılamadı.", true);
  }
 }

 private void writeMeasureSvg(byte[] bytes, Uri destination, String name) {
  new Thread(() -> {
   Uri download = null;
   String message;
   boolean failed = false;
   try {
    if (destination == null) {
     android.content.ContentValues values = new android.content.ContentValues();
     values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
     values.put(MediaStore.MediaColumns.MIME_TYPE, "image/svg+xml");
     values.put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS);
     values.put(MediaStore.MediaColumns.IS_PENDING, 1);
     download = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
     if (download == null) throw new java.io.IOException("SVG destination unavailable");
    }
    try (java.io.OutputStream stream = getContentResolver().openOutputStream(destination == null ? download : destination)) {
     if (stream == null) throw new java.io.IOException("SVG destination unavailable");
     stream.write(bytes);
    }
    if (download != null) {
     android.content.ContentValues values = new android.content.ContentValues();
     values.put(MediaStore.MediaColumns.IS_PENDING, 0);
     if (getContentResolver().update(download, values, null, null) != 1) throw new java.io.IOException("SVG incomplete");
    }
    message = download == null ? "SVG kaydedildi." : "SVG İndirilenler’e kaydedildi · " + name;
   } catch (java.io.IOException | RuntimeException error) {
    if (download != null) {
     try { getContentResolver().delete(download, null, null); } catch (RuntimeException ignored) {}
    }
    message = "SVG kaydedilemedi. Yeniden deneyin.";
    failed = true;
   }
   String result = message;
   boolean error = failed;
   runOnUiThread(() -> completeMeasureSvg(result, error));
  }, "measure-svg-save").start();
 }

 private void completeMeasureSvg(String message, boolean failed) {
  SvgSaveStatus status = measureSvgStatus;
  pendingMeasureSvg = null;
  measureSvgStatus = null;
  if (status != null) status.show(message, failed);
 }

 void saveWorkspacePdf(String name, String encoded, CompositeWorkspace workspace) {
  if (preparingTemaPdf || pendingTemaPdf != null) {
   workspace.pdfStatus("Önce açık PDF kaydetme işlemini tamamlayın.", false, true);
   return;
  }
  if (name == null || !name.startsWith("ZIP perde - ") || name.length() > 104 || !name.endsWith(".pdf")
       || !name.equals(new java.io.File(name).getName()) || name.indexOf('\\') >= 0
       || encoded == null || encoded.length() > 23 * 1024 * 1024) {
   workspace.pdfStatus("PDF adı veya dosya boyutu geçersiz.", false, true);
   return;
  }
  preparingTemaPdf = true;
  pendingWorkspacePdfName = name;
  pendingWorkspacePdfView = workspace;
  workspace.pdfStatus("PDF indiriliyor…", true, false);
  pdfNotification("PDF indiriliyor…", name, true, null);
  new Thread(() -> {
   Uri download = null;
   java.io.File pending = null;
   try {
    byte[] pdf = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT);
    if (pdf.length < 50 || pdf.length > 16 * 1024 * 1024
        || !new String(pdf, 0, 5, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-")) {
     throw new java.io.IOException("Invalid PDF");
    }
    if (android.os.Build.VERSION.SDK_INT >= 29) {
     android.content.ContentValues values = new android.content.ContentValues();
     values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
     values.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
     values.put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS);
     values.put(MediaStore.MediaColumns.IS_PENDING, 1);
     download = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
     if (download == null) throw new java.io.IOException("Download folder unavailable");
     try (java.io.OutputStream output = getContentResolver().openOutputStream(download)) {
      if (output == null) throw new java.io.IOException("PDF destination unavailable");
      output.write(pdf);
     }
     values.clear();
     values.put(MediaStore.MediaColumns.IS_PENDING, 0);
     if (getContentResolver().update(download, values, null, null) != 1) throw new java.io.IOException("PDF incomplete");
     completePdfWrite(true, name, true, download);
    } else {
     pending = java.io.File.createTempFile("tema_pdf_", ".pdf", getCacheDir());
     try (java.io.OutputStream output = new java.io.FileOutputStream(pending)) { output.write(pdf); }
     java.io.File legacyPdf = pending;
     runOnUiThread(() -> {
      pendingTemaPdf = legacyPdf;
      preparingTemaPdf = false;
      try {
       Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf")
        .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, name);
       startActivityForResult(save, SAVE_TEMA_PDF);
      } catch (RuntimeException error) {
       pendingTemaPdf = null;
       legacyPdf.delete();
       completePdfWrite(false, name, false);
      }
     });
    }
   } catch (java.io.IOException | RuntimeException error) {
    if (pending != null) pending.delete();
    if (download != null) {
     try { getContentResolver().delete(download, null, null); } catch (RuntimeException ignored) {}
    }
    completePdfWrite(false, name, true);
   }
  }, "workspace-pdf-save").start();
 }

 private void completePdfWrite(boolean saved, String fileName, boolean downloads) { completePdfWrite(saved, fileName, downloads, null); }
 private void completePdfWrite(boolean saved, String fileName, boolean downloads, Uri uri) {
  pdfNotification(saved ? "PDF başarıyla indirildi" : "PDF kaydedilemedi", fileName, false, saved ? uri : null);
  runOnUiThread(() -> {
   preparingTemaPdf = false;
   if (pendingWorkspacePdfView != null) {
    pendingWorkspacePdfView.pdfStatus(saved ? (downloads ? "PDF İndirilenler’e kaydedildi" : "PDF kaydedildi") + " · " + fileName
     : "PDF kaydedilemedi.", false, !saved);
   }
   pendingWorkspacePdfView = null;
   pendingWorkspacePdfName = null;
   pdfMessage(saved ? downloads ? "İndirilenler’e kaydedildi · " + fileName : "PDF kaydedildi."
    : "PDF kaydedilemedi. Çizimi yeniden dışa aktarın.");
  });
 }

 private void pdfNotification(String title, String fileName, boolean running, Uri uri) {
  try {
   android.app.NotificationManager manager = (android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE);
   String channel = ProfilXNotificationSound.channel(this, "pdf_downloads", "PDF indirmeleri",
    android.app.NotificationManager.IMPORTANCE_DEFAULT);
   androidx.core.app.NotificationCompat.Builder b = new androidx.core.app.NotificationCompat.Builder(this, channel);
   b.setSmallIcon(running ? android.R.drawable.stat_sys_download : android.R.drawable.stat_sys_download_done)
    .setContentTitle(title).setContentText(fileName).setOngoing(running).setAutoCancel(!running)
    .setProgress(0, 0, running).setSilent(running);
   if (!running && android.os.Build.VERSION.SDK_INT < 26) b.setSound(ProfilXNotificationSound.tone(this));
   if (uri != null) {
    Intent open = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    b.setContentIntent(android.app.PendingIntent.getActivity(this, 48, open, android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE));
   }
   manager.notify(48, b.build());
  } catch (RuntimeException ignored) { }
 }
 private void pdfMessage(String text) {
  Toast.makeText(getApplicationContext(), text, Toast.LENGTH_LONG).show();
 }

 @Override protected void onActivityResult(int request, int result, Intent data) {
  super.onActivityResult(request, result, data);
  if(request==PROFILE_VIDEO){PhotoResult<Uri> callback=pendingProfileVideo;pendingProfileVideo=null;if(result==RESULT_OK&&callback!=null&&data!=null&&data.getData()!=null)callback.accept(data.getData());else if(result==RESULT_OK)Toast.makeText(this,"Video alınamadı. Galeriden seçin.",Toast.LENGTH_LONG).show();return;}
  if (request==STOCK_IMPORT_FILE){PhotoResult<Uri> callback=pendingStockImport;pendingStockImport=null;if(callback!=null&&result==RESULT_OK&&data!=null&&data.getData()!=null)callback.accept(data.getData());return;}
  if(request==STOCK_SPEECH){PhotoResult<String> callback=pendingStockSpeech;pendingStockSpeech=null;if(callback!=null&&result==RESULT_OK&&data!=null){ArrayList<String> words=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);if(words!=null&&!words.isEmpty())callback.accept(words.get(0));}return;}
  if (AccessGate.onActivityResult(this, request, result, data)) return;
  if (request == SAVE_MEASURE_SVG) {
   Uri destination = data == null ? null : data.getData();
   if (result == RESULT_OK && destination != null && pendingMeasureSvg != null) {
    writeMeasureSvg(pendingMeasureSvg, destination, null);
   } else completeMeasureSvg("SVG kaydetme iptal edildi.", false);
   return;
  }
  if (request == SAVE_MONTAGE_CLIP) {
   byte[] clip = pendingMontageClip;
   pendingMontageClip = null;
   if (result == RESULT_OK && clip != null && data != null && data.getData() != null) {
    Uri target = data.getData();
    new Thread(() -> {
     boolean saved = false;
     try (java.io.OutputStream out = getContentResolver().openOutputStream(target, "w")) {
      if (out != null) { out.write(clip); saved = true; }
     } catch (java.io.IOException | RuntimeException error) {
      saved = false;
     }
     boolean success = saved;
     runOnUiThread(() -> {
      if (!isDestroyed()) Toast.makeText(this, success ? "Montaj videosu kaydedildi." : "Montaj videosu kaydedilemedi.", Toast.LENGTH_LONG).show();
     });
    }, "OptiProfil montage video").start();
   }
   return;
  }
  if (request == CAPTURE_PROJECT_PHOTO) {
   PhotoResult<Uri> callback = pendingProjectPhoto;
   Uri source = pendingProjectCamera;
   pendingProjectPhoto = null;
   pendingProjectCamera = null;
   if (result == RESULT_OK && source != null && callback != null) callback.accept(source);
   return;
  }
  if (request == PICK_GEMINI_IMAGES) {
   PhotoResult<List<Uri>> callback = pendingGeminiImages;
   pendingGeminiImages = null;
   if (callback != null && result == RESULT_OK && data != null) {
    List<Uri> sources = selectedPhotoUris(data);
    for (Uri source : sources) persistPhotoPermission(source);
    if (!sources.isEmpty()) callback.accept(sources);
   }
   return;
  }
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
   selected.addAll(selectedPhotoUris(data));
  }
  if (selected.isEmpty()) return;
  if (request == PICK_IMAGE) for (Uri uri : selected) persistPhotoPermission(uri);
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
   if (photoReview.optimizationOnly) resolveOptimizationCatalogs();
   showDetected();
   if (pages.size() == 1 && !photoReview.optimizationOnly && !photoReview.paintPreparation) {
    CutPhotoReader.Result scanned = photoReview.scans.get(photoReview.photoNumber);
    if (scanned != null && scanned.drawing != null) chooseDrawingDestination(scanned.drawing, scanned.preview);
   }
   return;
  }
  CutDocumentPages.Page page = pages.get(index);
  int number = ++photoReview.photoNumber;
  if (page.label != null) photoReview.sourceNames.put(number, page.label);
  progress.setText((photoReview.optimizationOnly ? "Yapay zekâ belgeyi tarıyor · " : "") + photoReview.sourceName(number) + " · " + (index + 1) + " / " + pages.size());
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
  boolean optimizationOnly = photoReview.optimizationOnly;
  boolean paintMode=photoReview.paintPreparation;
  CutPhotoReader.Result previousPaint=paintMode?photoReview.scans.get(number):null;
  String cookies = !optimizationOnly || BuildConfig.ACCESS_ORIGIN.isEmpty() ? null
   : android.webkit.CookieManager.getInstance().getCookie(CutVisionClient.ENDPOINT);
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
   boolean skipLocalTable = false;
   if (optimizationOnly && decoded != null && !mapped) {
    Bitmap selectedImage = decoded, oriented = null;
    try {
     selectedImage=CutPhotoReader.orientProfilePage(decoded,recognizer);
     oriented=selection!=null && selection.area!=null ? CutPhotoReader.crop(selectedImage,selection.area) : selectedImage;
     CutVisionClient.Report cloud = CutVisionClient.scanCutList(oriented, cookies);
     if (!cloud.rows.isEmpty()) {
      CutPhotoReader.enrichProfileRows(oriented, cloud.rows, recognizer);
      parsed = new CutPhotoReader.Result(cloud.rows, CutPhotoReader.thumbnail(oriented, 2200), CutPhotoReader.thumbnail(oriented, 840), Collections.emptyList());
     }
    } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
    catch (java.io.IOException error) { fault = error.getMessage() == null ? "Gemini bağlantısı başarısız." : error.getMessage(); }
    catch (org.json.JSONException | RuntimeException error) { fault = "Gemini yanıtı işlenemedi."; }
    finally {
     if (parsed == null && oriented != null && !Thread.currentThread().isInterrupted()) try {
      if (CutPhotoReader.isLogikalReport(oriented, recognizer)) {
       skipLocalTable = true; // Never treat stock/fire numbers as ordinary table cuts.
       CutPhotoReader.Result local = CutPhotoReader.scanLocalLogikal(oriented, recognizer, fault);
       Bitmap rawOriginal = local == null ? CutPhotoReader.thumbnail(oriented,2200) : local.original;
       Bitmap preview = local == null ? CutPhotoReader.thumbnail(oriented,640) : local.preview;
       parsed = new CutPhotoReader.Result(local == null ? Collections.emptyList() : local.rows,
        rawOriginal, preview, Collections.emptyList());
       if (local != null && local.original != null && local.original != rawOriginal && local.original != preview
         && local.original != oriented && local.original != decoded) local.original.recycle();
       parsed.failure = fault.equals("Dosya açılamadı.") ? "Gemini kesim satırı bulamadı. Başlığı ve kesim grafiğini net çekip yeniden tarayın." : fault;
      }
     } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
     catch (RuntimeException error) {
      if (skipLocalTable) {
       parsed = new CutPhotoReader.Result(Collections.emptyList(),CutPhotoReader.thumbnail(oriented,2200),
        CutPhotoReader.thumbnail(oriented,640),Collections.emptyList());
       parsed.failure = "LogiKal için cihaz taraması tamamlanamadı. " + fault;
      }
     }
     if (oriented != null && oriented != selectedImage && (parsed == null || parsed.preview != oriented && parsed.original != oriented)) oriented.recycle();
     if (selectedImage != decoded && (parsed == null || parsed.preview != selectedImage && parsed.original != selectedImage)) selectedImage.recycle();
    }
   }
   if(paintMode&&selection!=null&&previousPaint!=null&&previousPaint.original!=null)decoded=previousPaint.original;
   if (!skipLocalTable && parsed == null && (decoded != null || (original != null && !mapped))) {
    try {
     if(paintMode&&decoded!=null&&!mapped&&selection==null)parsed=CutPhotoReader.scanPaintDocument(decoded,recognizer);
     if(parsed==null)parsed = mapped ? CutPhotoReader.scanColumns(decoded, selection, recognizer)
      : CutPhotoReader.scan(decoded, original, selection == null ? null : selection.area, recognizer);
    } catch (InterruptedException e) {
     Thread.currentThread().interrupt();
     fault = "Fotoğraf taraması kesildi.";
    } catch (RuntimeException e) {
     android.util.Log.w("ProfilKesimOCR", "Cut table scan failed for photo " + number, e);
     parsed = new CutPhotoReader.Result(Collections.emptyList(), sourcePreview, sourcePreview, Collections.emptyList());
    }
   }
   if (!skipLocalTable && parsed != null && parsed.rows.isEmpty() && parsed.original != null && !mapped) {
    if (!optimizationOnly&&!paintMode) parsed = lookForDrawing(parsed, parsed.original, recognizer);
    else if(optimizationOnly) try { parsed = readCutsOnDevice(parsed.original, recognizer); }
    catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
   }
   if(paintMode&&parsed!=null&&parsed.paintHeader==null&&previousPaint!=null&&previousPaint.paintHeader!=null){
    parsed.paintHeader=previousPaint.paintHeader;
    for(CutRow row:parsed.rows){row.manufacturer=parsed.paintHeader.brand;row.system=parsed.paintHeader.system;row.paintCustomer=parsed.paintHeader.customer;row.paintColor=parsed.paintHeader.color;}
   }
   if (optimizationOnly && parsed != null) for (CutRow row : parsed.rows) row.name = ProfileScanDetails.name(row.code, row.name);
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
  photoReview.confirmedSources.remove(number);
  if (photoReview.optimizationOnly) for (CutRow row : result.rows) applyOptimizationCatalog(row);
  photoReview.scans.put(number, result);
  photoReview.visionSummaries.remove(number);
  if (result.drawing != null && !photoReview.optimizationOnly && !photoReview.paintPreparation) {
   photoReview.failedPhotos.remove(number);
  } else if (result.rows.isEmpty()) {
   photoReview.failedPhotos.put(number, result.failure.isEmpty() ? "Kesim satırı bulunamadı. Liste alanını seçip yeniden tarayabilirsiniz." : result.failure);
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
  String[] choices = new String[series.size() + 1];
  for (int i = 0; i < series.size(); i++) choices[i] = series.get(i).displayTitle();
  choices[series.size()] = "Albert Genau · Tam Balkon";
  String size = (drawing.width > 0 ? ShopDimensions.mm(drawing.width) + " mm" : "—")
   + " × " + (drawing.height > 0 ? ShopDimensions.mm(drawing.height) + " mm" : "—");
  LinearLayout info = new LinearLayout(this);
  info.setPadding(dp(20), dp(8), dp(20), dp(8));
  info.setOrientation(LinearLayout.VERTICAL);
  planLabel(info, "Çizim bulundu · Sistemi seç", 18, android.graphics.Color.DKGRAY);
  planLabel(info, "Dış ölçü " + size, 16, android.graphics.Color.DKGRAY);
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
  compactCutReview = photoReview.optimizationOnly;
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
   } else {
    acceptScan(number, result);
    if (photoReview.optimizationOnly) resolveOptimizationCatalogs();
   }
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
    if(photoReview.paintPreparation&&(row.draft==null?row.qty==0:"0".equals(row.draft[1].trim())))continue;
    if (row.draft == null ? row.length < 0 || row.qty < 0
     : row.draft[0].trim().isEmpty() || row.draft[1].trim().isEmpty()) missing++;
   }
   if(photoReview.paintPreparation&&!rows.isEmpty()){
    CutRow first=rows.get(0);
    planLabel(card,"Belgeden: "+(first.paintCustomer.isEmpty()?"Müşteri okunamadı":first.paintCustomer)+" · "+(first.system.isEmpty()?"Sistem okunamadı":first.system)+" · RAL "+(first.paintColor.isEmpty()?"okunamadı":first.paintColor),14,0xff9fecea);
   }
   planLabel(card, rows.size() + " satır · " + missing + " satırda ölçü veya adet eksik", 13,
    missing > 0 ? 0xffffcc8b : 0xff9fecea);
   if (rows.stream().anyMatch(row -> row.code.isEmpty() && row.name.isEmpty())) {
    planLabel(card, photoReview.optimizationOnly ? "Profil ve eksik adetleri belgeden doğrulayıp girin." : "Profil yazmayan satırlara aynı profili verebilirsin. Yazılmamış adetler için 1 önerilir.", 13, 0xff9fecea);
    photoSelectionButton(card, "Adsız satırlara profil seç", () -> assignLooseCutProfile(rows));
    if (photoReview.optimizationOnly && rows.stream().anyMatch(row -> row.continuation && row.code.isEmpty()))
     photoSelectionButton(card, "Devam eden gruba önceki sayfadan profil seç", () -> chooseContinuationProfile(number, rows));
   }
  }
  CutPhotoReader.Result scan = photoReview.scans.get(number);
  if (!photoReview.optimizationOnly && !photoReview.paintPreparation && scan != null && scan.drawing != null) {
   planLabel(card, "Bu kaynak çizim olarak okundu.", 14, 0xff9fecea);
   photoSelectionButton(card, "Sistem ve profilleri seç · Çizime aktar",
    () -> chooseDrawingDestination(scan.drawing, scan.preview));
  }
  if (scan != null && scan.preview != null) {
   if (!photoReview.optimizationOnly && !photoReview.paintPreparation && scan.drawing == null && status != null)
    photoSelectionButton(card, "Çizim olarak aç", () -> chooseDrawingDestination(
     new DrawingDimensions(-1, -1), scan.preview));
   card.addView(new PhotoScanView(this, scan.preview, scan.highlights, false), new LinearLayout.LayoutParams(-1, dp(167)));
   photoSelectionButton(card, "Liste alanını seç ve yeniden tara", () -> selectCutArea(number, scan.original, DrawingMeasureView.Mode.AREA));
   if (status != null) photoSelectionButton(card, "Profil, ölçü ve adet sütunlarını seç", () ->
    selectCutArea(number, scan.original, DrawingMeasureView.Mode.COLUMNS));
  }
  if (photoReview.photoSources.containsKey(number))
   photoSelectionButton(card, photoReview.paintPreparation?"Gemini ile profil tablosunu tekrar oku":"Gemini ile ayrıntılı oku · El yazısı ve çizim", () -> prepareGeminiCrop(number));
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
    photoReview.confirmedSources.remove(number);
    photoReview.failedPhotos.remove(number);
    CutDocumentPages.deleteRendered(this, photoReview.photoSources.remove(number));
    photoReview.scans.remove(number);
    photoReview.sourceNames.remove(number);
    photoReview.visionSummaries.remove(number);
    showDetected();
   }).show());
  card.addView(remove, new LinearLayout.LayoutParams(-1, dp(48)));
 }

 private void chooseContinuationProfile(int number, List<CutRow> rows) {
  Map<String,CutRow> candidates = new LinkedHashMap<>();
  for (Map.Entry<Integer,List<CutRow>> source : photoReview.detected.entrySet()) {
   if (source.getKey() == number) continue;
   for (CutRow row : source.getValue()) if (!row.code.isEmpty() && !row.name.isEmpty())
    candidates.putIfAbsent(profileStockKey(row), row);
  }
  if (candidates.isEmpty()) {
   pdfMessage("Önce profil başlığının bulunduğu önceki sayfayı tarayın ya da kodu elle girin.");
   return;
  }
  List<CutRow> options = new ArrayList<>(candidates.values());
  String[] labels = new String[options.size()];
  for (int i=0;i<options.size();i++) labels[i] = options.get(i).code + " · " + options.get(i).name;
  new AlertDialog.Builder(this).setTitle("Belgedeki devam grubunun gerçek profilini seçin")
   .setItems(labels,(dialog,which) -> {
    if (savePhotoReview != null) savePhotoReview.run();
    CutRow chosen = options.get(which);
    for (CutRow row : rows) if (row.continuation && row.code.isEmpty()) {
     row.code=chosen.code; row.name=chosen.name; row.manufacturer=chosen.manufacturer; row.system=chosen.system;
     row.continuation=false;
     row.readNote="Profil önceki kaynaklardan elle seçildi; kesim ölçülerini ve pozları kontrol edin.";
     applyOptimizationCatalog(row);
    }
    photoReview.confirmedSources.remove(number);
    showDetected();
   }).setNegativeButton("Vazgeç",null).show();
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

 void saveMontageClip(String type, byte[] clip) {
  if (pendingMontageClip != null) {
   Toast.makeText(this, "Önce açık video kaydetme ekranını tamamlayın.", Toast.LENGTH_SHORT).show();
   return;
  }
  pendingMontageClip = clip;
  String suffix = "video/mp4".equals(type) ? "mp4" : "webm";
  Intent picker = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(type)
   .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "OptiProfil-montaj." + suffix);
  try {
   startActivityForResult(picker, SAVE_MONTAGE_CLIP);
  } catch (RuntimeException error) {
   pendingMontageClip = null;
   Toast.makeText(this, "Video kaydetme ekranı açılamadı.", Toast.LENGTH_LONG).show();
  }
 }

 void captureProjectPhoto(PhotoResult<Uri> callback) {
  if (pendingProjectPhoto != null) return;
  try {
   pendingProjectCamera = cameraFile();
   pendingProjectPhoto = callback;
   capturePhoto(pendingProjectCamera, CAPTURE_PROJECT_PHOTO);
  } catch (java.io.IOException | RuntimeException error) {
   pendingProjectCamera = null;
   pendingProjectPhoto = null;
   pdfMessage("Kamera açılamadı. Galeriden fotoğraf seçebilirsiniz.");
  }
 }

 /** Both Android multi-select result formats can include the same URI; keep selection order. */
 private List<Uri> selectedPhotoUris(Intent data) {
  List<Uri> selected = new ArrayList<>();
  android.content.ClipData clips = data.getClipData();
  if (clips != null) for (int i = 0; i < clips.getItemCount(); i++)
   selected.add(clips.getItemAt(i).getUri());
  selected.add(data.getData());
  return GeminiBatchQueue.unique(selected);
 }

 private void persistPhotoPermission(Uri source) {
  try { getContentResolver().takePersistableUriPermission(source, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
  catch (SecurityException ignored) { }
 }

 private void pickGeminiPhotos(PhotoResult<List<Uri>> onPhotos) {
  if (pendingGeminiImage != null || pendingGeminiImages != null || cutVisionRunning || photoBatchRunning) return;
  pendingGeminiImages = onPhotos;
  Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
   .addCategory(Intent.CATEGORY_OPENABLE)
   .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
   .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
  try {
   startActivityForResult(picker, PICK_GEMINI_IMAGES);
  } catch (RuntimeException error) {
   pendingGeminiImages = null;
   pdfMessage("Fotoğraf seçici açılamadı.");
  }
 }

 private void confirmGeminiBatch(PhotoReview review, List<Uri> images) {
  if (review != photoReview || images.size() < 2 || cutVisionRunning || photoBatchRunning) return;
  if (images.size() > 20) {
   pdfMessage("Tek tarama planına en fazla 20 fotoğraf seçin. Diğerlerini sonraki seçimde ekleyebilirsiniz.");
   return;
  }
  new AlertDialog.Builder(this).setTitle(images.size() + " fotoğrafı Gemini ile tara")
   .setMessage("Seçilen fotoğrafların tamamı sırayla Google Gemini’ye gönderilir. "
    + "Müşteri adı, telefon veya gizli bilgi içeriyorsa vazgeçip fotoğrafları tek tek seçerek yalnızca liste alanını çerçeveleyin. "
    + "Okunan kesimler aynı planda, kaynak sayfalarına göre ayrı tutulur. "
    + "Gemini kota sınırına ulaşılırsa kalan fotoğraflar yeniden taranmak üzere saklanır.")
   .setNegativeButton("Vazgeç", null)
   .setPositiveButton("Tümünü tara", (dialog, which) -> {
    if (review == photoReview) scanGeminiBatch(review, images);
   }).show();
 }

 private Bitmap decodeGeminiBatchPhoto(Uri uri) throws java.io.IOException {
  if (android.os.Build.VERSION.SDK_INT >= 28) try {
   return android.graphics.ImageDecoder.decodeBitmap(
    android.graphics.ImageDecoder.createSource(getContentResolver(), uri), (decoder, info, source) -> {
     decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
     int width = info.getSize().getWidth(), height = info.getSize().getHeight();
     float scale = 3200f / Math.max(width, height);
     if (scale < 1) decoder.setTargetSize(Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)));
    });
  } catch (java.io.IOException | RuntimeException ignored) { }
  return decodeSampledPhoto(uri);
 }

 private static final class BatchPhotoResult {
  final CutPhotoReader.Result result;
  final String summary, error;
  final boolean rateLimited;
  BatchPhotoResult(CutPhotoReader.Result result, String summary, String error, boolean rateLimited) {
   this.result = result; this.summary = summary; this.error = error; this.rateLimited = rateLimited;
  }
 }

 /** Process one photo at a time. Never retain a full-resolution bitmap for every selected page. */
 private BatchPhotoResult readGeminiBatchPhoto(Uri source, String cookies, boolean optimizationOnly, boolean cloudAllowed,
   com.google.mlkit.vision.text.TextRecognizer model) {
  Bitmap decoded = null, oriented = null, original = null, preview = null;
  String summary = "", failure = null;
  boolean rateLimited = false;
  List<CutRow> rows = Collections.emptyList();
  DrawingDimensions drawing = null;
  try {
   decoded = decodeGeminiBatchPhoto(source);
   if (decoded == null) throw new java.io.IOException("Fotoğraf açılamadı.");
   original = CutPhotoReader.thumbnail(decoded, 2000);
   preview = CutPhotoReader.thumbnail(decoded, 640);
   oriented = optimizationOnly ? CutPhotoReader.orientProfilePage(decoded, model) : decoded;
   if (oriented != decoded) {
    if (original != decoded && original != preview) original.recycle();
    if (preview != decoded) preview.recycle();
    original = CutPhotoReader.thumbnail(oriented, 2000);
    preview = CutPhotoReader.thumbnail(oriented, 640);
   }
   if (!cloudAllowed) throw new CutVisionClient.Unavailable("Gemini kota sınırı doldu.", true);
   CutVisionClient.Report report = optimizationOnly ? CutVisionClient.scanCutList(oriented, cookies) : CutVisionClient.scan(oriented, cookies);
   rows = report.rows;
   if (optimizationOnly) {
    try { CutPhotoReader.enrichProfileRows(oriented, rows, model); }
    catch (RuntimeException error) { android.util.Log.w("OptiProfil", "Local verification failed; retaining cloud rows", error); }
   }
   drawing = report.drawing;
   summary = report.summary;
   if (rows.isEmpty() && (optimizationOnly || drawing == null)) failure = "Gemini kesim satırı bulamadı; alanı seçip yeniden tara.";
  } catch (CutVisionClient.Unavailable error) {
   failure = error.getMessage();
   rateLimited = error.rateLimited;
  } catch (InterruptedException error) {
   Thread.currentThread().interrupt();
   failure = "Tarama kesildi.";
  } catch (java.io.IOException error) {
   failure = error.getMessage() == null ? "Fotoğraf okunamadı." : error.getMessage();
  } catch (org.json.JSONException | RuntimeException error) {
   failure = "Gemini sonucu okunamadı. Bu fotoğrafı yeniden tarayabilirsiniz.";
  } finally {
   if (optimizationOnly && rows.isEmpty() && oriented != null && !Thread.currentThread().isInterrupted()) try {
    CutPhotoReader.Result local = CutPhotoReader.scanLocalLogikal(oriented, model, failure == null ? "Gemini kesim satırı bulamadı." : failure);
    if (local != null && !local.rows.isEmpty()) {
     rows = local.rows;
     summary = "Gemini tamamlanamadı. Cihazdan kısmi LogiKal okuması; bütün kesimleri belgeyle karşılaştırın.";
     failure = null;
    }
    if (local != null) {
     if (local.original != null && local.original != original && local.original != preview && local.original != decoded && local.original != oriented) local.original.recycle();
     if (local.preview != null && local.preview != local.original && local.preview != original && local.preview != preview && local.preview != decoded && local.preview != oriented) local.preview.recycle();
    }
   } catch (InterruptedException error) { Thread.currentThread().interrupt(); }
   catch (RuntimeException error) { if (failure == null) failure = "Cihazda LogiKal okuması tamamlanamadı."; }
   if (oriented != null && oriented != decoded && oriented != original && oriented != preview) oriented.recycle();
   if (decoded != null && decoded != original && decoded != preview) decoded.recycle();
  }
  return new BatchPhotoResult(new CutPhotoReader.Result(rows, original, preview, Collections.emptyList(), drawing),
   summary, failure, rateLimited);
 }

 private void scanGeminiBatch(PhotoReview review, List<Uri> images) {
  if (photoBatchRunning || cutVisionRunning || review != photoReview || images.isEmpty()) return;
  if (savePhotoReview != null) savePhotoReview.run();
  String cookies = BuildConfig.ACCESS_ORIGIN.isEmpty() ? null
   : android.webkit.CookieManager.getInstance().getCookie(CutVisionClient.ENDPOINT);
  // Reserve all source IDs before scanning so even unsuccessful pages can be retried individually.
  List<Integer> numbers = new ArrayList<>();
  for (Uri source : images) {
   int number = ++review.photoNumber;
   numbers.add(number);
   review.photoSources.put(number, source);
   review.failedPhotos.put(number, "Gemini taraması bekliyor.");
  }
  GeminiBatchQueue<Uri> queue = new GeminiBatchQueue<>(images);
  activeGeminiBatch = queue;
  photoBatchRunning = true;
  cutVisionRunning = true;
  TextView progress = scanningPage("Gemini · 0 / " + images.size() + " fotoğraf");
  LinearLayout target = body;
  ProgressBar count = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
  count.setMax(images.size());
  body.addView(count, new LinearLayout.LayoutParams(-1, dp(12)));
  button("Kalan taramayı durdur", () -> {
   queue.stop();
   progress.setText("Durduruluyor… Açık tarama tamamlanınca kalan fotoğraflar saklanacak.");
  });
  new Thread(() -> {
   int attempted = 0, succeeded = 0, partial = 0;
   boolean cloudAllowed = true;
   String remainingReason = "Tarama durduruldu. Bu fotoğrafı tek başına yeniden tarayabilirsiniz.";
   try (com.google.mlkit.vision.text.TextRecognizer model =
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
    while (!Thread.currentThread().isInterrupted()) {
     Uri source = queue.poll();
     if (source == null) break;
     int number = numbers.get(attempted);
     int current = ++attempted;
     runOnUiThread(() -> {
      if (!isDestroyed() && !isFinishing() && body == target && !queue.stopped())
       progress.setText("Yapay zekâ fotoğrafı tarıyor · " + current + " / " + images.size());
     });
     BatchPhotoResult read = readGeminiBatchPhoto(source, cookies, review.optimizationOnly, cloudAllowed, model);
     if (read.error == null) {
      if (read.result.rows.stream().anyMatch(row -> row.localPartial)) partial++;
      else succeeded++;
     }
     runOnUiThread(() -> {
      if (isDestroyed() || isFinishing() || photoReview != review) return;
      acceptScan(number, read.result);
      if (!read.summary.isEmpty()) review.visionSummaries.put(number, read.summary);
      if (read.error != null) review.failedPhotos.put(number, read.error);
      if (body == target) {
       count.setProgress(current);
       if (read.result.preview != null) showScanImage(read.result.preview);
      }
     });
     if (read.rateLimited) {
      remainingReason = "Gemini kota sınırı veya servis yoğunluğu nedeniyle henüz taranmadı. Daha sonra yeniden deneyin.";
      // Each page may have a reusable server-cache hit even when another page hit quota.
      cloudAllowed = true;
     }
    }
   } catch (RuntimeException error) {
    remainingReason = "Toplu tarama tamamlanamadı. Kalan kaynakları yeniden tarayın.";
   } finally {
    int completed = attempted, successful = succeeded, partialCount = partial;
    String reason = remainingReason;
    runOnUiThread(() -> {
     if (activeGeminiBatch == queue) activeGeminiBatch = null;
     photoBatchRunning = false;
     cutVisionRunning = false;
     if (isDestroyed() || isFinishing() || photoReview != review) return;
     for (int i = completed; i < numbers.size(); i++) review.failedPhotos.put(numbers.get(i), reason);
     if (review.optimizationOnly) resolveOptimizationCatalogs();
     review.reviewPage = 0;
     if (body == target) showDetected();
     pdfMessage("Gemini: " + successful + " / " + images.size() + " fotoğraf · Cihazda kısmi okuma: " + partialCount
      + ". " + (successful == images.size() ? "Kesim satırlarını kontrol edin." : "Eksik kaynakları belgeyle kontrol edip yeniden tarayın."));
    });
   }
  }, "gemini-photo-batch").start();
 }

 void pickGeminiPhoto(PhotoResult<Uri> onPhoto) {
  if (pendingGeminiImage != null || pendingGeminiImages != null || cutVisionRunning || photoBatchRunning) return;
  pendingGeminiImage = onPhoto;
  Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
   .addCategory(Intent.CATEGORY_OPENABLE)
   .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
  try {
   startActivityForResult(picker, PICK_GEMINI_IMAGE);
  } catch (RuntimeException error) {
   pendingGeminiImage = null;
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
   cutVisionRunning = true;
   LinearLayout target = body;
   pdfMessage("Çizim, kayıtlar ve ölçüler okunuyor…");
   new Thread(() -> {
    try {
     DrawingDimensions result = readGeminiDrawing(crop, cookies);
     runOnUiThread(() -> {
      cutVisionRunning = false;
      if (!isDestroyed() && !isFinishing() && body == target) onResult.accept(result, crop);
     });
    } catch (java.io.IOException | org.json.JSONException | RuntimeException error) {
     showGeminiError(target, error);
    }
   }, "gemini-drawing").start();
  });
 }

 private DrawingDimensions readGeminiDrawing(Bitmap photo, String cookies) throws java.io.IOException, org.json.JSONException {
  try {
   return CutVisionClient.scanDrawing(photo, cookies);
  } catch (CutVisionClient.Unavailable error) {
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

 private void showGeminiError(LinearLayout target, Exception error) {
  runOnUiThread(() -> {
   cutVisionRunning = false;
   if (!isDestroyed() && !isFinishing() && body == target)
    pdfMessage(error instanceof java.io.IOException ? error.getMessage() : "Gemini sonucu okunamadı.");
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
    Bitmap image = existing == null ? decodeSampledPhoto(source) : existing;
    if (image == null) throw new java.io.IOException("Fotoğraf açılamadı.");
    runOnUiThread(() -> {
     cutVisionRunning = false;
     if (!isDestroyed() && !isFinishing() && target == body) {
      showGeminiFrame(image, cookies, upload);
     } else if (existing == null) image.recycle();
    });
   } catch (java.io.IOException | RuntimeException error) {
    runOnUiThread(() -> {
     cutVisionRunning = false;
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
  int height = Math.min(dp(420), getResources().getDisplayMetrics().heightPixels / 2);
  controls.addView(frame, new LinearLayout.LayoutParams(-1, height));
  Button reset = new Button(this);
  reset.setText("Çerçeveyi sıfırla");
  reset.setOnClickListener(view -> frame.reset());
  controls.addView(reset);
  new AlertDialog.Builder(this).setTitle("Okunacak alanı çerçevele")
   .setMessage("Çerçeveyi tek bir çizimi ve dış ölçülerini kapsayacak şekilde ayarla. Müşteri bilgilerini dışarıda bırak.")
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
  Bitmap selection = cropped;
  ImageView preview = new ImageView(this);
  preview.setImageBitmap(selection);
  preview.setAdjustViewBounds(true);
  preview.setMaxHeight(dp(290));
  preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
  preview.setContentDescription("Gemini’ye gönderilecek fotoğraf alanı");
  new AlertDialog.Builder(this).setTitle("Gemini’ye gönderilecek alan")
   .setMessage("Google’a yalnızca bu görüntü gönderilir. Müşteri adı, telefon veya gizli bilgiler görünüyorsa geri dön ve alanı yeniden seç.")
   .setView(preview)
   .setNegativeButton("Yeniden seç", (dialog, which) -> showGeminiFrame(image, cookies, upload))
   .setPositiveButton("Gemini’ye gönder", (dialog, which) -> upload.send(selection, cookies)).show();
 }

 private void runCutVision(int number, Bitmap image, String cookies) {
  if (!photoReview.photoSources.containsKey(number) || cutVisionRunning) return;
  if (savePhotoReview != null) savePhotoReview.run();
  PhotoReview review = photoReview;
  LinearLayout target = body;
  cutVisionRunning = true;
  pdfMessage("Yapay zekâ fotoğrafı inceliyor…");
  new Thread(() -> {
   Bitmap normalizedPreview = null;
   try {
    CutVisionClient.Report cloud = null;
    String cloudFailure = "Gemini kesim satırı bulamadı.";
    try {
     if (review.optimizationOnly) {
      try (com.google.mlkit.vision.text.TextRecognizer model = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
       Bitmap oriented = CutPhotoReader.orientProfilePage(image, model);
       try {
        cloud = CutVisionClient.scanCutList(oriented, cookies);
        CutPhotoReader.enrichProfileRows(oriented, cloud.rows, model);
        // Coordinates always belong to the image sent to OCR, not an earlier preview.
        normalizedPreview = CutPhotoReader.thumbnail(oriented, 2000);
        if (normalizedPreview == oriented)
         normalizedPreview = oriented.copy(Bitmap.Config.ARGB_8888, false);
       } finally { if (oriented != image) oriented.recycle(); }
      }
     } else cloud = review.paintPreparation?CutVisionClient.scanCutList(image,cookies):CutVisionClient.scan(image, cookies);
    }
    catch (CutVisionClient.Unavailable | java.net.SocketTimeoutException unavailable) {
     cloudFailure = unavailable.getMessage() == null ? "Gemini zamanında yanıt vermedi." : unavailable.getMessage();
    }
    if (!review.optimizationOnly && !review.paintPreparation && cloud != null && cloud.rows.isEmpty() && cloud.drawing != null) {
     DrawingDimensions drawing = cloud.drawing;
     runOnUiThread(() -> {
      cutVisionRunning = false;
      if (isDestroyed() || isFinishing() || target != body || review != photoReview) return;
      CutPhotoReader.Result previous = review.scans.get(number);
      Bitmap original = previous == null || previous.original == null ? image : previous.original;
      Bitmap preview = CutPhotoReader.thumbnail(image, 840);
      List<CutRow> rows = review.detected.get(number);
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
     CutVisionClient.Report result = cloud;
     Bitmap source = normalizedPreview;
     CutPhotoReader.Result scan = source == null ? null : new CutPhotoReader.Result(
      result.rows, source, CutPhotoReader.thumbnail(source,640), Collections.emptyList());
     runOnUiThread(() -> {
      cutVisionRunning = false;
      if (!isDestroyed() && !isFinishing() && target == body && review == photoReview)
       showCutVision(number, result, "Gemini", scan);
     });
     return;
    }
    try (com.google.mlkit.vision.text.TextRecognizer model =
         TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
     CutPhotoReader.Result local = null;
     if (review.optimizationOnly) {
      Bitmap oriented = CutPhotoReader.orientProfilePage(image, model);
      try {
       local = CutPhotoReader.scanLocalLogikal(oriented, model, cloudFailure);
       if (local != null && oriented != image && (local.original == oriented || local.preview == oriented))
        oriented = image; // Result owns the oriented preview.
      } finally { if (oriented != image) oriented.recycle(); }
     }
     CutPhotoReader.Result result = local == null ? readCutsOnDevice(image, model) : local;
     String reason = cloudFailure;
     runOnUiThread(() -> {
      cutVisionRunning = false;
      if (isDestroyed() || isFinishing() || target != body || review != photoReview) return;
      if (!review.optimizationOnly && !review.paintPreparation && result.drawing != null) {
       if (!review.detected.containsKey(number)) acceptScan(number, result);
       showDetected();
       chooseDrawingDestination(result.drawing, result.preview);
      } else if (!result.rows.isEmpty()) {
       showCutVision(number, new CutVisionClient.Report(result.rows,
        reason + " Cihazdan kısmi okuma: bütün satırları belgeyle karşılaştırın."), "Cihaz taraması", result);
      } else {
       if (!review.detected.containsKey(number)) {
        acceptScan(number, result);
        showDetected();
       }
       pdfMessage(review.optimizationOnly ? reason + " Kaynağı yeniden tara veya elle ekle." : "Kesim satırı veya dış ölçü okunamadı. Kaynağı çizim olarak açıp ölçüleri girebilirsin.");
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

 private void showCutVision(int number, CutVisionClient.Report report, String sourceLabel, CutPhotoReader.Result scan) {
  List<CutRow> previous = photoReview.detected.get(number);
  if(photoReview.paintPreparation){
   CutPhotoReader.Result prior=photoReview.scans.get(number);
   PaintDocumentReader.Header header=prior==null?null:prior.paintHeader;
   for(CutRow row:report.rows)if(header!=null){row.manufacturer=header.brand;row.system=header.system;row.paintCustomer=header.customer;row.paintColor=header.color;}
  }
  if (photoReview.optimizationOnly) {
   new AlertDialog.Builder(this).setTitle("Tarama tamamlandı")
    .setMessage("Önceki okuma: " + (previous == null ? 0 : previous.size()) + " satır · " + sourceLabel + ": "
     + report.rows.size() + " satır.\n" + report.summary)
    .setNegativeButton("Önceki okumayı koru", null)
    .setPositiveButton("Yeni okumayı kontrol et", (dialog, which) -> {
     photoReview.confirmedSources.remove(number);
     photoReview.detected.put(number, report.rows);
     if (scan != null) photoReview.scans.put(number,scan);
     resolveOptimizationCatalogs();
     photoReview.failedPhotos.remove(number);
     photoReview.visionSummaries.put(number, report.summary);
     photoReview.reviewPage = 0;
     showDetected();
    }).show();
   return;
  }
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
   if (!photoReview.optimizationOnly && row.icon == null && !ambiguous.contains(code)) row.icon = localIcons.get(code);
   LinearLayout card = planCard(list, 0xff13283a, 0xff20414d, 0xff55ddd5);
   boolean unnamed = row.code.isEmpty() && row.name.isEmpty();
   if (photoReview.optimizationOnly) applyOptimizationCatalog(row);
   profileHeading(card, photoReview.optimizationOnly ? ProfileScanDetails.title(row.code, row.name) : unnamed ? "Profil seçilmedi" : (row.code + " " + row.name).trim(), photoReview.optimizationOnly ? null : row.icon);
   if (photoReview.optimizationOnly) addProfilePreview(card, row.icon);
   if (!unnamed && row.icon == null) planLabel(card, "Kesit görseli okunamadı.", 13, 0xffffcc8b);
   planLabel(card, (row.length < 0 ? "Ölçü belirsiz" : ShopDimensions.mm(row.length) + " mm")
    + " · " + (row.qty < 0 ? "Adet belirsiz" : row.qty + " adet"), 14, 0xffd2e8f4);
   if (!row.readNote.isEmpty()) planLabel(card, row.readNote, 13, 0xffffcc8b);
  }
  new AlertDialog.Builder(this).setTitle("Yapay zekâ önerilerini karşılaştır")
   .setView(scroll).setNegativeButton("Cihaz okumasını koru", null)
   .setPositiveButton("Önerileri düzenlemeye al", (dialog, which) -> {
    photoReview.confirmedSources.remove(number);
    photoReview.detected.put(number, report.rows);
    if (photoReview.optimizationOnly) resolveOptimizationCatalogs();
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

 /** Prefer an exact manufacturer section over the tiny stock-bar icon in the report. */
 private final Map<String, Bitmap> optimizationSectionCache = new HashMap<>();
 private void applyOptimizationCatalog(CutRow row) {
  OptimizationCatalog.Entry entry = OptimizationCatalog.find(row.code, row.manufacturer, row.system, row.name);
  if (entry == null) {
   if (row.iconFromCatalog) row.icon = null;
   row.iconFromCatalog = false; row.catalogCode = "";
   return;
  }
  if (!row.iconFromCatalog || !entry.code.equals(row.catalogCode)) {
   Bitmap image = optimizationSectionCache.get(entry.code);
   if (image == null) try (java.io.InputStream input = getAssets().open(entry.file)) {
    image = android.graphics.BitmapFactory.decodeStream(input);
    if (image != null) optimizationSectionCache.put(entry.code, image);
   } catch (java.io.IOException ignored) { }
   if (image != null) {
    row.icon = image; row.iconFromCatalog = true; row.catalogCode = entry.code;
    row.sectionBox = null;
   }
  }
  if (row.name.isEmpty()) row.name = entry.name;
  else if (row.logikal && !OptimizationCatalog.sameProfileKind(row.name, entry.name)) {
   row.name = entry.name;
   row.readNote = (row.readNote + " Profil adı kesin katalog koduna göre düzeltildi; başlığı kontrol edin.").trim();
  }
  if (row.system.isEmpty() || !entry.system.contains("/")) row.system = entry.system;
  if (row.manufacturer.isEmpty()) row.manufacturer = "ASAŞ";
 }

 /** Only carry a header across an explicitly numbered consecutive page of the same job. */
 private void resolveOptimizationCatalogs() {
  List<List<CutRow>> pages = new ArrayList<>(photoReview.detected.values());
  pages.sort(java.util.Comparator.comparingInt(rows -> rows.isEmpty() ? -1 : rows.get(0).reportPage));
  for (List<CutRow> rows : pages) {
   if (rows.isEmpty()) continue;
   CutRow first = rows.get(0);
   String priorCode="";
   int matches=0;
   if (first.logikal) for (List<CutRow> other:pages) {
    if (other.isEmpty() || other==rows) continue;
    CutRow prior=other.get(0);
    if (!prior.logikal || !OptimizationCatalog.previousPage(first.reportRef,first.reportPage,first.reportPages,
       prior.reportRef,prior.reportPage,prior.reportPages)) continue;
    String verified="";
    boolean conflict=false;
    for (CutRow candidate:other) if (!candidate.reportLastCode.isEmpty()) {
     if (!verified.isEmpty() && !LogikalHeaders.sameCode(verified,candidate.reportLastCode)) conflict=true;
     verified=candidate.reportLastCode;
    }
    if (conflict) continue;
    if (verified.isEmpty()) {
     CutRow last=other.get(other.size()-1);
     if (!last.localPartial) verified=last.code;
    }
    if (!verified.isEmpty()) { priorCode=verified;matches++; }
   }
   for (CutRow row:rows) {
    if (row.continuation && row.code.isEmpty() && matches==1) {
     photoReview.confirmedSources.clear();
     row.code=priorCode;row.name="";row.manufacturer="ASAŞ";
     row.readNote="Aynı iş numaralı önceki sayfanın son profil başlığından eşleşti; kontrol edin.";
    }
    if (row.logikal && row.position.isEmpty() && !row.readNote.contains("Poz numarası"))
     row.readNote = (row.readNote + " Poz numarası okunamadı; belgeden girin.").trim();
    applyOptimizationCatalog(row);
   }
  }
 }

 private void addProfilePreview(LinearLayout card, Bitmap icon) { addProfilePreview(card,icon,180); }
 private void addProfilePreview(LinearLayout card, Bitmap icon,int height) {
  if (icon == null || icon.isRecycled()) return;
  ImageView preview = new ImageView(this);
  preview.setImageBitmap(icon);
  preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
  preview.setBackgroundColor(Color.WHITE);
  preview.setPadding(dp(8), dp(8), dp(8), dp(8));
  preview.setContentDescription("Profil kesiti · büyütmek için dokun");
  card.addView(preview, new LinearLayout.LayoutParams(-1, dp(height)));
  preview.setOnClickListener(v -> {
   ImageView large = new ImageView(this);
   large.setImageBitmap(icon);
   large.setScaleType(ImageView.ScaleType.FIT_CENTER);
   large.setBackgroundColor(Color.WHITE);
   large.setMinimumHeight(dp(320));
   new AlertDialog.Builder(this).setTitle("Profil kesiti").setView(large).setPositiveButton("Kapat", null).show();
  });
 }

 private void chooseProfileImage(int number, CutRow row) {
  if (savePhotoReview != null) savePhotoReview.run();
  PhotoReview review = photoReview;
  Uri uri = review.photoSources.get(number);
  if (uri == null) return;
  LinearLayout target = body;
  new Thread(() -> {
   Bitmap image = null;
   try {
    if (android.os.Build.VERSION.SDK_INT >= 28) image = android.graphics.ImageDecoder.decodeBitmap(
     android.graphics.ImageDecoder.createSource(getContentResolver(), uri), (decoder, info, source) -> {
      decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
      int w = info.getSize().getWidth(), h = info.getSize().getHeight();
      float scale = Math.min(1f, 3200f / Math.max(w, h));
      decoder.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
     });
    else image = decodeSampledPhoto(uri);
   } catch (java.io.IOException | RuntimeException ignored) { }
   Bitmap page = image;
   runOnUiThread(() -> {
    if (isDestroyed() || review != photoReview || target != body) return;
    if (page == null) pdfMessage("Belge açılamadı. Fotoğrafı yeniden ekleyin.");
    else showProfileImagePicker(page, row);
   });
  }, "profile-image-picker").start();
 }

 private void showProfileImagePicker(Bitmap image, CutRow row) {
  LinearLayout form = new LinearLayout(this);
  form.setOrientation(LinearLayout.VERTICAL);
  GeminiCropView frame = new GeminiCropView(this, image);
  form.addView(frame, new LinearLayout.LayoutParams(-1, dp(350)));
  AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Profilin tamamını çerçeve içine al")
   .setView(form).setNegativeButton("Vazgeç", null).setPositiveButton("Görseli kaydet", (d, w) -> {
    android.graphics.RectF r = frame.selection();
    int x = Math.max(0, (int)Math.floor(r.left * image.getWidth()));
    int y = Math.max(0, (int)Math.floor(r.top * image.getHeight()));
    int right = Math.min(image.getWidth(), (int)Math.ceil(r.right * image.getWidth()));
    int bottom = Math.min(image.getHeight(), (int)Math.ceil(r.bottom * image.getHeight()));
    row.icon = CutPhotoReader.thumbnail(Bitmap.createBitmap(image, x, y, right-x, bottom-y), 960);
    row.sectionBox = null;
    row.iconFromCatalog = false;
    showDetected();
   }).create();
  photoSelectionButton(form, "Belgeyi 90° döndür", () -> {
   dialog.dismiss();
   showProfileImagePicker(CutPhotoReader.rotate(image, 90), row);
  });
  dialog.show();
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
  CheckBox wholeGroup = new CheckBox(this);
  wholeGroup.setText("Aynı belge profil grubundaki tüm kesimlere uygula");
  if (photoReview.optimizationOnly && row.logikal && row.groupTop >= 0) form.addView(wholeGroup);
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
   for (Map.Entry<Integer, List<CutRow>> source : photoReview.detected.entrySet()) {
    if (!source.getValue().contains(row)) continue;
    photoReview.confirmedSources.remove(source.getKey());
    for (CutRow member : source.getValue()) {
     if (member != row && !(wholeGroup.isChecked() && row.groupTop >= 0
       && member.groupTop == row.groupTop && member.groupBottom == row.groupBottom)) continue;
     if (!ProfileScanDetails.key(member.code).equals(ProfileScanDetails.key(newCode))) {
      member.catalogCode = ""; member.icon = null; member.iconFromCatalog = false; member.sectionBox = null;
     }
     member.name = newName;
     member.code = newCode;
     member.continuation = false;
     if (photoReview.optimizationOnly) applyOptimizationCatalog(member);
    }
   }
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
  final List<TemaCutBatch.Piece> details = new ArrayList<>();
  Bitmap icon;
  String stockBrand="",stockSystem="",stockName="",stockColor="";
  String[] archiveDocs=new String[0];
  boolean existingRaw;
  List<CutPacking.Bar> fixedBars; // finite inventory allocation already packed
  int kerfOverride=-1; // prepared pieces may need no saw cut
  int effectiveKerf(int fallback){return kerfOverride<0?fallback:kerfOverride;}

  Map<CutPacking.Bar, List<TemaCutBatch.Piece>> detailsFor(List<CutPacking.Bar> bars) {
   Map<Integer, ArrayDeque<TemaCutBatch.Piece>> queues = new HashMap<>();
   for (TemaCutBatch.Piece detail : details) queues.computeIfAbsent(detail.length, key -> new ArrayDeque<>()).add(detail);
   Map<CutPacking.Bar, List<TemaCutBatch.Piece>> result = new LinkedHashMap<>();
   for (CutPacking.Bar bar : bars) {
    List<TemaCutBatch.Piece> assigned = new ArrayList<>();
    for (int size : bar.pieces) {
     ArrayDeque<TemaCutBatch.Piece> queue = queues.get(size);
     assigned.add(queue == null || queue.isEmpty() ? new TemaCutBatch.Piece("", size, "") : queue.removeFirst());
    }
    result.put(bar, assigned);
   }
   return result;
  }

  ProfileCutPlan(String name, int stock, Bitmap icon) { this("", name, stock, icon); }

  ProfileCutPlan(String code, String name, int stock, Bitmap icon) {
   this.code = code;
   this.name = name;
   this.stock = stock;
   this.icon = icon;
  }

  List<CutPacking.Bar> pack(int kerf) {
   return fixedBars==null?CutPacking.pack(pieces, Collections.singletonList(stock), kerf):fixedBars;
  }
 }

 void showDetected() {
  page(photoReview.optimizationOnly ? photoReview.title : photoReview.title + " · Kontrol");
  pageBack = photoReview.back == null ? null : this::closeTemaCutReview;
  compactCutReview = photoReview.optimizationOnly;
  List<CutRow> allVisibleRows = new ArrayList<>();
  int rowCount = 0;
  for (List<CutRow> rows : photoReview.detected.values()) {
   for (CutRow row : rows) if (photoReview.shows(row)) {
    rowCount++;
    allVisibleRows.add(row);
    if (photoReview.optimizationOnly) {
     if (row.draft == null) row.draft = new String[]{row.length < 0 ? "" : ShopDimensions.mm(row.length),
      row.qty < 0 ? "" : String.valueOf(row.qty), row.position, row.leftAngle, row.rightAngle};
     photoReview.stockDrafts.putIfAbsent(profileStockKey(row), String.valueOf(photoReview.defaultStock));
    }
   }
  }
  note(photoReview.optimizationOnly ? "Fotoğraf veya PDF tara ya da ölçüleri elle ekle. Yeşil: kesim · Kırmızı: fire · Sarı: testere payı." : photoReview.detected.size() + " kaynak okundu · " + rowCount + " profil satırı");
  int pageCount = Math.max(1, (rowCount + CUT_REVIEW_PAGE_SIZE - 1) / CUT_REVIEW_PAGE_SIZE);
  photoReview.reviewPage = Math.max(0, Math.min(pageCount - 1, photoReview.reviewPage));
  final int firstRow = photoReview.optimizationOnly ? photoReview.reviewPage * CUT_REVIEW_PAGE_SIZE : 0;
  final int endRow = photoReview.optimizationOnly ? Math.min(rowCount, firstRow + CUT_REVIEW_PAGE_SIZE) : rowCount;
  for (Map.Entry<Integer, String> failed : photoReview.failedPhotos.entrySet()) showPhotoSource(failed.getKey(), failed.getValue());
  for (Map.Entry<Integer, CutPhotoReader.Result> scanned : photoReview.scans.entrySet()) {
   int number = scanned.getKey();
   if (scanned.getValue().drawing != null && !photoReview.detected.containsKey(number))
    showPhotoSource(number, null);
  }

  EditText optimizationSaw = photoReview.optimizationOnly ? input("TESTERE PAYI (mm / kesim)", photoReview.extraDraft[4]) : null;
  if (optimizationSaw != null) optimizationSaw.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  Map<CutRow, EditText[]> fields = new LinkedHashMap<>();
  Map<String, List<EditText>> stocks = new HashMap<>();
  Map<Integer, CheckBox> confirmations = new LinkedHashMap<>();
  boolean drawingOptimization = photoReview.optimizationDrawing != null;
  if (drawingOptimization) {
   DrawingDimensions drawing = photoReview.optimizationDrawing;
   Bitmap preview = photoReview.optimizationPreview;
   if (preview != null) body.addView(new PhotoScanView(this, preview, null, false), new LinearLayout.LayoutParams(-1, dp(160)));
   String width = drawing.width > 0 ? ShopDimensions.mm(drawing.width) + " mm" : "okunamadı";
   String height = drawing.height > 0 ? ShopDimensions.mm(drawing.height) + " mm" : "okunamadı";
   if (rowCount == 0 || drawing.hasValues()) note("Dış en: " + width + " · Dış boy: " + height);
   if (rowCount == 0) {
    String summary = photoReview.visionSummaries.get(1);
    if (summary != null && !summary.isEmpty()) note(summary);
    if (photoReview.retryOptimization != null) button("Alanı yeniden seç ve tara", photoReview.retryOptimization);
   }
   button("Dört kenarı kesim taslağına ekle", this::addRectangleCuts);
  } else {
   addPhotoButtons(() -> { if (savePhotoReview != null) savePhotoReview.run(); });
  }
  if (photoReview.optimizationOnly) {
   note("Tüm profillerin ham stok boyu · Tek tek değiştirilebilir");
   LinearLayout presetRow=new LinearLayout(this);presetRow.setOrientation(LinearLayout.HORIZONTAL);body.addView(presetRow);
   TextView selected=text("Yeni profiller: "+photoReview.defaultStock+" mm",14);
   selected.setTextColor(0xffdff5ff);
   EditText customStock=new EditText(this);
   customStock.setText(String.valueOf(photoReview.defaultStock));
   customStock.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
   customStock.setHint("Özel profil stok boyu (mm)");
   java.util.function.IntConsumer applyLength=mm->{
    StockPresets.require(mm);
    String value=String.valueOf(mm);
    photoReview.defaultStock=mm;
    storeOptimizationStockPreset(mm);
    StockPresets.apply(photoReview.stockDrafts,mm);
    for(List<EditText> group:stocks.values())for(EditText field:group)
     if(!value.contentEquals(field.getText()))field.setText(value);
    customStock.setText(value);
    selected.setText("Tüm profiller: "+mm+" mm");
   };
   for(int mm:new int[]{6000,7000}){
    Button choose=button(presetRow,mm+" mm",()->applyLength.accept(mm));
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(54),1);p.setMargins(dp(3),dp(4),dp(3),dp(4));choose.setLayoutParams(p);
   }
   body.addView(selected);
   planLabel(body,"Özel ham stok boyu (mm)",15,0xffdff5ff);
   body.addView(customStock,new LinearLayout.LayoutParams(-1,dp(52)));
   button("Özel boyu tüm profillere uygula",()->{try{applyLength.accept(StockPresets.parse(customStock.getText().toString()));}catch(IllegalArgumentException error){customStock.setError(error.getMessage());}});
   note("Hızlı elle giriş · Tek profil adı, çok sayıda ölçü");
   EditText commonProfile=input("TÜM ELLE GİRİLEN KESİMLERİN PROFİL ADI / KODU",photoReview.manualProfile);
   commonProfile.setSingleLine(true);
   EditText batch=input("Ölçü × adet [sol açı sağ açı] · her ölçü yeni satırda","");
   batch.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
   batch.setGravity(Gravity.TOP);
   batch.setMinLines(4);
   batch.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(155)));
   batch.setHint("1200 x 4\n850 x 2\n1000 x 1 45 0");
   note("Ölçü tek başına yazılırsa 1 adet; açılar yazılmazsa sol ve sağ 0°. Excel'den ölçü ve adet sütunlarını da yapıştırabilirsiniz.");
   note("Sesli giriş örneği: 1200 milimetre 4 adet, sonra 850 milimetre 2 adet. Tanınan satırları kontrol edip toplu ekleyin.");
   final PhotoReview activeReview=photoReview;
   button("🎙 Sesli ölçü gir", () -> openStockSpeech(words -> {
    if(photoReview!=activeReview||!batch.isAttachedToWindow())return;
    try{
     String spoken=ManualCutInput.speechBatch(words);
     String previous=batch.getText().toString().trim();
     String combined=previous.isEmpty()?spoken:previous+"\n"+spoken;
     ManualCutInput.parse(combined);
     batch.setText(combined);
     batch.setSelection(batch.length());
     Toast.makeText(this,"Sesli ölçüler hazır. Kontrol edip toplu ekleyin.",Toast.LENGTH_SHORT).show();
    }catch(IllegalArgumentException error){
     new android.app.AlertDialog.Builder(this).setTitle("Sesli ölçüyü kontrol edin")
      .setMessage("Tanınan metin: "+words+"\n"+error.getMessage())
      .setPositiveButton("Metni düzenle",(dialog,which)->{
       String previous=batch.getText().toString().trim();
       batch.setText(previous.isEmpty()?words:previous+"\n"+words);
       batch.setSelection(batch.length());batch.requestFocus();
      }).setNegativeButton("Vazgeç",null).show();
    }
   }));
   button("Toplu ölçüleri ekle / ortak profili uygula", () -> {
    if(savePhotoReview!=null)savePhotoReview.run();
    try {
     String name=commonProfile.getText().toString().trim();
     if(name.isEmpty())throw new IllegalArgumentException("Ortak profil adını veya kodunu girin.");
     List<ManualCutInput.Cut> added=ManualCutInput.parse(batch.getText().toString());
     List<CutRow> manual=photoReview.detected.get(0);
     if(added.isEmpty()&&(manual==null||manual.isEmpty()))throw new IllegalArgumentException("En az bir kesim ölçüsü girin.");
     CutRow identity=new CutRow("",name,0,0,null);
     String oldKey=manual==null||manual.isEmpty()?"":profileStockKey(manual.get(0));
     String stock=photoReview.stockDrafts.getOrDefault(oldKey,String.valueOf(photoReview.defaultStock));
     photoReview.stockDrafts.putIfAbsent(profileStockKey(identity),stock);
     photoReview.manualProfile=name;
     photoReview.sourceNames.put(0,"Elle girilen kesimler");
     manual=photoReview.detected.computeIfAbsent(0,key->new ArrayList<>());
     for(CutRow row:manual){row.code="";row.name=name;row.catalogCode="";row.icon=null;row.iconFromCatalog=false;}
     for(ManualCutInput.Cut cut:added){
      CutRow row=new CutRow("",name,cut.length,cut.quantity,null);
      row.position="Poz M"+(++photoReview.manualPosition);
      row.leftAngle=cut.left;row.rightAngle=cut.right;
      manual.add(row);
     }
     photoReview.reviewPage=0;
     showDetected();
    }catch(IllegalArgumentException error){Toast.makeText(this,error.getMessage(),Toast.LENGTH_LONG).show();}
   });
  }
  boolean tema = photoReview.accept != null;
  if (rowCount > 0) note(photoReview.optimizationOnly ? "Taranan satırları kontrol edip onaylayın. Elle girilen kesimler aynı plana eklenir." : "Her kaynağın satırlarını kontrol edip onaylayın.");
  if (photoReview.paintPreparation) note("Yalnızca profil satırlarını onaylayın. Boyama payı ve testere payı otomatik eklenecek.");
  else if (tema) note("Onaylanan her kaynak bir poz olur. Stok boyu ve testere payı Tema ekranından alınır.");

  if (photoReview.optimizationOnly && pageCount > 1) {
   note((firstRow + 1) + "–" + endRow + " / " + rowCount + " kesim satırı · Sayfa " + (photoReview.reviewPage + 1) + "/" + pageCount);
   addCutReviewNavigation(pageCount);
  }
  int rowIndex = 0;
  for (Map.Entry<Integer, List<CutRow>> photo : photoReview.detected.entrySet()) {
   int number = photo.getKey();
   boolean sourceShown = false;
   CheckBox confirmed = new CheckBox(this);
   boolean visible = false;
   for (CutRow row : photo.getValue()) {
    if (!photoReview.shows(row)) continue;
    visible = true;
    int index = rowIndex++;
    if (index < firstRow || index >= endRow) continue;
    if (!sourceShown) { showPhotoSource(number, null); sourceShown = true; }
    LinearLayout profile = planCard(body, 0xff121f38, 0xff244361, 0xff5685a4);
    LinearLayout profileHeader = profileHeading(profile, photoReview.profileTitle(row), photoReview.optimizationOnly ? null : row.icon);
    if (row==reviewErrorRow && photoReview.optimizationOnly) {
     planLabel(profile,reviewErrorMessage,13,0xffff8f8f);
     profileHeader.post(()->profileHeader.requestRectangleOnScreen(new Rect(0,0,profileHeader.getWidth(),profileHeader.getHeight()),true));
    }
    if (photoReview.optimizationOnly) {
     addProfilePreview(profile, row.icon,120);
     addSourceBarPreview(profile,number,row);
     if (!row.system.isEmpty()) planLabel(profile, (row.manufacturer + " · " + row.system).trim(), 13, 0xffd2e8f4);
     if (row.iconFromCatalog) planLabel(profile, "Katalog kesiti · " + row.catalogCode, 13, 0xff69e7cb);
     else if (row.logikal) planLabel(profile, row.icon==null ? "Katalogda kesin kod eşleşmesi yok." : "Belgedeki profil kesiti · katalog kodu doğrulanmadı.", 13, 0xffffcc8b);
     if (photoReview.photoSources.containsKey(number))
      photoSelectionButton(profile, row.icon == null ? "Belgeden profil görseli seç" : "Profil görselini düzelt", () -> chooseProfileImage(number, row));
    }
    if (!row.readNote.isEmpty()) {
     String note=row.readNote;
     if (photoReview.optimizationOnly && row.localPartial && note.contains("Cihazdan kısmi LogiKal okuması"))
      note=note.replace("Cihazdan kısmi LogiKal okuması; eksik kesimleri, adetleri ve açıları belgeyle karşılaştırın.","Cihaz taraması · belgeyi doğrulayın.");
     planLabel(profile,note,12,0xffffcc8b);
    }
    TextView edit = text("Düzelt", 13);
    edit.setTextColor(0xff9deef1);
    edit.setMinHeight(dp(48));
    edit.setGravity(Gravity.CENTER);
    edit.setContentDescription("Profil adını ve kodunu düzelt");
    edit.setOnClickListener(v -> editPhotoProfile(row));
    if (!photoReview.optimizationOnly || number != 0) profileHeader.addView(edit, new LinearLayout.LayoutParams(-2, -2));
    String[] values = row.draft != null ? row.draft : new String[]{
     row.length < 0 ? "" : ShopDimensions.mm(row.length),
     row.qty < 0 ? (!photoReview.optimizationOnly && !photoReview.paintPreparation && row.code.isEmpty() && row.name.isEmpty() ? "1" : "") : String.valueOf(row.qty)};
    EditText measure, quantity;
    if (photoReview.optimizationOnly) {
     LinearLayout metrics = compactCutPair(profile);
     measure = compactCutInput(metrics, "Kesim (mm)", values[0]);
     quantity = compactCutInput(metrics, "Adet", values[1]);
     LinearLayout stockRow = compactCutPair(profile);
     addProfileStockInput(stockRow, profileStockKey(row), stocks);
    } else {
     if (!tema) addProfileStockInput(profile, profileStockKey(row), stocks);
     measure = input(profile, "KESİM ÖLÇÜSÜ (mm)", values[0]);
     quantity = input(profile, "KESİM ADEDİ", values[1]);
    }
    measure.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
    quantity.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    if (values[0].trim().isEmpty() && !(photoReview.paintPreparation && "0".equals(values[1].trim()))) measure.setError("Kesim ölçüsü okunamadı");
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
    if (photoReview.optimizationOnly) {
     LinearLayout angleRow=compactCutPair(profile);
     EditText position = compactCutInput(angleRow, "Poz", row.position);
     if (row.logikal && row.position.isEmpty()) position.setError("Belgedeki poz numarasını yazın");
     EditText left = compactCutInput(angleRow, "Sol açı (°)", number==0&&row.leftAngle.isEmpty()?"0":row.leftAngle);
     EditText right = compactCutInput(angleRow, "Sağ açı (°)", number==0&&row.rightAngle.isEmpty()?"0":row.rightAngle);
     if (row.leftAngleFromOutline || row.rightAngleFromOutline)
      planLabel(profile, "Düz uç çiziminden testere 0° önerildi (" +
       (row.leftAngleFromOutline && row.rightAngleFromOutline ? "iki uç" : row.leftAngleFromOutline ? "sol" : "sağ") +
       "). Föy ve testere açı ayarını doğrulayın.", 13, 0xffffcc8b);
     for (EditText angle : new EditText[]{left, right}) {
      angle.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
      angle.setHint(row.logikal ? "Eksik" : "Derece");
      if (row.logikal && angle.getText().toString().trim().isEmpty()) angle.setError("Belgedeki kesim açısını kontrol edin");
     }
     for (EditText field : new EditText[]{position, left, right}) field.addTextChangedListener(invalidateConfirmation);
     fields.put(row, new EditText[]{measure, quantity, position, left, right});
     buttonOnProfileRemove(profile, number, row);
    } else {
     fields.put(row, new EditText[]{measure, quantity});
     if (photoReview.paintPreparation) {
      if(values[0].trim().isEmpty()||values[1].trim().isEmpty()){
       photoSelectionButton(profile,"Belgede kullanım yok (0 adet)",()->new AlertDialog.Builder(this)
        .setMessage("Bu satırın belgede 0 adet olduğunu doğruladınız mı? Kesim planına alınmayacak.")
        .setNegativeButton("Vazgeç",null).setPositiveButton("0 adet", (dialog,which)->{
         measure.setText("0");quantity.setText("0");measure.setError(null);quantity.setError(null);
        }).show());
      }
      buttonOnProfileRemove(profile,number,row);
     }
    }
   }
   if (!visible) {
    showPhotoSource(number, null);
    note("Bu kaynakta aktarılacak profil satırı yok.");
    continue;
   }
   if (photoReview.optimizationOnly && number == 0) continue;
   confirmed.setText(photoReview.sourceName(number) + (photoReview.paintPreparation ? " için profil kodlarını, net ölçüleri ve adetleri kontrol ettim." : " için profil kodlarını, pozları, ölçüleri, adetleri ve iki kesim açısını kontrol ettim."));
   if (photoReview.optimizationOnly) {
    confirmed.setChecked(photoReview.confirmedSources.contains(number));
    confirmed.setOnCheckedChangeListener((view, checked) -> {
     if (checked) photoReview.confirmedSources.add(number);
     else photoReview.confirmedSources.remove(number);
    });
   }
   confirmed.setTextColor(0xffeffaff);
   confirmed.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff5af4ca));
   if (!photoReview.optimizationOnly || sourceShown) addTextPanel(confirmed, 0xff15283b, 0xff244d5a, 0xff51cfc0);
   confirmations.put(number, confirmed);
  }

  if (photoReview.optimizationOnly && pageCount > 1) addCutReviewNavigation(pageCount);
  if (rowCount > 0) button(tema ? (photoReview.paintPreparation ? "Onayla ve müşteri listesine ekle" : "Onayla ve pozlara ekle")
   : drawingOptimization || photoReview.optimizationOnly ? "Optimizasyon yap" : "Tüm kaynakları birlikte optimize et", () -> {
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
   reviewErrorRow=null;reviewErrorMessage="";
   try {
    for (CutRow row : photoReview.optimizationOnly ? allVisibleRows : fields.keySet()) {
     if ("0".equals(row.draft[1].trim())) continue;
     String problem = null;
     if (row.logikal && (row.code.trim().isEmpty() || row.code.trim().matches("[0-9]{3}")))
      problem = "Gerçek profil kodunu girin (001, 002 gibi numaralar poz kodudur).";
     else if (row.logikal && row.name.trim().isEmpty())
      problem = "Profil adını belgedeki başlıktan doğrulayın.";
     else if (!photoReview.paintPreparation && row.logikal && OptimizationCatalog.position(row.position, true).isEmpty())
      problem = "Belgedeki poz numarasını girin.";
     else if (row.code.isEmpty() && row.name.isEmpty())
      problem = "Profil seçin.";
     else if (row.draft[1].trim().isEmpty())
      problem = "Kesim adedini girin.";
     else if (photoReview.optimizationOnly && row.logikal && (row.leftAngle.isEmpty() || row.rightAngle.isEmpty()))
      problem = "Okunamayan sol/sağ kesim açısını belgeden girin.";
     if (problem==null && photoReview.optimizationOnly) try {
      int size=ShopDimensions.tenths(row.draft[0],"Kesim ölçüsü");
      int qty=cutNumber(row.draft[1],"Kesim adedi");
      int stock=ShopDimensions.tenths(photoReview.stockDrafts.get(profileStockKey(row)),"Stok boyu");
      validateCut(size,qty,stock,"Kesim");
      int kerf=readKerf();
      if ((long)size+kerf>stock) problem="Kesim "+ShopDimensions.mm(size)+" mm + "+ShopDimensions.mm(kerf)
       +" mm testere payı, "+ShopDimensions.mm(stock)+" mm stoğa sığmıyor.";
     } catch (IllegalArgumentException error) {problem=error.getMessage();}
     if (problem != null) {
      String source = "";
      for (Map.Entry<Integer,List<CutRow>> entry : photoReview.detected.entrySet())
       if (entry.getValue().contains(row)) { source = photoReview.sourceName(entry.getKey()); break; }
      if (photoReview.optimizationOnly) {
       reviewErrorRow=row;reviewErrorMessage=problem;
       photoReview.reviewPage = allVisibleRows.indexOf(row) / CUT_REVIEW_PAGE_SIZE;
       showDetected();
      }
      throw new IllegalArgumentException(source + " · " + row.code + " · Poz " + row.position + " · " + row.draft[0] + " mm: " + problem);
     }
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
  EditText saw = optimizationSaw != null ? optimizationSaw : input("TESTERE PAYI (mm / kesim)", photoReview.extraDraft[4]);
  saw.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  if (photoReview.optimizationOnly) {
   savePhotoReview = () -> {
    saveCutReviewFields(fields);
    for (Map.Entry<String, List<EditText>> entry : stocks.entrySet())
     photoReview.stockDrafts.put(entry.getKey(), entry.getValue().get(0).getText().toString().trim());
    photoReview.extraDraft[4] = saw.getText().toString();
   };
   note("Elle girilen kesimlerde standart sol/sağ açı 0°; taranan belgelerde okunamayan açıyı föyden doğrulayın. Testere payı her parçada düşülür.");
   addPhotoBackButton();
   return;
  }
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
    photoReview.photoSources.clear();
    photoReview.scans.clear();
    photoReview.sourceNames.clear();
    photoReview.visionSummaries.clear();
    photoReview.extraDraft = new String[]{"", "", "", String.valueOf(DEFAULT_PROFILE_STOCK), String.valueOf(DEFAULT_KERF)};
    photo();
   }).show());
  addPhotoBackButton();
 }

 private void addCutReviewNavigation(int pageCount) {
  if (photoReview.reviewPage > 0) button("← Önceki kesim satırları", () -> {
   if (savePhotoReview != null) savePhotoReview.run();
   photoReview.reviewPage--;
   showDetected();
  });
  if (photoReview.reviewPage + 1 < pageCount) button("Sonraki kesim satırları →", () -> {
   if (savePhotoReview != null) savePhotoReview.run();
   photoReview.reviewPage++;
   showDetected();
  });
 }

 /** Show the actual source bar beside catalogue information instead of
  * forcing the operator to hunt for the corresponding piece on the page. */
 private void addSourceBarPreview(LinearLayout card,int number,CutRow row) {
  CutPhotoReader.Result scan=photoReview.scans.get(number);
  if (!row.logikal || scan==null || scan.original==null || scan.original.isRecycled()) return;
  if (!row.sourceVerified || row.positionBox==null) {
   planLabel(card,"Kesim konumu cihazda doğrulanamadı · kaynak fotoğrafı kontrol edin.",12,0xffffcc8b);
   photoSelectionButton(card,"Kaynak belgeyi büyüt",()->new AlertDialog.Builder(this)
    .setTitle("Kaynak belge").setView(new PhotoScanView(this,scan.original,null,false)).setPositiveButton("Kapat",null).show());
   return;
  }
  int[] box=row.positionBox;
  if (box.length!=4 || box[0]<0 || box[2]>1000 || box[2]<=box[0]) return;
  Bitmap source=scan.original;
  int h=source.getHeight(),w=source.getWidth();
  if (box[1]<0 || box[3]>1000 || box[3]<=box[1]) return;
  int charHeight=Math.max(4,h*(box[2]-box[0])/1000);
  int top=Math.max(0,h*box[0]/1000-charHeight);
  int bottom=Math.min(h,h*box[2]/1000+charHeight*4);
  if (bottom<=top || w<1) return;
  Bitmap cropped=Bitmap.createBitmap(source,0,top,w,bottom-top);
  Bitmap strip=cropped.copy(Bitmap.Config.ARGB_8888,true);
  if (cropped!=source) cropped.recycle();
  if (strip==null) return;
  Canvas canvas=new Canvas(strip);
  Paint marker=new Paint(Paint.ANTI_ALIAS_FLAG);
  marker.setColor(0xff008cce);marker.setStyle(Paint.Style.STROKE);marker.setStrokeWidth(Math.max(2,w/650f));
  canvas.drawRect(Math.max(0,w*box[1]/1000f-2),Math.max(0,h*box[0]/1000f-top-2),
   Math.min(w,w*box[3]/1000f+2),Math.min(bottom-top,h*box[2]/1000f-top+2),marker);
  planLabel(card,"Belgedeki poz konumu · büyütmek için dokun",12,0xffc9e6f3);
  addProfilePreview(card,strip,100);
 }
 private LinearLayout compactCutPair(LinearLayout card) {
  LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
  card.addView(row,new LinearLayout.LayoutParams(-1,-2));
  return row;
 }
 private EditText compactCutInput(LinearLayout row,String label,String value) {
  LinearLayout column=new LinearLayout(this); column.setOrientation(LinearLayout.VERTICAL);
  LinearLayout.LayoutParams col=new LinearLayout.LayoutParams(0,-2,1f);
  col.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(column,col);
  TextView title=text(label,12);title.setTextColor(0xffc9e6f3);title.setTypeface(null,Typeface.BOLD);
  column.addView(title,new LinearLayout.LayoutParams(-1,-2));
  EditText field=new EditText(this);field.setSingleLine(true);field.setText(value);field.setHint("Eksik");
  field.setTextSize(16);field.setTextColor(0xffeffaff);field.setHintTextColor(0xffb8cde1);
  field.setPadding(dp(8),0,dp(8),0);field.setContentDescription(label);
  field.setBackground(rgbPanel(0xff162440,0xff223c59,0xff5684a4));
  column.addView(field,new LinearLayout.LayoutParams(-1,dp(48)));
  return field;
 }
 private void buttonOnProfileRemove(LinearLayout card, int number, CutRow row) {
  photoSelectionButton(card, "Satırı kaldır", () -> {
   savePhotoReview.run();
   List<CutRow> entries = photoReview.detected.get(number);
   entries.remove(row);
   photoReview.confirmedSources.remove(number);
   if (entries.isEmpty()) {
    photoReview.detected.remove(number);
    CutDocumentPages.deleteRendered(this, photoReview.photoSources.remove(number));
    photoReview.scans.remove(number);
    photoReview.sourceNames.remove(number);
    photoReview.visionSummaries.remove(number);
   }
   showDetected();
  });
 }

 private void saveCutReviewFields(Map<CutRow, EditText[]> fields) {
  for (Map.Entry<CutRow, EditText[]> entry : fields.entrySet()) {
   CutRow row = entry.getKey();
   row.draft = fieldValues(entry.getValue());
   if (row.draft.length > 2) {
    row.position = OptimizationCatalog.position(row.draft[2], row.logikal);
    if (!row.leftAngle.equals(row.draft[3].trim())) row.leftAngleFromOutline = false;
    if (!row.rightAngle.equals(row.draft[4].trim())) row.rightAngleFromOutline = false;
    row.leftAngle = row.draft[3].trim();
    row.rightAngle = row.draft[4].trim();
    if(photoReview.detected.getOrDefault(0,Collections.emptyList()).contains(row)){
     if(row.leftAngle.isEmpty())row.leftAngle="0";
     if(row.rightAngle.isEmpty())row.rightAngle="0";
    }
   }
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
  int totalPieces = 0;
  for (Map.Entry<Integer, List<CutRow>> photo : photos.entrySet()) {
   for (CutRow row : photo.getValue()) {
    String label = (row.code + " " + row.name).trim();
    String context = label + " · Fotoğraf " + photo.getKey();
    int quantity = cutNumber(row.draft[1], context + " kesim adedi");
    if (quantity == 0) continue;
    int size = ShopDimensions.tenths(row.draft[0], context + " kesim ölçüsü");
    String stockKey = profileStockKey(row);
    String key = stockKey+"|"+PaintCutPlan.key(row.manufacturer)+"|"+PaintCutPlan.key(row.system)+"|"+PaintCutPlan.key(row.paintColor);
    int stock = ShopDimensions.tenths(stocks.get(stockKey), label + " stok boyu");
    validateCut(size, quantity, stock, context);
    ProfileCutPlan plan = plans.get(key);
    if (plan == null) {
     plan = new ProfileCutPlan(row.code, row.name, stock, row.icon);
     plan.stockBrand=row.manufacturer;plan.stockSystem=row.system;plan.stockName=row.name;plan.stockColor=row.paintColor;
     if (!row.system.isEmpty()) plan.name = (row.name + " · " + row.system).trim();
     plans.put(key, plan);
    } else {
     if (plan.icon == null) plan.icon = row.icon;
     if (plan.name.isEmpty()) plan.name = row.name;
    }
    totalPieces += quantity;
    if (totalPieces > 3000) throw new IllegalArgumentException("Bir planda en fazla 3000 parça olabilir.");
    String position = row.position.isEmpty() ? "Belirtilmedi" : row.position;
    String ends = "Sol " + readableCutAngle(row.leftAngle) + (row.leftAngleFromOutline ? " (çizim)" : "")
     + " / Sağ " + readableCutAngle(row.rightAngle) + (row.rightAngleFromOutline ? " (çizim)" : "");
    for (int i = 0; i < quantity; i++) {
     plan.pieces.add(size);
     plan.details.add(new TemaCutBatch.Piece(position, size, ends));
    }
   }
  }
  if (plans.isEmpty()) throw new IllegalArgumentException("En az bir geçerli kesim girin.");
  return plans.values();
 }

 static String readableCutAngle(String value) {
  String formatted = cutAngle(value);
  return formatted.equals("—") ? "Okunamadı" : formatted;
 }

 static String cutAngle(String value) {
  if (value == null || value.trim().isEmpty()) return "—";
  try {
   double angle = Double.parseDouble(value.trim().replace(',', '.'));
   if (!Double.isFinite(angle) || Math.abs(angle) > 90) throw new NumberFormatException();
   return java.math.BigDecimal.valueOf(angle).stripTrailingZeros().toPlainString() + "°";
  } catch (NumberFormatException invalid) { throw new IllegalArgumentException("Kesim açısı -90° ile 90° arasında olmalı."); }
 }

 static String profileStockKey(CutRow row) {
  if (!row.catalogCode.isEmpty()) return "ASAS:" + row.catalogCode;
  return row.code.isEmpty() ? "NAME:" + CutSheet.identity(row.name) : row.code;
 }

 void addProfileStockInput(LinearLayout card, String code, Map<String, List<EditText>> stocks) {
  int saved = photoReview.optimizationOnly ? photoReview.defaultStock : getPreferences(MODE_PRIVATE).getInt("stock_" + code, DEFAULT_PROFILE_STOCK);
  String length = photoReview.stockDrafts.get(code);
  if (length == null) length = String.valueOf(saved);
  EditText stock = card.getOrientation() == LinearLayout.HORIZONTAL ? compactCutInput(card, "Stok boyu (mm)", length) : input(card, "PROFİL STOK BOYU (mm)", length);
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
   throw new IllegalArgumentException(label + ": " + ShopDimensions.mm(size) + " mm kesim, " + ShopDimensions.mm(stock) + " mm stoğa sığmıyor.");
  }
 }

 void showPhotoOptimization(Collection<ProfileCutPlan> profiles, int kerf, String source) {
  if(!profiles.isEmpty()&&source.endsWith("kaynaktan birleşik kesim planı")){List<String> docs=new ArrayList<>();for(int number:photoReview.detected.keySet())docs.add(archiveDocument(number));profiles.iterator().next().archiveDocs=ArchiveDocuments.bounded(docs);}
  renderPhotoOptimization(profiles, kerf, source, null);
 }

 private void openPhotoOptimizationHistory(OperationHistory entry, android.os.Bundle data, Runnable back) {
  List<android.os.Bundle> saved = data.getParcelableArrayList("profiles");
  if (saved == null || saved.isEmpty()) throw new IllegalArgumentException("Missing cut plan");
  List<ProfileCutPlan> profiles = new ArrayList<>();
  for (android.os.Bundle item : saved) {
   ProfileCutPlan plan = new ProfileCutPlan(item.getString("code"), item.getString("name"), item.getInt("stock"), null);
   plan.kerfOverride=item.getInt("kerfOverride",-1);
   plan.stockBrand=item.getString("stockBrand","");plan.stockSystem=item.getString("stockSystem","");plan.stockName=item.getString("stockName","");plan.stockColor=item.getString("stockColor","");plan.existingRaw=item.getBoolean("existingRaw",false);
   for (int piece : item.getIntArray("pieces")) plan.pieces.add(piece);
   String[] positions = item.getStringArray("positions"), ends = item.getStringArray("ends");
   if (positions != null && ends != null && positions.length == plan.pieces.size() && ends.length == positions.length)
    for (int i = 0; i < positions.length; i++) plan.details.add(new TemaCutBatch.Piece(positions[i], plan.pieces.get(i), ends[i]));
   ArrayList<android.os.Bundle> savedBars=item.getParcelableArrayList("packedBars");
   if(savedBars!=null){
    plan.fixedBars=new ArrayList<>();
    for(android.os.Bundle savedBar:savedBars){
     CutPacking.Bar bar=new CutPacking.Bar(savedBar.getInt("stock"));bar.used=savedBar.getInt("used");
     for(int length:savedBar.getIntArray("pieces"))bar.pieces.add(length);
     plan.fixedBars.add(bar);
    }
   }
   profiles.add(plan);
  }
  renderPhotoOptimization(profiles, data.getInt("kerf"), data.getString("source", ""), back,entry);
 }

 private OperationHistory saveOptimizationHistory(Collection<ProfileCutPlan> profiles, int kerf, String source, boolean dealer,Map<ProfileCutPlan,List<CutPacking.Bar>> packed) {
  android.os.Bundle snapshot = optimizationSnapshot(profiles, kerf, source,packed);
  snapshot.putBoolean("dealer", dealer);
  return saveNamedHistory(null, "Toplu kesim optimizasyonu", "", snapshot);
 }

 void renameSavedOperation(OperationHistory entry, String folder) {
  historySync().save(entry.withFolder(folder));
 }

 private android.os.Bundle optimizationSnapshot(Collection<ProfileCutPlan> profiles, int kerf, String source, Map<ProfileCutPlan,List<CutPacking.Bar>> packed) {
  android.os.Bundle data = new android.os.Bundle();
  ArrayList<android.os.Bundle> saved = new ArrayList<>();
  for (ProfileCutPlan profile : profiles) {
   android.os.Bundle item = new android.os.Bundle();
   item.putString("code", profile.code);
   item.putString("name", profile.name);
   item.putInt("stock", profile.stock);
   item.putInt("kerfOverride",profile.kerfOverride);
   item.putString("stockBrand",profile.stockBrand);item.putString("stockSystem",profile.stockSystem);item.putString("stockName",profile.stockName);item.putString("stockColor",profile.stockColor);item.putBoolean("existingRaw",profile.existingRaw);
   int[] pieces = new int[profile.pieces.size()];
   for (int i = 0; i < pieces.length; i++) pieces[i] = profile.pieces.get(i);
   item.putIntArray("pieces", pieces);
   if (profile.details.size() == pieces.length) {
    String[] positions = new String[pieces.length], ends = new String[pieces.length];
    for (int i = 0; i < pieces.length; i++) { positions[i] = profile.details.get(i).position; ends[i] = profile.details.get(i).ends; }
    item.putStringArray("positions", positions);
    item.putStringArray("ends", ends);
   }
   ArrayList<android.os.Bundle> savedBars=new ArrayList<>();
   for(CutPacking.Bar bar:packed.get(profile)){
    android.os.Bundle b=new android.os.Bundle();b.putInt("stock",bar.stock);b.putInt("used",bar.used);
    int[] lengths=new int[bar.pieces.size()];for(int i=0;i<lengths.length;i++)lengths[i]=bar.pieces.get(i);
    b.putIntArray("pieces",lengths);savedBars.add(b);
   }
   item.putParcelableArrayList("packedBars",savedBars);
   saved.add(item);
  }
  List<String> docs=new ArrayList<>();for(ProfileCutPlan profile:profiles)docs.addAll(Arrays.asList(profile.archiveDocs));
  data.putStringArray("archiveDocuments",ArchiveDocuments.bounded(docs));
  data.putParcelableArrayList("profiles", saved);
  data.putInt("kerf", kerf);
  data.putString("source", source);
  return data;
 }

 void showPaintOptimization(Collection<ProfileCutPlan> profiles, int kerf, String source, Runnable back) {showPaintOptimization(profiles,kerf,source,back,new String[0]);}
 void showPaintOptimization(Collection<ProfileCutPlan> profiles, int kerf, String source, Runnable back,String[] docs) {
  if(!profiles.isEmpty())profiles.iterator().next().archiveDocs=docs;
  renderPhotoOptimization(profiles,kerf,source,back);
 }

 void showJoineryTrackedOptimization(Collection<ProfileCutPlan> profiles, int kerf, String source, Runnable back, String folder, String[] docs) {
  if (!profiles.isEmpty()) profiles.iterator().next().archiveDocs=docs;
  if (historyAccount()!=null && profiles.stream().anyMatch(p -> !ProfileIdentity.unknown(p.code)))
   reviewNormalStock(profiles,kerf,source,back,folder);
  else renderPhotoOptimization(profiles,kerf,source,back,null,folder);
 }

 private void renderPhotoOptimization(Collection<ProfileCutPlan> profiles, int kerf, String source, Runnable back) {
  if(!source.startsWith(PaintCutPlan.TITLE)&&historyAccount()!=null&&profiles.stream().anyMatch(p->!p.stockBrand.isEmpty()&&!p.stockSystem.isEmpty()&&!p.stockColor.isEmpty()&&!ProfileIdentity.unknown(p.code))){
   reviewNormalStock(profiles,kerf,source,back);return;
  }
  renderPhotoOptimization(profiles,kerf,source,back,null);
 }

 private static final class NormalStockChoice {
  final ProfileCutPlan plan;final int index;final PieceInventory item;
  NormalStockChoice(ProfileCutPlan p,int i,PieceInventory v){plan=p;index=i;item=v;}
 }
 private void reviewNormalStock(Collection<ProfileCutPlan> profiles,int kerf,String source,Runnable back){reviewNormalStock(profiles,kerf,source,back,"");}
 private void reviewNormalStock(Collection<ProfileCutPlan> profiles,int kerf,String source,Runnable back,String folderName){
  page("Firma stoğu kontrol ediliyor");pageBack=back==null?this::showDetected:back;note("Aynı marka, sistem, kod ve renkteki uygun parçalar aranıyor…");
  LinearLayout target=body;String account=historyAccount();
  companyStock.load(account,session->{
   if(body!=target)return;
   PieceInventoryWorkshop workshop=new PieceInventoryWorkshop(this,()->{},account,session);
   List<PieceInventory> active;try{active=workshop.snapshot();}catch(RuntimeException e){note(e.getMessage());button("Stok kullanmadan devam et",()->renderPhotoOptimization(profiles,kerf,source,back,null,folderName));return;}List<NormalStockChoice> choices=new ArrayList<>();
   List<NormalStockChoice> unidentified=new ArrayList<>();
   for(PieceInventory item:active){
    if(!ProfileIdentity.unknown(item.profile))continue;
    for(ProfileCutPlan plan:profiles){
     if(ProfileIdentity.unknown(plan.code)||plan.stockBrand.isEmpty()||plan.stockSystem.isEmpty()||plan.stockColor.isEmpty()||
      !PaintCutPlan.key(item.brand).equals(PaintCutPlan.key(plan.stockBrand))||!PaintCutPlan.key(item.system).equals(PaintCutPlan.key(plan.stockSystem))||
      !PaintCutPlan.key(item.color).equals(PaintCutPlan.key(plan.stockColor))||ProfileIdentity.nameScore(item.name,plan.stockName)<35)continue;
     for(int i=0;i<plan.pieces.size();i++)if(item.length==plan.pieces.get(i)||item.length>=plan.pieces.get(i)+kerf){unidentified.add(new NormalStockChoice(plan,i,item));break;}
     if(unidentified.size()>=50)break;
    }
    if(unidentified.size()>=50)break;
   }
   // One physical stock part per requested cut; prefer exact then shortest usable length.
   Map<List<String>,List<PieceInventory>> byProfile=new HashMap<>();
   for(PieceInventory item:active)if(!ProfileIdentity.unknown(item.profile))byProfile.computeIfAbsent(Arrays.asList(PaintCutPlan.key(item.brand),PaintCutPlan.key(item.system),PaintCutPlan.key(item.profile),PaintCutPlan.key(item.color)),k->new ArrayList<>()).add(item);
   for(List<PieceInventory> lot:byProfile.values())lot.sort(java.util.Comparator.comparingInt(v->v.length));
   Map<String,Integer> used=new HashMap<>();
   for(ProfileCutPlan plan:profiles){
    if(plan.stockBrand.isEmpty()||plan.stockSystem.isEmpty()||plan.stockColor.isEmpty()||ProfileIdentity.unknown(plan.code))continue;
    List<PieceInventory> ordered=byProfile.getOrDefault(Arrays.asList(PaintCutPlan.key(plan.stockBrand),PaintCutPlan.key(plan.stockSystem),PaintCutPlan.key(plan.code),PaintCutPlan.key(plan.stockColor)),Collections.emptyList());
    if(ordered.isEmpty())continue;
    for(int index=0;index<plan.pieces.size()&&choices.size()<300;index++){
     int cut=plan.pieces.get(index);
     for(PieceInventory item:ordered){
      if(used.getOrDefault(item.id,0)>=item.quantity||!(item.length==cut||item.length>=cut+kerf))continue;
      choices.add(new NormalStockChoice(plan,index,item));used.merge(item.id,1,Integer::sum);break;
     }
    }
   }
   if(choices.isEmpty()&&unidentified.isEmpty()){renderPhotoOptimization(profiles,kerf,source,back,null,folderName);return;}
   page("Elinizde kullanılabilir parçalar var");pageBack=back==null?this::showDetected:back;
   note("Aynı marka, sistem, kod ve renk doğrulandı. Kullanacağınız parçaları seçin; artan boyu kesim takibinden kaydedebilirsiniz.");
   if(!unidentified.isEmpty()){
    note("Kod doğrulaması gereken olası parçalar: "+unidentified.size());
    for(NormalStockChoice ch:unidentified){
     LinearLayout card=planCard(body,0xff14243b,0xff26455e,0xff578c9e);
     planLabel(card,ch.item.number+" · "+ch.item.name+" · "+ShopDimensions.mm(ch.item.length)+" mm · Raf "+ch.item.rack,15,0xffdff5ff);
     button(card,"Olası kod: "+ch.plan.code+" · doğrula",()->new AlertDialog.Builder(this).setTitle("Gerçek kesiti kontrol edin")
      .setMessage(ch.item.number+" parçası "+ch.plan.code+" · "+ch.plan.stockName+" ile fiziksel olarak aynı mı? Firma stoğuna doğrulanmış kod kaydedilecek.")
      .setNegativeButton("Hayır",null).setPositiveButton("Doğruladım",(d,w)->workshop.confirmIdentity(ch.item,ch.plan.code,ok->reviewNormalStock(profiles,kerf,source,back,folderName))).show());
    }
   }
   String[] labels=new String[choices.size()];boolean[] selected=new boolean[choices.size()];
   for(int i=0;i<choices.size();i++){
    NormalStockChoice ch=choices.get(i);int cut=ch.plan.pieces.get(ch.index);
    labels[i]=ch.item.number+" · "+ch.item.name+" · "+ch.item.profile+" · "+ch.item.color+" · Raf "+ch.item.rack+"\n"+ShopDimensions.mm(ch.item.length)+" mm → "+ShopDimensions.mm(cut)+" mm";
   }
   if(!choices.isEmpty())button("Stoktan kullanılacak parçaları seç",()->new AlertDialog.Builder(this).setTitle("Mevcut parçaları seç").setMultiChoiceItems(labels,selected,(d,i,b)->selected[i]=b)
    .setNegativeButton("Vazgeç",null).setPositiveButton("Seçilenleri kullan",(d,w)->{
      List<NormalStockChoice> accepted=new ArrayList<>();for(int i=0;i<selected.length;i++)if(selected[i])accepted.add(choices.get(i));
      if(accepted.isEmpty()){renderPhotoOptimization(profiles,kerf,source,back,null,folderName);return;}
      new AlertDialog.Builder(this).setTitle("Firma stoğundan düşülsün mü?").setMessage("Seçilen "+accepted.size()+" parça kesim planına alınacak ve ortak stokta kesilen olarak işaretlenecek. Fiziksel parçaların kesitini, kesim açılarını ve gerçek ölçüsünü kontrol edin.")
       .setNegativeButton("Vazgeç",null).setPositiveButton("Onayla",(x,y)->{
         List<PieceInventory> selectedItems=new ArrayList<>();for(NormalStockChoice ch:accepted)selectedItems.add(ch.item);
         try{workshop.consumeItems(selectedItems,ok->{if(ok)renderPhotoOptimization(applyNormalStock(profiles,accepted,kerf),kerf,source+" · Ortak stok kullanıldı",back,null,folderName);else reviewNormalStock(profiles,kerf,source,back,folderName);});}catch(RuntimeException e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();}
       }).show();
    }).show());
   button("Yeni boydan kes · stok kullanma",()->renderPhotoOptimization(profiles,kerf,source,back,null,folderName));
  },error->{if(body==target){note(error);button("Stok kullanmadan devam et",()->renderPhotoOptimization(profiles,kerf,source,back,null,folderName));button("Tekrar dene",()->reviewNormalStock(profiles,kerf,source,back,folderName));}});
 }
 private static Collection<ProfileCutPlan> applyNormalStock(Collection<ProfileCutPlan> plans,List<NormalStockChoice> choices,int kerf){
  List<ProfileCutPlan> result=new ArrayList<>();
  for(ProfileCutPlan p:plans){
   ProfileCutPlan fresh=new ProfileCutPlan(p.code,p.name,p.stock,p.icon);fresh.archiveDocs=p.archiveDocs;fresh.stockBrand=p.stockBrand;fresh.stockSystem=p.stockSystem;fresh.stockName=p.stockName;fresh.stockColor=p.stockColor;fresh.kerfOverride=p.kerfOverride;
   Map<Integer,PieceInventory> used=new HashMap<>();
   for(NormalStockChoice ch:choices)if(ch.plan==p)used.put(ch.index,ch.item);
   if(used.isEmpty()){result.add(p);continue;}
   for(int i=0;i<p.pieces.size();i++){
    int cut=p.pieces.get(i);PieceInventory item=used.get(i);
    if(item==null){fresh.pieces.add(cut);if(p.details.size()==p.pieces.size())fresh.details.add(p.details.get(i));continue;}
    ProfileCutPlan reused=new ProfileCutPlan(p.code,p.name+" · ELDEKİ "+item.number+" · Raf "+item.rack,item.length,p.icon);
    reused.archiveDocs=p.archiveDocs;reused.stockBrand=item.brand;reused.stockSystem=item.system;reused.stockName=item.name;reused.stockColor=item.color;reused.kerfOverride=item.length==cut?0:kerf;
    reused.pieces.add(cut);if(p.details.size()==p.pieces.size())reused.details.add(p.details.get(i));
    CutPacking.Bar bar=new CutPacking.Bar(item.length);bar.pieces.add(cut);bar.used=cut+reused.kerfOverride;reused.fixedBars=Collections.singletonList(bar);result.add(reused);
   }
   if(!fresh.pieces.isEmpty())result.add(fresh);
  }return result;
 }
 private void renderPhotoOptimization(Collection<ProfileCutPlan> profiles, int kerf, String source, Runnable back,OperationHistory savedEntry) {renderPhotoOptimization(profiles,kerf,source,back,savedEntry,"");}
 private void renderPhotoOptimization(Collection<ProfileCutPlan> profiles, int kerf, String source, Runnable back,OperationHistory savedEntry,String folderName) {
  page("Kesim optimizasyonu hazırlanıyor");
  compactCutReview = true;
  pageBack = back == null ? this::showDetected : back;
  LinearLayout target = body;
  note("Kesim planı hesaplanıyor. Lütfen bekleyin…");
  android.widget.ProgressBar progress = new android.widget.ProgressBar(this);
  body.addView(progress, new LinearLayout.LayoutParams(-1, dp(44)));
  new Thread(() -> {
   Map<ProfileCutPlan, List<CutPacking.Bar>> packed = new LinkedHashMap<>();
   try {
    for (ProfileCutPlan plan : profiles) packed.put(plan, plan.pack(kerf));
    runOnUiThread(() -> {
     if (isFinishing() || isDestroyed() || body != target) return;
     OperationHistory targetEntry=savedEntry;
     if(targetEntry==null&&!folderName.isEmpty()){targetEntry=saveOptimizationHistory(profiles,kerf,source,false,packed);renameSavedOperation(targetEntry,folderName);}
     renderPackedPhotoOptimization(profiles, kerf, source, back, packed, 0, targetEntry);
    });
   } catch (RuntimeException error) {
    runOnUiThread(() -> {
     if (isFinishing() || isDestroyed() || body != target) return;
     note("Kesim planı hazırlanamadı: " + error.getMessage());
     button("Geri dön", back == null ? this::showDetected : back);
    });
   }
  }, "cut-optimization").start();
 }

 private void renderPackedPhotoOptimization(Collection<ProfileCutPlan> profiles, int kerf, String source, Runnable back,
   Map<ProfileCutPlan, List<CutPacking.Bar>> packed, int resultPage, OperationHistory savedEntry) {
  page(source.startsWith(PaintCutPlan.TITLE) ? "Boyaya hazırlık · Optimizasyon sonucu" : back == null && photoReview == albertReview ? "Albert Genau · Kesim optimizasyonu" : "Kesim optimizasyon sonucu");
  compactCutReview = true;
  LinearLayout cards = new LinearLayout(this);
  cards.setOrientation(LinearLayout.VERTICAL);
  final OperationHistory entry=savedEntry==null?saveOptimizationHistory(profiles,kerf,source,back==null && photoReview==albertReview,packed):savedEntry;
  CutProgress tracker=new CutProgress();
  Map<CutPacking.Bar,List<CutProgress.Row>> tracked=new IdentityHashMap<>();
  Map<CutPacking.Bar,List<CutProgress.Segment>> trackedSegments=new IdentityHashMap<>();
  int profileIndex=0;
  for(ProfileCutPlan plan:profiles){
   Map<CutPacking.Bar,List<TemaCutBatch.Piece>> details=plan.detailsFor(packed.get(plan));
   for(CutPacking.Bar bar:packed.get(plan)){
    Map<List<String>,Integer> grouped=new LinkedHashMap<>();
    List<List<String>> keys=new ArrayList<>();
    for(TemaCutBatch.Piece piece:details.get(bar)){
     List<String> key=Arrays.asList(String.valueOf(profileIndex),String.valueOf(piece.length),piece.position,piece.ends);
     keys.add(key);grouped.put(key,grouped.getOrDefault(key,0)+1);
    }
    List<CutProgress.Row> rows=new ArrayList<>();
    for(Map.Entry<List<String>,Integer> item:grouped.entrySet())rows.add(tracker.add(item.getValue(),item.getKey()));
    tracked.put(bar,rows);trackedSegments.put(bar,CutProgress.segments(rows,keys));
   }
   profileIndex++;
  }
  String account=historyAccount();
  android.content.SharedPreferences tracking=getSharedPreferences("cut_progress_"+java.util.UUID.nameUUIDFromBytes((account==null?"local":account).getBytes(java.nio.charset.StandardCharsets.UTF_8)),MODE_PRIVATE);
  tracker.restore(tracking.getString(entry.id,""));
  StockRemnants remnants=new StockRemnants(this,account,entry.id);
  List<Runnable> updates=new ArrayList<>();
  Runnable refresh=()->{for(Runnable update:updates)update.run();};
  java.util.function.BiConsumer<CutProgress.Row,Runnable> updateMark=(row,mutation)->{
   int before=tracker.done(),previous=row.done;String old=tracker.state();mutation.run();
   if(!tracking.edit().putString(entry.id,tracker.state()).commit()){
    tracker.restore(old);Toast.makeText(this,"Kesim durumu kaydedilemedi.",Toast.LENGTH_LONG).show();
   }else archiveCutChanges(entry,profiles,tracker,Collections.singletonMap(row,previous),before,source);
   refresh.run();
  };
  java.util.function.BiConsumer<CutProgress.Row,Integer> change=(row,count)->updateMark.accept(row,()->tracker.change(row,count));
  int allBars = 0, allPieces = 0;
  int firstBar = resultPage * 16, endBar = firstBar + 16;
  long remaining = 0, net = 0, actualSaw=0;
  int commonLength = profiles.iterator().next().stock;
  for (ProfileCutPlan plan : profiles) {
   if (commonLength != plan.stock) commonLength = 0;
   List<CutPacking.Bar> bars = packed.get(plan);
   LinearLayout group = null;
   if (allBars + bars.size() > firstBar && allBars < endBar) {
    group = planCard(cards, 0xff172b44, 0xff254662, 0xff597d9b);
    profileHeading(group, ProfileScanDetails.title(plan.code, plan.name), null);
    addProfilePreview(group, plan.icon);
    planLabel(group, bars.size() + " boy × " + ShopDimensions.mm(plan.stock) + " mm  ·  " + plan.pieces.size() + " parça", 14, 0xffd2e8f4);
    TextView minimumLabel=planLabel(group,"",14,0xff85e6b8);
    updates.add(()->minimumLabel.setText("Etiket için minimum kalan: "+ShopDimensions.mm(remnants.minimum(plan))+" mm"));
    button(group,"Bu profilin minimum kalan boyunu ayarla",()->remnants.settings(plan,()->renderPackedPhotoOptimization(profiles,kerf,source,back,packed,resultPage,entry)));
   }
   allPieces += plan.pieces.size();
   Map<CutPacking.Bar, List<TemaCutBatch.Piece>> details = group == null ? Collections.emptyMap() : plan.detailsFor(bars);
   for (int i = 0; i < bars.size(); i++) {
    CutPacking.Bar bar = bars.get(i);
    int waste = plan.stock - bar.used;
    remaining += waste;
    int barKerf=plan.effectiveKerf(kerf);
    long saw=(long)barKerf*bar.pieces.size();actualSaw+=saw;
    net += bar.used - saw;
    if (group != null && allBars >= firstBar && allBars < endBar) {
     StockBar graphic=new StockBar(bar.pieces,plan.stock,barKerf,ShopDimensions.PER_MM);
     List<CutProgress.Segment> segments=trackedSegments.get(bar);
     graphic.track(segments);
     LinearLayout card=planBar(group,i+1,bar.pieces,plan.stock,barKerf,waste,false,ShopDimensions.PER_MM,details.get(bar),graphic);
     List<CutProgress.Row> barRows=tracked.get(bar);
     final String remnantKey=entry.id+":"+allBars;
     TextView barStatus=planLabel(card,"",16,0xffdff5ff);
     Runnable offerRemnant=()->{boolean completed=true;for(CutProgress.Row row:barRows)if(row.done!=row.total)completed=false;if(completed&&waste>0&&remnants.label(remnantKey).isEmpty())remnants.offer(plan,remnantKey,bar.stock,waste,refresh,()->{for(CutProgress.Row row:barRows)if(row.done!=row.total)return false;return true;});};
     graphic.onSegmentTap(index->{
      if(!remnants.label(remnantKey).isEmpty())return;
      CutProgress.Segment segment=segments.get(index);
      boolean completing=!segment.marked();
      updateMark.accept(segment.row,()->tracker.toggle(segment));
      if(completing)offerRemnant.run();
     });
     java.util.function.Consumer<Boolean> setBar=reset->{
      if(!remnants.label(remnantKey).isEmpty())return;
      int before=tracker.done();Map<CutProgress.Row,Integer> previous=new LinkedHashMap<>();for(CutProgress.Row row:barRows)previous.put(row,row.done);
      String old=tracker.state();for(CutProgress.Row row:barRows)tracker.change(row,reset?0:row.total);
      if(!tracking.edit().putString(entry.id,tracker.state()).commit()){tracker.restore(old);Toast.makeText(this,"Kesim durumu kaydedilemedi.",Toast.LENGTH_LONG).show();}
      else archiveCutChanges(entry,profiles,tracker,previous,before,source);
      refresh.run();if(!reset)offerRemnant.run();
     };
     Button all=button(card,"Çubuğun tamamını kesildi işaretle",()->{
      boolean completed=true;for(CutProgress.Row row:barRows)if(row.done!=row.total)completed=false;
      if(completed)new AlertDialog.Builder(this).setTitle("Tüm işaretler geri alınsın mı?").setMessage("Yalnızca bu çubuktaki kesim işaretleri kaldırılır.").setNegativeButton("Vazgeç",null).setPositiveButton("Geri al",(dialog,which)->setBar.accept(true)).show();
      else setBar.accept(false);
     });
     TextView leftover=planLabel(card,"",15,0xff85e6b8);
     Button register=button(card,"Gerçek kalan boyu kontrol et",()->remnants.confirm(plan,remnantKey,bar.stock,waste,refresh));
     updates.add(()->{int done=0,total=0;for(CutProgress.Row row:barRows){done+=row.done;total+=row.total;}String number=remnants.label(remnantKey);boolean locked=!number.isEmpty();graphic.invalidate();graphic.setEnabled(!locked);barStatus.setText((done==total?"KESİM TAMAMLANDI":"KESİM TAKİBİ")+" · "+done+"/"+total+" · Kalan "+(total-done));barStatus.setTextColor(done==total?0xffff8c9d:0xffdff5ff);all.setText(locked?"✓ Çubuk tamamlandı · Stok kaydedildi":done==total?"Tüm kesim işaretlerini geri al":"Çubuğun tamamını kesildi işaretle");all.setEnabled(!locked);leftover.setText(locked?"Artan parça: "+number+" · numarayı üzerine yazın":waste>0?"Planlanan kalan: "+ShopDimensions.mm(waste)+" mm · "+(RemnantRules.eligible(waste,remnants.minimum(plan))?"Etiket uygun":"Sınır altında · Etiket yok"):"Artan parça yok");register.setVisibility(waste>0&&!locked&&done==total?View.VISIBLE:View.GONE);register.setText(RemnantRules.eligible(waste,remnants.minimum(plan))?"Kalan parçaya numara ver":"Gerçek kalan boyu kontrol et");});
     for(CutProgress.Row row:barRows){
      String label=ShopDimensions.mm(Integer.parseInt(row.identity.get(1)))+" mm · "+row.identity.get(2)+(row.identity.get(3).isEmpty()?"":" · "+row.identity.get(3));
      TextView cutLabel=planLabel(card,label,13,0xffdff5ff);
      updates.add(()->{cutLabel.setText((row.done==row.total?"✓ KESİLDİ · ":"")+label);cutLabel.setTextColor(row.done==row.total?0xffff8c9d:0xffdff5ff);cutLabel.setPaintFlags(row.done==row.total?cutLabel.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG:cutLabel.getPaintFlags()&~Paint.STRIKE_THRU_TEXT_FLAG);});
      if(row.total==1){
       Button done=button(card,"Kesildi olarak işaretle",()->{boolean complete=row.done==0;change.accept(row,complete?1:0);if(complete)offerRemnant.run();});
       updates.add(()->{done.setText(row.done==1?"✓ Kesildi · Geri al":"Kesildi olarak işaretle");done.setTextColor(row.done==1?0xffff8c9d:Color.WHITE);done.setEnabled(remnants.label(remnantKey).isEmpty());});
      }else{
       TextView status=planLabel(card,"",14,0xff6af5c0);
       LinearLayout controls=compactCutPair(card);
       Button minus=new Button(this),plus=new Button(this);
       for(Button b:new Button[]{minus,plus}){WorkshopActions.style(this,b,WorkshopActions.Tone.NAVIGATION);controls.addView(b,new LinearLayout.LayoutParams(0,dp(52),1f));}
       minus.setText("−1 geri al");plus.setText("+1 kesildi");
       minus.setOnClickListener(v->change.accept(row,row.done-1));plus.setOnClickListener(v->{change.accept(row,row.done+1);offerRemnant.run();});
       updates.add(()->{status.setText((row.done==row.total?"✓ KESİLDİ":row.done==0?"Bekliyor":"Kısmen kesildi")+" · "+row.done+"/"+row.total+" adet");status.setTextColor(row.done==row.total?0xffff8c9d:0xff6af5c0);minus.setEnabled(row.done>0&&remnants.label(remnantKey).isEmpty());plus.setEnabled(row.done<row.total&&remnants.label(remnantKey).isEmpty());});
      }
     }
    }
    allBars++;
   }
  }
  boolean fromDrawing = back == null && photoReview.optimizationDrawing != null;
  if (back != null) pageBack = back;
  else if (fromDrawing || photoReview.optimizationOnly) pageBack = this::showDetected;
  note(source);
  note("Yeşil: kesilecek parça · Kırmızı: kalan fire · Sarı: testere payı");
  if (source.startsWith(PaintCutPlan.TITLE)) note("Net imalat: " + formatMm(net-(long)allPieces*PaintCutPlan.ALLOWANCE,ShopDimensions.PER_MM) + " mm · Toplam boyama payı: " + formatMm((long)allPieces*PaintCutPlan.ALLOWANCE,ShopDimensions.PER_MM) + " mm. Kesim çubukları boyama payı dahil ölçüdür.");
  planSummary(commonLength, kerf, allBars, allPieces, net, remaining, ShopDimensions.PER_MM,actualSaw);
  TextView trackingSummary=planLabel(body,"",19,0xff85e6b8);
  updates.add(()->trackingSummary.setText((tracker.done()==tracker.total()?"Kesim tamamlandı":"Kesim takibi")+" · "+tracker.done()+"/"+tracker.total()+" adet · Kalan "+(tracker.total()-tracker.done())));
  refresh.run();
  note("Kesim çubuğundaki bir parçaya dokunarak kesildi işaretleyin veya geri alın. Dar parçalar için aşağıdaki adet düğmelerini kullanın. Kırmızı çizik ve KESİLDİ ibaresi yalnızca işaretlenen parçaya aittir. Artan parça, ölçü doğrulanınca numaralandırılır. İşaretler Geçmiş’teki plana bağlı saklanır.");
  button("Firma · Profil bazlı kalan parça sınırları",()->remnants.settings(()->renderPackedPhotoOptimization(profiles,kerf,source,back,packed,resultPage,entry)));
  if (back == null) {
   EditText folder = input("Klasör adı (isteğe bağlı)", entry.folder);
   folder.setSingleLine(true);
   button("Klasör adını kaydet", () -> {
    renameSavedOperation(entry, folder.getText().toString());
    Toast.makeText(this, "Klasör adı kaydedildi.", Toast.LENGTH_SHORT).show();
   });
  }
  button("Toplu optimizasyon PDF’sini indir", () -> exportPhotoOptimization(source, packed, kerf));
  if (allBars > 16) {
   note("Stok çubukları " + (firstBar + 1) + "–" + Math.min(endBar, allBars) + " / " + allBars);
   if (resultPage > 0) button("← Önceki stok çubukları", () -> renderPackedPhotoOptimization(profiles, kerf, source, back, packed, resultPage - 1, entry));
   if (endBar < allBars) button("Sonraki stok çubukları →", () -> renderPackedPhotoOptimization(profiles, kerf, source, back, packed, resultPage + 1, entry));
  }
  body.addView(cards);
  if (back == null) {
   button(fromDrawing || photoReview.optimizationOnly ? "Kesimleri ve stok boylarını düzenle" : "Fotoğrafları ve stok boylarını düzenle", this::showDetected);
  } else {
   button("Klasöre dön", back);
  }
  button("Ana menü", this::home);
  if(account!=null){LinearLayout target=body;companyStock.load(account,session->{if(body==target)refresh.run();},error->{});}
 }

 private void archiveCutChanges(OperationHistory entry,Collection<ProfileCutPlan> profiles,CutProgress tracker,Map<CutProgress.Row,Integer> previous,int before,String source){
  try{companyArchive.record(CompanyArchiveRecords.events(entry,profiles,tracker,previous,before,source));}catch(Exception e){Toast.makeText(this,"Firma arşiv kaydı hazırlanamadı.",Toast.LENGTH_LONG).show();}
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
     .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, source.startsWith(PaintCutPlan.TITLE) ? "OptiProfil - Boyaya Hazırlık.pdf" : "OptiProfil - Toplu Kesim Optimizasyonu.pdf");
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

 android.graphics.drawable.Drawable rgbPanel(int start, int end, int edge) {
  if (compactCutReview) return gradient(start, end, edge);
  GradientDrawable frame = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
   new int[]{0xff7899a6, 0xff27424e, 0xff425c63, 0xff96785a});
  frame.setCornerRadius(dp(18));
  GradientDrawable surface = gradient(start, end, (edge & 0x00ffffff) | 0x66000000);
  InterfaceMotion.PanelLights lights = new InterfaceMotion.PanelLights(
   getResources().getDisplayMetrics().density, this::rgbRunning);
  android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
   new android.graphics.drawable.Drawable[]{frame, surface, lights});
  layers.setPaddingMode(android.graphics.drawable.LayerDrawable.PADDING_MODE_STACK);
  layers.setLayerInset(1, dp(1), dp(1), dp(1), dp(1));
  return layers;
 }

 private boolean rgbRunning() { return rgbRunning; }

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
  view.setAlpha(.14f);
  view.setTranslationY(dp(14));
  view.animate().alpha(1f).translationY(0f).setStartDelay(delay)
   .setDuration(430).setInterpolator(InterfaceMotion.ARRIVE).start();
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
   if (InterfaceMotion.enabled(this)) trace.lightUp();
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
  planSummary(length,kerf,bars,count,net,remaining,unitsPerMm,(long)kerf*count);
 }

 void planSummary(int length,int kerf,int bars,int count,long net,long remaining,int unitsPerMm,long sawUsed){
  LinearLayout card = planCard(body, 0xff10233e, 0xff17485a, 0xff46dfdb);
  planLabel(card, bars + " stok profili  ·  " + count + " parça", 23, Color.WHITE)
   .setTypeface(null, Typeface.BOLD);
  String stockLabel = length > 0 ? "Stok " + formatMm(length, unitsPerMm) + " mm" : "Karma stok boyları";
  planLabel(card, stockLabel + "  ·  Testere payı " + formatMm(kerf, unitsPerMm) + " mm/kesim"+(sawUsed!=(long)kerf*count?" (hazır parçada 0)":""), 14, 0xffd2e8f4);
  planLabel(card, "Kesim " + formatMm(net, unitsPerMm) + " mm", 16, 0xff6af5c0);
  planLabel(card, "Kalan " + formatMm(remaining, unitsPerMm) + " mm", 16, 0xffff8c9d);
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

 LinearLayout planBar(LinearLayout parent, int number, List<Integer> cuts, int length, int kerf,
              int remaining, boolean animated, int unitsPerMm, List<TemaCutBatch.Piece> positions) {
  return planBar(parent,number,cuts,length,kerf,remaining,animated,unitsPerMm,positions,new StockBar(cuts,length,kerf,unitsPerMm));
 }
 private LinearLayout planBar(LinearLayout parent,int number,List<Integer> cuts,int length,int kerf,int remaining,boolean animated,int unitsPerMm,List<TemaCutBatch.Piece> positions,StockBar bar){
  LinearLayout card = planCard(parent, 0xff121c33, 0xff203453, 0xff557b9b);
  planLabel(card, "Stok profil " + number + "  ·  " + formatMm(length, unitsPerMm) + " mm", 17, Color.WHITE)
   .setTypeface(null, Typeface.BOLD);
  LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(bar.tracked==null?33:52));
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
  planLabel(card, (kerf==0?"Hazır parça (mm)  ":"Kesilecek (mm)  ") + sizes, 14, 0xff6af5c0);
  planLabel(card, "Kalan  " + formatMm(remaining, unitsPerMm) + " mm", 15, 0xffff8c9d);
  if (animated) {
   reveal(card, Math.min(160, number * 35));
   bar.animateFill();
  }
  return card;
 }

 static String formatMm(long value, int unitsPerMm) {
  if (unitsPerMm == 1) return Long.toString(value);
  return java.math.BigDecimal.valueOf(value, 1).stripTrailingZeros().toPlainString().replace('.', ',');
 }

 final class StockBar extends android.view.View {
  private final List<Integer> cuts;
  private final int length;
  private final int kerf, unitsPerMm;
  private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
  private final android.graphics.RectF bounds = new android.graphics.RectF();
  private final android.graphics.Path outline = new android.graphics.Path();
  private android.graphics.LinearGradient bevel;
  private float fill = 1f;
  private ValueAnimator animator;
  private List<CutProgress.Segment> tracked;
  private java.util.function.IntConsumer segmentTap;
  private int pressedSegment=-1;
  private float touchX,touchY;

  StockBar(List<Integer> cuts, int length, int kerf, int unitsPerMm) {
   super(MainActivity.this);
   this.cuts = cuts;
   this.length = length;
   this.kerf = kerf;
   this.unitsPerMm=unitsPerMm;
   setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }

  void track(List<CutProgress.Segment> segments){if(segments.size()!=cuts.size())throw new IllegalArgumentException("Cut tracking mismatch");tracked=segments;}
  void onSegmentTap(java.util.function.IntConsumer listener){segmentTap=listener;}
  private int segmentAt(float x){
   if(x<0||x>=getWidth()||getWidth()==0)return -1;float scale=getWidth()/(float)length;long offset=0;
   for(int i=0;i<cuts.size();i++){int cut=cuts.get(i);if(x>=offset*scale&&x<(offset+cut)*scale)return cut*scale>=dp(24)?i:-1;offset+=cut+kerf;}return -1;
  }
  @Override public boolean onTouchEvent(android.view.MotionEvent event){
   if(tracked==null||segmentTap==null||!isEnabled())return false;
   switch(event.getActionMasked()){
    case android.view.MotionEvent.ACTION_DOWN:
     pressedSegment=segmentAt(event.getX());touchX=event.getX();touchY=event.getY();return pressedSegment>=0;
    case android.view.MotionEvent.ACTION_MOVE:
     int slop=android.view.ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
     if(Math.abs(event.getX()-touchX)>slop||Math.abs(event.getY()-touchY)>slop)pressedSegment=-1;return true;
    case android.view.MotionEvent.ACTION_UP:
     int index=pressedSegment;pressedSegment=-1;
     if(index>=0&&index==segmentAt(event.getX())){performClick();segmentTap.accept(index);}return true;
    case android.view.MotionEvent.ACTION_CANCEL:pressedSegment=-1;return true;
   }return false;
  }
  @Override public boolean performClick(){super.performClick();return true;}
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
   offset=0;
   paint.setColor(0xff082d25);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextAlign(android.graphics.Paint.Align.CENTER);
   for(int i=0;i<cuts.size();i++){
    int cut=cuts.get(i);float left=offset*scale,right=(offset+cut)*scale,width=right-left,center=(left+right)/2f;
    boolean done=tracked!=null&&tracked.get(i).marked();
    canvas.save();canvas.clipRect(left,0,right,getHeight());
    if(done){
     paint.setColor(0x981e293b);canvas.drawRect(left,0,right,getHeight(),paint);
     // A dark backing keeps the red slash visible even on bright green.
     paint.setStrokeWidth(dp(5));paint.setColor(0xff30101c);canvas.drawLine(left+dp(2),getHeight()-dp(3),right-dp(2),dp(3),paint);
     paint.setStrokeWidth(dp(3));paint.setColor(0xffff3551);canvas.drawLine(left+dp(2),getHeight()-dp(3),right-dp(2),dp(3),paint);
    }
    String label=formatMm(cut,unitsPerMm)+" mm";paint.setColor(done?Color.WHITE:0xff082d25);paint.setTextSize(dp(13));
    if(paint.measureText(label)>width-dp(4))paint.setTextSize(dp(10));
    if(paint.measureText(label)>width-dp(4))label=formatMm(cut,unitsPerMm);
    float y=done?getHeight()*.32f:getHeight()/2f;
    if(paint.measureText(label)<=width-dp(4))canvas.drawText(label,center,y-(paint.ascent()+paint.descent())/2f,paint);
    if(done){
     String mark="KESİLDİ";paint.setTextSize(dp(11));if(paint.measureText(mark)>width-dp(4))paint.setTextSize(dp(9));
     if(paint.measureText(mark)>width-dp(4))mark="✓";
     paint.setColor(0xffffa5b0);if(paint.measureText(mark)<=width-dp(2))canvas.drawText(mark,center,getHeight()*.73f-(paint.ascent()+paint.descent())/2f,paint);
    }
    canvas.restore();offset+=cut+kerf;
   }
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

 private int optimizationStockPreset(){
  return StockPresets.normalize(getPreferences(MODE_PRIVATE).getInt("optimization_stock_preset",DEFAULT_PROFILE_STOCK));
 }
 private void storeOptimizationStockPreset(int mm){
  getPreferences(MODE_PRIVATE).edit().putInt("optimization_stock_preset",mm).apply();
 }

 void opt() {
  page("Profil kesim optimizasyonu");
  button("Fotoğrafla tara", () -> showPhotoActions(generalReview, this::opt));
  EditText profileName = input("PROFİL İSMİ", "");
  profileName.setSingleLine(true);
  note("Firma stoğundan parça önermek için marka, sistem, kod ve renk bilgilerini doldurun veya profili geçmişten seçin. Boş bırakılırsa normal yeni boy hesabı yapılır.");
  EditText stockBrand=input("Marka (stok kontrolü için)",""),stockSystem=input("Sistem (eşikli / eşiksiz)",""),stockCode=input("Profil kodu",""),stockColor=input("Renk","");
  button("Katalog / geçmiş / firma stoğundan profil seç",()->PaintProfileHistory.chooseStock(this,stockBrand,stockSystem,stockCode,profileName,null));
  note("Her satıra ölçü × adet girin. Stok boylarını noktalı virgülle ayırabilirsiniz. Testere payı her kesimde stok boyundan düşülür.");
  EditText stock = input("HAM PROFİL BOYU (mm)", String.valueOf(optimizationStockPreset()));
  LinearLayout presetRow=new LinearLayout(this);presetRow.setOrientation(LinearLayout.HORIZONTAL);body.addView(presetRow);
  for(int mm:new int[]{6000,7000}){
   Button choose=button(presetRow,mm+" mm",()->{stock.setText(String.valueOf(mm));storeOptimizationStockPreset(mm);});
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(54),1);p.setMargins(dp(3),dp(4),dp(3),dp(4));choose.setLayoutParams(p);
  }
  EditText kerf = input("TESTERE PAYI (mm / kesim)", String.valueOf(DEFAULT_KERF));
  kerf.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  EditText cuts = new EditText(this);
  EditText folder = input("Klasör adı (isteğe bağlı)", historyRestore == null ? "" : historyRestore.getString("f4", ""));
  folder.setSingleLine(true);
  restoreFields(profileName, stock, kerf, cuts, folder);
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
    if(stocks.size()==1&&stocks.get(0)>0&&stocks.get(0)%ShopDimensions.PER_MM==0)storeOptimizationStockPreset(stocks.get(0)/ShopDimensions.PER_MM);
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
    String folderName = folder.getText().toString().trim();
    if (folderName.isEmpty()) folderName = profileName.getText().toString();
    String name=profileName.getText().toString().trim();
    String code=stockCode.getText().toString().trim(),brand=stockBrand.getText().toString().trim(),system=stockSystem.getText().toString().trim(),color=stockColor.getText().toString().trim();
    boolean checkStock=!ProfileIdentity.unknown(code)&&!brand.isEmpty()&&!system.isEmpty()&&!color.isEmpty()&&historyAccount()!=null;
    Map<Integer,ProfileCutPlan> byStock=new LinkedHashMap<>();
    for(CutPacking.Bar bar:bars){
     ProfileCutPlan plan=byStock.computeIfAbsent(bar.stock,length->{ProfileCutPlan p=new ProfileCutPlan(code.isEmpty()?name:code,name.isEmpty()?"Profil":name,length,null);p.stockBrand=brand;p.stockSystem=system;p.stockColor=color;p.stockName=name;p.fixedBars=new ArrayList<>();return p;});
     plan.fixedBars.add(bar);plan.pieces.addAll(bar.pieces);
    }
    List<ProfileCutPlan> plans=new ArrayList<>(byStock.values());
    if(checkStock){reviewNormalStock(plans,saw,"Manuel kesim optimizasyonu",this::opt,folderName);return;}
    Map<ProfileCutPlan,List<CutPacking.Bar>> packed=new LinkedHashMap<>();for(ProfileCutPlan plan:plans)packed.put(plan,plan.fixedBars);
    OperationHistory saved=saveOptimizationHistory(plans,saw,"Manuel kesim optimizasyonu",false,packed);
    if(!folderName.isEmpty())renameSavedOperation(saved,folderName);
    renderPackedPhotoOptimization(plans,saw,"Manuel kesim optimizasyonu",this::opt,packed,0,saved);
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

 void glass() {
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
  if(historyRestore!=null){int count=historyRestore.getInt("count",1);while(rows.size()<count)addGlassRow(cards,rows,clearResults);for(int i=0;i<rows.size();i++){GlassRow r=rows.get(i);r.width.setText(historyRestore.getString("w"+i,""));r.height.setText(historyRestore.getString("h"+i,""));r.quantity.setText(historyRestore.getString("q"+i,"1"));}historyRestore=null;}
  button("Cam ekle", () -> {
   clearResults.run();
   addGlassRow(cards, rows, clearResults);
  });
  button("Toplam m² hesapla", () -> {calculateGlass(rows,total);if(total.getVisibility()==View.VISIBLE){android.os.Bundle b=new android.os.Bundle();b.putInt("count",rows.size());for(int i=0;i<rows.size();i++){GlassRow r=rows.get(i);b.putString("w"+i,r.width.getText().toString());b.putString("h"+i,r.height.getText().toString());b.putString("q"+i,r.quantity.getText().toString());}saveHistory("Cam m²",b);}});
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

 void panels(){
  page("Kanat bölme hesabı");
  note("Net açıklığı seçilen kanat adedine böler. Profil ve montaj paylarını toplam düşüm alanına girin.");
  EditText w=input("AÇIKLIK ENİ (mm)","");
  EditText n=input("KANAT ADEDİ","");
  EditText ded=input("TOPLAM DÜŞÜM (mm)","0");
  int decimal = android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL;
  w.setInputType(decimal);
  ded.setInputType(decimal);
  n.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  restoreFields(w,n,ded);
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
    saveFields("Kanat bölme", "", w, n, ded);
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
