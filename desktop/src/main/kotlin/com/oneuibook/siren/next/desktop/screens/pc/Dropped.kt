package com.oneuibook.siren.next.desktop.screens.pc

import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.main
import java.io.File
import java.net.URI
import java.util.Locale

/**
 * Files and folders let go over the window, on any page: a folder's music is this PC's from then on, a music file's folder likewise
 * (Siren reads folders, no single files). What is said over the window while they are held there.
 */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.dropped(app: PcApp): Modifier = composed {
    var over by remember { mutableStateOf(false) }
    val target = remember(app) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) { over = true }
            override fun onExited(event: DragAndDropEvent) { over = false }
            override fun onEnded(event: DragAndDropEvent) { over = false }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                over = false
                val files = (event.dragData() as? DragData.FilesList)?.readFiles().orEmpty().mapNotNull { runCatching { File(URI(it)) }.getOrNull() }
                if (files.isEmpty()) return false
                app.io.execute { take(app, files) }
                return true
            }
        }
    }
    val look = LocalLook.current
    val words = stringResource(R.string.pc_drop_here)
    val letters = rememberTextMeasurer()
    val style = ink(Sizes.SECTION, Color.White, STRONG)
    // (not what is just being dragged out of the share window)
    dragAndDropTarget({ !app.shareOut.dragging && it.dragData() is DragData.FilesList }, target).drawWithContent {
        drawContent()
        if (!over) return@drawWithContent
        drawRect(Color.Black.copy(alpha = 0.45f))
        val in_ = 14.dp.toPx()
        drawRoundRect(look.accent, Offset(in_, in_), Size(size.width - 2 * in_, size.height - 2 * in_), CornerRadius(Sizes.SHEET.dp.toPx()), Stroke(2.dp.toPx()))
        val l = letters.measure(words, style, maxLines = 1)
        drawText(l, topLeft = Offset((size.width - l.size.width) / 2f, (size.height - l.size.height) / 2f))
    }
}

/** The folders [files] bring: they themselves, or where a music file of them lies. */
internal fun foldersOf(files: List<File>): List<String> =
    files.mapNotNull { f -> if (f.isDirectory) f else f.parentFile?.takeIf { f.extension.lowercase(Locale.ROOT) in MUSIC } }.map { it.path }.distinct()

private fun take(app: PcApp, files: List<File>) {
    // (the first setup of lossless is open: the program the user got on their own)
    val zip = files.singleOrNull()?.takeIf { app.shell.setup && it.isFile }
    if (zip != null) { app.main.post { app.soloist.take(zip) }; return }
    val found = foldersOf(files)
    if (found.isEmpty()) { app.say(app.getString(R.string.pc_drop_none)); return }
    val had = app.folders.scan.value.folders
    val new = found.filter { it !in had }
    if (new.isNotEmpty()) app.folders.useFolders(had + new)
    app.main.post { app.shell.leave(); app.browse.show(Tab.LIBRARY, listOf(ThisPc.route(app))) }
    app.say(app.getString(if (new.isEmpty()) R.string.pc_folder_had else R.string.pc_folder_added, (new.ifEmpty { found }).joinToString(", ") { File(it).name.ifEmpty { it } }))
}

/** What the core takes for music (core/siren-sources/src/folders/names.rs, AUDIO). */
private val MUSIC = setOf("mp3", "flac", "m4a", "mp4", "aac", "ogg", "oga", "opus", "wav", "aif", "aiff", "mka", "ape", "wv", "3gp")
