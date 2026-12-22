package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.core.ffi.deviceOfficialName
import com.oneuibook.siren.next.core.ffi.isSiblingDevice
import com.oneuibook.siren.next.core.wire
import java.util.Locale

/**
 * C6: hardware model codes (SM-F956N, 24129PN74G, XT2451-3, CPH2653, NT960XGL, 16Z90S…) to the products' official names,
 * for Samsung, Xiaomi, Lenovo, Motorola, Honor, Oppo, OnePlus, Vivo, iQOO phones and tablets and LG/HP/ASUS/MSI/Acer
 * laptops, in English or Korean. Siren's own Connect devices ("Siren …") are left as they are.
 * The table and its rules are the core's (core/siren-play, device_names).
 */
object DeviceNames {
    internal fun korean(): Boolean = Locale.getDefault().language.equals("ko", true)

    /** Siren's own in-app Connect device ("Siren", "Siren Next (…)"): never renamed. */
    fun isSirenName(name: String?): Boolean = name?.trim()?.startsWith("Siren", ignoreCase = true) == true

    /** The release app ("Siren") or the test build beside it ("Siren Next", package ….next) by its application id. */
    fun sirenPrefix(appId: String): String = if (appId.endsWith(".next")) "Siren Next" else "Siren"

    /**
     * The other Siren app on this same phone (b84: the release app and the test build side by side): a Siren device that
     * is not this app's own ([ownId]) with the same phone name in brackets as this app's ([ownName], "Siren Next (Galaxy
     * Z Fold6)" ↔ "Siren (Galaxy Z Fold6)"; until both are 2.6.1 they may even be called the same). Another phone's or
     * tablet's Siren has its own name.
     */
    fun isSibling(id: String, name: String, ownId: String?, ownName: String?): Boolean = isSiblingDevice(id, name, ownId, ownName.orEmpty())

    /** [rawName] with a known model code replaced by its official name; "" for an empty or "unknown" name. */
    fun resolve(rawName: String?, manufacturer: String = "", ko: Boolean = korean()): String =
        deviceOfficialName(rawName.wire(), manufacturer.wire(), ko)
}
