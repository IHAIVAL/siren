package com.oneuibook.siren.next.desktop.app

import com.oneuibook.siren.next.core.ffi.coreVersion
import com.oneuibook.siren.next.desktop.Pc
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.VERSION
import com.oneuibook.siren.next.desktop.link.PcLink
import com.oneuibook.siren.next.desktop.meter.Meter
import com.oneuibook.siren.next.desktop.share.Films
import com.oneuibook.siren.next.lyrics.VideoOcr
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmItx
import com.oneuibook.siren.next.ytm.YtmPlayer
import com.oneuibook.siren.next.ytm.YtmStream

/** For the user to send when something is wrong: no song, folder, account or token. */
fun PcApp.report(): String = listOfNotNull(
    if (Meter.drawing.software == true) "DRAWN WITHOUT THE GRAPHICS CARD: everything on the screen is slow for that alone" else null,
    "Siren PC $VERSION", Pc.system(), "core " + try { coreVersion() } catch (e: Throwable) { "$e" },
    "sound: " + out.report() + ", " + outputLine(), "player: " + (if (local.owns) "own" else if (store.value.track == null) "nothing" else if (store.value.output.elsewhere) "another device" else if (store.value.output.remote) "spotify's app here" else "spotify here") + (if (broken.isEmpty()) "" else ", ${broken.size} files not opened"),
    *Meter.lines(settings.int(PcApp.STARTS), settings[PcApp.START_LOG]).toTypedArray(),
    "folders: ${folders.scan.value.folders.size}, songs ${folders.state.value.songs.size}, unread ${folders.scan.value.unread ?: 0}",
    "music servers: " + serverLine(),
    "spotify: ${spotify.step}, ${if (auth.loggedIn) "signed in" else "signed out"}, WebView2 ${spotify.engine}, Widevine ${spotify.widevine}",
    "spotify's web page: " + spotifyOpen.line(),
    "lyrics on the web: " + lyricsWeb.line(),
    "canvas: ${Looks.canvas.key}, " + canvas.counts().let { (with, without) -> "$with songs with one, $without without" } + (canvas.lastSkip?.let { ", the last not taken: $it" } ?: ""),
    "soloist: ${soloistLine()}",
    if (soloist.on) "soloist controls: ${soloist.controlsLine()}; the buttons go to " + (if (!connect.inAppActive) "Spotify" else if (device.hifi) "its socket" else "the web player") else null,
    "letters: ${Fonts.scale}%" + (if (Fonts.ownFile) ", the user's own font file" else "") + (Fonts.trouble?.let { ", $it" } ?: ""),
    "made ahead: " + ahead.line(),
    "youtube music: ${if (YtmAuth.signedIn) "signed in, " + YtmItx.accountLine() else "signed out"}, " + songless("${YtmItx.lastLine ?: "no song asked"}, tokens ${YtmItx.guardLine()}" +
        listOfNotNull(YtmStream.lastMiss, YtmStream.lastBreak).joinToString("") { ", $it" }) + (google.broke?.let { "\nyoutube music did not get ready: $it" } ?: "") + (google.coming.lastLost?.let { "\n  the last song lost: " + songless(it.take(160)) } ?: ""),
    *YtmStream.starts.lines().takeLast(6).map { "  " + songless(it) }.toTypedArray(),
    *google.session.report().toTypedArray(), "youtube search: " + Ytm.catalog.lastSearch,
    "files: " + Pc.files() + own.missing.takeIf { it.isNotEmpty() }?.let { ", missing ${it.size}: " + it.take(5).joinToString() }.orEmpty(),
    "place: ${if (own.notPlaced != null) "fell back (${own.lostThere ?: "the new one did not open"}), " else ""}${if (home.installed) "installed" else if (home.here == null) "none" else "unpacked"}, there ${home.version()}, update ${update.step.value}",
    browse.scrobbler.run { "scrobbling: last.fm ${if (lastfmOn()) "on" else "off"}, listenbrainz ${if (listenBrainzOn()) "on" else "off"}, waiting ${pendingCount()}" }, "language: ${language.now.ifEmpty { "Windows' own" }}",
    "siren link: " + linkLine(), link.handover.line(), "label: ${label.said ?: "not tried"}", "touch: $touch, window frame: $frame", "clips: " + MediaClips.report() + (clipRest.though?.let { ", seen though $it" } ?: "") + (motion.lastSkip?.let { ", the last cover that does not move: $it" } ?: ""), *YtmPlayer.notes.lines().takeLast(3).map { "video: $it" }.toTypedArray(), "share: ${listOf(Films.says, shareOut.says).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { "nothing yet" }}", "lyric videos: " + videoLine(), "previews: " + previews.line(), "media keys: ${keys.said}", "taskbar: ${tray.said}",
    "errors: " + spotify.errors.takeLast(8).joinToString(" | ").ifEmpty { "none" },
).joinToString("\n")

/** How the last three readings of a video went, step by step; not of which song, nor what was read. */
private fun PcApp.videoLine(): String = runCatching { VideoOcr.records(this)?.all() }.getOrNull().orEmpty().take(3)
    .joinToString("") { r -> "\n  " + (if (r.byHand) "by hand, " else "") + VideoOcr.codeName(r.code) + r.steps.filterNot { it.startsWith("line ") }.joinToString("") { "; $it" } }.ifEmpty { "none read" }

private fun PcApp.linkLine(): String = if (!link.on) "off" else listOfNotNull(if (link.paired()) "paired" else "not paired", if (link.running.value) "running" else "resting",
    "found ${link.peers.value.size}", if (link.remote.on) "remote" + (if (link.remote.lost) ", lost" else "") else null, if (prefs.getBoolean(PcLink.LISTEN, false)) "found by PCs" else null, link.problem.ifEmpty { null }).joinToString() +
    // (01-02: what was started as a remote or came over, where it went and what began: titles, and a device by four letters of its id)
    com.oneuibook.siren.next.playback.EventLogs.link.lines().let { if (it.isEmpty()) "" else "; starts: " + it.joinToString(" | ") } +
    // (who began last and who followed; devices by the start of their id only)
    link.trail.joinToString("") { "\n  $it" }

/** Of each what kind it is and how its scan went; not where it is, nor its name. */
private fun PcApp.serverLine(): String {
    val (states, down) = net.status.value to net.reach.down.value
    return net.sources.list().joinToString("; ") { s ->
        val now = states[s.id]
        s.kind + (if (s.plain) " not encrypted" else "") + (if (s.pin.isNotEmpty()) " own certificate" else "") +
            (if (now == null) "" else ", songs ${now.found}" + (if (now.scanning) ", reading ${now.tagged}" else "") + (now.error?.let { ", $it" } ?: "")) + if (s.id in down) ", away" else ""
    }.ifEmpty { "none" }
}

/** Not what it plays, nor anything of the account. */
private fun PcApp.outputLine(): String = "${outputs.all.size} outputs, " + if (outputs.picked == null) "Windows' own" else if (outputs.here == null) "the picked one is not there" else "one picked"

private fun PcApp.soloistLine(): String = listOfNotNull(soloist.step.name.lowercase(), soloist.trouble?.let { "${it.kind.name.lowercase()} ${it.number}" }, if (device.hifi) "in use" else null, if (soloist.outputRefused) "did not start with the picked output" else null, if (soloist.on && !soloist.ready) soloist.looked else null,
    soloist.refused?.let { (what, why) -> "${what.name.lowercase()}: ${why.kind.name.lowercase()} ${why.number}" },
    soloist.version?.number, soloist.daysLeft?.let { "$it days left" }, soloist.programs?.let { "program files ${it.all}, not signed by Spotify ${it.strange}" }, soloist.lastTier, if (soloist.on && soloist.evened) "loudness evened by Spotify" else null).joinToString()
