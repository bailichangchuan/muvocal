package com.muvocal.app.data

import java.math.BigInteger
import java.util.UUID
import kotlin.random.Random

/**
 * Token 加解密抽象：Android 端使用 Keystore AES-GCM，Windows 端使用 DPAPI。
 * 返回 null 表示平台加密不可用。
 */
interface TokenCipher {
    fun encrypt(plain: String): String?
    fun decrypt(encoded: String): String?
}

class KugouSession(
    private val store: KeyValueStore,
    private val tokenCipher: TokenCipher,
) {
    val guid: String
        get() = store.getString(KEY_GUID, null) ?: UUID.randomUUID().toString().also {
            store.putString(KEY_GUID, it)
        }

    val mid: String
        get() = store.getString(KEY_MID, null) ?: BigInteger(KugouCrypto.md5(guid), 16).toString().also {
            store.putString(KEY_MID, it)
        }

    val dev: String
        get() = store.getString(KEY_DEV, null) ?: run {
            val chars = "1234567890ABCDEFGHIJKLMNOPQRSTUVWXYZ"
            (1..10).map { chars[Random.nextInt(chars.length)] }.joinToString("").also {
                store.putString(KEY_DEV, it)
            }
        }

    var dfid: String
        get() = store.getString(KEY_DFID, "") ?: ""
        set(value) = store.putString(KEY_DFID, value)

    var token: String
        get() {
            val encrypted = store.getString(KEY_TOKEN_ENC, null)
            if (!encrypted.isNullOrBlank()) {
                tokenCipher.decrypt(encrypted)?.let { return it }
            }
            val plain = store.getString(KEY_TOKEN, "") ?: ""
            if (plain.isNotBlank()) {
                tokenCipher.encrypt(plain)?.let { enc ->
                    store.putString(KEY_TOKEN_ENC, enc)
                    store.remove(KEY_TOKEN)
                }
            }
            return plain
        }
        set(value) {
            if (value.isBlank()) {
                store.remove(KEY_TOKEN)
                store.remove(KEY_TOKEN_ENC)
                return
            }
            val encrypted = tokenCipher.encrypt(value)
            if (encrypted != null) {
                store.putString(KEY_TOKEN_ENC, encrypted)
                store.remove(KEY_TOKEN)
            } else {
                store.putString(KEY_TOKEN, value)
                store.remove(KEY_TOKEN_ENC)
            }
        }

    var userId: String
        get() = store.getString(KEY_USER_ID, "0") ?: "0"
        set(value) = store.putString(KEY_USER_ID, value)

    var nickname: String
        get() = store.getString(KEY_NICKNAME, "") ?: ""
        set(value) = store.putString(KEY_NICKNAME, value)

    val isLoggedIn: Boolean
        get() = token.isNotBlank() && userId.isNotBlank() && userId != "0"

    var tokenAppId: String
        get() = store.getString(KEY_TOKEN_APP_ID, "1005") ?: "1005"
        set(value) = store.putString(KEY_TOKEN_APP_ID, value)

    fun saveLogin(token: String, userId: String, tokenAppId: String = "1005") {
        this.token = token
        this.userId = userId
        this.tokenAppId = tokenAppId
    }

    fun logout() {
        token = ""
        userId = "0"
        nickname = ""
        tokenAppId = "1005"
    }

    private companion object {
        const val KEY_GUID = "guid"
        const val KEY_MID = "mid"
        const val KEY_DEV = "dev"
        const val KEY_DFID = "dfid"
        const val KEY_TOKEN = "token"
        const val KEY_TOKEN_ENC = "token_enc"
        const val KEY_USER_ID = "user_id"
        const val KEY_NICKNAME = "nickname"
        const val KEY_TOKEN_APP_ID = "token_app_id"
    }
}
