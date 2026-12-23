package android.media

import java.io.Closeable

/** A song's bytes from where the app has them: the shape the phone's streams are written in (ytm/YtmRange.kt). */
abstract class MediaDataSource : Closeable {
    /** Up to [size] bytes from [position] into [buffer]; how many, -1 past the end. */
    abstract fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int
    abstract fun getSize(): Long
}
