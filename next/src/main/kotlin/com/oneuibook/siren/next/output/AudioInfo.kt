package com.oneuibook.siren.next.output

import android.Manifest
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.oneuibook.siren.next.state.OutputDevice
import java.util.Locale

/**
 * The format the sound leaves the phone in (old AudioInfo.java, the format half; PORT_PLAN P2 2.8): the output's
 * codec, bits and rate where the system tells them, for the sound page's signal path. Only real values (user 12-01):
 * Bluetooth bits / rate only from the live codec configuration; an unnamed codec is guessed and marked as a guess
 * (user 12-02). Reading the Bluetooth link needs BLUETOOTH_CONNECT (Android 12+): without it, the name only, no codec.
 * Bit-perfect USB output is not ported (user 12-06 Q2), so USB shows "USB" and the mixer's choice is not named.
 */
object AudioInfo {
    class OutputSpec {
        var deviceName = ""
        var codec = ""
        var bits = 0
        var khz = 0f
        /** Bluetooth or USB. */
        var external = false
        var isBt = false
        var isUsbDac = false
        var isWired = false
        /** The Bluetooth codec is a guess (the link did not name it): shown marked as one. */
        var codecGuess = false

        fun khzText(): String = when {
            khz <= 0f -> ""
            Math.abs(khz - Math.round(khz)) < 0.05f -> "${Math.round(khz)}kHz"
            else -> String.format(Locale.US, "%.1fkHz", khz)
        }

        /** Compact format, e.g. "SSC-UHQ · 24bit / 96kHz", "AAC"; empty for the phone's own speaker. */
        fun formatLine(guessMark: String = ""): String {
            if (!external && bits <= 16 && khz < 96f) return ""
            val sb = StringBuilder()
            if (codec.isNotEmpty()) sb.append(codec).append(if (codecGuess) guessMark else "")
            if (bits > 0) { if (sb.isNotEmpty()) sb.append(" · "); sb.append(bits).append("bit") }
            if (khz > 0f) { if (sb.isNotEmpty()) sb.append(if (bits > 0) " / " else " · "); sb.append(khzText()) }
            return sb.toString()
        }
    }

    /** Tests: a made-up output (null in the app). */
    @Volatile var testSpec: OutputSpec? = null

    private var a2dpProxy: BluetoothA2dp? = null
    private var proxyRequested = false

    /** The app may read the Bluetooth link (Android 12+ asks for "Nearby devices"). */
    fun btAllowed(c: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Asks the system for its A2DP profile once (with the permission); [ready] when it answers. */
    fun init(c: Context, force: Boolean = false, ready: () -> Unit = {}) {
        if ((proxyRequested && !force) || !btAllowed(c)) return
        proxyRequested = true
        runCatching {
            val adapter = (c.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return
            if (!adapter.isEnabled) return
            adapter.getProfileProxy(c.applicationContext, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (profile == BluetoothProfile.A2DP && proxy is BluetoothA2dp) { a2dpProxy = proxy; ready() }
                }
                override fun onServiceDisconnected(profile: Int) { if (profile == BluetoothProfile.A2DP) a2dpProxy = null }
            }, BluetoothProfile.A2DP)
        }
    }

    /**
     * What the sound plays to now: [now], the output [LocalRoutes] says (3.7.4); without it the likeliest: USB first, then
     * Bluetooth, then wired, else the phone (old AudioInfo.current).
     */
    fun current(c: Context, now: Outputs.Route? = null): OutputSpec {
        testSpec?.let { return it }
        val s = OutputSpec()
        init(c)
        runCatching {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return s
            var usb: AudioDeviceInfo? = null; var bt: AudioDeviceInfo? = null; var wired: AudioDeviceInfo? = null
            for (d in am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) LocalRoutes.kindOf(d).let { k ->
                if (now == null || k == now.kind) when (k) {
                    OutputDevice.Kind.USB -> if (usb == null) usb = d
                    OutputDevice.Kind.BLUETOOTH -> if (bt == null) bt = d
                    OutputDevice.Kind.WIRED -> if (wired == null) wired = d
                    else -> {}
                }
            }
            when {
                usb != null -> {
                    s.external = true; s.isUsbDac = true
                    s.deviceName = usb.productName?.toString().orEmpty().ifEmpty { "USB DAC" }
                    // (without bit-perfect the system mixer decides the format: only "USB", old fillUsb)
                    s.codec = "USB"
                }
                bt != null -> fillBluetooth(c, s, bt, am)
                wired != null -> { s.isWired = true; s.deviceName = wired.productName?.toString().orEmpty().ifEmpty { "Wired" } }
            }
        }
        return s
    }

    private val LE_AUDIO = setOf(AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_BLE_BROADCAST, AudioDeviceInfo.TYPE_BLE_HEARING_AID)

    private fun fillBluetooth(c: Context, s: OutputSpec, d: AudioDeviceInfo, am: AudioManager) {
        s.external = true
        s.isBt = true
        val productName = d.productName?.toString().orEmpty().trim()
        s.deviceName = productName.ifEmpty { "Bluetooth" }
        val ble = d.type in LE_AUDIO
        s.codec = if (ble) "LC3" else ""
        // (what is asked below is of A2DP devices: another one may be connected beside this)
        if (d.type != AudioDeviceInfo.TYPE_BLUETOOTH_A2DP && d.type != AudioDeviceInfo.TYPE_BLE_HEADSET) return
        if (!btAllowed(c)) { if (!ble) s.codec = ""; return }
        // 1) the real device name / alias
        val dev = findConnectedA2dpDevice(c)
        var raw = ""
        var budsUuid = false
        if (dev != null) {
            runCatching { dev.name?.trim()?.takeIf { it.isNotEmpty() }?.let { raw = it; s.deviceName = it } }
            runCatching { if (Build.VERSION.SDK_INT >= 30) dev.alias?.trim()?.takeIf { it.isNotEmpty() }?.let { s.deviceName = it } }
            budsUuid = hasSamsungBudsUuid(dev)
        }
        // 2) the live A2DP codec through the proxy (standard and Samsung's own)
        var resolvedVendor = false
        val proxy = a2dpProxy
        if (proxy != null && dev != null) {
            for (m in arrayOf("getCodecStatus", "semGetCodecStatus")) {
                val ok = runCatching {
                    val status = proxy.javaClass.getMethod(m, BluetoothDevice::class.java).invoke(proxy, dev) ?: return@runCatching false
                    val cfg = status.javaClass.getMethod("getCodecConfig").invoke(status) ?: return@runCatching false
                    applyCodecConfig(s, cfg)
                }.getOrDefault(false)
                if (ok) { resolvedVendor = codecPriority(s.codec) >= 8; break }
            }
        }
        // 3) vendor audio parameters unless a high-res vendor codec was confirmed
        if (!resolvedVendor) runCatching {
            val p = am.getParameters("g_bt_codec;bt_codec;a2dp_codec;bt_a2dp_codec;l_bt_codec;sem_bt_codec")
            if (!p.isNullOrEmpty()) {
                val mapped = codecTypeName(-1, p, s.bits, s.khz)
                if (mapped.isNotEmpty() && codecPriority(mapped) > codecPriority(s.codec)) s.codec = mapped
            }
        }
        // 4) Galaxy Buds on a Galaxy phone vs other LDAC / aptX / LHDC, then the guess
        val all = "${s.deviceName} $raw $productName".lowercase(Locale.US)
        val buds = budsUuid || isGalaxyBuds(all)
        resolveBluetoothCodec(s, isSamsung(), all, buds, ble)
        guessBluetoothCodec(s, isSamsung(), buds)
    }

    /** A link that names no codec gets the likely one, marked as a guess (user 12-02 "블투 코덱(예상) 띄우기"). */
    fun guessBluetoothCodec(s: OutputSpec, samsungHost: Boolean, buds: Boolean) {
        if (!s.isBt || s.codec.isNotEmpty()) return
        s.codec = if (samsungHost && buds) "SSC" else "AAC"
        s.codecGuess = true
    }

    /** The final Bluetooth codec, never naming non-Buds LDAC / aptX devices SSC-UHQ (old resolveBluetoothCodec). */
    fun resolveBluetoothCodec(s: OutputSpec, samsungHost: Boolean, allNames: String?, buds: Boolean, ble: Boolean) {
        val n = allNames.orEmpty().lowercase(Locale.US)
        if (samsungHost && buds) {
            if (s.codec.isEmpty() && s.bits > 0 && s.khz > 0f) s.codec = if (s.bits >= 24 && s.khz >= 96f) "SSC-UHQ" else "SSC"
            else if (s.codec == "SSC" && s.bits >= 24 && s.khz >= 96f) s.codec = "SSC-UHQ"
            return
        }
        if (samsungHost && s.codec == "SSC" && s.bits >= 24 && s.khz >= 96f) { s.codec = "SSC-UHQ"; return }
        if (s.codec.isEmpty()) {
            when {
                "airpods" in n || "beats" in n -> s.codec = "AAC"
                s.khz >= 96f || s.bits >= 24 -> s.codec = when {
                    listOf("aptx", "sennheiser", "momentum", "bose", "bowers", "denon").any { it in n } -> "aptX Adaptive"
                    listOf("lhdc", "nothing", "oneplus", "xiaomi", "redmi").any { it in n } -> "LHDC"
                    else -> "LDAC"
                }
                ble -> s.codec = "LC3"
            }
        }
    }

    private fun hasSamsungBudsUuid(dev: BluetoothDevice): Boolean = runCatching {
        dev.uuids?.any { u ->
            val x = u?.toString()?.lowercase(Locale.US) ?: return@any false
            x.startsWith("a23d00bc-") || x.startsWith("f8620674-") || x.startsWith("2e73a4ad-") || x.startsWith("0000fd69-")
        } ?: false
    }.getOrDefault(false)

    private fun findConnectedA2dpDevice(c: Context): BluetoothDevice? {
        a2dpProxy?.let { p ->
            runCatching { (p.javaClass.getMethod("getActiveDevice").invoke(p) as? BluetoothDevice)?.let { return it } }
            runCatching { p.connectedDevices?.firstOrNull()?.let { return it } }
        }
        return runCatching { (c.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.getConnectedDevices(BluetoothProfile.A2DP)?.firstOrNull() }.getOrNull()
    }

    private fun codecPriority(c: String?): Int = when (c) {
        null, "" -> 0
        "SSC-UHQ", "LDAC", "aptX Lossless" -> 10
        "SSC", "aptX Adaptive", "aptX HD", "LHDC" -> 8
        "aptX", "LC3", "Opus" -> 6
        "AAC" -> 4
        else -> 2
    }

    private fun isSamsung(): Boolean = Build.MANUFACTURER.orEmpty().lowercase(Locale.US).contains("samsung")

    fun isGalaxyBuds(name: String?): Boolean {
        val n = name.orEmpty().lowercase(Locale.US)
        return listOf("galaxy buds", "buds3", "buds 3", "buds2", "buds 2", "buds pro", "buds fe", "buds live", "buds+", "sm-r", "갤럭시 버즈", "버즈")
            .any { it in n }
    }

    private fun applyCodecConfig(s: OutputSpec, cfg: Any): Boolean {
        fun call(m: String): Any? = runCatching { cfg.javaClass.getMethod(m).invoke(cfg) }.getOrNull()
        (call("getSampleRate") as? Int)?.let { sampleRateMaskToKhz(it) }?.takeIf { it > 0f }?.let { s.khz = it }
        (call("getBitsPerSample") as? Int)?.let { bitsMaskToInt(it) }?.takeIf { it > 0 }?.let { s.bits = it }
        val name = (call("getCodecName") as? String)?.takeIf { it.isNotEmpty() }
        val type = call("getCodecType") as? Int ?: -1
        val spec1 = call("getCodecSpecific1") as? Long ?: 0L
        var mapped = codecTypeName(type, name, s.bits, s.khz)
        if (mapped.isEmpty() && isSamsung() && isGalaxyBuds(s.deviceName) && type >= 5) {
            mapped = if (s.khz >= 96f || (spec1 and 0xFF) == 96L) "SSC-UHQ" else "SSC"
        }
        if (mapped.isEmpty()) return false
        s.codec = mapped
        return true
    }

    fun codecTypeName(type: Int, rawName: String?, bits: Int, khz: Float): String {
        if (!rawName.isNullOrEmpty() && !rawName.startsWith("UNKNOWN")) {
            val u = rawName.uppercase(Locale.US)
            when {
                "SSC" in u || "SCALABLE" in u || "SEAMLESS" in u -> return if ("UHQ" in u || "96" in u || (bits >= 24 && khz >= 96f)) "SSC-UHQ" else "SSC"
                "LDAC" in u -> return "LDAC"
                "LHDC" in u -> return "LHDC"
                "APTX" in u && "LOSSLESS" in u -> return "aptX Lossless"
                "APTX" in u && "ADAPTIVE" in u -> return "aptX Adaptive"
                "APTX" in u && "HD" in u -> return "aptX HD"
                "APTX" in u -> return "aptX"
                "LC3" in u -> return "LC3"
                "OPUS" in u -> return "Opus"
                "AAC" in u -> return "AAC"
                "SBC" in u -> return "SBC"
            }
        }
        return when (type) {
            0 -> "SBC"; 1 -> "AAC"; 2 -> "aptX"; 3 -> "aptX HD"; 4 -> "LDAC"; 5 -> "LC3"; 6 -> "Opus"
            7, 8 -> if (bits >= 24 && khz >= 96f) "SSC-UHQ" else "SSC"
            else -> ""
        }
    }

    private fun sampleRateMaskToKhz(mask: Int): Float = when {
        mask and 0x20 != 0 -> 192f
        mask and 0x10 != 0 -> 176.4f
        mask and 0x08 != 0 -> 96f
        mask and 0x04 != 0 -> 88.2f
        mask and 0x02 != 0 -> 48f
        mask and 0x01 != 0 -> 44.1f
        else -> 0f
    }

    private fun bitsMaskToInt(mask: Int): Int = when {
        mask and 0x04 != 0 -> 32
        mask and 0x02 != 0 -> 24
        mask and 0x01 != 0 -> 16
        else -> 0
    }

}
