package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Settings > Lyrics as the player's lyrics code reads them (old Lyrics prefs): online lyrics on or off, translations
 * shown, the lines' size, and each provider's switch and place in its group. The two groups (user 12-02 "두 묶음으로")
 * are the synced-lyrics sources and the sources that fill in translations, pronunciation or plain lyrics; each keeps its
 * own order. [version] goes up on every change but the lines' size's ([sizes]), so the player drops what it found with the old settings.
 */
class LyricsPrefs(private val prefs: SharedPreferences, private val korean: () -> Boolean) {
    companion object {
        const val ONLINE = "lyrics"
        const val KO_TRANS = "lyrics_ko_trans"
        const val SCALE = "lyrics_scale"
        const val ORDER_SYNC = "lyrics_order_sync"
        const val ORDER_FILL = "lyrics_order_fill"
        /** The saved synced order was dragged into place since Apple comes first ([order]). */
        const val APPLE_FIRST = "lyrics_apple_first"
        const val SCALE_MIN = 0.8f
        const val SCALE_MAX = 1.5f

        /** The built-in orders (user 12-02 "NetEase 먼저"; "나무위키보다 웹 검색 결과", "벅스가사는 웹 아래"). */
        val SYNC = listOf("apple_ttml") + com.oneuibook.siren.next.lyrics.MoreSync.IDS + listOf("netease", "lrclib", "qq", "kugou")
        /** (0.0.7 feedback 18, "웹가사 우선도 티스토리 나무위키 블로그": Tistory posts, Namuwiki, then the other blogs; 12-07: yure.me first) */
        val FILL = listOf("yure", "tistory", "namu", "web", "youtube", "genius")
        // (Bugs removed, user 12-20 "웹 출처에 벅스 지우라니까": a saved order naming it drops it, [order])
        /** The order before 0.0.8 (Bugs since removed): kept as it was it is the old built-in one, and becomes the new one. */
        val FILL_007 = listOf("web", "namu", "bugs", "youtube", "genius")
        /** On by default only in a Korean app (old koreanOnly): the Korean web, Namuwiki, YouTube captions, Genius. */
        val KOREAN_ONLY = setOf("yure", "tistory", "web", "namu", "youtube", "genius")

        /**
         * The web's pages as Settings > Lyrics shows them (b105, user 12-13 "가사 출처 다시 정리했을텐데 여기 안바뀜"):
         * since b84 yure.me, Tistory and the other blogs are ONE turn, at the first of them in the order, reading the
         * search's top pages ([com.oneuibook.siren.next.lyrics.WebTop]); so the list shows them as one row with one
         * switch, [WEB_ROW], kept as the three ids underneath (orders and switches saved before stay as they were).
         */
        const val WEB_ROW = "web_pages"
        val WEB_KINDS = listOf("yure", "tistory", "web")

        fun key(id: String) = "lyr_src_$id"
        /** A window that is the main screen's (an unfolded inner screen, a tablet), not a phone-sized cover screen's. */
        fun mainScreen(w: Float, h: Float) = minOf(w, h) >= 480f && maxOf(w, h) >= 600f
        /**
         * Which sizes the player's lyrics take: the main screen's, except in a foldable's split, where the player has half
         * the inner screen and takes the cover screen's (0.0.9 feedback 3, "스플릿뷰에서는 커버 값으로"); [expanded]: the
         * player has come to rest at the full window.
         */
        fun mainSizes(w: Float, h: Float, foldSplit: Boolean, expanded: Boolean) = mainScreen(w, h) && (!foldSplit || expanded)
        /** The preview's lines on the main screen at 100 % (0.0.7 feedback 7, "전체화면 가사 너무 작은듯"; cover screen 26). */
        const val MAIN_PREVIEW_SP = 32f
        /** The main screen's lyrics page as it showed (the roomy column's [com.oneuibook.siren.next.layout.LyricsLook.ROOMY_SP]). */
        const val MAIN_PAGE_SP = 28f
        const val SP_MIN = 18f
        const val SP_MAX = 48f
        fun isSync(id: String) = id in SYNC

        private val sized = MutableStateFlow(0)
        /** The lines are to be drawn anew once: another size, font or weight ([Fonts]). */
        internal fun redraw() { sized.value++ }
    }

    private val v = MutableStateFlow(0)
    val version: StateFlow<Int> = v
    private fun changed() { v.value++ }
    /** Goes up when a size changes, or the lines' font or weight: the lines are drawn anew, and nothing is looked up. */
    val sizes: StateFlow<Int> = sized

    fun online() = prefs.getBoolean(ONLINE, true)
    fun setOnline(on: Boolean) { prefs.edit().putBoolean(ONLINE, on).apply(); changed() }

    fun koTrans() = prefs.getBoolean(KO_TRANS, true)
    fun setKoTrans(on: Boolean) { prefs.edit().putBoolean(KO_TRANS, on).apply(); changed() }

    /**
     * The four sizes (0.0.7 feedback 13, "가사 크기 커버 미리보기 커버 전체 / 메인 미리보기 메인 전체 따로"): the preview
     * over the plateau and the lyrics page, each on the cover screen (a phone-sized window) and on the main screen (a
     * wide window: an unfolded inner screen, a tablet). One size set before 0.0.8 ([SCALE]) is where each starts.
     */
    enum class Size(val key: String, val main: Boolean, val page: Boolean, val spKey: String, val baseSp: Float) {
        COVER_PREVIEW("lyrics_scale_cover_preview", false, false, "lyrics_sp_cover_preview", 26f),
        COVER_PAGE("lyrics_scale_cover_page", false, true, "lyrics_sp_cover_page", 26f),
        MAIN_PREVIEW("lyrics_scale_main_preview", true, false, "lyrics_sp_main_preview", MAIN_PREVIEW_SP),
        MAIN_PAGE("lyrics_scale_main_page", true, true, "lyrics_sp_main_page", MAIN_PAGE_SP),
        /**
         * 2.10.3, user 12-14 "요건 글자 너무 작네ㅡ 이것도 조절기능?" + "ㅇㅇ": the line over the card on a phone on its side
         * (the pill, b83 item 1), its own size, starting as the cover screen's preview; it was the raised block's
         * 15.3sp × 1.35 (~21sp) and could not be set.
         */
        SIDE_PREVIEW("lyrics_scale_side_preview", false, false, "lyrics_sp_side_preview", 26f);

        companion object {
            fun of(main: Boolean, page: Boolean) = entries.first { it.main == main && it.page == page }
        }
    }

    /** The 0.0.8 percent, kept only to carry it over ([sp]). */
    fun scale(s: Size) = prefs.getFloat(s.key, prefs.getFloat(SCALE, 1f)).coerceIn(SCALE_MIN, SCALE_MAX)

    /**
     * The lines' size in sp (0.0.8 b49 feedback 3, "퍼센트라 같은 100%여도 크기가 다름": the four percents multiplied
     * four different bases, 26, 32 and a width rule of 22–28). The size set is the size drawn, the same number the same
     * size on every screen; one saved as a percent starts as that percent of the base it had (so nothing changes size).
     */
    fun sp(s: Size): Float {
        val v = prefs.getFloat(s.spKey, -1f)
        return (if (v > 0f) v else Math.round(scale(s) * s.baseSp).toFloat()).coerceIn(SP_MIN, SP_MAX)
    }

    /** In 1sp steps. */
    fun setSp(s: Size, v: Float) {
        prefs.edit().putFloat(s.spKey, Math.round(v.coerceIn(SP_MIN, SP_MAX)).toFloat()).apply(); redraw()
    }

    fun on(id: String) = prefs.getBoolean(key(id), id !in KOREAN_ONLY || korean())
    fun set(id: String, on: Boolean) { prefs.edit().putBoolean(key(id), on).apply(); changed() }

    /** One group's providers in the order dragged into; a provider added later joins at the end. */
    fun order(sync: Boolean): List<String> {
        val all = if (sync) SYNC else FILL
        val saved = prefs.getString(if (sync) ORDER_SYNC else ORDER_FILL, null)?.split(',').orEmpty().filter { it in all }.distinct()
        // (Tistory came in 0.0.8: an order saved before it is the old default → the new default; one dragged by hand
        // gets Tistory just before the web search, which it was part of)
        var kept = saved
        if (!sync && kept.isNotEmpty() && "tistory" !in kept) {
            if (kept == FILL_007.filter { it in all }) return FILL
            val i = kept.indexOf("web")
            if (i >= 0) kept = kept.take(i) + "tistory" + kept.drop(i)
        }
        // (yure.me came in 12-07, first: an order saved before it gets it on top, user "출처 우선에 yure.me도 추가")
        if (!sync && kept.isNotEmpty() && "yure" !in kept) kept = listOf("yure") + kept
        // (Apple Music's TTML came in 0.0.17, first: a synced order saved before it gets it on top, on by default)
        // (and one saved with it lower down, before user 12-24 "싱크가사 최우선이 애플이어야 하는데": on top, until dragged again)
        if (sync && kept.isNotEmpty() && ("apple_ttml" !in kept || !prefs.getBoolean(APPLE_FIRST, false))) kept = listOf("apple_ttml") + (kept - "apple_ttml")
        // (upstream Prism's sources came in 12-12: an order saved before them gets them right after Apple's TTML)
        val newer = com.oneuibook.siren.next.lyrics.MoreSync.IDS.filter { it !in kept }
        if (sync && kept.isNotEmpty() && newer.isNotEmpty()) kept.indexOf("apple_ttml").let { i -> kept = kept.take(i + 1) + newer + kept.drop(i + 1) }
        return kept + all.filter { it !in kept }
    }

    /** The rows of one group as the settings list shows them: the web's pages one row ([WEB_ROW]) where the first of them is. */
    fun rows(sync: Boolean): List<String> {
        val o = order(sync)
        if (sync) return o
        val at = o.indexOfFirst { it in WEB_KINDS }
        return o.filterIndexed { i, id -> id !in WEB_KINDS || i == at }.map { if (it in WEB_KINDS) WEB_ROW else it }
    }

    /** A row's switch: the web row is on while any of its pages is. */
    fun rowOn(id: String) = if (id == WEB_ROW) WEB_KINDS.any(::on) else on(id)

    /** A row's switch set: the web row sets all its pages. */
    fun setRow(id: String, on: Boolean) {
        if (id != WEB_ROW) return set(id, on)
        prefs.edit().apply { WEB_KINDS.forEach { putBoolean(key(it), on) } }.apply(); changed()
    }

    /** The rows' order kept: the web row stands for its pages, in the order they had among themselves. */
    fun setRowOrder(sync: Boolean, rows: List<String>) {
        val web = order(sync).filter { it in WEB_KINDS }
        setOrder(sync, rows.flatMap { if (it == WEB_ROW) web else listOf(it) })
    }

    fun setOrder(sync: Boolean, ids: List<String>) {
        val all = if (sync) SYNC else FILL
        val l = ids.filter { it in all }.distinct()
        prefs.edit().putString(if (sync) ORDER_SYNC else ORDER_FILL, (l + all.filter { it !in l }).joinToString(","))
            .apply { if (sync) putBoolean(APPLE_FIRST, true) }.apply(); changed()
    }

    /** What the player asks, in order: the switched-on providers of the group (none when online lyrics are off). */
    fun asked(sync: Boolean): List<String> = if (!online()) emptyList() else order(sync).filter(::on)
}
