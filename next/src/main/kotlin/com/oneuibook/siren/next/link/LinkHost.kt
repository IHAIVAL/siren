package com.oneuibook.siren.next.link

import android.graphics.Bitmap
import com.oneuibook.siren.next.core.ffi.Address
import com.oneuibook.siren.next.core.ffi.KeptFile
import com.oneuibook.siren.next.core.ffi.LentFile
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.output.DeviceForm
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.ytm.YtmItem
import java.net.InetAddress

/** What [Link] asks that the phone and the PC answer each in their own way ([PhoneLink]; the PC's is in desktop/). */
interface LinkHost {
    val spotify: SpotifyPlayback
    /** This app's own player among the Spotify account's devices, by its id there; "": none now. */
    val spotifyDevice: String
    /** What this app's own players are called on Spotify Connect; "": not known yet. A PC has two, with an id each. */
    val spotifyName: String
    /** The app may do anything at all now (rest/Dormant). */
    val awake: Boolean
    /** The user has it before them, so the others should find it. */
    val onScreen: Boolean
    /**
     * The system lets the app run on though nobody uses it, so the link stays on for the user's other devices: [stayOn]'s doing, or a
     * pause not long ago.
     */
    val stays: Boolean get() = false
    /** The user wants this device in reach while nobody uses it ([Link.PREF_STAYS]), or no longer. Asked again each time the app comes on screen. */
    fun stayOn(want: Boolean) {}
    /** Another device reads a song here: this one is not to fall asleep in the middle of it. From any thread. */
    fun lending() {}
    /** Others may dial this device: it opens a port and is announced. False: it does all the dialling itself. */
    val listens: Boolean
    /** This device's address on the local network, for the user to type on another device; null: it is on none. */
    val address: InetAddress?
    /** What it is called until the user names it. */
    fun name(): String
    val form: DeviceForm.Form
    /** What the ids made here start with: of two devices that listen the lower id dials. */
    val idStart: String get() = ""

    /** The user's sign-ins from here to another of their devices, and from there. */
    val handover: HandoverHost

    /** The system lets this app talk to the local network. */
    fun permitted(): Boolean
    /** The same song on YouTube Music; may ask the network. */
    fun onYtm(title: String, artist: String, durationMs: Long): YtmItem?

    /** How loud what plays here is, 0–100, as this device's own volume bar has it; -1: it can't be told. */
    val volume: Int
    /** A remote of this device makes it so loud. */
    fun setVolume(percent: Int)
    /** [changed] is to be called when [volume] is another, until this is called again; null: nobody is to hear of it any more. */
    fun followVolume(changed: (() -> Unit)?)

    // ---- songs that go to the user's other devices, and come from them; not on the main thread

    /** The file of [song], one of this device's own; null: it is not there. */
    fun file(song: LocalSong): LentFile?
    /** Its album's picture as it is shown here. */
    fun picture(song: LocalSong): Bitmap?
    /** The words that lie beside it (.lrc). */
    fun words(song: LocalSong): String?
    /** Bytes free where [keep] puts songs. */
    val room: Long
    /** [song]'s file, whole, among this device's songs; false: it could not be put there. */
    fun keep(song: KeptFile): Boolean
    /** Songs were kept: the library is to read them. */
    fun kept()

    /** [core]: whom to tell; [taken]: the name this device is to be found under is another's on this network. */
    fun names(core: () -> SirenLink, taken: () -> Unit): LinkNames
}

/** The names on the local network (DNS-SD), by the system's own service discovery. */
interface LinkNames {
    /** This device is at [port] under [name], in place of what was announced of [what] before. */
    fun announce(what: Service, name: String, port: Int)
    fun look(what: Service)
    /** Neither announced nor looked for any more. */
    fun quiet(what: Service)
    /** Where the found [name] is; null: not to be found. May take seconds. */
    fun resolve(what: Service, name: String): Address?
}
