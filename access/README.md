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

## Android

GitHub Actions’ta `PROFILX_ACCESS_ORIGIN` depo değişkenine sunucunun tam HTTPS adresini yaz. Ardından **Android APK** iş akışını başlat. Adres APK’ya eklenmemişse açılışta giriş sunucusunun HTTPS adresini gir ve **Kayıt Ol** veya **Giriş Yap** seçeneğine dokun. ProfilX, sunucu yanıt verdikten sonra adresi kaydeder. Giriş sunucusuna bağlanılamadığında **Sunucu adresini değiştir** düğmesiyle adresi düzeltebilirsin. İş akışı debug imzalı bir APK üretir. Mevcut kullanıcı APK’sının üzerine kurulan sürümü önceki dağıtımın anahtarıyla imzala.
