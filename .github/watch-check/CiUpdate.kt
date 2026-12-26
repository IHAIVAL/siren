package com.oneuibook.siren.next.wear

import android.app.Activity
import android.net.Uri
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.oneuibook.siren.next.watch.WatchOffer
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The watch app's own update on an emulated watch (.github/watch-check), which no phone can be paired with: a newer watch app in
 * /data/local/tmp is given to it as one that came from the phone. `here`: from where the file is whole on. `loop`: over a real
 * channel, from the watch to itself, where Play services allows that. Lines: `update …` (what the phone would be told).
 */
internal object CiUpdate {
    /** Has the watch ask the user, as one would that does not let Siren go by itself. */
    @JvmField var ask = false
    private fun say(s: String) { Log.i("SirenCI", "update $s") }

    fun start(a: Activity) {
        val i = a.intent ?: return
        val what = i.getStringExtra("ci") ?: return
        i.removeExtra("ci")
        ask = i.getStringExtra("ask") == "1"
        val c = a.applicationContext
        thread {
            try {
                val f = File("/data/local/tmp/next-watch.apk")
                val sum = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
                val o = WatchOffer(i.getStringExtra("build")!!.toLong(), f.length(), sum)
                if (what == "here") SelfUpdate.go {
                    if (SelfUpdate.offered(c, o, "ci")) { f.copyTo(SelfUpdate.file(c), true); SelfUpdate.arrived(c) }
                } else {
                    val own = Tasks.await(Wearable.getNodeClient(c).localNode, 10, TimeUnit.SECONDS)
                    val channels = Wearable.getChannelClient(c)
                    val ch = Tasks.await(channels.openChannel(own.id, o.path), 20, TimeUnit.SECONDS)
                    val g = File(c.cacheDir, "out.apk"); f.copyTo(g, true)
                    Tasks.await(channels.registerChannelCallback(ch, object : ChannelClient.ChannelCallback() {
                        override fun onOutputClosed(ch: ChannelClient.Channel, reason: Int, code: Int) = say("info output closed $reason")
                        override fun onChannelClosed(ch: ChannelClient.Channel, reason: Int, code: Int) = say("info channel closed $reason")
                    }), 10, TimeUnit.SECONDS)
                    Tasks.await(channels.sendFile(ch, Uri.fromFile(g)), 60, TimeUnit.SECONDS)
                    say("info sending")
                }
            } catch (e: Throwable) { say("info no way: $e") }
        }
    }
}
