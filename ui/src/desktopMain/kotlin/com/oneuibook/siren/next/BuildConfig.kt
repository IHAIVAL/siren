package com.oneuibook.siren.next

/** What Android's build writes into the phone app; the PC app sets its own version at its start. */
object BuildConfig {
    @Volatile var VERSION_NAME: String = "pc"
    const val CI_HOOKS = false
}
