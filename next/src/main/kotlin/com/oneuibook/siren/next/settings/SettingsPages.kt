package com.oneuibook.siren.next.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.AccountButton
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.GroupSeparator
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.PageFrame
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.SpotifyOpen
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.SirenField
import java.io.File

/**
 * Settings in the old One UI look (groups of rows in rounded cards, coloured round icons, switches, captions): main,
 * Spotify account, general (language), appearance (theme, accent, cover-colour wash), bottom bar, content (home rows and
 * their order), playback (the phone's equalizer), storage, about (version, updates). [page] names the page; the main
 * page opens the others on the same tab.
 */
@Composable
fun SettingsPage(m: BrowseModel, a: BrowseActions, page: String, padding: PaddingValues, root: Boolean = false) {
    val ctx = LocalContext.current
    val title = stringResource(when (page) {
        GIVE -> R.string.handover_give; TAKE -> R.string.handover_take; "accounts" -> R.string.set_account; "account" -> R.string.set_spotify_account; "ytm_account" -> R.string.set_ytm_account; "general" -> R.string.set_general; "appearance" -> R.string.set_appearance
        "navbar" -> R.string.nav_bar; "content", "look_home" -> R.string.set_content; "playback" -> R.string.set_playback; PAGE_HOME_COUNTS -> R.string.home_counts; PAGE_HOME_HIDDEN -> R.string.home_hidden
        "look_player" -> R.string.set_player_screen; "look_cover" -> R.string.set_look_cover; "look_text" -> R.string.set_text
        "sound" -> R.string.sound_title; "sound_dsp" -> R.string.bpa_dsp_section; "signal_path" -> R.string.sig_check; PAGE_LOSSLESS -> R.string.sol_title
        "output_test" -> R.string.output_test; "buds_trial" -> R.string.buds_trial; "storage" -> R.string.set_storage; "lyrics" -> R.string.set_lyrics; "scrobble" -> R.string.scrobble; "about" -> R.string.set_about; "selftest" -> R.string.selftest_title; "guide" -> R.string.guide_title; "tour" -> R.string.tour_title; "news" -> R.string.news_title; "decor" -> R.string.tour_decor_title; "feedback" -> R.string.feedback_title; "pregen_gaps" -> R.string.pregen_gaps; "pregen_made" -> R.string.pregen_made; "art_change" -> R.string.art_change; "link" -> R.string.link_title; "watch" -> com.oneuibook.siren.next.watch.Watch.title ?: R.string.tab_settings; "widget" -> R.string.set_widget; "net" -> R.string.net_title; "search_speed" -> R.string.speed_title; "licenses" -> R.string.licenses; else -> if (page.startsWith(EDIT)) R.string.net_edit_title else R.string.tab_settings
    })
    // (3.7.0 S4: 플레이어 화면's preview, held still over the list or at its left; none while the player itself is beside)
    val preview = page == "look_player" && ctx.applicationContext is com.oneuibook.siren.next.SirenApp && LocalPreviewHost.current?.beside != true
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val pageOr: (Float) -> Float = { w -> if (w > 0f) w else conf.screenWidthDp.toFloat() }
    val pageH = com.oneuibook.siren.next.browse.LocalWin.current?.h ?: conf.screenHeightDp.toFloat()
    val license = remember(page) { if (page.startsWith(Licenses.PAGE)) page.removePrefix(Licenses.PAGE) else null }
    val text = remember(license) { license?.let { Licenses.pieces(ctx, it) } }
    // (3.19.0: the board of home's rows takes its cards along the page's list, and home itself stands beside it where there is room)
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val home = if (page == "content" || page == "look_home") rememberHomeBoard(m, list, com.oneuibook.siren.next.browse.byPageW { pageOr(it) }, pageH) else null
    // (0 without a preview, so that nothing is composed for a width no preview goes by)
    val pinned = preview || home?.wide == true
    val band = com.oneuibook.siren.next.browse.byPageW { if (pinned) PlayerPreviewSize.band(pageOr(it), pageH) else 0f }
    val column = com.oneuibook.siren.next.browse.byPageW { if (pinned) PlayerPreviewSize.column(pageOr(it)) else 0f }
    PageFrame(license?.let { Licenses.title(ctx, it) } ?: title, padding, state = list, onBack = if (root) null else ({ m.back() }), avatar = if (root) ({ AccountButton(m) }) else null,
        pinTop = band.dp, pinStart = column.dp,
        pin = if (preview) ({ PlayerPreview(Modifier.fillMaxSize()) }) else if (home?.wide == true) ({ HomePreview(m, a, home) }) else null) {
        if (text != null) licenseText(text)
        else item(key = page) {
            Column(Modifier.fillMaxWidth()) {
                when (page) {
                    "accounts" -> AccountsPage(m, a)
                    "account" -> Account(m, a)
                    "ytm_account" -> YtmAccount(a)
                    "general" -> General(m)
                    "appearance" -> Appearance(m)
                    // (3.7.0 settings regroup S1: the player's, the covers' and the home's looks have pages of their own;
                    // "content" still opens the home's, as it always did)
                    "look_player" -> PlayerLook(m)
                    "look_cover" -> CoverLook(m)
                    "look_text" -> TextSettings(m)
                    "navbar" -> NavBar(m)
                    "content", "look_home" -> HomeLook(m, a, home!!)
                    PAGE_HOME_COUNTS -> HomeCountsPage(m)
                    PAGE_HOME_HIDDEN -> HomeHiddenPage(m)
                    "playback" -> Playback(m)
                    "sound" -> SoundSettings(m)
                    "sound_dsp" -> SoundDspSettings(m)
                    "signal_path" -> SignalPathPage()
                    PAGE_LOSSLESS -> LosslessPage(m)
                    "storage" -> Storage(m, a)
                    "lyrics" -> LyricsSettings(m, a)
                    "scrobble" -> ScrobbleSettings(m)
                    "about" -> About(m)
                    "licenses" -> LicensesPage(m)
                    "selftest" -> SelfTestSettings(m)
                    "search_speed" -> SearchSpeedPage()
                    "guide" -> SetupGuidePage(m, a)
                    "tour" -> TourPage(m, a)
                    "news" -> TourPage(m, a, News.DECK)
                    "decor" -> TourPage(m, a, Tour.DECOR)
                    "feedback" -> FeedbackPage()
                    "pregen_gaps" -> PregenGapsPage()
                    "pregen_made" -> PregenMadePage()
                    "art_change" -> ArtChangePage(m)
                    "link" -> LinkSettings(m)
                    GIVE -> HandoverGivePage(m)
                    TAKE -> HandoverTakePage(m)
                    "watch" -> com.oneuibook.siren.next.watch.Watch.Page()
                    "widget" -> WidgetSettings()
                    // (music servers: docs/NETWORK_SOURCES_PLAN.md 10)
                    "net" -> NetSettings(m)
                    "output_test" -> OutputTestPage()
                    "buds_trial" -> BudsTrialPage()
                    else -> if (page.startsWith(EDIT)) NetServerPage(m, page.removePrefix(EDIT)) else Main(m)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Main(m: BrowseModel) {
    val profile by m.profile.collectAsState()
    fun go(p: String) = m.open(Route.Settings(p))
    // (2.8.0, user's pick C: one 계정 page with a card per service; the value is the main one)
    Group(null) {
        GroupRow(stringResource(R.string.set_account), BIcon.PROFILE, stringResource(R.string.acc_main_value, Accounts.mainName(m)), { go("accounts") })
        // (3.11.0, user 12-23 "서버 설정은 계정이랑 동격으로 올려": the PC's and the NAS' music, was a row inside 일반)
        GroupRow(stringResource(R.string.net_title), BIcon.STORAGE, netValue(), { go("net") })
        // (Siren 링크: the user's other Sirens on the same Wi-Fi)
        val link = (LocalContext.current.applicationContext as com.oneuibook.siren.next.SirenApp).link
        GroupRow(stringResource(R.string.link_title), BIcon.DEVICE, linkValue(link), { go("link") })
        // (user 12-23 "하이라이트 빼고 다 필요하긴 하네": Siren put on the watch from the phone)
        com.oneuibook.siren.next.watch.Watch.title?.let { GroupRow(stringResource(it), BIcon.WATCH, onClick = { go("watch") }) }
    }
    // (3.7.0 settings regroup S2, user's card 12-20 20:06 KST "첫 화면에 묶음으로": what the app looks like, how it plays and
    // sounds, the app itself; docs/SETTINGS_REGROUP_PLAN.md 3. Was one 애플리케이션 group)
    Group(stringResource(R.string.set_group_look)) {
        // (docs/START_DESIGN_PLAN.md 4: the guide's three design cards alone, for those who have been through it)
        GroupRow(stringResource(R.string.tour_decor_title), BIcon.SLIDERS, onClick = { go("decor") })
        GroupRow(stringResource(R.string.set_appearance), BIcon.APPEARANCE, onClick = { go("appearance") })
        GroupRow(stringResource(R.string.set_text), BIcon.NOTE, onClick = { go("look_text") })
        GroupRow(stringResource(R.string.set_player_screen), BIcon.WAVE, onClick = { go("look_player") })
        GroupRow(stringResource(R.string.set_look_cover), BIcon.VIDEO, onClick = { go("look_cover") })
        GroupRow(stringResource(R.string.set_content), BIcon.CONTENT, onClick = { go("look_home") })
        // (user 12-02: the bottom bar's places, their order, the source switch, folding and Search's side)
        GroupRow(stringResource(R.string.nav_bar), BIcon.SIDEBAR, onClick = { go("navbar") })
        // (user 12-20 "위젯 설정 메뉴를 별도로 분리": its own row)
        GroupRow(stringResource(R.string.set_widget), BIcon.ALBUM, onClick = { go("widget") })
        Toggle(BIcon.DEVICE, stringResource(R.string.haptics), Looks.haptics) { Looks.set(m.prefs, Looks.HAPTICS, it) }
    }
    Group(stringResource(R.string.set_group_play)) {
        GroupRow(stringResource(R.string.set_playback), BIcon.PLAY, onClick = { go("playback") })
        // (old SettingsMain, PORT_PLAN P2: the sound page, old BitPerfectAssistPage)
        GroupRow(stringResource(R.string.sound_title), BIcon.HEADPHONES, onClick = { go("sound") })
        GroupRow(stringResource(R.string.set_lyrics), BIcon.LYRICS, onClick = { go("lyrics") })
    }
    Group(stringResource(R.string.set_group_app)) {
        GroupRow(stringResource(R.string.set_general), BIcon.SETTINGS, onClick = { go("general") })
        GroupRow(stringResource(R.string.set_storage), BIcon.STORAGE, onClick = { go("storage") })
    }
    Group(null) {
        GroupRow(stringResource(R.string.set_about), BIcon.INFO, BuildConfig.VERSION_NAME, { go("about") })
        // (old SettingsMain, PORT_PLAN P1: the app tour again)
        GroupRow(stringResource(R.string.tour_title), BIcon.HOME, onClick = { go("tour") })
        // (3.6.0 item 7: what this version brought, again)
        GroupRow(stringResource(R.string.news_title), BIcon.RECAP, onClick = { go("news") })
        // (old SettingsMain, user 12-02 "테스터가 직접 불만 업로드 할수 있게": what they write and their screenshots, to GitHub)
        GroupRow(stringResource(R.string.feedback_title), BIcon.NOTE, onClick = { go("feedback") })
    }
    // (old SettingsMain's debug group, PORT_PLAN P1: the self test, and in debug builds the frame report, old About's row:
    // where frames dropped since the last report, shared as text, then a new recording starts)
    Group(stringResource(R.string.debug_group)) {
        val ctx = LocalContext.current
        GroupRow(stringResource(R.string.selftest_title), BIcon.CHECK, com.oneuibook.siren.next.selftest.SelfTest.summaryLine(ctx), { go("selftest") })
        // (search speed plan S0: the last searches' times, for a screenshot)
        GroupRow(stringResource(R.string.speed_title), BIcon.SEARCH, stringResource(R.string.speed_value), { go("search_speed") })
        // (user 12-22 "테스트 앱에 휴면모드 넣어": on as it comes; off to try what runs off screen, e.g. Siren 링크)
        if (BuildConfig.TEST_APP) {
            var rest by remember { mutableStateOf(com.oneuibook.siren.next.rest.Dormant.on(ctx)) }
            Toggle(BIcon.CLOCK, stringResource(R.string.test_sleep), rest) {
                rest = it
                (ctx.applicationContext as com.oneuibook.siren.next.SirenApp).dormant.setOn(it)
                com.oneuibook.siren.next.pregen.Pregen.schedule(ctx)
            }
        }
        // (docs/ANDROID_AUTO_PLAN.md 4.1: in the test app only, until a phone has shown that a page with no window plays)
        if (BuildConfig.TEST_APP) (ctx.applicationContext as? com.oneuibook.siren.next.SirenApp)?.car?.let { car ->
            var alone by remember { mutableStateOf(car.alone) }
            Toggle(BIcon.DEVICE, stringResource(R.string.car_alone), alone) { alone = it; car.alone = it }
        }
        // (01-02, "갤럭시 버즈 루프": which sign of a silent Siren pulls the Buds over, one at a time)
        if (BuildConfig.TEST_APP) GroupRow(stringResource(R.string.buds_trial), BIcon.HEADPHONES, onClick = { go("buds_trial") })
        // (docs/SOLOIST_PHONE_SIREN_PLAN.md 8.1: does a Linux program run here; the release build has nothing of it)
        if (BuildConfig.TEST_APP) LinuxCheckRow()
        // (12-25, battery: the hidden Spotify player rests while nothing plays on it; to be tried on the phone first)
        if (BuildConfig.TEST_APP) {
            val prefs = m.prefs
            var rest by remember { mutableStateOf(prefs.getBoolean(com.oneuibook.siren.next.spotify.SpotifyWebDevice.PREF_REST, false)) }
            Toggle(BIcon.CLOCK, stringResource(R.string.web_player_rests), rest) {
                rest = it
                prefs.edit().putBoolean(com.oneuibook.siren.next.spotify.SpotifyWebDevice.PREF_REST, it).apply()
                com.oneuibook.siren.next.spotify.SpotifyWebDevice.setRest(it)
            }
        }
        // (2027-01-02: the hidden catalog page's engine made a MediaDrm on the main thread for 802 ms; does it need one at all)
        if (BuildConfig.TEST_APP) {
            val open = com.oneuibook.siren.next.spotify.SpotifyOpen
            var refuses by remember { mutableStateOf(open.refusesDrm()) }
            Toggle(BIcon.GLOBE, stringResource(R.string.catalog_no_widevine), refuses) { refuses = it; open.refuseDrm(it) }
        }
        // (3.7.4: whether this phone lets Siren switch its output, for a screenshot; a tap asks for the permission)
        (ctx.applicationContext as? com.oneuibook.siren.next.SirenApp)?.let { OutputProbeRow(it.routes) }
        if (com.oneuibook.siren.next.ci.FrameStats.enabled) {
            val name = stringResource(R.string.frame_report)
            GroupRow(name, BIcon.WAVE, com.oneuibook.siren.next.ci.FrameStats.summaryLine(), {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, com.oneuibook.siren.next.ci.FrameStats.report(true))
                // (2.0.1 b69 item 8 T1: the measurement is over once its report is shared: the switch back to nothing)
                com.oneuibook.siren.next.ci.LyricsProbe.autoStop()
                com.oneuibook.siren.next.ci.LyricsProbe.reset()
                com.oneuibook.siren.next.ci.LyricsProbe.withAll()
                com.oneuibook.siren.next.ci.LyricsProbe.autoDone.value = false
                runCatching { ctx.startActivity(Intent.createChooser(send, name)) }
            })
            // (docs/STUTTER_ROUND5_PLAN.md W5: the lyrics opened and closed by the app itself, one thing of the picture left out at
            // a time, some 3 minutes; the record above then has a line for each. Test builds only)
            if (BuildConfig.TEST_APP) (ctx.applicationContext as? com.oneuibook.siren.next.SirenApp)?.let { app ->
                val trial = com.oneuibook.siren.next.ci.WayTrial
                val can = app.lyrics.lyrics.collectAsState().value.let { trial.ready(app) }
                GroupRow(stringResource(R.string.way_trial), BIcon.WAVE, stringResource(when {
                    trial.endedWhole == com.oneuibook.siren.next.ci.WayTrial.End.DONE -> R.string.way_trial_done
                    trial.endedWhole == com.oneuibook.siren.next.ci.WayTrial.End.STOPPED -> R.string.way_trial_stopped
                    can -> R.string.way_trial_idle
                    else -> R.string.way_trial_none
                }), { if (trial.ready(app) && com.oneuibook.siren.next.ci.GraphicsCheck.now == com.oneuibook.siren.next.ci.GraphicsCheck.Now.IDLE) trial.start() })
                // (docs/PROGRESS.md "그래픽 확인": the graphics room compared with and without, in a process begun anew, then Vulkan opened in one of its own)
                val check = com.oneuibook.siren.next.ci.GraphicsCheck
                GroupRow(stringResource(R.string.graphics_check), BIcon.WAVE, stringResource(when {
                    check.now != com.oneuibook.siren.next.ci.GraphicsCheck.Now.IDLE -> R.string.graphics_check_now
                    check.done -> R.string.way_trial_done
                    else -> R.string.graphics_check_idle
                }), { check.press(app) })
                // (docs/FULL_SPEC_PLAN.md F2: every other start without the empty frame; the record keeps each start's first ways)
                var turns by remember { mutableStateOf(com.oneuibook.siren.next.GraphicsRoom.turns(ctx)) }
                Toggle(BIcon.WAVE, stringResource(R.string.room_turns), turns) { turns = it; com.oneuibook.siren.next.GraphicsRoom.setTurns(ctx, it) }
            }
            // (3.15.0, number 3 of the ideas of 12-23: one of the player's suspects off at a time; each movement's line in
            // the record says without what it was made, so one record compares them. All back once it is shared)
            com.oneuibook.siren.next.look.Without.entries.forEach { w ->
                Toggle(BIcon.WAVE, stringResource(R.string.without_row, withoutLabel(w)), w.now) { com.oneuibook.siren.next.ci.LyricsProbe.without(w, it) }
            }
            // (2.0.0 b68 item 13 K2: one suspect of the lyrics page's slow frames off at a time, for a measurement on the
            // device; its frames get their own line in the record, the self test and the report. 2.0.1 T1: held in
            // LyricsProbe, so the lyrics page shows it while it is on)
            val probe = com.oneuibook.siren.next.ci.LyricsProbe.state.intValue
            GroupRow(stringResource(R.string.lyrics_probe), BIcon.WAVE, probeLabel(probe), {
                com.oneuibook.siren.next.ci.LyricsProbe.set((probe + 1) % com.mocharealm.accompanist.lyrics.ui.LyricsHooks.PROBES)
            })
            // (2.0.1 b69 item 2 L4 b/c: every probe in turn on the lyrics page, twice, then back to nothing; a RenderThread
            // sample as it starts. The frame report then holds one line per probe from the same minute)
            val auto = com.oneuibook.siren.next.ci.LyricsProbe
            val ms = auto.autoMs.intValue
            val total = (auto.TOTAL_MS / 1000).toInt()
            GroupRow(stringResource(R.string.lyrics_auto), BIcon.WAVE, when {
                ms >= 0 -> stringResource(R.string.lyrics_auto_running, ms / 1000, total)
                auto.autoDone.value -> stringResource(R.string.lyrics_auto_done)
                else -> stringResource(R.string.lyrics_auto_idle, total)
            }, { if (ms < 0) auto.autoStart(ctx) })
            val sample = auto.sampleState.value
            // (3.15.0: a tap asks for one from the player's next movement on, and shares it once it is there)
            GroupRow(stringResource(R.string.render_sample), BIcon.WAVE, when (sample) {
                auto.NOT_TAKEN -> stringResource(R.string.render_sample_idle, (auto.SAMPLE_MS / 1000).toInt())
                auto.WAITING -> stringResource(R.string.render_sample_waiting)
                else -> sample
            }, {
                val z = if (auto.sampleShared) null else auto.sampleZip(ctx)
                if (z == null) { auto.arm(ctx); return@GroupRow }
                auto.sampleShared = true
                val send = Intent(Intent.ACTION_SEND).setType("application/zip")
                    .putExtra(Intent.EXTRA_STREAM, com.oneuibook.siren.next.ShareProvider.uriFor(ctx, z.name))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                runCatching { ctx.startActivity(Intent.createChooser(send, null)) }
            })
            // (speed plan S1: the release-style test build logs the main thread's messages only when asked)
            if (!BuildConfig.DEBUG) {
                var log by remember { mutableStateOf(com.oneuibook.siren.next.ci.FrameStats.messages) }
                Toggle(BIcon.WAVE, stringResource(R.string.frame_messages), log) { log = it; com.oneuibook.siren.next.ci.FrameStats.setMessages(ctx, it) }
            }
            // (Rust core RC0, docs/RUST_PC_PLAN.md: its two ways of making sound, compared on the device)
            GroupRow(stringResource(R.string.output_test), BIcon.HEADPHONES, onClick = { go("output_test") })
        }
    }
    if (BuildConfig.TEST_APP) {
        Caption(stringResource(R.string.test_sleep_note))
        Caption(stringResource(R.string.web_player_rests_note))
    }
}

/** (3.15.0) What a frame record can be taken without (look/Without), as Settings and the lyrics page name it. */
@Composable
internal fun withoutLabel(w: com.oneuibook.siren.next.look.Without): String = stringResource(when (w) {
    com.oneuibook.siren.next.look.Without.MIRROR -> R.string.without_mirror
    com.oneuibook.siren.next.look.Without.BLUR -> R.string.without_blur
    com.oneuibook.siren.next.look.Without.LYRIC_BLUR -> R.string.without_lyric_blur
    com.oneuibook.siren.next.look.Without.WEB_PAGE -> R.string.without_page
    com.oneuibook.siren.next.look.Without.REST -> R.string.without_rest
    com.oneuibook.siren.next.look.Without.AHEAD -> R.string.without_ahead
    com.oneuibook.siren.next.look.Without.PAGE_PICTURE -> R.string.without_page_picture
    com.oneuibook.siren.next.look.Without.PAGE_UNDER -> R.string.without_page_under
    com.oneuibook.siren.next.look.Without.PLATEAU_PICTURE -> R.string.without_plateau_picture
    com.oneuibook.siren.next.look.Without.STRIP_PICTURE -> R.string.without_strip_picture
    com.oneuibook.siren.next.look.Without.LETTER_SHADOW -> R.string.without_letter_shadow
    com.oneuibook.siren.next.look.Without.CARD_GLASS -> R.string.without_card_glass
    com.oneuibook.siren.next.look.Without.BAR_GLASS -> R.string.without_bar_glass
    com.oneuibook.siren.next.look.Without.STRIP_GLASS -> R.string.without_strip_glass
    com.oneuibook.siren.next.look.Without.LIVE_MIRROR -> R.string.without_live_mirror
})

/** (b68 K2, 2.0.1 T1) What the lyrics measurement switch [p] turns off, as Settings and the lyrics page name it. */
@Composable
internal fun probeLabel(p: Int): String = when (p) {
    1 -> stringResource(R.string.lyrics_probe_fade)
    2 -> stringResource(R.string.lyrics_probe_caption)
    3 -> stringResource(R.string.lyrics_probe_frozen)
    4 -> stringResource(R.string.lyrics_probe_line_layers)
    5 -> stringResource(R.string.lyrics_probe_glow)
    6 -> stringResource(R.string.lyrics_probe_web)
    else -> stringResource(R.string.lyrics_probe_none)
}

/** Spotify account: who is signed in and the plan, sign in again (for in-app playback), sign out; the developer app. */
@Composable
private fun Account(m: BrowseModel, a: BrowseActions) {
    val ctx = LocalContext.current
    val auth = m.auth
    val profile by m.profile.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    val signed = tick >= 0 && m.loggedIn()
    Group(stringResource(R.string.set_status)) {
        if (signed) {
            val plan = when (profile?.product) { "premium" -> "Premium"; null, "" -> ""; else -> "Free" }
            GroupRow(profile?.name?.ifEmpty { null } ?: stringResource(R.string.connected), BIcon.PROFILE, plan.ifEmpty { null })
            GroupRow(stringResource(R.string.reconnect), BIcon.LINK, if (auth?.hasScope("streaming") == false) stringResource(R.string.needed_for_inapp) else null, { a.login() })
            GroupRow(stringResource(R.string.logout), BIcon.LOGOUT, onClick = { m.logout(a); tick++ })
        } else {
            GroupRow(stringResource(R.string.not_connected), BIcon.PROFILE)
            GroupRow(stringResource(R.string.connect_spotify), BIcon.LINK, onClick = { a.login() })
            TakeRow(m)
        }
    }
    if (signed && profile?.product?.let { it != "premium" && it.isNotEmpty() } == true) Caption(stringResource(R.string.free_note))
    // (old AccountPage, user 2026-12-02: the app's likes and playlist songs go to Spotify, gathered and sent together)
    m.sync?.let { sync -> SyncGroup(m, sync) }
    // (2.0.0 item 10: Spotify's own listening stats)
    SpotifyStatsGroup(m)
    if (auth != null) {
        var editing by remember { mutableStateOf(false) }
        val id = remember { TextFieldState(auth.clientId) }
        Group(stringResource(R.string.set_developer)) {
            if (!editing) GroupRow("Client ID", BIcon.KEY, if (auth.clientId.isEmpty()) stringResource(R.string.not_set) else mask(auth.clientId), { editing = true })
            else Field(id, "Client ID", stringResource(R.string.save)) {
                if (auth.switchClient(id.text.toString())) m.logout(a)
                editing = false; tick++
            }
            val copied = stringResource(R.string.copied)
            GroupRow("Redirect URI", BIcon.LINK, SpotifyAuth.REDIRECT, {
                ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Redirect URI", SpotifyAuth.REDIRECT))
                Toast.makeText(ctx, copied, Toast.LENGTH_SHORT).show()
            })
            GroupRow(stringResource(R.string.open_dashboard), BIcon.GLOBE, onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.spotify.com/dashboard"))) }
            })
            // (old AccountPage: the step-by-step first-time guide, PORT_PLAN P1)
            GroupRow(stringResource(R.string.guide_open), BIcon.INFO, onClick = { m.open(Route.Settings("guide")) })
        }
        Caption(stringResource(R.string.setup_steps, SpotifyAuth.REDIRECT, ctx.packageName))
    }
    WebPlayerGroup(m)
}

/**
 * YouTube Music's account (YTM mode, docs/YTM_MODE.md): who is signed in, sign in (Google's page in a window) or out.
 * Signing out drops only YouTube's cookie; Spotify stays signed in.
 */
@Composable
private fun YtmAccount(a: BrowseActions) {
    val acc by com.oneuibook.siren.next.ytm.YtmAuth.account.collectAsState()
    Group(stringResource(R.string.set_status)) {
        val signed = acc
        if (signed != null) {
            GroupRow(signed.name.ifEmpty { null } ?: stringResource(R.string.connected), BIcon.PROFILE)
            GroupRow(stringResource(R.string.logout), BIcon.LOGOUT, onClick = { com.oneuibook.siren.next.ytm.YtmLogin.signOut(); com.oneuibook.siren.next.browse.YtmLibraryPages.forget() })
        } else {
            GroupRow(stringResource(R.string.not_connected), BIcon.PROFILE)
            GroupRow(stringResource(R.string.ytm_signin), BIcon.LINK, onClick = { a.signIn(com.oneuibook.siren.next.state.Source.YTM) })
        }
    }
    Caption(stringResource(R.string.ytm_account_note))
}

/**
 * The web-player fallback (old AccountPage, PORT_PLAN P6): the switch, and signing the web player in (the library and own
 * playlists are read there too) or out. 0.20.0's "Spotify 앱 따라가기" row is not ported (user 12-06, Q1 "넣지 않음").
 */
@Composable
private fun WebPlayerGroup(m: BrowseModel) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var on by remember { mutableStateOf(m.prefs.getBoolean(SpotifyOpen.PREF, true)) }
    Group(null) {
        Toggle(BIcon.GLOBE, stringResource(R.string.open_fallback), on) { on = it; m.prefs.edit().putBoolean(SpotifyOpen.PREF, it).apply() }
        WebSignInRow(ctx, tick) { tick++ }
    }
    Caption(stringResource(R.string.open_fallback_note))
}

/** "웹 플레이어 로그인": signs in when signed out, asks before signing out (old AccountPage). */
@Composable
internal fun WebSignInRow(ctx: android.content.Context, tick: Int, changed: () -> Unit) {
    val webIn = tick >= 0 && SpotifyOpen.signedIn()
    GroupRow(stringResource(R.string.open_signin), BIcon.PROFILE, stringResource(if (webIn) R.string.open_signed_in else R.string.open_signed_out), {
        val act = ctx as? Activity ?: return@GroupRow
        if (SpotifyOpen.signedIn()) {
            AlertDialog.Builder(act).setMessage(R.string.open_signout_confirm)
                .setPositiveButton(R.string.logout) { _, _ -> SpotifyOpen.signOut(); changed() }
                .setNegativeButton(R.string.cancel, null).show()
        } else SpotifyOpen.signIn(act) { changed() }
    })
}

private fun mask(id: String) = if (id.length <= 8) id else id.take(4) + "…" + id.takeLast(4)

@Composable
internal fun Field(state: TextFieldState, label: String, done: String, input: InputTransformation? = null, keyboard: KeyboardOptions = KeyboardOptions.Default, onDone: () -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        SirenField(state, label, Modifier.weight(1f), keyboard = keyboard, input = input)
        BasicText(done, Modifier.padding(start = 8.dp).pressable(Press.BUTTON, onDone).padding(10.dp),
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
    }
}

/** Language: the system's or one of the app's three (the platform's per-app language, Android 13+). */
@Composable
private fun General(m: BrowseModel) {
    val ctx = LocalContext.current
    // (3.7.0 S1: from the old 콘텐츠 page; old ContentPage, 내 기기 음악: albums tagged "Name Disc 1", "Name Disc 2"… shown as
    // one album; the library is read again)
    Group(stringResource(R.string.source_local)) {
        var merge by remember { mutableStateOf(m.prefs.getBoolean("merge_discs", true)) }
        Toggle(BIcon.ALBUM, stringResource(R.string.merge_discs), merge) { merge = it; m.prefs.edit().putBoolean("merge_discs", it).apply(); m.local?.reload() }
    }
    Caption(stringResource(R.string.merge_discs_note))
    if (Build.VERSION.SDK_INT < 33) return
    val lm = ctx.getSystemService(android.app.LocaleManager::class.java) ?: return
    val cur = lm.applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language ?: "system"
    val opts = listOf("system" to stringResource(R.string.lang_system), "ko" to "한국어", "en" to "English", "ja" to "日本語")
    Group(stringResource(R.string.set_language)) {
        opts.forEachIndexed { i, (code, name) ->
            if (i > 0) GroupSeparator()
            Option(name, code == cur) {
                lm.applicationLocales = if (code == "system") LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(code)
            }
        }
    }
}

/** A row with a check mark at the end when it is the chosen one. */
@Composable
fun Option(title: String, checked: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    GroupRow(title, null, onClick = onClick) {
        Box(Modifier.size(22.dp)) { if (checked) Icon(BIcon.CHECK, look.accent, Modifier.size(22.dp), size = 18f) }
    }
}

/** A row with the switch. */
@Composable
fun Toggle(icon: BIcon, title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    GroupRow(title, icon) { OneUiSwitch(on, onChange = onChange) }
}

/** A row that picks one of a few short [names] at its end, a [note] under its title. Where the title has no room left beside them (a narrow window, large letters) they stand under it, across the row. */
@Composable
internal fun PickRow(icon: BIcon, title: String, note: String, names: List<Int>, picked: Int, onPick: (Int) -> Unit) {
    Layout({
        GroupRow(title, icon, note) { }
        Chips(names, picked, Modifier.width(IntrinsicSize.Max), even = true, onPick = onPick)
    }, Modifier.fillMaxWidth()) { ms, c ->
        val end = 18.dp.roundToPx()
        val own = ms[1].maxIntrinsicWidth(Constraints.Infinity)
        val beside = c.maxWidth - own - end
        val aside = beside >= ms[0].maxIntrinsicWidth(Constraints.Infinity) || beside >= (66.dp + 190.sp.toDp()).roundToPx()
        val row = ms[0].measure(Constraints.fixedWidth(if (aside) beside else c.maxWidth))
        val pick = ms[1].measure(if (aside) Constraints.fixedWidth(own) else Constraints.fixedWidth(c.maxWidth - 2 * end))
        val gap = 8.dp.roundToPx()
        if (aside) maxOf(row.height, pick.height + gap).let { h -> layout(c.maxWidth, h) { row.place(0, (h - row.height) / 2); pick.place(beside, (h - pick.height) / 2) } }
        else layout(c.maxWidth, row.height + pick.height + gap) { row.place(0, 0); pick.place(end, row.height) }
    }
}

@Composable
private fun Appearance(m: BrowseModel) {
    val theme by m.app.theme.collectAsState()
    val names = listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark).map { stringResource(it) }
    Group(stringResource(R.string.set_theme)) {
        AppPrefs.THEMES.forEachIndexed { i, t -> if (i > 0) GroupSeparator(); Option(names[i], t == theme) { m.app.setTheme(t) } }
    }
    // accent: seven colours, the phone's, a custom one, the playing cover's (5 to a row)
    Group(stringResource(R.string.set_accent)) {
        AccentSwatches(m, Modifier.padding(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 10.dp), 10.dp)
    }
    Caption(stringResource(R.string.accent_note))
    Grounds(m)
}

/** 바탕 and 진하기 (user's card 12-26, [Ground]); was the album wash's switch among 홈·탐색 화면 (user 12-01). */
@Composable
private fun Grounds(m: BrowseModel) {
    val names = mapOf(Ground.PICTURE to R.string.ground_picture, Ground.COLOUR to R.string.ground_colour, Ground.NONE to R.string.ground_none)
    Group(stringResource(R.string.ground)) {
        names.entries.forEachIndexed { i, (g, name) -> if (i > 0) GroupSeparator(); Option(stringResource(name), g == Ground.now) { Ground.set(m.prefs, g) } }
    }
    Caption(stringResource(R.string.ground_note))
    if (Ground.now == Ground.NONE) return
    Group(null) {
        GroupRow(stringResource(R.string.ground_strength), BIcon.SLIDERS, "${Ground.strength}%")
        OneUiSlider(Ground.strength / Ground.FULL.toFloat(), 20, Modifier.padding(horizontal = 4.dp).testTag("ground_strength"), name = stringResource(R.string.ground_strength)) { Ground.setStrength(m.prefs, Math.round(it * Ground.FULL)) }
    }
    Caption(stringResource(R.string.ground_strength_note))
}

/** The accent's ten swatches, five to a row [gap] apart, and the custom one's sliders while it is chosen (테마와 색, the guide's colour card). */
@Composable
internal fun AccentSwatches(m: BrowseModel, modifier: Modifier, gap: Dp) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    val key by m.app.accentKey.collectAsState()
    val rgb by m.app.rgb.collectAsState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        AppPrefs.KEYS.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { k ->
                    val sel = k == key
                    val col = m.app.accent(ctx, look.dark, k, m.coverAccent)
                    Column(Modifier.weight(1f).pressable(Press.ICON, { m.app.setAccent(k) }).testTag("accent:$k").semantics { selected = sel }
                        .padding(vertical = 4.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(44.dp).then(if (sel) Modifier.border(2.2.dp, col, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
                            val wheel = k == "album" && m.coverAccent == 0
                            Box(Modifier.size(36.dp).background(if (wheel) Brush.sweepGradient(listOf(Color(0xFFE92D44), Color(0xFFF2C21F),
                                Color(0xFF28B457), Color(0xFF387AFF), Color(0xFF7B61FF), Color(0xFFE92D44))) else SolidColor(col), CircleShape), contentAlignment = Alignment.Center) {
                                val glyph = when { sel -> BIcon.CHECK; k == "album" -> BIcon.ALBUM; k == "custom" -> BIcon.SLIDERS; else -> null }
                                if (glyph != null) Icon(glyph, Color.White, Modifier.size(20.dp), size = 18f)
                            }
                        }
                        BasicText(stringResource(AppPrefs.LABELS[AppPrefs.KEYS.indexOf(k)]), Modifier.padding(top = 4.dp),
                            style = TextStyle(fontSize = 11.5.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (sel) look.text else look.text2, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (key == "custom") Rgb(rgb) { m.app.setRgb(it) }
    }
}

/** The custom accent (user 12-01 "강조 색상도 rgb 셀렉터 추가"): a swatch with its hex code over red, green and blue sliders. */
@Composable
internal fun Rgb(c: Int, set: (Int) -> Unit) {
    val look = LocalLook.current
    var v by remember { mutableIntStateOf(c) }
    Column(Modifier.padding(top = 14.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).background(Color(v), CircleShape))
            BasicText("#%06X".format(v and 0xFFFFFF), Modifier.padding(start = 12.dp), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = look.text))
        }
        for ((shift, name) in listOf(16 to "R", 8 to "G", 0 to "B")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(name, Modifier.padding(start = 16.dp).size(16.dp), style = TextStyle(fontSize = 13.sp, color = look.text2))
                OneUiSlider(((v shr shift) and 255) / 255f, 255, Modifier.weight(1f), name = name) { x ->
                    v = (v and (255 shl shift).inv()) or ((x * 255).toInt() shl shift) or 0xFF000000.toInt()
                    set(v)
                }
            }
        }
    }
}

@Composable
private fun NavBar(m: BrowseModel) {
    val nav = m.nav
    val places by nav.places.collectAsState()
    val collapses by nav.collapses.collectAsState()
    val left by nav.searchLeft.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf(com.oneuibook.siren.next.browse.StartPage.of(m.prefs)) }
    Group(stringResource(R.string.nav_behavior)) {
        Toggle(BIcon.CHEVRON_UP, stringResource(R.string.nav_collapse), collapses) { nav.setCollapses(it) }
        Toggle(BIcon.LIST, stringResource(R.string.nav_names), Looks.navNames) { Looks.set(m.prefs, Looks.NAV_NAMES, it) }
        // (user 2027-01-02 "cider처럼 pc보기를 끄기 오토 강제로 설정할수 있게", of three rows: "공간 낭비 아닌가? 한줄에 토글로 합치기"; asked where a window can have it)
        LocalPreviewHost.current?.win?.takeIf(com.oneuibook.siren.next.layout.LibraryColumn::offered)?.let { win ->
            PickRow(BIcon.COLUMN, stringResource(R.string.pc_view), stringResource(R.string.pc_view_note), listOf(R.string.pc_view_off, R.string.pc_view_auto, R.string.pc_view_always),
                Looks.pcView(win.displayLong, win.displayShort).ordinal) { Looks.setPcView(m.prefs, com.oneuibook.siren.next.layout.PcView.entries[it]) }
        }
    }
    Caption(stringResource(R.string.nav_collapse_note))
    Group(stringResource(R.string.nav_side)) {
        Option(stringResource(R.string.nav_side_left), left) { nav.setSearchLeft(true) }
        GroupSeparator()
        Option(stringResource(R.string.nav_side_right), !left) { nav.setSearchLeft(false) }
    }
    Caption(stringResource(R.string.nav_side_note))
    Group(stringResource(R.string.start_page)) {
        listOf(R.string.start_home, R.string.start_first, R.string.start_last).forEachIndexed { i, name ->
            if (i > 0) GroupSeparator()
            val v = com.oneuibook.siren.next.browse.StartPage.entries[i]
            Option(stringResource(name), start == v) { start = v; com.oneuibook.siren.next.browse.StartPage.set(m.prefs, v) }
        }
    }
    val up = stringResource(R.string.nav_move_up); val down = stringResource(R.string.nav_move_down); val remove = stringResource(R.string.nav_remove_tab)
    Group(stringResource(R.string.nav_tabs)) {
        places.forEachIndexed { i, k ->
            GroupRow(stringResource(NavTabs.title(k, m.mode)), NavTabs.icon(k, m.mode)) {
                MoveButton(true, i > 0, up) { nav.move(i, -1) }
                MoveButton(false, i < places.size - 1, down) { nav.move(i, 1) }
                val look = LocalLook.current
                Box(Modifier.size(40.dp).semantics { contentDescription = remove }.pressable(Press.ICON, if (places.size > 1) ({ nav.remove(i) }) else null)) {
                    Icon(BIcon.CLOSE, if (places.size > 1) look.accent else look.text3, Modifier.size(40.dp), size = 18f)
                }
            }
        }
    }
    Group(null) {
        if (places.size < NavTabs.MAX) {
            GroupRow(stringResource(R.string.nav_add_tab), BIcon.PLUS, onClick = { adding = !adding })
            if (adding) nav.addable().forEach { k ->
                GroupRow(stringResource(NavTabs.title(k, m.mode)), NavTabs.icon(k, m.mode), onClick = { nav.add(k); adding = false })
            }
        }
        GroupRow(stringResource(R.string.nav_reset), BIcon.REPEAT, onClick = {
            nav.reset(); Looks.set(m.prefs, Looks.NAV_NAMES, true)
            start = com.oneuibook.siren.next.browse.StartPage.HOME; com.oneuibook.siren.next.browse.StartPage.set(m.prefs, start)
        })
    }
    Caption(stringResource(R.string.nav_tabs_note, NavTabs.MAX))
}

/**
 * 3.7.0 S1: 홈·탐색 화면 (route "look_home", the old "content" too): the home's rows on their board, then the browse
 * pages' looks that were on 화면 (titles under the art, the artist page's Apple look).
 */
@Composable
private fun HomeLook(m: BrowseModel, a: BrowseActions, home: HomeBoard) {
    HomeRowsSetting(m, a, home)
    // (old AppearancePage, user 12-02 shelf motion: off puts the titles on the covers of Explore's album and playlist shelves)
    var below by remember { mutableStateOf(Looks.titlesBelow) }
    Group(null) { Toggle(BIcon.ALBUM, stringResource(R.string.shelf_titles_below), below) { below = it; Looks.set(m.prefs, Looks.TITLES_BELOW, it) } }
    Caption(stringResource(R.string.shelf_titles_below_note))
    // (ARTIST_PAGE_PLAN §3: the artist page's photo, logo and colours from Apple Music's public page; off: Spotify's photo)
    var appleArtist by remember { mutableStateOf(Looks.appleArtist) }
    Group(null) { Toggle(BIcon.ARTIST, stringResource(R.string.artist_apple_look), appleArtist) { appleArtist = it; Looks.set(m.prefs, Looks.APPLE_ARTIST, it) } }
    Caption(stringResource(R.string.artist_apple_look_note))
}

/** Playback: scrobbling, how songs follow and stop, and the Spotify app (3.7.0 S1: the player's look went to 플레이어 화면). */
@Composable
private fun Playback(m: BrowseModel) {
    val ctx = LocalContext.current
    Group(null) {
        GroupRow(stringResource(R.string.scrobble), BIcon.RECAP, m.scrobbler.connectedNames() ?: stringResource(R.string.eq_state_off),
            { m.open(Route.Settings("scrobble")) })
    }
    // (UNIFIED_MODE_PLAN §4.2, user 12-13 "스포티-유튭뮤-내기기")
    Group(stringResource(R.string.play_order)) {
        DragOrder(com.oneuibook.siren.next.playback.PlayOrder.of(m.prefs).map { it.prefix },
            name = { stringResource(com.oneuibook.siren.next.browse.sourceName(com.oneuibook.siren.next.state.Source.ofPrefix(it)!!)) },
            moved = { l -> com.oneuibook.siren.next.playback.PlayOrder.set(m.prefs, l.mapNotNull(com.oneuibook.siren.next.state.Source::ofPrefix)) })
    }
    Caption(stringResource(R.string.play_order_note))
    // (old PlaybackPage's listening group, F1 user 12-01: unplugged headphones, calls and prompts)
    Group(stringResource(R.string.grp_listening)) {
        // (old listeningRows order: crossfade, gapless, the pause fade, ReplayGain, then unplug and calls; PORT_PLAN P2)
        ListeningSoundRows(m)
        val P = com.oneuibook.siren.next.local.LocalPlayback
        var unplug by remember { mutableStateOf(m.prefs.getBoolean(P.PREF_UNPLUG, true)) }
        Toggle(BIcon.HEADPHONES, stringResource(R.string.pause_on_unplug), unplug) { unplug = it; m.prefs.edit().putBoolean(P.PREF_UNPLUG, it).apply() }
        var resume by remember { mutableStateOf(m.prefs.getBoolean(P.PREF_RESUME, true)) }
        Toggle(BIcon.PLAY, stringResource(R.string.resume_after_focus), resume) { resume = it; m.prefs.edit().putBoolean(P.PREF_RESUME, it).apply() }
    }
    Caption(stringResource(R.string.listening_note))
    Caption(stringResource(R.string.crossfade_note))
    Caption(stringResource(R.string.rg_note))
    RemoteCardGroup(m)
    Group(null) {
        GroupRow(stringResource(R.string.open_spotify_app), BIcon.LINK, onClick = {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("spotify:")).setPackage("com.spotify.music")) }
        })
    }
}

/** User 12-25: the media card while another device plays and this phone is its remote ([RemoteCard]): its switch. */
@Composable
private fun RemoteCardGroup(m: BrowseModel) {
    val ctx = LocalContext.current
    Group(stringResource(R.string.remote_card_group)) {
        var on by remember { mutableStateOf(m.prefs.getBoolean(com.oneuibook.siren.next.playback.RemoteCard.PREF, true)) }
        Toggle(BIcon.NOTE, stringResource(R.string.remote_card), on) {
            on = it
            m.prefs.edit().putBoolean(com.oneuibook.siren.next.playback.RemoteCard.PREF, it).apply()
            (ctx.applicationContext as? com.oneuibook.siren.next.SirenApp)?.remoteCard?.look()
        }
    }
    Caption(stringResource(R.string.remote_card_note))
}

/**
 * 3.7.0 S1/S4 (user 12-20 "플래토나 재생중 이런건 다 화면 꾸미기로", "선택할때 미리보기 추가"): 플레이어 화면, the player's
 * look in one place under its live preview ([PlayerPreview]): the plateau (face, glow, wave, volume bar, full length,
 * rainbow quality), the 재생 중 strip, the cover change, the unfolded screen's player. Keys unchanged.
 */
@Composable
private fun PlayerLook(m: BrowseModel) {
    Group(stringResource(R.string.set_look_plateau)) {
        // (§3, user's cards 12-20: the plateau's and the strip's surface, one switch)
        var plateauFace by remember { mutableStateOf(Looks.plateauFace) }
        Toggle(BIcon.APPEARANCE, stringResource(R.string.plateau_face), plateauFace) { plateauFace = it; Looks.set(m.prefs, Looks.PLATEAU_FACE, it) }
        // (3.6.3, user 12-20: the face's cover glow, its own switch; only with the face on)
        if (plateauFace) {
            var glow by remember { mutableStateOf(Looks.plateauGlow) }
            Toggle(BIcon.APPEARANCE, stringResource(R.string.plateau_glow), glow) { glow = it; Looks.set(m.prefs, Looks.PLATEAU_GLOW, it) }
        }
        // (now-playing bar §2, user 12-20: the seek bar's wave can be turned off)
        var wave by remember { mutableStateOf(Looks.wave) }
        Toggle(BIcon.WAVE, stringResource(R.string.seek_wave), wave) { wave = it; Looks.set(m.prefs, Looks.WAVE, it) }
        // (3.6.4, user 12-20 "플레이어에 음량바 넣을수 있는 옵션": under the buttons, off at first)
        var volumeBar by remember { mutableStateOf(Looks.volumeBar) }
        Toggle(BIcon.WAVE, stringResource(R.string.volume_bar), volumeBar) { volumeBar = it; Looks.set(m.prefs, Looks.VOLUME_BAR, it) }
        var total by remember { mutableStateOf(Looks.showTotal) }
        Toggle(BIcon.CLOCK, stringResource(R.string.show_total), total) { total = it; Looks.set(m.prefs, Looks.SHOW_TOTAL, it) }
        // (old Sound page, user 12-02 "심심하니 무지개 옵션으로": the player's quality text in moving rainbow letters; was on 소리)
        var rainbow by remember { mutableStateOf(Looks.rainbow) }
        Toggle(BIcon.WAVE, stringResource(R.string.badge_rainbow), rainbow) { rainbow = it; Looks.set(m.prefs, Looks.RAINBOW, it) }
    }
    Caption(stringResource(R.string.plateau_face_note))
    // (now-playing bar §1, user's card 12-20 02:27 KST: the 재생 중 strip, auto / always on / always off)
    var strip by remember { mutableStateOf(Looks.strip) }
    Group(stringResource(R.string.now_strip)) {
        listOf(com.oneuibook.siren.next.layout.StripShow.AUTO to R.string.now_strip_auto, com.oneuibook.siren.next.layout.StripShow.ON to R.string.now_strip_on,
            com.oneuibook.siren.next.layout.StripShow.OFF to R.string.now_strip_off).forEachIndexed { i, (k, name) ->
            if (i > 0) GroupSeparator()
            Option(stringResource(name), strip == k) { strip = k; Looks.setStrip(m.prefs, k) }
        }
    }
    Caption(stringResource(R.string.now_strip_note))
    // (user's card 12-26 14:24 KST: what the cover stands as)
    Group(stringResource(R.string.cover_look)) {
        CoverLook.entries.forEachIndexed { i, k ->
            if (i > 0) GroupSeparator()
            Option(stringResource(com.oneuibook.siren.next.ui.coverLookName(k)), Looks.coverLook == k) { Looks.setCoverLook(m.prefs, k) }
        }
    }
    if (Looks.coverLook == CoverLook.LP) Group(null) {
        Toggle(BIcon.ALBUM, stringResource(R.string.cover_spin), Looks.coverSpin) { Looks.set(m.prefs, Looks.COVER_SPIN, it) }
    }
    Caption(stringResource(R.string.cover_look_note))
    // (2.8.0, user's cards 12-13 02:39 KST: the cover's change on a song change, by itself and by ⏭ ⏮)
    Group(null) {
        GroupRow(stringResource(R.string.art_change), BIcon.ALBUM,
            stringResource(com.oneuibook.siren.next.ui.artChangeName(Looks.artChangeAuto)) + " · " + stringResource(com.oneuibook.siren.next.ui.artChangeName(Looks.artChangeButton)),
            { m.open(Route.Settings("art_change")) })
    }
    // (b32, user "여기서 열면 스플릿뷰일지 전체화면일지 옵션 토글로 주자": a player opened on the cover screen, unfolded)
    var unfold by remember { mutableStateOf(m.prefs.getString(com.oneuibook.siren.next.UNFOLD_PLAYER, com.oneuibook.siren.next.UNFOLD_SPLIT)) }
    Group(stringResource(R.string.set_unfold_player)) {
        listOf(com.oneuibook.siren.next.UNFOLD_SPLIT to R.string.unfold_split, com.oneuibook.siren.next.UNFOLD_FULL to R.string.unfold_full).forEachIndexed { i, (k, name) ->
            if (i > 0) GroupSeparator()
            Option(stringResource(name), unfold == k) { unfold = k; m.prefs.edit().putString(com.oneuibook.siren.next.UNFOLD_PLAYER, k).apply() }
        }
    }
    // (user 12-13 "폴드에서도 가사, 곡정보, 다음재생 누를때 자동확장 이거 옵션으로": off as it was)
    var panelExpand by remember { mutableStateOf(Looks.panelExpand) }
    // (a tablet as wide as the library's column needs has no player beside the pages to widen; what is set stays)
    if (com.oneuibook.siren.next.browse.LocalWin.current?.tablet != true) {
        Group(null) { Toggle(BIcon.SIDEBAR, stringResource(R.string.panel_expand), panelExpand) { panelExpand = it; Looks.set(m.prefs, Looks.PANEL_EXPAND, it) } }
        Caption(stringResource(R.string.panel_expand_note))
    }
    // (3.16.0, docs/UNIFIED_GAPS_PLAN.md 5.3: on, also for those who are not signed in there)
    var infoYtm by remember { mutableStateOf(Looks.infoYtm) }
    Group(null) { Toggle(BIcon.INFO, stringResource(R.string.info_ytm), infoYtm) { infoYtm = it; Looks.set(m.prefs, Looks.INFO_YTM, it) } }
    Caption(stringResource(R.string.info_ytm_note))
}

/** 3.7.0 S1: 커버와 영상: Spotify Canvas, Apple Music's moving covers, the clip's place and its ambient (were on 재생). */
@Composable
private fun CoverLook(m: BrowseModel) {
    VideoGroup()
    CanvasGroup(m)
    CanvasAmbientGroup(m)
}

/**
 * 2.8.0 (plan §5): 곡 전환 애니메이션, two groups of choices as the Canvas group: the change that comes by itself, and
 * the one the player's ⏭ ⏮ make; a swipe always slides.
 */
@Composable
private fun ArtChangePage(m: BrowseModel) {
    // (user 12-13 "애니메이션 데모 추가": a tap on a style plays it here on two sample covers; a tap on them plays it again)
    var demoStyle by remember { mutableStateOf(Looks.artChangeAuto) }
    var demoPlay by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
        com.oneuibook.siren.next.ui.ArtChangeDemoStage(demoStyle, Looks.artChangePool, demoPlay,
            modifier = Modifier.pressable(com.oneuibook.siren.next.browse.Press.BUTTON, { demoPlay++ }, stringResource(R.string.a11y_play), tip = stringResource(R.string.a11y_play)))
    }
    Caption(stringResource(R.string.art_change_demo_hint))
    for (button in listOf(false, true)) {
        val choices = if (button) com.oneuibook.siren.next.ui.ArtChange.BUTTON else com.oneuibook.siren.next.ui.ArtChange.AUTO
        var cur by remember { mutableStateOf(if (button) Looks.artChangeButton else Looks.artChangeAuto) }
        Group(stringResource(if (button) R.string.art_change_button else R.string.art_change_auto)) {
            choices.forEachIndexed { i, st ->
                if (i > 0) GroupSeparator()
                Option(stringResource(com.oneuibook.siren.next.ui.artChangeName(st)), cur == st) { cur = st; Looks.setArtChange(m.prefs, button, st); demoStyle = st; demoPlay++ }
            }
        }
    }
    // (user 12-13 "랜덤모드 추가(토글로 넣고 빼기)": random's pool, one switch per style, while either setting is on random;
    // the last one in cannot be taken out)
    if (Looks.artChangeAuto == com.oneuibook.siren.next.ui.ArtChange.Style.RANDOM || Looks.artChangeButton == com.oneuibook.siren.next.ui.ArtChange.Style.RANDOM) {
        val pool = Looks.artChangePool
        Group(stringResource(R.string.art_change_pool)) {
            com.oneuibook.siren.next.ui.ArtChange.POOL.forEachIndexed { i, st ->
                if (i > 0) GroupSeparator()
                GroupRow(stringResource(com.oneuibook.siren.next.ui.artChangeName(st)), null, onClick = { demoStyle = st; demoPlay++ }) {
                    OneUiSwitch(st in pool) { on -> Looks.setArtChangePool(m.prefs, st, on) }
                }
            }
        }
    }
    Caption(stringResource(R.string.art_change_note))
}

@Composable
private fun Storage(m: BrowseModel, a: BrowseActions) {
    val ctx = LocalContext.current
    val dir = Images.dir ?: File(ctx.cacheDir, "browse_img")
    var size by remember { mutableStateOf(sizeOf(dir)) }
    val cleared = stringResource(R.string.cleared)
    Group(stringResource(R.string.image_cache)) {
        GroupRow(stringResource(R.string.cache_size), BIcon.STORAGE, size)
        GroupRow(stringResource(R.string.clear_cache), BIcon.CLOSE, onClick = {
            dir.listFiles()?.forEach { it.delete() }
            Images.clearMemory()
            size = sizeOf(dir)
            Toast.makeText(ctx, cleared, Toast.LENGTH_SHORT).show()
        })
    }
    // (3.2.0 C5, docs/CUSTOM_MOTION_PLAN.md 3.5: the user's own moving covers, each with its remove)
    MyMotionGroup()
    // (old storage page: the liked songs made ready ahead, P5)
    PregenGroup(m)
    ArtistKeepGroup(m)
    BackupGroup(m, a)
}

private fun sizeOf(d: File): String {
    val b = d.listFiles()?.sumOf { it.length() } ?: 0L
    return if (b < 1024 * 1024) "%d KB".format(b / 1024) else "%.1f MB".format(b / (1024.0 * 1024.0))
}

@Composable
private fun About(m: BrowseModel) {
    val ctx = LocalContext.current
    val act = ctx as? Activity
    Group(null) {
        GroupRow(stringResource(R.string.version), BIcon.INFO, BuildConfig.VERSION_NAME)
        GroupRow(stringResource(R.string.core_version), BIcon.SETTINGS, com.oneuibook.siren.next.core.Core.version)
    }
    val loading = stringResource(R.string.loading)
    val failed = stringResource(R.string.upd_failed); val latest = stringResource(R.string.upd_latest)
    Group(stringResource(R.string.upd_group)) {
        var state by remember { mutableStateOf(BuildConfig.VERSION_NAME) }
        GroupRow(stringResource(R.string.upd_check), BIcon.DOWNLOAD, state, {
            state = loading
            Updater.check { r, err ->
                Updater.known = r
                state = when { err != null -> failed; r == null -> latest; else -> ctx.getString(R.string.upd_available, r.version) }
                if (r != null && act != null) offer(act, r)
            }
        })
        var auto by remember { mutableStateOf(m.prefs.getBoolean(Updater.PREF_AUTO, true)) }
        Toggle(BIcon.CLOCK, stringResource(R.string.upd_auto), auto) { auto = it; m.prefs.edit().putBoolean(Updater.PREF_AUTO, it).apply(); UpdateNotice.schedule(ctx) }
        // (user 12-22: a newer version told by a notification; the phone's own switch for Siren's notifications is only
        // pointed at, never asked about)
        if (auto) {
            var notify by remember { mutableStateOf(m.prefs.getBoolean(UpdateNotice.PREF, true)) }
            Toggle(BIcon.NOTE, stringResource(R.string.upd_notify), notify) { notify = it; m.prefs.edit().putBoolean(UpdateNotice.PREF, it).apply(); UpdateNotice.schedule(ctx) }
            var blocked by remember { mutableStateOf(UpdateNotice.blocked(ctx)) }
            androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { blocked = UpdateNotice.blocked(ctx); onPauseOrDispose { } }
            if (notify && blocked) GroupRow(stringResource(R.string.upd_notify_off), BIcon.INFO, stringResource(R.string.upd_notify_off_open), {
                runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }
            })
        }
    }
    Group(null) { GroupRow(stringResource(R.string.licenses), BIcon.LIST, onClick = { m.open(Route.Settings("licenses")) }) }
    Caption(stringResource(R.string.about_note))
}

/** "Spotify로 보내기" (old Settings sync group, PORT_PLAN 3.3): the switch, "지금 보내기" with how many wait, the note. */
@Composable
private fun SyncGroup(m: BrowseModel, sync: com.oneuibook.siren.next.spotify.SpotifySync) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(sync.enabled()) }
    var tick by remember { mutableIntStateOf(0) }
    Group(stringResource(R.string.sync_group)) {
        Toggle(BIcon.HEART, stringResource(R.string.sync_toggle), on) {
            on = it
            m.prefs.edit().putBoolean(com.oneuibook.siren.next.spotify.SpotifySync.PREF, it).apply()
            if (it) sync.backfillAsync(); tick++
        }
        if (on) {
            val snap = remember(tick) { sync.snapshot() }
            val waiting = snap.pending()
            val count = if (waiting > 0) stringResource(R.string.sync_waiting, waiting) else stringResource(R.string.sync_nothing)
            // (roadmap P2: when it last went, or why the last send stopped while songs still wait)
            val last = when {
                waiting > 0 && snap.lastError.isNotEmpty() -> stringResource(R.string.sync_last_failed, when {
                    snap.lastError == "429" -> stringResource(R.string.sync_err_wait)
                    snap.lastError == "scope" -> stringResource(R.string.sync_err_login)
                    snap.lastError == com.oneuibook.siren.next.spotify.SpotifySync.REFUSED -> stringResource(R.string.sync_err_refused)
                    snap.lastError.all { it.isDigit() } -> stringResource(R.string.sync_err_code, snap.lastError)
                    else -> stringResource(R.string.sync_err_network)
                })
                snap.lastSent > 0 -> stringResource(R.string.sync_last_sent,
                    android.text.format.DateUtils.getRelativeTimeSpanString(snap.lastSent).toString())
                else -> null
            }
            GroupSeparator()
            GroupRow(stringResource(R.string.sync_now), BIcon.LINK, if (last != null) "$count · $last" else count, {
                    sync.flushAsync { r ->
                        val msg = when (r.error) {
                            "login" -> ctx.getString(R.string.login_needed)
                            "429" -> {
                                // (how long Spotify's own Retry-After still holds: minutes, or hours past an hour)
                                val min = maxOf(1L, (m.spotify.browseWaitMs() + 59_999) / 60_000)
                                ctx.getString(R.string.sync_wait, if (min < 60) ctx.getString(R.string.sync_wait_min, min.toInt())
                                    else ctx.getString(R.string.sync_wait_hours, Math.round(min / 60.0).toInt()))
                            }
                            "scope" -> ctx.getString(R.string.pl_relogin_scope)
                            "busy" -> ctx.getString(R.string.sync_busy)
                            else -> ctx.getString(R.string.sync_sent, r.sent, r.left)
                        }
                        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                        tick++
                    }
                })
        }
    }
    Caption(stringResource(R.string.sync_note, com.oneuibook.siren.next.spotify.SpotifySync.THRESHOLD))
}

/**
 * 3.2.0 C5 (docs/CUSTOM_MOTION_PLAN.md 3.5): "내 움직이는 커버": every song and album with one of the user's own videos,
 * its shape and size, a ✕ that takes it off (its file goes once nothing uses it), and the total. Canvas's "보관한 영상"
 * clearing never touches these.
 */
@Composable
private fun MyMotionGroup() {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as? com.oneuibook.siren.next.SirenApp ?: return
    val store = app.myMotion
    val changes by store.changes.collectAsState()
    val list = remember(changes) { store.list() }
    val total = remember(changes) { store.bytes() + store.photoBytes() }
    val look = com.oneuibook.siren.next.browse.LocalLook.current
    val removed = stringResource(R.string.my_motion_removed)
    Group(stringResource(R.string.my_motion_settings)) {
        if (list.isEmpty()) GroupRow(stringResource(R.string.my_motion_settings_empty), BIcon.VIDEO)
        list.forEachIndexed { i, e ->
            if (i > 0) GroupSeparator()
            // (3.3.0 E6: photos and videos, each with its shape)
            val shape = stringResource(when (e.photo) {
                com.oneuibook.siren.next.art.MyCoverGate.Shape.SQUARE -> R.string.my_cover_shape_photo_square
                com.oneuibook.siren.next.art.MyCoverGate.Shape.TALL -> R.string.my_cover_shape_photo_tall
                com.oneuibook.siren.next.art.MyCoverGate.Shape.WIDE -> R.string.my_cover_shape_photo_wide
                null -> if (e.shape == com.oneuibook.siren.next.art.MyMotionGate.Shape.SQUARE) R.string.my_cover_shape_video_square else R.string.my_cover_shape_video_tall
            })
            val kind = stringResource(if (e.album) R.string.my_motion_kind_album else R.string.my_motion_kind_song, shape, sizeText(e.bytes))
            GroupRow(e.label.ifEmpty { kind }, if (e.album) BIcon.ALBUM else BIcon.NOTE, if (e.label.isEmpty()) null else kind, trailing = {
                com.oneuibook.siren.next.browse.Icon(BIcon.CLOSE, look.text2, Modifier.size(40.dp).testTag("my_motion_remove:" + e.key)
                    .pressable(com.oneuibook.siren.next.browse.Press.ICON, {
                        store.remove(e.key)
                        Toast.makeText(ctx, removed, Toast.LENGTH_SHORT).show()
                    }), size = 16f)
            })
        }
        if (list.isNotEmpty()) { GroupSeparator(); GroupRow(stringResource(R.string.my_motion_settings_total), BIcon.STORAGE, sizeText(total)) }
    }
    Caption(stringResource(R.string.my_motion_settings_note))
}

/** YouTube songs that are videos (docs/VIDEO_PLAN.md 6): off / Wi-Fi only / always. */
@Composable
private fun VideoGroup() {
    val videos = (LocalContext.current.applicationContext as? com.oneuibook.siren.next.SirenApp)?.videos ?: return
    Group(stringResource(R.string.video_setting)) {
        listOf(com.oneuibook.siren.next.playback.SongVideos.Mode.OFF to R.string.video_off, com.oneuibook.siren.next.playback.SongVideos.Mode.WIFI to R.string.video_wifi,
            com.oneuibook.siren.next.playback.SongVideos.Mode.ALWAYS to R.string.video_always).forEachIndexed { i, (k, name) ->
            if (i > 0) GroupSeparator()
            Option(stringResource(name), videos.mode == k) { videos.choose(k) }
        }
    }
    Caption(stringResource(R.string.video_note))
}

/** Spotify Canvas (docs/CANVAS_PLAN.md 6): off / Wi-Fi only / always, then the videos kept and their clearing. */
@Composable
private fun CanvasGroup(m: BrowseModel) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as? com.oneuibook.siren.next.SirenApp
    var mode by remember { mutableStateOf(Looks.canvas) }
    var bytes by remember { mutableStateOf(-1L) }
    androidx.compose.runtime.LaunchedEffect(bytes) { if (bytes < 0) bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { (app?.canvas?.bytes() ?: 0L) + (app?.motion?.bytes() ?: 0L) }.getOrNull() ?: 0L } }
    val cleared = stringResource(R.string.cleared)
    Group(stringResource(R.string.canvas_setting)) {
        listOf(com.oneuibook.siren.next.art.CanvasStore.Mode.OFF to R.string.canvas_off, com.oneuibook.siren.next.art.CanvasStore.Mode.WIFI to R.string.canvas_wifi,
            com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS to R.string.canvas_always).forEachIndexed { i, (k, name) ->
            if (i > 0) GroupSeparator()
            Option(stringResource(name), mode == k) { mode = k; Looks.setCanvas(m.prefs, k) }
        }
        GroupSeparator()
        GroupRow(stringResource(R.string.canvas_saved), BIcon.VIDEO, if (bytes < 0) "…" else sizeText(bytes), {
            app?.canvas?.clear()
            app?.motion?.clear()
            bytes = -1L
            Toast.makeText(ctx, cleared, Toast.LENGTH_SHORT).show()
        })
    }
    Caption(stringResource(R.string.canvas_note))
    // (2.5.2 M1–M6: Apple Music's moving album covers where a song has no Canvas, under Canvas's own off / Wi-Fi rule)
    var appleMotion by remember { mutableStateOf(Looks.appleMotion) }
    // (b83 item 4, user 12-12: Apple's moving cover where a Canvas exists too; user 12-13 "위치는 캔버스 설정 안으로
    // 옮기고": here beside the moving covers' own switch, out of the main page's test group)
    var motionFirst by remember { mutableStateOf(Looks.motionFirst) }
    Group(null) {
        Toggle(BIcon.VIDEO, stringResource(R.string.apple_motion), appleMotion) { appleMotion = it; Looks.set(m.prefs, Looks.APPLE_MOTION, it) }
        GroupSeparator()
        Toggle(BIcon.VIDEO, stringResource(R.string.motion_over_canvas), motionFirst) { motionFirst = it; Looks.set(m.prefs, Looks.MOTION_FIRST, it) }
    }
    Caption(stringResource(R.string.apple_motion_note))
    // (2.5.0 V1/V2: where the clip's picture stands above the plateau, the cover screen / phone and the main screen apart)
    Group(stringResource(R.string.canvas_pos)) {
        for (main in listOf(false, true)) {
            if (main) GroupSeparator()
            var pc by remember { mutableIntStateOf(if (main) Looks.canvasPosMain else Looks.canvasPosCover) }
            GroupRow(stringResource(if (main) R.string.canvas_pos_main else R.string.canvas_pos_cover), BIcon.VIDEO, "$pc %")
            OneUiSlider(pc / 100f, 20, Modifier.padding(horizontal = 4.dp), name = stringResource(if (main) R.string.canvas_pos_main else R.string.canvas_pos_cover)) { t ->
                pc = Math.round(t * 20) * 5
                Looks.setCanvasPos(m.prefs, main, pc)
            }
        }
    }
    Caption(stringResource(R.string.canvas_pos_note))
}

private fun sizeText(b: Long) = if (b < 1024 * 1024) "%d KB".format(b / 1024) else "%.1f MB".format(b / (1024.0 * 1024.0))

/** Debug: can this phone's output be switched from Siren (permission, what the system lists), and what the last switch did. */
@Composable
private fun OutputProbeRow(routes: com.oneuibook.siren.next.output.LocalRoutes) {
    val ctx = LocalContext.current
    routes.now.collectAsState().value
    val state = when {
        Build.VERSION.SDK_INT < 34 -> stringResource(R.string.output_probe_old)
        routes.needsPermission -> stringResource(R.string.output_probe_permission)
        !routes.switches -> stringResource(R.string.output_probe_blocked)
        else -> stringResource(R.string.output_probe_ready, routes.now.value.routes.size)
    }
    val last = when (routes.lastMoved) {
        null -> ""
        true -> " · " + stringResource(R.string.output_probe_moved)
        false -> " · " + stringResource(R.string.output_probe_failed)
    }
    GroupRow(stringResource(R.string.output_probe), BIcon.HEADPHONES, state + last, {
        if (routes.needsPermission) runCatching {
            (ctx as? Activity)?.requestPermissions(com.oneuibook.siren.next.output.SystemRoutes.PERMISSIONS, com.oneuibook.siren.next.output.LocalRoutes.REQUEST)
        } else routes.read()
    })
}
