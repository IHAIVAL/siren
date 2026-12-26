package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.PageTitle
import com.oneuibook.siren.next.desktop.design.ScrollPage
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.ink
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A licence's own page: this and its file's name (the phone's Licenses.PAGE). */
internal const val LICENSE = "license:"

/** The texts lie beside the app, in the folder it came in; the build makes them (licenses/notices.gradle.kts, handOver). None: Siren was started from a build. */
internal object PcLicenses {
    const val DIR = "licenses"
    const val SOURCE = "https://github.com/IHAIVAL/siren"
    /** The phone's order; a file not named here comes last. */
    private val ORDER = listOf("Siren-MIT.txt", "NOTICES.txt", "GPL-3.0.txt", "Apache-2.0.txt", "MPL-2.0.txt")
    private const val PIECE = 30

    fun files(here: File?): List<String> = here?.let { File(it, DIR).list() }.orEmpty().filter { it.endsWith(".txt") }
        .sortedWith(compareBy({ ORDER.indexOf(it).let { i -> if (i < 0) ORDER.size else i } }, { it }))

    fun title(file: String, list: String): String = when (file) {
        "Siren-MIT.txt" -> "Siren"
        "NOTICES.txt" -> list
        "GPL-3.0.txt" -> "GNU General Public License 3.0"
        "Apache-2.0.txt" -> "Apache License 2.0"
        "MPL-2.0.txt" -> "Mozilla Public License 2.0"
        else -> file.removeSuffix(".txt")
    }

    /** In pieces, so that only what is in sight of a few hundred KB is drawn. Only a file of the folder itself. */
    fun pieces(here: File?, file: String): List<String> = if (file !in files(here)) emptyList() else File(File(here, DIR), file).readLines().chunked(PIECE) { it.joinToString("\n") }
}

@Composable
internal fun LicenseRows(app: PcApp) {
    Note(stringResource(R.string.licenses_note), Modifier.padding(bottom = 6.dp), lines = 12)
    val files = remember { PcLicenses.files(app.home.here) }
    if (files.isEmpty()) Note(stringResource(R.string.pc_licenses_none), Modifier.padding(bottom = 6.dp))
    for (f in files) SettingRow(PcLicenses.title(f, stringResource(R.string.licenses_list)), when (f) {
        "Siren-MIT.txt" -> stringResource(R.string.licenses_siren)
        "NOTICES.txt" -> stringResource(R.string.licenses_list_note)
        else -> null
    }) { WordButton(stringResource(R.string.pc_set_open)) { app.browse.open(Route.Settings(LICENSE + f)) } }
    SettingRow(stringResource(R.string.licenses_source), PcLicenses.SOURCE.removePrefix("https://")) { WordButton(stringResource(R.string.pc_set_open)) { app.web(PcLicenses.SOURCE) } }
    Note(stringResource(R.string.about_note), Modifier.padding(top = 10.dp))
}

/** One text, its lines as they are in the file. */
@Composable
internal fun LicenseText(app: PcApp, file: String) {
    val pieces by produceState(emptyList<String>(), file) { value = withContext(Dispatchers.IO) { runCatching { PcLicenses.pieces(app.home.here, file) }.getOrDefault(emptyList()) } }
    val look = LocalLook.current
    SelectionContainer {
        ScrollPage {
            item(key = "title") { PageTitle(PcLicenses.title(file, stringResource(R.string.licenses_list))) }
            items(pieces) { Words(it, ink(12.5f, look.text2, line = 1.4f), Modifier.padding(horizontal = Sizes.EDGE.dp), lines = Int.MAX_VALUE) }
        }
    }
}
