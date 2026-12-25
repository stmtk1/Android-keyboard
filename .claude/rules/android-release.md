---
paths:
  - "**/*.gradle.kts"
  - "app/src/main/AndroidManifest.xml"
  - "docs/distribution.md"
  - ".github/workflows/release.yml"
---

# ビルド・署名・配布

- 手順の正本は `docs/distribution.md`。
- 署名鍵とパスワードを、読まない・表示しない・コミットしない。
- `applicationId` と署名鍵を変えると、インストール済みのアプリを更新できなくなる。明示的な承認なしに変えない。
- PR のワークフローに Secrets を渡さない。
- 権限を増やすときは理由を PR に書く。`INTERNET` は増やさない。
