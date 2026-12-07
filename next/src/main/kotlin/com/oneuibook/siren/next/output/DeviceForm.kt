package com.oneuibook.siren.next.output

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.DeviceNames
import com.oneuibook.siren.next.ui.Glyph
import java.util.Locale

/**
 * 2.0.0 item 26 (user, Tab S10+ screenshot: "태블릿인데 이 휴대폰 멘트인것, 폴드 아이콘이 PC인것"): what kind of device
 * this one is, for the output list's own row ("이 태블릿" on a tablet), and what kind another Siren is: Spotify lists
 * every web player (Siren's in-app device too) as "Computer", so "Siren Next (승원의 Z Fold6)" had the PC icon. Its form
 * is read from its name (Siren names its device after the phone, [DeviceNames.localDeviceName]); a Siren that says
 * nothing is a phone (Siren runs on Android only).
 */
object DeviceForm {
    enum class Form { PHONE, FOLDABLE, TABLET }

    @Volatile private var cached: Form? = null

    /** This device: a hinge (or a Galaxy Z Fold) is a foldable; else a display whose shorter side is 600dp or more is a tablet. */
    fun of(c: Context): Form = cached ?: decide(
        hinge = runCatching { c.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE) }.getOrDefault(false),
        model = Build.MODEL.orEmpty(),
        // (the display's, not the window's: a tablet in split screen is still a tablet)
        smallestDp = Resources.getSystem().configuration.smallestScreenWidthDp,
    ).also { cached = it }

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
    }

    private val TABLET_WORDS = listOf("tab", "pad", "tablet", "탭", "패드", "태블릿", "タブ", "パッド")
    private val FOLD_WORDS = listOf("fold", "폴드", "フォールド", "find n", "magic v", "x fold", "oneplus open", "원플러스 오픈")

    /** Another Siren's form from its Connect name ("Siren Next (갤럭시 탭 S10+)"); null when [name] is not a Siren's. */
    fun ofSirenName(name: String): Form? {
        if (!DeviceNames.isSirenName(name)) return null
        val n = name.lowercase(Locale.ROOT)
        return when {
            FOLD_WORDS.any { it in n } -> Form.FOLDABLE
            TABLET_WORDS.any { Regex("(^|[^a-z])" + Regex.escape(it)).containsMatchIn(n) } -> Form.TABLET
            else -> Form.PHONE
        }
    }
}
