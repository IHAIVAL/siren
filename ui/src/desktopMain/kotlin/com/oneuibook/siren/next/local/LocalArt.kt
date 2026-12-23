package com.oneuibook.siren.next.local

/** Which pictures are files of this computer's own (the phone's has its media store's too). */
object LocalArt { fun isLocal(key: String?): Boolean = key != null && key.startsWith("file://") }
