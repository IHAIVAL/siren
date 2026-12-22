package com.oneuibook.siren.next.ci

import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.net.NetCache
import com.oneuibook.siren.next.net.NetError
import com.oneuibook.siren.next.net.NetServer
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The music servers checked in the real, shrunk APK on an emulator (.github/workflows/net-lab.yml): the machine the
 * emulator runs on has .github/net-lab's servers (10.0.2.2 from here). Each is added as the user would, scanned, its tags
 * read by the platform's reader, played, jumped in; then one goes away in the middle of a song. Only with
 * [Ci.on]; every line goes to the log as `netlab PASS|FAIL|INFO …`, the last is `netlab done`.
 */
object CiNet {
    private const val TAG = "SirenCI"
    private const val HOST = "10.0.2.2"
    private const val PW = "siren-pass"
    private var failed = 0

    private fun say(what: String) = Log.i(TAG, "netlab $what")
    private fun check(ok: Boolean, what: String) { if (!ok) failed++; say((if (ok) "PASS " else "FAIL ") + what) }

    private fun waitFor(ms: Long, f: () -> Boolean): Long {
        val t = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - t < ms) { if (f()) return SystemClock.elapsedRealtime() - t; Thread.sleep(20) }
        return -1
    }

    /** [pin]: the lab certificate's fingerprint; [only]: the servers to check (names starting with one of these, a comma between; empty: all). */
    fun start(app: SirenApp, pin: String, only: String) {
        if (!Ci.on) return
        thread(name = "netlab") {
            try { run(app, pin, only) } catch (e: Throwable) { failed++; say("FAIL stopped: " + Log.getStackTraceString(e).replace('\n', '|')) }
            say("done failed=$failed")
        }
    }

    private val FOLDERS = listOf("아이유", "ヨルシカ", "옛날 노래", "Long")

    private fun run(app: SirenApp, pin: String, only: String) {
        fun server(id: String, kind: String, port: Int, share: String = "", plain: Boolean = false, folders: List<String> = FOLDERS, host: String = HOST) =
            NetServer(id, kind, "lab", host, port, share, folders, "siren", plain = plain, pin = if (kind == NetServer.SMB || plain) "" else pin)
        val all = listOf(
            "samba" to server("00000001", NetServer.SMB, 4445, "music"),
            "samba-sealed" to server("00000002", NetServer.SMB, 4445, "sealed"),
            "apache" to server("00000003", NetServer.DAV, 8443, "dav"),
            "apache-digest" to server("00000004", NetServer.DAV, 8443, "digest"),
            "nginx" to server("00000005", NetServer.DAV, 8444),
            "wsgidav" to server("00000006", NetServer.DAV, 8445),
            "vsftpd-tls" to server("00000007", NetServer.FTP, 2122),
            "vsftpd-implicit" to server("00000008", NetServer.FTP, 990),
            "proftpd-tls" to server("00000009", NetServer.FTP, 2123),
            "pureftpd-tls" to server("0000000a", NetServer.FTP, 2124),
            "vsftpd-plain" to server("0000000b", NetServer.FTP, 2121, plain = true),
            "old-cp949" to server("0000000c", NetServer.FTP, 2125, plain = true, folders = FOLDERS - "ヨルシカ"),
        )
        app.getSharedPreferences("siren", 0).edit().putInt(NetCache.PREF, 0).commit()
        app.library.load {}
        fun asked(name: String) = only.isEmpty() || only.split(',').any { name.startsWith(it) }
        for ((name, s) in all.filter { asked(it.first) }) runCatching { one(app, name, s) }.onFailure { check(false, "$name: " + Log.getStackTraceString(it).replace('\n', '|')) }
        if (only.isEmpty()) for ((name, s) in listOf(all[0], all[2], all[6])) big(app, name, s.copy(id = "0000001" + s.id.last(), folders = listOf("Flat")))
        if (asked("samba")) lost(app, "samba", server("00000021", NetServer.SMB, 4445, "music", host = "127.0.0.1"), 4445)
        if (asked("apache")) lost(app, "apache", server("00000022", NetServer.DAV, 8443, "dav", host = "127.0.0.1"), 8443)
    }

    private fun add(app: SirenApp, s: NetServer): Long {
        val t = SystemClock.elapsedRealtime()
        app.net.save(s, PW)
        waitFor(300_000) { app.net.status.value[s.id]?.let { !it.scanning } == true }
        return SystemClock.elapsedRealtime() - t
    }

    private fun songs(app: SirenApp, s: NetServer) = app.library.songs.filter { it.net?.startsWith(s.id + ".") == true }

    private fun one(app: SirenApp, name: String, s: NetServer) {
        val wrong = app.net.failure(s, "wrong")?.kind
        check(wrong == NetError.SIGN_IN, "$name wrong password: $wrong")
        if (s.pin.isNotEmpty()) app.net.failure(s.copy(pin = ""), PW).let { check(it?.kind == NetError.CERT && it.cert == s.pin, "$name unknown certificate: ${it?.kind}") }
        val took = add(app, s)
        val st = app.net.status.value[s.id]
        // (the library takes a scan's last songs on its own thread, a moment after the scan says it ended)
        waitFor(5_000) { songs(app, s).let { x -> x.isNotEmpty() && x.all { it.durationMs > 0 } } }
        val l = songs(app, s)
        val want = listOf("가을 아침" to 40, "비밀의 화원" to 30, "만남" to 15, "Long" to 420) +
            if ("ヨルシカ" in s.folders) listOf("藍二乗" to 30, "八月、某、月明かり" to 20, "詩書きとコーヒー" to 20) else emptyList()
        val bad = want.filter { (t, sec) -> l.none { it.title == t && Math.abs(it.durationMs - sec * 1000) < 1500 } }
        if (st?.error != null) runCatching { com.oneuibook.siren.next.net.NetMusic.openFs(s, PW).let { fs -> try { fs.list("아이유") } finally { fs.close() } } }
            .onFailure { say("INFO $name listing: " + Log.getStackTraceString(it).replace('\n', '|').take(3000)) }
        check(st?.error == null && l.size == want.size && bad.isEmpty(), "$name scan with tags: ${l.size} songs in $took ms, error ${st?.error}" +
            if (bad.isEmpty()) "" else ", not right: $bad of " + l.map { it.title + "/" + it.artist + "/" + it.durationMs })
        check(l.any { it.artist == "노사연" }, "$name old Korean tag: " + l.firstOrNull { it.title == "만남" }?.artist)
        fun net(title: String) = l.firstOrNull { it.title == title }?.net
        for (t in listOf("비밀의 화원" to "바람을 타고", "가을 아침" to "이른 아침", "藍二乗" to "変わらない風景")) net(t.first)?.let { n ->
            check(app.net.words(n)?.contains(t.second) == true, "$name words of ${t.first}")
        }
        l.firstOrNull { it.title == "비밀의 화원" }?.let { x ->
            val f = com.oneuibook.siren.next.net.NetArt.file(app.filesDir, x.albumKey)
            check(f != null && (f.exists() || app.net.makeArt(f)) && f.length() > 5_000, "$name cover: ${f?.length()} bytes")
        }
        for (t in want.map { it.first }) net(t)?.let { sound(app, "$name $t", it, jumps = t == "Long") }
        net("비밀의 화원")?.let { n ->
            app.net.keepSongs(listOf(n), true)
            val ms = waitFor(30_000) { app.net.keep.has(n) }
            check(ms >= 0, "$name kept on the phone in $ms ms")
        }
        app.net.selfTest().forEach { say("INFO $name self-test: ${it.summary} | " + it.detail.replace('\n', '|')) }
        app.net.remove(s.id)
        check(waitFor(5_000) { songs(app, s).isEmpty() } >= 0, "$name removed")
    }

    /** The song [net] in Android's own player, as the app opens it: ready, moving, and [jumps] in it. */
    private fun sound(app: SirenApp, what: String, net: String, jumps: Boolean) {
        val src = app.net.dataSource(net) ?: return check(false, "$what: no reader")
        val mp = MediaPlayer()
        val ready = CountDownLatch(1); val err = java.util.concurrent.atomic.AtomicReference<String>()
        var seeked = CountDownLatch(1)
        val t = SystemClock.elapsedRealtime()
        Handler(Looper.getMainLooper()).post {
            mp.setOnErrorListener { _, a, b -> err.set("$a/$b"); ready.countDown(); seeked.countDown(); true }
            mp.setOnPreparedListener { ready.countDown() }
            mp.setOnSeekCompleteListener { seeked.countDown() }
            runCatching { mp.setDataSource(src); mp.prepareAsync() }.onFailure { err.set(it.toString()); ready.countDown() }
        }
        try {
            ready.await(20, TimeUnit.SECONDS)
            val open = SystemClock.elapsedRealtime() - t
            if (ready.count > 0 || err.get() != null) return check(false, "$what: not ready, ${err.get()}")
            mp.start()
            val moved = waitFor(10_000) { mp.currentPosition > 700 }
            var line = "ready $open ms, plays"
            if (jumps) {
                val times = listOf(0.7, 0.2, 0.9, 0.5).map { k ->
                    seeked = CountDownLatch(1)
                    val to = (mp.duration * k).toInt()
                    val t1 = SystemClock.elapsedRealtime()
                    mp.seekTo(to)
                    val came = seeked.await(15, TimeUnit.SECONDS) && waitFor(10_000) { mp.currentPosition in to + 100..to + 8_000 } >= 0
                    if (came && err.get() == null) SystemClock.elapsedRealtime() - t1 else -1L
                }
                line += ", sound again after a jump in $times ms"
                if (times.any { it < 0 }) return check(false, "$what: $line ${err.get()}")
            }
            check(moved >= 0 && err.get() == null, "$what: $line")
        } finally { mp.release(); runCatching { src.close() } }
    }

    private fun big(app: SirenApp, name: String, s: NetServer) {
        val t = SystemClock.elapsedRealtime()
        app.net.save(s, PW)
        val listed = waitFor(120_000) { (app.net.status.value[s.id]?.found ?: 0) >= 2_500 }
        val shown = waitFor(20_000) { songs(app, s).size >= 2_500 }
        val before = app.net.status.value[s.id]?.tagged ?: 0
        Thread.sleep(20_000)
        val after = app.net.status.value[s.id]?.tagged ?: 0
        check(listed >= 0 && shown >= 0 && after > before, "$name 2,500 songs listed in $listed ms, shown ${SystemClock.elapsedRealtime() - t - 20_000} ms after adding; tags of ${(after - before) / 20} songs a second")
        app.net.remove(s.id)
        waitFor(10_000) { songs(app, s).isEmpty() }
    }

    /** The app's own player while the server goes away and comes back. */
    private fun lost(app: SirenApp, name: String, at: NetServer, port: Int) {
        val relay = Relay(port)
        val s = at.copy(port = relay.port)
        add(app, s)
        val l = songs(app, s)
        val long = l.first { it.title == "Long" }; val kept = l.first { it.title == "비밀의 화원" }
        app.net.keepSongs(listOf(kept.net!!), true)
        waitFor(30_000) { app.net.keep.has(kept.net!!) }
        val main = Handler(Looper.getMainLooper())
        fun <T> ui(f: () -> T): T { val c = CountDownLatch(1); var r: T? = null; main.post { r = f(); c.countDown() }; c.await(10, TimeUnit.SECONDS); @Suppress("UNCHECKED_CAST") return r as T }
        fun title() = app.store.value.track?.title
        fun pos() = app.store.value.playback.positionAt(SystemClock.elapsedRealtime())
        ui { app.play.playLocal(listOf(long, kept), 0, null, "lab") }
        check(waitFor(20_000) { title() == "Long" && app.store.value.playback.playing && pos() > 2_000 } >= 0, "$name app plays Long")
        ui { app.play.seek(200_000) }
        check(waitFor(10_000) { pos() > 201_000 } >= 0 && title() == "Long", "$name app jumped to 3:20")
        relay.cut()
        // (what was read ahead plays on; a jump away from it needs the server)
        Thread.sleep(3_000)
        ui { app.play.seek(20_000) }
        // (user 12-12: a stream that breaks is held at its place, never skipped; ▶ asks once more, and a server that is
        // still gone hands over to the next song that can play)
        val held = waitFor(60_000) { !app.store.value.playback.playing }
        check(held >= 0 && title() == "Long" && pos() in 15_000..30_000, "$name server gone in the middle of a song: held after $held ms at ${pos()} ms of ${title()}")
        ui { app.play.toggle() }
        Thread.sleep(8_000)
        check(title() == "Long" && !app.store.value.playback.playing, "$name ▶ while it is gone: held again at ${pos()} ms of ${title()}")
        ui { app.play.next() }
        val next = waitFor(30_000) { title() == "비밀의 화원" && app.store.value.playback.playing }
        check(next >= 0, "$name the next song, kept on the phone, plays after $next ms")
        check(s.id in app.net.reach.down.value && !app.net.playable(long.net!!) && app.net.playable(kept.net!!), "$name its songs are dimmed, the kept one is not")
        val n = songs(app, s).size
        app.net.scan(s.id)
        waitFor(60_000) { app.net.status.value[s.id]?.scanning == false }
        check(songs(app, s).size == n && app.net.status.value[s.id]?.error != null, "$name a scan while it is gone keeps the $n songs: ${app.net.status.value[s.id]?.error}")
        relay.mend()
        app.net.check(again = true)
        check(waitFor(20_000) { app.net.playable(long.net!!) } >= 0, "$name back: its songs are bright again")
        // the play cache on: once a song is here whole, the server is not missed
        app.getSharedPreferences("siren", 0).edit().putInt(NetCache.PREF, 1024).commit()
        ui { app.play.playLocal(listOf(long, kept), 0, null, "lab") }
        val copied = waitFor(120_000) { app.net.cache.used() > 20_000_000 && app.net.dataSource(long.net!!)?.let { d -> (d !is com.oneuibook.siren.next.net.NetDataSource).also { d.close() } } == true }
        check(copied >= 0, "$name Long copied to the play cache in $copied ms while it plays")
        relay.cut()
        ui { app.play.seek(400_000) }
        check(waitFor(15_000) { pos() > 402_000 } >= 0 && title() == "Long", "$name server gone: the copied song plays on at ${pos()} ms")
        ui { if (app.store.value.playback.playing) app.play.toggle() }
        app.getSharedPreferences("siren", 0).edit().putInt(NetCache.PREF, 0).commit()
        relay.close()
        app.net.remove(s.id)
    }

    /** A door to the lab's port that can be shut: the server as it is when the Wi-Fi drops. */
    private class Relay(private val to: Int) {
        private val open = CopyOnWriteArrayList<Socket>()
        private var door = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val port = door.localPort
        init { serve(door) }
        private fun serve(d: ServerSocket) = thread(isDaemon = true) {
            while (true) {
                val a = runCatching { d.accept() }.getOrNull() ?: break
                val b = runCatching { Socket(HOST, to) }.getOrNull() ?: run { a.close(); null } ?: continue
                open += a; open += b
                pump(a, b); pump(b, a)
            }
        }
        private fun pump(a: Socket, b: Socket) = thread(isDaemon = true) {
            runCatching { a.getInputStream().copyTo(b.getOutputStream(), 64 * 1024) }
            runCatching { a.close() }; runCatching { b.close() }
        }
        fun cut() { door.close(); open.forEach { runCatching { it.close() } }; open.clear() }
        fun mend() { door = ServerSocket(); door.reuseAddress = true; door.bind(java.net.InetSocketAddress(InetAddress.getByName("127.0.0.1"), port)); serve(door) }
        fun close() = cut()
    }
}
