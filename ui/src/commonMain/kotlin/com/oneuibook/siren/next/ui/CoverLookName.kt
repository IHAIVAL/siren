package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.look.CoverLook

/** What [look] is called in the settings, on the phone and the PC. */
fun coverLookName(look: CoverLook): Int = when (look) {
    CoverLook.FULL -> R.string.cover_look_full
    CoverLook.LP -> R.string.cover_look_lp
    CoverLook.FRAME -> R.string.cover_look_frame
}
