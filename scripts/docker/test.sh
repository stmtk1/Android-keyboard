#!/usr/bin/env bash
# compose.test.yaml の test サービス。CI（.github/workflows/ci.yml）と同じ検証をコンテナの中で実行する。
# 引数で手順（test lint apk）を選べる。なければすべて。途中で失敗しても残りは続ける。
# 結果は test-reports/ に書き出す: summary.md、logs/<手順>.log、app-debug.apk
set -Euo pipefail

steps=("$@")
[[ ${#steps[@]} -gt 0 ]] || steps=(test lint apk)
for step in "${steps[@]}"; do
  case "$step" in
    test | lint | apk) ;;
    *)
      echo "「$step」という手順はありません（test・lint・apk）" >&2
      exit 2
      ;;
  esac
done

rm -rf /reports/{summary.md,logs,app-debug.apk}
mkdir -p /reports/logs
# コンテナは root で動くので、書き出したファイルをリポジトリの持ち主に渡す
trap 'chown -R "$(stat -c %u:%g /src)" /reports 2>/dev/null || true' EXIT

# 手元の署名鍵・SDK の場所・ビルド結果は写さない
rsync -a --delete \
  --exclude=/.git --exclude=/.gradle --exclude=build/ --exclude=/test-reports --exclude=/local.properties \
  --exclude='*.jks' --exclude='*.keystore' --exclude=key.properties \
  /src/ /workspace/ || exit 1
cd /workspace || exit 1

run_step() {
  case "$1" in
    test) ./gradlew testDebugUnitTest ;;
    lint) ./gradlew lintDebug ;;
    apk) ./gradlew assembleDebug && cp app/build/outputs/apk/debug/app-debug.apk /reports/ ;;
  esac
}

failed=0
summary="| 手順 | 結果 | 時間 |"$'\n'"| --- | --- | --- |"
for step in "${steps[@]}"; do
  echo "==> $step"
  started=$SECONDS
  if run_step "$step" 2>&1 | tee "/reports/logs/$step.log"; then
    mark="✅"
  else
    mark="❌"
    failed=1
  fi
  summary+=$'\n'"| $step | $mark | $((SECONDS - started))秒 |"
done
echo "$summary" | tee /reports/summary.md
exit "$failed"
