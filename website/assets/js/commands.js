(function () {
  const commands = window.FP_COMMANDS || [];
  const groups = window.FP_COMMAND_GROUPS || [];
  if (!commands.length) return;

  const currentFromUrl = () => {
    var raw = new URLSearchParams(window.location.search).get('cmd');
    if (!raw) return commands[0];
    var value = decodeURIComponent(raw).replace(/^\/fp\s+/, '').trim();
    return commands.find((c) => c.slug === value) || commands[0];
  };

  const escapeHtml = (v) => String(v).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const sidebarNav = document.getElementById('commandSidebarNav');
  const page = document.getElementById('commandPage');
  const tocNav = document.getElementById('commandTocNav');
  const filter = document.getElementById('commandFilter');

  const DEFAULTS = {
    '假人': 'builder', '名称': 'Bot_1', '新名称': 'Bot_2', '玩家': 'Steve',
    '消息': 'hello', '命令': 'list', 'SNBT': '{Tags:["example"]}',
    'JSON': '{"name":"Bot_1","world":"world","x":0,"y":64,"z":0}',
    '世界': 'world', '坐标': '0 64 0', 'x': '0', 'y': '64', 'z': '0',
    '槽位': '1', '配置项': 'invulnerable', '值': 'false', '延迟': '50',
    '旧密码': 'oldpass', '密码': 'newpass', '动作': 'MINE', 'tick': '20',
    '状态': 'on', '方向': 'north', '子命令': 'check',
  };

  let baseTokens = [];
  let extraTokens = [];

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
    var ids = ['overview', 'usage', 'generator', 'params', 'subs', 'example', 'notes'];
    var labels = { overview: '概述', usage: '用法', generator: '生成器', params: '参数', subs: '子命令', example: '示例', notes: '提示' };
    tocNav.innerHTML = ids.map(function (id) {
      return '<a href="#' + id + '" data-toc="' + id + '">' + labels[id] + '</a>';
    }).join('');
  }

  function parseToken(token, id) {
    if (token === '...') return { type: 'ellipsis' };
    var required = false, name = token;
    if (/^<.+>$/.test(token)) {
      required = true;
      name = token.slice(1, -1);
    } else if (/^\[.+\]$/.test(token)) {
      name = token.slice(1, -1);
    } else {
      return { type: 'literal', value: token };
    }
    var options = name.includes('|') ? name.split('|') : null;
    if (options) name = options[0];
    return { type: 'placeholder', id: id, name: name, required: required, options: options };
  }

  function prepareTokens(cmd) {
    var tokens = cmd.usage.split(/\s+/).filter(Boolean);
    baseTokens = tokens.map(function (token, i) { return parseToken(token, 'base-' + i); });
    baseTokens.forEach(function (token, i) {
      if (token.type === 'placeholder' && baseTokens[i + 1] && baseTokens[i + 1].type === 'ellipsis') {
        token.hasMore = true;
      }
    });
    if (!baseTokens.some(function (t) { return t.type === 'placeholder'; })) {
      baseTokens = [{ type: 'literal', value: '/fp ' + cmd.slug }];
    }
  }

  function optionsFor(token, cmd) {
    if (token.options) return token.options;
    if (token.name === '方向') return ['north', 'south', 'east', 'west', 'up', 'down', 'at', 'me', 'entity'];
    if (token.name === '状态') return ['on', 'off'];
    if (token.name === '子命令' && cmd.subs.length) {
      return cmd.subs.map(function (s) { return s[0].split(/\s+/)[0]; });
    }
    return null;
  }

  function defaultFor(token, cmd) {
    var options = optionsFor(token, cmd);
    if (options && options.length) return options[0];
    return DEFAULTS[token.name] || '';
  }

  function fieldHtml(token, cmd) {
    var value = defaultFor(token, cmd);
    var label = escapeHtml(token.name) + (token.required ? '' : ' <small>可选</small>');
    var attrs = 'id="gen-' + escapeHtml(token.id) + '" class="gen-input" data-id="' + escapeHtml(token.id) +
      '" data-name="' + escapeHtml(token.name) + '" data-required="' + token.required + '"';
    var control;
    if (optionsFor(token, cmd)) {
      control = '<select ' + attrs + '>' + optionsFor(token, cmd).map(function (opt) {
        return '<option value="' + escapeHtml(opt) + '"' + (opt === value ? ' selected' : '') + '>' + escapeHtml(opt) + '</option>';
      }).join('') + '</select>';
    } else if (token.name === 'JSON' || token.name === 'SNBT') {
      control = '<textarea ' + attrs + ' rows="3">' + escapeHtml(value) + '</textarea>';
    } else if (['x', 'y', 'z', '槽位', '延迟', 'tick'].includes(token.name)) {
      control = '<input type="number" ' + attrs + ' value="' + escapeHtml(value) + '">';
    } else {
      control = '<input type="text" ' + attrs + ' value="' + escapeHtml(value) + '" placeholder="' + escapeHtml(value || token.name) + '">';
    }
    return '<div class="gen-field"><label for="gen-' + escapeHtml(token.id) + '">' + label + '</label>' + control +
      '<span class="gen-error" data-error="' + escapeHtml(token.id) + '"></span></div>';
  }

  function subTokensFor(cmd, selected) {
    var sub = cmd.subs.find(function (s) { return s[0].split(/\s+/)[0] === selected; });
    if (!sub) return [];
    var parts = sub[0].split(/\s+/).filter(Boolean);
    parts.shift();
    return parts.map(function (token, i) { return parseToken(token, 'extra-' + i); });
  }

  function renderExtras(cmd, selected) {
    var host = page.querySelector('#genExtras');
    if (!host) return;
    extraTokens = subTokensFor(cmd, selected);
    host.innerHTML = extraTokens.filter(function (t) { return t.type === 'placeholder'; })
      .map(function (t) { return fieldHtml(t, cmd); }).join('');
    generateCommand(cmd);
  }

  function formatValue(value, name) {
    if (name === 'JSON' || name === 'SNBT') return value;
    if (/\s|"/.test(value)) {
      return '"' + value.replace(/\\/g, '\\\\').replace(/"/g, '\\"') + '"';
    }
    return value;
  }

  function validateField(input) {
    var value = input.value.trim();
    var name = input.dataset.name;
    if (input.dataset.required === 'true' && !value) return '请填写必填参数';
    if (!value) return '';
    if (name === 'JSON') {
      try { JSON.parse(value); } catch (e) { return 'JSON 格式错误：' + e.message; }
    }
    if (name === 'SNBT' && !/^\{[\s\S]*\}$/.test(value)) {
      return 'SNBT 应使用 {...} 包裹';
    }
    if (input.type === 'number' && Number.isNaN(Number(value))) return '必须是数字';
    return '';
  }

  function generateCommand(cmd) {
    var out = page.querySelector('#genOutput');
    var errBox = page.querySelector('#genErrors');
    var copyBtn = page.querySelector('#genCopy');
    if (!out) return;
    var parts = [], errors = [];
    function consume(token) {
      if (token.type === 'literal') {
        parts.push(token.value);
        return;
      }
      if (token.type === 'ellipsis') return;
      var input = page.querySelector('#gen-' + token.id);
      if (!input) return;
      var err = validateField(input);
      if (err) errors.push(token.name + '：' + err);
      var value = input.value.trim();
      if (!value) {
        if (token.required) parts.push('<' + token.name + '>');
        return;
      }
      parts.push(formatValue(value, token.name));
    }
    baseTokens.forEach(function (token) {
      consume(token);
      if (token.hasMore) extraTokens.forEach(consume);
    });
    out.textContent = parts.join(' ');
    out.classList.toggle('invalid', errors.length > 0);
    errBox.innerHTML = errors.map(function (e) { return '<div>' + escapeHtml(e) + '</div>'; }).join('');
    if (copyBtn) copyBtn.disabled = errors.length > 0;
    if (window.FP_highlightCode) window.FP_highlightCode(out.parentElement);
  }

  function bindGenerator(cmd) {
    page.querySelectorAll('.gen-input').forEach(function (input) {
      input.addEventListener('input', function () { generateCommand(cmd); });
      input.addEventListener('change', function () {
        if (input.dataset.name === baseTokens.find(function (t) { return t.hasMore; } )?.name) {
          renderExtras(cmd, input.value.trim());
        } else {
          generateCommand(cmd);
        }
      });
    });
    var generateBtn = page.querySelector('#genGenerate');
    var copyBtn = page.querySelector('#genCopy');
    if (generateBtn) generateBtn.addEventListener('click', function () { generateCommand(cmd); });
    if (copyBtn) copyBtn.addEventListener('click', function () {
      var out = page.querySelector('#genOutput');
      if (out && !out.classList.contains('invalid') && navigator.clipboard) {
        navigator.clipboard.writeText(out.textContent);
        copyBtn.textContent = '已复制';
        setTimeout(function () { copyBtn.textContent = '复制命令'; }, 1200);
      }
    });
  }

  function generatorSection(cmd) {
    prepareTokens(cmd);
    var fields = baseTokens.filter(function (t) { return t.type === 'placeholder'; })
      .map(function (t) { return fieldHtml(t, cmd); }).join('');
    return '<section class="overview-card" id="generator" data-toc="生成器">' +
      '<h2>命令生成器</h2>' +
      '<p class="gen-hint">填写参数后自动生成命令。JSON 参数会实时校验格式。</p>' +
      '<div class="gen-grid">' + (fields || '<p class="no-subs">该命令无需填写参数。</p>') + '</div>' +
      '<div class="gen-grid" id="genExtras"></div>' +
      '<div class="gen-actions"><button type="button" id="genGenerate" class="primary-btn">生成命令</button>' +
      '<button type="button" id="genCopy" class="copy-btn">复制命令</button></div>' +
      '<pre class="gen-output" id="genOutput"></pre>' +
      '<div class="gen-errors" id="genErrors"></div>' +
      '</section>';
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

      generatorSection(cmd) +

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
    renderExtras(cmd, baseTokens.find(function (t) { return t.hasMore; }) ? page.querySelector('#gen-' + baseTokens.find(function (t) { return t.hasMore; }).id).value.trim() : '');
    bindGenerator(cmd);
    generateCommand(cmd);
    if (window.FP_highlightCode) window.FP_highlightCode(page);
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

  bindCopy();
  renderSidebar();
  render(currentFromUrl(), false);
})();
