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
        /** A part of the bottom bar moving this far in one frame has jumped (old judgeDock, "순간이동"). */
        const val JUMP_DP = 48f
        /** On a split the tab bar stays where it was as the player opens beside the pages (memory 12-02 13:06). */
        const val KEPT_DP = 4f

        /**
         * Plan S6, the old judgeDock to Next's bar ([com.oneuibook.siren.next.ui.Dock]): no part of the bar (the tabs'
         * pill, the music bar, the folded first tab) jumps [JUMP_DP] in one frame; on a [split] the tabs stay where they
         * were; and the pane grows over frames, not at once (fewer than two frames on the way while there were ten
         * or more is a jump). The old "centred in its area" rule is not Next's: its row puts the tabs in the left half.
         */
        fun judgeOpen(frames: List<Frame>, split: Boolean): Triple<String, String, String> {
            val notes = ArrayList<String>()
            var status = "PASS"
            fun warn(s: String) { notes.add("WARN $s"); status = "WARN" }
            fun ok(s: String) = notes.add("ok $s")
            fun info(s: String) = notes.add("info $s")
            fun moved(a: Box, b: Box) = maxOf(kotlin.math.abs(a.l - b.l), kotlin.math.abs(a.t - b.t), kotlin.math.abs(a.r - b.r), kotlin.math.abs(a.b - b.b))
            val f = java.util.Locale.US
            if (frames.size < 3) info("only " + frames.size + " frames seen")
            else {
                var jump = 0f; var at = -1; var part = ""
                for (i in 1 until frames.size) {
                    for ((k, get) in listOf<Pair<String, (Frame) -> Box?>>("tabs" to { it.pill }, "music bar" to { it.mini }, "first tab" to { it.fold })) {
                        val a = get(frames[i - 1]) ?: continue; val b = get(frames[i]) ?: continue
                        val j = moved(a, b)
                        if (j > jump) { jump = j; at = i; part = k }
                    }
                }
                if (jump >= JUMP_DP) warn(String.format(f, "the %s jumped %.0fdp in one frame (frame %d of %d)", part, jump, at, frames.size))
                else ok(String.format(f, "largest move of the bar in one frame %.0fdp over %d frames", jump, frames.size))
                val mid = frames.count { it.open > 0.001f && it.open < 0.999f }
                if (frames.size >= 10 && mid < 2) warn("the player jumped open ($mid frames on the way)")
                else ok("the player grew over $mid frames")
                var paneJump = 0f
                for (i in 1 until frames.size) { val a = frames[i - 1].pane ?: continue; val b = frames[i].pane ?: continue; paneJump = maxOf(paneJump, moved(a, b)) }
                info(String.format(f, "largest move of the pane in one frame %.0fdp", paneJump))
            }
            val p0 = frames.firstOrNull { it.pill != null }?.pill; val p1 = frames.lastOrNull { it.pill != null }?.pill
            if (split && p0 != null && p1 != null) {
                val m = moved(p0, p1)
                if (m <= KEPT_DP) ok("the tabs stayed in place as the player opened beside the pages")
                else warn(String.format(f, "the tabs moved %.0fdp as the player opened beside the pages (left %.0f→%.0f, right %.0f→%.0f)", m, p0.l, p1.l, p0.r, p1.r))
            }
            val m0 = frames.firstOrNull()?.mini; val m1 = frames.lastOrNull()?.mini
            info("music bar " + (m0?.let { String.format(f, "%.0f–%.0fdp", it.l, it.r) } ?: "none") + " → " + (m1?.let { String.format(f, "%.0f–%.0fdp", it.l, it.r) } ?: "none"))
            return Triple(status, notes.filter { !it.startsWith("info") }.joinToString(" · ").ifEmpty { "nothing to check" }, notes.joinToString("\n"))
        }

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
            // (shut, and at rest, before the next is asked for, as a finger does it: on the tablet's whole window what is asked for
            // beside one still open is a second pane, and goes with it. "the queue did not come up: open", 2027-01-02)
            val was = state()
            val inTheWay = was != null && (was.lyricsOn || p == Panel.QUEUE && was.infoOn || p == Panel.INFO && was.queueOn)
            if (inTheWay && (p == Panel.QUEUE || p == Panel.INFO)) { act { it.lyrics(false); it.queue(false); it.info(false) }; settle() }
            when (p) {
                Panel.COVER -> act { it.lyrics(false); it.queue(false); it.info(false) }
                Panel.LYRICS -> act { it.queue(false); it.info(false); it.lyrics(true) }
                Panel.QUEUE -> act { it.queue(true) }
                Panel.INFO -> act { it.info(true) }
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
                text != null && SelfTest.midway(text).isNotEmpty() -> env.report(section, "$label · ${p.key}", "FAIL", SelfTest.restsPartWay(SelfTest.midway(text)), detail)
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

    /** The music bar's way in, judged ([judgeOpen]). */
    private fun opening(frames: List<Frame>, after: DriveState?) {
        if (after?.isOpen != true) { env.report(SEC, "round · opened by the music bar", "FAIL", "the player did not open", "frames seen " + frames.size); return }
        val (status, summary, detail) = judgeOpen(frames, after.split)
        env.report(SEC, "round · opened by the music bar", status, summary, detail)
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
