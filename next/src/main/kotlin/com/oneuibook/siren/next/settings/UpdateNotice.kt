package com.oneuibook.siren.next.settings

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.MainActivity
import com.oneuibook.siren.next.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * A notification when a newer Siren is out (user 12-22): once a day a JobScheduler job (no library) reads the project's
 * GitHub releases as [Updater] does, with the app closed too, on a network without a data plan and the battery not low.
 * Each version is told once, by the notification or by the app's own offer, whichever comes first. It follows
 * "자동으로 업데이트 확인" ([Updater.PREF_AUTO]) and has its own switch under it. The app never asks for the notification
 * permission for this: while Siren's notifications are off nothing is read, and Settings says so.
 */
object UpdateNotice {
    const val PREF = "update_notify"
    /** The newest version already told (this phone's own: not in the settings backup). */
    const val PREF_TOLD = "update_notified"
    const val JOB = 0x5175
    /** A tap on the notification: Settings > 정보 with the release's offer. */
    const val ACTION_OPEN = "com.oneuibook.siren.next.settings.OPEN_UPDATE"
    internal const val CHANNEL = "update"
    internal const val NOTIFY_ID = 4108
    private const val DAY = 24L * 60 * 60 * 1000

    /** Release builds only, as [Updater.autoCheck] (a release's APK does not install over a test build). Tests set it. */
    internal var released = BuildConfig.BUILD_TYPE == "release"

    private fun prefs(c: Context) = c.getSharedPreferences("siren", Context.MODE_PRIVATE)
    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)

    fun enabled(c: Context): Boolean = released && prefs(c).let { it.getBoolean(Updater.PREF_AUTO, true) && it.getBoolean(PREF, true) }

    /** The phone lets nothing through: Siren's notifications, or this kind of them, are off in its settings. */
    fun blocked(c: Context): Boolean {
        val nm = manager(c) ?: return true
        return !nm.areNotificationsEnabled() || nm.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE
    }

    /** At the app's start and when a switch changed: the daily job is set up, or taken away. */
    fun schedule(c: Context) {
        val ctx = c.applicationContext
        // (updated since: the notification for that version, or an older one, is over)
        val told = prefs(ctx).getString(PREF_TOLD, null)
        if (told != null && !Updater.newer(told, BuildConfig.VERSION_NAME)) manager(ctx)?.cancel(NOTIFY_ID)
        // (none with the test app's sleep mode on: nothing is planned there)
        val js = com.oneuibook.siren.next.rest.Dormant.jobs(ctx) ?: return
        if (!enabled(ctx)) { js.cancel(JOB); return }
        // (set up once: scheduling again starts its day over, and an app opened every day would never get to it)
        if (js.getPendingJob(JOB) == null) js.schedule(job(ctx))
    }

    internal fun job(ctx: Context): JobInfo = JobInfo.Builder(JOB, ComponentName(ctx, UpdateJob::class.java))
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
        .setRequiresBatteryNotLow(true)
        // (any time in the day's second half, so two runs are never close together)
        .setPeriodic(DAY, DAY / 2)
        .setPersisted(true)
        .build()

    /** The job's work: reads the releases off the main thread; [done] on it. */
    internal fun run(c: Context, done: () -> Unit) {
        val ctx = c.applicationContext
        Updater.check(window = false) { r, err ->
            runCatching { if (err == null) found(ctx, r) }
            done()
        }
    }

    internal fun found(ctx: Context, r: Updater.Release?) {
        Updater.known = r
        // (a release made on GitHub's page has no APK until its build is done, about 20 minutes: told the next day)
        if (r?.apkUrl == null || !Updater.newer(r.version, prefs(ctx).getString(PREF_TOLD, null) ?: "") || !enabled(ctx) || blocked(ctx)) return
        val nm = manager(ctx) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.upd_group), NotificationManager.IMPORTANCE_LOW))
        nm.notify(NOTIFY_ID, Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_siren)
            .setContentTitle(ctx.getString(R.string.upd_available, r.version))
            .setContentText(ctx.getString(R.string.upd_notify_text))
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(ctx, 0,
                Intent(ctx, MainActivity::class.java).setAction(ACTION_OPEN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build())
        told(ctx, r.version)
    }

    private fun told(c: Context, version: String) = prefs(c).edit().putString(PREF_TOLD, version).apply()

    /** The app itself offers [version] now: no notification for it any more. */
    fun offered(c: Context, version: String) {
        told(c, version)
        manager(c)?.cancel(NOTIFY_ID)
    }

    /** Whether [i] is a tap on the notification (not the app opened again from the recents, which carries the same intent). */
    fun opens(i: Intent?): Boolean = i?.action == ACTION_OPEN && i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0

    private val ask = MutableStateFlow(false)
    /** A tap waits for the shell to open the update page. */
    val asked: StateFlow<Boolean> = ask
    fun ask() { ask.value = true }
    fun taken() { ask.value = false }
}

/** The daily job that runs [UpdateNotice]. */
class UpdateJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        if (!UpdateNotice.enabled(this) || UpdateNotice.blocked(this)) return false
        UpdateNotice.run(this) { jobFinished(params, false) }
        return true
    }

    /** (cut short: tomorrow's run comes by itself) */
    override fun onStopJob(params: JobParameters): Boolean = false
}
