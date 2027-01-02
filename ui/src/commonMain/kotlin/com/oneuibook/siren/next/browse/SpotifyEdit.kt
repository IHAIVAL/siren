package com.oneuibook.siren.next.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.ui.MenuEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/*
 * A playlist of the user's on Spotify, its songs put in another place and taken out (user's spec of 01-02, 11.3): what the page's
 * editing ([SongEdit], as in the app's own playlists) does there. The page has every change at once; Spotify is told once the
 * editing ends, or has rested a while, of all of them in as few requests as they take ([PlaylistWay]): its daily limit is narrow.
 *
 * Spotify counts a playlist's places in the list as it is when it is asked, so a list that was changed elsewhere meanwhile is
 * read again first and both changes are put together ([PlaylistWay.merge]).
 */

/**
 * One place in a playlist on Spotify, itself wherever it goes (a song can be there twice). [song] null: Spotify does not say what
 * is there, a song it has no more; it has a place all the same.
 */
internal class Slot(val uri: String, val song: BrowseItem?, val key: String) {
    /** A file of the user's: Spotify lets it be moved, not taken out from here. */
    val file: Boolean get() = uri.startsWith("spotify:local:")
}

/** How one list becomes another on Spotify. */
internal object PlaylistWay {
    /** The most songs Spotify takes out in one request. */
    const val MOST = 100

    /** One request to a playlist's songs, and the list it leaves. */
    class Step(val method: String, val body: JSONObject, val then: List<Slot>)

    /**
     * What to ask next for [there] to become [want], some of its places in any order; null: it is so. A song is taken out
     * everywhere it is (Spotify takes a song's name, not a place); the songs that are least in number go round the others, and
     * those that stand together go together.
     */
    fun next(there: List<Slot>, want: List<Slot>): Step? {
        val stays = want.toHashSet()
        val gone = there.filter { it !in stays }.mapTo(LinkedHashSet()) { it.uri }.take(MOST)
        if (gone.isNotEmpty()) {
            val out = gone.toHashSet()
            return Step("DELETE", JSONObject().put("items", JSONArray(gone.map { JSONObject().put("uri", it) })), there.filter { it.uri !in out })
        }
        val at = HashMap<Slot, Int>(there.size * 2).also { m -> there.forEachIndexed { i, s -> m[s] = i } }
        val from = IntArray(want.size) { at.getValue(want[it]) }
        val still = rising(from)
        val first = still.indexOfFirst { !it }
        if (first < 0) return null
        var n = 1
        while (first + n < from.size && !still[first + n] && from[first + n] == from[first] + n) n++
        val start = from[first]
        // (all before it in the wanted list stand in their order already)
        val before = if (first == 0) 0 else from[first - 1] + 1
        val held = there.subList(start, start + n)
        val rest = there.subList(0, start) + there.subList(start + n, there.size)
        val to = if (before > start) before - n else before
        return Step("PUT", JSONObject().put("range_start", start).put("insert_before", before).put("range_length", n), rest.subList(0, to) + held + rest.subList(to, rest.size))
    }

    /** Which of [l], all different, are in the longest row of them that only rises. */
    private fun rising(l: IntArray): BooleanArray {
        val ends = IntArray(l.size)
        val back = IntArray(l.size)
        var n = 0
        for (i in l.indices) {
            var a = 0; var b = n
            while (a < b) { val c = (a + b) / 2; if (l[ends[c]] < l[i]) a = c + 1 else b = c }
            back[i] = if (a == 0) -1 else ends[a - 1]
            ends[a] = i
            if (a == n) n++
        }
        val on = BooleanArray(l.size)
        var i = if (n == 0) -1 else ends[n - 1]
        while (i >= 0) { on[i] = true; i = back[i] }
        return on
    }

    /** What Spotify has now ([there]) and what the user wants of it ([want]). */
    class Merged(val there: List<Slot>, val want: List<Slot>)

    /**
     * The user made [want] of [was], and it was [now] on Spotify by then: the songs they took out are out, those put in
     * elsewhere are in, each after the one it follows there, and those taken out elsewhere are gone. The order is the user's
     * where they gave one, else Spotify's.
     */
    fun merge(was: List<Slot>, want: List<Slot>, now: List<Slot>): Merged {
        val known = HashMap<String, ArrayDeque<Slot>>()
        for (s in was) known.getOrPut(s.uri) { ArrayDeque() } += s
        val keys = was.mapTo(HashSet()) { it.key }
        val there = now.map { s ->
            known[s.uri]?.removeFirstOrNull() ?: generateSequence(0) { it + 1 }.map { "${s.uri}#+$it" }.first { keys.add(it) }.let { Slot(s.uri, s.song, it) }
        }
        val stays = want.toHashSet()
        val out = was.filter { it !in stays }.mapTo(HashSet()) { it.uri }
        val left = there.filter { it.uri !in out }
        if (want == was.filter { it in stays }) return Merged(there, left)
        val here = there.toHashSet()
        val mine = want.filterTo(ArrayList()) { it in here }
        val had = mine.toHashSet()
        left.forEachIndexed { i, s -> if (s !in had) mine.add(if (i == 0) 0 else mine.indexOf(left[i - 1]) + 1, s) }
        return Merged(there, mine)
    }
}

/** What Spotify has of a playlist at this moment: nothing kept goes for it, as a song is moved by its place. Off the main thread. */
internal object PlaylistNow {
    class Whole(val version: String, val slots: List<Slot>)

    private fun at(id: String) = "/playlists/$id"

    fun version(s: SpotifyBrowse, id: String): String = s.live(at(id) + "?fields=snapshot_id").optString("snapshot_id")

    /** All of it, or throws. [version]: as just asked. */
    fun whole(s: SpotifyBrowse, id: String, version: String = version(s, id)): Whole {
        val raw = ArrayList<JSONObject?>()
        // (its first page as it was kept, when it is of the very same list: the web player's answers, which leave places out, have no version)
        val kept = s.saved(at(id))?.takeIf { version.isNotEmpty() && it.optString("snapshot_id") == version }?.let { it.optJSONObject("items") ?: it.optJSONObject("tracks") }
        var page = kept?.takeIf { it.optInt("offset", 0) == 0 && (it.optJSONArray("items")?.length() ?: 0) > 0 && it.has("total") } ?: s.live(at(id) + "/items?limit=$PAGE")
        val total = page.optInt("total", -1)
        while (true) {
            val a = page.optJSONArray("items") ?: JSONArray()
            for (i in 0 until a.length()) raw += a.optJSONObject(i)
            if (raw.size >= total || a.length() == 0) break
            page = s.live(at(id) + "/items?offset=${raw.size}&limit=$PAGE")
        }
        // (moved by its place, a song must have the one it has there)
        check(total >= 0 && raw.size == total) { "${raw.size} of $total songs" }
        val uris = raw.map { o -> o?.let { it.optJSONObject("episode") ?: Items.entryTrack(it) }?.optString("uri").orEmpty() }
        val keys = keys(uris)
        return Whole(version, raw.mapIndexed { i, o -> Slot(uris[i], o?.let { Items.of(JSONArray().put(it)).firstOrNull() }, keys[i]) })
    }

    /** What each of [uris] is known by in its list: the song, and which of them where it is there more than once. */
    fun keys(uris: List<String>): List<String> { val seen = HashMap<String, Int>(); return uris.map { "$it#${seen.merge(it, 1, Int::plus)}" } }

    /** [l], all that a page shows of a list, as its rows. */
    fun songs(l: List<BrowseItem>): List<TableSong> = keys(l.map { it.uri }).let { k -> l.mapIndexed { i, t -> TableSong(t, (i + 1).toString(), k[i]) } }

    /** The most of a playlist's songs Spotify gives at once. */
    private const val PAGE = 50
}

/**
 * The changes to playlists on Spotify that it was not told yet, in [file] (null: nowhere), so that they outlive the app: by the
 * playlist's uri, the songs as it had them and which of them the user wants, in what order.
 */
internal class EditsKept(private val file: File?) {
    private val all = LinkedHashMap<String, JSONObject>()
    private var read = false
    private val lock = Any()

    /** One of them: [want] are places in [was]. */
    class Kept(val item: BrowseItem, val was: List<String>, val want: List<Int>) {
        /** What the user wants of it where Spotify has [now]. */
        fun over(now: PlaylistNow.Whole): PlaylistWay.Merged {
            val keys = PlaylistNow.keys(was)
            val slots = was.mapIndexed { i, u -> Slot(u, null, keys[i]) }
            val both = PlaylistWay.merge(slots, want.map { slots[it] }, now.slots)
            // (what is kept has no songs, only their names)
            val full = HashMap<Slot, Slot>()
            val there = both.there.mapIndexed { i, s -> Slot(s.uri, now.slots[i].song, s.key).also { full[s] = it } }
            return PlaylistWay.Merged(there, both.want.map(full::getValue))
        }
    }

    private fun here(): MutableMap<String, JSONObject> {
        if (!read) {
            read = true
            runCatching { JSONObject(file!!.readText()) }.getOrNull()?.let { o -> for (k in o.keys()) o.optJSONObject(k)?.let { all[k] = it } }
        }
        return all
    }

    private fun write() {
        val f = file ?: return
        if (all.isEmpty()) { f.delete(); return }
        val o = JSONObject()
        for ((k, v) in all) o.put(k, v)
        val t = File(f.path + ".new")
        runCatching { f.parentFile?.mkdirs(); t.writeText(o.toString()); if (!t.renameTo(f)) { f.delete(); t.renameTo(f) } }
    }

    // (each off the main thread)

    fun uris(): List<String> = synchronized(lock) { here().keys.toList() }

    fun of(uri: String): Kept? = synchronized(lock) { here()[uri] }?.let { o ->
        runCatching {
            val was = o.getJSONArray("was").let { a -> List(a.length()) { a.getString(it) } }
            val want = o.getJSONArray("want").let { a -> List(a.length()) { a.getInt(it) } }
            check(want.toSet().size == want.size && want.all { it in was.indices })
            Kept(BrowseItem("playlist", uri.substringAfterLast(':'), uri, o.optString("title"), "", o.optString("image").ifEmpty { null }), was, want)
        }.getOrNull()
    }

    fun put(item: BrowseItem, there: List<Slot>, want: List<Slot>) {
        val at = HashMap<Slot, Int>(there.size * 2).also { m -> there.forEachIndexed { i, s -> m[s] = i } }
        val o = JSONObject().put("title", item.title).put("image", item.image.orEmpty()).put("was", JSONArray(there.map { it.uri })).put("want", JSONArray(want.mapNotNull { at[it] }))
        synchronized(lock) { here()[item.uri] = o; write() }
    }

    fun drop(uri: String) = synchronized(lock) { if (here().remove(uri) != null) write() }
    fun clear() = synchronized(lock) { here().clear(); write() }
}

/**
 * The playlist [item] while its songs are edited, and until the page has read it anew; [whole]: as it is on Spotify, or where it
 * has no version as a page read it. [want]: what the user made of it before. Main thread.
 */
@Stable
internal class SpotifyEdit(private val m: BrowseModel, val item: BrowseItem, whole: PlaylistNow.Whole, want: List<Slot> = whole.slots, since: Long = System.nanoTime(), private val keep: (SpotifyEdit, List<Slot>?) -> Unit = { _, _ -> }) {
    /** The list as the user has it, and what of it a page shows. */
    private class Mine(val slots: List<Slot>) {
        val shown = slots.filter { it.song != null }
        val songs = shown.mapIndexed { i, s -> TableSong(s.song!!, (i + 1).toString(), s.key) }
        val items = songs.map { it.item }
    }

    private var mine by mutableStateOf(Mine(want))
    private val slots get() = mine.slots
    private val shown get() = mine.shown
    val songs: List<TableSong> get() = mine.songs
    val items: List<BrowseItem> get() = mine.items
    /** All places, those a page does not show too. */
    val all: List<Slot> get() = mine.slots

    /** As Spotify has it, as far as is known here. */
    private var there by mutableStateOf(whole.slots)
    private var version = whole.version
    /** [there] may be wrong: no answer came to a change, or it is only what a page shows. */
    private var unsure = whole.version.isEmpty()

    /** Spotify could not be told ([tell] again). */
    var failed by mutableStateOf(false)
        private set
    private var telling by mutableStateOf(false)
    private var rest: Job? = null
    private var changed = want != whole.slots
    private var saidSo = false
    /** It was changed before the app was last started: said with the playlist's name, as the user may be anywhere by now. */
    private var late = false
    private var gone = false
    /** When this was last known to be what Spotify has, [System.nanoTime]. */
    private var since = since

    /** Spotify does not have it as it is here yet. */
    val waits: Boolean get() = there != slots

    /** What a page shows that read the playlist at [read] (null: not yet): this, where that may be older. */
    fun newerThan(read: Long?): Boolean = read == null || waits || telling || read - since < SETTLE_NS

    /** The songs at [l] (places in [songs]) put where [to] of the others stand before them. */
    fun move(l: List<Int>, to: Int) {
        val held = l.map { shown[it] }
        val hand = held.toHashSet()
        val others = slots.filter { it !in hand }
        val next = others.filter { it.song != null }.getOrNull(to)
        val at = if (next == null) others.size else others.indexOf(next)
        mine = Mine(others.subList(0, at) + held + others.subList(at, others.size))
        later()
    }

    /** All places of the songs at [l]: Spotify takes a song out everywhere it is in the list. The user's own files it takes out only in its own app. */
    fun outWith(l: List<Int>): List<Slot> {
        val uris = l.mapNotNullTo(HashSet()) { i -> shown[i].takeIf { !it.file }?.uri }
        return slots.filter { it.uri in uris }
    }

    fun takeOut(out: List<Slot>) {
        val uris = out.mapTo(HashSet()) { it.uri }
        mine = Mine(slots.filter { it.uri !in uris })
        later()
    }

    private fun later() {
        changed = true
        late = false
        keep(this, there.takeIf { waits })
        rest?.cancel()
        rest = m.ui.launch { delay(REST_MS); if (waits || telling) tell() else saidSo = false }
    }

    /** Where there is no editing to end, a table's: the user is told once it is saved after a rest. */
    fun restThenSay() { saidSo = true }

    /** What was kept from before the app was started goes now. */
    fun tellLate() { late = true; saidSo = true; tell() }

    /** It is no list of the user's any more. */
    fun drop() { gone = true; rest?.cancel(); keep(this, null) }

    /** The editing ended: Spotify is told now, and the user how it went. */
    fun ended() {
        if (!changed) return
        saidSo = true
        if (waits || telling) tell() else done(false)
    }

    private fun done(merged: Boolean) {
        if (!saidSo) return
        saidSo = false; changed = false
        if (late) m.menu.say(R.string.spl_saved_late, item.title) else m.menu.say(if (merged) R.string.spl_saved_merged else R.string.spl_saved)
        late = false
    }

    /** Tells Spotify what is not told yet. */
    fun tell() {
        rest?.cancel()
        if (telling || !waits || gone) return
        telling = true
        failed = false
        m.ui.launch {
            val r = runCatching { send() }
            telling = false
            if (gone) return@launch
            r.onSuccess { since = System.nanoTime(); if (waits) tell() else { keep(this@SpotifyEdit, null); done(it) } }.onFailure(::lost)
        }
    }

    private fun lost(e: Throwable) {
        if (e is CancellationException) throw e
        val code = (e as? ApiError)?.code ?: 0
        saidSo = false
        // (a request without an answer may have been done)
        unsure = true
        if (code in 400..499 && code != 429 && code != 408) {
            // (Spotify won't have it: the list is what it was there)
            changed = false
            mine = Mine(there)
            keep(this, null)
            if (late) m.menu.say(R.string.spl_refused_late, item.title) else m.menu.say(if (code == 401 || code == 403) R.string.pl_relogin_scope else R.string.spl_refused)
        } else {
            failed = true
            // (one from before is tried again the next time the app is opened)
            if (!late) m.menu.say(R.string.spl_failed)
        }
        late = false
    }

    /** True: the list was changed elsewhere as well. */
    private suspend fun send(): Boolean {
        val s = m.spotify
        val id = item.id
        val now = withContext(Dispatchers.IO) { PlaylistNow.version(s, id) }
        var merged = false
        if (unsure || now.isEmpty() || now != version) {
            val w = withContext(Dispatchers.IO) { PlaylistNow.whole(s, id, now) }
            if (w.slots.map { it.uri } != there.map { it.uri }) {
                val both = PlaylistWay.merge(there, slots, w.slots)
                there = both.there
                // (a change of our own that no answer came to is none of elsewhere, nor are the places a page does not show)
                if (both.want != slots) Mine(both.want).let { merged = it.shown != shown; mine = it }
            }
            version = now
            unsure = false
        }
        while (true) {
            val (a, b) = there to slots
            val step = withContext(Dispatchers.Default) { PlaylistWay.next(a, b) } ?: return merged
            if (version.isNotEmpty()) step.body.put("snapshot_id", version)
            val r = withContext(Dispatchers.IO) { s.change(step.method, "/playlists/$id/items", step.body.toString()) }
            version = r.optString("snapshot_id")
            there = step.then
        }
    }

    /** What its page does with its songs, the phone's rows. */
    @Composable
    fun does(): TableDoes { val ctx = LocalContext.current; return TableDoes({ _, _ -> }, takeOut = { askOut(ctx, it) }, move = ::move) }

    /** Asks before the songs at [l] go out of the playlist on Spotify, in words that name it; [then]: they went. */
    fun askOut(ctx: android.content.Context, l: List<Int>, then: () -> Unit = {}) {
        val out = outWith(l)
        if (out.isEmpty()) { m.menu.say(R.string.spl_out_files); return }
        // (the same song in the list more than once goes everywhere; a file of the user's stays)
        val n = l.count { !shown[it].file }
        val notes = listOfNotNull(ctx.getString(R.string.spl_out_note, item.title), ctx.getString(R.string.spl_out_twins).takeIf { out.size > n }, ctx.getString(R.string.spl_out_files).takeIf { n < l.size })
        m.menu.ask(ItemMenu.Ask(if (n == 1) ctx.getString(R.string.spl_out_ask_one) else ctx.getString(R.string.spl_out_ask, n), notes.joinToString(" · "),
            item.image, ctx.getString(R.string.spl_remove), ctx.getString(R.string.cancel), BIcon.CLOSE) { if (it) { takeOut(out); then() } })
    }

    companion object {
        /** Spotify is told when nothing was changed for so long, if the editing goes on. */
        const val REST_MS = 10_000L
        /** For so long a list read from Spotify may still be the one before the change. */
        const val SETTLE_NS = 60_000_000_000L
        const val TAG_AGAIN = "spotify_edit_again"
    }
}

/** The user's playlists on Spotify that are being edited or were just now, by their uri. Main thread. */
@Stable
internal class SpotifyEdits(private val m: BrowseModel, file: File? = null) {
    private val all = mutableStateMapOf<String, SpotifyEdit>()
    private val kept = EditsKept(file)
    /** What is kept is written in the order in which it came about. */
    private val writes = Dispatchers.IO.limitedParallelism(1)
    private var resuming: Job? = null

    private fun made(item: BrowseItem, w: PlaylistNow.Whole, want: List<Slot> = w.slots, since: Long = System.nanoTime()) = SpotifyEdit(m, item, w, want, since) { e, there ->
        val want = e.all
        m.ui.launch(writes) { if (there == null) kept.drop(e.item.uri) else kept.put(e.item, there, want) }
    }.also { all[item.uri] = it }
    private var opening: Job? = null

    /** The one of the page [uri], which read the playlist at [read] (null: not yet); null: what it read stands. */
    fun of(uri: String, read: Long?): SpotifyEdit? = all[uri]?.takeIf { m.songEdit?.of == uri || it.newerThan(read) }

    /** [use] with the playlist [item] as it is on Spotify now, unless the page was left meanwhile; said when it can't be read. */
    private fun open(item: BrowseItem, read: Long?, use: (SpotifyEdit) -> Unit) {
        of(item.uri, read)?.let { use(it); return }
        if (opening?.isActive == true) return
        val page = m.stack().lastOrNull()
        m.menu.say(R.string.loading)
        opening = m.ui.launch {
            val r = withContext(Dispatchers.IO) { runCatching { PlaylistNow.whole(m.spotify, item.id).let { w -> w to kept.of(item.uri)?.over(w) } } }
            if (m.stack().lastOrNull() !== page) return@launch
            r.onSuccess { (w, was) -> use(if (was == null) made(item, w) else made(item, PlaylistNow.Whole(w.version, was.there), was.want)) }.onFailure { m.menu.say(R.string.load_failed) }
        }
    }

    /**
     * [use] with the playlist [item], whose page shows [songs] as it read them at [read], all there are: at once, as a row let go
     * in a table stays where it was put. Spotify's own list is looked at before it is told ([PlaylistWay.merge]).
     */
    private fun from(item: BrowseItem, read: Long?, songs: List<TableSong>, whole: Boolean, use: (SpotifyEdit) -> Unit) {
        val e = of(item.uri, read)
        if (e != null) use(e)
        else if (read == null || !whole || item.uri in waiting) open(item, read, use)
        // (as long as nothing is changed the page goes by what it reads next)
        else use(made(item, PlaylistNow.Whole("", songs.map { Slot(it.item.uri, it.item, it.key) }), since = read - SpotifyEdit.SETTLE_NS + 1))
    }

    /** What the table of the page of [item] does with its [songs]; the rest as its page has it ([from]). */
    fun does(ctx: android.content.Context, item: BrowseItem, read: Long?, songs: List<TableSong>, whole: Boolean, play: (List<Int>?, Int?) -> Unit, shuffle: (List<Int>?) -> Unit): TableDoes {
        fun keys(l: List<Int>) = l.map { songs[it].key }
        // (the list may be another by the time it is read: its songs are found by what they are known by)
        fun SpotifyEdit.at(keys: List<String>): List<Int> { val on = keys.toHashSet(); return this.songs.indices.filter { this.songs[it].key in on } }
        fun out(l: List<Int>) { val k = keys(l); from(item, read, songs, whole) { e -> e.at(k).let { if (it.isEmpty()) m.menu.say(R.string.action_failed) else e.askOut(ctx, it) { e.ended() } } } }
        return TableDoes(play, shuffle, rows = { i -> listOf(MenuEntry(ctx.getString(R.string.spl_remove), BIcon.CLOSE) { out(listOf(i)) }) }, takeOut = ::out, outName = R.string.spl_remove, move = { l, to ->
            val held = l.toHashSet()
            val k = keys(l)
            val before = songs.indices.filter { it !in held }.take(to).map { songs[it].key }
            from(item, read, songs, whole) { e ->
                val hand = k.toHashSet()
                val others = e.songs.map { it.key }.filter { it !in hand }
                // (after the nearest of those before it that is still there)
                val after = before.asReversed().firstNotNullOfOrNull { b -> others.indexOf(b).takeIf { it >= 0 } } ?: -1
                val at = e.at(k)
                if (at.isNotEmpty()) { e.move(at, after + 1); e.restThenSay() }
            }
        })
    }

    /** What is kept of an earlier time and not sent yet, by uri. */
    private var waiting = emptySet<String>()

    /** The app is there: what it could not save before it was closed goes to Spotify now, over what was changed there since. */
    fun resume() {
        if (resuming?.isActive == true) return
        resuming = m.ui.launch {
            waiting = withContext(writes) { kept.uris() }.filterTo(HashSet()) { it !in all }
            all.values.filter { it.failed }.forEach { it.tellLate() }
            if (!m.loggedIn()) return@launch
            for (uri in waiting.toList()) {
                val (k, r) = withContext(Dispatchers.IO) { kept.of(uri).let { k -> k to k?.let { runCatching { PlaylistNow.whole(m.spotify, k.item.id).let { w -> w to k.over(w) } } } } }
                // (its page was faster)
                if (uri in all) { waiting = waiting - uri; continue }
                val code = (r?.exceptionOrNull() as? ApiError)?.code
                if (k == null || code == 403 || code == 404) { withContext(writes) { kept.drop(uri) }; waiting = waiting - uri; if (k != null) m.menu.say(R.string.spl_refused_late, k.item.title); continue }
                r!!.onSuccess { (w, both) ->
                    waiting = waiting - uri
                    val e = made(k.item, PlaylistNow.Whole(w.version, both.there), both.want)
                    if (e.waits) e.tellLate() else withContext(writes) { kept.drop(uri) }
                }
            }
        }
    }

    /** The playlist [uri] is none of the user's any more: what waits for it is not sent. */
    fun drop(uri: String) { waiting = waiting - uri; all.remove(uri)?.drop() ?: m.ui.launch(writes) { kept.drop(uri) } }

    /** Signed out of Spotify. */
    fun clear() {
        resuming?.cancel(); opening?.cancel()
        waiting = emptySet()
        all.values.toList().forEach { it.drop() }; all.clear()
        m.ui.launch(writes) { kept.clear() }
    }

    /** Its songs are edited from now on, the [at]-th of the page's with the uri [uri] picked. */
    fun edit(item: BrowseItem, read: Long, at: Int = -1, uri: String = "") = open(item, read) { e -> m.editSongs(item.uri, e.place(at, uri)?.let { e.songs[it].key }) { e.ended() } }

    /** That one song out of it, asked first. */
    fun takeOut(ctx: android.content.Context, item: BrowseItem, read: Long, at: Int, uri: String) = open(item, read) { e ->
        val i = e.place(at, uri)
        if (i == null) m.menu.say(R.string.action_failed) else e.askOut(ctx, listOf(i)) { e.ended() }
    }

    private fun SpotifyEdit.place(at: Int, uri: String): Int? =
        if (items.getOrNull(at)?.uri == uri) at else items.indexOfFirst { it.uri == uri }.takeIf { it >= 0 && uri.isNotEmpty() }

    /** The app leaves the screen: what waits goes now. */
    fun tell() = all.values.toList().forEach { it.tell() }
}
