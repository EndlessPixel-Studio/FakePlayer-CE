(function () {
  const mount = document.getElementById('site-nav');
  if (!mount) return;

  const items = [
    { id: 'home', label: '首页', href: 'index.html' },
    { id: 'install', label: '部署指南', href: 'install.html' },
    { id: 'config', label: 'config.yml', href: 'config.html' },
    { id: 'commands', label: '命令文档', href: 'commands.html' },
    { id: 'compat', label: '兼容插件', href: 'compat.html' },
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
  const links = items
    .map(function (item) {
      const active = item.id === current;
      const attrs = item.external ? ' target="_blank" rel="noopener noreferrer"' : '';
      return (
        '<a' +
        (active ? ' class="active" aria-current="page"' : '') +
        ' href="' +
        item.href +
        '"' +
        attrs +
        '>' +
        item.label +
        '</a>'
      );
    })
    .join('');

  mount.innerHTML =
    '<nav class="nav" aria-label="主导航">' +
    '<a class="brand" href="index.html">' +
    '<img src="assets/logo.png" alt="FakePlayer CE">' +
    '<span>FakePlayer CE</span>' +
    '</a>' +
    '<div class="nav-links">' +
    links +
    '</div>' +
    '</nav>';
})();
