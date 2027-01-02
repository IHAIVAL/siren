package com.oneuibook.siren.next.layout

/** A rectangle in dp, window coordinates. Pure Kotlin so layouts are tested without a device. */
data class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
    val w: Float get() = r - l
    val h: Float get() = b - t
    val cx: Float get() = (l + r) / 2f
    val cy: Float get() = (t + b) / 2f

    fun inset(dx: Float, dy: Float = dx) = Box(l + dx, t + dy, r - dx, b - dy)
    fun offset(dx: Float, dy: Float) = Box(l + dx, t + dy, r + dx, b + dy)
    fun contains(o: Box, eps: Float = 0.01f) = o.l >= l - eps && o.t >= t - eps && o.r <= r + eps && o.b <= b + eps

    companion object {
        fun ltwh(l: Float, t: Float, w: Float, h: Float) = Box(l, t, l + w, t + h)
        fun square(l: Float, t: Float, s: Float) = Box(l, t, l + s, t + s)
    }
}

fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k
fun lerp(a: Box, b: Box, k: Float) = Box(lerp(a.l, b.l, k), lerp(a.t, b.t, k), lerp(a.r, b.r, k), lerp(a.b, b.b, k))

/** System bars and cutouts the content keeps clear of (dp). The player on its side ignores the punch hole (user 12-03). */
data class Insets(val top: Float = 0f, val bottom: Float = 0f,
                  /** The system's bottom gesture area (old Ui.gestureInset, mandatorySystemGestures): the strip keeps clear of up to 18dp of it. */
                  val gesture: Float = bottom,
                  /** The camera's hole or the navigation bar at the left and the right edge: only the standing bar and the pages beside it keep clear of them. */
                  val left: Float = 0f, val right: Float = 0f)

/**
 * The window the app gets (dp) and, for telling a nearly square foldable apart from a tablet, the whole display's long
 * and short sides (dp).
 */
data class WindowSpec(
    val w: Float,
    val h: Float,
    val insets: Insets = Insets(),
    val displayLong: Float = maxOf(w, h),
    val displayShort: Float = minOf(w, h),
    /** px per dp: the old layout floors a few lengths to whole pixels ([Classic]). */
    val density: Float = 2.625f,
    /** The window is shared with another app (Android's split screen, multi-window): [StripShow.AUTO] has no strip there. */
    val multiWindow: Boolean = false,
    /** The corner radius of the screen the window is on, as the device tells it (dp); 0: it tells none ([Layout.splitR]). */
    val corner: Float = 0f,
    /** The system draws its own icons over the window's top (a phone's status bar); false in a PC's window, which needs no veil for them. */
    val statusBar: Boolean = true,
    /**
     * The phone app's forms for a window on its side (user card 12-24 23:45 KST): the bottom bar standing at the right of a
     * low one, an album's cover and songs in two columns. A PC's window has a frame of its own and leaves them off.
     */
    val sideForms: Boolean = false,
    /** On its side and 840 to 1200dp wide it has the library's column and the play bar ([LibraryColumn.leaves]): [LibraryColumn.wanted] of its display and the user's switch (Settings > 하단바). */
    val columnInMedium: Boolean = false,
    /** What the shell has decided this window is ([WindowKind.settled]), for everything laid out in it; null: as its size alone says ([WindowKind.fresh]). */
    val decided: WindowKind? = null,
    /** And with it whether the column is a rail for the panel's sake ([LibraryColumn.leaves]). */
    val rail: Boolean? = null,
    /** And whether its play bar has the short seek bar ([PlateauRows.lineWide]); null: as its width says. */
    val lineWide: Boolean? = null,
) {
    val box: Box get() = Box(0f, 0f, w, h)
    val landscape: Boolean get() = w > h
    /** Its display is a foldable's inner one ([WindowKind.NEAR_SQUARE_MAX]). */
    val nearSquare: Boolean get() = displayLong / displayShort < WindowKind.NEAR_SQUARE_MAX
}
