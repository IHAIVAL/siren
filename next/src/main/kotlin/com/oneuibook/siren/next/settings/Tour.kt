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
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.Route
import kotlin.math.abs

/**
 * A short tour of the main features, one card at a time (buttons or a sideways swipe), shown once on the first launch
 * and again from Settings (old Settings.TourPage, user 12-02 "배포 전에 앱 튜토리얼 필요"). The last card leads into the
 * Spotify setup guide when no Client ID is saved.
 *
 * Differs from 0.20.0 (PORT_PLAN P1): eight cards, not nine (the card on app playlists and sending to Spotify comes
 * back with those, P3); no Apple Music (on hold); song info and the queue as Next opens them.
 */
object Tour {
    const val PREF_SEEN = "tour_seen_v1"
    /** Tests start the app many times: the tour opens by itself only on a device, or when a test asks. */
    var autoInTests = false

    val ICONS = listOf(BIcon.HOME, BIcon.PLAY, BIcon.LYRICS, BIcon.INFO, BIcon.SIDEBAR, BIcon.LIST, BIcon.CHECK, BIcon.PROFILE)
    val TITLES = listOf(R.string.tour_1_t, R.string.tour_2_t, R.string.tour_3_t, R.string.tour_4_t, R.string.tour_5_t,
        R.string.tour_6_t, R.string.tour_8_t, R.string.tour_9_t)
    val BODIES = listOf(R.string.tour_1_b, R.string.tour_2_b, R.string.tour_3_b, R.string.tour_4_b, R.string.tour_5_b,
        R.string.tour_6_b, R.string.tour_8_b, R.string.tour_9_b)

    /** First launch only (after an update too, once); never under Robolectric unless asked. */
    fun shouldAutoShow(prefs: SharedPreferences): Boolean {
        if (android.os.Build.FINGERPRINT == "robolectric" && !autoInTests) return false
        return !prefs.getBoolean(PREF_SEEN, false)
    }

    fun markSeen(prefs: SharedPreferences) = prefs.edit().putBoolean(PREF_SEEN, true).apply()

    /** Closes the tour; without a Client ID it goes on straight into the setup guide (old TourPage.finish). */
    fun finish(m: BrowseModel) {
        markSeen(m.prefs)
        m.back()
        if (m.auth?.configured != true) m.open(Route.Settings("guide"))
    }

    /** A sideways swipe of [dx], [dy] (dp) turns the page: far enough and mostly sideways (old fling: 48dp, 1.5×). */
    fun turn(dx: Float, dy: Float): Int = when {
        abs(dx) < 48f || abs(dx) < abs(dy) * 1.5f -> 0
        dx < 0f -> 1
        else -> -1
    }
}

@Composable
internal fun TourPage(m: BrowseModel) {
    val look = LocalLook.current
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { Tour.markSeen(m.prefs) }
    val n = Tour.TITLES.size
    val last = step == n - 1
    fun go(i: Int) { step = i.coerceIn(0, n - 1) }
    val d = LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 20.dp), contentAlignment = Alignment.TopCenter) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.width(min(440.dp, maxWidth - 36.dp)).background(look.card, shape)
                .border(0.6.dp, if (look.dark) androidx.compose.ui.graphics.Color(0x18FFFFFF) else androidx.compose.ui.graphics.Color(0x0E000000), shape)
                .pointerInput(Unit) {
                    var dx = 0f; var dy = 0f
                    detectDragGestures(onDragStart = { dx = 0f; dy = 0f }, onDragEnd = {
                        when (Tour.turn(dx / d, dy / d)) { 1 -> if (step < n - 1) step++; -1 -> if (step > 0) step-- }
                    }) { ch, drag -> ch.consume(); dx += drag.x; dy += drag.y }
                }
                .padding(start = 24.dp, end = 24.dp, top = 30.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(64.dp).background(look.accent.copy(alpha = if (look.dark) 0.18f else 0.10f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Tour.ICONS[step], look.accent, Modifier.size(32.dp), size = 30f)
            }
            BasicText("${step + 1} / $n", Modifier.padding(top = 16.dp), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = look.text2))
            BasicText(stringResource(Tour.TITLES[step]), Modifier.padding(top = 6.dp),
                style = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = look.text, textAlign = TextAlign.Center))
            var body = stringResource(Tour.BODIES[step])
            if (last) body += "\n\n" + stringResource(if (m.auth?.configured == true) R.string.tour_9_ready else R.string.tour_9_setup)
            BasicText(body, Modifier.fillMaxWidth().padding(top = 16.dp), style = TextStyle(fontSize = 15.sp, color = look.text, lineHeight = 15.sp * 1.4f))
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.Center) {
                repeat(n) { i ->
                    Box(Modifier.padding(horizontal = 3.dp).size(if (i == step) 18.dp else 7.dp, 7.dp)
                        .background(if (i == step) look.accent else look.text2.copy(alpha = 0.35f), CircleShape))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                val left = stringResource(if (step == 0) R.string.tour_skip else R.string.tour_prev)
                Box(Modifier.height(44.dp).pressable(Press.BUTTON, { if (step == 0) Tour.finish(m) else go(step - 1) })
                    .semantics { contentDescription = left }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                    BasicText(left, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
                }
                Spacer(Modifier.weight(1f))
                val right = stringResource(when { !last -> R.string.tour_next; m.auth?.configured == true -> R.string.tour_done; else -> R.string.setup_spotify })
                Box(Modifier.height(44.dp).background(look.accent, CircleShape).pressable(Press.BUTTON, { if (!last) go(step + 1) else Tour.finish(m) })
                    .semantics { contentDescription = right }.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                    BasicText(right, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = androidx.compose.ui.graphics.Color.White))
                }
            }
        }
    }
}
