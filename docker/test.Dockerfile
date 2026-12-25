# Docker テスト環境（compose.test.yaml）のイメージ。JDK・Android SDK・Python だけを入れる。
# ソースと依存（Gradle）は入れない（ブランチを切り替えても再ビルド不要にするため）。
# JDK のバージョンは .github/workflows/ci.yml、SDK のバージョンは app/build.gradle.kts に合わせること。
FROM eclipse-temurin:21-jdk-noble

RUN apt-get update \
  && apt-get install -y --no-install-recommends ca-certificates curl python3 rsync unzip \
  && rm -rf /var/lib/apt/lists/*

ARG ANDROID_CMDLINE_TOOLS=17093898
ARG ANDROID_CMDLINE_TOOLS_SHA256=c71a5ad028f8cd0ed744b0876beb0007f93d082a7ba3e215685bb2b6420da9d3
ENV ANDROID_HOME=/opt/android-sdk
RUN curl -fsSL -o /tmp/tools.zip "https://dl.google.com/android/repository/commandlinetools-linux-${ANDROID_CMDLINE_TOOLS}_latest.zip" \
  && echo "${ANDROID_CMDLINE_TOOLS_SHA256}  /tmp/tools.zip" | sha256sum --check \
  && mkdir -p "$ANDROID_HOME/cmdline-tools" \
  && unzip -q /tmp/tools.zip -d "$ANDROID_HOME/cmdline-tools" \
  && mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest" \
  && rm /tmp/tools.zip
ENV PATH=/opt/android-sdk/cmdline-tools/latest/bin:$PATH
RUN yes | sdkmanager --licenses > /dev/null \
  && sdkmanager --install "platform-tools" "platforms;android-36" "build-tools;36.0.0" > /dev/null

WORKDIR /workspace
