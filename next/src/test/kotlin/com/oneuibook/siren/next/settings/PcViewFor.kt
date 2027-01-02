package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import com.oneuibook.siren.next.layout.PcView

/** PC 보기 as the user has it; null: nothing chosen since there is one, as after the update ([PcView.before]). */
fun pcView(p: SharedPreferences, view: PcView?) {
    if (view != null) return Looks.setPcView(p, view)
    p.edit().remove(Looks.PC_VIEW).remove(Looks.FOLD_COLUMN).commit(); Looks.load(p)
}
