package com.oneuibook.siren.next.car

import android.content.Context
import android.os.Bundle
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import com.google.common.collect.ImmutableList
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.RepeatMode

/**
 * The buttons beside ⏮ ⏯ ⏭ on the car's playing screen (docs/ANDROID_AUTO_PLAN.md 6): ♡, shuffle, repeat, each drawn as it
 * is now. A session has one set of them for every app that shows it, so they are there only while a car is on and the
 * phone's own media controls are as they were the rest of the time.
 */
object CarButtons {
    private const val LIKE = "siren.car.LIKE"
    private const val SHUFFLE = "siren.car.SHUFFLE"
    private const val REPEAT = "siren.car.REPEAT"
    enum class Press { LIKE, SHUFFLE, REPEAT }

    /** What the buttons show. [liked] null: no ♡, the song it would be for is only on its way. */
    data class Look(val liked: Boolean?, val shuffle: Boolean, val repeat: RepeatMode)

    /** The buttons' commands: only an app that was given them can send them. */
    val COMMANDS: List<SessionCommand> = listOf(LIKE, SHUFFLE, REPEAT).map { SessionCommand(it, Bundle.EMPTY) }

    fun pressed(c: SessionCommand): Press? = when (c.customAction) { LIKE -> Press.LIKE; SHUFFLE -> Press.SHUFFLE; REPEAT -> Press.REPEAT; else -> null }

    fun of(ctx: Context, l: Look): ImmutableList<CommandButton> = ImmutableList.copyOf(listOfNotNull(
        l.liked?.let { button(ctx, LIKE, if (it) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED, if (it) R.string.unlike else R.string.a11y_like) },
        button(ctx, SHUFFLE, if (l.shuffle) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF, R.string.a11y_shuffle),
        button(ctx, REPEAT, when (l.repeat) { RepeatMode.OFF -> CommandButton.ICON_REPEAT_OFF; RepeatMode.ALL -> CommandButton.ICON_REPEAT_ALL; RepeatMode.ONE -> CommandButton.ICON_REPEAT_ONE }, R.string.a11y_repeat),
    ))

    /** (never in ⏮'s or ⏭'s place) */
    private fun button(ctx: Context, command: String, icon: Int, name: Int) = CommandButton.Builder(icon).setSessionCommand(SessionCommand(command, Bundle.EMPTY))
        .setDisplayName(ctx.getString(name)).setSlots(CommandButton.SLOT_OVERFLOW).build()
}
