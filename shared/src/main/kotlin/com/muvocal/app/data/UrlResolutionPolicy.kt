package com.muvocal.app.data

/**
 * 取流与 Token 平台匹配纯逻辑（不依赖 Android，可 JVM 单测）。
 *
 * 酷狗服务端会校验 token 归属平台与请求 appid 是否一致：3116 token 请求 appid=1005（或反之）
 * 会直接返回 error_code=20018，但这并不代表用户登录已过期。因此：
 * 1. 所有携带 token 的请求（歌单、历史、写歌单、搜索）必须使用 token 所属平台的 appid 与签名盐。
 * 2. /v5/url 只请求与 token 平台一致的端点，绝不跨平台回退，避免把跨平台 20018 误判为全局掉登录。
 */
object UrlResolutionPolicy {
    const val LITE_APP_ID = "3116"
    const val STANDARD_APP_ID = "1005"
    const val LITE_CLIENT_VER = "11440"
    const val STANDARD_CLIENT_VER = "20489"

    fun isLiteToken(tokenAppId: String): Boolean = tokenAppId == LITE_APP_ID

    fun appIdForToken(tokenAppId: String): String =
        if (isLiteToken(tokenAppId)) LITE_APP_ID else STANDARD_APP_ID

    fun clientVerForToken(tokenAppId: String): String =
        if (isLiteToken(tokenAppId)) LITE_CLIENT_VER else STANDARD_CLIENT_VER

    /** /v5/url 只尝试与 token 归属 appid 匹配的平台（true=lite，false=standard）。 */
    fun urlPlatformsToTry(tokenAppId: String): List<Boolean> = listOf(isLiteToken(tokenAppId))

    /** 网页兜底失败时保留主接口（/v5/url）的明确原因，不让 SSA 30020 覆盖版权/会员提示。 */
    fun mergeFallbackError(primaryError: String, fallbackError: String): String =
        primaryError.ifBlank { fallbackError }

    fun friendlyUrlError(code: Int, apiError: String, status: Int = 1): String = when {
        code == 20017 || code == 20018 -> "酷狗登录状态已失效（error_code=$code），请重新扫码登录"
        code == 35104 -> "该歌曲需要会员或受版权限制"
        code == 20028 -> "设备请求触发接口风控，请稍后重试"
        code == 20006 -> "接口签名验证未通过（20006）"
        code == 30020 -> "网页接口触发安全验证（30020），已忽略该兜底错误"
        apiError.isNotBlank() && apiError != "null" -> apiError
        code != 0 -> "接口返回错误（错误码 $code）"
        status != 1 -> "该歌曲暂无可用音源（版权或会员限制）"
        else -> "接口未下发音频地址"
    }
}
