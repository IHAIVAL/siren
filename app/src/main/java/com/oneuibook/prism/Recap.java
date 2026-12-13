package com.oneuibook.prism;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Unified Listening Recap engine for Local (persistent on-device play history)
 * and Spotify (Top Tracks / Top Artists across 4 weeks, 6 months, and All time).
 */
final class Recap {
    private Recap() {}

    static final class Entry {
        String id, uri, name, artist, album, art;
        long durationMs;
        int plays;
        long listenedMs;
        long lastPlayedAt;
        String ym; // yyyy-MM
    }

    static final class Summary {
        int totalPlays;
        long totalMs;
        final List<Entry> topTracks = new ArrayList<>();
        final List<Entry> topArtists = new ArrayList<>();
        final List<Entry> topAlbums = new ArrayList<>();
    }

    private static final Object LOCK = new Object();
    private static List<Entry> cache;

    private static File storeFile(Context c) {
        Context ctx = c != null ? c : Img.appContext;
        if (ctx == null) return null;
        return new File(ctx.getFilesDir(), "prism_recap_v1.json");
    }

    private static String currentYm() {
        return new SimpleDateFormat("yyyy-MM", Locale.US).format(new Date());
    }

    private static String currentYear() {
        return new SimpleDateFormat("yyyy", Locale.US).format(new Date());
    }

    private static List<Entry> loadLocked(Context c) {
        if (cache != null) return cache;
        cache = new ArrayList<>();
        try {
            File f = storeFile(c);
            if (f == null || !f.exists()) return cache;
            JSONArray a = new JSONArray(new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                Entry e = new Entry();
                e.id = o.optString("id");
                e.uri = o.optString("uri");
                e.name = o.optString("name");
                e.artist = o.optString("artist");
                e.album = o.optString("album");
                e.art = o.optString("art");
                e.durationMs = o.optLong("dur", 180_000L);
                e.plays = o.optInt("plays", 1);
                e.listenedMs = o.optLong("ms", e.durationMs);
                e.lastPlayedAt = o.optLong("ts", 0L);
                e.ym = o.optString("ym", currentYm());
                cache.add(e);
            }
        } catch (Exception ignored) {}
        return cache;
    }

    private static void saveLocked(Context c) {
        try {
            File f = storeFile(c);
            if (f == null || cache == null) return;
            JSONArray a = new JSONArray();
            for (Entry e : cache) {
                a.put(new JSONObject()
                        .put("id", e.id)
                        .put("uri", e.uri)
                        .put("name", e.name)
                        .put("artist", e.artist)
                        .put("album", e.album)
                        .put("art", e.art == null ? "" : e.art)
                        .put("dur", e.durationMs)
                        .put("plays", e.plays)
                        .put("ms", e.listenedMs)
                        .put("ts", e.lastPlayedAt)
                        .put("ym", e.ym));
            }
            java.nio.file.Files.write(f.toPath(), a.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    /** Records a track play into the on-device Recap store (used for Local). */
    static void recordPlay(Context c, Player.Track t) {
        if (t == null || t.id == null || t.name == null || t.name.isEmpty()) return;
        Context ctx = c != null ? c : Img.appContext;
        if (ctx == null) return;
        final String ym = currentYm();
        final long now = System.currentTimeMillis();
        final long dur = t.duration > 10_000L ? t.duration : 195_000L;
        Spotify.IO.execute(() -> {
            synchronized (LOCK) {
                List<Entry> list = loadLocked(ctx);
                Entry hit = null;
                for (Entry e : list) {
                    if (t.id.equals(e.id) && ym.equals(e.ym)) { hit = e; break; }
                }
                if (hit == null) {
                    hit = new Entry();
                    hit.id = t.id;
                    hit.uri = t.uri;
                    hit.name = t.name;
                    hit.artist = t.artist == null ? "" : t.artist;
                    hit.album = t.album == null ? "" : t.album;
                    hit.art = t.artSmall != null ? t.artSmall : t.art;
                    hit.durationMs = dur;
                    hit.ym = ym;
                    list.add(hit);
                }
                hit.plays++;
                hit.listenedMs += dur;
                hit.lastPlayedAt = now;
                if (hit.art == null || hit.art.isEmpty()) hit.art = t.artSmall != null ? t.artSmall : t.art;
                // Keep store compact (up to 600 monthly-track buckets)
                if (list.size() > 600) {
                    list.sort((x, y) -> Long.compare(y.lastPlayedAt, x.lastPlayedAt));
                    while (list.size() > 500) list.remove(list.size() - 1);
                }
                saveLocked(ctx);
            }
        });
    }

    /** Computes Local/Device Recap summary for period: "month", "year", or "all". */
    static Summary localSummary(Context c, String period) {
        return summaryForSource(c, period, "local");
    }

    /** Computes Recap summary filtered by source ("local" or "all") and period ("month", "year", "all"). */
    static Summary summaryForSource(Context c, String period, String source) {
        Summary s = new Summary();
        String curYm = currentYm();
        String curY = currentYear();
        Map<String, Entry> tracks = new LinkedHashMap<>();
        Map<String, Entry> artists = new LinkedHashMap<>();
        Map<String, Entry> albums = new LinkedHashMap<>();
        synchronized (LOCK) {
            List<Entry> list = loadLocked(c);
            for (Entry e : list) {
                // plays saved by the removed YouTube Music source ("ytm:" ids) are left out
                if ((e.uri != null && e.uri.startsWith("ytm:")) || (e.id != null && e.id.startsWith("ytm:"))) continue;
                // (Spotify plays are kept too since 2026-12-01, for the song info panel; the Local Recap shows device plays only)
                if ("local".equals(source) && isSpotify(e)) continue;
                if ("month".equals(period) && !curYm.equals(e.ym)) continue;
                if ("year".equals(period) && (e.ym == null || !e.ym.startsWith(curY))) continue;
                s.totalPlays += e.plays;
                s.totalMs += e.listenedMs;

                Entry t = tracks.get(e.id);
                if (t == null) {
                    t = copy(e);
                    tracks.put(e.id, t);
                } else {
                    t.plays += e.plays;
                    t.listenedMs += e.listenedMs;
                }
                if (e.artist != null && !e.artist.isEmpty()) {
                    Entry ar = artists.get(e.artist);
                    if (ar == null) {
                        ar = copy(e);
                        ar.name = e.artist;
                        artists.put(e.artist, ar);
                    } else {
                        ar.plays += e.plays;
                        ar.listenedMs += e.listenedMs;
                    }
                }
                if (e.album != null && !e.album.isEmpty()) {
                    Entry al = albums.get(e.album);
                    if (al == null) {
                        al = copy(e);
                        al.name = e.album;
                        albums.put(e.album, al);
                    } else {
                        al.plays += e.plays;
                        al.listenedMs += e.listenedMs;
                    }
                }
            }
        }
        s.topTracks.addAll(tracks.values());
        s.topArtists.addAll(artists.values());
        s.topAlbums.addAll(albums.values());
        Collections.sort(s.topTracks, (a, b) -> Integer.compare(b.plays, a.plays));
        Collections.sort(s.topArtists, (a, b) -> Integer.compare(b.plays, a.plays));
        Collections.sort(s.topAlbums, (a, b) -> Integer.compare(b.plays, a.plays));
        return s;
    }

    /** Seeds test/demo stats synchronously for UI tests. */
    static void seedForTest(Context c, List<Player.Track> demo) {
        synchronized (LOCK) {
            cache = new ArrayList<>();
            String ym = currentYm();
            long now = System.currentTimeMillis();
            for (int i = 0; i < demo.size(); i++) {
                Player.Track t = demo.get(i);
                Entry e = new Entry();
                e.id = t.id;
                e.uri = t.uri;
                e.name = t.name;
                e.artist = t.artist;
                e.album = t.album;
                e.art = t.artSmall != null ? t.artSmall : t.art;
                e.durationMs = t.duration > 0 ? t.duration : 210_000L;
                e.plays = Math.max(2, 18 - i * 3);
                e.listenedMs = e.plays * e.durationMs;
                e.lastPlayedAt = now - i * 60_000L;
                e.ym = ym;
                cache.add(e);
            }
            saveLocked(c);
        }
    }

    private static boolean isSpotify(Entry e) {
        return e.uri != null && e.uri.startsWith("spotify:");
    }

    /** The last Spotify song counted (each song is counted once when it starts playing, as device songs are). */
    private static String lastSpotifyId;

    /** Called on every playback state from Spotify: counts the song once when it is first seen playing. */
    static void spotifyState(Player.Track t, boolean playing) {
        if (t == null || !playing || t.id == null || t.id.startsWith("local:")) return;
        if (t.id.equals(lastSpotifyId)) return;
        lastSpotifyId = t.id;
        recordPlay(Img.appContext, t);
    }

    /** Your own history of one song (all sources), for the song info panel. */
    static final class SongStats {
        int plays;
        long listenedMs;
        /** yyyy-MM of the first month with a play (null: never). */
        String firstYm;
        long lastPlayedAt;
        /** Plays in each of the last 12 months, oldest first; [11] is this month. */
        final int[] months = new int[12];
        /** Its place among your top songs this month / this year (0: not there). */
        int rankMonth, rankYear;
        /** The artist's place among your top artists this month / this year (0: not there). */
        int artistRankMonth, artistRankYear;
        /** Your most played songs by the same artist (all time, up to 5, may include this one). */
        final List<Entry> artistTop = new ArrayList<>();
        /** Plays per song name on the same album (all time), by lower-case name. */
        final Map<String, Integer> albumPlays = new LinkedHashMap<>();
    }

    static SongStats statsFor(Context c, Player.Track t) {
        SongStats st = new SongStats();
        if (t == null || t.id == null) return st;
        String artist = t.artist == null ? "" : t.artist;
        String album = t.album == null ? "" : t.album;
        String curYm = currentYm();
        List<String> last12 = new ArrayList<>();
        java.util.Calendar cal = java.util.Calendar.getInstance();
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM", Locale.US);
        cal.add(java.util.Calendar.MONTH, -11);
        for (int i = 0; i < 12; i++) { last12.add(f.format(cal.getTime())); cal.add(java.util.Calendar.MONTH, 1); }
        Map<String, Entry> byArtist = new LinkedHashMap<>();
        synchronized (LOCK) {
            for (Entry e : loadLocked(c)) {
                if (t.id.equals(e.id)) {
                    st.plays += e.plays;
                    st.listenedMs += e.listenedMs;
                    st.lastPlayedAt = Math.max(st.lastPlayedAt, e.lastPlayedAt);
                    if (e.ym != null && (st.firstYm == null || e.ym.compareTo(st.firstYm) < 0)) st.firstYm = e.ym;
                    int m = last12.indexOf(e.ym);
                    if (m >= 0) st.months[m] += e.plays;
                }
                if (!artist.isEmpty() && artist.equals(e.artist) && e.id != null) {
                    Entry a = byArtist.get(e.id);
                    if (a == null) byArtist.put(e.id, copy(e)); else a.plays += e.plays;
                }
                if (!album.isEmpty() && album.equals(e.album) && e.name != null) {
                    String k = e.name.toLowerCase(Locale.ROOT);
                    Integer n = st.albumPlays.get(k);
                    st.albumPlays.put(k, (n == null ? 0 : n) + e.plays);
                }
            }
        }
        List<Entry> at = new ArrayList<>(byArtist.values());
        Collections.sort(at, (a, b) -> Integer.compare(b.plays, a.plays));
        for (int i = 0; i < Math.min(5, at.size()); i++) st.artistTop.add(at.get(i));
        Summary month = summaryForSource(c, "month", "all"), year = summaryForSource(c, "year", "all");
        st.rankMonth = rankOf(month.topTracks, t.id, true);
        st.rankYear = rankOf(year.topTracks, t.id, true);
        st.artistRankMonth = rankOf(month.topArtists, artist, false);
        st.artistRankYear = rankOf(year.topArtists, artist, false);
        return st;
    }

    private static int rankOf(List<Entry> list, String key, boolean byId) {
        if (key == null || key.isEmpty()) return 0;
        for (int i = 0; i < list.size(); i++) {
            Entry e = list.get(i);
            if (key.equals(byId ? e.id : e.name)) return i + 1;
        }
        return 0;
    }

    private static Entry copy(Entry e) {
        Entry n = new Entry();
        n.id = e.id; n.uri = e.uri; n.name = e.name; n.artist = e.artist;
        n.album = e.album; n.art = e.art; n.durationMs = e.durationMs;
        n.plays = e.plays; n.listenedMs = e.listenedMs; n.lastPlayedAt = e.lastPlayedAt; n.ym = e.ym;
        return n;
    }
}
