/* 轻量站内代码高亮：JSON / Java / YAML / Bash / Gradle，纯本地无外部依赖。 */
(function () {
  var RULES = {
    json: [
      { re: '"(?:\\\\.|[^"\\\\])*"(?=\\s*:)', cls: 'key' },
      { re: '"(?:\\\\.|[^"\\\\])*"', cls: 'str' },
      { re: '\\b(?:true|false|null)\\b', cls: 'bool' },
      { re: '-?\\b\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b', cls: 'num' },
    ],
    java: [
      { re: '//[^\\n]*|/\\*[\\s\\S]*?\\*/', cls: 'cmt' },
      { re: '@[A-Za-z_$][\\w$]*', cls: 'ann' },
      { re: '"(?:\\\\.|[^"\\\\])*"|\'(?:\\\\.|[^\'\\\\])*\'', cls: 'str' },
      {
        re: '\\b(?:abstract|assert|boolean|break|byte|case|catch|char|class|const|continue|default|do|double|else|enum|extends|final|finally|float|for|if|implements|import|instanceof|int|interface|long|native|new|package|private|protected|public|return|short|static|strictfp|super|switch|synchronized|this|throw|throws|transient|try|void|volatile|while|var|record|sealed|yield|true|false|null)\\b',
        cls: 'key',
      },
      { re: '\\b[A-Z][A-Za-z0-9_]*\\b', cls: 'type' },
      { re: '\\b\\d+(?:\\.\\d+)?[fFdDlL]?\\b', cls: 'num' },
    ],
    yaml: [
      { re: '#[^\\n]*', cls: 'cmt' },
      { re: '^\\s*[\\w.-]+(?=\\s*:)', cls: 'key' },
      { re: '"(?:\\\\.|[^"\\\\])*"|\'(?:\\\\.|[^\'\\\\])*\'', cls: 'str' },
      { re: '\\b(?:true|false|null|yes|no|on|off)\\b', cls: 'bool' },
      { re: '-?\\b\\d+(?:\\.\\d+)?\\b', cls: 'num' },
    ],
    bash: [
      { re: '#[^\\n]*', cls: 'cmt' },
      { re: '"(?:\\\\.|[^"\\\\])*"|\'(?:\\\\.|[^\'\\\\])*\'', cls: 'str' },
      { re: '(?:^|\\s)-{1,2}[A-Za-z][\\w-]*', cls: 'arg' },
      { re: '\\$\\{?[A-Za-z_][A-Za-z0-9_]*\\}?', cls: 'var' },
      { re: '\\b(?:curl|fp|cd|echo|export|npm|gradle|java|sudo)\\b', cls: 'key' },
    ],
    gradle: [
      { re: '//[^\\n]*|/\\*[\\s\\S]*?\\*/', cls: 'cmt' },
      { re: '"(?:\\\\.|[^"\\\\])*"|\'(?:\\\\.|[^\'\\\\])*\'', cls: 'str' },
      {
        re: '\\b(?:dependencies|repositories|plugins|compileOnly|implementation|api|testImplementation|annotationProcessor|maven|mavenCentral|paperweight|tasks|java|toolchain|languageVersion|set|true|false)\\b',
        cls: 'key',
      },
      { re: '\\b[A-Z][A-Za-z0-9_]*\\b', cls: 'type' },
      { re: '\\b\\d+(?:\\.\\d+)*\\b', cls: 'num' },
    ],
    plain: [],
  };

  var compiled = {};
  Object.keys(RULES).forEach(function (lang) {
    var rules = RULES[lang];
    if (!rules.length) return;
    compiled[lang] = new RegExp(
      rules.map(function (r) { return '(' + r.re + ')'; }).join('|'),
      'gm'
    );
  });

  function escapeHtml(value) {
    return String(value).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  function infer(text) {
    var t = text.trim();
    if (!t) return 'plain';
    if (/^[{[]/.test(t) && /"[^\n]+"\s*:/.test(t)) return 'json';
    if (/^(?:import|package)\s|\b(?:public|private|protected)\s+(?:class|interface|enum)|@Override|\bvar\s+\w+\s*=/.test(t)) {
      return 'java';
    }
    if (/^\s*(?:[A-Za-z][\w.-]*|#.*)$/m.test(t) && /\b[\w.-]+:\s*\S/.test(t)) return 'yaml';
    if (/\bdependencies\s*\{|\bcompileOnly\b|\bpaperweight\b|\brepositories\s*\{/.test(t)) return 'gradle';
    if (/^\s*(?:curl|fp|>|\/fp)\b/m.test(t) || /\bcurl\b/.test(t)) return 'bash';
    return 'plain';
  }

  function highlight(pre) {
    var text = pre.textContent;
    var lang = pre.dataset.lang || infer(text);
    pre.dataset.lang = lang;
    var re = compiled[lang];
    if (!re) return;

    var rules = RULES[lang];
    var out = '', last = 0, match;
    re.lastIndex = 0;
    while ((match = re.exec(text)) !== null) {
      out += escapeHtml(text.slice(last, match.index));
      var cls = '';
      for (var i = 0; i < rules.length; i++) {
        if (match[i + 1] !== undefined) { cls = rules[i].cls; break; }
      }
      out += cls
        ? '<span class="tok ' + cls + '">' + escapeHtml(match[0]) + '</span>'
        : escapeHtml(match[0]);
      last = match.index + match[0].length;
    }
    out += escapeHtml(text.slice(last));
    pre.innerHTML = out;
  }

  window.FP_highlightCode = function (root) {
    var scope = root || document;
    var blocks = scope.querySelectorAll
      ? scope.querySelectorAll('.code-wrap pre, .gen-output')
      : [];
    Array.prototype.forEach.call(blocks, highlight);
  };

  function run() {
    window.FP_highlightCode(document);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', run);
  } else {
    run();
  }
})();
