package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.look.Stage
import com.oneuibook.siren.next.lyrics.LyricsCardLab
import com.oneuibook.siren.next.lyrics.LyricsCardLab.Look
import com.oneuibook.siren.next.lyrics.LyricsCardLab.Row
import com.oneuibook.siren.next.lyrics.LyricsCardLab.Size
import com.oneuibook.siren.next.ui.Frames
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * MOCK ONLY (가사 공유 시안, 12-23): the candidate cards ([LyricsCardLab]) and the choosing screen ([LyricsShareLab]) as
 * pictures, in build/outputs/lyrics-share. The covers come from LYRICS_SHARE_COVERS (a folder of name.png). The lyric
 * lines are written for these pictures; they are not the songs' own words.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LyricsShareMockTest {
    @Before fun pace() { Frames.pace(); Frames.fresh() }

    class Song(val key: String, val title: String, val artist: String, val rows: List<Row>)

    private val out = File("build/outputs/lyrics-share").apply { mkdirs() }
    private fun cover(name: String): Bitmap = BitmapFactory.decodeFile(File(System.getenv("LYRICS_SHARE_COVERS") ?: "covers", "$name.png").path)
    private fun save(b: Bitmap, name: String) = File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-xxhdpi")
    @Test fun cards() {
        Stage.inline = true
        for (s in SONGS) {
            val art = cover(s.key)
            val sheet = MirrorCanvas.build(art)
            // (two lines, as most cards will be; four with their translations; the most a card takes)
            val picks = listOf("2" to s.rows.subList(2, 4), "4" to s.rows.subList(2, 6), "5" to s.rows.subList(4, 9))
            for ((n, rows) in picks) for (look in Look.entries) for (size in Size.entries) {
                if (look == Look.FLAT && size == Size.STORY) continue
                save(LyricsCardLab.render(look, size, s.title, s.artist, art, sheet, rows), "card_${s.key}_${look.name.lowercase()}_${size.name.lowercase()}_$n")
                // (and without the translations, where the song has them)
                if (n == "2" && rows.any { it.trans != null } && look != Look.FLAT)
                    save(LyricsCardLab.render(look, size, s.title, s.artist, art, sheet, rows.map { Row(it.text) }), "card_${s.key}_${look.name.lowercase()}_${size.name.lowercase()}_2plain")
            }
        }
    }

    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-xxhdpi")
    @Test fun phone() = screens("phone", 411f, 891f)

    /** 폴드 울트라, unfolded: the whole inner screen. */
    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-night-xxhdpi")
    @Test fun fold() = screens("fold", 707f, 823f)

    private fun screens(device: String, w: Float, h: Float) {
        Stage.inline = true
        val want = System.getenv("LYRICS_SHARE_SHOTS")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
        // (the look every screen's card is drawn in; the pictures' names say which)
        val look = System.getenv("LYRICS_SHARE_LOOK")?.let { n -> Look.entries.first { it.name.equals(n, true) } } ?: Look.PAGE
        for (st in SHOTS.filter { want == null || it.name in want }) {
            val s = SONGS.first { it.key == st.song }
            val art = cover(s.key)
            val sheet = MirrorCanvas.build(art)
            val state = LyricsShareLab.State(s.title, s.artist, art, sheet, s.rows, st.picked.toSet(), st.trans, st.size, look, st.top, st.looks)
            val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            act.setContent {
                CompositionLocalProvider(LocalLook provides Look(dark = true)) {
                    Box(Modifier.fillMaxSize()) { Box(Modifier.size(w.dp, h.dp)) { LyricsShareLab.Screen(state) } }
                }
            }
            repeat(3) { Frames.run(400); Frames.work(10) }
            val d = act.resources.displayMetrics.density
            val b = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
            act.window.decorView.draw(Canvas(b))
            save(b, "screen_${device}_${look.name.lowercase()}_${st.name}")
            act.finish()
        }
    }

    class Shot(val name: String, val song: String, val picked: List<Int>, val trans: Boolean = true, val size: Size = Size.CARD,
               val top: Int = 0, val looks: Boolean = false)

    companion object {
        val SONGS = listOf(
            Song("hanghae", "어떻게 이별까지 사랑하겠어, 널 사랑하는 거지", "AKMU", listOf(
                Row("밤이 길어질수록 네 이름이 선명해져"),
                Row("파도 소리에 묻어 둔 말들이"),
                Row("하나씩 돌아와 창을 두드리네"),
                Row("우리는 어디쯤에서 길을 잃었을까"),
                Row("돌아보면 늘 같은 자리였는데"),
                Row("손을 놓던 그 순간에도"),
                Row("나는 너를 미워할 수 없었어"),
                Row("먼 바다 끝에 닿으면 알게 될까"),
                Row("떠나는 것도 사랑이었다는 걸"),
                Row("잘 가, 나의 가장 긴 여름"),
                Row("다시 만나는 날엔 웃어 줄게"),
                Row("그때는 서로의 이름을 불러 주자"),
            )),
            Song("tosaku", "花に亡霊", "ヨルシカ", listOf(
                Row("夏の終わりに置いてきた", "여름의 끝자락에 두고 온"),
                Row("言葉をまだ探している", "말을 아직도 찾고 있어"),
                Row("入道雲の向こうで君が笑う", "뭉게구름 너머에서 네가 웃어"),
                Row("忘れないように 忘れないように", "잊지 않도록, 잊지 않도록"),
                Row("花火の音だけが胸に残って", "불꽃 소리만이 가슴에 남아서"),
                Row("答えのないまま季節は巡る", "답 없이 계절은 돌아와"),
                Row("もう一度だけ名前を呼んで", "한 번만 더 이름을 불러 줘"),
                Row("影が伸びた坂道で", "그림자가 길어진 언덕길에서"),
                Row("君の背中を見送った", "너의 뒷모습을 배웅했어"),
                Row("風鈴が鳴るたびに思い出す", "풍경이 울릴 때마다 떠올라"),
                Row("僕らの夏はまだここにある", "우리의 여름은 아직 여기 있어"),
                Row("さよならは言わないでおくよ", "안녕이란 말은 하지 않을게"),
            )),
            Song("loom", "Wake Up", "Imagine Dragons", listOf(
                Row("I left the porch light burning for the morning", "아침이 올 때까지 현관 불을 켜 두었어"),
                Row("Counting every car that never slowed", "멈추지 않는 차들을 하나씩 세면서"),
                Row("You said the tide would bring us back together", "밀물이 우릴 다시 데려다줄 거라고 넌 말했지"),
                Row("But the water only knows the way to go", "하지만 물은 떠나는 길밖에 몰라"),
                Row("So wake me when the sky forgets to darken", "하늘이 어두워지는 걸 잊으면 날 깨워 줘"),
                Row("When the river learns to run uphill", "강물이 거슬러 오르는 법을 배우면"),
                Row("I'll be standing where you said to meet me", "네가 만나자던 그 자리에 서 있을게"),
                Row("Holding on to nothing, holding still", "아무것도 쥐지 않은 채, 가만히"),
                Row("We were louder than the thunder", "우린 천둥보다 더 요란했고"),
                Row("We were brighter than the flame", "불꽃보다 더 밝았어"),
                Row("Now the silence has a number", "이제 침묵에도 번호가 있고"),
                Row("And the echo knows my name", "메아리는 내 이름을 알아"),
            )),
        )

        val SHOTS = listOf(
            // opened by a long press on one line
            Shot("1_one_line", "tosaku", listOf(3)),
            // more lines chosen, not all next to each other
            Shot("2_lines", "tosaku", listOf(2, 3, 6)),
            // the story size
            Shot("3_story", "tosaku", listOf(2, 3, 6), size = Size.STORY),
            // a Korean song: no translation to offer
            Shot("4_korean", "hanghae", listOf(6, 7, 8), top = 4),
            // an English song, long lines, the translation off
            Shot("5_english", "loom", listOf(4, 5), trans = false),
            // five chosen: no more can be added
            Shot("6_full", "tosaku", listOf(2, 3, 4, 6, 8), top = 1),
            // the three looks offered as chips
            Shot("7_looks", "loom", listOf(2, 3), looks = true),
        )
    }
}
