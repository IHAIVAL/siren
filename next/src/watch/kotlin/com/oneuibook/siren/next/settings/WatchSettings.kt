package com.oneuibook.siren.next.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.GroupSeparator
import com.oneuibook.siren.next.link.Link
import com.oneuibook.siren.next.watch.Watch
import com.oneuibook.siren.next.watch.WatchSeen
import com.oneuibook.siren.next.watch.install.PhoneKey
import com.oneuibook.siren.next.watch.install.WatchInstall
import com.oneuibook.siren.next.watch.install.WatchInstall.Stage
import com.oneuibook.siren.next.watch.install.WatchUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.oneuibook.siren.next.watch.install.WatchUpdate.Stage as Over

/**
 * Settings > 워치 (docs/WATCH_INSTALL_PLAN.md 6): the connected watch, the Siren on it, and Siren's watch app put on it from here.
 * What the watch has to be set to is told step by step; the install goes on while the page is open, and ends with it.
 */
@Composable
internal fun WatchSettings() {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SirenApp
    val install = Watch.install
    val update = Watch.update
    val over by update.stage.collectAsState()
    val stage by install.stage.collectAsState()
    val leftOn by install.leftOn.collectAsState()
    val switchOff by install.switchOff.collectAsState()
    // (back from the permission prompt, or from the watch's own app: read again)
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    // (an update over Bluetooth goes on without the page)
    DisposableEffect(install) { onDispose { install.stop(); update.seen() } }
    // (the user is busy with the watch meanwhile)
    val view = LocalView.current
    val busy = stage.busy
    DisposableEffect(busy) { view.keepScreenOn = busy; onDispose { view.keepScreenOn = false } }

    var watches by remember { mutableStateOf<List<WatchSeen>?>(null) }
    var key by remember { mutableStateOf(false) }
    LaunchedEffect(tick, busy, over) {
        key = withContext(Dispatchers.IO) { PhoneKey.made() }
        watches = install.watches().orEmpty()
    }
    val permitted = remember(tick) { app.link.permitted() }
    var asked by remember { mutableStateOf(false) }
    val inside = remember(install) { install.inside() }
    WatchPage(watches, BuildConfig.VERSION_CODE.toLong(), inside, permitted, key, install.friend(), stage, over, leftOn, switchOff, object : WatchDo {
        override fun permit() {
            // (refused for good the system asks no more: its own page of the app has the switch)
            if (asked) runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))) }
            else { asked = true; (ctx as? Activity)?.requestPermissions(arrayOf(Link.PERMISSION), REQUEST) }
        }
        override fun update() = update.start()
        override fun start(anew: Boolean) { update.seen(); install.start(anew) }
        override fun stop() = install.stop()
        override fun code(s: String) = install.code(s)
        override fun address(s: String) = install.address(s)
        override fun switchOff(on: Boolean) { install.switchOff.value = on }
        override fun forget() { install.forget(); tick++ }
    })
}

/** What the page's rows do. */
internal interface WatchDo {
    fun permit()
    /** Over Bluetooth, by the watch itself; [start]: over its wireless debugging. */
    fun update()
    fun start(anew: Boolean)
    fun stop()
    /** False: what was typed is not one. */
    fun code(s: String): Boolean
    fun address(s: String): Boolean
    fun switchOff(on: Boolean)
    fun forget()
}

/**
 * [watches] null: not known yet. [mine]: this app's build. [inside]: it has the watch app in it. [friend]: a watch has this phone's [key].
 * [stage]: of an install over wireless debugging; [over]: of an update over Bluetooth, which may have begun by itself.
 */
@Composable
internal fun WatchPage(watches: List<WatchSeen>?, mine: Long, inside: Boolean, permitted: Boolean, key: Boolean, friend: Boolean, stage: Stage, over: Over,
    leftOn: Boolean, switchOff: Boolean, act: WatchDo) {
    when (stage) {
        Stage.Idle -> {
            Watches(watches, mine)
            Over(over)
            // (the watch's Siren takes the next one itself: that way first, and the other only where it did not do)
            val itself = watches != null && watches.any { it.updates && it.build != null && it.build < mine }
            val again = over is Over.Failed && over.why != WatchUpdate.Why.BY_HAND
            if (!inside) Caption(stringResource(R.string.watch_not_inside))
            else if (itself && (over !is Over.Failed || again)) {
                if (over == Over.Idle || again) Group(null) {
                    GroupRow(stringResource(if (again) R.string.watch_again else R.string.watch_update), if (again) BIcon.REPEAT else BIcon.DOWNLOAD, stringResource(R.string.watch_over_note), act::update)
                    if (again) { GroupSeparator(); GroupRow(stringResource(R.string.watch_over_other), BIcon.DOWNLOAD, stringResource(R.string.watch_install_note), if (permitted) ({ act.start(false) }) else act::permit) }
                }
            } else if (!permitted) Group(null) { GroupRow(stringResource(R.string.link_permission), BIcon.KEY, stringResource(R.string.watch_permission_note), act::permit) }
            else if (watches != null) {
                Install(watches, mine, act)
                if (over == Over.Idle && watches.any { !it.updates && it.build != null && it.build < mine }) Caption(stringResource(R.string.watch_by_hand_note))
            }
            if (leftOn) Caption(stringResource(R.string.watch_left_on))
            if (inside) Caption(stringResource(R.string.watch_note))
            if (key) {
                Group(null) { GroupRow(stringResource(R.string.watch_forget), BIcon.KEY, stringResource(R.string.watch_forget_note), act::forget) }
                Caption(stringResource(R.string.watch_forget_help))
            }
        }
        is Stage.Looking -> {
            stage.note?.let { Again(it) }
            Steps(friend)
            Group(null) {
                Busy(stringResource(R.string.watch_looking), act)
                if (stage.long) { GroupSeparator(); AddressField(act) }
            }
            if (stage.long) Caption(stringResource(R.string.watch_looking_help))
            Group(null) { SwitchOff(switchOff, act) }
        }
        is Stage.Code -> {
            stage.note?.let { Again(it) }
            Group(stringResource(R.string.watch_found)) {
                androidx.compose.runtime.key(stage.turn) {
                    val typed = remember { TextFieldState() }
                    val bad = stringResource(R.string.watch_code_bad)
                    val ctx = LocalContext.current
                    Field(typed, stringResource(R.string.watch_code), stringResource(R.string.watch_code_go), SixDigits, KeyboardOptions(keyboardType = KeyboardType.Number)) {
                        if (!act.code(typed.text.toString())) Toast.makeText(ctx, bad, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            Caption(stringResource(R.string.watch_code_note))
            Group(null) {
                SwitchOff(switchOff, act)
                GroupSeparator()
                GroupRow(stringResource(R.string.cancel), BIcon.CLOSE, onClick = act::stop)
            }
        }
        Stage.Pairing -> Group(null) { Busy(stringResource(R.string.watch_pairing), act) }
        is Stage.Connecting -> {
            Group(null) {
                Busy(stringResource(R.string.watch_connecting), act)
                if (stage.long) { GroupSeparator(); AddressField(act) }
            }
            if (stage.long) Caption(stringResource(R.string.watch_connecting_help))
        }
        is Stage.Sending -> Group(null) { Busy(stringResource(R.string.watch_sending, stage.percent), act) }
        // (from here on the watch does it by itself: nothing is left to stop)
        Stage.Installing -> Group(null) { Busy(stringResource(R.string.watch_installing), null) }
        Stage.Opening -> Group(null) { Busy(stringResource(R.string.watch_opening), null) }
        Stage.SwitchingOff -> Group(null) { Busy(stringResource(R.string.watch_switching_off), null) }
        is Stage.Sent -> {
            Group(null) {
                if (stage.quiet) Told(BIcon.WATCH, stringResource(R.string.watch_sent_quiet), stringResource(R.string.watch_sent_quiet_note))
                else Busy(stringResource(R.string.watch_sent), null)
            }
            Caption(stringResource(if (leftOn) R.string.watch_left_on else R.string.watch_off_done))
        }
        Stage.Installed -> {
            Group(null) { Told(BIcon.CHECK, stringResource(R.string.watch_installed), stringResource(R.string.watch_installed_note)) }
            Caption(stringResource(if (leftOn) R.string.watch_left_on else R.string.watch_off_done))
            Watches(watches, mine)
        }
        is Stage.Failed -> {
            Failed(stage, act)
            if (leftOn) Caption(stringResource(R.string.watch_left_on))
        }
    }
}

/** How the update over Bluetooth goes. Nothing in it is to be stopped: it goes on without the page, and without the app. */
@Composable
private fun Over(s: Over) {
    if (s == Over.Idle) return
    Group(null) {
        when (s) {
            Over.Idle -> {}
            Over.Sending -> Told(BIcon.CLOCK, stringResource(R.string.watch_over_sending), stringResource(R.string.watch_over_sending_note))
            Over.Installing -> Busy(stringResource(R.string.watch_installing), null)
            Over.Quiet -> Told(BIcon.WATCH, stringResource(R.string.watch_sent_quiet), stringResource(R.string.watch_sent_quiet_note))
            Over.Later -> Told(BIcon.WATCH, stringResource(R.string.watch_over_later), stringResource(R.string.watch_over_later_note))
            Over.Tap -> Told(BIcon.WATCH, stringResource(R.string.watch_over_tap), stringResource(R.string.watch_over_tap_note))
            Over.Done -> Told(BIcon.CHECK, stringResource(R.string.watch_over_done), stringResource(R.string.watch_installed_note))
            is Over.Failed -> when (s.why) {
                WatchUpdate.Why.BY_HAND -> Told(BIcon.INFO, stringResource(R.string.watch_by_hand), stringResource(R.string.watch_by_hand_note))
                WatchUpdate.Why.BAD_APK -> Told(BIcon.INFO, stringResource(R.string.watch_fail_apk), stringResource(R.string.watch_fail_apk_note, s.word))
                WatchUpdate.Why.CUT -> Told(BIcon.INFO, stringResource(R.string.watch_fail_cut), stringResource(R.string.watch_fail_cut_note))
                WatchUpdate.Why.FULL -> Told(BIcon.INFO, stringResource(R.string.watch_fail_full), stringResource(R.string.watch_fail_full_note))
                WatchUpdate.Why.DECLINED -> Told(BIcon.INFO, stringResource(R.string.watch_over_declined), stringResource(R.string.watch_over_declined_note))
                WatchUpdate.Why.REFUSED -> Told(BIcon.INFO, stringResource(R.string.watch_fail_refused), s.word)
            }
        }
    }
}

/** The watch's Siren did not go along with the phone's by itself: said once, over whatever is open. [open]: Settings > 워치. */
@Composable
internal fun WatchNotice(a: Activity, u: WatchUpdate, open: () -> Unit) {
    val n by u.notice.collectAsState()
    LaunchedEffect(n) {
        val it = n ?: return@LaunchedEffect
        u.noticed()
        if (a.isFinishing) return@LaunchedEffect
        val b = AlertDialog.Builder(a)
        when (it) {
            WatchUpdate.Notice.TAP -> b.setTitle(R.string.watch_over_tap).setMessage(R.string.watch_over_tap_note).setPositiveButton(R.string.close, null)
            WatchUpdate.Notice.BY_HAND -> b.setTitle(R.string.watch_state_old).setMessage(R.string.watch_by_hand_ask)
            WatchUpdate.Notice.FAILED -> b.setTitle(R.string.watch_over_failed).setMessage(R.string.watch_over_failed_note)
        }
        if (it != WatchUpdate.Notice.TAP) b.setPositiveButton(R.string.tour_watch_open) { _, _ -> open() }.setNegativeButton(R.string.upd_later, null)
        b.show()
    }
}

@Composable
private fun Watches(watches: List<WatchSeen>?, mine: Long) = Group(null) {
    when {
        watches == null -> GroupRow(stringResource(R.string.watch_checking), BIcon.WATCH)
        watches.isEmpty() -> Told(BIcon.WATCH, stringResource(R.string.watch_none), stringResource(R.string.watch_none_note))
        else -> watches.forEachIndexed { i, w ->
            if (i > 0) GroupSeparator()
            val b = w.build
            Told(BIcon.WATCH, w.name, stringResource(when {
                b == null -> R.string.watch_state_none
                b < mine -> R.string.watch_state_old
                b == mine -> R.string.watch_state_current
                else -> R.string.watch_state_newer
            }))
        }
    }
}

/** The one button, by what the watch has. A watch whose Siren is newer than the phone's has nothing to get from it. */
@Composable
private fun Install(watches: List<WatchSeen>, mine: Long, act: WatchDo) {
    val builds = watches.map { it.build }
    if (builds.isNotEmpty() && builds.all { it != null && it > mine }) return
    val title = when {
        builds.isEmpty() || builds.any { it == null } -> R.string.watch_install
        builds.any { it!! < mine } -> R.string.watch_update
        else -> R.string.watch_reinstall
    }
    Group(null) { GroupRow(stringResource(title), BIcon.DOWNLOAD, stringResource(R.string.watch_install_note), { act.start(false) }) }
}

@Composable
private fun Steps(friend: Boolean) = Group(stringResource(R.string.watch_steps)) {
    Step(R.string.watch_step_wifi, stringResource(R.string.watch_step_wifi_note))
    GroupSeparator()
    Step(R.string.watch_step_dev, stringResource(R.string.watch_step_dev_note))
    GroupSeparator()
    Step(R.string.watch_step_debug, stringResource(R.string.watch_step_debug_note) + if (friend) " " + stringResource(R.string.watch_step_debug_known) else "")
    GroupSeparator()
    Step(R.string.watch_step_pair, stringResource(R.string.watch_step_pair_note))
}

@Composable
private fun Step(title: Int, note: String) = GroupRow(stringResource(title), null, note, trailing = {})

/** Something said, with a line of explanation under it. */
@Composable
private fun Told(icon: BIcon, title: String, note: String) = GroupRow(title, icon, note, trailing = {})

/** What goes on now; a tap ends it, unless [act] is null. */
@Composable
private fun Busy(title: String, act: WatchDo?) = GroupRow(title, BIcon.CLOCK, act?.let { stringResource(R.string.watch_cancel) }, act?.let { it::stop })

@Composable
private fun Again(note: WatchInstall.Note) = Group(null) {
    when (note) {
        WatchInstall.Note.WRONG_CODE -> Told(BIcon.INFO, stringResource(R.string.watch_wrong_code), stringResource(R.string.watch_wrong_code_note))
        WatchInstall.Note.CLOSED -> Told(BIcon.INFO, stringResource(R.string.watch_closed), stringResource(R.string.watch_pair_again))
        WatchInstall.Note.FORGOTTEN -> Told(BIcon.INFO, stringResource(R.string.watch_forgotten), stringResource(R.string.watch_pair_again))
    }
}

@Composable
private fun SwitchOff(on: Boolean, act: WatchDo) = Toggle(BIcon.LINK, stringResource(R.string.watch_switch_off), on, act::switchOff)

@Composable
private fun AddressField(act: WatchDo) {
    val typed = remember { TextFieldState() }
    val bad = stringResource(R.string.watch_address_bad)
    val ctx = LocalContext.current
    Field(typed, stringResource(R.string.watch_address), stringResource(R.string.watch_code_go), keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri)) {
        if (!act.address(typed.text.toString())) Toast.makeText(ctx, bad, Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun Failed(s: Stage.Failed, act: WatchDo) {
    val (title, note) = when (s.why) {
        WatchInstall.Why.NOT_INSIDE -> stringResource(R.string.watch_not_inside) to ""
        WatchInstall.Why.BAD_APK -> stringResource(R.string.watch_fail_apk) to stringResource(R.string.watch_fail_apk_note, s.word)
        WatchInstall.Why.OLD_PHONE -> stringResource(R.string.watch_fail_old_phone) to stringResource(R.string.watch_fail_old_phone_note)
        WatchInstall.Why.OUTSIDE -> stringResource(R.string.watch_fail_outside) to stringResource(R.string.watch_address_bad)
        WatchInstall.Why.UNREACHED -> stringResource(R.string.watch_fail_unreached) to stringResource(R.string.watch_fail_unreached_note)
        WatchInstall.Why.NO_KEY -> stringResource(R.string.watch_fail_key) to stringResource(R.string.watch_fail_key_note)
        WatchInstall.Why.NOT_A_WATCH -> stringResource(R.string.watch_fail_not_watch) to stringResource(R.string.watch_fail_not_watch_note)
        WatchInstall.Why.NEWER -> stringResource(R.string.watch_title) to stringResource(R.string.watch_state_newer)
        WatchInstall.Why.OTHER_KEY -> stringResource(R.string.watch_fail_other_key) to stringResource(R.string.watch_fail_other_key_note)
        WatchInstall.Why.FULL -> stringResource(R.string.watch_fail_full) to stringResource(R.string.watch_fail_full_note)
        WatchInstall.Why.REFUSED -> stringResource(R.string.watch_fail_refused) to s.word
        WatchInstall.Why.CUT -> stringResource(R.string.watch_fail_cut) to stringResource(R.string.watch_fail_cut_note)
    }
    Group(null) { Told(BIcon.INFO, title, note) }
    Group(null) {
        if (s.why == WatchInstall.Why.OTHER_KEY) {
            GroupRow(stringResource(R.string.watch_anew), BIcon.REPEAT, stringResource(R.string.watch_anew_note), { act.start(true) })
            GroupSeparator()
        } else if (s.why != WatchInstall.Why.NEWER && s.why != WatchInstall.Why.OLD_PHONE && s.why != WatchInstall.Why.NOT_INSIDE) {
            GroupRow(stringResource(R.string.watch_again), BIcon.REPEAT, onClick = { act.start(false) })
            GroupSeparator()
        }
        GroupRow(stringResource(R.string.close), BIcon.CLOSE, onClick = act::stop)
    }
}

private const val REQUEST = 7342

private object SixDigits : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val s = asCharSequence().filter { it in '0'..'9' }.take(6)
        if (s.length != length) replace(0, length, s)
    }
}
