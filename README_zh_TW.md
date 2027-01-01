<div align="center">

<img src=".github/assets/logo.png" alt="FakePlayer CE" width="200">

# FakePlayer CE（社群版）

[English](README.md) | [簡體中文](README_zh.md) | 繁體中文 | [日本語](README_ja.md)

[![CI](https://github.com/EndlessPixel-Studio/FakePlayer-CE/actions/workflows/ci.yml/badge.svg)](https://github.com/EndlessPixel-Studio/FakePlayer-CE/actions/workflows/ci.yml)
[![License](https://img.shields.io/github/license/EndlessPixel-Studio/FakePlayer-CE)](LICENSE)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1%20~%2026.4.1-5fbb47)](https://github.com/EndlessPixel-Studio/FakePlayer-CE)
[![Hangar](https://img.shields.io/badge/Hangar-FakePlayer--CE-1f7ae0)](https://hangar.papermc.io/EndlessPixel/FakePlayer-CE)
[![SpigotMC](https://img.shields.io/badge/SpigotMC-FakePlayer--CE-f26b32)](https://www.spigotmc.org/resources/fakeplayer-ce.142257/)
[![Website](https://img.shields.io/badge/Website-fpce.endlesspixel.cn-1f7ae0)](https://fpce.endlesspixel.cn)
[![Built with JDK 25](https://img.shields.io/badge/Built%20with-JDK%2025-ED8B00?logo=openjdk&logoColor=white)](https://www.java.com)
[![Platforms](https://img.shields.io/badge/Platforms-Paper%20%7C%20Spigot%20%7C%20Purpur-2d2d2d)](https://github.com/EndlessPixel-Studio/FakePlayer-CE)

</div>

---

> **FakePlayer CE** 是 [FakePlayer](https://github.com/tanyaofei/minecraft-fakeplayer) 的社群維護分支：受 [Carpet-Mod](https://github.com/gnembon/fabric-carpet) 啟發，在服務端產生對伺服器完全透明的假人玩家，並以 Gradle 多模組架構做到 **Minecraft `1.20.1` ~ `26.4.1` 單一 Jar 相容**。

⭐ 如果你喜歡 FakePlayer CE，請給它一顆 Star，這對專案成長非常有幫助。

## ⚠️ 社群版聲明

- 本儲存庫是**獨立的社群維護分支**，不由原作者發布、維護或背書。

## 文件

所有教學、參考文件與常見問題都維護在專案官網：

- [官網首頁](https://fpce.endlesspixel.cn/website/)
- [部署指南](https://fpce.endlesspixel.cn/website/install.html)
- [相容外掛與執行需求](https://fpce.endlesspixel.cn/website/compat.html)
- [設定說明（`config.yml` / `ai-chat.yml` / `script.yml`）](https://fpce.endlesspixel.cn/website/config.html)
- [指令文件](https://fpce.endlesspixel.cn/website/commands.html)
- [PlaceholderAPI 佔位符](https://fpce.endlesspixel.cn/website/placeholder.html)
- [HTTP 管理介面](https://fpce.endlesspixel.cn/website/api.html)
- [Java API](https://fpce.endlesspixel.cn/website/java-api.html)
- [常見問題](https://fpce.endlesspixel.cn/website/fqa.html)

## 下載

- **穩定版**：[GitHub Releases](https://github.com/EndlessPixel-Studio/FakePlayer-CE/releases)（推薦）
- **Hangar**：[hangar.papermc.io/EndlessPixel/FakePlayer-CE](https://hangar.papermc.io/EndlessPixel/FakePlayer-CE)
- **SpigotMC**：[spigotmc.org/resources/fakeplayer-ce.142257](https://www.spigotmc.org/resources/fakeplayer-ce.142257/)
- **最新組建**：[GitHub Actions](https://github.com/EndlessPixel-Studio/FakePlayer-CE/actions) → 任一次成功的執行 → Artifacts → `fakeplayer-dist`
- **MCDReforged（僅單服）**：`fakeplayer-mcdr/` 僅提供原始碼，`fp-mcdr.buildN` 只是版本識別、不提供預編譯下載；請自行執行 `cd fakeplayer-mcdr && zip -r ../fakeplayer_ce.mcdr mcdreforged.plugin.json fakeplayer_ce` 打包，或將整個 `fakeplayer-mcdr/` 目錄放進 MCDR 的 `plugins/`。

## Star 趨勢

<a href="https://www.star-history.com/?repos=EndlessPixel-Studio%2FFakePlayer-CE&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=EndlessPixel-Studio/FakePlayer-CE&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=EndlessPixel-Studio/FakePlayer-CE&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=EndlessPixel-Studio/FakePlayer-CE&type=date&legend=top-left" />
 </picture>
</a>

## 貢獻者

<a href="https://github.com/EndlessPixel-Studio/FakePlayer-CE/graphs/contributors">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors-dark.svg" />
   <source media="(prefers-color-scheme: light)" srcset="https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors-light.svg" />
   <img alt="FakePlayer-CE Contributors" src="https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors-light.svg" />
 </picture>
</a>

[貢獻者資料（JSON）](https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors.json) · 由每日 CI 從 GitHub Contributors API 自動產生。
