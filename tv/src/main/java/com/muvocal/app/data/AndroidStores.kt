package com.muvocal.app.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

/**
 * Android 端平台适配层：把系统 SharedPreferences / Keystore / 外置存储注入共享核心。
 * 共享层实现位于 :shared，Android 上层调用点仍使用 AppSettings(context) 等原有写法。
 */

class SharedPreferencesKeyValueStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun getString(key: String, defaultValue: String?): String? =
        prefs.getString(key, defaultValue)

    override fun getInt(key: String, defaultValue: Int): Int = prefs.getInt(key, defaultValue)

    override fun getLong(key: String, defaultValue: Long): Long = prefs.getLong(key, defaultValue)

    override fun getFloat(key: String, defaultValue: Float): Float = prefs.getFloat(key, defaultValue)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putString(key: String, value: String?) {
        if (value == null) prefs.edit().remove(key).apply() else prefs.edit().putString(key, value).apply()
    }

    override fun putInt(key: String, value: Int) = prefs.edit().putInt(key, value).apply()

    override fun putLong(key: String, value: Long) = prefs.edit().putLong(key, value).apply()

    override fun putFloat(key: String, value: Float) = prefs.edit().putFloat(key, value).apply()

    override fun putBoolean(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()

    override fun remove(key: String) = prefs.edit().remove(key).apply()
}

/** Android Keystore AES-GCM Token 加解密（沿用原 KugouSession 内的实现）。 */
class AndroidKeystoreTokenCipher : TokenCipher {
    override fun encrypt(plain: String): String? = runCatching {
        val key = getOrCreateKey() ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = cipher.iv + cipherBytes
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()

    override fun decrypt(encoded: String): String? = runCatching {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        if (bytes.size <= 12) return null
        val iv = bytes.copyOfRange(0, 12)
        val cipherBytes = bytes.copyOfRange(12, bytes.size)
        val key = getOrCreateKey() ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrNull()

    private fun getOrCreateKey(): java.security.Key? = runCatching {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        keyStore.getKey(KEY_ALIAS, null) ?: run {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generator.generateKey()
        }
    }.getOrNull()

    private companion object {
        const val KEY_ALIAS = "muvocal_session_aes"
    }
}

fun AppSettings(context: Context): AppSettings {
    val appContext = context.applicationContext
    return AppSettings(
        store = SharedPreferencesKeyValueStore(
            appContext.getSharedPreferences("muvocal_settings", Context.MODE_PRIVATE),
        ),
        defaultEinkDevice = EinkDetector.isEinkDevice(),
    )
}

fun KugouSession(context: Context): KugouSession {
    val appContext = context.applicationContext
    return KugouSession(
        store = SharedPreferencesKeyValueStore(
            appContext.getSharedPreferences("muvocal_kugou_session", Context.MODE_PRIVATE),
        ),
        tokenCipher = AndroidKeystoreTokenCipher(),
    )
}

fun AudioCacheManager(context: Context): AudioCacheManager {
    val appContext = context.applicationContext
    return AudioCacheManager(
        internalDir = appContext.filesDir,
        prefs = SharedPreferencesKeyValueStore(
            appContext.getSharedPreferences("muvocal_cache_prefs", Context.MODE_PRIVATE),
        ),
        internalLabel = "内部存储",
        externalDirsProvider = {
            val dirs = runCatching {
                appContext.getExternalFilesDirs(null)
                    .filterNotNull()
                    .drop(1) // 第 0 项为主存储（模拟内部存储），其余为外置储存卡
            }.getOrDefault(emptyList())
            dirs.mapIndexed { index, dir ->
                ExternalStorageDir(
                    label = if (dirs.size > 1) "外置储存卡 ${index + 1}" else "外置储存卡",
                    dir = dir,
                )
            }
        },
    )
}
