package org.robolectric

import org.junit.runners.BlockJUnit4ClassRunner

/** The phone's drawing tests ask for Robolectric to have android.graphics; here that is the PC's stand-ins, so they just run. */
class RobolectricTestRunner(testClass: Class<*>) : BlockJUnit4ClassRunner(testClass)
