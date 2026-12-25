"""FakePlayer CE 单服命令桥接：把 !!fp 命令映射到本服的 /fp 命令。

只通过 MCDR 的 ServerInterface 操作当前绑定的服务端，不跨服、不访问 HTTP API。
命令参数直接透传给 /fp，从而完整保留主插件的参数、权限与 -a 等特性。
"""

from __future__ import annotations

import re
import threading
import time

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
_ENTRY_PATTERN = re.compile(r"^\s*([A-Za-z0-9_]{3,16})\s*\(")
_LIST_TIMEOUT_SECONDS = 3.0
_LIST_IDLE_SECONDS = 1.0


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
        # "名称 (创建者)" 形式的条目直接取行首名称，避免误杀名为 world/player 的假人
        entry = _ENTRY_PATTERN.match(line)
        if entry is not None:
            word = entry.group(1)
            if word.lower() != "fakeplayer" and word not in found:
                found.append(word)
            continue
        if _LIST_HINT.search(line) or line.lstrip().startswith("["):
            continue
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
        self._lock = threading.Lock()
        self._collecting = False
        self._saw_header = False
        self._deadline = 0.0
        self._timer: threading.Timer | None = None

    def execute(self, command: str, source=None) -> None:
        """把命令写到本服标准输入；可选地把回显发给命令来源。"""
        self.server.execute(command)
        if source is not None:
            source.reply("§7[FP] §f已执行 §6" + command)

    def _cancel_timer_locked(self) -> None:
        if self._timer is not None:
            self._timer.cancel()
            self._timer = None

    def _schedule_flush_locked(self, delay: float) -> None:
        self._cancel_timer_locked()
        timer = threading.Timer(delay, self._flush_collection)
        timer.daemon = True
        self._timer = timer
        timer.start()

    def _flush_collection(self) -> None:
        with self._lock:
            self._cancel_timer_locked()
            self._collecting = False
            self._saw_header = False

    def close(self) -> None:
        """取消尚未结束的列表收集定时器，供插件卸载时调用。"""
        with self._lock:
            self._cancel_timer_locked()
            self._collecting = False
            self._saw_header = False

    def note_list_request(self) -> None:
        """标记接下来一段时间内服务端列表输出可用于名称补全。"""
        with self._lock:
            self._collecting = True
            self._saw_header = False
            now = time.monotonic()
            self._deadline = now + _LIST_TIMEOUT_SECONDS
            self._schedule_flush_locked(_LIST_TIMEOUT_SECONDS)

    def refresh_names(self) -> None:
        """请求完整 /fp list（默认分页只有 10 条）；实际解析在 on_info 中完成。"""
        self.note_list_request()
        self.server.execute("/fp list 1 1000")

    def handle_info_response(self, text: str) -> None:
        """MCDR 服务端输出回调：按多行条目逐行聚合，而不是首行到达就丢弃剩余行。"""
        with self._lock:
            if not self._collecting:
                return
            if time.monotonic() > self._deadline:
                self._cancel_timer_locked()
                self._collecting = False
                return

            lines = [line for line in text.splitlines() if line.strip()]
            if not lines:
                return
            saw_header = any(_LIST_HINT.search(line) for line in lines)
            is_multiline = len(lines) > 1
            if is_multiline:
                new_names = parse_names_from_list(lines)
            else:
                line = lines[0]
                # 流式逐行到达时只认条目行或标题，避免把其他插件的单行日志误当假人名
                new_names = parse_names_from_list([line]) if _ENTRY_PATTERN.match(line) else []

            if not self._saw_header and not saw_header and not new_names:
                # 列表前的无关日志：保留旧缓存，继续等待标题或条目
                self._deadline = time.monotonic() + _LIST_TIMEOUT_SECONDS
                self._schedule_flush_locked(_LIST_TIMEOUT_SECONDS)
                return

            if not self._saw_header:
                # 确认开始返回本次列表后再清空旧缓存，空列表也能清掉过期名字
                self._saw_header = True
                self.names = []

            for name in new_names:
                if name not in self.names:
                    self.names.append(name)

            self._deadline = time.monotonic() + _LIST_TIMEOUT_SECONDS
            self._schedule_flush_locked(_LIST_IDLE_SECONDS)

    def suggest_names(self, prefix: str = "") -> list[str]:
        with self._lock:
            snapshot = list(self.names)
        lower = prefix.lower()
        return [name for name in snapshot if name.lower().startswith(lower)]
