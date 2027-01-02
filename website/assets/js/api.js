(function () {
  const HOST = 'http://127.0.0.1:3253';

  const endpoints = [
    // 查询
    { group: '查询', name: '假人列表', path: '/list', desc: '列出当前在线的全部假人名称。适合面板做在线列表或心跳检查。', params: [], resp200: '{\n  "fakeplayer": [\n    "Alice",\n    "Bob"\n  ]\n}', err400: '服务异常时返回 failure。' },
    { group: '查询', name: '假人状态', path: '/status', desc: '查看指定假人的详细状态；省略 name 时返回全部假人的数组。', params: [['name', false, '假人名称；省略则返回全部']], resp200: '{\n  "fakeplayer": [\n    {\n      "name": "Alice",\n      "uuid": "…",\n      "world": "world",\n      "x": 0.5,\n      "y": 64.0,\n      "z": 0.5,\n      "yaw": 0.0,\n      "pitch": 0.0,\n      "dead": false,\n      "alive": true,\n      "health": 20.0,\n      "max-health": 20.0,\n      "food-level": 20,\n      "saturation": 5.0,\n      "level": 0,\n      "exp": 0.0,\n      "game-mode": "SURVIVAL",\n      "sneaking": false,\n      "sprinting": false,\n      "sleeping": false,\n      "on-ground": true,\n      "ping": 0,\n      "creator": "Steve",\n      "main-hand": "STONE_PICKAXE",\n      "off-hand": "AIR",\n      "hotbar-slot": 1,\n      "spawned-at": 123456,\n      "actions": []\n    }\n  ]\n}', err400: 'name 指定的假人不存在。' },
    { group: '查询', name: '服务信息', path: '/info', desc: '返回插件版本、服务端信息与假人数量概况。', params: [], resp200: '{\n  "plugin": "fp.build25",\n  "minecraft": "26.4.1",\n  "server": "Paper",\n  "server-version": "git-Paper-<build> (MC: 26.4.1)",\n  "fakeplayer": 3,\n  "online-players": 5,\n  "server-limit": -1,\n  "player-limit": -1,\n  "forced-execution": false\n}', err400: '服务异常时返回 failure。' },
    { group: '查询', name: '系统诊断', path: '/sysinfo', desc: '与 /fp sysinfo 同源的 CPU / 内存 / 磁盘 / TPS / 假人诊断数据，直接返回 JSON，不生成文件。', params: [], resp200: '{\n  "generated_at": "2026-12-25T10:00:00Z",\n  "plugin": { "version": "fp.build27" },\n  "server": { "implementation": "Paper", "version": "git-Paper-...", "bukkit_version": "1.21.4-R0.1-SNAPSHOT", "os": "Linux 6.1" },\n  "java": { "version": "25", "vendor": "Eclipse Adoptium", ... },\n  "jvm": { "memory_flags": ["-Xmx4G"], "gc_flags": [], "other_arg_count": 3, "gc_collectors": ["G1 Young Generation", ...], "uptime_seconds": 3600 },\n  "cpu": { "model": "...", "cores": 8, "arch": "amd64", "load_average": 1.25 },\n  "memory": { "jvm_max_mb": 4096, "jvm_total_mb": 2048, "jvm_used_mb": 900, "system_total_mb": 32768, "system_free_mb": 12000 },\n  "disk": { "path": ".../plugins/FakePlayer-CE", "total_gb": 100.0, "used_gb": 40.0, "free_gb": 60.0 },\n  "tick": { "tps_1m": 20.0, "tps_5m": 20.0, "tps_15m": 19.98, "mspt": 5.2 },\n  "fakeplayers": { "count": 1, "items": [{ "name": "Bot_1", "world": "world", "location": { "x": 0.5, "y": 64.0, "z": 0.5 }, "busy": false, "actions": [] }] }\n}', err400: '服务异常或采样超时时返回 failure。' },
    { group: '查询', name: 'Prometheus 指标', path: '/metrics', desc: 'Prometheus 文本格式运行指标（JSON 以外的 text/plain）。默认关闭，需要 http-admin.interface.metrics=true 与 metrics scope；仅支持 Authorization 请求头，不支持 ?token=。', params: [], resp200: '# HELP fakeplayer_fakeplayers_online Currently online fake players\n# TYPE fakeplayer_fakeplayers_online gauge\nfakeplayer_fakeplayers_online 3\n# HELP fakeplayer_http_requests_total Total HTTP admin API requests\n# TYPE fakeplayer_http_requests_total counter\nfakeplayer_http_requests_total{method="GET",path="/metrics",status="200"} 15', err400: '接口关闭或 Key 无 metrics 权限返回 403；非 GET 返回 405。' },

    // 生命周期
    { group: '生命周期', name: '生成假人', path: '/spawn', desc: '在第一个世界的出生点生成假人，可按 lifespan 自动移除。', params: [['name', true, '假人名称']], resp200: '{\n  "status": "success"\n}', err400: '缺少 name、名称重复或超出数量限制。' },
    { group: '生命周期', name: '移除假人', path: '/kick', desc: '移除指定假人，效果等同玩家下线。', params: [['name', true, '假人名称']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在。' },
    { group: '生命周期', name: '杀死假人', path: '/kill', desc: '将指定假人的生命值置为 0。', params: [['name', true, '假人名称']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在。' },
    { group: '生命周期', name: '重生假人', path: '/respawn', desc: '重生一个已死亡的假人；存活假人不受影响。', params: [['name', true, '假人名称']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在。' },

    // 聊天
    { group: '聊天', name: '发送聊天', path: '/say', desc: '让假人在公共聊天中发言一次。', params: [['name', true, '假人名称'], ['message', true, '聊天内容']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在或缺少 message。' },
    { group: '聊天', name: 'AI 聊天', path: '/aichat', desc: '让假人通过 OpenAI 兼容接口生成并发送聊天内容，支持公共或私聊模式。', params: [['name', true, '假人名称'], ['mode', false, 'public 或 private，默认 public'], ['target', false, 'private 模式下的真实在线玩家名'], ['interval', false, 'continuous 模式的间隔 tick'], ['continuous', false, '是否持续发言，默认 false']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在、AI 聊天未启用或参数不合法。' },
    { group: '聊天', name: '停止 AI 聊天', path: '/aichat/stop', desc: '停止假人正在运行的 AI 发言。', params: [['name', true, '假人名称']], resp200: '{\n  "status": "success",\n  "stopped": true\n}', err400: '假人不存在。' },

    // 动作
    { group: '动作', name: '设置动作', path: '/action', desc: '给假人设置动作。动作名忽略大小写，并使用下划线风格。', params: [['name', true, '假人名称'], ['action', true, 'ATTACK / MINE / USE / JUMP / LOOK_AT_NEAREST_ENTITY / DROP_ITEM / DROP_STACK / DROP_INVENTORY / SAY / GOTO'], ['count', false, '执行次数，≥ -1'], ['interval', false, '执行间隔 tick，≥ 0'], ['wait', false, '首次执行前等待 tick，≥ 0'], ['message', false, 'SAY 动作必填的发言内容']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在、动作名非法或缺少 message。' },
    { group: '动作', name: '停止动作', path: '/stop', desc: '停止指定假人正在运行的全部动作。', params: [['name', true, '假人名称']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在。' },

    // 移动
    { group: '移动', name: '传送假人', path: '/teleport', desc: '传送假人；缺省的坐标与角度保持当前值。', params: [['name', true, '假人名称'], ['x', false, 'X 坐标，double'], ['y', false, 'Y 坐标，double'], ['z', false, 'Z 坐标，double'], ['yaw', false, '水平朝向'], ['pitch', false, '俯仰角'], ['world', false, '世界名，省略则使用当前世界']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在、坐标不合法或世界不存在。' },
    { group: '移动', name: '设置朝向', path: '/look', desc: '设置假人朝向。direction、at、yaw/pitch 至少提供一项。', params: [['name', true, '假人名称'], ['direction', false, 'NORTH / SOUTH / EAST / WEST / UP / DOWN'], ['at', false, '目标坐标 x,y,z'], ['yaw', false, '水平朝向'], ['pitch', false, '俯仰角']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在或未提供任何朝向参数。' },
    { group: '移动', name: '切换主手', path: '/hold', desc: '切换假人主手所持的物品栏槽位。', params: [['name', true, '假人名称'], ['slot', true, '槽位 1-9']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在或 slot 超出 1-9。' },
    { group: '移动', name: '主副手交换', path: '/swap', desc: '交换假人主手与副手的物品。', params: [['name', true, '假人名称']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在。' },
    { group: '移动', name: '寻路移动', path: '/goto', desc: '让假人寻路到指定坐标；最大距离 1024 格。', params: [['name', true, '假人名称'], ['x', true, 'X 坐标'], ['y', true, 'Y 坐标'], ['z', true, 'Z 坐标'], ['world', false, '世界名，必须与当前世界一致']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在、坐标不合法、距离超过 1024 格或世界不一致。' },
    { group: '移动', name: '设置延迟', path: '/setping', desc: '设置假人在 Tab 列表中显示的延迟。', params: [['name', true, '假人名称'], ['ping', true, '延迟，整数 ≥ 0']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在或 ping 为负数。' },
    { group: '移动', name: '潜行', path: '/sneak', desc: '设置或切换假人的潜行状态。', params: [['name', true, '假人名称'], ['state', false, 'true / false；省略则切换']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在或 state 不是布尔值。' },
    { group: '移动', name: '疾跑', path: '/sprint', desc: '设置或切换假人的疾跑状态。', params: [['name', true, '假人名称'], ['state', false, 'true / false；省略则切换']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在或 state 不是布尔值。' },

    // 事件
    { group: '事件', name: '实时事件流', path: '/events', desc: 'Server-Sent Events（SSE）长连接，实时推送假人生成/死亡/移除/发言、动作开始结束、TPS 低阈值告警与自动调度场景切换。默认关闭。', params: [['types', false, '逗号分隔的事件类型：spawn,death,remove,chat,action,tps,schedule；省略或 all/* 表示全部'], ['token', false, '仅 GET /events 支持用 ?token= 传递令牌（便于浏览器 EventSource），日志自动脱敏；也支持 Authorization: Bearer 请求头']], resp200: 'event: spawn\ndata: {"time":1767225600000,"name":"Bot_1","uuid":"…","world":"world","x":0.5,"y":64.0,"z":0.5,"owner":"Steve"}\n\nevent: chat\ndata: {"time":1767225601000,"name":"Bot_1","uuid":"…","message":"hello"}', err400: 'types 包含未知事件类型或 method 不是 GET。' },

    // 管理
    { group: '管理', name: '脚本列表', path: '/script/list', desc: '列出 script 目录下的 .fpfunction 脚本名称（不含扩展名）。', params: [], resp200: '{\n  "status": "success",\n  "count": 2,\n  "scripts": [\n    "demo",\n    "miner"\n  ]\n}', err400: '服务异常时返回 failure。' },
    { group: '管理', name: '执行脚本', path: '/script/run', desc: '以控制台身份执行 script 目录下的 .fpfunction 脚本，遵守 script.yml 的命令策略。', params: [['name', true, '脚本名称，可带或不带 .fpfunction']], resp200: '{\n  "status": "success",\n  "name": "demo",\n  "started": true\n}', err400: '缺少 name、脚本解析失败或命令被脚本策略禁用。' },
    { group: '管理', name: '执行命令', path: '/cmd', desc: '以假人身份执行命令。风险很高，不要给假人 OP。', params: [['name', true, '假人名称'], ['command', true, '要执行的命令']], resp200: '{\n  "status": "success"\n}', err400: '假人不存在或缺少 command。' },
    { group: '管理', name: '重载配置', path: '/reload', desc: '重载配置、假人延迟显示设置与翻译文件。', params: [], resp200: '{\n  "status": "success"\n}', err400: '配置文件损坏时返回 failure。' },
    { group: '管理', name: '移除全部假人', path: '/kickall', desc: '移除当前全部假人。', params: [], resp200: '{\n  "status": "success",\n  "count": 3\n}', err400: '服务异常时返回 failure。' },
    { group: '管理', name: '杀死全部假人', path: '/killall', desc: '杀死全部存活假人。', params: [], resp200: '{\n  "status": "success",\n  "count": 3\n}', err400: '服务异常时返回 failure。' },
    { group: '管理', name: '全员广播', path: '/sayall', desc: '让全部假人发送同一条聊天消息。', params: [['message', true, '聊天内容']], resp200: '{\n  "status": "success",\n  "count": 3\n}', err400: '缺少 message。' },
  ];

  const GROUP_ORDER = ['查询', '生命周期', '聊天', '动作', '移动', '管理', '事件'];

  const SAMPLE = {
    name: 'builder', message: 'hello', action: 'MINE', count: '10', interval: '20', wait: '0',
    ping: '150', slot: '1', state: 'true', command: 'list',
    x: '100', y: '64', z: '-200', world: 'world', direction: 'NORTH', at: '100,64,-200',
    yaw: '0', pitch: '0', mode: 'public', target: 'Steve', continuous: 'false'
  };
  const EXAMPLE_OVERRIDES = {
    '/status': { pairs: [['name', 'Alice']] },
    '/script/run': { pairs: [['name', 'demo']], urlSearchParams: true },
  };

  function examplePairs(item) {
    const override = EXAMPLE_OVERRIDES[item.path];
    if (override) return override.pairs;
    return item.params.filter((p) => p[1]).map((p) => [p[0], SAMPLE[p[0]] || p[0]]);
  }

  // 详情页与列表共用同一套请求示例模板, 由 api-nav.js 注入到 #examples
  function snippets(item) {
    const url = HOST + item.path;
    const pairs = examplePairs(item);
    const override = EXAMPLE_OVERRIDES[item.path] || {};
    const qs = pairs.map(([k, v]) => k + '=' + encodeURIComponent(v)).join('&');
    const curl = 'curl -H "Authorization: Bearer <token>" \\\n  "' + url + (qs ? '?' + qs : '') + '"';
    const pyParams = pairs.length
      ? '    params={' + pairs.map(([k, v]) => '"' + k + '": "' + v + '"').join(', ') + '},\n'
      : '';
    const py =
      'import requests\n\nresp = requests.get(\n    "' + url + '",\n' + pyParams +
      '    headers={"Authorization": "Bearer <token>"},\n    timeout=10,\n)\nprint(resp.json())';
    let js;
    if (!pairs.length) {
      js = 'const resp = await fetch("' + url + '", {\n  headers: { Authorization: "Bearer <token>" },\n});\nconsole.log(await resp.json());';
    } else if (pairs.length === 1 && !override.urlSearchParams) {
      const [k, v] = pairs[0];
      js = 'const resp = await fetch(\n  "' + url + '?' + k + '=" + encodeURIComponent("' + v + '"),\n  { headers: { Authorization: "Bearer <token>" } },\n);\nconsole.log(await resp.json());';
    } else {
      js = 'const resp = await fetch(\n  "' + url + '?" +\n  new URLSearchParams({ ' +
        pairs.map(([k, v]) => k + ': "' + v + '"').join(', ') + ' }),\n' +
        '  { headers: { Authorization: "Bearer <token>" } },\n);\nconsole.log(await resp.json());';
    }
    let java;
    if (!pairs.length) {
      java = 'import java.net.URI;\nimport java.net.http.*;\n\nHttpRequest request = HttpRequest.newBuilder()\n    .uri(URI.create("' + url + '"))\n    .header("Authorization", "Bearer <token>")\n    .build();\n\nHttpResponse<String> response = HttpClient.newHttpClient()\n    .send(request, HttpResponse.BodyHandlers.ofString());\nSystem.out.println(response.body());';
    } else {
      java = 'import java.net.URI;\nimport java.net.URLEncoder;\nimport java.net.http.*;\n' +
        'import java.nio.charset.StandardCharsets;\nimport java.util.LinkedHashMap;\n' +
        'import java.util.Map;\nimport java.util.stream.Collectors;\n\n' +
        'Map<String, String> params = new LinkedHashMap<>();\n' +
        pairs.map(([k, v]) => 'params.put("' + k + '", "' + v + '");').join('\n') + '\n' +
        'String query = params.entrySet().stream()\n' +
        '    .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))\n' +
        '    .collect(Collectors.joining("&"));\n\n' +
        'HttpRequest request = HttpRequest.newBuilder()\n' +
        '    .uri(URI.create("' + url + '?" + query))\n' +
        '    .header("Authorization", "Bearer <token>")\n' +
        '    .build();\n\n' +
        'HttpResponse<String> response = HttpClient.newHttpClient()\n' +
        '    .send(request, HttpResponse.BodyHandlers.ofString());\nSystem.out.println(response.body());';
    }
    const goImport = pairs.length
      ? 'import (\n    "fmt"\n    "io"\n    "net/http"\n    "net/url"\n)'
      : 'import (\n    "fmt"\n    "io"\n    "net/http"\n)';
    const goParams = pairs.length
      ? '    params := url.Values{}\n' +
        pairs.map(([k, v]) => '    params.Set("' + k + '", "' + v + '")').join('\n') + '\n'
      : '';
    const goTarget = pairs.length ? '"' + url + '?" + params.Encode()' : '"' + url + '"';
    const go = 'package main\n\n' + goImport + '\n\nfunc main() {\n' + goParams +
      '    req, err := http.NewRequest("GET", ' + goTarget + ', nil)\n' +
      '    if err != nil { panic(err) }\n' +
      '    req.Header.Set("Authorization", "Bearer <token>")\n\n' +
      '    resp, err := http.DefaultClient.Do(req)\n' +
      '    if err != nil { panic(err) }\n' +
      '    defer resp.Body.Close()\n' +
      '    body, _ := io.ReadAll(resp.Body)\n' +
      '    fmt.Println(string(body))\n}';

    const csUsings = pairs.length
      ? 'using System;\nusing System.Collections.Generic;\nusing System.Net.Http;'
      : 'using System;\nusing System.Net.Http;';
    const csQuery = pairs.length
      ? 'var query = await new FormUrlEncodedContent(new Dictionary<string, string> {\n' +
        pairs.map(([k, v]) => '    ["' + k + '"] = "' + v + '",').join('\n') + '\n}).ReadAsStringAsync();\n'
      : '';
    const csTarget = pairs.length ? '"' + url + '?" + query' : '"' + url + '"';
    const cs = csUsings + '\n\nusing var client = new HttpClient();\n' +
      'client.DefaultRequestHeaders.Add("Authorization", "Bearer <token>");\n' +
      csQuery +
      'var resp = await client.GetAsync(' + csTarget + ');\n' +
      'Console.WriteLine(await resp.Content.ReadAsStringAsync());';

    const phpParams = pairs.length
      ? '$params = http_build_query([' +
        pairs.map(([k, v]) => "'" + k + "' => '" + v + "'").join(', ') + ']);\n'
      : '';
    const phpTarget = pairs.length ? '"' + url + '?" . $params' : '"' + url + '"';
    const php = '<?php\n' + phpParams +
      '$ch = curl_init(' + phpTarget + ');\n' +
      'curl_setopt_array($ch, [\n' +
      '    CURLOPT_HTTPHEADER => ["Authorization: Bearer <token>"],\n' +
      '    CURLOPT_RETURNTRANSFER => true,\n' +
      ']);\n' +
      'echo curl_exec($ch);';

    const psParams = pairs.length
      ? '$params = @{ ' + pairs.map(([k, v]) => k + ' = "' + v + '"').join('; ') + ' }\n' +
        '$query = ($params.GetEnumerator() | ForEach-Object { "$($_.Key)=$([uri]::EscapeDataString($_.Value))" }) -join "&"\n'
      : '';
    const psTarget = pairs.length ? '"' + url + '?$query"' : '"' + url + '"';
    const ps = '$headers = @{ Authorization = "Bearer <token>" }\n' + psParams +
      'Invoke-RestMethod -Uri ' + psTarget + ' -Headers $headers';

    return [
      { lang: 'cURL', code: curl },
      { lang: 'Python', code: py },
      { lang: 'JavaScript', code: js },
      { lang: 'Java', code: java },
      { lang: 'Go', code: go },
      { lang: 'C#', code: cs },
      { lang: 'PHP', code: php },
      { lang: 'PowerShell', code: ps },
    ];
  }

  // 供 api-nav.js 复用端点数据与请求示例；单页版（#endpointList）不存在时只当数据源
  window.FP_API_ENDPOINTS = endpoints;
  window.FP_API_GROUPS = GROUP_ORDER;
  window.FP_API_SNIPPETS = snippets;
  if (!document.getElementById('endpointList')) return;
  const ERR_400_JSON = (item) => '{\n  "status": "failure",\n  "msg": "' + item.err400.split('。')[0] + '.\n}';
  // 与“通用错误响应”一致的共享错误体
  const SHARED_ERRORS = [
    { code: 401, label: '未授权', json: '{\n  "status": "failure",\n  "msg": "Unauthorized."\n}' },
    { code: 429, label: '限流或锁定', json: '{\n  "status": "failure",\n  "msg": "Too many requests."\n}' },
    { code: 500, label: '内部异常', json: '{\n  "status": "failure",\n  "msg": "Internal error."\n}' },
  ];

  const escapeHtml = (v) => String(v).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const slugOf = (item) => 'ep-' + item.path.replace(/^\//, '').replace(/\//g, '-');
  const sidebarNav = document.getElementById('sidebarNav');
  const list = document.getElementById('endpointList');
  const tocNav = document.getElementById('tocNav');
  const filter = document.getElementById('endpointFilter');

  function codeBlock(code) {
    return '<div class="code-wrap"><pre>' + escapeHtml(code) + '</pre>' +
      '<button type="button" class="copy-btn" aria-label="复制">复制</button></div>';
  }

  function paramsSection(item) {
    if (!item.params.length) return '<p class="no-params">该接口不需要参数。</p>';
    return '<table class="api-table"><thead><tr><th>参数</th><th>必需</th><th>说明</th></tr></thead><tbody>' +
      item.params.map((p) =>
        '<tr><td><code>' + escapeHtml(p[0]) + '</code></td><td>' + (p[1] ? '是' : '否') + '</td><td>' + escapeHtml(p[2]) + '</td></tr>').join('') +
      '</tbody></table>';
  }

  function cardHtml(item) {
    const snips = snippets(item);
    return '<details class="ep-card" id="' + slugOf(item) + '" data-path="' + escapeHtml(item.path) + '"' +
      ' data-search="' + escapeHtml((item.group + ' ' + item.name + ' ' + item.path + ' ' + item.desc + ' ' +
        item.params.map((p) => p[0]).join(' ')).toLowerCase()) + '">' +
      '<summary>' +
      '<span class="method-badge">GET</span>' +
      '<code class="ep-path">' + escapeHtml(item.path) + '</code>' +
      '<span class="ep-name">' + escapeHtml(item.name) + '</span>' +
      '<span class="ep-arrow" aria-hidden="true"></span>' +
      '</summary>' +
      '<div class="ep-body">' +
      '<p class="ep-group"><span class="ep-tag">' + escapeHtml(item.group) + '</span>' + escapeHtml(item.desc) + '</p>' +
      '<h4>请求参数</h4>' + paramsSection(item) +
      '<h4>响应</h4>' +
      '<div class="resp-block ok"><h5>200 / 请求成功</h5>' + codeBlock(item.resp200) + '</div>' +
      '<div class="resp-block err"><h5>400 / 请求失败</h5><p class="resp-note">' + escapeHtml(item.err400) + '</p>' +
      codeBlock(ERR_400_JSON(item)) + '</div>' +
      '<div class="resp-block err shared"><h5>401 / 429 / 500</h5><p class="resp-note">未授权、限流与内部异常，响应体见上方「通用错误响应」。</p></div>' +
      '<h4>请求示例</h4>' +
      '<div class="lang-tabs">' + snips.map((s, i) =>
        '<button type="button" class="lang-tab' + (i === 0 ? ' active' : '') + '" data-lang="' + i + '">' + escapeHtml(s.lang) + '</button>').join('') +
      '</div>' +
      '<div class="lang-panels">' + snips.map((s, i) =>
        '<div class="lang-panel' + (i === 0 ? ' active' : '') + '" data-lang="' + i + '">' + codeBlock(s.code) + '</div>').join('') +
      '</div>' +
      '</div></details>';
  }

  function renderSidebar() {
    let html = '';
    GROUP_ORDER.forEach((group) => {
      const items = endpoints.filter((e) => e.group === group);
      html += '<p class="nav-group" data-group="' + escapeHtml(group) + '">' + escapeHtml(group) + '</p>';
      items.forEach((item) => {
        html += '<a class="side-item" href="#' + slugOf(item) + '" data-slug="' + slugOf(item) + '">' +
          '<span class="method-badge">GET</span><span class="side-name">' + escapeHtml(item.name) + '</span></a>';
      });
    });
    sidebarNav.innerHTML = html;
  }

  function renderCards() {
    let html = '';
    GROUP_ORDER.forEach((group) => {
      const items = endpoints.filter((e) => e.group === group);
      html += '<section class="ep-section" id="group-' + escapeHtml(group) + '" data-group="' + escapeHtml(group) + '">' +
        '<h2 class="group-title">' + escapeHtml(group) + '</h2>' +
        items.map(cardHtml).join('') +
        '</section>';
    });
    list.innerHTML = html;
  }

  function renderToc() {
    let html = '<a href="#overview">总览</a>' +
      '<a href="#general-auth">启用与鉴权</a>' +
      '<a href="#general-status">通用错误响应</a>' +
      '<a href="#general-security">安全建议</a>';
    GROUP_ORDER.forEach((group) => {
      html += '<a class="toc-group" href="#group-' + escapeHtml(group) + '">' + escapeHtml(group) + '</a>';
      endpoints.filter((e) => e.group === group).forEach((item) => {
        html += '<a class="toc-ep" href="#' + slugOf(item) + '" data-toc="' + slugOf(item) + '">' +
          '<code>' + escapeHtml(item.path) + '</code></a>';
      });
    });
    tocNav.innerHTML = html;
  }

  // ---------- 交互 ----------

  // 代码块复制：事件委托，覆盖页面里所有 .copy-btn
  document.addEventListener('click', (e) => {
    const btn = e.target.closest('.copy-btn');
    if (!btn) return;
    const pre = btn.parentElement.querySelector('pre');
    if (pre && navigator.clipboard) navigator.clipboard.writeText(pre.textContent);
    btn.textContent = '已复制';
    btn.classList.add('copied');
    setTimeout(() => { btn.textContent = '复制'; btn.classList.remove('copied'); }, 1200);
  });

  // 多语言示例切换
  list.addEventListener('click', (e) => {
    const tab = e.target.closest('.lang-tab');
    if (!tab) return;
    const card = tab.closest('.ep-card');
    card.querySelectorAll('.lang-tab').forEach((t) => t.classList.toggle('active', t === tab));
    card.querySelectorAll('.lang-panel').forEach((p) => p.classList.toggle('active', p.dataset.lang === tab.dataset.lang));
  });

  // 侧栏点击：展开对应卡片再跳转
  document.addEventListener('click', (e) => {
    const link = e.target.closest('a[data-slug], a[data-toc]');
    if (!link) return;
    const slug = link.dataset.slug || link.dataset.toc;
    const card = document.getElementById(slug);
    if (card && card.tagName === 'DETAILS') card.open = true;
    // 不 preventDefault，保留原生锚点跳转（带平滑滚动）
  });

  // 搜索过滤：卡片 + 侧栏 + 分组标题 + TOC
  function applyFilter() {
    const kw = filter.value.trim().toLowerCase();
    list.querySelectorAll('.ep-card').forEach((card) => {
      card.style.display = !kw || card.dataset.search.includes(kw) ? '' : 'none';
    });
    list.querySelectorAll('.ep-section').forEach((section) => {
      const visible = Array.from(section.querySelectorAll('.ep-card')).some((c) => c.style.display !== 'none');
      section.style.display = visible ? '' : 'none';
    });
    sidebarNav.querySelectorAll('a.side-item').forEach((a) => {
      const card = document.getElementById(a.dataset.slug);
      a.style.display = !kw || (card && card.style.display !== 'none') ? '' : 'none';
    });
    sidebarNav.querySelectorAll('.nav-group').forEach((h) => {
      let next = h.nextElementSibling, any = false;
      while (next && !next.classList.contains('nav-group')) {
        if (next.tagName === 'A' && next.style.display !== 'none') any = true;
        next = next.nextElementSibling;
      }
      h.style.display = any ? '' : 'none';
    });
    document.querySelectorAll('.overview-card').forEach((el) => {
      el.style.display = kw ? 'none' : '';
    });
    tocNav.querySelectorAll('.toc-ep').forEach((a) => {
      const card = document.getElementById(a.dataset.toc);
      a.style.display = !kw || (card && card.style.display !== 'none') ? '' : 'none';
    });
  }
  filter.addEventListener('input', applyFilter);

  // TOC / 侧栏滚动高亮
  function highlightScroll() {
    const headings = document.querySelectorAll('.api-hero, .overview-card, .ep-section, .ep-card');
    let current = null;
    const line = window.innerHeight * 0.28;
    headings.forEach((el) => {
      if (el.style.display === 'none') return;
      if (el.getBoundingClientRect().top <= line) current = el;
    });
    if (!current) current = headings[0];
    const slug = current.id && (current.tagName === 'DETAILS' ||
      current.classList.contains('ep-section') ||
      current.classList.contains('overview-card') ||
      current.classList.contains('api-hero')) ? current.id : '';
    tocNav.querySelectorAll('a').forEach((a) =>
      a.classList.toggle('active', slug && (a.dataset.toc === slug || a.getAttribute('href') === '#' + slug)));
    sidebarNav.querySelectorAll('a.side-item').forEach((a) =>
      a.classList.toggle('active', slug && a.dataset.slug === slug));
  }
  let tick = false;
  window.addEventListener('scroll', () => {
    if (tick) return;
    tick = true;
    requestAnimationFrame(() => { tick = false; highlightScroll(); });
  }, { passive: true });

  renderSidebar();
  renderCards();
  renderToc();
  highlightScroll();
})();
