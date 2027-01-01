(function () {
  var rowsEl = document.getElementById('contribRows');
  var commitsEl = document.getElementById('contribCommits');
  var updatedEl = document.getElementById('contribUpdated');
  var statsEl = document.getElementById('contribStats');
  var chartEl = document.getElementById('contribChart');
  var rangeEl = document.getElementById('contribChartRange');
  var extraEl = document.getElementById('contribExtra');
  if (!rowsEl) return;

  var data = null;
  var sortKey = 'rank';
  var sortDir = 'asc';

  function el(tag, text, className) {
    var node = document.createElement(tag);
    if (text != null) node.textContent = String(text);
    if (className) node.className = className;
    return node;
  }

  function cell(row, content) {
    var td = document.createElement('td');
    if (content) td.appendChild(content);
    row.appendChild(td);
    return td;
  }

  function num(n) {
    return (n || 0).toLocaleString('en-US');
  }

  function weekDate(ts) {
    return ts ? new Date(ts * 1000).toISOString().slice(0, 10) : '';
  }

  function renderRows() {
    rowsEl.textContent = '';
    if (!data || !data.contributors) return;
    var items = data.contributors.slice().sort(function (a, b) {
      var av = a[sortKey];
      var bv = b[sortKey];
      var cmp = typeof av === 'string' ? av.localeCompare(bv) : av - bv;
      return sortDir === 'asc' ? cmp : -cmp;
    });
    items.forEach(function (c) {
      var tr = document.createElement('tr');
      cell(tr, el('span', '#' + c.rank));

      var user = el('span', null, 'contrib-user');
      if (c.avatar_url) {
        var img = document.createElement('img');
        img.src = c.avatar_url + (c.avatar_url.indexOf('?') >= 0 ? '&' : '?') + 's=56';
        img.alt = '';
        img.loading = 'lazy';
        user.appendChild(img);
      }
      if (c.html_url) {
        var link = el('a', c.login);
        link.href = c.html_url;
        link.target = '_blank';
        link.rel = 'noopener noreferrer';
        user.appendChild(link);
      } else {
        user.appendChild(el('span', c.login));
      }
      if (c.is_bot) user.appendChild(el('span', 'BOT', 'contrib-bot'));
      cell(tr, user);

      cell(tr, el('span', num(c.contributions)));

      var diff = el('span', null, 'contrib-diff');
      diff.appendChild(el('span', '+' + num(c.additions), 'contrib-add'));
      diff.appendChild(el('span', '-' + num(c.deletions), 'contrib-del'));
      cell(tr, diff);

      cell(tr, el('span', c.active_weeks));

      var share = el('span', null, 'contrib-share');
      var bar = el('span', null, 'contrib-bar');
      var fill = document.createElement('span');
      fill.style.width = Math.min(100, Math.max(2, c.share_percent)) + '%';
      bar.appendChild(fill);
      share.appendChild(bar);
      share.appendChild(el('span', c.share_percent + '%'));
      cell(tr, share);

      cell(tr, el('span', c.commits_last_30d));
      rowsEl.appendChild(tr);
    });
  }

  function renderStats() {
    if (!statsEl) return;
    statsEl.textContent = '';
    var s = (data && data.stats_summary) || {};
    var cards = [
      ['统计作者', num(s.authors)],
      ['stats 提交数', num(s.total_commits)],
      ['新增行', '+' + num(s.total_additions)],
      ['删除行', '-' + num(s.total_deletions)],
      ['活跃周数', num(s.active_weeks)],
      ['统计区间', weekDate(s.first_week) + ' ~ ' + weekDate(s.last_week)],
    ];
    cards.forEach(function (pair) {
      var item = el('div', null, 'contrib-stat');
      item.appendChild(el('span', pair[0], 'contrib-stat-label'));
      item.appendChild(el('strong', pair[1], 'contrib-stat-value'));
      statsEl.appendChild(item);
    });
  }

  function renderChart() {
    if (!chartEl) return;
    chartEl.textContent = '';
    var weekly = (data && data.weekly_commits) || [];
    if (!weekly.length) {
      chartEl.appendChild(el('span', '暂无周统计数据', 'contrib-empty'));
      return;
    }
    var shown = weekly.slice(-52);
    if (rangeEl) {
      rangeEl.textContent = weekDate(shown[0][0]) + ' ~ ' + weekDate(shown[shown.length - 1][0]);
    }
    var max = Math.max.apply(null, shown.map(function (w) { return w[1]; })) || 1;
    shown.forEach(function (w) {
      var bar = el('span', null, 'contrib-week');
      bar.style.height = Math.max(6, Math.round(w[1] * 100 / max)) + '%';
      bar.title = weekDate(w[0]) + '：' + w[1] + ' 次提交，+' + num(w[2]) + ' / -' + num(w[3]) + ' 行';
      chartEl.appendChild(bar);
    });
  }

  function renderExtra() {
    if (!extraEl) return;
    extraEl.textContent = '';
    var known = {};
    ((data && data.contributors) || []).forEach(function (c) { known[c.login] = true; });
    var others = ((data && data.stats_contributors) || []).filter(function (c) {
      return c.login && !known[c.login];
    });
    if (!others.length) {
      extraEl.style.display = 'none';
      return;
    }
    extraEl.appendChild(el('h3', 'stats/contributors 中的其他作者'));
    extraEl.appendChild(el('p', '这些作者有提交记录，但不在默认分支 contributors 列表中。', 'contrib-extra-hint'));
    var list = el('ul', null, 'contrib-extra-list');
    others.forEach(function (c) {
      var li = document.createElement('li');
      var name = el('a', c.login);
      name.href = 'https://github.com/' + encodeURIComponent(c.login);
      name.target = '_blank';
      name.rel = 'noopener noreferrer';
      li.appendChild(name);
      li.appendChild(el('span', num(c.total) + ' 次提交 · +' + num(c.additions) + ' / -' + num(c.deletions) + ' 行 · ' + c.active_weeks + ' 个活跃周', 'contrib-commit-meta'));
      list.appendChild(li);
    });
    extraEl.appendChild(list);
  }

  function renderCommits() {
    commitsEl.textContent = '';
    if (!data || !data.recent_commits || !data.recent_commits.length) {
      commitsEl.appendChild(el('li', '暂无提交记录', 'contrib-empty'));
      return;
    }
    data.recent_commits.forEach(function (c) {
      var li = document.createElement('li');
      var sha = el('span', c.sha, 'contrib-commit-sha');
      if (c.html_url) {
        var a = el('a', c.sha, 'contrib-commit-sha');
        a.href = c.html_url;
        a.target = '_blank';
        a.rel = 'noopener noreferrer';
        sha = a;
      }
      li.appendChild(sha);
      li.appendChild(el('span', c.message, 'contrib-commit-msg'));
      var when = c.date ? c.date.slice(0, 10) : '';
      li.appendChild(el('span', (c.login || c.name || 'unknown') + ' · ' + when, 'contrib-commit-meta'));
      commitsEl.appendChild(li);
    });
  }

  document.querySelectorAll('.contrib-table th[data-sort]').forEach(function (th) {
    th.addEventListener('click', function () {
      var key = th.dataset.sort;
      if (sortKey === key) {
        sortDir = sortDir === 'asc' ? 'desc' : 'asc';
      } else {
        sortKey = key;
        sortDir = key === 'rank' || key === 'login' ? 'asc' : 'desc';
      }
      document.querySelectorAll('.contrib-table th[data-sort]').forEach(function (other) {
        other.removeAttribute('data-dir');
      });
      th.setAttribute('data-dir', sortDir);
      renderRows();
    });
  });

  fetch('https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors.json')
    .then(function (r) {
      if (!r.ok) throw new Error('HTTP ' + r.status);
      return r.json();
    })
    .then(function (json) {
      data = json;
      var s = json.stats || {};
      var date = (json.generated_at || '').slice(0, 10);
      if (updatedEl) {
        updatedEl.textContent =
          '统计：' + (s.contributors || 0) + ' 位贡献者 · ' +
          num(s.total_contributions) + ' 次提交 · ' +
          num(s.commits_last_30d) + ' 次近 30 天提交' +
          (date ? ' · 更新于 ' + date : '');
      }
      renderRows();
      renderStats();
      renderChart();
      renderExtra();
      renderCommits();
    })
    .catch(function (err) {
      if (updatedEl) updatedEl.textContent = '统计数据加载失败：' + err.message;
      var tr = document.createElement('tr');
      var td = el('td', '暂无数据', 'contrib-empty');
      td.colSpan = 7;
      tr.appendChild(td);
      rowsEl.appendChild(tr);
      commitsEl.appendChild(el('li', '暂无数据', 'contrib-empty'));
    });
})();
