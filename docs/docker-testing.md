# Docker で確かめる

JDK や Android SDK を入れずに、Docker だけで CI と同じ検証ができます。

```bash
./run check   # テスト・lint・APK のビルドをすべて
./run test    # テストだけ
./run apk     # デバッグ版の APK を作る
./run clean   # 残した依存とビルドの途中結果を消す
```

結果は `test-reports/` に出ます（Git には入りません）。

- `summary.md`: 手順ごとの成否と時間
- `logs/<手順>.log`: 全ログ
- `app-debug.apk`: デバッグ版のアプリ。署名鍵が違うので、配布版を入れてある端末にはそのまま上書きできません

初回はイメージの作成と、ライブラリと Mozc の辞書（約90MB）のダウンロードがあるので時間がかかります。

`docker/test.Dockerfile` を変えたときは `docker compose -f compose.test.yaml build` を実行してください。

実機やエミュレータでの動作（描画、指の動き、ほかのアプリへの入力）は、この環境では確かめられません。
