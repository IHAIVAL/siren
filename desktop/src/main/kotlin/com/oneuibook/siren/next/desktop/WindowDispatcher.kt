package com.oneuibook.siren.next.desktop

import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.internal.MainDispatcherFactory
import java.awt.EventQueue
import kotlin.coroutines.CoroutineContext

/** Dispatchers.Main on the PC: the window's thread (Android brings its own; found through META-INF/services). */
@OptIn(InternalCoroutinesApi::class)
class WindowDispatcherFactory : MainDispatcherFactory {
    override val loadPriority: Int get() = 0
    override fun createDispatcher(allFactories: List<MainDispatcherFactory>): MainCoroutineDispatcher = WindowDispatcher(false)
}

private class WindowDispatcher(private val atOnce: Boolean) : MainCoroutineDispatcher() {
    override val immediate: MainCoroutineDispatcher by lazy { if (atOnce) this else WindowDispatcher(true) }
    override fun isDispatchNeeded(context: CoroutineContext): Boolean = !atOnce || !EventQueue.isDispatchThread()
    override fun dispatch(context: CoroutineContext, block: Runnable) = EventQueue.invokeLater(block)
}
