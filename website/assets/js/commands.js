(function () {
  const commands = window.FP_COMMANDS || [];
  const groups = window.FP_COMMAND_GROUPS || [];
  if (!commands.length) return;

  const slugOf = (cmd) => cmd.slug;
  const currentFromUrl = () => {
    var raw = new URLSearchParams(window.location.search).get('cmd');
    if (!raw) return commands[0];
    var value = decodeURIComponent(raw).replace(/^\/fp\s+/, '').trim();
    return commands.find((c) => c.slug === value) || commands[0];
  };

  const escapeHtml = (v) => String(v).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
  const sidebarNav = document.getElementById('commandSidebarNav');
  const page = document.getElementById('commandPage');
  const tocNav = document.getElementById('commandTocNav');
  const filter = document.getElementById('commandFilter');

  function renderSidebar() {
    if (!sidebarNav) return;
    var html = '<a class="side-item side-home" href="commands.html">命令索引</a>';
    groups.forEach(function (group) {
      html += '<p class="nav-group">' + escapeHtml(group) + '</p>';
      commands.filter((c) => c.group === group).forEach(function (cmd) {
        html += '<a class="side-item" href="commands.html?cmd=' + encodeURIComponent(cmd.slug) + '" data-slug="' + escapeHtml(cmd.slug) + '">' +
          '<span class="cmd-badge">CMD</span><span class="side-name">' + escapeHtml(cmd.name) + '</span></a>';
      });
    });
    sidebarNav.innerHTML = html;
  }

  function filterSidebar() {
    if (!sidebarNav || !filter) return;
    var kw = filter.value.trim().toLowerCase();
    sidebarNav.querySelectorAll('a.side-item:not(.side-home)').forEach(function (a) {
      var cmd = commands.find((c) => c.slug === a.dataset.slug);
      var text = (cmd.name + ' ' + cmd.desc + ' ' + cmd.usage + ' ' + cmd.perm).toLowerCase();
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

  function argsTable(cmd) {
    if (!cmd.args.length) return '<p class="no-subs">该命令不需要额外参数。</p>';
    return '<table class="api-table"><thead><tr><th>参数</th><th>必需</th><th>说明</th></tr></thead><tbody>' +
      cmd.args.map(function (arg) {
        return '<tr><td><code>' + escapeHtml(arg[0]) + '</code></td><td>' + escapeHtml(arg[1]) +
          '</td><td>' + escapeHtml(arg[2]) + '</td></tr>';
      }).join('') + '</tbody></table>';
  }

  function subsTable(cmd) {
    if (!cmd.subs.length) return '<p class="no-subs">无子命令。</p>';
    return '<table class="api-table"><thead><tr><th>子命令</th><th>说明</th></tr></thead><tbody>' +
      cmd.subs.map(function (sub) {
        return '<tr><td><code>' + escapeHtml(sub[0]) + '</code></td><td>' + escapeHtml(sub[1]) + '</td></tr>';
      }).join('') + '</tbody></table>';
  }

  function pager(cmd) {
    var i = commands.indexOf(cmd);
    var prev = commands[i - 1], next = commands[i + 1];
    function link(target, label) {
      if (!target) return '<span></span>';
      return '<a href="commands.html?cmd=' + encodeURIComponent(target.slug) + '">' + label + ' ' + escapeHtml(target.name) + '</a>';
    }
    return '<nav class="ep-pager">' + link(prev, '← 上一个') + link(next, '下一个 →') + '</nav>';
  }

  function renderToc() {
    if (!tocNav) return;
    tocNav.innerHTML = ['overview', 'usage', 'params', 'subs', 'example', 'notes']
      .map(function (id) {
        var labels = { overview: '概述', usage: '用法', params: '参数', subs: '子命令', example: '示例', notes: '提示' };
        return '<a href="#' + id + '" data-toc="' + id + '">' + labels[id] + '</a>';
      }).join('');
  }

  function bindCopy() {
    document.addEventListener('click', function (e) {
      var btn = e.target.closest('.copy-btn');
      if (btn) {
        var pre = btn.parentElement.querySelector('pre');
        if (pre && navigator.clipboard) navigator.clipboard.writeText(pre.textContent);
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

  function render(cmd, pushState) {
    if (pushState) history.pushState(null, '', 'commands.html?cmd=' + encodeURIComponent(cmd.slug));
    document.title = '/fp ' + cmd.slug + ' · FakePlayer CE 命令文档';

    page.innerHTML =
      '<header class="ep-header" id="overview" data-toc="概述">' +
      '<p class="api-kicker">' + escapeHtml(cmd.group) + '</p>' +
      '<div class="ep-title-row"><h1><code class="ep-bigpath">/fp ' + escapeHtml(cmd.slug) + '</code></h1>' +
      '<button type="button" class="page-copy">复制本页链接</button></div>' +
      '<p class="ep-desc">' + escapeHtml(cmd.desc) + '</p>' +
      '<p class="perm-line">权限 <code>' + escapeHtml(cmd.perm) + '</code></p>' +
      '</header>' +

      '<section class="overview-card" id="usage" data-toc="用法">' +
      '<h2>用法</h2>' +
      '<div class="usage-bar"><code>' + escapeHtml(cmd.usage) + '</code>' +
      '<button type="button" class="copy-btn">复制</button></div>' +
      '</section>' +

      '<section class="overview-card" id="params" data-toc="参数">' +
      '<h2>参数</h2>' + argsTable(cmd) + '</section>' +

      '<section class="overview-card" id="subs" data-toc="子命令">' +
      '<h2>子命令</h2>' + subsTable(cmd) + '</section>' +

      '<section class="overview-card" id="example" data-toc="示例">' +
      '<h2>示例</h2>' +
      '<div class="code-wrap"><pre>' + escapeHtml(cmd.example) + '</pre>' +
      '<button type="button" class="copy-btn">复制</button></div>' +
      '</section>' +

      '<section class="overview-card" id="notes" data-toc="提示">' +
      '<h2>提示</h2>' +
      '<ul class="overview-list">' +
      (cmd.tips.length ? cmd.tips.map(function (t) { return '<li>' + escapeHtml(t) + '</li>'; }).join('') :
        '<li>带假人名称的命令默认支持 <code>-a</code> 批量操作；<code>select</code>、<code>spawn</code>、<code>spawnuuid</code>、<code>rename</code> 除外。</li>') +
      '<li>OP 与控制台可操作任意假人；普通玩家只能操作自己生成的假人。</li>' +
      '</ul>' +
      '</section>' +

      pager(cmd);

    if (sidebarNav) {
      sidebarNav.querySelectorAll('a.side-item[data-slug]').forEach(function (a) {
        a.classList.toggle('active', a.dataset.slug === cmd.slug);
      });
    }
    renderToc();
    highlightToc();
  }

  function highlightToc() {
    if (!tocNav) return;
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
    var m = href.match(/cmd=([^&]+)/);
    if (!m) return;
    e.preventDefault();
    var cmd = commands.find(function (c) { return c.slug === decodeURIComponent(m[1]); });
    if (cmd) {
      render(cmd, true);
      window.scrollTo({ top: 0, behavior: 'smooth' });
    }
  });

  window.addEventListener('popstate', function () { render(currentFromUrl(), false); });
  window.addEventListener('scroll', highlightToc, { passive: true });
  if (filter) filter.addEventListener('input', filterSidebar);

  renderSidebar();
  render(currentFromUrl(), false);
})();
