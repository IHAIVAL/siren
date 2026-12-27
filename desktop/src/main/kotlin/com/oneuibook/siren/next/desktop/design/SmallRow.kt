package com.oneuibook.siren.next.desktop.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.LocalDesk
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.MouseOver
import com.oneuibook.siren.next.browse.isOver
import com.oneuibook.siren.next.browse.overWith
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon

/**
 * A song's small row, 40 high: its cover, title over artist, and what [end] puts there. Two clicks play it, or one on the ▶ that comes
 * over its cover with the mouse; a finger plays it at once. [now]: the one that plays. [faint]: it will not play.
 * [middle]: at the mouse's middle button.
 */
@Composable
internal fun SmallRow(title: String, line: String, image: String?, modifier: Modifier = Modifier, now: Boolean = false, faint: Float = 1f, menu: (() -> Unit)? = null, middle: (() -> Unit)? = null, play: (() -> Unit)? = null,
                      end: @Composable RowScope.(over: Boolean) -> Unit = {}) {
    val look = LocalLook.current
    val desk = LocalDesk.current
    val mouse = remember { MouseOver() }
    val over = isOver(mouse)
    Row(modifier.fillMaxWidth().height(Sizes.ROW.dp).then(if (play == null) Modifier else Modifier.overWith(mouse).hit({ if (desk?.mouse != true) play() }, mark = Mark.TABLE, menu = menu, middle = middle, twice = { if (desk?.mouse == true) play() }))
        .padding(horizontal = 4.dp).alpha(faint), verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(5.dp)
        Box(Modifier.size(Sizes.ROW_COVER.dp), contentAlignment = Alignment.Center) {
            Art(image, Modifier.matchParentSize(), shape, px = 160)
            if (play != null) Comes(over) { seen ->
                Box(Modifier.matchParentSize().testTag(TAG_OVER_PLAY).graphicsLayer { alpha = seen() }.hit(play, mark = Mark.BUTTON).background(Color.Black.copy(alpha = 0.45f), shape), contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.PLAY, Color.White, Modifier.size(15.dp).rises(seen))
                }
            }
        }
        Column(Modifier.weight(1f).padding(start = 10.dp, end = 8.dp)) {
            Words(title, ink(13.5f, if (now) look.accent else look.text, line = 1.25f))
            Words(line, ink(Sizes.SMALL, look.text2, line = 1.25f))
        }
        end(over)
    }
}

/** A song's length at the end of its row; nothing while it is not known. */
@Composable
internal fun Length(ms: Long) { if (ms > 0) Words(clock(ms), ink(Sizes.SMALL, LocalLook.current.text2), Modifier.padding(end = 4.dp)) }
