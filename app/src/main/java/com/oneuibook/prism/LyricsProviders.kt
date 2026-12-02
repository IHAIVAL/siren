package com.oneuibook.prism

/**
 * Every lyrics provider in one table: its id, its name in the lists, which group it is in and how it is switched on by
 * default. The order of the table is the built-in order (user 2026-12-02: NetEase first; the web search before
 * Namuwiki; Bugs under both). Until 2026-12-02 this was two arrays side by side ([Lyrics.PROVIDER_IDS],
 * [Lyrics.PROVIDER_NAMES]) and two sets ([Lyrics.isSyncSource], the providers that carry their own Korean lines), and
 * reordering one array without the other gave sources the wrong names; those are now read from here.
 *
 * Asking a provider stays in [Lyrics.askProvider] (the lookups are Lyrics' own).
 */
object LyricsProviders {
    class Provider(
        @JvmField val id: String,
        @JvmField val name: String,
        /** Asked for synced lyrics (the first group in Settings > Lyrics); the others fill in afterwards. */
        @JvmField val sync: Boolean,
        /** May carry the song's own Korean lines: while one of these is still to be asked, the search goes on. */
        @JvmField val translating: Boolean,
        /** Off by default outside a Korean app (the web sources). */
        @JvmField val koreanOnly: Boolean,
    )

    @JvmField
    val ALL: List<Provider> = listOf(
        Provider(Lyrics.SRC_NETEASE, "NetEase Cloud Music", sync = true, translating = true, koreanOnly = false),
        Provider(Lyrics.SRC_LRCLIB, "LRCLIB", sync = true, translating = true, koreanOnly = false),
        Provider(Lyrics.SRC_QQ, "QQ Music", sync = true, translating = true, koreanOnly = false),
        Provider(Lyrics.SRC_KUGOU, "Kugou Lyrics", sync = true, translating = false, koreanOnly = false),
        Provider(Lyrics.SRC_WEB, "웹 검색", sync = false, translating = false, koreanOnly = true),
        // (Namuwiki: on by default in a Korean app, elsewhere only with 9.5.30's "Namuwiki first", see Lyrics.isProviderEnabled)
        Provider(Lyrics.SRC_NAMU, "나무위키", sync = false, translating = false, koreanOnly = true),
        Provider(Lyrics.SRC_BUGS, "벅스", sync = false, translating = true, koreanOnly = false),
        Provider(Lyrics.SRC_YOUTUBE, "YouTube", sync = false, translating = false, koreanOnly = true),
        Provider(Lyrics.SRC_GENIUS, "Genius", sync = false, translating = false, koreanOnly = true),
    )

    private val BY_ID: Map<String, Provider> = ALL.associateBy { it.id }

    @JvmStatic
    fun of(id: String?): Provider? = if (id == null) null else BY_ID[id]

    @JvmStatic
    fun ids(): Array<String> = ALL.map { it.id }.toTypedArray()

    @JvmStatic
    fun names(): Array<String> = ALL.map { it.name }.toTypedArray()

    /** The provider's name, or [id] itself for one that is not in the table (a page, a pasted text, a removed one). */
    @JvmStatic
    fun name(id: String?): String? = of(id)?.name ?: id

    @JvmStatic
    fun isSync(id: String?): Boolean = of(id)?.sync == true

    @JvmStatic
    fun isTranslating(id: String?): Boolean = of(id)?.translating == true
}
