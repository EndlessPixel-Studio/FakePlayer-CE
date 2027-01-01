# 贡献指南

[English](CONTRIBUTING.md) | 简体中文 | [繁體中文](CONTRIBUTING_zh_TW.md) | [日本語](CONTRIBUTING_ja.md)

感谢愿意花时间贡献。本文说明如何报问题、代码怎么组织，以及本仓库的既有约定——先读一遍能少走不少弯路。

**语言**：issue、PR、commit message 和评审都欢迎使用**中文或英文**，维护者都能处理。涉及多语言的约定（CHANGELOG 双语、多语言文案、四语 README）只需写自己擅长的语言，其余由维护者与社区补齐，具体见下文。

## 报告问题与功能需求

- 在 <https://github.com/EndlessPixel-Studio/FakePlayer-CE/issues> 提 issue，有模板就用模板。
- 写上：插件版本（`fp.buildN`）、服务端与 Minecraft 版本、精确步骤、预期与实际结果、相关日志。
- **安全漏洞不要开 issue**，见 [SECURITY_zh.md](SECURITY_zh.md)。

## 项目结构

```
fakeplayer-api     SPI 契约（NMSBridge、NMSEntity、NMSServerPlayer、Action……）
                   + 无 NMS 依赖的公共逻辑（api.util.Reflections、ConstantPool、AbstractActionTicker）
                   + 对外生命周期事件（api.event）与动作注册表（api.action）
fakeplayer-core    平台层：命令、管理器、配置、HTTP 管理接口、监听器
versions/*         每个 NMS 兼容组一个 Gradle 模块，目录名直接列出它覆盖的全部 Minecraft 版本
fakeplayer-dist    把所有东西打包成单一 fakeplayer-fp.buildN.jar
```

`fakeplayer-api` 同时容纳 core 与所有版本模块共用、且不依赖 NMS 的逻辑：反射适配工具（`api.util.Reflections`）、
共享常量（`api.util.ConstantPool`）与动作调度基类（`api.spi.AbstractActionTicker`）。放在 api 里，新增版本就能直接复用，
而不必依赖另一个版本模块。新的跨平台公共代码请放这里，不要放进某个版本模块。

`fakeplayer-core` 不直接碰 NMS 类。与版本相关的东西一律放进 `versions/fakeplayer-v<covered versions>`，运行时按服务端的 `isSupported()` 选择模块。兼容的 Minecraft 版本共用一个模块，并由 `NMSBridgeImpl.SUPPORTS` 列出它覆盖的全部版本（如 `1.20.2`-`1.20.4`、`1.21.6`-`1.21.8`）；只有 NMS API 差异大到无法在现有模块内兼容时才新建模块。

### 唯一不能动的地方

`fakeplayer-core` 与 `fakeplayer-api` 编译时依赖的 **`paper-api` 钉在 `1.21-R0.1-SNAPSHOT`**。这个钉版就是我们支持的最低 API 面，**不要升级**——升了构建会挂，插件也无法再跑在 1.20.x 上。高版本的 API 差异在版本模块里处理。

## 构建与验证

- 需要 **JDK 25**（版本模块面向 Paper 26.x 的 class 文件）。
- `./gradlew build` 会编译全部模块，产物在 `fakeplayer-dist/build/libs/fakeplayer-fp.buildN.jar`。首次构建要下载 Paper dev bundle，需要联网。
- 单元测试在 `fakeplayer-api/src/test` 与 `fakeplayer-core/src/test`（JUnit 6 + Mockito），用 `./gradlew test` 运行。CI（`.github/workflows/ci.yml`）会在每次 push 和 PR 跑测试、全模块编译与格式检查；真服手动测试仍然有价值。
- 本地 `test-server/` 目录（已 git 忽略）适合手测：把构建好的 jar 和 CommandAPI 丢进 `plugins/`。

## 约定

### 代码风格

- 统一使用 **google-java-format**（2 空格缩进、100 列），CI 里由 `spotlessCheck` 强制。
  `.github/workflows/format.yml` 对每次 push（任意分支）和每个 PR 生效：push 到仓库分支时自动格式化并把结果以 `github-actions[bot]` 名义提交回该分支；PR 只校验，格式不对直接失败。
- 提交前跑一次 `./gradlew spotlessApply`，可以少一个 bot 提交。

### 提交

- 英文前缀 + 中文或英文描述：`feat:`、`fix:`、`docs:`、`refactor:`、`ci:`、`chore:`（推荐英文，方便海外贡献者阅读历史）。
- 一个提交做一件事。拆提交时，CHANGELOG 条目也要跟着拆。
- 在 body 里引用 issue 或上游提交，例如 `借鉴 xiplugin/FakePlayerPlus@7546fea1`。

### PR

- `master` 受 `CI running` 仓库规则集保护：`Check` 与 `Build` 必须通过、合并前需与最新 `master` 保持同步，并禁止强推和删除分支。
- 所有改动请走分支 + PR，让 CI 先验证完整构建；PR 期间若 `master` 有新提交，合并前先同步 PR 分支。

### CHANGELOG

- 中英双语，条目数量与顺序必须一致；只写英文的贡献者只需添加英文条目，中文由维护者按原位置补译。
- 只写服主能感知的变化（功能、修复、破坏性变更、配置或权限变更）。构建脚本、CI、重构、死代码清理、仓库文件都不写。
- 一条一两句话；实现细节放在 Release notes 里。
- issue / PR 引用一律写完整 URL，不要裸写 `#123`。
- 未发布的版本写 `## fp.buildN - (Not published | 未发布)`，发布时把标题改成日期。

### 配置

- 改动 `fakeplayer-core/src/main/resources/config.yml` 的键或默认值时**必须把顶部 `version:` +1**，并在 CHANGELOG 提一句；仅修正注释措辞不需要。
- 新增用户可见文案要补全全部内置 `message/*.properties`（`message.properties`、`message_zh.properties`、`message_zh_TW.properties`、`message_zh_HK.properties`、`message_ja.properties`、`message_pt_BR.properties`、`message_ru.properties`、`message_pl.properties`、`message_es.properties`、`message_tr.properties`、`message_fr.properties`、`message_de.properties`），直接写 UTF-8 原文（不要 `\uXXXX` 转义，保证在 GitHub 上可直接阅读）；语言代码 `zh_cn` 是 `zh` 的别名，没有独立文件。不需要自己翻译所有语言：在 `message.properties` 写英文原文，不会某种语言时把该 key 的英文原文临时填进去即可，`verifyMessageKeys` 只校验 key 集合一致与 UTF-8 无 `\uXXXX`，翻译由维护者与社区后续补齐。`./gradlew check` 会通过 `verifyMessageKeys` 检查所有语言文件的 key 集合一致，并拒绝 `\uXXXX` 转义。消息按 MessageFormat 解析：占位符用 `{0}`（不要 `%s`），字面单引号写 `''`。

### 文档

- `README.md`、`README_zh.md`、`README_zh_TW.md`、`README_ja.md` 结构保持一致，只保留项目简介、下载链接和官网文档入口；只需更新自己擅长的语言并保持章节结构对齐，其余语言由维护者与社区同步。不要再写教程或命令 / 配置 / API / FAQ 正文，改动请同步到 `website/`。文档链接统一写 `https://fpce.endlesspixel.cn/website/...`，不要写本地 `website/*.html` 路径。
- `docs/BUILD*.md` 同理。
- 官网文档在 `website/`，运行时改动必须同步：HTTP 管理 API → `website/api.html` 与 `website/api/*.html`；`config.yml` / `ai-chat.yml` / `script.yml` 配置项 → `website/config.html`（`assets/js/config.js`）；命令与权限 → `website/commands.html`（`assets/js/commands-data.js`）；PlaceholderAPI → `website/placeholder.html`（`assets/js/placeholder-data.js`）；Java API 与插件兼容 → `website/java-api.html`、`website/compat.html`。影响用户的改动还要同步 FAQ 或首页特性说明。
- 官网示例代码必须可直接复制：JSON 要合法，查询参数路由要同步，公共脚本里不要写死某一页的相对路径。
- 推 `README.md` 到 `master` 会自动同步 Hangar 项目主页，内容要保持准确。

### 权限

op 与控制台可以按名字操作**任意**假人；普通玩家只能操作自己召唤的。任何按名字解析假人的新代码都必须遵循这条（`sender.isOp() ? manager.get(name) : manager.get(sender, name)`）。

### 代码风格

- 只注释不显然的部分——用一两行说明「为什么这样做」。新注释推荐英文（已有中文注释无需翻译）。罗列用法的类头 javadoc、给每个字段挂注释，都会被要求删掉。
- 优先使用已有工具（`Schedulers`、`Reflections`、`ActionManager`）；实体操作必须在实体所属线程执行（Folia）。
- 面向用户的文本走翻译键，不要硬编码字符串。

## 翻译

补充或改进译文是很合适的第一个贡献。内置语言代码为 `en`、`zh` / `zh_cn`、`zh_tw`、`zh_hk`、`ja`、`pt_br`、`ru`、`pl`、`es`、`tr`、`fr`、`de`（`zh_cn` 是 `zh` 的别名），文件在 `fakeplayer-core/src/main/resources/message/`。若要新增语言：加文件、在 `MessageResources` 注册、更新 `config.yml` 的 `i18n.locale` 注释和网站配置列表。

## 行为准则

参与本项目即视为同意遵守 [CODE_OF_CONDUCT_zh.md](CODE_OF_CONDUCT_zh.md)。
