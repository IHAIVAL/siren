package com.oneuibook.siren.next.desktop.screens.settings

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.settings.Looks

/** 설정 > 화면: whether covers move. */
internal fun CoverRows(app: PcApp): List<Settings> = listOf(Settings(R.string.pc_covers,
    Setting.Turn(R.string.pc_covers_move, R.string.pc_covers_move_note, { Looks.appleMotion }) { Looks.set(app.prefs, Looks.APPLE_MOTION, it); app.following.again() }))
