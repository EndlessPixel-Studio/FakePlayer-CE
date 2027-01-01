<div align="center">

<img src=".github/assets/logo.png" alt="FakePlayer CE" width="200">

# FakePlayer CE（社区版）

[English](README.md) | 简体中文 | [繁體中文](README_zh_TW.md) | [日本語](README_ja.md)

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

> **FakePlayer CE** 是 [FakePlayer](https://github.com/tanyaofei/minecraft-fakeplayer) 的社区维护分支：受 [Carpet-Mod](https://github.com/gnembon/fabric-carpet) 启发，在服务端生成对服务器完全透明的假人玩家，并用 Gradle 多模块架构做到 **Minecraft `1.20.1` ~ `26.4.1` 单一 Jar 兼容**。

⭐ 如果你喜欢 FakePlayer CE，给它点个 Star 吧！这对项目的成长非常有帮助。

## ⚠️ 社区版声明

- 本仓库是**独立的社区维护分支**，不由原作者发布、维护或背书。

## 文档

所有教程、参考文档与常见问题都维护在项目官网：

- [官网首页](https://fpce.endlesspixel.cn/website/)
- [部署指南](https://fpce.endlesspixel.cn/website/install.html)
- [兼容插件与运行要求](https://fpce.endlesspixel.cn/website/compat.html)
- [配置说明（`config.yml` / `ai-chat.yml` / `script.yml`）](https://fpce.endlesspixel.cn/website/config.html)
- [命令文档](https://fpce.endlesspixel.cn/website/commands.html)
- [占位符变量](https://fpce.endlesspixel.cn/website/placeholder.html)
- [HTTP 管理接口](https://fpce.endlesspixel.cn/website/api.html)
- [Java API](https://fpce.endlesspixel.cn/website/java-api.html)
- [常见问题](https://fpce.endlesspixel.cn/website/fqa.html)

## 下载

- **稳定版**：[GitHub Releases](https://github.com/EndlessPixel-Studio/FakePlayer-CE/releases)（推荐）
- **Hangar**：[hangar.papermc.io/EndlessPixel/FakePlayer-CE](https://hangar.papermc.io/EndlessPixel/FakePlayer-CE)
- **SpigotMC**：[spigotmc.org/resources/fakeplayer-ce.142257](https://www.spigotmc.org/resources/fakeplayer-ce.142257/)
- **最新构建**：[GitHub Actions](https://github.com/EndlessPixel-Studio/FakePlayer-CE/actions) → 任一次成功的运行 → Artifacts → `fakeplayer-dist`
- **MCDReforged（仅单服）**：`fakeplayer-mcdr/` 仅提供源码，`fp-mcdr.buildN` 只是版本标识、不提供预编译下载；请自行运行 `cd fakeplayer-mcdr && zip -r ../fakeplayer_ce.mcdr mcdreforged.plugin.json fakeplayer_ce` 打包，或把整个 `fakeplayer-mcdr/` 目录放进 MCDR 的 `plugins/`。

## Star 趋势

<a href="https://www.star-history.com/?repos=EndlessPixel-Studio%2FFakePlayer-CE&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=EndlessPixel-Studio/FakePlayer-CE&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=EndlessPixel-Studio/FakePlayer-CE&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=EndlessPixel-Studio/FakePlayer-CE&type=date&legend=top-left" />
 </picture>
</a>

## 贡献者

<a href="https://github.com/EndlessPixel-Studio/FakePlayer-CE/graphs/contributors">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors-dark.svg" />
   <source media="(prefers-color-scheme: light)" srcset="https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors-light.svg" />
   <img alt="FakePlayer-CE Contributors" src="https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors-light.svg" />
 </picture>
</a>

[贡献者数据（JSON）](https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors.json) · 由每日 CI 从 GitHub Contributors API 自动生成。
