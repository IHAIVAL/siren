package com.oneuibook.siren.next.wear

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.oneuibook.siren.next.watch.WatchAsk
import com.oneuibook.siren.next.watch.WatchOffer
import com.oneuibook.siren.next.watch.WatchTold
import com.oneuibook.siren.next.watch.WatchTold.How
import com.oneuibook.siren.next.watch.WatchWire
import java.io.File
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

/**
 * The watch app takes a newer one of itself from the phone's Siren and puts it in its own place (docs/WATCH_INSTALL_PLAN.md
 * 4.5): sent over Bluetooth, looked through, installed by the watch's own package installer. The watch asks nothing, as the
 * phone's first install allowed Siren that; where it does ask, one tap there does it.
 *
 * Nothing of it runs but while the phone sends, and nothing but this very app, newer and of the same key, is ever installed.
 */
internal object SelfUpdate {
    private const val CHANNEL = "update"
    const val ID = 2
    /** How many times its own size it needs: the file, the installer's copy, the app itself unpacked. */
    private const val ROOM = 4
    private const val WORD_S = 4L

    /** One thing at a time, in turn. */
    private val work = Executors.newSingleThreadExecutor { Thread(it, "self-update").apply { isDaemon = true } }
    /** Says it to the phone [node] (tests: noted only). Waits until it went: the update ends this process. */
    internal var say: (Context, String, WatchAsk) -> Unit = { c, node, a ->
        runCatching { Tasks.await(Wearable.getMessageClient(c).sendMessage(node, WatchWire.ASK, a.bytes()), WORD_S, TimeUnit.SECONDS) }
    }
    internal var onScreen: () -> Boolean = { WatchActivity.onScreen }

    private fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("update", Context.MODE_PRIVATE)
    fun file(c: Context) = File(c.filesDir, "update.apk")
    private fun mine(c: Context) = c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode

    fun tell(c: Context, how: How, word: String = "", node: String? = prefs(c).getString(NODE, null)) {
        if (node != null) say(c, node, WatchAsk(WatchAsk.UPDATE, have = WatchTold(how, word).toString(), build = mine(c)))
    }

    /** The phone [node] offers [o]. True: it is to be sent, to [file]. False: it is not, and the phone was told why. */
    fun offered(c: Context, o: WatchOffer, node: String): Boolean {
        val no = when {
            o.build <= mine(c) -> How.IN
            !c.packageManager.canRequestPackageInstalls() -> How.BARRED
            c.filesDir.usableSpace < o.bytes * ROOM -> How.FULL
            else -> null
        }
        if (no != null) { drop(c); tell(c, no, node = node); return false }
        val had = kept(c)
        prefs(c).edit().putString(NODE, node).apply()
        // (all of it came before, and waits: on with it)
        if (had == o) { arrived(c); return false }
        drop(c)
        prefs(c).edit().putString(OFFER, o.path).putString(NODE, node).apply()
        return true
    }

    /** The way closed early. (One that had come before is closed at once and stays.) */
    fun cut(c: Context) { if (kept(c) == null) drop(c) }

    /** What came whole and was not installed yet. */
    private fun kept(c: Context): WatchOffer? = prefs(c).getString(OFFER, null)?.let(WatchOffer::of)?.takeIf { file(c).length() == it.bytes }

    /** Forgets the offer and what came of it. */
    fun drop(c: Context) {
        prefs(c).edit().clear().apply()
        file(c).delete()
        c.getSystemService(NotificationManager::class.java).cancel(ID)
    }

    /** Whether what came is what was offered last. */
    fun awaits(c: Context, o: WatchOffer) = prefs(c).getString(OFFER, null) == o.path
    fun awaits(c: Context, session: Int) = prefs(c).getInt(SESSION, -1) == session

    /** All of it is there: looked through, then installed, once Siren is off the screen. */
    fun arrived(c: Context) {
        val o = kept(c)
        if (o == null || !right(c, o)) { val node = prefs(c).getString(NODE, null); drop(c); tell(c, How.BAD, node = node); return }
        if (onScreen() && !prefs(c).getBoolean(ASKS, false)) { tell(c, How.LATER); return }
        install(c, o)
    }

    private fun right(c: Context, o: WatchOffer): Boolean = runCatching {
        val pm = c.packageManager
        val it = pm.getPackageArchiveInfo(file(c).path, PackageManager.GET_SIGNING_CERTIFICATES)!!
        val me = pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        it.packageName == me.packageName && it.longVersionCode == o.build && o.build > me.longVersionCode && keys(it).any { k -> k in keys(me) }
    }.getOrDefault(false)

    private fun keys(p: PackageInfo): Set<String> {
        val s = p.signingInfo ?: return emptySet()
        return (if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory).orEmpty().map { it.toCharsString() }.toSet()
    }

    private fun install(c: Context, o: WatchOffer) {
        val pi = c.packageManager.packageInstaller
        // (one the watch asked about and nobody answered)
        prefs(c).edit().remove(SESSION).apply()
        c.getSystemService(NotificationManager::class.java).cancel(ID)
        pi.mySessions.forEach { runCatching { pi.abandonSession(it.sessionId) } }
        try {
            val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(c.packageName)
                setSize(o.bytes)
                setInstallReason(PackageManager.INSTALL_REASON_USER)
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            })
            prefs(c).edit().putInt(SESSION, id).apply()
            pi.openSession(id).use { s ->
                val sum = MessageDigest.getInstance("SHA-256")
                s.openWrite("siren.apk", 0, o.bytes).use { out ->
                    file(c).inputStream().use { it.copyTo(DigestOutputStream(out, sum), 1 shl 16) }
                    s.fsync(out)
                }
                // (of the very bytes the installer has)
                if (sum.digest().joinToString("") { "%02x".format(it) } != o.sum) {
                    s.abandon()
                    val node = prefs(c).getString(NODE, null)
                    drop(c); tell(c, How.BAD, node = node)
                    return
                }
                tell(c, How.HERE)
                s.commit(PendingIntent.getBroadcast(c, 0, Intent(c, UpdateWord::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender)
            }
        } catch (e: Exception) { failed(c, PackageInstaller.STATUS_FAILURE, e.javaClass.simpleName) }
    }

    /** The watch does not install it without the user: [confirm] is its own question. Over Siren at once, else behind a notification. */
    fun asks(c: Context, confirm: Intent) {
        prefs(c).edit().putBoolean(ASKS, true).apply()
        if (onScreen()) runCatching { c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        else if (NowBar.allowed(c)) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.update_title), NotificationManager.IMPORTANCE_HIGH))
            nm.notify(ID, Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_siren).setContentTitle(c.getString(R.string.update_title))
                .setContentText(c.getString(R.string.update_tap)).setAutoCancel(true).setLocalOnly(true)
                .setContentIntent(PendingIntent.getActivity(c, 1, confirm, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build())
        }
        tell(c, How.TAP)
    }

    fun failed(c: Context, status: Int, word: String?) {
        val node = prefs(c).getString(NODE, null)
        drop(c)
        tell(c, when (status) {
            PackageInstaller.STATUS_FAILURE_ABORTED -> How.DECLINED
            PackageInstaller.STATUS_FAILURE_STORAGE -> How.FULL
            else -> How.REFUSED
        }, word.orEmpty().take(80), node)
    }

    /** The first run of a new one, whoever installed it. */
    fun renewed(c: Context) {
        val node = prefs(c).getString(NODE, null)
        drop(c)
        tell(c, How.IN, node = node)
    }

    /** Siren comes on the screen: what the watch asked is asked again, over it. */
    fun shown(c: Context) { if (prefs(c).getBoolean(ASKS, false)) go { kept(c)?.let { o -> install(c, o) } } }

    /** Siren is off the screen: what waited for it goes on. */
    fun left(c: Context) { if (prefs(c).contains(OFFER) && !prefs(c).getBoolean(ASKS, false)) go { if (kept(c) != null) arrived(c) } }

    fun go(f: () -> Unit): Future<*> = work.submit(Runnable { runCatching(f) })

    private const val OFFER = "offer"
    /** The installer's number for it: what it says of an earlier one, given up here, means nothing any more. */
    private const val SESSION = "session"
    private const val NODE = "node"
    /** The watch wants the user's own word for it. */
    private const val ASKS = "asks"
}

/**
 * Where the phone's Siren brings the update (exported because Play services binds to it, only for the app with this package and
 * signing key; it knows one path). Play services itself writes what comes into the file, so nothing of Siren runs meanwhile.
 */
class UpdateDoor : WearableListenerService() {
    override fun onChannelOpened(ch: ChannelClient.Channel) {
        val o = WatchOffer.of(ch.path) ?: return
        val channels = Wearable.getChannelClient(this)
        SelfUpdate.go {
            if (SelfUpdate.offered(this, o, ch.nodeId)) channels.receiveFile(ch, Uri.fromFile(SelfUpdate.file(this)), false).addOnFailureListener { channels.close(ch) }
            else channels.close(ch)
        }.get()
    }

    override fun onInputClosed(ch: ChannelClient.Channel, reason: Int, code: Int) {
        val o = WatchOffer.of(ch.path) ?: return
        Wearable.getChannelClient(this).close(ch)
        // (cut on the way: the phone knows, and sends it again another time)
        SelfUpdate.go {
            if (!SelfUpdate.awaits(this, o)) return@go
            if (reason == ChannelClient.ChannelCallback.CLOSE_REASON_NORMAL) SelfUpdate.arrived(this) else SelfUpdate.cut(this)
        }.get()
    }
}

/** The system's word: the installer's on an update, and that this app was just replaced by another build of it. */
class UpdateWord : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext
        val done = goAsync()
        SelfUpdate.go { try { heard(app, i) } finally { done?.finish() } }
    }

    private fun heard(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED) { SelfUpdate.renewed(c); return }
        if (!SelfUpdate.awaits(c, i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1))) return
        when (val s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            // (the new one says so itself, as it starts)
            PackageInstaller.STATUS_SUCCESS -> {}
            PackageInstaller.STATUS_PENDING_USER_ACTION -> i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)?.let { SelfUpdate.asks(c, it) }
            else -> SelfUpdate.failed(c, s, i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        }
    }
}
