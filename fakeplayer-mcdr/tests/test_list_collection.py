"""fakeplayer_ce.core 列表流式收集与 TAB 补全缓存回归测试。"""

import os
import sys
import time
import unittest

MCDR_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, MCDR_DIR)

from fakeplayer_ce.core import FakeplayerBridge, parse_names_from_list  # noqa: E402


class FakeServer:
    def __init__(self):
        self.commands = []

    def execute(self, command):
        self.commands.append(command)


class ListCollectionTest(unittest.TestCase):
    def setUp(self):
        self.server = FakeServer()
        self.bridge = FakeplayerBridge(self.server)

    def tearDown(self):
        self.bridge.close()

    def test_streaming_header_then_entries_across_callbacks(self):
        self.bridge.names = ["OldBot"]
        self.bridge.note_list_request()
        # 标题、条目逐行到达（真实 MCDR on_info 行为）
        self.bridge.handle_info_response("fake players")
        self.bridge.handle_info_response("Bot_1 (Steve) - 0, 64, 0")
        self.bridge.handle_info_response("Bot_2 (Alex) - 1, 64, 0")
        self.assertEqual(self.bridge.names, ["Bot_1", "Bot_2"])
        self.assertEqual(self.bridge.suggest_names("bot_"), ["Bot_1", "Bot_2"])

    def test_unrelated_logs_before_and_between_entries_do_not_pollute_or_abort(self):
        self.bridge.names = ["OldBot"]
        self.bridge.note_list_request()
        self.bridge.handle_info_response("[Server] Done (1.234s)! For help, type \"help\"")
        self.assertEqual(self.bridge.names, ["OldBot"])
        self.bridge.handle_info_response("fake players")
        self.bridge.handle_info_response("SomePlugin saving chunks")
        self.bridge.handle_info_response("Bot_1 (Steve)")
        self.assertEqual(self.bridge.names, ["Bot_1"])

    def test_entry_names_matching_common_english_words_are_kept(self):
        self.assertEqual(
            parse_names_from_list(["world (Steve)", "player (Alex)", "server (Notch)"]),
            ["world", "player", "server"],
        )
        self.bridge.note_list_request()
        self.bridge.handle_info_response("world (Steve)")
        self.bridge.handle_info_response("player (Alex)")
        self.assertEqual(self.bridge.suggest_names(), ["world", "player"])

    def test_empty_list_clears_stale_cache_once_header_arrives(self):
        self.bridge.names = ["GoneBot"]
        self.bridge.note_list_request()
        self.bridge.handle_info_response("fake players")
        self.assertEqual(self.bridge.names, [])

    def test_refresh_names_requests_large_page_size(self):
        self.bridge.refresh_names()
        self.assertEqual(self.server.commands, ["/fp list 1 1000"])
        self.bridge.close()

    def test_close_stops_collection_and_late_output_is_ignored(self):
        self.bridge.note_list_request()
        self.bridge.close()
        self.bridge.handle_info_response("Bot_1 (Steve)")
        self.assertEqual(self.bridge.names, [])

    def test_expired_window_rejects_late_entries(self):
        self.bridge.note_list_request()
        self.bridge._deadline = time.monotonic() - 1.0
        self.bridge.handle_info_response("Bot_1 (Steve)")
        self.assertEqual(self.bridge.names, [])


if __name__ == "__main__":
    unittest.main()
