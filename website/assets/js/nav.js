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
  const externalAttrs = ' target="_blank" rel="noopener noreferrer"';
  const hrefOf = (item) => (item.external ? item.href : SUB + item.href);

  let nav = document.getElementById('site-nav');
  if (!nav) {
    nav = document.createElement('div');
    nav.id = 'site-nav';
    document.body.prepend(nav);
  }

  const activeGroup = groups.find((g) => g.items.some((i) => i.id === current));

  const groupsHtml = groups
    .map(function (group) {
      const isActiveGroup = activeGroup && group.id === activeGroup.id;
      const links = group.items
        .map(function (item) {
          const active = item.id === current;
          const attrs =
            (item.external ? externalAttrs : '') + (active ? ' aria-current="page"' : '');
          return (
            '<a class="nav-drop-link' +
            (active ? ' active' : '') +
            '" href="' +
            hrefOf(item) +
            '"' +
            attrs +
            '>' +
            '<span>' +
            item.label +
            '</span>' +
            (item.hint ? '<small>' + item.hint + '</small>' : '') +
            '</a>'
          );
        })
        .join('');
      return (
        '<div class="nav-group' +
        (isActiveGroup ? ' is-active' : '') +
        '">' +
        '<button type="button" class="nav-group-btn" aria-expanded="false" aria-haspopup="true">' +
        group.label +
        '<span class="nav-caret" aria-hidden="true"></span>' +
        '</button>' +
        '<div class="nav-dropdown">' +
        links +
        '</div>' +
        '</div>'
      );
    })
    .join('');

  nav.innerHTML =
    '<nav class="nav" aria-label="主导航">' +
    '<a class="brand" href="' + SUB + 'index.html">' +
    '<img src="' + SUB + 'assets/logo.png" alt="FakePlayer CE">' +
    '<span>FakePlayer CE</span>' +
    '</a>' +
    '<button type="button" class="nav-toggle" aria-label="切换导航菜单" aria-expanded="false">' +
    '<span></span><span></span><span></span>' +
    '</button>' +
    '<div class="nav-groups">' + groupsHtml + '</div>' +
    '</nav>';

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

  const siteLink = (href, label) => '<a href="' + SUB + href + '">' + label + '</a>';
  const docLink = (href, label) =>
    '<a href="' + DOC + href + '" target="_blank" rel="noopener noreferrer">' + label + '</a>';
  const extLink = (href, label) =>
    '<a href="' + href + '" target="_blank" rel="noopener noreferrer">' + label + '</a>';
  const column = (title, links) =>
    '<div class="footer-col"><h4>' + title + '</h4>' + links.join('') + '</div>';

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
    ]),
  ].join('');

  footer.innerHTML =
    '<div class="footer-inner">' +
    '<div class="footer-brand">' +
    '<a class="brand" href="' + SUB + 'index.html">' +
    '<img src="' + SUB + 'assets/logo.png" alt="FakePlayer CE">' +
    '<span>FakePlayer CE</span>' +
    '</a>' +
    '<p>社区维护的 Minecraft 服务端假人插件，单 Jar 覆盖 1.20.1 ~ 26.4.1。</p>' +
    '<span class="footer-license">Apache-2.0 · Community Edition</span>' +
    '</div>' +
    '<div class="footer-cols">' + footerColumns + '</div>' +
    '</div>' +
    '<div class="footer-bottom">' +
    '<span>© EndlessPixel Studio · FakePlayer CE</span>' +
    '<a href="#" class="footer-top">返回顶部 ↑</a>' +
    '</div>';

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
