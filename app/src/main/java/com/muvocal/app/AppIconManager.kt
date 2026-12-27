package com.muvocal.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * 启动图标背景色管理：通过切换 activity-alias 实现应用内自定义桌面图标背景色。
 */
object AppIconManager {
    const val MODE_THEME = "theme"

    /** 图标背景色模式（含跟随主题色） */
    val MODES = listOf("theme", "blue", "purple", "orange", "green", "pink", "teal", "dark")

    private val ALIAS_BY_MODE = mapOf(
        "blue" to "IconBlue",
        "purple" to "IconPurple",
        "orange" to "IconOrange",
        "green" to "IconGreen",
        "pink" to "IconPink",
        "teal" to "IconTeal",
        "dark" to "IconDark",
    )

    fun normalize(mode: String): String = if (mode in MODES) mode else MODE_THEME

    /** 把“跟随主题色”解析为具体颜色；封面取色回退为经典蓝 */
    fun resolveColorMode(iconMode: String, themeColorMode: String): String {
        val normalizedIcon = normalize(iconMode)
        if (normalizedIcon != MODE_THEME) return normalizedIcon
        return when (themeColorMode) {
            "purple", "orange", "green", "pink", "teal" -> themeColorMode
            else -> "blue"
        }
    }

    /**
     * 应用桌面图标背景色；返回当前生效的颜色模式。
     * 仅在目标 alias 尚未生效时切换，避免每次启动都触发桌面刷新。
     */
    fun apply(context: Context, iconMode: String, themeColorMode: String): String {
        val colorMode = resolveColorMode(iconMode, themeColorMode)
        val targetAlias = ALIAS_BY_MODE[colorMode] ?: "IconBlue"
        val pm = context.packageManager
        val pkg = context.packageName
        val target = ComponentName(pkg, "$pkg.$targetAlias")
        val enabledAliases = ALIAS_BY_MODE.values.filter { alias ->
            val state = runCatching {
                pm.getComponentEnabledSetting(ComponentName(pkg, "$pkg.$alias"))
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        if (enabledAliases.size == 1 && enabledAliases.first() == targetAlias) return colorMode
        // 先启用目标别名，再禁用其他别名，避免桌面短暂没有任何入口
        runCatching {
            pm.setComponentEnabledSetting(
                target,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        ALIAS_BY_MODE.values.filter { it != targetAlias }.forEach { alias ->
            runCatching {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, "$pkg.$alias"),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
        return colorMode
    }
}
