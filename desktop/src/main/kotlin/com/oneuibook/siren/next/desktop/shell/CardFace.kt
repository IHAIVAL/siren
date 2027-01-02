package com.oneuibook.siren.next.desktop.shell

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.R

/**
 * What the controls of the whole-window player lay on until PC 27.0102.3. They lie on the cover's ground itself since ([WholePlayer], user
 * 2027-01-02), so nothing is drawn by it and the settings have no row for it; what the user picked is kept, still read, and goes with the
 * backup. The PC has a key of its own and not the phone's two (`plateau_face`, `plateau_glow`): those go between the user's devices
 * ([com.oneuibook.siren.next.settings.LookKeys]).
 */
internal enum class CardFace(val key: String, val label: Int) {
    TEXT("text", R.string.pick_face_text), GLASS("glass", R.string.pick_face_glass), GLOW("glow", R.string.pick_face_glow);

    companion object {
        const val PREF = "pc_card_face"
        var now by mutableStateOf(GLASS)
            private set

        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: GLASS
        fun load(p: SharedPreferences) { now = of(p.getString(PREF, null)) }
        fun set(p: SharedPreferences, f: CardFace) { now = f; p.edit().putString(PREF, f.key).apply() }
    }
}
