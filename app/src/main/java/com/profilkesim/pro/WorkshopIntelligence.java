package com.profilkesim.pro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.speech.RecognizerIntent;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import java.io.ByteArrayOutputStream;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

final class WorkshopIntelligence {
 static final int SPEECH = 150;
 private static final Locale TR = Locale.forLanguageTag("tr-TR");
 private static final String[] SIDES = {"Sol cephe", "Ön cephe / dış en", "Sağ cephe"};
 private static final String[] FINISH_NAMES = {"Naturel alüminyum", "Antrasit gri", "Simli antrasit gri"};
 private static final int[] FINISH_RGB = {0xffbdc5ca, 0xff464b50, 0xff6c7078};
 private static final String[] QUERY_WORDS = {"olan","yaptigimiz","benzer","bul","goster","mi","bir","ve","ile","isinin","isi","balkonu","gecen","sene","kisin","kis","derece"};
 private final MainActivity app;
 private final ProductionBoard board;
 private final SharedPreferences prefs;

 WorkshopIntelligence(MainActivity app, ProductionBoard board, SharedPreferences prefs) {
  this.app=app; this.board=board; this.prefs=prefs;
 }

 private static String searchText(String value) {
  return Normalizer.normalize(value.toLowerCase(TR).replace('ı','i'), Normalizer.Form.NFD)
   .replaceAll("\\p{M}+", "").replaceAll("[^a-z0-9]+", " ").trim();
 }

 private static boolean matches(String haystack, String query) {
  String text = searchText(haystack);
  for (String word : searchText(query).split(" ")) {
   if (word.isEmpty() || Arrays.asList(QUERY_WORDS).contains(word)) continue;
   if (word.startsWith("kose")) word = "kose";
   if (word.length()==1 && !Arrays.asList(text.split(" ")).contains(word)) return false;
   if (word.length()>1 && !text.contains(word)) return false;
  }
  return true;
 }

 void memory(String query, Runnable back) {
  app.page("Atölye Hafızası");
  app.pageBack = back;
  EditText find = app.input("İş, sistem, renk, açı veya montaj notu", query);
  find.setSingleLine(true);
  app.button("Ara", () -> memory(value(find), back));
  app.button("ChatGPT için iş fişi oluştur", this::chooseChatJobs);
  app.note("Pozlara eklediğiniz saha notları, renkler ve etiketler de aranır.");
  JSONObject jobs = board.object(ProductionBoard.JOBS);
  int count = 0;
  for (String id : keys(jobs)) {
   JSONObject job = jobs.optJSONObject(id);
   if (job == null || !matches(jobSearch(job), query) || !matchesSeason(job, query)) continue;
   app.button(job.optString("name"), () -> jobMemory(id, () -> memory(query, back)));
   if (++count == 100) { app.note("İlk 100 eşleşme gösteriliyor. Aramayı daraltabilirsiniz."); break; }
  }
  if (count == 0) app.note("Eşleşen kayıt yok. İş panosundan fotoğraf ve poz ekleyin.");
 }

 private static boolean matchesSeason(JSONObject job, String query) {
  if (!searchText(query).contains("gecen kis")) return true;
  java.util.Calendar cutoff = java.util.Calendar.getInstance();
  int month = cutoff.get(java.util.Calendar.MONTH), year = cutoff.get(java.util.Calendar.YEAR);
  int fromYear = year - (month <= java.util.Calendar.FEBRUARY ? 2 : 1);
  cutoff.clear();
  cutoff.set(fromYear, java.util.Calendar.DECEMBER, 1);
  long start = cutoff.getTimeInMillis();
  cutoff.set(fromYear + 1, java.util.Calendar.MARCH, 1);
  String due = job.optString("due");
  long date = job.optLong("created");
  if (!due.isEmpty()) {
   try { date = new java.text.SimpleDateFormat("yyyy-MM-dd", TR).parse(due).getTime(); }
   catch (java.text.ParseException ignored) { }
  }
  return date >= start && date < cutoff.getTimeInMillis();
 }

 private void chooseChatJobs() {
  JSONObject jobs = board.object(ProductionBoard.JOBS);
  List<String> ids = keys(jobs), titles = new ArrayList<>();
  if (ids.isEmpty()) { app.pdfMessage("Dışa aktarılacak iş yok."); return; }
  for (String id : ids) titles.add(jobs.optJSONObject(id).optString("name"));
  boolean[] checked = new boolean[ids.size()];
  new AlertDialog.Builder(app).setTitle("ChatGPT iş fişine eklenecek işler")
   .setMultiChoiceItems(titles.toArray(new String[0]), checked, (d,i,selected) -> checked[i]=selected)
   .setNegativeButton("Vazgeç", null).setPositiveButton("Dosyayı hazırla", (d,which) -> {
    List<String> chosen = new ArrayList<>();
    for (int i=0;i<checked.length;i++) if (checked[i]) chosen.add(ids.get(i));
    if (chosen.isEmpty()) app.pdfMessage("En az bir iş seçin.");
    else exportChatJobs(chosen);
   }).show();
 }

 private void exportChatJobs(List<String> ids) {
  try {
   JSONArray rows = new JSONArray();
   for (String id : ids) {
    JSONObject job = board.job(id), links = job.optJSONObject("positions");
    JSONArray positions = new JSONArray();
    for (String key : keys(links)) {
     JSONObject link = links.getJSONObject(key);
     JSONObject item = new JSONObject(link.toString());
     ProductionSheet sheet = board.latest(key);
     if (sheet != null) item.put("productionSheet", withFinish(sheet,link.optString("finish")).json());
     positions.put(item);
    }
    rows.put(new JSONObject().put("id",id).put("name",job.optString("name")).put("due",job.optString("due")).put("created",job.optLong("created"))
     .put("stage",job.optInt("stage")).put("speech",job.optString("speech")).put("positions",positions)
     .put("photos",ProductionBoard.array(job,"photos")));
   }
   byte[] payload = new JSONObject().put("schema","profilx-workshop-v1").put("dimensionUnit","0.1 mm")
    .put("jobs",rows).toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8);
   board.export("ProfilX-Atolye-Is-Fisi.json","application/json",payload);
  } catch (org.json.JSONException e) { app.pdfMessage("ChatGPT iş fişi oluşturulamadı."); }
 }

 private String jobSearch(JSONObject job) {
  StringBuilder text = new StringBuilder(job.optString("name")).append(' ').append(job.optString("due")).append(' ').append(job.optString("speech")).append(' ').append(job.optString("surveyShape"));
  JSONObject positions = job.optJSONObject("positions");
  for (String key : keys(positions)) {
   JSONObject item = positions.optJSONObject(key);
   if (item == null) continue;
   text.append(' ').append(item.optString("title")).append(' ').append(item.optString("place"))
    .append(' ').append(item.optString("missing")).append(' ').append(item.optString("memoryTags")).append(' ').append(item.optString("finish"));
   ProductionSheet sheet = board.latest(key);
   if (sheet != null) {
    text.append(' ').append(sheet.system).append(' ').append(ProductionSheet.dimensions(sheet.width,sheet.height));
    for (ProductionSheet.Part part : sheet.parts) text.append(' ').append(part.code).append(' ').append(part.finish).append(' ').append(part.angles);
   }
   JSONArray notes = ProductionBoard.array(item, "feedback");
   for (int i = 0; i < notes.length(); i++) text.append(' ').append(notes.optJSONObject(i).optString("note"));
  }
  JSONArray pictures = ProductionBoard.array(job, "photos");
  for (int i = 0; i < pictures.length(); i++) {
   JSONObject photo = pictures.optJSONObject(i);
   text.append(' ').append(photo.optString("speech"));
   JSONObject preference = photo.optJSONObject("customerPreference");
   if (preference != null) text.append(' ').append(preference.optString("finish"));
   JSONArray pins = ProductionBoard.array(photo, "pins");
   for (int j = 0; j < pins.length(); j++) text.append(' ').append(pins.optJSONObject(j).optString("note"));
  }
  return text.toString();
 }

 void jobMemory(String id) { jobMemory(id, () -> board.detail(id)); }

 private void jobMemory(String id, Runnable back) {
  JSONObject job = board.job(id);
  if (job == null) { back.run(); return; }
  app.page(job.optString("name") + " · Atölye Hafızası");
  app.pageBack = back;
  app.button("Bu işi ChatGPT için dışa aktar", () -> exportChatJobs(java.util.Collections.singletonList(id)));
  JSONObject links = job.optJSONObject("positions");
  for (String key : keys(links)) {
   JSONObject link = links.optJSONObject(key);
   if (link == null) continue;
   ProductionSheet sheet = board.latest(key);
   app.button(link.optString("title"), () -> rememberedPosition(id, key, () -> jobMemory(id, back)));
   if (sheet != null) app.note(sheet.system + " · " + ProductionSheet.dimensions(sheet.width, sheet.height));
  }
  JSONArray photos = ProductionBoard.array(job, "photos");
  for (int i = 0; i < photos.length(); i++) {
   JSONObject picture = photos.optJSONObject(i);
   if (picture == null) continue;
   photoTile(picture.optString("id"), () -> board.photo(id, picture));
   JSONObject preference = picture.optJSONObject("customerPreference");
   if (preference != null) app.note("Müşteri renk tercihi · " + preference.optString("finish"));
  }
  if (photos.length() == 0 && keys(links).isEmpty()) app.note("Bu işe henüz poz veya fotoğraf eklenmemiş.");
 }

 private void rememberedPosition(String id, String key, Runnable back) {
  JSONObject row = board.job(id).optJSONObject("positions").optJSONObject(key);
  ProductionSheet sheet = board.latest(key);
  app.page(row.optString("title") + " · Poz hafızası");
  app.pageBack = back;
  if (sheet != null) {
   app.note(sheet.system + " · " + ProductionSheet.dimensions(sheet.width, sheet.height));
   app.body.addView(board.wireframe(sheet), new LinearLayout.LayoutParams(-1, app.dp(155)));
   app.button("İmalat föyünü aç", () -> board.position(sheet, () -> rememberedPosition(id,key,back)));
  }
  app.button("Çizimi aç", () -> { if (!app.openProductionPosition(key)) app.pdfMessage("Çizim kaydı bulunamadı."); });
  app.button("Yeni işte çizim olarak kullan", () -> chooseCopyJob(key));
  app.button("Montaj notları ve fotoğrafları", () -> feedback(id,key));
  app.button("Benzer montajları ara", () -> related(id,key, () -> rememberedPosition(id,key,back)));
  EditText tags = app.input("Arama etiketleri (ör. antrasit L balkon sol köşe 45 derece)", row.optString("memoryTags"));
  EditText finish = app.input("Kesim birleştirme rengi (belirtilmemiş profillere)", row.optString("finish"));
  app.button("Etiket ve rengi kaydet", () -> {
   if (value(tags).length() > 400 || value(finish).length() > 80) { app.pdfMessage("Etiket veya renk çok uzun."); return; }
   JSONObject current = board.job(id);
   JSONObject link = current.optJSONObject("positions").optJSONObject(key);
   board.change(link, "memoryTags", value(tags)); board.change(link, "finish", value(finish));
   board.saveJob(id,current); app.pdfMessage("Poz hafızası güncellendi.");
  });
 }

 private void chooseCopyJob(String key) {
  JSONObject jobs = board.object(ProductionBoard.JOBS);
  List<String> ids = keys(jobs);
  List<String> labels = new ArrayList<>();
  labels.add("Yeni iş oluştur");
  for (String id : ids) labels.add(jobs.optJSONObject(id).optString("name"));
  new AlertDialog.Builder(app).setTitle("Çizimin ekleneceği iş").setItems(labels.toArray(new String[0]), (d,i) -> {
   if (i > 0) { duplicate(key,ids.get(i-1)); return; }
   EditText name = new EditText(app);
   name.setHint("Yeni iş adı");
   new AlertDialog.Builder(app).setTitle("Yeni iş").setView(name).setNegativeButton("Vazgeç",null)
    .setPositiveButton("Oluştur",(dialog,which) -> {
     String title = value(name);
     if (title.isEmpty() || title.length() > 90) { app.pdfMessage("1–90 karakter arası iş adı girin."); return; }
     String jobId = UUID.randomUUID().toString();
     JSONObject job = new JSONObject();
     board.change(job,"name",title); board.saveJob(jobId,job); duplicate(key,jobId);
    }).show();
  }).setNegativeButton("Vazgeç",null).show();
 }

 private void duplicate(String key, String target) {
  if (!app.duplicateProductionPosition(key,target)) app.pdfMessage("Kopyalanabilir kaynak çizim bulunamadı.");
 }

 void survey(String id, JSONObject photo, String transcript) {
  JSONObject job = board.job(id);
  if (job == null) return;
  app.page("Sesle keşif defteri");
  app.pageBack = () -> { if (photo == null) board.detail(id); else board.photo(id,photo); };
  if (photo == null) app.note("Fotoğrafla çalışmak için önce Yerinde keşif’ten fotoğraf ekleyip açın.");
  else photoTile(photo.optString("id"), null);
  EditText speech = app.input("Ör. Sol duvar 1240 mm, ön cephe 3680 mm, sağ köşe 45 derece, yükseklik 2100 mm", transcript);
  speech.setMinLines(2);
  app.button("Türkçe sesli ölçü al", () -> {
   prefs.edit().putString("production.speechJob", id).putString("production.speechPhoto", photo == null ? "" : photo.optString("id")).apply();
   Intent listen = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"tr-TR").putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
   try { app.startActivityForResult(listen,SPEECH); }
   catch (android.content.ActivityNotFoundException e) { app.pdfMessage("Cihazda konuşma tanıma yok. Ölçüleri bu kutuya yazabilirsiniz."); }
  });
  app.button("Ölçüleri çözümle ve kontrol et", () -> reviewSurvey(id,photo,value(speech)));
 }

 boolean voiceResult(int result, Intent data) {
  String id = prefs.getString("production.speechJob","");
  String photo = prefs.getString("production.speechPhoto","");
  prefs.edit().remove("production.speechJob").remove("production.speechPhoto").apply();
  if (result == Activity.RESULT_OK && data != null) {
   List<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
   if (results != null && !results.isEmpty()) survey(id, findPhoto(id,photo), results.get(0));
  }
  return true;
 }

 private void reviewSurvey(String id, JSONObject photo, String transcript) {
  SurveySpeech parsed=SurveySpeech.read(transcript);
  app.page("Keşif ölçülerini doğrula");
  app.pageBack=() -> survey(id,photo,transcript);
  app.note("Tanıma sonuçlarını kontrol edin. Dolu her cephe için çizim taslağı açabilirsiniz; köşe açıları saha notuna eklenir.");
  EditText[] lengths=new EditText[3], turns=new EditText[3];
  EditText height = app.input("Ortak yükseklik (mm) · " + (parsed.height.isEmpty() ? "Eksik" : "Algılandı"), parsed.height);
  for (int i=0;i<SIDES.length;i++) {
   lengths[i]=app.input(SIDES[i]+" (mm) · "+(parsed.sides[i]==null?"Eksik":"Algılandı"), parsed.sides[i]==null?"":parsed.sides[i]);
   turns[i]=app.input(SIDES[i]+" köşe/dönüş (°)",parsed.angles[i]==null?"":parsed.angles[i]);
  }
  Runnable save = () -> {
   String notes=surveyNotes(transcript,lengths,turns,height);
   JSONObject job=board.job(id);
   String shape = value(lengths[1]).isEmpty() ? "" : !value(lengths[0]).isEmpty() && !value(lengths[2]).isEmpty()
    ? "U balkon" : !value(lengths[0]).isEmpty() || !value(lengths[2]).isEmpty() ? "L balkon" : "Düz balkon";
   board.change(job,"surveyShape",shape);
   if (photo!=null) {
    board.change(photo,"speech",notes);
    board.change(photo,"speechTranscript",transcript);
    board.saveJob(id,job);
    board.replacePhoto(id,photo);
   } else {
    board.change(job,"speech",notes);
    board.change(job,"speechTranscript",transcript);
    board.saveJob(id,job);
   }
  };
  app.button("Keşif notunu kaydet", () -> {
   try { save.run(); app.pdfMessage("Keşif notu kaydedildi."); }
   catch (IllegalArgumentException error) { app.pdfMessage(error.getMessage()); }
  });
  for (int i=0;i<SIDES.length;i++) {
   int side=i;
   app.button(SIDES[i]+" çizim taslağını oluştur", () -> {
    try {
     int w=dimension(lengths[side]), h=dimension(height);
     if (w==0 || h==0) throw new IllegalArgumentException("Bu cephe için en ve yükseklik gerekli.");
     save.run();
     app.createFromSurvey(id, photo==null?null:bitmap(photo.optString("id"),1200),w,h,surveyNotes(transcript,lengths,turns,height));
    } catch (IllegalArgumentException e) { app.pdfMessage(e.getMessage()); }
   });
  }
 }

 private static String surveyNotes(String transcript, EditText[] lengths, EditText[] turns, EditText height) {
  StringBuilder notes=new StringBuilder(transcript);
  for (int i=0;i<SIDES.length;i++) {
   int mm=dimension(lengths[i]);
   String degrees=value(turns[i]);
   if (!degrees.isEmpty()) {
    double angle=Double.parseDouble(degrees.replace(',','.'));
    if (!Double.isFinite(angle)|| angle<=0 || angle>180) throw new IllegalArgumentException("Köşe açısı 0° ile 180° arasında olmalı.");
   }
   if (mm>0 || !degrees.isEmpty()) notes.append("\n").append(SIDES[i]).append(" · ")
    .append(mm>0?ShopDimensions.mm(mm)+" mm ":"").append(degrees.isEmpty()?"":degrees+"°");
  }
  int h=dimension(height);
  if (h>0) notes.append("\nYükseklik ").append(ShopDimensions.mm(h)).append(" mm");
  if (notes.length()>1500) throw new IllegalArgumentException("Keşif notu 1500 karakteri geçmemeli.");
  return notes.toString().trim();
 }

 private static int dimension(EditText field) {
  String text=value(field);
  if (text.isEmpty()) return 0;
  int mm=ShopDimensions.tenths(text,"Ölçü");
  if (mm <= 0) throw new IllegalArgumentException("Ölçü sıfırdan büyük olmalı.");
  return mm;
 }

 void chooseFeedback(String id, JSONObject photo) {
  choosePosition(id,"Montaj fotoğrafının pozu",(key) -> editFeedback(id,key,photo));
 }

 void feedback(String id,String key) {
  JSONObject item=positionLink(id,key);
  app.page(item.optString("title")+" · Montaj geri bildirimi");
  app.pageBack=() -> board.detail(id);
  app.button("Fotoğraflı saha notu ekle",() -> editFeedback(id,key,null));
  app.button("Yeni montaj fotoğrafı çek veya ekle",() -> board.montajPhotos(id));
  JSONArray records=ProductionBoard.array(item,"feedback");
  for (int i=records.length()-1;i>=0;i--) {
   JSONObject note=records.optJSONObject(i);
   String stamp=new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm",TR).format(new java.util.Date(note.optLong("time")));
   app.note(stamp+" · "+note.optString("note"));
   JSONObject photo=findPhoto(id,note.optString("photo"));
   if (photo!=null) photoTile(photo.optString("id"),() -> board.photo(id,photo));
  }
  if (records.length()==0) app.note("Bu poz için montaj geri bildirimi yok.");
 }

 private void editFeedback(String id,String key,JSONObject selected) {
  app.page("Montaj fotoğrafı ve saha notu");
  app.pageBack=() -> feedback(id,key);
  if (selected!=null) photoTile(selected.optString("id"),null);
  EditText note=app.input("Ör. Sağ duvar 8 mm kaçık, montajda sağ dikme 8 mm kısaltıldı","");
  if (selected==null) {
   JSONArray photos=ProductionBoard.array(board.job(id),"photos");
   for (int i=0;i<photos.length();i++) {
    JSONObject candidate=photos.optJSONObject(i);
    if (!candidate.optBoolean("survey")) {
     app.button("Montaj fotoğrafı "+(i+1),() -> editFeedback(id,key,candidate));
    }
   }
   app.note("Geri bildirimi kaydetmek için montaj fotoğrafı seçin.");
   return;
  }
  app.button("Geri bildirimi poza kaydet",() -> {
   String text=value(note);
   if (text.isEmpty()||text.length()>500) { app.pdfMessage("1–500 karakter arası saha notu girin."); return; }
   JSONObject job=board.job(id), item=job.optJSONObject("positions").optJSONObject(key);
   JSONObject feedback=new JSONObject();
   board.change(feedback,"note",text); board.change(feedback,"photo",selected.optString("id"));
   board.change(feedback,"time",System.currentTimeMillis());
   board.change(item,"feedback",ProductionBoard.array(item,"feedback").put(feedback));
   board.saveJob(id,job); feedback(id,key);
  });
 }

 void related(String id,String key,Runnable back) {
  ProductionSheet current=board.latest(key);
  app.page("Benzer montaj deneyimleri");
  app.pageBack=back;
  if (current==null) { app.note("Benzerlik için önce imalat föyünü oluşturun."); return; }
  JSONObject jobs=board.object(ProductionBoard.JOBS);
  List<Object[]> results=new ArrayList<>();
  for (String other : keys(jobs)) {
   JSONObject job=jobs.optJSONObject(other), links=job.optJSONObject("positions");
   for (String candidate : keys(links)) {
    if (other.equals(id)&&candidate.equals(key)) continue;
    JSONObject row=links.optJSONObject(candidate);
    ProductionSheet sheet=board.latest(candidate);
    if (sheet==null || !current.system.equals(sheet.system) || ProductionBoard.array(row,"feedback").length()==0) continue;
    long difference=Math.abs((long)current.width-sheet.width)+Math.abs((long)current.height-sheet.height);
    results.add(new Object[]{difference,other,candidate,job.optString("name")+" · "+sheet.title+" · "+ProductionSheet.dimensions(sheet.width,sheet.height)});
   }
  }
  results.sort(java.util.Comparator.comparingLong(row -> (Long)row[0]));
  for (Object[] result : results.subList(0,Math.min(results.size(),20)))
   app.button((String)result[3],() -> feedback((String)result[1],(String)result[2]));
  if (results.isEmpty()) app.note("Aynı sistemde fotoğraflı montaj notu bulunan başka poz yok.");
 }

 void choosePreview(String id,JSONObject photo) {
  choosePosition(id,"Fotoğrafa yerleştirilecek çizim", key -> {
   ProductionSheet sheet=board.latest(key);
   if (sheet==null || sheet.geometry.isEmpty() || sheet.width<=0) {
    app.pdfMessage("Önizleme için seçilen pozun ölçülü çizim föyünü oluşturun."); return;
   }
   preview(id,photo,sheet);
  });
 }

 private void preview(String id,JSONObject photo,ProductionSheet sheet) {
  Bitmap source=bitmap(photo.optString("id"),1400);
  if (source==null) { app.pdfMessage("Keşif fotoğrafı açılamadı."); return; }
  app.page("Müşteri renk önizlemesi");
  app.pageBack=() -> board.photo(id,photo);
  app.note("Fotoğrafta sol üst, sağ üst, sağ alt ve sol alt köşeyi sırayla seçin. Her önizleme bir cepheyi gösterir.");
  BalconyPhotoPreview view=new BalconyPhotoPreview(app,source,sheet);
  app.body.addView(view,new LinearLayout.LayoutParams(-1,app.dp(315)));
  int[] selected={1};
  view.finish(FINISH_RGB[selected[0]]);
  JSONObject saved=photo.optJSONObject("customerPreference");
  if (saved!=null) {
   app.note("Kayıtlı tercih · "+saved.optString("finish"));
   if (sheet.key.equals(saved.optString("position"))) {
    int prior = Arrays.asList(FINISH_NAMES).indexOf(saved.optString("finish"));
    if (prior >= 0) { selected[0]=prior; view.finish(FINISH_RGB[prior]); }
    view.restore(saved.optJSONArray("corners"));
   }
  }
  for (int i=0;i<FINISH_NAMES.length;i++) {
   int index=i;
   app.button(FINISH_NAMES[i],() -> { selected[0]=index; view.finish(FINISH_RGB[index]); });
  }
  app.button("Köşeleri yeniden seç",view::clear);
  app.button("Müşterinin renk tercihini kaydet",() -> {
   if (!view.ready()) { app.pdfMessage("Önce fotoğrafta dört köşeyi seçin."); return; }
   JSONObject preference=new JSONObject();
   board.change(preference,"finish",FINISH_NAMES[selected[0]]); board.change(preference,"position",sheet.key);
   board.change(preference,"time",System.currentTimeMillis());
   board.change(preference,"corners",view.coordinates());
   board.change(photo,"customerPreference",preference); board.replacePhoto(id,photo);
   app.pdfMessage(FINISH_NAMES[selected[0]]+" · Tercih işe kaydedildi.");
  });
  app.button("Müşteriye önizlemeyi JPG kaydet",() -> {
   try {
    Bitmap image=view.render();
    ByteArrayOutputStream jpg=new ByteArrayOutputStream();
    try { if (!image.compress(Bitmap.CompressFormat.JPEG,92,jpg)) throw new IllegalArgumentException("Önizleme oluşturulamadı."); }
    finally { image.recycle(); }
    board.export(sheet.title+"-"+FINISH_NAMES[selected[0]]+".jpg","image/jpeg",jpg.toByteArray());
   } catch (IllegalArgumentException e) { app.pdfMessage(e.getMessage()); }
  });
 }

 void batch() {
  JSONObject jobs=board.object(ProductionBoard.JOBS);
  List<String> ids=new ArrayList<>(), titles=new ArrayList<>();
  String today=new java.text.SimpleDateFormat("yyyy-MM-dd",TR).format(new java.util.Date());
  List<Boolean> defaults=new ArrayList<>();
  for (String id:keys(jobs)) {
   JSONObject job=jobs.optJSONObject(id);
   if (keys(job.optJSONObject("positions")).isEmpty()) continue;
   ids.add(id); titles.add(job.optString("name"));
   defaults.add(today.equals(job.optString("due"))||job.optInt("stage")==3);
  }
  if (ids.size()<2) { app.pdfMessage("Karşılaştırmak için en az iki işe imalat pozu ekleyin."); return; }
  boolean[] selected=new boolean[ids.size()];
  for (int i=0;i<selected.length;i++) selected[i]=defaults.get(i);
  AlertDialog dialog=new AlertDialog.Builder(app).setTitle("Birlikte kesilecek işleri seç")
   .setMultiChoiceItems(titles.toArray(new String[0]),selected,(d,i,checked)->selected[i]=checked)
   .setNegativeButton("Vazgeç",null).setPositiveButton("Karşılaştır",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   Map<String,List<ProductionSheet>> planned=new LinkedHashMap<>();
   try {
    for (int i=0;i<ids.size();i++) if (selected[i]) {
     JSONObject job=board.job(ids.get(i)), links=job.optJSONObject("positions");
     List<ProductionSheet> sheets=new ArrayList<>();
     for (String key:keys(links)) {
      ProductionSheet sheet=board.latest(key);
      if (sheet==null || sheet.parts.isEmpty()) throw new IllegalArgumentException(titles.get(i)+" · "+links.optJSONObject(key).optString("title")+" kesim föyü eksik.");
      sheets.add(withFinish(sheet,links.optJSONObject(key).optString("finish")));
     }
     String label=titles.get(i);
     if (java.util.Collections.frequency(titles,label)>1) label+=" · İş "+(i+1);
     while (planned.containsKey(label)) label+=" · "+(i+1);
     planned.put(label,sheets);
    }
    if (planned.size()<2) throw new IllegalArgumentException("En az iki iş seçin.");
    dialog.dismiss();
    compareBatch(planned);
   } catch (IllegalArgumentException e) { app.pdfMessage(e.getMessage()); }
  }));
  dialog.show();
 }

 private static ProductionSheet withFinish(ProductionSheet sheet,String finish) {
  if (finish.trim().isEmpty()) return sheet;
  ProductionSheet copy=new ProductionSheet(sheet.key,sheet.title,sheet.system,sheet.width,sheet.height,sheet.stock,sheet.kerf);
  copy.geometry.addAll(sheet.geometry);
  copy.supplies.addAll(sheet.supplies);
  copy.fitWarnings.addAll(sheet.fitWarnings);
  for (ProductionSheet.Part part:sheet.parts) copy.add(part.code,part.name,part.slot,part.angles,
   part.finish.trim().isEmpty()?finish:part.finish,part.length,part.count,part.stock);
  return copy;
 }

 private void compareBatch(Map<String,List<ProductionSheet>> planned) {
  android.app.ProgressDialog progress=android.app.ProgressDialog.show(app,"Kesimler hesaplanıyor","İşler ayrı ve birlikte hesaplanıyor…",true,false);
  new Thread(() -> {
   try {
    ProductionSheets.Batch result=ProductionSheets.combine(planned);
    app.runOnUiThread(() -> {
     if (app.isFinishing() || app.isDestroyed()) return;
     progress.dismiss();
     app.page("Toplu kesim karşılaştırması");
     app.pageBack=this::batch;
     app.note("Ayrı kesim · "+result.separateBars+" boy · "+mm(result.separateWaste)+" mm kalan");
     app.note("Birlikte kesim · "+result.combinedBars+" boy · "+mm(result.combinedWaste)+" mm kalan");
     app.note("Kazanç · "+(result.separateBars-result.combinedBars)+" boy · "+mm(result.separateWaste-result.combinedWaste)+" mm daha az kalan");
     app.note("Toplam testere payı · "+mm(result.saw)+" mm. Rengi belirtilmemiş pozlar ayrı tutuldu.");
     app.button("İş ve poz etiketli kesim listesini Excel al",() -> board.excel("toplu-kesim-etiketleri.xlsx","Çubuklar",result.labels));
     for (int i=1;i<Math.min(result.labels.size(),16);i++) {
      Object[] row=result.labels.get(i);
      app.note("Çubuk "+row[5]+" · "+row[1]+" · "+row[7]+" / "+row[8]+" · "+row[10]+" mm · "+row[11]);
     }
     if (result.labels.size()>16) app.note("Tüm kesim ve etiketler Excel dosyasında.");
    });
   } catch (IllegalArgumentException error) {
    app.runOnUiThread(() -> { if (!app.isDestroyed()) { progress.dismiss(); app.pdfMessage(error.getMessage()); } });
   }
  },"workshop-batch").start();
 }

 private void choosePosition(String id,String title,java.util.function.Consumer<String> action) {
  JSONObject positions=board.job(id).optJSONObject("positions");
  List<String> keys=keys(positions), names=new ArrayList<>();
  for (String key:keys) names.add(positions.optJSONObject(key).optString("title"));
  if (keys.isEmpty()) { app.pdfMessage("Önce işe bir çizim pozu ekleyin."); return; }
  new AlertDialog.Builder(app).setTitle(title).setItems(names.toArray(new String[0]),(d,i)->action.accept(keys.get(i)))
   .setNegativeButton("Vazgeç",null).show();
 }

 private JSONObject positionLink(String id,String key) { return board.job(id).optJSONObject("positions").optJSONObject(key); }

 private JSONObject findPhoto(String id,String photo) {
  JSONObject job=board.job(id);
  if (job==null||photo.isEmpty()) return null;
  JSONArray pictures=ProductionBoard.array(job,"photos");
  for (int i=0;i<pictures.length();i++) if (photo.equals(pictures.optJSONObject(i).optString("id"))) return pictures.optJSONObject(i);
  return null;
 }

 private void photoTile(String id,Runnable click) {
  Bitmap image=bitmap(id,440);
  if (image==null) return;
  ImageView view=new ImageView(app);
  view.setImageBitmap(image); view.setScaleType(ImageView.ScaleType.FIT_CENTER);
  view.setContentDescription("İş fotoğrafı");
  app.body.addView(view,new LinearLayout.LayoutParams(-1,app.dp(135)));
  if (click!=null) view.setOnClickListener(v->click.run());
 }

 private Bitmap bitmap(String id,int limit) {
  if (id.isEmpty()) return null;
  try {
   BitmapFactory.Options bounds=new BitmapFactory.Options();
   bounds.inJustDecodeBounds=true;
   String path=board.imageFile(id).getPath();
   BitmapFactory.decodeFile(path,bounds);
   BitmapFactory.Options options=new BitmapFactory.Options();
   options.inSampleSize=1;
   while (Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>limit*2) options.inSampleSize*=2;
   return BitmapFactory.decodeFile(path,options);
  } catch (IllegalArgumentException e) { return null; }
 }

 private static List<String> keys(JSONObject obj) {
  List<String> result=new ArrayList<>();
  if (obj!=null) obj.keys().forEachRemaining(result::add);
  return result;
 }

 private static String mm(long tenths) { return java.math.BigDecimal.valueOf(tenths,1).stripTrailingZeros().toPlainString().replace('.',','); }
 private static String value(EditText field) { return field.getText().toString().trim(); }
}
