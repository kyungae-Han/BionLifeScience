(function () {
  var root = document.documentElement;
  var save = document.getElementById('save');
  var map = document.getElementById('map');
  var ADDR = { ko: map.getAttribute('data-ko'), en: map.getAttribute('data-en') };
  var VCF = save.getAttribute('data-vcf');

  function setLang(lang) {
    root.setAttribute('data-lang', lang);
    root.setAttribute('lang', lang);
    save.setAttribute('href', VCF + (lang === 'en' ? '?lang=en' : '?lang=ko'));
    map.setAttribute('href', ADDR[lang]);
    document.querySelectorAll('.langtoggle button').forEach(function (b) {
      b.setAttribute('aria-pressed', String(b.dataset.set === lang));
    });
    try {
      history.replaceState(null, '', lang === 'en' ? '?lang=en' : location.pathname);
    } catch (e) { /* 주소만 안 바뀔 뿐 명함은 정상 동작한다 */ }
  }

  document.querySelectorAll('.langtoggle button').forEach(function (b) {
    b.addEventListener('click', function () { setLang(b.dataset.set); });
  });

  var q = new URLSearchParams(location.search).get('lang');
  if (q === 'en' || q === 'ko') setLang(q);
  else if (!/^ko/i.test(navigator.language || '')) setLang('en');

  var ua = navigator.userAgent || '';
  var kakao = /KAKAOTALK/i.test(ua);
  if (kakao || /NAVER\(inapp|Instagram|FBAN|FBAV|Line\//i.test(ua)) {
    var box = document.getElementById('inapp');
    box.style.display = 'block';
    document.getElementById('inapp-open').addEventListener('click', function () {
      if (kakao) location.href = 'kakaotalk://web/openExternal?url=' + encodeURIComponent(location.href);
      else copyText(location.href, '주소를 복사했습니다. 브라우저에 붙여넣어 주세요.', 'Link copied. Paste it in your browser.');
    });
  }

  function copyText(text, msgKo, msgEn) {
    var done = function () { alert(root.getAttribute('data-lang') === 'en' ? msgEn : msgKo); };
    if (navigator.clipboard && window.isSecureContext) {
      navigator.clipboard.writeText(text).then(done, function () { legacy(text, done); });
    } else legacy(text, done);
  }
  function legacy(text, done) {
    var ta = document.createElement('textarea');
    ta.value = text; ta.style.position = 'fixed'; ta.style.opacity = '0';
    document.body.appendChild(ta); ta.select();
    try { document.execCommand('copy'); done(); } catch (e) { prompt('', text); }
    document.body.removeChild(ta);
  }

  document.getElementById('copy').addEventListener('click', function () {
    var box = document.getElementById('copy');
    var en = root.getAttribute('data-lang') === 'en';
    var text = en ? box.getAttribute('data-en') : box.getAttribute('data-ko');
    copyText(text, '연락처를 복사했습니다.', 'Contact details copied.');
  });
})();
