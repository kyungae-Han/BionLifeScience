(function () {
  'use strict';

  var MAX_BYTES = 20 * 1024 * 1024;              // 20MB
  var OK_EXT = ['jpg', 'jpeg', 'png', 'pdf', 'zip'];

  function $(sel, root) { return (root || document).querySelector(sel); }

  /** 이 요소가 속한 고객문의 폼. 없으면 null */
  function formOf(el) {
    return (el && el.closest) ? el.closest('form#contactForm') : null;
  }

  /** 화면 안의 고객문의 폼 전부 */
  function allForms() {
    return document.querySelectorAll('form#contactForm');
  }

  function msg(key, fallback) {
    return (window.I18N && window.I18N[key]) || fallback;
  }

  function prettySize(bytes) {
    if (bytes < 1024) { return bytes + 'B'; }
    if (bytes < 1024 * 1024) { return Math.round(bytes / 1024) + 'KB'; }
    return (bytes / (1024 * 1024)).toFixed(1) + 'MB';
  }

  function ext(name) {
    var i = name.lastIndexOf('.');
    return i < 0 ? '' : name.slice(i + 1).toLowerCase();
  }

  function paintChip(form) {
    if (!form) { return; }
    var input = $('#template-contactform-file', form);
    var chip = $('#cfChip', form);
    if (!input || !chip) { return; }

    var f = input.files && input.files[0];
    if (!f) {
      chip.hidden = true;
      return;
    }
    $('.cf-chip__name', chip).textContent = f.name;
    $('.cf-chip__size', chip).textContent = prettySize(f.size);
    chip.hidden = false;
  }

  function checkFile(input) {
    var f = input.files && input.files[0];
    if (!f) { return true; }

    if (OK_EXT.indexOf(ext(f.name)) < 0) {
      alert(msg('contactExt', 'jpg, jpeg, png, pdf, zip 만 올릴 수 있습니다.'));
      input.value = '';
      return false;
    }
    if (f.size > MAX_BYTES) {
      alert(msg('contactSize', '1회 업로드 가능 용량은 20MB입니다.'));
      input.value = '';
      return false;
    }
    return true;
  }

  // ── 동의 체크 → 전송 단추 ──────────────────────────────────────────
  function syncSendButton() {
    var forms = allForms();
    for (var i = 0; i < forms.length; i++) {
      var chk = $('#policyCheck', forms[i]);
      var btn = $('#contactBtn', forms[i]);
      if (chk && btn) { btn.disabled = !chk.checked; }
    }
  }

  if (window.MutationObserver) {
    new MutationObserver(function () { syncSendButton(); })
      .observe(document.documentElement, { childList: true, subtree: true });
  }
  document.addEventListener('DOMContentLoaded', syncSendButton);

  document.addEventListener('submit', function (e) {
    var form = e.target;
    if (!form || form.id !== 'contactForm') { return; }
    var chk = $('#policyCheck', form);
    if (chk && !chk.checked) {
      e.preventDefault();
      alert(msg('contactConsent', '개인정보의 수집 및 이용에 동의해 주세요.'));
      chk.focus();
    }
  });

  document.addEventListener('change', function (e) {
    if (!e.target) { return; }
    var form = formOf(e.target);

    if (e.target.id === 'policyCheck') {
      var btn = form ? $('#contactBtn', form) : null;
      if (btn) { btn.disabled = !e.target.checked; }
    }
    if (e.target.id === 'template-contactform-file') {
      checkFile(e.target);
      paintChip(form);
    }
  });

  // ── 첨부 지우기 ───────────────────────────────────────────────────
  document.addEventListener('click', function (e) {
    var x = e.target.closest ? e.target.closest('.cf-chip__x') : null;
    if (x) {
      var form = formOf(x);
      var input = form ? $('#template-contactform-file', form) : null;
      if (input) { input.value = ''; }
      paintChip(form);
      return;
    }

    var policy = e.target.closest ? e.target.closest('#cfOpenPolicy') : null;
    if (policy) {
      var pb = document.getElementById('mainOpenPolicy');
      if (pb) { pb.click(); }
      else { window.open('/front/company/privacy-policy', '_blank'); }
      return;
    }
    var terms = e.target.closest ? e.target.closest('#cfOpenTerms') : null;
    if (terms) {
      var tb = document.querySelector('.mainOpenTerms');
      if (tb) { tb.click(); }
      else { window.open('/front/company/terms', '_blank'); }
    }
  });

  function overDrop(e) {
    var drop = e.target.closest ? e.target.closest('#cfDrop') : null;
    if (!drop) { return null; }
    e.preventDefault();
    return drop;
  }

  document.addEventListener('dragover', function (e) {
    var drop = overDrop(e);
    if (drop) { drop.classList.add('is-over'); }
  });

  document.addEventListener('dragleave', function (e) {
    var drop = overDrop(e);
    if (drop) { drop.classList.remove('is-over'); }
  });

  document.addEventListener('drop', function (e) {
    var drop = overDrop(e);
    if (!drop) { return; }
    drop.classList.remove('is-over');

    var form = formOf(drop);
    var input = form ? $('#template-contactform-file', form) : null;
    var files = e.dataTransfer && e.dataTransfer.files;
    if (!input || !files || !files.length) { return; }

    if (files.length > 1) { alert(msg('contactOne', '첨부는 한 개만 됩니다. 첫 번째 파일만 넣었습니다.')); }

    var dt = new DataTransfer();
    dt.items.add(files[0]);
    input.files = dt.files;

    checkFile(input);
    paintChip(form);
  });
})();
