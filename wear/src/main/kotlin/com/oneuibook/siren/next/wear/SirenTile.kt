package com.oneuibook.siren.next.wear

import android.content.Context
import android.os.SystemClock
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.LayoutElementBuilders.Layout
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.EventBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.oneuibook.siren.next.watch.WatchAsk
import com.oneuibook.siren.next.watch.WatchNow
import com.oneuibook.siren.next.watch.WatchPicture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Siren's tile (docs/WATCH_PLAN.md 2). It asks the phone when it comes into view and when a button is tapped, once each
 * time ([Glance]); it sets no interval and no alarm, so on a watch nobody looks at it does nothing.
 */
class SirenTile : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val memo by lazy { TileMemo(applicationContext) }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    override fun onTileRequest(r: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> = later { one.withLock { tile(r) } }

    private suspend fun tile(r: RequestBuilders.TileRequest): TileBuilders.Tile {
        val dev = r.deviceConfiguration
        val before = withContext(Dispatchers.IO) { memo.read() }
        // (a tap is passed on once, should the system ask again with the same one)
        val tap = r.currentState.lastClickableId.takeIf { ':' in it && it != before.tap }
        if (tap != null) withContext(Dispatchers.IO) { memo.tapped(tap) }
        val seen = Glance(PlayServicesPhone(applicationContext), SystemClock::elapsedRealtime) { WatchActivity.onScreen }
            .look((dev.screenWidthDp * dev.screenDensity).roundToInt(), before.now, before.picture?.key.orEmpty(), tap?.substringBefore(':'))
        looked = SystemClock.elapsedRealtime()
        val pictured = withContext(Dispatchers.IO) { memo.write(seen.now, seen.picture); memo.read().picture?.key == seen.now?.key }
        // (the next song is slow to come: one more look, for what came of it)
        if (tap != null && !seen.settled && seen.now != null) scope.launch { getUpdater(applicationContext).requestUpdate(SirenTile::class.java) }
        return draw(TileLook(this, dev), seen, pictured, System.currentTimeMillis())
    }

    override fun onTileResourcesRequest(r: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> = later {
        withContext(Dispatchers.IO) {
            val m = memo.read()
            TileLook(this@SirenTile, r.deviceConfiguration).resources(r.version, m.picture?.takeIf { it.key == m.now?.key }?.jpeg, m.now?.base ?: 0)
        }
    }

    @Deprecated("The older watches' way; newer ones call onRecentInteractionEventsAsync")
    override fun onTileEnterEvent(e: EventBuilders.TileEnterEvent) = entered()

    override fun onRecentInteractionEventsAsync(l: List<EventBuilders.TileInteractionEvent>): ListenableFuture<Void> {
        if (l.maxByOrNull { it.timestamp }?.eventType == EventBuilders.TileInteractionEvent.ENTER) entered()
        return CallbackToFutureAdapter.getFuture { it.set(null); "seen" }
    }

    /** In view: looked again, unless it just was. */
    private fun entered() {
        if (looked == 0L || SystemClock.elapsedRealtime() - looked > FRESH_MS) getUpdater(applicationContext).requestUpdate(SirenTile::class.java)
    }

    private fun <T : Any> later(f: suspend () -> T): ListenableFuture<T> = CallbackToFutureAdapter.getFuture { done ->
        val j = scope.launch { try { done.set(f()) } catch (e: Exception) { done.setException(e) } }
        done.addCancellationListener({ j.cancel() }, Runnable::run)
        "tile"
    }

    companion object {
        /** One look at a time, also for two tiles. */
        private val one = Mutex()
        private var looked = 0L
        const val FRESH_MS = 10_000L
        /** A paused song is shown as such for this long. */
        const val PAUSED_MS = 10 * 60_000L

        /** The tile for what was [seen] at [wall] (ms): the song until it must have ended, then the invitation to look again. [pictured]: its cover is here. */
        internal fun draw(look: TileLook, seen: Glance.Seen, pictured: Boolean, wall: Long): TileBuilders.Tile {
            val n = seen.now
            val line = TimelineBuilders.Timeline.Builder()
            fun entry(x: androidx.wear.protolayout.LayoutElementBuilders.LayoutElement) = TimelineBuilders.TimelineEntry.Builder().setLayout(Layout.Builder().setRoot(x).build())
            if (n == null || !n.hasSong) line.addTimelineEntry(entry(look.note(seen.why)).build())
            else {
                val left = if (n.playing && n.durationMs > 0) (n.durationMs - n.positionMs).coerceAtLeast(5_000) else PAUSED_MS
                line.addTimelineEntry(entry(look.song(n, wall)).setValidity(TimelineBuilders.TimeInterval.Builder().setEndMillis(wall + left).build()).build())
                line.addTimelineEntry(entry(look.old()).build())
            }
            return TileBuilders.Tile.Builder().setResourcesVersion("1:" + n?.key + ":" + pictured).setTileTimeline(line.build()).build()
        }
    }
}

/** What the tile showed last, kept in the app's own files: its process does not live between two looks. */
internal class TileMemo(c: Context) {
    class Kept(val now: WatchNow?, val picture: WatchPicture?, val tap: String)

    private val dir = File(c.filesDir, "tile").apply { mkdirs() }
    private fun f(n: String) = File(dir, n)

    fun read() = Kept(bytes("now")?.let(WatchNow::of), bytes("art")?.let(WatchPicture::of), bytes("tap")?.let { String(it) }.orEmpty())
    fun tapped(id: String) = put("tap", id.toByteArray())
    /** [now] null: the phone did not say; the picture stays for the next look. */
    fun write(now: WatchNow?, picture: WatchPicture?) {
        if (picture != null) put("art", picture.bytes())
        if (now != null) put("now", now.bytes())
    }

    private fun bytes(n: String) = runCatching { f(n).readBytes() }.getOrNull()
    private fun put(n: String, b: ByteArray) { runCatching { val t = f("$n.new"); t.writeBytes(b); t.renameTo(f(n)) } }
}
