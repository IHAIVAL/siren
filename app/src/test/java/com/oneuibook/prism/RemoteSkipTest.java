package com.oneuibook.prism;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * User 2026-12-01 ("spotify connect 리모컨 쓸때 반응이 한박자씩 늦네"): the tablet playing, ⏭ on the phone. The phone
 * shows the next song at once when it knows it, and an answer from Spotify that still names the song left (the other
 * device has not moved yet) does not put it back; once another song is reported, answers count again.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class RemoteSkipTest {
    private static Player.Track song(String id) {
        Player.Track t = new Player.Track();
        t.id = id; t.uri = "spotify:track:" + id; t.name = "Song " + id; t.artist = "Band";
        return t;
    }

    private static JSONObject state(String id) throws Exception {
        JSONObject item = new JSONObject().put("id", id).put("uri", "spotify:track:" + id).put("name", "Song " + id)
                .put("duration_ms", 200_000).put("artists", new org.json.JSONArray());
        return new JSONObject().put("is_playing", true).put("progress_ms", 1000).put("item", item)
                .put("device", new JSONObject().put("id", "tab").put("name", "Tab S10+").put("type", "Tablet"));
    }

    @org.junit.Before public void prefs() {
        if (Spotify.prefs == null)
            Spotify.prefs = org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("remote-skip-test", android.content.Context.MODE_PRIVATE);
    }

    @After public void reset() {
        Player.activeQueue.clear();
        Player.track = null;
        Player.skipFromId = null;
        Player.shuffle = false;
    }

    @Test public void nextShowsTheNextSongAndIgnoresTheLateAnswer() throws Exception {
        Player.shuffle = false;
        Player.activeQueue.clear();
        Player.activeQueue.add(song("a"));
        Player.activeQueue.add(song("b"));
        Player.activeQueue.add(song("c"));
        Player.track = song("a");
        Player.deviceId = "tab";
        Player.next();
        assertEquals("the next song at once", "b", Player.track.id);
        Player.apply(state("a"));
        assertEquals("a late answer naming the song left is not shown", "b", Player.track.id);
        Player.apply(state("b"));
        assertEquals("b", Player.track.id);
        assertNull("the skip is done", Player.skipFromId);
        Player.apply(state("a"));
        assertEquals("after that, answers count again", "a", Player.track.id);
    }

    @Test public void anUnknownNextSongStillWaitsForTheRealOne() throws Exception {
        Player.shuffle = true;   // shuffling with no queue from Spotify: the next song is not known
        Player.activeQueue.clear();
        Player.track = song("a");
        Player.deviceId = "tab";
        Player.next();
        assertEquals("stays until Spotify says", "a", Player.track.id);
        Player.apply(state("a"));
        assertEquals("a", Player.track.id);
        Player.apply(state("z"));
        assertEquals("the song the other device moved to", "z", Player.track.id);
    }
}
