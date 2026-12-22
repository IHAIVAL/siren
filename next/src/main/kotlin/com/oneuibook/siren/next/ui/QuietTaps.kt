package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.SoundEffectOnInteraction

/**
 * No system click sound for any tap inside [content] (user card 12-19 17:48 KST "끄기"). Compose's clickable and
 * combinedClickable ([tap], `pressable`) play the phone's touch sound when it is on, while the taps read by pointerInput
 * (player, bottom bar, plateau) never did, so some buttons clicked and others did not. The whole app sits in this once
 * (MainActivity; the PC has no such sound). docs/COMPOSE_113_PLAN.md A.
 */
@Composable
fun QuietTaps(content: @Composable () -> Unit) = SoundEffectOnInteraction(enabled = false, content = content)
