package com.oneuibook.siren.next.output

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import com.oneuibook.siren.next.output.Outputs.Form
import com.oneuibook.siren.next.state.OutputDevice

/**
 * What the phone knows of a Bluetooth output besides its name: the class the device gives itself, and the name its maker gave it. Read from
 * the paired devices with the "nearby devices" permission where Siren holds it already; it is not asked for here, and without it nothing is known.
 * (What tells headphones from earbuds, the system's own "device type", is not for ordinary apps.)
 */
internal class BtForms(private val app: Context) {
    private class Known(val form: Form, val maker: String)
    /** By the name on the list: the paired devices are looked through once for each. */
    private val known = HashMap<String, Known>()

    fun told(r: Outputs.Route): Outputs.Route {
        if (r.kind != OutputDevice.Kind.BLUETOOTH || r.name.isEmpty()) return r
        val k = known[r.name] ?: runCatching { look(r.name) }.getOrNull()?.also { known[r.name] = it } ?: return r
        return r.copy(form = if (r.form == Form.UNSAID) k.form else r.form, maker = k.maker)
    }

    /** Null: not known yet. Two of one name that say different things say nothing. */
    @SuppressLint("MissingPermission")   // (AudioInfo.btAllowed)
    private fun look(name: String): Known? {
        if (!AudioInfo.btAllowed(app)) return null
        val paired = app.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty()
        val mine = paired.filter { d -> name.equals(d.alias?.trim(), true) || name.equals(d.name?.trim(), true) }
        val classes = mine.mapNotNull { it.bluetoothClass }
        if (classes.isEmpty()) return null
        return Known(classes.map { formOf(it.deviceClass) }.filter { it != Form.UNSAID }.distinct().singleOrNull() ?: Form.UNSAID,
            mine.mapNotNull { it.name?.trim() }.distinct().singleOrNull()?.takeIf { !it.equals(name, true) }.orEmpty())
    }

    companion object {
        /** A "hands-free" device is a car as often as something worn, so it says nothing. */
        fun formOf(deviceClass: Int): Form = when (deviceClass) {
            BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES, BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET -> Form.WORN
            BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO, BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO,
            BluetoothClass.Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER, BluetoothClass.Device.AUDIO_VIDEO_SET_TOP_BOX -> Form.SPEAKER
            BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> Form.CAR
            else -> Form.UNSAID
        }
    }
}
