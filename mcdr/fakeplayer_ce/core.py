"""FakePlayer CE 单服命令桥接：把 !!fp 命令映射到本服的 /fp 命令。

只通过 MCDR 的 ServerInterface 操作当前绑定的服务端，不跨服、不访问 HTTP API。
命令参数直接透传给 /fp，从而完整保留主插件的参数、权限与 -a 等特性。
"""

from __future__ import annotations

import re

# 权限等级沿用 MCDR PermissionLevel 数值：USER=1, HELPER=2, ADMIN=3, OWNER=4
USER = 1
HELPER = 2
ADMIN = 3

# 子命令 -> (说明, 所需最低 MCDR 权限)
COMMANDS: dict[str, tuple[str, int]] = {
    "list": ("列出假人", USER),
    "status": ("查看假人状态", USER),
    "gui": ("打开假人控制界面", USER),
    "help": ("查看 /fp 帮助", USER),
    "spawn": ("生成假人", HELPER),
    "spawnuuid": ("按 UUID 生成假人", HELPER),
    "spawnjson": ("按 JSON 生成假人", HELPER),
    "say": ("让假人发言", HELPER),
    "sayall": ("让所有假人发言", HELPER),
    "action": ("执行动作", HELPER),
    "goto": ("让假人走向坐标", HELPER),
    "follow": ("让假人跟随玩家", HELPER),
    "stop": ("停止假人动作", HELPER),
    "gotostop": ("停止假人行走", HELPER),
    "cmd": ("让假人执行命令", HELPER),
    "aichat": ("AI 聊天", HELPER),
    "config": ("查看个人配置", USER),
    "lang": ("切换语言", USER),
    "script": ("执行假人脚本", HELPER),
    "packet": ("管理纯 packet 假人", HELPER),
    "kick": ("踢出假人", ADMIN),
    "kill": ("移除假人", ADMIN),
    "kickall": ("踢出全部假人", ADMIN),
    "killall": ("移除全部假人", ADMIN),
    "rename": ("重命名假人", HELPER),
    "invsee": ("查看假人背包", HELPER),
    "enderchest": ("查看假人末影箱", HELPER),
    "expme": ("转移经验", HELPER),
    "update": ("更新配置", ADMIN),
    "reload": ("重载插件", ADMIN),
    "version": ("查看版本", USER),
    "sysinfo": ("查看系统信息", ADMIN),
}

# Minecraft 假人名称允许的字符，用于从 /fp list 输出中启发式提取名字
_NAME_PATTERN = re.compile(r"\b[A-Za-z0-9_]{3,16}\b")
_CONTROL_CHARS = re.compile(r"[\x00-\x1f\x7f]")
_LIST_HINT = re.compile(r"fake\s*player|假人", re.IGNORECASE)


def sanitize(text: str) -> str:
    """去掉控制字符，避免向服务端标准输入注入换行或伪造命令。"""
    return _CONTROL_CHARS.sub(" ", text).strip()


def build_fp_command(subcommand: str, args: str = "") -> str:
    """构造发给本服的 /fp 命令，参数原样透传。"""
    subcommand = sanitize(subcommand)
    if not subcommand:
        raise ValueError("empty subcommand")
    parts = [subcommand, sanitize(args)]
    return "/fp " + " ".join(part for part in parts if part)


def permission_for(subcommand: str) -> int:
    """返回该命令所需的最低 MCDR 权限等级；未知 /fp 子命令按 ADMIN 处理。"""
    spec = COMMANDS.get(subcommand.lower())
    return spec[1] if spec is not None else ADMIN


def parse_names_from_list(lines: list[str]) -> list[str]:
    """从 /fp list 输出中启发式提取假人名称，用于 TAB 补全。"""
    ignore = {
        "the",
        "and",
        "for",
        "are",
        "total",
        "online",
        "none",
        "list",
        "name",
        "names",
        "uuid",
        "creator",
        "world",
        "fake",
        "player",
        "players",
        "fakeplayer",
        "ce",
        "server",
        "command",
        "info",
        "warn",
        "error",
    }
    found: list[str] = []
    for line in lines:
        # 每行只取第一个名称词，跳过括号里的创建者等说明
        match = _NAME_PATTERN.search(line)
        if match is None:
            continue
        word = match.group(0)
        if word.lower() not in ignore and word not in found:
            found.append(word)
    return found


class FakeplayerBridge:
    """持有 MCDR ServerInterface 的命令桥接，负责执行、权限与名称补全缓存。"""

    def __init__(self, server):
        self.server = server
        self.names: list[str] = []
        self._waiting_for_list = False

    def execute(self, command: str, source=None) -> None:
        """把命令写到本服标准输入；可选地把回显发给命令来源。"""
        self.server.execute(command)
        if source is not None:
            source.reply("§7[FP] §f已执行 §6" + command)

    def note_list_request(self) -> None:
        """标记下一条服务端列表输出可用于名称补全。"""
        self._waiting_for_list = True

    def refresh_names(self) -> None:
        """请求 /fp list；实际解析在 on_info 中完成。"""
        self.note_list_request()
        self.server.execute("/fp list")

    def handle_info_response(self, text: str) -> None:
        """MCDR 服务端输出回调：仅在刚请求过 /fp list 时尝试解析名称。"""
        if not self._waiting_for_list:
            return
        self._waiting_for_list = False
        if _LIST_HINT.search(text):
            self.names = parse_names_from_list(text.splitlines())

    def suggest_names(self, prefix: str = "") -> list[str]:
        lower = prefix.lower()
        return [name for name in self.names if name.lower().startswith(lower)]
