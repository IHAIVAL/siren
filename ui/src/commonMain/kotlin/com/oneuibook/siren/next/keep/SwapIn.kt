package com.oneuibook.siren.next.keep

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** This file, written whole beside [f], takes its place. (File.renameTo does not on Windows when [f] is there already.) */
internal fun File.swapIn(f: File) { Files.move(toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING) }

/**
 * Writes [text] to this file and returns once it is on the disk: a file that is renamed before that can be there empty after
 * the power went. For what cannot be had again (it takes a few milliseconds).
 */
internal fun File.writeSure(text: String) = FileOutputStream(this).use { it.write(text.toByteArray()); it.fd.sync() }

/** What [make] makes of this file's text; null: there is no such file, or it is damaged ([make] throws) or cannot be read. */
internal fun <T : Any> File.readWhole(make: (String) -> T): T? {
    // (Windows refuses while another program, such as a virus scanner, has the file open: that is over soon)
    for (more in 10 downTo 0) try {
        return if (isFile) make(readText()) else null
    } catch (e: IOException) { if (more > 0) Thread.sleep(50) } catch (e: Exception) { return null }
    return null
}

/** Where [putAside] keeps the damaged ones. */
internal fun File.asides(): List<File> = (1..9).map { File("$path.broken$it") }

/** This file, damaged, is kept beside its place, which is free then. False: it could not be moved, and nothing may be written over it. */
internal fun File.putAside(): Boolean = !isFile || asides().let { l -> runCatching { swapIn(l.firstOrNull { !it.exists() } ?: l.last()) }.isSuccess }
