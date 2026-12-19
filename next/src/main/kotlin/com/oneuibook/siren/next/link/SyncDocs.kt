package com.oneuibook.siren.next.link

import org.json.JSONObject

/**
 * Siren 링크 L3 / L3b: one kind of thing the user's Sirens keep the same ([LinkSync]): shared playlists ([PlaylistDocs]),
 * the songs' lyric links and timing ([LyricDocs]). Each thing travels as one JSON document named [prefix] + something;
 * the document says which thing it is ([keyOf]).
 */
interface SyncDocs {
    val prefix: String
    fun name(key: String): String
    /** The things here: all of them when [all] (a device came), else those changed here since [done]. */
    fun candidates(all: Boolean): Collection<String>
    /** The thing as it is here, as sent (null: nothing here). The same JSON text for the same content. */
    fun local(key: String): JSONObject?
    fun keyOf(doc: JSONObject): String?
    /** Two devices' documents put together: the same result in either order, and again with its own result. */
    fun merge(a: JSONObject, b: JSONObject): JSONObject
    /** [doc] (put together) becomes the thing here; afterwards [local] gives the same text. */
    fun apply(key: String, doc: JSONObject)
    /** Before the things are read (e.g. songs on this phone found since). */
    fun prepare() {}
    /** The changes [candidates] gave went out. */
    fun done() {}
}
