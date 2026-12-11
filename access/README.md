# ProfilX giriş sunucusu

Kullanıcı Gmail adresini doğruladıktan sonra yönetici **Hesabım → Erişim yönetimi** ekranından erişim tanımlar. Gmail adresi, başlangıç tarihi, bitiş tarihi ve cihaz limiti girilir. İki tarih de dahildir. Erişim, bitiş gününün ardından Türkiye saatiyle 00.00’da kapanır. Panel bekleyen, planlanmış, aktif ve süresi dolmuş kayıtları gösterir. Yeni erişim aralığı kaydedilerek süre uzatılabilir.

Cihaz limiti hesaba bağlanan farklı Android kurulumlarını ve PC tarayıcı profillerini sayar. Çıkış yapmak cihaz bağını kaldırmaz. Limit düşürülürse öncelik daha önce eklenen cihazlardadır. **Cihazları sıfırla** tüm cihaz bağlarını kaldırır ve açık oturumları kapatır. **Erişimi kaldır** hem erişim planını hem de oturumları kaldırır. Eski onaylar güncellenene kadar süresiz ve tek cihazlı olarak korunur. `PROFILX_OWNER_GMAIL` ile tanımlı yönetici hesabında süre ve cihaz sınırı yoktur. Eski çevrimdışı sürümler ve önceden indirilmiş dosyalar uzaktan kilitlenemez.

## Kart ve modem ayarı gerektirmeyen HTTPS tüneli

[ngrok ücretsiz hesabından](https://dashboard.ngrok.com/signup) sana atanmış HTTPS geliştirme adresini ve bağlantı belirtecini al. GitHub Actions’taki `ProfilX-PC` paketini Windows bilgisayarda aç. `.env.example` dosyasını `.env` olarak kopyala ve şunları doldur:

- `PROFILX_ORIGIN` alanına ngrok HTTPS adresini, sonuna eğik çizgi eklemeden yaz. `PROFILX_DOMAIN` bu kurulumda kullanılmaz.
- Bağlantı belirtecini `NGROK_AUTHTOKEN` alanına yaz.
- Yönetici Gmail adresini ve aşağıdaki Gmail SMTP ayarlarını gir. Belirteci ve Gmail uygulama şifresini yalnızca PC’deki `.env` dosyasında tut.

Docker çalışırken paket klasöründe aşağıdaki komutu kullan:

```sh
docker compose -f compose.ngrok.yaml up -d --build
```

Türkçe kayıt ekranını doğrulamak için, mobil veri üzerinden atanmış HTTPS adresinin `/register?app=android` sayfasını aç. Ücretsiz planda ngrok ilk ziyarette kendi bilgilendirme sayfasını gösterebilir. PC ve Docker açık kalmalıdır. Android derlemesinde de aynı HTTPS adresini kullan.

## Kendi PC’nde ücretsiz kurulum

[Duck DNS](https://www.duckdns.org/) üzerinden ücretsiz bir alt alan adı al. Bu kurulum için internete açık bir IPv4 adresi ve modemde TCP 80 ile 443’ü PC’ye yönlendirme imkânı gerekir. Modem CGNAT arkasındaysa yönlendirme çalışmaz. PC internet bağlantısını kaybeder veya kapanırsa kayıt ve oturum kontrolü durur.

GitHub Actions’tan `ProfilX-PC` paketini indir ve aç. `.env.example` dosyasını `.env` adıyla kopyala:

- `PROFILX_DOMAIN` alanına Duck DNS adresini, `PROFILX_ORIGIN` alanına aynı adresi `https://` ile yaz.
- Duck DNS belirtecini `PROFILX_DUCKDNS_TOKEN` alanına yaz.
- `PROFILX_OWNER_GMAIL` alanına yönetici Gmail adresini yaz.
- Gmail doğrulaması için `PROFILX_SMTP_HOST=smtp.gmail.com` ve `PROFILX_SMTP_PORT=465` kullan. `PROFILX_SMTP_FROM` ve `PROFILX_SMTP_USER` alanlarına gönderici Gmail adresini, `PROFILX_SMTP_PASSWORD` alanına o hesabın [Google uygulama şifresini](https://support.google.com/accounts/answer/185833) yaz. Kimlik bilgilerini yalnızca PC’deki `.env` dosyasına gir.

Paketi açtığın klasörde Docker Compose ile başlat:

```sh
docker compose --profile duckdns up -d --build
```

Duck DNS, değişen IP adresini otomatik günceller. Caddy HTTPS sertifikasını alır ve yeniler. Modemden yalnızca TCP 80 ile 443’ü yönlendir. Mobil veriyle `https://<duckdns-adresin>/register?app=android` adresini açarak dış bağlantıyı kontrol et. Ardından [Android](#android) adımındaki derleme ayarına HTTPS adresini ekle.

## Sunucu ve PC

GitHub Actions çıktılarından `ProfilX-PC` paketini al. Giriş için ayrılmış bir HTTPS alan adını sunucuya yönlendir. `.env.example` dosyasını `.env` adıyla kopyalayıp alan adını, yönetici Gmail adresini ve SMTP gönderici ayarlarını gir. `.env` dosyasını özel tut.

```sh
docker compose up -d --build
```

PC’de HTTPS adresini Edge veya Chrome ile aç. Mevcut tarayıcıda saklanan eski çevrimdışı HTML taslakları yeni adrese kendiliğinden taşınmaz.

Yetkili sunucu oturumunda eski süresiz izin komutu da kullanılabilir. Tarihli erişim için yönetici panelini kullan.

```sh
docker compose exec profilx python3 server.py approve kullanici@gmail.com
```

## GitHub deposundan buluta kurulum

GitHub deposunun kökündeki `Dockerfile` giriş servisini ve PC arayüzünü birlikte derler. Render’da bu depodan **Docker Web Service** oluştur. Kalıcı diski `/var/data` konumuna bağla ve tek servis örneği kullan. Hesaplar, onaylar ve cihaz bağları `/var/data/profilx` altında tutulur.

Sağlık kontrolü yolu olarak `/login` kullan. Render kendi HTTPS adresini sağlar. Özel alan adı kullanıyorsan `PROFILX_ORIGIN` değerini o adresle ayarla. Diğer sağlayıcılarda bu değişkeni doğrudan ayarla.

Yönetici adresini `PROFILX_OWNER_GMAIL` olarak ekle. Doğrulama e-postası için `PROFILX_SMTP_HOST`, `PROFILX_SMTP_PORT`, `PROFILX_SMTP_FROM`, `PROFILX_SMTP_USER` ve `PROFILX_SMTP_PASSWORD` değerlerini sunucunun ortam değişkenlerinde sakla. Render’da kalıcı disk ve bu servisin kullandığı SMTP bağlantısı için ücretli bir servis gerekir.

### Ücretsiz Render + Neon + Brevo

Docker web servisini **Free** planla oluştur. Kalıcı veritabanı için Neon bağlantısını `PROFILX_DATABASE_URL` olarak ekle. Neon bağlantısında TLS doğrulaması için `sslmode=verify-full` kullan. Doğrulama e-postası için Brevo’da bir gönderici tanımla ve `PROFILX_BREVO_FROM` ile `PROFILX_BREVO_API_KEY` değişkenlerini Render’da ayarla. `PROFILX_OWNER_GMAIL` yönetici adresidir. `PROFILX_REQUIRE_CLOUD=1` ile bu bağlantılar ayarlanana kadar servis kayıt ve giriş isteklerine HTTP 503 döndürür. Ücretsiz Render servisi uykuya geçtiğinde ilk istekte açılması zaman alabilir.

## Android

GitHub Actions’ta `PROFILX_ACCESS_ORIGIN` depo değişkenine sunucunun tam HTTPS adresini yaz. Ardından **Android APK** iş akışını başlat. Yeni kullanıcı **Kayıt Ol**, kayıtlı kullanıcı **Giriş Yap** seçeneğini kullanır. Android paketinde bağlantı adresi GitHub Actions derleme ayarından alınır. İş akışı debug imzalı bir APK üretir. Mevcut kullanıcı APK’sının üzerine kurulan sürümü önceki dağıtımın anahtarıyla imzala.

### Kesim listesi için isteğe bağlı bulut taraması

Android'de cihaz içi taramadan sonra **Gemini ile ayrıntılı oku** seçilebilir. Uygulama sürüklenebilir çerçeveyle seçilen tablo bölgesini önizletir ve kullanıcı onayıyla yalnızca bu bölgeyi gönderir. Kişisel, hassas veya gizli verileri içeren belgelerde cihaz içi taramayı kullanın.

Bulut taraması için [Google AI Studio](https://aistudio.google.com/apikey) üzerinden ücretsiz katmandaki bir proje için anahtar oluşturup giriş sunucusuna gizli `PROFILX_GEMINI_API_KEY` değişkeni olarak ekleyin. Faturalandırmayı kapalı tutun. Sunucu `gemini-3.1-flash-lite` kullanır. Ücretsiz kota dolduğunda istek durur. Uygulama hiçbir otomatik ücretli sağlayıcı geçişi yapmaz. Anahtar yoksa cihaz içi tarama kullanılabilir.

### El yazısı ölçü listesini okuma

Bulutta çizimden kesim taraması, uygun el yazısı listelerini Gemini isteği yapmadan
okuyabilir. Tanıyıcı, Yann LeCun ve Corinna Cortes'in [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/)
lisanslı [MNIST veri seti](https://keras.io/api/datasets/mnist/) ile eğitildi.
`handwritten_digits.npz` model ağırlıkları aynı lisansla dağıtılır. Eğitimde döndürme,
inceltme ve sentetik 1 örnekleri kullanıldı. Tahminleri kesimden önce kontrol edin.


## Firma sohbeti bildirimleri ve aramaları

Android'de anlık mesaj, bahsetme ve arama bildirimleri için Firebase'de
com.profilkesim.pro uygulamasına ait açık yapılandırma değerlerini GitHub
Actions değişkenlerine ekleyin. Değişkenler PROFILX_FCM_APP_ID,
PROFILX_FCM_SENDER_ID, PROFILX_FCM_API_KEY ve PROFILX_FCM_PROJECT_ID.
Sunucuya aynı Firebase projesinin Cloud Messaging gönderim yetkisine sahip
servis hesabı JSON'ını PROFILX_FCM_SERVICE_ACCOUNT gizli ortam değişkeni
olarak tanımlayın. Özel anahtarı depoya eklemeyin. Firebase cihazı uyarır.
Bildirim verisi mevcut OptiProfil oturumuyla sunucudan alınır.
Firebase kurulumu eksikse Android zamanlayıcısı bildirimleri gecikmeli
kontrol eder.

Sesli aramalar doğrudan bağlantıyı denemek için STUN kullanır. Mobil
operatör veya katı güvenlik duvarlarında ses aktarımı için Turnix proje
anahtarını `PROFILX_TURNIX_API_TOKEN` olarak sunucuya tanımlayın. Sunucu,
aramanın iki katılımcısına görüşme için ayrı ve süreli WebRTC kimlik bilgileri
verir. Turnix anahtarı sunucuda kalır. TURN geçici olarak erişilemezse
doğrudan bağlantı hâlâ denenir.

Başka bir TURN sağlayıcısı için `PROFILX_CHAT_ICE_SERVERS` ortam
değişkenine uygulama kullanıcılarıyla paylaşılabilen STUN/TURN ayarlarını
JSON dizisi olarak tanımlayabilirsiniz.

### WhatsApp destek teslimi

Canlı destek asistanının yanıtsız soruları, oturum açmış kullanıcının izniyle doğrudan gönderebilmesi için Render hizmetinde `PROFILX_WHATSAPP_PHONE_ID`, `PROFILX_WHATSAPP_TOKEN` ve `PROFILX_WHATSAPP_TEMPLATE` ayarlanır. İlk değer Meta WhatsApp Business gönderici numarasının kimliği, ikinci değer mesaj gönderme yetkisi olan erişim belirteci ve son değer onaylı Türkçe şablonun adıdır.

Şablon gövdesindeki üç sıralı değişken ad soyad, kayıtlı Gmail adresi ve konuşma metnidir. Şablon gövdesinde `ProfilX destek talebi. Ad soyad: {{1}}. Gmail: {{2}}. Konuşma: {{3}}.` metni kullanılabilir. Destek hattı alıcısı `+90 530 266 84 52` olarak tanımlıdır. Uzun konuşmalar sıralı parçalar halinde aktarılır. Yapılandırma beklenirken kullanıcı, yanıtsız soruda hazırlanan konuşmayı WhatsApp’ta açabilir.
