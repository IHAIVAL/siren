package com.oneuibook.prism

import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** F1 (user 2026-12-01): the listening features' pure parts (no device needed; Robolectric for org.json). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class F1FeaturesTest {

    // ---------------------------------------------------------------- ReplayGain tags
    private fun latin1(s: String) = s.toByteArray(Charsets.ISO_8859_1)

    @Test fun vorbisCommentsTrackAndAlbum() {
        val b = latin1("\u0000\u0000\u0015\u0000\u0000\u0000REPLAYGAIN_TRACK_GAIN=-6.54 dB\u0017\u0000\u0000\u0000" +
                "replaygain_track_peak=0.988251\u0010\u0000\u0000\u0000REPLAYGAIN_ALBUM_GAIN=-7.10 dB" +
                "REPLAYGAIN_ALBUM_PEAK=1.000000")
        val t = ReplayGain.parse(b)
        assertEquals(-6.54f, t.trackGain!!, 0.001f)
        assertEquals(0.988251f, t.trackPeak!!, 0.0001f)
        assertEquals(-7.10f, t.albumGain!!, 0.001f)
        assertEquals(1.0f, t.albumPeak!!, 0.0001f)
    }

    @Test fun id3TxxxLatin1() {
        // TXXX frame: header, encoding 0, description NUL, value
        val b = latin1("ID3\u0003\u0000\u0000\u0000\u0000\u0001\u0000TXXX\u0000\u0000\u0000\u001f\u0000\u0000\u0000" +
                "REPLAYGAIN_TRACK_GAIN\u0000+2.10 dB")
        assertEquals(2.10f, ReplayGain.parse(b).trackGain!!, 0.001f)
    }

    @Test fun id3TxxxUtf16() {
        val desc = "﻿REPLAYGAIN_TRACK_GAIN".toByteArray(Charsets.UTF_16LE)
        val value = "﻿-3.25 dB".toByteArray(Charsets.UTF_16LE)
        val b = latin1("TXXX\u0000\u0000\u0000P\u0000\u0000\u0001") + desc + byteArrayOf(0, 0) + value
        assertEquals(-3.25f, ReplayGain.parse(b).trackGain!!, 0.001f)
    }

    @Test fun mp4FreeformAtom() {
        val b = latin1("\u0000\u0000\u00008----\u0000\u0000\u0000\u001cmean\u0000\u0000\u0000\u0000com.apple.iTunes" +
                "\u0000\u0000\u0000\u001dname\u0000\u0000\u0000\u0000replaygain_track_gain" +
                "\u0000\u0000\u0000\u0018data\u0000\u0000\u0000\u0001\u0000\u0000\u0000\u0000-8.40 dB")
        assertEquals(-8.40f, ReplayGain.parse(b).trackGain!!, 0.001f)
    }

    @Test fun opusR128() {
        // -2048/256 = -8 dB relative to -23 LUFS = -3 dB at ReplayGain's reference
        val t = ReplayGain.parse(latin1("OpusTags\u0000\u0000R128_TRACK_GAIN=-2048\u0000"))
        assertEquals(-3f, t.trackGain!!, 0.001f)
    }

    @Test fun noTagsPlaysAsIs() {
        val t = ReplayGain.parse(latin1("fLaC\u0000\u0000\u0000\u0021TITLE=Song\u0000ARTIST=Someone"))
        assertTrue(t.isEmpty())
        assertEquals(1f, ReplayGain.factor(t, ReplayGain.MODE_TRACK), 0f)
        assertEquals(1f, ReplayGain.factor(null, ReplayGain.MODE_TRACK), 0f)
    }

    @Test fun gainToVolume() {
        val t = ReplayGain.Tags(-6.0206f, null, -12.0412f, null)
        assertEquals(0.5f, ReplayGain.factor(t, ReplayGain.MODE_TRACK), 0.001f)
        assertEquals(0.25f, ReplayGain.factor(t, ReplayGain.MODE_ALBUM), 0.001f)
        // album mode without an album gain: the track's
        assertEquals(0.5f, ReplayGain.factor(ReplayGain.Tags(-6.0206f, null, null, null), ReplayGain.MODE_ALBUM), 0.001f)
        // a gain above 0 dB can't raise MediaPlayer past 1.0
        assertEquals(1f, ReplayGain.factor(ReplayGain.Tags(4f, null, null, null), ReplayGain.MODE_TRACK), 0f)
        // the peak keeps it from clipping: -1 dB gain (0.891) with a 1.25 peak plays at 0.8
        assertEquals(0.8f, ReplayGain.factor(ReplayGain.Tags(-1f, 1.25f, null, null), ReplayGain.MODE_TRACK), 0.001f)
    }

    @Test fun nonsenseValuesIgnored() {
        assertNull(ReplayGain.parse(latin1("REPLAYGAIN_TRACK_GAIN=-999 dB")).trackGain)
        assertNull(ReplayGain.parse(latin1("REPLAYGAIN_TRACK_GAIN=")).trackGain)
    }

    // ---------------------------------------------------------------- audio focus
    @Test fun focusDecisions() {
        val loss = AudioManager.AUDIOFOCUS_LOSS
        val transient = AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        val duck = AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
        val gain = AudioManager.AUDIOFOCUS_GAIN
        assertEquals("pause", PlaybackGuard.focusAction(loss, true, true, false, true))
        assertEquals("pause", PlaybackGuard.focusAction(transient, true, true, false, true))
        // the system lowers the level for a short sound by itself
        assertNull(PlaybackGuard.focusAction(duck, true, true, false, true))
        // Spotify on another device: not this device's sound
        assertNull(PlaybackGuard.focusAction(transient, true, false, false, true))
        assertEquals("resume", PlaybackGuard.focusAction(gain, false, true, true, true))
        // the setting off, or paused by the user (not by the call): stays paused
        assertNull(PlaybackGuard.focusAction(gain, false, true, true, false))
        assertNull(PlaybackGuard.focusAction(gain, false, true, false, true))
    }

    // ---------------------------------------------------------------- fades
    @Test fun sleepFadeLevel() {
        assertEquals(1f, SleepTimer.fadeLevel(SleepTimer.FADE_MS * 2), 0f)
        assertEquals(1f, SleepTimer.fadeLevel(SleepTimer.FADE_MS), 0f)
        assertEquals(0.5f, SleepTimer.fadeLevel(SleepTimer.FADE_MS / 2), 0.001f)
        assertEquals(0f, SleepTimer.fadeLevel(0), 0f)
    }

    @Test fun crossfadeCurve() {
        assertEquals(0f, LocalMusic.fadeCurve(0f), 0f)
        assertEquals(0.5f, LocalMusic.fadeCurve(0.5f), 0.001f)
        assertEquals(1f, LocalMusic.fadeCurve(1f), 0f)
        assertEquals(1f, LocalMusic.fadeCurve(2f), 0f)
        assertTrue(LocalMusic.fadeCurve(0.25f) < 0.25f)
    }

    // ---------------------------------------------------------------- the on-device queue across restarts
    private fun song(n: Int) = Player.Track().apply { id = "local:$n"; uri = "content://media/external/audio/media/$n"; name = "S$n" }

    @Test fun queueIdsRoundTrip() {
        val q = listOf(song(5), song(12), song(7))
        val ids = LocalMusic.idList(q, 0)
        assertEquals("5,12,7", ids)
        assertEquals("12,7", LocalMusic.idList(q, 1))
        // a song deleted since: left out, the rest in order
        val byId = mapOf("local:5" to q[0], "local:7" to q[2])
        val back = LocalMusic.fromIds(ids, byId)
        assertEquals(listOf("local:5", "local:7"), back.map { it.id })
        assertTrue(LocalMusic.fromIds("", byId).isEmpty())
    }

    // ---------------------------------------------------------------- sharing
    @Test fun spotifyLinks() {
        assertEquals("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC", LyricsCard.webUrl("spotify:track:4uLU6hMCjMI75M1A2tKUQC"))
        assertEquals("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M", LyricsCard.webUrl("spotify:user:spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals("https://open.spotify.com/episode/512ojhOuo1ktJprKbVcKyQ", LyricsCard.webUrl("spotify:episode:512ojhOuo1ktJprKbVcKyQ"))
        assertNull(LyricsCard.webUrl("spotify:user:abc:collection"))
        assertNull(LyricsCard.webUrl("content://media/external/audio/media/5"))
        assertNull(LyricsCard.webUrl("spotify:track:../../evil"))
        assertNull(LyricsCard.webUrl(null))
    }

    @Test fun lyricsCardLines() {
        val all = listOf("one", "", "two", "  three ", "four", "five")
        assertEquals(listOf("one", "two", "three", "four"), LyricsCard.pick(all, 0))
        assertEquals(listOf("four", "five"), LyricsCard.pick(all, 4))
        assertTrue(LyricsCard.pick(all, 9).isEmpty())
    }

    // ---------------------------------------------------------------- scrobbling
    @Test fun scrobbleRule() {
        assertTrue(Scrobbler.counts(200_000L, 100_000L))       // half
        assertTrue(!Scrobbler.counts(200_000L, 99_000L))
        assertTrue(Scrobbler.counts(600_000L, 240_000L))       // 4 minutes of a long one
        assertTrue(!Scrobbler.counts(30_000L, 30_000L))        // 30 s or shorter: never
        assertTrue(Scrobbler.eligible("content://media/external/audio/media/5", false))
        assertTrue(!Scrobbler.eligible("spotify:track:abc", false))
        assertTrue(Scrobbler.eligible("spotify:track:abc", true))
        assertTrue(!Scrobbler.eligible("spotify:episode:abc", true))
        assertEquals("IU", Scrobbler.firstArtist("IU, SUGA"))
    }

    @Test fun lastfmSignature() {
        val p = linkedMapOf("method" to "auth.getMobileSession", "username" to "u", "password" to "p", "api_key" to "xxx", "format" to "json")
        assertEquals("f02a24fa543d12eeed6c58ed55b6c83a", Scrobbler.lastfmSig(p, "s"))
    }

    @Test fun listenBrainzPayloadAndHosts() {
        val o = org.json.JSONObject().put("artist", "A").put("track", "T").put("album", "").put("dur", 200L).put("ts", 1700000000L).put("spotify", true)
        val single = Scrobbler.lbPayload("single", listOf(o))
        assertEquals("single", single.getString("listen_type"))
        val l = single.getJSONArray("payload").getJSONObject(0)
        assertEquals(1700000000L, l.getLong("listened_at"))
        assertEquals("spotify.com", l.getJSONObject("track_metadata").getJSONObject("additional_info").getString("music_service"))
        assertTrue(!l.getJSONObject("track_metadata").has("release_name"))
        assertTrue(!Scrobbler.lbPayload("playing_now", listOf(o)).getJSONArray("payload").getJSONObject(0).has("listened_at"))
        assertTrue(Scrobbler.isAllowedUrl("https://ws.audioscrobbler.com/2.0/"))
        assertTrue(Scrobbler.isAllowedUrl("https://api.listenbrainz.org/1/submit-listens"))
        assertTrue(!Scrobbler.isAllowedUrl("http://ws.audioscrobbler.com/2.0/"))
        assertTrue(!Scrobbler.isAllowedUrl("https://ws.audioscrobbler.com.evil.example/2.0/"))
    }

    // ---------------------------------------------------------------- home screen widget (M5)
    @Test fun widgetContent() {
        val c = org.robolectric.RuntimeEnvironment.getApplication()
        fun shown(t: Player.Track?, playing: Boolean): android.view.View =
            NowPlayingWidget.build(c, t, playing, null).apply(c, android.widget.FrameLayout(c))
        val t = song(3).apply { artist = "Artist" }
        val playing = shown(t, true)
        assertEquals("S3", playing.findViewById<android.widget.TextView>(R.id.widget_title).text.toString())
        assertEquals("Artist", playing.findViewById<android.widget.TextView>(R.id.widget_artist).text.toString())
        assertEquals(c.getString(R.string.widget_pause), playing.findViewById<android.view.View>(R.id.widget_play).contentDescription)
        val paused = shown(t, false)
        assertEquals(c.getString(R.string.widget_play), paused.findViewById<android.view.View>(R.id.widget_play).contentDescription)
        val empty = shown(null, false)
        assertEquals(c.getString(R.string.widget_empty), empty.findViewById<android.widget.TextView>(R.id.widget_title).text.toString())
    }
    @Test fun podcastsAndAudiobooks() {
        // /me/shows and /me/episodes wrap the object; /me/audiobooks doesn't
        val shows = org.json.JSONArray("""[{"added_at":"x","show":{"type":"show","id":"s1","uri":"spotify:show:s1","name":"Pod","publisher":"Pub"}}]""")
        val s = Pages.items(shows)[0]
        assertEquals("show", s.type); assertEquals("Pod", s.title); assertEquals("Pub", s.subtitle)
        val eps = org.json.JSONArray("""[{"added_at":"x","episode":{"type":"episode","id":"e1","uri":"spotify:episode:e1","name":"Ep","show":{"name":"Pod"}}}]""")
        val e = Pages.items(eps)[0]
        assertEquals("episode", e.type); assertEquals("Pod", e.subtitle)
        val books = org.json.JSONArray("""[{"type":"audiobook","id":"b1","name":"Book","authors":[{"name":"A"},{"name":"B"}]}]""")
        val b = Pages.items(books)[0]
        assertEquals("spotify:audiobook:b1", b.uri); assertEquals("A, B", b.subtitle)
        // an episode of a show's own list (no wrapper, no show): its date
        val bare = Widgets.Item.of(org.json.JSONObject("""{"type":"episode","id":"e2","name":"E2","release_date":"2026-11-30"}"""))
        assertEquals("2026-11-30", bare.subtitle)
        assertTrue(Spotify.SCOPES.contains("user-read-playback-position"))
    }
    @Test fun settingsBackupKeepsSecretsOut() {
        val c = appContext()
        val p = c.getSharedPreferences("backup_test_src", android.content.Context.MODE_PRIVATE)
        p.edit().clear()
            .putBoolean("gapless", false).putInt("crossfade_s", 6).putFloat("lyrics_scale", 1.2f)
            .putString("theme", "dark").putStringSet("tabs", setOf("a", "b"))
            .putString("access_token", "AT").putString("refresh_token", "RT").putString("client_id", "CID")
            .putString(Scrobbler.K_LB_TOKEN, "LB").putString("mt_papago_id", "PID").putString("whatever", "enc:v1:xyz")
            .putString("lq_ids", "1,2").putString("scrobble_pending", "[]").commit()
        val j = SettingsBackup.export(p)
        val text = j.toString()
        for (bad in listOf("AT", "RT", "CID", "\"LB\"", "PID", "enc:v1", "lq_ids", "scrobble_pending")) assertTrue(bad, !text.contains(bad))
        val q = c.getSharedPreferences("backup_test_dst", android.content.Context.MODE_PRIVATE)
        q.edit().clear().putString("access_token", "MINE").putBoolean("other", true).commit()
        // a crafted file can't put a token in
        j.getJSONObject("prefs").put("refresh_token", org.json.JSONObject().put("t", "s").put("v", "EVIL"))
        assertEquals(5, SettingsBackup.import(q, j))
        assertEquals(false, q.getBoolean("gapless", true)); assertEquals(6, q.getInt("crossfade_s", 0))
        assertEquals(1.2f, q.getFloat("lyrics_scale", 0f), 0.001f); assertEquals(setOf("a", "b"), q.getStringSet("tabs", null))
        assertEquals("MINE", q.getString("access_token", null)); assertNull(q.getString("refresh_token", null))
        assertTrue(q.getBoolean("other", false))
        assertEquals(-1, SettingsBackup.import(q, org.json.JSONObject("""{"prefs":{}}""")))
    }

    /**
     * Lyrics data in the settings backup (user 2026-12-02, "설정 저장할때 가사데이터도 저장 가능하게"): found and picked
     * lyrics, video translations, machine translations and titles go in when asked; on the way back only those places
     * and names are written, a song's file only under its own name, and the shared files are merged.
     */
    @Test fun settingsBackupCarriesLyricsWhenAsked() {
        val c = appContext()
        val songFile = Lyrics.fileName("sp:lyr1")
        val found = java.io.File(java.io.File(c.cacheDir, "lyrics_v10"), songFile)
        val picked = java.io.File(java.io.File(c.filesDir, "lyrics_pin"), Lyrics.fileName("sp:lyr2"))
        val ocr = java.io.File(java.io.File(c.cacheDir, "lyrics_ocr"), "vid_1.json")
        val mem = java.io.File(c.filesDir, "lyrics_trans_mem.json")
        val all = listOf(found, picked, ocr, mem)
        try {
            found.parentFile!!.mkdirs(); picked.parentFile!!.mkdirs(); ocr.parentFile!!.mkdirs()
            found.writeText("""{"id":"sp:lyr1","synced":true,"src":"LRCLIB","lines":[{"t":1000,"e":2000,"x":"First line"}]}""")
            picked.writeText("""{"id":"sp:lyr2","synced":false,"src":"Web","lines":[{"t":0,"e":0,"x":"Picked line"}],"pin":{"provider":"web"}}""")
            ocr.writeText("""{"cues":[]}""")
            mem.writeText("""{"a":"A","b":"B"}""")
            MainActivity.prefs(c).edit().putBoolean("gapless", false).commit()

            val plain = java.io.ByteArrayOutputStream()
            assertEquals(0, SettingsBackup.writeTo(c, plain, false))
            assertTrue("no lyrics unless asked", !plain.toString("UTF-8").contains("\"lyrics\""))
            val bytes = java.io.ByteArrayOutputStream()
            assertEquals("two songs", 2, SettingsBackup.writeTo(c, bytes, true))
            val text = bytes.toString("UTF-8")
            org.json.JSONObject(text)   // one valid JSON file

            // a crafted file: places outside the lyrics data, a song's lyrics under another song's name
            val evil = org.json.JSONObject(text)
            val ly = evil.getJSONObject("lyrics")
            ly.put("files/../shared_prefs/x.xml", "<x/>").put("files/lyrics_pin/../../evil.json", "{}")
            ly.put("cache/lyrics_v10/" + Lyrics.fileName("sp:other"), """{"id":"sp:lyr1","lines":[]}""")
            for (f in all) f.delete()
            mem.writeText("""{"b":"mine","c":"C"}""")
            MainActivity.prefs(c).edit().putBoolean("gapless", true).commit()

            val got = SettingsBackup.readFrom(c, MainActivity.prefs(c), java.io.ByteArrayInputStream(evil.toString().toByteArray()))!!
            assertEquals(2, got.songs)
            assertTrue(got.settings > 0)
            assertEquals(false, MainActivity.prefs(c).getBoolean("gapless", true))
            assertTrue(found.readText().contains("First line")); assertTrue(picked.readText().contains("Picked line"))
            assertTrue(ocr.isFile)
            val merged = org.json.JSONObject(mem.readText())
            assertEquals("A", merged.getString("a")); assertEquals("B", merged.getString("b")); assertEquals("C", merged.getString("c"))
            assertTrue(!java.io.File(c.filesDir, "../shared_prefs/x.xml").exists() && !java.io.File(c.filesDir, "evil.json").exists())
            assertTrue(!java.io.File(c.dataDir, "evil.json").exists())
            assertTrue("another song's name is refused", !java.io.File(found.parentFile, Lyrics.fileName("sp:other")).exists())
            assertEquals(null, SettingsBackup.lyricsTarget(c, "cache/lyrics_v10/../x.json"))
            // not a backup: nothing is written
            assertEquals(null, SettingsBackup.readFrom(c, MainActivity.prefs(c), java.io.ByteArrayInputStream("""{"lyrics":{}}""".toByteArray())))
            // an older backup (settings only, written with indents) still reads
            val old = SettingsBackup.export(MainActivity.prefs(c)).toString(1)
            assertEquals(0, SettingsBackup.readFrom(c, MainActivity.prefs(c), java.io.ByteArrayInputStream(old.toByteArray()))!!.songs)
        } finally {
            for (f in all) f.delete()
            MainActivity.prefs(c).edit().remove("gapless").commit()
        }
    }

    private fun appContext(): android.content.Context = org.robolectric.RuntimeEnvironment.getApplication()
    @Test fun mediaKeys() {
        assertEquals("toggle", MediaButtons.action(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, true))
        assertEquals("toggle", MediaButtons.action(android.view.KeyEvent.KEYCODE_MEDIA_PLAY, false))
        assertNull(MediaButtons.action(android.view.KeyEvent.KEYCODE_MEDIA_PLAY, true))
        assertNull(MediaButtons.action(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE, false))
        assertEquals("next", MediaButtons.action(android.view.KeyEvent.KEYCODE_MEDIA_NEXT, false))
        assertEquals("prev", MediaButtons.action(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS, true))
        assertNull(MediaButtons.action(android.view.KeyEvent.KEYCODE_VOLUME_UP, true))
        // declared, so music widgets find Siren among the players
        val pm = org.robolectric.RuntimeEnvironment.getApplication().packageManager
        val found = pm.queryBroadcastReceivers(android.content.Intent(android.content.Intent.ACTION_MEDIA_BUTTON)
            .setPackage(org.robolectric.RuntimeEnvironment.getApplication().packageName), 0)
        assertTrue(found.any { it.activityInfo.name.endsWith("MediaButtons") })
    }
}
