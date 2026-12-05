package com.oneuibook.siren.next

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.output.LocalRoutes
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.OutputLabel
import com.oneuibook.siren.next.ui.OutputPicker

/** The plateau's output label from where the sound is now (§4: it follows at once when the output changes). */
@Composable
fun outputLabel(app: SirenApp): OutputLabel {
    val s by app.store.state.collectAsState()
    val local by app.routes.now.collectAsState()
    return Outputs.label(s.output, local.current)
}

/**
 * The output picker wired to the app: the Connect list asked once when it opens (one request, §4), the phone's routes
 * live, and a pick carried out (Spotify transfer, back to this phone, the system switcher, Bluetooth settings).
 */
@Composable
fun OutputPickerHost(app: SirenApp, activity: Activity, onClose: () -> Unit) {
    val s by app.store.state.collectAsState()
    val local by app.routes.now.collectAsState()
    val spotify = s.track?.id?.source != Source.LOCAL
    var connect by remember { mutableStateOf<List<Device>?>(null) }
    var limited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        app.routes.read()
        if (spotify) app.spotify.devices({ l -> app.main.post { connect = l } }, { e -> app.main.post { connect = emptyList(); limited = e.code == 429 } })
    }
    val rows = Outputs.rows(s.output, local.routes, local.current, connect, SpotifyWebDevice.deviceId, limited, spotify)
    OutputPicker(rows, onPick = { row ->
        onClose()
        for (step in Outputs.pick(row, s.output, local.current)) when (step) {
            Outputs.Step.TakeHere -> app.spotify.takeHere()
            is Outputs.Step.Transfer -> app.spotify.transfer(step.device)
            Outputs.Step.SystemSwitcher -> LocalRoutes.showSystemSwitcher(activity)
            Outputs.Step.BluetoothSettings -> LocalRoutes.bluetoothSettings(activity)
        }
    }, onDismiss = onClose)
}
