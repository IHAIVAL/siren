package com.oneuibook.siren.next.output

import android.app.Activity
import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.ui.Glyph

/** The output list ([Outputs]) of the running app and what a pick in it does: the player's popover and the watch app (watch/) show the same one. */
class OutputPick(private val app: SirenApp) {
    /** Connect devices are listed for a Spotify song only. */
    val spotify: Boolean get() = app.store.value.track?.id?.source?.phonePlayer != true

    /** Spotify's devices, asked once; [done] on the main thread, `limited`: its request limit is reached. */
    fun devices(done: (List<Device>, limited: Boolean) -> Unit) =
        app.spotify.devices({ l -> app.main.post { done(l, false) } }, { err -> app.main.post { done(emptyList(), err.code == 429) } })

    fun rows(connect: List<Device>?, limited: Boolean): List<Outputs.Row> {
        val local = app.routes.now.value
        // (this phone may be there twice, with its web player and its lossless one: neither is another device)
        val others = connect?.filterNot { app.spotify.owns(it.id) }
        return Outputs.rows(app.store.value.output, local.routes, local.current, others, app.spotify.ownId, limited, spotify, app.link.peers.value,
            app.link.remote.lost, app.link.friends.value)
    }

    /** The name a device's row shows. (item 26: this device's own row says what it is: "이 태블릿" on a tablet) */
    fun name(c: Context, r: Outputs.Row): String = when (r) {
        is Outputs.Row.Local -> r.route.let {
            when {
                it == null -> c.getString(DeviceForm.labelRes(DeviceForm.of(c)))
                it.name.isNotEmpty() -> it.name
                it.kind == OutputDevice.Kind.USB -> c.getString(R.string.output_usb)
                else -> c.getString(R.string.output_wired)
            }
        }
        is Outputs.Row.Connect -> r.name
        is Outputs.Row.Siren -> r.peer.name
        else -> ""
    }

    fun glyph(c: Context, r: Outputs.Row): Glyph = when (r) {
        is Outputs.Row.Local -> r.route?.let { Outputs.routeGlyph(it) } ?: DeviceForm.glyph(DeviceForm.of(c))
        is Outputs.Row.Connect -> r.glyph
        is Outputs.Row.Siren -> Outputs.sirenGlyph(r.peer.form)
        else -> Glyph.BLUETOOTH
    }

    /** The rows that are another device, as the phone's own list of outputs may offer them ([RemoteRoute]): only what is known already. */
    private fun elsewhere(): List<Pair<RemoteRoute.Spot, Outputs.Row>> = rows(app.spotify.lastDevices, false).mapNotNull { r ->
        when (r) {
            is Outputs.Row.Siren -> RemoteRoute.Spot(OutputDevice.Kind.SIREN, r.peer.id, r.peer.name, r.peer.form) to r
            is Outputs.Row.Connect -> if (r.device.restricted) null else RemoteRoute.Spot(OutputDevice.Kind.CONNECT, r.device.id, r.device.name, r.device.type) to r
            else -> null
        }
    }

    fun spots(): List<RemoteRoute.Spot> = elsewhere().map { it.first }

    /** Picked in the phone's own list: [spot], or null: this phone, on whichever output it is on. */
    fun pick(spot: RemoteRoute.Spot?) {
        val row = if (spot != null) elsewhere().firstOrNull { it.first.same(spot) }?.second
            else Outputs.Row.Local(app.routes.now.value.current?.takeIf { it.kind != OutputDevice.Kind.THIS_PHONE }, false)
        if (row != null && app.store.value.output.remote) pick(row, null, "the system's output list")
    }

    /**
     * What a tap on [row] does. [activity] null: picked from the watch, so nothing is asked or opened on the phone.
     * [by]: where it was picked, for the record of songs that move between the user's devices (01-02: six moves in 26
     * seconds, and nothing said whose wish each was). A device is written by its form, never its name.
     */
    fun pick(row: Outputs.Row, activity: Activity?, by: String = if (activity != null) "Siren's list" else "the watch") {
        fun said(what: String) = com.oneuibook.siren.next.playback.EventLogs.buds.add("song move asked in $by: $what")
        val s = app.store.value
        val own = s.track?.id?.source?.phonePlayer == true
        // (first: while a route of Siren's own is on, Android moves the phone's sound to no other output)
        if (row is Outputs.Row.Local) app.remoteRoute?.leave()
        for (step in Outputs.pick(row, s.output, app.routes.now.value.current, own && !app.routes.switches, s.track != null, s.playback.playing)) when (step) {
            Outputs.Step.TakeHere -> { said("Spotify to this device"); app.spotify.takeHere() }
            is Outputs.Step.Transfer -> { said("Spotify to a Connect device (" + step.device.type + ")"); app.spotify.transfer(step.device) }
            is Outputs.Step.SystemRoute -> app.routes.pick(activity, step.route, own)
            is Outputs.Step.Prefer -> app.routes.pick(activity, step.route, own)
            Outputs.Step.BluetoothSettings -> activity?.let { LocalRoutes.bluetoothSettings(it) }
            Outputs.Step.Restricted -> android.widget.Toast.makeText(activity ?: app, R.string.output_restricted, android.widget.Toast.LENGTH_SHORT).show()
            is Outputs.Step.Hand -> { said("to a Siren (" + step.peer.form + ")"); app.link.hand(step.peer) }
            is Outputs.Step.Attach -> { said("follow a Siren (" + step.peer.form + ")"); app.link.attach(step.peer) }
            Outputs.Step.GiveBack -> { said("back to this device"); app.link.giveBack() }
        }
    }
}
