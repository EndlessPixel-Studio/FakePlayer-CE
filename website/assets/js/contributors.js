(function () {
  var rowsEl = document.getElementById('contribRows');
  var commitsEl = document.getElementById('contribCommits');
  var updatedEl = document.getElementById('contribUpdated');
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

      cell(tr, el('span', c.contributions.toLocaleString('en-US')));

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

  fetch('assets/contributors/contributors.json')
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
          (s.total_contributions || 0).toLocaleString('en-US') + ' 次提交 · ' +
          (s.commits_last_30d || 0) + ' 次近 30 天提交' +
          (date ? ' · 更新于 ' + date : '');
      }
      renderRows();
      renderCommits();
    })
    .catch(function (err) {
      if (updatedEl) updatedEl.textContent = '统计数据加载失败：' + err.message;
      var tr = document.createElement('tr');
      var td = el('td', '暂无数据', 'contrib-empty');
      td.colSpan = 5;
      tr.appendChild(td);
      rowsEl.appendChild(tr);
      commitsEl.appendChild(el('li', '暂无数据', 'contrib-empty'));
    });
})();
