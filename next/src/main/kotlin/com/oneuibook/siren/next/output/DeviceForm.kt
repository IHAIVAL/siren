package com.oneuibook.siren.next.output

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.DeviceNames
import com.oneuibook.siren.next.ui.Glyph
import java.util.Locale

/**
 * 2.0.0 item 26 (user, Tab S10+ screenshot: "태블릿인데 이 휴대폰 멘트인것, 폴드 아이콘이 PC인것"): what kind of device
 * this one is, for the output list's own row ("이 태블릿" on a tablet), and what kind another Siren is: Spotify lists
 * every web player (Siren's in-app device too) as "Computer", so "Siren Next (승원의 Z Fold6)" had the PC icon. Its form
 * is read from its name (Siren names its device after the phone, [DeviceNames.localDeviceName]); a Siren that says
 * nothing is a phone (what this device is: [of], beside this file).
 */
object DeviceForm {
    enum class Form { PHONE, FOLDABLE, TABLET, PC }

    fun decide(hinge: Boolean, model: String, smallestDp: Int): Form = when {
        hinge || model.uppercase(Locale.ROOT).startsWith("SM-F9") -> Form.FOLDABLE
        smallestDp >= 600 -> Form.TABLET
        else -> Form.PHONE
    }

    /** The output list's name for this device's own speaker. */
    fun labelRes(f: Form): Int = if (f == Form.TABLET) R.string.this_tablet else R.string.this_phone

    fun glyph(f: Form): Glyph = when (f) {
        Form.PHONE -> Glyph.DEVICE_PHONE
        Form.FOLDABLE -> Glyph.DEVICE_FOLDABLE
        Form.TABLET -> Glyph.DEVICE_TABLET
        Form.PC -> Glyph.DEVICE_PC
    }

    private val TABLET_WORDS = listOf("tab", "pad", "tablet", "탭", "패드", "태블릿", "タブ", "パッド")
    private val FOLD_WORDS = listOf("fold", "폴드", "フォールド", "find n", "magic v", "x fold", "oneplus open", "원플러스 오픈")

    /**
     * Another Siren's form from its Connect name ("Siren Next (갤럭시 탭 S10+)", "Siren PC (…)"); null when no Siren gives itself
     * [name] (12-26: "Siren Test", a speaker, was drawn as a phone, and so was every PC).
     */
    fun ofSirenName(name: String): Form? {
        if (DeviceNames.isPcName(name)) return Form.PC
        if (!DeviceNames.isRegistered(name)) return null
        val n = name.lowercase(Locale.ROOT)
        return when {
            FOLD_WORDS.any { it in n } -> Form.FOLDABLE
            TABLET_WORDS.any { Regex("(^|[^a-z])" + Regex.escape(it)).containsMatchIn(n) } -> Form.TABLET
            else -> Form.PHONE
        }
    }
}
