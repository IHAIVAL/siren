package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.SourceBadge
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.Route
import kotlin.math.abs

/**
 * A short tour, one card at a time (buttons or a sideways swipe), shown once on the first launch and again from Settings
 * (old Settings.TourPage, user 12-02 "배포 전에 앱 튜토리얼 필요").
 *
 * 2.8.0 (user 12-12 "내기기 음악은 기본 기능이니 첫 창에 소개하고 / 로그인 스텝에서 메인 재생 고르게 한뒤 / 스포티파이면
 * 폴백모드 안내 후 유튜브 로그인 / 유튜브는 그냥 그대로 진행"): the first card is this device's music, then the feature cards,
 * then the sign-in steps: pick the main service ([Accounts]); with Spotify, 폴백 모드 ([YtmFallback]); then YouTube
 * Music's sign-in (either way). The end goes on into the Spotify setup guide when Spotify is main and has no Client ID.
 */
object Tour {
    /** v2 (2.8.0): the sources changed (YouTube Music back, Apple Music's playback gone), so it shows once again. */
    const val PREF_SEEN = "tour_seen_v2"
    /** Tests start the app many times: the tour opens by itself only on a device, or when a test asks. */
    var autoInTests = false

    /**
     * The feature cards (this device's music first). 3.6.0 item 6 (user 12-20 "앱 시작할때 꾸미기 메뉴 상세 설명 추가"):
     * three 꾸미기 cards after 하단바, on where the settings that change the look are (colour and player, covers, bottom
     * bar / lyrics / widget); [PREF_SEEN] stays, those who saw the tour get the 새 기능 page ([News]).
     */
    val ICONS = listOf(BIcon.HOME, BIcon.PLAY, BIcon.LYRICS, BIcon.INFO, BIcon.SIDEBAR, BIcon.LIST,
        BIcon.APPEARANCE, BIcon.ALBUM, BIcon.SETTINGS, BIcon.CHECK)
    val TITLES = listOf(R.string.tour_1_t, R.string.tour_2_t, R.string.tour_3_t, R.string.tour_4_t, R.string.tour_5_t,
        R.string.tour_6_t, R.string.tour_10_t, R.string.tour_11_t, R.string.tour_12_t, R.string.tour_8_t)
    val BODIES = listOf(R.string.tour_1_b, R.string.tour_2_b, R.string.tour_3_b, R.string.tour_4_b, R.string.tour_5_b,
        R.string.tour_6_b, R.string.tour_10_b, R.string.tour_11_b, R.string.tour_12_b, R.string.tour_8_b)

    /** 3.6.0 item 6: where the 꾸미기 cards start ([News] opens the tour there). */
    val DECOR_FIRST = TITLES.indexOf(R.string.tour_10_t)

    /** The sign-in steps after the feature cards. */
    enum class Step { MAIN, FALLBACK, YTM }

    /** The steps after the cards for [main]: 폴백 모드 only with Spotify. */
    fun steps(main: Source): List<Step> = if (main == Source.SPOTIFY) listOf(Step.MAIN, Step.FALLBACK, Step.YTM) else listOf(Step.MAIN, Step.YTM)

    /** First launch only (after an update too, once); never under Robolectric unless asked. */
    fun shouldAutoShow(prefs: SharedPreferences): Boolean {
        if (android.os.Build.FINGERPRINT == "robolectric" && !autoInTests) return false
        return !prefs.getBoolean(PREF_SEEN, false)
    }

    fun markSeen(prefs: SharedPreferences) = prefs.edit().putBoolean(PREF_SEEN, true).apply()

    /** Spotify is main and has no Client ID: the end goes on into its setup guide. */
    fun needsSpotifySetup(m: BrowseModel): Boolean = Accounts.main(m) == Source.SPOTIFY && m.auth?.configured != true

    /** Closes the tour; Spotify main without a Client ID goes on straight into the setup guide (old TourPage.finish). */
    fun finish(m: BrowseModel) {
        val setup = needsSpotifySetup(m)
        markSeen(m.prefs)
        m.back()
        if (setup) m.open(Route.Settings("guide"))
    }

    /**
     * A set of cards in the tour's frame: [signIn] the whole tour (its sign-in steps after the cards, the guide at its end);
     * else [done] when it closes. [action]: one card's button (its index, its label, what it opens).
     */
    class Deck(val icons: List<BIcon>, val titles: List<Int>, val bodies: List<Int>, val signIn: Boolean,
               val done: (BrowseModel) -> Unit = {}, val action: Triple<Int, Int, (BrowseModel) -> Unit>? = null)

    /** The whole tour. */
    val FULL = Deck(ICONS, TITLES, BODIES, signIn = true)

    /** 3.6.0 item 6: the 꾸미기 cards alone ([News]' last card opens them, Route.Settings("decor")). */
    val DECOR = (DECOR_FIRST until DECOR_FIRST + 3).let { r -> Deck(r.map { ICONS[it] }, r.map { TITLES[it] }, r.map { BODIES[it] }, signIn = false) }

    /** A sideways swipe of [dx], [dy] (dp) turns the page: far enough and mostly sideways (old fling: 48dp, 1.5×). */
    fun turn(dx: Float, dy: Float): Int = when {
        abs(dx) < 48f || abs(dx) < abs(dy) * 1.5f -> 0
        dx < 0f -> 1
        else -> -1
    }
}

/**
 * 3.6.0 item 7 (user 12-20 "이번 업데이트에도 신기능 설명 추가"): the 새 기능 page, in the tour's frame: shown once after an
 * update that has new cards ([CURRENT] in [PREF_SEEN]), never on a first install (the tour shows there, and this is
 * marked seen), again from Settings under 앱 둘러보기. Its last card opens the 꾸미기 cards ([Tour.DECOR]).
 */
object News {
    const val PREF_SEEN = "news_seen"
    /** Tests start the app many times: it opens by itself only on a device, or when a test asks. */
    var autoInTests = false

    /** "3.6.0" (or "3.6.0-b160"): "3.6". */
    fun key(version: String): String = version.split('.', '-').take(2).joinToString(".")

    /** The version whose news [DECK] tells, not the app's own (3.8.3): raised with new cards, so old ones don't open again. */
    val CURRENT: String = key("3.7.0")

    /** "3.10" after "3.9"; nothing seen is before all. */
    private fun order(key: String?): Int = key?.split('.')?.map { it.toIntOrNull() ?: 0 }?.let { it[0] * 1000 + (it.getOrNull(1) ?: 0) } ?: -1

    /** After an update, once: the tour seen before and these cards not. Never under Robolectric unless asked. */
    fun shouldAutoShow(prefs: SharedPreferences, current: String = CURRENT): Boolean {
        if (android.os.Build.FINGERPRINT == "robolectric" && !autoInTests) return false
        return prefs.getBoolean(Tour.PREF_SEEN, false) && order(prefs.getString(PREF_SEEN, null)) < order(current)
    }

    fun markSeen(prefs: SharedPreferences, current: String = CURRENT) = prefs.edit().putString(PREF_SEEN, current).apply()

    // (3.7.0 S5: the settings' new groups first; 3.6's cards after it, as an update from before 3.6 has not seen them)
    val DECK = Tour.Deck(
        listOf(BIcon.SLIDERS, BIcon.ALBUM, BIcon.APPEARANCE, BIcon.HOME, BIcon.LYRICS, BIcon.SLIDERS),
        listOf(R.string.news_6_t, R.string.news_1_t, R.string.news_2_t, R.string.news_3_t, R.string.news_4_t, R.string.news_5_t),
        listOf(R.string.news_6_b, R.string.news_1_b, R.string.news_2_b, R.string.news_3_b, R.string.news_4_b, R.string.news_5_b),
        signIn = false, done = { m -> markSeen(m.prefs) },
        action = Triple(5, R.string.news_decor) { m -> m.open(Route.Settings("decor")) })
}

@Composable
internal fun TourPage(m: BrowseModel, a: BrowseActions, deck: Tour.Deck = Tour.FULL) {
    val look = LocalLook.current
    var step by remember { mutableIntStateOf(0) }
    var main by remember { mutableStateOf(Accounts.main(m)) }
    LaunchedEffect(Unit) { if (deck.signIn) Tour.markSeen(m.prefs) else deck.done(m) }
    val cards = deck.titles.size
    val after = if (deck.signIn) Tour.steps(main) else emptyList()
    val n = cards + after.size
    val last = step == n - 1
    val sign = if (step >= cards) after[step - cards] else null
    fun go(i: Int) { step = i.coerceIn(0, n - 1) }
    fun finish() { if (deck.signIn) Tour.finish(m) else m.back() }
    val d = LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 20.dp), contentAlignment = Alignment.TopCenter) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.width(min(440.dp, maxWidth - 36.dp)).background(look.card, shape)
                .border(0.6.dp, if (look.dark) Color(0x18FFFFFF) else Color(0x0E000000), shape)
                .pointerInput(Unit) {
                    var dx = 0f; var dy = 0f
                    detectDragGestures(onDragStart = { dx = 0f; dy = 0f }, onDragEnd = {
                        when (Tour.turn(dx / d, dy / d)) { 1 -> if (step < n - 1) step++; -1 -> if (step > 0) step-- }
                    }) { ch, drag -> ch.consume(); dx += drag.x; dy += drag.y }
                }
                .padding(start = 24.dp, end = 24.dp, top = 30.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val icon = when (sign) { null -> deck.icons[step]; Tour.Step.MAIN -> BIcon.PROFILE; Tour.Step.FALLBACK -> BIcon.INFINITY; Tour.Step.YTM -> BIcon.LINK }
            Box(Modifier.size(64.dp).background(look.accent.copy(alpha = if (look.dark) 0.18f else 0.10f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, look.accent, Modifier.size(32.dp), size = 30f)
            }
            BasicText("${step + 1} / $n", Modifier.padding(top = 16.dp), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = look.text2))
            val title = when (sign) { null -> deck.titles[step]; Tour.Step.MAIN -> R.string.tour_main_t; Tour.Step.FALLBACK -> R.string.tour_fb_t; Tour.Step.YTM -> R.string.tour_ytm_t }
            BasicText(stringResource(title), Modifier.padding(top = 6.dp),
                style = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = look.text, textAlign = TextAlign.Center))
            val bodyStyle = TextStyle(fontSize = 15.sp, color = look.text, lineHeight = 15.sp * 1.4f)
            when (sign) {
                null -> {
                    BasicText(stringResource(deck.bodies[step]), Modifier.fillMaxWidth().padding(top = 16.dp), style = bodyStyle)
                    deck.action?.takeIf { it.first == step }?.let { (_, label, open) ->
                        val text = stringResource(label)
                        Box(Modifier.padding(top = 16.dp).height(44.dp).background(look.accent.copy(alpha = if (look.dark) 0.18f else 0.10f), CircleShape)
                            .pressable(Press.BUTTON, { open(m) }).semantics { contentDescription = text }.padding(horizontal = 22.dp),
                            contentAlignment = Alignment.Center) {
                            BasicText(text, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
                        }
                    }
                }
                Tour.Step.MAIN -> {
                    BasicText(stringResource(R.string.tour_main_b), Modifier.fillMaxWidth().padding(top = 16.dp), style = bodyStyle)
                    Choice(Source.SPOTIFY, stringResource(R.string.tour_main_spotify), main == Source.SPOTIFY) { main = Source.SPOTIFY; Accounts.choose(m, Source.SPOTIFY) }
                    Choice(Source.YTM, stringResource(R.string.tour_main_ytm), main == Source.YTM) { main = Source.YTM; Accounts.choose(m, Source.YTM) }
                }
                Tour.Step.FALLBACK -> {
                    BasicText(stringResource(R.string.tour_fb_b), Modifier.fillMaxWidth().padding(top = 16.dp), style = bodyStyle)
                    var on by remember { mutableStateOf(YtmFallback.chosen(m.prefs)) }
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp).background(look.chip, RoundedCornerShape(18.dp))
                        .pressable(Press.ROW, { on = !on; YtmFallback.set(m.prefs, on) }).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            BasicText(stringResource(R.string.fallback_mode), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = look.text))
                            // (it needs YouTube Music's sign-in, the next page, user 12-13)
                            val signed by YtmAuth.account.collectAsState()
                            BasicText(stringResource(if (signed != null) R.string.fallback_mode_note else R.string.fallback_needs_ytm_next), Modifier.padding(top = 2.dp),
                                style = TextStyle(fontSize = 13.sp, color = look.text2))
                        }
                        OneUiSwitch(on) { on = it; YtmFallback.set(m.prefs, it) }
                    }
                }
                Tour.Step.YTM -> {
                    val acc by YtmAuth.account.collectAsState()
                    BasicText(stringResource(R.string.tour_ytm_b), Modifier.fillMaxWidth().padding(top = 16.dp), style = bodyStyle)
                    val who = acc
                    if (who != null) BasicText(stringResource(R.string.tour_ytm_in, who.name.ifEmpty { "YouTube Music" }), Modifier.fillMaxWidth().padding(top = 12.dp),
                        style = bodyStyle.copy(color = look.accent, fontWeight = FontWeight.SemiBold))
                    else {
                        val label = stringResource(R.string.ytm_signin)
                        Box(Modifier.padding(top = 16.dp).height(44.dp).background(look.accent.copy(alpha = if (look.dark) 0.18f else 0.10f), CircleShape)
                            .pressable(Press.BUTTON, { a.signIn(Source.YTM) }).semantics { contentDescription = label }.padding(horizontal = 22.dp),
                            contentAlignment = Alignment.Center) {
                            BasicText(label, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
                        }
                    }
                    if (main == Source.SPOTIFY && who == null && YtmFallback.chosen(m.prefs)) BasicText(stringResource(R.string.fallback_needs_ytm_long),
                        Modifier.fillMaxWidth().padding(top = 12.dp), style = bodyStyle.copy(color = look.text2))
                    if (main == Source.SPOTIFY) BasicText(stringResource(if (m.auth?.configured == true) R.string.tour_9_ready else R.string.tour_9_setup),
                        Modifier.fillMaxWidth().padding(top = 16.dp), style = bodyStyle.copy(color = look.text2))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.Center) {
                repeat(n) { i ->
                    Box(Modifier.padding(horizontal = 3.dp).size(if (i == step) 18.dp else 7.dp, 7.dp)
                        .background(if (i == step) look.accent else look.text2.copy(alpha = 0.35f), CircleShape))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                val left = stringResource(if (step == 0) R.string.tour_skip else R.string.tour_prev)
                Box(Modifier.height(44.dp).pressable(Press.BUTTON, { if (step == 0) finish() else go(step - 1) })
                    .semantics { contentDescription = left }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                    BasicText(left, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
                }
                Spacer(Modifier.weight(1f))
                val right = stringResource(when { !last -> R.string.tour_next; deck.signIn && Tour.needsSpotifySetup(m) -> R.string.setup_spotify; else -> R.string.tour_done })
                Box(Modifier.height(44.dp).background(look.accent, CircleShape).pressable(Press.BUTTON, { if (!last) go(step + 1) else finish() })
                    .semantics { contentDescription = right }.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                    BasicText(right, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White))
                }
            }
        }
    }
}

/** One service to pick as main on the guide: its mark, its name, a line on what it needs; the picked one is outlined. */
@Composable
private fun Choice(s: Source, note: String, picked: Boolean, onPick: () -> Unit) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(18.dp)
    val name = if (s == Source.SPOTIFY) "Spotify" else "YouTube Music"
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).background(look.chip, shape)
        .border(if (picked) 1.6.dp else 0.dp, if (picked) look.accent else Color.Transparent, shape)
        .pressable(Press.ROW, onPick).semantics { contentDescription = name }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        SourceBadge(s, Modifier.size(30.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            BasicText(name, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = look.text))
            BasicText(note, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 13.sp, color = look.text2))
        }
        if (picked) Box(Modifier.size(24.dp).background(look.accent, CircleShape), contentAlignment = Alignment.Center) {
            Icon(BIcon.CHECK, Color.White, Modifier.size(15.dp), size = 14f)
        } else Box(Modifier.size(24.dp).border(1.6.dp, look.text2.copy(alpha = 0.7f), CircleShape))
    }
}
