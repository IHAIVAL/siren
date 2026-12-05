package com.oneuibook.siren.next.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.state.OutputDevice

/**
 * The output picker (§4): one list for every source, opened from the plateau's device label and the now-playing strip.
 * A card over a dim scrim at the bottom of the player; a tap outside closes it.
 */
@Composable
fun OutputPicker(rows: List<Outputs.Row>, onPick: (Outputs.Row) -> Unit, onDismiss: () -> Unit, dark: Boolean = isSystemInDarkTheme()) {
    val fg = if (dark) Color.White else Color(0xFF1C1C1E)
    val none = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(none, null, onClick = onDismiss), contentAlignment = Alignment.BottomCenter) {
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier.navigationBarsPadding().padding(8.dp).widthIn(max = 460.dp).fillMaxWidth()
                .background(if (dark) Color(0xF22A2A2E) else Color(0xF2F4F2F6), shape)
                .border(1.dp, Color(0x33FFFFFF), shape)
                .clickable(remember { MutableInteractionSource() }, null) {}
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
        ) {
            BasicText(stringResource(R.string.output_title), Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                style = TextStyle(color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            for (r in rows) when (r) {
                is Outputs.Row.Local -> {
                    val route = r.route
                    val name = when {
                        route == null -> stringResource(R.string.this_phone)
                        route.name.isNotEmpty() -> route.name
                        route.kind == OutputDevice.Kind.USB -> stringResource(R.string.output_usb)
                        else -> stringResource(R.string.output_wired)
                    }
                    Item(name, if (route == null) Glyph.DEVICE_PHONE else Outputs.routeGlyph(route), r.current, fg) { onPick(r) }
                }
                Outputs.Row.ConnectHeader -> BasicText(stringResource(R.string.output_connect),
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
                    style = TextStyle(color = fg.copy(alpha = 0.6f), fontSize = 13.sp))
                is Outputs.Row.ConnectNote -> BasicText(stringResource(if (r.limited) R.string.output_limit else R.string.output_no_devices),
                    Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = TextStyle(color = fg.copy(alpha = 0.6f), fontSize = 14.sp))
                is Outputs.Row.Connect -> Item(r.device.name, Outputs.connectGlyph(r.device.type), r.current, fg) { onPick(r) }
                Outputs.Row.FindBluetooth -> Item(stringResource(R.string.output_find_bt), Glyph.BLUETOOTH, false, fg.copy(alpha = 0.85f)) { onPick(r) }
            }
        }
    }
}

@Composable
private fun Item(name: String, glyph: Glyph, current: Boolean, fg: Color, onClick: () -> Unit) {
    val accent = Color(0xFFE92D44)
    Row(
        Modifier.fillMaxWidth().height(56.dp).clickable(onClick = onClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        GlyphIcon(glyph, if (current) accent else fg, Modifier.requiredSize(24.dp))
        BasicText(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = if (current) accent else fg, fontSize = 16.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal))
        if (current) GlyphIcon(Glyph.CHECK, accent, Modifier.requiredSize(20.dp))
    }
}
