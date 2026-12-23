package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.LocalLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The app's shared text field ([SirenField], docs/SEARCH_FIELD_PLAN.md 4.2b): one line, hidden and of several lines; its
 * size, its ✕ and eye, letters put together by a keyboard, and what is cut off. Pictures in
 * build/outputs/ui-screens/sirenfield_<theme>_<state>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h800dp-400dpi")
class SirenFieldTest {
    @Before fun frames() { Frames.pace(); Frames.fresh() }

    private lateinit var act: ComponentActivity
    private val empty = TextFieldState()
    private val name = TextFieldState("드라이브할 때 듣는 노래")
    private val pw = TextFieldState("hunter2-hunter2")
    private val pw2 = TextFieldState("hunter2-hunter2")
    private val none = TextFieldState()
    private val many = TextFieldState("[00:08.00] 夜に駆ける 君の声が || 밤을 달리는 너의 목소리가\n[00:12.00] 두 번째 줄\n[00:16.00] 세 번째 줄")
    private val cut = TextFieldState()
    private val told = ArrayList<String>()

    private fun show(dark: Boolean) {
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            val look = Look(dark)
            CompositionLocalProvider(LocalLook provides look) {
                name.onTyped { told += it }
                Column(Modifier.fillMaxSize().background(look.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SirenField(empty, "플레이리스트 이름", Modifier.testTag("empty"))
                    SirenField(name, "플레이리스트 이름", Modifier.testTag("name"))
                    SirenField(pw, "비밀번호", Modifier.testTag("pw"), secret = true)
                    SirenField(pw2, "비밀번호", Modifier.testTag("pw2"), secret = true)
                    SirenField(none, "가사", Modifier.testTag("none"), hint = "[mm:ss.xx]를 붙이면 싱크 가사, 없으면 일반 가사예요.", lines = TextFieldLineLimits.MultiLine(), least = 96.dp, most = 220.dp)
                    SirenField(many, "가사", Modifier.testTag("many"), lines = TextFieldLineLimits.MultiLine(), least = 96.dp, most = 220.dp, size = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp))
                    SirenField(cut, "여덟 글자까지", Modifier.testTag("cut"), input = androidx.compose.runtime.remember { CutAt(8) })
                }
            }
        }
        settle(); Frames.front(act.window.decorView); settle()
    }

    private fun settle() = repeat(6) { Frames.run(96); root(act.window.decorView)!!.measureAndLayoutForTest() }
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
    private fun tag(t: String) = nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == t }
    private fun focus(t: String) { tag(t).config[SemanticsActions.RequestFocus].action!!.invoke(); settle() }
    /** The button of the field [t] that says it does [what]. */
    private fun button(t: String, what: Int) = all(tag(t)).firstOrNull { it.config.getOrNull(SemanticsActions.OnClick)?.label == act.getString(what) }
    private fun shot(name: String) {
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "sirenfield_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun pictures(theme: String) {
        show(theme == "dark")
        button("pw2", R.string.field_show)!!.config[SemanticsActions.OnClick].action!!.invoke(); settle()
        shot("${theme}_rest")
        for (t in listOf("empty", "name", "pw", "none", "many")) { focus(t); shot("${theme}_$t") }
        val d = act.resources.displayMetrics.density
        for (t in listOf("empty", "name", "pw", "pw2", "cut")) assertEquals("$t is 56dp tall", 56f, tag(t).boundsInRoot.height / d, 0.6f)
    }
    @Test fun dark() = pictures("dark")
    @Test fun light() = pictures("light")

    @Test fun theButtonsAreThereForWhatTheyDo() {
        show(false)
        assertEquals("nothing to take away", null, button("empty", R.string.search_clear))
        assertEquals("a long text is not gone at a tap", null, button("many", R.string.search_clear))
        assertEquals("a hidden one has the eye there", null, button("pw", R.string.search_clear))
        button("name", R.string.search_clear)!!.config[SemanticsActions.OnClick].action!!.invoke(); settle()
        assertEquals("", name.text.toString())
        assertEquals(listOf(""), told)
        assertTrue("and it is typed in", tag("name").config[SemanticsProperties.Focused])
        // (what is laid out to be seen; the screen reader has the text and the mark that it is a hidden one)
        fun dots() = ArrayList<TextLayoutResult>().also { tag("pw").config[SemanticsActions.GetTextLayoutResult].action!!.invoke(it) }.single().layoutInput.text.text
        assertTrue("told to be a password", tag("pw").config.getOrNull(SemanticsProperties.Password) != null)
        assertTrue("dots: ${dots()}", "hunter" !in dots())
        button("pw", R.string.field_show)!!.config[SemanticsActions.OnClick].action!!.invoke(); settle()
        assertTrue("shown: ${dots()}", "hunter2" in dots())
        button("pw", R.string.field_hide)!!.config[SemanticsActions.OnClick].action!!.invoke(); settle()
        assertTrue("hidden again: ${dots()}", "hunter" !in dots())
    }

    /** What a keyboard puts together stays whole, is told once a letter, and only a text that differs is written over it. */
    @Test fun lettersPutTogetherStayWhole() {
        show(false)
        name.put(""); settle(); told.clear()
        focus("name")
        val k = (root(act.window.decorView) as View).onCreateInputConnection(EditorInfo())!!
        for (t in listOf("ㄴ", "노", "놀")) { k.setComposingText(t, 1); Frames.run(48) }
        assertEquals(listOf("ㄴ", "노", "놀"), told)
        name.put("놀")
        assertTrue("the open letter is left open", name.composition != null)
        k.commitText("노래", 1); Frames.run(48)
        assertEquals("노래", name.text.toString())
        assertEquals(listOf("ㄴ", "노", "놀", "노래"), told)
    }

    @Test fun whatGoesOverIsCutOff() {
        show(false)
        tag("cut").config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("가나다라마바사아자차")); settle()
        assertEquals("가나다라마바사아", cut.text.toString())
        many.put("처음부터\n보임", end = false)
        assertEquals(0, many.selection.end)
    }
}
