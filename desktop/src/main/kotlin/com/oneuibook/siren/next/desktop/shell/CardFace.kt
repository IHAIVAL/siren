package com.oneuibook.siren.next.desktop.shell

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.R

/**
 * What the whole-window player's controls lie on, by the phone's three (its 디자인 고르기 > 플레이어 모양). The PC has a key of its own
 * and not the phone's two (`plateau_face`, `plateau_glow`): those go between the user's devices ([com.oneuibook.siren.next.settings.LookKeys]),
 * and the phone's first is words alone while the PC's is the dark glass the user chose for it (12-27). So neither changes the other's.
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
