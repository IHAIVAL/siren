package com.oneuibook.siren.next.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Route

/**
 * Settings > 정보 > 오픈소스 라이선스: the licences the APK has to carry (the whole of it is a GPL-3.0 work because
 * InnerTubeX is in it) and the libraries in it with their notices. The texts are made by the build
 * (licenses/notices.gradle.kts, wired in next/build.gradle.kts) and lie in the assets under [DIR].
 */
object Licenses {
    const val DIR = "licenses"
    const val SOURCE = "https://github.com/IHAIVAL/siren"
    /** A text's own page: this and its file's name. */
    const val PAGE = "license:"
    /** The libraries of the watch app, there when that is inside this one. */
    const val WATCH = "NOTICES-watch.txt"
    /** What the Linux runtime for Soloist is and what is changed in it (soloist-runtime/glibc/prepare.py writes it), there when that is inside. */
    const val RUNTIME = "soloist-runtime.txt"

    /** Siren's own first, then the list of what is in it, then the shared licences; a file not named here comes last. */
    private val ORDER = listOf("Siren-MIT.txt", "NOTICES.txt", WATCH, "GPL-3.0.txt", "Apache-2.0.txt", "MPL-2.0.txt", RUNTIME, "LGPL-2.1.txt")

    fun files(ctx: Context): List<String> =
        ctx.assets.list(DIR).orEmpty().sortedWith(compareBy({ ORDER.indexOf(it).let { i -> if (i < 0) ORDER.size else i } }, { it }))

    fun title(ctx: Context, file: String): String = when (file) {
        "Siren-MIT.txt" -> "Siren"
        "NOTICES.txt" -> ctx.getString(R.string.licenses_list)
        WATCH -> com.oneuibook.siren.next.watch.Watch.libraries?.let { ctx.getString(it) } ?: file
        "GPL-3.0.txt" -> "GNU General Public License 3.0"
        "Apache-2.0.txt" -> "Apache License 2.0"
        "MPL-2.0.txt" -> "Mozilla Public License 2.0"
        RUNTIME -> "Linux runtime (glibc, libgcc_s, libatomic)"
        "LGPL-2.1.txt" -> "GNU Lesser General Public License 2.1"
        "glibc.txt" -> "The GNU C Library (glibc)"
        "libgcc-libatomic.txt" -> "GCC (libgcc_s, libatomic)"
        else -> if (file.startsWith("onnxruntime")) "ONNX Runtime" else file.removeSuffix(".txt")
    }

    /** The text in pieces of [PIECE] lines, so that a page of a few hundred KB draws only what is in sight. */
    fun pieces(ctx: Context, file: String): List<String> =
        ctx.assets.open("$DIR/$file").bufferedReader().useLines { it.toList() }.chunked(PIECE) { it.joinToString("\n") }

    private const val PIECE = 30
}

@Composable
internal fun LicensesPage(m: BrowseModel) {
    val ctx = LocalContext.current
    val files = remember { Licenses.files(ctx) }
    Caption(stringResource(R.string.licenses_note))
    Group(null) {
        for (f in files) GroupRow(Licenses.title(ctx, f), BIcon.LIST, when {
            f == "Siren-MIT.txt" -> stringResource(R.string.licenses_siren)
            f == "NOTICES.txt" || f == Licenses.WATCH -> stringResource(R.string.licenses_list_note)
            f.startsWith("onnxruntime") -> stringResource(R.string.licenses_inside)
            else -> null
        }, { m.open(Route.Settings(Licenses.PAGE + f)) })
    }
    Group(null) {
        GroupRow(stringResource(R.string.licenses_source), BIcon.LINK, Licenses.SOURCE.removePrefix("https://"), {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Licenses.SOURCE))) }
        })
    }
}

/** One text's page, its lines as they are in the file. */
internal fun LazyListScope.licenseText(pieces: List<String>) = items(pieces) {
    BasicText(it, Modifier.fillMaxWidth().padding(horizontal = 24.dp), style = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, color = LocalLook.current.text2))
}
