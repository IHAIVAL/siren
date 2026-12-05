package com.oneuibook.siren.next.output

import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.OutputLabel
import java.util.Locale

/**
 * The output picker's model (§4), pure so it is tested without a phone: one list for every source, this phone and its
 * local routes on top, the Connect devices under them, "Bluetooth 기기 찾기" last; and what a pick does.
 */
object Outputs {
    /** A local route as the system lists it (AudioDeviceInfo, reduced). */
    data class Route(val id: Int, val name: String, val kind: OutputDevice.Kind)

    sealed interface Row {
        /** [route] null: this phone's own speaker. */
        data class Local(val route: Route?, val current: Boolean) : Row
        data class Connect(val device: Device, val current: Boolean) : Row
        data object ConnectHeader : Row
        /** No Connect device to show, or the list could not be loaded ([limited]: Spotify's request limit). */
        data class ConnectNote(val limited: Boolean) : Row
        data object FindBluetooth : Row
    }

    /** What picking a row does, in order. */
    sealed interface Step {
        /** Moves Spotify playback to this app's own device (the sound then goes where the phone's route is). */
        data object TakeHere : Step
        data class Transfer(val device: Device) : Step
        /** The system's output switcher (Android 14+), Bluetooth settings before that. */
        data object SystemSwitcher : Step
        data object BluetoothSettings : Step
    }

    /**
     * The list. [routes]: the phone's outputs (the speaker included or not; it is shown once, first); [systemRoute]: the
     * one the system plays to now; [connect]: Spotify's devices (null while loading or not Spotify), [inAppId] this
     * app's own Connect device (shown as this phone, never twice).
     */
    fun rows(
        output: OutputDevice,
        routes: List<Route>,
        systemRoute: Route?,
        connect: List<Device>?,
        inAppId: String?,
        connectLimited: Boolean = false,
        spotify: Boolean = true,
    ): List<Row> {
        val here = !output.remote
        val others = routes.filter { it.kind != OutputDevice.Kind.THIS_PHONE }
            .distinctBy { it.kind to it.name.trim().lowercase(Locale.ROOT) }
        val onSpeaker = systemRoute == null || systemRoute.kind == OutputDevice.Kind.THIS_PHONE
        val out = ArrayList<Row>()
        out += Row.Local(null, here && onSpeaker)
        others.forEach { r -> out += Row.Local(r, here && !onSpeaker && same(r, systemRoute)) }
        if (spotify) {
            out += Row.ConnectHeader
            val list = connect.orEmpty().filter { it.id != inAppId }
            if (list.isEmpty()) out += Row.ConnectNote(connectLimited)
            list.forEach { d -> out += Row.Connect(d, output.remote && d.id == output.id) }
        }
        out += Row.FindBluetooth
        return out
    }

    private fun same(a: Route, b: Route?) = b != null && (a.id == b.id || (a.kind == b.kind && a.name.trim().equals(b.name.trim(), true)))

    /**
     * What a pick does. Old rule kept: playback moves between devices only when the user picks one. A local row while a
     * Connect device plays brings the sound back here; then, if another local route than the system's was picked, the
     * system switcher opens to move it (an app cannot route the WebView's sound itself).
     */
    fun pick(row: Row, output: OutputDevice, systemRoute: Route?): List<Step> = when (row) {
        is Row.Local -> {
            val steps = ArrayList<Step>()
            if (output.remote) steps += Step.TakeHere
            val onSpeaker = systemRoute == null || systemRoute.kind == OutputDevice.Kind.THIS_PHONE
            val wantSpeaker = row.route == null
            val already = if (wantSpeaker) onSpeaker else same(row.route!!, systemRoute)
            if (!already) steps += Step.SystemSwitcher
            steps
        }
        is Row.Connect -> if (output.remote && row.device.id == output.id) emptyList() else listOf(Step.Transfer(row.device))
        Row.FindBluetooth -> listOf(Step.BluetoothSettings)
        Row.ConnectHeader, is Row.ConnectNote -> emptyList()
    }

    /** The label of where the sound is now (§4): the Connect device, else the system's local route, else this phone. */
    fun label(output: OutputDevice, systemRoute: Route?, phone: Glyph = Glyph.DEVICE_PHONE): OutputLabel = when {
        output.remote -> OutputLabel(output.name, connectGlyph(output.type))
        systemRoute != null && systemRoute.kind != OutputDevice.Kind.THIS_PHONE -> OutputLabel(systemRoute.name, routeGlyph(systemRoute))
        else -> OutputLabel("", phone)
    }

    fun connectGlyph(type: String): Glyph = when (type.lowercase(Locale.ROOT)) {
        "smartphone" -> Glyph.DEVICE_PHONE
        "tablet" -> Glyph.DEVICE_TABLET
        "computer" -> Glyph.DEVICE_PC
        else -> Glyph.SPEAKER
    }

    /** A local route's icon: over-ear names get headphones, other Bluetooth earbuds; wired headphones; USB a DAC. */
    fun routeGlyph(r: Route): Glyph {
        val n = r.name.lowercase(Locale.ROOT)
        return when (r.kind) {
            OutputDevice.Kind.USB -> Glyph.DAC
            OutputDevice.Kind.WIRED -> Glyph.HEADPHONES
            OutputDevice.Kind.BLUETOOTH -> if (OVER_EAR.any { it in n }) Glyph.HEADPHONES else Glyph.EARBUDS
            else -> Glyph.DEVICE_PHONE
        }
    }

    private val OVER_EAR = listOf(
        "headphone", "wh-", "quietcomfort", "airpods max", "bose 700", "bose nc", "marshall", "beats studio", "beats solo",
        "space one", "xm4", "xm5", "akg", "ath-", "헤드폰", "헤드셋",
    )
}
