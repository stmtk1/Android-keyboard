# コードキーボード — 開発ルール

スマホでプログラムを書くための Android キーボード。記号をすぐ押せる配置と、将棋・麻雀・プログラミングの用語に強い日本語変換を持つ。

## 最重要原則

- **通信の権限（`INTERNET`）を付けない。** キーボードはパスワードも含めてすべての入力を扱うため、入力した内容を端末の外に出せない作りを保つ。入力した内容をログにも出さない。
- **機能追加・変更・不具合修正では、同じ変更の中でテストを追加または更新する。** 不具合は、再現するテストを先に追加してから直す。
- **次の検証がすべて成功するまで、コミット・プッシュ・マージをしない。**
  1. `./gradlew testDebugUnitTest`
  2. `./gradlew lintDebug`
  3. `./gradlew assembleDebug`
- 上の3つは Docker でまとめて実行できる: `./run check`（`docs/docker-testing.md`）。JDK や Android SDK のバージョンを変えるときは、`app/build.gradle.kts`・`docker/test.Dockerfile`・`.github/workflows/` を合わせる。
- ローカルで実行できない検証は、成功と報告しない。
- テストの削除・skip、lint の無効化、期待値の不当な変更で検証を通さない。

## 構成

| ファイル（`app/src/main/java/io/github/stmtk1/codekeyboard/`） | 役割 |
| --- | --- |
| `Layout.kt` | キーの並びと、はじいたときの文字 |
| `KeyboardView.kt` | キーと候補の描画、指の動き |
| `CodeKeyboardService.kt` | 入力先への文字・キーの送信、変換の状態 |
| `Romaji.kt` / `Converter.kt` / `Dictionary.kt` | ローマ字、かな漢字変換、辞書の読み込み |
| `History.kt` / `Settings.kt` / `SetupActivity.kt` | 選んだ変換の記憶、設定、設定画面 |

- 辞書は `tools/build_dict.py` が Mozc の辞書と `dict/terms/*.tsv` から作る。Gradle のビルドで自動的に実行され、生成物はコミットしない。
- `Converter.kt`・`Dictionary.kt` のファイル形式を変えるときは `tools/build_dict.py` も同時に変える。

## Git

- `main` から作業ごとにブランチを作る。コミットは Conventional Commits。force push・履歴の書き換えをしない。
- 秘密情報（署名鍵、パスワード）をコミットしない。このリポジトリは公開されている。
