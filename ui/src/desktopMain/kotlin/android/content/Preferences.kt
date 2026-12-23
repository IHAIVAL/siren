package android.content

import java.io.File
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

/** Android's SharedPreferences: small settings by name. */
interface SharedPreferences {
    val all: Map<String, *>
    fun getString(key: String, defValue: String?): String?
    fun getStringSet(key: String, defValues: Set<String>?): Set<String>?
    fun getInt(key: String, defValue: Int): Int
    fun getLong(key: String, defValue: Long): Long
    fun getFloat(key: String, defValue: Float): Float
    fun getBoolean(key: String, defValue: Boolean): Boolean
    fun contains(key: String): Boolean
    fun edit(): Editor
    fun registerOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener)
    fun unregisterOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener)

    fun interface OnSharedPreferenceChangeListener { fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) }

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putStringSet(key: String, values: Set<String>?): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        fun apply()
        fun commit(): Boolean
    }
}

/**
 * [SharedPreferences] kept in one JSON [file] (null: in memory only), each value with its kind, as Android's own file has.
 * Written off the calling thread, to a second file that then takes the first one's place, so a crash never leaves half.
 */
class FilePreferences(private val file: File?) : SharedPreferences {
    private val lock = Any()
    private var map: Map<String, Any> = file?.takeIf { it.isFile }?.let { runCatching { read(it.readText()) }.getOrNull() } ?: emptyMap()
    private val listeners = CopyOnWriteArraySet<SharedPreferences.OnSharedPreferenceChangeListener>()

    private inline fun <reified T> get(key: String): T? = synchronized(lock) { map[key] }?.let { it as T }
    override val all: Map<String, *> get() = synchronized(lock) { map }
    override fun getString(key: String, defValue: String?): String? = get<String>(key) ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? = get<Set<*>>(key) as Set<String>? ?: defValues
    override fun getInt(key: String, defValue: Int): Int = get(key) ?: defValue
    override fun getLong(key: String, defValue: Long): Long = get(key) ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = get(key) ?: defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = get(key) ?: defValue
    override fun contains(key: String): Boolean = synchronized(lock) { key in map }
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) { listeners += listener }
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) { listeners -= listener }
    override fun edit(): SharedPreferences.Editor = Edit()

    private inner class Edit : SharedPreferences.Editor {
        private val put = LinkedHashMap<String, Any?>()
        private var clear = false
        private fun set(key: String, v: Any?) = apply { put[key] = v }
        override fun putString(key: String, value: String?) = set(key, value)
        override fun putStringSet(key: String, values: Set<String>?) = set(key, values?.toSet())
        override fun putInt(key: String, value: Int) = set(key, value)
        override fun putLong(key: String, value: Long) = set(key, value)
        override fun putFloat(key: String, value: Float) = set(key, value)
        override fun putBoolean(key: String, value: Boolean) = set(key, value)
        override fun remove(key: String) = set(key, null)
        override fun clear() = apply { clear = true }
        override fun apply() { change() }
        override fun commit(): Boolean {
            change()
            return file == null || runCatching { writer.submit {}.get(); file.isFile }.getOrDefault(false)
        }

        private fun change() {
            val changed = synchronized(lock) {
                val was = map
                val now = if (clear) LinkedHashMap() else LinkedHashMap(was)
                for ((k, v) in put) if (v == null) now.remove(k) else now[k] = v
                map = now
                (was.keys + now.keys).filter { was[it] != now[it] }
            }
            put.clear(); clear = false
            if (changed.isEmpty() && file?.isFile != false) return
            save()
            changed.forEach { k -> listeners.forEach { it.onSharedPreferenceChanged(this@FilePreferences, k) } }
        }
    }

    private fun save() {
        val f = file ?: return
        writer.execute {
            runCatching {
                f.parentFile?.mkdirs()
                val next = File(f.path + ".new")
                next.writeText(text(synchronized(lock) { map }))
                // (Windows refuses while another program, such as a virus scanner, has the file open: that is over soon)
                for (more in 20 downTo 0) try {
                    java.nio.file.Files.move(next.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                    break
                } catch (e: java.io.IOException) { if (more == 0) throw e; Thread.sleep(50) }
            }
        }
    }

    private companion object {
        /** One writer for all files, so writes keep their order. */
        val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-prefs").apply { isDaemon = true } }.also { w ->
            // (what was set last is on disk when the app goes)
            Runtime.getRuntime().addShutdownHook(Thread { w.shutdown(); w.awaitTermination(3, java.util.concurrent.TimeUnit.SECONDS) })
        }

        fun text(m: Map<String, Any>): String = JSONObject().also { o ->
            for ((k, v) in m) o.put(k, when (v) {
                is Set<*> -> JSONArray().put("set").also { a -> v.forEach { a.put(it) } }
                is Int -> JSONArray().put("int").put(v)
                is Long -> JSONArray().put("long").put(v)
                is Float -> JSONArray().put("float").put(v.toString())
                is Boolean -> JSONArray().put("boolean").put(v)
                else -> JSONArray().put("string").put(v)
            })
        }.toString()

        fun read(s: String): Map<String, Any> {
            val o = JSONObject(s)
            return o.keys().asSequence().associateWith { k ->
                val a = o.getJSONArray(k)
                when (a.getString(0)) {
                    "set" -> (1 until a.length()).map { a.getString(it) }.toSet()
                    "int" -> a.getInt(1)
                    "long" -> a.getLong(1)
                    "float" -> a.getString(1).toFloat()
                    "boolean" -> a.getBoolean(1)
                    else -> a.getString(1)
                }
            }
        }
    }
}
