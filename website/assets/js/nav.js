(function () {
  const SUB = /\/api\/[^/]+\.html$/.test(location.pathname) ? '../' : '';
  const DOC = SUB ? '../../' : '../';

  const groups = [
    {
      id: 'start',
      label: '入门',
      items: [
        { id: 'home', label: '首页', href: 'index.html', hint: '项目介绍与功能总览' },
        { id: 'install', label: '部署指南', href: 'install.html', hint: '安装与首次启动' },
        { id: 'fqa', label: '常见问题', href: 'fqa.html', hint: 'FAQ 与排障' },
      ],
    },
    {
      id: 'usage',
      label: '使用',
      items: [
        { id: 'commands', label: '命令文档', href: 'commands.html', hint: '全部命令与参数' },
        { id: 'config', label: 'config.yml', href: 'config.html', hint: '主配置逐项说明' },
        { id: 'script', label: '假人脚本', href: 'script.html', hint: '.fpfunction 脚本' },
        { id: 'placeholder', label: 'PlaceholderAPI', href: 'placeholder.html', hint: '占位符变量' },
        { id: 'compat', label: '兼容插件', href: 'compat.html', hint: '已知兼容与冲突' },
      ],
    },
    {
      id: 'dev',
      label: '开发',
      items: [
        { id: 'api', label: 'HTTP API', href: 'api.html', hint: '远程管理接口' },
        { id: 'java-api', label: 'Java API', href: 'java-api.html', hint: 'SPI 与事件' },
      ],
    },
    {
      id: 'community',
      label: '社区',
      items: [
        { id: 'contributors', label: '贡献者', href: 'contributors.html', hint: '贡献者榜单与数据' },
        {
          id: 'spigotmc',
          label: 'SpigotMC',
          href: 'https://www.spigotmc.org/resources/fakeplayer-ce.142257/',
          external: true,
          hint: '在 SpigotMC 上下载',
        },
        {
          id: 'hangar',
          label: 'Hangar',
          href: 'https://hangar.papermc.io/EndlessPixel/FakePlayer-CE',
          external: true,
          hint: '在 Hangar 上查看',
        },
        {
          id: 'github',
          label: 'GitHub',
          href: 'https://github.com/EndlessPixel-Studio/FakePlayer-CE',
          external: true,
          hint: '源码与发布',
        },
      ],
    },
  ];

  const current = document.body.dataset.page || '';

  // 只用 DOM API 构建导航与页脚: 文本走 textContent, href 经协议白名单校验, 不拼接 HTML 字符串
  function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    return node;
  }

  function safeHref(href) {
    const value = String(href || '').trim();
    if (/^(?:javascript|data|vbscript):/i.test(value)) return '#';
    return value || '#';
  }

  function anchor(href, label, className, external, active) {
    const a = el('a', className, label);
    a.setAttribute('href', safeHref(href));
    if (external) {
      a.setAttribute('target', '_blank');
      a.setAttribute('rel', 'noopener noreferrer');
    }
    if (active) a.setAttribute('aria-current', 'page');
    return a;
  }

  const hrefOf = (item) => (item.external ? item.href : SUB + item.href);

  let nav = document.getElementById('site-nav');
  if (!nav) {
    nav = document.createElement('div');
    nav.id = 'site-nav';
    document.body.prepend(nav);
  }

  const activeGroup = groups.find((g) => g.items.some((i) => i.id === current));

  const navBar = el('nav', 'nav');
  navBar.setAttribute('aria-label', '主导航');

  const brand = anchor(SUB + 'index.html', null, 'brand');
  const brandImg = document.createElement('img');
  brandImg.src = SUB + 'assets/logo.png';
  brandImg.alt = 'FakePlayer CE';
  brand.appendChild(brandImg);
  brand.appendChild(el('span', null, 'FakePlayer CE'));
  navBar.appendChild(brand);

  const toggle = el('button', 'nav-toggle');
  toggle.setAttribute('type', 'button');
  toggle.setAttribute('aria-label', '切换导航菜单');
  toggle.setAttribute('aria-expanded', 'false');
  for (let i = 0; i < 3; i++) toggle.appendChild(document.createElement('span'));
  navBar.appendChild(toggle);

  const navGroupsEl = el('div', 'nav-groups');
  groups.forEach(function (group) {
    const isActiveGroup = activeGroup && group.id === activeGroup.id;
    const groupEl = el('div', 'nav-group' + (isActiveGroup ? ' is-active' : ''));
    const btn = el('button', 'nav-group-btn', group.label);
    btn.setAttribute('type', 'button');
    btn.setAttribute('aria-expanded', 'false');
    btn.setAttribute('aria-haspopup', 'true');
    const caret = el('span', 'nav-caret');
    caret.setAttribute('aria-hidden', 'true');
    btn.appendChild(caret);
    groupEl.appendChild(btn);

    const dropdown = el('div', 'nav-dropdown');
    group.items.forEach(function (item) {
      const active = item.id === current;
      const a = anchor(
        hrefOf(item),
        null,
        'nav-drop-link' + (active ? ' active' : ''),
        item.external,
        active
      );
      a.appendChild(el('span', null, item.label));
      if (item.hint) a.appendChild(el('small', null, item.hint));
      dropdown.appendChild(a);
    });
    groupEl.appendChild(dropdown);
    navGroupsEl.appendChild(groupEl);
  });
  navBar.appendChild(navGroupsEl);

  while (nav.firstChild) nav.removeChild(nav.firstChild);
  nav.appendChild(navBar);

  // 展开/收起: 点击切换, 悬停预览, ESC 与点击外部关闭, 同时只允许一个分组展开
  var navGroups = nav.querySelector('.nav-groups');
  var navToggle = nav.querySelector('.nav-toggle');
  var groupBtns = Array.prototype.slice.call(nav.querySelectorAll('.nav-group-btn'));

  function closeGroups() {
    groupBtns.forEach(function (btn) {
      btn.setAttribute('aria-expanded', 'false');
      btn.parentElement.classList.remove('is-open');
    });
  }

  function closeAll() {
    closeGroups();
    if (navToggle) {
      navToggle.setAttribute('aria-expanded', 'false');
      navGroups.classList.remove('is-open');
    }
  }

  function openGroup(btn) {
    // 只关闭其它分组, 不关闭移动端汉堡菜单本身
    closeGroups();
    btn.parentElement.classList.add('is-open');
    btn.setAttribute('aria-expanded', 'true');
  }

  groupBtns.forEach(function (btn) {
    btn.addEventListener('click', function (e) {
      e.stopPropagation();
      // 不 toggle: 悬停已展开时点击应保持展开, 避免 hover 与 click 相互抵消
      if (btn.parentElement.classList.contains('is-open')) {
        return;
      }
      openGroup(btn);
    });
    btn.parentElement.addEventListener('mouseenter', function () {
      if (window.matchMedia('(min-width: 821px)').matches) {
        openGroup(btn);
      }
    });
    btn.parentElement.addEventListener('mouseleave', function () {
      if (window.matchMedia('(min-width: 821px)').matches) {
        btn.parentElement.classList.remove('is-open');
        btn.setAttribute('aria-expanded', 'false');
      }
    });
  });

  if (navToggle) {
    navToggle.addEventListener('click', function (e) {
      e.stopPropagation();
      var willOpen = !navGroups.classList.contains('is-open');
      closeAll();
      if (willOpen) {
        navGroups.classList.add('is-open');
        navToggle.setAttribute('aria-expanded', 'true');
      }
    });
  }

  document.addEventListener('click', function (e) {
    if (!nav.contains(e.target)) {
      closeAll();
    }
  });
  document.addEventListener('keydown', function (e) {
    if (e.key === 'Escape') {
      closeAll();
    }
  });

  let footer = document.getElementById('site-footer') || document.querySelector('footer');
  if (!footer) {
    footer = document.createElement('footer');
    document.body.appendChild(footer);
  }
  footer.id = 'site-footer';

  const siteLink = (href, label) => anchor(SUB + href, label);
  const docLink = (href, label) => anchor(DOC + href, label, null, true);
  const extLink = (href, label) => anchor(href, label, null, true);
  const column = (title, links) => {
    const col = el('div', 'footer-col');
    col.appendChild(el('h4', null, title));
    links.forEach((link) => col.appendChild(link));
    return col;
  };

  const footerColumns = [
    column('入门', [
      siteLink('index.html', '首页'),
      siteLink('install.html', '部署指南'),
      siteLink('fqa.html', '常见问题'),
    ]),
    column('使用', [
      siteLink('commands.html', '命令文档'),
      siteLink('config.html', 'config.yml'),
      siteLink('script.html', '假人脚本'),
      siteLink('placeholder.html', 'PlaceholderAPI'),
      siteLink('compat.html', '兼容插件'),
    ]),
    column('开发', [
      siteLink('api.html', 'HTTP API'),
      siteLink('java-api.html', 'Java API'),
      docLink('docs/BUILD.md', '构建文档'),
      docLink('CHANGELOG.md', '更新日志'),
    ]),
    column('社区', [
      siteLink('contributors.html', '贡献者'),
      docLink('README.md', 'README'),
      extLink('https://github.com/EndlessPixel-Studio/FakePlayer-CE', 'GitHub'),
      extLink('https://github.com/EndlessPixel-Studio/FakePlayer-CE/issues', 'Issues'),
      extLink('https://hangar.papermc.io/EndlessPixel/FakePlayer-CE', 'Hangar'),
      extLink('https://www.spigotmc.org/resources/fakeplayer-ce.142257/', 'SpigotMC'),
    ]),
  ];

  const footerInner = el('div', 'footer-inner');
  const footerBrand = el('div', 'footer-brand');
  const fBrandLink = anchor(SUB + 'index.html', null, 'brand');
  const fBrandImg = document.createElement('img');
  fBrandImg.src = SUB + 'assets/logo.png';
  fBrandImg.alt = 'FakePlayer CE';
  fBrandLink.appendChild(fBrandImg);
  fBrandLink.appendChild(el('span', null, 'FakePlayer CE'));
  footerBrand.appendChild(fBrandLink);
  footerBrand.appendChild(el('p', null, '社区维护的 Minecraft 服务端假人插件，单 Jar 覆盖 1.20.1 ~ 26.4.1。'));
  footerBrand.appendChild(el('span', 'footer-license', 'Apache-2.0 · Community Edition'));
  footerInner.appendChild(footerBrand);

  const footerCols = el('div', 'footer-cols');
  footerColumns.forEach((col) => footerCols.appendChild(col));
  footerInner.appendChild(footerCols);

  const footerBottom = el('div', 'footer-bottom');
  footerBottom.appendChild(el('span', null, '© EndlessPixel Studio · FakePlayer CE'));
  footerBottom.appendChild(anchor('#', '返回顶部 ↑', 'footer-top'));

  while (footer.firstChild) footer.removeChild(footer.firstChild);
  footer.appendChild(footerInner);
  footer.appendChild(footerBottom);

  if (!document.getElementById('fp-highlight-script')) {
    var script = document.createElement('script');
    script.id = 'fp-highlight-script';
    script.src = SUB + 'assets/js/highlight.js';
    script.onload = function () {
      if (window.FP_highlightCode) window.FP_highlightCode();
    };
    document.head.appendChild(script);
  }
})();
