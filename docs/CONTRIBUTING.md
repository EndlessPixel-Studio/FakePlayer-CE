# Contributing to FakePlayer CE

English | [简体中文](CONTRIBUTING_zh.md) | [繁體中文](CONTRIBUTING_zh_TW.md) | [日本語](CONTRIBUTING_ja.md)

Thanks for taking the time to contribute. This document covers how to report problems, how the
codebase is organised, and the conventions this repository follows — reading it first will save
you a round of review comments.

**Language:** Issues, pull requests, commit messages and reviews are welcome in **English or
Chinese** — maintainers handle both. Where a convention involves multiple languages (bilingual
CHANGELOG, bundled locale files, four-language READMEs), write the language you know and leave
the rest to maintainers and the community; the details are noted below.

## Reporting bugs and requesting features

- Open an issue at <https://github.com/EndlessPixel-Studio/FakePlayer-CE/issues>. If a template
  exists, use it.
- Include the plugin build (`fp.buildN`), server software and Minecraft version, exact steps,
  expected vs. actual behaviour, and the relevant log lines.
- For **security problems, do not open an issue** — see [SECURITY.md](SECURITY.md).

## Project layout

```
fakeplayer-api     SPI contracts (NMSBridge, NMSEntity, NMSServerPlayer, Action…)
                   + NMS-free shared logic (api.util.Reflections, ConstantPool, AbstractActionTicker)
                   + public lifecycle events (api.event) and action registry (api.action)
fakeplayer-core    platform layer: commands, managers, config, HTTP admin API, listeners
versions/*         one Gradle module per NMS compatibility group; the directory name lists every supported Minecraft version
fakeplayer-dist    packages everything into a single fakeplayer-fp.buildN.jar
```

`fakeplayer-api` also hosts logic that is shared across core and every version module but has no NMS dependency:
the reflection helpers (`api.util.Reflections`), shared constants (`api.util.ConstantPool`) and the action
scheduler base (`api.spi.AbstractActionTicker`). Keeping these in api lets a new version reuse them without
depending on another version module. Add new cross-platform helpers here, not to a version module.

`fakeplayer-core` never touches NMS classes directly. Anything version-specific belongs in
`versions/fakeplayer-v<covered versions>`; the runtime picks the module whose `isSupported()` matches the server.
Compatible Minecraft versions share one module, and each module lists all versions it covers in
`NMSBridgeImpl.SUPPORTS` (for example `1.20.2`-`1.20.4` or `1.21.6`-`1.21.8`); only create a new
module when the NMS API differs enough that compatibility handling inside an existing one is not viable.

### The one thing you must not change

`fakeplayer-core` and `fakeplayer-api` compile against **`paper-api` pinned at
`1.21-R0.1-SNAPSHOT`**. That pin is the minimum API surface we support. Do not bump it to a newer
version — the build will break and the plugin would stop working on 1.20.x. Newer API differences
are handled inside the version modules.

## Building and testing

- **JDK 25** is required (the version modules target Paper 26.x class files).
- `./gradlew build` compiles every module and produces `fakeplayer-dist/build/libs/fakeplayer-fp.buildN.jar`.
  The first build downloads Paper dev bundles, so it needs network access.
- Unit tests live in `fakeplayer-api/src/test` and `fakeplayer-core/src/test` (JUnit 6 + Mockito).
  Run `./gradlew test`; CI (`.github/workflows/ci.yml`) runs tests, the full multi-module compile
  and spotless checks on every push and pull request. Manual testing on a real server is still useful.
- A local `test-server/` directory (git-ignored) is handy for manual checks — drop the built jar
  and CommandAPI into `plugins/`.

## Conventions

### Code style

- Formatting is **google-java-format** (2-space indent, 100 columns), enforced by `spotlessCheck` in CI.
  `.github/workflows/format.yml` runs when Java files change (push to any branch, or pull request
  targeting `master`): on a branch push it formats the code and commits the result back as
  `github-actions[bot]`, while pull requests are only verified and fail when the code is unformatted.
- Run `./gradlew spotlessApply` before committing to avoid an extra bot commit.

### Commits

- English prefix + an English (or Chinese) description: `feat:`, `fix:`, `docs:`, `refactor:`,
  `ci:`, `chore:`. English descriptions are preferred so everyone can follow the history.
- One commit per change. If you split a feature, split the CHANGELOG entry along with it.
- Reference the issue or upstream commit in the body, e.g.
  `Port xiplugin/FakePlayerPlus@7546fea1` or `借鉴 xiplugin/FakePlayerPlus@7546fea1`.

### Pull requests

- `master` is protected by the `CI running` repository ruleset: `Check` and `Build` must pass, the
  branch must be up to date with `master` before merging, and force pushes or branch deletions are
  blocked.
- Submit all changes through a branch and a pull request so CI can verify the full build first. If
  `master` advances while your PR is open, update the PR branch before merging.

### CHANGELOG

- `CHANGELOG.md` is bilingual: keep the English and Chinese lists the same length and order.
  If you only write English, add just the English entry — maintainers will add the matching
  Chinese entry without changing its position.
- Only document changes a server owner can perceive (features, fixes, breaking changes, config or
  permission changes). Build scripts, CI, refactors, dead-code cleanup and repository files are
  not changelog material.
- One or two sentences per entry; put implementation detail in the release notes, not here.
- Use absolute URLs for issue / PR references in CHANGELOG entries; do not write bare `#123`.
- Unreleased work goes under `## fp.buildN - (Not published | 未发布)`; the heading becomes the
  release date when it ships.

### Configuration

- Any change to keys or defaults in `fakeplayer-core/src/main/resources/config.yml` **bumps the
  `version:` number** at the top of the file and gets a CHANGELOG line. Comment-only wording fixes
  do not need a bump.
- New user-visible messages must be added to every bundled `message/*.properties` file
  (`message.properties`, `message_zh.properties`, `message_zh_TW.properties`, `message_zh_HK.properties`,
  `message_ja.properties`, `message_pt_BR.properties`, `message_ru.properties`, `message_pl.properties`,
  `message_es.properties`, `message_tr.properties`, `message_fr.properties`, `message_de.properties`),
  written as UTF-8 text without `\uXXXX` escapes so the files stay readable on GitHub. Locale code
  `zh_cn` is an alias of `zh` and has no separate file. You do **not** need to translate into every
  language: write the English text in `message.properties`, and if you cannot translate a locale,
  copy the English text as a temporary placeholder for that key — `verifyMessageKeys` only checks
  key parity and UTF-8 without `\uXXXX`, and maintainers/community will translate it later.
  `./gradlew check` runs `verifyMessageKeys`, which fails when key sets differ or a bundle contains
  `\uXXXX` escapes. Messages are parsed with MessageFormat: use `{0}` placeholders and write
  literal apostrophes as `''`.

### Documentation

- `README.md`, `README_zh.md`, `README_zh_TW.md` and `README_ja.md` are kept structurally
  identical. Update only the language(s) you can write while keeping the section structure aligned;
  maintainers/community will sync the remaining ones. They contain only the project intro, download
  links and website documentation links;
  do not add tutorials or command / config / API / FAQ sections there — update `website/` instead.
  Documentation links point to `https://fpce.endlesspixel.cn/website/...`, never to local `website/*.html` paths.
- `docs/BUILD*.md` follows the same rule.
- Website docs live in `website/`. Keep them in sync with runtime changes: HTTP Admin API → `website/api.html` and `website/api/*.html`; `config.yml` / `ai-chat.yml` / `script.yml` keys → `website/config.html` (`assets/js/config.js`); commands and permissions → `website/commands.html` (`assets/js/commands-data.js`); PlaceholderAPI → `website/placeholder.html` (`assets/js/placeholder-data.js`); Java API and plugin compatibility → `website/java-api.html` and `website/compat.html`. Update FAQ or highlights when the change affects users.
- Website code samples must stay copy-pasteable: keep JSON valid, update query-parameter routes, and do not hard-code one page's relative path in shared scripts.
- Pushing `README.md` to `master` automatically republishes the Hangar project page, so keep it
  accurate.

### Permissions

Operators and the console may address **any** fake player by name; regular players may only
address fake players they spawned. Any new code path that resolves a fake player by name must
follow this rule (`sender.isOp() ? manager.get(name) : manager.get(sender, name)`).

### Code style

- Comment only what is not obvious — a short line explaining *why* something is done that way.
  New comments in English are preferred; existing Chinese comments are fine and do not need
  translating. Class-level javadoc listing every usage, or a comment on every field, will be asked
  for removal.
- Prefer the existing helpers (`Schedulers`, `Reflections`, `ActionManager`) over ad-hoc calls;
  entity work must run on the entity's own thread (Folia).
- User-facing text goes through the translation keys, never as a hard-coded string.

## Translations

Adding or improving a translation is a great first contribution. The built-in locales are `en`, `zh` / `zh_cn`, `zh_tw`, `zh_hk`, `ja`, `pt_br`, `ru`, `pl`, `es`, `tr`, `fr` and `de` (`zh_cn` is an alias of
`zh`); message files live in `fakeplayer-core/src/main/resources/message/`. To add a new locale, add the file,
register it in `MessageResources`, update the `i18n.locale` comment in `config.yml` and the website config list.

## Code of conduct

Participation in this project is covered by [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).
