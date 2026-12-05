package com.oneuibook.siren.next

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.ui.OutputLabel

/** The plateau's output label from where the sound is now (§4: it follows at once when the output changes). */
@Composable
fun outputLabel(app: SirenApp): OutputLabel {
    val s by app.store.state.collectAsState()
    val local by app.routes.now.collectAsState()
    return Outputs.label(s.output, local.current)
}
