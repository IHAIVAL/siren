package com.oneuibook.siren.next.desktop.design

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.layout.Box as Place
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.ui.CoverStage
import com.oneuibook.siren.next.ui.StageNow

/**
 * [art]'s cover as the user has it stand, a record or a framed print ([CoverLook]), in its place [at] of [modifier]'s box; drawn as on
 * the phone. [look]: how much of it is that and not the square cover with corners of [radius] (a moving one takes its place), [k]: how
 * much of it there is. The record turns with the song ([Beat.record]); [now] false: its song has gone, it stays as it stood.
 */
@Composable
internal fun ShapedCover(app: PcApp, art: Art, at: Place, now: Boolean, modifier: Modifier = Modifier.fillMaxSize(), radius: Float = 0f, k: () -> Float = { 1f }, look: () -> Float = { 1f }) {
    val record = app.beat.record
    val much by rememberUpdatedState { look() * k() }
    val there by remember { derivedStateOf { much() > 0f } }
    if (now && there && Looks.coverLook == CoverLook.LP) DisposableEffect(Unit) { app.beat.records++; onDispose { app.beat.records-- } }
    // (as it is when the song goes, not as it was when that came)
    val stood = remember(now) { record.still() }
    CoverStage(art, { at }, { StageNow(radius = radius, coverK = k(), look = look(), wide = WIDE) }, modifier, coverOnly = true, turns = record.takeIf { now }, turn = { stood })
}

/** The cover is no whole pane's width here, and what stands in its place needs no air at its sides: it is as large as the place is high. */
private const val WIDE = 1.2f
