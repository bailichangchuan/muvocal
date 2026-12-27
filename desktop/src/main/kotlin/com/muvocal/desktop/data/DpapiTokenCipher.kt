package com.muvocal.desktop.data

import com.muvocal.app.data.TokenCipher
import com.sun.jna.platform.win32.Crypt32Util
import java.util.Base64

/**
 * Windows DPAPI Token 加解密：密文与当前 Windows 用户绑定，禁止明文落盘。
 * 非 Windows 平台或调用失败时返回 null（由 KugouSession 的既有约定兜底）。
 */
class DpapiTokenCipher : TokenCipher {
    override fun encrypt(plain: String): String? = runCatching {
        val bytes = Crypt32Util.cryptProtectData(plain.toByteArray(Charsets.UTF_8), CRYPTPROTECT_UI_FORBIDDEN)
        Base64.getEncoder().encodeToString(bytes)
    }.getOrNull()

    override fun decrypt(encoded: String): String? = runCatching {
        val bytes = Base64.getDecoder().decode(encoded)
        String(Crypt32Util.cryptUnprotectData(bytes, CRYPTPROTECT_UI_FORBIDDEN), Charsets.UTF_8)
    }.getOrNull()

    private companion object {
        const val CRYPTPROTECT_UI_FORBIDDEN = 0x1
    }
}
