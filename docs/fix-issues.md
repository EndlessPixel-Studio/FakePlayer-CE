# FakePlayer-CE 修复的 Issues / 合并的 PRs / commits 记录（其他仓库与本仓库）

## 本仓库（EndlessPixel-Studio/FakePlayer-CE）

- [Issue #198](https://github.com/EndlessPixel-Studio/FakePlayer-CE/issues/198) 性能热点跟踪 — OPEN，部分项已完成（见 issue 勾选状态）
- [Issue #200](https://github.com/EndlessPixel-Studio/FakePlayer-CE/issues/200) 假人生命周期事件 API — CLOSED，build25 已实现
- [Issue #201](https://github.com/EndlessPixel-Studio/FakePlayer-CE/issues/201) 可扩展 ActionRegistry — CLOSED，build25 已实现
- [PR #202](https://github.com/EndlessPixel-Studio/FakePlayer-CE/pull/202) Folia 生成/传送线程修复 — MERGED，build25
- [PR #203](https://github.com/EndlessPixel-Studio/FakePlayer-CE/pull/203) `/fp update downloads` / `changelog` — MERGED，build25
- [PR #204](https://github.com/EndlessPixel-Studio/FakePlayer-CE/pull/204) i18n 语言代码/资源名修复 — MERGED，build25
- [PR #205](https://github.com/EndlessPixel-Studio/FakePlayer-CE/pull/205) LookUtils 朝向修复 — MERGED，build25
- [PR #206](https://github.com/EndlessPixel-Studio/FakePlayer-CE/pull/206) SNBT compound 校验 — MERGED，build25
- [PR #207](https://github.com/EndlessPixel-Studio/FakePlayer-CE/pull/207) 帮助描述不再当成用法 — MERGED，build25
- [PR #208](https://github.com/EndlessPixel-Studio/FakePlayer-CE/pull/208) 自动打标幂等 — MERGED，仅 CI


## 排查结论 / Investigation notes

- [tanyaofei/minecraft-fakeplayer Issue #173](https://github.com/tanyaofei/minecraft-fakeplayer/issues/173) — "假人不受摔落伤害"并非代码缺陷: `default-features.invulnerable` 默认 `true`, `Player#setInvulnerable(true)` 会让原版 `Entity#isInvulnerableTo()` 拦截包括摔落在内的一切伤害。执行 `/fp config set invulnerable false` 后假人即会正常受到摔落伤害。已在 `config.yml` 该选项补充中英文注释说明。
- 官网静态站点 XSS 加固（[commit c3a3a75d](https://github.com/EndlessPixel-Studio/FakePlayer-CE/commit/c3a3a75dbde70d90bb2b10b248d9ed8b7664571e)、[commit e3636227](https://github.com/EndlessPixel-Studio/FakePlayer-CE/commit/e363622749aedf9d6c5aa4f78f4325df6f1f9820)）：`nav.js` 的导航与页脚由字符串拼接 `innerHTML` 改为 DOM API + `safeHref` 协议白名单；`api-nav.js` 的侧栏、TOC、元信息与分页全部改为 DOM API；`api.js`、`commands.js`、`placeholder.js`、`config.js`、`highlight.js` 的 `escapeHtml` 补齐单引号转义，`api.js` 分组 id/href 补转义，消除动态插值经 HTML 解析的路径。

## EndlessPixel/FakePlayer-CE (前任fork, 现在已合并到本仓库)
- [EndlessPixel/FakePlayer-CE Issue #3](https://github.com/EndlessPixel/FakePlayer-CE/issues/3)
- [EndlessPixel/FakePlayer-CE Issue #4](https://github.com/EndlessPixel/FakePlayer-CE/issues/4)
- [EndlessPixel/FakePlayer-CE Issue #5](https://github.com/EndlessPixel/FakePlayer-CE/issues/5)
- [EndlessPixel/FakePlayer-CE Issue #6](https://github.com/EndlessPixel/FakePlayer-CE/issues/6)
- [EndlessPixel/FakePlayer-CE PR #7](https://github.com/EndlessPixel/FakePlayer-CE/pull/7)
- [EndlessPixel/FakePlayer-CE PR #8](https://github.com/EndlessPixel/FakePlayer-CE/pull/8)
- [EndlessPixel/FakePlayer-CE PR #10](https://github.com/EndlessPixel/FakePlayer-CE/pull/10)

## tanyaofei/minecraft-fakeplayer (上游项目)
- [tanyaofei/minecraft-fakeplayer Issue #64](https://github.com/tanyaofei/minecraft-fakeplayer/issues/64)
- [tanyaofei/minecraft-fakeplayer Issue #104](https://github.com/tanyaofei/minecraft-fakeplayer/issues/104)
- [tanyaofei/minecraft-fakeplayer Issue #123](https://github.com/tanyaofei/minecraft-fakeplayer/issues/123)
- [tanyaofei/minecraft-fakeplayer Issue #122](https://github.com/tanyaofei/minecraft-fakeplayer/issues/122)
- [tanyaofei/minecraft-fakeplayer Issue #128](https://github.com/tanyaofei/minecraft-fakeplayer/issues/128)
- [tanyaofei/minecraft-fakeplayer Issue #129](https://github.com/tanyaofei/minecraft-fakeplayer/issues/129)
- [tanyaofei/minecraft-fakeplayer Issue #135](https://github.com/tanyaofei/minecraft-fakeplayer/issues/135)
- [tanyaofei/minecraft-fakeplayer Issue #137](https://github.com/tanyaofei/minecraft-fakeplayer/issues/137)
- [tanyaofei/minecraft-fakeplayer Issue #138](https://github.com/tanyaofei/minecraft-fakeplayer/issues/138)
- [tanyaofei/minecraft-fakeplayer Issue #139](https://github.com/tanyaofei/minecraft-fakeplayer/issues/139) — build24 已实现只读 Java API
- [tanyaofei/minecraft-fakeplayer Issue #150](https://github.com/tanyaofei/minecraft-fakeplayer/issues/150)
- [tanyaofei/minecraft-fakeplayer Issue #162](https://github.com/tanyaofei/minecraft-fakeplayer/issues/162)
- [tanyaofei/minecraft-fakeplayer Issue #169](https://github.com/tanyaofei/minecraft-fakeplayer/issues/169)
- [tanyaofei/minecraft-fakeplayer Issue #172](https://github.com/tanyaofei/minecraft-fakeplayer/issues/172)
- [tanyaofei/minecraft-fakeplayer Issue #177](https://github.com/tanyaofei/minecraft-fakeplayer/issues/177)
- [tanyaofei/minecraft-fakeplayer Issue #178](https://github.com/tanyaofei/minecraft-fakeplayer/issues/178)
- [tanyaofei/minecraft-fakeplayer Issue #181](https://github.com/tanyaofei/minecraft-fakeplayer/issues/181)
- [tanyaofei/minecraft-fakeplayer Issue #185](https://github.com/tanyaofei/minecraft-fakeplayer/issues/185)
- [tanyaofei/minecraft-fakeplayer Issue #186](https://github.com/tanyaofei/minecraft-fakeplayer/issues/186)
- [tanyaofei/minecraft-fakeplayer Issue #187](https://github.com/tanyaofei/minecraft-fakeplayer/issues/187)
- [tanyaofei/minecraft-fakeplayer Issue #189](https://github.com/tanyaofei/minecraft-fakeplayer/issues/189)
- [tanyaofei/minecraft-fakeplayer Issue #192](https://github.com/tanyaofei/minecraft-fakeplayer/issues/192) — build24 已实现 `/fp spawn` 带 SNBT
- [tanyaofei/minecraft-fakeplayer PR #190](https://github.com/tanyaofei/minecraft-fakeplayer/pull/190)
- [tanyaofei/minecraft-fakeplayer Issue #193](https://github.com/tanyaofei/minecraft-fakeplayer/issues/193)
- [tanyaofei/minecraft-fakeplayer Issue #195](https://github.com/tanyaofei/minecraft-fakeplayer/issues/195)
- [tanyaofei/minecraft-fakeplayer PR #196](https://github.com/tanyaofei/minecraft-fakeplayer/pull/196)
- [tanyaofei/minecraft-fakeplayer Issue #197](https://github.com/tanyaofei/minecraft-fakeplayer/issues/197)
- [tanyaofei/minecraft-fakeplayer Issue #198](https://github.com/tanyaofei/minecraft-fakeplayer/issues/198)
- [tanyaofei/minecraft-fakeplayer Issue #199](https://github.com/tanyaofei/minecraft-fakeplayer/issues/199)
- [tanyaofei/minecraft-fakeplayer Issue #202](https://github.com/tanyaofei/minecraft-fakeplayer/issues/202)
- [tanyaofei/minecraft-fakeplayer Issue #203](https://github.com/tanyaofei/minecraft-fakeplayer/issues/203)
- [tanyaofei/minecraft-fakeplayer Issue #144](https://github.com/tanyaofei/minecraft-fakeplayer/issues/144)

## xiplugin/FakePlayer
- [xiplugin/FakePlayer commit 9d21b2c](https://github.com/xiplugin/FakePlayer/commit/9d21b2c8f410729c5d2e30ff71d3bf972c34dcbe)
- [xiplugin/FakePlayer commit 7162822](https://github.com/xiplugin/FakePlayer/commit/716282294dfbdd097ec831c75482ea1a6e5e9fc2)
- [xiplugin/FakePlayer commit 66f2af6](https://github.com/xiplugin/FakePlayer/commit/66f2af68cf176e731cb56fe15804f6482cbbab3e)
- [xiplugin/FakePlayer commit d8ae21e](https://github.com/xiplugin/FakePlayer/commit/d8ae21e66618d9164df57e54bdcb068dca88f785)
- [xiplugin/FakePlayer commit d6041da](https://github.com/xiplugin/FakePlayer/commit/d6041da6b983be844dbb51952bcb7834217bda79)
- [xiplugin/FakePlayer commit fbf03ce](https://github.com/xiplugin/FakePlayer/commit/fbf03cec8ab16574b6ec055f3db7aa4b7f70a80c)
- [xiplugin/FakePlayer commit 1f2d4fb](https://github.com/xiplugin/FakePlayer/commit/1f2d4fbc7aa30abe8aa48ea4e5df27a72d39d11d)
- [xiplugin/FakePlayer commit 04f1dc3](https://github.com/xiplugin/FakePlayer/commit/04f1dc35f5559c41562274475f417871655b6a29)

## xiplugin/FakePlayerPlus
- [xiplugin/FakePlayerPlus PR #39](https://github.com/xiplugin/FakePlayerPlus/pull/39)
- [xiplugin/FakePlayerPlus commit 021bb3d2](https://github.com/xiplugin/FakePlayerPlus/commit/021bb3d2dd056d8ec61a4a0289fd6454f9b2c8ab)
- [xiplugin/FakePlayerPlus commit b972a97a](https://github.com/xiplugin/FakePlayerPlus/commit/b972a97ac231fba484dc0e3db5751307d7525375)
- [xiplugin/FakePlayerPlus FakePlayerLimiter.kt](https://github.com/xiplugin/FakePlayerPlus/blob/main/plugin/src/main/kotlin/com/coderxi/plugin/fakeplayer/component/FakePlayerLimiter.kt)

## boxendo/minecraft-fakeplayer
- [boxendo/minecraft-fakeplayer commit c436b5cf](https://github.com/boxendo/minecraft-fakeplayer/commit/c436b5cf)
- [boxendo/minecraft-fakeplayer commit eb443564](https://github.com/boxendo/minecraft-fakeplayer/commit/eb443564)

## NotCbop/FakePlayer-CE
- [NotCbop/FakePlayer-CE commit 6aaf5709](https://github.com/NotCbop/FakePlayer-CE/commit/6aaf5709bbdcc5767db380fe989c4511da515020)

## CraftAmethyst/fakeplayer-QM
- [CraftAmethyst/fakeplayer-QM PR #1](https://github.com/CraftAmethyst/fakeplayer-QM/pull/1)
- [CraftAmethyst/fakeplayer-QM commit b9a498c3](https://github.com/CraftAmethyst/fakeplayer-QM/commit/b9a498c3)

## shulng/ReCatSeedLogin
- [shulng/ReCatSeedLogin Issue #6](https://github.com/shulng/ReCatSeedLogin/issues/6)

## CatSeed/CatSeedLogin
- [CatSeed/CatSeedLogin Issue #39](https://github.com/CatSeed/CatSeedLogin/issues/39)

## yigemingzii/minecraft-fakeplayer-next
- [yigemingzii/minecraft-fakeplayer-next PR #6](https://github.com/yigemingzii/minecraft-fakeplayer-next/pull/6) — 假人背包控制 GUI，移植时按 CE 命令/权限/消息规范改造
- [yigemingzii/minecraft-fakeplayer-next PR #8](https://github.com/yigemingzii/minecraft-fakeplayer-next/pull/8) — PacketEvents 创建期踢出兼容，反射逻辑保留，26.x Channel 暴露按 CE 版本模块实现

## gaucho-matrero/altoclef
- [gaucho-matrero/altoclef](https://github.com/gaucho-matrero/altoclef) (MIT) — 寻路优化参考其进度检测（MovementProgressChecker）、失败放弃与缓存思想，按纯服务端方式重写于 GotoAction/WalkUtils；未使用其 Baritone 客户端依赖

## cabaletta/baritone
- [cabaletta/baritone](https://github.com/cabaletta/baritone) (LGPL-3.0) — 仅学习 A* 启发式思想（octile 水平距离、非对称 Y 代价、超时返回退化路径），在 WalkUtils 中以独立实现重写；未复制任何源码，未使用其客户端/Baritone API
