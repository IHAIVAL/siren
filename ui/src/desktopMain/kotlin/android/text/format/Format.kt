package android.text.format

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale

// Android's two ways of writing a date the shared screens use, over java.time in the app's three languages.

object DateFormat {
    /** The language's order for a month and its year ("yMMM", the only one asked for). */
    fun getBestDateTimePattern(l: Locale, @Suppress("UNUSED_PARAMETER") skeleton: String): String = when (l.language) {
        "ko" -> "y년 MMM"
        "ja" -> "y年M月"
        else -> "MMM y"
    }

    fun format(pattern: String, d: Date): CharSequence = java.text.SimpleDateFormat(pattern, Locale.getDefault()).format(d)
}

object DateUtils {
    const val MINUTE_IN_MILLIS = 60_000L

    fun getRelativeTimeSpanString(time: Long): CharSequence = getRelativeTimeSpanString(time, System.currentTimeMillis(), MINUTE_IN_MILLIS)

    /** "5분 전" within the week, as Android has it; the date after that. */
    fun getRelativeTimeSpanString(time: Long, now: Long, @Suppress("UNUSED_PARAMETER") least: Long): CharSequence {
        val m = (now - time).coerceAtLeast(0L) / MINUTE_IN_MILLIS
        val h = m / 60; val d = h / 24
        return when {
            m < 60 -> ago(m, "분 전", "分前", "minute")
            h < 24 -> ago(h, "시간 전", "時間前", "hour")
            d < 7 -> ago(d, "일 전", "日前", "day")
            else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Locale.getDefault()).format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))
        }
    }

    private fun ago(n: Long, ko: String, ja: String, en: String): String = when (Locale.getDefault().language) {
        "ko" -> "$n$ko"
        "ja" -> "$n $ja"
        else -> "$n $en" + (if (n == 1L) "" else "s") + " ago"
    }
}
