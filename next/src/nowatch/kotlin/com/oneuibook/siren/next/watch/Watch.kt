package com.oneuibook.siren.next.watch

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.settings.Tour

/** A build without the watch: nothing. What each is: src/watch, the file of this name. */
internal object Watch {
    val title: Int? = null
    val guide: Tour.Card? = null
    val news: Tour.Card? = null
    val libraries: Int? = null
    fun start(app: SirenApp) {}
    fun follow(app: SirenApp) {}
    val busy: Boolean = false
    @Composable fun Notice(a: Activity, open: () -> Unit) {}
    fun inside(c: Context): Boolean = false
    @Composable fun Page() {}
    fun report(app: SirenApp): Triple<Boolean, String, String>? = null
}
