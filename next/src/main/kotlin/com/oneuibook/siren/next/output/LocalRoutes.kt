package com.oneuibook.siren.next.output

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.OutputDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The phone's own outputs (speaker, Bluetooth, wired, USB), the one media plays to now, and moving the sound between
 * them. Kept current by the system's callbacks. Only names and kinds are read.
 *
 * 3.7.4: where the system lets Siren switch the phone's output ([SystemRoutes], Android 14+ with "nearby devices"), that
 * is the one way for every source; else an on-device song's own player is sent to the output ([prefer]) and any other
 * source says it can't.
 */
class LocalRoutes(
    context: Context,
    /** Null: this Android has no way for an app to switch the phone's output. */
    private val system: SystemRoutes? = if (Build.VERSION.SDK_INT >= 34) RouterRoutes(context) else null,
) {
    data class Now(val routes: List<Outputs.Route> = emptyList(), val current: Outputs.Route? = null)

    private val appContext = context.applicationContext
    private val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val main = Handler(Looper.getMainLooper())
    private val _now = MutableStateFlow(Now())
    val now: StateFlow<Now> = _now

    /** b83 item 12: whether an on-device song plays now (its own player follows [prefer], the label with it). */
    var localSong: () -> Boolean = { false }

    /** b83 item 12: the output the on-device songs' player was sent to (an AudioDeviceInfo id), or null: the system's. */
    @Volatile var preferredId: Int? = null
        private set

    private val bt = BtForms(appContext)
    private var started = false
    /** The system route the sound was asked to go to and has not reached yet, and what was picked. */
    private var moving: Outputs.Route? = null
    private var picked: Outputs.Route? = null
    private val late = Runnable { notMoved() }
    /** A pick that waits for the permission's answer. */
    private class Waiting(val route: Outputs.Route?, val own: Boolean)
    private var waiting: Waiting? = null
    /** What came of the last switch, for the debug page: null before the first. */
    @Volatile var lastMoved: Boolean? = null
        private set

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) {
            // (a newly connected output takes the sound, as the system does with its own choice: "this phone", picked
            // yesterday, must not keep the on-device songs on the speaker with headphones just put on)
            // (12-27: one of a type Siren does not know too, which a later Android may have)
            if (preferredId != null && added.orEmpty().any { it.type !in INNER }) letGo()
            read()
        }
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = read()
    }

    init {
        com.oneuibook.siren.next.local.SongOut.routed = { read() }
        look()
        am.registerAudioDeviceCallback(callback, main)
        // (the system's own list a moment later: it asks the media service, not while the app starts)
        main.post { read() }
    }

    /** The phone's output can be switched from here now, for every source. */
    val switches: Boolean get() = started && system?.seen() != null

    /** It could be with the "nearby devices" permission, which the app does not hold. */
    val needsPermission: Boolean get() = system != null && !system.allowed()

    /** Reads the outputs again. The system's list is taken from the moment the permission is there (no restart needed). */
    fun read() {
        val s = system
        if (s != null && !started && s.allowed()) {
            started = runCatching { s.start({ read() }, { if (moving != null) notMoved() }) }
                .onFailure { log("system routes: " + it.javaClass.simpleName) }.isSuccess
        }
        look()
        val to = moving
        if (to != null && _now.value.current?.sys == to.sys) {
            moving = null
            main.removeCallbacks(late)
            lastMoved = true
            log("to " + kindName(to) + ": moved")
        }
    }

    private fun look() {
        val devs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val seen = if (started) system?.seen() else null
        val routes = seen?.routes ?: devs.mapNotNull { route(it) }
        // (a preferred output that went away is let go: the player follows the system again)
        preferredId?.let { id -> if (devs.none { it.id == id }) letGo() }
        val own = if (preferredId != null && localSong()) ownRoute(devs)?.let { r -> routes.firstOrNull { it == r } ?: routes.firstOrNull { Outputs.same(it, r) } ?: r } else null
        _now.value = Now(routes.map(bt::told), (own ?: if (seen != null) seen.selected ?: unnamed(routes) else current(routes))?.let(bt::told).let(::toCar))
    }

    /** Android Auto is on ([com.oneuibook.siren.next.car.Car.on]): what would be the phone's speaker is the car. */
    var inCar = false
        set(v) { if (field != v) { field = v; read() } }

    private fun toCar(r: Outputs.Route?): Outputs.Route? = when {
        !inCar -> r
        r == null -> Outputs.Route(0, "", OutputDevice.Kind.THIS_PHONE, form = Outputs.Form.CAR)
        r.kind == OutputDevice.Kind.THIS_PHONE -> r.copy(form = Outputs.Form.CAR)
        else -> r
    }

    /** Where the on-device song goes: what its player says while it plays (3.7.4: never just the pick), else the pick. */
    private fun ownRoute(devs: Array<AudioDeviceInfo>): Outputs.Route? {
        val real = com.oneuibook.siren.next.local.SongOut.playsTo()
        return if (real != null) route(real) else devs.firstOrNull { it.id == preferredId }?.let { route(it) }
    }

    /** An output picked for the on-device songs alone is let go: they play where the phone's sound goes. */
    fun release() { if (preferredId != null) { letGo(); read() } }

    private fun letGo() {
        preferredId = null
        com.oneuibook.siren.next.local.SongOut.prefer(null)
    }

    /**
     * b83 item 12: read again now and each second for [RECHECK_MS] (the system's output switcher closed, the app came
     * back): an output changed there with nothing added or removed is not told by the device callback.
     */
    fun recheck() {
        read()
        for (i in 1..(RECHECK_MS / 1000).toInt()) main.postDelayed({ read() }, i * 1000L)
    }

    /**
     * 3.7.4: an output picked in Siren ([route] null: this phone's speaker); [own]: an on-device song plays. The first
     * pick on Android 14+ asks for "nearby devices", then goes on by itself. Refused once, it is not asked for again.
     * [a] null: picked on the watch, nothing is asked on the phone.
     */
    fun pick(a: Activity?, route: Outputs.Route?, own: Boolean) {
        read()
        if (a != null && needsPermission && !prefs().getBoolean(PREF_DENIED, false)) {
            waiting = Waiting(route, own)
            // (the reason first; without a word where the system will not show its question, another permission of the group being held)
            if (GROUP.none { appContext.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) say(R.string.output_ask_nearby)
            if (runCatching { a.requestPermissions(SystemRoutes.PERMISSIONS, REQUEST) }.isSuccess) return
            waiting = null
        }
        go(route, own)
    }

    /** The answer to [pick]'s question. [cancelled]: the question went away unanswered. */
    fun answered(cancelled: Boolean) {
        val w = waiting ?: return read()
        waiting = null
        if (needsPermission) {
            log("nearby devices: " + if (cancelled) "not answered" else "refused")
            if (!cancelled) prefs().edit().putBoolean(PREF_DENIED, true).apply()
            go(w.route, w.own)
            return
        }
        log("nearby devices: allowed")
        read()
        whenListed(LIST_TRIES) { go(w.route, w.own) }
    }

    /** [then] once the system lists its routes to the app, or after [tries] looks. */
    private fun whenListed(tries: Int, then: () -> Unit) {
        if (switches || tries <= 0) { read(); then() } else main.postDelayed({ whenListed(tries - 1, then) }, LIST_STEP_MS)
    }

    private fun go(route: Outputs.Route?, own: Boolean) {
        if (switches) switchTo(route)
        else if (own) prefer(route)
        else if (needsPermission) { log("to " + kindName(route) + ": no permission, told"); say(R.string.output_need_nearby) }
        else switchTo(route)
    }

    /** b83 item 12: the on-device songs' player sent to [route] (null: this phone's speaker); no system window. */
    fun prefer(route: Outputs.Route?) {
        val devs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val d = when {
            route == null -> devs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            route.sys.isEmpty() -> devs.firstOrNull { it.id == route.id }
            else -> match(devs.mapNotNull { x -> route(x)?.let { it to x } }, route)
        }
        preferredId = d?.id
        val taken = com.oneuibook.siren.next.local.SongOut.prefer(d)
        log("on-device song to " + kindName(route) + (if (d == null) ": not found" else if (!taken) ": refused" else ""))
        // (3.7.4: a refused output is not shown as the output; the player goes where the system says)
        if (d != null && !taken) letGo()
        if (d == null || !taken) say(R.string.output_cannot_switch)
        read()
    }

    /**
     * The phone's sound to [route] (null: the speaker), whatever plays: the system's own transfer ([SystemRoutes]). If it
     * can't be asked for, is refused, or the sound is not there [VERIFY_MS] later: a short word that Siren cannot move it
     * there (b84, user 12-12 "이 그지같은건왜 자꾸 뜨는데?": never the system's output sheet).
     */
    internal fun switchTo(route: Outputs.Route?) {
        val s = system
        val seen = if (started) s?.seen() else null
        val target = seen?.let { x -> if (route == null) x.routes.firstOrNull { it.kind == OutputDevice.Kind.THIS_PHONE } else match(x.routes.map { it to it }, route) }
        if (s == null || target == null) {
            log("to " + kindName(route) + ": not possible here (Android " + Build.VERSION.SDK_INT + ", " + (if (seen == null) "system routes not shown" else "no such route") + "), told")
            lastMoved = false
            say(R.string.output_cannot_switch)
            return
        }
        // (one way for every source: an on-device player sent somewhere of its own would stay behind)
        if (preferredId != null) letGo()
        moving = target
        picked = route
        switched = target
        switchedAt = android.os.SystemClock.elapsedRealtime()
        main.removeCallbacks(late)
        main.postDelayed(late, VERIFY_MS)
        log("to " + kindName(route) + ": asked the system")
        if (!runCatching { s.transfer(target.sys) }.getOrDefault(false)) notMoved()
    }

    /** The system did not take the sound there: an on-device song's own player still can be sent; else said. */
    private fun notMoved() {
        main.removeCallbacks(late)
        look()
        val to = moving ?: return
        moving = null
        if (_now.value.current?.sys == to.sys) { lastMoved = true; log("to " + kindName(to) + ": moved"); return }
        lastMoved = false
        log("to " + kindName(to) + ": not moved")
        if (localSong()) prefer(picked) else say(R.string.output_cannot_switch)
    }

    /** The output [switchTo] last asked for, and when. */
    private var switched: Outputs.Route? = null
    private var switchedAt = 0L

    /**
     * 3.8.1: the sound is on its way to an output picked in Siren (within [VERIFY_MS]). Android says "headphones gone"
     * for that too when a Bluetooth device gives way to another output: no reason to pause. Not when the picked output
     * itself went away meanwhile.
     */
    fun switching(): Boolean {
        val to = switched ?: return false
        if (android.os.SystemClock.elapsedRealtime() - switchedAt > VERIFY_MS) return false
        read()
        return _now.value.routes.any { it.sys == to.sys }
    }

    private fun say(res: Int) = android.widget.Toast.makeText(appContext, res, android.widget.Toast.LENGTH_LONG).show()
    private fun log(s: String) = com.oneuibook.siren.next.playback.EventLogs.output.add(s)
    private fun prefs() = appContext.getSharedPreferences("siren", Context.MODE_PRIVATE)

    /** For the self test, kinds only: the permission, what the system shows, where the sound goes. */
    fun line(): String {
        val seen = if (started) system?.seen() else null
        return (when {
            system == null -> "not on this Android"
            needsPermission -> "no nearby devices permission"
            seen == null -> "allowed, but the system shows only its default route"
            else -> "" + seen.routes.size + " system routes (" + seen.routes.joinToString(", ") { kindName(it) } + ")"
        }) + "; plays to " + kindName(_now.value.current) + (if (preferredId != null) ", on-device songs sent there" else "")
    }

    /** The output the system says media plays to (Android 13+). */
    private fun heard(): AudioDeviceInfo? {
        if (Build.VERSION.SDK_INT < 33) return null
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        return runCatching { am.getAudioDevicesForAttributes(attrs).firstOrNull() }.getOrNull()
    }

    /**
     * 12-27: the system's route list has fewer types than its audio outputs (none for Android 17's LE hearing aids): where
     * it plays to one that says no known type, the audio output tells what it is.
     */
    private fun unnamed(routes: List<Outputs.Route>): Outputs.Route? =
        heard()?.let { route(it) }?.let { r -> routes.firstOrNull { Outputs.same(it, r) } ?: r } ?: routes.firstOrNull { it.kind == OutputDevice.Kind.THIS_PHONE }

    /** The route media plays to: the system's answer on Android 13+, before that the likeliest by kind. */
    private fun current(routes: List<Outputs.Route>): Outputs.Route? {
        heard()?.let { d -> return route(d) ?: routes.firstOrNull { it.kind == OutputDevice.Kind.THIS_PHONE } }
        val order = listOf(OutputDevice.Kind.BLUETOOTH, OutputDevice.Kind.USB, OutputDevice.Kind.WIRED, OutputDevice.Kind.THIS_PHONE)
        return order.firstNotNullOfOrNull { k -> routes.firstOrNull { it.kind == k } }
    }

    private fun route(d: AudioDeviceInfo): Outputs.Route? {
        val kind = kindOf(d) ?: return null
        val name = if (kind == OutputDevice.Kind.THIS_PHONE) "" else d.productName?.toString().orEmpty().trim()
        return Outputs.Route(d.id, name, kind, form = formOf(d.type))
    }

    companion object {
        const val RECHECK_MS = 5000L
        /** The sound must be there by then (a Bluetooth device that was idle takes a second or two). */
        const val VERIFY_MS = 4000L
        /** [pick]'s permission question ([android.app.Activity.requestPermissions]). */
        const val REQUEST = 43
        private const val LIST_TRIES = 10
        private const val LIST_STEP_MS = 200L
        private const val PREF_DENIED = "output_nearby_denied"
        /** The "nearby devices" group: with one of them held, the others are given without a question. */
        private val GROUP = SystemRoutes.PERMISSIONS + "android.permission.ACCESS_LOCAL_NETWORK"

        /**
         * The one of [from] that is [want]: the same system route, else its kind by name (a Bluetooth device's own name
         * may be inside the name the user gave it), else the first of its kind.
         */
        internal fun <T> match(from: List<Pair<Outputs.Route, T>>, want: Outputs.Route): T? {
            if (want.sys.isNotEmpty()) from.firstOrNull { it.first.sys == want.sys }?.let { return it.second }
            val kind = from.filter { it.first.kind == want.kind }
            val name = want.name.trim()
            return (kind.firstOrNull { it.first.name.trim().equals(name, true) }
                ?: kind.firstOrNull { val n = it.first.name.trim(); n.isNotEmpty() && name.isNotEmpty() && (n.contains(name, true) || name.contains(n, true)) }
                ?: kind.firstOrNull())?.second
        }

        fun kindName(r: Outputs.Route?): String = when (r?.kind) {
            null, OutputDevice.Kind.THIS_PHONE -> "speaker"
            OutputDevice.Kind.BLUETOOTH -> "bluetooth"
            OutputDevice.Kind.WIRED -> "wired"
            OutputDevice.Kind.USB -> "usb"
            OutputDevice.Kind.CONNECT -> "connect"
            OutputDevice.Kind.SIREN -> "siren"
        }

        /**
         * What Android has for its own use, nothing the user put on: a call's way, the screen being recorded, the phone as
         * another phone's headset.
         */
        private val INNER = setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
            AudioDeviceInfo.TYPE_TELEPHONY, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_REMOTE_SUBMIX, AudioDeviceInfo.TYPE_BUS,
            AudioDeviceInfo.TYPE_FM, AudioDeviceInfo.TYPE_BLE_CENTRAL, AudioDeviceInfo.TYPE_BLE_CENTRAL_BROADCAST)

        /** A Bluetooth device's address, whole or as Android tells it to an app that may not know it ("XX:XX:XX:XX:4E:5F"). */
        private val BT_ADDRESS = Regex("([0-9A-Fa-fX]{2}:){5}[0-9A-Fa-f]{2}")

        /** [d]'s kind by its type; one of a type Siren does not know is Bluetooth when its address is. */
        fun kindOf(d: AudioDeviceInfo): OutputDevice.Kind? = kindOf(d.type)
            ?: OutputDevice.Kind.BLUETOOTH.takeIf { d.type !in INNER && runCatching { BT_ADDRESS.matches(d.address) }.getOrDefault(false) }

        /** What the type itself says a Bluetooth output is. */
        fun formOf(type: Int): Outputs.Form = if (type == AudioDeviceInfo.TYPE_BLE_SPEAKER) Outputs.Form.SPEAKER else Outputs.Form.UNSAID

        fun kindOf(type: Int): OutputDevice.Kind? = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> OutputDevice.Kind.THIS_PHONE
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST, AudioDeviceInfo.TYPE_HEARING_AID, AudioDeviceInfo.TYPE_BLE_HEARING_AID -> OutputDevice.Kind.BLUETOOTH
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_LINE_ANALOG -> OutputDevice.Kind.WIRED
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> OutputDevice.Kind.USB
            else -> null
        }

        fun bluetoothSettings(a: Activity) {
            runCatching { a.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        }
    }
}
