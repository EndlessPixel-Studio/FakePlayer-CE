# 貢獻指南

[English](CONTRIBUTING.md) | [简体中文](CONTRIBUTING_zh.md) | 繁體中文 | [日本語](CONTRIBUTING_ja.md)

感謝願意花時間貢獻。本文說明如何回報問題、程式碼如何組織，以及本倉庫既有的慣例——先讀一遍能少走不少冤枉路。

**語言**：issue、PR、commit message 與審查都歡迎使用**中文或英文**，維護者都能處理。涉及多語言的慣例（CHANGELOG 雙語、多語言文案、四語 README）只需撰寫自己擅長的語言，其餘由維護者與社群補齊，詳見下文。

## 回報問題與功能需求

- 在 <https://github.com/EndlessPixel-Studio/FakePlayer-CE/issues> 提 issue，有範本就用範本。
- 寫上：外掛版本（`fp.buildN`）、伺服器端與 Minecraft 版本、精確步驟、預期與實際結果、相關日誌。
- **安全性漏洞請勿開 issue**，見 [SECURITY_zh_TW.md](SECURITY_zh_TW.md)。

## 專案結構

```
fakeplayer-api     SPI 契約（NMSBridge、NMSEntity、NMSServerPlayer、Action……）
                   + 無 NMS 依賴的公共邏輯（api.util.Reflections、ConstantPool、AbstractActionTicker）
                   + 對外生命週期事件（api.event）與動作登錄表（api.action）
fakeplayer-core    平台層：指令、管理器、設定、HTTP 管理介面、監聽器
versions/*         每個 NMS 相容組一個 Gradle 模組，目錄名直接列出它涵蓋的全部 Minecraft 版本
fakeplayer-dist    把所有東西打包成單一 fakeplayer-fp.buildN.jar
```

`fakeplayer-api` 同時容納 core 與所有版本模組共用、且不依賴 NMS 的邏輯：反射適配工具（`api.util.Reflections`）、
共享常數（`api.util.ConstantPool`）與動作排程基底（`api.spi.AbstractActionTicker`）。放在 api 裡，新增版本就能直接複用，
而不必依賴另一個版本模組。新的跨平台公共程式碼請放這裡，不要放進某個版本模組。

`fakeplayer-core` 不直接碰 NMS 類別。與版本相關的東西一律放進 `versions/fakeplayer-v<covered versions>`，執行時依伺服器端的 `isSupported()` 選擇模組。相容的 Minecraft 版本共用一個模組，並由 `NMSBridgeImpl.SUPPORTS` 列出它涵蓋的全部版本（如 `1.20.2`-`1.20.4`、`1.21.6`-`1.21.8`）；只有 NMS API 差異大到無法在現有模組內相容時才新建模組。

### 唯一不能動的地方

`fakeplayer-core` 與 `fakeplayer-api` 編譯時依賴的 **`paper-api` 釘在 `1.21-R0.1-SNAPSHOT`**。這個釘版就是我們支援的最低 API 面，**不要升級**——升了建置會失敗，外掛也無法再跑在 1.20.x 上。較新版本的 API 差異在版本模組裡處理。

## 建置與驗證

- 需要 **JDK 25**（版本模組面向 Paper 26.x 的 class 檔）。
- `./gradlew build` 會編譯全部模組，產物在 `fakeplayer-dist/build/libs/fakeplayer-fp.buildN.jar`。首次建置要下載 Paper dev bundle，需要網路。
- 單元測試位於 `fakeplayer-api/src/test` 與 `fakeplayer-core/src/test`（JUnit 6 + Mockito），以 `./gradlew test` 執行。CI（`.github/workflows/ci.yml`）會在每次 push 與 PR 執行測試、全模組編譯與格式檢查；真實伺服器手動測試仍然有價值。
- 本機 `test-server/` 目錄（已 git 忽略）適合手動測試：把建置好的 jar 與 CommandAPI 放進 `plugins/`。

## 慣例

### 程式碼風格

- 統一使用 **google-java-format**（2 空格縮排、100 欄），CI 由 `spotlessCheck` 強制。
  `.github/workflows/format.yml` 對每次 push（任意分支）與每個 PR 生效：push 到倉庫分支時自動格式化並以 `github-actions[bot]` 名義把結果提交回該分支；PR 只檢查，格式不符直接失敗。
- 提交前執行一次 `./gradlew spotlessApply`，可以少一個 bot 提交。

### 提交

- 英文前綴 + 中文或英文描述：`feat:`、`fix:`、`docs:`、`refactor:`、`ci:`、`chore:`（推薦英文，方便海外貢獻者閱讀歷史）。
- 一個提交做一件事。拆分提交時，CHANGELOG 條目也要跟著拆。
- 在 body 裡引用 issue 或上游提交，例如 `借鑑 xiplugin/FakePlayerPlus@7546fea1`。

### PR

- `master` 受 `CI running` 倉庫規則集保護：`Check` 與 `Build` 必須通過、合併前需與最新 `master` 保持同步，並禁止強推與刪除分支。
- 所有改動請走分支 + PR，讓 CI 先驗證完整建置；PR 期間若 `master` 有新提交，合併前先同步 PR 分支。

### CHANGELOG

- 中英雙語，條目數量與順序必須一致；只寫英文的貢獻者只需新增英文條目，中文由維護者按原位置補譯。
- 只寫服主能感知的變化（功能、修正、破壞性變更、設定或權限變更）。建置腳本、CI、重構、死碼清理、倉庫檔案都不寫。
- 一條一兩句話；實作細節放在 Release notes 裡。
- issue / PR 引用一律寫完整 URL，不要裸寫 `#123`。
- 未發布的版本寫 `## fp.buildN - (Not published | 未发布)`，發布時把標題改成日期。

### 設定

- 改動 `fakeplayer-core/src/main/resources/config.yml` 的鍵或預設值時**必須把頂部 `version:` +1**，並在 CHANGELOG 提一句；僅修正註解措辭不需要。
- 新增使用者可見文案要補齊全部內建 `message/*.properties`（`message.properties`、`message_zh.properties`、`message_zh_TW.properties`、`message_zh_HK.properties`、`message_ja.properties`、`message_pt_BR.properties`、`message_ru.properties`、`message_pl.properties`、`message_es.properties`、`message_tr.properties`、`message_fr.properties`、`message_de.properties`），直接寫 UTF-8 原文（不要 `\uXXXX` 轉義，確保在 GitHub 上可直接閱讀）；語言代碼 `zh_cn` 是 `zh` 的別名，沒有獨立檔案。不需要自己翻譯所有語言：在 `message.properties` 寫英文原文，不會某種語言時把該 key 的英文原文暫時填進去即可，`verifyMessageKeys` 只檢查 key 集合一致與 UTF-8 無 `\uXXXX`，翻譯由維護者與社群後續補齊。`./gradlew check` 會透過 `verifyMessageKeys` 檢查所有語言檔案的 key 集合一致，並拒絕 `\uXXXX` 轉義。訊息按 MessageFormat 解析：佔位符用 `{0}`（不要 `%s`），字面單引號寫 `''`。

### 文件

- `README.md`、`README_zh.md`、`README_zh_TW.md`、`README_ja.md` 結構保持一致，只保留專案簡介、下載連結與官網文件入口；只需更新自己擅長的語言並保持章節結構對齊，其餘語言由維護者與社群同步。不要再寫教學或指令 / 設定 / API / FAQ 正文，改動請同步到 `website/`。文件連結統一寫 `https://fpce.endlesspixel.cn/website/...`，不要寫本機 `website/*.html` 路徑。
- `docs/BUILD*.md` 同理。
- 官網文件在 `website/`，執行期變更必須同步：HTTP 管理 API → `website/api.html` 與 `website/api/*.html`；`config.yml` / `ai-chat.yml` / `script.yml` 設定項 → `website/config.html`（`assets/js/config.js`）；指令與權限 → `website/commands.html`（`assets/js/commands-data.js`）；PlaceholderAPI → `website/placeholder.html`（`assets/js/placeholder-data.js`）；Java API 與外掛相容 → `website/java-api.html`、`website/compat.html`。影響使用者的變更也要同步 FAQ 或首頁特色說明。
- 官網範例程式碼必須可直接複製：JSON 要合法，查詢參數路由要同步，共用指令稿不要寫死某一頁的相對路徑。
- 推 `README.md` 到 `master` 會自動同步 Hangar 專案首頁，內容要保持正確。

### 權限

op 與主控台可以依名稱操作**任意**假人；一般玩家只能操作自己召喚的。任何依名稱解析假人的新程式碼都必須遵循這條（`sender.isOp() ? manager.get(name) : manager.get(sender, name)`）。

### 程式風格

- 只註解不顯然的部分——用一兩行說明「為什麼這樣做」。新註解推薦英文（既有中文註解無須翻譯）。列舉用法的類別開頭 javadoc、替每個欄位掛註解，都會被要求刪掉。
- 優先使用既有工具（`Schedulers`、`Reflections`、`ActionManager`）；實體操作必須在實體所屬執行緒執行（Folia）。
- 面向使用者的文字走翻譯鍵，不要硬寫字串。

## 翻譯

補充或改進譯文是很合適的第一個貢獻。內建語言代碼為 `en`、`zh` / `zh_cn`、`zh_tw`、`zh_hk`、`ja`、`pt_br`、`ru`、`pl`、`es`、`tr`、`fr`、`de`（`zh_cn` 是 `zh` 的別名），檔案在 `fakeplayer-core/src/main/resources/message/`。若要新增語言：加檔案、在 `MessageResources` 註冊、更新 `config.yml` 的 `i18n.locale` 註解和網站設定列表。

## 行為準則

參與本專案即視為同意遵守 [CODE_OF_CONDUCT_zh_TW.md](CODE_OF_CONDUCT_zh_TW.md)。
