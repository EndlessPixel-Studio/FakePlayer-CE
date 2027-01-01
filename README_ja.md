<div align="center">

<img src=".github/assets/logo.png" alt="FakePlayer CE" width="200">

# FakePlayer CE（コミュニティ版）

[English](README.md) | [简体中文](README_zh.md) | [繁體中文](README_zh_TW.md) | 日本語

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

> **FakePlayer CE** は [FakePlayer](https://github.com/tanyaofei/minecraft-fakeplayer) のコミュニティ保守フォークです。[Carpet-Mod](https://github.com/gnembon/fabric-carpet) に着想を得て、サーバー側で実プレイヤーと見分けのつかない偽プレイヤーを生成します。Gradle マルチモジュール構成により **Minecraft `1.20.1` ~ `26.4.1` を単一 Jar でサポート**します。

⭐ FakePlayer CE を気に入ったら Star をお願いします。プロジェクトの成長に大きく役立ちます。

## ⚠️ コミュニティ版について

- このリポジトリは**独立したコミュニティ保守フォーク**であり、原作者による公開・保守・承認ではありません。

## ドキュメント

すべてのチュートリアル、リファレンス、FAQ はプロジェクトサイトで管理しています：

- [サイトホーム](https://fpce.endlesspixel.cn/website/)
- [導入ガイド](https://fpce.endlesspixel.cn/website/install.html)
- [互換プラグインと動作要件](https://fpce.endlesspixel.cn/website/compat.html)
- [設定（`config.yml` / `ai-chat.yml` / `script.yml`）](https://fpce.endlesspixel.cn/website/config.html)
- [コマンド一覧](https://fpce.endlesspixel.cn/website/commands.html)
- [PlaceholderAPI プレースホルダー](https://fpce.endlesspixel.cn/website/placeholder.html)
- [HTTP Admin API](https://fpce.endlesspixel.cn/website/api.html)
- [Java API](https://fpce.endlesspixel.cn/website/java-api.html)
- [FAQ](https://fpce.endlesspixel.cn/website/fqa.html)

## ダウンロード

- **安定版**：[GitHub Releases](https://github.com/EndlessPixel-Studio/FakePlayer-CE/releases)（推奨）
- **Hangar**：[hangar.papermc.io/EndlessPixel/FakePlayer-CE](https://hangar.papermc.io/EndlessPixel/FakePlayer-CE)
- **SpigotMC**：[spigotmc.org/resources/fakeplayer-ce.142257](https://www.spigotmc.org/resources/fakeplayer-ce.142257/)
- **最新ビルド**：[GitHub Actions](https://github.com/EndlessPixel-Studio/FakePlayer-CE/actions) → 成功した run → Artifacts → `fakeplayer-dist`
- **MCDReforged（単一サーバーのみ）**：`fakeplayer-mcdr/` はソースのみ提供し、`fp-mcdr.buildN` はバージョン識別子でビルド済みダウンロードはありません。`cd fakeplayer-mcdr && zip -r ../fakeplayer_ce.mcdr mcdreforged.plugin.json fakeplayer_ce` でパッケージ化するか、`fakeplayer-mcdr/` ディレクトリごと MCDR の `plugins/` に配置してください。

## スター履歴

<a href="https://www.star-history.com/?repos=EndlessPixel-Studio%2FFakePlayer-CE&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=EndlessPixel-Studio/FakePlayer-CE&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=EndlessPixel-Studio/FakePlayer-CE&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=EndlessPixel-Studio/FakePlayer-CE&type=date&legend=top-left" />
 </picture>
</a>

## コントリビューター

<a href="https://github.com/EndlessPixel-Studio/FakePlayer-CE/graphs/contributors">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors-dark.svg" />
   <source media="(prefers-color-scheme: light)" srcset="https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors-light.svg" />
   <img alt="FakePlayer-CE Contributors" src="https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors-light.svg" />
 </picture>
</a>

[コントリビューターデータ（JSON）](https://raw.githubusercontent.com/EndlessPixel-Studio/.github/main/assets/fakeplayer-ce/contributors.json) · GitHub Contributors API から毎日 CI で自動生成。
