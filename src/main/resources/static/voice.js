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
