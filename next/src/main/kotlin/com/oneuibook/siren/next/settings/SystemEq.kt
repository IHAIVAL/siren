package com.oneuibook.siren.next.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect

/**
 * The phone's own equalizer (user 12-03 "EQ말인데 걍 시스템으로 넘기고 앱에선 빼지?"; old Eq): no equalizer in the app;
 * settings open the system one (Samsung's SoundAlive, or any app that answers the effect panel intent) and hide the
 * entry when nothing answers. The manifest needs a <queries> entry for the intent to be seen (API 30+).
 */
object SystemEq {
    const val REQUEST_PANEL = 79

    fun panel(c: Context, session: Int = 0): Intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
        .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, session)
        .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, c.packageName)
        .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)

    fun available(c: Context): Boolean = runCatching { panel(c).resolveActivity(c.packageManager) != null }.getOrDefault(false)

    /** Equalizer apps expect startActivityForResult (they read the calling package). */
    @Suppress("DEPRECATION")
    fun open(a: Activity): Boolean = runCatching { a.startActivityForResult(panel(a), REQUEST_PANEL) }.isSuccess
}
