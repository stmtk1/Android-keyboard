---
name: verify
description: 変更を CI（.github/workflows/ci.yml）と同じ手順で検証する。コミット・push・PR 作成の前、または「検証して」と言われたときに使う。
---

# CI 相当の検証

1. `.github/workflows/ci.yml` を読み、下の手順と差があれば ci.yml に従う。
2. `./gradlew testDebugUnitTest`
3. `./gradlew lintDebug`
4. `./gradlew assembleDebug`

JDK 21、Android SDK、Python 3 が必要。なければ Docker で `./run check` を使う。

失敗したら原因を根本から直す。直している間は失敗したものだけを再実行してよい。

最後に `git status --short` で生成物が残っていないか確かめ、コマンドごとに「成功 / 失敗 / 未実施（理由）」を報告する。画面や入力の動作を変えたのに実機やエミュレータで確かめていなければ、そう書く。
