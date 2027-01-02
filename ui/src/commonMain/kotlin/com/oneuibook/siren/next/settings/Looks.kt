package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.layout.FullControls
import com.oneuibook.siren.next.layout.PcView
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.ui.ArtChange

/**
 * Settings switches the player and the pages read while they draw (PORT_PLAN P1), under the old app's keys so a settings
 * backup keeps them: the full length instead of the time left (old NowPlaying showTotal), the quality line's rainbow
 * (old PREF_BADGE_RAINBOW), the shelves' titles under the artwork (old ShelfMotion.PREF). The app reads them at start.
 */
object Looks {
    const val SHOW_TOTAL = "show_total"
    const val RAINBOW = "badge_rainbow"
    const val TITLES_BELOW = "shelf_titles_below"
    /** The artist page's photo, logo and colours from Apple Music's public page (ARTIST_PAGE_PLAN §3; off: Spotify's photo). */
    const val APPLE_ARTIST = "artist_apple_look"
    /** 2.5.2 M1–M6: Apple Music's moving album covers where a song has no Canvas (with Canvas's own off / Wi-Fi rule). */
    const val APPLE_MOTION = "apple_motion"
    /** b83 item 4 (Settings > 콘텐츠 > Canvas since 2.8.7; was the main page's test group): the moving cover asked for and shown even where a Canvas exists. */
    const val MOTION_FIRST = "motion_over_canvas"
    /** User 12-13 "폴드에서도 가사, 곡정보, 다음재생 누를때 자동확장 이거 옵션으로": the split player takes the whole window when one of them is opened. */
    const val PANEL_EXPAND = "panel_expand"
    /** Settings > 하단바 > PC 보기 ([PcView.key]). (Not "pc_…": those are the PC app's own, which a phone's backup leaves out.) */
    const val PC_VIEW = "column_view"
    /** The switch foldables had for it until 2027-01-02: on is [PcView.AUTO]. Read where nothing has been chosen since, a backup's too; never written. */
    const val FOLD_COLUMN = "fold_column"
    /** The song info of a Spotify song or a file on the device is filled from the same song on YouTube Music too (3.16.0). */
    const val INFO_YTM = "info_ytm"

    var showTotal by mutableStateOf(false)
        private set
    /** What [SHOW_TOTAL] is until the user sets it: off on the phone; the PC has always shown the whole length, and sets this before [load]. */
    var totalAtFirst = false
    /** 3.6.0 (user 12-20 "무지개 음질표시 기본 설정으로"): on until it is switched off; was off. */
    var rainbow by mutableStateOf(RAINBOW_DEFAULT)
        private set
    var titlesBelow by mutableStateOf(true)
        private set
    var appleArtist by mutableStateOf(true)
        private set
    var appleMotion by mutableStateOf(true)
        private set
    var motionFirst by mutableStateOf(false)
        private set
    var panelExpand by mutableStateOf(false)
        private set
    /** The user's choice; null: none yet since there is one ([pcView]). */
    private var pcPicked by mutableStateOf<PcView?>(null)
    /** What holds on a display of these sides, dp. */
    fun pcView(displayLong: Float, displayShort: Float): PcView = pcPicked ?: PcView.before(displayLong, displayShort)
    fun setPcView(p: SharedPreferences, view: PcView) { p.edit().putString(PC_VIEW, view.key).remove(FOLD_COLUMN).apply(); pcPicked = view }
    var infoYtm by mutableStateOf(true)
        private set
    /** Now-playing bar §2 (user 12-20 "재생바 물결효과도 끌수 있게"): the seek bar's wave while a song plays; off, the bar is flat. */
    const val WAVE = "seek_wave"
    var wave by mutableStateOf(true)
        private set
    /**
     * Now-playing bar §3 (user's cards 12-20 02:40 KST "가: 판만 끔", 02:55 KST "바의 판도 같이 끔"): the plateau's and the
     * 재생 중 strip's surface, one switch; off, their rows stay where they are over the mirror.
     */
    const val PLATEAU_FACE = "plateau_face"
    var plateauFace by mutableStateOf(PLATEAU_FACE_DEFAULT)
        private set
    /**
     * 3.6.3 (user 12-20 "플래토 안에 앨범커버 글로우를 토글로 만들자. 그래서 구려보였던걸지도"): the face's cover-colour lights
     * (and the strip's cover wash); off, the face is the plain dark (light) card with a little of the cover's colour. On at
     * first: the face as it was.
     */
    const val PLATEAU_GLOW = "plateau_glow"
    var plateauGlow by mutableStateOf(true)
        private set
    /** What the player's cover is where it stands: itself, a record or a framed print (user's card 12-26 14:24 KST). */
    const val COVER_LOOK = "cover_look"
    var coverLook by mutableStateOf(CoverLook.FULL)
        private set
    /** The record turns while its song plays. */
    const val COVER_SPIN = "cover_spin"
    var coverSpin by mutableStateOf(true)
        private set

    /** The player over a whole window on its side, the PC's and the tablet's ([com.oneuibook.siren.next.layout.FullPlayer]; user 2027-01-02): where its controls stand, ... */
    const val FULL_CONTROLS = "full_controls"
    var fullControls by mutableStateOf(FullControls.DEFAULT)
        private set
    /** ... whether they go once nobody has touched anything for a while ("아니 보여야지...": off at first), ... */
    const val FULL_HIDE = "full_hide_idle"
    var fullHide by mutableStateOf(false)
        private set
    /** ... and whether the cover stands in the middle while neither the lyrics nor the queue is beside it, off at first. */
    const val FULL_CENTRE = "full_centre_alone"
    var fullCentre by mutableStateOf(false)
        private set

    fun setFullControls(p: SharedPreferences, at: FullControls) {
        p.edit().putString(FULL_CONTROLS, at.key).apply()
        fullControls = at
    }

    fun setCoverLook(p: SharedPreferences, look: CoverLook) {
        p.edit().putString(COVER_LOOK, look.key).apply()
        coverLook = look
    }
    /**
     * 3.6.4 (user 12-20 "플레이어에 음량바 넣을수 있는 옵션"): the volume bar under the plateau's buttons (phone-shaped and
     * unfolded cards), off at first (the old rule: no volume).
     */
    const val VOLUME_BAR = "player_volume"
    var volumeBar by mutableStateOf(false)
        private set
    /** The names under the bottom bar's icons (user 12-26 "소소한것도 추가"); off, the bar is as high as before and still read out by name. */
    const val NAV_NAMES = "nav_names"
    var navNames by mutableStateOf(true)
        private set
    /** The short vibration of a touch ([com.oneuibook.siren.next.ui.Haptics]); the phone's own setting comes before it. */
    const val HAPTICS = "haptics"
    var haptics by mutableStateOf(true)
        private set
    /** 3.6.0 (user 12-20 "플래토 끄기 기본 설정으로"): the face off until it is switched on; was on. */
    const val PLATEAU_FACE_DEFAULT = false
    const val RAINBOW_DEFAULT = true
    /** Now-playing bar §1 (user's card 12-20 02:27 KST): the 재생 중 strip, auto / always on / always off. */
    const val STRIP = "now_strip"
    var strip by mutableStateOf(com.oneuibook.siren.next.layout.StripShow.DEFAULT)
        private set

    fun setStrip(p: SharedPreferences, v: com.oneuibook.siren.next.layout.StripShow) {
        p.edit().putString(STRIP, v.key).apply()
        strip = v
    }

    /**
     * The right-hand time of the plateau and the collapsed bar: the full length with the switch on, else the time left
     * (0.0.9 check 4, user: the switch worked on the plateau but not on the bottom bar).
     */
    fun endTime(durMs: Long, posMs: Long, clock: (Long) -> String, total: Boolean = showTotal): String =
        if (total) clock(durMs) else "-" + clock((durMs - posMs).coerceAtLeast(0))

    /** Spotify Canvas: off, fetched on Wi-Fi only (default), or always (docs/CANVAS_PLAN.md 6). */
    var canvas by mutableStateOf(com.oneuibook.siren.next.art.CanvasStore.DEFAULT)
        private set

    fun setCanvas(p: SharedPreferences, m: com.oneuibook.siren.next.art.CanvasStore.Mode) {
        p.edit().putString(com.oneuibook.siren.next.art.CanvasStore.PREF, m.key).apply()
        canvas = m
    }

    /**
     * 2.5.0 V1/V2 (user "이 위치배분 문제를 앱내 설정값으로"): where a Canvas clip's picture stands in the open space above
     * the plateau, % from the top: the cover screen and phones, and the main screens (CanvasFit.shift).
     */
    const val CANVAS_POS_COVER = "canvas_pos_cover"
    const val CANVAS_POS_MAIN = "canvas_pos_main"
    var canvasPosCover by mutableStateOf(Math.round(com.oneuibook.siren.next.layout.CanvasFit.POS_COVER * 100))
        private set
    var canvasPosMain by mutableStateOf(Math.round(com.oneuibook.siren.next.layout.CanvasFit.POS_MAIN * 100))
        private set

    fun setCanvasPos(p: SharedPreferences, main: Boolean, percent: Int) {
        val v = percent.coerceIn(0, 100)
        p.edit().putInt(if (main) CANVAS_POS_MAIN else CANVAS_POS_COVER, v).apply()
        if (main) canvasPosMain = v else canvasPosCover = v
    }

    /**
     * 2.8.0 (user's cards 12-13 02:39 KST "둘을 따로 설정"): the cover's change when the song changes by itself, and when
     * the player's ⏭ ⏮ change it (ui/ArtChange). Defaults as before: the dissolve, and the slide.
     */
    const val ART_CHANGE_AUTO = "art_change_auto"
    const val ART_CHANGE_BUTTON = "art_change_button"
    var artChangeAuto by mutableStateOf(ArtChange.AUTO_DEFAULT)
        private set
    var artChangeButton by mutableStateOf(ArtChange.BUTTON_DEFAULT)
        private set
    /** Random's pool (user 12-13 "토글로 넣고 빼기"): the styles it takes from, all at first. */
    const val ART_CHANGE_POOL = "art_change_pool"
    var artChangePool by mutableStateOf(ArtChange.POOL.toSet())
        private set

    fun setArtChangePool(p: SharedPreferences, style: ArtChange.Style, on: Boolean) {
        artChangePool = ArtChange.toggled(artChangePool, style, on)
        p.edit().putString(ART_CHANGE_POOL, ArtChange.poolKeys(artChangePool)).apply()
    }

    fun setArtChange(p: SharedPreferences, button: Boolean, style: ArtChange.Style) {
        val v = if (button) ArtChange.Style.of(style.key, ArtChange.BUTTON_DEFAULT, ArtChange.BUTTON) else ArtChange.Style.of(style.key, ArtChange.AUTO_DEFAULT, ArtChange.AUTO)
        p.edit().putString(if (button) ART_CHANGE_BUTTON else ART_CHANGE_AUTO, v.key).apply()
        if (button) artChangeButton = v else artChangeAuto = v
    }

    fun load(p: SharedPreferences) {
        Ground.load(p)
        artChangeAuto = ArtChange.Style.of(p.getString(ART_CHANGE_AUTO, null), ArtChange.AUTO_DEFAULT, ArtChange.AUTO)
        artChangeButton = ArtChange.Style.of(p.getString(ART_CHANGE_BUTTON, null), ArtChange.BUTTON_DEFAULT, ArtChange.BUTTON)
        artChangePool = ArtChange.poolOf(p.getString(ART_CHANGE_POOL, null))
        canvasPosCover = p.getInt(CANVAS_POS_COVER, Math.round(com.oneuibook.siren.next.layout.CanvasFit.POS_COVER * 100)).coerceIn(0, 100)
        canvasPosMain = p.getInt(CANVAS_POS_MAIN, Math.round(com.oneuibook.siren.next.layout.CanvasFit.POS_MAIN * 100)).coerceIn(0, 100)
        canvas = com.oneuibook.siren.next.art.CanvasStore.Mode.of(p.getString(com.oneuibook.siren.next.art.CanvasStore.PREF, null))
        showTotal = p.getBoolean(SHOW_TOTAL, totalAtFirst)
        rainbow = p.getBoolean(RAINBOW, RAINBOW_DEFAULT)
        titlesBelow = p.getBoolean(TITLES_BELOW, true)
        appleArtist = p.getBoolean(APPLE_ARTIST, true)
        appleMotion = p.getBoolean(APPLE_MOTION, true)
        motionFirst = p.getBoolean(MOTION_FIRST, false)
        panelExpand = p.getBoolean(PANEL_EXPAND, false)
        pcPicked = PcView.of(p.getString(PC_VIEW, null)) ?: if (p.getBoolean(FOLD_COLUMN, false)) PcView.AUTO else null
        infoYtm = p.getBoolean(INFO_YTM, true)
        wave = p.getBoolean(WAVE, true)
        plateauFace = p.getBoolean(PLATEAU_FACE, PLATEAU_FACE_DEFAULT)
        plateauGlow = p.getBoolean(PLATEAU_GLOW, true)
        volumeBar = p.getBoolean(VOLUME_BAR, false)
        navNames = p.getBoolean(NAV_NAMES, true)
        haptics = p.getBoolean(HAPTICS, true)
        coverLook = CoverLook.of(p.getString(COVER_LOOK, null))
        coverSpin = p.getBoolean(COVER_SPIN, true)
        fullControls = FullControls.of(p.getString(FULL_CONTROLS, null))
        fullHide = p.getBoolean(FULL_HIDE, false)
        fullCentre = p.getBoolean(FULL_CENTRE, false)
        strip = com.oneuibook.siren.next.layout.StripShow.of(p.getString(STRIP, null))
    }

    fun set(p: SharedPreferences, key: String, on: Boolean) {
        p.edit().putBoolean(key, on).apply()
        when (key) { SHOW_TOTAL -> showTotal = on; RAINBOW -> rainbow = on; TITLES_BELOW -> titlesBelow = on; APPLE_ARTIST -> appleArtist = on; APPLE_MOTION -> appleMotion = on; MOTION_FIRST -> motionFirst = on; PANEL_EXPAND -> panelExpand = on; INFO_YTM -> infoYtm = on; WAVE -> wave = on; PLATEAU_FACE -> plateauFace = on; PLATEAU_GLOW -> plateauGlow = on; VOLUME_BAR -> volumeBar = on; NAV_NAMES -> navNames = on; HAPTICS -> haptics = on; COVER_SPIN -> coverSpin = on; FULL_HIDE -> fullHide = on; FULL_CENTRE -> fullCentre = on }
    }
}
