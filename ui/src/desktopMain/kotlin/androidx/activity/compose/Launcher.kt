package androidx.activity.compose

import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.swing.SwingUtilities

/** Opens the computer's file window and gives what was picked; null when it was shut. */
class FileLauncher<I> internal constructor(private val go: (I) -> Unit) { fun launch(input: I) = go(input) }

@Composable
fun <I, O> rememberLauncherForActivityResult(contract: ActivityResultContract<I, O>, onResult: (O) -> Unit): FileLauncher<I> {
    val done by rememberUpdatedState(onResult)
    return remember { FileLauncher { input ->
        val ends = contract.endings(input)
        // (after the click is over: the window waits inside the call)
        SwingUtilities.invokeLater {
            val d = FileDialog(null as Frame?, "Siren", FileDialog.LOAD)
            if (ends.isNotEmpty()) {
                d.file = ends.joinToString(";") { "*.$it" }
                d.setFilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in ends }
            }
            d.isVisible = true
            val f = d.file?.let { File(d.directory, it) }
            done(contract.result(f?.let { Uri.parse(it.toURI().toString()) }))
        }
    } }
}
