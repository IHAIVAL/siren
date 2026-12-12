package com.oneuibook.siren.next.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalWin
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.PageFrame
import com.oneuibook.siren.next.browse.SourceBadge
import com.oneuibook.siren.next.browse.SourceToggle
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.Win
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.BottomBar
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.Frames
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Design exploration only (user 12-12 "그건 이미지 탐색좀"): four ways to lay out Settings > 계정 now that YouTube Music is a
 * main source — the main playback picker, the two accounts, and the fallback mode that exists only while Spotify is
 * main. Drawn with the app's own page frame, groups, rows, switch, source toggle and bottom bar; nothing here is wired.
 * Pictures in build/outputs/ui-screens/account_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccountTabMockTest {
    @Before fun pace() = Frames.pace()

    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-420dpi")
    @Test fun phone() = shots("phone", 411f, 891f)

    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-night-420dpi")
    @Test fun foldUltraInner() = shots("fold_ultra_inner", 707f, 823f)

    private fun shots(device: String, w: Float, h: Float) {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        Images.fetch = ::face
        Images.dir = null
        app.browse.select(Tab.SETTINGS)
        app.browse.app.setTheme("dark")
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        var shown by mutableStateOf("a" to St(Source.SPOTIFY, true))
        act.setContent { Screen(app, w, h, shown.first, shown.second) }
        val states = listOf("spotify" to St(Source.SPOTIFY, true), "ytm" to St(Source.YTM, false), "spotify_off" to St(Source.SPOTIFY, false))
        // (the profile pictures load off the main thread: one round first so every shot has them)
        shown = "c" to states[0].second
        Frames.run(600); Frames.work(20)
        for (opt in listOf("a", "b", "c", "d")) for ((name, st) in states) {
            shown = opt to st
            Frames.run(900)
            Frames.work(8)
            val d = act.resources.displayMetrics.density
            val bmp = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
            act.window.decorView.draw(Canvas(bmp))
            File(File("build/outputs/ui-screens").apply { mkdirs() }, "account_${device}_${opt}_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    companion object {
        /** A plain profile picture: a soft ground, a head and shoulders. */
        fun face(url: String): ByteArray {
            val b = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val warm = url.contains("sp")
            c.drawColor(if (warm) 0xFF3B4A6B.toInt() else 0xFF6B4A5E.toInt())
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (warm) 0xFFB9C6E6.toInt() else 0xFFE6C3D4.toInt() }
            c.drawCircle(80f, 64f, 30f, p)
            c.drawOval(22f, 104f, 138f, 220f, p)
            return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
    }
}

/** What the page shows: which service is main, and whether the fallback is on. */
private data class St(val main: Source, val fallback: Boolean)

private const val NAME = "맨하탄"
private const val SP_IMG = "https://mock/sp_face"
private const val YT_IMG = "https://mock/yt_face"
private const val NOTE_MAIN = "홈, 탐색, 보관함, 검색이 메인 재생으로 고른 서비스 기준으로 바뀝니다. 내 기기 음악은 어느 쪽에서든 함께 쓸 수 있어요."
private const val NOTE_FALLBACK = "무료 계정이거나 할당량이 떨어져 Spotify로 재생할 수 없으면, 같은 곡을 YouTube Music에서 찾아 재생합니다."

/** The pages pane as the shell builds it: the page under the bottom bar, the bar frosting the page. */
@Composable
private fun Screen(app: SirenApp, w: Float, h: Float, opt: String, st: St) {
    val m = app.browse
    val ctx = LocalContext.current
    val accentKey by m.app.accentKey.collectAsState()
    val look = Look(true, m.app.accent(ctx, true, accentKey, m.coverAccent))
    val backdrop = rememberHazeState()
    val tablet = Classic.tabletDock(w, h)
    val foot = 24f
    val places by m.nav.places.collectAsState()
    val barH = Dock.chrome(Dock.geometry(w, h, foot, tablet, places.size + 1, 0f, 0f, w), h)
    Box(Modifier.fillMaxSize().background(look.bg)) {
        CompositionLocalProvider(LocalLook provides look, LocalWin provides Win(w, h)) {
            Box(Modifier.fillMaxSize().hazeSource(backdrop).background(look.bg).padding(top = 30.dp)) {
                PageFrame("계정", PaddingValues(bottom = barH.dp), onBack = {}) {
                    item(key = "$opt$st") {
                        Column(Modifier.fillMaxWidth()) {
                            when (opt) {
                                "a" -> OptionA(st)
                                "b" -> OptionB(st)
                                "c" -> OptionC(st)
                                else -> OptionD(st)
                            }
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
        BottomBar(app, m, w, h, false, foot, tablet, {}, Modifier.fillMaxSize())
    }
}

// ---- shared pieces --------------------------------------------------------------------------------------------------

private fun label(s: Source) = if (s == Source.SPOTIFY) "Spotify" else "YouTube Music"
private fun image(s: Source) = if (s == Source.SPOTIFY) SP_IMG else YT_IMG
private fun plan(s: Source) = if (s == Source.SPOTIFY) "Premium" else "연결됨"

/** The profile picture with the service's badge (the account popup's card). */
@Composable
private fun Face(s: Source, size: Dp) {
    Box(Modifier.size(size)) {
        Art(image(s), Modifier.fillMaxSize(), CircleShape, px = 160, glyph = BIcon.PROFILE)
        SourceBadge(s, Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp).size(size * 0.38f))
    }
}

/** The check of a chosen row (Settings' Option). */
@Composable
private fun Check(on: Boolean) {
    val look = LocalLook.current
    Box(Modifier.size(22.dp)) { if (on) Icon(BIcon.CHECK, look.accent, Modifier.size(22.dp), size = 18f) }
}

@Composable
private fun Radio(on: Boolean) {
    val look = LocalLook.current
    Box(Modifier.size(26.dp).then(if (on) Modifier.background(look.accent, CircleShape) else Modifier.border(1.8.dp, look.text3, CircleShape)),
        contentAlignment = Alignment.Center) { if (on) Icon(BIcon.CHECK, Color.White, Modifier.size(26.dp), size = 15f) }
}

@Composable
private fun Tag(text: String, on: Boolean = true) {
    val look = LocalLook.current
    BasicText(text, Modifier.background(if (on) look.accent.copy(alpha = 0.18f) else look.chip, SquircleShape).padding(horizontal = 9.dp, vertical = 4.dp),
        style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (on) look.accent else look.text2))
}

/** A group row led by the service's own mark instead of a settings icon. */
@Composable
private fun SourceRow(s: Source, value: String? = null, trailing: (@Composable () -> Unit)? = null) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 18.dp, top = 6.dp, bottom = 6.dp).defaultMinSize(minHeight = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        SourceBadge(s, Modifier.padding(end = 12.dp).size(34.dp))
        Column(Modifier.weight(1f)) {
            BasicText(label(s), style = TextStyle(fontSize = 16.5.sp, fontWeight = FontWeight.Medium, color = look.text))
            if (value != null) BasicText(value, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 14.sp, color = look.text2))
        }
        trailing?.invoke()
    }
}

/** The fallback switch with its caption, shown only while Spotify is main. */
@Composable
private fun FallbackGroup(st: St) {
    if (st.main != Source.SPOTIFY) return
    Group("Spotify를 재생할 수 없을 때") { Toggle(BIcon.REPEAT, "폴백 모드", st.fallback) {} }
    Caption(NOTE_FALLBACK)
}

@Composable
private fun AccountRows() {
    Group("계정") {
        GroupRow("Spotify", BIcon.PROFILE, "$NAME · Premium", {})
        GroupRow("YouTube Music", BIcon.PROFILE, NAME, {})
    }
}

// ---- A: the settings list as it is ----------------------------------------------------------------------------------

@Composable
private fun OptionA(st: St) {
    Group("메인 재생") {
        SourceRow(Source.SPOTIFY) { Check(st.main == Source.SPOTIFY) }
        SourceRow(Source.YTM) { Check(st.main == Source.YTM) }
    }
    Caption(NOTE_MAIN)
    AccountRows()
    FallbackGroup(st)
}

// ---- B: the account popup's toggle and cards ------------------------------------------------------------------------

@Composable
private fun OptionB(st: St) {
    val look = LocalLook.current
    Group("메인 재생") {
        Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.width(260.dp)) { SourceToggle(listOf(Source.SPOTIFY, Source.YTM), if (st.main == Source.SPOTIFY) 0 else 1) {} }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (s in listOf(Source.SPOTIFY, Source.YTM)) {
            val main = s == st.main
            val shape = RoundedCornerShape(26.dp)
            Box(Modifier.weight(1f).height(150.dp).background(look.card, shape)
                .border(if (main) 1.6.dp else 0.6.dp, if (main) look.accent else Color(0x18FFFFFF), shape)) {
                if (main) Box(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp)) { Tag("메인") }
                Column(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Face(s, 58.dp)
                    BasicText(NAME, Modifier.padding(top = 10.dp), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = look.text, textAlign = TextAlign.Center))
                    BasicText(if (s == Source.SPOTIFY) "Spotify · Premium" else "YouTube Music", Modifier.padding(top = 2.dp),
                        style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    FallbackGroup(st)
    if (st.main != Source.SPOTIFY) Spacer(Modifier.height(8.dp))
    Caption(NOTE_MAIN)
}

// ---- C: the account card is the choice ------------------------------------------------------------------------------

@Composable
private fun OptionC(st: St) {
    val look = LocalLook.current
    BasicText("메인 재생", Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 26.dp, bottom = 10.dp),
        style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = look.text2))
    for ((i, s) in listOf(Source.SPOTIFY, Source.YTM).withIndex()) {
        val main = s == st.main
        val shape = RoundedCornerShape(26.dp)
        if (i > 0) Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).background(look.card, shape)
            .border(if (main) 1.6.dp else 0.6.dp, if (main) look.accent else Color(0x18FFFFFF), shape).padding(vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Face(s, 52.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(label(s), style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = look.text))
                        if (main) Box(Modifier.padding(start = 8.dp)) { Tag("메인") }
                    }
                    BasicText("$NAME · ${plan(s)}", Modifier.padding(top = 3.dp), style = TextStyle(fontSize = 14.sp, color = look.text2))
                }
                Radio(main)
            }
            if (main && s == Source.SPOTIFY) {
                Hairline()
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 18.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText("폴백 모드", style = TextStyle(fontSize = 16.5.sp, fontWeight = FontWeight.Medium, color = look.text))
                        BasicText("재생할 수 없으면 YouTube Music으로", Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 13.5.sp, color = look.text2))
                    }
                    OneUiSwitch(st.fallback) {}
                }
            }
            Hairline()
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp).height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText("계정 관리", Modifier.weight(1f), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = look.text2))
                Icon(BIcon.CHEVRON, look.text3, Modifier.size(22.dp), size = 16f)
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Caption("카드를 누르면 그 서비스가 메인 재생이 됩니다. $NOTE_MAIN")
}

@Composable
private fun Hairline() {
    val look = LocalLook.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(0.7.dp).background(look.separator))
}

// ---- D: the order songs are tried in, drawn as a path ---------------------------------------------------------------

@Composable
private fun OptionD(st: St) {
    val look = LocalLook.current
    val first = st.main
    val second = if (first == Source.SPOTIFY) Source.YTM else Source.SPOTIFY
    val chained = first == Source.SPOTIFY
    Group("재생 순서") {
        Spacer(Modifier.height(6.dp))
        PathRow(first, "$NAME · ${plan(first)}", 1f) { Tag("메인") }
        if (chained) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 18.dp).height(58.dp), verticalAlignment = Alignment.CenterVertically) {
                ComposeCanvas(Modifier.width(48.dp).height(58.dp)) {
                    val x = size.width / 2f
                    drawLine(if (st.fallback) look.accent else look.text3, Offset(x, 4.dp.toPx()), Offset(x, size.height - 4.dp.toPx()), 2.2.dp.toPx(), StrokeCap.Round,
                        if (st.fallback) null else PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 6.dp.toPx())))
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    BasicText("폴백 모드", style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = look.text))
                    BasicText("재생할 수 없으면 아래로 넘어가기", Modifier.padding(top = 1.dp), style = TextStyle(fontSize = 13.sp, color = look.text2))
                }
                OneUiSwitch(st.fallback) {}
            }
        } else {
            Spacer(Modifier.height(8.dp)); Hairline(); Spacer(Modifier.height(8.dp))
        }
        PathRow(second, when { !chained -> "$NAME · 연결만 됨"; st.fallback -> "$NAME · ${plan(second)}"; else -> "$NAME · 쓰지 않음" }, if (chained && st.fallback) 1f else 0.45f) {
            if (chained && st.fallback) Tag("폴백", false)
        }
        Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
            Row(Modifier.background(look.chip, SquircleShape).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(BIcon.REPEAT, look.text, Modifier.size(18.dp))
                BasicText("메인 바꾸기", Modifier.padding(start = 6.dp), style = TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = look.text))
            }
        }
    }
    Caption(if (chained) "$NOTE_FALLBACK 내 기기 음악은 어느 쪽에서든 함께 쓸 수 있어요." else NOTE_MAIN)
    AccountRows()
}

@Composable
private fun PathRow(s: Source, value: String, alpha: Float, trailing: @Composable () -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 18.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.alpha(alpha)) { Face(s, 48.dp) }
        Column(Modifier.weight(1f).padding(start = 14.dp).alpha(alpha)) {
            BasicText(label(s), style = TextStyle(fontSize = 16.5.sp, fontWeight = FontWeight.Medium, color = look.text))
            BasicText(value, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 14.sp, color = look.text2))
        }
        trailing()
    }
}
