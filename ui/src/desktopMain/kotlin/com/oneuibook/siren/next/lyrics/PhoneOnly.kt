package com.oneuibook.siren.next.lyrics

import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.Track
import org.json.JSONArray

// Parts of the lyrics' search that need Android's own web view or video reader; without them the other sources stand.

/** Google's results page, read in a hidden web view on the phone. */
object GoogleSearch { @Suppress("UNUSED_PARAMETER") fun search(q: String): List<String>? = null }

/** Reads burnt-in subtitles on the phone. Not on the PC yet ([HERE]): what is asked of it here has nothing in it. */
@Suppress("UNUSED_PARAMETER")
object VideoOcr {
    const val HERE = false

    /** The self test's answer shape. */
    class Probe(val status: String, val summary: String, val detail: String = "")
    class Cue(val startMs: Long, val endMs: Long, val text: String, val conf: Float = -1f)
    class Applied internal constructor(val lyrics: Lyrics)

    val WAITS = emptySet<Int>()
    fun codeName(code: Int): String = "code $code"
    fun outcomeText(code: Int): Int = R.string.lyrics_hook_failed
    fun progress(id: String?): Int = -1
    fun diag(id: String?): String? = null
    fun busy(id: String): Boolean = false
    fun lastRecord(c: Context?, id: String): VideoRecord? = null
    fun readNow(ctx: Context, t: Track, videoId: String?, done: (Int) -> Unit) {}

    fun bare(r: Lyrics): Lyrics = r.copy(lines = r.lines.map { it.copy(trans = null) }, transBy = null, page = null)
    fun applyCues(r: Lyrics, cues: List<Cue>, id: String?, title: String): Applied? = null
    fun handOn(r: Lyrics, cues: List<Cue>, id: String?, title: String): Lyrics? = null
    fun cuesJson(cues: List<Cue>): JSONArray = JSONArray()
    fun cuesOf(a: JSONArray?): List<Cue>? = null
}

/** Android's own translator; a PC has none, and its settings do not offer it. */
@Suppress("UNUSED_PARAMETER")
object OnDevice {
    fun available(c: Context): Boolean = false
    fun translate(c: Context, src: List<String>, source: String, target: String): List<String>? = null
}
