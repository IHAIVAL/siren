package com.oneuibook.siren.next

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.oneuibook.siren.next.output.DeviceForm
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.output.of
import com.oneuibook.siren.next.ui.OutputLabel

/** The plateau's output label from where the sound is now (§4: it follows at once when the output changes). */
@Composable
fun outputLabel(app: SirenApp): OutputLabel {
    val s by app.store.state.collectAsState()
    val local by app.routes.now.collectAsState()
    val sirens by app.link.peers.collectAsState()
    val friends by app.link.friends.collectAsState()
    // (this phone's own speaker: the old player's DEVICE speaker icon, AudioInfo.deviceIconForName; diff item 14)
    val l = Outputs.label(s.output, local.current, com.oneuibook.siren.next.ui.Glyph.SPEAKER, sirens, friends)
    // (2.0.0 item 26: this device's own speaker is named for what it is, "이 태블릿" on a tablet; "" was "이 휴대폰" everywhere)
    val own = androidx.compose.ui.res.stringResource(DeviceForm.labelRes(
        DeviceForm.of(androidx.compose.ui.platform.LocalContext.current)))
    return if (l.name.isEmpty()) l.copy(name = own) else l
}
