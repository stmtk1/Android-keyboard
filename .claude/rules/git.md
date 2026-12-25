# Git と GitHub の運用

- 最新の `main` から作業ごとにブランチを作る（例: `feature/12-short-description`）。`main` に直接コミットしない。
- コミットの前に `git status --short --branch` と `git diff` を確認し、今回の作業のファイルだけをステージングする。
- `git reset --hard`、`git clean`、force push、履歴の書き換えをしない。
- push は、ユーザーが依頼または明確に許可した場合だけ行う。
- PR には概要、理由、検証の結果、未確認の点（実機での確認など）を書く。依頼がない限りマージしない。
- `v` で始まるタグを push すると、署名済みの APK がリリースとして公開される。明示的な依頼なしにタグを作らない。
