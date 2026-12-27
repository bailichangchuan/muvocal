package com.muvocal.app.data

import java.util.logging.Level
import java.util.logging.Logger

/**
 * 共享层轻量日志：不依赖 android.util.Log，Android 与 Windows 桌面均可用。
 */
object MvLog {
    private val logger: Logger = Logger.getLogger("MuVocal")

    fun d(tag: String, message: String) {
        logger.log(Level.FINE, "[$tag] $message")
    }

    fun i(tag: String, message: String) {
        logger.log(Level.INFO, "[$tag] $message")
    }

    fun w(tag: String, message: String) {
        logger.log(Level.WARNING, "[$tag] $message")
    }

    fun w(tag: String, message: String, throwable: Throwable?) {
        logger.log(Level.WARNING, "[$tag] $message", throwable)
    }
}
