package com.oneuibook.siren.next.desktop.screens.settings

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.settings.Looks

/** 설정 > 화면: whether Spotify's Canvas shows, and whether covers move. (The phone's third way, on Wi-Fi alone, is no choice for a PC.) */
internal fun CoverRows(app: PcApp): List<Settings> = listOf(Settings(R.string.pc_covers,
    Setting.Turn(R.string.pc_canvas, R.string.pc_canvas_note, { Looks.canvas != CanvasStore.Mode.OFF }) { Looks.setCanvas(app.prefs, if (it) CanvasStore.DEFAULT else CanvasStore.Mode.OFF); app.following.again() },
    Setting.Turn(R.string.pc_covers_move, R.string.pc_covers_move_note, { Looks.appleMotion }) { Looks.set(app.prefs, Looks.APPLE_MOTION, it); app.following.again() },
    Setting.Turn(R.string.motion_over_canvas, R.string.pc_motion_first_note, { Looks.motionFirst }) { Looks.set(app.prefs, Looks.MOTION_FIRST, it); app.following.again() }))
