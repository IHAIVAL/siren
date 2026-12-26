package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.PageTitle
import com.oneuibook.siren.next.desktop.design.ScrollPage
import com.oneuibook.siren.next.desktop.design.SettingHead
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.TextBox
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.selftest.Scrub

/**
 * What the user writes to us. The phone sends it by the project's relay, whose key is in no PC build: here the user puts it
 * where it goes, the project's page on GitHub, so that nothing leaves the PC by itself and all that would is on the screen.
 */
internal object PcFeedback {
    const val WHERE = "https://github.com/IHAIVAL/siren/issues/new"
    /** The phone's Feedback.MAX_TEXT. */
    const val MOST = 8000

    /** [words] and how this Siren stands ([status]), without what could be a secret or name a person. */
    fun text(words: String, status: String): String = Scrub.of(words.trim().take(MOST) + "\n\n---\n\n```\n" + status + "\n```\n")
}

@Composable
internal fun FeedbackPage(app: PcApp) {
    val look = LocalLook.current
    val words = app.shell.feedback
    val status = remember { app.report() }
    /** False: there is nothing to send yet. */
    fun take(): Boolean {
        if (words.text.isBlank()) { app.say(app.getString(R.string.feedback_empty)); return false }
        copy(PcFeedback.text(words.text.toString(), status))
        return true
    }
    ScrollPage {
        item(key = "title") { PageTitle(stringResource(R.string.feedback_title)) }
        item(key = "write") {
            Column(Modifier.padding(horizontal = Sizes.EDGE.dp).widthIn(max = 720.dp).fillMaxWidth()) {
                stringResource(R.string.pc_feedback_hint).let { TextBox(words, it, Modifier.fillMaxWidth(), hint = it, least = 140, most = 280) }
                Row(Modifier.padding(top = 12.dp, bottom = 10.dp)) {
                    WordButton(stringResource(R.string.pc_feedback_go), main = true) { if (take()) { app.say(app.getString(R.string.pc_feedback_paste)); app.web(PcFeedback.WHERE) } }
                    WordButton(stringResource(R.string.pc_feedback_copy), Modifier.padding(start = 8.dp)) { if (take()) app.say(app.getString(R.string.copied)) }
                }
                Note(stringResource(R.string.pc_feedback_note), lines = 8)
                SettingHead(stringResource(R.string.pc_feedback_status))
                SelectionContainer { Words(status, ink(12f, look.text2, line = 1.4f), lines = Int.MAX_VALUE) }
            }
        }
    }
}
