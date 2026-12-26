package com.oneuibook.siren.next.desktop.screens.settings

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.playback.SongVideos

/** 설정 > 화면: whether songs that are videos offer their picture. (A PC's network costs nothing: no "Wi-Fi only" to choose.) */
internal fun VideoRows(app: PcApp): List<Settings> = listOf(Settings(R.string.video_setting,
    Setting.Turn(R.string.pc_video_show, R.string.pc_video_note, { app.videos.mode != SongVideos.Mode.OFF }) { app.videos.choose(if (it) SongVideos.Mode.WIFI else SongVideos.Mode.OFF) }))
