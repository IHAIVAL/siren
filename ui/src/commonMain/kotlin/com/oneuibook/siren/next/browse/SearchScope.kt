package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.state.Source

/**
 * Where a search looks (2.5.0 roadmap 2.5 / P1): every source that can answer, or one of them. It is picked with the
 * chips on the search page and kept apart from [BrowseModel.source], the account popup's choice that decides the other
 * pages; what a result plays with is its own source's, not this. YouTube Music is searched in [ALL] only while signed
 * in to it (S3; signed out, Korea's search answers without one song), and by its own chip either way: its songs play
 * from YouTube's stream (user 12-12), else from the phone or Spotify ([com.oneuibook.siren.next.ytm.YtmHandoff]).
 */
enum class SearchScope(val key: String, val source: Source?) {
    ALL("all", null), LOCAL("local", Source.LOCAL), SPOTIFY("spotify", Source.SPOTIFY),
    YTM("ytm", Source.YTM);

    companion object {
        /** Kept across starts under this key (absent: none picked yet). */
        const val PREF = "search_source"

        fun of(key: String?): SearchScope? = entries.firstOrNull { it.key == key }

        /**
         * Before one is picked: the browse source's, as 2.5.0 searched. The account popup's YouTube Music stays on all
         * (2.5.0 behaviour kept), which since S3 asks YouTube Music too while signed in.
         */
        fun following(browse: Source): SearchScope = when (browse) {
            Source.LOCAL -> LOCAL
            Source.SPOTIFY -> SPOTIFY
            Source.YTM -> ALL
        }

        fun effective(picked: SearchScope?, browse: Source): SearchScope = picked ?: following(browse)
    }
}

/** Which sources can answer a search now: songs on this device may be read, Spotify and YouTube Music signed in. */
data class SearchAvail(val local: Boolean, val spotify: Boolean, val ytm: Boolean = false)

/**
 * Why a source's search gave nothing: each source says its own, the others' results stay. [OFFLINE]: this device has no
 * network, which is said once for all of them; [KEPT]: it could not be asked now, what it has is an answer kept from before.
 */
enum class SearchProblem { SIGN_IN, WAIT, BUDGET, FAILED, OFFLINE, KEPT }

/** What the search page asks and shows for a scope (no drawing here). */
object SearchPlan {
    /** Rows a source shows beside the others in [SearchScope.ALL] (alone it shows all it has). */
    const val ALL_ROWS = 5

    /**
     * The sources asked, in the chips' order (the account popup's: 내 기기 음악, Spotify, YouTube Music).
     * All: only the ones that can answer, each on its own, at the same time. One picked: that one, even when it can't
     * answer, so the page says why (sign in, allow).
     */
    fun sections(scope: SearchScope, avail: SearchAvail): List<Source> = when (scope) {
        SearchScope.ALL -> listOfNotNull(Source.LOCAL.takeIf { avail.local }, Source.SPOTIFY.takeIf { avail.spotify }, Source.YTM.takeIf { avail.ytm })
        else -> listOf(scope.source!!)
    }

    /**
     * The order [sections]' rows stand in: as they are, YouTube Music's after Spotify's whichever answers first, so a
     * search looks the same each time. [ytmFirst]: Spotify was waited for and had not come ([PATIENCE_MS]), so YouTube
     * Music's rows are on the page and Spotify's come after them.
     */
    fun order(sections: List<Source>, ytmFirst: Boolean): List<Source> =
        if (ytmFirst && Source.YTM in sections) sections.filter { it == Source.LOCAL } + Source.YTM + sections.filter { it != Source.LOCAL && it != Source.YTM } else sections

    /** So long YouTube Music's answer waits for Spotify's, once it is there. */
    const val PATIENCE_MS = 800L

    /** Rows each source shows. */
    fun rows(scope: SearchScope): Int = if (scope == SearchScope.ALL) ALL_ROWS else Int.MAX_VALUE

    /** The genre grid under an empty field: its tiles are Spotify searches, so only where Spotify is searched. */
    fun genres(scope: SearchScope): Boolean = scope == SearchScope.ALL || scope == SearchScope.SPOTIFY

    /** What an empty field's page has under the recent terms and the genres. */
    enum class Begin { MOODS, NEW, ARTISTS, FILE_GENRES, FILE_FOLDERS }

    /**
     * The rows under an empty field, of the sources searched ([from]). None of them asks Spotify anything; YouTube Music's
     * are home's and explore's, asked for as seldom as there.
     */
    fun begin(scope: SearchScope, from: List<Source>): List<Begin> = when (scope) {
        SearchScope.SPOTIFY -> emptyList()
        SearchScope.YTM -> listOf(Begin.MOODS, Begin.NEW)
        SearchScope.LOCAL -> listOf(Begin.FILE_GENRES, Begin.FILE_FOLDERS)
        SearchScope.ALL -> listOfNotNull(Begin.MOODS.takeIf { Source.YTM in from }, Begin.NEW.takeIf { Source.YTM in from || Source.SPOTIFY in from },
            Begin.ARTISTS.takeIf { Source.YTM in from || Source.SPOTIFY in from }, Begin.FILE_GENRES.takeIf { Source.LOCAL in from })
    }

    /**
     * One source's results for one search: a new term, a new search ([run]) or another scope is another key, so what
     * was still loading for the last one is dropped with it and a late answer can't show under the new term.
     */
    fun key(scope: SearchScope, source: Source, q: String, run: Int): String = "search:${scope.key}:${source.prefix}:$run:$q"

    /** A failed Spotify search: signed out (or its sign-in no longer taken), asked to wait, the day's budget, or other. */
    fun problem(code: Int, reason: String, loggedIn: Boolean): SearchProblem = when {
        !loggedIn || code == 401 -> SearchProblem.SIGN_IN
        code == 429 && reason == "budget" -> SearchProblem.BUDGET
        code == 429 -> SearchProblem.WAIT
        else -> SearchProblem.FAILED
    }
}
