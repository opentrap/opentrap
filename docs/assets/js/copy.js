(function () {
  'use strict';
  document.querySelectorAll('pre.copy button').forEach(function (button) {
    button.addEventListener('click', function () {
      var code = button.parentNode.querySelector('code');
      if (!code) { return; }
      if (!navigator.clipboard || !navigator.clipboard.writeText) {
        button.textContent = 'Select to copy';
        return;
      }
      navigator.clipboard.writeText(code.textContent).then(function () {
        button.textContent = 'Copied';
        window.setTimeout(function () { button.textContent = 'Copy'; }, 1500);
      }).catch(function () {
        button.textContent = 'Select to copy';
      });
    });
  });
})();
