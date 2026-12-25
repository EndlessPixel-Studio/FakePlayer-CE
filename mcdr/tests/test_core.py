"""mcdr.fakeplayer_ce.core 的单元测试，仅依赖 Python 标准库。"""

import json
import os
import sys
import unittest

MCDR_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, MCDR_DIR)

from fakeplayer_ce.core import (  # noqa: E402
    ADMIN,
    HELPER,
    USER,
    FakeplayerBridge,
    build_fp_command,
    parse_names_from_list,
    permission_for,
    sanitize,
)


class FakeServer:
    def __init__(self):
        self.commands = []

    def execute(self, command):
        self.commands.append(command)


class FakeSource:
    def __init__(self):
        self.replies = []

    def reply(self, text):
        self.replies.append(text)


class CoreTest(unittest.TestCase):
    def test_metadata_version_is_independent_from_main_plugin(self):
        with open(os.path.join(MCDR_DIR, "mcdreforged.plugin.json"), encoding="utf-8") as f:
            meta = json.load(f)
        self.assertEqual(meta["id"], "fakeplayer_ce")
        self.assertTrue(meta["version"].startswith("fp-mcdr.build"))
        self.assertNotIn("fp.build", meta["version"])

    def test_build_fp_command_passes_arguments_through(self):
        self.assertEqual(build_fp_command("list"), "/fp list")
        self.assertEqual(build_fp_command("spawn", "Bot_1 world 0 64 0"), "/fp spawn Bot_1 world 0 64 0")
        self.assertEqual(build_fp_command("sayall", "hello world"), "/fp sayall hello world")
        self.assertEqual(build_fp_command("goto", "-a 0 64 0"), "/fp goto -a 0 64 0")
        self.assertEqual(build_fp_command("script", "run demo"), "/fp script run demo")
        with self.assertRaises(ValueError):
            build_fp_command("")

    def test_sanitize_removes_control_chars(self):
        self.assertEqual(sanitize("hello\n/fp killall"), "hello /fp killall")
        self.assertEqual(sanitize("Bot_1\r\n"), "Bot_1")

    def test_permission_levels(self):
        self.assertEqual(permission_for("list"), USER)
        self.assertEqual(permission_for("status"), USER)
        self.assertEqual(permission_for("spawn"), HELPER)
        self.assertEqual(permission_for("sayall"), HELPER)
        self.assertEqual(permission_for("kick"), ADMIN)
        self.assertEqual(permission_for("killall"), ADMIN)
        # 未知子命令默认按管理员权限处理
        self.assertEqual(permission_for("update"), ADMIN)
        self.assertEqual(permission_for("somethingnew"), ADMIN)

    def test_parse_names_from_list(self):
        lines = [
            "[FakePlayer-CE] Fake players (2):",
            "  Bot_1 (Steve)",
            "  Builder_2 (Alex)",
        ]
        self.assertEqual(parse_names_from_list(lines), ["Bot_1", "Builder_2"])

    def test_bridge_execute_and_reply(self):
        server = FakeServer()
        source = FakeSource()
        bridge = FakeplayerBridge(server)
        bridge.execute(build_fp_command("kick", "Bot_1"), source)
        self.assertEqual(server.commands, ["/fp kick Bot_1"])
        self.assertEqual(len(source.replies), 1)
        self.assertIn("/fp kick Bot_1", source.replies[0])

    def test_bridge_name_cache(self):
        server = FakeServer()
        bridge = FakeplayerBridge(server)
        bridge.handle_info_response("some unrelated output")
        self.assertEqual(bridge.names, [])
        bridge.note_list_request()
        bridge.handle_info_response("Fake players (1):\n  Bot_1 (Steve)")
        self.assertEqual(bridge.suggest_names("Bot"), ["Bot_1"])
        self.assertEqual(bridge.suggest_names("zzz"), [])


if __name__ == "__main__":
    unittest.main()
