package com.oneuibook.siren.next.ytm

/**
 * The self test's line on what YouTube Music answers this account (user 12-27 "뮤직 구독 없는 계정": home and a mix stayed
 * empty, and nothing told whether YouTube took the account and what it sent): home and explore asked for now, how much of
 * each came and was read, and the session's own record. Counts and part names; no title, account, address or cookie.
 */
object YtmAnswers {
    /** [good]: music came for whoever asks, as the account when one is signed in. */
    class Told(val good: Boolean, val summary: String, val detail: String)

    /** Two pages, asked for now however new the kept ones are. A worker thread. */
    fun ask(catalog: YtmCatalog = Ytm.catalog, session: YtmSession? = Ytm.session): Told {
        val pages = listOf("home" to { catalog.feedHome(null, YtmFeeds.country()) }, "explore" to { catalog.feedExplore(YtmFeeds.country()) }).map { (name, read) ->
            try { read().let { f -> f.shelves.isNotEmpty() to "$name ${words(f)}" } }
            catch (e: YtmError) { false to "$name failed (${e.code})" }
            catch (e: Exception) { false to "$name stopped (${e.javaClass.simpleName})" }
        }
        val who = when {
            !YtmAuth.signedIn -> "signed out"
            session == null -> "signed in"
            session.isOver -> "sign-in no longer taken"
            session.takes -> "account taken"
            else -> "account NOT taken"
        }
        return Told(pages.all { it.first } && (!YtmAuth.signedIn || session?.takes != false), "$who: " + pages.joinToString("; ") { it.second },
            session?.report()?.joinToString("\n") ?: "no record")
    }

    private fun words(f: YtmFeed) = "${f.shelves.size} shelves read of ${f.came} sent, ${f.shelves.sumOf { it.items.size }} cards, ${f.chips.size} chips, " +
        "${f.groups.sumOf { it.second.size }} moods, " + if (f.continuation.isEmpty()) "no next page" else "a next page"
}
