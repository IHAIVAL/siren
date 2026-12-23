package com.oneuibook.siren.next.keep

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** This file, written whole beside [f], takes its place. (File.renameTo does not on Windows when [f] is there already.) */
internal fun File.swapIn(f: File) { Files.move(toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING) }
