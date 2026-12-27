package com.muvocal.app.data

/**
 * 平台无关的键值存储抽象：Android 端由 SharedPreferences 实现，Windows 桌面端由 JSON 文件实现。
 */
interface KeyValueStore {
    fun getString(key: String, defaultValue: String? = null): String?
    fun getInt(key: String, defaultValue: Int = 0): Int
    fun getLong(key: String, defaultValue: Long = 0L): Long
    fun getFloat(key: String, defaultValue: Float = 0f): Float
    fun getBoolean(key: String, defaultValue: Boolean = false): Boolean
    fun putString(key: String, value: String?)
    fun putInt(key: String, value: Int)
    fun putLong(key: String, value: Long)
    fun putFloat(key: String, value: Float)
    fun putBoolean(key: String, value: Boolean)
    fun remove(key: String)
}
