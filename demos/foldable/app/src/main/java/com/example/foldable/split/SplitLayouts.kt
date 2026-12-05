package com.example.foldable.split

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.util.lerp
import com.example.foldable.fold.PlayerLayoutMode
import androidx.compose.ui.geometry.lerp as lerpGeo

/**
 * The window the shell lays out in (px).
 *
 * @param safe area free of system bars and cutouts.
 * @param mode width class: COMPACT = phone / cover screen, MEDIUM = unfolded foldable, EXPANDED = tablet.
 */
data class ShellGeometry(
    val width: Float,
    val height: Float,
    val density: Float,
    val safe: Rect,
    val mode: PlayerLayoutMode,
) {
    fun dp(v: Float) = v * density
}

/**
 * One element's place: drawn at [topLeft] with its own [size], scaled by [scale] from its top-left corner.
 * Text and controls keep their size and are scaled, so they never re-lay out during a morph.
 */
data class ElementFrame(val topLeft: Offset, val size: Size, val scale: Float = 1f, val alpha: Float = 1f) {
    val bounds: Rect get() = Rect(topLeft, Size(size.width * scale, size.height * scale))

    fun translate(dx: Float, dy: Float) = copy(topLeft = topLeft + Offset(dx, dy))

    fun scaleAround(c: Offset, k: Float) = copy(topLeft = c + (topLeft - c) * k, scale = scale * k)

    fun fade(a: Float) = copy(alpha = alpha * a)

    companion object {
        fun of(r: Rect, alpha: Float = 1f) = ElementFrame(r.topLeft, r.size, 1f, alpha)

        fun lerp(a: ElementFrame, b: ElementFrame, t: Float) = ElementFrame(
            lerpGeo(a.topLeft, b.topLeft, t), lerpGeo(a.size, b.size, t), lerp(a.scale, b.scale, t), lerp(a.alpha, b.alpha, t),
        )
    }
}

/** Where the player's parts go inside a panel rectangle. */
data class PlayerPlacement(
    val art: Rect,
    val mirror: Float,
    val info: Rect,
    val bias: Float,
    val progress: Rect,
    val controls: Rect,
    val buttons: Rect,
)

/** Static layout of one panel state. */
data class ShellLayout(
    val menu: Rect,
    val menuAlpha: Float,
    val home: Rect,
    val tabs: Rect,
    val tabsAlpha: Float,
    val bar: Rect,
    val panel: Rect,
)

/**
 * Everything drawn in one animation frame.
 *
 * @param homeClip visible home area.
 * @param homeContent where the home page is laid out; wider than [homeClip] while it is held at its old width.
 * @param bar the music bar card (stays in place).
 * @param barCardAlpha the separate bar card; 0 in [PanelEntry.MORPH], where the panel itself starts as the bar.
 * @param panelCornerStart / [panelCornerEnd] corner radii on the side facing the split line / the device edge.
 */
data class ShellFrame(
    val menu: ElementFrame,
    val homeClip: Rect,
    val homeContent: Rect,
    val tabs: ElementFrame,
    val bar: Rect,
    val barCardAlpha: Float,
    val barButtonsAlpha: Float,
    val panel: Rect,
    val panelAlpha: Float,
    val panelCornerStart: Float,
    val panelCornerEnd: Float,
    val art: ElementFrame,
    val mirror: Float,
    val info: ElementFrame,
    val infoBias: Float,
    val progress: ElementFrame,
    val controls: ElementFrame,
    val buttons: ElementFrame,
) {
    companion object {
        fun lerp(a: ShellFrame, b: ShellFrame, t: Float) = ShellFrame(
            ElementFrame.lerp(a.menu, b.menu, t),
            lerpGeo(a.homeClip, b.homeClip, t),
            lerpGeo(a.homeContent, b.homeContent, t),
            ElementFrame.lerp(a.tabs, b.tabs, t),
            lerpGeo(a.bar, b.bar, t),
            lerp(a.barCardAlpha, b.barCardAlpha, t),
            lerp(a.barButtonsAlpha, b.barButtonsAlpha, t),
            lerpGeo(a.panel, b.panel, t),
            lerp(a.panelAlpha, b.panelAlpha, t),
            lerp(a.panelCornerStart, b.panelCornerStart, t),
            lerp(a.panelCornerEnd, b.panelCornerEnd, t),
            ElementFrame.lerp(a.art, b.art, t),
            lerp(a.mirror, b.mirror, t),
            ElementFrame.lerp(a.info, b.info, t),
            lerp(a.infoBias, b.infoBias, t),
            ElementFrame.lerp(a.progress, b.progress, t),
            ElementFrame.lerp(a.controls, b.controls, t),
            ElementFrame.lerp(a.buttons, b.buttons, t),
        )
    }
}

/**
 * Layout of the home + now-playing shell, as pure functions of the window and two progress values:
 * `open` (0 closed → 1 split) and `full` (0 split → 1 full screen).
 *
 * - Unfolded (MEDIUM): bottom row split 5:5 and fixed (tabs left, music bar right). Split = home left half,
 *   panel right half; a 4dp line between them.
 * - Tablet (EXPANDED): menu 3 : home 7 with the music bar under home. Split = menu leaves to the left,
 *   home 3 (tabs appear under it) : panel 7.
 * - Phone width (COMPACT): no split; the bar opens the full player.
 * - Corners: only the side facing the split line is rounded (10dp); device edges are left as they are.
 */
object SplitLayouts {

    const val ROW = 72f
    const val MINI_BAR = 64f
    const val LINE = 4f
    const val BAR_CORNER = 14f
    const val SPLIT_CORNER = 10f
    const val MENU_FRACTION = 0.3f
    const val BAR_BUTTONS = 104f

    // Player block (dp)
    const val PAD = 24f
    const val INFO = 72f
    const val PROGRESS = 40f
    const val CONTROLS = 80f
    const val GAP_INFO = 16f
    const val GAP_PROGRESS = 8f
    const val BLOCK = INFO + GAP_INFO + PROGRESS + GAP_PROGRESS + CONTROLS
    const val MIRROR = 0.2f
    const val BUTTONS_W = 104f
    const val BUTTONS_H = 48f

    /** Text and controls inside the music bar are the panel's own, scaled down by this. */
    const val BAR_SCALE = 0.6f

    fun closed(g: ShellGeometry): ShellLayout {
        val s = g.safe
        val full = Rect(0f, 0f, g.width, g.height)
        return when (g.mode) {
            PlayerLayoutMode.COMPACT -> {
                val tabs = Rect(s.left, s.bottom - g.dp(ROW), s.right, s.bottom)
                val bar = Rect(s.left + g.dp(8f), tabs.top - g.dp(8f + MINI_BAR), s.right - g.dp(8f), tabs.top - g.dp(8f))
                ShellLayout(Rect(s.left, 0f, s.left, g.height), 0f, Rect(s.left, s.top, s.right, bar.top - g.dp(8f)), tabs, 1f, bar, full)
            }
            PlayerLayoutMode.MEDIUM -> {
                val row = s.bottom - g.dp(ROW)
                val mid = g.width / 2f
                val tabs = Rect(s.left, row, mid - g.dp(LINE / 2), s.bottom)
                val bar = Rect(mid + g.dp(LINE / 2 + 8f), row + g.dp(8f), s.right - g.dp(8f), s.bottom - g.dp(8f))
                ShellLayout(Rect(s.left, 0f, s.left, g.height), 0f, Rect(s.left, s.top, s.right, row), tabs, 1f, bar, Rect(mid + g.dp(LINE / 2), 0f, g.width, g.height))
            }
            PlayerLayoutMode.EXPANDED -> {
                val menuW = g.width * MENU_FRACTION
                val row = s.bottom - g.dp(ROW)
                val bar = Rect(menuW + g.dp(LINE / 2 + 8f), row + g.dp(8f), s.right - g.dp(8f), s.bottom - g.dp(8f))
                val tabs = Rect(s.left, s.bottom, menuW - g.dp(LINE / 2), s.bottom + g.dp(ROW))
                ShellLayout(
                    Rect(0f, 0f, menuW - g.dp(LINE / 2), g.height), 1f,
                    Rect(menuW + g.dp(LINE / 2), s.top, s.right, row), tabs, 0f, bar, split(g).panel,
                )
            }
        }
    }

    fun split(g: ShellGeometry): ShellLayout {
        val s = g.safe
        return when (g.mode) {
            PlayerLayoutMode.COMPACT -> closed(g)
            PlayerLayoutMode.MEDIUM -> {
                val row = s.bottom - g.dp(ROW)
                val mid = g.width / 2f
                val c = closed(g)
                c.copy(home = Rect(s.left, s.top, mid - g.dp(LINE / 2), row), panel = Rect(mid + g.dp(LINE / 2), 0f, g.width, g.height))
            }
            PlayerLayoutMode.EXPANDED -> {
                val menuW = g.width * MENU_FRACTION
                val row = s.bottom - g.dp(ROW)
                ShellLayout(
                    menu = Rect(-menuW, 0f, -g.dp(LINE / 2), g.height),
                    menuAlpha = 0f,
                    home = Rect(s.left, s.top, menuW - g.dp(LINE / 2), row),
                    tabs = Rect(s.left, row, menuW - g.dp(LINE / 2), s.bottom),
                    tabsAlpha = 1f,
                    bar = Rect(menuW + g.dp(LINE / 2 + 8f), row + g.dp(8f), s.right - g.dp(8f), s.bottom - g.dp(8f)),
                    panel = Rect(menuW + g.dp(LINE / 2), 0f, g.width, g.height),
                )
            }
        }
    }

    fun fullPanel(g: ShellGeometry) = Rect(0f, 0f, g.width, g.height)

    /** Player parts inside panel [r]: wide panels put the cover left of the info; narrow ones stack them. */
    fun player(r: Rect, g: ShellGeometry): PlayerPlacement {
        val s = g.safe
        val c = Rect(
            maxOf(r.left, s.left) + g.dp(16f), maxOf(r.top, s.top) + g.dp(8f),
            minOf(r.right, s.right) - g.dp(16f), minOf(r.bottom, s.bottom) - g.dp(16f),
        )
        val buttons = Rect(c.left, c.top, c.left + g.dp(BUTTONS_W), c.top + g.dp(BUTTONS_H))
        val body = Rect(c.left, buttons.bottom, c.right, c.bottom)
        val wide = c.width >= g.dp(560f) && c.width >= c.height * 0.8f
        return if (wide) {
            val split = body.left + body.width * 0.5f
            val art = artwork(g, Rect(body.left, body.top, split, body.bottom))
            val left = split + g.dp(8f)
            val right = minOf(body.right - g.dp(8f), left + g.dp(440f))
            val (info, progress, controls) = block(g, left, right, body.center.y - g.dp(BLOCK) / 2f)
            PlayerPlacement(art, MIRROR, info, -1f, progress, controls, buttons)
        } else {
            val blockTop = body.bottom - g.dp(BLOCK)
            val (info, progress, controls) = block(g, body.left + g.dp(8f), body.right - g.dp(8f), blockTop)
            PlayerPlacement(artwork(g, Rect(body.left, body.top, body.right, blockTop)), MIRROR, info, 0f, progress, controls, buttons)
        }
    }

    fun block(g: ShellGeometry, left: Float, right: Float, top: Float): Triple<Rect, Rect, Rect> {
        val info = Rect(left, top, right, top + g.dp(INFO))
        val progress = Rect(left, info.bottom + g.dp(GAP_INFO), right, info.bottom + g.dp(GAP_INFO + PROGRESS))
        val controls = Rect(left, progress.bottom + g.dp(GAP_PROGRESS), right, progress.bottom + g.dp(GAP_PROGRESS + CONTROLS))
        return Triple(info, progress, controls)
    }

    /** Largest square (plus half its reflection) that fits [area] after padding, centred. */
    fun artwork(g: ShellGeometry, area: Rect): Rect {
        val pad = g.dp(PAD)
        val availW = (area.width - 2 * pad).coerceAtLeast(0f)
        val availH = (area.height - 2 * pad).coerceAtLeast(0f)
        val reserve = 1f + MIRROR * 0.5f
        val size = minOf(availW, availH / reserve)
        val left = area.left + pad + (availW - size) / 2f
        val top = area.top + pad + (availH - size * reserve) / 2f
        return Rect(left, top, left + size, top + size)
    }

    /** The music bar's play/next buttons (drawn above the panel so they stay tappable while closed). */
    fun barButtons(bar: Rect, g: ShellGeometry) = Rect(bar.right - g.dp(BAR_BUTTONS), bar.top, bar.right - g.dp(4f), bar.bottom)

    /** [PanelEntry.MORPH_FADE]: by this point the bar's title has faded out and the panel's text starts to fade in. */
    private const val FADE_SWAP = 0.35f

    private fun smooth(from: Float, to: Float, x: Float): Float {
        val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    /**
     * The frame for [open] (0..1) and [full] (0..1).
     *
     * @param settledSplit the panel finished opening; a held home page may now take its split width.
     */
    fun frame(g: ShellGeometry, entry: PanelEntry, home: HomeMotion, open: Float, full: Float, settledSplit: Boolean): ShellFrame {
        val c = closed(g)
        val sp = split(g)
        val fullRect = fullPanel(g)
        val p = open.coerceIn(0f, 1f)
        val f = if (g.mode == PlayerLayoutMode.COMPACT) 0f else full.coerceIn(0f, 1f)

        // Where the open panel and its parts are (split → full).
        val ps = player(sp.panel, g)
        val pf = player(fullRect, g)
        val panelOpen = lerpGeo(sp.panel, fullRect, f)
        fun mix(a: Rect, b: Rect) = lerpGeo(a, b, f)
        val openArt = ElementFrame.of(mix(ps.art, pf.art))
        val openInfo = ElementFrame.of(mix(ps.info, pf.info))
        val openProgress = ElementFrame.of(mix(ps.progress, pf.progress))
        val openControls = ElementFrame.of(mix(ps.controls, pf.controls))
        val openButtons = ElementFrame.of(mix(ps.buttons, pf.buttons))
        val openBias = lerp(ps.bias, pf.bias, f)
        val openCorner = if (g.mode == PlayerLayoutMode.COMPACT) 0f else g.dp(SPLIT_CORNER) * (1f - f)

        var panel: Rect
        var panelAlpha = 1f
        var cornerStart = openCorner
        var cornerEnd = 0f
        var art: ElementFrame
        var info: ElementFrame
        var progress: ElementFrame
        var controls: ElementFrame
        var buttons: ElementFrame
        var bias = openBias
        var mirror = MIRROR * smooth(0.5f, 1f, p)

        when (entry) {
            PanelEntry.MORPH, PanelEntry.MORPH_FADE -> {
                val b = c.bar
                val thumb = Rect(b.left + g.dp(6f), b.top + g.dp(6f), b.left + b.height - g.dp(6f), b.bottom - g.dp(6f))
                val s = BAR_SCALE
                val barInfo = ElementFrame(Offset(thumb.right + g.dp(12f), b.center.y - openInfo.size.height * s / 2f), openInfo.size, s)
                val barProgress = ElementFrame(Offset(thumb.right + g.dp(12f), b.bottom - openProgress.size.height * 0.3f), openProgress.size, 0.3f, 0f)
                val barControls = ElementFrame(
                    Offset(b.right - g.dp(8f) - openControls.size.width * s, b.center.y - openControls.size.height * s / 2f),
                    openControls.size, s, 0f,
                )
                val barButtons = ElementFrame(b.topLeft, openButtons.size, s, 0f)
                panel = lerpGeo(b, panelOpen, p)
                cornerStart = lerp(g.dp(BAR_CORNER), openCorner, p)
                cornerEnd = lerp(g.dp(BAR_CORNER), 0f, p)
                art = ElementFrame.lerp(ElementFrame.of(thumb), openArt, p)
                info = ElementFrame.lerp(barInfo, openInfo, p)
                progress = ElementFrame.lerp(barProgress, openProgress, p).copy(alpha = smooth(0.5f, 1f, p))
                controls = ElementFrame.lerp(barControls, openControls, p).copy(alpha = smooth(0.45f, 1f, p))
                buttons = ElementFrame.lerp(barButtons, openButtons, p).copy(alpha = smooth(0.6f, 1f, p))
                bias = lerp(-1f, openBias, p)
                if (entry == PanelEntry.MORPH_FADE) {
                    // Cover still flies (it is what links the bar to the panel). The bar's title fades out in place first;
                    // text and controls then fade in where they belong inside the growing panel, drifting up a little.
                    val k = lerp(0.92f, 1f, p)
                    fun inPanel(e: ElementFrame, from: Float): ElementFrame {
                        val ctr = e.bounds.center
                        val nx = (ctr.x - panelOpen.left) / panelOpen.width
                        val ny = (ctr.y - panelOpen.top) / panelOpen.height
                        val at = Offset(panel.left + nx * panel.width, panel.top + ny * panel.height + (1f - p) * g.dp(24f))
                        val sz = e.size * (e.scale * k)
                        return ElementFrame(at - Offset(sz.width / 2f, sz.height / 2f), e.size, e.scale * k, smooth(from, 1f, p))
                    }
                    info = if (p < FADE_SWAP) barInfo.copy(alpha = 1f - smooth(0f, FADE_SWAP * 0.85f, p)) else inPanel(openInfo, 0.45f)
                    bias = if (p < FADE_SWAP) -1f else openBias
                    progress = inPanel(openProgress, 0.55f)
                    controls = inPanel(openControls, 0.5f)
                    buttons = inPanel(openButtons, 0.6f)
                }
            }
            PanelEntry.RISE -> {
                val dy = (1f - p) * panelOpen.height * 0.25f
                panel = Rect(panelOpen.left, lerp(panelOpen.bottom, panelOpen.top, p), panelOpen.right, panelOpen.bottom)
                art = openArt.translate(0f, dy)
                info = openInfo.translate(0f, dy)
                progress = openProgress.translate(0f, dy)
                controls = openControls.translate(0f, dy)
                buttons = openButtons.translate(0f, dy)
            }
            PanelEntry.FADE -> {
                val k = lerp(0.94f, 1f, p)
                val ctr = panelOpen.center
                panel = Rect(ctr + (panelOpen.topLeft - ctr) * k, ctr + (panelOpen.bottomRight - ctr) * k)
                panelAlpha = p
                art = openArt.scaleAround(ctr, k)
                info = openInfo.scaleAround(ctr, k)
                progress = openProgress.scaleAround(ctr, k)
                controls = openControls.scaleAround(ctr, k)
                buttons = openButtons.scaleAround(ctr, k)
            }
            PanelEntry.SLIDE -> {
                val dx = (1f - p) * (g.width - panelOpen.left)
                panel = panelOpen.translate(dx, 0f)
                art = openArt.translate(dx, 0f)
                info = openInfo.translate(dx, 0f)
                progress = openProgress.translate(dx, 0f)
                controls = openControls.translate(dx, 0f)
                buttons = openButtons.translate(dx, 0f)
            }
        }

        // Home page
        val hc = c.home
        val hs = sp.home
        val homeContent: Rect
        val homeClip: Rect
        when (home) {
            HomeMotion.SQUEEZE -> {
                homeContent = lerpGeo(hc, hs, p)
                homeClip = homeContent
            }
            HomeMotion.HOLD -> {
                homeContent = if (settledSplit) hs else {
                    val left = lerp(hc.left, hs.left, p)
                    Rect(left, hc.top, left + hc.width, hc.bottom)
                }
                homeClip = homeContent
            }
        }

        return ShellFrame(
            menu = ElementFrame.of(lerpGeo(c.menu, sp.menu, p), lerp(c.menuAlpha, sp.menuAlpha, p)),
            homeClip = homeClip,
            homeContent = homeContent,
            tabs = ElementFrame.of(lerpGeo(c.tabs, sp.tabs, p), lerp(c.tabsAlpha, sp.tabsAlpha, p)),
            bar = c.bar,
            barCardAlpha = if (entry == PanelEntry.MORPH || entry == PanelEntry.MORPH_FADE) 0f else 1f,
            barButtonsAlpha = 1f - smooth(0f, 0.3f, p),
            panel = panel,
            panelAlpha = panelAlpha,
            panelCornerStart = cornerStart,
            panelCornerEnd = cornerEnd,
            art = art,
            mirror = mirror,
            info = info,
            infoBias = bias,
            progress = progress,
            controls = controls,
            buttons = buttons,
        )
    }
}
