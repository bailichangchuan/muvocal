package com.muvocal.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlResolutionPolicyTest {

    @Test
    fun tokenPlatformMapping_matchesAppIdAndClientVer() {
        assertTrue(UrlResolutionPolicy.isLiteToken("3116"))
        assertFalse(UrlResolutionPolicy.isLiteToken("1005"))
        assertFalse(UrlResolutionPolicy.isLiteToken(""))
        assertFalse(UrlResolutionPolicy.isLiteToken("3116 "))

        assertEquals("3116", UrlResolutionPolicy.appIdForToken("3116"))
        assertEquals("11440", UrlResolutionPolicy.clientVerForToken("3116"))
        assertEquals("1005", UrlResolutionPolicy.appIdForToken("1005"))
        assertEquals("20489", UrlResolutionPolicy.clientVerForToken("1005"))
    }

    @Test
    fun urlPlatformsToTry_neverFallsBackAcrossPlatforms() {
        assertEquals(listOf(true), UrlResolutionPolicy.urlPlatformsToTry("3116"))
        assertEquals(listOf(false), UrlResolutionPolicy.urlPlatformsToTry("1005"))
        assertEquals(listOf(false), UrlResolutionPolicy.urlPlatformsToTry(""))
    }

    @Test
    fun mergeFallbackError_preservesVipOrCopyrightReasonOverWeb30020() {
        val vipReason = "该歌曲暂无可用音源（版权或会员限制）"
        val webSsaError = "接口返回错误（错误码 30020）"
        assertEquals(vipReason, UrlResolutionPolicy.mergeFallbackError(vipReason, webSsaError))
        assertEquals(webSsaError, UrlResolutionPolicy.mergeFallbackError("", webSsaError))
    }

    @Test
    fun friendlyUrlError_handlesAuthVipAndSsaCodes() {
        assertEquals(
            "酷狗登录状态已失效（error_code=20018），请重新扫码登录",
            UrlResolutionPolicy.friendlyUrlError(20018, "登录信息失效"),
        )
        assertEquals("该歌曲需要会员或受版权限制", UrlResolutionPolicy.friendlyUrlError(35104, ""))
        assertEquals(
            "网页接口触发安全验证（30020），已忽略该兜底错误",
            UrlResolutionPolicy.friendlyUrlError(30020, ""),
        )
        // apiError 非空时保持接口原始说明，未下发 URL 时提示版权/会员
        assertEquals("版权限制", UrlResolutionPolicy.friendlyUrlError(0, "版权限制", status = 2))
        assertEquals(
            "该歌曲暂无可用音源（版权或会员限制）",
            UrlResolutionPolicy.friendlyUrlError(0, "", status = 2),
        )
        assertEquals("接口未下发音频地址", UrlResolutionPolicy.friendlyUrlError(0, "", status = 1))
    }
}
