package io.github.ihaival.siren.soloistprobe

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Bundle
import android.os.Process
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import java.io.File
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Goes through the app as the user will, on CI's emulator, with our stand-in in Soloist's place: `-e part whole` all six
 * steps, `-e part leave` turns the device on and lets the app die, `-e part back` looks how it finds itself afterwards.
 */
class Walk : Instrumentation() {
    private lateinit var part: String
    private lateinit var screen: Activity
    private val probe by lazy { Probe.of(targetContext) }
    private val out get() = targetContext.getExternalFilesDir(null)!!
    private var bad = 0

    override fun onCreate(a: Bundle) {
        part = a.getString("part") ?: "whole"
        start()
    }

    override fun onStart() {
        try {
            screen = startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            when (part) { "whole" -> whole(); "leave" -> leave(); "back" -> back() }
        } catch (e: Throwable) {
            check("no surprise", false, e.stackTraceToString())
        }
        say(probe.reportText())
        say("walk $part failed: $bad")
        finish(if (bad == 0) Activity.RESULT_OK else 1, Bundle())
    }

    /** The one on the screen, also after Android has made it anew. */
    override fun callActivityOnResume(a: Activity) {
        super.callActivityOnResume(a)
        screen = a
    }

    private fun say(s: String) = sendStatus(0, Bundle().apply { putString(REPORT_KEY_STREAMRESULT, s + "\n") })
    private fun check(name: String, ok: Boolean, more: String = "") {
        if (!ok) bad++
        say("${if (ok) "pass" else "FAIL"}  $name  $more")
    }
    private fun wait(what: String, seconds: Int, f: () -> Boolean): Boolean {
        repeat(seconds * 10) { if (f()) return true; Thread.sleep(100) }
        check(what, false, "after $seconds s; busy ${probe.busy} ${probe.doing}, device ${probe.device?.stage}")
        return false
    }
    private fun press(tag: String) {
        wait("$tag can be pressed", 10) { var v = false; runOnMainSync { v = screen.window.decorView.findViewWithTag<View>(tag).isEnabled }; v }
        runOnMainSync {
            val v = screen.window.decorView.findViewWithTag<View>(tag)
            v.performClick()
            // (its step to the top of the picture)
            val list = screen.window.decorView.findViewWithTag<View>("scroll")
            fun y(of: View) = IntArray(2).also(of::getLocationInWindow)[1]
            list.scrollBy(0, y(v) - y(list) - list.height / 4)
        }
    }
    private fun picture(name: String) = quietly {
        Thread.sleep(600)
        uiAutomation.takeScreenshot()?.let { b -> File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    }
    private fun shell(c: String) = uiAutomation.executeShellCommand(c).use { java.io.FileInputStream(it.fileDescriptor).readBytes().decodeToString() }
    private fun node(root: AccessibilityNodeInfo?, f: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? =
        root?.let { r -> if (f(r)) r else (0 until r.childCount).firstNotNullOfOrNull { node(r.getChild(it), f) } }

    private fun whole() {
        uiAutomation.serviceInfo = uiAutomation.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
        runOnMainSync { probe.eraseAll() }
        picture("1-start")

        press("확인하기")
        wait("step 1 ends", 90) { probe.busy == null }
        val one = probe.report.lines(Step.SANDBOX)
        check("step 1: from a file", one.any { it == "① 파일에서: 모두 됨" })
        check("step 1: from memory", one.any { it == "② 메모리에서: 모두 됨" })
        check("step 1: the tone, whole and unchanged", one.count { "44100Hz 2채널 32비트 부동소수점" in it } == 2 && one.count { "받은 소리: 1.0초, 끊김 0번" in it } == 2
            && one.count { "24비트 격자 100.000%" in it } == 2)

        press("받기")
        wait("step 2 ends", 60) { probe.busy == null }
        val two = probe.report.lines(Step.FETCH)
        check("step 2: fetched and started", probe.hasSoloist && two.any { it == "--version: 종료 코드 0" } && two.any { "0.0.0-fake" in it })

        press("키 넣기")
        Thread.sleep(1500)
        val field = node(uiAutomation.rootInActiveWindow) { it.isEditable }
        field?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, " $KEY\n") })
        check("step 3: the field hides what is typed", field?.isPassword == true)
        node(uiAutomation.rootInActiveWindow) { it.text?.toString() == "넘기기" && it.isClickable }?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        wait("step 3 ends", 20) { probe.busy == null && probe.report.lines(Step.KEY).isNotEmpty() }
        check("step 3: saved", probe.hasKey && File(probe.linux.data, "fake-key-length").readText() == "${KEY.length}")

        on()
        val port = File(probe.linux.data, "ws.port").readText()
        val seen = CompletableFuture<NsdServiceInfo>()
        look(seen)
        val found = runCatching { seen.get(20, TimeUnit.SECONDS) }.getOrNull()
        check("step 4: other devices see it", found != null && found.attributes["VERSION"]?.decodeToString() == "1.0" && found.attributes["Stack"]?.decodeToString() == "SP",
            found?.attributes?.mapValues { it.value?.decodeToString() }.toString())
        picture("2-on")
        if (found != null) Socket(@Suppress("DEPRECATION") found.host, found.port).use { s ->
            s.getOutputStream().write("GET ${found.attributes["CPath"]!!.decodeToString()}?action=getInfo HTTP/1.1\r\nHost: x\r\n\r\n".toByteArray())
            check("step 4: and can reach it", s.getInputStream().bufferedReader().readLine() == "HTTP/1.1 200 OK")
        }
        wait("step 5 plays", 15) { probe.device?.stage == "재생 중" && probe.device!!.playing.quality == "lossless 24비트" }
        press("재기 시작")
        picture("3-playing")
        shell("input keyevent KEYCODE_SLEEP")
        Thread.sleep(24_000)
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        check("still on after the dark", probe.device?.stage == "재생 중", "${probe.device?.stage}")
        press("재기 끝")
        shell("dumpsys activity services ${targetContext.packageName}").lines().filter { "isForeground" in it }.forEach { say(it.trim()) }
        press("끄기")
        wait("step 4 ends", 15) { probe.device == null }
        picture("4-after")
        val five = probe.report.lines(Step.PLAY)
        check("step 5: lossless, unchanged, no gaps", five.any { it.startsWith("lossless 24비트: 24비트 격자 100.000%") } && five.any { "끊김 0번, 출력 쪽" in it }, five.toString())
        check("step 5: songs to their end", Regex("끝까지 나오고 넘어간 곡 ([2-9])개").containsMatchIn(five.toString()))
        check("step 6: measured in the dark", Regex("화면 꺼짐 0\\.[3-9]분").containsMatchIn(probe.report.lines(Step.MEASURE).toString()))
        val four = probe.report.lines(Step.DEVICE)
        check("step 4: ended by itself when asked", four.any { it.endsWith("끔, 종료 코드 0") } && four.any { "helper" !in it && "남은 날 84일" in it })

        val text = probe.reportText()
        for (never in listOf("Secret", "secret-user", "0123456789ab", "192.168", "10.0.2", "spotify:track", "fakefake", "/fake/zc", KEY, port))
            check("not in the report: ${if (never == port) "the port" else never}", never !in text)
        val kept = (targetContext.filesDir.walk() + targetContext.cacheDir.walk()).filter { it.isFile && it != probe.linux.soloist && !Files.isSymbolicLink(it.toPath()) }.toList()
        check("no sound on the disk", kept.sumOf { it.length() } < 1_500_000, kept.joinToString { "${it.name} ${it.length()}" })
    }

    private fun on() {
        for (p in listOf("android.permission.POST_NOTIFICATIONS", "android.permission.ACCESS_LOCAL_NETWORK"))
            if (runCatching { targetContext.packageManager.getPermissionInfo(p, 0) }.isSuccess) uiAutomation.grantRuntimePermission(targetContext.packageName, p)
        press("켜기")
        wait("step 4: on", 30) { probe.device?.stage?.startsWith("켜짐") == true && File(probe.linux.data, "ws.port").exists() }
    }

    private fun look(seen: CompletableFuture<NsdServiceInfo>) {
        val nsd = targetContext.getSystemService(NsdManager::class.java)
        nsd.discoverServices("_spotify-connect._tcp", NsdManager.PROTOCOL_DNS_SD, object : NsdManager.DiscoveryListener {
            override fun onServiceFound(i: NsdServiceInfo) {
                if (i.serviceName.startsWith(Device.NAME)) @Suppress("DEPRECATION") nsd.resolveService(i, object : NsdManager.ResolveListener {
                    override fun onServiceResolved(r: NsdServiceInfo) { seen.complete(r) }
                    override fun onResolveFailed(r: NsdServiceInfo, e: Int) { seen.completeExceptionally(Exception("resolve $e")) }
                })
            }
            override fun onServiceLost(i: NsdServiceInfo) {}
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) { seen.completeExceptionally(Exception("discovery $e")) }
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
        })
    }

    private fun leave() {
        on()
        say("walk leave failed: $bad") // (nothing is said after this)
        Thread.sleep(500)
        Process.killProcess(Process.myPid())
    }

    private fun back() {
        check("the report is still there", probe.report.lines(Step.SANDBOX).isNotEmpty())
        check("and says how it ended", probe.report.lines(Step.DEVICE).any { it.startsWith("켜 둔 채 시험 앱이 끝났음") }, probe.report.lines(Step.DEVICE).lastOrNull().orEmpty())
        on()
        check("on again", probe.device != null)
        press("끄기")
        wait("off", 15) { probe.device == null }
    }

    private companion object { const val KEY = "test-key-0000-not-a-real-one" }
}
