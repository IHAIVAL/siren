package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.AppleMotion
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.browse.Press.pressable

internal const val TAG_ALBUM_HERO = "album_hero"
internal const val TAG_ALBUM_COVER = "album_cover"
internal const val TAG_ALBUM_PLAY = "album_play"
internal const val TAG_ALBUM_SHUFFLE = "album_shuffle"
internal const val TAG_ALBUM_ADD = "album_add"
internal const val TAG_ALBUM_ROW = "album_row"

/**
 * The album page's look (b83, user 12-12 "앨범창 디자인" with Apple Music's album page on a phone and on a 폴드 울트라):
 * the page in the cover's own colour, the text and buttons in whatever reads on it ([ArtistLook], the artist page's
 * rules). A narrow page has the cover across its top edge to edge (the moving cover over it), the round back, share and
 * ⋮ over it, the title, artist and year line centred under it; a wide one (from [ARTIST_WIDE_MIN], the artist page's
 * rule) has the cover on the left and the title, artist, year line, notes and buttons on its right. Both: shuffle · a
 * short wide play · ＋, the editor's notes, a thin line, then the songs with thin lines between them (the artist only
 * where it is not the album's, a wide page's in a column of its own with the length).
 */
object AlbumHead {
    /** The cover's main colour (its first corner colour, as the page wash reads them), kept per picture; null until read. */
    @Composable
    fun coverColour(url: String?): Int? {
        val kept = com.oneuibook.siren.next.keep.ColourKeep.of(LocalContext.current)
        var col by remember(url) { mutableStateOf(url?.let { kept.get(it)?.firstOrNull() }) }
        DisposableEffect(url) {
            var live = true
            if (url != null) Images.load(url, 160) { b ->
                if (live && b != null) {
                    val c = com.oneuibook.siren.next.art.CoverPalette.corners(b.asAndroidBitmap()).take(3)
                    if (c.isNotEmpty()) { col = c[0]; kept.put(url, c.toIntArray()) }
                }
            }
            onDispose { live = false }
        }
        return col
    }

    /** The second text on the cover's colour: the main text, fainter (Siren's fixed greys read badly on a colour). */
    fun soft(look: Look): Color = look.text.copy(alpha = 0.62f)

    /** "얼터너티브 · 2022": the album's first genre and its year, what of them is known. */
    fun meta(genre: String?, releaseDate: String): String =
        listOfNotNull(genre?.takeIf { it.isNotBlank() }, releaseDate.take(4).takeIf { it.length == 4 && it.all { c -> c.isDigit() } }).joinToString(" · ")

    @Composable
    fun Narrow(cover: String?, clip: Clip?, title: String, artist: String, meta: String, notes: AppleMotion.Notes?,
               onNotes: () -> Unit, onArtist: (() -> Unit)?, onPlay: () -> Unit, onShuffle: () -> Unit, onAdd: (() -> Unit)?) {
        val look = LocalLook.current
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).testTag(TAG_ALBUM_HERO)) {
                Art(cover, Modifier.matchParentSize().testTag(TAG_ALBUM_COVER), RectangleShape, px = 1000)
                clip?.let { AlbumMotion.Layer(it, Modifier.matchParentSize()) }
                // (the cover's lowest quarter into the page's colour, no line between them)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to look.bg.copy(alpha = 0f), 0.75f to look.bg.copy(alpha = 0f), 1f to look.bg)))
            }
            Names(title, artist, meta, onArtist, TextAlign.Center, Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp))
            Buttons(onPlay, onShuffle, onAdd, Modifier.padding(top = 16.dp, bottom = 10.dp), Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), centred = true)
            notes?.let { AlbumNotesView.Lines(it, onNotes) }
            Line(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 6.dp))
        }
    }

    @Composable
    fun Wide(cover: String?, clip: Clip?, title: String, artist: String, meta: String, notes: AppleMotion.Notes?, pageW: Dp,
             onNotes: () -> Unit, onArtist: (() -> Unit)?, onPlay: () -> Unit, onShuffle: () -> Unit, onAdd: (() -> Unit)?) {
        val side = min(pageW * 0.4f, 380.dp)
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(side).shadow(12.dp, shape).clip(shape).testTag(TAG_ALBUM_HERO)) {
                    Art(cover, Modifier.matchParentSize().testTag(TAG_ALBUM_COVER), shape, px = 1000)
                    clip?.let { AlbumMotion.Layer(it, Modifier.matchParentSize()) }
                }
                Column(Modifier.weight(1f).padding(start = 32.dp)) {
                    Names(title, artist, meta, onArtist, TextAlign.Start, Modifier)
                    notes?.let { Box(Modifier.padding(top = 14.dp).offset(x = (-20).dp)) { AlbumNotesView.Lines(it, onNotes) } }
                    Buttons(onPlay, onShuffle, onAdd, Modifier.padding(top = 18.dp), Arrangement.spacedBy(18.dp, Alignment.Start), centred = false)
                }
            }
            Line(Modifier.padding(start = 32.dp, end = 32.dp, top = 26.dp, bottom = 6.dp))
        }
    }

    @Composable
    private fun Names(title: String, artist: String, meta: String, onArtist: (() -> Unit)?, align: TextAlign, modifier: Modifier) {
        val look = LocalLook.current
        Column(modifier.fillMaxWidth()) {
            BasicText(title, Modifier.fillMaxWidth(), style = TextStyle(fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, color = look.text, textAlign = align),
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (artist.isNotEmpty()) BasicText(artist, Modifier.fillMaxWidth().padding(top = 2.dp).then(if (onArtist != null) Modifier.pressable(Press.ROW, onArtist) else Modifier),
                style = TextStyle(fontSize = 21.sp, lineHeight = 26.sp, color = look.text, textAlign = align), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) BasicText(meta, Modifier.fillMaxWidth().padding(top = 4.dp),
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = soft(look), textAlign = align), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    /** Shuffle · play · ＋ (the ＋ puts the songs in a shared playlist, the page's old ⋯), squircles like the artist page's. */
    @Composable
    private fun Buttons(onPlay: () -> Unit, onShuffle: () -> Unit, onAdd: (() -> Unit)?, modifier: Modifier, arrangement: Arrangement.Horizontal, centred: Boolean) {
        val look = LocalLook.current
        val round = look.text.copy(alpha = 0.14f)
        Row(modifier.fillMaxWidth(), horizontalArrangement = arrangement, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).testTag(TAG_ALBUM_SHUFFLE).pressable(Press.ICON, onShuffle, stringResource(R.string.shuffle)).background(round, SquircleShape),
                contentAlignment = Alignment.Center) { Icon(BIcon.SHUFFLE, look.text, Modifier.size(22.dp)) }
            val on = if (ArtistLook.contrast(0xFFFFFFFF.toInt(), look.accent.toArgbInt()) >= ArtistLook.contrast(0xFF000000.toInt(), look.accent.toArgbInt())) Color.White else Color.Black
            Row(Modifier.width(176.dp).height(52.dp).testTag(TAG_ALBUM_PLAY).pressable(Press.BUTTON, onPlay).background(look.accent, SquircleShape),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(BIcon.PLAY_SMALL, on, Modifier.size(20.dp), size = 17f)
                BasicText(stringResource(R.string.play), Modifier.padding(start = 6.dp), style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = on))
            }
            if (onAdd != null) Box(Modifier.size(52.dp).testTag(TAG_ALBUM_ADD).pressable(Press.ICON, onAdd, stringResource(R.string.upl_add_all)).background(round, SquircleShape),
                contentAlignment = Alignment.Center) { Icon(BIcon.PLUS, look.text, Modifier.size(22.dp)) }
            // (no ＋ here: its place kept, so play stays in the middle of a centred row)
            else if (centred) Spacer(Modifier.size(52.dp))
        }
    }

    @Composable
    fun Line(modifier: Modifier) {
        val look = LocalLook.current
        Box(modifier.fillMaxWidth().height(0.7.dp).background(look.text.copy(alpha = 0.16f)))
    }

    /**
     * A song of the album: its number, its name (the artists under it only where they are not the album's own; on a
     * wide page in a column of their own, then the length), the ✓, ⋮; a thin line under it from the name on.
     */
    @Composable
    fun Song(t: BrowseItem, n: Int, liked: Boolean, albumArtist: String, wide: Boolean, onClick: () -> Unit) {
        val look = LocalLook.current
        val menu = LocalItemMenu.current
        val more = if (menu != null && t.isTrack) ({ menu(t) }) else null
        val own = t.subtitle.isEmpty() || AppleMotion.norm(t.subtitle) == AppleMotion.norm(albumArtist)
        Column(Modifier.fillMaxWidth().testTag(TAG_ALBUM_ROW)) {
            Row(Modifier.fillMaxWidth().pressable(Press.ROW, onClick, onLong = more).padding(start = if (wide) 28.dp else 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                // (12-12 item 2: the player's song's number becomes the playing bars, its title in the accent)
                val now = LocalNowPlaying.current
                val active = now?.matches(t) == true
                Box(Modifier.width(34.dp), contentAlignment = Alignment.CenterStart) {
                    if (active) PlayingBars(now!!.playing, look.accent, Modifier.size(18.dp, 22.dp))
                    else BasicText("$n", style = TextStyle(fontSize = 16.sp, color = soft(look)))
                }
                Column(Modifier.weight(if (wide) 0.55f else 1f).padding(end = 8.dp)) {
                    BasicText(t.title, style = TextStyle(fontSize = 17.sp, color = if (active) look.accent else look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!wide && !own) BasicText(t.subtitle, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 14.sp, color = soft(look)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (wide) {
                    BasicText(if (own) "" else t.subtitle, Modifier.weight(0.45f).padding(end = 12.dp), style = TextStyle(fontSize = 16.sp, color = soft(look)),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (t.durationMs > 0) BasicText(length(t.durationMs), Modifier.padding(end = 8.dp), style = TextStyle(fontSize = 14.sp, color = soft(look)))
                }
                if (liked) Icon(BIcon.CHECK, look.accent, Modifier.size(24.dp), size = 16f)
                if (more != null) Icon(BIcon.MORE_V, soft(look), Modifier.size(40.dp).pressable(Press.ICON, more), size = 18f)
                else Spacer(Modifier.width(14.dp))
            }
            Line(Modifier.padding(start = if (wide) 62.dp else 50.dp, end = if (wide) 28.dp else 16.dp))
        }
    }

    fun length(ms: Long): String { val s = ms / 1000; return "${s / 60}:" + (s % 60).toString().padStart(2, '0') }

    private fun Color.toArgbInt(): Int = ((alpha * 255 + 0.5f).toInt() shl 24) or ((red * 255 + 0.5f).toInt() shl 16) or
        ((green * 255 + 0.5f).toInt() shl 8) or (blue * 255 + 0.5f).toInt()
}
