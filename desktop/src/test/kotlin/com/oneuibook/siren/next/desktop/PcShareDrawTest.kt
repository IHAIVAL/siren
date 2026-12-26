package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.desktop.share.FilmEngine
import com.oneuibook.siren.next.desktop.share.FilmStrip
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import java.io.File
import org.junit.Test

/** The share window with real covers ([PcDrawRig]): the pictures shown to the user before the build (docs/PC_FEATURES_PLAN.md 5.7). */
class PcShareDrawTest : PcDrawRig() {
    private object None : FilmEngine { override fun start(to: File, w: Int, h: Int, fps: Int, bits: Int, whole: Int, sound: com.oneuibook.siren.next.share.FilmSound?): FilmStrip = error("no films here") }
    private val sung = listOf("痛みを知るたび 君の名前を思い出す" to "아픔을 알 때마다 네 이름을 떠올려", "僕らは何度も夜を越えて" to "우리는 몇 번이고 밤을 넘어서", "まだ見ぬ朝へ 手を伸ばした" to "아직 보지 못한 아침으로 손을 뻗었어", "ねえ 聞こえるかい" to "저기, 들리니",
        "遠くで鳴ってる あの日の歌が" to "멀리서 울리는 그날의 노래가", "変わらないものなんて ないと知っても" to "변하지 않는 건 없다는 걸 알아도", "それでも僕は ここにいるよ" to "그래도 나는 여기 있어", "忘れないで" to "잊지 말아 줘", "この声が届くまで" to "이 목소리가 닿을 때까지", "歌い続けるから" to "계속 노래할 테니까")

    private fun walk(tag: String, w: Int, h: Int, scale: Float, dark: Boolean = false) {
        ready()
        win(w, h, scale)
        play()
        ui { app.films = None; app.browse.app.setTheme(if (dark) "dark" else "light") }
        pic("_", 2f)
        val t = app.store.value.track!!
        val art = t.artUrl
        ui { app.sharing = ShareJob.lyrics(t, Lyrics(sung.mapIndexed { i, l -> Line(i * 3000L, i * 3000L + 2800, l.first, trans = l.second) }, true, "test"), 1) }
        pic("${tag}_lyrics", 4f)
        press(words = app.getString(R.string.share_kind_video))
        pic("${tag}_lyrics_film", 3f)
        press(words = app.getString(R.string.share_kind_picture))
        press(words = app.getString(R.string.share_story))
        pic("${tag}_story", 3f)
        ui { app.sharing = null }
        pic("_", 0.6f)
        ui { app.sharing = ShareJob(t.title, t.artist, art, t, link = "https://open.spotify.com/track/x", song = t) }
        pic("${tag}_song", 4f)
    }

    @Test fun ally() { only("ally"); walk("ally", 1280, 672, 1.5f) }
    @Test fun allyDark() { only("allydark"); walk("allydark", 1280, 672, 1.5f, dark = true) }
    @Test fun wide() { only("wide"); walk("wide", 1600, 900, 1.2f) }
}
