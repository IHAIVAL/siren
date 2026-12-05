package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Settings > Lyrics as the player's lyrics code reads them (old Lyrics prefs): online lyrics on or off, translations
 * shown, the lines' size, and each provider's switch and place in its group. The two groups (user 12-02 "두 묶음으로")
 * are the synced-lyrics sources and the sources that fill in translations, pronunciation or plain lyrics; each keeps its
 * own order. [version] goes up on every change, so the player drops what it found with the old settings.
 */
class LyricsPrefs(private val prefs: SharedPreferences, private val korean: () -> Boolean) {
    companion object {
        const val ONLINE = "lyrics"
        const val KO_TRANS = "lyrics_ko_trans"
        const val SCALE = "lyrics_scale"
        const val ORDER_SYNC = "lyrics_order_sync"
        const val ORDER_FILL = "lyrics_order_fill"
        const val SCALE_MIN = 0.8f
        const val SCALE_MAX = 1.5f

        /** The built-in orders (user 12-02 "NetEase 먼저"; "나무위키보다 웹 검색 결과", "벅스가사는 웹 아래"). */
        val SYNC = listOf("netease", "lrclib", "qq", "kugou")
        val FILL = listOf("web", "namu", "bugs", "youtube", "genius")
        /** On by default only in a Korean app (old koreanOnly): the Korean web, Namuwiki, YouTube captions, Genius. */
        val KOREAN_ONLY = setOf("web", "namu", "youtube", "genius")

        fun key(id: String) = "lyr_src_$id"
        fun isSync(id: String) = id in SYNC
    }

    private val v = MutableStateFlow(0)
    val version: StateFlow<Int> = v
    private fun changed() { v.value++ }

    fun online() = prefs.getBoolean(ONLINE, true)
    fun setOnline(on: Boolean) { prefs.edit().putBoolean(ONLINE, on).apply(); changed() }

    fun koTrans() = prefs.getBoolean(KO_TRANS, true)
    fun setKoTrans(on: Boolean) { prefs.edit().putBoolean(KO_TRANS, on).apply(); changed() }

    fun scale() = prefs.getFloat(SCALE, 1f).coerceIn(SCALE_MIN, SCALE_MAX)
    /** In 5% steps (old F1: 80–150%). */
    fun setScale(x: Float) {
        prefs.edit().putFloat(SCALE, (Math.round(x.coerceIn(SCALE_MIN, SCALE_MAX) * 20f) / 20f)).apply(); changed()
    }

    fun on(id: String) = prefs.getBoolean(key(id), id !in KOREAN_ONLY || korean())
    fun set(id: String, on: Boolean) { prefs.edit().putBoolean(key(id), on).apply(); changed() }

    /** One group's providers in the order dragged into; a provider added later joins at the end. */
    fun order(sync: Boolean): List<String> {
        val all = if (sync) SYNC else FILL
        val saved = prefs.getString(if (sync) ORDER_SYNC else ORDER_FILL, null)?.split(',').orEmpty().filter { it in all }.distinct()
        return saved + all.filter { it !in saved }
    }

    fun setOrder(sync: Boolean, ids: List<String>) {
        val all = if (sync) SYNC else FILL
        val l = ids.filter { it in all }.distinct()
        prefs.edit().putString(if (sync) ORDER_SYNC else ORDER_FILL, (l + all.filter { it !in l }).joinToString(",")).apply(); changed()
    }

    /** What the player asks, in order: the switched-on providers of the group (none when online lyrics are off). */
    fun asked(sync: Boolean): List<String> = if (!online()) emptyList() else order(sync).filter(::on)
}
