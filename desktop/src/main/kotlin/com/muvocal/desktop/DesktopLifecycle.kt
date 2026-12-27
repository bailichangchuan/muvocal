package com.muvocal.desktop

/**
 * 桌面应用退出回调：由 Main 在 application 作用域内注册，供设置页卸载等场景请求优雅退出。
 */
object DesktopLifecycle {
    @Volatile
    var exitApplication: (() -> Unit)? = null
}
