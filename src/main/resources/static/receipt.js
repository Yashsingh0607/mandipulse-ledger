/* Receipt: pure functions that turn a deal view from the server into HTML or plain text.
   Kept separate from app.js so receipt generation never touches parsing or maths. */
(function () {
  'use strict';

  var DISCLAIMER = 'Yeh record sirf yaad ke liye hai, kanooni saboot nahi. Payment nahi hota.';
  var DISCLAIMER_HI = 'यह रिकॉर्ड सिर्फ़ याद के लिए है, क़ानूनी सबूत नहीं। भुगतान नहीं होता।';

  var STATUS = {
    WAITING_BOTH: ['दोनों की पुष्टि बाकी', 'Waiting for buyer and seller'],
    WAITING_BUYER: ['खरीदार की पुष्टि बाकी', 'Waiting for buyer'],
    WAITING_SELLER: ['विक्रेता की पुष्टि बाकी', 'Waiting for seller'],
    CONFIRMED: ['पुष्ट', 'Confirmed'],
    DISPUTED: ['विवादित', 'Disputed']
  };

  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  function money(v) {
    return '₹' + Number(v).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  }

  function plain(v) {
    return Number(v).toLocaleString('en-IN', { maximumFractionDigits: 3 });
  }

  function stamp(iso) {
    var d = new Date(iso);
    return isNaN(d) ? '' : d.toLocaleString('en-IN');
  }

  function statusLabel(code) {
    var s = STATUS[code] || [code, code];
    return s[0] + ' / ' + s[1];
  }

  function html(view) {
    var v = view.current, t = v.totals;
    var rows = t.lines.map(function (l) {
      return '<tr><td>' + esc(l.name) + '</td><td class="num">' + plain(l.quantity) + ' ' + esc(l.unit) +
        '</td><td class="num">' + money(l.rate) + '</td><td class="num">' + money(l.amount) + '</td></tr>';
    }).join('');

    var extra = '';
    if (Number(t.discount) > 0) {
      extra += '<tr><td colspan="3">छूट / Discount</td><td class="num">- ' + money(t.discount) + '</td></tr>';
    }
    if (Number(t.owed) > 0) {
      extra += '<tr><td colspan="3">पिछला बकाया (जोड़ा) / Earlier balance owed (added)</td><td class="num">+ ' + money(t.owed) + '</td></tr>';
    }
    if (Number(t.paid) > 0) {
      extra += '<tr><td colspan="3">पहले दिया (घटाया) / Earlier amount paid (deducted)</td><td class="num">- ' + money(t.paid) + '</td></tr>';
    }

    var dispute = '';
    var m = v.mismatches || {};
    if (v.status === 'DISPUTED') {
      dispute = '<p><b>विवादित / Disputed:</b> ' +
        Object.keys(m).map(function (r) { return esc(r) + ' = ' + money(m[r].expectedAmount); }).join(', ') +
        ' (record: ' + money(t.payable) + '). Koi faisla nahi / No verdict.</p>';
    }

    return '<div class="receipt" id="receipt">' +
      '<h3>रसीद / Receipt</h3>' +
      '<div class="meta">Deal ' + esc(view.id) + ' · Version ' + v.number + ' · ' + esc(stamp(v.createdAt)) + '</div>' +
      '<table><thead><tr><th>सामान / Item</th><th class="num">मात्रा / Qty</th>' +
      '<th class="num">दर / Rate</th><th class="num">रकम / Amount</th></tr></thead><tbody>' +
      rows + extra +
      '<tr class="total"><td colspan="3">कुल देय / Total payable</td><td class="num">' + money(t.payable) + '</td></tr>' +
      '</tbody></table>' +
      '<p><b>स्थिति / Status:</b> ' + esc(statusLabel(v.status)) + '</p>' + dispute +
      '<p class="note">' + esc(DISCLAIMER_HI) + '<br>' + esc(DISCLAIMER) + '</p></div>';
  }

  function text(view) {
    var v = view.current, t = v.totals, lines = [];
    lines.push('MandiPulse Ledger - Receipt (Deal ' + view.id + ', v' + v.number + ')');
    t.lines.forEach(function (l) {
      lines.push(plain(l.quantity) + ' ' + l.unit + ' ' + l.name + ' x ' + money(l.rate) + ' = ' + money(l.amount));
    });
    if (Number(t.discount) > 0) lines.push('Discount: -' + money(t.discount));
    if (Number(t.owed) > 0) lines.push('Earlier balance owed: +' + money(t.owed));
    if (Number(t.paid) > 0) lines.push('Earlier amount paid: -' + money(t.paid));
    lines.push('Total payable: ' + money(t.payable));
    lines.push('Status: ' + (STATUS[v.status] ? STATUS[v.status][1] : v.status));
    lines.push(DISCLAIMER);
    return lines.join('\n');
  }

  window.Receipt = { html: html, text: text, disclaimer: DISCLAIMER };
})();
