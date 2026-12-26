package com.oneuibook.siren.next.settings

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.GroupSeparator
import com.oneuibook.siren.next.core.OutputTest
import com.oneuibook.siren.next.output.DeviceForm
import com.oneuibook.siren.next.output.of
import com.oneuibook.siren.next.output.LocalRoutes

/** Settings > 디버그 > 소리 출력 비교 (test builds): the Rust core's two ways of making sound, one tap each ([OutputTest]). */
@Composable
internal fun OutputTestPage() {
    val ctx = LocalContext.current
    val routes = (ctx.applicationContext as SirenApp).routes
    val test = remember { OutputTest(ctx) { LocalRoutes.kindName(routes.now.value.current) } }
    DisposableEffect(test) { onDispose { test.close() } }
    val idle = stringResource(R.string.output_test_idle)
    Group(null) {
        OutputTest.Way.entries.forEachIndexed { i, way ->
            if (i > 0) GroupSeparator()
            val name = stringResource(if (way == OutputTest.Way.AAUDIO) R.string.output_test_aaudio else R.string.output_test_track)
            GroupRow(name, if (test.playing == way) BIcon.PAUSE else BIcon.PLAY, OutputTest.results[way] ?: idle, { test.toggle(way) })
        }
    }
    Caption(stringResource(R.string.output_test_note))
    val now by routes.now.collectAsState()
    Group(stringResource(R.string.output_test_device)) {
        Option(stringResource(R.string.output_test_auto), test.device == 0) { test.pick(0) }
        now.routes.forEach { r ->
            GroupSeparator()
            Option(r.name.ifEmpty { stringResource(DeviceForm.labelRes(DeviceForm.of(ctx))) }, test.device == r.id) { test.pick(r.id) }
        }
    }
    Group(null) {
        if (SystemEq.available(ctx)) {
            GroupRow(stringResource(R.string.output_test_eq), BIcon.HEADPHONES, onClick = {
                @Suppress("DEPRECATION")
                runCatching { (ctx as Activity).startActivityForResult(SystemEq.panel(ctx, test.session), SystemEq.REQUEST_PANEL) }
            })
            GroupSeparator()
        }
        GroupRow(stringResource(R.string.output_test_copy), BIcon.LIST, onClick = {
            ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Siren output test", OutputTest.report()))
            Toast.makeText(ctx, R.string.copied, Toast.LENGTH_SHORT).show()
        })
    }
}
