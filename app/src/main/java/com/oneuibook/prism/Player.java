package com.oneuibook.prism;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Remote playback state + commands through Spotify Connect (Web API player endpoints). */
public final class Player {
    private Player() {}

    public static final class Track {
        String id, uri, name, artist, album, albumUri, artistUri, art, artSmall;
        long duration;
        /** On-device songs only: track number within the album (0 = none), disc, and when it was added. */
        int trackNo, disc;
        /** Merged multi-disc album: the album name without "Disc N" (null for ordinary albums). */
        String albumGroup;
        long added;
        long albumId = -1;
        /** Songs on the album, from the Web API's album.total_tracks (0 = unknown). */
        int albumTotal;
        /** L1-C2: the recording's ISRC from the Web API's external_ids (null = not given). */
        String isrc;

        static Track from(JSONObject t) {
            if (t == null) return null;
            Track r = new Track();
            r.id = t.optString("id");
            r.uri = t.optString("uri");
            r.name = t.optString("name");
            r.artist = Spotify.artists(t);
            JSONObject al = t.optJSONObject("album");
            if (al == null && t.optJSONObject("show") != null) al = t.optJSONObject("show");
            r.album = al == null ? "" : al.optString("name");
            r.albumUri = al == null ? null : al.optString("uri", null);
            r.albumTotal = al == null ? 0 : al.optInt("total_tracks", 0);
            JSONArray ar = t.optJSONArray("artists");
            r.artistUri = ar != null && ar.length() > 0 ? ar.optJSONObject(0).optString("uri", null) : null;
            r.art = Spotify.image(al != null ? al : t, 600);
            r.artSmall = Spotify.image(al != null ? al : t, 120);
            r.duration = t.optLong("duration_ms", 0);
            JSONObject ext = t.optJSONObject("external_ids");
            String isrc = ext == null ? "" : ext.optString("isrc", "").trim();
            r.isrc = isrc.isEmpty() ? null : isrc;
            return r;
        }
    }

    static Track track;
    static boolean playing, shuffle, liked, hasDevice;
    static String repeat = "off";
    static long progress, stamp;
    static String deviceName, deviceType, deviceId;
    static int volume = -1;

    static Activity activity;
    static final List<Runnable> listeners = new ArrayList<>();
    static final List<Runnable> trackListeners = new ArrayList<>();
    private static boolean polling, fast;
    private static long lastCommand, lastRepeatFix, lastRepeatCmdMs;
    /** When the user last skipped or started a song (the SDK's repeat-one safety net leaves those alone). */
    static long lastUserSkipMs;
    private static String repeatFixTrackId = "";
    private static int repeatFixAttempts;

    private static final Runnable POLL = new Runnable() {
        @Override public void run() {
            if (!polling) return;
            // In-app SpotifyWeb SDK pushes real-time track/position/pause/shuffle/repeat with 0 Web API calls!
            // Keep background polling ultra-light (90s in-app, 15-22s remote) and NEVER poll during 429 cooldown.
            // (user 2026-12-02 "api 호출은 중요한거에만": while the Spotify app's own session names the song shown, it tells
            // of each change (SpotifySession); the API is asked only every five minutes, as a check)
            boolean session = sessionCtl();
            if (!Spotify.isRateLimited()) {
                boolean sdkHasState = SpotifyWeb.active() && track != null;
                long since = SystemClock.elapsedRealtime() - lastRefresh;
                if (session ? since >= 300_000 : (!sdkHasState || since >= 85000)) refresh();
            }
            long nextDelay = session ? 60000 : (SpotifyWeb.active() && track != null) ? 90000 : (fast ? 15000 : 22000);
            Spotify.MAIN.postDelayed(this, nextDelay);
        }
    };

    static void start(Activity a) {
        activity = a;
        SpotifySession.attach(a);
        if (!local()) repeat = wantedRepeat();
        if (polling) return;
        polling = true;
        Spotify.MAIN.post(POLL);
    }

    static void stop() {
        polling = false;
        Spotify.MAIN.removeCallbacks(POLL);
    }

    static void setFast(boolean f) { fast = f; }

    static long position() {
        long p = playing ? progress + (SystemClock.elapsedRealtime() - stamp) : progress;
        if (track != null && track.duration > 0) p = Math.min(p, track.duration);
        return Math.max(0, p);
    }

    static void notifyAll0() { for (Runnable r : new ArrayList<>(listeners)) r.run(); }

    static boolean local() { return LocalMusic.isLocal(track); }

    /** Tracks the active playlist/album URI & display title so Queue can jump straight back to it. */
    static String playingSourceUri, playingSourceTitle;
    /** Songs in the playing source named by {@link #playingSourceTitle} (-1 = unknown). Set wherever the title is. */
    static int playingSourceCount = -1;

    /**
     * Where playback starts from: the list's uri, its name (null: a list with no name of its own, e.g. search results;
     * then the song's album is shown) and its song count (-1: unknown).
     */
    static void setSource(String uri, String title, int count) {
        playingSourceArt = null;
        playingSourceUri = uri;
        playingSourceTitle = title;
        playingSourceCount = title != null && !title.isEmpty() ? count : -1;
    }

    /**
     * Spotify went on past the list playback was started from (user 12-03, "위생인 싱글 틀고 자동재생으로 나온게 오모카게"):
     * Spotify names another context, or the source was an album and the song is from another one. The source's name no
     * longer says what plays.
     */
    static boolean leftSource() {
        if (track == null || local() || AppleMusic.owns()) return false;
        String src = playingSourceUri;
        if (src == null || !src.startsWith("spotify:")) return false;
        // (liked songs: Spotify names the collection in more than one way)
        boolean coll = src.endsWith(":collection") || (contextUri != null && contextUri.contains("collection"));
        if (!coll && contextUri != null && !contextUri.isEmpty() && !contextUri.equals(src)) return true;
        return src.startsWith("spotify:album:") && track.albumUri != null && !track.albumUri.isEmpty() && !src.equals(track.albumUri);
    }

    /** The playing source's own picture (a playlist's cover; null or empty: none known). Set after setSource. */
    static String playingSourceArt;

    /** The source is a playlist (Spotify's or the app's own), not an album: the strip shows the list's own cover. */
    static boolean sourceIsPlaylist() {
        String u = playingSourceUri;
        return u != null && (u.startsWith("spotify:playlist:") || u.startsWith("upl:") || u.contains(":playlist:"))
                && playingSourceTitle != null && !playingSourceTitle.isEmpty();
    }

    /** The first song Spotify has queued after this one (its last /me/player/queue answer), or null. */
    static JSONObject nextQueued() {
        JSONArray q = fetchedQueue();
        return q == null || q.length() == 0 ? null : q.optJSONObject(0);
    }

    /**
     * The song after this one before its own queue is fetched: the last queue's song after this one, when this one was
     * in it (a skip forward, or a song ending). Null when not known.
     */
    static JSONObject nextGuessed() {
        JSONObject n = nextQueued();
        if (n != null) return n;
        JSONArray q = lastQueueObj == null || track == null || track.id == null ? null : lastQueueObj.optJSONArray("queue");
        if (q == null) return null;
        for (int i = 0; i + 1 < q.length() && i < 3; i++) {
            JSONObject o = q.optJSONObject(i);
            if (o != null && track.id.equals(o.optString("id"))) return q.optJSONObject(i + 1);
        }
        return null;
    }

    /** Shown for {@link #leftSource}: "Autoplay", set by the UI in the app's language. */
    static String autoplayLabel = "Autoplay";

    /** What the player says it is playing from: the source's title, else the song's album; Autoplay past the source. */
    static String contextTitle() {
        if (leftSource()) return autoplayLabel;
        if (playingSourceTitle != null && !playingSourceTitle.isEmpty()) return playingSourceTitle;
        return track == null || track.album == null ? "" : track.album;
    }

    /** Songs in {@link #contextTitle()}, or -1 when not known. */
    static int contextCount() {
        if (leftSource()) return -1;
        if (playingSourceTitle != null && !playingSourceTitle.isEmpty()) return playingSourceCount > 0 ? playingSourceCount : -1;
        return track != null && track.albumTotal > 0 ? track.albumTotal : -1;
    }

    private static long lastRefresh;

    static void refresh() {
        if (local()) { LocalMusic.sync(); return; }
        if (AppleMusic.owns()) return;   // the Apple page pushes its state
        if (!Spotify.loggedIn() || Spotify.isRateLimited()) return;
        final long requested = SystemClock.elapsedRealtime();
        // Throttle /me/player polls so rapid UI events never burn through 2026 Dev Mode rolling rate limits
        if (requested - lastRefresh < 4000) return;
        lastRefresh = requested;
        Spotify.get("/me/player?additional_types=track,episode", new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                if (requested < lastCommand) return; // stale response raced an optimistic update
                apply(o);
            }
        });
    }

    static void apply(JSONObject o) {
        if (o == null || o.length() == 0) {
            hasDevice = false;
            if (playing) { progress = position(); playing = false; }
            notifyAll0();
            return;
        }
        hasDevice = true;
        JSONObject item = o.optJSONObject("item");
        Track t = Track.from(item);
        if (t != null && skipFromId != null) {
            // (user 2026-12-01, remote: right after ⏭ / ⏮ the other device still reports the song it left for a moment;
            // that answer would put the old song back on screen. Once it reports another song, the skip is done.)
            if (t.id.equals(skipFromId) && SystemClock.elapsedRealtime() < skipUntil) return;
            skipFromId = null;
        }
        boolean changed = t != null && (track == null || !t.id.equals(track.id));
        boolean wasPlaying = playing;
        long prevPos = position();
        if (t != null) track = t;
        playing = o.optBoolean("is_playing");
        long serverProg = o.optLong("progress_ms", 0);
        // Smooth out poll RTT jitter: if same track is continuously playing and within 1.2s of our local clock, keep local clock smooth
        if (!changed && wasPlaying && playing && Math.abs(serverProg - prevPos) <= 1200L) {
            progress = prevPos;
        } else {
            progress = serverProg;
        }
        stamp = SystemClock.elapsedRealtime();
        shuffle = o.optBoolean("shuffle_state");
        String serverRepeat = o.optString("repeat_state", "off");
        JSONObject ctx = o.optJSONObject("context");
        contextUri = ctx == null ? null : ctx.optString("uri", null);
        JSONObject d = o.optJSONObject("device");
        if (d != null) {
            deviceName = d.optString("name");
            deviceType = d.optString("type");
            deviceId = d.optString("id");
            volume = d.isNull("volume_percent") ? -1 : d.optInt("volume_percent", -1);
        }
        // (after the device: whether the session is here decides whether this app may put its repeat back, below)
        onSpotifyRepeatObserved(serverRepeat);
        // (the song info panel's own history: Spotify songs are counted in Recap too, user 2026-12-01)
        Recap.spotifyState(track, playing);
        if (changed) {
            checkLiked();
            for (Runnable r : new ArrayList<>(trackListeners)) r.run();
        }
        notifyAll0();
    }

    /**
     * The Spotify app's media session is about the song shown, on another device or this phone's Spotify app (not the
     * in-app player, on-device songs or Apple Music): its controls and state stand in for the developer API's.
     */
    static boolean sessionCtl() {
        return track != null && !local() && !AppleMusic.owns() && !SpotifyWeb.active() && SpotifySession.names(track.name);
    }

    /**
     * The Spotify app's session changed: another song ([song]) is looked up once (its id, device and context), a play,
     * pause or seek is taken from the session with no request.
     */
    static void sessionChanged(boolean song) {
        if (local() || AppleMusic.owns() || SpotifyWeb.active()) return;
        if (song) {
            if (track != null && SpotifySession.names(track.name)) return;
            lastRefresh = 0;
            refresh();
            // (the developer API can still name the song left for a moment: once more a little later)
            Spotify.MAIN.postDelayed(() -> { if (track == null || !SpotifySession.names(track.name)) { lastRefresh = 0; refresh(); } }, 2500);
            return;
        }
        if (!sessionCtl()) return;
        long pos = SpotifySession.position();
        if (pos >= 0) { progress = pos; stamp = SystemClock.elapsedRealtime(); }
        playing = SpotifySession.playing();
        notifyAll0();
    }

    private static void optimistic() {
        lastCommand = SystemClock.elapsedRealtime();
        notifyAll0();
    }

    static void toggle() {
        // (the self test looks at whether a play kept playing, user 2026-12-02)
        PlayWatch.pressed(!playing, false);
        if (local()) { LocalMusic.toggle(); return; }
        if (AppleMusic.owns()) { AppleMusic.toggle(); return; }
        if (track == null && !hasDevice) { toast(R.string.nothing_playing); return; }
        progress = position();
        stamp = SystemClock.elapsedRealtime();
        boolean wasPlaying = playing;
        playing = !playing;
        optimistic();
        if (SpotifyWeb.active()) { SpotifyWeb.togglePlay(wasPlaying); FadeTicker.ensure(); return; }
        if (sessionCtl() && (wasPlaying ? SpotifySession.pause() : SpotifySession.play())) return;
        command("PUT", wasPlaying ? "/me/player/pause" : "/me/player/play", null, null);
        followRemote(false);
    }

    static void next() {
        lastUserSkipMs = SystemClock.elapsedRealtime();
        if (AppleMusic.owns()) { AppleMusic.next(); return; }
        if (UnifiedPlaylist.isActive()) { UnifiedPlaylist.next(); return; }
        if (local()) { LocalMusic.next(); return; }
        if (SpotifyWeb.active()) {
            SpotifyWeb.switchTrack(SpotifyWeb::nextTrack);
            progress = 0; stamp = SystemClock.elapsedRealtime(); optimistic();
            return;
        }
        if (sessionCtl() && SpotifySession.next()) {
            remoteSkip(1);
            progress = 0; stamp = SystemClock.elapsedRealtime(); optimistic();
            return;
        }
        SpotifyWeb.switchTrack(() -> command("POST", "/me/player/next", null, null));
        remoteSkip(1);
        progress = 0; stamp = SystemClock.elapsedRealtime(); optimistic(); followRemote(true);
    }

    static void prev() {
        lastUserSkipMs = SystemClock.elapsedRealtime();
        if (UnifiedPlaylist.isActive()) { UnifiedPlaylist.prev(); return; }
        if (local()) { LocalMusic.prev(); return; }
        if (position() > 3000) { seek(0); return; }
        if (AppleMusic.owns()) { AppleMusic.prev(); return; }
        skipBack();
    }

    /**
     * A swipe on the cover to the previous song: always the song before, wherever it is playing (U1 4.4). The previous
     * song's cover comes in as the finger moves, so ⏮'s "past 3 s: from the start" would end on the wrong picture.
     */
    static void prevTrack() {
        if (AppleMusic.owns()) { AppleMusic.prev(); return; }
        if (UnifiedPlaylist.isActive()) { UnifiedPlaylist.prevTrack(); return; }
        if (local()) { LocalMusic.prevTrack(); return; }
        skipBack();
    }

    private static void skipBack() {
        if (SpotifyWeb.active()) {
            SpotifyWeb.switchTrack(SpotifyWeb::prevTrack);
            progress = 0; stamp = SystemClock.elapsedRealtime(); optimistic();
            return;
        }
        if (sessionCtl() && SpotifySession.previous()) {
            remoteSkip(-1);
            progress = 0; stamp = SystemClock.elapsedRealtime(); optimistic();
            return;
        }
        SpotifyWeb.switchTrack(() -> command("POST", "/me/player/previous", null, null));
        remoteSkip(-1);
        progress = 0; stamp = SystemClock.elapsedRealtime(); optimistic(); followRemote(true);
    }

    static void seek(long ms) {
        if (local()) { LocalMusic.seek(ms); return; }
        if (AppleMusic.owns()) { AppleMusic.seek(ms); return; }
        progress = ms;
        stamp = SystemClock.elapsedRealtime();
        optimistic();
        if (SpotifyWeb.active()) { SpotifyWeb.seekTo(ms); return; }
        if (sessionCtl() && SpotifySession.seek(ms)) return;
        command("PUT", "/me/player/seek?position_ms=" + ms, null, null);
    }

    static void toggleShuffle() {
        shuffle = !shuffle;
        optimistic();
        if (UnifiedPlaylist.isActive()) { UnifiedPlaylist.setShuffle(shuffle); return; }
        if (local()) { LocalMusic.setShuffle(shuffle); return; }
        if (AppleMusic.owns()) { AppleMusic.setShuffle(shuffle); return; }
        command("PUT", "/me/player/shuffle?state=" + shuffle, null, null);
    }

    static void cycleRepeat() {
        repeat = "off".equals(repeat) ? "context" : ("context".equals(repeat) ? "track" : "off");
        Spotify.prefs.edit().putString("repeat", repeat).apply();
        lastRepeatCmdMs = SystemClock.elapsedRealtime();
        repeatFixAttempts = 0;
        optimistic();
        if (local()) { LocalMusic.queueChanged(); return; }
        if (AppleMusic.owns()) { AppleMusic.setRepeat(repeat); return; }
        sendRepeatState(repeat, true);
    }

    /** The device Spotify plays on now: the in-app player when it is ready, else the device last reported. */
    static String activeDeviceId() {
        // (user 12-03, "커넥트 이거 자꾸 폰에서 듣다 탭으로 뱉었다 폰으로": the real cause. Listening on the phone, Siren on the
        // tablet saw Spotify's repeat differ from its own pick and put it back naming ITS OWN in-app player as the device;
        // a command naming a device moves the session there, so the music went to the tablet, and the phone's Siren did
        // the same back. The device is the one Spotify reports playing; the in-app player only where none is known.)
        if (deviceId != null && !deviceId.isEmpty()) return deviceId;
        return SpotifyWeb.ready() ? SpotifyWeb.deviceId : deviceId;
    }

    /** Repeat names the device (Prism 9.5 A1A1): without device_id Spotify may answer 404 or set another device. */
    static String repeatPath(String state) {
        String dev = activeDeviceId();
        return "/me/player/repeat?state=" + state + (dev != null && !dev.isEmpty() ? "&device_id=" + Spotify.enc(dev) : "");
    }

    private static boolean repeatOnSpotify() {
        return !local() && !AppleMusic.owns() && Spotify.loggedIn();
    }

    private static void sendRepeatState(String state, boolean retryOn404) {
        if (!repeatOnSpotify()) return;
        Spotify.sendPlay("PUT", repeatPath(state), null, new Spotify.Cb() {
            @Override public void ok(JSONObject o) { }
            @Override public void err(int code, String message) {
                if (!state.equals(wantedRepeat()) || !repeatOnSpotify()) return;
                if (code == 404 && retryOn404) {
                    Spotify.MAIN.postDelayed(() -> {
                        if (state.equals(wantedRepeat()) && repeatOnSpotify() && !Spotify.isRateLimited()) sendRepeatState(state, false);
                    }, 700);
                } else if (code == 404) {
                    recoverNoDevice("PUT", "/me/player/repeat?state=" + state, null, null);
                }
            }
        });
    }

    static void playContext(String contextUri, String offsetUri, Track preview) {
        playContext(contextUri, offsetUri, preview, null, 0);
    }

    /**
     * Starts playback for an album/playlist context, automatically falling back to {@code fallbackUris} if Spotify
     * rejects {@code context_uri} or {@code offset.uri} (e.g. relinked tracks or restricted Connect state).
     */
    static void playContext(String contextUri, String offsetUri, Track preview, List<String> fallbackUris, int fallbackOffset) {
        try {
            JSONObject b = new JSONObject().put("context_uri", contextUri);
            if (offsetUri != null && (offsetUri.startsWith("spotify:track:") || offsetUri.startsWith("spotify:episode:"))) {
                b.put("offset", new JSONObject().put("uri", offsetUri));
            }
            String fallbackBody = null;
            if (fallbackUris != null && !fallbackUris.isEmpty()) {
                JSONArray a = new JSONArray();
                for (String u : fallbackUris) a.put(u);
                fallbackBody = new JSONObject()
                        .put("uris", a)
                        .put("offset", new JSONObject().put("position", Math.max(0, Math.min(fallbackOffset, fallbackUris.size() - 1))))
                        .toString();
            }
            startPlay(b, preview, offsetUri != null ? offsetUri : contextUri, fallbackBody);
        } catch (Exception ignored) {}
    }

    // ---- volume (player-screen volume bar) ----
    private static long lastVolSend;
    private static int pendingVol = -1;

    /**
     * 0..1, or -1 if unknown. This phone (on-device songs, in-app Spotify): the media stream volume.
     * Another Spotify Connect device: that device's volume_percent.
     */
    static float volume01(android.content.Context c) {
        if (onThisPhone()) {
            android.media.AudioManager am = (android.media.AudioManager) c.getSystemService(android.content.Context.AUDIO_SERVICE);
            int max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
            return max <= 0 ? -1 : am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) / (float) max;
        }
        return volume < 0 ? -1 : volume / 100f;
    }

    static void setVolume01(android.content.Context c, float v, boolean done) {
        v = Math.max(0f, Math.min(1f, v));
        if (onThisPhone()) {
            android.media.AudioManager am = (android.media.AudioManager) c.getSystemService(android.content.Context.AUDIO_SERVICE);
            int max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
            am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, Math.round(v * max), 0);
            return;
        }
        // remote device: Web API call, lightly throttled while dragging, always sent on release
        volume = Math.round(v * 100);
        long now = SystemClock.elapsedRealtime();
        if (!done && now - lastVolSend < 100) { pendingVol = volume; return; }
        lastVolSend = now;
        pendingVol = -1;
        Spotify.sendPlay("PUT", "/me/player/volume?volume_percent=" + volume, null, null);
    }

    // ---- what the sound actually comes out of ----
    private static boolean outputWatch;

    /** True when this phone itself produces the audio (an on-device song, or Spotify on Prism's in-app player). */
    static boolean onThisPhone() {
        return local() || AppleMusic.owns() || (SpotifyWeb.ready() && SpotifyWeb.deviceId.equals(deviceId));
    }

    /**
     * Label for the output chip: on this phone → the connected earphones/headset/DAC by name, else "이 휴대전화";
     * on another Spotify Connect device → that device's name.
     */
    /** Test seam: the output's name as if the system reported it (UI tests only; null: the real one). */
    static String outputForTests;

    static String outputName(android.content.Context c) {
        if (outputForTests != null) return outputForTests;
        if (!onThisPhone()) return deviceName == null || deviceName.isEmpty() ? "Spotify" : DeviceNames.label(c, deviceName);
        android.media.AudioManager am = (android.media.AudioManager) c.getSystemService(android.content.Context.AUDIO_SERVICE);
        if (am != null) {
            if (!outputWatch) {
                outputWatch = true;
                // (U1 9: registered for good, so on the application's AudioManager, never an activity's)
                android.media.AudioManager appAm = (android.media.AudioManager) c.getApplicationContext().getSystemService(android.content.Context.AUDIO_SERVICE);
                (appAm != null ? appAm : am).registerAudioDeviceCallback(new android.media.AudioDeviceCallback() {
                    @Override public void onAudioDevicesAdded(android.media.AudioDeviceInfo[] d) { notifyAll0(); }
                    @Override public void onAudioDevicesRemoved(android.media.AudioDeviceInfo[] d) { notifyAll0(); }
                }, Spotify.MAIN);
            }
            android.media.AudioDeviceInfo best = null;
            int bestRank = 0;
            for (android.media.AudioDeviceInfo d : am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)) {
                int r = outputRank(d.getType());
                if (r > bestRank) { bestRank = r; best = d; }
            }
            if (best != null) {
                CharSequence n = best.getProductName();
                String s = n == null ? "" : n.toString().trim();
                // wired jacks report the phone model as product name: call them by what they are
                if (best.getType() == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET
                        || best.getType() == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                        || s.isEmpty() || s.equalsIgnoreCase(android.os.Build.MODEL))
                    s = c.getString(R.string.wired_earphones);
                return s;
            }
        }
        // (user 12-03: the unfolded Fold said "이 기기"; a foldable is a phone, open or shut, only a tablet is "this device")
        boolean foldable = c.getPackageManager().hasSystemFeature("android.hardware.sensor.hinge_angle");
        return c.getString(!foldable && Ui.screenW / Ui.density >= 600 ? R.string.this_device : R.string.this_phone);
    }

    /** Which connected output Android routes media to first (higher wins); 0 = the phone's own speaker. */
    private static int outputRank(int type) {
        switch (type) {
            case android.media.AudioDeviceInfo.TYPE_USB_HEADSET:
            case android.media.AudioDeviceInfo.TYPE_USB_DEVICE: return 5;
            case android.media.AudioDeviceInfo.TYPE_BLE_HEADSET:
            case android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER:
            case android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: return 4;
            case android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES: return 3;
            default: return 0;
        }
    }

    /** The context the current Spotify song plays from (playlist, album, …), from /me/player. */
    static String contextUri;
    /** Preserves the active Spotify playlist/queue so tapping another song in Now Playing never wipes upcoming tracks! */
    static final List<Track> activeQueue = new ArrayList<>();

    /**
     * The song a swipe on the cover brings in ({@code dir} +1 next, -1 previous), when it is known: the device or merged
     * playlist's list, the shown queue list, or (next only) the last queue fetched for this song. Else null.
     */
    static Track neighbor(int dir) {
        if (UnifiedPlaylist.isActive()) return wrapAt(UnifiedPlaylist.fullQueue(), UnifiedPlaylist.currentIndex() + dir);
        if (local()) return wrapAt(LocalMusic.queue, LocalMusic.index + dir);
        if (AppleMusic.owns()) return AppleMusic.neighbor(dir);
        if (track == null || track.id == null) return null;
        for (int i = 0; i < activeQueue.size(); i++) {
            if (!track.id.equals(activeQueue.get(i).id)) continue;
            int j = i + dir;
            if (j >= 0 && j < activeQueue.size()) return activeQueue.get(j);
            break;
        }
        JSONArray q = dir > 0 ? fetchedQueue() : null;
        return q != null && q.length() > 0 ? Track.from(q.optJSONObject(0)) : null;
    }

    /** Known to have nothing that way: no song, an empty device list, or (next, repeat off) an empty fetched queue. */
    static boolean noNeighbor(int dir) {
        if (track == null) return true;
        if (UnifiedPlaylist.isActive()) return false;
        if (local()) return LocalMusic.queue.isEmpty();
        if (AppleMusic.owns()) return AppleMusic.neighbor(dir) == null && "off".equals(repeat);
        JSONArray q = dir > 0 && "off".equals(repeat) ? fetchedQueue() : null;
        return q != null && q.length() == 0;
    }

    /** The "queue" of the last /me/player/queue answer, if it was fetched for the song playing now (else null). */
    private static JSONArray fetchedQueue() {
        if (lastQueueObj == null || lastQueueKey == null || track == null || !lastQueueKey.startsWith(track.id + "|")) return null;
        return lastQueueObj.optJSONArray("queue");
    }

    private static Track wrapAt(List<Track> q, int i) {
        if (q == null || q.isEmpty()) return null;
        return q.get(((i % q.size()) + q.size()) % q.size());
    }

    static void setActiveQueue(List<Track> list) {
        activeQueue.clear();
        if (list != null) {
            for (Track t : list) if (t != null && t.uri != null && !t.uri.isEmpty()) activeQueue.add(t);
        }
    }

    /**
     * Plays the {@code i}-th entry of the currently displayed queue list without losing surrounding/upcoming songs.
     * Passes the full remaining URI slice as fallbackUris so Spotify never falls back to a single-track wipe!
     */
    static void playFromActiveQueue(List<Track> list, int i) {
        if (list == null || i < 0 || i >= list.size()) return;
        Track preview = list.get(i);
        if (preview == null || preview.uri == null || preview.uri.isEmpty()) return;
        if (AppleMusic.owns() && AppleMusic.playQueued(preview)) return;
        setActiveQueue(list);
        lastQueueKey = null;
        lastQueueTime = 0;
        List<String> uris = new ArrayList<>();
        int start = Math.max(0, i - 10);
        int end = Math.min(list.size(), start + 60);
        int offsetPos = 0;
        for (int k = start; k < end; k++) {
            Track x = list.get(k);
            if (x != null && x.uri != null && (x.uri.startsWith("spotify:track:") || x.uri.startsWith("spotify:episode:"))) {
                if (k == i) offsetPos = uris.size();
                uris.add(x.uri);
            }
        }
        String ctx = contextUri;
        if (ctx != null && (ctx.contains(":playlist:") || ctx.contains(":album:"))) {
            playContext(ctx, preview.uri, preview, uris, offsetPos);
            return;
        }
        if (!uris.isEmpty()) playUris(uris, offsetPos, preview);
    }

    /**
     * Plays the {@code i}-th entry of a /me/player/queue list. Preserves upcoming songs as fallbackUris.
     */
    static void playFromQueue(JSONArray q, int i) {
        if (q == null || i < 0 || i >= q.length()) return;
        List<Track> list = new ArrayList<>();
        for (int k = 0; k < q.length(); k++) {
            Track tr = Track.from(q.optJSONObject(k));
            if (tr != null) list.add(tr);
        }
        if (i < list.size()) playFromActiveQueue(list, i);
    }

    static void playUris(List<String> uris, int index, Track preview) {
        try {
            JSONArray a = new JSONArray();
            for (String u : uris) a.put(u);
            JSONObject b = new JSONObject().put("uris", a).put("offset", new JSONObject().put("position", Math.max(0, index)));
            startPlay(b, preview, index >= 0 && index < uris.size() ? uris.get(index) : null, null);
        } catch (Exception ignored) {}
    }

    private static int playSeq;

    private static void startPlay(JSONObject body, Track preview, String openUri, String fallbackBody) {
        final int seq = ++playSeq;
        lastUserSkipMs = SystemClock.elapsedRealtime();
        UnifiedPlaylist.clearActive();
        AppleMusic.yieldToOther();
        final boolean wasPlaying = playing && !local() && !AppleMusic.isApple(track);
        LocalMusic.stopForOther();
        if (body != null && body.has("context_uri")) {
            playingSourceUri = body.optString("context_uri", null);
            contextUri = playingSourceUri;
        }
        boolean changed = false;
        if (preview != null) {
            changed = track == null || !preview.id.equals(track.id);
            track = preview;
            if (changed) { liked = false; for (Runnable r : new ArrayList<>(trackListeners)) r.run(); }
        }
        playing = true;
        progress = 0;
        stamp = SystemClock.elapsedRealtime();
        optimistic();
        PlayWatch.pressed(true, true);
        // play inside Prism (in-app Spotify Connect device) instead of handing off to the Spotify app
        if ((SpotifyWeb.web == null || SpotifyWeb.failed) && activity instanceof MainActivity) ((MainActivity) activity).startSpotifyPlayer();
        SpotifyWeb.activate();
        SpotifyWeb.whenReady(() -> {
            if (seq != playSeq) return;
            String dev = SpotifyWeb.deviceId;
            SpotifyWeb.switchTrack(wasPlaying, () -> commandPlay(seq, "PUT", "/me/player/play?device_id=" + Spotify.enc(dev), body.toString(), openUri, fallbackBody, true, true));
            deviceId = dev;
            later();
        }, () -> {
            if (seq != playSeq) return;
            commandPlay(seq, "PUT", "/me/player/play", body.toString(), openUri, fallbackBody, false, true);
            later();
        });
        // defer secondary metadata call so it never competes with the first play request
        if (changed) Spotify.MAIN.postDelayed(Player::checkLiked, 700);
    }

    // ---- repeat survives track/context changes ----
    static String wantedRepeat() { return Spotify.prefs == null ? "off" : Spotify.prefs.getString("repeat", "off"); }

    /**
     * Spotify resets repeat when a new context starts; re-apply the user's choice, naming the device. (Prism 9.5 A1A1
     * repeat-one fix: before, the re-apply went out 900 ms after the switch, could land before the play and be reset
     * by it, and was then only retried on a song change, which repeat-one never makes.)
     */
    static void applyWantedRepeat() {
        String w = wantedRepeat();
        repeat = w;
        if (!repeatOnSpotify()) return;
        sendRepeatState(w, true);
    }

    /** Spotify (the API or the in-app player) reported its repeat state: put the user's choice back, twice per song at most. */
    static void onSpotifyRepeatObserved(String observedRepeat) {
        if (!repeatOnSpotify()) return;
        // (playing on another device: that device's choice stands; this app shows it and never fights it, see
        // activeDeviceId; only a session playing here gets this app's pick put back)
        if (!onThisPhone()) {
            if (observedRepeat != null && !observedRepeat.isEmpty()) repeat = observedRepeat;
            repeatFixAttempts = 0;
            return;
        }
        String want = wantedRepeat();
        repeat = want;
        String tid = track == null || track.id == null ? "" : track.id;
        if (!tid.equals(repeatFixTrackId)) {
            repeatFixTrackId = tid;
            repeatFixAttempts = 0;
        }
        if (observedRepeat != null && observedRepeat.equals(want)) {
            repeatFixAttempts = 0;
            return;
        }
        if (Spotify.isRateLimited()) return;
        long now = SystemClock.elapsedRealtime();
        if (now - lastRepeatCmdMs > 1800L && now - lastRepeatFix > 4500L && repeatFixAttempts < 2) {
            lastRepeatFix = now;
            repeatFixAttempts++;
            applyWantedRepeat();
        }
    }

    private static void later() {
        // When in-app SpotifyWeb SDK is active, onState() delivers the updated track within ~150ms for 0 API calls
        if (!SpotifyWeb.active()) Spotify.MAIN.postDelayed(Player::refresh, 1500);
    }

    /**
     * User 2026-12-01 ("spotify connect 리모컨 쓸때 반응이 한박자씩 늦네": the tablet playing, ⏭ on the phone, the tablet
     * moved on but the phone showed the old song until the next pause): playing on another device there is no SDK state,
     * only /me/player, and the one look 1.5 s after a command was dropped by the 4 s poll throttle or came before the
     * other device had moved. After a command it looks again a few times, past the throttle, until the change shows
     * (a skip: until another song is reported; play / pause: twice).
     */
    static final long[] FOLLOW_SKIP_MS = {500, 1300, 2600, 4500}, FOLLOW_TOGGLE_MS = {600, 2000};
    /** How long after ⏭ / ⏮ an answer still naming the song left is taken as not caught up yet. */
    static final long SKIP_GRACE_MS = 4000;
    /** The song ⏭ / ⏮ left on the remote (null: none waiting), and until when its answers are ignored. */
    static String skipFromId;
    static long skipUntil;
    private static int followSeq;

    private static void followRemote(boolean skip) {
        if (SpotifyWeb.active() || local()) return;
        final int seq = ++followSeq;
        for (long d : skip ? FOLLOW_SKIP_MS : FOLLOW_TOGGLE_MS) {
            Spotify.MAIN.postDelayed(() -> {
                if (seq != followSeq) return;
                if (skip && skipFromId == null) return;   // the other device has moved on already
                lastRefresh = 0;
                refresh();
            }, d);
        }
    }

    /**
     * ⏭ / ⏮ on the remote: the song it goes to is shown at once when it is known for sure (the queue Spotify gave for
     * this song, or the list in order when not shuffling); the answers that still name the song left are ignored for
     * {@link #SKIP_GRACE_MS}.
     */
    static void remoteSkip(int dir) {
        String from = track == null ? null : track.id;
        if (from == null) return;
        skipFromId = from;
        skipUntil = SystemClock.elapsedRealtime() + SKIP_GRACE_MS;
        Track to = null;
        if (dir > 0 && shuffle) {
            JSONArray q = fetchedQueue();
            to = q != null && q.length() > 0 ? Track.from(q.optJSONObject(0)) : null;
        } else if (!shuffle) {
            to = neighbor(dir);
        }
        if (to == null || to.id == null || to.id.isEmpty() || to.id.equals(from)) return;
        track = to;
        // (user 2026-12-02, "곡이 아직 시작 안했는데 가사가 중간에 가있음"): the song's listeners (the lyrics) read the
        // position at once; the song left's position put the new song's lyrics in its middle until the caller reset it
        progress = 0;
        stamp = SystemClock.elapsedRealtime();
        checkLiked();
        for (Runnable r : new ArrayList<>(trackListeners)) r.run();
    }

    /** Forces an immediate /me/player sync, bypassing throttle and optimistic guard, so cover never gets stuck on a failed switch. */
    private static void refreshForce() {
        lastRefresh = 0;
        lastCommand = 0;
        refresh();
    }

    /** Strips any existing device_id query param so recovery never appends duplicate device_id=...&device_id=... */
    static String stripDeviceId(String path) {
        if (path == null) return "/me/player/play";
        int q = path.indexOf('?');
        if (q < 0) return path;
        String base = path.substring(0, q);
        String[] parts = path.substring(q + 1).split("&");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty() || p.startsWith("device_id=")) continue;
            if (sb.length() > 0) sb.append('&');
            sb.append(p);
        }
        return sb.length() == 0 ? base : (base + "?" + sb);
    }

    /** High-priority playback command on the dedicated PLAY_IO lane, with URI-list, single-track & device recovery fallbacks. */
    private static void commandPlay(int seq, String method, String path, String body, String openUri, String fallbackBody, boolean allowFastRetry, boolean allowSingleFallback) {
        if (!Spotify.loggedIn()) { toast(R.string.login_needed); return; }
        Spotify.sendPlay(method, path, body, new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                // the play is in: now put repeat back (sent earlier, the play itself could reset it)
                if (seq == playSeq && !"off".equals(wantedRepeat())) {
                    Spotify.MAIN.postDelayed(() -> { if (seq == playSeq && repeatOnSpotify()) applyWantedRepeat(); }, 250);
                }
            }
            @Override public void err(int code, String message) {
                if (seq != playSeq) return;
                if (code == 404) {
                    if (allowFastRetry && SpotifyWeb.ready() && path.contains("device_id=")) {
                        Spotify.MAIN.postDelayed(() -> {
                            if (seq == playSeq) commandPlay(seq, method, path, body, openUri, fallbackBody, false, allowSingleFallback);
                        }, 250);
                    } else if (fallbackBody != null) {
                        // A 404 on context_uri + offset.uri can mean the track isn't matched inside the context: retry with explicit URIs
                        String retryPath = SpotifyWeb.ready() ? ("/me/player/play?device_id=" + Spotify.enc(SpotifyWeb.deviceId)) : "/me/player/play";
                        commandPlay(seq, method, retryPath, fallbackBody, openUri, null, false, allowSingleFallback);
                    } else {
                        recoverNoDevice(method, path, body, openUri);
                    }
                } else if (code == 403 && (!Spotify.isPremium() || String.valueOf(message).toLowerCase().contains("premium"))) {
                    SpotifyWeb.restoreVolume();
                    toast(R.string.premium_needed);
                    refreshForce();
                } else if (code == 401) {
                    SpotifyWeb.restoreVolume();
                    toast(R.string.login_needed);
                    refreshForce();
                } else if (fallbackBody != null) {
                    // Context playback rejected (400/403/5xx): fall back seamlessly to the loaded track URI list!
                    String retryPath = SpotifyWeb.ready() ? ("/me/player/play?device_id=" + Spotify.enc(SpotifyWeb.deviceId)) : "/me/player/play";
                    commandPlay(seq, method, retryPath, fallbackBody, openUri, null, false, allowSingleFallback);
                } else if (allowSingleFallback && openUri != null && (openUri.startsWith("spotify:track:") || openUri.startsWith("spotify:episode:"))) {
                    // Fallback: if a multi-track uris payload was rejected, retry playing just the tapped track
                    try {
                        String singleBody = new JSONObject().put("uris", new JSONArray().put(openUri)).toString();
                        String retryPath = SpotifyWeb.ready() ? ("/me/player/play?device_id=" + Spotify.enc(SpotifyWeb.deviceId)) : "/me/player/play";
                        commandPlay(seq, method, retryPath, singleBody, openUri, null, false, false);
                    } catch (Exception ignored) {
                        SpotifyWeb.restoreVolume();
                        refreshForce();
                    }
                } else {
                    SpotifyWeb.restoreVolume();
                    if (activity != null) {
                        Toast.makeText(activity, activity.getString(R.string.playback_failed_code, code > 0 ? String.valueOf(code) : "net"), Toast.LENGTH_SHORT).show();
                    }
                    refreshForce();
                }
            }
        });
    }

    /** Sends a player command; recovers from "no active device" by transferring or launching Spotify. */
    private static void command(String method, String path, String body, String openUri) {
        if (!Spotify.loggedIn()) { toast(R.string.login_needed); return; }
        Spotify.sendPlay(method, path, body, new Spotify.Cb() {
            @Override public void ok(JSONObject o) { }
            @Override public void err(int code, String message) {
                if (code == 404) {
                    recoverNoDevice(method, path, body, openUri);
                } else if (code == 403 && (!Spotify.isPremium() || String.valueOf(message).toLowerCase().contains("premium"))) {
                    toast(R.string.premium_needed);
                    refresh();
                } else if (code == 401) {
                    toast(R.string.login_needed);
                } else {
                    refresh();
                }
            }
        });
    }

    private static void recoverNoDevice(String method, String path, String body, String openUri) {
        final String cleanPath = stripDeviceId(path);
        Spotify.getPlay("/me/player/devices", new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                JSONArray ds = o.optJSONArray("devices");
                JSONObject pick = null;
                if (SpotifyWeb.ready()) {
                    // Prefer the in-app player if Spotify actually sees it in /devices, else pick any active non-restricted device
                    if (ds != null) {
                        for (int i = 0; i < ds.length(); i++) {
                            JSONObject d = ds.optJSONObject(i);
                            if (d != null && SpotifyWeb.deviceId.equals(d.optString("id"))) { pick = d; break; }
                        }
                    }
                    if (pick == null) {
                        try { pick = new JSONObject().put("id", SpotifyWeb.deviceId); } catch (Exception ignored) {}
                    }
                }
                if (pick == null && ds != null) {
                    for (int i = 0; i < ds.length(); i++) {
                        JSONObject d = ds.optJSONObject(i);
                        if (d == null || d.optBoolean("is_restricted")) continue;
                        if (pick == null || d.optBoolean("is_active") || "Smartphone".equalsIgnoreCase(d.optString("type"))) pick = d;
                    }
                }
                if (pick != null) {
                    String id = pick.optString("id");
                    String sep = cleanPath.contains("?") ? "&" : "?";
                    Spotify.sendPlay(method, cleanPath + sep + "device_id=" + Spotify.enc(id), body, new Spotify.Cb() {
                        @Override public void ok(JSONObject r) { later(); }
                        @Override public void err(int c, String m) {
                            if (activity != null) Toast.makeText(activity, activity.getString(R.string.playback_failed_code, c > 0 ? String.valueOf(c) : "net"), Toast.LENGTH_SHORT).show();
                            refresh();
                        }
                    });
                } else {
                    // no Spotify app needed: wait for the in-app player instead of launching Spotify
                    toast(SpotifyWeb.failed ? R.string.prism_player_failed : R.string.prism_player_starting);
                    SpotifyWeb.whenReady(() -> {
                        String sep = cleanPath.contains("?") ? "&" : "?";
                        Spotify.sendPlay(method, cleanPath + sep + "device_id=" + Spotify.enc(SpotifyWeb.deviceId), body, new Spotify.Cb() {
                            @Override public void ok(JSONObject r) { later(); }
                        });
                    }, () -> {});
                }
            }
            @Override public void err(int code, String message) {
                if (activity != null) Toast.makeText(activity, activity.getString(R.string.playback_failed_code, code > 0 ? String.valueOf(code) : "net"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    static void openInSpotify(String uri) {
        if (activity == null) return;
        if (uri == null) uri = "spotify:";
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
            i.putExtra(Intent.EXTRA_REFERRER, Uri.parse("android-app://" + activity.getPackageName()));
            i.setPackage("com.spotify.music");
            activity.startActivity(i);
        } catch (ActivityNotFoundException e) {
            String web = "https://open.spotify.com/";
            String[] parts = uri.split(":");
            if (parts.length >= 3) web += parts[1] + "/" + parts[2];
            try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(web))); } catch (Exception ignored) {}
        }
    }

    /**
     * The Connect devices, asked on a tap (user 2026-12-02 "커넥트 눌러도 이래": under Spotify's request limit it only said
     * "check your connection"). The last list that came is kept; while Spotify refuses with its limit, that list is shown
     * with a note, or the note says how long the limit lasts.
     */
    static void devices(Spotify.Cb cb) {
        Spotify.getPlay("/me/player/devices", new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                try { if (Spotify.prefs != null && o.optJSONArray("devices") != null) Spotify.prefs.edit().putString("last_devices", o.toString()).apply(); } catch (Exception ignored) {}
                if (cb != null) cb.ok(withoutSpotifyApps(o));
            }
            @Override public void err(int c, String m) {
                if (c == 429) {
                    JSONObject last = null;
                    try { String s = Spotify.prefs == null ? null : Spotify.prefs.getString("last_devices", null); if (s != null) last = new JSONObject(s); } catch (Exception ignored) {}
                    if (last != null) {
                        try {
                            // (which one plays now is not known: none is marked)
                            JSONArray ds = last.optJSONArray("devices");
                            if (ds != null) for (int i = 0; i < ds.length(); i++) { JSONObject d = ds.optJSONObject(i); if (d != null) d.put("is_active", false); }
                        } catch (Exception ignored) {}
                        toast(R.string.devices_limit_last);
                        if (cb != null) cb.ok(withoutSpotifyApps(last));
                        return;
                    }
                }
                if (cb != null) cb.err(c, m);
            }
        });
    }

    /**
     * The device list without the official Spotify app on phones and tablets (user 12-03): a phone or tablet that is not a
     * Siren player ("Siren (…)") is left out, unless it is the one playing now, so where the sound is stays visible.
     * Computers, speakers, TVs and the rest stay.
     */
    static JSONObject withoutSpotifyApps(JSONObject o) {
        JSONArray ds = o == null ? null : o.optJSONArray("devices");
        if (ds == null) return o;
        try {
            JSONArray kept = new JSONArray();
            for (int i = 0; i < ds.length(); i++) {
                JSONObject d = ds.optJSONObject(i);
                if (d == null) continue;
                String type = d.optString("type"), name = d.optString("name");
                boolean handheld = "Smartphone".equalsIgnoreCase(type) || "Tablet".equalsIgnoreCase(type);
                if (handheld && !name.startsWith("Siren") && !d.optBoolean("is_active")) continue;
                kept.put(d);
            }
            JSONObject r = new JSONObject(o.toString());
            r.put("devices", kept);
            return r;
        } catch (Exception e) { return o; }
    }

    /** What a failed device list or device change says: Spotify's request limit by name, otherwise the usual message. */
    static void deviceFailed(int code) {
        if (activity == null) return;
        if (code == 429) {
            long h = Math.max(1, Math.round(Math.max(Spotify.rateLimitLeftMs(), Spotify.playCooldownUntil - System.currentTimeMillis()) / 3_600_000.0));
            Toast.makeText(activity, Spotify.lastRateQuota ? activity.getString(R.string.devices_limit_hours, (int) h) : activity.getString(R.string.devices_limit), Toast.LENGTH_LONG).show();
        } else toast(R.string.load_failed);
    }

    static void transfer(String id) { transfer(id, null); }

    /**
     * Playback to device {@code id} (named {@code name}). Once Spotify takes it, the player names that device at once
     * (user 12-03: sent to the Tab, the strip still said "이 휴대폰" until the next state came, which could be long under
     * the request limit or never while this phone's own player still reported itself).
     */
    static void transfer(String id, String name) {
        try {
            JSONObject b = new JSONObject().put("device_ids", new JSONArray().put(id)).put("play", playing);
            Spotify.send("PUT", "/me/player", b.toString(), new Spotify.Cb() {
                @Override public void ok(JSONObject o) {
                    if (id != null && !id.isEmpty()) {
                        deviceId = id;
                        if (name != null) deviceName = name;
                        notifyAll0();
                    }
                    later();
                }
                @Override public void err(int c, String m) { if (c == 429) deviceFailed(c); else toast(R.string.playback_failed); }
            });
        } catch (Exception ignored) {}
    }

    static final java.util.Map<String, Boolean> LIKED_CACHE = java.util.Collections.synchronizedMap(new java.util.HashMap<>());
    private static String lastQueueKey;
    private static long lastQueueTime;
    private static JSONObject lastQueueObj;

    static void queue(Spotify.Cb cb) {
        if (AppleMusic.owns()) { JSONObject aq = AppleMusic.queueJson(); if (cb != null) Spotify.MAIN.post(() -> cb.ok(aq)); return; }
        String key = (track == null ? "" : track.id) + "|" + shuffle + "|" + repeat;
        long now = SystemClock.elapsedRealtime();
        if (lastQueueObj != null && key.equals(lastQueueKey) && (now - lastQueueTime < 12000L || Spotify.isRateLimited())) {
            if (cb != null) Spotify.MAIN.post(() -> cb.ok(lastQueueObj));
            return;
        }
        Spotify.get("/me/player/queue", new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                lastQueueKey = key;
                lastQueueTime = SystemClock.elapsedRealtime();
                lastQueueObj = o;
                if (cb != null) cb.ok(o);
            }
            @Override public void err(int code, String message) {
                if (lastQueueObj != null) { if (cb != null) cb.ok(lastQueueObj); return; }
                // (user 12-03, "이거 안뜨는거": with Spotify's daily quota used up /me/player/queue is not asked and the
                // "continue playing" list said it could not load; the songs after this one in the playlist or album it
                // plays from stand in (from the cache or the web player, as the playlist page gets them))
                contextQueue(cb, code, message);
            }
        });
    }

    /** The songs after the playing one in its playlist or album, shaped as a /me/player/queue answer; else cb.err. */
    static void contextQueue(Spotify.Cb cb, int code, String message) {
        String ctx = contextUri;
        Track now = track;
        String[] p = ctx == null ? new String[0] : ctx.split(":");
        boolean pl = p.length == 3 && "playlist".equals(p[1]), al = p.length == 3 && "album".equals(p[1]);
        if (now == null || !(pl || al)) { if (cb != null) cb.err(code, message); return; }
        Spotify.get((pl ? "/playlists/" : "/albums/") + p[2], new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                JSONObject t = o == null ? null : o.optJSONObject("items");
                if (t == null && o != null) t = o.optJSONObject("tracks");
                JSONArray a = t == null ? null : t.optJSONArray("items");
                JSONArray q = new JSONArray();
                boolean after = false;
                for (int i = 0; a != null && i < a.length() && q.length() < 35; i++) {
                    JSONObject e = a.optJSONObject(i);
                    if (e == null) continue;
                    JSONObject tr = e.optJSONObject("track");
                    if (tr == null) tr = e.optJSONObject("item");
                    if (tr == null) tr = e;
                    if (al && tr.optJSONObject("album") == null && o != null) {
                        try { tr.put("album", new JSONObject().put("name", o.optString("name")).put("uri", o.optString("uri"))
                                .put("images", o.optJSONArray("images"))); } catch (Exception ignored) { }
                    }
                    if (after) q.put(tr);
                    else if (sameSong(tr, now)) after = true;
                }
                if (q.length() == 0) { if (cb != null) cb.err(code, message); return; }
                JSONObject r = new JSONObject();
                try { r.put("queue", q); } catch (Exception ignored) { }
                if (cb != null) cb.ok(r);
            }
            @Override public void err(int c, String e) { if (cb != null) cb.err(code, message); }
        });
    }

    private static boolean sameSong(JSONObject tr, Track t) {
        String id = tr.optString("id"), uri = tr.optString("uri");
        if (t.id != null && !t.id.isEmpty() && t.id.equals(id)) return true;
        if (t.uri != null && !t.uri.isEmpty() && t.uri.equals(uri)) return true;
        return t.name != null && !t.name.isEmpty() && t.name.equals(tr.optString("name"));
    }

    private static volatile int likedEndpointMode; // 0 = unknown, 1 = /me/library/contains, 2 = /me/tracks/contains

    static void checkLiked() {
        if (local()) return;
        if (AppleMusic.isApple(track)) { if (AppleMusic.owns()) AppleMusic.checkLoved(); return; }
        if (track == null || track.id == null) return;
        final String id = track.id;
        Boolean cached = LIKED_CACHE.get(id);
        // (a like still waiting for Spotify's limit counts as done)
        Boolean pend = pendingLike(id);
        if (pend != null) cached = pend;
        if (cached != null) {
            liked = cached;
            notifyAll0();
            return;
        }
        if (Spotify.isRateLimited()) return;
        final String p1 = "/me/library/contains?uris=" + Spotify.enc("spotify:track:" + id);
        final String p2 = "/me/tracks/contains?ids=" + id;
        Spotify.IO.execute(() -> {
            String[] order = likedEndpointMode == 2 ? new String[]{p2} : (likedEndpointMode == 1 ? new String[]{p1} : new String[]{p1, p2});
            for (String p : order) {
                try {
                    JSONObject o = Spotify.call("GET", p, null);
                    JSONArray a = o.optJSONArray("items");
                    if (a != null && a.length() > 0) {
                        likedEndpointMode = p.startsWith("/me/library") ? 1 : 2;
                        boolean val = a.optBoolean(0);
                        LIKED_CACHE.put(id, val);
                        Spotify.MAIN.post(() -> {
                            if (track != null && id.equals(track.id)) {
                                liked = val;
                                notifyAll0();
                            }
                        });
                        return;
                    }
                } catch (Spotify.ApiError ae) {
                    if (ae.code == 429) return;
                } catch (Exception ignored) {}
            }
        });
    }

    static void toggleLike() {
        if (track == null || local()) return;
        if (AppleMusic.isApple(track)) { if (AppleMusic.owns()) AppleMusic.toggleLove(); return; }
        final boolean now = !liked;
        liked = now;
        if (track.id != null) LIKED_CACHE.put(track.id, now);
        notifyAll0();
        final String id = track.id;
        // (user 2026-12-02, "좋아요 누르니까 이러네": with the developer app's request limit used up the like failed and
        // was taken back with "문제가 생겼어요"; it stays, is kept, and goes to Spotify once the limit lifts)
        // (and a newer tap on a song whose like is still waiting joins the wait, in order)
        if (Spotify.isRateLimited() || pendingLike(id) != null) { queueLike(id, now, Spotify.isRateLimited()); return; }
        Spotify.IO.execute(() -> {
            String m = now ? "PUT" : "DELETE";
            try {
                Spotify.call(m, "/me/library?uris=" + Spotify.enc("spotify:track:" + id), null);
                Spotify.invalidateUserCache();
            } catch (Spotify.ApiError ae) {
                if (ae.code == 429) {
                    Spotify.MAIN.post(() -> queueLike(id, now, true));
                    return;
                }
                try {
                    Spotify.call(m, "/me/tracks?ids=" + id, null);
                    Spotify.invalidateUserCache();
                } catch (Exception e2) {
                    Spotify.MAIN.post(() -> { liked = !now; LIKED_CACHE.put(id, !now); notifyAll0(); toast(R.string.action_failed); });
                }
            } catch (Exception e) {
                try {
                    Spotify.call(m, "/me/tracks?ids=" + id, null);
                    Spotify.invalidateUserCache();
                } catch (Exception e2) {
                    Spotify.MAIN.post(() -> { liked = !now; LIKED_CACHE.put(id, !now); notifyAll0(); toast(R.string.action_failed); });
                }
            }
        });
    }

    // ---- likes waiting for Spotify's request limit (user 2026-12-02, "좋아요 누르니까 이러네") ----

    private static final String PREF_PENDING_LIKES = "pending_likes";
    private static boolean flushScheduled;

    /** The like waiting for {@code id} (true like, false unlike), or null. */
    static Boolean pendingLike(String id) {
        if (id == null || Spotify.prefs == null) return null;
        try {
            JSONObject o = new JSONObject(Spotify.prefs.getString(PREF_PENDING_LIKES, "{}"));
            return o.has(id) ? o.optBoolean(id) : null;
        } catch (Exception e) { return null; }
    }

    /** Keeps {@code id}'s like ({@code now}) to send later, says so, and sends it once the limit lifts. */
    static void queueLike(String id, boolean now, boolean tell) {
        if (id == null || Spotify.prefs == null) return;
        try {
            JSONObject o = new JSONObject(Spotify.prefs.getString(PREF_PENDING_LIKES, "{}"));
            o.put(id, now);
            Spotify.prefs.edit().putString(PREF_PENDING_LIKES, o.toString()).apply();
        } catch (Exception ignored) {}
        LIKED_CACHE.put(id, now);
        if (track != null && id.equals(track.id) && liked != now) { liked = now; notifyAll0(); }
        if (tell && activity != null) {
            long h = Math.max(1, Math.round(Spotify.rateLimitLeftMs() / 3_600_000.0));
            Toast.makeText(activity, Spotify.rateLimitLeftMs() > 60 * 60_000L ? activity.getString(R.string.like_queued_hours, h)
                    : activity.getString(R.string.like_queued), Toast.LENGTH_LONG).show();
        }
        scheduleLikeFlush();
    }

    /** Sends the waiting likes after the limit (at once when there is none); called at start too. */
    static void scheduleLikeFlush() {
        if (flushScheduled || Spotify.prefs == null) return;
        String js = Spotify.prefs.getString(PREF_PENDING_LIKES, "{}");
        if (js.equals("{}")) return;
        flushScheduled = true;
        Spotify.MAIN.postDelayed(() -> { flushScheduled = false; flushLikes(); }, Spotify.rateLimitLeftMs() + 2_000L);
    }

    private static void flushLikes() {
        if (Spotify.prefs == null) return;
        if (Spotify.isRateLimited()) { scheduleLikeFlush(); return; }
        final JSONObject o;
        try { o = new JSONObject(Spotify.prefs.getString(PREF_PENDING_LIKES, "{}")); } catch (Exception e) { return; }
        Spotify.IO.execute(() -> {
            java.util.Iterator<String> it = o.keys();
            List<String> done = new ArrayList<>();
            boolean limited = false;
            while (it.hasNext()) {
                String id = it.next();
                boolean now = o.optBoolean(id);
                try {
                    Spotify.call(now ? "PUT" : "DELETE", "/me/library?uris=" + Spotify.enc("spotify:track:" + id), null);
                    done.add(id);
                } catch (Spotify.ApiError ae) {
                    if (ae.code == 429) { limited = true; break; }
                    try { Spotify.call(now ? "PUT" : "DELETE", "/me/tracks?ids=" + id, null); done.add(id); } catch (Exception ignored) {}
                } catch (Exception e) {
                    try { Spotify.call(now ? "PUT" : "DELETE", "/me/tracks?ids=" + id, null); done.add(id); } catch (Exception ignored) {}
                }
            }
            final boolean again = limited;
            Spotify.MAIN.post(() -> {
                try {
                    JSONObject cur = new JSONObject(Spotify.prefs.getString(PREF_PENDING_LIKES, "{}"));
                    // (only what was sent as it is now: a like changed again meanwhile stays waiting)
                    for (String id : done) if (cur.has(id) && cur.optBoolean(id) == o.optBoolean(id)) cur.remove(id);
                    Spotify.prefs.edit().putString(PREF_PENDING_LIKES, cur.toString()).apply();
                } catch (Exception ignored) {}
                if (!done.isEmpty()) Spotify.invalidateUserCache();
                if (again) scheduleLikeFlush();
            });
        });
    }

    static void toast(int res) {
        if (activity != null) Toast.makeText(activity, res, Toast.LENGTH_SHORT).show();
    }
}
