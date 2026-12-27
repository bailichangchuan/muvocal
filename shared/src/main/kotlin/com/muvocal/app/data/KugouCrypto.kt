package com.muvocal.app.data

import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

object KugouCrypto {
    const val LITE_APP_ID = "3116"
    const val LITE_CLIENT_VER = "11440"
    const val STANDARD_APP_ID = "1005"
    const val STANDARD_CLIENT_VER = "20489"
    const val WEB_APP_ID = "1005"
    const val SRC_APP_ID = "2919"

    fun md5(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun signWeb(params: Map<String, String>): String {
        val joined = params.keys.sorted().joinToString("") { key -> "$key=${params[key]}" }
        return md5("${KugouSecrets.WEB_SALT}$joined${KugouSecrets.WEB_SALT}")
    }

    fun signAndroid(params: Map<String, String>, data: String = "", lite: Boolean = false): String {
        val salt = if (lite) KugouSecrets.ANDROID_SALT_LITE else KugouSecrets.ANDROID_SALT_STANDARD
        val joined = params.keys.sorted().joinToString("") { key ->
            val value = params[key] ?: ""
            "$key=$value"
        }
        return md5("$salt$joined$data$salt")
    }

    fun signKey(
        hash: String,
        mid: String,
        userId: String,
        appId: String = STANDARD_APP_ID,
        lite: Boolean = false,
    ): String {
        val salt = if (lite) KugouSecrets.SIGN_KEY_SALT_LITE else KugouSecrets.SIGN_KEY_SALT_STANDARD
        return md5("$hash$salt$appId$mid${userId.ifBlank { "0" }}")
    }

    fun signParamsKey(
        data: String,
        appId: String = STANDARD_APP_ID,
        clientVer: String = STANDARD_CLIENT_VER,
        lite: Boolean = false,
    ): String {
        val salt = if (lite) KugouSecrets.ANDROID_SALT_LITE else KugouSecrets.ANDROID_SALT_STANDARD
        return md5("$appId$salt$clientVer$data")
    }

    fun rsaEncryptLite(json: String): String {
        val keyBytes = Base64.getDecoder().decode(KugouSecrets.LITE_RSA_PUBLIC_KEY)
        val publicKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes))
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        return cipher.doFinal(json.toByteArray(Charsets.UTF_8)).toHex()
    }

    fun aesEncryptBase64(plain: String, key: String, iv: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(iv.toByteArray(Charsets.UTF_8)),
        )
        return Base64.getEncoder().encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)))
    }

    fun aesDecryptBase64(cipherBase64: String, key: String, iv: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(iv.toByteArray(Charsets.UTF_8)),
        )
        val bytes = Base64.getMimeDecoder().decode(cipherBase64)
        return String(cipher.doFinal(bytes), Charsets.UTF_8)
    }

    fun playlistAesEncrypt(data: String): Pair<String, String> {
        val alphabet = "0123456789abcdefghijklmnopqrstuvwxyz"
        val key = (1..6).map { alphabet[Random.nextInt(alphabet.length)] }.joinToString("")
        val digest = md5(key)
        val aesKey = digest.substring(0, 16)
        val aesIv = digest.substring(16, 32)
        return key to aesEncryptBase64(data, aesKey, aesIv)
    }

    fun playlistAesDecrypt(base64: String, key: String): String {
        val digest = md5(key)
        return aesDecryptBase64(base64, digest.substring(0, 16), digest.substring(16, 32))
    }

    fun randomDfid(): String {
        val chars = "1234567890ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        return (1..24).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
