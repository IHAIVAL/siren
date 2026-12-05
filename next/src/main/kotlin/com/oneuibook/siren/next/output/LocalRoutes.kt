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

    fun read() {
        val routes = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapNotNull { route(it) }
        _now.value = Now(routes, current(routes))
    }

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
