import org.gradle.process.ExecOperations
import javax.inject.Inject

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 配布用の署名鍵。リポジトリには入れず、環境変数で渡す（docs/distribution.md）。
fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }
val keystorePath = env("KEYBOARD_KEYSTORE_PATH")

android {
    namespace = "io.github.stmtk1.codekeyboard"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "io.github.stmtk1.codekeyboard"
        minSdk = 29
        targetSdk = 36
        versionCode = env("KEYBOARD_VERSION_CODE")?.toInt() ?: 2
        versionName = "1.0.1"
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = env("KEYBOARD_KEYSTORE_PASSWORD")
                keyAlias = env("KEYBOARD_KEY_ALIAS")
                keyPassword = env("KEYBOARD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // 鍵がないときは署名しない（別の鍵で署名した APK は更新に使えないため）
            signingConfig = signingConfigs.findByName("release")
        }
    }

    // 辞書はファイルのまま読み込む（mmap）ので圧縮しない
    androidResources { noCompress += "bin" }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = false
        abortOnError = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

/** Mozc の辞書と dict/terms の専門用語から、変換用のバイナリ辞書を作る。 */
@CacheableTask
abstract class BuildDictionary : DefaultTask() {
    @get:Inject abstract val execOps: ExecOperations

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val script: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val terms: DirectoryProperty

    /** ダウンロードした Mozc の辞書の置き場所 */
    @get:Internal abstract val downloads: DirectoryProperty

    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction
    fun build() {
        execOps.exec {
            commandLine(
                "python3", script.get().asFile.path,
                "--terms", terms.get().asFile.path,
                "--downloads", downloads.get().asFile.path,
                "--output", output.get().asFile.path,
            )
        }
    }
}

val buildDictionary = tasks.register<BuildDictionary>("buildDictionary") {
    script.set(rootProject.file("tools/build_dict.py"))
    terms.set(rootProject.file("dict/terms"))
    downloads.set(rootProject.file(".gradle/mozc"))
    output.set(layout.buildDirectory.dir("dictionary"))
}

androidComponents {
    onVariants { it.sources.assets?.addGeneratedSourceDirectory(buildDictionary, BuildDictionary::output) }
}

// 変換のテストは、アプリに入れるものと同じ辞書を使う。
// 出力先は AGP が決め直すことがあるので、タスクの値から取る。
tasks.withType<Test>().configureEach {
    dependsOn(buildDictionary)
    val dir = buildDictionary.flatMap { it.output }
    inputs.dir(dir).withPathSensitivity(PathSensitivity.NONE)
    doFirst { systemProperty("dictionary.dir", dir.get().asFile.path) }
}
