package com.oneuibook.siren.next.desktop.screens.pc

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.settings.NEW

internal const val TAG_ADD_FOLDER = "pc_add_folder"
internal const val TAG_ADD_SERVER = "pc_add_server"

/**
 * The two ways to music of one's own, beside each other where a page has none yet: a folder of this PC's, and a music server.
 * [main]: they are what the page is for.
 */
@Composable
internal fun AddMusic(app: PcApp, main: Boolean = true) {
    WordButton(stringResource(R.string.net_add_folder), Modifier.testTag(TAG_ADD_FOLDER), BIcon.PLUS, main) { app.addFolder() }
    WordButton(stringResource(R.string.pc_server_add), Modifier.testTag(TAG_ADD_SERVER), BIcon.PLUS) { app.shell.server = NEW }
}
