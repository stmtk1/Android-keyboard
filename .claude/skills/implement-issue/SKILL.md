---
name: implement-issue
description: GitHub Issue を実装し、テスト・検証のうえで PR を作成する。「Issue #12 を実装して」と明示的に頼まれたときに使う。
argument-hint: "<Issue 番号>"
disable-model-invocation: true
---

# GitHub Issue の実装

対象: Issue #$ARGUMENTS（番号がなければ確認する）

1. Issue の本文とコメント、`AGENTS.md`、関係するコードとテストを読み、受け入れ条件を書き出す。
2. 変更するファイルとテストケースを短く計画する。
3. 最新の `main` から `feature/$ARGUMENTS-short-description` を作る。
4. 最小で完結した変更を実装し、テストを追加または更新する。使い方が変わるなら `README.md` と設定画面の説明も直す。
5. `/verify` の手順をすべて実行する。
6. 差分を見直し、受け入れ条件の漏れ、無関係な変更、秘密情報がないか確かめる。
7. push と PR 作成は、依頼か明確な許可がある場合だけ行う。PR には `Closes #$ARGUMENTS`、概要、検証の結果、実機で確かめてほしい点を書く。マージはしない。
