# 配布

署名済みの APK を GitHub Actions の `Release` ワークフローで作ります。

## 1回だけの準備

リポジトリの Settings → Secrets and variables → Actions に登録します。

| Secret | 値 |
| --- | --- |
| `KEYBOARD_KEYSTORE_BASE64` | 署名鍵を base64 にしたもの（`base64 -w0 codekeyboard-release.jks`） |
| `KEYBOARD_KEYSTORE_PASSWORD` | 署名鍵のパスワード |

署名鍵を新しく作る場合（鍵のパスワードは鍵ストアと同じにします）:

```sh
keytool -genkeypair -keystore codekeyboard-release.jks -storetype PKCS12 \
  -keyalg RSA -keysize 4096 -validity 10000 -alias codekeyboard
```

鍵とパスワードは、なくすとインストール済みのアプリを更新できなくなります。リポジトリには入れず、安全な場所に保管してください。

## 配布する

- `v1.0.1` のようなタグを push すると、GitHub のリリースに APK が付きます。リポジトリが公開なら、だれでもダウンロードできます。
- Actions → `Release` → Run workflow では、APK を Actions の成果物に置くだけです。

バージョン番号（`versionCode`）はワークフローの実行番号から自動で決まります。表示用の `versionName` は `app/build.gradle.kts` で変えます。

## 手元で作る

```sh
export KEYBOARD_KEYSTORE_PATH=/絶対パス/codekeyboard-release.jks
export KEYBOARD_KEYSTORE_PASSWORD=...
export KEYBOARD_KEY_ALIAS=codekeyboard
export KEYBOARD_KEY_PASSWORD=...
./gradlew assembleRelease
```

環境変数がないと、署名のない APK ができます（インストールできません）。
