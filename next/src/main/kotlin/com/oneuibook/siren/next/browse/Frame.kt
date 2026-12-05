package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.state.Source

/**
 * A browse page: its list under a header bar (status bar + 60dp). Tab pages put their big title at the left of the
 * header's avatar row (user 12-01 "제목 글자들을 사용자 아이콘 열 좌측에 정렬"), scrolling with the list; pages opened from
 * them show "‹ Title" in the bar (old Page + Header). Scrolled, the bar washes the page under it (old header's wash).
 */
@Composable
fun PageFrame(
    title: String,
    padding: PaddingValues,
    onBack: (() -> Unit)? = null,
    avatar: (@Composable () -> Unit)? = null,
    state: LazyListState = rememberLazyListState(),
    /** The list starts at the very top, behind the bar (the artist page's photo). */
    fullBleed: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    val look = LocalLook.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val dens = LocalDensity.current
    val root = onBack == null
    // big title out of view: the bar's small title shows (tab pages only; sub pages always show it)
    val titleA by remember { derivedStateOf {
        if (!root && !fullBleed) 1f else if (state.firstVisibleItemIndex > 0) 1f
        else if (fullBleed) ((state.firstVisibleItemScrollOffset - with(dens) { 300.dp.toPx() }) / with(dens) { 40.dp.toPx() }).coerceIn(0f, 1f)
        else ((state.firstVisibleItemScrollOffset - with(dens) { 22.dp.toPx() }) / with(dens) { 22.dp.toPx() }).coerceIn(0f, 1f)
    } }
    val washA by remember { derivedStateOf {
        if (state.firstVisibleItemIndex > 0) 1f
        else ((state.firstVisibleItemScrollOffset - if (fullBleed) with(dens) { 280.dp.toPx() } else 0f) / with(dens) { 20.dp.toPx() }).coerceIn(0f, 1f)
    } }
    Box(Modifier.fillMaxSize().background(look.bg)) {
        LazyColumn(Modifier.fillMaxSize(), state = state,
            contentPadding = PaddingValues(top = if (fullBleed) 0.dp else top + if (root) 14.dp else 64.dp, bottom = padding.calculateBottomPadding() + 24.dp)) {
            if (root) item(key = "bigTitle") {
                Box(Modifier.fillMaxWidth().height(46.dp).padding(start = 24.dp, end = 84.dp), contentAlignment = Alignment.CenterStart) {
                    BasicText(title, style = Type.bigTitle.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
        // header bar
        Box(Modifier.fillMaxWidth().height(top + 60.dp).graphicsLayer { alpha = washA }
            .background(Brush.verticalGradient(listOf(look.bg.copy(alpha = 0.95f), look.bg.copy(alpha = 0f)))))
        Row(Modifier.fillMaxWidth().padding(top = top + 14.dp).height(46.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) Box(Modifier.padding(start = 16.dp).size(44.dp).pressable(Press.ICON, onBack).semantics { contentDescription = "back" },
                contentAlignment = Alignment.Center) { Icon(BIcon.BACK, look.text, Modifier.size(24.dp)) }
            Box(Modifier.weight(1f).padding(start = if (onBack != null) 6.dp else 22.dp, end = 12.dp).graphicsLayer { alpha = titleA }) {
                BasicText(title, style = Type.barTitle.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (avatar != null) Box(Modifier.padding(end = 16.dp)) { avatar() }
        }
    }
}

/**
 * The account button: the chosen source's profile picture with that source's small badge at its bottom right (user
 * 12-05), no border (user 12-03). No picture: the profile glyph.
 */
@Composable
fun Avatar(profile: Profile?, source: Source, size: Dp = 46.dp, onClick: () -> Unit) {
    val look = LocalLook.current
    Box(Modifier.size(size).pressable(Press.ICON, onClick).semantics { contentDescription = "account" }) {
        if (profile?.image != null) Art(profile.image, Modifier.fillMaxSize(), CircleShape, px = 160, glyph = BIcon.PROFILE)
        else Box(Modifier.fillMaxSize().background(look.chip, CircleShape), contentAlignment = Alignment.Center) {
            Icon(BIcon.PROFILE, look.text, Modifier.size(size * 0.56f))
        }
        SourceBadge(source, Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp).size(size * 0.38f))
    }
}

/** The small round service mark (Spotify / Apple Music / YouTube Music / this device's music). */
@Composable
fun SourceBadge(source: Source, modifier: Modifier) {
    val (bg, icon) = when (source) {
        Source.SPOTIFY -> Color(0xFF1ED760) to BIcon.SPOTIFY
        Source.APPLE -> Color(0xFFFA2D48) to BIcon.SOURCE_APPLE
        Source.YTM -> Color(0xFFFF0033) to BIcon.PLAY_SMALL
        Source.LOCAL -> Color(0xFF8E8E93) to BIcon.PRISM
    }
    val look = LocalLook.current
    Box(modifier.background(look.bg, CircleShape).padding(1.5.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, if (source == Source.SPOTIFY) Color.Black else Color.White, Modifier.fillMaxSize(0.72f))
    }
}
