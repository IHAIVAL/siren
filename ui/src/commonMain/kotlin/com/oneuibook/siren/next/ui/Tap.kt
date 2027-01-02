package com.oneuibook.siren.next.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.mark

/**
 * A tap with no press mark: the player never shows Compose's grey press box (b30, user "가사 누를때 이 병신같은 검은 처리";
 * the old views had none).
 */
fun Modifier.tap(onClick: () -> Unit): Modifier = tap(Mark.PLAYER, onClick = onClick)

/** [mark]: how it shows a PC's mouse and keyboard ([Mark.NONE]: not at all); [tip]: its words there, and its name for a screen reader. */
fun Modifier.tap(mark: Mark, tip: String? = null, onClick: () -> Unit): Modifier =
    mark(mark, tip).clickable(interactionSource = null, indication = null, onClick = onClick)
        .then(if (tip == null) Modifier else Modifier.semantics { contentDescription = tip })
