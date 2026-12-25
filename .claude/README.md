# Claude Code の設定

| パス | 役割 |
| --- | --- |
| `../CLAUDE.md` | 常時読み込まれる指示。ルールの正本 `AGENTS.md` を取り込む |
| `settings.json` | 権限（allow / ask / deny）の共有設定 |
| `rules/development.md` | 開発方針（常時読み込み） |
| `rules/git.md` | Git / GitHub の運用（常時読み込み） |
| `rules/testing.md` | テストの書き方（`app/src/**` などを扱うときに読み込み） |
| `rules/android-release.md` | ビルド・署名・配布（Gradle やワークフローを扱うときに読み込み） |
| `skills/add-terms/` | `/add-terms <言葉>`: 専門用語の辞書に言葉を足す |
| `skills/implement-issue/` | `/implement-issue <番号>`: Issue の実装から PR まで |
| `skills/review-change/` | `/review-change [対象]`: 変更・PR のレビュー |
| `skills/verify/` | `/verify`: CI と同じ検証 |

検証と読み取りのコマンドは許可、push・タグ・リリースビルドは確認必須、force push などの破壊的な操作と署名鍵の読み取りは拒否しています。

個人だけの設定は `.claude/settings.local.json` と `CLAUDE.local.md` に書きます（どちらも Git 管理外）。
