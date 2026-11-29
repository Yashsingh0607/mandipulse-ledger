/* MandiPulse Ledger screen. All parsing, maths, versions and confirmations live on the server;
   this file only shows them and sends the vendor's edits back. */
(function () {
  'use strict';

  var $ = function (sel, root) { return (root || document).querySelector(sel); };

  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }
  function fmt(v) {
    return v == null || v === '' ? '' : Number(v).toLocaleString('en-IN', { maximumFractionDigits: 3 });
  }
  function money(v) {
    return '₹' + Number(v).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  }

  var PRESETS = [
    { label: 'A · Pyaaz: correction + adjust',
      text: '40 kilo pyaaz 28 rupaye kilo ke bhaav se... nahi, 26.50 final... pichle 300 adjust kar dena.' },
    { label: 'B · Tamatar: dedh kilo + discount',
      text: 'dedh kilo tamatar 40 rupaye kilo, 5 rupaye discount.' },
    { label: 'C · Aloo + lahsun + baaki',
      text: '10 kilo aloo 20 rupaye kilo, 5 kilo lahsun 120 rupaye kilo, pichla 200 baaki hai.' }
  ];

  var STATUS = {
    WAITING_BOTH: 'Buyer aur Seller dono ka intezaar',
    WAITING_BUYER: 'Buyer ka intezaar',
    WAITING_SELLER: 'Seller ka intezaar',
    CONFIRMED: 'Confirmed',
    DISPUTED: 'Disputed',
    SUPERSEDED: 'Purana version'
  };

  var DIR_LABEL = { OWED: 'Buyer ko dena baaki hai', PAID: 'Buyer de chuka hai' };

  var state = { deal: null, dealId: null, view: null };

  // ---------------------------------------------------------------- helpers

  function fv() { return { value: null, superseded: [], uncertain: false }; }
  function blankItem() { return { name: '', unit: 'kilo', quantity: fv(), rate: fv() }; }
  function blankAdj() { return { amount: fv(), direction: 'UNSET' }; }

  function getPath(obj, parts) {
    return parts.reduce(function (o, k) { return o == null ? o : o[k]; }, obj);
  }
  function setPath(obj, path, value) {
    var parts = path.split('.');
    var parent = getPath(obj, parts.slice(0, -1));
    if (parent) parent[parts[parts.length - 1]] = value;
  }

  function api(path, method, body) {
    return fetch('/api' + path, {
      method: method || 'GET',
      headers: { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body)
    }).then(function (res) {
      return res.text().then(function (txt) {
        var data = null;
        try { data = txt ? JSON.parse(txt) : null; } catch (e) { data = null; }
        if (!res.ok) {
          var err = new Error((data && data.message) || 'Error ' + res.status);
          err.errors = (data && data.errors) || [err.message];
          throw err;
        }
        return data;
      });
    });
  }

  function showMessage(lines, info) {
    var box = $('#msg');
    var list = Array.isArray(lines) ? lines : [lines];
    box.className = info ? 'info' : '';
    box.innerHTML = list.length === 1 ? esc(list[0]) : '<ul>' + list.map(function (l) { return '<li>' + esc(l) + '</li>'; }).join('') + '</ul>';
    box.hidden = false;
    box.scrollIntoView({ block: 'nearest' });
  }
  function clearMessage() { $('#msg').hidden = true; }
  function showError(e) { showMessage((e && e.errors && e.errors.length) ? e.errors : [(e && e.message) || 'Kuch galat ho gaya']); }

  function speak(text) {
    if (!text || !('speechSynthesis' in window)) return false;
    try {
      window.speechSynthesis.cancel();
      var u = new SpeechSynthesisUtterance(text);
      var voices = window.speechSynthesis.getVoices() || [];
      var hi = voices.filter(function (v) { return /^hi/i.test(v.lang); })[0];
      var en = voices.filter(function (v) { return /^en-IN/i.test(v.lang); })[0];
      if (hi) { u.voice = hi; u.lang = hi.lang; }
      else if (en) { u.voice = en; u.lang = en.lang; }
      else { u.lang = 'hi-IN'; }
      window.speechSynthesis.speak(u);
      return true;
    } catch (e) { return false; }
  }

  // ---------------------------------------------------------------- editor

  function history(f) {
    if (!f || !f.superseded || !f.superseded.length) return '';
    return f.superseded.map(function (v) { return '<s>' + esc(fmt(v)) + '</s>'; }).join(' ') + ' → ';
  }

  function numInput(path, f, label, required) {
    return '<div class="field"><label>' + label + '</label><div class="history">' + history(f) + '</div>' +
      '<input inputmode="decimal" data-path="' + path + '" data-num="1"' + (required ? ' data-req="1"' : '') +
      ' class="' + (f && f.uncertain ? 'amber' : '') + '" value="' + esc(f && f.value != null ? f.value : '') + '"></div>';
  }

  function itemHtml(it, i) {
    return '<div class="item"><div class="grid">' +
      '<div class="field wide"><label>Naam</label><input data-path="items.' + i + '.name" data-req="name" value="' + esc(it.name) + '"></div>' +
      numInput('items.' + i + '.quantity.value', it.quantity, 'Quantity', true) +
      '<div class="field"><label>Unit</label><div class="history"></div><input data-path="items.' + i + '.unit" value="' + esc(it.unit) + '"></div>' +
      numInput('items.' + i + '.rate.value', it.rate, 'Rate (₹ per unit, final)', true) +
      '</div><div class="row"><button type="button" class="small danger" data-act="rm-item" data-i="' + i + '">Item hatayein</button></div></div>';
  }

  function adjHtml(a, i) {
    var amount = a.amount && a.amount.value != null ? a.amount.value : '';
    var dir = a.direction === 'UNSET' || !a.direction
      ? '<div class="question"><p>Pichla ₹' + esc(fmt(amount) || '?') + ': buyer ko dena baaki hai, ya buyer de chuka hai?</p>' +
        '<div class="row"><button type="button" data-act="dir" data-i="' + i + '" data-dir="OWED">Buyer ko dena baaki hai</button>' +
        '<button type="button" data-act="dir" data-i="' + i + '" data-dir="PAID">Buyer de chuka hai</button></div></div>'
      : '<p class="chosen">' + esc(DIR_LABEL[a.direction]) + ' <button type="button" class="small" data-act="dir" data-i="' + i + '" data-dir="UNSET">Badlein</button></p>';
    return '<div class="adj">' + numInput('adjustments.' + i + '.amount.value', a.amount, 'Pichla hisaab (₹)', true) + dir +
      '<div class="row"><button type="button" class="small danger" data-act="rm-adj" data-i="' + i + '">Hatayein</button></div></div>';
  }

  function renderEditor() {
    var d = state.deal, el = $('#editor');
    el.hidden = false;
    el.innerHTML =
      '<h2>Samjha hua deal <small>(sab kuch badal sakte hain)</small></h2>' +
      '<div class="raw"><b>Original:</b> ' + esc(d.rawText || '(haath se bhara)') + '</div>' +
      d.warnings.map(function (w) { return '<p class="warn">⚠ ' + esc(w) + '</p>'; }).join('') +
      '<div>' + d.items.map(itemHtml).join('') + '</div>' +
      '<button type="button" class="small" data-act="add-item">+ Item jodein</button>' +
      '<div class="field" style="margin-top:12px">' + numInput('discount.value', d.discount, 'Discount (₹, optional)', false) + '</div>' +
      '<div>' + d.adjustments.map(adjHtml).join('') + '</div>' +
      '<button type="button" class="small" data-act="add-adj">+ Pichla hisaab</button>' +
      '<p class="hint">Total tab dikhega jab saari values aur pichle hisaab ki disha tay ho jaye.</p>' +
      '<div class="row"><button type="button" class="big primary" data-act="ok">Theek hai</button></div>';
    markValidity();
  }

  function validNumber(v) {
    return /^\d+(\.\d+)?$/.test(String(v == null ? '' : v).trim()) && parseFloat(v) > 0;
  }

  function markValidity() {
    var inputs = document.querySelectorAll('#editor [data-req]');
    Array.prototype.forEach.call(inputs, function (inp) {
      var bad = inp.dataset.req === 'name' ? !inp.value.trim() : !validNumber(inp.value);
      inp.classList.toggle('bad', bad);
    });
  }

  function cleanDeal() {
    var c = JSON.parse(JSON.stringify(state.deal));
    var fix = function (f) { if (f && (f.value === '' || f.value === undefined)) f.value = null; };
    c.items.forEach(function (i) { fix(i.quantity); fix(i.rate); });
    fix(c.discount);
    c.adjustments.forEach(function (a) { fix(a.amount); });
    return c;
  }

  // ---------------------------------------------------------------- deal card

  function renderDeal() {
    var view = state.view, v = view.current, t = v.totals, el = $('#deal');
    el.hidden = false;
    var rows = t.lines.map(function (l) {
      return '<tr><td>' + esc(l.name) + '</td><td class="num">' + esc(fmt(l.quantity)) + ' ' + esc(l.unit) +
        '</td><td class="num">' + money(l.rate) + '</td><td class="num">' + money(l.amount) + '</td></tr>';
    }).join('');
    var extra = '';
    if (Number(t.discount) > 0) extra += '<tr><td colspan="3">Discount</td><td class="num">- ' + money(t.discount) + '</td></tr>';
    if (Number(t.owed) > 0) extra += '<tr><td colspan="3">Pichla baaki (jodha)</td><td class="num">+ ' + money(t.owed) + '</td></tr>';
    if (Number(t.paid) > 0) extra += '<tr><td colspan="3">Pichla diya hua (ghataya)</td><td class="num">- ' + money(t.paid) + '</td></tr>';

    var conf = v.confirmations || {}, mism = v.mismatches || {};
    var dispute = '';
    if (v.status === 'DISPUTED') {
      dispute = '<div class="dispute"><p><b>Disputed.</b> Record: ' + money(t.payable) + '</p>' +
        Object.keys(mism).map(function (r) { return '<p>' + esc(r) + ' ke hisaab se: ' + money(mism[r].expectedAmount) + '</p>'; }).join('') +
        '<p>App kisi ka paksh nahi leta. Baat karke naya version banayein.</p></div>';
    }

    function confirmBtn(role, label) {
      var done = !!conf[role];
      return '<button type="button" class="big' + (done ? '' : ' primary') + '" data-act="confirm" data-role="' + role + '"' +
        (done ? ' disabled' : '') + '>' + (done ? '✓ ' + label.replace(' confirms', ' confirmed') : label) + '</button>';
    }

    el.innerHTML =
      '<h2>Deal ' + esc(view.id) + '</h2>' +
      '<div class="vhead"><span class="badge" id="version-badge">Version ' + v.number + '</span>' +
      '<span class="chip ' + esc(v.status) + '" id="status-chip">' + esc(STATUS[v.status] || v.status) + '</span></div>' +
      '<table><thead><tr><th>Item</th><th class="num">Quantity</th><th class="num">Rate</th><th class="num">Amount</th></tr></thead><tbody>' +
      rows + extra + '<tr class="total"><td colspan="3">Kul payable</td><td class="num" id="payable">' + money(t.payable) + '</td></tr></tbody></table>' +
      '<div class="readback" id="readback">' + esc(v.readback) + '</div>' +
      '<div class="row"><button type="button" class="small" data-act="speak">🔊 Dobara suno</button></div>' +
      '<div class="row">' + confirmBtn('BUYER', 'Buyer confirms') + confirmBtn('SELLER', 'Seller confirms') + '</div>' +
      '<div class="mismatch-form">' +
      '<div><label for="mm-role">Mismatch: kaun?</label><select id="mm-role"><option value="BUYER">Buyer</option><option value="SELLER">Seller</option></select></div>' +
      '<div><label for="mm-amount">Unke hisaab se amount (₹)</label><input id="mm-amount" inputmode="decimal"></div>' +
      '<button type="button" class="danger" data-act="mismatch">Mismatch</button></div>' +
      dispute +
      '<div class="row"><button type="button" data-act="edit">Edit karo (naya version)</button>' +
      '<button type="button" class="primary" data-act="receipt">Receipt banao</button></div>' +
      '<ol class="history-list">' + view.history.map(function (h) {
        return '<li>v' + h.number + ' · ' + money(h.payable) + ' · ' + esc(STATUS[h.status] || h.status) + '</li>';
      }).join('') + '</ol>';
  }

  function renderReceipt() {
    var wrap = $('#receipt-wrap');
    wrap.hidden = false;
    var wa = 'https://wa.me/?text=' + encodeURIComponent(window.Receipt.text(state.view));
    wrap.innerHTML = window.Receipt.html(state.view) +
      '<div class="row no-print"><button type="button" class="primary" data-act="print">Print karein</button>' +
      '<a href="' + wa + '" target="_blank" rel="noopener"><button type="button">WhatsApp par bhejein</button></a></div>';
    wrap.scrollIntoView({ block: 'nearest' });
  }

  // ---------------------------------------------------------------- actions

  function resetDeal() {
    state.dealId = null; state.view = null;
    $('#deal').hidden = true; $('#receipt-wrap').hidden = true;
  }

  function parseText() {
    clearMessage();
    var text = $('#deal-text').value;
    if (!text.trim()) { showMessage('Samajh nahi aaya, dobara boliye'); return; }
    api('/parse', 'POST', { text: text }).then(function (deal) {
      resetDeal();
      state.deal = deal;
      if (!deal.items.length) deal.items.push(blankItem());
      renderEditor();
      if (deal.warnings.indexOf('Samajh nahi aaya, dobara boliye') >= 0) {
        showMessage('Samajh nahi aaya, dobara boliye. Text waisa hi hai; aap neeche haath se bhar sakte hain.');
      }
      $('#editor').scrollIntoView({ block: 'nearest' });
    }).catch(showError);
  }

  function manual() {
    clearMessage(); resetDeal();
    state.deal = { rawText: '', items: [blankItem()], discount: fv(), adjustments: [], warnings: [] };
    renderEditor();
  }

  function submitDeal() {
    clearMessage();
    var body = cleanDeal();
    var call = state.dealId
      ? api('/deals/' + state.dealId + '/versions', 'POST', body)
      : api('/deals', 'POST', body);
    call.then(function (view) {
      state.dealId = view.id; state.view = view;
      $('#receipt-wrap').hidden = true;
      renderDeal();
      speak(view.current.readback);
      $('#deal').scrollIntoView({ block: 'nearest' });
    }).catch(showError);
  }

  function act(name, el) {
    var i = el && el.dataset.i !== undefined ? Number(el.dataset.i) : -1;
    switch (name) {
      case 'parse': parseText(); break;
      case 'manual': manual(); break;
      case 'add-item': state.deal.items.push(blankItem()); renderEditor(); break;
      case 'rm-item': state.deal.items.splice(i, 1); renderEditor(); break;
      case 'add-adj': state.deal.adjustments.push(blankAdj()); renderEditor(); break;
      case 'rm-adj': state.deal.adjustments.splice(i, 1); renderEditor(); break;
      case 'dir': state.deal.adjustments[i].direction = el.dataset.dir; renderEditor(); break;
      case 'ok': submitDeal(); break;
      case 'speak':
        if (!speak(state.view.current.readback)) showMessage('Is device par awaaz uplabdh nahi. Text padh lein.', true);
        break;
      case 'confirm':
        api('/deals/' + state.dealId + '/confirm', 'POST', { role: el.dataset.role, version: state.view.current.number })
          .then(function (v) { clearMessage(); state.view = v; renderDeal(); }).catch(showError);
        break;
      case 'mismatch': {
        var amount = $('#mm-amount').value.trim().replace(',', '.');
        api('/deals/' + state.dealId + '/mismatch', 'POST', {
          role: $('#mm-role').value, version: state.view.current.number, expectedAmount: amount === '' ? null : amount
        }).then(function (v) { clearMessage(); state.view = v; renderDeal(); }).catch(showError);
        break;
      }
      case 'edit':
        state.deal = JSON.parse(JSON.stringify(state.view.current.deal));
        renderEditor();
        showMessage('Badlav ke baad "Theek hai" dabane par naya version banega aur purani confirmations radd ho jayengi.', true);
        break;
      case 'receipt': renderReceipt(); break;
      case 'print': window.print(); break;
      default: break;
    }
  }

  // ---------------------------------------------------------------- wiring

  document.addEventListener('click', function (e) {
    var el = e.target.closest('[data-act]');
    if (el) act(el.dataset.act, el);
    var preset = e.target.closest('[data-preset]');
    if (preset) {
      $('#deal-text').value = PRESETS[Number(preset.dataset.preset)].text;
      parseText();
    }
  });

  document.addEventListener('input', function (e) {
    var inp = e.target;
    if (!inp.dataset || !inp.dataset.path || !state.deal) return;
    var value = inp.dataset.num ? inp.value.trim().replace(',', '.') : inp.value;
    setPath(state.deal, inp.dataset.path, value);
    var parts = inp.dataset.path.split('.');
    if (parts[parts.length - 1] === 'value') {
      var parent = getPath(state.deal, parts.slice(0, -1));
      if (parent) parent.uncertain = false;
      inp.classList.remove('amber');
    }
    markValidity();
  });

  $('#presets').innerHTML = PRESETS.map(function (p, i) {
    return '<button type="button" data-preset="' + i + '">' + esc(p.label) + '</button>';
  }).join('');

  if ('speechSynthesis' in window) { window.speechSynthesis.getVoices(); }
})();
