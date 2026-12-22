package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.net.URI

/** The pages beside the player. */
internal sealed interface Page {
    data object Albums : Page
    data object Songs : Page
    data object Spotify : Page
    data object Setup : Page
    data class OneAlbum(val key: String) : Page
    /** null: the liked songs. */
    data class Playlist(val row: SpotifyRow?) : Page
}

/**
 * The window until the phone's own screens arrive (the shared ui/ module): layout 1, pages two thirds and the player one
 * third; a narrow window has the player as a bar at its foot.
 */
@Composable
fun PcScreen(app: PcApp) {
    var page by remember { mutableStateOf<Page>(if (app.source == PcApp.Source.SPOTIFY) Page.Spotify else Page.Albums) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Ground)) {
        if (maxWidth >= 840.dp) Row(Modifier.fillMaxSize()) {
            Pages(app, page, { page = it }, Modifier.weight(2f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(Line))
            Player(app, Modifier.weight(1f))
        } else Column(Modifier.fillMaxSize()) {
            Pages(app, page, { page = it }, Modifier.weight(1f))
            Box(Modifier.height(1.dp).fillMaxWidth().background(Line))
            PlayerBar(app)
        }
    }
}

@Composable
private fun Pages(app: PcApp, page: Page, go: (Page) -> Unit, modifier: Modifier) = Column(modifier.padding(horizontal = 20.dp)) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        fun at(p: Page) = page == p || p == Page.Albums && page is Page.OneAlbum || p == Page.Spotify && page is Page.Playlist
        Button("앨범", { go(Page.Albums) }, at(Page.Albums))
        Button("곡", { go(Page.Songs) }, at(Page.Songs))
        Button("Spotify", { go(Page.Spotify) }, at(Page.Spotify))
        Box(Modifier.weight(1f))
        Button("설정", { go(Page.Setup) }, at(Page.Setup))
    }
    when (page) {
        Page.Albums -> Albums(app, go)
        Page.Songs -> if (app.music.songs.isEmpty()) NoMusic(app) else FolderSongs(app, app.music.songs, null)
        Page.Spotify -> SpotifyPage(app, go)
        Page.Setup -> Setup(app)
        is Page.OneAlbum -> {
            val a = app.music.albums.firstOrNull { it.key == page.key }
            if (a == null) NoMusic(app) else FolderSongs(app, a.songs, a) { go(Page.Albums) }
        }
        is Page.Playlist -> PlaylistPage(app, page.row) { go(Page.Spotify) }
    }
}

// ---------------------------------------------------------------- the user's folders

@Composable
private fun NoMusic(app: PcApp) = Column(Modifier.fillMaxSize().padding(bottom = 60.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    val m = app.music
    when {
        m.folders.isEmpty() -> {
            Label("이 PC의 음악 폴더를 골라 주세요.", size = 18, weight = FontWeight.SemiBold)
            Label("하위 폴더까지 찾고, 파일은 바꾸지 않습니다.", Soft)
            Button("폴더 고르기", { app.addFolder() }, main = true)
        }
        m.reading != null -> Label("음악을 찾는 중입니다.", Soft)
        else -> {
            Label("고른 폴더에서 음악 파일을 찾지 못했습니다.", Soft)
            Button("다른 폴더 고르기", { app.addFolder() }, main = true)
        }
    }
}

@Composable
private fun Albums(app: PcApp, go: (Page) -> Unit) {
    val m = app.music
    if (m.albums.isEmpty()) return NoMusic(app)
    val state = rememberLazyGridState()
    LazyVerticalGrid(GridCells.Adaptive(148.dp), Modifier.fillMaxSize().dragScroll(state), state, PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(m.albums, { it.key }) { a -> Tile(app, a.key, a.title, a.artist) { go(Page.OneAlbum(a.key)) } }
    }
}

@Composable
private fun Tile(app: PcApp, art: String, title: String, by: String, onClick: () -> Unit) =
    Column(Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onClick), Arrangement.spacedBy(2.dp)) {
        Cover(app.covers, art, 300, 16.dp, Modifier.fillMaxWidth().aspectRatio(1f))
        Label(title, size = 14, weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.padding(start = 2.dp, top = 6.dp))
        Label(by, Soft, 13, lines = 1, modifier = Modifier.padding(start = 2.dp))
    }

@Composable
private fun Head(app: PcApp, art: String, title: String, by: String, back: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Button("뒤로", back)
        Cover(app.covers, art, 300, 14.dp, Modifier.size(84.dp))
        Column(Modifier.weight(1f)) {
            Label(title, size = 20, weight = FontWeight.Bold, lines = 2)
            Label(by, Soft, 14, lines = 1)
        }
    }

@Composable
private fun FolderSongs(app: PcApp, songs: List<com.oneuibook.siren.next.desktop.ffi.MusicSong>, album: Album?, back: () -> Unit = {}) {
    val state = rememberLazyListState()
    val here = app.player.now.song?.id?.takeIf { app.source == PcApp.Source.FOLDERS }
    LazyColumn(Modifier.fillMaxSize().dragScroll(state), state, PaddingValues(bottom = 20.dp)) {
        if (album != null) item { Head(app, album.key, album.title, album.artist, back) }
        items(songs.size, { songs[it].id }) { i ->
            val s = songs[i]
            SongRow(app, if (album == null) s.albumKey else null, if (album != null && s.track != 0) "${s.track}" else null,
                s.title, if (album == null) "${s.artist} · ${s.album}" else s.artist, s.durationMs, s.id == here) { app.player.play(songs, i) }
        }
    }
}

@Composable
private fun SongRow(app: PcApp, art: String?, number: String?, title: String, by: String, ms: Long, here: Boolean, onClick: () -> Unit) =
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (here) Color(0x1FFFFFFF) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 7.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        if (art != null) Cover(app.covers, art, 96, 10.dp, Modifier.size(44.dp))
        else Box(Modifier.width(30.dp), Alignment.CenterEnd) { Label(number ?: "·", Soft, 14, lines = 1) }
        Column(Modifier.weight(1f)) {
            Label(title, size = 15, weight = if (here) FontWeight.Bold else FontWeight.Medium, lines = 1)
            Label(by, Soft, 13, lines = 1)
        }
        if (ms > 0) Label(clock(ms), Soft, 13)
    }

// ---------------------------------------------------------------- Spotify

/** A list of Spotify's, a page at a time: the next one is asked for when the screen gets near its end. */
private class Paged(private val ask: (Int, (Result<List<SpotifyRow>>, Boolean) -> Unit) -> Unit) {
    var rows by mutableStateOf<List<SpotifyRow>>(emptyList())
        private set
    var failed by mutableStateOf<Throwable?>(null)
        private set
    var more by mutableStateOf(true)
        private set
    private var offset = 0
    private var asking = false

    fun load() {
        if (asking || !more || failed != null) return
        asking = true
        ask(offset) { r, m ->
            r.onSuccess { rows = rows + it; offset += PAGE; more = m }.onFailure { failed = it }
            asking = false
        }
    }

    fun again() { failed = null; load() }

    private companion object { const val PAGE = 50 }
}

@Composable
private fun PagedFoot(l: Paged) {
    val f = l.failed
    when {
        f != null -> Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
            val e = f as? SpotifyPc.ListFailed
            Label(when (e?.status) {
                429 -> "Spotify가 잠시 쉬라고 했습니다." + if (e.waitS > 0) " ${(e.waitS + 59) / 60}분 뒤에 다시 해 주세요." else ""
                403, 404 -> "Spotify가 이 목록을 앱에 보여 주지 않습니다."
                else -> "목록을 불러오지 못했습니다."
            }, Soft)
            if (e?.status !in setOf(403, 404)) Button("다시 불러오기", l::again)
        }
        l.more -> { LaunchedEffect(l.rows.size) { l.load() }; Label("불러오는 중", Soft, modifier = Modifier.padding(16.dp)) }
        l.rows.isEmpty() -> Label("비어 있습니다.", Soft, modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun SpotifyPage(app: PcApp, go: (Page) -> Unit) {
    val s = app.spotify
    when (s.step) {
        SpotifyPc.Step.STARTING -> Label("Spotify를 준비하는 중입니다.", Soft)
        SpotifyPc.Step.NO_ENGINE -> Label("이 PC에서 WebView2를 켜지 못했습니다. Microsoft Edge WebView2를 설치한 뒤 다시 열어 주세요.", Soft)
        SpotifyPc.Step.SIGNED_OUT, SpotifyPc.Step.SIGNING_IN -> SignIn(s)
        SpotifyPc.Step.CONNECTING, SpotifyPc.Step.READY -> {
            val lists = remember(s) { app.playlists() }
            val state = rememberLazyGridState()
            LazyVerticalGrid(GridCells.Adaptive(148.dp), Modifier.fillMaxSize().dragScroll(state), state, PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                item { Tile(app, "", "좋아요 표시한 곡", "Spotify") { go(Page.Playlist(null)) } }
                items(lists.rows) { p -> Tile(app, p.art, p.title, p.by) { go(Page.Playlist(p)) } }
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { PagedFoot(lists) }
            }
        }
    }
}

private fun PcApp.playlists() = Paged { at, done -> spotify.playlists(at, done) }

@Composable
private fun PlaylistPage(app: PcApp, list: SpotifyRow?, back: () -> Unit) {
    val s = app.spotify
    val songs = remember(list) { Paged { at, done -> if (list == null) s.liked(at, done) else s.playlist(list.uri, at, done) } }
    val state = rememberLazyListState()
    val here = s.now?.song?.uri?.takeIf { app.source == PcApp.Source.SPOTIFY }
    LazyColumn(Modifier.fillMaxSize().dragScroll(state), state, PaddingValues(bottom = 20.dp)) {
        item { Head(app, list?.art.orEmpty(), list?.title ?: "좋아요 표시한 곡", list?.by ?: "Spotify", back) }
        items(songs.rows.size) { i ->
            val r = songs.rows[i]
            SongRow(app, r.art, null, r.title, r.by, r.durationMs, r.uri == here) { s.play(songs.rows, i, list?.uri) }
        }
        item { PagedFoot(songs) }
    }
}

@Composable
private fun SignIn(s: SpotifyPc) {
    var id by remember { mutableStateOf(s.clientId.orEmpty()) }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().dragScroll(scroll).verticalScroll(scroll).widthIn(max = 620.dp).padding(bottom = 20.dp), Arrangement.spacedBy(14.dp)) {
        Label("Spotify 로그인", size = 20, weight = FontWeight.Bold)
        Label("Premium 계정이 필요합니다. 휴대폰 Siren에 넣은 것과 같은 Client ID를 넣어 주세요. 한 번 로그인하면 이 PC가 기억합니다.", Soft)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(id, { id = it.trim().take(64) }, Modifier.weight(1f), singleLine = true, textStyle = TextStyle(White, 15.sp), cursorBrush = SolidColor(White)) { field ->
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Card).border(1.dp, Line, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    if (id.isEmpty()) Label("Client ID (32자)", Soft)
                    field()
                }
            }
            // (a handheld without a keyboard)
            Button("붙여넣기", { runCatching { id = (Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as String).trim().take(64) } })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button("로그인", { s.signIn(id) }, main = SpotifyPc.isClientId(id))
            Button("Client ID 보러 가기", { runCatching { Desktop.getDesktop().browse(URI("https://developer.spotify.com/dashboard")) } })
        }
        if (id.isNotEmpty() && !SpotifyPc.isClientId(id)) Label("Client ID는 숫자와 a~f로 된 32자입니다.", Bad, 14)
        s.lastError?.let { Label(says(it), Bad, 14) }
    }
}

/** What went wrong at Spotify, for the user. */
private fun says(error: String): String = when (error.substringBefore(':')) {
    "account_error" -> "Spotify Premium 계정이 아니라고 합니다."
    "token", "authentication_error" -> "Spotify 로그인이 끝났습니다. 다시 로그인해 주세요."
    "offline" -> "Spotify에 연결하지 못했습니다. 인터넷 연결을 확인해 주세요."
    "play" -> "Spotify가 이 곡을 틀지 못했습니다."
    else -> "Spotify 오류: $error"
}

// ---------------------------------------------------------------- settings

@Composable
private fun Setup(app: PcApp) {
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(2500); copied = false } }
    val m = app.music
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().dragScroll(scroll).verticalScroll(scroll).padding(bottom = 20.dp), Arrangement.spacedBy(12.dp)) {
        Label("음악 폴더", size = 18, weight = FontWeight.Bold)
        m.folders.forEach { f ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Label(f, lines = 2, modifier = Modifier.weight(1f))
                Button("빼기", { app.removeFolder(f) })
            }
        }
        Label(when {
            m.reading == null -> "${m.songs.size}곡"
            m.reading > 0 -> "${m.songs.size}곡 · 정보를 읽는 중 (${m.reading}곡 남음)"
            else -> "새 음악을 찾는 중"
        }, Soft)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button("폴더 추가", { app.addFolder() })
            if (m.folders.isNotEmpty()) Button("다시 찾기", app::scan)
        }
        Label("Spotify", size = 18, weight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
        val s = app.spotify
        if (s.step == SpotifyPc.Step.CONNECTING || s.step == SpotifyPc.Step.READY) Row { Button("이 PC에서 로그아웃", s::signOut) }
        else Label("로그인하지 않았습니다.", Soft)
        Label("시험: Spotify 앱의 무손실 표시 읽기", size = 18, weight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
        Label("Spotify 앱에서 무손실 곡을 틀고 창을 화면에 둔 채로 눌러 주세요. 화면의 글자만 읽고 Spotify는 건드리지 않습니다.", Soft)
        app.label?.let { Label(when {
            it.isEmpty() -> "찾는 중입니다. 8초쯤 걸립니다."
            it == "no Spotify window" -> "Spotify 앱의 창을 찾지 못했습니다."
            "found 0" in it -> "표시를 읽지 못했습니다. ($it)"
            else -> "결과: $it"
        }) }
        Row { Button("읽어 보기", app::tryLabel) }
        Label("정보", size = 18, weight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
        Label("Siren PC $VERSION", Soft)
        Label("문제가 있으면 상태를 복사해서 보내 주세요. 곡, 폴더, 계정 이름은 들어가지 않습니다.", Soft)
        Row { Button(if (copied) "복사됨" else "상태 복사", {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(app.report()), null)
            copied = true
        }) }
    }
}

// ---------------------------------------------------------------- the player

private class Shown(val title: String, val by: String, val art: String, val error: String?)

private fun PcApp.shown(): Shown? = if (source == PcApp.Source.SPOTIFY) spotify.now?.let { n ->
    Shown(n.song.title, n.song.by, n.song.art, spotify.lastError?.let(::says))
} else player.now.let { n ->
    n.song?.let { Shown(it.title, it.artist, it.albumKey, n.error?.let { e -> if (e == PcPlayer.NO_OUTPUT) "소리를 낼 장치가 없습니다." else "이 파일을 틀지 못했습니다." }) }
}

@Composable
private fun Player(app: PcApp, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxHeight().padding(24.dp)) {
    val s = app.shown()
    // (the words and buttons under the cover need about 220 dp)
    val side = minOf(maxWidth, (maxHeight - 220.dp).coerceAtLeast(96.dp))
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Cover(app.covers, s?.art.orEmpty(), 720, 20.dp, Modifier.size(side))
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) {
            Label(s?.title ?: "재생 중인 곡이 없습니다", if (s == null) Soft else White, 19, FontWeight.Bold, 1)
            Label(s?.error ?: s?.by.orEmpty(), if (s?.error != null) Bad else Soft, 15, lines = 1)
        }
        SeekBar(app, s != null)
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) { Buttons(app, 56) }
    }
}

@Composable
private fun PlayerBar(app: PcApp) = Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(6.dp)) {
    val s = app.shown()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(app.covers, s?.art.orEmpty(), 96, 10.dp, Modifier.size(48.dp))
        Column(Modifier.weight(1f)) {
            Label(s?.title ?: "재생 중인 곡이 없습니다", if (s == null) Soft else White, 15, FontWeight.SemiBold, 1)
            Label(s?.error ?: s?.by.orEmpty(), if (s?.error != null) Bad else Soft, 13, lines = 1)
        }
        Buttons(app, 44)
    }
    SeekBar(app, s != null)
}

@Composable
private fun Buttons(app: PcApp, size: Int) {
    MarkButton(Mark.PREVIOUS, size.dp, app::previous)
    MarkButton(if (app.playing) Mark.PAUSE else Mark.PLAY, (size + 8).dp, app::toggle)
    MarkButton(Mark.NEXT, size.dp, app::next)
}

@Composable
private fun SeekBar(app: PcApp, on: Boolean) {
    var at by remember { mutableLongStateOf(0) }
    var all by remember { mutableLongStateOf(0) }
    /** Where the finger is, 0–1. */
    var held by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(app) { while (true) { at = app.positionMs(); all = app.durationMs(); delay(200) } }
    val k = held ?: if (all > 0) (at.toFloat() / all).coerceIn(0f, 1f) else 0f
    fun to(k: Float) { if (all > 0) { at = (k * all).toLong(); app.seek(at) } }
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().height(28.dp)
                .pointerInput(on) { if (on) detectTapGestures { to((it.x / size.width).coerceIn(0f, 1f)) } }
                .pointerInput(on) {
                    if (on) detectDragGestures(
                        { held = (it.x / size.width).coerceIn(0f, 1f) }, { held?.let(::to); held = null }, { held = null },
                    ) { c, _ -> held = (c.position.x / size.width).coerceIn(0f, 1f) }
                }
                .drawBehind {
                    val h = 5.dp.toPx()
                    val y = (size.height - h) / 2
                    drawRoundRect(Color(0x33FFFFFF), Offset(0f, y), Size(size.width, h), CornerRadius(h))
                    drawRoundRect(White, Offset(0f, y), Size(size.width * k, h), CornerRadius(h))
                    if (on) drawCircle(White, 7.dp.toPx(), Offset((size.width * k).coerceIn(7.dp.toPx(), size.width - 7.dp.toPx()), size.height / 2))
                },
        )
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Label(clock(if (held != null) (k * all).toLong() else at), Soft, 12)
            Label(clock(all), Soft, 12)
        }
    }
}
