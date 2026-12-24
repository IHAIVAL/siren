package com.oneuibook.siren.next.layout

/**
 * MOCK ONLY (tablet split film, 12-25): how the tablet's player pane beside the pages goes between its third lines.
 * 0: as shipped (the form held while the handle is dragged, swapped at once when it is let go). 1: the form follows the
 * handle, one column at the first line, two columns at the second. 2: the same, the second line's form the unfolded
 * screen's upright one (one column, the cover centred). Never to main.
 */
object SplitMock {
    @JvmField var mode = 0
    /** Set while [Classic.rest] is asked for the wide one-column form whatever the pane's shape. */
    @JvmField var v4Now = false
}
