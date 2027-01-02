    (function () {
      const configItems = [];
      const aiItems = [];
      const scriptItems = [];

      function add(group, path, v, t, d, n) {
        configItems.push({ group, path, v, t, d, n: n || '' });
      }
      function addAi(group, path, v, t, d, n) {
        aiItems.push({ group, path, v, t, d, n: n || '' });
      }
      function addScript(group, path, v, t, d, n) {
        scriptItems.push({ group, path, v, t, d, n: n || '' });
      }

      add('基础', 'version', 59, 'int', '配置模板版本，由插件在升级配置时自动维护。', '不要手动修改；改错会导致配置升级逻辑误判。');
      add('语言 / Language', 'i18n.locale', 'zh', 'string', '插件消息与命令帮助使用的语言。', '可选：en、zh、zh_cn、zh_tw、zh_hk、ja、pt_br、ru、pl、es、tr、fr、de。大小写不敏感，连字符也会被接受。');
      add('数量限制 / Limits', 'server-limit', 1000, 'int', '整台服务器同时存在的假人总数上限。');
      add('数量限制 / Limits', 'player-limit', 1, 'int', '每个玩家默认可召唤的假人数量上限。');
      add('数量限制 / Limits', 'spawn-limit', {}, 'map', '按权限给特定玩家更高的召唤上限，键名为权限后缀。', '权限格式为 fakeplayer.spawn.limit.<名称>；拥有多个时取最大值；OP 不受限制。配置示例：vip: 10。');
      add('数量限制 / Limits', 'detect-ip', true, 'bool', '同一 IP 的玩家共享 player-limit，防止开小号刷假人。');
      add('经济 / Economy', 'economy.enabled', false, 'bool', '是否通过 Vault 向假人创建者计费。', '未安装 Vault 或经济实现时整块静默跳过。');
      add('经济 / Economy', 'economy.op-exempt', true, 'bool', 'OP 是否免除所有经济费用。');
      add('经济 / Economy', 'economy.cost.spawn', 0.0, 'float', '生成一个假人向创建者收取的费用。', '启动恢复的假人不会再次扣费；生成失败会退款。');
      add('经济 / Economy', 'economy.cost.say', 0.0, 'float', '假人每次公共发言收取的费用。', '通过可取消的 FakeplayerSayEvent 在广播前扣费。');
      add('经济 / Economy', 'economy.cost.aichat.flat', 0.0, 'float', 'AI 聊天固定单价。', '大于 0 时优先于下面的 token 单价。');
      add('经济 / Economy', 'economy.cost.aichat.prompt-per-1k', 0.0, 'float', 'AI 聊天每 1000 prompt tokens 的费用。');
      add('经济 / Economy', 'economy.cost.aichat.completion-per-1k', 0.0, 'float', 'AI 聊天每 1000 completion tokens 的费用。', '请求前按最大可能用量检查余额，响应后按实际 usage 扣费。');
      add('名称 / Naming', 'name-template', '', 'string', '默认名称模板。留空时使用创建者名称加序号。', '支持 %c 代表创建者名称；建议只用字母、数字、下划线，长度不超过 16，且不要以 - 开头。');
      add('名称 / Naming', 'name-prefix', '', 'string', '名称前缀，自动生成和自定义名称都会加上。');
      add('名称 / Naming', 'name-suffix', '', 'string', '名称后缀，自动生成和自定义名称都会加上。', '自动生成的名称会先追加 _序号 再加后缀，总长仍不要超过 16。');
      add('名称 / Naming', 'name-pattern', '^[a-zA-Z0-9_]+$', 'regex', '自定义名称允许的字符，必须是完整匹配的正则表达式。', '自定义名称需要 fakeplayer.spawn.name 权限。');
      add('名称 / Naming', 'name-pool.enabled', false, 'bool', '是否启用内置中英文名字池。', '默认关闭；开启后生成假人按权重从内置词库随机取名并检查在线重名，无法抽取时回退到 name-template。');
      add('名称 / Naming', 'name-pool.chinese-ratio', 50, 'int', '中文拼音名字的抽取比例（0-100）。', '0 表示全部英文，100 表示全部中文拼音；名字池始终按权重在所选语言内抽取。');
      add('名称 / Naming', 'name-pool.weights.common', 3, 'float', 'common 等级名字的抽取权重。', '数值越大出现越频繁；0 表示不使用该等级。');
      add('名称 / Naming', 'name-pool.weights.normal', 2, 'float', 'normal 等级名字的抽取权重。', '数值越大出现越频繁；0 表示不使用该等级。');
      add('名称 / Naming', 'name-pool.weights.rare', 1, 'float', 'rare 等级名字的抽取权重。', '数值越大出现越频繁；0 表示不使用该等级。');
      add('名称 / Naming', 'name-pool.chinese.common', [], 'list', '追加到内置中文拼音词库 common 等级的自定义名字。', '只能包含字母、数字和下划线，长度 3-16。');
      add('名称 / Naming', 'name-pool.chinese.normal', [], 'list', '追加到内置中文拼音词库 normal 等级的自定义名字。', '只能包含字母、数字和下划线，长度 3-16。');
      add('名称 / Naming', 'name-pool.chinese.rare', [], 'list', '追加到内置中文拼音词库 rare 等级的自定义名字。', '只能包含字母、数字和下划线，长度 3-16。');
      add('名称 / Naming', 'name-pool.english.common', [], 'list', '追加到内置英文词库 common 等级的自定义名字。', '只能包含字母、数字和下划线，长度 3-16。');
      add('名称 / Naming', 'name-pool.english.normal', [], 'list', '追加到内置英文词库 normal 等级的自定义名字。', '只能包含字母、数字和下划线，长度 3-16。');
      add('名称 / Naming', 'name-pool.english.rare', [], 'list', '追加到内置英文词库 rare 等级的自定义名字。', '只能包含字母、数字和下划线，长度 3-16。');
      add('名称 / Naming', 'name-style', 'gray, italic', 'string', '假人在 Tab 列表中显示的颜色与格式。', '可用颜色包括 black、gold、white 等；格式包括 bold、italic、underlined 等。');
      add('存活与存档 / Lifespan', 'lifespan', 0, 'int', '假人存活时间，单位为分钟；0 表示永久。');
      add('存活与存档 / Lifespan', 'persistent-data', true, 'bool', '是否保存假人的背包、位置等存档数据。', '关闭时建议同时开启 drop-inventory-on-quiting，避免物品丢失。');
      add('存活与存档 / Lifespan', 'restore-on-start', false, 'bool', '记录在线假人，并在下次服务器启动时恢复位置与创建者。');
      add('数据库 / Database', 'database.type', 'sqlite', 'string', '数据存储类型。', '目前只支持 sqlite 和 mysql。切换到 mysql 后执行 /fp migrate-db 迁移旧数据。');
      add('数据库 / Database', 'database.mysql.host', '127.0.0.1', 'string', 'MySQL 主机地址。');
      add('数据库 / Database', 'database.mysql.port', 3306, 'int', 'MySQL 端口。');
      add('数据库 / Database', 'database.mysql.database', 'fakeplayer', 'string', '数据库名，需要预先创建空库。');
      add('数据库 / Database', 'database.mysql.username', 'root', 'string', '数据库用户名。');
      add('数据库 / Database', 'database.mysql.password', '', 'password', '数据库密码。');
      add('数据库 / Database', 'database.mysql.parameters', 'useSSL=false&characterEncoding=utf8', 'string', '附加到 JDBC 连接串的参数。');
      add('数据库 / Database', 'database.mysql.max-pool-size', 6, 'int', '数据库连接池大小。');
      add('数据库 / Database', 'database.mysql.connection-timeout', 5000, 'int', '获取连接的超时时间，单位毫秒。');
      add('跟随下线 / Follow quitting', 'follow-quiting', true, 'bool', '创建者下线时，其假人跟随下线。', '玩家只是切换服务器时不会触发。');
      add('跟随下线 / Follow quitting', 'follow-quiting-force', false, 'bool', '创建者退出后立即清理其假人，而不是等待定时轮询。', '开启后会绕过“仅切换服务器不触发”的判断。');
      add('跟随下线 / Follow quitting', 'follow-quiting-force-delay', 3, 'int', '立即清理前的等待秒数。', '创建者在这段时间内重连，则不会清理其假人。');
      add('移除与死亡 / Removal', 'drop-inventory-on-quiting', false, 'bool', '假人被移除时是否掉落背包物品。');
      add('移除与死亡 / Removal', 'kick-on-dead', true, 'bool', '假人死亡时是否直接踢出。', '设为 false 后可以用 /fp respawn 重生。');
      add('移除与死亡 / Removal', 'death-message', false, 'bool', '是否广播假人的死亡消息。', '仅在 kick-on-dead 为 true 时生效。');
      add('移除与死亡 / Removal', 'advancements', true, 'bool', '假人是否像真实玩家一样达成并播报成就。', '关闭后不会授予任何进度，也不会写入进度存档。');
      add('兼容性 / Compatibility', 'prevent-kicking.mode', 'ON_SPAWNING', 'string', '防止假人被其它插件或 /kick 踢出。', '可选 NEVER、ON_SPAWNING、ALWAYS。登录插件在下 1 tick 踢人时用 ALWAYS；旧版 prevent-kicking: ON_SPAWNING 标量写法仍兼容。');
      add('兼容性 / Compatibility', 'prevent-kicking.ignore-reasons', [], 'list', '按踢出原因关键字忽略（不区分大小写的子串匹配），命中时取消本次踢出。', '适合屏蔽 failed to inject into a channel、login timeout、登录超时等第三方误踢；留空表示不启用；假人插件自身移除原因始终优先。');
      add('兼容性 / Compatibility', 'forced-execution', false, 'bool', '在不支持的 MC 版本上强制运行，忽略 NMSBridge 版本检查。', '可能导致 NMS 不兼容崩溃，仅用于测试新版本。');
      add('兼容性 / Compatibility', 'share-fakeplayer', false, 'bool', '是否允许不同玩家共享同一个假人。', '开启后同一名称始终对应同一 UUID；关闭时绑定会保留到 /fp rename 等操作解绑。');
      add('性能保护 / TPS protection', 'tps-adaptive.enabled', false, 'bool', '按最近 1 分钟平均 TPS 动态调整每位玩家的假人上限。');
      add('性能保护 / TPS protection', 'tps-adaptive.interval', 60, 'int', 'TPS 检测间隔，单位秒。');
      add('性能保护 / TPS protection', 'tps-adaptive.threshold', 17.0, 'float', 'TPS 阈值；低于它每个周期降 1，恢复后每个周期升 1。');
      add('性能保护 / TPS protection', 'tps-adaptive.min-count', 1, 'int', '动态上限的最低值。');
      add('代理同步 / Proxy sync', 'proxy-sync.enabled', false, 'bool', '是否启用跨代理 / 跨服假人数量同步。', '把同一个 jar 放进 Velocity / BungeeCord 代理的 plugins/ 目录; 未启用时统计保持单服口径。');
      add('代理同步 / Proxy sync', 'proxy-sync.interval', 5, 'int', '向代理上报本服假人数量的周期，单位秒。');
      add('代理同步 / Proxy sync', 'proxy-sync.batch-commands', false, 'bool', '是否允许代理端通过 /fpbatch run 在本服远程执行 /fp 命令。', '默认关闭；需要同时把本项 secret 与代理端 plugins/FakePlayer-CE/proxy.properties 中的 secret 设为一致，否则请求会被拒绝。');
      add('代理同步 / Proxy sync', 'proxy-sync.secret', '', 'password', '代理端批量管理命令的共享签名密钥。', '与代理端自动生成的 proxy.properties 中的 secret 保持一致；留空时批量命令不可用。');
      add('自动调度 / Auto schedule', 'auto-schedule.enabled', false, 'bool', '是否启用时段 / 负载自动调度。', '只管理创建者为 AutoSchedule 的假人，不影响玩家手动召唤的假人；默认关闭。');
      add('自动调度 / Auto schedule', 'auto-schedule.interval', 30, 'int', '调度周期，单位秒。');
      add('自动调度 / Auto schedule', 'auto-schedule.batch-size', 2, 'int', '每周期最多增减的假人数量。', '0 表示不限制；小批量逐步增减可以避免瞬间生成或移除大量实体。');
      add('自动调度 / Auto schedule', 'auto-schedule.default-profile', 'balanced', 'string', '自动场景未匹配到任何场景时使用的兜底档位。');
      add('自动调度 / Auto schedule', 'auto-schedule.scene', 'auto', 'string', '默认场景设置：auto 按场景条件自动匹配，或填写一个场景名固定使用。', '可用 /fp schedule scene <auto|场景名> 临时切换，不写回配置文件；/fp reload 后恢复这里的值。');
      add('自动调度 / Auto schedule', 'auto-schedule.profiles', {}, 'map', '档位定义表，每个档位包含 count、per-player、max。', '目标数量 = clamp(count + floor(在线真人数 * per-player), 0, max)；max 为 0 表示不封顶。');
      add('自动调度 / Auto schedule', 'auto-schedule.scenes', {}, 'map', '场景定义表，按配置顺序取第一个满足全部条件的场景。', '支持 time、weekdays、min-online、max-online、min-tps、max-tps；未写的条件不参与匹配。');
      add('性能保护 / TPS protection', 'action-per-tick-limit', 200, 'int', '每 tick 可执行的假人动作总数上限。', '0 或负数表示不限制；大量 interval=1 动作可能占满主线程。');
      add('性能保护 / TPS protection', 'entity-tick-per-tick-limit', 0, 'int', '每 tick 最多执行完整实体运算的假人数上限。', '假人数超过上限时按创建顺序分片轮转，移动与寻路会按比例变慢；0 或负数表示不限制。');
      add('GOTO 寻路 / GOTO navigation', 'goto.unstuck.teleport', true, 'bool', '假人卡住时是否允许传送到目标附近的可站立位置。', '同时受 fakeplayer.command.goto.teleport 权限控制。');
      add('GOTO 寻路 / GOTO navigation', 'goto.unstuck.dig', false, 'bool', '假人卡住时是否允许挖掉正前方的阻挡方块。', '同时受 fakeplayer.command.goto.dig 权限控制；会触发方块破坏事件。');
      add('GOTO 寻路 / GOTO navigation', 'goto.unreachable.dig', false, 'bool', '目标附近没有落脚点时是否允许挖掘出落脚点。', '同时受 fakeplayer.command.goto.unreachable-dig 权限控制。');
      add('GOTO 寻路 / GOTO navigation', 'goto.pathfinding.enabled', false, 'bool', '是否启用实验性 A* 方块寻路，绕开障碍与上下地形。', '默认关闭；寻路失败会回退到挖方块/传送兜底，计算在假人所属实体线程限时执行。');
      add('GOTO 寻路 / GOTO navigation', 'goto.pathfinding.max-nodes', 3000, 'int', '单次 A* 寻路最多扩展的节点数。', '越大越能绕复杂地形，但耗时更高；与 time-budget-ms 任一到达即停止。');
      add('GOTO 寻路 / GOTO navigation', 'goto.pathfinding.time-budget-ms', 4, 'int', '单次 A* 寻路的时间预算，单位毫秒。');
      add('GOTO 寻路 / GOTO navigation', 'goto.pathfinding.max-distance', 64, 'int', '超过此水平距离跳过寻路直接走直线，0 表示不限制。', '远距离寻路代价高，建议保持默认。');
      add('命令钩子 / Command hooks', 'pre-spawn-commands', ['', ''], 'list', '创建假人之前执行的命令，可用于加白名单。');
      add('命令钩子 / Command hooks', 'post-spawn-commands', ['', ''], 'list', '假人正在加入游戏时执行的命令（PlayerJoinEvent 内）。');
      add('命令钩子 / Command hooks', 'after-spawn-commands', ['', ''], 'list', '假人创建完成后执行的命令，可用于分配权限组。');
      add('命令钩子 / Command hooks', 'self-commands', ['', ''], 'list', '由假人自己执行的命令，常用于登录。');
      add('命令钩子 / Command hooks', 'post-quit-commands', ['', ''], 'list', '假人正在退出时执行的命令，此时假人仍在线。');
      add('命令钩子 / Command hooks', 'after-quit-commands', ['', ''], 'list', '假人退出游戏后执行的命令，可用于清理数据。');
      add('默认特性 / Default features', 'default-features.collidable', true, 'bool', '假人是否拥有碰撞箱。');
      add('默认特性 / Default features', 'default-features.pickup_items', true, 'bool', '假人是否自动拾取物品。');
      add('默认特性 / Default features', 'default-features.skin', true, 'bool', '是否为假人加载皮肤。');
      add('默认特性 / Default features', 'default-features.look_at_entity', false, 'bool', '假人是否自动看向附近实体。');
      add('默认特性 / Default features', 'default-features.invulnerable', true, 'bool', '假人是否免疫一切伤害，包括摔落、溺水、虚空与生物攻击。', '对已存在的假人可用 /fp config set invulnerable false 立即生效。');
      add('默认特性 / Default features', 'default-features.replenish', false, 'bool', '是否开启自动补货。');
      add('默认特性 / Default features', 'default-features.replace_tools', false, 'bool', '是否开启工具自动替换。', '按假人开启：/fp config set replace_tools true。');
      add('默认特性 / Default features', 'default-features.autofish', false, 'bool', '是否开启自动钓鱼。');
      add('默认特性 / Default features', 'default-features.auto_eat', false, 'bool', '是否开启自动进食。', '按假人开启：/fp config set auto_eat true；具体阈值见 auto-eat 段。');
      add('默认特性 / Default features', 'default-features.wolverine', false, 'bool', '是否开启 Wolverine 行为。');
      add('默认特性 / Default features', 'default-features.aichat_fake_inventory', false, 'bool', 'AI 聊天是否把假人背包作为上下文。', '还需要 ai-chat.yml 的 inventory-context.fakeplayer 同时开启。');
      add('默认特性 / Default features', 'default-features.aichat_questioner_inventory', false, 'bool', 'AI 聊天是否把提问者背包作为上下文。', '还需要 ai-chat.yml 的 inventory-context.questioner 同时开启。');
      add('默认特性 / Default features', 'default-features.simulation_distance', -1, 'int', '以假人为中心的模拟距离，单位为区块。', '-1 表示沿用世界设置。');
      add('补货与工具 / Replenish', 'replenish.tools.durability-threshold', 0, 'int', '自动补货时修复工具的耐久百分比阈值。', '取值 0-100；0 表示不自动修复。');
      add('补货与工具 / Replenish', 'tool-replacement.remaining-durability-threshold', 10, 'int', '带经验修补的工具剩余耐久低于该值时替换。');
      add('背包查看 / Invsee', 'invsee-implement', 'AUTO', 'enum', '背包查看实现方式。', 'AUTO 自动使用 OpenInv；SIMPLE 是内置实现，但无法查看或编辑装备栏。');
      add('背包查看 / Invsee', 'allow-non-op-open-inv', false, 'bool', '是否允许非 OP 玩家打开假人背包。');
      add('延迟显示 / Ping', 'custom-ping', '', 'string', '假人在 Tab 列表显示的延迟。', '单个数字表示固定值；“20,50”表示范围内随机；留空或负数表示使用真实延迟。');
      add('延迟显示 / Ping', 'custom-ping-dynamic', false, 'bool', '是否让延迟在 custom-ping 配置的区间内小幅波动。');
      add('延迟显示 / Ping', 'custom-ping-dynamic-step', 2, 'int', '每次波动的最大步长，实际变化在 [-step, +step] 内随机。');
      add('延迟显示 / Ping', 'custom-ping-dynamic-broadcast', true, 'bool', '波动后是否立即刷新 TAB 延迟。', '关闭时最多要等原版下一次 TAB 刷新。');
      add('延迟显示 / Ping', 'custom-ping-dynamic-interval', 200, 'int', '动态延迟的更新间隔，单位 tick。');
      add('TAB 排序 / TAB sorting', 'tab-sort.enabled', false, 'bool', '是否按 LuckPerms 分组排列假人的 TAB 条目。', '未安装 LuckPerms 时仍会按默认组排序。');
      add('TAB 排序 / TAB sorting', 'tab-sort.default-group', 'default', 'string', '读不到 LuckPerms 主分组时使用的默认组。');
      add('TAB 排序 / TAB sorting', 'tab-sort.show-group-prefix', true, 'bool', '是否把 LuckPerms 组前缀 / 后缀显示在 TAB 中。');
      add('自动登录 / Auto login', 'auto-login.command.enabled', false, 'bool', '命令模板登录总开关。', 'AuthMe / CatSeedLogin / LibreLogin / LibreLoginNext 会自动免登录，通常无需开启。');
      add('自动登录 / Auto login', 'auto-login.command.register', '/reg %password% %password%', 'command', '注册命令模板，%password% 会替换为数据库密码。');
      add('自动登录 / Auto login', 'auto-login.command.login', '/login %password%', 'command', '登录命令模板，%password% 会替换为数据库密码。');
      add('自动登录 / Auto login', 'auto-login.command.change-password', '/changepassword %oldpassword% %newpassword% %newpassword%', 'command', '修改密码命令模板，供 /fp changepassword 使用。', '默认是 AuthMe 风格；若插件使用 /changepw 请自行修改。');
      add('自动登录 / Auto login', 'auto-login.random-password.charset', '', 'string', '随机密码字符集。', '留空表示不自动生成，此时需要先用 /fp password 手动设置密码。');
      add('自动登录 / Auto login', 'auto-login.random-password.length', 12, 'int', '生成的随机密码长度。');
      add('更新 / Updates', 'check-for-updates', true, 'bool', '是否检查 GitHub Releases 上的新 fp.buildN。', '只负责提示，不会下载。');
      add('更新 / Updates', 'update-check-interval-hours', 24, 'int', '重复检查间隔，单位小时。', '0 表示只在开服时检查一次；同一新版本只提示一次。');
      add('更新 / Updates', 'update-download', false, 'bool', '发现新版本时是否把更新包下载到 plugins/update。', '只有 Paper 系核心会自动替换，CraftBukkit / Spigot 需手动移动。');
      add('更新 / Updates', 'update-download-timeout-seconds', 60, 'int', '更新包下载超时，单位秒。');
      add('更新 / Updates', 'update-ignore-ssl-errors', false, 'bool', '检查或下载更新时跳过 HTTPS 证书校验。', '只在证书链损坏的内网镜像或代理场景开启；开启后无法防御中间人攻击。');
      add('纯 packet 假人 / Packet-only fake players', 'packet-only.max', 100, 'int', '服务器允许的 packet-only 假人总数。', '0 表示不限制。');
      add('纯 packet 假人 / Packet-only fake players', 'packet-only.latency', 20, 'int', 'packet-only 假人在 Tab 列表中显示的延迟。', '仅显示值，不代表真实网络连接。');

      add('HTTP 管理 / HTTP admin', 'http-admin.enabled', false, 'bool', '是否启用 HTTP 远程管理接口。', '所有接口都有副作用，不要把服务暴露给不可信来源。');
      add('HTTP 管理 / HTTP admin', 'http-admin.host', '0.0.0.0', 'string', '监听地址。', '0.0.0.0 表示监听所有网卡；生产环境建议绑定内网地址并配合白名单。');
      add('HTTP 管理 / HTTP admin', 'http-admin.port', 3253, 'int', '监听端口。');
      add('HTTP 管理 / HTTP admin', 'http-admin.token', '', 'password', '鉴权令牌，通过 Authorization 请求头传递。', '留空时启动时随机生成并打印到控制台；建议使用足够长的随机字符串。');
      add('HTTP 管理 / HTTP admin', 'http-admin.keys', [], 'list', '具名细粒度 API Key 列表（每项 name / token / endpoints，可选 blocked-players）。', 'endpoints 使用 interface.* 同名接口，写 * 表示全部；未列出的接口返回 403；blocked-players 仅禁止该 Key 调用指定假人，并与全局黑名单取并集；旧 token 仍有全部权限；修改后需重启。');
      add('HTTP 管理 / HTTP admin', 'http-admin.allow-get', true, 'bool', '是否允许 GET 请求。', '关闭后只接受 POST；令牌始终走请求头，参数仍在 query 中。');
      add('HTTP 管理 / HTTP admin', 'http-admin.allowed-hosts', [], 'list', 'Host / Origin 白名单，留空表示不校验。', '可缓解 DNS rebinding。');
      add('HTTP 管理 / HTTP admin', 'http-admin.blocked-players', [], 'list', '全局禁止通过 HTTP API 查询或操作的假人名称列表。', '大小写不敏感，写游戏内实际名称；对所有 Key 和旧 token 生效，并与每个 Key 的 blocked-players 取并集；命中返回 403，批量接口跳过；修改后需重载生效。');
      add('HTTP 管理 / HTTP admin', 'http-admin.cors.enabled', false, 'bool', '是否启用跨域请求。', '关闭时不返回 Access-Control-* 响应头，浏览器会阻止跨域调用。');
      add('HTTP 管理 / HTTP admin', 'http-admin.cors.allowed-origins', [], 'list', '允许的跨域来源，例如 https://panel.example.com。', '* 表示允许任意来源，请谨慎使用。');
      add('HTTP 管理 / HTTP admin', 'http-admin.cors.max-age', 600, 'int', '预检 OPTIONS 结果的缓存秒数。');
      add('HTTP 管理 / HTTP admin', 'http-admin.rate-limit.requests-per-minute', 120, 'int', '每个来源 IP 每分钟允许的请求数。');
      add('HTTP 管理 / HTTP admin', 'http-admin.rate-limit.auth-failures', 10, 'int', '连续鉴权失败多少次后锁定来源 IP。', '0 表示不锁定。');
      add('HTTP 管理 / HTTP admin', 'http-admin.rate-limit.lockout-seconds', 60, 'int', '锁定时长，单位秒。');
      add('HTTP 管理 / HTTP admin', 'http-admin.interface.metrics', false, 'bool', '是否开放 GET /metrics Prometheus 指标接口。', '默认关闭；需要 allow-get=true，API Key 的 endpoints 需包含 metrics；仅支持 Authorization 请求头，不支持 ?token=。');
      add('HTTP 管理 / HTTP admin', 'http-admin.events.enabled', false, 'bool', '是否启用 GET /events Server-Sent Events 实时事件流。', '默认关闭；需要 http-admin.allow-get=true；接口 scope 为 events，可在 http-admin.keys 的 endpoints 中单独授权；仅 /events 的 GET 支持 ?token= 查询参数鉴权。');
      add('HTTP 管理 / HTTP admin', 'http-admin.events.heartbeat-seconds', 15, 'int', 'SSE 心跳间隔秒数（1-25）。', '超过 25 秒会超过底层 30 秒空闲超时；心跳以注释帧 : heartbeat 发送。');
      add('HTTP 管理 / HTTP admin', 'http-admin.events.max-connections', 16, 'int', 'SSE 同时允许的最大连接数（1-64）。', '超过上限返回 429；所有连接共享此上限。');
      add('HTTP 管理 / HTTP admin', 'http-admin.events.max-connections-per-key', 4, 'int', '每个 API Key 最多同时保持的 SSE 连接数。', '超过返回 429；旧 token 也按同一个 key 身份计数。');
      add('HTTP 管理 / HTTP admin', 'http-admin.events.queue-size', 256, 'int', '每个 SSE 连接的待发送事件队列上限。', '慢客户端队列满时丢弃低优先级事件并发送 event: overflow；高优先级事件会挤掉低优先级旧事件。');
      add('HTTP 管理 / HTTP admin', 'http-admin.events.tps-threshold', 16.0, 'float', 'TPS 低阈值告警；低于该值时推送 tps 事件。', '0 表示关闭；每 5 秒采样一次。');
      add('HTTP 管理 / HTTP admin', 'http-admin.events.tps-cooldown-seconds', 30, 'int', '两次 TPS 低阈值告警的最小间隔秒数。');
      add('审计日志 / Audit', 'audit.enabled', false, 'bool', '是否启用操作审计日志。', '记录管理员命令与 HTTP API 调用，JSON Lines 按天写入 plugins/FakePlayer-CE/audit/；默认关闭。');
      add('审计日志 / Audit', 'audit.retention-days', 30, 'int', '审计日志保留天数。', '0 表示不自动清理；过期文件在写入新一天日志时清理。');
      add('审计日志 / Audit', 'audit.log-commands', false, 'bool', '是否记录 /fp cmd、/script run 等命令原文。', '默认关闭；开启后 password/token/secret/authorization 等字段会自动脱敏。');
      add('审计日志 / Audit', 'audit.max-file-size-mb', 16, 'int', '单个审计日志文件最大 MB 数。', '超出后滚动为 audit-YYYY-MM-DD.1.log、.2.log；写入在独立异步线程完成，队列满时丢弃并计数，不阻塞主线程。');

      add('AuthMe 6.x 兼容 / AuthMe compat', 'authme-compat.ghost-player-fix', true, 'bool', '修复 AuthMe 6 丢失的同名重复登录保护：踢掉旧的真人会话，假人永不踢。', '仅安装 AuthMe 时生效。');
      add('AuthMe 6.x 兼容 / AuthMe compat', 'authme-compat.floodgate-auto-login', false, 'bool', 'Floodgate 基岩玩家加入时自动登录。', '需同时安装 AuthMe 与 Floodgate；默认关闭。');
      add('AuthMe 6.x 兼容 / AuthMe compat', 'authme-compat.placeholder-api', false, 'bool', '注册 %authme_isloggedin% / %authme_isregistered% 占位符。', '需同时安装 AuthMe 与 PlaceholderAPI；默认关闭以免与其他扩展冲突。');

      add('自动进食 / Auto eat', 'auto-eat.hunger-threshold', 14, 'int', '饱食度低于该值时自动进食；<= 0 表示不按饱食度触发。', '需对假人开启 default-features.auto_eat 或 /fp config set auto_eat true。');
      add('自动进食 / Auto eat', 'auto-eat.health-threshold', 0, 'int', '生命值低于该值时自动进食；<= 0 表示关闭。');
      add('自动进食 / Auto eat', 'auto-eat.interval-ticks', 20, 'int', '自动进食检查间隔（tick）。');
      add('自动进食 / Auto eat', 'auto-eat.avoid-harmful-food', true, 'bool', '过滤腐肉、毒马铃薯、河豚等有负面效果的食物。');

      add('自动钓鱼 / Auto fishing', 'autofish.restock-rod', true, 'bool', '鱼竿损坏或消失时从背包或附近容器补竿。');
      add('自动钓鱼 / Auto fishing', 'autofish.store-catch', true, 'bool', '背包剩余空格不足时把鱼获存进附近容器。');
      add('自动钓鱼 / Auto fishing', 'autofish.full-inventory-threshold', 2, 'int', '触发存鱼获的背包空格阈值。');
      [
        ['list', '列出在线假人'], ['status', '查询假人详细状态（位置、生命、背包、动作）'],
        ['info', '查询插件与服务端信息'], ['spawn', '生成假人'], ['kick', '移除假人'],
        ['kill', '杀死假人'], ['respawn', '重生已死亡的假人'], ['action', '触发动作'],
        ['stop', '停止当前所有动作'], ['say', '让假人发言'], ['aichat', '让假人通过 AI 发言'],
        ['teleport', '传送假人'], ['look', '设置朝向'], ['hold', '切换主手槽位'],
        ['swap', '交换主副手物品'], ['goto', '寻路前往坐标'], ['setping', '设置 Tab 列表延迟'],
        ['sneak', '切换或设置潜行'], ['sprint', '切换或设置疾跑'], ['cmd', '以假人身份执行命令'],
        ['reload', '重载配置与语言'], ['script', '列出并执行脚本：/script/list、/script/run'], ['batch', '批量接口：/kickall、/killall、/sayall']
      ].forEach(function (e) { add('HTTP 管理 / HTTP admin', 'http-admin.interface.' + e[0], true, 'bool', e[1], '关闭后对应接口不可访问。'); });

      addAi('基础', 'version', 3, 'int', 'AI 聊天配置模板版本，由插件在升级配置时自动维护。', '不要手动修改；旧配置缺少该字段时会自动补齐，并在 config-backup 目录生成带时间戳的 .bak 备份。');
      addAi('AI 聊天 / AI chat', 'enabled', false, 'bool', 'AI 聊天总开关。', '填写接口和密钥后设为 true，再执行 /fp reload。');
      addAi('AI 聊天 / AI chat', 'api', 'https://api.openai.com/v1', 'string', 'OpenAI 兼容接口地址，不包含 /chat/completions。', '可填本地 Ollama：http://127.0.0.1:11434/v1。');
      addAi('AI 聊天 / AI chat', 'api-key', '', 'password', 'API 密钥。', '若 api-key-env 指定的环境变量存在，则优先使用环境变量。');
      addAi('AI 聊天 / AI chat', 'api-key-env', 'FAKEPLAYER_AI_KEY', 'string', '存放 API 密钥的环境变量名。');
      addAi('模型 / Models', 'model', 'gpt-4o', 'string', '默认模型名，同时作为 models 各项的默认值。', '旧配置兼容项；新配置建议在 models 下分别设置。');
      addAi('模型 / Models', 'active-model', 'default', 'string', '当前使用的模型名，对应 models 下的键。', 'OP 可用 /fp aichat model <名称> 切换；名称不存在时回退 default。');
      addAi('模型 / Models', 'models.default.model', 'gpt-4o', 'string', 'default 模型使用的模型名。');
      addAi('模型 / Models', 'models.<name>.model', 'model', 'string', '自定义模型项：模型名。', '未填写时继承顶层 model。');
      addAi('模型 / Models', 'models.<name>.api', 'api', 'string', '自定义模型项：接口地址。', '未填写时继承顶层 api。');
      addAi('模型 / Models', 'models.<name>.api-key', 'api-key', 'password', '自定义模型项：API 密钥。', '未填写时继承顶层 api-key。');
      addAi('模型 / Models', 'models.<name>.api-key-env', 'api-key-env', 'string', '自定义模型项：密钥环境变量名。', '未填写时继承顶层 api-key-env。');
      addAi('上下文 / Context', 'inventory-context.fakeplayer', false, 'bool', '是否把假人背包物品作为对话上下文。', '还需要 config.yml 的 default-features.aichat_fake_inventory 同时开启。');
      addAi('上下文 / Context', 'inventory-context.questioner', false, 'bool', '是否把提问者背包物品作为对话上下文。', '还需要 config.yml 的 default-features.aichat_questioner_inventory 同时开启。');
      addAi('上下文 / Context', 'max-context', 20, 'int', '保留多少轮历史对话作为上下文。', '0 表示不保留历史。');
      addAi('上下文 / Context', 'history-persist.enabled', false, 'bool', '是否把每个假人的对话历史写入 aichat-histories.json。', '默认关闭；开启后重启服务器仍能接着之前的对话。');
      addAi('上下文 / Context', 'history-persist.max-turns', 20, 'int', '每个假人最多保存多少轮历史。', '一轮包含用户与助手各一条；实际保存量还会受 max-context 限制。');
      addAi('上下文 / Context', 'recent-chat-lines', 0, 'int', '生成时参考最近多少条公共聊天。', '0 表示不参考。');
      addAi('语料学习 / Learning', 'learning.enabled', false, 'bool', '是否把公共聊天去重/过滤后沉淀为可检索语料，回复时引用。', '默认关闭；会把玩家聊天发给模型总结并持续消耗 token，未经同意请勿开启。');
      addAi('语料学习 / Learning', 'learning.min-length', 4, 'int', '入库消息的最短字符数。');
      addAi('语料学习 / Learning', 'learning.max-length', 200, 'int', '入库消息的最长字符数。');
      addAi('语料学习 / Learning', 'learning.max-entries', 300, 'int', '最多保留多少条已总结的语料片段。');
      addAi('语料学习 / Learning', 'learning.max-chars', 20000, 'int', '语料总字符预算，超过后丢弃最旧片段。');
      addAi('语料学习 / Learning', 'learning.summarize-entries', 20, 'int', '累积多少条原始聊天后异步总结一次。');
      addAi('语料学习 / Learning', 'learning.recall-lines', 3, 'int', '回复时注入多少条最相关语料，0 表示不注入。');
      addAi('生成参数 / Sampling', 'temperature', 1.0, 'float', '采样温度，值越高回答越发散。');
      addAi('生成参数 / Sampling', 'top-p', 1.0, 'float', 'Nucleus 采样参数。');
      addAi('生成参数 / Sampling', 'presence-penalty', 0.0, 'float', '存在惩罚，鼓励引入新话题。');
      addAi('生成参数 / Sampling', 'frequency-penalty', 0.0, 'float', '频率惩罚，抑制重复表述。');
      addAi('生成参数 / Sampling', 'max-tokens', 0, 'int', '单次生成的最大 token 数。', '0 表示不限制。');
      addAi('自动接话 / Auto reply', 'auto-reply.enabled', false, 'bool', '是否开启自动接话。', '玩家发送合格消息时，假人可能按概率自动回复一句。');
      addAi('自动接话 / Auto reply', 'auto-reply.chance', 0.15, 'float', '每条合格消息触发接话的概率。');
      addAi('自动接话 / Auto reply', 'auto-reply.cooldown-seconds', 90, 'int', '两次接话之间的最小间隔，单位秒。');
      addAi('自动接话 / Auto reply', 'auto-reply.min-length', 4, 'int', '短于该长度的消息不触发接话。');
      addAi('自动接话 / Auto reply', 'auto-reply.max-length', 120, 'int', '长于该长度的消息不触发接话，用于过滤复制长文。');
      addAi('行为 / Behaviour', 'allow-continuous', false, 'bool', '是否允许 continuous 定时主动发言。', '会持续消耗 token，默认关闭。');
      addAi('行为 / Behaviour', 'timeout-seconds', 30, 'int', '单次请求超时，单位秒。');
      addAi('行为 / Behaviour', 'interval-ticks', 200, 'int', 'continuous 模式的默认发言间隔，单位 tick。', '可用 /fp aichat interval <ticks> 覆盖。');
      addAi('提示词 / Prompts', 'system-prompt', '你是 Minecraft 服务器中的一名玩家，名字是 {name}。说话简短、自然、口语化…', 'block', '系统提示词，{name} 会替换为假人名称。');
      addAi('提示词 / Prompts', 'turn-prompt', '说一句话。', 'string', '每轮请求追加的用户提示，{name} 可用。');
      addAi('提示词 / Prompts', 'private-format', '<gray>[{name} -> 你] {message}</gray>', 'string', '私聊消息格式，支持 MiniMessage。', '可使用 {name} 和 {message} 占位符。');

      addScript('基础', 'version', 4, 'int', '脚本命令策略配置模板版本，由插件升级配置时自动维护。', '不要手动修改；缺少配置项时会自动补齐，并在 config-backup 目录生成带时间戳的 .bak 备份。');
      addScript('脚本策略 / Script policy', 'fp-cmd-enabled', true, 'bool', '是否允许使用 /fp cmd（手动执行与脚本内调用都受控）。', '设为 false 后所有 /fp cmd 调用都会被拒绝；修改后执行 /fp reload。');
      addScript('脚本策略 / Script policy', 'script-allow-fp-cmd', false, 'bool', '.fpfunction 中是否允许调用 /fp cmd。', '默认关闭，避免脚本通过 fp cmd 绕过 script-commands 白名单；sleep、fp、fakeplayer 的其他子命令不受影响。');
      addScript('脚本策略 / Script policy', 'script-commands.scoreboard', false, 'bool', '.fpfunction 是否可直接调用 scoreboard 命令。', '只写命令前缀时控制整条命令；可通过更长的前缀单独放行子命令。');
      addScript('脚本策略 / Script policy', 'script-commands.scoreboard objectives', false, 'bool', '.fpfunction 是否可调用 scoreboard objectives 子命令。');
      addScript('脚本策略 / Script policy', 'script-commands.scoreboard players', false, 'bool', '.fpfunction 是否可调用 scoreboard players 子命令。', '例外：把这一项设为 true，可以只放行 scoreboard players，而 scoreboard objectives 仍保持 false。');
      addScript('脚本策略 / Script policy', 'script-commands.function', false, 'bool', '.fpfunction 是否可直接调用 function 命令。', '注意：function 内部命令无法被插件审计，启用等于放行这些数据包函数里的所有命令。');
      addScript('脚本策略 / Script policy', 'script-commands.execute', false, 'bool', '.fpfunction 是否可直接调用 execute 命令。', '注意：允许 execute 后，execute ... run 可在内部执行其他命令，会绕过其他单独命令开关。');
      addScript('脚本策略 / Script policy', 'script-commands.say', false, 'bool', '.fpfunction 是否可直接调用 say 命令。');
      addScript('脚本策略 / Script policy', 'script-commands.tellraw', false, 'bool', '.fpfunction 是否可直接调用 tellraw 命令。');
      addScript('脚本策略 / Script policy', 'script-commands.give', false, 'bool', '.fpfunction 是否可直接调用 give 命令。');
      addScript('脚本策略 / Script policy', 'script-commands.tp', false, 'bool', '.fpfunction 是否可直接调用 tp 命令。');
      addScript('脚本策略 / Script policy', 'script-commands.teleport', false, 'bool', '.fpfunction 是否可直接调用 teleport 命令。');
      addScript('脚本策略 / Script policy', 'fp-cmd-commands.scoreboard', false, 'bool', '/fp cmd（含脚本内）是否允许假人执行 scoreboard 命令。', '未列出的命令默认允许；设为 false 可阻止假人执行。');
      addScript('脚本策略 / Script policy', 'fp-cmd-commands.scoreboard objectives', false, 'bool', '/fp cmd 是否允许假人执行 scoreboard objectives 子命令。');
      addScript('脚本策略 / Script policy', 'fp-cmd-commands.scoreboard players', false, 'bool', '/fp cmd 是否允许假人执行 scoreboard players 子命令。', '同样遵循最长前缀优先：可单独把这里设为 true，而 scoreboard objectives 保持 false。');
      addScript('脚本策略 / Script policy', 'fp-cmd-commands.function', false, 'bool', '/fp cmd 是否允许假人执行 function 命令。', '注意：function 内部命令无法审计，启用等于允许函数内的所有命令。');
      addScript('脚本策略 / Script policy', 'fp-cmd-commands.execute', false, 'bool', '/fp cmd 是否允许假人执行 execute 命令。', '注意：execute ... run 可在内部执行其他命令，会绕过其他单独命令开关。');
      addScript('脚本策略 / Script policy', 'fp-cmd-commands.op', false, 'bool', '/fp cmd 是否允许假人执行 op 命令。');
      addScript('脚本策略 / Script policy', 'fp-cmd-commands.deop', false, 'bool', '/fp cmd 是否允许假人执行 deop 命令。');
      addScript('脚本策略 / Script policy', 'fp-cmd-commands.stop', false, 'bool', '/fp cmd 是否允许假人执行 stop 命令。');
      addScript('脚本策略 / Script policy', 'fp-cmd-commands.ban', false, 'bool', '/fp cmd 是否允许假人执行 ban 命令。');
      addScript('脚本策略 / Script policy', 'fp-cmd-commands.kick', false, 'bool', '/fp cmd 是否允许假人执行 kick 命令。');
      addScript('定时触发 / Triggers', 'triggers.timezone', '', 'string', '定时触发器默认时区；留空使用服务器时区。', '使用 IANA 时区名，例如 Asia/Shanghai；单个触发器可用 timezone 覆盖。');
      addScript('定时触发 / Triggers', 'triggers.entries.<name>.script', '', 'string', '触发器自动运行的脚本名称（可省略 .fpfunction）。', '自动运行仍受 script-commands、script-allow-fp-cmd、文件大小/动作数上限与递归保护约束。');
      addScript('定时触发 / Triggers', 'triggers.entries.<name>.cron', '', 'string', '5 段 cron 表达式（分 时 日 月 周），与 interval、event 三选一。', '例如 "0 20 * * *" 表示每天 20:00；周字段 0 和 7 都表示周日。');
      addScript('定时触发 / Triggers', 'triggers.entries.<name>.interval', '', 'string', '固定间隔（支持 ms / t / s / m / h / d），与 cron、event 三选一。', '例如 30m 表示每 30 分钟；第一次在间隔之后运行，重启/重载后重新计时。');
      addScript('定时触发 / Triggers', 'triggers.entries.<name>.event', '', 'string', '事件类型（spawn / death / remove / chat / tps / schedule），与 cron、interval 三选一。', '与 HTTP /events 事件模型保持一致；支持 fakeplayer / creator / world / message / scene / tps-below 过滤。');
      addScript('定时触发 / Triggers', 'triggers.entries.<name>.cooldown', '', 'string', '同一触发器的冷却时间，冷却期内再次触发会被跳过。', '高频事件（chat、tps）建议设置；留空不启用冷却。');
      addScript('定时触发 / Triggers', 'triggers.entries.<name>.allow-overlap', false, 'bool', '上一次自动运行尚未结束时是否允许再次触发同一脚本。', '默认 false，配合 max-concurrent 限制同一脚本的并发执行次数。');
      addScript('定时触发 / Triggers', 'triggers.entries.<name>.max-concurrent', 1, 'int', 'allow-overlap 为 true 时同一脚本允许的最大并发数（1-64）。', '默认 1；allow-overlap 为 false 时始终为 1。');
      addScript('黑名单 / Blacklist', 'fp-cmd-blacklist.group-permission-prefix', 'group.', 'string', '权限组名对应的权限节点前缀（LuckPerms 默认就是 group.）。', '判断的是执行 /fp cmd 的调用者 sender 是否拥有 <前缀><组名> 权限节点；在组列表中写 "perm:完整节点" 可跳过前缀直接使用指定权限节点。');
      addScript('黑名单 / Blacklist', 'fp-cmd-blacklist.only-groups', [], 'list', '全局组作用域：非空时，黑名单规则只对属于这些组之一的调用者生效。', '检查的是调用者 sender 而不是假人；与单条规则的组条件为「且」关系。控制台默认拥有所有权限节点，因此也会命中 only-groups。');
      addScript('黑名单 / Blacklist', 'fp-cmd-blacklist.except-groups', [], 'list', '全局豁免组：列在其中的调用者不受 fp-cmd-blacklist 任何规则限制。', '豁免优先级最高：同时命中 only-groups 与 except-groups 时按豁免处理；单条规则里也可单独配置 only-groups / except-groups。');
      addScript('黑名单 / Blacklist', 'fp-cmd-blacklist.fakeplayers', [], 'list', '禁止被 /fp cmd 调用的假人名称或通配符列表；默认对所有调用方生效，也可写成含 only-groups / except-groups 的条目只对某些组生效。', '不区分大小写，* 匹配任意长度、? 匹配单个字符；条目可写 "Bot_*" 字符串，或写 map：pattern: "Bot_*" 加 only-groups / except-groups。修改后执行 /fp reload。');
      addScript('黑名单 / Blacklist', 'fp-cmd-blacklist.rules', {}, 'map', '按假人禁止执行特定命令的黑名单规则：键为假人名或通配符（"*" 表示所有假人），值为命令前缀列表，或含 commands / only-groups / except-groups 的 map。', '命令前缀不区分大小写、忽略开头斜杠和 minecraft: 前缀；gamemode 禁止整条命令，"gamemode creative" 只禁止创造模式。写成 map 时 commands 可写列表或单个字符串，让这一条命令限制只对某些组生效或豁免某些组。');

      const groupDocs = {
        '基础': '配置模板自身的元信息。插件升级配置时会用它判断需要补齐哪些键。',
        '语言 / Language': '控制插件消息、命令帮助和错误提示的语言。资源文件内置简体中文、繁体中文、香港繁体、英文、日文和巴西葡语。',
        '数量限制 / Limits': '限制假人数量，避免单个玩家或整台服务器生成过多实体。权限上限优先于每人默认上限，OP 永远不受限。',
        '经济 / Economy': '通过 Vault 对假人创建者计费。未安装 Vault 或经济实现时整块静默跳过；默认所有单价都是 0，即不扣费。',
        '名称 / Naming': '决定假人默认名称、前后缀、内置名字池和允许玩家自定义的字符范围。名称会参与许多原版和第三方命令，因此务必保持合法。',
        '存活与存档 / Lifespan': '控制假人存在多久、是否保存背包位置等数据，以及重启后是否自动恢复。',
        '数据库 / Database': '保存假人数据与登录密码。默认 SQLite 开箱即用；MySQL 需要预先建库并重启插件。',
        '跟随下线 / Follow quitting': '让假人在创建者退出时一起清理。默认轮询判断可以容忍玩家切换服务器，强制模式则会更快但更激进。',
        '移除与死亡 / Removal': '控制假人死亡或被移除后的物品、消息和重生行为。',
        '兼容性 / Compatibility': '处理被其他插件踢出、版本不匹配和假人 UUID 共享等边界情况。排障时优先检查这一组。',
        '性能保护 / TPS protection': '在低 TPS 时自动收紧假人数量，并限制每 tick 可执行的动作数量，防止 interval=1 的动作占满主线程。',
        '自动调度 / Auto schedule': '按时间段、星期、在线真人数量和 TPS 自动匹配场景与档位，逐步增减由插件创建的假人；最终目标还受 server-limit 剩余名额和 tps-adaptive 降额限制。',
        'GOTO 寻路 / GOTO navigation': '控制 GOTO 卡住或无路可走时的兜底行为。配置项是总开关，具体还要看执行者的细分权限。',
        '命令钩子 / Command hooks': '在假人生命周期各阶段以控制台身份执行命令。支持 %p、%u、%c 变量；安装 PlaceholderAPI 后还可用 PAPI 占位符，上下文是假人自己。完整的 fakeplayer_ 占位符见占位符文档。',
        '默认特性 / Default features': '新假人的初始开关。玩家可以用 /fp config set 修改自己的假人；这里只决定默认值。',
        '补货与工具 / Replenish': '配合 default-features.replenish 和 replace_tools 使用，分别控制工具修复阈值与替换阈值。',
        '背包查看 / Invsee': '控制右键假人打开背包的实现方式和权限范围。',
        '延迟显示 / Ping': '让假人在 Tab 列表显示更自然的延迟：可配置区间随机、周期漂移和即时广播。只是显示值，不会真的改变网络连接质量。',
        'TAB 排序 / TAB sorting': '按 LuckPerms 主分组把假人放进主计分板队伍，权重越高越靠前，可选显示组前缀 / 后缀。',
        '自动登录 / Auto login': '两套互不影响的登录兼容机制：已知登录插件 API 自动免登录，或由假人自己执行注册登录命令。',
        '更新 / Updates': '检查 GitHub Releases 的新构建并可选自动下载。提示和下载是两个独立开关。',
        '纯 packet 假人 / Packet-only fake players': '只存在于 Tab / 聊天层的低成本假人，不生成实体、不加载区块，适合氛围服充人数。',
        'HTTP 管理 / HTTP admin': '远程管理接口。所有端点都有副作用，默认关闭；启用时必须配置令牌、监听地址和白名单。',
        'AI 聊天 / AI chat': '让假人通过 OpenAI 兼容接口生成聊天内容。与 MCP 无关，主要用于 /fp aichat 和自动接话。',
        '模型 / Models': '可配置多个模型并按名称切换。子项未填写时继承顶层默认值，方便同时接入官方 API 和本地 Ollama。',
        '上下文 / Context': '决定每次请求带哪些上下文：历史轮次、最近公共聊天、背包物品。上下文越多 token 消耗越高。',
        '生成参数 / Sampling': '透传给模型接口的采样参数。普通服务器保持默认即可；需要更稳定或更有创意的表达时再调整。',
        '自动接话 / Auto reply': '玩家发言后按概率、冷却和长度过滤，偶尔让某个假人接一句话。比 continuous 更省 token。',
        '语料学习 / Learning': '把公共聊天去重、过滤后交给模型总结成可检索片段，回复时按关键词引用。默认关闭，会持续消耗 token 并把聊天内容发给模型。',
        '行为 / Behaviour': '控制发言模式、超时和定时发言间隔。continuous 会持续消耗 token。',
        '提示词 / Prompts': '系统提示词和消息格式。{name} 代表假人名称，{message} 代表生成内容；私聊格式支持 MiniMessage。',
        '脚本策略 / Script policy': '控制 .fpfunction 与 /fp cmd 可以执行哪些命令。默认脚本只允许 sleep、fp、fakeplayer；额外命令需要在 script-commands 中显式放行。规则按命令/子命令前缀匹配，最长前缀优先；修改后执行 /fp reload。',
        '定时触发 / Triggers': '让 .fpfunction 按 cron、固定间隔或事件自动运行。修改 script.yml 后执行 /fp reload 重建触发器；自动运行仍遵守脚本命令策略、大小/动作上限、递归与并发限制。'
      };

      const branchDocs = {
        'i18n': '语言设置的父节点。当前只有 locale 一个子项。',
        'name-pool': '内置双语名字池。默认关闭；开启后优先从名字池按权重随机取名，前后缀与名称格式校验仍然生效。',
        'name-pool.weights': 'common / normal / rare 三档名字的抽取权重，数值越大出现越频繁。',
        'name-pool.chinese': '追加到内置中文拼音词库的自定义名字。',
        'name-pool.english': '追加到内置英文词库的自定义名字。',
        'database': '数据库父节点。type 决定使用 SQLite 还是 MySQL；MySQL 子项只在 type 为 mysql 时生效。',
        'triggers': '脚本触发器父节点：timezone 设置默认时区，entries 下每个键是一个具名触发器。',
        'triggers.entries': '触发器映射。每个触发器需配置 script，并从 cron / interval / event 中选择一种触发方式。',
        'database.mysql': 'MySQL 连接参数。修改后需要重启插件；从 SQLite 切换过来还要执行 /fp migrate-db。',
        'tps-adaptive': '动态假人上限的一组参数，低 TPS 时自动降低每位玩家的额度。',
        'proxy-sync': '跨代理假人数量同步。把同一个 jar 放进 Velocity / BungeeCord 代理的 plugins/ 目录即可启用代理端, 无需额外 jar。',
        'proxy-sync.enabled': '后端是否向代理上报假人数量并接收全网总数, 默认关闭。启用后提供 fakeplayer_network_total / fakeplayer_network_online 占位符与 HTTP /info 网络字段。',
        'proxy-sync.batch-commands': '是否允许代理端 /fpbatch run 向本服下发 /fp 命令。默认关闭，且必须配置与代理端相同的 secret；代理端命令为 /fpbatch list [server|all] 与 /fpbatch run <server|all> <fp 子命令>。',
        'proxy-sync.secret': '代理端批量管理的共享密钥。首次启用代理端时会在 plugins/FakePlayer-CE/proxy.properties 自动生成，把该值复制到这里即可；留空时所有远程执行请求都会被忽略。',
        'auto-schedule': '时段 / 负载自动调度的总开关与规则。只管理创建者为 AutoSchedule 的假人；profiles 缺失时使用内置 lowcost/balanced/pro，显式留空则不生成假人。',
        'auto-schedule.profiles': '档位表：每个档位有 count（基础数量）、per-player（每名在线真人额外增加的数量，向下取整）和 max（上限，0 为不限）。',
        'auto-schedule.profiles.lowcost': '低负载档位示例：固定 2 个左右，最多 10 个。',
        'auto-schedule.profiles.balanced': '均衡档位示例：基础 5 个，每名在线真人再加 1 个，最多 30 个。',
        'auto-schedule.profiles.pro': '高活跃档位示例：基础 10 个，每名在线真人再加 2 个，最多 60 个。',
        'auto-schedule.scenes': '场景表按顺序匹配，取第一个满足全部条件的场景。条件包括 time（HH:mm-HH:mm，可跨午夜，结束时间不包含）、weekdays（MONDAY..SUNDAY 或 MON..SUN）、min-online、max-online（0 表示仅无人时匹配）、min-tps、max-tps；未写的条件不参与匹配。',
        'auto-schedule.scenes.peak': '晚高峰场景示例：18:00-23:00 且至少 1 名真人、TPS 不低于 18 时使用 pro 档位。',
        'auto-schedule.scenes.quiet': '凌晨低谷场景示例：00:00-08:00 使用 lowcost 档位。',
        'auto-schedule.scenes.promo': '活动场景示例：在线真人不少于 20 时使用 balanced 档位。',
        'economy': '经济计费总开关与豁免规则。所有单价都在 economy.cost 下；未安装 Vault 时这些值不会生效。',
        'economy.cost': '各行为的计费单价。0 表示不收费；生成失败会退款，AI 聊天按响应后的实际用量结算。',
        'economy.cost.aichat': 'AI 聊天计价方式。flat 大于 0 时按固定单价，否则按每千 prompt / completion tokens 分别计费。',
        'default-features': '新假人的初始开关集合。这里改的是默认值，单个假人可以用 /fp config set 覆盖。',
        'replenish': '自动补货相关设置。需要先在 default-features.replenish 打开功能。',
        'replenish.tools': '自动补货时的工具修复策略。',
        'tool-replacement': '工具替换策略。需要先对假人开启 replace_tools。',
        'auto-login': '自动登录父节点。下面同时包含命令模板登录和随机密码设置。',
        'auto-login.command': '命令模板登录。适用于没有 API 自动免登录兼容的登录插件。',
        'auto-login.random-password': '随机密码生成规则，只在使用命令模板登录时有效。',
        'prevent-kicking': '防止假人被其他插件踢出的父节点，包含 mode 与 ignore-reasons。',
        'http-admin': 'HTTP 管理接口父节点。启用前请先配置 token、监听地址和白名单。',
        'http-admin.cors': '跨域请求设置。默认关闭，浏览器面板需要跨域访问时才开启。',
        'http-admin.rate-limit': '限流与失败锁定。可以缓解暴力猜测令牌和误调用。',
        'http-admin.interface': '各 HTTP 端点的独立开关。关闭后对应路径无法访问。',
        'http-admin.events': 'SSE 实时事件流。GET /events 推送假人生成/死亡/移除/发言、动作开始结束、TPS 低阈值告警与自动调度场景切换；默认关闭。',
        'http-admin.events.enabled': 'GET /events 实时事件流开关，默认关闭；调用需要 events scope 与 allow-get=true。',
        'http-admin.events.heartbeat-seconds': 'SSE 心跳间隔（秒），1-25。',
        'http-admin.events.max-connections': 'SSE 同时连接总数上限（1-64）。',
        'http-admin.events.max-connections-per-key': '每个 API Key 的 SSE 同时连接上限。',
        'http-admin.events.queue-size': '每个 SSE 连接的待发送事件队列长度，满时丢弃低优先级事件并发送 overflow。',
        'http-admin.events.tps-threshold': 'TPS 低阈值告警阈值，0 表示关闭。',
        'http-admin.events.tps-cooldown-seconds': '两次 TPS 告警的最小间隔（秒）。',
        'http-admin.interface.sysinfo': 'GET /sysinfo 系统诊断接口开关，直接返回 /fp sysinfo 同源数据而不写文件。',
        'models': '多模型配置。每个子项可以单独指定 model、api、api-key、api-key-env，未填写的继承顶层默认值。',
        'models.default': '名为 default 的模型项。active-model 找不到指定名称时会回退到这里。',
        'models.<name>': '自定义模型项的占位示例。实际使用时把 <name> 换成你自己的模型名称。',
        'inventory-context': 'AI 聊天背包上下文总开关。还需要 config.yml 里对应的 default-features 开关同时打开。',
        'auto-reply': '自动接话参数：概率、冷却、消息长度过滤。比 continuous 更省 token。',
        'learning': '语料学习总开关与各阈值。默认关闭；开启前请确认允许把玩家聊天内容发送给模型 API。',
        'script-commands': '规则键可以是完整命令或子命令前缀（空格分隔，例如 scoreboard 或 scoreboard players），最长匹配优先；未列出的命令在 .fpfunction 中默认拒绝。可以继续添加任意命令键并设为 true / false。',
        'fp-cmd-commands': '规则格式与 script-commands 相同，控制 /fp cmd（含脚本内调用）允许假人执行的命令；未列出的命令默认允许（保持旧行为），设为 false 可禁用。',
        'fp-cmd-blacklist': '黑名单在白名单规则之后额外拦截：fakeplayers 整体禁止指定假人被 /fp cmd 调用，rules 按假人通配符禁止命令前缀。默认对 OP、控制台和脚本内调用一律生效；也可用全局或单条的 only-groups / except-groups 按调用者权限组限定生效或豁免（检查调用者 sender 的权限节点）。',
        'authme-compat': 'AuthMe 6.x 兼容增强，仅安装 AuthMe 时生效；为假人注册的临时账号随退出清理，不会登录同名真人账号。',
        'auto-eat': '自动进食参数：饱食度/生命值阈值、检查间隔与负面食物过滤。需要先对假人开启 default-features.auto_eat。',
        'autofish': '自动钓鱼增强：补竿与背包满时存鱼获。需要先对假人开启 default-features.autofish。'
      };

      const extraDetails = {
        'version': { tip: '升级插件后不要删除此键，也不要手写成其他数字。' },
        'i18n.locale': { tip: '推荐保持 zh；繁体可用 zh_tw 或 zh_hk，巴西葡语用 pt_br，另有 ru/pl/es/tr/fr/de；zh_cn 是简体别名。', related: '/fp reload · /fp lang' },
        'server-limit': { tip: '设为 0 表示不允许任何假人；大型区块加载场景建议配合 tps-adaptive 一起用。' },
        'player-limit': { tip: '普通玩家的建议值为 1-3。需要更高额度时优先用 spawn-limit 按权限发放。' },
        'spawn-limit': { d: '按权限后缀配置更高的召唤上限，例如 vip: 10 对应权限 fakeplayer.spawn.limit.vip。', tip: '多个权限同时存在时取最大值；OP 不受限制。修改后无需改权限文件，但需让权限插件刷新。', related: '/fp reload' },
        'detect-ip': { tip: '同源 IP 共享额度，可以有效阻止开小号刷假人；代理服请确认转发 IP 配置正确。' },
        'economy.enabled': { tip: '默认关闭。需要服务器安装 Vault 及任意经济实现，否则所有计费设置都会被忽略。', related: 'Vault · /fp reload' },
        'economy.op-exempt': { tip: '开启后 OP 不扣费；关闭则 OP 也按创建者身份计费。' },
        'economy.cost.spawn': { tip: '生成失败会退还费用；启动恢复的假人不会重复扣费。', related: '/fp spawn' },
        'economy.cost.say': { tip: '通过可取消的 FakeplayerSayEvent 在广播前扣费，余额不足时该条发言会被取消。', related: '/fp say · /fp aichat' },
        'economy.cost.aichat.flat': { tip: '设为大于 0 的固定单价后，下面两个按 token 的价格都会被忽略。' },
        'economy.cost.aichat.prompt-per-1k': { tip: '请求前按最大可能用量检查余额，响应后按真实 usage 结算，不会预扣差额。' },
        'economy.cost.aichat.completion-per-1k': { tip: '按模型返回的 completion_tokens 计费；与 prompt 单价可分别设置。' },
        'name-template': { tip: '仅在 name-pool.enabled=false 时用于默认取名；%c 会替换成创建者名称，留空时一般生成 创建者_1 这样的名字。', related: '/fp spawn <name>' },
        'name-prefix': { d: '给自动生成和玩家自定义的名称统一加前缀，常用于区分假人与真人。', tip: '前缀和后缀都计入 16 字符上限。' },
        'name-suffix': { d: '给自动生成和玩家自定义的名称统一加后缀。', tip: '自动生成会先加 _序号 再加后缀，例如 builder_1_bot。' },
        'name-pattern': { tip: '必须使用完整匹配正则，即 ^ 开头、$ 结尾。改成允许中文可能让部分原版命令无法识别该玩家。' },
        'name-pool.enabled': { d: '开启后生成假人优先从内置中英文名字池按权重随机抽取，并检查在线重名。', tip: '仍然会应用前后缀与 name-pattern；无法抽取可用名字时回退到 name-template。', related: '/fp spawn · /fp reload' },
        'name-pool.chinese-ratio': { tip: '只影响每次抽取时选择中文还是英文词库的概率；选中的语言内仍按等级权重抽取。' },
        'name-style': { tip: '颜色与格式可以组合，用逗号分隔；例如 red, bold。Tab 列表之外的聊天名不一定受它影响。' },
        'lifespan': { tip: '单位分钟。到时间后假人会按移除规则退出；0 表示永久存在直到手动移除。' },
        'persistent-data': { d: '是否保存假人的背包、位置、药品效果等玩家数据。', tip: '关闭后假人退出不会写盘。若同时希望掉落物品，请开启 drop-inventory-on-quiting。' },
        'restore-on-start': { tip: '开启后服务器重启会重新召唤上次在线的假人，并恢复位置和创建者。适合长期挂机场景。' },
        'database.type': { tip: '只有 sqlite 和 mysql 两种。切换到 mysql 后执行 /fp migrate-db 迁移，再重启。', related: '/fp migrate-db' },
        'database.mysql.password': { tip: '不要提交到公开仓库。生产环境建议用最小权限数据库账号。' },
        'database.mysql.parameters': { tip: '连接串参数用 & 分隔。字符集问题通常在这里调整 characterEncoding。' },
        'database.mysql.max-pool-size': { tip: '并发查询多时可调高；一般 6-10 足够，过大只会增加数据库连接压力。' },
        'follow-quiting': { tip: '默认轮询判断，因此玩家切服导致的短暂退出不会清理假人。' },
        'follow-quiting-force': { d: '创建者退出后立即安排清理，而不是等待下一次定时轮询。', tip: '开启后会绕过“仅切换服务器不触发”的保护，群组服慎用。' },
        'follow-quiting-force-delay': { tip: '给快速重连留的缓冲时间；3 秒通常足够。' },
        'drop-inventory-on-quiting': { tip: '适合不保存数据的场景。开启后假人退出会掉落背包物品，避免物品凭空消失。' },
        'kick-on-dead': { tip: '默认 true，死亡即退出。设为 false 后可用 /fp respawn 让假人重生。', related: '/fp respawn' },
        'death-message': { tip: '广播死亡消息会让在线玩家看到假人死亡，调试时可能有点吵。' },
        'advancements': { tip: '关闭后假人不会推进任何进度，也不会写入 advancement 存档，可明显减少无意义数据。' },
        'prevent-kicking': { d: '防止其他插件或 /kick 把假人踢掉。可配置 mode 与 ignore-reasons；旧版标量写法仍兼容。', tip: 'PacketEvents 注入失败或登录超时等误踢可加入 ignore-reasons；真正需要拦截所有踢出时用 mode: ALWAYS。' },
        'prevent-kicking.mode': { d: 'NEVER 不处理，ON_SPAWNING 只在生成时防护，ALWAYS 始终防护。', tip: '登录插件下一 tick 踢人时用 ALWAYS。' },
        'prevent-kicking.ignore-reasons': { d: '踢出原因关键字列表（不区分大小写子串匹配），命中即忽略本次踢出。', tip: '仅对假人生效；假人插件自身的移除原因前缀优先级更高；NEVER 模式下不生效。' },
        'forced-execution': { tip: '仅用于在新版本发布后测试。生产环境强制运行可能直接崩溃。' },
        'share-fakeplayer': { d: '开启后同一名称始终映射到同一 UUID，不同玩家可轮流控制同一个假人。', tip: '关闭时名称与 UUID 会长期绑定，直到 /fp rename 等操作释放名称。', related: '/fp rename' },
        'tps-adaptive.enabled': { tip: '适合假人多、主线程压力大的服务器；低 TPS 时会自动下调每人上限。' },
        'tps-adaptive.interval': { tip: '检测太频繁会让上限频繁波动；60 秒是比较平稳的值。' },
        'tps-adaptive.threshold': { tip: '17.0 意味着 TPS 低于 17 开始降额，高于 17 再逐步恢复。' },
        'tps-adaptive.min-count': { tip: '即使 TPS 很低也至少保留的假人数。设为 0 可在极端情况下清空。' },
        'auto-schedule.enabled': { d: '开启后按 auto-schedule 的时段 / 负载规则自动增减假人，默认关闭。', tip: '调度创建的假人使用 AutoSchedule 创建者，不占用真实玩家名额，也不会移除手动召唤的假人。', related: '/fp schedule status · /fp schedule run' },
        'auto-schedule.interval': { tip: '每个周期计算一次目标并最多增减 batch-size 个假人；修改后执行 /fp reload。' },
        'auto-schedule.batch-size': { tip: '设为 2 时，目标差 10 个需要 5 个周期逐步补齐；0 表示一次到位。' },
        'auto-schedule.default-profile': { tip: 'auto 场景没有任何匹配项时使用此档位；档位名必须存在于 profiles 中。' },
        'auto-schedule.scene': { tip: '填 auto 会自动匹配场景，填场景名（如 peak）则固定使用该场景；/fp schedule scene 可临时覆盖，/fp reload 后恢复配置值。' },
        'auto-schedule.profiles': { d: '每个档位：count 基础数量、per-player 每名在线真人额外增加的数量（向下取整）、max 上限（0 为不限）。', tip: '目标 = clamp(count + floor(在线真人数 * per-player), 0, max)，并进一步受 server-limit 剩余名额与 tps-adaptive 降额限制。' },
        'auto-schedule.scenes': { d: '按书写顺序匹配，第一个满足所有条件的场景生效；time 支持跨午夜且结束时间不包含，weekdays 支持 MONDAY..SUNDAY 或 MON..SUN，max-online: 0 表示仅无人时匹配。', tip: '都没有匹配时回退到 default-profile；手动 /fp schedule scene <名称> 会忽略条件和时间直接使用指定场景。' },
        'action-per-tick-limit': { d: '每 tick 可执行的假人动作总数。攻击、挖掘、跳跃、目视、掉落、移动都计入，stop 动作豁免。', tip: '默认 200 足够大多数服务器；大量 interval=1 动作会占满主线程。0 或负数表示不限制。' },
        'entity-tick-per-tick-limit': { d: '每 tick 最多几个假人执行完整实体运算（ServerPlayer#doTick：移动、物理、状态更新）。假人总数超限时按创建顺序分片，每个假人每隔 ceil(总数/上限) tick 执行一次，动作计时不受影响。', tip: '默认 0 不限制。高假人数服务器可设为如 100~200 以平滑单 tick 压力，代价是假人的移动与寻路速度按比例变慢；分片轮转会有 ±1 的浮动。' },
        'pre-spawn-commands': { tip: '以控制台身份执行，常用于临时白名单或权限预检查。变量：%p 假人名、%u UUID、%c 创建者。' },
        'post-spawn-commands': { tip: '发生在 PlayerJoinEvent 内，假人正在加入。适合做登录类命令，不适合做权限分配。' },
        'after-spawn-commands': { tip: '假人真正进入世界后执行，适合分配权限组或发送欢迎消息。' },
        'self-commands': { tip: '由假人自己执行，因此通常用于登录插件。密码要足够复杂，否则可能被插件拒绝。' },
        'post-quit-commands': { tip: '此时假人仍在线，仍可用 %p / %u / %c 变量。' },
        'after-quit-commands': { tip: '假人退出后执行，适合清理临时权限、白名单或外部系统记录。' },
        'default-features.collidable': { tip: '关闭后假人不阻挡玩家和其他实体，适合纯观赏或计时场景。' },
        'default-features.pickup_items': { tip: '开启后假人会自动捡起附近掉落物，可能改变掉落物归属。' },
        'default-features.skin': { tip: '关闭可跳过皮肤请求，减少启动时的网络等待。' },
        'default-features.look_at_entity': { tip: '开启后假人会持续转向附近实体，会带来额外的 look 动作开销。' },
        'default-features.invulnerable': { d: '假人是否免疫全部伤害，包括摔落、溺水、虚空和生物攻击。', tip: '默认 true，所以怪物不会攻击假人。想让它受伤需改这里，并对已存在的假人执行 /fp config set invulnerable false。', related: '/fp config set invulnerable false' },
        'default-features.replenish': { tip: '自动补货会持续消耗背包物品，请配合 replenish 的耐久阈值。' },
        'default-features.replace_tools': { tip: '按假人开启：/fp config set replace_tools true。非经验修补工具损坏后替换。', related: '/fp config set replace_tools true' },
        'default-features.simulation_distance': { tip: '只影响假人周围的区块模拟距离；-1 表示沿用所在世界的设置。' },
        'replenish.tools.durability-threshold': { tip: '0 表示不修；设为 25 表示耐久低于 25% 时尝试修复。' },
        'tool-replacement.remaining-durability-threshold': { tip: '仅影响带经验修补的工具；普通工具在损坏后替换。' },
        'invsee-implement': { tip: 'AUTO 自动使用 OpenInv；没有 OpenInv 时退回 SIMPLE。SIMPLE 看不到装备栏。' },
        'allow-non-op-open-inv': { tip: '开启前请确认服务器规则，假人背包可能存放高价值物品。' },
        'custom-ping': { tip: '只是 Tab 列表显示值。写 20,50 会在 20-50ms 之间随机，留空则显示真实延迟。' },
        'custom-ping-dynamic': { tip: '让显示值在 custom-ping 配置的区间内漂移，更像真实网络；不会改变实际连接质量。' },
        'custom-ping-dynamic-interval': { tip: '单位是 tick，20 tick 约等于 1 秒。默认 200 tick 即 10 秒。' },
        'auto-login.command.enabled': { d: '命令模板登录总开关。仅在没有 API 自动免登录的插件上需要开启。', tip: 'AuthMe / CatSeedLogin / LibreLogin / LibreLoginNext 已内置兼容，通常保持 false。' },
        'auto-login.command.register': { tip: '%password% 会替换为插件数据库中保存的密码。改模板后建议重启。' },
        'auto-login.command.login': { tip: '登录命令由假人自己执行，因此命令前缀要按你的登录插件写全。' },
        'auto-login.random-password.charset': { tip: '留空表示不自动生成密码，此时必须先用 /fp password 手动设置。', related: '/fp password' },
        'auto-login.random-password.length': { tip: '长度过短可能被登录插件拒绝；12 是较稳妥的默认值。' },
        'check-for-updates': { tip: '只提示不下载，建议保持开启以便及时知道新版本。' },
        'update-check-interval-hours': { tip: '0 表示只在开服时检查一次。同一个新版本只会提示一次，不会刷屏。' },
        'update-download': { d: '发现新版本时自动把 jar 下载到 plugins/update，由服务端核心在下次启动时替换。', tip: '只有 Paper / Purpur / Folia 会处理 plugins/update；CraftBukkit 和 Spigot 需要手动移动。' },
        'update-download-timeout-seconds': { tip: '网络较慢或镜像较大时可适当调高。' },
        'update-ignore-ssl-errors': { tip: '只在证书链损坏的内网镜像或代理场景开启；开启后无法防御中间人攻击。' },
        'http-admin.enabled': { d: 'HTTP 远程管理接口总开关。启用后可通过 GET / POST 查询和操作假人。', tip: '每个端点都有副作用。不要把服务暴露到公网，务必配合 token、白名单和限流。' },
        'http-admin.host': { tip: '0.0.0.0 会监听所有网卡。生产环境建议绑定 127.0.0.1 或内网地址，再通过反向代理访问。' },
        'http-admin.token': { d: '鉴权令牌，通过 Authorization 请求头传递。', tip: '留空时启动随机生成并打印到控制台。建议至少 32 位随机字符串，不要写进公开配置。' },
        'http-admin.keys': { d: '多个具名 API Key，每个只能调用 endpoints 里列出的接口（与 interface.* 同名，* 表示全部），可选 blocked-players 只禁止该 Key 操作指定假人并与全局黑名单取并集。未列出的接口返回 403。', tip: '示例：- name: "panel"\n  token: "..."\n  endpoints: [list, status, info]\n  blocked-players: ["Bot_Guard"]。旧的 http-admin.token 仍保留全部权限；修改后需重启。' },
        'http-admin.allow-get': { tip: '关闭后只接受 POST，可降低误触和浏览器预取带来的副作用。令牌始终走请求头。' },
        'http-admin.allowed-hosts': { tip: '可缓解 DNS rebinding：恶意网页把域名解析到本机后借浏览器调用本地接口。' },
        'http-admin.events.enabled': { d: '启用 GET /events Server-Sent Events 实时事件流，默认关闭。', tip: '需要开启 http-admin.allow-get；在 API Key 的 endpoints 里加入 events 才能用该 Key 订阅。', related: 'GET /events · /fp reload' },
        'http-admin.events.heartbeat-seconds': { tip: '1-25 秒，默认 15。EventSource 无法设置请求头时可用 /events?token=<token>，仅该路径的 GET 支持。' },
        'http-admin.events.max-connections': { tip: '服务端用独立阻塞工作线程承载每个 SSE 连接，不要设置过大。' },
        'http-admin.events.max-connections-per-key': { tip: '防止单个 Key 占满全部事件流连接。' },
        'http-admin.events.queue-size': { tip: '慢客户端队列满时会收到 event: overflow 并丢弃低优先级事件（chat/action 为低优先级，death/tps 为高优先级）。' },
        'http-admin.events.tps-threshold': { tip: '默认 16.0；设为 0 关闭 TPS 事件。' },
        'http-admin.events.tps-cooldown-seconds': { tip: '默认 30 秒，避免 TPS 持续偏低时刷屏。' },
        'http-admin.blocked-players': { d: '全局不允许通过 HTTP API 查询或操作的假人名称列表（大小写不敏感，写游戏内实际名称），对所有 Key 与旧 token 生效。', tip: '会与每个 API Key 自己的 blocked-players 取并集；命中接口返回 403；全量 /status 会省略它们；/kickall、/killall、/sayall 自动跳过。修改后执行 /fp reload 或 HTTP /reload 生效。' },
        'http-admin.cors.enabled': { tip: '关闭时不返回 Access-Control-* 头，浏览器会阻止跨域调用。面板需要跨域时才开启。' },
        'http-admin.cors.allowed-origins': { tip: '写具体来源比写 * 安全得多。' },
        'http-admin.rate-limit.requests-per-minute': { tip: '按来源 IP 计数。面板轮询频繁时可适当调高，但要配合 token 保护。' },
        'http-admin.rate-limit.auth-failures': { tip: '连续失败达到阈值会临时锁定该 IP；0 表示不锁定。' },
        'http-admin.interface.cmd': { tip: '以假人身份执行任意命令，风险很高。不需要远程执行时建议关闭。' },
        'http-admin.interface.script': { tip: '以控制台身份执行 .fpfunction 脚本（仍受 script.yml 策略限制），不需要远程触发脚本时建议关闭。' },
        'http-admin.interface.batch': { tip: '批量端点包括 /kickall、/killall、/sayall，误操作影响面很大。' },
        'http-admin.interface.metrics': { tip: 'GET /metrics 默认关闭；开启后给 API Key 的 endpoints 添加 metrics，仅 Bearer 请求头鉴权。' },
        'audit.enabled': { d: '启用操作审计日志，记录管理员命令与 HTTP API 调用，默认关闭。', tip: '日志写入 audit/audit-YYYY-MM-DD.log，可用 /fp audit recent [limit] 查询。' },
        'audit.log-commands': { tip: '默认关闭，避免泄露敏感命令参数；开启后 password/token/secret/authorization 仍会脱敏为 ***。' },
        'enabled': { tip: '在 ai-chat.yml 填好 api 和密钥后设为 true，再执行 /fp reload。', related: '/fp reload · /fp aichat' },
        'api': { tip: 'OpenAI 兼容接口地址，不要带 /chat/completions。Ollama 本地地址示例：http://127.0.0.1:11434/v1。' },
        'api-key': { tip: '如果 api-key-env 指定的环境变量存在，这里的值会被忽略。不要把密钥提交到仓库。' },
        'api-key-env': { tip: '推荐用环境变量管理密钥，避免在配置文件里落明文。' },
        'model': { tip: '作为 models 各项的默认值。新配置建议在 models 下分别指定。' },
        'active-model': { tip: '对应 models 下的键名。名称不存在时回退 default；没有 default 则用第一个模型。', related: '/fp aichat model <名称>' },
        'models.default.model': { tip: 'default 是最常用的模板项，也可以新增 extra、ollama 等自定义项。' },
        'inventory-context.fakeplayer': { tip: '需要 config.yml 的 default-features.aichat_fake_inventory 同时开启才生效。' },
        'inventory-context.questioner': { tip: '需要 config.yml 的 default-features.aichat_questioner_inventory 同时开启才生效。' },
        'max-context': { tip: '保留的历史轮次越多，token 消耗越高。20 轮通常足够自然对话。设为 0 时不保留历史。' },
        'history-persist.enabled': { d: '把每个假人的对话历史写入 aichat-histories.json，重启后继续使用。', tip: '默认关闭。写入在后台线程完成；移除假人时会同步清理对应存档。' },
        'history-persist.max-turns': { tip: '一轮包含用户与助手各一条。实际保存量还会受 max-context 限制；调大不会突破上下文上限。' },
        'recent-chat-lines': { tip: '设为 0 时不读取公共聊天；适当增大可让假人接话更贴合当前话题。' },
        'temperature': { tip: '值越低回答越稳定，越高越发散。想让假人说话一致可降到 0.7-0.9。' },
        'top-p': { tip: '一般保持 1.0；想降低随机性可配合 temperature 一起调。' },
        'presence-penalty': { tip: '正值鼓励模型引入新话题，适合让接话不那么重复。' },
        'frequency-penalty': { tip: '正值抑制重复用词，过高会让句子变得不自然。' },
        'max-tokens': { tip: '0 表示不限制。为了防止长篇输出刷屏，可设为 80-150。' },
        'auto-reply.enabled': { d: '玩家说了像样的话后，假人可能按概率自动接一句。', tip: '会先过滤短消息、纯符号和刷屏，再检查概率与冷却。比 continuous 省 token。' },
        'auto-reply.chance': { tip: '0.15 表示每条合格消息约 15% 概率触发。调高会更活跃，也更费 token。' },
        'auto-reply.cooldown-seconds': { tip: '两次接话的最小间隔，避免同一个假人连续刷屏。' },
        'auto-reply.min-length': { tip: '过滤“嗯”“哦”这类短消息。' },
        'auto-reply.max-length': { tip: '过滤复制粘贴的长文。' },
        'allow-continuous': { d: '是否允许 continuous 定时主动发言。', tip: '会一直消耗 token，默认关闭。只在确有必要且预算充足时开启。' },
        'timeout-seconds': { tip: '网络或模型响应慢时可适当调高；过长会让无响应的请求卡住更久。' },
        'interval-ticks': { tip: '20 tick 约等于 1 秒。默认 200 tick 即 10 秒一次。', related: '/fp aichat interval <ticks>' },
        'system-prompt': { d: '系统提示词，{name} 会替换为假人名称。决定假人说话风格、身份认知和限制。', tip: '不要在里面写太长的内容，否则每次请求都会重复消耗 token。' },
        'turn-prompt': { tip: '每次请求追加一轮用户消息，适合提醒模型“只说一句话”。' },
        'private-format': { tip: '支持 MiniMessage 标签。{name} 是假人名，{message} 是模型生成内容。' },
        'script-allow-fp-cmd': { tip: '只有确实需要在脚本里调用 /fp cmd 时才开启；开启后仍受 fp-cmd-enabled、fp-cmd-commands 和目标命令策略限制。', related: '/fp reload' },
        'fp-cmd-enabled': { tip: '关闭后手动执行和脚本内调用 /fp cmd 都会被拒绝；不影响其他 fp 子命令。', related: '/fp reload · /fp cmd' },
        'script-commands.function': { tip: '函数内容不在 .fpfunction 审计范围内，启用等于信任该函数里的全部命令。' },
        'script-commands.execute': { tip: 'execute ... run 可执行任意命令，启用 execute 等于允许绕过其他单独命令开关。' },
        'fp-cmd-commands.function': { tip: '函数内容无法审计，启用等于允许函数里的全部命令。' },
        'fp-cmd-commands.execute': { tip: 'execute ... run 可执行任意命令，启用后其他单独命令开关可被绕过。' },
        'fp-cmd-blacklist.group-permission-prefix': { tip: 'LuckPerms 的非默认组自带 group.<组名> 权限节点，无需安装额外依赖；不是 LuckPerms 默认前缀时可改成自定义前缀。', related: '/fp reload' },
        'fp-cmd-blacklist.only-groups': { tip: '只限制被限制的调用者组，未列出的组照常使用 /fp cmd；只想豁免个别组时请留空 [] 并改用 except-groups。', related: '/fp reload' },
        'fp-cmd-blacklist.except-groups': { tip: '适合配置管理员豁免：例如 except-groups: ["admin"] 让所有 admin 组调用者不受黑名单约束。也可写 "perm:你的权限节点"。', related: '/fp reload' },
        'fp-cmd-blacklist.fakeplayers': { tip: '名单中的假人即使权限足够、命令在白名单中也不能被 /fp cmd 调用；支持 * 与 ? 通配符。单条限制某组时写 - pattern: "Bot_*" 加 only-groups / except-groups。', related: '/fp reload' },
        'fp-cmd-blacklist.rules': { tip: 'YAML 键 "*" 必须写成带引号的 "*"；子命令可写多个词，如 gamemode creative。值为 map 时可加 only-groups / except-groups；放行 execute 或 function 仍可能间接执行被禁命令。', related: '/fp reload' },
        'default-features.auto_eat': { tip: '按假人开启：/fp config set auto_eat true；阈值在 auto-eat 段配置。', related: '/fp config set auto_eat true' },
        'authme-compat.ghost-player-fix': { tip: 'AuthMe 6 重写后丢失的同名重复登录保护；同名真人加入时踢掉旧的真人会话，假人永不踢。' },
        'authme-compat.placeholder-api': { tip: '提供 %authme_isloggedin% 与 %authme_isregistered%；默认关闭以免与其他扩展冲突。' },
        'auto-eat.hunger-threshold': { tip: '默认 14（满值 20）；设为 0 表示不按饱食度触发。' },
        'auto-eat.health-threshold': { tip: '默认 0（关闭）；设为如 10 可在残血时自动进食回血。' },
        'autofish.full-inventory-threshold': { tip: '背包剩余空格小于或等于该值时触发存鱼获；只在附近 4 格内有箱子时生效。' }
      };

      Object.keys(extraDetails).forEach(function (path) {
        const extra = extraDetails[path];
        const item = configItems.find(function (i) { return i.path === path; })
          || aiItems.find(function (i) { return i.path === path; })
          || scriptItems.find(function (i) { return i.path === path; });
        if (!item) return;
        if (extra.d) item.d = extra.d;
        if (extra.n) item.n = extra.n;
        if (extra.tip) item.tip = extra.tip;
        if (extra.related) item.related = extra.related;
      });

      const code = document.getElementById('code');
      const detail = document.getElementById('detail');
      const search = document.getElementById('search');
      const count = document.getElementById('count');
      let activeFile = 'config.yml';

      function currentItems() {
        if (activeFile === 'ai-chat.yml') return aiItems;
        if (activeFile === 'script.yml') return scriptItems;
        return configItems;
      }

      function formatValue(item) {
        if (item.t === 'bool' || item.t === 'int' || item.t === 'float' || item.t === 'map') return String(item.v);
        if (Array.isArray(item.v)) return '[' + item.v.map(function (x) { return "'" + x + "'"; }).join(', ') + ']';
        if (item.t === 'block') return '| ' + String(item.v).slice(0, 48) + '…';
        return "'" + String(item.v).replace(/'/g, "\\'") + "'";
      }
      function valueClass(item) {
        if (item.t === 'bool') return 'val bool';
        if (item.t === 'int' || item.t === 'float') return 'val num';
        return 'val';
      }
      function escapeHtml(s) {
        return String(s).replace(/[&<>"']/g, function (c) {
          return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
        });
      }
      function buildTree(list) {
        const root = { children: {} };
        list.forEach(function (item) {
          let node = root;
          item.path.split('.').forEach(function (part, i, arr) {
            node.children[part] = node.children[part] || { children: {} };
            node = node.children[part];
            if (i === arr.length - 1) node.item = item;
          });
        });
        return root;
      }
      function renderLines(list, title) {
        const lines = [];
        let n = 1;
        lines.push('<div class="line"><span class="ln">' + (n++) + '</span><code class="content section-comment"># === ' + escapeHtml(title) + ' ===</code></div>');
        function walk(node, indent, prefix) {
          Object.keys(node.children).forEach(function (key) {
            const child = node.children[key];
            const pad = '  '.repeat(indent);
            const path = prefix ? prefix + '.' + key : key;
            if (child.item) {
              const item = child.item;
              lines.push('<div class="line"><span class="ln">' + (n++) + '</span><code class="content">' + pad +
                '<button type="button" class="code-key" data-key="' + escapeHtml(item.path) + '">' + escapeHtml(key) + '</button>: ' +
                '<span class="' + valueClass(item) + '">' + escapeHtml(formatValue(item)) + '</span></code></div>');
            } else {
              lines.push('<div class="line"><span class="ln">' + (n++) + '</span><code class="content">' + pad +
                '<button type="button" class="code-key branch" data-branch="' + escapeHtml(path) + '">' + escapeHtml(key) + '</button>:</code></div>');
              walk(child, indent + 1, path);
            }
          });
        }
        walk(buildTree(list), 0, '');
        code.innerHTML = lines.join('');
      }
      function visibleItems() {
        const list = currentItems();
        const kw = search.value.trim().toLowerCase();
        if (!kw) return list;
        return list.filter(function (i) {
          return (i.path + ' ' + i.d + ' ' + i.n + ' ' + i.group).toLowerCase().indexOf(kw) >= 0;
        });
      }
      function render() {
        const list = visibleItems();
        const title = search.value.trim() ? '搜索结果' : activeFile;
        count.textContent = list.length;
        renderLines(list, title);
      }
      function showDetail(path) {
        const item = currentItems().find(function (i) { return i.path === path; });
        if (!item) return;
        document.querySelectorAll('.code-key').forEach(function (el) {
          el.classList.toggle('selected', el.dataset.key === path);
        });
        var groupDoc = groupDocs[item.group] || '';
        detail.innerHTML =
          '<div class="kicker">' + escapeHtml(activeFile) + '</div>' +
          '<h3>' + escapeHtml(item.path) + '</h3>' +
          '<div class="meta"><span class="pill">默认 ' + escapeHtml(formatValue(item)) + '</span>' +
          '<span class="pill">' + escapeHtml(item.t) + '</span><span class="pill">' + escapeHtml(item.group) + '</span></div>' +
          (groupDoc ? '<h4>这一组是做什么的</h4><p>' + escapeHtml(groupDoc) + '</p>' : '') +
          '<h4>说明</h4><p>' + escapeHtml(item.d) + '</p>' +
          (item.tip ? '<h4>取值建议</h4><p>' + escapeHtml(item.tip) + '</p>' : '') +
          (item.related ? '<h4>相关命令</h4><p><code>' + escapeHtml(item.related) + '</code></p>' : '') +
          (item.n ? '<div class="note">' + escapeHtml(item.n) + '</div>' : '');
      }
      function showBranch(path) {
        const list = currentItems();
        const children = list.filter(function (i) { return i.path.indexOf(path + '.') === 0; });
        const group = children.length ? children[0].group : '';
        const groupDoc = groupDocs[group] || '';
        const doc = branchDocs[path] || groupDoc || '这是包含多个子配置项的分组节点。';
        document.querySelectorAll('.code-key').forEach(function (el) {
          el.classList.toggle('selected', el.dataset.branch === path);
        });
        detail.innerHTML =
          '<div class="kicker">' + escapeHtml(activeFile) + ' · 分组</div>' +
          '<h3>' + escapeHtml(path) + '</h3>' +
          '<div class="meta"><span class="pill">' + children.length + ' 个子项</span>' +
          (group ? '<span class="pill">' + escapeHtml(group) + '</span>' : '') + '</div>' +
          '<h4>分组说明</h4><p>' + escapeHtml(doc) + '</p>' +
          '<div class="note">点击下方的子配置项查看具体说明、取值建议和相关命令。</div>';
      }
      function showFirst() {
        const first = currentItems()[0];
        if (first) showDetail(first.path);
      }

      function activate(btn) {
        if (!btn) return;
        if (btn.dataset.branch) showBranch(btn.dataset.branch);
        else showDetail(btn.dataset.key);
      }
      code.addEventListener('click', function (e) {
        activate(e.target.closest('.code-key'));
      });
      code.addEventListener('keydown', function (e) {
        if (e.key !== 'Enter') return;
        activate(e.target.closest('.code-key'));
      });
      search.addEventListener('input', render);
      document.querySelectorAll('.tab').forEach(function (btn) {
        btn.addEventListener('click', function () {
          activeFile = btn.dataset.file;
          search.value = '';
          document.querySelectorAll('.tab').forEach(function (t) { t.classList.toggle('active', t === btn); });
          render();
          showFirst();
        });
      });

      render();
      showFirst();
    })();
  
