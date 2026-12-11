(() => {
  const panel = document.getElementById('support-assistant');
  const form = document.getElementById('support-form');
  const transcript = document.getElementById('support-transcript');
  const handoff = document.getElementById('support-whatsapp');
  const delivery = document.getElementById('support-delivery');
  const history = [];
  const contact = handoff.href;
  let sending = false;

  const topics = [
    [/^(merhaba|selam|ne sorabilirim)[!.? ]*$/, 'Merhaba! Kayıt, abonelik, rehber, sohbet, çizim ve güncelleme konularında yardımcı olabilirim.'],
    [/ucret|fiyat|abonelik|odeme|kac tl|aidat/, 'ProfilX aboneliği aylık 1.000 TL. Hesabım ekranından erişim sürenizi kontrol edebilirsiniz.'],
    [/yonetici.*onay|onay.*bekl|yetki bek|erisim suresi/, 'Gmail doğrulandıktan sonra uygulama erişimi yönetici onayıyla açılır. Hesabım ekranı etkin olan erişim sürenizi gösterir.'],
    [/sifre|parola/, 'Şifre en az 12 karakter olmalı ve büyük harf, küçük harf ve rakam içermeli. Girişte doğru Gmail hesabını seçtiğinizi kontrol edin.'],
    [/dogrulama|kod.*gel|gmail.*kod/, 'Sekiz haneli doğrulama kodu kayıt sırasında Gmail adresinize gelir. Gelen kutusunu ve Spam klasörünü kontrol edin. Kodun süresi dolduysa kayıt işlemini yeniden başlatın.'],
    [/kayit|uye ol|nasil.*giris|oturum ac/, 'Kayıt Ol ekranında firma adınızı, adınızı, soyadınızı ve Gmail adresinizi girin. Gmail’e gelen kodu doğruladıktan sonra yönetici onayını bekleyin.'],
    [/rehber|telefon.*kisi|kisi.*senkron|whatsapp.*numara/, 'Android ana menüsünde Telefonumdaki Kişiler → Telefonumdaki kişileri senkronize et seçeneğini açın. Rehber iznini verdikten sonra bir kişinin numarasına dokunarak WhatsApp sohbetini açabilirsiniz.'],
    [/engel|kim.*mesaj|mesaj.*izin/, 'Sohbet → Ayarlar bölümünde özel mesaj iznini Arkadaşlarım veya Herkes olarak seçebilirsiniz. Bir kişinin profilindeki Engelle düğmesini kullanabilir, engeli Ayarlar bölümünden kaldırabilirsiniz.'],
    [/durum|yesil halka|yesil yuvarlak/, 'Sohbet → Durum bölümünde yazı, fotoğraf veya video paylaşabilirsiniz. Bir kişinin yeşil halkalı profil fotoğrafına dokunarak görünür durumunu açabilirsiniz.'],
    [/bildirim/, 'Telefonunuzda ProfilX bildirim iznini açın. Sohbet → Ayarlar bölümünde özel ve grup mesajlarıyla aramaların sessiz ayarlarını ayrı ayrı kontrol edebilirsiniz.'],
    [/guncel|apk|surum/, 'Android’de yeni sürüm bildirimi geldiğinde bildirime dokunun. İndirme bittiğinde kurulumu tamamlayın. Güncelleme gecikirse internet bağlantısını ve Android bildirim iznini kontrol edin.'],
    [/olcu al|kapi.*ciz|sablon|hazir.*ciz/, 'Ölçü Al ekranında Hazır çizim listesinden bir şablon seçip Görsel ekle’ye dokunun. Çizim alanında iki karşı köşe seçin veya bir köşeden diğerine sürükleyin.'],
    [/giyotin|tambalkon|surme sistemi|plise|3b|3 boyut/, 'Ana menüde Giyotin Çizimi, Tambalkon Çizimi, Sürme Sistemleri ve Plise Sineklik Çizimi girişleri bulunur. 3B proje ve montaj için Projeler ve Montaj 3B Çizim’i açın.'],
    [/kesim.*(hesap|plan)|fire|kerf|testere payi/, 'Profil kesim optimizasyonunda ham boyu, testere payını, kesilecek boyları ve adetleri girip kesim planını oluşturabilirsiniz.'],
    [/cihaz limiti|telefon degis|cihaz.*(sinir|sifir)/, 'Hesabım ekranında hesabınızın cihaz sınırı görünür. Eski bir cihazın bağlantısı kaldırılacaksa erişim yöneticisi cihazları sıfırlayabilir.'],
    [/gecmis|eski.*(islem|cizim)|kayitli.*(islem|cizim)/, 'Ana menüde Geçmiş bölümünü açıp kayıtları arayabilirsiniz. Geçmişin tümünü sil düğmesi ayrı bir onay ister.'],
  ];

  function answer(question) {
    const folded = question.toLocaleLowerCase('tr-TR').normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '').replace(/ı/g, 'i');
    if (/temsilci|canli gorevli|yoneticiye (yaz|ilet)|destek ekibine (yaz|ilet)/.test(folded)) return '';
    const results = topics.filter(([match]) => match.test(folded)).map(([, reply]) => reply);
    return results.slice(0, 2).join(' ').slice(0, 600);
  }

  function append(role, value) {
    history.push({role, text: value});
    const item = document.createElement('li');
    item.textContent = (role === 'user' ? 'Siz: ' : 'Asistan: ') + value;
    transcript.append(item);
  }

  function updateDraft() {
    const identity = [panel.dataset.name && 'Ad soyad: ' + panel.dataset.name,
      panel.dataset.email && 'Kayıtlı Gmail: ' + panel.dataset.email].filter(Boolean);
    const messages = history.map(({role, text}) => (role === 'user' ? 'Siz: ' : 'Asistan: ') + text);
    const text = ['ProfilX canlı destek', ...identity, ...messages].join('\n');
    handoff.href = contact + '?text=' + encodeURIComponent(text);
  }

  async function sendToSupport() {
    delivery.textContent = 'Destek talebi gönderiliyor…';
    try {
      const response = await fetch('/api/support-handoff', {
        method: 'POST', headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({messages: history}),
      });
      if (!response.ok) throw Error();
      delivery.textContent = 'Destek talebiniz WhatsApp üzerinden gönderime alındı.';
    } catch {
      delivery.textContent = 'Doğrudan gönderim tamamlanamadı. Konuşmayı WhatsApp’ta açabilirsiniz.';
      handoff.hidden = false;
    }
  }

  form.addEventListener('submit', async event => {
    event.preventDefault();
    if (sending) return;
    const input = form.elements.question;
    const question = input.value.trim();
    if (!question || history.length >= 24) return;
    const reply = answer(question);
    append('user', question);
    append('assistant', reply || 'Bu soru için doğrulanmış bir yanıtım yok. Destek ekibine iletebilirsiniz.');
    handoff.hidden = true;
    delivery.textContent = '';
    updateDraft();
    input.value = '';
    if (!reply && form.elements.forward?.checked) {
      sending = true;
      form.querySelector('button').disabled = true;
      await sendToSupport();
      sending = false;
    } else if (!reply) {
      handoff.hidden = false;
    }
    const full = history.length >= 24;
    form.querySelector('button').disabled = full;
    if (full) {
      input.disabled = true;
      delivery.textContent += ' Yeni bir görüşme için sayfayı yenileyin.';
    } else input.focus();
  });
})();
