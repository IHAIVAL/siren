package com.oneuibook.prism

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material.ripple.createRippleModifierNode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.RequestDisallowInterceptTouchEvent
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/**
 * The settings list in Compose (code modernization, user 2026-12-02: "compose로 바꿀 예정이잖아"). These draw exactly
 * what [Widgets.Group], its rows, [Settings.toggleRow] and [Widgets.caption] draw (same sizes, colours, typefaces and
 * One UI press), so a page moved over looks the same. Pages move one at a time; the About page is the first.
 * The icons are drawn by [Icons.draw] and the One UI switch moves on the same [Ui.Spring]s as the View one.
 */
internal object SettingsCompose {
    /** The About page's content (was Settings.AboutPage.build()). */
    @JvmStatic fun about(m: MainActivity): ComposeView = ComposeView(m).apply { setContent { About(m) } }

    /** The scrobbling page's content (was Settings.ScrobblePage.build()); the sign-in dialogs stay on the page. */
    @JvmStatic @JvmName("scrobble")
    internal fun scrobble(page: Settings.ScrobblePage): ComposeView =
        ComposeView(page.main).apply { setContent { Scrobble(page) } }

    /** The ReplayGain / channel balance page's content (was Settings.BitPerfectDspPage.build()). */
    @JvmStatic fun bitPerfectDsp(m: MainActivity): ComposeView = ComposeView(m).apply { setContent { BitPerfectDsp(m) } }

    /** The Spotify setup guide's content (was Settings.SetupGuidePage.build()); the Client ID dialog stays a View. */
    @JvmStatic @JvmName("setupGuide")
    internal fun setupGuide(page: Settings.SetupGuidePage): ComposeView =
        ComposeView(page.main).apply { setContent { SetupGuide(page) } }

    /** The Settings tab's list (was Settings.SettingsPage.build()): every settings page, About, the tour and the checks. */
    @JvmStatic @JvmName("main")
    internal fun main(page: Settings.SettingsPage): ComposeView = ComposeView(page.main).apply { setContent { SettingsMain(page.main) } }

    /** The list of extended covers (was Settings.CoverFillPage.build()): make again, back to mirrors, delete. */
    @JvmStatic @JvmName("coverFills")
    internal fun coverFills(page: Settings.CoverFillPage): ComposeView = ComposeView(page.main).apply { setContent { CoverFills(page) } }

    /** The General page's content, the app language (was Settings.GeneralPage.build()). */
    /** Settings > Content (code modernization, chunk 10). */
    @JvmStatic @JvmName("content")
    internal fun content(page: Settings.ContentPage): ComposeView = ComposeView(page.main).apply { setContent { Content(page) } }

    @JvmStatic fun general(m: MainActivity): ComposeView = ComposeView(m).apply { setContent { General(m) } }
}

private fun Int.c() = Color(this)

private fun style(sizeSp: Float, tf: Typeface, color: Int) = TextStyle(
    fontSize = sizeSp.sp, fontFamily = FontFamily(tf), color = color.c(),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/** [Ui.text]: one line, cut with an ellipsis. */
@Composable
private fun Line(text: String, sizeSp: Float, tf: Typeface, color: Int, modifier: Modifier = Modifier) =
    BasicText(text, modifier, style(sizeSp, tf, color), overflow = TextOverflow.Ellipsis, maxLines = 1)

/** [Widgets.Group]: an optional header and a rounded card that holds the rows. */
@Composable
internal fun SettingsGroup(header: String?, rows: @Composable ColumnScope.() -> Unit) {
    if (header != null) {
        Line(header, 13.5f, Ui.semibold, Ui.text2(),
            Modifier.fillMaxWidth().padding(start = 28.dp, top = 26.dp, end = 28.dp, bottom = 10.dp))
    } else {
        Spacer(Modifier.height(20.dp))
    }
    val shape = RoundedCornerShape(Ui.cardRadius().dp)
    val stroke = with(LocalDensity.current) { maxOf(1f, 0.6.dp.toPx()).toDp() }
    Column(
        Modifier.padding(horizontal = 18.dp).fillMaxWidth()
            .clip(shape)
            .background(Ui.card().c(), shape)
            .border(stroke, (if (Ui.dark) 0x18FFFFFF else 0x0E000000).c(), shape)
            .padding(vertical = 4.dp),
        content = rows,
    )
}

/** The One UI press of [Ui.press]: 0.99 in 100 ms, back in 350 ms, with the same curves. */
@Composable
private fun pressScale(source: InteractionSource, scale: Float): Float {
    val down by source.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (down) scale else 1f,
        if (down) tween(100, easing = Easing { Ui.ONEUI_RECOIL_PRESS.getInterpolation(it) })
        else tween(350, easing = Easing { Ui.ONEUI_RECOIL_RELEASE.getInterpolation(it) }),
        label = "press",
    )
    return s
}

/** The row's ripple, like [Widgets.ripple]: bounded, in [Ui.pressed]. */
private object RowRipple : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        createRippleModifierNode(interactionSource, true, Dp.Unspecified, { Ui.pressed().c() }) {
            RippleAlpha(1f, 1f, 1f, 1f)
        }
    override fun hashCode() = 1
    override fun equals(other: Any?) = other === this
}

/**
 * A row of [Widgets.Group.row]. With a value and a click, the value sits under the title in the accent colour;
 * with a value and no click it sits at the right in grey. [trailing] is put at the end (a switch).
 */
@Composable
internal fun SettingsRow(
    icon: Int, title: String, value: String? = null, onClick: (() -> Unit)? = null,
    separatorAbove: Boolean = false, trailing: (@Composable () -> Unit)? = null,
) {
    if (separatorAbove && icon == 0) {
        val h = with(LocalDensity.current) { maxOf(1f, 0.5.dp.toPx()).toDp() }
        Box(Modifier.padding(horizontal = 22.dp).fillMaxWidth().height(h).background(Ui.separator().c()))
    }
    val source = remember { MutableInteractionSource() }
    val scale = if (onClick != null) pressScale(source, 0.99f) else 1f
    var m = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
    if (onClick != null) m = m.clickable(source, RowRipple, onClick = onClick)
    Row(
        m.heightIn(min = 60.dp).padding(start = 20.dp, top = 6.dp, end = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != 0) {
            // One UI: a full circle in the item's own colour with a white icon
            Box(Modifier.padding(end = 12.dp).size(34.dp).background(Icons.settingsColor(icon).c(), CircleShape),
                contentAlignment = Alignment.Center) {
                SettingsIcon(icon, 18f, -0x1, Modifier.size(20.dp))
            }
        }
        if (value != null && onClick != null) {
            Column(Modifier.weight(1f)) {
                Line(title, 16.5f, Ui.medium, Ui.text(), Modifier.fillMaxWidth())
                Line(value, 14f, Ui.regular, Ui.ACCENT, Modifier.fillMaxWidth().padding(top = 2.dp))
            }
        } else {
            Line(title, 16.5f, Ui.medium, Ui.text(), Modifier.weight(1f))
            if (value != null) Line(value, 15f, Ui.regular, Ui.text2(), Modifier.padding(start = 8.dp).widthIn(max = 180.dp))
        }
        trailing?.invoke()
    }
}

/** [Icons.IconView]: one of the app's drawn icons, [sizeDp] across, centred. */
@Composable
internal fun SettingsIcon(icon: Int, sizeDp: Float, color: Int, modifier: Modifier) = Canvas(modifier) {
    drawIntoCanvas { Icons.draw(it.nativeCanvas, icon, size.width / 2f, size.height / 2f, Ui.dpf(sizeDp), color) }
}

/** [Widgets.Group.option]: a row with a check mark at the end when it is the chosen one. */
@Composable
internal fun SettingsOptionRow(title: String, checked: Boolean, separatorAbove: Boolean, onClick: () -> Unit) {
    SettingsRow(0, title, null, onClick, separatorAbove) {
        Box(Modifier.size(22.dp)) { if (checked) SettingsIcon(Icons.CHECK, 18f, Ui.ACCENT, Modifier.size(22.dp)) }
    }
}

/** [Settings.toggleRow]: a row with the One UI switch, saved under [key]. */
@Composable
internal fun SettingsToggleRow(icon: Int, title: String, key: String, def: Boolean, after: Runnable? = null) {
    val c = LocalContext.current
    SettingsRow(icon, title) {
        OneUiSwitch(remember { Settings.pref(c, key, def) }) { on ->
            MainActivity.prefs(c).edit().putBoolean(key, on).apply()
            after?.run()
        }
    }
}

/**
 * [Widgets.Toggle] in Compose: the same 32 x 20dp capsule and 16dp thumb in a 64 x 36dp touch area, the same
 * springs (thumb 380, press dip 460), tap to flip or drag the thumb across, and the finger keeps the list from scrolling.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun OneUiSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    var on by remember { mutableStateOf(checked) }
    var pos by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    var dip by remember { mutableFloatStateOf(0f) }
    val move = remember { Ui.Spring(380f, 1.0f, 0.002f).apply { snap(if (checked) 1f else 0f); onUpdate = Runnable { pos = value } } }
    val press = remember { Ui.Spring(460f, 1.0f, 0.002f).apply { snap(0f); onUpdate = Runnable { dip = value } } }
    val disallow = remember { RequestDisallowInterceptTouchEvent() }
    val drag = remember { floatArrayOf(0f) }
    var dragged by remember { mutableStateOf(false) }
    val travel = Ui.dpf(Widgets.Toggle.TRACK_W_DP - Widgets.Toggle.THUMB_DP - Widgets.Toggle.INSET_DP * 2f)
    // (read here, in composition, so a flip recomposes and accessibility hears the new state)
    val state = ToggleableState(on)
    Canvas(
        Modifier.size(64.dp, 36.dp)
            .semantics { role = Role.Switch; toggleableState = state }
            .pointerInteropFilter(disallow) { e ->
                when (e.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        disallow(true)
                        drag[0] = e.x
                        dragged = false
                        press.to(1f)
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dx = e.x - drag[0]
                        if (Math.abs(dx) > Ui.dpf(3f)) dragged = true
                        if (dragged) move.to(Ui.clamp((if (on) 1f else 0f) + dx / Math.max(1f, travel), 0f, 1f))
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        var next = if (dragged) pos >= 0.5f else !on
                        if (e.actionMasked == android.view.MotionEvent.ACTION_CANCEL) next = on
                        val changed = next != on
                        on = next
                        move.to(if (on) 1f else 0f)
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ press.to(0f) }, 110)
                        if (changed) onChange(on)
                    }
                }
                true
            },
    ) {
        val k = Ui.clamp(pos, 0f, 1f)
        val tw = Ui.dpf(Widgets.Toggle.TRACK_W_DP)
        val th = Ui.dpf(Widgets.Toggle.TRACK_H_DP)
        val right = size.width - Ui.dpf(2f)
        val top = (size.height - th) / 2f
        val offTrack = if (Ui.dark) 0xFF636368.toInt() else 0xFFA3A3A7.toInt()
        drawRoundRect(Ui.mix(offTrack, Ui.ACCENT, k).c(), Offset(right - tw, top), Size(tw, th), CornerRadius(th / 2f))
        val ts = Ui.dpf(Widgets.Toggle.THUMB_DP)
        val inset = Ui.dpf(Widgets.Toggle.INSET_DP)
        val cx = right - tw + inset + ts / 2f + travel * k
        val fr = ts / 2f * (1f - 0.08f * Ui.clamp(dip, 0f, 1f))   // a press dips the thumb a little
        drawCircle(0xFFFCFCFF.toInt().c(), fr, Offset(cx, top + th / 2f))
    }
}

/** [Widgets.caption]: grey note text under the groups. */
@Composable
internal fun SettingsCaption(text: String) =
    BasicText(text, Modifier.fillMaxWidth().padding(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 12.dp),
        style(13f, Ui.regular, Ui.text2()))

@Composable
private fun About(m: MainActivity) {
    Column(Modifier.fillMaxWidth()) {
        SettingsGroup(null) {
            SettingsRow(Icons.INFO, m.getString(R.string.version), MainActivity.VERSION)
            SettingsRow(Icons.NOTE, m.getString(R.string.music_service), "Spotify · " + m.getString(R.string.source_local))
            SettingsRow(Icons.LYRICS, m.getString(R.string.lyrics_source), "LRCLIB · NetEase · QQ · 벅스 · Kugou")
        }
        // updates from the GitHub releases
        SettingsGroup(m.getString(R.string.upd_group)) {
            var check by remember { mutableStateOf(MainActivity.VERSION) }
            SettingsRow(Icons.DOWNLOAD, m.getString(R.string.upd_check), check, onClick = {
                check = m.getString(R.string.loading)
                Updater.check { r, err ->
                    check = if (err != null) m.getString(R.string.upd_failed)
                    else if (r == null) m.getString(R.string.upd_latest)
                    else m.getString(R.string.upd_available, r.version)
                    if (r != null) Updater.offer(m, r)
                }
            })
            SettingsToggleRow(Icons.CLOCK, m.getString(R.string.upd_auto), Updater.PREF_AUTO, true)
        }
        if (FrameStats.enabled) {
            // debug builds: share where frames dropped since the last report (then a new recording starts)
            SettingsGroup(null) {
                SettingsRow(Icons.WAVE, m.getString(R.string.frame_report), FrameStats.summaryLine(), onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, FrameStats.report(true))
                    m.startActivity(Intent.createChooser(send, m.getString(R.string.frame_report)))
                })
            }
        }
        SettingsCaption(m.getString(R.string.about_note))
        SettingsCaption(m.getString(R.string.about_based_on))
    }
}

@Composable
private fun General(m: MainActivity) {
    val cur = MainActivity.prefs(m).getString("lang", "system")
    val opts = listOf("system" to m.getString(R.string.lang_system), "ko" to "한국어", "en" to "English", "ja" to "日本語")
    Column(Modifier.fillMaxWidth()) {
        SettingsGroup(m.getString(R.string.set_language)) {
            opts.forEachIndexed { i, (code, name) ->
                SettingsOptionRow(name, code == cur, i > 0) {
                    MainActivity.prefs(m).edit().putString("lang", code).apply()
                    m.recreate()
                }
            }
        }
    }
}

@Composable
private fun Scrobble(page: Settings.ScrobblePage) {
    val m = page.main
    val p = MainActivity.prefs(m)
    Column(Modifier.fillMaxWidth()) {
        SettingsGroup("Last.fm") {
            if (Scrobbler.lastfmOn(m)) {
                SettingsRow(Icons.CHECK, m.getString(R.string.scrobble_connected, p.getString(Scrobbler.P_LF_USER, "")))
                SettingsRow(Icons.LOGOUT, m.getString(R.string.scrobble_disconnect), onClick = { Scrobbler.disconnectLastfm(m); page.rebuild() })
            } else SettingsRow(Icons.LINK, m.getString(R.string.lastfm_connect), onClick = { page.lastfmDialog() })
        }
        SettingsGroup("ListenBrainz") {
            if (Scrobbler.listenBrainzOn(m)) {
                SettingsRow(Icons.CHECK, m.getString(R.string.scrobble_connected, p.getString(Scrobbler.P_LB_USER, "")))
                SettingsRow(Icons.LOGOUT, m.getString(R.string.scrobble_disconnect), onClick = { Scrobbler.disconnectListenBrainz(m); page.rebuild() })
            } else SettingsRow(Icons.LINK, m.getString(R.string.lb_connect), onClick = { page.listenBrainzDialog() })
        }
        SettingsGroup(null) {
            SettingsToggleRow(Icons.SPOTIFY, m.getString(R.string.scrobble_spotify), Scrobbler.P_SPOTIFY, false)
            val n = Scrobbler.pendingCount(m)
            if (n > 0) SettingsRow(Icons.CLOCK, m.getString(R.string.scrobble_pending, n), onClick = { Scrobbler.flush(m) })
        }
        SettingsCaption(m.getString(R.string.scrobble_note))
    }
}

/**
 * [Widgets.GlassSlider] in Compose: the One UI seek bar, 40dp tall with 18dp ends; the track grows 5 -> 13dp and the
 * thumb 9.5 -> 12.5dp (white, accent ring, soft shadow) on the same spring while dragged. [steps] > 0 snaps to steps.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun OneUiSlider(value: Float, steps: Int, modifier: Modifier = Modifier, onChange: (Float) -> Unit) {
    var v by remember { mutableFloatStateOf(value) }
    var lift by remember { mutableFloatStateOf(0f) }
    val drag = remember { Ui.Spring(520f, 0.72f, 0.002f).apply { onUpdate = Runnable { lift = this.value } } }
    val disallow = remember { RequestDisallowInterceptTouchEvent() }
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val rect = remember { android.graphics.RectF() }
    val pad = Ui.dpf(18f)
    val width = remember { floatArrayOf(1f) }
    Canvas(
        modifier.fillMaxWidth().height(40.dp)
            .onSizeChanged { width[0] = it.width.toFloat() }
            .pointerInteropFilter(disallow) { e ->
                var x = Ui.clamp((e.x - pad) / (width[0] - pad * 2), 0f, 1f)
                if (steps > 0) x = Math.round(x * steps) / steps.toFloat()
                when (e.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_MOVE -> {
                        if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) { disallow(true); drag.to(1f) }
                        if (x != v) { v = x; onChange(x) }
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> drag.to(0f)
                }
                true
            },
    ) {
        val l = lift
        drawIntoCanvas { cv ->
            val c = cv.nativeCanvas
            val p = paint
            val w = size.width
            val cx = pad + (w - pad * 2) * v
            val cy = size.height / 2f
            val half = Ui.dpf(Ui.lerp(2.5f, 6.5f, l))
            rect.set(pad, cy - half, w - pad, cy + half)
            p.color = if (Ui.dark) 0xFF3A3A3D.toInt() else 0xFFE4E4E7.toInt()
            c.drawRoundRect(rect, half, half, p)
            rect.right = Math.max(pad + half * 2f, cx)
            p.color = Ui.ACCENT
            c.drawRoundRect(rect, half, half, p)
            val rad = Ui.lerp(Ui.dpf(9.5f), Ui.dpf(12.5f), l)
            p.color = -0x1
            p.setShadowLayer(Ui.dpf(4f), 0f, Ui.dpf(1.5f), 0x33000000)
            c.drawCircle(cx, cy, rad, p)
            p.clearShadowLayer()
            p.style = android.graphics.Paint.Style.STROKE
            p.strokeWidth = Ui.dpf(2f)
            p.color = Ui.ACCENT
            c.drawCircle(cx, cy, rad - Ui.dpf(1f), p)
            p.style = android.graphics.Paint.Style.FILL
        }
    }
}

@Composable
private fun BitPerfectDsp(m: MainActivity) {
    Column(Modifier.fillMaxWidth()) {
        SettingsGroup(m.getString(R.string.bpa_dsp_section)) {
            SettingsToggleRow(Icons.WAVE, m.getString(R.string.bpa_replaygain), BitPerfect.PREF_REPLAYGAIN, false) {
                LocalMusic.applyChannelBalance()
            }
            var bal by remember { mutableIntStateOf(BitPerfect.balance(m)) }
            SettingsRow(Icons.SLIDERS, m.getString(R.string.bpa_balance), Settings.BitPerfectAssistPage.formatBalance(m, bal))
            OneUiSlider((bal + 100) / 200f, 20, Modifier.testTag("balance")) { x ->
                var b = Math.round(x * 200f) - 100
                if (Math.abs(b) < 6) b = 0
                MainActivity.prefs(m).edit().putInt(BitPerfect.PREF_BALANCE, b).apply()
                bal = b
                LocalMusic.applyChannelBalance()
            }
        }
    }
}

@Composable
private fun SetupGuide(page: Settings.SetupGuidePage) {
    val m = page.main
    val clipboard = m.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    Column(Modifier.fillMaxWidth()) {
        SettingsCaption(m.getString(R.string.guide_intro))
        SettingsGroup(m.getString(R.string.guide_step1)) {
            SettingsRow(Icons.GLOBE, m.getString(R.string.open_dashboard), "developer.spotify.com",
                onClick = { Settings.SetupGuidePage.openDashboard(m) })
        }
        SettingsCaption(m.getString(R.string.guide_step1_note))
        SettingsGroup(m.getString(R.string.guide_step2)) {
            SettingsRow(Icons.LINK, "Redirect URI", Spotify.REDIRECT, onClick = {
                clipboard.setPrimaryClip(ClipData.newPlainText("Redirect URI", Spotify.REDIRECT))
                Toast.makeText(m, R.string.copied, Toast.LENGTH_SHORT).show()
            })
        }
        SettingsCaption(m.getString(R.string.guide_step2_note, Spotify.REDIRECT))
        SettingsGroup(m.getString(R.string.guide_step3)) {
            val id = Spotify.clientId()
            SettingsRow(Icons.KEY, "Client ID", if (id.isEmpty()) m.getString(R.string.not_set) else Settings.AccountPage.mask(id))
            SettingsRow(Icons.DOWNLOAD, m.getString(R.string.guide_paste), onClick = {
                val clip = if (clipboard.hasPrimaryClip() && (clipboard.primaryClip?.itemCount ?: 0) > 0)
                    clipboard.primaryClip!!.getItemAt(0).coerceToText(m) else null
                if (clip == null || clip.toString().trim().isEmpty()) {
                    Toast.makeText(m, R.string.guide_clip_empty, Toast.LENGTH_LONG).show()
                } else if (Settings.saveClientId(m, clip.toString(), false)) {
                    Toast.makeText(m, R.string.guide_id_saved, Toast.LENGTH_LONG).show()
                    page.rebuild()
                }
            })
            SettingsRow(Icons.KEY, m.getString(R.string.guide_type), onClick = { Settings.clientIdDialog(m) { page.rebuild() } })
        }
        SettingsCaption(m.getString(R.string.guide_step3_note))
        SettingsGroup(m.getString(R.string.guide_step4)) {
            if (Spotify.loggedIn()) {
                SettingsRow(Icons.CHECK, Widgets.nonEmpty(Spotify.userName, m.getString(R.string.connected)))
            } else {
                SettingsRow(Icons.LINK, m.getString(R.string.connect_spotify),
                    if (Spotify.configured()) null else m.getString(R.string.guide_need_id), onClick = {
                        if (!Spotify.configured()) Toast.makeText(m, R.string.guide_need_id, Toast.LENGTH_LONG).show()
                        else Spotify.login(m)
                    })
            }
        }
        SettingsCaption(m.getString(R.string.guide_step4_note))
        SettingsGroup(m.getString(R.string.guide_quota)) {
            SettingsRow(Icons.PROFILE, m.getString(R.string.open_signin),
                m.getString(if (SpotifyOpen.signedIn()) R.string.open_signed_in else R.string.open_signed_out), onClick = {
                    if (!SpotifyOpen.signedIn()) SpotifyOpen.signIn(m) { page.rebuild() }
                })
        }
        SettingsCaption(m.getString(R.string.guide_quota_note))
        SettingsGroup(m.getString(R.string.guide_trouble)) {
            SettingsRow(Icons.GLOBE, m.getString(R.string.open_dashboard), onClick = { Settings.SetupGuidePage.openDashboard(m) })
        }
        SettingsCaption(m.getString(R.string.guide_trouble_note, Spotify.REDIRECT))
    }
}

@Composable
private fun SettingsMain(m: MainActivity) {
    Column(Modifier.fillMaxWidth()) {
        SettingsGroup(m.getString(R.string.set_account)) {
            val who = if (Spotify.loggedIn()) Widgets.nonEmpty(Spotify.userName, m.getString(R.string.connected)) else m.getString(R.string.not_connected)
            SettingsRow(Icons.PROFILE, "Spotify", who, onClick = { m.push(Settings.AccountPage(m)) })
        }
        SettingsGroup(m.getString(R.string.set_application)) {
            SettingsRow(Icons.SETTINGS, m.getString(R.string.set_general), onClick = { m.push(Settings.GeneralPage(m)) })
            SettingsRow(Icons.APPEARANCE, m.getString(R.string.set_appearance), onClick = { m.push(Settings.AppearancePage(m)) })
            // (user 2026-12-02: the bottom bar's tabs, their order, the source switch, folding and the search side)
            SettingsRow(Icons.SIDEBAR, m.getString(R.string.nav_bar), onClick = { m.push(NavBarPage(m)) })
            SettingsRow(Icons.CONTENT, m.getString(R.string.set_content), onClick = { m.push(Settings.ContentPage(m)) })
            SettingsRow(Icons.WAVE, m.getString(R.string.set_playback), onClick = { m.push(Settings.PlaybackPage(m)) })
            SettingsRow(Icons.HEADPHONES, m.getString(R.string.sound_title), onClick = { m.push(Settings.BitPerfectAssistPage(m)) })
            SettingsRow(Icons.LYRICS, m.getString(R.string.set_lyrics), onClick = { m.push(Settings.LyricsPage(m)) })
            SettingsRow(Icons.STORAGE, m.getString(R.string.set_storage), onClick = { m.push(Settings.StoragePage(m)) })
        }
        SettingsGroup(null) {
            SettingsRow(Icons.INFO, m.getString(R.string.set_about), MainActivity.VERSION, onClick = { m.push(Settings.AboutPage(m)) })
            SettingsRow(Icons.HOME, m.getString(R.string.tour_title), onClick = { m.push(Settings.TourPage(m)) })
            // (user 2026-12-02, "테스터가 직접 불만 업로드 할수 있게"): what they write and their screenshots, to GitHub
            SettingsRow(Icons.NOTE, m.getString(R.string.feedback_title), onClick = { m.push(FeedbackPage(m)) })
        }
        // (user 2026-12-02, "원 터치로 니가 필요한 검증동작 수행하고 자동 결과 레포트까지"): every on-device check in one tap
        SettingsGroup(m.getString(R.string.debug_group)) {
            SettingsRow(Icons.CHECK, m.getString(R.string.selftest_title), SelfTest.summaryLine(m), onClick = { m.push(SelfTestPage(m)) })
            // (user 2026-12-03, "다 써봐"): two open-source lyrics views on the playing song, to pick from (LyricsLab)
            SettingsRow(Icons.LYRICS, m.getString(R.string.lyrics_lab_title), onClick = { m.push(Settings.LyricsLabPage(m)) })
        }
    }
}

@Composable
private fun CoverFills(page: Settings.CoverFillPage) {
    val m = page.main
    val es = CoverFill.entries(m)
    Column(Modifier.fillMaxWidth()) {
        SettingsGroup(null) {
            // (user 2026-12-02, "재생성 로직이 왜 다음에 보일때야, 그러면 걍 삭제잖아": made again now, the old one kept till then)
            SettingsRow(Icons.REPEAT, m.getString(R.string.cover_fills_redo_all), onClick = { page.redo(m, null) })
            SettingsRow(Icons.CLOSE, m.getString(R.string.cover_fills_delete_all), onClick = {
                CoverFill.forget(m, null, false)
                page.changed(m, R.string.cleared)
            })
        }
        SettingsCaption(m.getString(if (es.isEmpty()) R.string.cover_fills_empty else R.string.cover_fills_note))
        for (e in es) {
            SettingsGroup(e.label ?: m.getString(R.string.cover_fills_unnamed)) {
                if (e.files.isNotEmpty()) CoverFillPicture(e.files[0])
                val value = when {
                    e.off -> m.getString(R.string.cover_fills_off_now)
                    CoverFill.isRedoing(e.id) -> m.getString(R.string.cover_fills_redoing)
                    else -> Settings.StoragePage.mb(e.bytes)
                }
                SettingsRow(Icons.REPEAT, m.getString(if (e.off) R.string.cover_fills_on else R.string.cover_fills_redo), value, onClick = {
                    if (e.off) {
                        CoverFill.forget(m, e.id, false)
                        page.changed(m, R.string.cover_fills_redone)
                    } else page.redo(m, e.id)
                })
                if (!e.off) SettingsRow(Icons.CLOSE, m.getString(R.string.cover_fills_off), onClick = {
                    CoverFill.forget(m, e.id, true)
                    page.changed(m, R.string.cover_fills_off_done)
                })
            }
        }
    }
}

/** The extended cover, as the View page's ImageView showed it: fitted, padded 16 / 12dp, 220dp tall at most with the padding. */
@Composable
private fun CoverFillPicture(file: java.io.File) {
    val bmp = remember(file.path, file.lastModified()) {
        android.graphics.BitmapFactory.decodeFile(file.absolutePath, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 })
    } ?: return
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        val h = minOf(maxWidth * (bmp.height.toFloat() / bmp.width), 220.dp - 24.dp)
        Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().height(h), contentScale = ContentScale.Fit)
    }
}

@Composable
private fun Content(page: Settings.ContentPage) {
    val m = page.main
    Column(Modifier.fillMaxWidth()) {
        // (user 2026-12-01: every row the home shows, not only two)
        SettingsGroup(m.getString(R.string.set_home_sections)) {
            Pages.HOME_ROWS.forEachIndexed { i, id ->
                SettingsToggleRow(Settings.ContentPage.homeRowIcon(id), m.getString(Pages.HOME_ROW_TITLES[i]), "home_$id", true) { m.reloadContent() }
            }
        }
        // device music: albums tagged "Name Disc 1", "Name Disc 2"… shown as one album
        SettingsGroup(m.getString(R.string.source_local)) {
            SettingsToggleRow(Icons.ALBUM, m.getString(R.string.merge_discs), "merge_discs", true) { LocalMusic.reload(m) { m.reloadContent() } }
        }
        SettingsCaption(m.getString(R.string.merge_discs_note))
        // home order: each section with up / down buttons
        val order = Pages.homeOrder(m)
        SettingsGroup(m.getString(R.string.home_order)) {
            order.forEachIndexed { i, key ->
                SettingsRow(0, m.getString(Pages.homeTitle(key)), separatorAbove = i > 0) {
                    MoveButton(true, i > 0, "home_up_$i") { page.moveHome(order, i, -1) }
                    MoveButton(false, i < order.size - 1, "home_down_$i") { page.moveHome(order, i, 1) }
                }
            }
        }
        SettingsGroup(null) {
            SettingsRow(Icons.REPEAT, m.getString(R.string.home_order_reset), onClick = {
                MainActivity.prefs(m).edit().remove("home_order").apply()
                m.reloadContent()
                page.rebuild()
            })
        }
    }
}

/** [Settings.ContentPage]'s move button: a chevron in a 40dp circle, accent when it can move, grey when it cannot. */
@Composable
private fun MoveButton(up: Boolean, enabled: Boolean, tag: String, onClick: () -> Unit) {
    var mod = Modifier.size(40.dp).testTag(tag)
    if (enabled) mod = mod.clip(CircleShape).clickable(remember { MutableInteractionSource() }, RowRipple, onClick = onClick)
    SettingsIcon(Icons.CHEVRON_UP, 18f, if (enabled) Ui.ACCENT else Ui.text3(), if (up) mod else mod.rotate(180f))
}
