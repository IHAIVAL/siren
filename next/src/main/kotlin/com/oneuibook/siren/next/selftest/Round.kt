package com.oneuibook.siren.next.selftest

import com.oneuibook.siren.next.layout.Box

/** What a [Round] needs from the run: the player's controls, the main thread, the clock, pictures and the report. */
internal interface RoundEnv {
    /** The player screen's control set now (a re-created screen hands in its own); read on the main thread. */
    fun drive(): Drive?
    /** Runs [f] on the main thread and waits for it. */
    fun <T> main(f: () -> T): T?
    fun sleep(ms: Long)
    /** The player as drawn now ([SelfTest.playerText]), or null when it is not on screen. */
    fun layout(): String?
    /** How many more pictures the run may take ([Round.MAX_SHOTS] in all). */
    fun shotsLeft(): Int
    /** A picture of the window as [name]; [seams]: read the mirror's seams on it too. Null when none was taken. */
    fun shoot(name: String, seams: Boolean): Shot?
    /** Runs [action] on the main thread and writes down the bottom bar and the pane on every frame for [ms]. */
    fun watch(ms: Long, action: () -> Unit): List<Frame>
    fun report(section: String, name: String, status: String, summary: String, detail: String)
}

/** A picture taken: its file's name, and the mirror's seams read on it (null: not read) and whether one is a hard line. */
internal class Shot(val name: String, val seams: String? = null, val seamLine: Boolean = false)

/** One frame while the player opens: the bottom bar's parts (pages' area, dp), the pane (window, dp) and the open value. */
internal class Frame(val pill: Box?, val mini: Box?, val fold: Box?, val pane: Box?, val open: Float)

/**
 * 2.0.0 b68 item 6 (plan S2–S5, S7): the self test moves the player by itself and takes its pictures, as the old app's
 * run did (app/…/prism/SelfTest.kt states / panelChecks):
 *  - [full], the first round: ① the player shut, the pages with the music bar; ② opened by the music bar's way, the
 *    bottom bar and the pane watched frame by frame; ③ the cover; ④ the lyrics, and again once their floating controls
 *    have gone; ⑤ the queue; ⑥ the song info; ⑦ on a split, the full window's cover and lyrics; then back as it was.
 *  - [short], after each turn / fold / split-screen step the person is asked for: the cover and the lyrics only.
 * Every step waits until the movement is at rest ([settle]) and then measures ([SelfTest.judgeLayout]), takes a picture
 * and checks the panel asked for is the one there. Whatever happens, the player goes back to how the round found it
 * ([restore]); playback, the song and the queue are never touched. With no song playing nothing moves (S7).
 */
internal class Round(private val env: RoundEnv) {
    companion object {
        /** The relay takes at most 24 pictures a report (relay/src/index.js), the app sends no more (SelfTest.uploadNow). */
        const val MAX_SHOTS = 24
        const val SETTLE_MAX_MS = 3000L
        /** A movement asked for starts on a later frame: the first look waits this long. */
        const val START_MS = 80L
        /** At rest this long before measuring (plan S2: "진행값이 끝에 닿고 0.3초"). */
        const val REST_MS = 300L
        /** How long the lyrics page's controls are given to go (3 s plan H1, 5 s before it, and their fade). */
        const val QUIET_MAX_MS = 7000L
        const val OPEN_WATCH_MS = 1500L
        const val SEC = "player"

        /**
         * Pictures for the step round when [left] may still be taken and [stepsAfter] steps follow: both (cover and
         * lyrics) while every later step can still have one, else the lyrics only (plan S5), else none.
         */
        fun stepShots(left: Int, stepsAfter: Int): Int = when {
            left >= 2 + stepsAfter -> 2
            left >= 1 -> 1
            else -> 0
        }
    }

    private enum class Panel(val key: String) { COVER("cover"), LYRICS("lyrics"), QUEUE("queue"), INFO("song info") }

    private fun state(): DriveState? = env.main { env.drive()?.state() }
    private fun act(f: (Drive) -> Unit) { env.main { env.drive()?.let(f) } }

    /** Until every movement is at rest (at most [SETTLE_MAX_MS]), then [REST_MS] more. */
    fun settle() {
        env.sleep(START_MS)
        var waited = START_MS
        while (waited < SETTLE_MAX_MS) {
            val s = state() ?: break
            if (s.settled) break
            env.sleep(50); waited += 50
        }
        env.sleep(REST_MS)
    }

    /** The first round (S2). [song]: a song is playing; without one nothing moves (S7). */
    fun full(song: Boolean) {
        if (!song) { env.report(SEC, "round", "SKIP", "no song playing: play a song and run again for the player's pictures", ""); return }
        val s0 = state() ?: run { env.report(SEC, "round", "SKIP", "the player is not on screen", ""); return }
        try {
            // ① the pages with the music bar
            act { it.reset(false) }
            settle()
            val shut = state()
            val pic = if (env.shotsLeft() > 0) env.shoot("r1_pages", false) else null
            if (shut?.isOpen == true) env.report(SEC, "round · pages", "FAIL", "the player did not close", pictureLine(pic))
            else env.report(SEC, "round · pages", "INFO", "pages with the music bar (see the picture)", pictureLine(pic))
            // ② opened by the music bar's way, watched frame by frame
            val frames = env.watch(OPEN_WATCH_MS) { env.drive()?.open(true) }
            settle()
            val opened = state()
            opening(frames, opened)
            val split = opened?.split == true
            panels(if (split) "split" else "player", "r2", listOf(Panel.COVER, Panel.LYRICS, Panel.QUEUE, Panel.INFO), quiet = true)
            // ⑦ a split's full window
            if (split && opened?.isOpen == true) {
                act { it.reset(true); it.expand(true) }
                settle()
                panels("full", "r3", listOf(Panel.COVER, Panel.LYRICS), quiet = false)
                act { it.reset(true) }
                settle()
            }
        } finally { restore(s0, "round") }
    }

    /**
     * The step round (S3) after the step [label]: the cover and the lyrics, with [pictures] of them (2 both, 1 the
     * lyrics only, 0 none; [stepShots]). False when it did not run (no song, no player).
     */
    fun short(song: Boolean, label: String, file: String, pictures: Int): Boolean {
        if (!song) return false
        val s0 = state() ?: return false
        try {
            if (s0.isFull || !s0.isOpen) { act { it.reset(true) }; settle() }
            val split = state()?.split == true
            panelsIn(label + ": " + (if (split) "split" else "player"), file, listOf(Panel.COVER, Panel.LYRICS), quiet = false,
                shots = if (pictures >= 2) setOf(Panel.COVER, Panel.LYRICS) else if (pictures == 1) setOf(Panel.LYRICS) else emptySet(), section = "transitions")
        } finally { restore(s0, label) }
        return true
    }

    private fun panels(label: String, file: String, list: List<Panel>, quiet: Boolean) =
        panelsIn("round · $label", file, list, quiet, list.toSet(), SEC)

    /** Each of [list] in turn: asked for, at rest, measured, pictured where [shots] says, judged. */
    private fun panelsIn(label: String, file: String, list: List<Panel>, quiet: Boolean, shots: Set<Panel>, section: String) {
        for (p in list) {
            when (p) {
                Panel.COVER -> act { it.lyrics(false); it.queue(false); it.info(false) }
                Panel.LYRICS -> act { it.queue(false); it.info(false); it.lyrics(true) }
                Panel.QUEUE -> act { it.lyrics(false); it.info(false); it.queue(true) }
                Panel.INFO -> act { it.lyrics(false); it.info(true) }
            }
            settle()
            val s = state()
            val name = file + "_" + p.key.replace(' ', '_')
            val pic = if (p in shots && env.shotsLeft() > 0) env.shoot(name, p == Panel.COVER) else null
            val text = env.layout()
            val there = s != null && when (p) {
                Panel.COVER -> s.isOpen && !s.lyricsOn && s.sheet < 0.5f
                Panel.LYRICS -> s.isOpen && s.lyricsOn && s.sheet < 0.5f
                Panel.QUEUE -> s.isOpen && s.queueOn
                Panel.INFO -> s.isOpen && s.infoOn
            }
            val clip = if (p == Panel.COVER) env.main { env.drive()?.clip() } else null
            val detail = (text ?: "the player is not on screen") + (clip?.let { "\nCanvas: $it" } ?: "") + "\n" + pictureLine(pic) +
                (pic?.seams?.let { "\nmirror seams: $it" } ?: "")
            val head = text?.lineSequence()?.firstOrNull().orEmpty()
            when {
                !there -> env.report(section, "$label · ${p.key}", "FAIL", "the ${p.key} did not come up: " + s?.let(::describe), detail)
                text != null && SelfTest.judgeLayout(text) == "FAIL" -> env.report(section, "$label · ${p.key}", "FAIL", "a part of the player is outside the window", detail)
                pic?.seamLine == true -> env.report(section, "$label · ${p.key}", "WARN", "a hard line where the mirror meets the cover", detail)
                else -> env.report(section, "$label · ${p.key}", "PASS", head + (clip?.let { " · $it" } ?: ""), detail)
            }
            if (p == Panel.LYRICS && quiet) quietLyrics(label, file)
        }
        act { it.lyrics(false); it.queue(false); it.info(false) }
        settle()
    }

    /** The lyrics page once its floating controls have gone by themselves (plan S2: with the strip lowered, item 2). */
    private fun quietLyrics(label: String, file: String) {
        var waited = 0L
        var c = state()?.controls ?: return
        while (waited < QUIET_MAX_MS && c > 0.02f) { env.sleep(250); waited += 250; c = state()?.controls ?: return }
        if (c > 0.02f) { env.report(SEC, "$label · lyrics, controls gone", "INFO", "the controls stayed (paused, or held by a menu)", ""); return }
        env.sleep(REST_MS)
        val pic = if (env.shotsLeft() > 0) env.shoot(file + "_lyrics_quiet", false) else null
        env.report(SEC, "$label · lyrics, controls gone", "INFO", "gone by themselves after about " + (waited / 1000.0).let { "%.1f".format(java.util.Locale.US, it) } + " s",
            (env.layout() ?: "") + "\n" + pictureLine(pic))
    }

    /** The music bar's way in: how many frames it took and where the pane went (S6 judges the bar). */
    private fun opening(frames: List<Frame>, after: DriveState?) {
        val mid = frames.count { it.open > 0.001f && it.open < 0.999f }
        val detail = "frames seen " + frames.size + ", on the way " + mid
        if (after?.isOpen != true) env.report(SEC, "round · opened by the music bar", "FAIL", "the player did not open", detail)
        else env.report(SEC, "round · opened by the music bar", "PASS", "open in $mid frames", detail)
    }

    /** Back to how [s0] stood (S4): open or shut, the full window or the split, the panel that was open. */
    fun restore(s0: DriveState, label: String) {
        act { it.reset(s0.isOpen) }
        settle()
        if (s0.isOpen) {
            act { d ->
                if (s0.isFull) d.expand(true)
                when { s0.lyricsOn -> d.lyrics(true); s0.queueOn -> d.queue(true); s0.infoOn -> d.info(true) }
            }
            settle()
        }
        val now = state() ?: return
        val same = now.isOpen == s0.isOpen && now.isFull == s0.isFull && now.lyricsOn == s0.lyricsOn && now.queueOn == s0.queueOn && now.infoOn == s0.infoOn
        if (!same) env.report(SEC, "$label · back as it was", "WARN", "not back: was " + describe(s0) + ", now " + describe(now), "")
    }

    private fun describe(s: DriveState) = (if (!s.isOpen) "shut" else if (s.isFull) "full" else "open") +
        (if (s.lyricsOn) " + lyrics" else "") + (if (s.queueOn) " + queue" else "") + (if (s.infoOn) " + song info" else "")

    private fun pictureLine(s: Shot?) = if (s != null) "picture: shots/" + s.name else "picture: not taken"
}
