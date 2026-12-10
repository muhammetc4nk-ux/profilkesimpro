(() => {
  const panel = document.getElementById('support-assistant');
  const form = document.getElementById('support-form');
  const transcript = document.getElementById('support-transcript');
  const handoff = document.getElementById('support-whatsapp');
  const history = [];
  const contact = 'https://wa.me/905302668452';
  function updateHandoff() {
    const identity = [panel.dataset.name && 'Ad soyad: ' + panel.dataset.name,
      panel.dataset.email && 'Kayıtlı Gmail: ' + panel.dataset.email].filter(Boolean);
    const text = ['OptiProfil canlı destek', ...identity, ...history].join('\n');
    handoff.href = contact + '?text=' + encodeURIComponent(text);
  }
  function answer(question) {
    if (/ücret|fiyat|abonelik|ödeme|kaç tl|aidat/.test(question)) {
      return 'OptiProfil abonelik ücreti aylık 1.000 TL. Ödeme ve aktivasyon için WhatsApp’ta devam edebilirsiniz.';
    }
    if (/kayıt|onay|giriş|hesap|şifre/.test(question)) {
      return 'Kayıt formunu doldurduktan sonra Gmail adresinizi doğrulayın. Erişimin açılması için yönetici onayı gerekir. Başvurunuz için WhatsApp’ta devam edebilirsiniz.';
    }
    return 'Bu konuda destek ekibine yazabilirsiniz. WhatsApp’ta devam et düğmesi konuşmayı mesaj taslağına ekler.';
  }
  form.addEventListener('submit', event => {
    event.preventDefault();
    const input = form.elements.question;
    const question = input.value.trim();
    if (!question) return;
    const reply = answer(question.toLocaleLowerCase('tr-TR'));
    for (const line of ['Siz: ' + question, 'Asistan: ' + reply]) {
      history.push(line);
      const item = document.createElement('li');
      item.textContent = line;
      transcript.append(item);
    }
    updateHandoff();
    form.reset();
    input.focus();
  });
  updateHandoff();
  form.elements.question.addEventListener('input', () => {
    updateHandoff();
    const draft = form.elements.question.value.trim();
    if (draft) handoff.href += encodeURIComponent('\nSiz: ' + draft);
  });
})();
