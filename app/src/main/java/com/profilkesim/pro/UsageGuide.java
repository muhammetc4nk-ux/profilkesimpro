package com.profilkesim.pro;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

final class UsageGuide {
 enum Folder {
  DRAWING("Çizim ve imalat"), PHOTO("Fotoğraftan okuma ve PDF"), TOOLS("Hesap ve atölye araçları"),
  ACCOUNT("Hesap, geçmiş ve ayarlar");
  final String title;
  Folder(String title) { this.title = title; }
 }

 enum Topic {
  ALDOX(Folder.DRAWING, "Aldox imalat", "aldox aldoks marka doğrama asaş saray asistal",
   "Ana menü → Aldox imalat → Marka seçimi\nİmalat serisini seç, yeni poz oluştur ve dış ölçüleri gir. Kasa, kayıt ve kanatları düzenle. Profil ve cam listelerini kontrol edip PDF önizlemesine geç."),
  C60(Folder.DRAWING, "C60 imalat", "c60 c-60 marka c60 asast asast rw60",
   "Ana menü → C60 imalat → Marka seçimi\nSerini ve profillerini seç. Dış ölçüleri, bölmeleri ve kanatları çiz. Kaydettiğin pozları yeniden açabilir veya imalat listesini dışa aktarabilirsin."),
  THERMAL(Folder.DRAWING, "Isı yalıtımlı doğrama", "ısı isı yalıtım yalıtımlı termal rst116 rwt55 rwt64",
   "Ana menü → Isı Yalıtım Sistemleri İmalat\nÇizim ve İmalat bölümünde yeni doğrama çiz. Kayıtlı pozlar bölümünden seri seçerek sakladığın çalışmaları aç."),
  PVC(Folder.DRAWING, "PVC ve Zendow", "pvc egepen zendow doğrama pencere çizim plastik",
   "Ana menü → PVC Doğrama İmalat\nÇizim ve İmalat ile doğrama çiz. Zendow çizimini fotoğraftan aktarmak için Fotoğraftan Çizim Oku · Zendow seçeneğini kullan. Ölçüleri doğrulayıp kaydet."),
  BALCONY(Folder.DRAWING, "Cam balkon", "cam balkon katlanır ab40 ab40t rfg46 çizim kanat",
   "Ana menü → Cam Balkon İmalatları\nÇizim ve İmalat ekranında dış ölçüleri ve kasa düzenini gir. Kayıtlı pozlar üzerinden marka ve seri seçip çalışmalarına dön."),
  ALBERT(Folder.DRAWING, "Albert Genau ve Tam Balkon", "albert genau tam balkon tambalkon vertiflex giyotin temizlenebilir poz fitil renk",
   "Ana menü → Albert Genau İmalat Kesim Listesi\nKlasör şifresiyle giriş yap. Tam Balkon bölümünde yeni poz çizebilir, renk kartelasından seçim yapabilir, profil ve cam listeleriyle tekli veya toplu imalat PDF’si hazırlayabilirsin. Fitil ve sarf hesaplarını Aksesuar ve sarf listesinde görürsün."),
  PROJECT(Folder.DRAWING, "Projeler ve montaj", "proje müşteri onay montaj fotoğraf pergole cam tavan biyoklimatik ar sipariş",
   "Ana menü → Projeler ve montaj\nÖlçüleri ve sistemi gir, 3B görünüşü veya montaj fotoğrafını hazırla ve müşteri onay bağlantısını paylaş. İmalat föyündeki net kesim ve cam ölçülerini girerek PDF al."),
  PHOTO_LIST(Folder.PHOTO, "Fotoğraftan kesim listesi", "galeri kamera fotoğraf liste tara oku ocr profil ölçü adet resim",
   "Ana menü → Fotoğraftan kesim listesi oku\nFotoğraf veya PDF ekle ya da kameradan çek. Her kaynak için profil kodu, kesim boyu ve adedi kontrol et. Eksik hücreleri doldur. Gerekirse tabloyu kırparak yeniden tara."),
  GEMINI(Folder.PHOTO, "Gemini ile ayrıntılı okuma", "gemini google yapay zekâ yapay zeka ai api çerçeve kırp kota bulut",
   "Fotoğraftan kesim listesi oku → Gemini ile kesim listesi tara. Çizim ekranlarında Gemini ile çizim tara seçeneğini kullan.\nÇerçeveyi okunacak alanın çevresine sürükle. Müşteri bilgilerini dışarıda bırak, önizle ve gönder. Gelen önerileri kontrol ettikten sonra düzenlemeye alabilirsin. İnternet ve Gemini erişimi gerekir."),
  EXPORT(Folder.PHOTO, "Toplu optimizasyon ve PDF", "toplu pdf indir yazdır rapor çıktı toplu kesim optimizasyon kesim şeması",
   "Fotoğraftan kesim listesi oku → Kaynakları onayla → Tüm kaynakları birlikte optimize et → Toplu optimizasyon PDF’sini indir\nPDF’de profil kodu ve adı, varsa kesit resmi, stok boyu ve kesim sırası bulunur. Çubuklarda yeşil parçayı, sarı testere payını, kırmızı kalanı gösterir."),
  STOCK(Folder.TOOLS, "Profil kesim optimizasyonu", "profil kesim stok çubuk boy testere payı fire kalan optimizasyon",
   "Ana menü → Profil kesim optimizasyonu\nHam stok boyunu, testere payını, parça uzunluğunu ve adedi gir. Sonuçta stok çubuklarını, kesimleri ve kalan uzunluğu kontrol et."),
  COMPOSITE(Folder.TOOLS, "Kompozit fire optimizasyonu", "kompozit levha panel plaka fire açılı parça",
   "Ana menü → Kompozit Fire Optimizasyonu\nLevha ve parça ölçülerini gir. Yerleşimi hesapla ve kalan alanı incele. Doğrama modüllerinden bağımsız bir çalışma ekranıdır."),
  GLASS(Folder.TOOLS, "Cam m² hesabı", "cam metrekare m2 m² cam alan fiyat ölçü",
   "Ana menü → Cam m² hesaplama\nCamların enini, boyunu ve adedini gir. Parça bazında alanları ve toplam metrekareyi kontrol et."),
  MOTOR(Folder.TOOLS, "Motor ve kumanda", "motor kumanda eşleştirme tanıtma somfy mosel ayar albert albertgenau limit eski yeni",
   "Genel motor kumanda tanıtımları ana menüden kaldırıldı.\nEski ve yeni Albertgenau motor ayarları için Ana menü → Albert Genau İmalat Kesim Listesi → Albertgenau Motor Kumanda Limit Ayarları yolunu kullan."),
  CALCULATOR(Folder.TOOLS, "Gelişmiş Hesap Makinesi", "hesap makinesi bilimsel matematik hafıza köşegen çevre birim dönüşümü",
   "Ana menü → Gelişmiş Hesap Makinesi\nBilimsel işlemleri, hafıza tuşlarını ve atölye ölçü hesaplarını kullan. Alanı m², çevreyi ve köşegeni mm cinsinden hesapla."),
  HISTORY(Folder.ACCOUNT, "Geçmiş ve kayıtlı pozlar", "geçmiş kayıt kaydedilen poz geri aç düzenle sil klasör tarih saat arama",
   "Ana menü → Geçmiş\nKlasör adına göre ara ve istediğin klasörü aç. Çizim ve optimizasyon kayıtlarında gün, ay, yıl ve saat görünür. Aynı klasör adını kullanarak bir işe ait kayıtları birlikte görebilirsin."),
  ACCESS(Folder.ACCOUNT, "Hesap ve erişim yönetimi", "hesap gmail giriş çıkış kayıt yetki onay yönetici mail şifre eposta cihaz",
   "Üst kısım → Hesabım veya Hesaptan çık\nYeni kullanıcı Gmail adresini doğrular ve yetkiyi bekler. Yönetici, Hesabım → Erişim yönetimi üzerinden kayıtları onaylar. Standart hesaplar tek cihaza bağlanır."),
  MUSIC(Folder.ACCOUNT, "Saat, müzik ve RGB efektleri", "saat müzik şarkı bass bas led rgb karanlık animasyon",
   "Ana menü → Saat kartı\nGüncel saat ve kaynağı burada görünür. Şarkıyı aç veya kapat düğmesini kullan. Müzik açıksa RGB şeritler parçanın basına tepki verir. Sistem hareketi azaltmışsa sabit ışıklar görünür.");
  final Folder folder;
  final String title, keys, answer;
  Topic(Folder folder, String title, String keys, String answer) {
   this.folder = folder; this.title = title; this.keys = keys; this.answer = answer;
  }
 }

 private UsageGuide() {}

 static List<Topic> find(String query) {
  String normalized = normalize(query);
  List<Topic> results = new ArrayList<>();
  if (normalized.isEmpty()) return results;
  for (Topic topic : Topic.values()) if (score(topic, normalized) > 0) results.add(topic);
  results.sort(Comparator.comparingInt((Topic topic) -> score(topic, normalized)).reversed());
  return results.subList(0, Math.min(results.size(), 4));
 }

 private static int score(Topic topic, String query) {
  String title = normalize(topic.title);
  String keys = normalize(topic.keys);
   int score = title.equals(query) ? 25 : title.startsWith(query + " ") || query.contains(title) ? 12 : 0;
  for (String word : query.split(" ")) {
   if (word.length() < 3 && !word.matches("m[2²]")) continue;
   if (word.matches("nasil|nerede|nerden|nereden|yaparim|icin|gibi|veya|olan|var|ile|nereye|hangisi")) continue;
   score += matches(title, word) ? 4 : matches(keys, word) ? 2 : 0;
  }
  return score;
 }

 private static boolean matches(String terms, String word) {
  for (String term : terms.split(" ")) {
   if (term.equals(word) || (term.length() >= 4 && word.startsWith(term))) return true;
  }
  return false;
 }

 private static String normalize(String value) {
  return Normalizer.normalize(value.toLowerCase(Locale.forLanguageTag("tr")).replace('ı', 'i'), Normalizer.Form.NFD)
   .replaceAll("\\p{M}", "").replaceAll("[^a-z0-9²]+", " ").trim();
 }
}
