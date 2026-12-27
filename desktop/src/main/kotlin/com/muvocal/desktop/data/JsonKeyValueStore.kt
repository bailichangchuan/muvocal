package com.muvocal.desktop.data

import com.muvocal.app.data.KeyValueStore
import org.json.JSONObject
import java.io.File

/**
 * 基于 JSON 文件的线程安全键值存储：每次写入通过「临时文件 + 替换」原子落盘。
 */
class JsonKeyValueStore(private val file: File) : KeyValueStore {
    private val lock = Any()
    private val data = LinkedHashMap<String, Any>()

    init {
        load()
    }

    private fun load() {
        runCatching {
            if (file.isFile) {
                val obj = JSONObject(file.readText(Charsets.UTF_8).removePrefix("\uFEFF"))
                for (key in obj.keys()) {
                    data[key] = obj.get(key)
                }
            }
        }
    }

    private fun persist() {
        runCatching {
            file.parentFile?.mkdirs()
            val obj = JSONObject()
            data.forEach { (key, value) -> obj.put(key, value) }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(obj.toString(2), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }
    }

    override fun getString(key: String, defaultValue: String?): String? = synchronized(lock) {
        (data[key] as? String) ?: defaultValue
    }

    override fun getInt(key: String, defaultValue: Int): Int = synchronized(lock) {
        (data[key] as? Number)?.toInt() ?: defaultValue
    }

    override fun getLong(key: String, defaultValue: Long): Long = synchronized(lock) {
        (data[key] as? Number)?.toLong() ?: defaultValue
    }

    override fun getFloat(key: String, defaultValue: Float): Float = synchronized(lock) {
        (data[key] as? Number)?.toFloat() ?: defaultValue
    }

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = synchronized(lock) {
        (data[key] as? Boolean) ?: defaultValue
    }

    override fun putString(key: String, value: String?) = synchronized(lock) {
        if (value == null) data.remove(key) else data[key] = value
        persist()
    }

    override fun putInt(key: String, value: Int) = synchronized(lock) {
        data[key] = value
        persist()
    }

    override fun putLong(key: String, value: Long) = synchronized(lock) {
        data[key] = value
        persist()
    }

    override fun putFloat(key: String, value: Float) = synchronized(lock) {
        data[key] = value
        persist()
    }

    override fun putBoolean(key: String, value: Boolean) = synchronized(lock) {
        data[key] = value
        persist()
    }

    override fun remove(key: String) = synchronized(lock) {
        data.remove(key)
        persist()
    }
}
