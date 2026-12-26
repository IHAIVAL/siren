package io.github.ihaival.siren.soloistprobe

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager
import android.system.Os
import android.system.OsConstants
import java.io.File

/** What Soloist costs while it plays: memory and processor time, taken every few seconds (docs/SOLOIST_PHONE_PLAN.md 10.4, step 6). */
class Measure(private val c: Context, private val pid: Int, private val gaps: () -> Int, private val playedMs: () -> Long) {
    private val began = System.nanoTime()
    private val tick = Os.sysconf(OsConstants._SC_CLK_TCK).toDouble()
    private val battery = c.getSystemService(BatteryManager::class.java)
    private val power = c.getSystemService(PowerManager::class.java)
    private val net = c.getSystemService(ConnectivityManager::class.java)

    private var memory = 0L..0L
    private var cpu0 = -1.0
    private var cpu = 0.0
    private val own0 = android.os.Process.getElapsedCpuTime()
    private val charge0 = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    private val gaps0 = gaps()
    private val played0 = playedMs()
    private var darkNs = 0L
    private var lastNs = began
    private val networks = linkedSetOf<String>()
    private var gone = false

    @Synchronized fun sample() {
        val now = System.nanoTime()
        if (!power.isInteractive) darkNs += now - lastNs
        lastNs = now
        networks += net.getNetworkCapabilities(net.activeNetwork).let {
            when {
                it == null -> "없음"
                it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "모바일"
                else -> "그 밖"
            }
        }
        val kb = runCatching { File("/proc/$pid/status").readLines().first { it.startsWith("VmRSS:") }.filter(Char::isDigit).toLong() }.getOrNull()
        val s = runCatching { File("/proc/$pid/stat").readText().substringAfterLast(") ").split(' ').let { (it[11].toLong() + it[12].toLong()) / tick } }.getOrNull()
        if (kb == null || s == null) {
            gone = true
            return
        }
        memory = if (memory.last == 0L) kb..kb else minOf(memory.first, kb)..maxOf(memory.last, kb)
        if (cpu0 < 0) cpu0 = s
        cpu = s - cpu0
    }

    @Synchronized fun report(): List<String> {
        val min = (lastNs - began) / 60e9
        return listOf(
            "잰 시간 %.1f분 (화면 꺼짐 %.1f분), 네트워크 ${networks.joinToString("/")}".format(min, darkNs / 60e9),
            "Soloist 메모리 ${memory.first / 1024}~${memory.last / 1024}MB, 프로세서 분당 %.2f초".format(if (min > 0) cpu / min else 0.0),
            "시험 앱 프로세서 분당 %.2f초".format(if (min > 0) (android.os.Process.getElapsedCpuTime() - own0) / 1000.0 / min else 0.0),
            "그동안 나온 소리 %.1f분, 끊김 ${gaps() - gaps0}번".format((playedMs() - played0) / 60000.0),
            "배터리 $charge0% → ${battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}%${if (battery.isCharging) " (충전 중)" else ""}",
        ) + if (gone) listOf("재는 동안 Soloist가 사라짐") else emptyList()
    }
}
