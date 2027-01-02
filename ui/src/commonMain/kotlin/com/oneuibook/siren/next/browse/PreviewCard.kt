package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.look.glass
import com.oneuibook.siren.next.preview.PreviewFeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val TAG_PREVIEW_CARD = "preview_card"

/** The way to the preview feed on a home, a card without a title of its own over it; nothing where the app has no feed. */
internal fun previewPart(m: BrowseModel): List<HomePart> = m.preview?.let { feed -> listOf(HomePart("preview", counts = false) { PreviewCard(m, feed) }) }.orEmpty()

/** 미리듣기 on home: the covers of the next songs, as far as the day's are known (nobody is asked for them), its name and a line. */
@Composable
private fun PreviewCard(m: BrowseModel, feed: PreviewFeed) {
    val look = LocalLook.current
    var covers by remember { mutableStateOf<List<String>>(emptyList()) }
    PageEffect(m.refresh, asks = false) {
        val l = withContext(Dispatchers.IO) { runCatching { feed.coming() }.getOrDefault(emptyList()) }.mapNotNull { it.item.image }.distinct().take(3)
        whenLanded { covers = l }
    }
    val shape = RoundedCornerShape(16.dp)
    val back = LocalCardBack.current
    // (the recent tiles' own plate)
    val face = if (back != null) Modifier.glass(back, shape, RecentTiles.plate(look.dark), look.dark, com.oneuibook.siren.next.look.Glass.MIN_BLUR,
        rawTint = true, shadow = 0f, part = com.oneuibook.siren.next.look.Without.CARD_GLASS).border(0.7.dp, RecentTiles.rim(look.dark), shape)
    // (over the playing cover, which is a blurred picture already, that plate alone)
    else if (look.sheer) Modifier.background(RecentTiles.plate(look.dark), shape).border(0.7.dp, RecentTiles.rim(look.dark), shape)
    else Modifier.background(look.chip, shape)
    Row(Modifier.fillMaxWidth().splitWidth(LocalSplitMove.current).padding(start = PAGE_MARGIN.dp, end = PAGE_MARGIN.dp, top = 14.dp).testTag(TAG_PREVIEW_CARD).pressable(Press.BUTTON, { m.open(Route.Preview) }).then(face)
        .heightIn(min = 72.dp).padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (covers.isEmpty()) Box(Modifier.size(48.dp).background(look.accent.copy(alpha = if (look.dark) 0.22f else 0.14f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
            Icon(BIcon.WAVE, look.accent, Modifier.size(24.dp))
        } else Box(Modifier.size((48 + STEP * (covers.size - 1)).dp, 48.dp)) {
            // (the next one in front)
            for (i in covers.indices.reversed()) {
                val s = 48 - 6 * i
                Art(covers[i], Modifier.offset((STEP * i + 6 * i).dp, (3 * i).dp).size(s.dp).shadow(if (i < covers.lastIndex) 3.dp else 0.dp, RoundedCornerShape(11.dp)), RoundedCornerShape(11.dp), px = 160)
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            BasicText(stringResource(R.string.preview_title), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(stringResource(R.string.preview_line), Modifier.padding(top = 3.dp), style = TextStyle(fontSize = 13.sp, color = look.text2), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(BIcon.CHEVRON, look.text3, Modifier.size(18.dp), size = 15f)
    }
}

/** How far each cover looks out behind the one before it, dp. */
private const val STEP = 14
