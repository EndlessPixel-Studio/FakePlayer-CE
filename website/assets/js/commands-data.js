/* 命令文档数据：由真实命令注册表与消息文件整理，供 commands.html 使用。 */
(function () {
  window.FP_COMMANDS = [
  {
    "group": "生成与移除",
    "slug": "gui",
    "name": "打开假人控制台",
    "desc": "打开 Bukkit 背包 GUI，集中管理假人",
    "perm": "fakeplayer.command.gui",
    "usage": "/fp gui",
    "args": [],
    "subs": [],
    "tips": [
      "直接输入 /fp、/fakeplayer、/fakeplayerce 或 /fpce 也会打开这个界面；后两者与 /fp 完全等价，可作为与其他插件命令冲突时的替选。",
      "有选择权限时可在界面中分页切换目标；移除假人需要 Shift 点击确认。"
    ],
    "example": "/fp gui"
  },
  {
    "group": "生成与移除",
    "slug": "spawn",
    "name": "创建假人",
    "desc": "创建假人",
    "perm": "fakeplayer.command.spawn",
    "usage": "/fp spawn [名称] [世界] [坐标] [SNBT]",
    "args": [
      [
        "名称",
        "否",
        "假人名称；省略时自动生成"
      ],
      [
        "世界",
        "否",
        "生成世界"
      ],
      [
        "坐标",
        "否",
        "生成坐标 x y z"
      ],
      [
        "SNBT",
        "否",
        "附加到存档的 SNBT"
      ]
    ],
    "subs": [],
    "tips": [
      "末尾 SNBT 必须是 compound；名称自定义需要 fakeplayer.command.spawn.name。",
      "生成失败会退还已扣除的费用。"
    ],
    "example": "/fp spawn Bot_1 world 0 64 0 {Tags:[\"example\"]}"
  },
  {
    "group": "生成与移除",
    "slug": "packet",
    "name": "管理纯 packet 假人",
    "desc": "管理只存在于 Tab / 聊天层的假人",
    "perm": "fakeplayer.command.packet",
    "usage": "/fp packet <spawn|list|kick|say> [参数]",
    "args": [],
    "subs": [
      ["spawn <名称>", "生成一个纯 packet 假人"],
      ["list", "列出全部纯 packet 假人"],
      ["kick <名称>", "移除一个纯 packet 假人"],
      ["say <名称> <消息>", "让纯 packet 假人发言"]
    ],
    "tips": [
      "命令直接可用，受权限与 packet-only.max 上限控制。",
      "纯 packet 假人不生成实体、不加载区块，也不支持动作、背包与 Java API 的 Player 查询。"
    ],
    "example": "/fp packet spawn Bot_1"
  },
  {
    "group": "生成与移除",
    "slug": "spawnjson",
    "name": "用 JSON 指定高级选项创建假人",
    "desc": "用 JSON 指定高级选项创建假人",
    "perm": "fakeplayer.command.spawn.json",
    "usage": "/fp spawnjson <JSON>",
    "args": [
      [
        "JSON",
        "是",
        "包含 name / world / x / y / z / lifespan_seconds 等字段的 JSON"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp spawnjson {\"name\":\"Bot_1\",\"world\":\"world\",\"x\":0,\"y\":64,\"z\":0,\"lifespan_seconds\":600}"
  },
  {
    "group": "生成与移除",
    "slug": "spawnuuid",
    "name": "用指定 UUID 创建假人",
    "desc": "用指定 UUID 创建假人",
    "perm": "fakeplayer.command.spawn.uuid",
    "usage": "/fp spawnuuid <名称> <UUID> [世界] [坐标]",
    "args": [
      [
        "名称",
        "是",
        "假人名称"
      ],
      [
        "UUID",
        "是",
        "指定 UUID"
      ],
      [
        "世界",
        "否",
        "生成世界"
      ],
      [
        "坐标",
        "否",
        "生成坐标"
      ]
    ],
    "subs": [],
    "tips": [
      "已废弃，仅供兼容旧脚本使用；新脚本建议用 spawnjson。"
    ],
    "example": "/fp spawnuuid Bot_1 00000000-0000-0000-0000-000000000000 world 0 64 0"
  },
  {
    "group": "生成与移除",
    "slug": "rename",
    "name": "重命名假人",
    "desc": "重命名假人",
    "perm": "fakeplayer.command.rename",
    "usage": "/fp rename <假人> <新名称> [force]",
    "args": [
      [
        "假人",
        "是",
        "要改名的假人"
      ],
      [
        "新名称",
        "是",
        "不含空格的新名称"
      ],
      [
        "force",
        "否",
        "名称被占用时强制接管"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp rename builder Bot_2"
  },
  {
    "group": "生成与移除",
    "slug": "kick",
    "name": "踢出假人",
    "desc": "踢出假人",
    "perm": "fakeplayer.command.kick",
    "usage": "/fp kick [假人...]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [
      "支持 -a 批量操作自己可见的全部假人。"
    ],
    "example": "/fp kick builder"
  },
  {
    "group": "生成与移除",
    "slug": "kickall",
    "name": "踢出服务器所有假人",
    "desc": "踢出服务器所有假人",
    "perm": "OP",
    "usage": "/fp kickall",
    "args": [],
    "subs": [],
    "tips": [
      "移除服务器上的全部假人。"
    ],
    "example": "/fp kickall"
  },
  {
    "group": "生成与移除",
    "slug": "kill",
    "name": "杀死假人",
    "desc": "杀死假人",
    "perm": "fakeplayer.command.kill",
    "usage": "/fp kill [假人...]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp kill builder"
  },
  {
    "group": "生成与移除",
    "slug": "killall",
    "name": "杀死服务器所有假人",
    "desc": "杀死服务器所有假人",
    "perm": "OP",
    "usage": "/fp killall",
    "args": [],
    "subs": [],
    "tips": [],
    "example": "/fp killall"
  },
  {
    "group": "生成与移除",
    "slug": "respawn",
    "name": "复活假人",
    "desc": "复活假人",
    "perm": "fakeplayer.command.respawn",
    "usage": "/fp respawn [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [
      "只能重生已死亡的假人；kick-on-dead 为 true 时需先改为 false。"
    ],
    "example": "/fp respawn builder"
  },
  {
    "group": "查询与选择",
    "slug": "select",
    "name": "选中假人",
    "desc": "选中假人",
    "perm": "fakeplayer.command.select",
    "usage": "/fp select [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [
      "select 不支持 -a。"
    ],
    "example": "/fp select builder"
  },
  {
    "group": "查询与选择",
    "slug": "selection",
    "name": "查看选中的假人",
    "desc": "查看选中的假人",
    "perm": "fakeplayer.command.selection",
    "usage": "/fp selection",
    "args": [],
    "subs": [],
    "tips": [],
    "example": "/fp selection"
  },
  {
    "group": "查询与选择",
    "slug": "list",
    "name": "查看所有假人",
    "desc": "查看所有假人",
    "perm": "fakeplayer.command.list",
    "usage": "/fp list [页码] [每页数量]",
    "args": [
      [
        "页码",
        "否",
        "从 1 开始"
      ],
      [
        "每页数量",
        "否",
        "每页显示的假人数"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp list"
  },
  {
    "group": "查询与选择",
    "slug": "distance",
    "name": "查看距离",
    "desc": "查看距离",
    "perm": "fakeplayer.command.distance",
    "usage": "/fp distance [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp distance builder"
  },
  {
    "group": "查询与选择",
    "slug": "status",
    "name": "查看假人状态",
    "desc": "查看假人状态",
    "perm": "fakeplayer.command.status",
    "usage": "/fp status [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp status builder"
  },
  {
    "group": "查询与选择",
    "slug": "expme",
    "name": "转移经验值",
    "desc": "转移经验值",
    "perm": "fakeplayer.command.expme",
    "usage": "/fp expme [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp expme builder"
  },
  {
    "group": "查询与选择",
    "slug": "sysinfo",
    "name": "把 CPU、内存、磁盘、TPS 与假人状态导出为 JSON 文件",
    "desc": "把 CPU、内存、磁盘、TPS 与假人状态导出为 JSON 文件",
    "perm": "OP",
    "usage": "/fp sysinfo",
    "args": [],
    "subs": [],
    "tips": [
      "生成 JSON 诊断文件；Leaf 上会记录 6 个启动开关。"
    ],
    "example": "/fp sysinfo"
  },
  {
    "group": "查询与选择",
    "slug": "version",
    "name": "显示插件、服务端与 Java 版本",
    "desc": "显示插件、服务端与 Java 版本",
    "perm": "所有玩家",
    "usage": "/fp version",
    "args": [],
    "subs": [],
    "tips": [],
    "example": "/fp version"
  },
  {
    "group": "查询与选择",
    "slug": "lang",
    "name": "切换你的显示语言",
    "desc": "切换你的显示语言",
    "perm": "所有玩家",
    "usage": "/fp lang",
    "args": [],
    "subs": [],
    "tips": [],
    "example": "/fp lang"
  },
  {
    "group": "查询与选择",
    "slug": "help",
    "name": "显示命令帮助",
    "desc": "显示命令帮助",
    "perm": "所有玩家",
    "usage": "/fp help",
    "args": [],
    "subs": [],
    "tips": [],
    "example": "/fp help"
  },
  {
    "group": "物品与背包",
    "slug": "invsee",
    "name": "查看背包",
    "desc": "查看背包",
    "perm": "fakeplayer.command.invsee",
    "usage": "/fp invsee [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [
      "默认仅 OP 可打开他人背包；可在 config.yml 调整。"
    ],
    "example": "/fp invsee builder"
  },
  {
    "group": "物品与背包",
    "slug": "enderchest",
    "name": "打开末影箱",
    "desc": "打开末影箱",
    "perm": "fakeplayer.command.enderchest",
    "usage": "/fp enderchest [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp enderchest builder"
  },
  {
    "group": "物品与背包",
    "slug": "drop",
    "name": "丢弃手上单个物品",
    "desc": "丢弃手上单个物品",
    "perm": "fakeplayer.command.drop",
    "usage": "/fp drop [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp drop builder"
  },
  {
    "group": "物品与背包",
    "slug": "dropstack",
    "name": "丢弃手上整组物品",
    "desc": "丢弃手上整组物品",
    "perm": "fakeplayer.command.dropstack",
    "usage": "/fp dropstack [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp dropstack builder"
  },
  {
    "group": "物品与背包",
    "slug": "dropinv",
    "name": "丢弃背包物品",
    "desc": "丢弃背包物品",
    "perm": "fakeplayer.command.dropinv",
    "usage": "/fp dropinv [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp dropinv builder"
  },
  {
    "group": "物品与背包",
    "slug": "hold",
    "name": "设置快捷栏",
    "desc": "设置快捷栏",
    "perm": "fakeplayer.command.hold",
    "usage": "/fp hold <槽位> [假人]",
    "args": [
      [
        "槽位",
        "是",
        "1-9 的快捷栏槽位"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp hold 1 builder"
  },
  {
    "group": "物品与背包",
    "slug": "swap",
    "name": "交换主副手物品",
    "desc": "交换主副手物品",
    "perm": "fakeplayer.command.swap",
    "usage": "/fp swap [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp swap builder"
  },
  {
    "group": "物品与背包",
    "slug": "skin",
    "name": "拷贝另外一名玩家的皮肤",
    "desc": "拷贝另外一名玩家的皮肤",
    "perm": "fakeplayer.command.skin",
    "usage": "/fp skin <玩家> [假人]",
    "args": [
      [
        "玩家",
        "是",
        "已玩过的玩家名，用于复制皮肤"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp skin Steve builder"
  },
  {
    "group": "移动与朝向",
    "slug": "tp",
    "name": "传送到假人身边",
    "desc": "传送到假人身边",
    "perm": "fakeplayer.command.tp",
    "usage": "/fp tp <假人>",
    "args": [
      [
        "假人",
        "是",
        "目标假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp tp builder"
  },
  {
    "group": "移动与朝向",
    "slug": "tphere",
    "name": "传送假人到身边",
    "desc": "传送假人到身边",
    "perm": "fakeplayer.command.tphere",
    "usage": "/fp tphere [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp tphere builder"
  },
  {
    "group": "移动与朝向",
    "slug": "tps",
    "name": "与假人交换位置",
    "desc": "与假人交换位置",
    "perm": "fakeplayer.command.tps",
    "usage": "/fp tps [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp tps builder"
  },
  {
    "group": "移动与朝向",
    "slug": "goto",
    "name": "前往指定坐标",
    "desc": "前往指定坐标",
    "perm": "fakeplayer.command.goto",
    "usage": "/fp goto <x> <y> <z> [世界] [假人]",
    "args": [
      [
        "x/y/z",
        "是",
        "目标坐标"
      ],
      [
        "世界",
        "否",
        "必须与当前世界一致"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [],
    "tips": ["卡住传送、卡住挖掘、无落点挖掘分别受 fakeplayer.command.goto.teleport / .dig / .unreachable-dig 权限和 config.yml 的 goto.* 开关控制。"],
    "example": "/fp goto 0 64 0 world builder"
  },
  {
    "group": "移动与朝向",
    "slug": "gotostop",
    "name": "停止 GOTO 寻路",
    "desc": "停止假人正在进行的 GOTO 寻路，不影响其它动作",
    "perm": "fakeplayer.command.goto.stop",
    "usage": "/fp gotostop [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp gotostop builder"
  },
  {
    "group": "移动与朝向",
    "slug": "look",
    "name": "让假人看向指定位置",
    "desc": "让假人看向指定位置",
    "perm": "fakeplayer.command.look",
    "usage": "/fp look <方向> [假人]",
    "args": [
      [
        "方向",
        "是",
        "north / south / east / west / up / down / at / me / entity"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [
      [
        "north / south / east / west / up / down",
        "朝指定方向"
      ],
      [
        "at <x> <y> <z>",
        "看向坐标"
      ],
      [
        "me",
        "看向命令执行者"
      ],
      [
        "entity",
        "看向最近实体"
      ]
    ],
    "tips": [],
    "example": "/fp look north builder"
  },
  {
    "group": "移动与朝向",
    "slug": "turn",
    "name": "转身",
    "desc": "转身",
    "perm": "fakeplayer.command.turn",
    "usage": "/fp turn <left|right|back|to> [假人]",
    "args": [
      [
        "子命令",
        "是",
        "left / right / back / to"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [
      [
        "left / right / back",
        "转向"
      ],
      [
        "to <yaw> <pitch>",
        "转到指定角度"
      ]
    ],
    "tips": [],
    "example": "/fp turn left builder"
  },
  {
    "group": "移动与朝向",
    "slug": "move",
    "name": "移动",
    "desc": "移动",
    "perm": "fakeplayer.command.move",
    "usage": "/fp move <forward|backward|left|right> [假人]",
    "args": [
      [
        "子命令",
        "是",
        "移动方向"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp move forward builder"
  },
  {
    "group": "移动与朝向",
    "slug": "follow",
    "name": "持续跟随玩家",
    "desc": "让假人持续跟随目标玩家",
    "perm": "fakeplayer.command.follow",
    "usage": "/fp follow <玩家> [假人]",
    "args": [
      ["玩家", "是", "目标在线玩家"],
      ["假人", "否", "目标假人"]
    ],
    "subs": [],
    "tips": [
      "到位后保持待机，目标移动后继续跟随。",
      "目标离线或死亡时自动停止；跨世界或超过 48 格会传送追赶。",
      "可用 /fp followstop [假人] 或 /fp stop 停止。"
    ],
    "example": "/fp follow Steve builder"
  },
  {
    "group": "移动与朝向",
    "slug": "followstop",
    "name": "停止跟随玩家",
    "desc": "停止假人的跟随动作",
    "perm": "fakeplayer.command.follow",
    "usage": "/fp followstop [假人]",
    "args": [["假人", "否", "目标假人"]],
    "subs": [],
    "tips": ["等价于停止 follow 动作。"],
    "example": "/fp followstop builder"
  },
  {
    "group": "移动与朝向",
    "slug": "mount",
    "name": "骑上附近的载具",
    "desc": "等价于 /fp ride vehicle",
    "perm": "fakeplayer.command.ride",
    "usage": "/fp mount [假人]",
    "args": [["假人", "否", "目标假人"]],
    "subs": [],
    "tips": ["选择附近 4.5 格内的矿车、船或马。"],
    "example": "/fp mount builder"
  },
  {
    "group": "移动与朝向",
    "slug": "dismount",
    "name": "下车",
    "desc": "等价于 /fp ride stop",
    "perm": "fakeplayer.command.ride",
    "usage": "/fp dismount [假人]",
    "args": [["假人", "否", "目标假人"]],
    "subs": [],
    "tips": [],
    "example": "/fp dismount builder"
  },
  {
    "group": "移动与朝向",
    "slug": "ride",
    "name": "骑乘",
    "desc": "骑乘",
    "perm": "fakeplayer.command.ride",
    "usage": "/fp ride <me|target|vehicle|entity|anything|stop> [假人]",
    "args": [
      [
        "子命令",
        "是",
        "骑乘目标"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [
      [
        "me",
        "骑命令执行者"
      ],
      [
        "target",
        "骑视线所指实体"
      ],
      [
        "vehicle",
        "骑附近载具"
      ],
      [
        "entity <uuid>",
        "骑指定实体"
      ],
      [
        "anything",
        "骑附近任意实体"
      ],
      [
        "stop",
        "停止骑乘"
      ]
    ],
    "tips": [],
    "example": "/fp ride me builder"
  },
  {
    "group": "移动与朝向",
    "slug": "setping",
    "name": "设置假人在 Tab 列表里显示的延迟",
    "desc": "设置假人在 Tab 列表里显示的延迟",
    "perm": "fakeplayer.command.setping",
    "usage": "/fp setping <延迟> [假人]",
    "args": [
      [
        "延迟",
        "是",
        "Tab 列表显示的延迟，整数 ≥ 0"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [],
    "tips": ["手动设置会锁定该假人的显示延迟，后续动态波动不再覆盖。"],
    "example": "/fp setping 50 builder"
  },
  {
    "group": "动作与状态",
    "slug": "attack",
    "name": "攻击",
    "desc": "攻击",
    "perm": "fakeplayer.command.attack",
    "usage": "/fp attack [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp attack builder"
  },
  {
    "group": "动作与状态",
    "slug": "mine",
    "name": "挖掘",
    "desc": "挖掘",
    "perm": "fakeplayer.command.mine",
    "usage": "/fp mine [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp mine builder"
  },
  {
    "group": "动作与状态",
    "slug": "use",
    "name": "使用物品",
    "desc": "使用物品",
    "perm": "fakeplayer.command.use",
    "usage": "/fp use [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp use builder"
  },
  {
    "group": "动作与状态",
    "slug": "jump",
    "name": "跳跃",
    "desc": "跳跃",
    "perm": "fakeplayer.command.jump",
    "usage": "/fp jump [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp jump builder"
  },
  {
    "group": "动作与状态",
    "slug": "action",
    "name": "执行已注册的动作（内置或自定义）",
    "desc": "执行已注册的动作（内置或自定义）",
    "perm": "fakeplayer.command.action",
    "usage": "/fp action <once|continuous|interval|stop> <动作> [假人]",
    "args": [
      [
        "模式",
        "是",
        "once / continuous / interval / stop"
      ],
      [
        "动作",
        "是",
        "已注册动作名"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [
      [
        "once <动作>",
        "执行一次"
      ],
      [
        "continuous <动作>",
        "持续执行"
      ],
      [
        "interval <动作> <tick>",
        "按间隔执行"
      ],
      [
        "stop",
        "停止全部动作"
      ]
    ],
    "tips": [
      "第三方可通过 ActionRegistry 注册自定义动作。"
    ],
    "example": "/fp action once MINE builder"
  },
  {
    "group": "动作与状态",
    "slug": "stop",
    "name": "停止所有动作",
    "desc": "停止所有动作",
    "perm": "fakeplayer.command.stop",
    "usage": "/fp stop [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp stop builder"
  },
  {
    "group": "动作与状态",
    "slug": "sneak",
    "name": "潜行",
    "desc": "潜行",
    "perm": "fakeplayer.command.sneak",
    "usage": "/fp sneak [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp sneak builder"
  },
  {
    "group": "动作与状态",
    "slug": "sprint",
    "name": "疾跑",
    "desc": "疾跑",
    "perm": "fakeplayer.command.sprint",
    "usage": "/fp sprint [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp sprint builder"
  },
  {
    "group": "动作与状态",
    "slug": "sleep",
    "name": "寻找附近没有占用的床睡上一觉",
    "desc": "寻找附近没有占用的床睡上一觉",
    "perm": "fakeplayer.command.sleep",
    "usage": "/fp sleep [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp sleep builder"
  },
  {
    "group": "动作与状态",
    "slug": "wakeup",
    "name": "起床",
    "desc": "起床",
    "perm": "fakeplayer.command.wakeup",
    "usage": "/fp wakeup [假人]",
    "args": [
      [
        "假人",
        "否",
        "目标假人；省略时使用当前选择的假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp wakeup builder"
  },
  {
    "group": "动作与状态",
    "slug": "autosleep",
    "name": "晚上自动找床上床睡觉",
    "desc": "晚上自动找床上床睡觉",
    "perm": "fakeplayer.command.autosleep",
    "usage": "/fp autosleep <on|off> [假人]",
    "args": [
      [
        "状态",
        "是",
        "on / off"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp autosleep on builder"
  },
  {
    "group": "动作与状态",
    "slug": "tick",
    "name": "暂停或恢复假人的 tick",
    "desc": "暂停或恢复假人的 tick",
    "perm": "fakeplayer.command.tick",
    "usage": "/fp tick <on|off> [假人]",
    "args": [
      [
        "状态",
        "是",
        "on / off"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [],
    "tips": [
      "暂停 tick 后假人仍在线，但不再执行动作。"
    ],
    "example": "/fp tick on builder"
  },
  {
    "group": "动作与状态",
    "slug": "set",
    "name": "变更假人的设置",
    "desc": "变更假人的设置",
    "perm": "fakeplayer.command.set",
    "usage": "/fp set <配置项> <值> [假人]",
    "args": [
      [
        "配置项",
        "是",
        "Feature 枚举名称"
      ],
      [
        "值",
        "是",
        "对应值"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp set invulnerable false builder"
  },
  {
    "group": "动作与状态",
    "slug": "config",
    "name": "查看或者配置个人设置",
    "desc": "查看或者配置个人设置",
    "perm": "fakeplayer.command.config",
    "usage": "/fp config <set|list|help> ...",
    "args": [
      [
        "子命令",
        "是",
        "set / list / help"
      ]
    ],
    "subs": [
      [
        "set <配置项> <值>",
        "修改个人默认配置"
      ],
      [
        "list",
        "列出可配置项"
      ],
      [
        "help",
        "查看帮助"
      ]
    ],
    "tips": [],
    "example": "/fp config set"
  },
  {
    "group": "聊天与 AI",
    "slug": "say",
    "name": "发送聊天信息",
    "desc": "发送聊天信息",
    "perm": "fakeplayer.command.say",
    "usage": "/fp say <消息> [假人]",
    "args": [
      [
        "消息",
        "是",
        "聊天内容"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [],
    "tips": [
      "公共发言会按 economy.cost.say 扣费。"
    ],
    "example": "/fp say hello builder"
  },
  {
    "group": "聊天与 AI",
    "slug": "aichat",
    "name": "AI 聊天",
    "desc": "AI 聊天",
    "perm": "fakeplayer.command.aichat",
    "usage": "/fp aichat <public|private|stop|model|corpus> ...",
    "args": [
      [
        "子命令",
        "是",
        "public / private / stop / model / corpus"
      ]
    ],
    "subs": [
      [
        "public <once|continuous|interval> [假人]",
        "公共聊天"
      ],
      [
        "private <玩家> <once|continuous|interval> [假人]",
        "私聊"
      ],
      [
        "stop [假人]",
        "停止 AI 发言"
      ],
      [
        "model [名称]",
        "查看或切换模型"
      ],
      [
        "corpus <stats|clear>",
        "查看或清空已学语料（OP）"
      ]
    ],
    "tips": [
      "开启经济计费时按 token 用量或固定单价结算。"
    ],
    "example": "/fp aichat public"
  },
  {
    "group": "聊天与 AI",
    "slug": "cmd",
    "name": "执行命令",
    "desc": "执行命令",
    "perm": "fakeplayer.command.cmd",
    "usage": "/fp cmd <命令> [假人]",
    "args": [
      [
        "命令",
        "是",
        "由假人执行的命令"
      ],
      [
        "假人",
        "否",
        "目标假人"
      ]
    ],
    "subs": [],
    "tips": [
      "风险很高，永远不要给假人 OP。",
      "可在 script.yml 的 fp-cmd-enabled 关闭整个命令，或在 fp-cmd-commands 中按命令/子命令前缀禁止假人执行（默认禁止 scoreboard、function、execute、op、deop、stop、ban、kick）。",
      "如需禁止某个假人被 /fp cmd 调用、或只禁止某类假人执行指定命令，可在 script.yml 的 fp-cmd-blacklist 中配置 fakeplayers 名单与 rules 规则（支持 * 与 ? 通配符，并可用 only-groups / except-groups 只对某些权限组调用者生效或豁免），修改后执行 /fp reload。"
    ],
    "example": "/fp cmd list builder"
  },
  {
    "group": "聊天与 AI",
    "slug": "password",
    "name": "设置假人登录密码",
    "desc": "设置假人登录密码",
    "perm": "fakeplayer.command.password",
    "usage": "/fp password <密码>",
    "args": [
      [
        "密码",
        "是",
        "登录模板使用的密码"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp password newpass"
  },
  {
    "group": "聊天与 AI",
    "slug": "changepassword",
    "name": "修改假人登录密码 (旧密码可省略, 留空则使用已保存密码)",
    "desc": "修改假人登录密码 (旧密码可省略, 留空则使用已保存密码)",
    "perm": "fakeplayer.command.changepassword",
    "usage": "/fp changepassword [旧密码] <新密码>",
    "args": [
      [
        "旧密码",
        "否",
        "可选"
      ],
      [
        "新密码",
        "是",
        "新密码"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp changepassword oldpass newpass"
  },
  {
    "group": "管理与维护",
    "slug": "reload",
    "name": "重新加载配置文件",
    "desc": "重新加载配置文件",
    "perm": "OP",
    "usage": "/fp reload",
    "args": [],
    "subs": [],
    "tips": [],
    "example": "/fp reload"
  },
  {
    "group": "管理与维护",
    "slug": "reload-translation",
    "name": "重新加载语言文件",
    "desc": "重新加载语言文件",
    "perm": "OP",
    "usage": "/fp reload-translation",
    "args": [],
    "subs": [],
    "tips": [],
    "example": "/fp reload-translation"
  },
  {
    "group": "管理与维护",
    "slug": "migrate-db",
    "name": "把 SQLite 的数据迁移到 MySQL",
    "desc": "把 SQLite 的数据迁移到 MySQL",
    "perm": "OP",
    "usage": "/fp migrate-db",
    "args": [],
    "subs": [],
    "tips": [],
    "example": "/fp migrate-db"
  },
  {
    "group": "管理与维护",
    "slug": "update",
    "name": "检查更新",
    "desc": "检查更新",
    "perm": "—",
    "usage": "/fp update <check|config|downloads|changelog>",
    "args": [
      [
        "子命令",
        "是",
        "check / config / downloads / changelog"
      ]
    ],
    "subs": [
      [
        "check",
        "检查新版本"
      ],
      [
        "config",
        "补齐配置缺失项"
      ],
      [
        "downloads",
        "查看附件下载数"
      ],
      [
        "changelog",
        "查看更新日志"
      ]
    ],
    "tips": [],
    "example": "/fp update check"
  },
  {
    "group": "管理与维护",
    "slug": "script",
    "name": "运行假人脚本",
    "desc": "运行 script 目录中的 .fpfunction 脚本",
    "perm": "fakeplayer.command.script",
    "usage": "/fp script <run|list|triggers> [名称]",
    "args": [],
    "subs": [
      [
        "run <名称>",
        "执行 script/<名称>.fpfunction"
      ],
      [
        "list",
        "列出 script 目录中的 .fpfunction 脚本"
      ],
      [
        "triggers",
        "查看已配置的定时 / 事件触发器及下次、上次运行状态"
      ]
    ],
    "tips": [
      "把 .fpfunction 文件放到插件数据目录的 script/ 下（启动时自动创建，例如 plugins/FakePlayer-CE/script/demo.fpfunction）。",
      "脚本每行一条指令：默认仅允许 sleep <tick>（20 tick = 1 秒，支持 1s / 20t）和 fp / fakeplayer 命令；空行与 # 注释会被忽略。",
      "需要 scoreboard、function、execute 等额外命令时，在 plugins/FakePlayer-CE/script.yml 的 script-commands 中按命令/子命令前缀设为 true；最长匹配优先，未列出的命令默认拒绝。",
      "script-allow-fp-cmd 控制脚本是否可调用 /fp cmd（默认 false）；fp-cmd-enabled 与 fp-cmd-commands 细粒度限制 /fp cmd（含脚本内）可执行的命令，fp-cmd-blacklist 还可按假人名/通配符黑名单拦截（支持按调用者权限组生效或豁免），修改后执行 /fp reload。",
      "文件会先整体校验：出现未允许的命令时不会执行任何行，并报错指出行号与命令（带权限组条件的黑名单规则在运行到该行时按执行者校验）；命令以执行者身份运行，权限按执行者检查，完整说明见导航栏「脚本」页。",
      "可在 script.yml 的 triggers.entries 中为脚本配置 cron、interval 或事件（spawn / death / remove / chat / tps / schedule）触发器，支持时区、世界/假人/创建者/文本过滤、冷却与同脚本并发上限；修改后 /fp reload 热重载，/fp script triggers 查看状态。"
    ],
    "example": "/fp script run demo"
  },
  {
    "group": "管理与维护",
    "slug": "schedule",
    "name": "自动调度控制与查看",
    "desc": "查看时段 / 负载自动调度状态，或临时切换场景",
    "perm": "fakeplayer.command.schedule",
    "usage": "/fp schedule <status|scene|run> [场景]",
    "args": [
      [
        "场景",
        "否",
        "scene 子命令使用：auto 或配置中的场景名"
      ]
    ],
    "subs": [
      [
        "status",
        "查看当前场景设置、匹配到的场景 / 档位、目标数量、当前自动假人数、在线真人数、TPS 和限额"
      ],
      [
        "scene <auto|场景名>",
        "临时切换场景（不写入 config.yml，/fp reload 后恢复配置值），并立即触发一次调度"
      ],
      [
        "run",
        "立即执行一次调度计算与增减，不需要等待下一个周期"
      ]
    ],
    "tips": [
      "先在 config.yml 的 auto-schedule 中启用并配置 profiles 与 scenes；调度创建的假人使用 AutoSchedule 创建者，不占用真实玩家名额，也不会动玩家手动召唤的假人。",
      "目标数量 = clamp(count + floor(在线真人数 * per-player), 0, max)，还会受 server-limit 剩余名额与 tps-adaptive 降额限制；每个周期最多增减 batch-size 个。",
      "scenes 按配置顺序匹配，取第一个满足全部条件（time、weekdays、min-online、max-online、min-tps、max-tps）的场景；没有匹配时使用 default-profile。",
      "自动假人默认在世界出生点生成；修改配置后执行 /fp reload 生效，并会清除临时的 scene 切换。"
    ],
    "example": "/fp schedule scene peak"
  },
  {
    "group": "管理与维护",
    "slug": "audit",
    "name": "audit 命令",
    "desc": "查看近期操作审计记录",
    "perm": "fakeplayer.command.audit",
    "usage": "/fp audit recent [limit]",
    "args": [
      [
        "limit",
        "否",
        "显示最近多少条记录，默认 20，范围 1-200"
      ]
    ],
    "subs": [
      [
        "recent [limit]",
        "按时间从新到旧显示最近的审计日志 JSON 行"
      ]
    ],
    "tips": [
      "需要在 config.yml 开启 audit.enabled: true；日志异步写入 plugins/FakePlayer-CE/audit/，默认保留 30 天。",
      "audit.log-commands 默认关闭；开启后会记录命令原文并自动脱敏 password、token、secret、authorization 等字段。"
    ],
    "example": "/fp audit recent 20"
  },
  {
    "group": "管理与维护",
    "slug": "debug",
    "name": "debug 命令",
    "desc": "debug 命令",
    "perm": "OP",
    "usage": "/fp debug <send-plugin-message> ...",
    "args": [
      [
        "子命令",
        "是",
        "目前仅 send-plugin-message"
      ]
    ],
    "subs": [],
    "tips": [],
    "example": "/fp debug send-plugin-message"
  }
];
  window.FP_COMMAND_GROUPS = ["生成与移除", "查询与选择", "物品与背包", "移动与朝向", "动作与状态", "聊天与 AI", "管理与维护"];
})();
