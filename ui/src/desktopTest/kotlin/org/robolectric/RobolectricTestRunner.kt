package org.robolectric

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import org.junit.runners.BlockJUnit4ClassRunner

/** The phone's drawing tests ask for Robolectric to have android.graphics; here that is the PC's stand-ins, so they just run. */
@OptIn(InternalComposeUiApi::class)
class RobolectricTestRunner(testClass: Class<*>) : BlockJUnit4ClassRunner(testClass) {
    // (what Compose's own window does as it starts, for those that draw with its paths without one)
    init { registerSkikoComposeImplementation() }
}
