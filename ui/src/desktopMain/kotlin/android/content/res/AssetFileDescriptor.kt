package android.content.res

/** Android's AssetFileDescriptor, for the one thing asked of it here: how long a file is. */
class AssetFileDescriptor internal constructor(val length: Long) : AutoCloseable {
    override fun close() {}
}
