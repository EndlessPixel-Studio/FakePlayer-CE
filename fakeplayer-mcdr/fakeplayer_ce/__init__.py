"""MCDReforged 入口：注册 !!fp 命令树与服务端输出监听。"""

from __future__ import annotations

from .core import COMMANDS, USER, FakeplayerBridge, build_fp_command, permission_for

bridge: FakeplayerBridge | None = None


def _show_help(source, _context: dict) -> None:
    lines = [
        "§7[FP] §fFakePlayer CE 单服管理（通过本服 /fp 命令）",
        "§7[FP] §6!!fp <command> [args] §f执行 /fp <command> [args]",
        "§7[FP] §6!!fp list §f列出假人  §6!!fp status §f查看状态",
        "§7[FP] §6!!fp spawn <名称> §f生成假人  §6!!fp kick/kill <名称> §f移除假人",
        "§7[FP] §6!!fp sayall <消息> §f全体发言  §6!!fp help §f查看游戏内帮助",
    ]
    for line in lines:
        source.reply(line)


def _run_fp(source, context: dict) -> None:
    if bridge is None:
        source.reply("§7[FP] §c插件尚未初始化")
        return
    subcommand = str(context["command"])
    args = str(context.get("args", ""))
    if subcommand.lower() == "list":
        bridge.note_list_request()
    bridge.execute(build_fp_command(subcommand, args), source)


def on_load(server, prev_module) -> None:
    from mcdreforged.api.all import GreedyText, SimpleCommandBuilder, Text

    global bridge
    bridge = FakeplayerBridge(server)
    if prev_module is not None and getattr(prev_module, "bridge", None) is not None:
        bridge.names = list(prev_module.bridge.names)

    builder = SimpleCommandBuilder()
    builder.command("!!fp", _show_help)
    builder.command("!!fp <command>", _run_fp)
    builder.command("!!fp <command> <args>", _run_fp)
    builder.arg("command", Text).suggests(lambda: sorted(COMMANDS))
    builder.arg("args", GreedyText)
    builder.literal("!!fp").requires(lambda src: src.has_permission(USER))
    builder.arg("command").requires(
        lambda src, ctx: src.has_permission(permission_for(str(ctx["command"]))),
        lambda src, ctx: "§7[FP] §c权限不足，需要更高 MCDR 权限等级",
    )
    builder.register(server)
    server.register_help_message("!!fp", "FakePlayer CE 假人管理（本服）")


def on_info(server, info) -> None:
    # 服务端输出用于补全假人名称；用户消息不参与
    if bridge is not None and not info.is_user:
        bridge.handle_info_response(info.content)


def on_unload(server) -> None:
    global bridge
    if bridge is not None:
        bridge.close()
    bridge = None
