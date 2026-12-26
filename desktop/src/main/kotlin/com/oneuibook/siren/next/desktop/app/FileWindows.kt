package com.oneuibook.siren.next.desktop.app

import com.oneuibook.siren.next.desktop.ffi.pickFiles
import com.oneuibook.siren.next.desktop.ffi.pickSave
import java.io.File

/** Where the user is asked for files. Both return when the user is done: not on the window's thread. */
internal interface FileWindows {
    /** Files whose names end in one of [ends], listed as [kind]; empty: closed. */
    fun open(title: String, kind: String, ends: List<String>, many: Boolean = false): List<File>
    /** Where to save, [name] written there already; null: closed. */
    fun save(title: String, name: String, kind: String, end: String): File?

    /** Windows' own. */
    object Own : FileWindows {
        override fun open(title: String, kind: String, ends: List<String>, many: Boolean) = pickFiles(title, kind, ends, many).map(::File)
        override fun save(title: String, name: String, kind: String, end: String) = pickSave(title, name, kind, end)?.let(::File)
    }
}
