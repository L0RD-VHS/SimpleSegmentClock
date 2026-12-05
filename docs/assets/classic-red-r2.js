/* Classic seven-segment preview. Only the optional local-time mode schedules work. */
(function () {
  'use strict';
  var controls = document.getElementById('modes');
  var face = document.getElementById('face');
  if (!controls || !face) return;
  var digits = face.querySelectorAll('.digit');
  var title = document.getElementById('clock-face-title');
  var localInput = controls.querySelector('input[value="local"]');
  if (!localInput || !title || digits.length !== 4) return;
  var masks = [63, 6, 91, 79, 102, 109, 125, 7, 127, 111];
  var timer = null;
  function stopTimer() {
    if (timer !== null) { clearTimeout(timer); timer = null; }
  }
  function draw(numberText) {
    for (var i = 0; i < 4; i++) {
      var n = Number(numberText.charAt(i));
      var group = digits[i];
      if (group.getAttribute('data-value') === String(n)) continue;
      var pieces = group.querySelectorAll('polygon');
      for (var s = 0; s < pieces.length; s++) {
        pieces[s].setAttribute('visibility', (masks[n] & (1 << s)) ? 'visible' : 'hidden');
      }
      var x = n === 1 ? -40 : n === 3 || n === 7 ? -3.5 : 0;
      group.setAttribute('transform', 'translate(' + x + ' ' + (n === 7 ? 8.5 : 0) + ')');
      group.setAttribute('data-value', String(n));
    }
    title.textContent = numberText.slice(0, 2) + ':' + numberText.slice(2) + ' — classic red seven-segment clock';
  }
  function pair(n) { return (n < 10 ? '0' : '') + n; }
  function refresh() {
    stopTimer();
    if (!localInput.checked) { draw('2048'); return; }
    var now = new Date();
    draw(pair(now.getHours()) + pair(now.getMinutes()));
    if (!document.hidden) timer = setTimeout(refresh, 60000 - (now.getTime() % 60000));
  }
  controls.addEventListener('change', refresh);
  document.addEventListener('visibilitychange', refresh);
  window.addEventListener('pageshow', refresh);
  window.addEventListener('pagehide', stopTimer);
  controls.removeAttribute('hidden');
  refresh();
}());
