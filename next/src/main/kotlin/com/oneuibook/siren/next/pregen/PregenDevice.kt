package com.oneuibook.siren.next.pregen

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import java.io.File

/**
 * What [Pregen] asks of the phone; the PC's answers are in ui/src/desktopMain under the same name. Its background runs are a
 * [android.app.job.JobScheduler] job (no library): on an unmetered network, the battery not low, the device idle and, unless
 * turned off, while charging.
 */
object PregenDevice {
    /** Settings: the toggles changed (or the app started): the background job is set up, or taken away. */
    fun schedule(ctx: Context) {
        // (none with the test app's sleep mode on: nothing is planned there, rest/Dormant)
        val js = com.oneuibook.siren.next.rest.Dormant.jobs(ctx) ?: return
        if (!Pregen.enabled(ctx)) { js.cancel(Pregen.JOB_PERIODIC); js.cancel(Pregen.JOB_SOON); Pregen.stop(); return }
        val charging = Pregen.chargingOnly(ctx)
        val have = runCatching { js.getPendingJob(Pregen.JOB_PERIODIC) }.getOrNull()
        // (scheduled again only when it changed: scheduling resets the period; 2.0.0 F1: jobs set up before without the
        // device-idle condition are set up again with it)
        if (have == null || have.isRequireCharging != charging || !have.isRequireDeviceIdle) {
            js.schedule(Pregen.builder(ctx, Pregen.JOB_PERIODIC, charging).setPeriodic(6 * 3600_000L, 3600_000L).build())
            // the first run as soon as the conditions are met
            js.schedule(Pregen.builder(ctx, Pregen.JOB_SOON, charging).build())
        }
    }

    /** Settings: "충전 중일 때만" changed: the job is taken away and set up again with it. */
    fun reschedule(c: Context) {
        com.oneuibook.siren.next.rest.Dormant.jobs(c)?.cancel(Pregen.JOB_PERIODIC)
        schedule(c)
    }

    /** The liked list as [Pregen.Env.likedList] keeps it. */
    fun likedFile(app: SirenApp): File = File(Pregen.dir(app), Pregen.LIST_FILE)
    fun onScreen(app: SirenApp): Boolean = app.onScreen
    /** Siren on screen or playing (F1). */
    fun busy(app: SirenApp): Boolean = app.onScreen || runCatching { app.store.value.playback.playing }.getOrDefault(false)
    /** Canvas clips can be asked for. */
    @Suppress("UNUSED_PARAMETER") fun canvas(app: SirenApp): Boolean = true

    /**
     * A quiet notification with the run's progress while it goes (user 2026-12-02): songs gone through of the liked
     * songs, and how many are ready. Only when the app may post notifications; at the end a summary stays.
     */
    class Bar(c: Context) {
        private val ctx = c.applicationContext
        private val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        private var last = -1L
        private var made = false

        private fun channel() {
            if (made || nm == null) return
            nm.createNotificationChannel(android.app.NotificationChannel(CH, ctx.getString(R.string.pregen_group), android.app.NotificationManager.IMPORTANCE_LOW))
            made = true
        }

        private fun open() = android.app.PendingIntent.getActivity(ctx, 0,
            android.content.Intent(ctx, com.oneuibook.siren.next.MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP),
            android.app.PendingIntent.FLAG_IMMUTABLE)

        fun show(pos: Int, total: Int, ready: Int, song: String?) {
            if (nm == null || !nm.areNotificationsEnabled()) return
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - last < 1500) return
            last = now
            runCatching {
                channel()
                val pct = if (total <= 0) 0 else minOf(100, ready * 100 / total)
                val text = ctx.getString(R.string.pregen_progress, ready, total, pct) + if (song.isNullOrEmpty()) "" else "\n" + song
                nm.notify(NOTIFY_ID, android.app.Notification.Builder(ctx, CH)
                    .setSmallIcon(R.drawable.ic_stat_siren)
                    .setContentTitle(ctx.getString(R.string.pregen_notify_title, minOf(pos + 1, total), total))
                    .setContentText(text)
                    .setStyle(android.app.Notification.BigTextStyle().bigText(text))
                    .setProgress(maxOf(1, total), minOf(pos, total), total <= 0)
                    .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open())
                    .build())
            }   // (no permission on Android 13+: Settings shows the progress)
        }

        fun done(sum: IntArray?) {
            runCatching {
                nm?.cancel(NOTIFY_ID)
                if (sum == null || nm == null || !nm.areNotificationsEnabled()) return
                channel()
                val text = ctx.getString(R.string.pregen_done_text, sum[0], sum[1], sum[2], sum[3])
                nm.notify(NOTIFY_ID, android.app.Notification.Builder(ctx, CH)
                    .setSmallIcon(R.drawable.ic_stat_siren)
                    .setContentTitle(ctx.getString(R.string.pregen_done_title))
                    .setContentText(text)
                    .setStyle(android.app.Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true).setContentIntent(open())
                    .build())
            }
        }
    }

    private const val CH = "pregen"
    private const val NOTIFY_ID = 4107
}

/**
 * The job's conditions: a network without a data plan, battery not low, charging unless turned off, and (2.0.0 item 9,
 * F1: it ran right after the first connect while the app was in use) the device idle, i.e. not in use for a while.
 */
internal fun Pregen.builder(ctx: Context, id: Int, charging: Boolean): JobInfo.Builder =
    JobInfo.Builder(id, ComponentName(ctx, PregenJob::class.java))
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
        .setRequiresBatteryNotLow(true)
        .setRequiresCharging(charging)
        .setRequiresDeviceIdle(true)

/** The background job that runs [Pregen] (on Wi-Fi, battery not low, while charging unless turned off). */
class PregenJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        if (!Pregen.enabled(this) || com.oneuibook.siren.next.rest.Dormant.jobs(this) == null) return false
        // (the first run, cut short by the network: tried again; the periodic one comes again by itself)
        return Pregen.start(this, false, { complete -> jobFinished(params, !complete && params.jobId == Pregen.JOB_SOON) })
    }

    override fun onStopJob(params: JobParameters): Boolean {
        Pregen.stop()
        return true
    }
}
