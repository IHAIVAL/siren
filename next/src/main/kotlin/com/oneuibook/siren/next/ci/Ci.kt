package com.oneuibook.siren.next.ci

import android.app.Activity
import android.content.Intent
import android.util.Log
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.SirenApp
import java.util.concurrent.ConcurrentHashMap

/**
 * The real APK checked on an emulator (project rule 12-05, after b25/b30: "실제 APK를 에뮬레이터에 깔고 탭·스크롤·재생·
 * 분할을 확인"): only in an APK built with `-PsirenCiHooks=true` ([BuildConfig.CI_HOOKS]); every other build, the ones
 * people install included, has none of this switched on.
 *
 * In such a build the app talks to a made-up Spotify ([CiSpotify]: six songs, an album, a playlist, a queue) and its
 * in-app player's page loads a stand-in for Spotify's SDK that plays a tone through the same WebView sound path, so the
 * whole chain from a finger on ⏯ to the sound and back to the screen runs as on a phone, without an account.
 *
 * The emulator's script drives the app with real touches (`adb shell input`). It asks where things are with
 * `am start -n <package>/.MainActivity -a io.github.ihaival.siren.next.CI --es do rects|state`, answered on logcat tag
 * SirenCI as `done <step> name=l,t,r,b ...` (window pixels).
 */
object Ci {
    val on: Boolean = BuildConfig.CI_HOOKS
    const val ACTION = "io.github.ihaival.siren.next.CI"
    private const val TAG = "SirenCI"

    /** Where the marked elements were last laid out (window px). */
    val rects = ConcurrentHashMap<String, IntArray>()
    /** What the shell says about itself (open, expand, lyrics, sheet, the window's kind). */
    @Volatile var state: () -> String = { "" }
    /** The script's reset between its sections: panels shut, the player shut (false) or open (true). Set by the player screen. */
    @Volatile var reset: (Boolean) -> Unit = {}

    /** A line for the emulator's log (who took or lost the sound, what the player's page reported); nothing in other builds. */
    fun note(msg: String) { if (on) Log.i(TAG, "note t=" + android.os.SystemClock.uptimeMillis() + " " + msg) }

    fun handle(a: Activity, i: Intent?): Boolean {
        if (!on || i == null || i.action != ACTION) return false
        val step = i.getStringExtra("do") ?: "state"
        i.action = Intent.ACTION_MAIN
        val app = a.application as SirenApp
        a.window.decorView.post {
            when (step) {
                // (as the old app's CiHooks.seed: the album from its first song)
                "seed" -> app.spotify.playContext(CiSpotify.ALBUM_URI, CiSpotify.trackUri(0), CiSpotify.uris(), 0)
                "pause" -> if (app.store.value.playback.playing) app.spotify.toggle()
                "netlab" -> CiNet.start(app, i.getStringExtra("pin").orEmpty(), i.getStringExtra("only").orEmpty())
                "linux" -> if (BuildConfig.TEST_APP) kotlin.concurrent.thread {
                    val linux = com.oneuibook.siren.next.spotify.soloist.LinuxRuntime(app, com.oneuibook.siren.next.spotify.soloist.RuntimeCheck.FOLDER)
                    val said = runCatching { com.oneuibook.siren.next.spotify.soloist.RuntimeCheck.run(linux).map { it.said } }.getOrElse { listOf("failed $it") }
                    said.forEach { Log.i(TAG, "linux $it") }
                    Log.i(TAG, "linux checked ${linux.unusable ?: "usable"}")
                }
                "soloist" -> if (BuildConfig.TEST_APP) kotlin.concurrent.thread { CiSoloist.run(app) { Log.i(TAG, "soloist $it") } }
                // (Settings > Debug's graphics check; "anew": with its comparison, whatever displays there are; "die": its process ends as by a faulty driver)
                "graphics" -> if (BuildConfig.TEST_APP) {
                    java.io.File(app.cacheDir, GraphicsCheck.DIE).run { if (i.hasExtra("die")) writeText("") else delete() }
                    GraphicsCheck.press(app, i.hasExtra("anew"))
                }
                "graphics-said" -> GraphicsCheck.run { (lines() + WayTrial.lines()).lines().forEach { Log.i(TAG, "graphics $it") }; Log.i(TAG, "graphics now $now done $done pid ${android.os.Process.myPid()} | ${com.oneuibook.siren.next.GraphicsRoom.line().trim()} | ${DrawnBy.line().trim()}") }
                "close" -> reset(false)
                "open" -> reset(true)
            }
            a.window.decorView.postDelayed({
                val r = rects.entries.sortedBy { it.key }.joinToString(" ") { (k, v) -> "$k=${v.joinToString(",")}" }
                val s = app.store.value
                Log.i(TAG, "done $step " + state() + " playing=" + s.playback.playing + " pos=" + s.playback.positionAt(android.os.SystemClock.elapsedRealtime()) +
                    " track=" + (s.track?.title ?: "-").replace(' ', '_') + " queue=" + s.upNext.size + " out=" + s.output.kind + " " + r)
            }, if (step == "seed") 1500L else 50L)
        }
        return true
    }
}

/**
 * True inside a picture of the player that is not the player (3.7.0 S4, the settings' [com.oneuibook.siren.next.settings.PlayerPreview]):
 * its parts are the player's own and must not stand in [Ci.rects] for the real ones.
 */
val LocalCiQuiet = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Names this element for the emulator's script ([Ci.rects]); nothing in other builds, nor in [LocalCiQuiet]'s pictures. */
fun Modifier.ciMark(name: String): Modifier = if (!Ci.on) this else composed {
    if (LocalCiQuiet.current) return@composed Modifier
    DisposableEffect(name) { onDispose { Ci.rects.remove(name) } }
    onGloballyPositioned { c ->
        val b = c.boundsInWindow()
        if (b.width <= 0f || b.height <= 0f) Ci.rects.remove(name)
        else Ci.rects[name] = intArrayOf(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
    }
}
