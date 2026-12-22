package org.robolectric.annotation

/** (nothing to choose on the PC, see [org.robolectric.RobolectricTestRunner]) */
annotation class GraphicsMode(val value: Mode) { enum class Mode { NATIVE, LEGACY } }
