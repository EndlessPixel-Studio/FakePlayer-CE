    (function () {
      const cards = document.querySelectorAll('.card');
      const isTouch = window.matchMedia('(hover: none) and (pointer: coarse)').matches;
      const prefersReducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
      let autoActive = false;
      let autoTimers = [];

      function highlightStep(index) {
        cards.forEach((card, i) => card.classList.toggle('active-step', i === index));
      }

      function scrollToCard(index) {
        if (isTouch || prefersReducedMotion) return;
        var top = cards[index].getBoundingClientRect().top + window.scrollY - 16;
        window.scrollTo({ top: Math.max(0, top), behavior: 'smooth' });
      }

      function cancelAuto() {
        autoTimers.forEach(clearTimeout);
        autoTimers = [];
        autoActive = false;
        document.body.classList.remove('demo-playing', 'demo-cursor-active');
      }

      function hideCursor() {
        cursor.style.display = 'none';
        document.body.classList.remove('demo-cursor-active');
      }

      /* ---------- 步骤 1：鼠标点击附件、切换标签、弹出下载 ---------- */
      const asset = document.getElementById('downloadAsset');
      const cmdAsset = document.getElementById('cmdAsset');
      const panel = document.getElementById('downloadPanel');
      const downloadIcon = document.getElementById('downloadIcon');
      const cursor = document.getElementById('mouseCursor');
      const downloadItems = new Map();
      const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
      let downloadRunning = false;

      function positionDownloadPanel() {
        if (!panel.classList.contains('show')) return;
        var rect = downloadIcon.getBoundingClientRect();
        var width = panel.offsetWidth || 268;
        panel.style.top = rect.bottom + 8 + 'px';
        panel.style.left = Math.max(8, Math.min(window.innerWidth - width - 8, rect.right - width)) + 'px';
      }

      window.addEventListener('scroll', positionDownloadPanel, { passive: true });
      window.addEventListener('resize', positionDownloadPanel);

      function ensureDownloadItem(id, name) {
        if (downloadItems.has(id)) return downloadItems.get(id);

        var item = document.createElement('div');
        item.className = 'download-item';
        item.innerHTML =
          '<span class="download-file-icon jar"></span>' +
          '<div class="download-info">' +
          '<div class="download-name"></div>' +
          '<div class="download-status">正在下载… 0%</div>' +
          '<div class="progress-track"><div class="progress-bar"></div></div>' +
          '</div>' +
          '<div class="download-actions">' +
          '<button type="button" title="在文件夹中显示">📂</button>' +
          '<button type="button" title="更多">⋯</button>' +
          '</div>';
        item.querySelector('.download-name').textContent = name;
        panel.insertBefore(item, panel.querySelector('.download-skeleton'));

        var entry = {
          element: item,
          progressBar: item.querySelector('.progress-bar'),
          statusEl: item.querySelector('.download-status')
        };
        downloadItems.set(id, entry);
        return entry;
      }

      async function moveCursorTo(el, offsetX, offsetY, ms) {
        if (isTouch) return;
        var rect = el.getBoundingClientRect();
        if (cursor.style.display !== 'block') {
          cursor.style.transition = 'none';
          cursor.style.left = '-40px';
          cursor.style.top = window.innerHeight - 60 + 'px';
          cursor.style.display = 'block';
          void cursor.offsetWidth;
        }
        document.body.classList.add('demo-cursor-active');
        cursor.style.transform = 'translate(0,0)';
        cursor.style.transition =
          'left ' + ms + 'ms cubic-bezier(.2,.8,.3,1), top ' + ms + 'ms cubic-bezier(.2,.8,.3,1)';
        cursor.style.left = rect.left + (offsetX || 20) + 'px';
        cursor.style.top = rect.top + (offsetY || 8) + 'px';
        await sleep(ms);
      }

      function animateDownload(entry, duration) {
        return new Promise((resolve) => {
          var last = performance.now();
          var value = 0;
          function frame(now) {
            var dt = Math.min(80, now - last);
            last = now;
            var speed = (100 / duration) * (0.55 + Math.random() * 1.15);
            value = Math.min(100, value + dt * speed);
            entry.progressBar.style.width = value + '%';
            entry.statusEl.textContent = '正在下载… ' + Math.floor(value) + '%';
            if (value >= 100) {
              entry.progressBar.style.width = '100%';
              resolve();
              return;
            }
            requestAnimationFrame(frame);
          }
          requestAnimationFrame(frame);
        });
      }

      async function runDownload(targetAsset, id, name) {
        if (downloadRunning) return;
        downloadRunning = true;
        var item = ensureDownloadItem(id, name);
        item.element.classList.remove('done');
        item.progressBar.style.transition = 'none';
        item.progressBar.style.width = '0';
        item.statusEl.textContent = '正在下载… 0%';
        targetAsset.classList.remove('clicked');

        await moveCursorTo(targetAsset, 22, 8, 520);
        targetAsset.classList.add('clicked');
        panel.classList.add('show');
        positionDownloadPanel();
        await animateDownload(item, 800 + Math.random() * 350);
        item.statusEl.textContent = '已完成';
        item.element.classList.add('done');
        targetAsset.classList.remove('clicked');
        await sleep(220);
        if (!autoActive) hideCursor();
        downloadRunning = false;
      }
      asset.addEventListener('click', () => { cancelAuto(); runDownload(asset, 'fp', 'fakeplayer-fp.build25.jar'); });
      cmdAsset.addEventListener('click', () => { cancelAuto(); runDownload(cmdAsset, 'cmd', 'CommandAPI-12.1.0-Paper.jar'); });

      /* ---------- 浏览器标签切换：同一套 GitHub UI 复用 ---------- */
      const tabFp = document.getElementById('tabFpTab');
      const tabCmd = document.getElementById('tabCmdTab');
      const contentFp = document.getElementById('tabFpContent');
      const contentCmd = document.getElementById('tabCmdContent');
      const urlText = document.getElementById('urlText');

      function switchTab(which) {
        var cmd = which === 'cmd';
        tabFp.classList.toggle('inactive', cmd);
        tabCmd.classList.toggle('inactive', !cmd);
        contentFp.style.display = cmd ? 'none' : '';
        contentCmd.style.display = cmd ? '' : 'none';
        urlText.textContent = cmd
          ? 'github.com/CommandAPI/CommandAPI/releases'
          : 'github.com/EndlessPixel-Studio/FakePlayer-CE/releases';
        positionDownloadPanel();
      }

      async function switchTabWithMouse(which) {
        await moveCursorTo(which === 'cmd' ? tabCmd : tabFp, 8, 4, 420);
        switchTab(which);
        await sleep(200);
      }

      tabFp.addEventListener('click', () => { cancelAuto(); switchTab('fp'); });
      tabCmd.addEventListener('click', () => { cancelAuto(); switchTab('cmd'); });

      var draggedTab = null;
      [tabFp, tabCmd].forEach(function (tab) {
        tab.addEventListener('dragstart', function (e) {
          draggedTab = tab;
          e.dataTransfer.effectAllowed = 'move';
          e.dataTransfer.setData('text/plain', tab.id);
        });
        tab.addEventListener('dragover', function (e) {
          e.preventDefault();
          tab.classList.add('drag-over');
        });
        tab.addEventListener('dragleave', function () {
          tab.classList.remove('drag-over');
        });
        tab.addEventListener('drop', function (e) {
          e.preventDefault();
          tab.classList.remove('drag-over');
          if (!draggedTab || draggedTab === tab) return;
          if ([tabFp, tabCmd].indexOf(draggedTab) < [tabFp, tabCmd].indexOf(tab)) {
            tab.after(draggedTab);
          } else {
            tab.before(draggedTab);
          }
          draggedTab = null;
        });
        tab.addEventListener('dragend', function () {
          draggedTab = null;
          tab.classList.remove('drag-over');
        });
      });

      /* ---------- 步骤 2：鼠标选中两个 jar，再一起拖进 plugins ---------- */
      const sourcePlugin = document.getElementById('sourcePlugin');
      const sourceCmd = document.getElementById('sourceCmd');
      const selectHint = document.getElementById('selectHint');
      const target = document.getElementById('targetPane');
      const ghost = document.getElementById('dragGhost');
      const installed = document.getElementById('installedFiles');
      const dragBtn = document.getElementById('dragBtn');
      const waitInstall = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
      let dragRunning = false;

      function resetInstallDemo() {
        sourcePlugin.classList.remove('selected', 'copied');
        sourceCmd.classList.remove('selected', 'copied');
        installed.classList.remove('show');
        target.classList.remove('drop-active');
        ghost.style.display = 'none';
        ghost.classList.remove('multi');
        hideCursor();
        selectHint.textContent = '依次点击两个文件以多选';
      }

      async function clickInstallFile(el, hint) {
        var rect = el.getBoundingClientRect();
        cursor.style.display = 'block';
        document.body.classList.add('demo-cursor-active');
        cursor.style.transform = 'translate(0,0)';
        cursor.style.left = rect.left + 22 + 'px';
        cursor.style.top = rect.top + 8 + 'px';
        await waitInstall(300);
        el.classList.add('selected');
        selectHint.textContent = hint;
      }

      async function runDragDemo() {
        if (dragRunning) return;
        dragRunning = true;
        resetInstallDemo();

        await clickInstallFile(sourcePlugin, '已选中 1 / 2 · 再点 CommandAPI');
        await clickInstallFile(sourceCmd, '已选中 2 / 2 · 一起拖入');
        await waitInstall(200);

        var from = sourceCmd.getBoundingClientRect();
        var to = target.getBoundingClientRect();
        var fromX = from.left;
        var fromY = from.top;
        var toX = to.left;
        var toY = to.top;
        ghost.classList.add('multi');
        ghost.innerHTML =
          '<span class="ghost-row"><span class="jar-mini orange"></span> fakeplayer-fp.build25.jar</span>' +
          '<span class="ghost-row"><span class="jar-mini"></span> CommandAPI-12.1.0-Paper.jar</span>' +
          '<span class="cursor"></span>';
        ghost.style.display = 'flex';
        ghost.style.transition = 'none';
        ghost.style.left = fromX + 'px';
        ghost.style.top = fromY + 'px';
        ghost.style.transform = 'translate(0,0)';
        void ghost.offsetWidth;
        ghost.style.transition = 'transform 0.9s cubic-bezier(.2,.8,.3,1)';
        requestAnimationFrame(() => {
          ghost.style.transform = 'translate(' + (toX - fromX + 24) + 'px,' + (toY - fromY + 32) + 'px)';
        });
        setTimeout(() => target.classList.add('drop-active'), 700);
        setTimeout(() => {
          ghost.style.display = 'none';
          target.classList.remove('drop-active');
          installed.classList.add('show');
          sourcePlugin.classList.add('copied');
          sourceCmd.classList.add('copied');
          selectHint.textContent = '已复制 2 个文件到 plugins';
          hideCursor();
          dragRunning = false;
        }, 1150);
      }
      dragBtn.addEventListener('click', () => { cancelAuto(); highlightStep(1); runDragDemo(); });

      /* ---------- 步骤 3：控制台动态演示 ---------- */
      const consoleLog = document.getElementById('consoleLog');
      const demoBtn = document.getElementById('demoBtn');
      let running = false;
      let prompt = null;

      const delay = (ms) => new Promise(resolve => setTimeout(resolve, ms));

      function time() {
        const d = new Date();
        return '[' + String(d.getHours()).padStart(2, '0') + ':' +
          String(d.getMinutes()).padStart(2, '0') + ':' +
          String(d.getSeconds()).padStart(2, '0') + ']';
      }

      function log(thread, level, message, highlight) {
        const line = document.createElement('div');
        line.className = 'console-line';
        const lvl = document.createElement('span');
        lvl.className = 'level-' + level.toLowerCase();
        lvl.textContent = time() + ' [' + thread + '/' + level + ']: ';
        const msg = document.createElement('span');
        if (highlight) msg.className = highlight;
        msg.textContent = message;
        line.appendChild(lvl);
        line.appendChild(msg);
        if (prompt) consoleLog.insertBefore(line, prompt.line); else consoleLog.appendChild(line);
        consoleLog.scrollTop = consoleLog.scrollHeight;
      }

      function createPrompt(sym) {
        const line = document.createElement('div');
        line.className = 'prompt-line';
        const s = document.createElement('span'); s.className = 'sym'; s.textContent = sym;
        const typed = document.createElement('span'); typed.className = 'typed';
        const caret = document.createElement('span'); caret.className = 'caret';
        line.append(s, typed, caret);
        consoleLog.appendChild(line);
        prompt = { line, typed, caret };
        consoleLog.scrollTop = consoleLog.scrollHeight;
      }

      function submitPrompt() {
        if (!prompt) return;
        prompt.caret.remove();
        prompt = null;
      }

      async function type(text, speed) {
        for (const ch of text) {
          prompt.typed.textContent += ch;
          consoleLog.scrollTop = consoleLog.scrollHeight;
          await delay(speed || 90);
        }
      }

      async function runDemo() {
        if (running) return;
        running = true;
        const fast = autoActive;
        consoleLog.innerHTML = '';
        prompt = null;
        await delay(fast ? 220 : 400);

        createPrompt('>'); await type('stop', fast ? 55 : 120); await delay(fast ? 180 : 400); submitPrompt();
        log('Server thread', 'INFO', 'Stopping server');
        log('Server thread', 'INFO', 'Saving worlds');
        log('Server thread', 'INFO', 'Saved the game');
        await delay(fast ? 450 : 900);

        createPrompt('$'); await type('clear', fast ? 50 : 90); await delay(fast ? 180 : 350); submitPrompt();
        consoleLog.innerHTML = ''; prompt = null;
        await delay(fast ? 150 : 300);

        createPrompt('$'); await type('java -jar server.jar --nogui', fast ? 32 : 55); await delay(fast ? 180 : 350); submitPrompt();
        const bootLogs = [
          ['ServerMain', 'INFO', '[bootstrap] Running Java 25 (OpenJDK 64-Bit Server VM) on Linux (amd64)'],
          ['ServerMain', 'INFO', '[bootstrap] Loading server software for Minecraft 26.4.1'],
          ['ServerMain', 'INFO', '[LeafConfig] Loading config...'],
          ['ServerMain', 'INFO', '[LeafConfig] Successfully loaded config in 128 ms.'],
          ['ServerMain', 'INFO', '[PluginInitializerManager] Initializing plugins...'],
          ['ServerMain', 'INFO', '[PluginInitializerManager] Initialized plugins'],
          ['ServerMain', 'INFO', '[CommandAPI] Loaded version PaperNMS_26_3'],
          ['ServerMain', 'INFO', '[CommandAPI] Loaded platform CommandAPIPaper > CommandAPIBukkit'],
          ['Server thread', 'INFO', 'Preparing level "world"'],
          ['Server thread', 'INFO', 'Preparing start region for dimension minecraft:overworld'],
          ['Server thread', 'INFO', 'Time elapsed: 312 ms'],
          ['Server thread', 'INFO', 'Preparing start region for dimension minecraft:the_nether'],
          ['Server thread', 'INFO', 'Time elapsed: 118 ms'],
          ['Server thread', 'INFO', 'Preparing start region for dimension minecraft:the_end'],
          ['Server thread', 'INFO', 'Time elapsed: 206 ms'],
          ['Server thread', 'INFO', 'Preparing spawn area: 18%'],
          ['Server thread', 'INFO', 'Preparing spawn area: 64%'],
          ['Server thread', 'INFO', 'Running delayed init tasks'],
          ['Server thread', 'INFO', 'Loaded 138 recipes'],
          ['Server thread', 'INFO', 'Loaded 1024 advancements'],
          ['Server thread', 'INFO', '[PlaceholderAPI] Enabling PlaceholderAPI v2.12.3'],
          ['Server thread', 'INFO', '[FakePlayer-CE] Enabling FakePlayer-CE vfp.build25'],
          ['Server thread', 'INFO', '[FakePlayer-CE] Using simple invsee implement'],
          ['Server thread', 'INFO', '[FakePlayer-CE] Successfully registered PlaceholderExpansion'],
          ['Server thread', 'INFO', '[FakePlayer-CE] Enabled in 1284 ms'],
          ['Server thread', 'INFO', 'Done (5.642s)! For help, type "help"']
        ];
        for (const [thread, level, message] of bootLogs) {
          const highlight = message.startsWith('Done') ? 'success' :
            message.includes('[FakePlayer-CE] Enabled') ? 'plugin success' :
              message.includes('[FakePlayer-CE]') ? 'plugin' : '';
          log(thread, level, message, highlight);
          await delay(fast ? 80 : 170);
        }
        createPrompt('>');
        running = false;
      }

      demoBtn.addEventListener('click', () => { cancelAuto(); highlightStep(2); runDemo(); });

      [asset, cmdAsset, tabFp, tabCmd, sourcePlugin, sourceCmd, dragBtn, demoBtn]
        .forEach((el) => el.addEventListener('pointerdown', cancelAuto));

      window.addEventListener('wheel', cancelAuto, { passive: true });
      window.addEventListener('touchmove', cancelAuto, { passive: true });

      function startAutoDemo() {
        if (isTouch || prefersReducedMotion) return;

        autoActive = true;
        document.body.classList.add('demo-playing');
        schedule(() => scrollToCard(0), 200);
        schedule(() => { highlightStep(0); runDownload(asset, 'fp', 'fakeplayer-fp.build25.jar'); }, 700);
        schedule(() => switchTabWithMouse('cmd'), 3200);
        schedule(() => runDownload(cmdAsset, 'cmd', 'CommandAPI-12.1.0-Paper.jar'), 3900);
        schedule(() => moveCursorTo(downloadIcon, 8, 8, 400), 6000);
        schedule(() => {
          panel.classList.remove('show');
          scrollToCard(1);
          highlightStep(1);
        }, 6600);
        schedule(() => runDragDemo(), 7100);
        schedule(() => { scrollToCard(2); highlightStep(2); }, 9500);
        schedule(() => runDemo(), 10000);
        schedule(() => scrollToCard(0), 14700);
        schedule(() => switchTabWithMouse('fp'), 15300);
        schedule(() => {
          cancelAuto();
          cards.forEach((card) => card.classList.remove('active-step'));
        }, 16200);
      }

      function schedule(fn, ms) {
        autoTimers.push(window.setTimeout(fn, ms));
      }

      function resetFullDemo() {
        cancelAuto();
        downloadRunning = false;
        dragRunning = false;
        running = false;
        panel.classList.remove('show');
        downloadItems.forEach(function (item) { item.element.remove(); });
        downloadItems.clear();
        asset.classList.remove('clicked');
        cmdAsset.classList.remove('clicked');
        switchTab('fp');
        resetInstallDemo();
        consoleLog.innerHTML = '';
        prompt = null;
        cards.forEach(function (card) { card.classList.remove('active-step'); });
        hideCursor();
      }

      document.getElementById('replayBtn').addEventListener('click', function () {
        if (downloadRunning || dragRunning || running) return;
        resetFullDemo();
        startAutoDemo();
      });

      window.addEventListener('load', () => {
        if (!('IntersectionObserver' in window)) {
          startAutoDemo();
          return;
        }
        var observer = new IntersectionObserver(function (entries) {
          if (entries.some(function (entry) { return entry.isIntersecting; })) {
            observer.disconnect();
            startAutoDemo();
          }
        }, { threshold: 0.25 });
        observer.observe(cards[0]);
      });
    })();
  
