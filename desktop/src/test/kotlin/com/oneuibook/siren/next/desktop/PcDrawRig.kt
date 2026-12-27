package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.ffi.FrameListener
import com.oneuibook.siren.next.desktop.ffi.FramePlaces
import com.oneuibook.siren.next.desktop.frame.LocalWindowFrame
import com.oneuibook.siren.next.desktop.frame.WindowFrame
import com.oneuibook.siren.next.desktop.frame.WindowTop
import com.oneuibook.siren.next.desktop.shell.PcShell
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.MenuHost
import com.oneuibook.siren.next.ui.PlayerMotion
import java.awt.EventQueue
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * What the pictures of the review of 12-24 ("PC판 제대로") are drawn with: the real app in a window of the user's size, with
 * real covers and a made-up Spotify account. Only runs when asked: PC_AUDIT=<folder of covers> (png), PC_AUDIT_OUT=<folder>,
 * PC_AUDIT_WIN=<name>, or several with commas.
 */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
abstract class PcDrawRig : PcWindowRig() {
    protected val coverDir = System.getenv("PC_AUDIT")?.let(::File)
    protected val out = File(System.getenv("PC_AUDIT_OUT") ?: "build/outputs/pc-audit")
    protected val covers by lazy { coverDir!!.listFiles { f -> f.name.endsWith(".png") }!!.sortedBy { it.name }.map { it.readBytes() } }
    protected var clock2 = 0L
    protected var dp = 1f
    protected var wDp = 1280
    protected var hDp = 720

    /** The window's own buttons are drawn as on Windows. */
    private val frame = WindowFrame(object : WindowFrame.Os {
        override fun take(window: Long, listener: FrameListener) {}
        override fun places(all: FramePlaces) {}
        override fun dark(window: Long, dark: Boolean) {}
        override fun panes(window: Long) {}
        override fun small(window: Long, small: Boolean) {}
    }).apply { take(7) }

    /** What the user would see of it: [w]×[h] dp at [scale]. */
    protected fun win(w: Int, h: Int, scale: Float, content: (@Composable () -> Unit)? = null) {
        EventQueue.invokeAndWait {
            runCatching { scene.close() }
            dp = scale; wDp = w; hDp = h
            scene = ImageComposeScene((w * scale).toInt(), (h * scale).toInt(), Density(scale), coroutineContext = Dispatchers.Main + Motion) {
                if (content != null) content() else CompositionLocalProvider(LocalWindowFrame provides frame) {
                    PcShell(app, menus = remember { MenuHost().also { menus = it } }) { WindowTop(frame, filled = false, covers = false, leave = {}, mini = app.shell.mini) {} }
                }
            }
        }
    }

    protected fun pic(name: String, seconds: Float = 1.5f) {
        var last: Image? = null
        repeat((seconds * 20).toInt()) {
            EventQueue.invokeAndWait { clock2 += 50_000_000; last?.close(); last = scene.render(clock2) }
            Thread.sleep(10)
        }
        out.mkdirs()
        File(out, "$name.png").writeBytes(last!!.encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    protected fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)

    protected val albums = listOf(
        Triple("Imagine Dragons", "LOOM", listOf("Wake Up", "Nice to Meet You", "Eyes Closed", "Take Me to the Beach", "In Your Corner", "Gods Don't Pray", "Don't Forget Me", "Kid", "Fire in These Hills")),
        Triple("Sou", "だって", listOf("愚者のパレード", "ミスターフィクサー", "ネロ", "常夜灯", "センス・オブ・ワンダー", "ユーレイ")),
        Triple("RADWIMPS", "GUAP", listOf("大団円", "KANASHIBARI", "SHIWAKUCHA", "人間ごっこ", "うたかた歌")),
        Triple("Vaundy", "replica", listOf("Audio 001", "ZERO", "美電球", "カーニバル", "踊り子", "恋風邪にのせて", "常熱", "宮", "NEO JAPAN", "怪獣の花唄", "replica")),
        Triple("Coda", "JoJo's Bizarre Adventure", listOf("BLOODY STREAM", "STAND PROUD", "Great Days")),
        Triple("Fall Out Boy", "M A N I A", listOf("Young and Menace", "Champion", "Stay Frosty Royal Milk Tea", "HOLD ME TIGHT OR DON'T", "The Last of the Real Ones", "Wilson (Expensive Mistakes)", "Church", "Heaven's Gate", "Sunshine Riptide", "Bishops Knife Trick")),
        Triple("花譜", "魔法", listOf("海に化ける", "それを世界と言うんだね", "メルの黄昏", "アンサー", "不可解")),
        Triple("米津玄師", "Plazma", listOf("Plazma", "BOW AND ARROW", "Azalea")),
        Triple("Fall Out Boy", "Save Rock and Roll", listOf("The Phoenix", "My Songs Know What You Did in the Dark (Light Em Up)", "Alone Together", "Where Did the Party Go", "Just One Yesterday", "The Mighty Fall", "Miss Missing You", "Death Valley", "Young Volcanoes", "Rat a Tat", "Save Rock and Roll")),
        Triple("Vaundy", "strobo", listOf("Audio 000", "灯火", "東京フラッシュ", "怪獣の花唄", "life hack", "不可幸力", "soramimi", "napori", "Bye by me", "僕は今日も")),
        Triple("ずっと真夜中でいいのに。", "沈香学", listOf("花一匁", "残機", "馴れ合いサーブ", "綺羅キラー", "不法侵入", "夏枯れ", "ミラーチューン", "あいつら全員同窓会")),
    )

    /** The user's folders, with real covers. */
    protected fun music() {
        val root = File(dir, "real")
        for ((i, a) in albums.withIndex()) {
            val f = File(root, "${a.first}/${a.second}").apply { mkdirs() }
            a.third.forEachIndexed { n, t -> writeTestWav(File(f, "%02d - %s.wav".format(n + 1, t.replace('?', ' '))).path) }
            File(f, "cover.png").writeBytes(covers[i % covers.size])
        }
        ui { app.folders.useFolders(listOf(root.path)) }
        val want = albums.sumOf { it.third.size }
        val until = System.nanoTime() + 30_000_000_000
        while (app.library.songs.size < want || app.folders.scan.value.unread != null) { check(System.nanoTime() < until) { "no songs: ${app.library.songs.size}" }; Thread.sleep(20) }
    }

    override val answers: Map<String, String> by lazy {
        fun pic(id: String) = """[{"url":"https://i.scdn.co/image/$id","width":640,"height":640}]"""
        val lists = listOf("드라이브할 때", "Workout 2026", "보카로 모음", "새벽 감성", "Vaundy 전곡", "비 오는 날", "J-Rock 명곡", "공부할 때 듣는", "여름 노래", "Lo-fi beats", "인생 명곡", "러닝", "애니 OST", "시티팝", "2025 많이 들은 곡", "친구가 추천한 노래")
            .mapIndexed { i, n -> """{"type":"playlist","id":"p${i + 1}","uri":"spotify:playlist:p${i + 1}","name":"$n","description":"","images":${pic("c${i % 11}")},"owner":{"display_name":"맨하탄","id":"me"},"items":{"total":${24 + i * 7}}}""" }
        val all = albums.flatMapIndexed { i, a -> a.third.take(3).mapIndexed { n, t -> Triple(t, a.first, i) to a.second } }
        val tracks = all.mapIndexed { i, (t, album) ->
            """{"type":"track","id":"t${i + 1}","uri":"spotify:track:t${i + 1}","name":"${t.first}","duration_ms":${181000 + i * 3700},"artists":[{"name":"${t.second}","id":"a${t.third}","uri":"spotify:artist:a${t.third}"}],
                "album":{"type":"album","id":"b${t.third}","uri":"spotify:album:b${t.third}","name":"$album","images":${pic("c${t.third}")},"artists":[{"name":"${t.second}"}]}}"""
        }
        val some = tracks.take(24)
        val at = albums.indexOfFirst { it.first == "Vaundy" }
        val found = albums[at].third.take(8).mapIndexed { n, t ->
            """{"type":"track","id":"v$n","uri":"spotify:track:v$n","name":"$t","duration_ms":${191000 + n * 8300},"artists":[{"name":"Vaundy","id":"a$at","uri":"spotify:artist:a$at"}],
                "album":{"type":"album","id":"b$at","uri":"spotify:album:b$at","name":"${albums[at].second}","images":${pic("c$at")},"artists":[{"name":"Vaundy"}]}}"""
        }
        val records = albums.mapIndexed { i, a -> """{"type":"album","album_type":"album","id":"b$i","uri":"spotify:album:b$i","name":"${a.second}","release_date":"20${15 + i}-04-01","images":${pic("c$i")},"artists":[{"name":"${a.first}","id":"a$i"}]}""" }
        val people = albums.mapIndexed { i, a -> """{"type":"artist","id":"a$i","uri":"spotify:artist:a$i","name":"${a.first}","images":${pic("c$i")}}""" }.let { l -> listOf(l[at]) + (l - l[at]) }.distinctBy { it.substringAfter("name") }
        val answer = """{"tracks":{"items":[${found.joinToString()}]},"albums":{"items":[${records.joinToString()}]},"artists":{"items":[${people.joinToString()}]},"playlists":{"items":[${lists.take(8).joinToString()}]}}"""
        // (what is not answered here is refused, and a refused address is not asked again: the new albums' is the search's own)
        mapOf("/search?type=album&limit=10&q=tag%3Anew" to """{"albums":{"items":[${records.joinToString()}]}}""") + listOf("va", "vaundy").associate { com.oneuibook.siren.next.browse.SearchState.PATH + it to answer } + mapOf("/me" to """{"id":"me","display_name":"맨하탄","product":"premium","images":${pic("c4")}}""",
            "/me/player/devices" to """{"devices":[{"id":"phone1","name":"폴드 울트라","type":"Smartphone","is_active":false,"is_restricted":false},{"id":"tv","name":"거실 TV","type":"TV","is_active":false,"is_restricted":false}]}""",
            "/me/playlists?limit=50" to """{"items":[${lists.joinToString()}],"next":null}""",
            "/me/player/recently-played?limit=50" to """{"items":[${some.joinToString { """{"track":$it}""" }}]}""",
            "/me/tracks?limit=50" to """{"items":[${tracks.joinToString { """{"added_at":"2026-12-01T10:00:00Z","track":$it}""" }}],"total":${tracks.size}}""",
            "/me/top/tracks?limit=50&time_range=short_term" to """{"items":[${some.shuffled(java.util.Random(3)).joinToString()}]}""",
            "/me/top/tracks?limit=50&time_range=medium_term" to """{"items":[${some.shuffled(java.util.Random(5)).joinToString()}]}""",
            "/playlists/p1" to lists[0].replace(Regex("\"items\":\\{\"total\":\\d+}"), "\"items\":{\"total\":${tracks.size},\"items\":[${tracks.mapIndexed { i, it -> """{"added_at":"${java.time.Instant.now().minusSeconds(86400L * i * i / 2)}","item":$it,"track":$it}""" }.joinToString()}]}")) + albums.flatMapIndexed { i, a ->
            // (an album's songs come without its picture)
            val songs = a.third.mapIndexed { n, t -> """{"type":"track","id":"b${i}s$n","uri":"spotify:track:b${i}s$n","name":"$t","track_number":${n + 1},"duration_ms":${181000 + n * 9700},"artists":[{"name":"${a.first}${if (n % 4 == 2) ", 幾田りら" else ""}","id":"a$i","uri":"spotify:artist:a$i"}]}""" }
            listOf("/albums/b$i" to """{"type":"album","id":"b$i","uri":"spotify:album:b$i","name":"${a.second}","release_date":"2023-11-15","genres":["J-Pop"],"images":${pic("c$i")},"artists":[{"name":"${a.first}","id":"a$i"}],"tracks":{"items":[${songs.joinToString()}],"next":null}}""")
        }
    }

    protected fun spotify() = ui {
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
        Images.fetch = { u -> covers[Regex("c(\\d+)$").find(u)?.groupValues?.get(1)?.toIntOrNull()?.rem(covers.size) ?: u.hashCode().mod(covers.size)] }
        app.auth.switchClient("client123")
        SecureVault.put(app.prefs, "refresh_token", "RT")
        app.browse.pickSource(Source.SPOTIFY)
        app.browse.refresh++
        app.browse.loadProfile()
    }

    protected fun sing() = ui {
        val lines = listOf("痛みを知るたび 君の名前を思い出す" to "아픔을 알 때마다 네 이름을 떠올려", "僕らは何度も夜を越えて" to "우리는 몇 번이고 밤을 넘어서", "まだ見ぬ朝へ 手を伸ばした" to "아직 보지 못한 아침으로 손을 뻗었어", "ねえ 聞こえるかい" to "저기, 들리니",
            "遠くで鳴ってる あの日の歌が" to "멀리서 울리는 그날의 노래가", "変わらないものなんて ないと知っても" to "변하지 않는 건 없다는 걸 알아도", "それでも僕は ここにいるよ" to "그래도 나는 여기 있어", "忘れないで" to "잊지 말아 줘", "この声が届くまで" to "이 목소리가 닿을 때까지", "歌い続けるから" to "계속 노래할 테니까")
        app.lyrics = LyricsStore(File(dir, "lyrics"), Executors.newSingleThreadExecutor(), { _, _ ->
            Lyrics(lines.mapIndexed { i, t -> Line(i * 1500L, i * 1500L + 1400, t.first, trans = t.second) }, true, "test")
        })
    }

    protected fun play(album: String = "replica", at: Int = 3) {
        val l = app.library.songs.filter { it.album == album }.sortedBy { it.trackNo }
        ui { app.play.playLocal(l, at, l[0].albumKey, album) }
    }

    protected fun ready() {
        assumeTrue(coverDir != null)
        music()
        sing()
        spotify()
    }

    protected fun only(name: String) = assumeTrue(System.getenv("PC_AUDIT_WIN").let { it == null || name in it.split(',') })
}
