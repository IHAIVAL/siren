package com.mocharealm.accompanist.lyrics.ui.internal.rendering

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLine
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLyrics
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedRow
import com.mocharealm.accompanist.lyrics.ui.internal.diagnostics.traceLyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Line rasters are prepared on demand and retained in a bounded, viewport-friendly cache. */
internal class LyricsRenderResources(
    prepared: PreparedLyrics,
    color: Color,
    private val density: Density,
    private val direction: LayoutDirection,
) {
    var paints by mutableStateOf(RowPaints(color))
        private set
    val color get() = paints.phoneticColor

    private val rasters: Map<PreparedLine, MutableState<PreparedLineRaster?>> =
        prepared.allLines.associateWith { mutableStateOf(null) }
    private val rows = prepared.allLines.flatMap { it.rows }.associateWith { RowRenderState(it) }
    private val rasterMutex = Mutex()
    private val cacheLock = LyricsResourceLock()
    private val rasterizationLock = LyricsResourceLock()
    private val displayUnitCache = DisplayUnitRasterCache()
    private val retainedLines = mutableMapOf<PreparedLine, Int>()
    private val recentlyUsed = mutableListOf<PreparedLine>()
    private val rasterBytes = mutableMapOf<PreparedLine, Long>()
    private var cachedBytes = 0L
    /** (Siren 3.15.0) The page stands hidden ([letGo] leaves it nothing); closed: its page is gone, nothing is kept any more. */
    @Volatile var hidden = false
    private var closed = false

    init { com.mocharealm.accompanist.lyrics.ui.LyricsHooks.pages.add(this) }
    /**
     * (Siren 2.0.3 R1) The texture warm-up window ([LyricsTexturePrefetch]): never evicted while it is the window, and the
     * budget grows to hold it half again. 2.0.2 kept 24 lines / 16 MB while the window held 8 lines of ~2.4 MB: warmed
     * lines were evicted before they were drawn and made again at every line advance.
     */
    private var warmLines: Set<PreparedLine> = emptySet()
    /** Lines drawn at least once since they were made (a line evicted before it was drawn is counted, R4). */
    private val drawnLines = mutableSetOf<PreparedLine>()
    /** (R3) When the last raster was published, System.nanoTime: one line's pages a frame reach the screen. */
    @Volatile private var lastPublishNs = 0L

    fun rasterState(line: PreparedLine): State<PreparedLineRaster?> = rasters.getValue(line)

    fun updateColor(color: Color) {
        if (this.color != color) paints = RowPaints(color)
    }

    /** Synchronous compatibility path for renderer-level callers; UI rendering uses prepareRaster. */
    fun raster(line: PreparedLine): PreparedLineRaster {
        val color = this.color
        val cached = cacheLock.withLock { cachedRaster(line, color) }
        if (cached != null) return cached
        val raster = rasterizationLock.withLock {
            prepareLineRaster(line, color, density, direction, displayUnitCache)
        }
        return publishRaster(line, color, raster)
    }

    suspend fun prepareRaster(line: PreparedLine, color: Color = this.color): PreparedLineRaster = rasterMutex.withLock {
        val cached = cacheLock.withLock { cachedRaster(line, color) }
        if (cached != null) return@withLock traceLyrics("Lyrics.rasterLineCacheHit") { cached }
        val raster = withContext(Dispatchers.Default) {
            rasterizationLock.withLock {
                traceLyrics("Lyrics.rasterizeLine") {
                    prepareLineRaster(line, color, density, direction, displayUnitCache)
                }.also {
                    // (Siren, 2.0.1 b69 L4 (a): how many lines were rasterized and how big, for the frame report)
                    com.mocharealm.accompanist.lyrics.ui.LyricsHooks.rasterized.incrementAndGet()
                    com.mocharealm.accompanist.lyrics.ui.LyricsHooks.rasterBytes.addAndGet(it.byteCount)
                }
            }
        }
        // (Siren 2.0.3 R3, user "가사 끌어내려서 타임스탬프 이동 직후 버벅임": after a seek 8+ lines were published in
        // a few frames and all their pages went up to the GPU in one frame; now one line a frame, shown as it arrives)
        val frameClock = kotlin.coroutines.coroutineContext[androidx.compose.runtime.MonotonicFrameClock]
        if (frameClock != null && System.nanoTime() - lastPublishNs < PUBLISH_GAP_NS) frameClock.withFrameNanos { }
        lastPublishNs = System.nanoTime()
        publishRaster(line, color, raster)
    }

    /** (R1) The lines the warm-up window holds now: kept until the window moves past them. */
    fun warm(lines: Collection<PreparedLine>) = cacheLock.withLock {
        warmLines = lines.toSet()
        trim()
    }

    private fun cachedRaster(line: PreparedLine, color: Color): PreparedLineRaster? =
        rasters.getValue(line).value?.takeIf { it.matches(color) }?.also { touch(line) }

    private fun publishRaster(line: PreparedLine, color: Color, raster: PreparedLineRaster): PreparedLineRaster =
        cacheLock.withLock {
            cachedRaster(line, color) ?: raster.also {
                if (!closed && it.matches(this.color)) store(line, it)
            }
        }

    fun retain(line: PreparedLine) = cacheLock.withLock {
        retainedLines[line] = (retainedLines[line] ?: 0) + 1
        drawnLines.add(line)
        touch(line)
    }

    fun release(line: PreparedLine) = cacheLock.withLock {
        val count = retainedLines[line] ?: return@withLock
        if (count <= 1) retainedLines.remove(line) else retainedLines[line] = count - 1
        trim()
    }

    private fun touch(line: PreparedLine) {
        recentlyUsed.remove(line)
        recentlyUsed.add(line)
    }

    private fun store(line: PreparedLine, raster: PreparedLineRaster) {
        val state = rasters.getValue(line)
        rasterBytes.put(line, raster.byteCount)?.let { hold(-it) }
        hold(raster.byteCount)
        state.value = raster
        touch(line)
        trim()
    }

    private fun trim() {
        val gone = RasterCachePolicy.evict(recentlyUsed, rasterBytes, cachedBytes, warmLines, Int.MAX_VALUE, RasterCachePolicy.MAX_BYTES) {
            (retainedLines[it] ?: 0) > 0
        }
        for (line in gone) {
            drop(line)
            if (!drawnLines.remove(line)) com.mocharealm.accompanist.lyrics.ui.LyricsHooks.evictedUnused.incrementAndGet()
        }
    }

    private fun drop(line: PreparedLine) {
        recentlyUsed.remove(line)
        rasters.getValue(line).value = null
        rasterBytes.remove(line)?.let { hold(-it) }
    }

    private fun hold(bytes: Long) {
        cachedBytes += bytes
        com.mocharealm.accompanist.lyrics.ui.LyricsHooks.heldBytes.addAndGet(bytes)
    }

    /** (Siren 3.15.0) The system wants memory ([com.mocharealm.accompanist.lyrics.ui.LyricsHooks.letGo]). */
    fun letGo() = cacheLock.withLock {
        for (line in recentlyUsed.toList()) if (hidden || (retainedLines[line] ?: 0) == 0) drop(line)
    }

    /** (Siren 3.15.0) Its page is on screen or kept ready: what is made is held. */
    fun open() = cacheLock.withLock { closed = false }

    /** (Siren 3.15.0) Its page is gone (another song, another size): all it held goes at once, not when it is next looked at. */
    fun close() = cacheLock.withLock {
        closed = true
        warmLines = emptySet()
        for (line in recentlyUsed.toList()) drop(line)
        drawnLines.clear()
    }

    /** (Siren, 12-25) It holds the picture of a line at least. */
    val pictured: Boolean get() = cacheLock.withLock { rasterBytes.isNotEmpty() }

    fun row(row: PreparedRow): RowRenderState = rows.getValue(row)

    /** (Siren 2.0.3) What the self test reads: the warm window's size and the cache now. */
    internal fun cacheLine(): String = cacheLock.withLock {
        "warm ${warmLines.size}, cached ${recentlyUsed.size} lines (${cachedBytes / 1_000_000} MB)"
    }

    private companion object {
        /** (R3) Two publishes closer than this wait for the next frame. */
        const val PUBLISH_GAP_NS = 12_000_000L
    }
}

/**
 * (Siren 2.0.3 R1) Which cached line rasters go: the least recently used first, never one on screen ([pinned]) or in the
 * warm-up window ([warm]), until the cache is within [maxLines] lines and [maxBytes] bytes, both grown to hold the window
 * half again (2.0.2: 24 lines / 16 MB against a window of 8 lines at ~2.4 MB each, so warmed lines went before they were
 * drawn and were made again at every line advance).
 */
internal object RasterCachePolicy {
    /**
     * (Siren 3.15.0, frame record of 3.13.0: the lyrics page stays between openings) What a page may hold of line
     * pictures: bytes, not lines, one being 0.9–1.6 MB on a cover screen and up to 2.4 MB on a large one. A screen of
     * lines and the warm-up's six ahead are 9–14 lines; this holds them and as many sung ones behind them, for a finger
     * that goes back. Lines on screen and the warm-up's window stay whatever they weigh ([evict]).
     */
    const val MAX_BYTES = 24L * 1024 * 1024

    fun <T> evict(order: List<T>, bytes: Map<T, Long>, total: Long, warm: Set<T>, maxLines: Int, maxBytes: Long, pinned: (T) -> Boolean): List<T> {
        var warmBytes = 0L
        for (l in warm) warmBytes += bytes[l] ?: 0L
        val lineCap = maxOf(maxLines, warm.size * 3 / 2)
        val byteCap = maxOf(maxBytes, warmBytes * 3 / 2)
        var lines = order.size
        var held = total
        val out = ArrayList<T>()
        for (l in order) {
            if (lines <= lineCap && held <= byteCap) break
            if (pinned(l) || l in warm) continue
            out += l
            lines--
            held -= bytes[l] ?: 0L
        }
        return out
    }
}
