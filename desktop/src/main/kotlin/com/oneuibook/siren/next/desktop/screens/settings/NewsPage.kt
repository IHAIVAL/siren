package com.oneuibook.siren.next.desktop.screens.settings

import android.content.SharedPreferences
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.VERSION
import com.oneuibook.siren.next.desktop.design.PageTitle
import com.oneuibook.siren.next.desktop.design.ScrollPage
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.settings.ReleaseNotes
import com.oneuibook.siren.next.settings.ReleaseNotesView
import java.util.Locale

/** The page of what each version of the PC app brought, and the one for writing to us ([Route.Settings]). */
internal const val NEWS = "news"
internal const val FEEDBACK = "feedback"

/** What is new in Siren on the PC: resources/news, a text per language, newest version first, each under "## <version>". */
internal object News {
    /** The version whose news the user was told of (the phone's name for it: this device's own, in no backup). */
    const val SEEN = "news_seen"
    val LANGUAGES = listOf("en", "ko", "ja")

    fun text(language: String): String = News::class.java.getResource("/news/${if (language in LANGUAGES) language else "en"}.md")!!.readText()

    fun versions(text: String): List<String> = text.lines().filter { it.startsWith("## ") }.map { it.removePrefix("## ").trim() }

    /** Whether to say, once, that this version has news: not on a PC Siren is new on ([usedBefore]). */
    fun unseen(prefs: SharedPreferences, usedBefore: Boolean, version: String = VERSION): Boolean {
        if (prefs.getString(SEEN, null) == version) return false
        prefs.edit().putString(SEEN, version).apply()
        return usedBefore && version in versions(text("en"))
    }
}

/** The rows of 설정 > 정보 that open these pages. */
internal fun newsRows(app: PcApp): Array<Setting> = arrayOf(
    Setting.Own(R.string.news_title, R.string.pc_news_note) {
        SettingRow(stringResource(R.string.news_title), stringResource(R.string.pc_news_note)) { WordButton(stringResource(R.string.pc_set_open)) { app.browse.open(Route.Settings(NEWS)) } }
    },
    Setting.Own(R.string.feedback_title, R.string.pc_feedback_row) {
        SettingRow(stringResource(R.string.feedback_title), stringResource(R.string.pc_feedback_row)) { WordButton(stringResource(R.string.pc_set_open)) { app.browse.open(Route.Settings(FEEDBACK)) } }
    })

@Composable
internal fun NewsPage(@Suppress("UNUSED_PARAMETER") app: PcApp) {
    val language = Locale.getDefault().language
    val blocks = remember(language) { ReleaseNotes.parse(News.text(language)) }
    SelectionContainer {
        ScrollPage {
            item(key = "title") { PageTitle(stringResource(R.string.news_title)) }
            item(key = "notes") { ReleaseNotesView(blocks, emptyMap(), Modifier.padding(horizontal = Sizes.EDGE.dp).widthIn(max = 720.dp)) }
        }
    }
}
