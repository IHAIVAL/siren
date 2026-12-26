package com.oneuibook.siren.next.desktop

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_RETRY
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue

/**
 * An album's page whose songs did not come: the line that says so, and "다시 시도" under it. On the phone and the tablet the
 * button lay on the line (12-27, ListPageFailedTest); the PC's table shares the button, not the box it stood in.
 */
@OptIn(InternalComposeUiApi::class)
class PcFailedPageTest : PcWindowRig() {
    private fun failed(name: String) {
        signIn()
        EventQueue.invokeAndWait { app.browse.open(Route.Detail(BrowseItem("album", "gone", "spotify:album:gone", "안 온 앨범"))) }
        shot(name, 3f)
        val says = find(words = "불러오지 못했어요. 연결을 확인하고 다시 시도해 주세요.")
        val again = find(TAG_RETRY)
        assertTrue("the button $again on the line $says", again.top >= says.bottom)
        val label = find(words = "다시 시도")
        val button = find { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && n.boundsInWindow.let { it.contains(label.center) && it.width < again.width } }
        assertTrue("the letters $label at the ends of the button $button", button.right - label.right >= 20f && label.left - button.left >= 20f)
    }

    @Test fun `in a window as wide as a handheld`() = failed("failed_1280")

    @Test fun `in a narrow one`() {
        EventQueue.invokeAndWait { scene.close(); scene = window(760, 720) }
        failed("failed_760")
    }
}
