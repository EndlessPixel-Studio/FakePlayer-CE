#!/usr/bin/env python3
"""Generate contributor graphics and JSON from the GitHub Contributors API.

Daily CI runs this script and commits .github/contributors/*.svg and contributors.json.
Only the Python standard library is used so no dependency installation is needed.
"""

from __future__ import annotations

import base64
import html
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timedelta, timezone
from pathlib import Path

API = "https://api.github.com"
REPO = os.environ.get("GITHUB_REPOSITORY", "EndlessPixel-Studio/FakePlayer-CE")
ROOT = Path(__file__).resolve().parent.parent.parent
OUT = ROOT / ".github" / "contributors"
SITE_OUT = ROOT / "website" / "assets" / "contributors"
PER_PAGE = 100
MAX_PAGES = 10
DISPLAY_SLOTS = 16
UA = "FakePlayer-CE-Contributors/1.0"

THEMES = {
    "light": {
        "bg": "#ffffff",
        "card": "#f6f8fa",
        "border": "#d0d7de",
        "text": "#1f2328",
        "muted": "#59636e",
        "accent": "#0969da",
        "track": "#eaeef2",
        "badge": "#ddf4ff",
        "badge_text": "#0969da",
        "bot": "#fff8c5",
        "bot_text": "#9a6700",
    },
    "dark": {
        "bg": "#0d1117",
        "card": "#161b22",
        "border": "#30363d",
        "text": "#e6edf3",
        "muted": "#8b949e",
        "accent": "#58a6ff",
        "track": "#21262d",
        "badge": "#1f6feb33",
        "badge_text": "#79c0ff",
        "bot": "#d2992240",
        "bot_text": "#e3b341",
    },
}


def request(
    url: str, accept: str = "application/vnd.github+json", allow_202: bool = False
) -> tuple[object, dict]:
    headers = {
        "Accept": accept,
        "User-Agent": UA,
        "X-GitHub-Api-Version": "2022-11-28",
    }
    token = os.environ.get("GITHUB_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"

    for attempt in range(3):
        req = urllib.request.Request(url, headers=headers)
        try:
            with urllib.request.urlopen(req, timeout=20) as resp:
                body = resp.read()
                if resp.status == 202 and allow_202:
                    return None, dict(resp.headers)
                return json.loads(body) if "json" in accept else body, dict(resp.headers)
        except urllib.error.HTTPError as exc:
            if exc.code in (429, 500, 502, 503, 504) and attempt < 2:
                time.sleep(2 ** (attempt + 1))
                continue
            raise SystemExit(f"GitHub API {url} failed: HTTP {exc.code} {exc.read()[:300]!r}")
        except (urllib.error.URLError, TimeoutError) as exc:
            if attempt < 2:
                time.sleep(2 ** (attempt + 1))
                continue
            raise SystemExit(f"GitHub API {url} failed: {exc}")
    raise SystemExit(f"GitHub API {url} failed after retries")


def api_list(path: str, params: dict | None = None, max_pages: int = MAX_PAGES) -> list[dict]:
    query = dict(params or {})
    query.setdefault("per_page", PER_PAGE)
    items: list[dict] = []
    for page in range(1, max_pages + 1):
        query["page"] = page
        url = f"{API}{path}?{urllib.parse.urlencode(query)}"
        data, headers = request(url)
        if not isinstance(data, list):
            raise SystemExit(f"Unexpected response for {url}: {type(data).__name__}")
        items.extend(data)
        if len(data) < PER_PAGE or 'rel="next"' not in headers.get("Link", ""):
            break
    return items


def fetch_avatar(url: str) -> str | None:
    """Return a base64 data URI for the avatar, or None if downloading fails."""
    sep = "&" if "?" in url else "?"
    target = f"{url}{sep}s=88"
    try:
        req = urllib.request.Request(target, headers={"User-Agent": UA})
        with urllib.request.urlopen(req, timeout=15) as resp:
            mime = resp.headers.get("Content-Type", "image/png").split(";")[0]
            if not mime.startswith("image/"):
                return None
            return f"data:{mime};base64,{base64.b64encode(resp.read()).decode('ascii')}"
    except (urllib.error.URLError, TimeoutError, OSError):
        return None


def fetch_stats_contributors() -> list[dict]:
    """GitHub computes /stats/contributors asynchronously and replies 202 until ready."""
    url = f"{API}/repos/{REPO}/stats/contributors"
    for _ in range(8):
        data, _ = request(url, allow_202=True)
        if data is not None:
            return data if isinstance(data, list) else []
        time.sleep(3)
    print("warning: /stats/contributors still computing (202); skipping", file=sys.stderr)
    return []


def collect() -> dict:
    repo_data, _ = request(f"{API}/repos/{REPO}")
    contributors = api_list(f"/repos/{REPO}/contributors", {"anon": "false"})
    stats_raw = fetch_stats_contributors()
    since = (datetime.now(timezone.utc) - timedelta(days=30)).isoformat(timespec="seconds")
    commits = api_list(f"/repos/{REPO}/commits", {"since": since}, max_pages=3)

    recent_by_login: dict[str, int] = {}
    recent_commits = []
    for commit in commits:
        login = (commit.get("author") or {}).get("login")
        if login:
            recent_by_login[login] = recent_by_login.get(login, 0) + 1
        commit_data = commit.get("commit") or {}
        author = commit_data.get("author") or {}
        recent_commits.append(
            {
                "sha": commit.get("sha", "")[:7],
                "login": login,
                "name": author.get("name"),
                "date": author.get("date"),
                "message": (commit_data.get("message") or "").splitlines()[0][:120],
                "html_url": commit.get("html_url"),
            }
        )

    stats_entries = []
    weekly_map: dict[int, list[int]] = {}
    for item in stats_raw:
        author = item.get("author") or {}
        active_weeks = [[w.get("w"), w.get("c", 0), w.get("a", 0), w.get("d", 0)]
                        for w in item.get("weeks", []) if w.get("c") or w.get("a") or w.get("d")]
        additions = sum(w[2] for w in active_weeks)
        deletions = sum(w[3] for w in active_weeks)
        weeks = sorted(active_weeks)
        stats_entries.append(
            {
                "login": author.get("login"),
                "id": author.get("id"),
                "type": author.get("type", "User"),
                "avatar_url": author.get("avatar_url"),
                "html_url": author.get("html_url"),
                "total": item.get("total", 0),
                "additions": additions,
                "deletions": deletions,
                "active_weeks": len(weeks),
                "first_week": weeks[0][0] if weeks else None,
                "last_week": weeks[-1][0] if weeks else None,
                "weeks": weeks,
            }
        )
        for w, c, a, d in weeks:
            agg = weekly_map.setdefault(w, [w, 0, 0, 0])
            agg[1] += c
            agg[2] += a
            agg[3] += d
    stats_entries.sort(key=lambda e: (-e["total"], e["login"] or ""))
    weekly_commits = [weekly_map[w] for w in sorted(weekly_map)]
    stats_by_login = {e["login"]: e for e in stats_entries if e["login"]}
    stats_summary = {
        "authors": len(stats_entries),
        "total_commits": sum(e["total"] for e in stats_entries),
        "total_additions": sum(e["additions"] for e in stats_entries),
        "total_deletions": sum(e["deletions"] for e in stats_entries),
        "active_weeks": len(weekly_commits),
        "first_week": weekly_commits[0][0] if weekly_commits else None,
        "last_week": weekly_commits[-1][0] if weekly_commits else None,
    }

    def is_bot(c: dict) -> bool:
        return c.get("type") == "Bot" or c["login"].endswith("[bot]")

    # /contributors 只覆盖默认分支, /stats/contributors 还包含 PR / 历史分支的作者;
    # 合并去重后以 stats 的提交数作为统一榜单口径, 同时保留默认分支提交数供核对。
    merged: dict[str, dict] = {c["login"]: c for c in contributors if c.get("login")}
    for s in stats_entries:
        if s["login"] and s["login"] not in merged:
            merged[s["login"]] = s
    ordered = sorted(
        merged.values(),
        key=lambda c: (-stats_by_login.get(c["login"], {}).get("total", 0), c["login"]),
    )
    total = sum(stats_by_login.get(c["login"], {}).get("total", 0) for c in ordered)

    humans = [c for c in ordered if not is_bot(c)]
    bots = [c for c in ordered if is_bot(c)]
    entries = []
    for rank, c in enumerate(ordered, 1):
        login = c["login"]
        s = stats_by_login.get(login, {})
        count = s.get("total", 0)
        entries.append(
            {
                "rank": rank,
                "login": login,
                "id": c.get("id"),
                "type": c.get("type", "User"),
                "is_bot": is_bot(c),
                "avatar_url": c.get("avatar_url"),
                "html_url": c.get("html_url"),
                "contributions": count,
                "default_branch_commits": next(
                    (x.get("contributions", 0) for x in contributors if x["login"] == login), 0
                ),
                "share_percent": round(count * 100 / total, 1) if total else 0.0,
                "commits_last_30d": recent_by_login.get(login, 0),
                "stats_commits": count,
                "additions": s.get("additions", 0),
                "deletions": s.get("deletions", 0),
                "active_weeks": s.get("active_weeks", 0),
                "avatar_data": fetch_avatar(c.get("avatar_url", "")),
            }
        )

    return {
        "generated_at": datetime.now(timezone.utc).isoformat(timespec="seconds"),
        "repo": REPO,
        "source": f"{API}/repos/{REPO}/contributors",
        "stats_source": f"{API}/repos/{REPO}/stats/contributors",
        "stats_summary": stats_summary,
        "weekly_commits": weekly_commits,
        "stats_contributors": stats_entries,
        "stats": {
            "contributors": len(entries),
            "humans": len(humans),
            "bots": len(bots),
            "total_contributions": total,
            "default_branch_contributors": len(contributors),
            "stars": repo_data.get("stargazers_count", 0),
            "forks": repo_data.get("forks_count", 0),
            "open_issues": repo_data.get("open_issues_count", 0),
            "commits_last_30d": len(commits),
            "active_authors_last_30d": len(recent_by_login),
            "created_at": repo_data.get("created_at"),
            "pushed_at": repo_data.get("pushed_at"),
            "default_branch": repo_data.get("default_branch"),
            "license": (repo_data.get("license") or {}).get("spdx_id"),
        },
        "recent_activity": [
            {"login": login, "commits": count}
            for login, count in sorted(recent_by_login.items(), key=lambda kv: (-kv[1], kv[0]))
        ],
        "recent_commits": recent_commits[:10],
        "contributors": entries,
    }


def char_width(ch: str, size: float) -> float:
    if ord(ch) > 0x2E80:
        return size
    if ch in "MW@#%":
        return size * 0.82
    if ch.isupper():
        return size * 0.68
    if ch.isdigit():
        return size * 0.58
    if ch in "il.,:;'|! ":
        return size * 0.32
    return size * 0.56


def fit_text(text: str, max_width: float, size: float) -> str:
    if sum(char_width(c, size) for c in text) <= max_width:
        return text
    budget = max_width - char_width("…", size)
    out = []
    for ch in text:
        if sum(char_width(c, size) for c in out) + char_width(ch, size) > budget:
            break
        out.append(ch)
    return "".join(out).rstrip() + "…"


def clipped_text(
    x: float,
    y: float,
    text: str,
    size: float,
    weight: str,
    fill: str,
    max_width: float,
    clip_id: str,
) -> str:
    return (
        f'<clipPath id="{clip_id}"><rect x="{x}" y="{y - size - 2}" '
        f'width="{max_width}" height="{size + 8}"/></clipPath>'
        f'<text x="{x}" y="{y}" font-size="{size}" font-weight="{weight}" fill="{fill}" '
        f'clip-path="url(#{clip_id})" '
        f'font-family="ui-sans-serif,system-ui,-apple-system,Segoe UI,Helvetica,Arial,sans-serif">'
        f'{html.escape(fit_text(text, max_width, size))}</text>'
    )


def avatar_svg(entry: dict, theme: dict, x: float, y: float, size: float) -> str:
    cx, cy, r = x + size / 2, y + size / 2, size / 2
    data = entry.get("avatar_data")
    if data:
        return (
            f'<clipPath id="av-{entry["rank"]}"><circle cx="{cx}" cy="{cy}" r="{r}"/></clipPath>'
            f'<image href="{html.escape(data, quote=True)}" x="{x}" y="{y}" '
            f'width="{size}" height="{size}" preserveAspectRatio="xMidYMid slice" '
            f'clip-path="url(#av-{entry["rank"]})"/>'
            f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="none" stroke="{theme["border"]}"/>'
        )
    initials = "".join(part[0].upper() for part in re.split(r"[-_\[\s]+", entry["login"]) if part)[:2]
    return (
        f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="{theme["accent"]}"/>'
        f'<text x="{cx}" y="{cy + 5}" text-anchor="middle" fill="#ffffff" '
        f'font-size="16" font-weight="700">{html.escape(initials)}</text>'
    )


def render_svg(data: dict, theme_name: str) -> str:
    t = THEMES[theme_name]
    stats = data["stats"]
    entries = data["contributors"]
    updated = data["generated_at"][:10]

    cols = 4
    card_w, card_h, gap = 198, 92, 12
    pad = 24
    width = pad * 2 + cols * card_w + (cols - 1) * gap
    weekly = data.get("weekly_commits", [])[-26:]
    header_h = 204 if weekly else 150
    shown = entries[:DISPLAY_SLOTS]
    rows = (max(DISPLAY_SLOTS, len(shown)) + cols - 1) // cols
    footer_h = 38
    height = header_h + rows * (card_h + gap) + (gap if rows else 0) + footer_h

    parts = [
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" '
        f'viewBox="0 0 {width} {height}" role="img" '
        f'aria-label="FakePlayer-CE contributors">',
        f'<rect width="{width}" height="{height}" rx="14" fill="{t["bg"]}" '
        f'stroke="{t["border"]}"/>',
        f'<text x="{pad}" y="42" font-size="20" font-weight="700" fill="{t["text"]}" '
        f'font-family="ui-sans-serif,system-ui,-apple-system,Segoe UI,Helvetica,Arial,sans-serif">'
        f'FakePlayer-CE Contributors</text>',
        f'<text x="{pad}" y="64" font-size="12" fill="{t["muted"]}" '
        f'font-family="ui-sans-serif,system-ui,-apple-system,Segoe UI,Helvetica,Arial,sans-serif">'
        f'Generated daily from GitHub Contributors API · updated {updated}</text>',
    ]

    summary = data.get("stats_summary", {})
    add = summary.get("total_additions", 0)
    dele = summary.get("total_deletions", 0)
    pills = [
        ("Contributors", str(stats["contributors"])),
        ("Contributions", f'{stats["total_contributions"]:,}'),
        ("Additions", f"+{add / 1000:.0f}k" if add >= 1000 else f"+{add}"),
        ("Deletions", f"-{dele / 1000:.0f}k" if dele >= 1000 else f"-{dele}"),
        ("Stars", f'{stats["stars"]:,}'),
        ("Forks", f'{stats["forks"]:,}'),
        ("Commits 30d", str(stats["commits_last_30d"])),
    ]
    pill_x, pill_y, pill_h = pad, 80, 52
    pill_w = (width - pad * 2 - (len(pills) - 1) * 8) // len(pills)
    for i, (label, value) in enumerate(pills):
        x = pill_x + i * (pill_w + 8)
        parts.append(
            f'<rect x="{x}" y="{pill_y}" width="{pill_w}" height="{pill_h}" rx="8" '
            f'fill="{t["card"]}" stroke="{t["border"]}"/>'
        )
        parts.append(
            f'<text x="{x + 12}" y="{pill_y + 21}" font-size="11" fill="{t["muted"]}" '
            f'font-family="ui-sans-serif,system-ui,-apple-system,Segoe UI,Helvetica,Arial,sans-serif">'
            f'{html.escape(label)}</text>'
        )
        parts.append(
            f'<text x="{x + 12}" y="{pill_y + 42}" font-size="16" font-weight="700" '
            f'fill="{t["text"]}" font-family="ui-sans-serif,system-ui,-apple-system,Segoe UI,'
            f'Helvetica,Arial,sans-serif">{html.escape(value)}</text>'
        )

    if weekly:
        max_c = max(w[1] for w in weekly) or 1
        step = (width - pad * 2) / len(weekly)
        bar_w = max(2, step - 2)
        base_y = 186
        parts.append(
            f'<text x="{pad}" y="152" font-size="10" fill="{t["muted"]}" '
            f'font-family="ui-sans-serif,system-ui,-apple-system,Segoe UI,Helvetica,Arial,sans-serif">'
            f'Weekly commits · last {len(weekly)} weeks (peak {max_c})</text>'
        )
        for i, w in enumerate(weekly):
            h = max(2, round(28 * w[1] / max_c))
            parts.append(
                f'<rect x="{pad + i * step:.1f}" y="{base_y - h}" width="{bar_w:.1f}" '
                f'height="{h}" rx="1" fill="{t["accent"]}" opacity="0.85"/>'
            )
        parts.append(
            f'<line x1="{pad}" y1="{base_y + 1}" x2="{width - pad}" y2="{base_y + 1}" '
            f'stroke="{t["border"]}" stroke-width="1"/>'
        )

    for idx in range(max(DISPLAY_SLOTS, len(shown))):
        col, row = idx % cols, idx // cols
        x = pad + col * (card_w + gap)
        y = header_h + row * (card_h + gap)
        if idx >= len(shown):
            rank = idx + 1
            parts.append(
                f'<rect x="{x}" y="{y}" width="{card_w}" height="{card_h}" rx="10" '
                f'fill="none" stroke="{t["border"]}" stroke-dasharray="4 4"/>'
                f'<circle cx="{x + 34}" cy="{y + 46}" r="22" fill="none" '
                f'stroke="{t["border"]}" stroke-dasharray="3 3"/>'
                f'<text x="{x + 34}" y="{y + 52}" text-anchor="middle" font-size="18" '
                f'fill="{t["muted"]}" font-family="ui-sans-serif,system-ui,-apple-system,'
                f'Segoe UI,Helvetica,Arial,sans-serif">+</text>'
                f'<text x="{x + 66}" y="{y + 40}" font-size="12" font-weight="600" '
                f'fill="{t["muted"]}" font-family="ui-sans-serif,system-ui,-apple-system,'
                f'Segoe UI,Helvetica,Arial,sans-serif">Open slot</text>'
                f'<text x="{x + 66}" y="{y + 58}" font-size="10" fill="{t["muted"]}" '
                f'font-family="ui-sans-serif,system-ui,-apple-system,Segoe UI,Helvetica,'
                f'Arial,sans-serif">Next contributor</text>'
                f'<text x="{x + 12}" y="{y + 84}" font-size="10" fill="{t["muted"]}" '
                f'font-family="ui-sans-serif,system-ui,-apple-system,Segoe UI,Helvetica,'
                f'Arial,sans-serif">#{rank} · waiting</text>'
                f'<rect x="{x + card_w - 46}" y="{y + 72}" width="34" height="16" rx="8" '
                f'fill="{t["track"]}"/>'
                f'<text x="{x + card_w - 29}" y="{y + 84}" text-anchor="middle" '
                f'font-size="9" font-weight="600" fill="{t["muted"]}" '
                f'font-family="ui-sans-serif,system-ui,-apple-system,Segoe UI,Helvetica,'
                f'Arial,sans-serif">#{rank}</text>'
            )
            continue
        entry = shown[idx]
        parts.append(
            f'<rect x="{x}" y="{y}" width="{card_w}" height="{card_h}" rx="10" '
            f'fill="{t["card"]}" stroke="{t["border"]}"/>'
        )
        parts.append(avatar_svg(entry, t, x + 12, y + 24, 44))

        tx = x + 66
        text_max = card_w - 78
        parts.append(
            clipped_text(
                tx, y + 32, entry["login"], 13, "600", t["text"], text_max,
                f'name-{entry["rank"]}',
            )
        )
        parts.append(
            clipped_text(
                tx, y + 50,
                f'{entry["contributions"]:,} commits · {entry["share_percent"]}%',
                11, "400", t["muted"], text_max, f'meta-{entry["rank"]}',
            )
        )
        bar_w = text_max
        fill_w = max(3, round(bar_w * entry["share_percent"] / 100))
        parts.append(
            f'<rect x="{tx}" y="{y + 58}" width="{bar_w}" height="4" rx="2" fill="{t["track"]}"/>'
            f'<rect x="{tx}" y="{y + 58}" width="{fill_w}" height="4" rx="2" fill="{t["accent"]}"/>'
        )
        parts.append(
            clipped_text(
                x + 12, y + 84, f'#{entry["rank"]} · 30d: {entry["commits_last_30d"]}',
                10, "400", t["muted"], card_w - 58, f'foot-{entry["rank"]}',
            )
        )
        badge_fill = t["bot"] if entry["is_bot"] else t["badge"]
        badge_text = t["bot_text"] if entry["is_bot"] else t["badge_text"]
        badge_label = "BOT" if entry["is_bot"] else f'#{entry["rank"]}'
        parts.append(
            f'<rect x="{x + card_w - 46}" y="{y + 72}" width="34" height="16" rx="8" '
            f'fill="{badge_fill}"/>'
            f'<text x="{x + card_w - 29}" y="{y + 84}" text-anchor="middle" font-size="9" '
            f'font-weight="600" fill="{badge_text}" '
            f'font-family="ui-sans-serif,system-ui,-apple-system,Segoe UI,Helvetica,Arial,sans-serif">'
            f'{badge_label}</text>'
        )

    parts.append(
        f'<text x="{pad}" y="{height - 15}" font-size="10" fill="{t["muted"]}" '
        f'font-family="ui-sans-serif,system-ui,-apple-system,Segoe UI,Helvetica,Arial,sans-serif">'
        f'Data: api.github.com/repos/{html.escape(REPO)}/contributors + stats/contributors · '
        f'{stats["humans"]} humans, {stats["bots"]} bots · {updated} UTC</text>'
    )
    parts.append("</svg>")
    return "\n".join(parts) + "\n"


def write(path: Path, content: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_text(content, encoding="utf-8", newline="\n")
    tmp.replace(path)


def main() -> None:
    data = collect()
    public = {k: v for k, v in data.items() if k != "contributors"}
    public["contributors"] = [
        {k: v for k, v in c.items() if k != "avatar_data"} for c in data["contributors"]
    ]
    payload = json.dumps(public, ensure_ascii=False, indent=2) + "\n"
    svgs = {name: render_svg(data, name) for name in ("light", "dark")}
    for target in (OUT, SITE_OUT):
        write(target / "contributors.json", payload)
        for name, svg in svgs.items():
            write(target / f"contributors-{name}.svg", svg)
    print(
        f"Generated {len(data['contributors'])} contributors, "
        f"{data['stats']['total_contributions']} contributions, "
        f"{data['stats']['commits_last_30d']} commits in last 30d"
    )


if __name__ == "__main__":
    main()
