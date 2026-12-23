package com.oneuibook.siren.next.desktop

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.PillButton
import com.oneuibook.siren.next.browse.Type
import com.oneuibook.siren.next.settings.OneUiSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.jvm.optionals.getOrNull
import kotlin.system.exitProcess

/** The two small windows Siren has while it is not the player: moving to its place ([placing]) and going away ([leaving]). */

/** What the Siren that comes back is told when a new one could not take its place; after it, the file that was missing if one was. */
const val FELL_BACK = "--fell-back"
/** How `--uninstall` ends when the user said yes: the folder is Uninstall.cmd's to take away. */
const val GONE = 10

/**
 * `--place <pid>`: this Siren, in a folder of its own, takes the place of the one on the PC once [asked], the one the user pressed in,
 * has ended. The new one has to show its window; when it does not, the one before comes back.
 */
fun placing(place: PcPlace, asked: ProcessHandle?, data: File) {
    small(R.string.pc_placing) { done ->
        var part by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) { place(place, asked, data) { part = it } }
            done()
        }
        val look = LocalLook.current
        Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center) {
            BasicText(stringResource(R.string.pc_placing), style = Type.section.copy(color = look.text))
            Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(4.dp).background(look.chip, RoundedCornerShape(2.dp))) {
                Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(look.accent, RoundedCornerShape(2.dp)))
            }
        }
    }
}

/** What [placing] does, without its window. True: the new one runs. */
internal fun place(place: PcPlace, asked: ProcessHandle?, data: File, said: (Float) -> Unit = {}): Boolean {
    // (it still plays, or somebody started another one meanwhile: nothing is touched)
    if (asked != null && runCatching { asked.onExit().get(60, TimeUnit.SECONDS) }.isFailure) return false
    if (!OnlyOne.end(data, 20_000)) return false
    val from = place.here ?: return false
    /** The one the user pressed in, and that it did not work. */
    fun before(vararg lost: String) = runCatching { place.start(if (from == place.fresh) place.current else from, FELL_BACK, *lost) }.isSuccess
    try { place.put(from, said) } catch (e: PcPlace.Missing) { before(e.names.first()); return false }
        catch (_: Exception) { before(); return false }
    place.notUp()
    val new = runCatching { place.start(place.current) }.getOrNull()
    if (new != null && place.waitUp(new.toHandle())) return true
    runCatching { place.back() }
    before()
    return false
}

/** `--uninstall`: asks, and asks apart about what Siren keeps of the user's. Ends with [GONE] for a yes. */
fun leaving(place: PcPlace, data: File) {
    var code = 0
    small(R.string.pc_leave) { done ->
        var all by remember { mutableStateOf(false) }
        var going by remember { mutableStateOf(false) }
        LaunchedEffect(going) {
            if (!going) return@LaunchedEffect
            withContext(Dispatchers.IO) { if (leave(place, data, all)) code = GONE }
            done()
        }
        Leaving(all, going, { all = it }, done) { going = true }
    }
    exitProcess(code)
}

/** Siren ends if it runs, and leaves the PC; [all]: with what it kept. False: it did not go. */
internal fun leave(place: PcPlace, data: File, all: Boolean): Boolean =
    runCatching { check(OnlyOne.end(data, 20_000)); place.leave(data.takeIf { all }) }.isSuccess

@Composable
internal fun Leaving(all: Boolean, going: Boolean, onAll: (Boolean) -> Unit, no: () -> Unit, yes: () -> Unit) = Column(Modifier.fillMaxSize().padding(top = 24.dp, bottom = 20.dp)) {
    val look = LocalLook.current
    BasicText(stringResource(if (going) R.string.pc_leaving else R.string.pc_leave_ask), Modifier.padding(horizontal = 28.dp), style = Type.section.copy(color = look.text))
    Group(null) { GroupRow(stringResource(R.string.pc_leave_all), BIcon.STORAGE) { OneUiSwitch(all) { if (!going) onAll(it) } } }
    Caption(stringResource(if (all) R.string.pc_leave_all_note else R.string.pc_leave_note))
    Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        PillButton(BIcon.CLOSE, stringResource(R.string.cancel), false, Modifier.weight(1f).height(48.dp)) { if (!going) no() }
        PillButton(BIcon.CHECK, stringResource(R.string.pc_leave), true, Modifier.weight(1f).height(48.dp)) { if (!going) yes() }
    }
}

private fun small(title: Int, content: @Composable (done: () -> Unit) -> Unit) {
    // (only for its texts; what it would keep goes nowhere)
    val texts = Context(File(System.getProperty("java.io.tmpdir"), "Siren"))
    application(exitProcessOnExit = false) {
        Window(::exitApplication, rememberWindowState(size = DpSize(440.dp, 380.dp), position = WindowPosition(Alignment.Center)),
            title = "Siren · " + texts.getString(title), resizable = false) {
            remember { window.iconImage = ImageIO.read(PcApp::class.java.getResource("/siren.png")) }
            val look = Look(isSystemInDarkTheme())
            CompositionLocalProvider(LocalContext provides texts, LocalLook provides look) { Box(Modifier.fillMaxSize().background(look.bg)) { content(::exitApplication) } }
        }
    }
}

/** The Siren that asked for `--place <pid>`; null: it has ended already. */
internal fun asked(pid: String?): ProcessHandle? = pid?.toLongOrNull()?.let { ProcessHandle.of(it).getOrNull() }
