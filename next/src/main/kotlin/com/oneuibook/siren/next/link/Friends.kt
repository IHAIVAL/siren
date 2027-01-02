package com.oneuibook.siren.next.link

import android.content.SharedPreferences
import com.oneuibook.siren.next.core.ffi.Friend
import com.oneuibook.siren.next.core.ffi.Peer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** One of the user's devices: what it said of itself when it was last in reach, and when that was (the day). */
data class Met(val id: String, val name: String, val form: String, val at: Long)

/**
 * Who the players of the user's Sirens on Spotify Connect are, of every Siren this one ever heard of in its group: from itself, or from
 * another one that has a way to it ([Peer.others]). Two PCs never find each other on the Wi-Fi, and each stood in the other's list as
 * "Siren PC (0581)" (user 12-27, two screenshots). Kept, so a name does not turn back into that when no phone is near. Only for names:
 * who is in reach is [Link.peers], and the devices themselves, which a page lists while they are away, are [met].
 */
internal class Friends(private val prefs: SharedPreferences, private val wall: () -> Long = System::currentTimeMillis) {
    private val flow = MutableStateFlow(read())
    /** The one last heard of first. */
    val all: StateFlow<List<Friend>> = flow
    private val metFlow = MutableStateFlow(readMet())
    /** Those this device itself was connected to in the last [DAYS] days, the one met last first. */
    val met: StateFlow<List<Met>> = metFlow

    /** What [peers] say of themselves and of others now. [me]: this device's id, told back to it too. */
    @Synchronized fun hear(peers: List<Peer>, me: String) {
        meet(peers)
        // (a device's own word before another's of it)
        val told = (peers.filter { it.name.isNotEmpty() && (it.spotifyDevice.isNotEmpty() || it.spotifyName.isNotEmpty()) }
            .map { Friend(it.id, it.name, it.form, it.spotifyDevice, it.spotifyName) } + peers.flatMap { it.others })
            .filter { it.id != me }.distinctBy { it.id }
        val known = flow.value.associateBy { it.id }
        if (told.all { known[it.id] == it }) return
        val ids = told.map { it.id }.toSet()
        keep((told + flow.value.filter { it.id !in ids }).take(MOST))
    }

    /** Another group: its devices are others. */
    @Synchronized fun forget() { keep(emptyList()); keepMet(emptyList()) }

    private fun meet(peers: List<Peer>) {
        val now = wall()
        val known = metFlow.value.associateBy { it.id }
        val told = peers.filter { it.name.isNotEmpty() }.map { Met(it.id, it.name, it.form, now) }
        if (told.all { t -> known[t.id]?.let { it.copy(at = now) == t && now - it.at in 0 until DAY } == true }) return
        val ids = told.map { it.id }.toSet()
        keepMet((told + metFlow.value.filter { it.id !in ids }).filter { now - it.at < DAYS * DAY }.take(MOST))
    }

    private fun keepMet(l: List<Met>) {
        metFlow.value = l
        prefs.edit().putString(PREF_MET, JSONArray(l.map { JSONObject().put("id", it.id).put("name", it.name).put("form", it.form).put("at", it.at) }).toString()).apply()
    }

    private fun readMet(): List<Met> = runCatching {
        val a = JSONArray(prefs.getString(PREF_MET, null) ?: return emptyList())
        List(a.length()) { i -> a.getJSONObject(i).run { Met(getString("id"), getString("name"), getString("form"), getLong("at")) } }.filter { wall() - it.at < DAYS * DAY }
    }.getOrDefault(emptyList())

    private fun keep(l: List<Friend>) {
        flow.value = l
        prefs.edit().putString(PREF, JSONArray(l.map {
            JSONObject().put("id", it.id).put("name", it.name).put("form", it.form).put("device", it.spotifyDevice).put("connect", it.spotifyName)
        }).toString()).apply()
    }

    private fun read(): List<Friend> = runCatching {
        val a = JSONArray(prefs.getString(PREF, null) ?: return emptyList())
        List(a.length()) { i -> a.getJSONObject(i).run { Friend(getString("id"), getString("name"), getString("form"), optString("device"), optString("connect")) } }
    }.getOrDefault(emptyList())

    companion object {
        const val PREF = "link_friends"
        const val PREF_MET = "link_met"
        const val DAYS = 30
        private const val DAY = 86_400_000L
        private const val MOST = 32
    }
}
