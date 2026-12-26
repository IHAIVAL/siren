package com.oneuibook.siren.next.pregen

import android.content.Context
import com.oneuibook.siren.next.SirenApp
import java.io.File

/** What [Pregen] asks of the PC (the phone's answers: next/…/pregen/PregenDevice.kt). When it runs by itself is the app's to watch ([Here]). */
object PregenDevice {
    /** The app's side, set at its start. */
    interface Here {
        /** The liked list as the app's one reader keeps it. */
        val likedFile: File
        /** The window is seen, or a song plays: one song at a time. */
        fun onScreen(): Boolean
        /** The PC is not at rest: a run by itself stops. */
        fun busy(): Boolean
        /** Canvas clips can be shown here, and asked for. */
        fun canvas(): Boolean
    }

    @Volatile var here: Here? = null

    /** (the app looks at the switches each time it looks whether to run) */
    fun schedule(ctx: Context) { if (!Pregen.enabled(ctx)) Pregen.stop() }
    fun reschedule(ctx: Context) = schedule(ctx)

    fun likedFile(app: SirenApp): File = here?.likedFile ?: File(Pregen.dir(app), Pregen.LIST_FILE)
    @Suppress("UNUSED_PARAMETER") fun onScreen(app: SirenApp): Boolean = here?.onScreen() ?: true
    @Suppress("UNUSED_PARAMETER") fun busy(app: SirenApp): Boolean = here?.busy() ?: true
    @Suppress("UNUSED_PARAMETER") fun canvas(app: SirenApp): Boolean = here?.canvas() ?: false

    /** How far a run is stands in the settings alone. */
    @Suppress("UNUSED_PARAMETER")
    class Bar(c: Context) {
        fun show(pos: Int, total: Int, ready: Int, song: String?) {}
        fun done(sum: IntArray?) {}
    }
}
