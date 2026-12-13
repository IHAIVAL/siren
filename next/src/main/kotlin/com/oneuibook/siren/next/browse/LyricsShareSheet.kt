package com.oneuibook.siren.next.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.lyrics.LyricsCard
import com.oneuibook.siren.next.state.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the share sheet is for: the song, its lines' texts as shown, and the line sung when it opened (−1: none). */
class ShareLines(val track: Track, val texts: List<String>, val at: Int)

/**
 * "가사 공유" (old shareLyricsMenu, F1): the lines from two before the sung one, at most 10, the sung one in the accent
 * colour; the picked line and the few after it go on a card ([LyricsCard]) with the cover, and the share sheet opens.
 */
@Composable
fun LyricsShareSheet(app: SirenApp, s: ShareLines) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    val scope = rememberCoroutineScope()
    val t = s.track
    val rows = LyricsCard.rows(s.texts, maxOf(0, s.at))
    Sheet(key = "lyrics_share:" + t.id.value, title = stringResource(R.string.lyrics_share_pick), subtitle = listOf(t.title, t.artist).filter { it.isNotEmpty() }.joinToString(" · "),
        art = t.artUrl, onClose = { app.sharing = null }) { dismiss ->
        for ((i, label) in rows) {
            SheetRow(label, BIcon.LYRICS, color = if (i == s.at) look.accent else null) {
                val lines = LyricsCard.pick(s.texts, i)
                val cover = app.art.ready.value[t.id]?.cover
                val chooser = ctx.getString(R.string.lyrics_share)
                scope.launch {
                    val f = withContext(Dispatchers.IO) { LyricsCard.write(ctx, t.title, t.artist, cover, lines) }
                    if (f == null) { app.browse.menu.say(R.string.action_failed); return@launch }
                    val ok = runCatching { ctx.startActivity(LyricsCard.intent(ctx, f, t.title, t.artist, chooser)) }.isSuccess
                    if (!ok) app.browse.menu.say(R.string.action_failed)
                    dismiss()
                }
            }
        }
    }
}
