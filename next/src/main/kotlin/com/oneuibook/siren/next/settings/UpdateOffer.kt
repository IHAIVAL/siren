package com.oneuibook.siren.next.settings

import android.R as AndroidR
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look

/** The offer of a newer release: its notes ([ReleaseNotesView]), "update now" (download, check, install) or later. */
fun offer(a: Activity, r: Updater.Release) {
    UpdateNotice.offered(a, r.version)
    val b = AlertDialog.Builder(a).setTitle(a.getString(R.string.upd_available, r.version))
        .setPositiveButton(R.string.upd_now) { _, _ -> Updater.install(a, r) }.setNegativeButton(R.string.upd_later, null)
    val notes = ReleaseNotes.shown(r.notes)
    if (notes.isNotEmpty()) {
        val look = windowLook(a, b.context)
        val side = b.context.dp(AndroidR.attr.dialogPreferredPadding, 24.dp)
        b.setView(ComposeView(b.context).apply { setContent { CompositionLocalProvider(LocalLook provides look) { Notes(notes, r, side) } } })
    }
    val d = b.create()
    // (Compose looks for these from its window's root up, and a dialog's own window has none)
    d.window?.decorView?.apply { setViewTreeLifecycleOwner(a as ComponentActivity); setViewTreeSavedStateRegistryOwner(a) }
    d.show()
}

/** The notes between the window's title and its buttons, with a line at an edge where they go on. */
@Composable
private fun Notes(notes: List<ReleaseNotes.Block>, r: Updater.Release, side: Dp) {
    val line = LocalLook.current.separator
    val scroll = rememberScrollState()
    // (never higher than leaves the title and the buttons their room, whatever the phone's own window asks for)
    val most = (LocalConfiguration.current.screenHeightDp - 200).coerceAtLeast(120).dp
    ReleaseNotesView(notes, r.sizes, Modifier.fillMaxWidth().heightIn(max = most).padding(top = 8.dp).drawWithContent {
        drawContent()
        val w = size.width - 2 * side.toPx(); val h = 1.dp.toPx()
        if (scroll.canScrollBackward) drawRect(line, Offset(side.toPx(), 0f), Size(w, h))
        if (scroll.canScrollForward) drawRect(line, Offset(side.toPx(), size.height - h), Size(w, h))
    }.testTag("update_notes").verticalScroll(scroll).padding(start = side, end = side, top = 4.dp, bottom = 12.dp),
        tallest = minOf(340.dp, most * 0.8f),
        // (Korean between its words, as the phone's own text does)
        breaks = LineBreak.Simple.copy(wordBreak = LineBreak.WordBreak.Phrase))
}

/** The colours that fit the phone's own window, dark or light as that is: it follows the phone, not the app's theme. */
private fun windowLook(a: Activity, themed: Context): Look {
    val t = themed.obtainStyledAttributes(intArrayOf(AndroidR.attr.textColorPrimary))
    val dark = try { Color(t.getColor(0, 0xFF000000.toInt())).luminance() > 0.5f } finally { t.recycle() }
    val m = (a.application as? SirenApp)?.browse ?: return Look(dark)
    return Look(dark, m.app.accent(a, dark, cover = m.coverAccent))
}

private fun Context.dp(attr: Int, or: Dp): Dp {
    val t = obtainStyledAttributes(intArrayOf(attr))
    return try { t.getDimension(0, -1f).takeIf { it >= 0f }?.let { (it / resources.displayMetrics.density).dp } ?: or } finally { t.recycle() }
}
