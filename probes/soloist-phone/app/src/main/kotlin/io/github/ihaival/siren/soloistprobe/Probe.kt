package io.github.ihaival.siren.soloistprobe

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread

/** The steps of the probe (docs/SOLOIST_PHONE_PLAN.md 10.4) and what is known so far; the screen draws from here. */
class Probe private constructor(val app: Context) {
    val linux = Linux(app)
    val report = Report(app)
    /** The step at work, and what it is doing. */
    @Volatile var busy: Step? = null; private set
    @Volatile var doing = ""; private set
    @Volatile var device: Device? = null; private set
    private val names = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    val hasSoloist get() = linux.soloist.exists()
    val hasKey get() = File(app.filesDir, "soloist/key-saved").exists()

    // --- telling the screen -----------------------------------------------------------------------------------------
    private val main = Handler(Looper.getMainLooper())
    private val watchers = mutableSetOf<() -> Unit>()
    fun watch(w: () -> Unit) { watchers += w }
    fun unwatch(w: () -> Unit) { watchers -= w }
    fun changed() { main.post { watchers.toList().forEach { it() } } }

    fun reportText(): String = report.text(synchronized(names) { names.toSet() } + device?.names().orEmpty())

    private fun step(s: Step, work: () -> Unit) {
        if (busy != null || device != null) return
        busy = s
        doing = "준비하는 중"
        changed()
        thread(name = "step") {
            try {
                linux.prepare()
                work()
            } catch (e: Exception) {
                report.set(s, report.lines(s).filterNot { it.startsWith("실패") } + "실패: ${e.message ?: e.javaClass.simpleName}")
            }
            busy = null
            doing = ""
            changed()
        }
    }
    private fun say(text: String) {
        if (doing == text) return
        doing = text
        changed()
    }

    // --- 1 ----------------------------------------------------------------------------------------------------------

    /** Our own Linux program in Soloist's place, mapped from its file and from a memory file; it plays a tone each time. */
    fun sandbox() = step(Step.SANDBOX) {
        val out = mutableListOf("${Report.clock()} 시작")
        for ((how, word) in listOf(Linux.How.FILE to "① 파일에서", Linux.How.MEMORY to "② 메모리에서")) {
            say("$word 올려 보는 중")
            // (from the data folder, as Soloist will be: Android has other rules for the app's own library folder)
            val copy = File(linux.data.parentFile, "check").also { f -> f.delete(); linux.check.copyTo(f).setReadOnly() }
            val got = ConcurrentLinkedQueue<String>()
            val sound = Sound(linux.pipe)
            val end = try {
                linux.start(copy, emptyList(), how, mapOf("SLR_CHECK_DIR" to linux.cache.path, "SLR_CHECK_NAME" to Fetch.HOST))
                    .finish(30) { l -> Lines.ours(Lines.plain(l))?.let(got::add) }
            } finally {
                Thread.sleep(700) // (the end of the tone)
                sound.close()
                copy.delete()
            }
            val bad = got.filter { it.startsWith("check ") && "errno" in it }
            val whole = got.any { it.startsWith("check done") }
            out += "$word: ${if (end.ok && whole) "모두 됨" else if (whole) "${bad.size}가지 안 됨" else "끝까지 못 감, $end"}"
            // (what went well in a word, what did not in full)
            val fine = got.filter { it.startsWith("check ") && it.endsWith(" ok") }.joinToString(" ") { it.removePrefix("check ").removeSuffix(" ok") }
            if (fine.isNotEmpty()) out += "  됨: $fine"
            out += got.filterNot { (it.startsWith("check ") && it.endsWith(" ok")) || it.startsWith("check done") || it.startsWith("slr: pulse pa_") }.distinct().map { "  $it" }
            out += sound.report().map { "  $it" }
            report.set(Step.SANDBOX, out)
        }
    }

    // --- 2 ----------------------------------------------------------------------------------------------------------

    /** Soloist from Spotify's address, then two harmless starts of it: its version, and which sound names it looks for. */
    fun fetch() = step(Step.FETCH) {
        val out = mutableListOf("${Report.clock()} 시작")
        fun note(l: String) { out += l; report.set(Step.FETCH, out) }
        val archive = File(linux.cache, "soloist.tar.gz")
        val folder = linux.soloist.parentFile!!
        try {
            var shown = -1L
            val got = Variant.fetch(app).get(archive) { n, all ->
                val p = if (all > 0) n * 100 / all else n shr 20
                if (p != shown) { shown = p; say(if (all > 0) "받는 중 $p%" else "받는 중 ${p}MB") }
            }
            note("받은 파일 ${got.bytes}바이트, SHA-256 ${got.sha256}")
            say("푸는 중")
            val o = archive.inputStream().use { Unpack.tarGz(it, folder) }
            linux.soloist.setReadOnly()
            note("꺼낸 것: ${o.taken.joinToString(", ")} (soloist ${linux.soloist.length()}바이트), 두고 온 것 ${o.left}개")
        } finally {
            archive.delete()
        }
        say("버전 묻는 중")
        val ours = ConcurrentLinkedQueue<String>()
        val said = ConcurrentLinkedQueue<String>()
        val end = linux.start(linux.soloist, listOf("--version")).finish(30) { l ->
            val p = Lines.plain(l)
            Lines.ours(p)?.let(ours::add) ?: if (said.size < 6 && p.isNotBlank()) said.add(p.take(200)) else {}
        }
        note("--version: $end")
        said.forEach { note("  $it") }
        ours.distinct().forEach { note("  $it") }
        say("찾는 이름 보는 중")
        val names = java.util.TreeSet<String>()
        linux.start(linux.soloist, listOf("--version"), more = mapOf("LD_DEBUG" to "symbols")).finish(60) { l -> Lines.soundName(l)?.let(names::add) }
        note("처음부터 찾는 소리 이름: ${names.joinToString(" ").ifEmpty { "없음 (쓸 때 찾음)" }}")
    }

    // --- 3 ----------------------------------------------------------------------------------------------------------

    /** [key] goes to Soloist's own command through its standard input, once, and is wiped here (docs/SOLOIST_PHONE_PLAN.md 8). */
    fun key(key: ByteArray) = step(Step.KEY) {
        try {
            say("Soloist에 넘기는 중")
            linux.endLeftOver()
            val ours = ConcurrentLinkedQueue<String>()
            val line = key.copyOf(key.size + 1).also { it[key.size] = '\n'.code.toByte() }
            val end = try {
                linux.start(linux.soloist, listOf("setup-api-key", "--data-dir", linux.data.path)).finish(30, line) { l -> Lines.ours(Lines.plain(l))?.let(ours::add) }
            } finally {
                line.fill(0)
            }
            File(app.filesDir, "soloist/key-saved").let { if (end.ok) it.createNewFile() else it.delete() }
            report.set(Step.KEY, listOf("${Report.clock()} ${if (end.ok) "저장됨" else "저장 안 됨, $end"}") + if (end.ok) emptyList() else ours.distinct())
        } finally {
            key.fill(0)
        }
    }

    // --- 4 to 6 (in the service, so that it goes on with the screen off) ---------------------------------------------

    fun deviceStarts() {
        if (device != null || busy != null || !hasSoloist) return
        busy = Step.DEVICE
        doing = "켜는 중"
        changed()
        thread(name = "device") {
            try {
                Device(this).let { if (!it.over) device = it; if (it.over) device = null } // (it may have ended already)
            } catch (e: Exception) {
                report.set(Step.DEVICE, listOf("${Report.clock()} 켜지 못함: ${e.message ?: e.javaClass.simpleName}"))
            }
            busy = null
            changed()
        }
    }
    fun deviceEnded(d: Device) {
        synchronized(names) { names += d.names() }
        if (device === d) device = null
        changed()
    }

    fun eraseAll() {
        if (busy != null || device != null) return
        linux.endLeftOver()
        linux.eraseAll()
        report.clear()
        synchronized(names) { names.clear() }
        changed()
    }

    /** Why Android ended the app, when it did so while the device was on. */
    private val on = File(app.filesDir, "device-on")
    fun markOn(v: Boolean) { if (v) on.createNewFile() else on.delete() }
    private fun lookBack() {
        if (!on.exists()) return
        on.delete()
        val e = app.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 1).firstOrNull()
        val why = when (e?.reason) {
            null -> "이유 모름"
            ApplicationExitInfo.REASON_LOW_MEMORY -> "메모리가 모자라서"
            ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> "앱이 오류로"
            ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED -> "사용자가 닫아서"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "자원을 많이 써서"
            ApplicationExitInfo.REASON_PACKAGE_UPDATED -> "앱이 업데이트돼서"
            ApplicationExitInfo.REASON_SIGNALED -> "밖에서 온 신호 ${e.status}로"
            else -> "이유 번호 ${e.reason}"
        }
        report.set(Step.DEVICE, report.lines(Step.DEVICE) + "켜 둔 채 시험 앱이 끝났음: $why")
        thread { linux.endLeftOver() }
    }
    init { lookBack() }

    companion object {
        @SuppressLint("StaticFieldLeak") // (the application itself)
        @Volatile private var one: Probe? = null
        fun of(c: Context): Probe = one ?: synchronized(this) { one ?: Probe(c.applicationContext).also { one = it } }
    }
}
