package com.oneuibook.siren.next.ui

import android.view.View
import android.view.ViewGroup

/**
 * The layers of Compose's nodes in a window that are drawn anew with the next frame, each by its size, "938x180": what a phone does
 * for one of them it does again, the blur of its effect too. (On a test's canvas everything is drawn each time, whether or not
 * it would be on a phone. Compose shows its layers to nobody: read by reflection.)
 */
internal object RecordedLayers {
    private val found = HashMap<Pair<Class<*>, String>, Any?>()
    private fun supers(c: Class<*>) = generateSequence<Class<*>>(c) { it.superclass }
    private fun field(o: Any, name: String): Any? = (found.getOrPut(o.javaClass to "f$name") {
        supers(o.javaClass).firstNotNullOfOrNull { c -> c.declaredFields.firstOrNull { it.name == name } }?.apply { isAccessible = true }
    } as java.lang.reflect.Field?)?.get(o)
    private fun call(o: Any?, name: String): Any? = if (o == null) null else (found.getOrPut(o.javaClass to "m$name") {
        supers(o.javaClass).firstNotNullOfOrNull { c -> c.declaredMethods.firstOrNull { it.parameterCount == 0 && !java.lang.reflect.Modifier.isStatic(it.modifiers) && it.name.split('-', '$')[0] == name } }?.apply { isAccessible = true }
    } as java.lang.reflect.Method?)?.invoke(o)
    private fun root(v: View): Any? = if (v.javaClass.name.endsWith(".AndroidComposeView")) call(v, "getRoot")
        else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { root(g.getChildAt(it)) } }

    /** Of all [layers], how many there are, too: none seen at all is a walk that no longer finds them. */
    class Seen(val layers: Int, private val waiting: List<Pair<Any, String>>) {
        /** Asked after the drawing: those that were drawn anew with it. (One out of the window waits, and costs nothing, until it is seen.) */
        fun anew(): List<String> = waiting.filter { field(it.first, "isDirty") == false }.map { it.second }
    }

    fun of(decor: View): Seen {
        var n = 0; val waiting = ArrayList<Pair<Any, String>>()
        each(decor) { layer ->
            n++
            val size = field(layer, "size") as? Long
            if (size != null && field(layer, "isDirty") == true) waiting += layer to "${(size shr 32).toInt()}x${size.toInt()}"
        }
        return Seen(n, waiting)
    }

    /** The sizes of those that are a picture off the screen of their own, seen or not: each is memory on the phone's graphics side for as long as it stands. */
    fun apart(decor: View): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        each(decor) { layer ->
            val gl = field(layer, "graphicsLayer") ?: error("a layer keeps its picture elsewhere now: ${layer.javaClass}")
            // (1 = Offscreen; 3 = SrcOver)
            if (call(gl, "getCompositingStrategy") == 1 || call(gl, "getBlendMode") != 3 || call(gl, "getColorFilter") != null || call(gl, "getRenderEffect") != null)
                (call(gl, "getSize") as Long).let { out += (it shr 32).toInt() to it.toInt() }
        }
        return out
    }

    private fun each(decor: View, on: (Any) -> Unit) {
        fun node(node: Any) {
            val chain = call(node, "getNodes")
            val inner = call(chain, "getInnerCoordinator")
            var at = call(chain, "getOuterCoordinator")
            while (at != null) {
                call(at, "getLayer")?.let(on)
                if (at === inner) break
                at = call(at, "getWrapped")
            }
            val kids = call(node, "getZSortedChildren") ?: return
            for (k in (field(kids, "content") as Array<*>).take(call(kids, "getSize") as Int)) node(k!!)
        }
        node(root(decor)!!)
    }
}
