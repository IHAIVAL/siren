package com.oneuibook.siren.next.ytm

import android.content.Context
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The account's session on the phone. */
@RunWith(RobolectricTestRunner::class)
class YtmSessionTest : YtmSessionCases() {
    override fun prefs() = RuntimeEnvironment.getApplication().getSharedPreferences("ytmsession", Context.MODE_PRIVATE)
}
