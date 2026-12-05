package com.oneuibook.prism

import android.net.Uri
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Apple Music through Apple's web player: the page's limits, the UA, and Apple resources read as Siren tracks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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
        val ua = AppleMusic.desktopUa("Mozilla/5.0 (Linux; Android 16; SM-F966N Build/BP2A; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/141.0.7390.122 Mobile Safari/537.36")
        assertTrue(ua.contains("Chrome/141.0.0.0"))
        assertFalse(ua.contains("Android"))
        assertFalse(ua.contains("Mobile"))
        assertFalse(ua.contains("wv"))
        assertTrue(AppleMusic.desktopUa(null).contains("Chrome/"))
    }

    private fun song(type: String, id: String) = JSONObject("""
        {"id":"$id","type":"$type","attributes":{"name":"Made-up Song","artistName":"Test Artist","albumName":"Test Album",
         "durationInMillis":201000,"trackNumber":3,"discNumber":1,"isrc":"XX0000000001",
         "artwork":{"url":"https://is1-ssl.mzstatic.com/image/thumb/x/{w}x{h}bb.{f}","width":3000,"height":3000}}}
    """.trimIndent())

    @Test fun songsBecomeTracks() {
        val t = AppleMusic.track(song("songs", "1440000001"))!!
        assertEquals("apple:songs:1440000001", t.uri)
        assertEquals("1440000001", AppleMusic.idOf(t))
        assertEquals("Made-up Song", t.name)
        assertEquals("Test Artist", t.artist)
        assertEquals("Test Album", t.album)
        assertEquals(201000L, t.duration)
        assertEquals("XX0000000001", t.isrc)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/x/600x600bb.jpg", t.art)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/x/120x120bb.jpg", t.artSmall)
        assertTrue(AppleMusic.isApple(t))
        assertFalse("not playing it: no Apple page", AppleMusic.owns())

        val lib = AppleMusic.track(song("library-songs", "i.AbCdEf"))!!
        assertEquals("apple:library-songs:i.AbCdEf", lib.uri)
        assertEquals("i.AbCdEf", AppleMusic.idOf(lib))

        assertNull("albums are not songs", AppleMusic.track(JSONObject("""{"id":"1","type":"albums","attributes":{"name":"A"}}""")))
        assertNull(AppleMusic.track(null))
    }

    @Test fun queueReadsLikeTheWebApisQueue() {
        AppleMusic.queue.clear()
        AppleMusic.queue.add(AppleMusic.track(song("songs", "1"))!!)
        AppleMusic.queue.add(AppleMusic.track(song("songs", "2"))!!)
        val q = AppleMusic.queueJson().optJSONArray("queue")!!
        assertEquals(2, q.length())
        val back = Player.Track.from(q.optJSONObject(1))
        assertEquals("apple:songs:2", back.uri)
        assertEquals("Made-up Song", back.name)
        assertEquals("Test Artist", back.artist)
        assertEquals(201000L, back.duration)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/x/600x600bb.jpg", back.art)
        AppleMusic.queue.clear()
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
}
