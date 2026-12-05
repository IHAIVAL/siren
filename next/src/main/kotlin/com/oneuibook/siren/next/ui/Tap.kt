package com.oneuibook.siren.next.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier

/**
 * A tap with no press mark: the player never shows Compose's grey press box (b30, user "가사 누를때 이 병신같은 검은 처리";
 * the old views had none).
 */
fun Modifier.tap(onClick: () -> Unit): Modifier = clickable(interactionSource = null, indication = null, onClick = onClick)
