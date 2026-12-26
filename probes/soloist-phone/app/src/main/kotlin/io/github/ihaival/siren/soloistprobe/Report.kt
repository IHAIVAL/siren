package io.github.ihaival.siren.soloistprobe

import android.content.Context
import android.os.Build
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * The text the user copies: one part for each step, the newest run of it. Kept in the app's folder as it grows, so that it
 * is still there when Android ends the app. Holds no key, name, address or port (docs/SOLOIST_PHONE_PLAN.md 10.2, Lines).
 */
class Report(private val app: Context) {
    private val folder = File(app.filesDir, "report")
    private val parts = java.util.TreeMap<Int, List<String>>()

    init {
        for (s in Step.entries) File(folder, "${s.number}").takeIf { it.isFile }?.let { parts[s.number] = it.readLines() }
    }

    @Synchronized fun set(step: Step, lines: List<String>) {
        parts[step.number] = lines
        folder.mkdirs()
        val f = File(folder, "${step.number}.new")
        f.writeText(lines.joinToString("\n"))
        f.renameTo(File(folder, "${step.number}"))
    }
    @Synchronized fun lines(step: Step): List<String> = parts[step.number].orEmpty()
    @Synchronized fun clear() {
        parts.clear()
        folder.deleteRecursively()
    }

    fun text(names: Set<String>): String = Lines.sealed(buildString {
        appendLine("Soloist 시험 보고서")
        header().forEach(::appendLine)
        for (s in Step.entries) lines(s).takeIf { it.isNotEmpty() }?.let { l ->
            appendLine().appendLine("[${s.number}. ${s.title}]")
            l.forEach(::appendLine)
        }
    }.trimEnd(), names)

    private fun header(): List<String> {
        val oneUi = runCatching { // (Samsung's own field, there on their phones only)
            val v = Build.VERSION::class.java.getField("SEM_PLATFORM_INT").getInt(null) - 90000
            ", One UI ${v / 10000}.${v / 100 % 100}"
        }.getOrDefault("")
        val domain = runCatching { File("/proc/self/attr/current").readText().trim('\u0000', '\n').split(':').take(3).joinToString(":") }.getOrDefault("모름")
        val code = app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode
        return listOf(
            "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})$oneUi, 보안 패치 ${Build.VERSION.SECURITY_PATCH}",
            "커널 ${Os.uname().release.substringBefore('-')}, 페이지 ${Os.sysconf(OsConstants._SC_PAGESIZE)}, 영역 $domain, targetSdk ${app.applicationInfo.targetSdkVersion}, 시험 앱 b$code",
        )
    }

    companion object { fun clock(): String = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) }
}

enum class Step(val number: Int, val title: String) {
    SANDBOX(1, "샌드박스 확인"), FETCH(2, "Soloist 받기"), KEY(3, "키 넣기"), DEVICE(4, "기기로 켜기"), PLAY(5, "재생"), MEASURE(6, "재기")
}
