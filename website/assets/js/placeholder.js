(function () {
  const placeholders = window.FP_PLACEHOLDERS || [];
  const groups = window.FP_PLACEHOLDER_GROUPS || [];
  if (!placeholders.length) return;

  const escapeHtml = (v) =>
    String(v).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const allTokens = (p) => [p.token].concat(p.aliases || []);
  const tokenText = (p) => allTokens(p).join(' / ');

  const sidebarNav = document.getElementById('placeholderSidebarNav');
  const page = document.getElementById('placeholderPage');
  const tocNav = document.getElementById('placeholderTocNav');
  const filter = document.getElementById('placeholderFilter');

  const currentFromUrl = () => {
    const raw = new URLSearchParams(window.location.search).get('p');
    return placeholders.find((p) => p.slug === raw) || placeholders[0];
  };

  function renderSidebar() {
    if (!sidebarNav) return;
    var html = '';
    groups.forEach(function (group) {
      html += '<p class="nav-group">' + escapeHtml(group) + '</p>';
      placeholders.filter((p) => p.group === group).forEach(function (p) {
        html += '<a class="side-item" href="placeholder.html?p=' + encodeURIComponent(p.slug) + '" data-slug="' +
          escapeHtml(p.slug) + '">' +
          '<span class="papi-badge">PAPI</span><span class="side-name">' + escapeHtml(p.name) + '</span></a>';
      });
    });
    sidebarNav.innerHTML = html;
  }

  function filterSidebar() {
    if (!sidebarNav || !filter) return;
    var kw = filter.value.trim().toLowerCase();
    sidebarNav.querySelectorAll('a.side-item[data-slug]').forEach(function (a) {
      var p = placeholders.find((item) => item.slug === a.dataset.slug);
      var text = (p.name + ' ' + tokenText(p) + ' ' + p.summary + ' ' + p.detail).toLowerCase();
      a.style.display = !kw || text.includes(kw) ? '' : 'none';
    });
    sidebarNav.querySelectorAll('.nav-group').forEach(function (h) {
      var next = h.nextElementSibling, any = false;
      while (next && !next.classList.contains('nav-group')) {
        if (next.tagName === 'A' && next.style.display !== 'none') any = true;
        next = next.nextElementSibling;
      }
      h.style.display = any ? '' : 'none';
    });
  }

  function renderToc() {
    if (!tocNav) return;
    var ids = ['overview', 'syntax', 'detail', 'example', 'notes'];
    var labels = { overview: '概述', syntax: '语法', detail: '说明', example: '解析示例', notes: '提示' };
    tocNav.innerHTML = ids.map(function (id) {
      return '<a href="#' + id + '" data-toc="' + id + '">' + labels[id] + '</a>';
    }).join('');
  }

  function pager(p) {
    var i = placeholders.indexOf(p);
    var prev = placeholders[i - 1], next = placeholders[i + 1];
    function link(target, label) {
      if (!target) return '<span></span>';
      return '<a href="placeholder.html?p=' + encodeURIComponent(target.slug) + '">' +
        label + ' ' + escapeHtml(target.name) + '</a>';
    }
    return '<nav class="ep-pager">' + link(prev, '← 上一个') + link(next, '下一个 →') + '</nav>';
  }

  function bindCopy() {
    document.addEventListener('click', function (e) {
      var btn = e.target.closest('.copy-btn');
      if (btn) {
        var source = btn.parentElement.querySelector('pre, code');
        if (source && navigator.clipboard) navigator.clipboard.writeText(source.textContent);
        btn.classList.add('copied');
        setTimeout(function () { btn.classList.remove('copied'); }, 1200);
        return;
      }
      var pageCopy = e.target.closest('.page-copy');
      if (pageCopy && navigator.clipboard) {
        navigator.clipboard.writeText(location.href);
        pageCopy.classList.add('copied');
        setTimeout(function () { pageCopy.classList.remove('copied'); }, 1200);
      }
    });
  }

  function render(p, pushState) {
    if (pushState) history.pushState(null, '', 'placeholder.html?p=' + encodeURIComponent(p.slug));
    document.title = p.name + ' · PlaceholderAPI · FakePlayer CE';

    page.innerHTML =
      '<header class="ep-header" id="overview" data-toc="概述">' +
      '<p class="api-kicker">PlaceholderAPI · ' + escapeHtml(p.group) + '</p>' +
      '<div class="ep-title-row"><h1><code class="ep-bigpath">' + escapeHtml(tokenText(p)) + '</code></h1>' +
      '<button type="button" class="page-copy">复制本页链接</button></div>' +
      '<p class="ep-desc">' + escapeHtml(p.summary) + '</p>' +
      '<p class="context-line">上下文 <code>' + escapeHtml(p.context) + '</code> · 返回 <code>' +
      escapeHtml(p.output) + '</code></p>' +
      '</header>' +

      '<section class="overview-card" id="syntax" data-toc="语法">' +
      '<h2>语法</h2>' +
      '<div class="usage-bar"><code>' + escapeHtml(tokenText(p)) + '</code>' +
      '<button type="button" class="copy-btn">复制</button></div>' +
      (p.aliases && p.aliases.length
        ? '<p class="papi-alias">别名：<code>' + p.aliases.map(escapeHtml).join('</code> / <code>') + '</code></p>'
        : '') +
      '<p class="papi-hint">占位符参数不区分大小写；无法识别时原样返回传入内容。</p>' +
      '</section>' +

      '<section class="overview-card" id="detail" data-toc="说明">' +
      '<h2>作用说明</h2>' +
      '<p class="papi-detail">' + escapeHtml(p.detail) + '</p>' +
      '</section>' +

      '<section class="overview-card" id="example" data-toc="解析示例">' +
      '<h2>解析示例</h2>' +
      '<div class="code-wrap"><pre>' + escapeHtml(p.parse) + '</pre>' +
      '<button type="button" class="copy-btn">复制</button></div>' +
      '<p class="papi-result">结果：<code>' + escapeHtml(p.example) + '</code></p>' +
      '</section>' +

      '<section class="overview-card" id="notes" data-toc="提示">' +
      '<h2>提示</h2>' +
      '<ul class="overview-list">' +
      p.notes.map(function (n) { return '<li>' + escapeHtml(n) + '</li>'; }).join('') +
      '</ul>' +
      '</section>' +

      pager(p);

    if (sidebarNav) {
      sidebarNav.querySelectorAll('a.side-item[data-slug]').forEach(function (a) {
        a.classList.toggle('active', a.dataset.slug === p.slug);
      });
    }
    renderToc();
    highlightToc();
  }

  function highlightToc() {
    if (!tocNav || !page) return;
    var sections = page.querySelectorAll('section[id], header[id]');
    var active = sections[0];
    var line = window.innerHeight * 0.3;
    sections.forEach(function (s) {
      if (s.getBoundingClientRect().top <= line) active = s;
    });
    tocNav.querySelectorAll('a').forEach(function (a) {
      a.classList.toggle('active', active && a.getAttribute('href') === '#' + active.id);
    });
  }

  document.addEventListener('click', function (e) {
    var link = e.target.closest('a.side-item[data-slug], .ep-pager a');
    if (!link) return;
    var href = link.getAttribute('href') || '';
    var m = href.match(/p=([^&]+)/);
    if (!m) return;
    e.preventDefault();
    var p = placeholders.find((item) => item.slug === decodeURIComponent(m[1]));
    if (p) {
      render(p, true);
      window.scrollTo({ top: 0, behavior: 'smooth' });
    }
  });

  window.addEventListener('popstate', function () { render(currentFromUrl(), false); });
  window.addEventListener('scroll', highlightToc, { passive: true });
  if (filter) filter.addEventListener('input', filterSidebar);

  bindCopy();
  renderSidebar();
  render(currentFromUrl(), false);
})();
