package android.util

/** Android's LruCache: at most [maxSize] (counted by [sizeOf]), the longest unused gone first. */
open class LruCache<K : Any, V : Any>(private val maxSize: Int) {
    private val map = LinkedHashMap<K, V>(0, 0.75f, true)
    private var size = 0

    protected open fun sizeOf(key: K, value: V): Int = 1
    protected open fun create(key: K): V? = null
    protected open fun entryRemoved(evicted: Boolean, key: K, oldValue: V, newValue: V?) {}

    fun get(key: K): V? {
        synchronized(this) { map[key] }?.let { return it }
        val made = create(key) ?: return null
        synchronized(this) { map[key]?.let { return it } }
        put(key, made)
        return made
    }

    fun put(key: K, value: V): V? {
        val old = synchronized(this) {
            size += sizeOf(key, value)
            map.put(key, value)?.also { size -= sizeOf(key, it) }
        }
        if (old != null) entryRemoved(false, key, old, value)
        trimToSize(maxSize)
        return old
    }

    fun remove(key: K): V? {
        val old = synchronized(this) { map.remove(key)?.also { size -= sizeOf(key, it) } }
        if (old != null) entryRemoved(false, key, old, null)
        return old
    }

    fun trimToSize(max: Int) {
        while (true) {
            val e = synchronized(this) {
                if (size <= max) return
                val first = map.entries.firstOrNull() ?: return
                val kv = first.key to first.value
                map.remove(kv.first)
                size -= sizeOf(kv.first, kv.second)
                kv
            }
            entryRemoved(true, e.first, e.second, null)
        }
    }

    fun evictAll() = trimToSize(-1)
    @Synchronized fun size(): Int = size
    fun maxSize(): Int = maxSize
    @Synchronized fun snapshot(): Map<K, V> = LinkedHashMap(map)
}
