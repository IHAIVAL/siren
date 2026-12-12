package com.oneuibook.siren.next.output

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter2
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.oneuibook.siren.next.state.OutputDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The phone's own outputs (speaker, Bluetooth, wired, USB) and the one media plays to now, kept current by the
 * system's device callback. Only names and kinds are read.
 */
class LocalRoutes(context: Context) {
    data class Now(val routes: List<Outputs.Route> = emptyList(), val current: Outputs.Route? = null)

    private val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val _now = MutableStateFlow(Now())
    val now: StateFlow<Now> = _now

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = read()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = read()
    }

    init {
        am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        read()
    }

    private val main = Handler(Looper.getMainLooper())
    private val appContext = context.applicationContext

    /** b83 item 12: whether an on-device song plays now (its own player follows [prefer], the label with it). */
    var localSong: () -> Boolean = { false }

    /** b83 item 12: the output the on-device songs' player was sent to (an AudioDeviceInfo id), or null: the system's. */
    @Volatile var preferredId: Int? = null
        private set

    fun read() {
        val devs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val routes = devs.mapNotNull { route(it) }
        // (a preferred output that went away is let go: the player follows the system again)
        preferredId?.let { id -> if (devs.none { it.id == id }) { preferredId = null; com.oneuibook.siren.next.local.LocalVoice.prefer(null) } }
        val pref = preferredId?.takeIf { localSong() }?.let { id -> routes.firstOrNull { it.id == id } }
        _now.value = Now(routes, pref ?: current(routes))
    }

    /**
     * b83 item 12: read again now and each second for [RECHECK_MS] (the system's output switcher closed, the app came
     * back): an output changed there with nothing added or removed is not told by the device callback.
     */
    fun recheck() {
        read()
        for (i in 1..(RECHECK_MS / 1000).toInt()) main.postDelayed({ read() }, i * 1000L)
    }

    /** b83 item 12: the on-device songs' player sent to [route] (null: this phone's speaker); no system window. */
    fun prefer(route: Outputs.Route?) {
        val devs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val d = if (route == null) devs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER } else devs.firstOrNull { it.id == route.id }
        preferredId = d?.id
        com.oneuibook.siren.next.local.LocalVoice.prefer(d)
        com.oneuibook.siren.next.playback.EventLogs.output.add("on-device song to " + kindName(route) + (if (d == null) ": not found" else ""))
        read()
    }

    /**
     * b83 item 12: a WebView source's sound to [route] (null: the speaker). Android 14+: the platform's system route
     * transfer first ([MediaRouter2.transferTo]; whether an ordinary app is let do it was not confirmed, so it is only
     * tried); if it is refused or the output has not changed [VERIFY_MS] later, the system's output switcher, as before.
     */
    fun switchTo(a: Activity, route: Outputs.Route?) {
        val want = kindName(route)
        if (Build.VERSION.SDK_INT >= 34) {
            val tried = runCatching { SystemTransfer.tryTo(a, route) }.getOrElse { e -> "refused (" + e.javaClass.simpleName + ")" }
            com.oneuibook.siren.next.playback.EventLogs.output.add("to $want: system route $tried")
            if (tried == "sent") {
                main.postDelayed({
                    read()
                    val now = _now.value.current
                    val moved = if (route == null) now == null || now.kind == OutputDevice.Kind.THIS_PHONE else now?.id == route.id ||
                        (now != null && now.kind == route.kind && now.name.equals(route.name, true))
                    SystemTransfer.done()
                    com.oneuibook.siren.next.playback.EventLogs.output.add("to $want: " + if (moved) "moved" else "not moved, switcher")
                    if (!moved && !a.isFinishing) showSystemSwitcher(a)
                }, VERIFY_MS)
                return
            }
        } else com.oneuibook.siren.next.playback.EventLogs.output.add("to $want: switcher (Android ${Build.VERSION.SDK_INT})")
        showSystemSwitcher(a)
    }

    /** The current output, for the self test (kind only). */
    fun line(): String = kindName(_now.value.current) + (if (preferredId != null) ", on-device songs sent there" else "")

    /** The route media plays to: the system's answer on Android 13+, before that the likeliest by kind. */
    private fun current(routes: List<Outputs.Route>): Outputs.Route? {
        if (Build.VERSION.SDK_INT >= 33) {
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            val d = runCatching { am.getAudioDevicesForAttributes(attrs).firstOrNull() }.getOrNull()
            if (d != null) return route(d) ?: routes.firstOrNull { it.kind == OutputDevice.Kind.THIS_PHONE }
        }
        val order = listOf(OutputDevice.Kind.BLUETOOTH, OutputDevice.Kind.USB, OutputDevice.Kind.WIRED, OutputDevice.Kind.THIS_PHONE)
        return order.firstNotNullOfOrNull { k -> routes.firstOrNull { it.kind == k } }
    }

    private fun route(d: AudioDeviceInfo): Outputs.Route? {
        val kind = kindOf(d.type) ?: return null
        val name = if (kind == OutputDevice.Kind.THIS_PHONE) "" else d.productName?.toString().orEmpty().trim()
        return Outputs.Route(d.id, name, kind)
    }

    companion object {
        const val RECHECK_MS = 5000L
        const val VERIFY_MS = 2000L

        fun kindName(r: Outputs.Route?): String = when (r?.kind) {
            null, OutputDevice.Kind.THIS_PHONE -> "speaker"
            OutputDevice.Kind.BLUETOOTH -> "bluetooth"
            OutputDevice.Kind.WIRED -> "wired"
            OutputDevice.Kind.USB -> "usb"
            OutputDevice.Kind.CONNECT -> "connect"
        }

        fun kindOf(type: Int): OutputDevice.Kind? = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> OutputDevice.Kind.THIS_PHONE
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST, AudioDeviceInfo.TYPE_HEARING_AID -> OutputDevice.Kind.BLUETOOTH
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_LINE_ANALOG -> OutputDevice.Kind.WIRED
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> OutputDevice.Kind.USB
            else -> null
        }

        /**
         * The system's output switcher (MediaRouter2.showSystemOutputSwitcher, added in API 34, checked against the SDK's
         * api-versions 12-05): the only way to move another app's or a WebView's sound. Before Android 14, or when it
         * is refused, Bluetooth settings.
         */
        fun showSystemSwitcher(a: Activity) {
            if (Build.VERSION.SDK_INT >= 34 && runCatching { MediaRouter2.getInstance(a).showSystemOutputSwitcher() }.getOrDefault(false)) return
            bluetoothSettings(a)
        }

        fun bluetoothSettings(a: Activity) {
            runCatching { a.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        }
    }
}

/**
 * b83 item 12: Android 14's system route transfer through MediaRouter2 for this app's own sound. The router's route list
 * needs a discovery callback registered; it stays until [done] (after the check), so the transfer is not dropped.
 */
@androidx.annotation.RequiresApi(34)
internal object SystemTransfer {
    private var router: MediaRouter2? = null
    private var callback: MediaRouter2.RouteCallback? = null

    /** "sent", or why not ("no route", "no routes listed"). */
    fun tryTo(c: Context, route: Outputs.Route?): String {
        done()
        val r = MediaRouter2.getInstance(c)
        val cb = object : MediaRouter2.RouteCallback() {}
        r.registerRouteCallback(c.mainExecutor, cb,
            android.media.RouteDiscoveryPreference.Builder(listOf(android.media.MediaRoute2Info.FEATURE_LIVE_AUDIO), false).build())
        router = r; callback = cb
        val system = r.routes.filter { it.isSystemRoute }
        if (system.isEmpty()) { done(); return "no routes listed" }
        val target = system.firstOrNull { matches(it, route) } ?: run { done(); return "no route (" + system.size + " listed)" }
        r.transferTo(target)
        return "sent"
    }

    fun done() {
        val r = router; val cb = callback
        router = null; callback = null
        if (r != null && cb != null) runCatching { r.unregisterRouteCallback(cb) }
    }

    private fun matches(info: android.media.MediaRoute2Info, want: Outputs.Route?): Boolean {
        val t = info.type
        if (want == null) return t == android.media.MediaRoute2Info.TYPE_BUILTIN_SPEAKER
        val kind = when (t) {
            android.media.MediaRoute2Info.TYPE_BLUETOOTH_A2DP, android.media.MediaRoute2Info.TYPE_BLE_HEADSET,
            android.media.MediaRoute2Info.TYPE_HEARING_AID -> OutputDevice.Kind.BLUETOOTH
            android.media.MediaRoute2Info.TYPE_WIRED_HEADSET, android.media.MediaRoute2Info.TYPE_WIRED_HEADPHONES -> OutputDevice.Kind.WIRED
            android.media.MediaRoute2Info.TYPE_USB_DEVICE, android.media.MediaRoute2Info.TYPE_USB_HEADSET,
            android.media.MediaRoute2Info.TYPE_USB_ACCESSORY -> OutputDevice.Kind.USB
            android.media.MediaRoute2Info.TYPE_BUILTIN_SPEAKER -> OutputDevice.Kind.THIS_PHONE
            else -> null
        }
        if (kind != want.kind) return false
        // (one route of that kind, or the one by name)
        return want.name.isEmpty() || info.name.toString().trim().equals(want.name.trim(), true) || kind != OutputDevice.Kind.BLUETOOTH
    }
}
