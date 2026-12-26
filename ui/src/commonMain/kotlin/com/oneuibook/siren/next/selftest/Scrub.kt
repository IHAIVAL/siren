package com.oneuibook.siren.next.selftest

/** What could be a secret or name a person, taken out of a text that goes to others (a report, what the user writes to us). */
object Scrub {
    private val RULES = listOf(
        Regex("github_pat_[A-Za-z0-9_]{20,}") to "‹token›",
        Regex("\\bgh[pousr]_[A-Za-z0-9]{20,}") to "‹token›",
        Regex("sk-ant-[A-Za-z0-9_-]{10,}") to "‹key›",
        Regex("\\b(bearer|basic)\\s+[A-Za-z0-9._~+/=-]{8,}", RegexOption.IGNORE_CASE) to "$1 ‹token›",
        Regex("\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{4,}") to "‹jwt›",
        Regex("\\b(BQ|AQ)[A-Za-z0-9_-]{60,}") to "‹token›",
        Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+") to "‹email›",
        Regex("\\b(media-user-token|myacinfo|itua|sp_dc|sp_key|sp_t|access_token|refresh_token|client_secret|password|token)([\"']?\\s*[=:]\\s*[\"']?)[^\\s\"';,&]{6,}",
            RegexOption.IGNORE_CASE) to "$1$2‹hidden›",
        Regex("spotify:user:[^\\s:\"]+") to "spotify:user:‹id›",
        Regex("open\\.spotify\\.com/user/[^\\s/?\"]+") to "open.spotify.com/user/‹id›",
        Regex("\\b[0-9a-fA-F]{32}\\b") to "‹id›",
        Regex("[A-Za-z0-9+/_-]{100,}={0,2}") to "‹long value›",
    )

    fun of(text: String): String {
        var s = text
        for ((re, to) in RULES) s = re.replace(s, to)
        return s
    }
}
