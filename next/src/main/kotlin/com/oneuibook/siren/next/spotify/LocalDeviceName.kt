package com.oneuibook.siren.next.spotify

import android.content.Context
import android.os.Build
import android.provider.Settings
import java.util.Locale

@Volatile private var cachedName: String? = null
@Volatile private var cachedLang = ""

/** This phone's official name (its own name in Settings, else the model), cached per language ([DeviceNames.resolve]). */
fun DeviceNames.localDeviceName(c: Context?): String {
    val lang = Locale.getDefault().language
    cachedName?.let { if (lang == cachedLang) return it }
    var custom: String? = null
    if (c != null) {
        custom = runCatching { Settings.Global.getString(c.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
        if (custom.isNullOrBlank()) custom = runCatching { Settings.Secure.getString(c.contentResolver, "bluetooth_name") }.getOrNull()
    }
    val mfr = Build.MANUFACTURER?.trim().orEmpty()
    val model = Build.MODEL?.trim().orEmpty()
    var result = ""
    if (!custom.isNullOrBlank() && !custom.trim().equals("unknown", true)) result = resolve(custom, mfr)
    else if (model.isNotEmpty() && !model.equals("robolectric", true)) result = resolve(model, mfr)
    cachedLang = lang
    cachedName = result
    return result
}
