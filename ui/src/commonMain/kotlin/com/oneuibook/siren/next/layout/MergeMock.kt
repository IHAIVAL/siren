package com.oneuibook.siren.next.layout

/**
 * MOCK ONLY, NEVER MERGE (tablet study 12-27: 1:1 and 1/3 made one): the tablet's player alone rests in one place, [stop] of
 * the window, in its wide form; with a panel at 2/3 its half is a third ([keep] false) or as wide as at the stop ([keep]).
 * [rail]: the library's column is a rail beside the player whatever room the pages have.
 */
object MergeMock {
    @Volatile var stop: Float? = null
    @Volatile var keep: Boolean = false
    @Volatile var rail: Boolean = false
}
