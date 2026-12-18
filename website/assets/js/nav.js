(function () {
  const SUB = /\/api\/[^/]+\.html$/.test(location.pathname) ? '../' : '';
  const DOC = SUB ? '../../' : '../';

  const items = [
    { id: 'home', label: '首页', href: 'index.html' },
    { id: 'install', label: '部署指南', href: 'install.html' },
    { id: 'config', label: 'config.yml', href: 'config.html' },
    { id: 'commands', label: '命令文档', href: 'commands.html' },
    { id: 'script', label: '脚本', href: 'script.html' },
    { id: 'placeholder', label: 'PlaceholderAPI', href: 'placeholder.html' },
    { id: 'compat', label: '兼容插件', href: 'compat.html' },
    { id: 'java-api', label: 'Java API', href: 'java-api.html' },
    { id: 'api', label: 'API 文档', href: 'api.html' },
    { id: 'fqa', label: 'FAQ', href: 'fqa.html' },
    {
      id: 'hangar',
      label: 'Hangar',
      href: 'https://hangar.papermc.io/EndlessPixel/FakePlayer-CE',
      external: true,
    },
    {
      id: 'github',
      label: 'GitHub',
      href: 'https://github.com/EndlessPixel-Studio/FakePlayer-CE',
      external: true,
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

  const links = items
    .map(function (item) {
      const active = item.id === current;
      const attrs = (item.external ? externalAttrs : '') + (active ? ' aria-current="page"' : '');
      return '<a' + (active ? ' class="active"' : '') + ' href="' + hrefOf(item) + '"' + attrs + '>' +
        item.label + '</a>';
    })
    .join('');

  nav.innerHTML =
    '<nav class="nav" aria-label="主导航">' +
    '<a class="brand" href="' + SUB + 'index.html">' +
    '<img src="' + SUB + 'assets/logo.png" alt="FakePlayer CE">' +
    '<span>FakePlayer CE</span>' +
    '</a>' +
    '<div class="nav-links">' + links + '</div>' +
    '</nav>';

  let footer = document.getElementById('site-footer') || document.querySelector('footer');
  if (!footer) {
    footer = document.createElement('footer');
    document.body.appendChild(footer);
  }
  footer.id = 'site-footer';

  const siteLink = (href, label) => '<a href="' + SUB + href + '">' + label + '</a>';
  const docLink = (href, label) =>
    '<a href="' + DOC + href + '" target="_blank" rel="noopener noreferrer">' + label + '</a>';

  footer.innerHTML =
    '<span>FakePlayer CE · Community Edition</span>' +
    siteLink('index.html', '首页') +
    siteLink('install.html', '部署指南') +
    siteLink('commands.html', '命令文档') +
    siteLink('script.html', '假人脚本') +
    siteLink('placeholder.html', 'PlaceholderAPI') +
    siteLink('java-api.html', 'Java API') +
    siteLink('api.html', 'HTTP API') +
    siteLink('compat.html', '兼容插件') +
    siteLink('fqa.html', 'FAQ') +
    siteLink('config.html', 'config.yml') +
    docLink('README.md', 'README') +
    docLink('CHANGELOG.md', 'Changelog') +
    docLink('docs/BUILD.md', '构建文档') +
    '<a href="https://github.com/EndlessPixel-Studio/FakePlayer-CE" target="_blank" rel="noopener noreferrer">GitHub</a>' +
    '<a href="https://github.com/EndlessPixel-Studio/FakePlayer-CE/issues" target="_blank" rel="noopener noreferrer">Issues</a>' +
    '<span>© EndlessPixel Studio · FakePlayer CE</span>';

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
