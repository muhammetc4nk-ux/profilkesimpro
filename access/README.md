# ProfilX giriş sunucusu

Kullanıcı kendi Gmail adresiyle kayıt olur, ProfilX için bir şifre oluşturur ve e-postayla gelen kodu girer. Yönetici **Hesabım → Erişim yönetimi** ekranından Gmail adresini onaylayınca çizim ve imalat alanları açılır. Yönetici erişimi kaldırabilir veya cihaz bağını sıfırlayabilir.

Her hesap tek Android kurulumu veya tek PC tarayıcı profiline bağlanır. Aynı cihazdaki oturum korunur. Yeni cihaza geçmek için yönetici eski bağı sıfırlar. Eski çevrimdışı sürümler ve önceden indirilmiş dosyalar uzaktan kilitlenemez.

## Sunucu ve PC

GitHub Actions çıktılarından `ProfilX-PC` paketini al. Giriş için ayrılmış bir HTTPS alan adını sunucuya yönlendir. `.env.example` dosyasını `.env` adıyla kopyalayıp alan adını, yönetici Gmail adresini ve SMTP gönderici ayarlarını gir. `.env` dosyasını özel tut.

```sh
docker compose up -d --build
```

PC’de HTTPS adresini Edge veya Chrome ile aç. Mevcut tarayıcıda saklanan eski çevrimdışı HTML taslakları yeni adrese kendiliğinden taşınmaz.

Yetkili sunucu oturumundan erişim listesine e-posta da eklenebilir.

```sh
docker compose exec profilx python3 server.py approve kullanici@gmail.com
```

## GitHub deposundan buluta kurulum

GitHub deposunun kökündeki `Dockerfile` giriş servisini ve PC arayüzünü birlikte derler. Render’da bu depodan **Docker Web Service** oluştur. Kalıcı diski `/var/data` konumuna bağla ve tek servis örneği kullan. Hesaplar, onaylar ve cihaz bağları `/var/data/profilx` altında tutulur.

Sağlık kontrolü yolu olarak `/login` kullan. Render kendi HTTPS adresini sağlar. Özel alan adı kullanıyorsan `PROFILX_ORIGIN` değerini o adresle ayarla. Diğer sağlayıcılarda bu değişkeni doğrudan ayarla.

Yönetici adresini `PROFILX_OWNER_GMAIL` olarak ekle. Doğrulama e-postası için `PROFILX_SMTP_HOST`, `PROFILX_SMTP_PORT`, `PROFILX_SMTP_FROM`, `PROFILX_SMTP_USER` ve `PROFILX_SMTP_PASSWORD` değerlerini sunucunun ortam değişkenlerinde sakla. Render’da kalıcı disk ve bu servisin kullandığı SMTP bağlantısı için ücretli bir servis gerekir.

## Android

GitHub Actions’ta `PROFILX_ACCESS_ORIGIN` depo değişkenine sunucunun tam HTTPS adresini yaz. Ardından **Android APK** iş akışını başlat. Yeni kullanıcı **Kayıt Ol**, kayıtlı kullanıcı **Giriş Yap** seçeneğini kullanır. Android paketinde bağlantı adresi GitHub Actions derleme ayarından alınır. İş akışı debug imzalı bir APK üretir. Mevcut kullanıcı APK’sının üzerine kurulan sürümü önceki dağıtımın anahtarıyla imzala.
