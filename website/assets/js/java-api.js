(function () {
  document.addEventListener('click', function (e) {
    var btn = e.target.closest('.copy-btn');
    if (!btn) return;
    var pre = btn.parentElement.querySelector('pre');
    if (pre && navigator.clipboard) navigator.clipboard.writeText(pre.textContent);
    btn.classList.add('copied');
    setTimeout(function () { btn.classList.remove('copied'); }, 1200);
  });

  var toc = document.getElementById('javaApiToc');
  if (!toc) return;
  var sections = Array.from(document.querySelectorAll('.api-main section[id], .api-main header[id]'));
  var ticking = false;
  function highlight() {
    var active = sections[0];
    var line = window.innerHeight * 0.3;
    sections.forEach(function (section) {
      if (section.getBoundingClientRect().top <= line) active = section;
    });
    toc.querySelectorAll('a').forEach(function (a) {
      a.classList.toggle('active', active && a.getAttribute('href') === '#' + active.id);
    });
  }
  window.addEventListener('scroll', function () {
    if (ticking) return;
    ticking = true;
    requestAnimationFrame(function () { ticking = false; highlight(); });
  }, { passive: true });
  highlight();
})();
