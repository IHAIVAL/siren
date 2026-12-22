package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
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

private val Ground = Brush.verticalGradient(listOf(Color(0xFF1B2230), Color(0xFF0D1017)))
private val Card = Color(0x14FFFFFF)
private val Line = Color(0x1FFFFFFF)
private val White = Color(0xFFF3F5F9)
private val Soft = Color(0xFFA9B2C3)
private val Good = Color(0xFF7FD6A4)
private val Bad = Color(0xFFFF9D8F)
private val Accent = Color(0xFFDDE6FF)

/**
 * The three questions, and the button that copies the answers. Two columns where they fit, so that nothing needs
 * scrolling on a small handheld screen (ROG Ally: 1280×720 dp, by touch).
 */
@Composable
fun ProbeScreen(p: Probe) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Ground)) {
        val two = maxWidth >= 840.dp
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Top(p)
            Box(Modifier.weight(1f)) {
                val body = Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 20.dp)
                if (two) Row(body, Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(14.dp)) { WindowCard(p); SoundCard(p) }
                    Column(Modifier.weight(1f)) { SpotifyCard(p) }
                } else Column(body, Arrangement.spacedBy(14.dp)) { WindowCard(p); SoundCard(p); SpotifyCard(p) }
                VerticalScrollbar(
                    rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).offset(x = 16.dp).fillMaxHeight(),
                    style = defaultScrollbarStyle().copy(thickness = 12.dp, unhoverColor = Color(0x40FFFFFF), hoverColor = Color(0x80FFFFFF)),
                )
            }
        }
    }
}

@Composable
private fun Top(p: Probe) {
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(2500); copied = false } }
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Label("Siren PC 시험", White, 21, FontWeight.Bold)
            Label("차례로 해 보고 결과를 복사해 주세요. 계정과 곡 이름은 들어가지 않습니다.", Soft, 13)
        }
        Button(if (copied) "복사됨" else "결과 복사", {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(Report.text(p)), null)
            copied = true
        }, main = p.soundHeard != null)
    }
}

@Composable
private fun WindowCard(p: Probe) = StepCard("1", "창과 엔진", "할 것 없음", if (p.core != null && p.fps != null && p.spotify.engine != null) true else if (p.coreError != null) false else null) {
    Facts(
        "PC" to p.system,
        "Siren 코어" to (p.core ?: p.coreError ?: "…"),
        "화면" to listOfNotNull(p.renderer.ifEmpty { null }, p.fps?.let { "$it fps" }, "배율 ${"%.0f".format(p.scale * 100)}%").joinToString(" · "),
        "WebView2" to (p.spotify.engine ?: if (p.spotify.errors.isEmpty()) "…" else "이 PC에 없음"),
    )
}

@Composable
private fun SoundCard(p: Probe) = StepCard("2", "Siren 소리", "스피커나 이어폰 음량을 확인하고 눌러 주세요", p.soundHeard?.let { it == Heard.WELL }) {
    val s = p.sound
    Actions {
        if (s.playing) Button("멈추기", s::stop) else Button("소리 듣기", s::play, main = p.soundHeard == null)
    }
    s.stats?.let {
        Facts("출력" to it.device, "첫 소리" to (it.firstSoundMs?.let { ms -> "%.0f ms".format(ms) } ?: "…"), "끊김" to "${it.gaps}번")
    }
    s.error?.let { Label("소리를 못 냈습니다: $it", Bad) }
    if (s.stats != null) {
        Question("어떻게 들리나요?", p.soundHeard) { p.soundHeard = it }
        Label("이어폰이 있으면 소리가 나는 동안 꽂았다 빼 보세요. 안 해도 됩니다.", Soft, 13)
    }
}

@Composable
private fun SpotifyCard(p: Probe) = StepCard("3", "숨은 창에서 Spotify", "Premium 계정이 필요합니다", p.spotifyHeard?.let { it == Heard.WELL }) {
    val s = p.spotify
    when (s.step) {
        SpotifyCheck.Step.OFF, SpotifyCheck.Step.STARTING ->
            Label(if (s.errors.isEmpty()) "브라우저 엔진을 켜는 중입니다." else "브라우저 엔진을 켜지 못했습니다. 결과를 복사해 주세요.", Soft)
        SpotifyCheck.Step.SIGNED_OUT, SpotifyCheck.Step.SIGNING_IN -> SignIn(s)
        SpotifyCheck.Step.CONNECTING -> Label("Spotify에 연결하는 중입니다.", Soft)
        else -> {
            Label("좋아요한 곡 하나를 이 PC에서 틉니다. 다른 기기에서 듣던 곡은 멈춥니다.", Soft)
            Actions {
                if (s.step == SpotifyCheck.Step.PLAYING) Button("멈추기", s::pause)
                else Button(if (s.step == SpotifyCheck.Step.ASKED) "트는 중" else "한 곡 틀기", s::play, main = p.spotifyHeard == null, on = s.step != SpotifyCheck.Step.ASKED)
            }
        }
    }
    if (s.startMs != null) {
        Facts("곡" to s.song, "시작" to "${s.startMs} ms", "위치" to "${s.positionMs / 60000}:${"%02d".format(s.positionMs / 1000 % 60)}")
        Question("어떻게 들리나요?", p.spotifyHeard) { p.spotifyHeard = it }
        Label("10초쯤 듣고 골라 주세요. 이 창을 최소화해도 계속 나오는지도 봐 주세요.", Soft, 13)
    }
    s.lastError?.let { Label(plain(it), Bad) }
}

@Composable
private fun SignIn(s: SpotifyCheck) {
    var id by remember { mutableStateOf("") }
    val waiting = s.step == SpotifyCheck.Step.SIGNING_IN
    Label("Client ID를 붙여 넣고 로그인하세요. 휴대폰 Siren에 넣은 것과 같은 값이고, 아래 Spotify 개발자 페이지에서도 볼 수 있습니다. 비밀번호는 Spotify 창에만 넣습니다.", Soft)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color(0x33000000)).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 13.dp)) {
            if (id.isEmpty()) Label("Client ID (영문과 숫자 32자)", Color(0xFF8A94A7))
            BasicTextField(id, { id = it.trim().take(64) }, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(White, 15.sp), cursorBrush = SolidColor(White))
        }
        Button("붙여넣기", { clipboard()?.let { id = it.trim().take(64) } })
    }
    if (id.isNotEmpty() && !SpotifyCheck.isClientId(id)) Label("32자가 모두 들어갔는지 봐 주세요 (지금 ${id.length}자).", Bad, 13)
    Actions {
        Button(if (waiting) "로그인 창에서 계속" else "Spotify 로그인", { s.signIn(id) }, main = true, on = SpotifyCheck.isClientId(id) && !waiting)
        Button("개발자 페이지 열기", { runCatching { Desktop.getDesktop().browse(URI("https://developer.spotify.com/dashboard")) } })
    }
    if (s.widevine != null && s.widevine != "yes") Label("재생에 필요한 부품을 Windows가 받는 중입니다. 1분쯤 걸릴 수 있습니다.", Soft, 13)
}

private fun clipboard(): String? =
    runCatching { Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String }.getOrNull()

/** The errors a user can do something about, in words; the rest as they are. */
private fun plain(e: String) = when {
    e.startsWith("account_error") -> "이 계정은 Premium이 아니라 재생할 수 없습니다."
    "INVALID_CLIENT" in e || "invalid_client" in e -> "Client ID가 맞지 않습니다."
    "no liked or recent song" in e -> "좋아요한 곡이나 최근에 들은 곡이 없습니다. Spotify에서 한 곡을 듣고 다시 눌러 주세요."
    else -> e
}

// ---------------------------------------------------------------- parts

@Composable
private fun StepCard(number: String, title: String, hint: String, ok: Boolean?, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(18.dp),
        Arrangement.spacedBy(11.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val tint = when (ok) { true -> Good; false -> Bad; null -> Accent }
            Box(Modifier.size(30.dp).clip(CircleShape).background(tint.copy(alpha = 0.18f)), Alignment.Center) {
                Label(when (ok) { true -> "✓"; false -> "!"; null -> number }, tint, 14, FontWeight.Bold)
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Label(title, White, 17, FontWeight.SemiBold)
                Label(hint, Soft, 13)
            }
        }
        content()
    }
}

@Composable
private fun Facts(vararg facts: Pair<String, String>) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp)) {
    for ((name, value) in facts) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Label(name, Soft, 14, modifier = Modifier.weight(0.26f))
        Label(value, White, 14, modifier = Modifier.weight(0.74f))
    }
}

@Composable
private fun Question(text: String, answer: Heard?, pick: (Heard) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Label(text, White, 15, FontWeight.Medium)
    Actions { for (h in Heard.entries) Button(h.label, { pick(h) }, main = answer == h) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun Button(text: String, onClick: () -> Unit, main: Boolean = false, on: Boolean = true) {
    val mouse = remember { MutableInteractionSource() }
    val hover by mouse.collectIsHoveredAsState()
    val ground = when {
        !on -> Color(0x12FFFFFF)
        main -> if (hover) Color.White else Accent
        else -> if (hover) Color(0x38FFFFFF) else Color(0x22FFFFFF)
    }
    Box(
        Modifier.clip(RoundedCornerShape(16.dp)).background(ground).hoverable(mouse, on)
            .clickable(mouse, null, on, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 13.dp),
    ) { Label(text, if (!on) Color(0xFF7C8596) else if (main) Color(0xFF141821) else White, 14, FontWeight.SemiBold) }
}

@Composable
private fun Label(text: String, color: Color, size: Int = 14, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier) =
    BasicText(text, modifier, TextStyle(color, size.sp, weight, lineHeight = (size * 1.45).sp))
