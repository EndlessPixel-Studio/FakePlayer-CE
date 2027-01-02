// API 子站公共部分注入：侧栏端点导航、本页 TOC、上一页/下一页、代码块交互。
// 顶栏与页脚由 nav.js 统一注入。依赖 api.js 先加载（提供 FP_API_ENDPOINTS / FP_API_GROUPS）。
(function () {
  const PREFIX = /\/api\/[^/]*\.html$/.test(location.pathname) ? '../' : '';

  const endpoints = window.FP_API_ENDPOINTS || [];
  const groups = window.FP_API_GROUPS || [];
  const slugOf = (item) => item.path.replace(/^\//, '').replace(/\//g, '-') + '.html';
  const current = document.body.dataset.endpoint || '';

  // 1) 侧栏：搜索 + 分组端点导航
  const sidebarNav = document.getElementById('apiSidebarNav');
  if (sidebarNav && endpoints.length) {
    while (sidebarNav.firstChild) sidebarNav.removeChild(sidebarNav.firstChild);
    const home = document.createElement('a');
    home.className = 'side-item side-home';
    home.href = PREFIX + 'api.html';
    home.textContent = 'API 索引';
    sidebarNav.appendChild(home);
    groups.forEach((group) => {
      const title = document.createElement('p');
      title.className = 'nav-group';
      title.textContent = group;
      sidebarNav.appendChild(title);
      endpoints.filter((e) => e.group === group).forEach((item) => {
        const slug = slugOf(item);
        const link = document.createElement('a');
        link.className = 'side-item' + (slug === current ? ' active' : '');
        link.href = PREFIX + 'api/' + slug;
        const badge = document.createElement('span');
        badge.className = 'method-badge';
        badge.textContent = item.method || 'GET';
        const name = document.createElement('span');
        name.className = 'side-name';
        name.textContent = item.name;
        link.appendChild(badge);
        link.appendChild(name);
        sidebarNav.appendChild(link);
      });
    });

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

  // 2) 本页 TOC：取主体里的 header/section id + 元信息
  const tocNav = document.getElementById('apiTocNav');
  const main = document.querySelector('.api-main');
  if (tocNav && main) {
    const sections = main.querySelectorAll('#overview, section[id]');
    while (tocNav.firstChild) tocNav.removeChild(tocNav.firstChild);
    Array.from(sections).forEach((s) => {
      const link = document.createElement('a');
      link.href = '#' + s.id;
      link.textContent = s.dataset.toc || s.id;
      tocNav.appendChild(link);
    });

    // 详情页追加“相关”元信息区
    if (current) {
      const meta = document.createElement('div');
      meta.className = 'toc-meta';
      const title = document.createElement('p');
      title.className = 'toc-title';
      title.textContent = '相关';
      meta.appendChild(title);
      [['鉴权', 'Bearer'], ['限流', '10 次/60s']].forEach(([label, value]) => {
        const row = document.createElement('div');
        const span = document.createElement('span');
        span.textContent = label;
        const code = document.createElement('code');
        code.textContent = value;
        row.appendChild(span);
        row.appendChild(code);
        meta.appendChild(row);
      });
      const copyBtn = document.createElement('button');
      copyBtn.type = 'button';
      copyBtn.className = 'page-copy toc-copy';
      const ns = 'http://www.w3.org/2000/svg';
      const svg = document.createElementNS(ns, 'svg');
      [['width', '12'], ['height', '12'], ['viewBox', '0 0 24 24'], ['fill', 'none'],
        ['stroke', 'currentColor'], ['stroke-width', '2'], ['stroke-linecap', 'round'],
        ['stroke-linejoin', 'round'], ['aria-hidden', 'true']].forEach(([k, v]) => svg.setAttribute(k, v));
      const rect = document.createElementNS(ns, 'rect');
      [['width', '14'], ['height', '14'], ['x', '8'], ['y', '8'], ['rx', '2'], ['ry', '2']]
        .forEach(([k, v]) => rect.setAttribute(k, v));
      const path = document.createElementNS(ns, 'path');
      path.setAttribute('d', 'M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2');
      svg.appendChild(rect);
      svg.appendChild(path);
      copyBtn.appendChild(svg);
      copyBtn.appendChild(document.createTextNode('复制本页链接'));
      meta.appendChild(copyBtn);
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

  // 请求示例: 由 api.js 的 FP_API_SNIPPETS 统一生成四语言代码块
  const examples = document.getElementById('examples');
  if (examples && examples.classList.contains('lang-switch') && current && endpoints.length && window.FP_API_SNIPPETS) {
    const item = endpoints.find((e) => slugOf(e) === current);
    if (item) {
      const ns = 'http://www.w3.org/2000/svg';
      const h2 = document.createElement('h2');
      const svg = document.createElementNS(ns, 'svg');
      [['class', 'h2-ic'], ['width', '15'], ['height', '15'], ['viewBox', '0 0 24 24'],
        ['fill', 'none'], ['stroke', 'currentColor'], ['stroke-width', '2'],
        ['stroke-linecap', 'round'], ['stroke-linejoin', 'round'], ['aria-hidden', 'true']]
        .forEach(([k, v]) => svg.setAttribute(k, v));
      ['M8 9l3 3-3 3', 'M13 15h3',
        'M3 6a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z']
        .forEach((d) => {
          const path = document.createElementNS(ns, 'path');
          path.setAttribute('d', d);
          svg.appendChild(path);
        });
      h2.appendChild(svg);
      h2.appendChild(document.createTextNode('请求示例'));
      examples.appendChild(h2);

      const tabs = document.createElement('div');
      tabs.className = 'lang-tabs';
      examples.appendChild(tabs);
      window.FP_API_SNIPPETS(item).forEach((snippet, i) => {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'lang-tab' + (i === 0 ? ' active' : '');
        btn.dataset.lang = String(i);
        btn.textContent = snippet.lang;
        tabs.appendChild(btn);

        const panel = document.createElement('div');
        panel.className = 'lang-panel' + (i === 0 ? ' active' : '');
        panel.dataset.lang = String(i);
        const wrap = document.createElement('div');
        wrap.className = 'code-wrap';
        const pre = document.createElement('pre');
        pre.textContent = snippet.code;
        const copy = document.createElement('button');
        copy.type = 'button';
        copy.className = 'copy-btn';
        copy.setAttribute('aria-label', '复制');
        copy.textContent = '复制';
        wrap.appendChild(pre);
        wrap.appendChild(copy);
        panel.appendChild(wrap);
        examples.appendChild(panel);
      });
      if (window.FP_highlightCode) window.FP_highlightCode(examples);
    }
  }

  // 3) 上一页 / 下一页
  const pager = document.getElementById('epPager');
  if (pager && endpoints.length) {
    const index = endpoints.findIndex((e) => slugOf(e) === current);
    if (index !== -1) {
      const prev = endpoints[index - 1];
      const next = endpoints[index + 1];
      while (pager.firstChild) pager.removeChild(pager.firstChild);
      if (prev) {
        const link = document.createElement('a');
        link.href = PREFIX + 'api/' + slugOf(prev);
        link.textContent = '← ' + prev.name;
        pager.appendChild(link);
      }
      if (next) {
        const link = document.createElement('a');
        link.href = PREFIX + 'api/' + slugOf(next);
        link.textContent = next.name + ' →';
        pager.appendChild(link);
      }
    }
  }

  // 4) 代码块复制 + 本页链接复制（事件委托）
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

  // 5) 多语言示例切换
  document.addEventListener('click', (e) => {
    const tab = e.target.closest('.lang-tab');
    if (!tab) return;
    const scope = tab.closest('.lang-switch');
    if (!scope) return;
    scope.querySelectorAll('.lang-tab').forEach((t) => t.classList.toggle('active', t === tab));
    scope.querySelectorAll('.lang-panel').forEach((p) =>
      p.classList.toggle('active', p.dataset.lang === tab.dataset.lang));
  });

  // 6) 试试看请求栏：真发 fetch，展示响应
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
