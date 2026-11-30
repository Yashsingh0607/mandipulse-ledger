/* Look and feel only: the big mic button moves the cursor into the "Deal bolo" box,
   where Wispr Flow (or the keyboard) types. The app itself records no audio. */
(function () {
  var wave = document.getElementById('wave');
  var mic = document.getElementById('mic');
  var box = document.getElementById('deal-text');
  if (wave) {
    var html = '';
    for (var i = 0; i < 31; i++) {
      html += '<i style="--i:' + i + '"></i>';
    }
    wave.innerHTML = html;
  }
  if (mic && box) {
    mic.addEventListener('click', function () {
      box.focus();
      box.scrollIntoView({ behavior: 'smooth', block: 'center' });
    });
  }
})();

/* Produce chips: tap to add "10 kilo <maal> 20 rupaye kilo" to the box (sample numbers, easy to change). */
(function () {
  var box = document.getElementById('deal-text');
  var wrap = document.getElementById('produce');
  if (!box || !wrap) return;
  wrap.addEventListener('click', function (e) {
    var b = e.target.closest('button[data-item]');
    if (!b) return;
    var phrase = '10 kilo ' + b.getAttribute('data-item') + ' 20 rupaye kilo';
    var cur = box.value.replace(/[\s,]+$/, '');
    box.value = cur ? cur + ', ' + phrase : phrase;
    box.focus();
    box.setSelectionRange(box.value.length, box.value.length);
  });
})();
