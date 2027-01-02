package com.oneuibook.siren.next.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import com.oneuibook.siren.next.watch.Watch
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.byPageW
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

    /** Tests: the cards as in a build with the watch app inside (a debug build has none). */
    var watchInTests = false

    /**
     * One card: its icon, its words; [pick]: a design card instead, something to choose under a live picture ([DesignPick]).
     * [button]: what it opens. [watch]: it tells of the watch app, so it is there only where the APK has that inside ([Watch]).
     */
    class Card(val icon: BIcon, val title: Int, val body: Int, val pick: DesignPick.Kind? = null, val button: Button? = null, val watch: Boolean = false)

    /** A card's button: its label, and the settings page it opens. */
    class Button(val label: Int, val page: String) {
        fun open(m: BrowseModel) = m.open(Route.Settings(page))
    }

    /**
     * The three design cards (docs/START_DESIGN_PLAN.md, user 12-23 03:03 KST "앱 시작할때 디자인 컨피규레이션 UI"): the
     * colours, the player's look, the bottom bar. In place of 3.6.0's 꾸미기 ①②③, which told where the settings are.
     */
    private val PICKS = listOf(
        Card(BIcon.APPEARANCE, R.string.pick_color_t, R.string.pick_color_b, DesignPick.Kind.COLOR),
        Card(BIcon.PLAY, R.string.pick_player_t, R.string.pick_player_b, DesignPick.Kind.PLAYER),
        Card(BIcon.SIDEBAR, R.string.pick_bar_t, R.string.pick_bar_b, DesignPick.Kind.BAR))

    /**
     * What the app does (this device's music first), then the design cards, where the rest is, and the self test. Written anew for 26.1228
     * (docs/START_DESIGN_PLAN.md 5; user 12-23 03:02 KST: for every official release). [PREF_SEEN] stays: those who saw the
     * tour get the 새 기능 page ([News]).
     */
    val CARDS = listOf(
        Card(BIcon.HOME, R.string.tour_welcome_t, R.string.tour_welcome_b),
        Card(BIcon.PLAY, R.string.tour_player_t, R.string.tour_player_b),
        Card(BIcon.LYRICS, R.string.tour_lyrics_t, R.string.tour_lyrics_b),
        Card(BIcon.SEARCH, R.string.tour_find_t, R.string.tour_find_b),
        Card(BIcon.UNIFIED, R.string.tour_unified_t, R.string.tour_unified_b),
        Card(BIcon.DEVICE, R.string.tour_wide_t, R.string.tour_wide_b)) + listOfNotNull(Watch.guide) + PICKS +
        Card(BIcon.SETTINGS, R.string.tour_more_t, R.string.tour_more_b) +
        // (user 12-23 17:00 KST "자가진단 안내도 함 넣어줘": what it is for, what goes out, and that it does so on a tap)
        Card(BIcon.CHECK, R.string.tour_test_t, R.string.tour_test_b, button = Button(R.string.tour_test_open, "selftest"))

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

    /** The app's very first start (no news has been seen yet either): PC 보기 is 자동 on any screen. Who had the app before keeps what they had ([com.oneuibook.siren.next.layout.PcView.before]). */
    fun firstStart(prefs: SharedPreferences) {
        if (!prefs.contains(News.PREF_SEEN) && !prefs.contains(Looks.PC_VIEW) && !prefs.contains(Looks.FOLD_COLUMN)) Looks.setPcView(prefs, com.oneuibook.siren.next.layout.PcView.AUTO)
    }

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
     * else [done] when it closes.
     */
    class Deck(val cards: List<Card>, val signIn: Boolean,
               val done: (BrowseModel) -> Unit = {},
               /** The last card's button. */
               val end: Int = R.string.tour_done) {
        /** What this build shows of them. */
        fun shown(c: Context): List<Card> = (watchInTests || Watch.inside(c)).let { w -> cards.filter { w || !it.watch } }
    }

    /** The whole tour. */
    val FULL = Deck(CARDS, signIn = true)

    /** The design cards alone, Route.Settings("decor"): from the top of Settings > 화면 꾸미기. */
    val DECOR = Deck(PICKS, signIn = false, end = R.string.cover_edit_done)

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
 * marked seen), again from Settings under 앱 둘러보기. Its first card opens the player's looks.
 */
object News {
    const val PREF_SEEN = "news_seen"
    /** Tests start the app many times: it opens by itself only on a device, or when a test asks. */
    var autoInTests = false

    /** "3.6.0" (or "3.6.0-b160"): "3.6". */
    fun key(version: String): String = version.split('.', '-').take(2).joinToString(".")

    /** The version whose news [DECK] tells, not the app's own (3.8.3): raised with new cards, so old ones don't open again. */
    val CURRENT: String = key("26.1228.1")

    /** "3.10" after "3.9", "27.0105" after "26.1231" (the second part goes up to 1231); nothing seen is before all. */
    private fun order(key: String?): Int = key?.split('.')?.map { it.toIntOrNull() ?: 0 }?.let { it[0] * 10_000 + (it.getOrNull(1) ?: 0) } ?: -1

    /** After an update, once: the tour seen before and these cards not. Never under Robolectric unless asked. */
    fun shouldAutoShow(prefs: SharedPreferences, current: String = CURRENT): Boolean {
        if (android.os.Build.FINGERPRINT == "robolectric" && !autoInTests) return false
        return prefs.getBoolean(Tour.PREF_SEEN, false) && order(prefs.getString(PREF_SEEN, null)) < order(current)
    }

    fun markSeen(prefs: SharedPreferences, current: String = CURRENT) = prefs.edit().putString(PREF_SEEN, current).apply()

    /**
     * What came since 3.15.0, the official release before. Written anew for each one, never added to (docs/START_DESIGN_PLAN.md
     * 6): only what is noticed in use, the rest is in docs/release-notes. The looks stand first, they have the button. The last card
     * holds what nobody has tried on a real car, DAC or pair of devices yet: what has been goes to a card of its own, or away.
     */
    val DECK = Tour.Deck(listOfNotNull(
        Tour.Card(BIcon.APPEARANCE, R.string.news_look_t, R.string.news_look_b, button = Tour.Button(R.string.news_look_open, "look_player")),
        Tour.Card(BIcon.HOME, R.string.news_home_t, R.string.news_home_b),
        Tour.Card(BIcon.HEADPHONES, R.string.news_preview_t, R.string.news_preview_b),
        Tour.Card(BIcon.VIDEO, R.string.news_video_t, R.string.news_video_b),
        Tour.Card(BIcon.LINK, R.string.news_share_t, R.string.news_share_b),
        Tour.Card(BIcon.DEVICE, R.string.news_own_t, R.string.news_own_b),
        Watch.news,
        Tour.Card(BIcon.SIDEBAR, R.string.news_wide_t, R.string.news_wide_b),
        Tour.Card(BIcon.LYRICS, R.string.news_words_t, R.string.news_words_b),
        Tour.Card(BIcon.CHECK, R.string.news_try_t, R.string.news_try_b)),
        signIn = false, done = { m -> markSeen(m.prefs) })
}

@Composable
internal fun TourPage(m: BrowseModel, a: BrowseActions, deck: Tour.Deck = Tour.FULL) {
    val look = LocalLook.current
    // (the card a page was opened from by its button: back from there it is that card again; closed, it starts at the first)
    var from by rememberSaveable { mutableIntStateOf(0) }
    var step by remember { mutableIntStateOf(from) }
    var main by remember { mutableStateOf(Accounts.main(m)) }
    LaunchedEffect(Unit) { from = 0; if (deck.signIn) Tour.markSeen(m.prefs) else deck.done(m) }
    val ctx = LocalContext.current
    val shown = remember(deck) { deck.shown(ctx) }
    val cards = shown.size
    val after = if (deck.signIn) Tour.steps(main) else emptyList()
    val n = cards + after.size
    val last = step == n - 1
    val sign = if (step >= cards) after[step - cards] else null
    val card = if (sign == null) shown[step] else null
    // (a design card with a picture is wide on a wide page; beside the player itself the picture is not drawn, so it isn't)
    val conf = LocalConfiguration.current
    val picture = card?.pick?.picture == true && LocalPreviewHost.current?.beside != true
    val wide = byPageW { picture && (if (it > 0f) it else conf.screenWidthDp.toFloat()) >= PlayerPreviewSize.WIDE_PAGE }
    fun go(i: Int) { step = i.coerceIn(0, n - 1) }
    fun finish() { if (deck.signIn) Tour.finish(m) else m.back() }
    val d = LocalDensity.current.density
    // (the swipe below outlives a step and the main service's choice, which changes how many steps there are)
    val lastStep by rememberUpdatedState(n - 1)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 20.dp), contentAlignment = Alignment.TopCenter) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.width(if (wide) min(760.dp, maxWidth - 48.dp) else min(440.dp, maxWidth - 36.dp)).background(look.card, shape)
                .border(0.6.dp, if (look.dark) Color(0x18FFFFFF) else Color(0x0E000000), shape)
                .pointerInput(Unit) {
                    // (sideways only: up and down is the page's, a card can be taller than it, e.g. the colour card with its sliders)
                    var from = Offset.Zero; var at = Offset.Zero
                    detectHorizontalDragGestures(onDragStart = { from = it; at = it }, onDragEnd = {
                        when (Tour.turn((at.x - from.x) / d, (at.y - from.y) / d)) { 1 -> if (step < lastStep) step++; -1 -> if (step > 0) step-- }
                    }) { ch, _ -> ch.consume(); at = ch.position }
                }
                .padding(start = 24.dp, end = 24.dp, top = if (card?.pick != null) 26.dp else 30.dp, bottom = if (card?.pick != null) 26.dp else 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (card?.pick != null) DesignPickCard(m, card, card.pick, "${step + 1} / $n", wide, picture)
            else {
                val icon = when (sign) { null -> card!!.icon; Tour.Step.MAIN -> BIcon.PROFILE; Tour.Step.FALLBACK -> BIcon.INFINITY; Tour.Step.YTM -> BIcon.LINK }
                Box(Modifier.size(64.dp).background(look.accent.copy(alpha = if (look.dark) 0.18f else 0.10f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(icon, look.accent, Modifier.size(32.dp), size = 30f)
                }
                BasicText("${step + 1} / $n", Modifier.padding(top = 16.dp), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = look.text2))
                val title = when (sign) { null -> card!!.title; Tour.Step.MAIN -> R.string.tour_main_t; Tour.Step.FALLBACK -> R.string.tour_fb_t; Tour.Step.YTM -> R.string.tour_ytm_t }
                BasicText(stringResource(title), Modifier.padding(top = 6.dp),
                    style = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = look.text, textAlign = TextAlign.Center))
                val bodyStyle = TextStyle(fontSize = 15.sp, color = look.text, lineHeight = 15.sp * 1.4f)
                when (sign) {
                    null -> {
                        BasicText(stringResource(card!!.body), Modifier.fillMaxWidth().padding(top = 16.dp), style = bodyStyle)
                        card.button?.let { b ->
                            val text = stringResource(b.label)
                            Box(Modifier.padding(top = 16.dp).height(44.dp).background(look.accent.copy(alpha = if (look.dark) 0.18f else 0.10f), CircleShape)
                                .pressable(Press.BUTTON, { from = step; b.open(m) }).semantics { contentDescription = text }.padding(horizontal = 22.dp),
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
                            OneUiSwitch(on, stringResource(R.string.fallback_mode)) { on = it; YtmFallback.set(m.prefs, it) }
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
                val right = stringResource(when { !last -> R.string.tour_next; deck.signIn && Tour.needsSpotifySetup(m) -> R.string.setup_spotify; else -> deck.end })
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
