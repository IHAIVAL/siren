package com.oneuibook.siren.next

import java.io.File

/** The app's Kotlin sources, for the tests that read them: next/ and the two parts of ui/ the phone compiles (ui/README.md). */
object Sources {
    private val repo = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "ui/src/commonMain/kotlin").isDirectory }
    val roots = listOf("next/src/main/kotlin", "ui/src/commonMain/kotlin", "ui/src/androidMain/kotlin").map { File(repo, it) }

    /** Every Kotlin file of the app. */
    fun all(): Sequence<File> = roots.asSequence().flatMap { it.walkTopDown() }.filter { it.isFile && it.extension == "kt" }

    /** The file at [path] under the app's package, wherever it lives. */
    fun file(path: String): File = roots.map { File(it, "com/oneuibook/siren/next/$path") }.first { it.isFile }
}
