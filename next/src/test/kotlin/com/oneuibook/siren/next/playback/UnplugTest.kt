package com.oneuibook.siren.next.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Old PlaybackGuard.onNoisy: headphones out pauses only when the switch is on and in-app Spotify is playing (local playback pauses itself). */
class UnplugTest {
    @Test fun pausesOnlyInAppSpotifyThatPlays() {
        assertTrue(PlayRouter.unplugPausesSpotify(on = true, localOwns = false, inApp = true, playing = true))
        assertFalse("switch off", PlayRouter.unplugPausesSpotify(on = false, localOwns = false, inApp = true, playing = true))
        assertFalse("local music handles it", PlayRouter.unplugPausesSpotify(on = true, localOwns = true, inApp = true, playing = true))
        assertFalse("Connect device: not ours", PlayRouter.unplugPausesSpotify(on = true, localOwns = false, inApp = false, playing = true))
        assertFalse("already paused", PlayRouter.unplugPausesSpotify(on = true, localOwns = false, inApp = true, playing = false))
    }

    @Test fun pausesAppleMusicThatPlays() {
        assertTrue(PlayRouter.unplugPausesApple(on = true, appleOwns = true, playing = true))
        assertFalse("switch off", PlayRouter.unplugPausesApple(on = false, appleOwns = true, playing = true))
        assertFalse("another source plays", PlayRouter.unplugPausesApple(on = true, appleOwns = false, playing = true))
        assertFalse("already paused", PlayRouter.unplugPausesApple(on = true, appleOwns = true, playing = false))
    }
}
