# AGENTS.md

本文件给在本仓库工作的 AI agent / 贡献者提供快速指引。详细规则以[`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) 为准；

## 1. 仓库定位

FakePlayer CE 是 `tanyaofei/minecraft-fakeplayer` 的社区分支：服务端假人插件，单 jar 覆盖
Minecraft **1.20.1 ~ 26.4.1**（JDK 25）。上游 issue 引用一律写绝对 URL，不要裸写 `#123`。

```
fakeplayer-api     SPI / 公共层：事件、ActionRegistry、反射工具、AbstractActionTicker（不依赖 NMS）
fakeplayer-core    平台层：命令、管理器、配置、HTTP Admin API、监听器（不直接依赖 NMS）
versions/*         每个 NMS 兼容组一个 Gradle 模块，目录名直接列出覆盖的 MC 版本（如 fakeplayer-v1_20_2-v1_20_3-v1_20_4），NMS 代码只放这里
fakeplayer-dist    打包成 fakeplayer-fp.buildN.jar
fakeplayer-mcdr/   MCDReforged 单服配套插件（Python），版本 fp-mcdr.buildN 仅作标识、不提供直接下载，用户自行打包
website/           静态站点（首页 / 安装指南 / FAQ / 配置讲解 / API 文档）
docs/              四语 BUILD / CONTRIBUTING / CODE_OF_CONDUCT / SECURITY / fix-issues
```

## 2. 开发前必读

按改动范围阅读：

- 通用贡献规则：`docs/CONTRIBUTING.md`
- 构建说明：`docs/BUILD.md`（四语同构）
- 变更记录：`CHANGELOG.md`（中英双语、按 `fp.buildN` 分段）
- 配置模板：`fakeplayer-core/src/main/resources/config.yml`
- 站点约定：本文第 6 节

不要重构大文件来“顺手清理”；优先在现有结构上做最小改动。

## 3. 构建与验证

- 要求 **JDK 25**；`paper-api` 钉在 `1.21-R0.1-SNAPSHOT`，**禁止升级到 26.x**，新版本差异由 `versions/fakeplayer-v*` 处理。
- 标准命令：`./gradlew build`、`./gradlew test`、`./gradlew spotlessApply`。
- CI（`.github/workflows/ci.yml`）才是权威验证；本地旧 wrapper 可能出现 PKIX / Gradle 版本问题，
  遇到时不要硬改构建脚本，优先用 GitHub Actions 验证（如 `gh run watch <id> --exit-status --interval 10`）。
- 本地手动编译时 classpath 需包含 `~/.gradle/caches/modules-2/files-2.1` 的全部 jar 与
  `fakeplayer-core/libs/*.jar`；Lombok 走 `-proc:full -processorpath lombok-*.jar`；Java 25 测试加
  `-Dnet.bytebuddy.experimental=true`。
- 静态站点改动：用 `python3 -m http.server` 起本地预览，检查 HTML 解析、内联 JS `node --check`、
  所有本地链接存在，再开预览确认。

## 4. 硬性约束（改代码前逐条确认）

### 平台 / NMS

- `fakeplayer-core` 与 `fakeplayer-api` **不得直接引用 NMS 类**；版本相关逻辑放 `versions/fakeplayer-vX`。
- 实体相关操作必须在实体自己的线程上执行（Folia 兼容）；调度优先用现有 `Schedulers` / `Platforms` 抽象。
- 发包统一经 `FakeServerGamePacketListenerImpl#send` → `PacketSendGuard`；兼容版本合并进已有版本模块（更新 NMSBridgeImpl.SUPPORTS，并让目录名列出全部覆盖版本）；确需新模块则照现有模式补齐，并同步 settings.gradle.kts、fakeplayer-dist 与 SPI 服务文件。
- `api.util.Reflections.getHandle/getServer` 与 `Schedulers.asyncLater` 等公共入口被外部/版本模块使用，
  删除前必须全仓确认引用。

### 权限 / 名称解析

- OP 与控制台可操作任意假人；普通玩家只能操作自己生成的假人。
  新增按名字找假人的代码路径必须遵循 `sender.isOp() ? manager.get(name) : manager.get(sender, name)`。
- 大小写不敏感；带 `name` 参数的命令由 `AllTargetExpansion` 统一支持 `-a`，但 `select/spawn/spawnuuid/rename` 除外，
  新增命令还要补 TAB 补全的 `-a`。
- 新增命令需同步 `CommandRegistry`、Permission、`plugin.yml`、5 份 `message*.properties` 与 `website/commands.html`；README 只保留官网入口。
  带可选参数的命令不能再挂子命令（会抛 `OptionalArgumentException`）。

### 配置 / 事件 / 消息

- `config.yml` 顶层 `version:` 由 `PluginConfig.isConfigFileOutOfDate()` 使用：**新增或修改配置项必须 +1**，
  CHANGELOG 顺带提一句。`/fp update config` 是文本插入补键，不能重新序列化整个文件。
- 新增 `Feature` 要同步 `config.yml` 默认值、`version:` +1、全部消息文件与 `website/config.html`；README 只保留官网入口。
- 新增用户可见文案必须进全部 `message*.properties`（直接写 UTF-8 原文，不要 `\uXXXX` 转义），
  `./gradlew check` 的 `verifyMessageKeys` 会校验 key 集合一致、拒绝 `\uXXXX` 转义，并检查
  MessageFormat 书写（占位符用 `{0}`，字面单引号写 `''`）。
- 事件 API 在 `api/event/*Event`，core 的触发点分别在 `spawnAsync`、`FakeplayerLifecycleListener`、
  `AbstractInvseeManager.rightClickToInvsee`；`Preparing` 可取消。

### 注释 / 文案

- 注释只写“为什么”，不写“用法”：不要类头用法罗列、`<p>` 多段、每个字段挂 `/** */`。
- 用户可见文本走翻译键，禁止硬编码。
- Markdown 里引用 issue / commit 一律完整 URL。

## 5. CHANGELOG 与版本号

- `CHANGELOG.md` 混合换行（旧段有 CRLF）：修改时用 Python `open(newline='')`，锚点要带
  `## fp.buildN` 段名，`assert count == 1`，避免误改。
- 只记录服务器管理员能感知的变化（功能、修复、破坏性变更、配置/权限变化）；构建脚本、CI、
  重构、死代码清理不写。
- 每条 ≤2 句、≤300 字符，以加粗短语开头；中英条目数一致。
- 发布后立即预置下一版本：`build.gradle.kts` 的 `allprojects.version` + CHANGELOG 顶部占位段
  `## fp.buildN - (Not published | 未发布)`。判断是否已发布查 tag / `gh release list`。
- `fakeplayer-mcdr/` 的版本由 `fakeplayer-mcdr/mcdreforged.plugin.json` 单独维护，格式 `fp-mcdr.buildN`，
  仅作版本标识、不提供预编译下载或独立 Release，用户需自行打包；与主插件 `fp.buildN` 发布错开。
  检查走 `.github/workflows/mcdr.yml`（Python 语法检查、单元测试、元数据校验）。

## 6. 静态站点（`website/`）

- 页面：`index.html` 首页、`install.html` 部署指南、`fqa.html` 多语言 FAQ、`config.html` 配置讲解、
  `commands.html` 命令文档、`placeholder.html` PlaceholderAPI 占位符、`api.html` HTTP API 文档、`java-api.html` Java API、`compat.html` 兼容插件。
- 各页面互链；Logo / favicon 走 `website/assets/logo.png`（**不要引用隐藏目录 `.github/assets`，GitHub Pages 不提供**）；
  页脚文档链接加 `../`。
- CSS/JS 拆在 `website/assets/css/*.css` 与 `website/assets/js/*.js`；共享 reset / 变量 / 导航 / 页脚在
  `common.css`，导航由 `nav.js` 按 `body[data-page]` 注入 `#site-nav`。
- `api.html` 是 UAPI 模板风格：**每个接口一个详情页**，但用单页多视图实现（`?port=<slug>`），
  支持浏览器前进后退；左侧分组导航（GET 徽章 + 中文接口名）→ 端点头部 → URL 栏 + 试一试 →
  参数表 → 200/400 响应块 → cURL/Python/Go/JavaScript 快速上手。端点数据在 `assets/js/api.js`。
- `config.html` 直接渲染当前配置文件的全部叶子键，点击键名展开说明；顶部可切 `config.yml` / `ai-chat.yml` / `script.yml`。
- `placeholder.html` 逐项说明 `fakeplayer_` 占位符的作用与上下文，支持 `?p=<slug>` 直达；数据在 `assets/js/placeholder-data.js`。
- README 的文档入口统一写 `https://fpce.endlesspixel.cn/website/...`，不写仓库内 `website/*.html` 相对路径。
- 部署在 `.github/workflows/pages.yml`：push master 或手动触发；产物把 `website/` 放到 `dist/website/`，
  复制 README/CHANGELOG/docs 到 `dist`，根 `index.html` 重定向到 `website/`；CNAME 为
  `fpce.endlesspixel.cn`。

## 7. Git / 提交

- commit message：英文前缀 + 英文或中文描述（`feat:` / `fix:` / `docs:` / `chore:` / `ci:`），推荐英文；issue / PR 与评审两种语言均可。
- 修复引用 issue 放 commit body，用绝对 URL。
- `master` 受 `CI running` 规则集保护：需 `Check` / `Build` 通过且推送或合并前与最新 `master` 同步，禁止强推与删除。小改动（文档、单个配置项、单文件修复、版本号）可直接进 `master`；跨多模块的大功能走分支 + PR，让 CI 先验证。
- 不要改写已推送的历史或 force push。
