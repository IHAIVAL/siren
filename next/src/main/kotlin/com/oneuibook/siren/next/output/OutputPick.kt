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
            app.link.remote.lost)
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
        is Outputs.Row.Connect -> r.device.name
        is Outputs.Row.Siren -> r.peer.name
        else -> ""
    }

    fun glyph(c: Context, r: Outputs.Row): Glyph = when (r) {
        is Outputs.Row.Local -> r.route?.let { Outputs.routeGlyph(it) } ?: DeviceForm.glyph(DeviceForm.of(c))
        is Outputs.Row.Connect -> Outputs.connectGlyph(r.device.type, r.device.name)
        is Outputs.Row.Siren -> Outputs.sirenGlyph(r.peer.form)
        else -> Glyph.BLUETOOTH
    }

    /** What a tap on [row] does. [activity] null: picked from the watch, so nothing is asked or opened on the phone. */
    fun pick(row: Outputs.Row, activity: Activity?) {
        val s = app.store.value
        val own = s.track?.id?.source?.phonePlayer == true
        for (step in Outputs.pick(row, s.output, app.routes.now.value.current, own && !app.routes.switches, s.track != null)) when (step) {
            Outputs.Step.TakeHere -> app.spotify.takeHere()
            is Outputs.Step.Transfer -> app.spotify.transfer(step.device)
            is Outputs.Step.SystemRoute -> app.routes.pick(activity, step.route, own)
            is Outputs.Step.Prefer -> app.routes.pick(activity, step.route, own)
            Outputs.Step.BluetoothSettings -> activity?.let { LocalRoutes.bluetoothSettings(it) }
            Outputs.Step.Restricted -> android.widget.Toast.makeText(activity ?: app, R.string.output_restricted, android.widget.Toast.LENGTH_SHORT).show()
            is Outputs.Step.Hand -> app.link.hand(step.peer)
            is Outputs.Step.Attach -> app.link.attach(step.peer)
            Outputs.Step.GiveBack -> app.link.giveBack()
        }
    }
}
