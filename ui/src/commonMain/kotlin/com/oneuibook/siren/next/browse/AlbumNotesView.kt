package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.AppleMotion
import com.oneuibook.siren.next.browse.Press.pressable

/**
 * b83 item 8 (Apple Music's album page in the user's recording): an album's editor's notes under the page's buttons, two
 * lines and "더 보기"; tapped, the whole notes in a sheet that names Apple Music as where they come from.
 */
object AlbumNotesView {
    @Composable
    fun Lines(n: AppleMotion.Notes, onOpen: () -> Unit) {
        val look = LocalLook.current
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).pressable(Press.ROW, onOpen)
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp).testTag("album_notes")) {
            BasicText(n.lead.replace('\n', ' '), style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = look.text2), maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            BasicText(stringResource(R.string.album_notes_more), Modifier.align(Alignment.End).padding(top = 2.dp),
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = look.text))
        }
    }

    @Composable
    fun Whole(m: BrowseModel, key: String, title: String, art: String?, n: AppleMotion.Notes, onClose: () -> Unit) {
        val look = LocalLook.current
        OverBars(m, "album_notes") {
            Sheet(key = "album_notes:$key", title = title, subtitle = stringResource(R.string.album_notes_source), art = art, onClose = onClose) { _ ->
                BasicText(n.full.replace("\n", "\n\n"), Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp).testTag("album_notes_full"),
                    style = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, color = if (look.dark) Color.White else Color(0xFF0A0A0C)))
            }
        }
    }
}
