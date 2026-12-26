package com.alideniz.adtmusic.platform

import java.io.File
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * SharedPreferences'ın masaüstü karşılığı: ayarları tek bir .properties dosyasında tutar.
 * Yazma işlemleri arka planda, sırayla yapılır. Android kodunun `prefs.edit().putX().apply()`
 * kalıbı da aynen çalışır.
 */
class PrefStore(private val file: File) {
    private val props = Properties()

    init {
        runCatching { if (file.exists()) file.inputStream().use { props.load(it) } }
    }

    @Synchronized fun getString(key: String, def: String?): String? = props.getProperty(key) ?: def
    fun getBoolean(key: String, def: Boolean): Boolean = getString(key, null)?.toBooleanStrictOrNull() ?: def
    fun getInt(key: String, def: Int): Int = getString(key, null)?.toIntOrNull() ?: def
    fun getLong(key: String, def: Long): Long = getString(key, null)?.toLongOrNull() ?: def
    fun getFloat(key: String, def: Float): Float = getString(key, null)?.toFloatOrNull() ?: def
    @Synchronized fun contains(key: String): Boolean = props.containsKey(key)
    @Synchronized fun getStringSet(key: String, def: Set<String>?): Set<String>? =
        props.getProperty(key)?.let { v -> if (v.isEmpty()) emptySet() else v.split('\u001F').toSet() } ?: def
    @Synchronized fun all(): Map<String, String> = props.stringPropertyNames().associateWith { props.getProperty(it) }

    @Synchronized fun put(key: String, value: Any) {
        props.setProperty(key, value.toString())
        persist()
    }

    @Synchronized fun remove(key: String) {
        props.remove(key)
        persist()
    }

    private fun persist() {
        val snapshot = Properties().also { it.putAll(props) }
        writer.execute {
            runCatching {
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.outputStream().use { snapshot.store(it, "ADT Music") }
                if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
            }
        }
    }

    fun edit(): Editor = Editor()

    inner class Editor {
        private val ops = ArrayList<Pair<String, Any?>>()
        private var clear = false
        fun putString(k: String, v: String?) = apply { ops += k to v }
        fun putLong(k: String, v: Long) = apply { ops += k to v }
        fun putInt(k: String, v: Int) = apply { ops += k to v }
        fun putBoolean(k: String, v: Boolean) = apply { ops += k to v }
        fun putFloat(k: String, v: Float) = apply { ops += k to v }
        fun putStringSet(k: String, v: Set<String>?) = apply { ops += k to v?.joinToString("\u001F") }
        fun remove(k: String) = apply { ops += k to null }
        fun clear() = apply { clear = true }
        fun apply() {
            synchronized(this@PrefStore) {
                if (clear) props.clear()
                ops.forEach { (k, v) -> if (v == null) props.remove(k) else props.setProperty(k, v.toString()) }
                persist()
            }
        }
        fun commit(): Boolean { apply(); return true }
    }

    companion object {
        private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "adt-prefs").apply { isDaemon = true } }
        private val stores = ConcurrentHashMap<String, PrefStore>()
        /** Bekleyen yazmaların bitmesini bekler (uygulama kapanmadan önce). */
        fun flush() { runCatching { writer.submit {}.get(2, java.util.concurrent.TimeUnit.SECONDS) } }
        fun named(dir: File, name: String): PrefStore = stores.getOrPut(name) { PrefStore(File(dir, "$name.properties")) }
    }
}

/** Android'deki Context.getSharedPreferences karşılığı. */
fun Context.getSharedPreferences(name: String, @Suppress("UNUSED_PARAMETER") mode: Int = 0): PrefStore =
    PrefStore.named(filesDir, name)

/** android.util.Base64 karşılığı (yalnızca NO_WRAP kullanılır). */
object Base64 {
    const val NO_WRAP = 2
    const val DEFAULT = 0
    fun encodeToString(bytes: ByteArray, @Suppress("UNUSED_PARAMETER") flags: Int): String = java.util.Base64.getEncoder().encodeToString(bytes)
    fun decode(s: String, @Suppress("UNUSED_PARAMETER") flags: Int): ByteArray = java.util.Base64.getMimeDecoder().decode(s)
}
