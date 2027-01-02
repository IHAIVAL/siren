package com.oneuibook.siren.next.look

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.mocharealm.accompanist.lyrics.ui.stateForAll

/**
 * 3.15.0 (user 12-23, number 3 of the ideas): what a frame record can be taken without, switched one at a time in
 * Settings > Debug, so that one build on one phone tells which of them costs the missed frames. The record keeps the
 * movements made without something apart from the others, by name (ci/FrameStats). Never kept: sharing the record or
 * starting the app again brings everything back. Compose state: what is on screen follows a switch at once.
 */
enum class Without(/** Its name in the frame record. */ val note: String) {
    /** The cover's mirror ([Stage]), with its layers and the melting of its edges. */
    MIRROR("mirror"),
    /** What is blurred as it is drawn: the frosted surfaces ([glass]) with the recording under them, and the pictures' blurs. */
    BLUR("blur"),
    /** The lyrics' own: the sung words' glow, the captions' coming and going, the preview's shadow. */
    LYRIC_BLUR("lyric blur"),
    /** The hidden Spotify page that answers for the catalog (never the player's page); the developer API answers meanwhile. */
    WEB_PAGE("hidden page"),
    /** Work that can wait standing back while something moves ([Moving]): it goes on through the movement as it did before. */
    REST("work put off"),
    /** The shut player drawn once as the music bar is touched ([com.oneuibook.siren.next.ui.PlayerMotion.drawAhead]). */
    AHEAD("player drawn ahead"),
    /** The browse pages as pictures of their own while they are on their way or the player comes over them ([com.oneuibook.siren.next.browse.PageFlow.picture]): they are drawn again at each step, as before. */
    PAGE_PICTURE("page picture"),
    /** The page under the one shown staying made ([com.oneuibook.siren.next.browse.PageFlow.kept]): Back makes it anew, and starts when it is ready. So do the pages under the player open over all of them. */
    PAGE_UNDER("page under"),
    // (docs/PLAYER_STUTTER_PLAN.md T0-g: the player's pictures and effect layers, each by itself; up to 3.17.0 [PAGE_PICTURE]
    // and [BLUR] took them out together)
    /** The plateau's rows as one picture on the player's way, its face on ([com.oneuibook.siren.next.ui.pictureWhile]). */
    PLATEAU_PICTURE("plateau picture"),
    /** The strip's words as one picture on the player's way, its face on. */
    STRIP_PICTURE("strip picture"),
    /** The letters' shadow round the plateau's rows and the strip's, their face off ([com.oneuibook.siren.next.ui.Shaded]). */
    LETTER_SHADOW("letter shadow"),
    /** The blur under home's tiles and cards: they are flat. */
    CARD_GLASS("home glass"),
    /** The blur under the bottom bar and the music bar. */
    BAR_GLASS("bar glass"),
    /** The blur under the player's strip. */
    STRIP_GLASS("strip glass"),
    /** A moving cover's mirror following its pictures ([com.oneuibook.siren.next.ui.clipMirror]): it stands still, made from the first one, as up to 27.0102.1. */
    LIVE_MIRROR("live mirror");

    /** Left out now. */
    val now: Boolean get() = bits shr ordinal and 1 == 1

    companion object {
        // (workers ask too, look/Moving)
        private var bits by stateForAll { mutableIntStateOf(0) }

        /** The page's part is the app's to do ([WEB_PAGE]: spotify/SpotifyOpen). */
        fun set(what: Without, out: Boolean) {
            bits = if (out) bits or (1 shl what.ordinal) else bits and (1 shl what.ordinal).inv()
            LyricsHooks.blurs = !LYRIC_BLUR.now
        }

        /** "mirror, blur"; empty with nothing left out. */
        fun names(): String = if (bits == 0) "" else entries.filter { it.now }.joinToString(", ") { it.note }
    }
}
