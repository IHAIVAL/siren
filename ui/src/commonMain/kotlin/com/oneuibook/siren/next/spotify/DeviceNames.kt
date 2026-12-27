package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.core.ffi.deviceOfficialName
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

    /** Siren's own in-app Connect device ("Siren", "Siren 테스트 (…)", "Siren Next (…)"): never renamed. */
    fun isSirenName(name: String?): Boolean = name?.trim()?.startsWith("Siren", ignoreCase = true) == true

    /**
     * The release app ("Siren") or the test build beside it (package ….next) by its application id. (3.11.0, user 12-23:
     * the test build is "Siren 테스트", as its icon says; test builds before it are still "Siren Next" on Connect.)
     */
    fun sirenPrefix(appId: String): String = if (appId.endsWith(".next")) "Siren 테스트" else "Siren"

    private val REGISTERED = Regex("^Siren( 테스트| Next)?( \\(.*\\))?$")

    /** A name a Siren app registers on Connect, of this version or an older one: "Siren (…)", "Siren 테스트 (…)", "Siren Next (…)". */
    fun isRegistered(name: String): Boolean = REGISTERED.matches(name.trim())

    /**
     * What Siren's players on a PC are called on Connect, from the PC's name in Windows. A name that is not plain letters (it
     * goes on a command line and into a page) is a short code. Never changed: Spotify and older Sirens know the PCs by it.
     */
    fun pcConnectName(windowsName: String): String = when {
        windowsName.isEmpty() -> "Siren PC"
        windowsName.length <= 32 && windowsName.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' } -> "Siren PC ($windowsName)"
        else -> "Siren PC (%04X)".format(Locale.ROOT, windowsName.hashCode() and 0xFFFF)
    }

    private val PC = Regex("^Siren PC( \\(.*\\))?$")

    /** A name Siren's players on a PC have on Connect ([pcConnectName]). */
    fun isPcName(name: String): Boolean = PC.matches(name.trim())

    /**
     * The PC's own name in [name], where it is one of [pcConnectName]'s and has it; null: a short code, which nothing can be read from, or
     * no Siren's player on a PC.
     */
    fun pcOwnName(name: String): String? =
        PC_NAMED.matchEntire(name.trim())?.groupValues?.get(1)?.takeUnless { CODE.matches(it) }

    private val PC_NAMED = Regex("^Siren PC \\((.+)\\)$")
    private val CODE = Regex("[0-9A-F]{4}")

    /** [rawName] with a known model code replaced by its official name; "" for an empty or "unknown" name. */
    fun resolve(rawName: String?, manufacturer: String = "", ko: Boolean = korean()): String =
        deviceOfficialName(rawName.wire(), manufacturer.wire(), ko)
}
