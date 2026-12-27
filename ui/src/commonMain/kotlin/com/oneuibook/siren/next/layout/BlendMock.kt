package com.oneuibook.siren.next.layout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** MOCK ONLY (tablet + PC blend pictures, 12-27). Never commit. */
object BlendMock {
    /** [col]: the room the column takes at the pages' left, dp (0: none); [named]: with names, else icons; [bar]: the PC's play bar while the player is down; [table]: song rows as a table; [on]: the row that is open. */
    data class Spec(val col: Float = 0f, val named: Boolean = true, val bar: Boolean = false, val table: Boolean = false, val on: String = "home")
    var now by mutableStateOf(Spec())
    const val BAR_ROOM = 92f
    const val NAMED = 264f
    const val RAIL = 76f
}
