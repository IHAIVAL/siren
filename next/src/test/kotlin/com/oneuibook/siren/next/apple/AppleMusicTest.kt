package com.oneuibook.siren.next.apple

import android.net.Uri
import com.oneuibook.siren.next.browse.ApplePages
import com.oneuibook.siren.next.spotify.SpotifyOpen
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * PORT_PLAN P6, Apple Music through Apple's web player. The first tests are 0.20.0's AppleMusicTest, ported as they
 * were (the page's limits, the UA, Apple resources read as tracks, the sign-in cookies); the playback tests drive
 * [ApplePlayback] with a made-up page.
 */
@RunWith(RobolectricTestRunner::class)
class AppleMusicTest {
    @Test fun onlyApplePagesOpenAndGetProtectedMedia() {
        assertTrue(AppleMusic.shouldAllowNavigation(Uri.parse("https://music.apple.com/kr/library")))
        assertTrue(AppleMusic.shouldAllowNavigation(Uri.parse("https://idmsa.apple.com/appleauth/auth/signin")))
        assertTrue(AppleMusic.shouldAllowNavigation(Uri.parse("https://authorize.music.apple.com/woa")))
        assertTrue(AppleMusic.isAppleHost(Uri.parse("https://apple.com/")))
        assertFalse("plain http", AppleMusic.shouldAllowNavigation(Uri.parse("http://music.apple.com/")))
        assertFalse("look-alike", AppleMusic.shouldAllowNavigation(Uri.parse("https://evilapple.com/")))
        assertFalse("apple.com as a subdomain", AppleMusic.shouldAllowNavigation(Uri.parse("https://apple.com.example.net/")))
        assertFalse("other site", AppleMusic.shouldAllowNavigation(Uri.parse("https://example.com/")))
        assertFalse(AppleMusic.isAppleHost(null))
    }

    @Test fun bridgeAnswersOnlyThisSessionsNonce() {
        assertFalse(AppleMusic.verifyNonce(null))
        assertFalse(AppleMusic.verifyNonce(""))
        assertFalse(AppleMusic.verifyNonce("not-the-nonce"))
    }

    @Test fun desktopUserAgentKeepsTheEngineVersion() {
        val ua = SpotifyOpen.desktopUa("Mozilla/5.0 (Linux; Android 16; SM-F966N Build/BP2A; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/141.0.7390.122 Mobile Safari/537.36")
        assertTrue(ua.contains("Chrome/141.0.0.0"))
        assertFalse(ua.contains("Android"))
        assertFalse(ua.contains("Mobile"))
        assertFalse(ua.contains("wv"))
        assertTrue(SpotifyOpen.desktopUa(null).contains("Chrome/"))
    }

    private fun song(type: String, id: String) = JSONObject("""
        {"id":"$id","type":"$type","attributes":{"name":"Made-up Song","artistName":"Test Artist","albumName":"Test Album",
         "durationInMillis":201000,"trackNumber":3,"discNumber":1,"isrc":"XX0000000001",
         "artwork":{"url":"https://is1-ssl.mzstatic.com/image/thumb/x/{w}x{h}bb.{f}","width":3000,"height":3000}}}
    """.trimIndent())

    @Test fun songsBecomeTracks() {
        val t = ApplePlayback.track(song("songs", "1440000001"))!!
        assertEquals("apple:songs:1440000001", t.id.value)
        assertEquals(Source.APPLE, t.id.source)
        assertEquals("1440000001", ApplePlayback.idOf(t))
        assertEquals("Made-up Song", t.title)
        assertEquals("Test Artist", t.artist)
        assertEquals("Test Album", t.album)
        assertEquals(201000L, t.durationMs)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/x/600x600bb.jpg", t.artUrl)

        val lib = ApplePlayback.track(song("library-songs", "i.AbCdEf"))!!
        assertEquals("apple:library-songs:i.AbCdEf", lib.id.value)
        assertEquals("i.AbCdEf", ApplePlayback.idOf(lib))

        assertNull("albums are not songs", ApplePlayback.track(JSONObject("""{"id":"1","type":"albums","attributes":{"name":"A"}}""")))
        assertNull(ApplePlayback.track(null))
    }

    @Test fun signInCookiesLeftOnTheSignInHostAreCopiedToAppleCom() {
        val auth = "media-user-token=MUT; itspod=10; itua=KR; pldfltcid=abc"
        val copied = AppleMusic.cookiesToCopy(listOf(auth, null), "geo=KR; itspod=10")
        assertEquals(3, copied.size)
        assertTrue(copied.any { it.startsWith("media-user-token=MUT;") })
        assertFalse("the site already has it", copied.any { it.startsWith("itspod=") })
        for (c in copied) {
            assertTrue(c, c.contains("Domain=.apple.com"))
            assertTrue(c, c.contains("Secure"))
            assertTrue(c, c.contains("Path=/"))
        }
        assertTrue("signed in on the site already", AppleMusic.cookiesToCopy(listOf(auth), "media-user-token=OTHER").isEmpty())
        assertTrue("never signed in", AppleMusic.cookiesToCopy(listOf("itspod=10", null), null).isEmpty())
        assertTrue("other cookies stay where they are", AppleMusic.cookiesToCopy(listOf("media-user-token=M; secret=x"), null).none { it.startsWith("secret=") })
    }

    @Test fun cookieHeaderParsing() {
        val m = AppleMusic.parseCookies(" a=1; b = 2;c=x=y; a=9; ;bad")
        assertEquals("1", m["a"])
        assertEquals("2", m["b"])
        assertEquals("x=y", m["c"])
        assertTrue(AppleMusic.parseCookies(null).isEmpty())
    }

    @Test fun offInTests() {
        // (no WebView in the unit tests: the page never starts, the screens wait for it)
        assertNull(AppleMusic.web)
        assertFalse(AppleMusic.status.value.ready)
    }

    // ------------------------------------------------------------------ the pages' rows (old ApplePages.entry)

    @Test fun pagesReadSongsCollectionsAndStations() {
        val rows = ApplePages.entries(org.json.JSONArray().put(song("songs", "1"))
            .put(JSONObject("""{"id":"p.1","type":"library-playlists","attributes":{"name":"Mine","artwork":{"url":"https://x/{w}x{h}.{f}"}}}"""))
            .put(JSONObject("""{"id":"pl.2","type":"playlists","attributes":{"name":"Theirs","curatorName":"Apple Music"}}"""))
            .put(JSONObject("""{"id":"l.3","type":"library-albums","attributes":{"name":"Album","artistName":"A"}}"""))
            .put(JSONObject("""{"id":"4","type":"albums","attributes":{"name":"Album 2"}}"""))
            .put(JSONObject("""{"id":"ra.5","type":"stations","attributes":{"name":"Radio"}}"""))
            .put(JSONObject("""{"id":"6","type":"music-videos","attributes":{"name":"skipped"}}""")))
        assertEquals(6, rows.size)
        assertEquals("apple:songs:1", rows[0].track!!.id.value)
        assertEquals("playlist" to "/v1/me/library/playlists/p.1/tracks?limit=100", rows[1].kind to rows[1].listPath)
        assertEquals("https://x/160x160.jpg", rows[1].item.image)
        assertEquals("Apple Music", rows[2].item.subtitle)
        assertEquals("/v1/catalog/{{storefrontId}}/playlists/pl.2/tracks?limit=100", rows[2].listPath)
        assertEquals("/v1/me/library/albums/l.3/tracks?limit=100", rows[3].listPath)
        assertEquals("/v1/catalog/{{storefrontId}}/albums/4/tracks?limit=100", rows[4].listPath)
        assertEquals("station", rows[5].kind)
        assertNull(rows[5].listPath)
    }

    @Test fun recommendationsAreReadOneLevelDown() {
        val o = JSONObject("""{"data":[{"id":"r1","type":"personal-recommendation","relationships":{"contents":{"data":[
            {"id":"4","type":"albums","attributes":{"name":"A"}},{"id":"pl.2","type":"playlists","attributes":{"name":"P"}}]}}}]}""")
        val l = ApplePages.rowsOf("/v1/me/recommendations?limit=10", o)
        assertEquals(listOf("A", "P"), l.map { it.item.title })
    }

    @Test fun listRouteKeepsPathAndCollection() {
        val k = ApplePages.kind("/v1/me/library/albums/l.3/tracks?limit=100", ApplePlayback.Collection("album", "l.3"))
        assertTrue(k.startsWith(ApplePages.KIND))
        val (path, coll) = ApplePages.parse(k)
        assertEquals("/v1/me/library/albums/l.3/tracks?limit=100", path)
        assertEquals(ApplePlayback.Collection("album", "l.3"), coll)
        assertEquals("/v1/me/library/songs?limit=100" to null, ApplePages.parse(ApplePages.kind("/v1/me/library/songs?limit=100")))
    }

    @Test fun blockedSaysWhy() {
        assertEquals(com.oneuibook.siren.next.R.string.apple_loading, ApplePages.blockedText(AppleMusic.Status()))
        assertEquals(com.oneuibook.siren.next.R.string.apple_load_failed, ApplePages.blockedText(AppleMusic.Status(problem = "timeout")))
        assertEquals(com.oneuibook.siren.next.R.string.apple_restoring, ApplePages.blockedText(AppleMusic.Status(kit = true, restoring = true)))
        assertEquals(com.oneuibook.siren.next.R.string.apple_signin_prompt, ApplePages.blockedText(AppleMusic.Status(kit = true)))
        assertNull(ApplePages.blockedText(AppleMusic.Status(kit = true, auth = true)))
    }

    // ------------------------------------------------------------------ playback with a made-up page

    private class FakePage : ApplePage {
        override var authorized = true
        var ready = true
        val waiting = ArrayList<() -> Unit>()
        val sent = ArrayList<Pair<String, Any?>>()
        var answer: (String) -> Pair<JSONObject?, String?> = { null to null }
        override fun whenReady(r: () -> Unit) { if (ready) r() else waiting.add(r) }
        override fun command(name: String, arg: Any?, cb: ((JSONObject?, String?) -> Unit)?) {
            sent.add(name to arg)
            val (o, e) = answer(name)
            cb?.invoke(o, e)
        }
    }

    private class Rig {
        val store = PlayerStore()
        val page = FakePage()
        var now = 1000L
        val later = ArrayList<Pair<Long, () -> Unit>>()
        val p = ApplePlayback(store, page, { now }) { ms, f -> later.add(ms to f) }
        var tookOver = 0
        /** Each refused play: whether the page said someone is signed in, and the error's code (b65 G10). */
        val failed = ArrayList<Pair<Boolean, String>>()
        init {
            p.onTakeOver = { tookOver++ }
            p.onFailed = { signed, code -> failed.add(signed to code) }
        }
        fun runLater() { val l = ArrayList(later); later.clear(); l.forEach { it.second() } }
    }

    private fun t(id: String, dur: Long = 200_000) = Track(TrackId.of(Source.APPLE, "songs:$id"), "Song $id", "Artist", "Album", dur, "https://x/$id.jpg")

    @Test fun playHandsThePageTheSongsAndShowsTheFirstAtOnce() {
        val r = Rig()
        val songs = listOf(t("1"), t("2"), t("3"))
        r.p.play(songs, 1, null, PlayContext(ContextKind.NONE, "List", count = 3))
        assertEquals(1, r.tookOver)
        assertTrue(r.p.owns)
        val s = r.store.value
        assertEquals("apple:songs:2", s.track!!.id.value)
        assertTrue(s.playback.playing)
        assertEquals(listOf("apple:songs:3"), s.upNext.map { it.id.value })
        val q = r.page.sent.first { it.first == "queue" }.second as JSONObject
        assertEquals(listOf("1", "2", "3"), (0 until 3).map { q.getJSONArray("songs").getString(it) })
        assertEquals(1, q.getInt("startWith"))
        // the love rating is asked a moment later, for the song still playing
        r.page.answer = { if (it == "rating") JSONObject().put("v", 1) to null else null to null }
        r.runLater()
        assertTrue(r.store.value.track!!.liked)
    }

    @Test fun aWholeAlbumIsHandedOverAsOne() {
        val r = Rig()
        r.p.play(listOf(t("1"), t("2")), 0, ApplePlayback.Collection("album", "l.3"), PlayContext(ContextKind.ALBUM, "Album", null, "apple:album:l.3", 2))
        val q = r.page.sent.first { it.first == "queue" }.second as JSONObject
        assertEquals("l.3", q.getString("album"))
        assertFalse(q.has("songs"))
        assertEquals(ContextKind.ALBUM, r.store.value.context.kind)
    }

    @Test fun aRefusedPlaySaysWhyAndShowsPaused() {
        val r = Rig()
        r.page.authorized = false
        r.page.answer = { if (it == "queue") null to "auth" else null to null }
        r.p.play(listOf(t("1")), 0, null, PlayContext(ContextKind.NONE))
        assertFalse(r.store.value.playback.playing)
        assertEquals(listOf(false to "queue/auth"), r.failed)
    }

    // ------------------------------------------------------------------ b65 G10: the error is carried, not dropped

    @Test fun thePagesErrorReachesTheFailureCallbackWithItsCode() {
        val r = Rig()
        r.page.answer = { if (it == "queue") null to "NOT_AUTHORIZED" else null to null }
        r.p.play(listOf(t("1")), 0, null, PlayContext(ContextKind.NONE))
        assertEquals(listOf(true to "queue/NOT_AUTHORIZED"), r.failed)
        // MusicKit's own mediaPlaybackError keeps its text under its own kind
        r.p.onError("CONTENT_UNAVAILABLE")
        assertEquals(true to "play/CONTENT_UNAVAILABLE", r.failed.last())
        assertFalse(r.store.value.playback.playing)
        assertEquals(listOf("queue", "play"), r.p.problems().map { it.kind })
    }

    @Test fun theCommandTimeoutAndAPageWithoutMusicKitAreToldApart() {
        // (AppleMusic.command answers "timeout" after 30 s and the page's script "nokit" when MusicKit is not there)
        for ((err, code) in listOf("timeout" to "queue/timeout", "nokit" to "queue/nokit", "noweb" to "queue/noweb")) {
            val r = Rig()
            r.page.answer = { if (it == "queue") null to err else null to null }
            r.p.play(listOf(t("1")), 0, null, PlayContext(ContextKind.NONE))
            assertEquals(code, r.failed.single().second)
            assertEquals(code, r.p.problemLine())
        }
    }

    @Test fun theSelfTestLineNamesTheLastErrorsKindAndWhetherStateArrived() {
        val r = Rig()
        assertEquals("none", r.p.problemLine())
        assertEquals(0, r.p.statesSeen)
        r.p.play(listOf(t("1")), 0, null, PlayContext(ContextKind.NONE))
        r.p.onState(JSONObject("""{"playing":true,"pos":0,"item":{"id":"1","type":"songs","name":"Song 1"}}"""))
        assertEquals(1, r.p.statesSeen)
        val n = ApplePlayback.PROBLEMS_KEPT + 2
        for (i in 1..n) r.p.onError("e$i")
        // newest first, the kind in front of the code, and only the last few kept
        assertEquals("play/e$n", r.p.problemLine().substringBefore(','))
        assertEquals(ApplePlayback.PROBLEMS_KEPT, r.p.problems().size)
        assertFalse(r.p.problemLine(), r.p.problemLine().contains("/e1"))
        // a long text from the page is cut (a toast and one report line, not a log)
        r.p.onError("x".repeat(300))
        assertEquals(ApplePlayback.CODE_MAX, r.p.problems().last().code.length)
    }

    @Test fun waitsForThePageBeforeSendingTheQueue() {
        val r = Rig()
        r.page.ready = false
        r.p.play(listOf(t("1")), 0, null, PlayContext(ContextKind.NONE))
        assertTrue(r.page.sent.none { it.first == "queue" })
        r.page.waiting.forEach { it() }
        assertTrue(r.page.sent.any { it.first == "queue" })
    }

    @Test fun thePagesStateIsWrittenToTheStore() {
        val r = Rig()
        r.p.play(listOf(t("1"), t("2")), 0, null, PlayContext(ContextKind.NONE))
        r.now = 5000
        r.p.onState(JSONObject("""{"playing":true,"pos":1200,"shuffle":1,"repeat":2,"idx":1,
            "item":{"id":"2","type":"songs","name":"Song 2","artist":"Artist","album":"Album","dur":200000,"art":""},
            "queue":[{"id":"1","type":"songs","name":"Song 1"},{"id":"2","type":"songs","name":"Song 2"},{"id":"9","type":"songs","name":"New","art":"https://x/{w}x{h}bb.{f}"}]}"""))
        val s = r.store.value
        assertEquals("apple:songs:2", s.track!!.id.value)
        assertEquals("the richer track Siren sent is kept", "https://x/2.jpg", s.track!!.artUrl)
        assertEquals(1200L, s.playback.positionMs)
        assertEquals(5000L, s.playback.reportedAtMs)
        assertTrue(s.shuffle)
        assertEquals(RepeatMode.ALL, s.repeat)
        assertEquals(listOf("apple:songs:9"), s.upNext.map { it.id.value })
        assertEquals("https://x/600x600bb.jpg", s.upNext[0].artUrl)
        // the swipe and 이어서 재생 jump inside the page's queue
        r.page.sent.clear()
        r.p.jumpUpNext(0)
        assertEquals("at" to 2, r.page.sent.single())
    }

    @Test fun anotherSourceTakesOver() {
        val r = Rig()
        r.p.play(listOf(t("1")), 0, null, PlayContext(ContextKind.NONE))
        r.p.yieldToOther()
        assertFalse(r.p.owns)
        assertEquals("pause", r.page.sent.last().first)
        // what the page says after that is not the player's any more
        val before = r.store.value
        r.p.onState(JSONObject("""{"playing":false,"pos":0,"item":{"id":"7","type":"songs","name":"x"}}"""))
        assertEquals(before, r.store.value)
    }

    @Test fun controlsGoToThePage() {
        val r = Rig()
        r.p.play(listOf(t("1"), t("2")), 0, null, PlayContext(ContextKind.NONE))
        r.page.sent.clear()
        r.p.toggle(); assertFalse(r.store.value.playback.playing)
        r.p.toggle(); assertTrue(r.store.value.playback.playing)
        r.p.next(); r.p.previous(); r.p.seek(30_000)
        assertEquals(30_000L, r.store.value.playback.positionMs)
        r.p.toggleShuffle()
        assertEquals(RepeatMode.ALL, r.p.cycleRepeat())
        assertEquals(listOf<Pair<String, Any?>>("pause" to null, "play" to null, "next" to null, "prev" to null, "seek" to 30_000L, "shuffle" to 1, "repeat" to 2), r.page.sent)
    }

    @Test fun loveIsPutBackWhenAppleRefuses() {
        val r = Rig()
        r.p.play(listOf(t("1")), 0, null, PlayContext(ContextKind.NONE))
        var said = 0
        r.p.onLoveFailed = { said++ }
        r.page.answer = { if (it == "rate") null to "403" else null to null }
        r.p.toggleLove()
        assertFalse(r.store.value.track!!.liked)
        assertEquals(1, said)
        r.page.answer = { null to null }
        r.p.toggleLove()
        assertTrue(r.store.value.track!!.liked)
        assertEquals(JSONObject().put("id", "1").put("v", 1).toString(), (r.page.sent.last().second as JSONObject).toString())
    }
}
