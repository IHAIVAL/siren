package com.oneuibook.siren.next.desktop.meter

import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.frame.Letters
import java.awt.Toolkit

/**
 * The app measures itself (docs/PC_FOUNDATION_PLAN.md, F0): what drew the window, how long each step of the start took, which
 * movements came late and what the window's thread was at meanwhile. Only numbers and names from the code: it goes into what the
 * user copies for a report (설정 > 정보 > 상태 복사), and stays on this PC otherwise.
 */
object Meter {
    val start = StartTimes()
    val frames = FrameMeter()
    val thread = WindowThread(frames)
    val drawing = Drawing(thread, frames)

    /** Before anything else is done with the window's thread. */
    fun begin() {
        FrameStats.keeper = frames
        Toolkit.getDefaultToolkit().systemEventQueue.push(TimedQueue(thread))
    }

    /** [starts]: this one's number; [log]: how long the last ones took to the first page, this one last. */
    fun lines(starts: Int?, log: String?): List<String> = drawing.lines() + "animations: ${if (Motion.on) "on" else "off in Windows"}" + Letters.says +
        ("start ${starts ?: "?"}: ${start.line()}; classes read ahead: ${if (StartTimes.readAhead) "yes" else "no"}; the last to the first page: ${log?.ifEmpty { null } ?: "none"} ms") +
        frames.lines() + thread.lines()
}
