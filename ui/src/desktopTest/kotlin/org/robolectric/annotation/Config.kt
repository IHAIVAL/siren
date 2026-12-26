package org.robolectric.annotation

/** Which Android a test of the phone's wants: nothing to the PC. */
annotation class Config(val sdk: IntArray = [])
