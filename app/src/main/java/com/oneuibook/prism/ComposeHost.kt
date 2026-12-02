package com.oneuibook.prism

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * Lets ComposeViews live inside the plain-[Activity] window (user 2026-12-02: Compose for the album shelf motion, the
 * pages stay Views). A ComposeView needs a lifecycle and a saved-state registry above it in the view tree, which
 * ComponentActivity would provide; this gives the window the same, following the activity's own lifecycle.
 */
internal class ComposeHost private constructor(activity: Activity) : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    init {
        saved.performAttach()
        saved.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        activity.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) { registry.handleLifecycleEvent(Lifecycle.Event.ON_START) }
            override fun onActivityResumed(a: Activity) { registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }
            override fun onActivityPaused(a: Activity) { registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE) }
            override fun onActivityStopped(a: Activity) { registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP) }
            override fun onActivitySaveInstanceState(a: Activity, out: Bundle) {}
            override fun onActivityDestroyed(a: Activity) { registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY) }
        })
    }

    companion object {
        /** Call once in onCreate, with the window's root view: every ComposeView under it finds its owners there. */
        @JvmStatic fun install(activity: Activity, root: View) {
            val host = ComposeHost(activity)
            root.setViewTreeLifecycleOwner(host)
            root.setViewTreeSavedStateRegistryOwner(host)
        }
    }
}
