package com.oneuibook.prism;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Alpha channel (2026-12-01): pre-release versions order like SemVer, and alpha builds pick up GitHub pre-releases. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class UpdaterChannelTest {

    @Test public void preReleaseOrder() {
        assertTrue(Updater.newer("0.1.0-alpha.2", "0.1.0-alpha.1"));
        assertTrue(Updater.newer("0.1.0-alpha.10", "0.1.0-alpha.9"));
        assertTrue(Updater.newer("0.1.0-beta.1", "0.1.0-alpha.9"));
        assertTrue(Updater.newer("0.1.0", "0.1.0-rc.1"));
        assertTrue(Updater.newer("v0.1.0-alpha.1", "0.1.0-alpha"));
        assertTrue(Updater.newer("0.2.0-alpha.1", "0.1.0"));
        assertFalse(Updater.newer("0.1.0-alpha.1", "0.1.0-alpha.1"));
        assertFalse(Updater.newer("0.1.0-alpha.1", "0.1.0"));
        assertFalse(Updater.newer("0.1.0-alpha.1", "1.0.0"));
        // the old numbering keeps its order
        assertTrue(Updater.newer("9.5 A1A1", "9.5.31"));
        assertFalse(Updater.newer("9.5 A1A1", "9.5 A1A1"));
    }

    @Test public void channelFollowsTheBuild() {
        assertTrue(Updater.isPrerelease("0.1.0-alpha"));
        assertTrue(Updater.isPrerelease("0.1.0-alpha.3"));
        assertFalse(Updater.isPrerelease("0.1.0"));
        assertFalse(Updater.isPrerelease("v9.5-A1A1"));
        assertEquals("alpha.3", Updater.preRelease("v0.1.0-alpha.3"));
    }

    @Test public void picksNewestPublishedRelease() throws Exception {
        JSONArray list = new JSONArray()
                .put(rel("v0.1.0-alpha.3", true, true))     // draft: not published yet
                .put(rel("v0.1.0-alpha.2", false, true))
                .put(rel("v0.1.0-alpha.1", false, true))
                .put(rel("not-a-version", false, false));
        assertEquals("v0.1.0-alpha.2", Updater.pickRelease(list).optString("tag_name"));
        list.put(rel("v0.1.0", false, false));
        assertEquals("v0.1.0", Updater.pickRelease(list).optString("tag_name"));
        assertNull(Updater.pickRelease(new JSONArray()));
    }

    private static JSONObject rel(String tag, boolean draft, boolean pre) throws Exception {
        return new JSONObject().put("tag_name", tag).put("draft", draft).put("prerelease", pre);
    }
}
