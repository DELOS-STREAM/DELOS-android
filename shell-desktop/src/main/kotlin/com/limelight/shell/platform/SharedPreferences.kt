package com.limelight.shell.platform

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

fun interface OnSharedPreferenceChangeListener {
    fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?)
}

/**
 * DELOS for Linux's preferences with Android's SharedPreferences API: one owner-only JSON file per name, written
 * atomically on apply/commit; listeners hear each changed key, as on Android.
 */
class SharedPreferences(private val file: File) {
    private val values: MutableMap<String, Any?> = load()
    private val listeners = java.util.concurrent.CopyOnWriteArraySet<OnSharedPreferenceChangeListener>()

    /** Kotlin callers write prefs.all, as on Android. */
    val all: Map<String, *> get() = synchronized(this) { HashMap(values) }
    @Synchronized fun contains(key: String): Boolean = values.containsKey(key)
    @Synchronized fun getString(key: String, def: String?): String? = values[key] as? String ?: def
    @Synchronized fun getInt(key: String, def: Int): Int = (values[key] as? Number)?.toInt() ?: def
    @Synchronized fun getLong(key: String, def: Long): Long = (values[key] as? Number)?.toLong() ?: def
    @Synchronized fun getFloat(key: String, def: Float): Float = (values[key] as? Number)?.toFloat() ?: def
    @Synchronized fun getBoolean(key: String, def: Boolean): Boolean = values[key] as? Boolean ?: def
    @Suppress("UNCHECKED_CAST")
    @Synchronized fun getStringSet(key: String, def: Set<String>?): Set<String>? = (values[key] as? Set<String>)?.toSet() ?: def

    fun edit(): SharedPreferencesEditor = SharedPreferencesEditor(this)
    fun registerOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener) { listeners += listener }
    fun unregisterOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener) { listeners -= listener }

    internal fun commit(changes: Map<String, Any?>, clear: Boolean): Boolean {
        val changed: List<String>
        synchronized(this) {
            if (clear) values.clear()
            changed = changes.keys.toList()
            for ((k, v) in changes) if (v == null) values.remove(k) else values[k] = v
            save()
        }
        changed.forEach { key -> listeners.forEach { it.onSharedPreferenceChanged(this, key) } }
        return true
    }

    private fun load(): MutableMap<String, Any?> {
        if (!file.isFile) return HashMap()
        val json = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return HashMap()
        val out = HashMap<String, Any?>()
        for (key in json.keySet()) {
            val entry = json.getJSONObject(key)
            out[key] = when (entry.getString("t")) {
                "s" -> entry.getString("v")
                "i" -> entry.getInt("v")
                "l" -> entry.getLong("v")
                "f" -> entry.getDouble("v").toFloat()
                "b" -> entry.getBoolean("v")
                "set" -> entry.getJSONArray("v").let { a -> (0 until a.length()).map(a::getString).toSet() }
                else -> null
            }
        }
        return out
    }

    private fun save() {
        val json = JSONObject()
        for ((k, v) in values) {
            val (t, value) = when (v) {
                is String -> "s" to v
                is Int -> "i" to v
                is Long -> "l" to v
                is Float -> "f" to v.toDouble()
                is Boolean -> "b" to v
                is Set<*> -> "set" to JSONArray(v.map { it.toString() })
                else -> continue
            }
            json.put(k, JSONObject().put("t", t).put("v", value))
        }
        file.parentFile.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.toString())
        runCatching { Files.setPosixFilePermissions(tmp.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")) }
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}

class SharedPreferencesEditor internal constructor(private val prefs: SharedPreferences) {
    private val changes = LinkedHashMap<String, Any?>()
    private var clear = false
    fun putString(key: String, value: String?) = apply { changes[key] = value }
    fun putInt(key: String, value: Int) = apply { changes[key] = value }
    fun putLong(key: String, value: Long) = apply { changes[key] = value }
    fun putFloat(key: String, value: Float) = apply { changes[key] = value }
    fun putBoolean(key: String, value: Boolean) = apply { changes[key] = value }
    fun putStringSet(key: String, value: Set<String>?) = apply { changes[key] = value?.toSet() }
    fun remove(key: String) = apply { changes[key] = null }
    fun clear() = apply { clear = true }
    fun commit(): Boolean = prefs.commit(changes, clear)
    fun apply() { prefs.commit(changes, clear) }
}
