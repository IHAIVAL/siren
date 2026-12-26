package com.oneuibook.siren.next.watch

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.settings.Tour
import com.oneuibook.siren.next.settings.WatchNotice
import com.oneuibook.siren.next.settings.WatchSettings
import com.oneuibook.siren.next.watch.install.WatchApk
import com.oneuibook.siren.next.watch.install.WatchInstall
import com.oneuibook.siren.next.watch.install.WatchUpdate

/**
 * All the app knows of its watch app (docs/WATCH_PLAN.md). This folder (src/watch) is in the test builds only; the official one
 * has src/nowatch in its place, the same names with nothing behind them (user card 12-23 21:03 KST "정식 버전에서는 빼기":
 * Google's library that talks to the watch is closed source). Which build has which: next/build.gradle.kts, "the watch app".
 */
internal object Watch {
    /** Settings > 워치, by its title; null: there is none. */
    val title: Int? = R.string.watch_title
    private val page = Tour.Button(R.string.tour_watch_open, "watch")
    /** Its card in the guide and in the news, shown where the APK has the watch app inside ([inside]). */
    val guide: Tour.Card? = Tour.Card(BIcon.WATCH, R.string.tour_watch_t, R.string.tour_watch_b, button = page, watch = true)
    val news: Tour.Card? = Tour.Card(BIcon.WATCH, R.string.news_watch_t, R.string.news_watch_b, button = page, watch = true)
    /** What its own list is called among the licences ([com.oneuibook.siren.next.settings.Licenses]). */
    val libraries: Int? = R.string.licenses_watch

    /** Siren's watch app put on the watch from Settings > 워치 (docs/WATCH_INSTALL_PLAN.md). */
    lateinit var install: WatchInstall

    /** The one the watch has brought up to this app's build, over Bluetooth (4.5 there). */
    lateinit var update: WatchUpdate

    /** The app starts. */
    fun start(app: SirenApp) { install = WatchInstall.of(app); update = SirenWatch.update(app) }

    /** On a phone whose watch has Siren: the watch's Now Bar (docs/WATCH_PLAN.md 8), and its Siren going along with this one. */
    fun follow(app: SirenApp) = SirenWatch.follow(app)

    /** The watch app is on its way: the test app does not go to sleep over it. */
    val busy: Boolean get() = update.busy

    /** The watch's Siren did not go along by itself: said once, with the way to Settings > 워치 ([open]). */
    @Composable fun Notice(a: Activity, open: () -> Unit) = WatchNotice(a, update, open)

    fun inside(c: Context): Boolean = WatchApk.inside(c)

    @Composable fun Page() = WatchSettings()

    /**
     * For the self test: the watch app inside this one, looked through as before an install, and how the last install from here went:
     * whether all is well, in a few words, the rest. Never the key, digits, the watch's name or its address.
     */
    fun report(app: SirenApp): Triple<Boolean, String, String>? {
        val (apk, wrong) = WatchApk.take(app)
        return Triple(wrong == null || wrong == WatchApk.Wrong.NOT_INSIDE,
            if (apk != null) "inside: build " + apk.build + ", " + apk.bytes.size / 1024 + " KB" else "inside: " + wrong,
            "a watch's Siren last said it is build: " + (SirenWatch.said.value?.build ?: "nothing yet") + "\nlast install from here: " + install.last.ifEmpty { "none in this run" } +
                "\nlast update over Bluetooth: " + update.last.ifEmpty { "none in this run" })
    }
}
