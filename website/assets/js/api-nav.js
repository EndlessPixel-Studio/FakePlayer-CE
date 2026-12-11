// API 子站公共部分注入：顶栏路径修正、侧栏端点导航、本页 TOC、上一页/下一页、页脚。
// 依赖 api.js 先加载（提供 FP_API_ENDPOINTS / FP_API_GROUPS）。
(function () {
  const PREFIX = /\/api\/[^/]*\.html$/.test(location.pathname) ? '../' : '';

  const endpoints = window.FP_API_ENDPOINTS || [];
  const groups = window.FP_API_GROUPS || [];
  const slugOf = (item) => item.path.replace(/^\//, '').replace(/\//g, '-') + '.html';
  const current = document.body.dataset.endpoint || '';

  // 1) 顶栏是 nav.js 按网站根路径注入的，子目录页面统一补 ../ 前缀
  const navMount = document.getElementById('site-nav');
  if (navMount && PREFIX) {
    navMount.querySelectorAll('a[href], img[src]').forEach((el) => {
      for (const attr of ['href', 'src']) {
        const value = el.getAttribute(attr);
        if (value && !/^(https?:|\/|#)/.test(value)) el.setAttribute(attr, PREFIX + value);
      }
    });
  }

  // 2) 侧栏：搜索 + 分组端点导航
  const sidebarNav = document.getElementById('apiSidebarNav');
  if (sidebarNav && endpoints.length) {
    let html = '<a class="side-item side-home" href="' + PREFIX + 'api.html">API 索引</a>';
    groups.forEach((group) => {
      html += '<p class="nav-group">' + group + '</p>';
      endpoints.filter((e) => e.group === group).forEach((item) => {
        const slug = slugOf(item);
        html += '<a class="side-item' + (slug === current ? ' active' : '') + '" href="' +
          PREFIX + 'api/' + slug + '">' +
          '<span class="method-badge">' + (item.method || 'GET') + '</span>' +
          '<span class="side-name">' + item.name + '</span></a>';
      });
    });
    sidebarNav.innerHTML = html;

    const filter = document.getElementById('endpointFilter');
    if (filter) {
      filter.addEventListener('input', () => {
        const kw = filter.value.trim().toLowerCase();
        sidebarNav.querySelectorAll('a.side-item:not(.side-home)').forEach((a) => {
          const item = endpoints.find((e) => slugOf(e) === a.getAttribute('href').split('/').pop());
          const text = (item.name + ' ' + item.path + ' ' + item.desc).toLowerCase();
          a.style.display = !kw || text.includes(kw) ? '' : 'none';
        });
        sidebarNav.querySelectorAll('.nav-group').forEach((h) => {
          let next = h.nextElementSibling, any = false;
          while (next && !next.classList.contains('nav-group')) {
            if (next.tagName === 'A' && next.style.display !== 'none') any = true;
            next = next.nextElementSibling;
          }
          h.style.display = any ? '' : 'none';
        });
      });
    }
  }

  // 3) 本页 TOC：取主体里的 header/section id + 元信息
  const tocNav = document.getElementById('apiTocNav');
  const main = document.querySelector('.api-main');
  if (tocNav && main) {
    const sections = main.querySelectorAll('#overview, section[id]');
    tocNav.innerHTML = Array.from(sections).map((s) =>
      '<a href="#' + s.id + '">' + (s.dataset.toc || s.id) + '</a>').join('');

    // 详情页追加“相关”元信息区
    if (current) {
      const meta = document.createElement('div');
      meta.className = 'toc-meta';
      meta.innerHTML =
        '<p class="toc-title">相关</p>' +
        '<div><span>鉴权</span><code>Bearer</code></div>' +
        '<div><span>限流</span><code>10 次/60s</code></div>' +
        '<button type="button" class="page-copy toc-copy"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect width="14" height="14" x="8" y="8" rx="2" ry="2"/><path d="M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2"/></svg>复制本页链接</button>';
      tocNav.parentElement.appendChild(meta);
    }

    let tick = false;
    const highlight = () => {
      let active = null;
      const line = window.innerHeight * 0.3;
      sections.forEach((s) => {
        if (s.getBoundingClientRect().top <= line) active = s;
      });
      if (!active) active = sections[0];
      tocNav.querySelectorAll('a').forEach((a) =>
        a.classList.toggle('active', active && a.getAttribute('href') === '#' + active.id));
    };
    window.addEventListener('scroll', () => {
      if (tick) return;
      tick = true;
      requestAnimationFrame(() => { tick = false; highlight(); });
    }, { passive: true });
    highlight();
  }

  // 4) 上一页 / 下一页
  const pager = document.getElementById('epPager');
  if (pager && endpoints.length) {
    const index = endpoints.findIndex((e) => slugOf(e) === current);
    if (index !== -1) {
      const prev = endpoints[index - 1];
      const next = endpoints[index + 1];
      pager.innerHTML =
        (prev ? '<a href="' + PREFIX + 'api/' + slugOf(prev) + '">← ' + prev.name + '</a>' : '') +
        (next ? '<a href="' + PREFIX + 'api/' + slugOf(next) + '">' + next.name + ' →</a>' : '');
    }
  }

  // 5) 页脚
  const footer = document.getElementById('site-footer');
  if (footer) {
    footer.innerHTML =
      '<a href="' + PREFIX + 'README.md" target="_blank" rel="noopener noreferrer">README</a>' +
      '<a href="https://github.com/EndlessPixel-Studio/FakePlayer-CE" target="_blank" rel="noopener noreferrer">GitHub</a>' +
      '<a href="https://hangar.papermc.io/EndlessPixel/FakePlayer-CE" target="_blank" rel="noopener noreferrer">Hangar</a>' +
      '<span>© EndlessPixel Studio · FakePlayer CE</span>';
  }

  // 6) 代码块复制 + 本页链接复制（事件委托）
  document.addEventListener('click', (e) => {
    const btn = e.target.closest('.copy-btn');
    if (btn) {
      const pre = btn.parentElement.querySelector('pre');
      if (pre && navigator.clipboard) navigator.clipboard.writeText(pre.textContent);
      btn.classList.add('copied');
      setTimeout(() => btn.classList.remove('copied'), 1200);
      return;
    }
    const pageCopy = e.target.closest('.page-copy');
    if (pageCopy && navigator.clipboard) {
      navigator.clipboard.writeText(location.href);
      pageCopy.classList.add('copied');
      setTimeout(() => pageCopy.classList.remove('copied'), 1200);
    }
  });

  // 7) 多语言示例切换
  document.addEventListener('click', (e) => {
    const tab = e.target.closest('.lang-tab');
    if (!tab) return;
    const scope = tab.closest('.lang-switch');
    if (!scope) return;
    scope.querySelectorAll('.lang-tab').forEach((t) => t.classList.toggle('active', t === tab));
    scope.querySelectorAll('.lang-panel').forEach((p) =>
      p.classList.toggle('active', p.dataset.lang === tab.dataset.lang));
  });

  // 8) 试试看请求栏：真发 fetch，展示响应
  const tryBar = document.getElementById('tryBar');
  if (tryBar) {
    const result = tryBar.parentElement.querySelector('.try-result');
    const sendBtn = tryBar.querySelector('.try-send');
    const cancelBtn = tryBar.querySelector('.try-cancel');
    let controller = null;

    const stop = () => {
      if (controller) controller.abort();
      controller = null;
      result.hidden = true;
      result.textContent = '';
    };
    cancelBtn.addEventListener('click', stop);

    sendBtn.addEventListener('click', async () => {
      const base = tryBar.querySelector('.try-base').value.replace(/\/+$/, '');
      const path = tryBar.dataset.path || '';
      const qs = new URLSearchParams();
      tryBar.querySelectorAll('[data-param]').forEach((inp) => {
        if (inp.value.trim()) qs.set(inp.dataset.param, inp.value.trim());
      });
      const url = base + path + (qs.toString() ? '?' + qs.toString() : '');
      const token = tryBar.querySelector('.try-token') ? tryBar.querySelector('.try-token').value.trim() : '';
      const headers = token ? { Authorization: 'Bearer ' + token } : {};

      stop();
      result.hidden = false;
      sendBtn.disabled = true;
      sendBtn.textContent = '请求中…';
      controller = new AbortController();
      try {
        const resp = await fetch(url, { headers, signal: controller.signal });
        const text = await resp.text();
        let pretty = text;
        try { pretty = JSON.stringify(JSON.parse(text), null, 2); } catch (e) { /* 原样展示 */ }
        result.textContent = 'HTTP ' + resp.status + '\n' + pretty;
      } catch (err) {
        result.textContent = err.name === 'AbortError'
          ? '已取消。'
          : '请求失败：' + err.message + '\n（请确认服务器已启用 http-admin 且允许跨域/来源）';
      }
      sendBtn.disabled = false;
      sendBtn.textContent = '发送';
      controller = null;
    });
  }
})();
