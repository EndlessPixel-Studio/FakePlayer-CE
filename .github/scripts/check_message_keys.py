#!/usr/bin/env python3
r"""校验所有语言包的条目数量、key 一致性与 MessageFormat 书写规则。

message.properties 是基准: 其余 message*.properties 必须有完全相同的条目数
与 key 集合。Gradle 的 verifyMessageKeys 用 Set 比较, 发现不了单个文件里的
重复 key; 这里额外检查重复 key, 避免数量对得上但内容被覆盖。
不要求 key 顺序一致 (pt_BR 等语言包的顺序与基准不同属历史状态)。
语言包必须直接写 UTF-8 原文, 不允许出现 \uXXXX 转义 (否则网页端与 diff 里无法阅读)。
消息按 MessageFormat 解析: 占位符写 {0}/{1} (不能写 %s), 字面单引号写 ''。

条目 = 非注释、非空且含 '=' 的行; key 是 '=' 前的部分。
"""

import re
import sys
from pathlib import Path

MESSAGE_DIR = Path("fakeplayer-core/src/main/resources/message")
BASELINE = "message.properties"
UNICODE_ESCAPE = re.compile(r"\\u[0-9A-Fa-f]{4}")
PRINTF_PLACEHOLDER = re.compile(r"%[0-9$.*+\-]*[sdfxX]")
LONE_QUOTE = re.compile(r"(?<!')'(?!')")
PLACEHOLDER = re.compile(r"\{(\d+)(?:,[^}]*)?\}")


def read_entries(path):
    entries = []
    for lineno, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        stripped = line.strip()
        if not stripped or stripped.startswith("#") or "=" not in stripped:
            continue
        key = stripped.split("=", 1)[0].strip()
        entries.append((key, lineno))
    return entries


def read_values(path):
    values = []
    for lineno, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if not line.strip() or line.strip().startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        values.append((key.strip(), value, lineno))
    return values


def main():
    files = sorted(MESSAGE_DIR.glob("message*.properties"))
    if not files:
        print(f"没有找到语言包: {MESSAGE_DIR}")
        return 1

    baseline_path = MESSAGE_DIR / BASELINE
    if not baseline_path.is_file():
        print(f"缺少基准语言包: {BASELINE}")
        return 1

    baseline = read_entries(baseline_path)
    baseline_keys = [key for key, _ in baseline]
    if not baseline_keys:
        print(f"基准语言包没有条目: {BASELINE}")
        return 1

    # 基准自身的重复 key
    seen = set()
    for key, lineno in baseline:
        if key in seen:
            print(f"{BASELINE}:{lineno}: 重复 key '{key}'")
            return 1
        seen.add(key)

    base_placeholders = {
        key: set(PLACEHOLDER.findall(value))
        for key, value, _ in read_values(baseline_path)
    }

    problems = []
    for path in files:
        for lineno, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
            if UNICODE_ESCAPE.search(line):
                problems.append(
                    f"{path.name}:{lineno}: 出现 \\uXXXX 转义，请改写为 UTF-8 原文"
                )
        for key, value, lineno in read_values(path):
            if PRINTF_PLACEHOLDER.search(value):
                problems.append(
                    f"{path.name}:{lineno}: '{key}' 使用了 printf 占位符，请改为 {{0}} 形式"
                )
            if LONE_QUOTE.search(value) or value.count("'") % 2 != 0:
                problems.append(
                    f"{path.name}:{lineno}: '{key}' 的字面单引号需双写为 ''（MessageFormat 语法）"
                )
            placeholders = set(PLACEHOLDER.findall(value))
            expected = base_placeholders.get(key)
            if expected is not None and placeholders != expected:
                problems.append(
                    f"{path.name}:{lineno}: '{key}' 占位符 {sorted(placeholders)} 与基准 {sorted(expected)} 不一致"
                )
        if path.name == BASELINE:
            continue
        entries = read_entries(path)
        keys = [key for key, _ in entries]

        if len(keys) != len(baseline_keys):
            problems.append(
                f"{path.name}: 条目数 {len(keys)} != 基准 {len(baseline_keys)}"
            )

        bundle_seen = set()
        for key, lineno in entries:
            if key in bundle_seen:
                problems.append(f"{path.name}:{lineno}: 重复 key '{key}'")
            bundle_seen.add(key)

        missing = [k for k in baseline_keys if k not in bundle_seen]
        extra = [k for k in bundle_seen if k not in baseline_keys]
        if missing:
            problems.append(f"{path.name}: 缺少 {len(missing)} 个 key: {missing[:5]}")
        if extra:
            problems.append(f"{path.name}: 多余 {len(extra)} 个 key: {extra[:5]}")

    if problems:
        print(f"语言包校验失败（基准 {BASELINE}，{len(baseline_keys)} 条）:")
        for problem in problems:
            print(f"  - {problem}")
        return 1

    print(f"语言包校验通过: {len(files)} 个文件，各 {len(baseline_keys)} 条且 key 一致")
    return 0


if __name__ == "__main__":
    sys.exit(main())
