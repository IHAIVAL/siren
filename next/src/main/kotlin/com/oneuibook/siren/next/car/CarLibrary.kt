package com.oneuibook.siren.next.car

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ConnectionResult.AcceptedResultBuilder
import androidx.media3.session.MediaSession.ControllerInfo
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.oneuibook.siren.next.playback.EventLogs

/**
 * What the playback service answers the apps that connect to it. A checked caller ([CarCallers]) looks through [CarShelf]
 * and picks from it; for every other app all is as it was before the car: the player's buttons, and a library that opens
 * and holds nothing (widget apps list music players by it).
 */
class CarLibrary(
    private val car: Car,
    /** The song the session shows plays on another device ([com.oneuibook.siren.next.playback.RemoteKeys]). */
    private val remote: () -> Boolean = { false },
) : MediaLibrarySession.Callback {
    /** A media key, before Media3 makes a command of it: one the system sends to a device without sound stays there. */
    override fun onMediaButtonEvent(session: MediaSession, controllerInfo: ControllerInfo, intent: android.content.Intent): Boolean =
        com.oneuibook.siren.next.playback.RemoteKeys.taken(remote(), controllerInfo.packageName, controllerInfo.uid, intent)

    override fun onConnect(session: MediaSession, controller: ControllerInfo): MediaSession.ConnectionResult {
        // (2.0.0 item 20 G3: which apps connect, for the self-test)
        EventLogs.mediaKeys.add("connected " + controller.packageName)
        val r = AcceptedResultBuilder(session, controller)
        if (car.callers.check(controller.packageName, controller.uid).ok) {
            car.connected(controller.packageName)
            return r.setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().addSessionCommands(CarButtons.COMMANDS).build())
                .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS).build()
        }
        val given = r.build()
        val own = controller.packageName == car.pkg
        val may = given.availableSessionCommands.buildUpon()
        // (the system itself, and Siren's own notification, whose commands the system is given: with a library to open it
        // would keep a "resume" card of Siren's in the status bar, which there never was)
        val none = own || controller.packageName == SYSTEM_UI
        for (c in LIBRARY) if (none || c != SessionCommand.COMMAND_CODE_LIBRARY_GET_LIBRARY_ROOT && c != SessionCommand.COMMAND_CODE_LIBRARY_GET_CHILDREN) may.remove(c)
        // (the session's buttons are the system's to give out: the car's are among them, shown while one is on)
        if (none) may.addSessionCommands(CarButtons.COMMANDS)
        r.setAvailableSessionCommands(may.build())
        // (what the notification may do is what the session says it can: the car reads there that songs can be picked)
        if (!own) r.setAvailablePlayerCommands(given.availablePlayerCommands.buildUpon().remove(Player.COMMAND_SET_MEDIA_ITEM).remove(Player.COMMAND_CHANGE_MEDIA_ITEMS).build())
        return r.build()
    }

    private fun ok(c: ControllerInfo) = car.callers.check(c.packageName, c.uid).ok

    override fun onGetLibraryRoot(session: MediaLibrarySession, browser: ControllerInfo, params: LibraryParams?): ListenableFuture<LibraryResult<MediaItem>> {
        if (!ok(browser)) return Futures.immediateFuture(LibraryResult.ofItem(folder(NOTHING), null))
        CarArt.size(params?.extras?.getInt(ART_SIZE, 0) ?: 0)
        val looks = Bundle().apply {
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
        }
        return Futures.immediateFuture(LibraryResult.ofItem(folder(CarShelf.ROOT), LibraryParams.Builder().setExtras(looks).build()))
    }

    private fun folder(id: String) = MediaItem.Builder().setMediaId(id)
        .setMediaMetadata(MediaMetadata.Builder().setIsBrowsable(true).setIsPlayable(false).build()).build()

    override fun onGetItem(session: MediaLibrarySession, browser: ControllerInfo, mediaId: String): ListenableFuture<LibraryResult<MediaItem>> {
        val it = if (!ok(browser)) null else if (mediaId == CarShelf.ROOT) folder(mediaId) else car.shelf.row(mediaId)?.let { r -> item(r, browser.packageName) }
        return Futures.immediateFuture(if (it != null) LibraryResult.ofItem(it, null) else LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
    }

    override fun onGetChildren(session: MediaLibrarySession, browser: ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
        if (!ok(browser) || page > 0) return Futures.immediateFuture(LibraryResult.ofItemList(emptyList(), params))
        if (parentId == CarShelf.ROOT) return Futures.immediateFuture(LibraryResult.ofItemList(car.shelf.tabs().map { item(it, browser.packageName, tab = true) }, params))
        val answer = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
        car.list(parentId, make = { l -> l.take(pageSize).map { item(it, browser.packageName) } }) { answer.set(LibraryResult.ofItemList(it, params)) }
        return answer
    }

    /** Words typed on the car's screen, or the results of what was said to it: looked for once, and handed over in [onGetSearchResult]. */
    override fun onSearch(session: MediaLibrarySession, browser: ControllerInfo, query: String, params: LibraryParams?): ListenableFuture<LibraryResult<Void>> {
        if (!ok(browser)) return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_NOT_SUPPORTED))
        car.search(query, make = { it }) { session.notifySearchResultChanged(browser, query, it.size, params) }
        return Futures.immediateFuture(LibraryResult.ofVoid(params))
    }

    override fun onGetSearchResult(session: MediaLibrarySession, browser: ControllerInfo, query: String, page: Int, pageSize: Int, params: LibraryParams?): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
        if (!ok(browser) || page > 0) return Futures.immediateFuture(LibraryResult.ofItemList(emptyList(), params))
        val answer = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
        car.search(query, make = { l -> l.take(pageSize).map { item(it, browser.packageName) } }) { answer.set(LibraryResult.ofItemList(it, params)) }
        return answer
    }

    override fun onCustomCommand(session: MediaSession, controller: ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
        val b = CarButtons.pressed(customCommand) ?: return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
        EventLogs.mediaKeys.add("car " + b.name.lowercase(java.util.Locale.ROOT) + " from " + controller.packageName)
        car.press(b)
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    /** [tab]: its icon stands alone. */
    private fun item(r: CarShelf.Row, to: String, tab: Boolean = false): MediaItem {
        val extras = Bundle().apply {
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_SINGLE_ITEM,
                if (r.grid) MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM else MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
            if (r.head.isNotEmpty()) putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, r.head)
        }
        val meta = MediaMetadata.Builder().setTitle(r.title).setDisplayTitle(r.title).setSubtitle(r.sub.ifEmpty { null })
            .setIsBrowsable(r.open).setIsPlayable(!r.open).setExtras(extras)
        car.picture(r, tab, to)?.let(meta::setArtworkUri)
        return MediaItem.Builder().setMediaId(r.id).setMediaMetadata(meta.build()).build()
    }

    /**
     * A row was picked. The song plays as a tap on the phone's page plays it, and the player shows what plays: the session
     * is given no items of the car's (a failed answer is "nothing to set").
     */
    override fun onSetMediaItems(session: MediaSession, controller: ControllerInfo, items: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        val it = items.firstOrNull()
        if (it != null && ok(controller)) {
            val said = it.requestMetadata.searchQuery
            EventLogs.mediaKeys.add("picked from " + controller.packageName)
            when {
                it.mediaId.isNotEmpty() -> car.desk.pick(it.mediaId)
                // ("play some music": with no name said, what was playing)
                said != null && said.isBlank() -> car.desk.resume()
                !said.isNullOrBlank() -> car.desk.say(Said.of(said, it.requestMetadata.extras))
            }
        }
        return Futures.immediateFailedFuture(UnsupportedOperationException("played by the app"))
    }

    companion object {
        const val SYSTEM_UI = "com.android.systemui"
        /** The library every other app is given: Media3's own name for one with nothing in it. */
        const val NOTHING = MediaLibraryService.SERVICE_INTERFACE
        /** Android Auto's word for how large it wants the pictures. */
        private const val ART_SIZE = "android.media.extras.MEDIA_ART_SIZE_HINT_PIXELS"
        private val LIBRARY = listOf(SessionCommand.COMMAND_CODE_LIBRARY_GET_LIBRARY_ROOT, SessionCommand.COMMAND_CODE_LIBRARY_SUBSCRIBE,
            SessionCommand.COMMAND_CODE_LIBRARY_UNSUBSCRIBE, SessionCommand.COMMAND_CODE_LIBRARY_GET_CHILDREN, SessionCommand.COMMAND_CODE_LIBRARY_GET_ITEM,
            SessionCommand.COMMAND_CODE_LIBRARY_SEARCH, SessionCommand.COMMAND_CODE_LIBRARY_GET_SEARCH_RESULT)
    }
}
