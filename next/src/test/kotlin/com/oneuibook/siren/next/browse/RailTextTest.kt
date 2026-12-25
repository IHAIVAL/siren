package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.ui.Frames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * b105 item 6 (user 12-13 "스크롤 애니메이션은 잘 되었는데 글자를 실시간으로 줄여서 어색해짐", recording 12:36 KST): a card
 * the folding rail narrows at its right edge laid its title out again for the narrower width on every frame (the
 * screenshot: "G / … / V…"). Now the words keep the full card's layout and the card cuts them at its edge: on a real
 * Compose screen, the folded card is narrower but its title and line are as wide and as tall (same lines) as a full card's.
 * All the cards the folding rails use: Spotify home's [CoverCard], the device's albums' [SquareCard] and, since 12-25, the
 * artist page's [ReleaseCard].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class RailTextTest {
    @Before fun pace() = Frames.pace()

    private enum class Kind { COVER, SQUARE, RELEASE }

    private val cardDp = 150f
    private val d = 2f

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    /** Each card's (by its title) own width and its title text's width and height, px. */
    private fun show(kind: Kind): Map<String, Triple<Float, Float, Float>> {
        // (titles as long as each other, long enough for two lines on a full card)
        val items = (10..30).map { i ->
            val title = "Album $i with a long name that wraps"
            if (kind == Kind.SQUARE) BrowseItem(LocalLibrary.TYPE_ALBUM, "a$i", "local:album:a$i", title, "Artist $i")
            else BrowseItem("album", "a$i", "spotify:album:a$i", title, "Artist number $i", releaseDate = "2024-05-01")
        }
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Box(Modifier.fillMaxWidth().testTag("rail")) {
                Rail(items, cardDp.dp, key = { it.uri }, scaled = true) { _, it ->
                    when (kind) { Kind.SQUARE -> SquareCard(it, cardDp.dp) {}; Kind.RELEASE -> ReleaseCard(it, cardDp.dp) {}; Kind.COVER -> CoverCard(it, cardDp.dp) {} }
                }
            }
        }
        Frames.run(300)
        val rt = root(act.window.decorView)!!
        rt.measureAndLayoutForTest()
        val nodes = all(rt.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced }
        val out = HashMap<String, Triple<Float, Float, Float>>()
        for (n in nodes) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: continue
            if (!text.startsWith("Album ")) continue
            val card = if (kind != Kind.COVER) generateSequence(n.parent) { it.parent }.first { it.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick) }
                else generateSequence(n.parent) { it.parent }.first { it.config.getOrNull(SemanticsProperties.ContentDescription) != null }
            out[text] = Triple(card.size.width.toFloat(), n.size.width.toFloat(), n.size.height.toFloat())
        }
        return out
    }

    private fun check(kind: Kind) {
        val cards = show(kind)
        val full = cardDp * d
        val whole = cards.values.filter { it.first >= full - 1.5f }
        val folded = cards.values.filter { it.first < full * 0.9f }
        assertTrue("full cards on screen: $cards", whole.isNotEmpty())
        assertTrue("a card folded at the right edge at rest: $cards", folded.isNotEmpty())
        val ref = whole.first()
        for (f in folded) {
            assertEquals("folded card's title as wide as a full card's (laid out for the full card): $f vs $ref", ref.second, f.second, 1.5f)
            assertEquals("folded card's title as tall (same lines): $f vs $ref", ref.third, f.third, 1.5f)
            assertTrue("and the card itself is narrower than its words ($f)", f.first < f.second)
        }
    }

    @Test fun spotifyHomeCardsKeepTheirWords() = check(Kind.COVER)

    @Test fun deviceAlbumCardsKeepTheirWords() = check(Kind.SQUARE)

    @Test fun anArtistsReleasesKeepTheirWords() = check(Kind.RELEASE)

    /** Outside a folding rail nothing changes: [keepRailText] and [clipRailCard] leave the modifier as it is. */
    @Test fun plainRailsAreUntouched() {
        assertTrue(Modifier.keepRailText(null) === Modifier)
        assertTrue(Modifier.clipRailCard(null, androidx.compose.foundation.shape.RoundedCornerShape(4.dp)) === Modifier)
    }
}
