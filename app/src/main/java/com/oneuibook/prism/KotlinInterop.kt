package com.oneuibook.prism

/**
 * M0: proves that Java and Kotlin compile together in this module and that Java code
 * can call a Kotlin `object` through `@JvmStatic`. No app code calls it.
 */
object KotlinInterop {
    @JvmStatic
    fun joinLabels(vararg parts: String?): String =
        parts.filterNotNull().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" · ")
}
