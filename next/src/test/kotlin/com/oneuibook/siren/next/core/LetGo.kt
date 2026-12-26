package com.oneuibook.siren.next.core

import com.oneuibook.siren.next.core.ffi.About
import com.oneuibook.siren.next.core.ffi.LinkCarrier
import com.oneuibook.siren.next.core.ffi.LinkShell
import com.oneuibook.siren.next.core.ffi.PlayHost
import com.oneuibook.siren.next.core.ffi.PlayShell
import com.oneuibook.siren.next.core.ffi.ShareHome
import com.oneuibook.siren.next.core.ffi.SpotifyShell
import com.oneuibook.siren.next.core.ffi.StateWatcher
import org.robolectric.pluginapi.TestEnvironmentLifecyclePlugin
import java.lang.reflect.Proxy

/**
 * What the core calls back is held by the bindings for as long as the core has its player, and it holds the app, which
 * holds the player: the one app of a phone, but a new one for every test here, two thousand of them in one process (it ran
 * out of memory). Before each test (META-INF/services) those of the tests before it are put out and nothing stands in their
 * place, so what the core still asks for them goes nowhere.
 */
class LetGo : TestEnvironmentLifecyclePlugin {
    override fun onSetupApplicationState() = listOf(PlayShell::class.java, LinkShell::class.java, LinkCarrier::class.java, ShareHome::class.java, PlayHost::class.java, SpotifyShell::class.java, StateWatcher::class.java).forEach(::empty)

    private fun empty(kind: Class<*>) {
        val c = Class.forName(kind.packageName + ".FfiConverterType" + kind.simpleName)
        val handles = c.declaredMethods.first { it.name.startsWith("getHandleMap") }.also { it.isAccessible = true }.invoke(c.getField("INSTANCE").get(null))
        val map = handles.javaClass.getDeclaredField("map").also { it.isAccessible = true }.get(handles)
        @Suppress("UNCHECKED_CAST") (map as MutableMap<Long, Any>).replaceAll { _, v -> if (Proxy.isProxyClass(v.javaClass)) v else nobody(kind) }
    }

    private companion object {
        fun nobody(kind: Class<*>): Any = Proxy.newProxyInstance(kind.classLoader, arrayOf(kind)) { _, m, _ -> nothing(m.returnType) }

        fun nothing(t: Class<*>): Any? = when (t) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            String::class.java -> ""
            List::class.java -> emptyList<Any>()
            About::class.java -> About("", "", "", "", "")
            else -> null
        }
    }
}
