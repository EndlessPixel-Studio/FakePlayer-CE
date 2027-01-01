# コントリビューションガイド

[English](CONTRIBUTING.md) | [简体中文](CONTRIBUTING_zh.md) | [繁體中文](CONTRIBUTING_zh_TW.md) | 日本語

時間を割いて貢献してくださりありがとうございます。この文書では、問題の報告方法、コードの構成、このリポジトリの慣例をまとめます。先に一読いただくとレビューの往復が減ります。

**言語**: issue、PR、commit message、レビューは**英語または中国語**で歓迎します（保守者は両方に対応できます）。CHANGELOG の二言語表記、同梱ロケール、4 言語 README など複数言語に関わる慣例は、書ける言語だけを投稿してください。残りは保守者とコミュニティが補完します（詳細は各節）。

## 問題報告・機能要望

- <https://github.com/EndlessPixel-Studio/FakePlayer-CE/issues> で issue を作成してください。テンプレートがあれば利用してください。
- プラグインのビルド（`fp.buildN`）、サーバー実装と Minecraft のバージョン、正確な手順、期待した結果と実際の結果、関連ログを添えてください。
- **セキュリティ上の問題は issue にしないでください。** [SECURITY_ja.md](SECURITY_ja.md) を参照してください。

## プロジェクト構成

```
fakeplayer-api     SPI 契約（NMSBridge、NMSEntity、NMSServerPlayer、Action など）
                   + NMS 非依存の共通ロジック（api.util.Reflections、ConstantPool、AbstractActionTicker）
                   + 公開ライフサイクルイベント（api.event）とアクション登録表（api.action）
fakeplayer-core    プラットフォーム層：コマンド、マネージャ、設定、HTTP 管理 API、リスナー
versions/*         NMS 互換グループごとの Gradle モジュール。ディレクトリ名に対応する Minecraft バージョンをすべて列挙します
fakeplayer-dist    すべてを単一の fakeplayer-fp.buildN.jar にまとめる
```

`fakeplayer-api` は core と全バージョンモジュールが共有する NMS 非依存のロジックも置きます：リフレクション
アダプタ（`api.util.Reflections`）、共定数（`api.util.ConstantPool`）、アクションスケジューラ基底
（`api.spi.AbstractActionTicker`）。api に置くことで新しいバージョンが他のバージョンモジュールに依存せず
再利用できます。新しいクロスプラットフォーム共通コードはここへ追加し、バージョンモジュールには置かないでください。

`fakeplayer-core` は NMS クラスを直接扱いません。バージョン依存の処理は必ず `versions/fakeplayer-v<covered versions>` に置き、実行時にサーバーの `isSupported()` でモジュールを選びます。互換性のある Minecraft バージョンは 1 つのモジュールを共有し、`NMSBridgeImpl.SUPPORTS` にそのモジュールが扱う全バージョンを列挙します（例：`1.20.2`-`1.20.4`、`1.21.6`-`1.21.8`）。NMS API の差が既存モジュール内での互換処理で吸収できない場合にのみ新しいモジュールを作ります。

### 変えてはいけない設定

`fakeplayer-core` と `fakeplayer-api` は **`paper-api` を `1.21-R0.1-SNAPSHOT` に固定**してコンパイルしています。この固定がサポートする最小 API 面であり、**上げないでください**。上げるとビルドが壊れ、1.20.x で動かなくなります。新しいバージョンの API 差分は各バージョンモジュール内で吸収します。

## ビルドと検証

- **JDK 25** が必要です（バージョンモジュールは Paper 26.x の class ファイルを対象にします）。
- `./gradlew build` で全モジュールをコンパイルし、`fakeplayer-dist/build/libs/fakeplayer-fp.buildN.jar` が生成されます。初回は Paper dev bundle をダウンロードするためネットワークが必要です。
- 単体テストは `fakeplayer-api/src/test` と `fakeplayer-core/src/test` にあります（JUnit 6 + Mockito）。`./gradlew test` で実行できます。CI（`.github/workflows/ci.yml`）は push と PR ごとにテスト、全モジュールのコンパイル、フォーマット検査を実行します。実サーバーでの手動テストも引き続き有用です。
- ローカルの `test-server/`（git 管理外）が手動確認に便利です。ビルドした jar と CommandAPI を `plugins/` に置いてください。

## 慣例

### コードスタイル

- **google-java-format**（2 スペースインデント、100 桁）で統一し、CI の `spotlessCheck` で強制します。
  `.github/workflows/format.yml` は全ブランチの push と PR で実行され、push 時は自動整形した結果を `github-actions[bot]` として同じブランチにコミットし、PR では検証のみ行って整形漏れがあれば失敗します。
- 余分な bot コミットを避けたい場合は、コミット前に `./gradlew spotlessApply` を実行してください。

### コミット

- 英語のプレフィックス + 英語または中国語の説明：`feat:`、`fix:`、`docs:`、`refactor:`、`ci:`、`chore:`（履歴を誰でも追えるよう英語を推奨します）。
- 1 コミット 1 変更。コミットを分割するときは CHANGELOG の項目も分けます。
- 本文で issue や上流コミットを参照してください（例：`Port xiplugin/FakePlayerPlus@7546fea1` または `借鉴 xiplugin/FakePlayerPlus@7546fea1`）。

### プルリクエスト

- `master` は `CI running` リポジトリルールセットで保護されています：`Check` と `Build` の通過が必須で、マージ前に最新の `master` と同期している必要があり、force push とブランチ削除は禁止されています。
- すべての変更はブランチ + PR で送信し、CI にフルビルドを確認させてください。PR 作成中に `master` が進んだ場合は、マージ前に PR ブランチを同期してください。

### CHANGELOG

- 英語と中国語の両方を維持し、項目数と順序を一致させます。英語のみで投稿する場合は英語項目だけを追加してください。中国語は保守者が同じ位置に補訳します。
- サーバー管理者が認識できる変更のみを書きます（機能、修正、破壊的変更、設定・権限の変更）。ビルドスクリプト、CI、リファクタリング、デッドコード削除、リポジトリのファイルは対象外です。
- 1 項目は 1〜2 文。実装の詳細はリリースノートに書きます。
- issue / PR への参照は完全な URL を書き、`#123` のような裸番号は使いません。
- 未リリースは `## fp.buildN - (Not published | 未发布)` とし、公開時に見出しを日付へ変えます。

### 設定

- `fakeplayer-core/src/main/resources/config.yml` のキーや既定値を変更したら、先頭の `version:` を **+1** し、CHANGELOG にも 1 行追加します。コメントの文言だけを修正する場合は不要です。
- ユーザーに見える文言は同梱のすべての `message/*.properties`（`message.properties`、`message_zh.properties`、`message_zh_TW.properties`、`message_zh_HK.properties`、`message_ja.properties`、`message_pt_BR.properties`、`message_ru.properties`、`message_pl.properties`、`message_es.properties`、`message_tr.properties`、`message_fr.properties`、`message_de.properties`）に追加し、UTF-8 の原文で書きます（`\uXXXX` エスケープは使いません）。言語コード `zh_cn` は `zh` の別名で、専用ファイルはありません。全言語を翻訳する必要はありません：`message.properties` に英語を書き、訳せないロケールにはそのキーの英語を仮置きしてください。`verifyMessageKeys` は key 集合と `\uXXXX` の有無だけを検証し、翻訳は保守者・コミュニティが後で補います。`./gradlew check` の `verifyMessageKeys` が全言語ファイルの key 集合の一致を検証し、`\uXXXX` エスケープを拒否します。メッセージは MessageFormat で解釈されます。プレースホルダは `{0}`、リテラルの単一引用符は `''` と書きます。

### ドキュメント

- `README.md`、`README_zh.md`、`README_zh_TW.md`、`README_ja.md` は構成を揃え、プロジェクト紹介・ダウンロードリンク・サイトへの導線だけを載せます。更新できる言語だけを章構成を揃えて編集してください。残りは保守者・コミュニティが同期します。チュートリアルやコマンド / 設定 / API / FAQ の本文は書かず、`website/` を更新してください。ドキュメントリンクは `https://fpce.endlesspixel.cn/website/...` に統一し、ローカルの `website/*.html` パスは書かないでください。
- `docs/BUILD*.md` も同様です。
- サイトのドキュメントは `website/` にあります。実行時の変更は必ず同期してください。HTTP Admin API → `website/api.html` と `website/api/*.html`、`config.yml` / `ai-chat.yml` / `script.yml` の設定項目 → `website/config.html`（`assets/js/config.js`）、コマンドと権限 → `website/commands.html`（`assets/js/commands-data.js`）、PlaceholderAPI → `website/placeholder.html`（`assets/js/placeholder-data.js`）、Java API とプラグイン互換 → `website/java-api.html` / `website/compat.html`。ユーザーに影響する変更は FAQ やトップページの紹介も更新してください。
- サイトのコード例はコピーして使える状態を保ってください。JSON は有効にし、クエリパラメータのルートを同期し、共通スクリプトに特定ページの相対パスを直書きしないでください。
- `README.md` を `master` へ push すると Hangar のプロジェクトページが自動更新されるため、内容は正確に保ってください。

### 権限

OP とコンソールは**任意の**偽プレイヤーを名前で操作できますが、一般プレイヤーは自分が生成したものだけを操作できます。名前から偽プレイヤーを解決する新しいコードは必ずこの規則に従ってください（`sender.isOp() ? manager.get(name) : manager.get(sender, name)`）。

### コードスタイル

- 自明でない部分だけコメントします。何をするかではなく「なぜそうするか」を 1〜2 行で。新しいコメントは英語を推奨します（既存の中国語コメントは翻訳不要です）。使い方を列挙するクラス javadoc や全フィールドへのコメントは削除を求めます。
- 既存のヘルパー（`Schedulers`、`Reflections`、`ActionManager`）を優先してください。エンティティ操作はそのエンティティのスレッドで行います（Folia）。
- ユーザー向けの文言は必ず翻訳キー経由にし、ハードコードしないでください。

## 翻訳

翻訳の追加・改善は最初の貢献として最適です。組み込みロケールは `en`、`zh` / `zh_cn`、`zh_tw`、`zh_hk`、`ja`、`pt_br`、`ru`、`pl`、`es`、`tr`、`fr`、`de`（`zh_cn` は `zh` の別名）で、ファイルは `fakeplayer-core/src/main/resources/message/` にあります。新しい言語を追加する場合は、ファイルを追加して `MessageResources` に登録し、`config.yml` の `i18n.locale` コメントとサイトの設定一覧を更新してください。

## 行動規範

本プロジェクトへの参加は [CODE_OF_CONDUCT_ja.md](CODE_OF_CONDUCT_ja.md) に同意したものとみなします。
