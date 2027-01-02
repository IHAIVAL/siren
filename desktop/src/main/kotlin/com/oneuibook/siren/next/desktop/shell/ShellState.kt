package com.oneuibook.siren.next.desktop.shell

import android.content.SharedPreferences
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import com.oneuibook.siren.next.browse.Keeps
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Curves
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.design.Way
import com.oneuibook.siren.next.look.WindowGround
import com.oneuibook.siren.next.desktop.screens.settings.AheadList
import com.oneuibook.siren.next.desktop.screens.tour.AppTour
import kotlin.math.roundToInt

/** What of the playing song the panel at the right shows. */
internal enum class PanelTab { NOW, LYRICS, QUEUE, INFO }

/** Which parts of the window's one frame are open (docs/PC_FOUNDATION_PLAN.md 4.6), kept across starts. */
@Stable
internal class ShellState(private val prefs: SharedPreferences) {
    /** null: folded away. */
    var panel by mutableStateOf(prefs.getString(PANEL, "")!!.let { n -> PanelTab.entries.firstOrNull { it.name == n && it != PanelTab.INFO } })
        private set
    var panelW by mutableFloatStateOf(prefs.getFloat(PANEL_W, Sizes.PANEL_MIN.toFloat()).coerceIn(Sizes.PANEL_MIN.toFloat(), Sizes.PANEL_MAX.toFloat()))
        private set
    /** The left menu as icons, by the user's hand. */
    var folded by mutableStateOf(prefs.getBoolean(FOLDED, false))
        private set
    /** How wide the left menu is with its names, dp, as the user drew it; [side] has what a window gives it. */
    var menuW by mutableFloatStateOf(prefs.getFloat(MENU_W, Sizes.SIDE.toFloat()).coerceIn(Sizes.SIDE_MIN.toFloat(), Sizes.SIDE_MAX.toFloat()))
        private set
    /** Which of the user's lists the left menu has ([Keeps.PLAYLISTS], [Keeps.ALBUMS], [Keeps.ARTISTS]), in which order, and with their covers and a second line or in one. */
    var keeps by mutableStateOf(prefs.getString(KEEPS, "")!!.takeIf { it in KINDS } ?: Keeps.PLAYLISTS)
        private set
    var byName by mutableStateOf(prefs.getBoolean(BY_NAME, false))
        private set
    var oneLine by mutableStateOf(prefs.getBoolean(ONE_LINE, false))
        private set
    /** The left menu is away and comes over the page: to the mouse at the window's edge ([peek]), or by ☰ ([drawer]). */
    var autoHide by mutableStateOf(prefs.getBoolean(AUTO, false))
        private set
    var peek by mutableStateOf(Peek())
    /** The left menu open over the page, where the window has no room for it beside. */
    var drawer by mutableStateOf(false)
    /** The playing song over the whole window, and what stands at its right: lyrics, the queue, or nothing. */
    var whole by mutableStateOf(false)
        private set
    /**
     * The window made small and kept over the others (Ctrl+Shift+M): what plays alone ([MiniWindow]), and nothing of what is open in the large
     * one is drawn, but it stays as it is. Not kept: Siren always starts large.
     */
    var mini by mutableStateOf(false)
        private set
    /** Set by the window ([com.oneuibook.siren.next.desktop.SmallWindow]): makes it small, or what it was before, at once. */
    var small: (Boolean) -> Unit = {}
    /** Set by the window: what its close button does. */
    var shut: () -> Unit = {}
    /** 스탠바이 모드 (the phone's ui/Standby): the screen is kept on ([PcApp.keepAwake]) until what covers the window is left. Not kept. */
    var standby by mutableStateOf(false)
        private set
    var wholeTab by mutableStateOf<PanelTab?>(PanelTab.LYRICS)
        private set
    /** The list of this PC's fonts is open, for the app's or the lyrics' ([com.oneuibook.siren.next.settings.Fonts]). */
    var fonts by mutableStateOf<com.oneuibook.siren.next.settings.Fonts.Slot?>(null)
    /** The first setup of Spotify's lossless is open. */
    var setup by mutableStateOf(false)
    /** The list of liked songs that is open ([com.oneuibook.siren.next.desktop.screens.settings.AheadList]). */
    internal var ahead by mutableStateOf<AheadList?>(null)
    /** The step of the app tour that is open; null: it is shut. */
    var tour by mutableStateOf<AppTour.Step?>(null)
    /** The music server whose window is open, or a new one's ([com.oneuibook.siren.next.settings.NEW]). */
    var server by mutableStateOf<String?>(null)
    /** Where the settings open again after the whole window was drawn anew ([com.oneuibook.siren.next.desktop.PcLanguage]); taken once. */
    var settingsAgain: String? = null
    /** Counts what the whole window was drawn anew for, other than the language: a settings backup put in. */
    var anew by mutableIntStateOf(0)
    /** What the user is writing to us (설정 > 정보), kept while the page is left. */
    val feedback = TextFieldState()
    /** What lies behind the whole window while the user wants the cover there ([com.oneuibook.siren.next.settings.Ground]); it stays while the window is drawn anew. */
    val ground = WindowGround()
    /** How far the right panel is out, and the pages' old look while they make room for it or take it back. */
    val panelOut = Way(panel != null)
    val pageStep = PageStep()
    /** How far the left menu is open with its names, out of its icons, and its old look meanwhile. */
    val menuOut = tween<Float>(Times.MENU, easing = Curves.MOVE).let { Way(!folded, it, it) }
    val menuStep = PageStep()
    /** How far the player that covers the window has come out of the play bar's cover, which stands at [barCover], px in the window. */
    val wholeOut = Way(false)
    var barCover by mutableStateOf(Rect.Zero)
    /** Counts the asks for the search field (Ctrl+K). */
    var searchAsked by mutableIntStateOf(0)
        private set

    /** The panel with [t] in it; where that is open already, with what plays again: there is no row of tabs in it to go back by. */
    fun show(t: PanelTab) = open(if (panel == t) PanelTab.NOW else t)

    fun open(t: PanelTab?) {
        panel = t
        if (t != PanelTab.INFO) prefs.edit().putString(PANEL, t?.name ?: "").apply()
    }

    /** The panel's own button: it opens with what plays, always, and is shut with whatever lies over that (user 2027-01-02 20:45 KST "전개 버튼 누르면 기본 패널인채 열리고", "패널 끄면 같이 꺼지고"). */
    fun panel() = open(if (panel == null) PanelTab.NOW else null)
    /** One step back, as on the phone: to what plays, then away. */
    fun panelBack() = open(if (panel == PanelTab.NOW) null else PanelTab.NOW)

    fun widen(to: Float, done: Boolean) {
        panelW = to.coerceIn(Sizes.PANEL_MIN.toFloat(), Sizes.PANEL_MAX.toFloat())
        if (done) prefs.edit().putFloat(PANEL_W, panelW).apply()
    }

    fun fold(on: Boolean) { folded = on; prefs.edit().putBoolean(FOLDED, on).apply() }

    /** The left menu's edge is drawn to [to] dp from the window's: folded where that is too narrow for names, and open again from there. */
    fun drawMenu(to: Float, done: Boolean) {
        val fold = to < Sizes.SIDE_FOLDS
        if (fold != folded) fold(fold)
        if (!fold) menuW = to.coerceIn(Sizes.SIDE_MIN.toFloat(), Sizes.SIDE_MAX.toFloat())
        if (done) prefs.edit().putFloat(MENU_W, menuW).apply()
    }

    fun autoHide(on: Boolean) { autoHide = on; drawer = false; prefs.edit().putBoolean(AUTO, on).apply() }
    fun keeps(kind: String) { keeps = kind; prefs.edit().putString(KEEPS, kind).apply() }
    fun byName(on: Boolean) { byName = on; prefs.edit().putBoolean(BY_NAME, on).apply() }
    fun oneLine(on: Boolean) { oneLine = on; prefs.edit().putBoolean(ONE_LINE, on).apply() }

    /** How wide the left menu is in a window [window] dp wide, as everything is now. */
    fun side(window: Float): Int = side(window, folded, menuW.roundToInt(), panel != null, autoHide)

    fun whole(on: Boolean) { if (on) mini(false); whole = on; if (on) drawer = false else standby = false }

    fun mini(on: Boolean) {
        if (mini == on) return
        if (on) { standby = false; drawer = false; mini = true; small(true) }
        // (large again before anything in it is drawn: the open page is never laid out in the small one, and stays where it was)
        else { small(false); mini = false }
    }
    fun standBy(on: Boolean) { standby = on && whole }
    fun wholeShow(t: PanelTab) { wholeTab = if (wholeTab == t) null else t }

    /** The lyrics where the user looks: in the panel, or over the whole window. */
    fun lyrics() = look(PanelTab.LYRICS)
    fun queue() = look(PanelTab.QUEUE)
    private fun look(t: PanelTab) = when {
        // (out of the small window they are wanted, whether they were open in the large one or not)
        mini -> { mini(false); if (whole) wholeTab = t else open(t) }
        whole -> wholeShow(t)
        else -> show(t)
    }

    fun search() { leave(); searchAsked++ }

    /** Out of the way of a page that opens. */
    fun leave() { mini(false); whole(false); drawer = false }

    companion object {
        private const val PANEL = "pc_panel"
        private const val PANEL_W = "pc_panel_w"
        private const val FOLDED = "pc_menu_folded"
        private const val MENU_W = "pc_menu_w"
        private const val AUTO = "pc_menu_auto"
        private const val KEEPS = "pc_menu_keeps"
        private const val BY_NAME = "pc_menu_by_name"
        private const val ONE_LINE = "pc_menu_one_line"
        val KINDS = listOf(Keeps.PLAYLISTS, Keeps.ALBUMS, Keeps.ARTISTS)

        /** dp of the window from where on the left menu has its names, and from where on the panel stands beside the page. */
        const val ALL_THREE = 1100f
        const val BESIDE = 900f

        /** How wide the left menu is, drawn [menu] dp wide: with the [panel] open too it leaves the page and that their least. [auto]: it hides itself, and only the window's own gap is there. */
        fun side(window: Float, folded: Boolean, menu: Int = Sizes.SIDE, panel: Boolean = false, auto: Boolean = false): Int = when {
            auto -> Sizes.GAP
            window < ALL_THREE || folded -> Sizes.SIDE_FOLDED
            panel -> minOf(menu, (window - 2 * Sizes.GAP - Sizes.PAGE_MIN - Sizes.PANEL_MIN).toInt())
            else -> menu
        }
        /** The ground between the left menu, [side] wide with it, and the page. */
        fun beside(side: Int): Int = if (side > Sizes.SIDE_FOLDED) Sizes.GAP else Sizes.GAP / 2
        /** The most the panel at the right has beside a left menu [side] wide: the page keeps [Sizes.PAGE_MIN], under which its songs are no table any more. Over the page it takes nothing from it. */
        fun panelMost(window: Float, side: Int): Float =
            if (window < BESIDE) PANEL_OVER else (window - side - 2 * Sizes.GAP - Sizes.PAGE_MIN).coerceIn(Sizes.PANEL_MIN.toFloat(), Sizes.PANEL_MAX.toFloat())
        private const val PANEL_OVER = 400f

        /** What the page keeps of a window [window] dp wide beside a left menu [side] wide. */
        fun page(window: Float, side: Int, panel: Float?): Float =
            window - side - Sizes.GAP - if (panel != null && window >= BESIDE) panel + Sizes.GAP else 0f
    }
}
