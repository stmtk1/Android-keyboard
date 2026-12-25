# CLAUDE.md

ルールの正本はリポジトリ直下の `AGENTS.md` で、次の行で読み込みます。

@AGENTS.md

## Claude Code 固有の補足

- `.claude/rules/` のルールは自動で読み込まれます。`AGENTS.md` と矛盾して見える場合は `AGENTS.md` に従い、矛盾を報告します。
- 定型作業はスキルを使います: `/add-terms <言葉>`、`/implement-issue <番号>`、`/review-change [PR番号|ブランチ]`、`/verify`。
