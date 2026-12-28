import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.util.concurrent.TimeUnit

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.json)
    implementation(libs.jna)
    implementation(libs.jna.platform)
    implementation(libs.mp3spi)
    implementation(libs.jlayer)
    implementation(libs.tritonus.share)
    implementation(libs.jflac.codec)
    testImplementation(libs.junit)
}

// 编译 C# 系统媒体控制（SMTC）辅助进程：使用 Windows 自带的 .NET Framework csc.exe 与 WinMetadata，无需额外 SDK
val buildSmtcHelper = tasks.register("buildSmtcHelper") {
    val source = layout.projectDirectory.file("native/SmtcHelper.cs").asFile
    val output = layout.buildDirectory.file("generated/native/SmtcHelper.exe").get().asFile
    val fxDir = File("C:\\Windows\\Microsoft.NET\\Framework64\\v4.0.30319")
    val csc = File(fxDir, "csc.exe")
    val winmdDir = File("C:\\Windows\\System32\\WinMetadata")
    inputs.file(source)
    outputs.file(output)
    onlyIf { csc.isFile && File(winmdDir, "Windows.Media.winmd").isFile }
    doLast {
        output.parentFile.mkdirs()
        val args = listOf(
            "/nologo",
            "/optimize+",
            "/target:exe",
            "/out:${output.absolutePath}",
            "/r:${File(fxDir, "System.Runtime.dll").absolutePath}",
            "/r:${File(fxDir, "System.Runtime.WindowsRuntime.dll").absolutePath}",
            "/r:${File(fxDir, "System.Runtime.InteropServices.WindowsRuntime.dll").absolutePath}",
            "/r:${File(winmdDir, "Windows.Foundation.winmd").absolutePath}",
            "/r:${File(winmdDir, "Windows.Media.winmd").absolutePath}",
            source.absolutePath,
        )
        val process = ProcessBuilder(listOf(csc.absolutePath) + args).redirectErrorStream(true).start()
        val log = process.inputStream.bufferedReader().readText()
        if (!process.waitFor(60, TimeUnit.SECONDS) || process.exitValue() != 0) {
            throw GradleException("编译 SmtcHelper.cs 失败：\n$log")
        }
    }
}

tasks.processResources {
    dependsOn(buildSmtcHelper)
    if (System.getProperty("os.name").orEmpty().lowercase().contains("win")) {
        from(layout.buildDirectory.file("generated/native/SmtcHelper.exe")) {
            into("native")
        }
    }
    // 应用图标：与 Android 版 launcher 图标一致（桌面 icons/app-icon.png，由安卓图标合成）
    from(layout.projectDirectory.file("icons/app-icon.png")) {
        into("images")
        rename { "logo.png" }
    }
}

tasks.test {
    // 可选：-PmuvocalTestAudioDir=DIR 指向真实 mp3/flac 样本目录以执行真实音源解码验证
    (project.findProperty("muvocalTestAudioDir") as String?)?.let {
        systemProperty("muvocal.test.audio.dir", it)
    }
}

compose.desktop {
    application {
        mainClass = "com.muvocal.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "MuVocal"
            packageVersion = "1.1.0"
            // 注意：jpackage 在中文 Windows 上按系统默认字符集读取 --argfile，描述含中文会导致 "Input length = 1" 失败
            description = "MuVocal Music Player for Windows"
            vendor = "MuVocal"
            modules(
                "java.desktop",
                "java.logging",
                "java.naming",
                "jdk.unsupported",
                "jdk.crypto.ec",
            )
            windows {
                menuGroup = "MuVocal"
                shortcut = true
                perUserInstall = true
                // 与 Android 版一致的图标（exe、安装器、任务栏、托盘均使用该图标）
                iconFile = layout.projectDirectory.file("icons/app-icon.ico").asFile
                // 允许用户在安装时选择安装路径；程序的数据（配置/缓存/歌词/默认歌曲目录）全部写入 <安装目录>\data
                dirChooser = true
                upgradeUuid = "0f2d53de-6b52-4d36-9f9a-2d5a8a6a7d21"
            }
        }
    }
}
