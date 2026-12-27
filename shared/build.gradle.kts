import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// 酷狗签名盐与 RSA 公钥不进入代码仓库：从本机 local.properties（已 gitignore）读取 muvocal.kugou.* 键，
// 生成 KugouSecrets.kt。未配置时生成空字符串占位，项目仍可编译，但酷狗在线接口签名会失败。
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

val kugouSecretKeys = listOf(
    "android_salt_lite" to "ANDROID_SALT_LITE",
    "android_salt_standard" to "ANDROID_SALT_STANDARD",
    "web_salt" to "WEB_SALT",
    "sign_key_salt_lite" to "SIGN_KEY_SALT_LITE",
    "sign_key_salt_standard" to "SIGN_KEY_SALT_STANDARD",
    "lite_rsa_public_key" to "LITE_RSA_PUBLIC_KEY",
)

val generatedKugouSecretsDir = layout.buildDirectory.dir("generated/kugouSecrets/kotlin")

val generateKugouSecrets = tasks.register("generateKugouSecrets") {
    val outDir = generatedKugouSecretsDir
    val values = kugouSecretKeys.associate { (prop, const) -> const to localProps.getProperty("muvocal.kugou.$prop", "") }
    inputs.properties(values)
    outputs.dir(outDir)
    doLast {
        val file = outDir.get().asFile.resolve("com/muvocal/app/data/KugouSecrets.kt")
        file.parentFile.mkdirs()
        val content = buildString {
            appendLine("package com.muvocal.app.data")
            appendLine()
            appendLine("// 由 Gradle 依据 local.properties 生成，不纳入版本控制。")
            appendLine("internal object KugouSecrets {")
            values.forEach { (name, value) ->
                appendLine("    const val $name: String = \"${value.replace("\"", "\\\"")}\"")
            }
            appendLine("}")
        }
        file.writeText(content)
    }
}

tasks.named("compileKotlin") {
    dependsOn(generateKugouSecrets)
}

kotlin {
    jvmToolchain(17)
    sourceSets.main {
        kotlin.srcDir(generatedKugouSecretsDir)
    }
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.okhttp)
    // Android 运行时由系统提供 org.json；桌面端在 :desktop 中显式引入运行时实现。
    compileOnly(libs.json)
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
