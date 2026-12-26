package com.oneuibook.siren.next.output

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build

@Volatile private var cached: DeviceForm.Form? = null

/** This device: a hinge (or a Galaxy Z Fold) is a foldable; else a display whose shorter side is 600dp or more is a tablet. */
@Suppress("UnusedReceiverParameter")
fun DeviceForm.of(c: Context): DeviceForm.Form = cached ?: DeviceForm.decide(
    hinge = runCatching { c.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE) }.getOrDefault(false),
    model = Build.MODEL.orEmpty(),
    // (the display's, not the window's: a tablet in split screen is still a tablet)
    smallestDp = Resources.getSystem().configuration.smallestScreenWidthDp,
).also { cached = it }
