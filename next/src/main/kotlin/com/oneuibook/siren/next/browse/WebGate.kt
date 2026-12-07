package com.oneuibook.siren.next.browse

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.spotify.SpotifyOpen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The web player's sign-in is required (user 15:45 KST 12-07, "웹 로그인하니까 됨. 이거 필수로 하게 만들자"): once
 * Spotify is connected, the app is covered by this card until open.spotify.com has the user's session, at the first run
 * (the setup's step 5) and whenever it is gone later. The lists go on loading from the developer API under it meanwhile.
 * When the sign-in page has been closed twice without success, "this time only" lets the app be used until it starts
 * again (a sign-in Spotify refuses in a WebView would otherwise lock the app).
 */
object WebGate {
    /** "This time only": until the process ends. */
    @Volatile var later = false
    /** Sign-in pages closed without a session, this process. */
    @Volatile var misses = 0
    /** Tests: the gate's requirement and the session, in place of the setting and the cookie. */
    @Volatile var requiredForTest: Boolean? = null
    @Volatile var signedForTest: Boolean? = null

    const val TAG = "web_gate"
    const val TAG_SIGN_IN = "web_gate_sign_in"
    const val TAG_LATER = "web_gate_later"

    /** The card covers the app: Spotify connected, the web player switched on, no session, not put off. */
    fun shows(loggedIn: Boolean, required: Boolean, signed: Boolean, later: Boolean): Boolean =
        loggedIn && required && !signed && !later

    /** "This time only" is offered after this many sign-in pages closed without success. */
    const val LATER_AFTER = 2

    internal fun required(): Boolean = requiredForTest
        ?: (SpotifyOpen.required() && android.os.Build.FINGERPRINT != "robolectric")

    internal fun signed(): Boolean = signedForTest ?: runCatching { SpotifyOpen.signedIn() }.getOrDefault(true)
}

@Composable
fun WebSignInGate(m: BrowseModel) {
    val ctx = LocalContext.current
    var signed by remember { mutableStateOf(true) }
    var tick by remember { mutableIntStateOf(0) }
    var later by remember { mutableStateOf(WebGate.later) }
    val loggedIn = m.loggedIn()
    // (the cookie is read off the main thread, every two seconds while the app is up: a sign-out elsewhere shows it again)
    LaunchedEffect(loggedIn, tick) {
        while (true) {
            signed = withContext(Dispatchers.IO) { !WebGate.required() || WebGate.signed() }
            delay(2000)
        }
    }
    if (!WebGate.shows(loggedIn, true, signed, later)) return
    val look = LocalLook.current
    BackHandler { (ctx as? Activity)?.moveTaskToBack(true) }
    Box(Modifier.fillMaxSize().testTag(WebGate.TAG).background(look.bg.copy(alpha = 0.94f))
        .clickable(remember { MutableInteractionSource() }, null) {}, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.testTag(WebGate.TAG_SIGN_IN)) {
                MessageCard(BIcon.PROFILE, stringResource(R.string.web_gate_message), stringResource(R.string.open_signin)) {
                    val act = ctx as? Activity ?: return@MessageCard
                    SpotifyOpen.signIn(act) {
                        if (!WebGate.signed()) WebGate.misses++
                        tick++
                    }
                }
            }
            if (WebGate.misses >= WebGate.LATER_AFTER) {
                BasicText(stringResource(R.string.web_gate_later), Modifier.padding(top = 18.dp).testTag(WebGate.TAG_LATER)
                    .pressable(Press.BUTTON, { WebGate.later = true; later = true }).padding(12.dp),
                    style = TextStyle(fontSize = 14.sp, color = look.text2))
            }
        }
    }
}
