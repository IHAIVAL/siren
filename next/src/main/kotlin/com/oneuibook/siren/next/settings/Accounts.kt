package com.oneuibook.siren.next.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.Profile
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SourceBadge
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFallback

/**
 * Settings > 계정 (2.8.0, user's pick C by card, render /mnt/project-files/account-tab/C_phone_states.jpg): one card per
 * streaming service under "메인 재생". Tapping a card makes that service the main one (home, explore, library and search
 * follow it; this device's music goes with either). The main card has the accent border, the "메인" tag and the filled
 * check; the Spotify card holds the 폴백 모드 switch while Spotify is main. "계정 관리" opens each service's own page.
 */
object Accounts {
    /** The main streaming service: the browse source when it streams, else the last streaming one (the bar's switch). */
    fun main(m: BrowseModel): Source = if (m.source != Source.LOCAL) m.source else m.nav.nextSource(Source.LOCAL)

    /** Makes [s] the main service: the browse source becomes it (and is kept as the last streaming one). */
    fun choose(m: BrowseModel, s: Source) = m.pickSource(s)

    /** What the pages follow, by its name: [main], or every source as one (3.16.0; that has no one service as its main). */
    @Composable
    fun mainName(m: BrowseModel): String =
        if (m.unified) stringResource(R.string.nav_source_all) else if (main(m) == Source.YTM) "YouTube Music" else "Spotify"
}

@Composable
internal fun AccountsPage(m: BrowseModel, a: com.oneuibook.siren.next.browse.BrowseActions) {
    val main = Accounts.main(m)
    val profile by m.profile.collectAsState()
    val ytm by YtmAuth.account.collectAsState()
    val premium = when (profile?.product) { "premium" -> "Premium"; null, "" -> null; else -> "Free" }
    val connected = stringResource(R.string.connected)
    val notConnected = stringResource(R.string.not_connected)
    val spotifySub = if (m.loggedIn()) listOfNotNull(profile?.name?.ifEmpty { null }, premium ?: connected.takeIf { profile?.name.isNullOrEmpty() }).joinToString(" · ") else notConnected
    val ytmSub = ytm?.let { listOfNotNull(it.name.ifEmpty { null }, connected).joinToString(" · ") } ?: notConnected
    BasicText(stringResource(R.string.acc_main), Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 26.dp, bottom = 10.dp),
        style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = LocalLook.current.text2))
    UnifiedCard(m)
    ServiceCard(m, Source.SPOTIFY, main == Source.SPOTIFY && !m.unified, if (m.loggedIn()) profile else null, spotifySub, "account") {
        if (main == Source.SPOTIFY) FallbackRow(m, a, ytm != null)
    }
    ServiceCard(m, Source.YTM, main == Source.YTM && !m.unified, ytm?.let { Profile(it.name, it.photo.ifEmpty { null }) }, ytmSub, "ytm_account") {}
    Caption(stringResource(R.string.acc_note))
    HandoverRows(m)
}

/**
 * 폴백 모드 inside the Spotify card: Spotify's songs from YouTube Music when Spotify can't play them. It needs YouTube
 * Music's sign-in (user 12-13): switched on signed out, the sign-in opens and the switch stays off until it is done.
 */
@Composable
private fun FallbackRow(m: BrowseModel, a: com.oneuibook.siren.next.browse.BrowseActions, signedIn: Boolean) {
    val look = LocalLook.current
    var chosen by remember { mutableStateOf(YtmFallback.chosen(m.prefs)) }
    // (a switch turned on that has to wait for the sign-in is drawn anew, off)
    var waits by remember { mutableStateOf(0) }
    val on = chosen && signedIn
    fun turn(to: Boolean) {
        chosen = to
        if (YtmFallback.turn(m.prefs, to)) { waits++; a.signIn(Source.YTM) }
    }
    CardLine()
    Row(Modifier.fillMaxWidth().pressable(Press.ROW, { turn(!on) }).padding(start = 18.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText(stringResource(R.string.fallback_mode), style = TextStyle(fontSize = 16.5.sp, fontWeight = FontWeight.Medium, color = look.text))
            BasicText(stringResource(if (signedIn) R.string.fallback_mode_note else R.string.fallback_needs_ytm), Modifier.padding(top = 2.dp),
                style = TextStyle(fontSize = 13.5.sp, color = look.text2))
        }
        androidx.compose.runtime.key(waits) { OneUiSwitch(on, stringResource(R.string.fallback_mode)) { turn(it) } }
    }
}

@Composable
private fun CardLine() {
    val look = LocalLook.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(0.6.dp).background(if (look.dark) Color(0x1FFFFFFF) else Color(0x14000000)))
}

/** Every source as one, the account popup's 통합: no service is the main one then. */
@Composable
private fun UnifiedCard(m: BrowseModel) = MainCard(m.unified, stringResource(R.string.nav_source_all), stringResource(R.string.acc_unified), { m.pickMode(BrowseMode.UNIFIED) }, {
    Box(Modifier.size(FACE).background(LocalLook.current.chip, CircleShape), contentAlignment = Alignment.Center) {
        Icon(BIcon.UNIFIED, LocalLook.current.text, Modifier.size(FACE * 0.56f))
    }
}) {}

/** One service: picture with its badge, name (+ "메인"), who is signed in, the check; [extra] rows; "계정 관리". */
@Composable
private fun ServiceCard(m: BrowseModel, s: Source, main: Boolean, profile: Profile?, sub: String, page: String, extra: @Composable () -> Unit) =
    MainCard(main, if (s == Source.SPOTIFY) "Spotify" else "YouTube Music", sub, { Accounts.choose(m, s) }, {
        Box(Modifier.size(FACE)) {
            if (profile?.image != null) Art(profile.image, Modifier.size(FACE), CircleShape, px = 160, glyph = BIcon.PROFILE)
            else Box(Modifier.size(FACE).background(LocalLook.current.chip, CircleShape), contentAlignment = Alignment.Center) {
                Icon(BIcon.PROFILE, LocalLook.current.text, Modifier.size(FACE * 0.56f))
            }
            SourceBadge(s, Modifier.align(Alignment.BottomEnd).size(FACE * 0.38f))
        }
    }) {
        val look = LocalLook.current
        extra()
        CardLine()
        Row(Modifier.fillMaxWidth().pressable(Press.ROW, { m.open(Route.Settings(page)) }).padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BasicText(stringResource(R.string.acc_manage), Modifier.weight(1f), style = TextStyle(fontSize = 16.sp, color = look.text2))
            Icon(BIcon.CHEVRON, look.text2, Modifier.size(16.dp), size = 15f)
        }
    }

private val FACE = 46.dp

/** A card of "메인 재생": [face], [name] with the tag of the [main] one, [sub], the check; a tap picks it; [below] its own rows. */
@Composable
private fun MainCard(main: Boolean, name: String, sub: String, pick: () -> Unit, face: @Composable () -> Unit, below: @Composable () -> Unit) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(26.dp)
    val edge = if (main) look.accent else if (look.dark) Color(0x18FFFFFF) else Color(0x0E000000)
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 12.dp).background(look.block, shape)
        .border(if (main) 1.6.dp else 0.6.dp, edge, shape)) {
        Row(Modifier.fillMaxWidth().pressable(Press.ROW, pick)
            .semantics { role = Role.RadioButton; selected = main; contentDescription = name }
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            face()
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(name, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = look.text), maxLines = 1)
                    if (main) BasicText(stringResource(R.string.acc_main_tag), Modifier.padding(start = 8.dp)
                        .background(look.accent.copy(alpha = if (look.dark) 0.22f else 0.12f), RoundedCornerShape(7.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
                        style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
                }
                BasicText(sub, Modifier.padding(top = 3.dp), style = TextStyle(fontSize = 14.sp, color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (main) Box(Modifier.size(26.dp).background(look.accent, CircleShape), contentAlignment = Alignment.Center) {
                Icon(BIcon.CHECK, Color.White, Modifier.size(16.dp), size = 15f)
            } else Box(Modifier.size(26.dp).border(1.6.dp, look.text2.copy(alpha = 0.7f), CircleShape))
        }
        below()
    }
}
