package com.oneuibook.siren.next.settings

/**
 * What a settings backup may hold on this kind of device ([SettingsBackup.allowed]). Of the PC's own settings (`pc_…`) only
 * the user's choices go along: the music folders, Soloist, the window's parts and the volume are this computer's. And what
 * only a phone can do (its widgets, the car, the lock screen, mobile data) is not taken from a phone's file, so it does not
 * come back to a phone as it was then in the PC's. A phone setting the PC gets later is no such thing: it stays out of [PHONE].
 */
internal object BackupHere {
    private val CHOSEN = setOf("pc_language", "pc_close_to_tray", "pc_update_auto")
    private val PHONE = setOf(
        "lock_screen_lyrics", "card_mode", "card_lyric_sp", "car_lyric_line", "remote_card", "unfold_player", "pause_on_unplug", "resume_after_focus",
        "test_sleep", "frame_messages", "web_player_rests", "wired_lossless", "nav_tabs", "nav_collapse", "nav_search_left", "nav_names", "fold_column", "column_view", "library_column_folded", "haptics", "net_mobile", "net_cache_mb",
        "pregen_charging", "lyr_video_ocr_charging", "selftest_auto_upload", "update_auto", "update_notify",
    )

    fun has(key: String): Boolean = if (key.startsWith("pc_")) key in CHOSEN else key !in PHONE && !key.startsWith("style_")
}
