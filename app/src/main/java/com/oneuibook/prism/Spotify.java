package com.oneuibook.prism;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

/**
 * Spotify Web API client using Authorization Code + PKCE (no client secret on device).
 * The user registers their own app on developer.spotify.com and enters its Client ID in Settings.
 */
final class Spotify {
    private Spotify() {}

    static final String REDIRECT = BuildConfig.REDIRECT_SCHEME + "://callback";
    static final String SCOPES = "user-read-private user-read-email user-read-playback-state user-modify-playback-state "
            + "user-read-currently-playing user-read-recently-played user-top-read user-library-read user-library-modify "
            + "playlist-read-private playlist-read-collaborative playlist-modify-public playlist-modify-private "
            + "ugc-image-upload user-follow-read user-follow-modify streaming user-read-playback-position";
    static final String API = "https://api.spotify.com/v1";

    static final ExecutorService IO = Executors.newFixedThreadPool(10);
    /** Dedicated lane for playback commands so home/explore/probe traffic never delays first play. */
    static final ExecutorService PLAY_IO = Executors.newSingleThreadExecutor();
    /** Separate lane for external third-party calls (Bandsintown) so they never block Spotify API IO. */
    private static final ExecutorService EVENT_IO = Executors.newFixedThreadPool(2);
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    static SharedPreferences prefs;

    // cached profile
    static String userName, userImage, product, country;

    interface Cb {
        void ok(JSONObject o);
        default void err(int code, String message) {}
    }

    static final class ApiError extends Exception {
        final int code;
        final String reason;
        ApiError(int code, String msg, String reason) { super(msg); this.code = code; this.reason = reason; }
    }

    private static boolean pruneQueued;

    static void init(SharedPreferences p) {
        prefs = p;
        userName = p.getString("user_name", null);
        userImage = p.getString("user_image", null);
        product = p.getString("user_product", null);
        country = p.getString("user_country", null);
        long savedCool = p.getLong("rate_cooldown_until", 0L);
        if (savedCool > System.currentTimeMillis()) { cooldownUntil = savedCool; lastRateQuota = p.getBoolean("rate_quota", false); }
        // (saved answers now live for weeks: trimmed once a start, some seconds in, off the main thread)
        if (!pruneQueued) { pruneQueued = true; MAIN.postDelayed(() -> IO.execute(Spotify::pruneDiskCache), 20_000); }
        // 9.5.12 migration: clear playlists that earlier builds mistakenly blacklisted during 429 / limit=100 errors
        if (!p.getBoolean("unblock_playlists_9512", false)) {
            p.edit().remove("blocked_playlists").putBoolean("unblock_playlists_9512", true).apply();
        }
        // 0.9.80-0.9.81 had up to five developer apps on one account; removed (user 2026-12-02: the daily quota is the
        // account's, not each app's). Their Client IDs, sign-ins, waits and roles go once.
        if (!p.getBoolean("extra_apps_removed", false)) {
            SharedPreferences.Editor e = p.edit();
            for (String k : p.getAll().keySet()) {
                if (k.matches("(client_id|refresh_token|access_token|expires_at|granted_scope|rate_cool|rate_quota)_[1-4]")
                        || k.matches("spotify_role_[0-9]")) e.remove(k);
            }
            e.putBoolean("extra_apps_removed", true).apply();
        }
        // (likes kept while the request limit was used up go out once it lifts, user 2026-12-02)
        Player.scheduleLikeFlush();
    }

    static String clientId() { return prefs.getString("client_id", "").trim(); }
    static boolean configured() { return clientId().length() > 0; }
    static boolean hasScope(String s) { return (" " + prefs.getString("granted_scope", "") + " ").contains(" " + s + " "); }

    static boolean loggedIn() { return SecureVault.has(prefs, "refresh_token"); }

    static void login(Activity a) {
        String verifier = random(64);
        String state = random(16);
        SecureVault.put(prefs, "pkce_verifier", verifier);
        prefs.edit().putString("pkce_state", state).apply();
        String url = "https://accounts.spotify.com/authorize?response_type=code"
                + "&client_id=" + enc(clientId())
                + "&scope=" + enc(SCOPES)
                + "&redirect_uri=" + enc(REDIRECT)
                + "&state=" + enc(state)
                + "&code_challenge_method=S256"
                + "&code_challenge=" + enc(challenge(verifier));
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        a.startActivity(i);
    }

    /**
     * A different Client ID (user 2026-12-02: each friend uses their own developer app, so each has their own request quota).
     * The sign-in belongs to the old app (its refresh token is refused for another Client ID) and so does Spotify's wait,
     * so both are dropped; the saved catalog answers stay. Returns true when it was signed in (sign in again).
     */
    static boolean switchClient(String newId) {
        String old = clientId();
        String v = newId == null ? "" : newId.trim();
        if (v.equals(old)) return false;
        boolean wasIn = loggedIn();
        SecureVault.remove(prefs, "access_token");
        SecureVault.remove(prefs, "refresh_token");
        prefs.edit().putString("client_id", v).remove("expires_at").remove("granted_scope")
                .remove("pkce_verifier").remove("pkce_state").remove("rate_cooldown_until").apply();
        cooldownUntil = 0;
        playCooldownUntil = 0;
        lastRateReason = "";
        lastRateQuota = false;
        return wasIn;
    }

    static void logout() {
        prefs.edit().remove("access_token").remove("refresh_token").remove("expires_at")
                .remove("pkce_verifier").remove("pkce_state")
                .remove("user_id").remove("user_name").remove("user_image").remove("user_product").remove("user_country").apply();
        userName = userImage = product = country = null;
        clearAllCache();
    }

    static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    static boolean isAllowedApiUrl(String url) {
        return url != null && url.startsWith("https://api.spotify.com/");
    }

    /** Handles sirenmusic://callback?code=…&state=… (scheme from BuildConfig.REDIRECT_SCHEME) */
    static void handleRedirect(Uri uri, Runnable done, java.util.function.Consumer<String> fail) {
        String err = uri.getQueryParameter("error");
        String expectedState = prefs.getString("pkce_state", null);
        String verifier = SecureVault.get(prefs, "pkce_verifier");
        // Immediately consume one-time PKCE state/verifier to prevent replay attacks
        prefs.edit().remove("pkce_verifier").remove("pkce_state").apply();
        if (err != null) { fail.accept(err); return; }
        String code = uri.getQueryParameter("code");
        String state = uri.getQueryParameter("state");
        if (code == null || state == null || verifier == null || verifier.isEmpty() || !constantTimeEquals(state, expectedState)) {
            fail.accept("state mismatch");
            return;
        }
        final String fv = verifier;
        IO.execute(() -> {
            try {
                String body = "grant_type=authorization_code&code=" + enc(code) + "&redirect_uri=" + enc(REDIRECT)
                        + "&client_id=" + enc(clientId()) + "&code_verifier=" + enc(fv);
                JSONObject t = tokenRequest(body);
                storeToken(t);
                // (2026-12-01, "Spotify 로그인 실패: rate limited" with home left on the local layout: the token was already
                // stored but a rate-limit wait on /me failed the whole login, so the pages were never rebuilt for Spotify.
                // The profile is only a name and a picture: signed in either way, it loads again on a later call.)
                try { loadProfileSync(); } catch (ApiError ae) { if (ae.code != 429) throw ae; }
                MAIN.post(done);
            } catch (Exception e) {
                MAIN.post(() -> fail.accept(e.getMessage() == null ? e.toString() : e.getMessage()));
            }
        });
    }

    private static JSONObject tokenRequest(String form) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("https://accounts.spotify.com/api/token").openConnection();
        c.setInstanceFollowRedirects(false);
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        try (OutputStream o = c.getOutputStream()) { o.write(form.getBytes(StandardCharsets.UTF_8)); }
        int code = c.getResponseCode();
        String text = read(code >= 400 ? c.getErrorStream() : c.getInputStream());
        if (code >= 400) {
            String reason = "";
            try { reason = new JSONObject(text).optString("error_description", new JSONObject(text).optString("error")); } catch (Exception ignored) {}
            throw new ApiError(code, "token " + code + " " + reason, reason);
        }
        return new JSONObject(text);
    }

    private static void storeToken(JSONObject t) {
        SecureVault.put(prefs, "access_token", t.optString("access_token"));
        if (t.has("refresh_token")) SecureVault.put(prefs, "refresh_token", t.optString("refresh_token"));
        SharedPreferences.Editor e = prefs.edit();
        if (t.has("scope")) e.putString("granted_scope", t.optString("scope"));
        e.putLong("expires_at", System.currentTimeMillis() + t.optLong("expires_in", 3600) * 1000L - 60000L);
        e.apply();
    }

    private static final Object LOCK = new Object();

    static String token() throws Exception {
        synchronized (LOCK) {
            String at = SecureVault.get(prefs, "access_token");
            if (at != null && System.currentTimeMillis() < prefs.getLong("expires_at", 0)) return at;
            String rt = SecureVault.get(prefs, "refresh_token");
            if (rt == null) throw new ApiError(401, "not logged in", "login");
            JSONObject t = tokenRequest("grant_type=refresh_token&refresh_token=" + enc(rt) + "&client_id=" + enc(clientId()));
            storeToken(t);
            return t.optString("access_token");
        }
    }

    /** Synchronous request. Returns an empty object for 204/empty bodies. */
    /** Test seam: when set, answers requests from fixtures instead of the network (UI tests only). */
    static java.util.function.Function<String, JSONObject> fixtures;

    private static final Object PACE_LOCK = new Object();
    private static long nextPaceMs;
    private static volatile long elevatedPaceUntil;
    /** Caps concurrent non-play HTTP connections to 2 so parallel screen builds never trigger burst 429s. */
    private static final Semaphore NET_SLOTS = new Semaphore(2, true);

    static boolean isRateLimited() { return System.currentTimeMillis() < cooldownUntil; }
    /** Spotify asks the app to wait and the web player cannot stand in for catalog answers (switched off, or failed). */
    static boolean catalogWaiting() { return isRateLimited() && !SpotifyOpen.usable(); }
    /** How long the rate-limit wait still runs (0: none). */
    static long rateLimitLeftMs() { return Math.max(0L, cooldownUntil - System.currentTimeMillis()); }

    /**
     * Adaptive pacing: 260ms baseline, automatically widens to 700ms for 120s after any 429 response. (Prism 9.5 A1A1:
     * a deep queue no longer skips its wait: before, a wait over 6 s was not slept at all and the request went out at once.)
     */
    private static void paceRequest() throws InterruptedException {
        long wait;
        synchronized (PACE_LOCK) {
            long now = System.currentTimeMillis();
            long interval = now < elevatedPaceUntil ? 700L : 260L;
            if (nextPaceMs > now) {
                wait = nextPaceMs - now;
                nextPaceMs += interval;
                if (nextPaceMs > now + 8000L) nextPaceMs = now + 8000L;
            } else {
                wait = 0;
                nextPaceMs = now + interval;
            }
        }
        if (wait > 0) Thread.sleep(Math.min(wait, 6000L));
    }

    static JSONObject call(String method, String path, String jsonBody) throws Exception {
        if (fixtures != null) {
            JSONObject f = fixtures.apply(method + " " + path);
            if (f == null) throw new ApiError(404, "no fixture", "");
            return f;
        }
        // Only explicit playback mutations (PUT/POST/DELETE /me/player/*) bypass browsing cooldown;
        // background GET /me/player polls MUST respect cooldownUntil so polling NEVER extends a 429 penalty window!
        // (user 2026-12-02 "커넥트 눌러도 이래": the device list is asked only on a tap, so it is sent as a playback command is,
        // not refused at once by the browsing wait, which can last hours under the daily quota)
        final boolean isPlayCmd = path.startsWith("/me/player") && (!"GET".equals(method) || path.startsWith("/me/player/devices"));
        // (user 2026-12-02 "api 호출은 중요한거에만": past the day's browsing budget, a browsing GET is not sent at all, so
        // what is left of Spotify's daily quota stays for Connect, playback and saving; screens then use what is saved
        // and the web player, as under Spotify's own limit, without the screens' wait)
        // (the player's own state, queue and devices are not browsing: they keep working past the budget)
        final boolean browsing = "GET".equals(method) && (!path.startsWith("/me/player") || path.startsWith("/me/player/recently-played"));
        if (browsing && browseToday() >= BROWSE_BUDGET) {
            statBudget.incrementAndGet();
            throw new ApiError(429, "daily browsing budget", "budget");
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            long until = isPlayCmd ? playCooldownUntil : cooldownUntil;
            long cool = until - System.currentTimeMillis();
            if (cool > 0) {
                if (cool > 2500) throw new ApiError(429, lastRateReason.isEmpty() ? "rate limited" : lastRateReason, "rate");
                Thread.sleep(cool);
            }
            boolean acquired = false;
            try {
                if (!isPlayCmd) {
                    NET_SLOTS.acquire();
                    acquired = true;
                    paceRequest();
                }
                String url = path.startsWith("http") ? path : API + path;
                if (!isAllowedApiUrl(url)) throw new ApiError(403, "disallowed api host", "security");
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setInstanceFollowRedirects(false);
                c.setRequestMethod(method);
                c.setConnectTimeout(8000);
                c.setReadTimeout(12000);
                c.setRequestProperty("Authorization", "Bearer " + token());
                c.setRequestProperty("Accept", "application/json");
                if (jsonBody != null || "PUT".equals(method) || "POST".equals(method)) {
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type", "application/json");
                    try (OutputStream o = c.getOutputStream()) {
                        o.write((jsonBody == null ? "" : jsonBody).getBytes(StandardCharsets.UTF_8));
                    }
                }
                int code = c.getResponseCode();
                statNet.incrementAndGet();
                countToday(browsing);
                if (code == 429) stat429.incrementAndGet();
                if (code == 401 && attempt == 0) {
                    prefs.edit().putLong("expires_at", 0).apply();
                    continue;
                }
                if (code == 429) {
                    // (no or unreadable Retry-After: 5 s, as Prism 9.5 A1A1)
                    long wait = 5;
                    try {
                        String ra = c.getHeaderField("Retry-After");
                        if (ra != null && !ra.trim().isEmpty()) wait = Math.max(1, Long.parseLong(ra.trim()));
                    } catch (Exception ignored) {}
                    String errBody = "";
                    try { errBody = read(c.getErrorStream()); } catch (Exception ignored) {}
                    String reason = "";
                    try {
                        JSONObject eo = new JSONObject(errBody).optJSONObject("error");
                        if (eo != null) reason = eo.optString("reason", "");
                    } catch (Exception ignored) {}
                    lastRateReason = "QUOTA_EXCEEDED".equalsIgnoreCase(reason)
                            ? ("QUOTA_EXCEEDED (" + wait + "s)")
                            : ("429 (" + wait + "s)");
                    long now = System.currentTimeMillis();
                    elevatedPaceUntil = Math.max(elevatedPaceUntil, now + 120_000L);
                    // Honor Spotify's full Retry-After (up to 300s browsing, 10s play) and persist across restarts
                    // so retrying early never extends Spotify's rolling 429 penalty window!
                    // (2026-12-02: QUOTA_EXCEEDED is the developer app's daily quota, "30573s": asking again every five
                    // minutes only gets the same answer, so that wait is kept whole (up to a day); catalog pages are
                    // filled meanwhile from what is saved and from the web player (SpotifyOpen))
                    boolean quota = "QUOTA_EXCEEDED".equalsIgnoreCase(reason);
                    if (!isPlayCmd) lastRateQuota = quota;
                    long storeWait = isPlayCmd ? Math.min(wait, 10) : Math.min(wait, quota ? 86_400 : 300);
                    if (isPlayCmd) {
                        playCooldownUntil = Math.max(playCooldownUntil, now + storeWait * 1000L);
                    } else {
                        cooldownUntil = Math.max(cooldownUntil, now + storeWait * 1000L);
                        if (prefs != null) prefs.edit().putLong("rate_cooldown_until", cooldownUntil).putBoolean("rate_quota", quota).apply();
                    }
                    if (wait <= 2 && attempt == 0) continue;
                    throw new ApiError(429, lastRateReason, reason.isEmpty() ? "rate" : reason);
                }
                String text = read(code >= 400 ? c.getErrorStream() : c.getInputStream());
                if (code >= 400) {
                    String msg = "HTTP " + code, reason = "";
                    try {
                        JSONObject e = new JSONObject(text).optJSONObject("error");
                        if (e != null) { msg = e.optString("message", msg); reason = e.optString("reason", ""); }
                    } catch (Exception ignored) {}
                    throw new ApiError(code, msg, reason);
                }
                if (text == null || text.trim().isEmpty()) return new JSONObject();
                String tr = text.trim();
                if (tr.startsWith("[")) return new JSONObject().put("items", new JSONArray(tr));
                return new JSONObject(tr);
            } finally {
                if (acquired) NET_SLOTS.release();
            }
        }
        throw new ApiError(401, "unauthorized", "");
    }

    static void get(String path, Cb cb) { send("GET", path, null, cb); }

    // ---- playable-playlist filter ----
    static boolean isBlocked(String id) { return prefs != null && prefs.getStringSet("blocked_playlists", java.util.Collections.emptySet()).contains(id); }

    static void block(String id) {
        java.util.Set<String> s = new java.util.HashSet<>(prefs.getStringSet("blocked_playlists", java.util.Collections.emptySet()));
        s.add(id);
        prefs.edit().putStringSet("blocked_playlists", s).apply();
    }

    /**
     * Deterministic 0-call playlist filter for Spotify's Feb 2026 Development Mode rules:
     * only playlists owned by the signed-in user or marked collaborative can have their tracks read via Web API;
     * all other third-party & Spotify editorial playlists return 403 and are hidden locally with ZERO probe calls!
     */
    static JSONArray playable(JSONArray in) {
        return playable(in, false);
    }

    static JSONArray playable(JSONArray in, boolean isUserLibrary) {
        JSONArray out = new JSONArray();
        if (in == null) return out;
        String me = prefs == null ? "" : prefs.getString("user_id", "");
        for (int i = 0; i < in.length(); i++) {
            JSONObject p = in.optJSONObject(i);
            if (p == null) continue;
            if (!"playlist".equals(p.optString("type"))) { out.put(p); continue; }
            String id = p.optString("id");
            JSONObject owner = p.optJSONObject("owner");
            String ownerId = owner == null ? "" : owner.optString("id");
            boolean collaborative = p.optBoolean("collaborative", false);
            boolean mine = !me.isEmpty() && me.equals(ownerId);
            if (!me.isEmpty()) {
                // Keep strictly owned or collaborative playlists (owned playlists kept even if empty so newly created ones appear)
                if (!mine && !collaborative) continue;
                out.put(p);
            } else {
                // Fallback only when user_id hasn't been fetched yet: hide Spotify editorial, empty, and known 403-blocked lists
                if ("spotify".equals(ownerId) || isBlocked(id) || (!isUserLibrary && total(p) == 0)) continue;
                out.put(p);
            }
        }
        return out;
    }

    /** Applies local-only {@link #playable} filter (fetches /me once if user_id was never saved so third-party playlists never leak). */
    static void filterPlaylists(JSONObject o, String path) {
        try {
            if (fixtures == null && prefs != null && prefs.getString("user_id", "").isEmpty() && !isRateLimited()) {
                try { loadProfileSync(); } catch (Exception ignored) {}
            }
            boolean isUserLib = path != null && path.startsWith("/me/playlists");
            JSONObject pl = o.optJSONObject("playlists");
            if (pl != null) pl.put("items", playable(pl.optJSONArray("items"), isUserLib));
            JSONArray items = o.optJSONArray("items");
            if (items != null && items.length() > 0 && items.optJSONObject(0) != null && "playlist".equals(items.optJSONObject(0).optString("type")))
                o.put("items", playable(items, isUserLib));
        } catch (Exception ignored) {}
    }

    static volatile long cooldownUntil;
    /**
     * Self test (Settings > Debug): since the app started, answers served from the cache (fresh, or old ones standing
     * in), requests sent to the Web API, 429 answers, and catalog answers the web player gave (or failed to).
     */
    static final java.util.concurrent.atomic.AtomicInteger statFresh = new java.util.concurrent.atomic.AtomicInteger(),
            statStale = new java.util.concurrent.atomic.AtomicInteger(), statNet = new java.util.concurrent.atomic.AtomicInteger(),
            stat429 = new java.util.concurrent.atomic.AtomicInteger(), statWeb = new java.util.concurrent.atomic.AtomicInteger(),
            statWebFail = new java.util.concurrent.atomic.AtomicInteger();
    static volatile long playCooldownUntil;

    /**
     * Requests sent today (local day), all and browsing GETs, kept across restarts; browsing stops at {@link #BROWSE_BUDGET}
     * (user 2026-12-02). Spotify does not say how large its daily quota is: the self test shows these counts so the budget
     * can be set from a real day's use.
     */
    static final int BROWSE_BUDGET = 1500;
    static final java.util.concurrent.atomic.AtomicInteger statBudget = new java.util.concurrent.atomic.AtomicInteger();
    private static final Object DAY_LOCK = new Object();

    private static String today() { return new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(new java.util.Date()); }

    static int apiToday() { return dayCount("api_day_all"); }
    static int browseToday() { return dayCount("api_day_browse"); }

    private static int dayCount(String key) {
        if (prefs == null) return 0;
        synchronized (DAY_LOCK) {
            return today().equals(prefs.getString("api_day", "")) ? prefs.getInt(key, 0) : 0;
        }
    }

    private static void countToday(boolean browse) {
        if (prefs == null) return;
        synchronized (DAY_LOCK) {
            String d = today();
            boolean same = d.equals(prefs.getString("api_day", ""));
            int all = same ? prefs.getInt("api_day_all", 0) : 0, br = same ? prefs.getInt("api_day_browse", 0) : 0;
            prefs.edit().putString("api_day", d).putInt("api_day_all", all + 1).putInt("api_day_browse", br + (browse ? 1 : 0)).apply();
        }
    }
    static volatile String lastRateReason = "";
    /** The last browsing wait was Spotify's daily quota for this Client ID (not a short burst limit). */
    static volatile boolean lastRateQuota;

    // ---- Persistent RAM + disk GET cache & in-flight deduplication:
    //      restarts, fold/unfold, tab switches, and revisiting artists/albums reuse cached responses with 0 API calls;
    //      concurrent identical GETs coalesce onto a single HTTP request; stale cache serves as instant fallback on 429 ----
    private static final long STALE_MAX_MS = 24L * 60 * 60 * 1000L;
    private static final Map<String, Object[]> GET_CACHE = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String, Object[]>(128, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Object[]> e) { return size() > 600; }
    });
    private static final ConcurrentHashMap<String, CompletableFuture<JSONObject>> IN_FLIGHT = new ConcurrentHashMap<>();
    static final Map<String, Boolean> FOLLOW_CACHE = java.util.Collections.synchronizedMap(new java.util.HashMap<>());
    /** Which "do I follow" endpoint answers for this account: 0 not known yet, 1 /me/library/contains, 2 /me/following/contains. */
    private static volatile int followEndpointMode;

    private static final long HOUR = 60L * 60 * 1000L, DAY = 24 * HOUR;

    /**
     * Catalog answers that change seldom (user 2026-12-02, "캐시 강화": the shared developer app ran out of its daily
     * quota): an album and its songs, a song, an artist, their release list and top songs, a search.
     */
    static boolean slowCatalog(String path) {
        return path != null && (path.startsWith("/artists/") || path.startsWith("/albums/") || path.startsWith("/tracks/")
                || path.startsWith("/search"));
    }

    /** An album's songs, credits and cover, and a song itself, do not change once out. */
    private static boolean fixedCatalog(String path) {
        return path != null && (path.startsWith("/albums/") || path.startsWith("/tracks/"));
    }

    /**
     * How long a saved answer is kept to fall back on (2026-12-02: with Spotify's daily quota spent, QUOTA_EXCEEDED for
     * hours, an artist's releases came from what had been saved): albums and songs 60 days, other catalog answers 30 days,
     * the rest (library, playlists) a day.
     */
    static long staleMaxMs(String path) {
        if (fixedCatalog(path)) return 60 * DAY;
        return slowCatalog(path) ? 30 * DAY : STALE_MAX_MS;
    }

    static long cacheTtlMs(String path) {
        if (path == null) return 5 * 60 * 1000L;
        // (user 2026-12-02 "api 호출은 중요한거에만": the library is asked again after half an hour, most played after six
        // hours, not every five minutes; a change made in this app clears them at once as before)
        if (path.startsWith("/me/player/recently-played")) return 30 * 60 * 1000L;
        if (path.startsWith("/me/top/")) return 6 * HOUR;
        if (path.startsWith("/me/") || path.startsWith("/playlists/")) return 30 * 60 * 1000L;
        // albums and songs: a week; an artist, their releases and top songs: a day; a search: six hours
        if (fixedCatalog(path)) return 7 * DAY;
        if (path.startsWith("/search")) return 6 * HOUR;
        if (slowCatalog(path)) return DAY;
        // other catalog answers (shows, episodes, browse) stay fresh for 30 minutes across restarts
        return 30 * 60 * 1000L;
    }

    /**
     * Keeps the saved answers within bounds (they now live for weeks): answers older than the longest keep are deleted,
     * then the oldest until the folder is under 120 MB. Off the main thread, once per start.
     */
    static void pruneDiskCache() {
        try {
            File d = diskCacheDir();
            File[] fs = d == null ? null : d.listFiles();
            if (fs == null) return;
            long now = System.currentTimeMillis(), total = 0;
            List<File> keep = new ArrayList<>();
            for (File f : fs) {
                if (now - f.lastModified() > 60 * DAY) { f.delete(); continue; }
                total += f.length();
                keep.add(f);
            }
            if (total <= 120L * 1024 * 1024) return;
            keep.sort((a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            for (File f : keep) {
                if (total <= 100L * 1024 * 1024) break;
                total -= f.length();
                f.delete();
            }
        } catch (Exception ignored) {}
    }

    /** Self test: the saved answers' folder (files, bytes). */
    static long[] diskCacheSize() {
        File d = diskCacheDir();
        File[] fs = d == null ? null : d.listFiles();
        long n = 0, b = 0;
        if (fs != null) for (File f : fs) { n++; b += f.length(); }
        return new long[]{n, b};
    }

    private static File diskCacheDir() {
        if (Img.appContext == null) return null;
        File d = new File(Img.appContext.getCacheDir(), "spotify_http_v1");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File diskCacheFile(String path) {
        File d = diskCacheDir();
        if (d == null) return null;
        try {
            byte[] dig = MessageDigest.getInstance("SHA-1").digest(path.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(40);
            for (byte b : dig) sb.append(String.format("%02x", b));
            return new File(d, sb + ".json");
        } catch (Exception e) {
            return new File(d, Integer.toHexString(path.hashCode()) + "_" + path.length() + ".json");
        }
    }

    private static Object[] readDiskCache(String path) {
        try {
            File f = diskCacheFile(path);
            if (f == null || !f.exists()) return null;
            JSONObject env = new JSONObject(new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            if (!path.equals(env.optString("p"))) return null;
            long ts = env.optLong("ts", 0L);
            if (System.currentTimeMillis() - ts > staleMaxMs(path)) { f.delete(); return null; }
            JSONObject data = env.optJSONObject("d");
            if (data == null) return null;
            return new Object[]{ts, data};
        } catch (Exception e) { return null; }
    }

    private static void writeDiskCache(String path, long ts, JSONObject data) {
        try {
            File f = diskCacheFile(path);
            if (f == null || data == null) return;
            JSONObject env = new JSONObject().put("p", path).put("ts", ts).put("d", data);
            java.nio.file.Files.write(f.toPath(), env.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    private static Object[] lookupCache(String path) {
        Object[] hit = GET_CACHE.get(path);
        if (hit != null) return hit;
        Object[] disk = readDiskCache(path);
        if (disk != null) GET_CACHE.put(path, disk);
        return disk;
    }

    /**
     * Every album by this artist (as the main artist) found in the answers already saved, in memory and on disk: albums in
     * the library, in played and top songs, in searches, on other pages. Asks Spotify nothing, so an artist page has a
     * discography while the quota is spent. Off the main thread.
     */
    static List<JSONObject> albumsInCache(String artistId) {
        java.util.LinkedHashMap<String, JSONObject> out = new java.util.LinkedHashMap<>();
        if (artistId == null || artistId.isEmpty()) return new ArrayList<>();
        List<Object[]> mem;
        synchronized (GET_CACHE) { mem = new ArrayList<>(GET_CACHE.values()); }
        for (Object[] h : mem) if (h != null && h[1] instanceof JSONObject) collectAlbums(h[1], artistId, out, 0);
        try {
            File d = diskCacheDir();
            File[] fs = d == null ? null : d.listFiles();
            if (fs != null) {
                int n = 0;
                for (File f : fs) {
                    if (++n > 600 || f.length() > 2_000_000L) continue;
                    try {
                        String text = new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                        if (!text.contains(artistId)) continue;
                        JSONObject env = new JSONObject(text);
                        collectAlbums(env.opt("d"), artistId, out, 0);
                    } catch (Exception ignored) { }
                }
            }
        } catch (Exception ignored) { }
        return new ArrayList<>(out.values());
    }

    private static void collectAlbums(Object o, String artistId, Map<String, JSONObject> out, int depth) {
        if (depth > 8 || o == null) return;
        if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) collectAlbums(a.opt(i), artistId, out, depth + 1);
            return;
        }
        if (!(o instanceof JSONObject)) return;
        JSONObject j = (JSONObject) o;
        if (j.has("album_type") && "album".equals(j.optString("type", "album"))) {
            JSONArray ar = j.optJSONArray("artists");
            JSONObject first = ar == null ? null : ar.optJSONObject(0);
            String id = j.optString("id", "");
            if (first != null && artistId.equals(first.optString("id")) && !id.isEmpty() && !out.containsKey(id)) out.put(id, j);
        }
        java.util.Iterator<String> keys = j.keys();
        while (keys.hasNext()) {
            Object v = j.opt(keys.next());
            if (v instanceof JSONObject || v instanceof JSONArray) collectAlbums(v, artistId, out, depth + 1);
        }
    }

    static void clearAllCache() {
        GET_CACHE.clear();
        FOLLOW_CACHE.clear();
        try {
            File d = diskCacheDir();
            File[] fs = d == null ? null : d.listFiles();
            if (fs != null) for (File f : fs) f.delete();
        } catch (Exception ignored) {}
    }

    /** Evicts only user-mutable cache entries (/me/* and /playlists/*), keeping catalog metadata cached to avoid 429 bursts. */
    static void invalidateUserCache() {
        invalidateCachePrefix("/me/", "/playlists/");
    }

    /**
     * Evicts the saved answers whose path starts with one of {@code prefixes}: from memory and their files at once, and
     * the other saved files that name such a path off the main thread (Prism 9.5 A1A1: reading every saved file on the
     * main thread at each like or playlist change stalled the screen).
     */
    static void invalidateCachePrefix(String... prefixes) {
        if (prefixes == null || prefixes.length == 0) return;
        synchronized (GET_CACHE) {
            java.util.Iterator<String> it = GET_CACHE.keySet().iterator();
            while (it.hasNext()) {
                String k = it.next();
                for (String p : prefixes) {
                    if (p != null && k.startsWith(p)) {
                        it.remove();
                        try { File f = diskCacheFile(k); if (f != null && f.exists()) f.delete(); } catch (Exception ignored) {}
                        break;
                    }
                }
            }
        }
        // Also prune matching disk files not currently in RAM
        IO.execute(() -> {
            try {
                File d = diskCacheDir();
                File[] fs = d == null ? null : d.listFiles();
                if (fs == null) return;
                for (File f : fs) {
                    try {
                        String head = new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                        for (String p : prefixes) {
                            if (p != null && (head.contains("\"p\":\"" + p) || head.contains("\"p\":\"" + p.replace("/", "\\/")))) {
                                f.delete();
                                break;
                            }
                        }
                    } catch (Exception ignored) {}
                }
            } catch (Exception ignored) {}
        });
    }

    static boolean cacheable(String method, String path) {
        if (!"GET".equals(method) || path == null || fixtures != null) return false;
        // Allow /me/player/recently-played to cache cleanly (Home & Explore share it!), while excluding live playback endpoints
        if (path.startsWith("/me/player/recently-played")) return true;
        return !path.startsWith("/me/player")
                && !path.startsWith("/me/following/contains")
                && !path.startsWith("/me/library/contains");
    }

    /**
     * Synchronous GET backed by RAM + disk cache AND in-flight request deduplication
     * (concurrent callers for the same path share 1 HTTP request; stale cache falls back seamlessly on 429).
     */
    static JSONObject callCached(String path) throws Exception {
        final boolean cache = cacheable("GET", path);
        Object[] h0 = cache ? lookupCache(path) : null;
        // (0.9.16x could save web player lists whose rows had no names: blank cards on Home; such an answer is not used)
        if (h0 != null && h0[1] instanceof JSONObject && !SpotifyOpenMap.sane((JSONObject) h0[1])) h0 = null;
        final Object[] hit = h0;
        if (hit != null && System.currentTimeMillis() - (long) hit[0] < cacheTtlMs(path)) {
            statFresh.incrementAndGet();
            return (JSONObject) hit[1];
        }
        if (hit != null && QUICK.get()) {
            // (the last answer at once, a fresh one fetched behind it)
            statStale.incrementAndGet();
            refreshLater(path, (JSONObject) hit[1]);
            return (JSONObject) hit[1];
        }
        if (!cache) {
            JSONObject o = call("GET", path, null);
            if (path.startsWith("/me/playlists") || path.startsWith("/search")) filterPlaylists(o, path);
            return o;
        }
        // Coalesce concurrent identical GETs onto a single network flight
        CompletableFuture<JSONObject> mine = new CompletableFuture<>();
        CompletableFuture<JSONObject> existing = IN_FLIGHT.putIfAbsent(path, mine);
        if (existing != null) {
            try {
                return existing.get();
            } catch (java.util.concurrent.ExecutionException ee) {
                if (hit != null) return (JSONObject) hit[1];
                Throwable cause = ee.getCause();
                if (cause instanceof Exception) throw (Exception) cause;
                throw new RuntimeException(cause);
            }
        }
        boolean triedWeb = false;
        try {
            // (user 2026-12-02 "api 호출은 중요한거에만": what the web player can answer is asked there first, the developer
            // API only when it cannot)
            JSONObject o = null;
            if (SpotifyOpen.handles(path) && SpotifyOpen.usable()) {
                triedWeb = true;
                try { o = SpotifyOpen.get(path, true); } catch (Exception ignored) { }
                if (o != null) statWeb.incrementAndGet();
                else triedWeb = false;   // (not ready or not known yet: the full wait stays for Spotify's limit below)
            }
            if (o == null) o = call("GET", path, null);
            if (path.startsWith("/me/playlists") || path.startsWith("/search")) filterPlaylists(o, path);
            long now = System.currentTimeMillis();
            GET_CACHE.put(path, new Object[]{now, o});
            writeDiskCache(path, now, o);
            mine.complete(o);
            return o;
        } catch (Exception e) {
            if (hit != null) {
                statStale.incrementAndGet();
                JSONObject stale = (JSONObject) hit[1];
                mine.complete(stale);
                return stale;
            }
            // (user 2026-12-02: while Spotify asks the app to wait (a 429, or the daily quota for hours), an artist, album,
            // song or search never saved before is read from Spotify's web player instead, and saved as usual; signed in to
            // the web player, the library and playlists too)
            if (!triedWeb && e instanceof ApiError && ((ApiError) e).code == 429 && SpotifyOpen.handles(path)) {
                JSONObject w = null;
                try { w = SpotifyOpen.get(path); } catch (Exception ignored) { }
                (w != null ? statWeb : statWebFail).incrementAndGet();
                if (w != null) {
                    if (path.startsWith("/me/playlists") || path.startsWith("/search")) filterPlaylists(w, path);
                    long now = System.currentTimeMillis();
                    GET_CACHE.put(path, new Object[]{now, w});
                    writeDiskCache(path, now, w);
                    mine.complete(w);
                    return w;
                }
            }
            mine.completeExceptionally(e);
            throw e;
        } finally {
            IN_FLIGHT.remove(path, mine);
        }
    }

    /**
     * An answer only Spotify's web player has (no developer-API endpoint for it: an artist's real top songs, related
     * artists and "About", Siren's {@code /artists/{id}/overview}), saved like every other answer (user 2026-12-02,
     * "아티스트 페이지" pick). {@code wait}: false gives only a saved answer still fresh (no request); true asks the web
     * player when there is none (its page may take a while to start), else the last saved answer however old. Null when
     * there is none. Off the main thread.
     */
    static JSONObject callWeb(String path, boolean wait) {
        if (fixtures != null) {
            try { return wait ? fixtures.apply("WEB " + path) : null; } catch (Exception e) { return null; }
        }
        Object[] hit = lookupCache(path);
        if (hit != null && System.currentTimeMillis() - (long) hit[0] < cacheTtlMs(path)) {
            statFresh.incrementAndGet();
            return (JSONObject) hit[1];
        }
        if (!wait) return null;
        JSONObject w = null;
        if (SpotifyOpen.handles(path) && SpotifyOpen.usable()) {
            try { w = SpotifyOpen.get(path); } catch (Exception ignored) { }
            (w != null ? statWeb : statWebFail).incrementAndGet();
        }
        if (w != null) {
            long now = System.currentTimeMillis();
            GET_CACHE.put(path, new Object[]{now, w});
            writeDiskCache(path, now, w);
            return w;
        }
        return hit == null ? null : (JSONObject) hit[1];
    }

    /**
     * "The last home at once" (user 2026-12-01, approved plan): on a thread where this is set, {@link #callCached} answers
     * from the last saved answer however old (memory or disk), even offline or while Spotify asks the app to wait, and
     * fetches a fresh one behind it; {@link #onQuickRefreshed} hears when a fresh one came back different.
     */
    static final ThreadLocal<Boolean> QUICK = ThreadLocal.withInitial(() -> false);
    private static final java.util.Set<String> REFRESHING = java.util.concurrent.ConcurrentHashMap.newKeySet();
    static volatile Runnable onQuickRefreshed;

    private static void refreshLater(String path, JSONObject old) {
        if (isRateLimited() || !REFRESHING.add(path)) return;
        final String was = old == null ? "" : old.toString();
        IO.execute(() -> {
            QUICK.set(false);
            try {
                JSONObject o = callCached(path);
                if (o != null && !o.toString().equals(was)) {
                    Runnable r = onQuickRefreshed;
                    if (r != null) MAIN.post(r);
                }
            } catch (Exception ignored) {
            } finally {
                REFRESHING.remove(path);
            }
        });
    }

    /** {@link #get} answered from the last saved answer at once when there is one ({@link #QUICK}). */
    static void getQuick(String path, Cb cb) {
        IO.execute(() -> {
            QUICK.set(true);
            try {
                JSONObject o = callCached(path);
                if (cb != null) MAIN.post(() -> cb.ok(o));
            } catch (Exception e) {
                int code = e instanceof ApiError ? ((ApiError) e).code : 0;
                String msg = String.valueOf(e.getMessage());
                if (cb != null) MAIN.post(() -> cb.err(code, msg));
            } finally {
                QUICK.set(false);
            }
        });
    }

    static void sendPlay(String method, String path, String body, Cb cb) {
        PLAY_IO.execute(() -> {
            try {
                JSONObject o = call(method, path, body);
                if (cb != null) MAIN.post(() -> cb.ok(o));
            } catch (Exception e) {
                int code = e instanceof ApiError ? ((ApiError) e).code : 0;
                String msg = String.valueOf(e.getMessage());
                if (cb != null) MAIN.post(() -> cb.err(code, msg));
            }
        });
    }

    /** Refreshes an expired access token ahead of time so the SDK and first play request never block on OAuth. */
    static void prewarm() {
        if (!loggedIn() || fixtures != null) return;
        PLAY_IO.execute(() -> { try { token(); } catch (Exception ignored) {} });
    }

    static void getPlay(String path, Cb cb) { sendPlay("GET", path, null, cb); }

    /** {@code cb} timed as a frame-report section named after the request's shape (ids left out); itself when off. */
    static Cb timed(String path, Cb cb) {
        if (cb == null || !FrameStats.enabled) return cb;
        final String name = "api " + apiShape(path);
        return new Cb() {
            @Override public void ok(JSONObject o) {
                long t0 = FrameStats.begin(name);
                try { cb.ok(o); } finally { FrameStats.end(name, t0); }
            }
            @Override public void err(int code, String message) {
                long t0 = FrameStats.begin(name);
                try { cb.err(code, message); } finally { FrameStats.end(name, t0); }
            }
        };
    }

    /** "/albums/4aawyAB9vmqN3uQ7FjRGTy/tracks?limit=50" -> "/albums/{id}/tracks". */
    static String apiShape(String path) {
        if (path == null) return "";
        int q = path.indexOf('?');
        String p = q < 0 ? path : path.substring(0, q);
        StringBuilder sb = new StringBuilder();
        for (String seg : p.split("/")) {
            if (seg.isEmpty()) continue;
            sb.append('/').append(seg.length() >= 16 || seg.matches(".*\\d.*") && seg.length() > 6 ? "{id}" : seg);
        }
        return sb.toString();
    }

    static void send(String method, String path, String body, Cb cb0) {
        // (debug builds: the time each answer's handler takes on the main thread, by kind of request, in the frame report)
        final Cb cb = timed(path, cb0);
        final boolean cache = cacheable(method, path);
        if (cache) {
            final Object[] hit = GET_CACHE.get(path);
            if (hit != null && System.currentTimeMillis() - (long) hit[0] < cacheTtlMs(path)) {
                statFresh.incrementAndGet();
                if (cb != null) MAIN.post(() -> cb.ok((JSONObject) hit[1]));
                return;
            }
            IO.execute(() -> {
                try {
                    JSONObject o = callCached(path);
                    if (cb != null) MAIN.post(() -> cb.ok(o));
                } catch (Exception e) {
                    int code = e instanceof ApiError ? ((ApiError) e).code : 0;
                    String msg = String.valueOf(e.getMessage());
                    if (cb != null) MAIN.post(() -> cb.err(code, msg));
                }
            });
            return;
        }
        // library changes (likes, saves, follows) invalidate only what they change (Prism 9.5 A1A1: a playlist edit or a
        // like no longer throws away the top / recently played lists, which then had to be asked again)
        if (!"GET".equals(method) && !path.startsWith("/me/player")) {
            if (path.startsWith("/playlists/")) invalidateCachePrefix("/me/playlists", "/playlists/");
            else if (path.contains("library") || path.contains("tracks")) invalidateCachePrefix("/me/tracks", "/me/albums", "/me/library");
            else if (path.contains("following")) invalidateCachePrefix("/me/following");
            else invalidateUserCache();
        }
        IO.execute(() -> {
            try {
                JSONObject o = call(method, path, body);
                if ("GET".equals(method) && (path.startsWith("/me/playlists") || path.startsWith("/search"))) filterPlaylists(o, path);
                if (cb != null) MAIN.post(() -> cb.ok(o));
            } catch (Exception e) {
                int code = e instanceof ApiError ? ((ApiError) e).code : 0;
                String msg = String.valueOf(e.getMessage());
                if (cb != null) MAIN.post(() -> cb.err(code, msg));
            }
        });
    }

    /** Tries several endpoints in order (uses cache/dedup and aborts immediately on 429 so rate limits are never amplified). */
    static void getFirst(Cb cb, String... paths) {
        IO.execute(() -> {
            Exception last = null;
            for (String p : paths) {
                try {
                    JSONObject o = callCached(p);
                    MAIN.post(() -> cb.ok(o));
                    return;
                } catch (ApiError ae) {
                    last = ae;
                    if (ae.code == 429) break;
                } catch (Exception e) { last = e; }
            }
            final Exception fe = last;
            MAIN.post(() -> cb.err(fe instanceof ApiError ? ((ApiError) fe).code : 0, fe == null ? "" : String.valueOf(fe.getMessage())));
        });
    }

    static void loadProfileSync() throws Exception {
        JSONObject me = call("GET", "/me", null);
        userName = me.optString("display_name", me.optString("id"));
        JSONArray imgs = me.optJSONArray("images");
        userImage = imgs != null && imgs.length() > 0 ? imgs.optJSONObject(0).optString("url") : null;
        product = me.optString("product", null);
        country = me.optString("country", null);
        prefs.edit().putString("user_id", me.optString("id")).apply();
        prefs.edit().putString("user_name", userName).putString("user_image", userImage)
                .putString("user_product", product).putString("user_country", country).apply();
    }

    static void loadProfile(Runnable done) {
        IO.execute(() -> {
            try { loadProfileSync(); } catch (Exception ignored) {}
            if (done != null) MAIN.post(done);
        });
    }

    static String userId() { return prefs == null ? "" : prefs.getString("user_id", ""); }

    /** Creates a Spotify playlist (2026 POST /me/playlists first, legacy /users/{uid}/playlists fallback). */
    static void createPlaylist(String name, String description, boolean isPublic, Cb cb) {
        IO.execute(() -> {
            Exception last = null;
            try {
                JSONObject body = new JSONObject()
                        .put("name", name)
                        .put("description", description == null ? "" : description)
                        .put("public", isPublic);
                try {
                    JSONObject o = call("POST", "/me/playlists", body.toString());
                    invalidateUserCache();
                    if (cb != null) MAIN.post(() -> cb.ok(o));
                    return;
                } catch (Exception e1) {
                    last = e1;
                }
                String uid = userId();
                if (uid == null || uid.isEmpty()) {
                    try { loadProfileSync(); } catch (Exception ignored) {}
                    uid = userId();
                }
                if (uid != null && !uid.isEmpty()) {
                    JSONObject o2 = call("POST", "/users/" + enc(uid) + "/playlists", body.toString());
                    invalidateUserCache();
                    if (cb != null) MAIN.post(() -> cb.ok(o2));
                    return;
                }
            } catch (Exception e) { last = e; }
            int code = last instanceof ApiError ? ((ApiError) last).code : 0;
            String msg = last == null ? "" : String.valueOf(last.getMessage());
            if (cb != null) MAIN.post(() -> cb.err(code, msg));
        });
    }

    /** Edits a Spotify playlist's title and description. */
    static void editPlaylist(String playlistId, String name, String description, Cb cb) {
        try {
            JSONObject body = new JSONObject()
                    .put("name", name)
                    .put("description", description == null ? "" : description);
            send("PUT", "/playlists/" + enc(playlistId), body.toString(), new Cb() {
                @Override public void ok(JSONObject o) {
                    invalidateUserCache();
                    if (cb != null) cb.ok(o);
                }
                @Override public void err(int c, String m) {
                    if (cb != null) cb.err(c, m);
                }
            });
        } catch (Exception e) {
            if (cb != null) MAIN.post(() -> cb.err(0, String.valueOf(e.getMessage())));
        }
    }

    /** Center-crops a bitmap to <= 640px square and compresses JPEG so its Base64 stays strictly under Spotify's 256 KB cap. */
    static byte[] encodePlaylistCoverJpeg(android.graphics.Bitmap src) {
        if (src == null) return null;
        int w = src.getWidth(), h = src.getHeight();
        if (w <= 0 || h <= 0) return null;
        int side = Math.min(w, h);
        int sx = (w - side) / 2, sy = (h - side) / 2;
        android.graphics.Bitmap sq = (w == h && side <= 640) ? src
                : android.graphics.Bitmap.createBitmap(src, sx, sy, side, side);
        int target = Math.min(640, side);
        android.graphics.Bitmap scaled = (sq.getWidth() == target) ? sq
                : android.graphics.Bitmap.createScaledBitmap(sq, target, target, true);
        if (sq != src && sq != scaled) sq.recycle();
        byte[] best = null;
        int[] quals = {90, 82, 74, 64, 52, 42, 32};
        for (int q : quals) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, bos);
            byte[] data = bos.toByteArray();
            best = data;
            if (data.length <= 185_000) break;
        }
        // If even q=32 exceeds 185 KB, downscale to 400x400
        if (best != null && best.length > 185_000 && scaled.getWidth() > 400) {
            android.graphics.Bitmap small = android.graphics.Bitmap.createScaledBitmap(scaled, 400, 400, true);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 76, bos);
            best = bos.toByteArray();
            small.recycle();
        }
        if (scaled != src) scaled.recycle();
        return best;
    }

    /** Uploads a custom JPEG cover image to a Spotify playlist (PUT /v1/playlists/{id}/images, raw Base64 body). */
    static void uploadPlaylistImage(android.content.Context ctx, String playlistId, Uri imageUri, Cb cb) {
        if (ctx == null || playlistId == null || playlistId.isEmpty() || imageUri == null) {
            if (cb != null) MAIN.post(() -> cb.err(0, "invalid"));
            return;
        }
        IO.execute(() -> {
            try {
                // 1) Safely decode with subsampling to avoid OOM on large camera images
                android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream in1 = ctx.getContentResolver().openInputStream(imageUri)) {
                    if (in1 == null) throw new Exception("cannot open image");
                    android.graphics.BitmapFactory.decodeStream(in1, null, bounds);
                }
                int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
                int sample = 1;
                while (maxDim / sample > 1280) sample *= 2;
                android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
                opts.inSampleSize = sample;
                android.graphics.Bitmap bmp;
                try (InputStream in2 = ctx.getContentResolver().openInputStream(imageUri)) {
                    if (in2 == null) throw new Exception("cannot open image");
                    bmp = android.graphics.BitmapFactory.decodeStream(in2, null, opts);
                }
                byte[] jpeg = encodePlaylistCoverJpeg(bmp);
                if (bmp != null) bmp.recycle();
                if (jpeg == null || jpeg.length == 0) throw new Exception("encode failed");
                byte[] b64 = Base64.encode(jpeg, Base64.NO_WRAP);

                // 2) Send PUT /v1/playlists/{id}/images with Content-Type: image/jpeg and raw Base64 payload
                if (fixtures != null) {
                    JSONObject f = fixtures.apply("PUT /playlists/" + playlistId + "/images");
                    if (f != null) { invalidateUserCache(); if (cb != null) MAIN.post(() -> cb.ok(f)); return; }
                }
                for (int attempt = 0; attempt < 2; attempt++) {
                    String tok = token();
                    if (tok == null) throw new ApiError(401, "not logged in", "");
                    paceRequest();
                    HttpURLConnection c = (HttpURLConnection) new URL(API + "/playlists/" + enc(playlistId) + "/images").openConnection();
                    c.setRequestMethod("PUT");
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(20000);
                    c.setRequestProperty("Authorization", "Bearer " + tok);
                    c.setRequestProperty("Content-Type", "image/jpeg");
                    c.setDoOutput(true);
                    c.setFixedLengthStreamingMode(b64.length);
                    try (OutputStream out = c.getOutputStream()) { out.write(b64); }
                    int code = c.getResponseCode();
                    if (code == 401 && attempt == 0) {
                        prefs.edit().putLong("expires_at", 0).apply();
                        continue;
                    }
                    if (code >= 200 && code < 300) {
                        invalidateUserCache();
                        if (cb != null) MAIN.post(() -> cb.ok(new JSONObject()));
                        return;
                    }
                    String errText = "";
                    try { errText = read(c.getErrorStream()); } catch (Exception ignored) {}
                    throw new ApiError(code, errText.isEmpty() ? ("HTTP " + code) : errText, "");
                }
            } catch (ApiError ae) {
                if (cb != null) MAIN.post(() -> cb.err(ae.code, ae.getMessage()));
            } catch (Exception e) {
                if (cb != null) MAIN.post(() -> cb.err(0, String.valueOf(e.getMessage())));
            }
        });
    }

    /** Adds one or more track URIs to a Spotify playlist (2026 /items first, legacy /tracks fallback). */
    static void addTracksToPlaylist(String playlistId, java.util.List<String> uris, Cb cb) {
        IO.execute(() -> {
            Exception last = null;
            try {
                JSONArray a = new JSONArray();
                for (String u : uris) if (u != null && !u.isEmpty()) a.put(u);
                String body = new JSONObject().put("uris", a).toString();
                for (String suffix : new String[]{"/items", "/tracks"}) {
                    try {
                        JSONObject o = call("POST", "/playlists/" + enc(playlistId) + suffix, body);
                        invalidateUserCache();
                        if (cb != null) MAIN.post(() -> cb.ok(o));
                        return;
                    } catch (ApiError ae) { last = ae; if (ae.code == 429) break; }
                    catch (Exception e) { last = e; }
                }
            } catch (Exception e) { last = e; }
            int code = last instanceof ApiError ? ((ApiError) last).code : 0;
            String msg = last == null ? "" : String.valueOf(last.getMessage());
            if (cb != null) MAIN.post(() -> cb.err(code, msg));
        });
    }

    /** Removes a track URI from a Spotify playlist (2026 /items first, legacy /tracks fallback). */
    static void removeTrackFromPlaylist(String playlistId, String uri, Cb cb) {
        IO.execute(() -> {
            Exception last = null;
            try {
                JSONArray arr = new JSONArray().put(new JSONObject().put("uri", uri));
                String bodyItems = new JSONObject().put("items", arr).toString();
                String bodyTracks = new JSONObject().put("tracks", arr).toString();
                String[][] tries = {
                        {"/items", bodyItems},
                        {"/items", bodyTracks},
                        {"/tracks", bodyTracks}
                };
                for (String[] t : tries) {
                    try {
                        JSONObject o = call("DELETE", "/playlists/" + enc(playlistId) + t[0], t[1]);
                        invalidateUserCache();
                        if (cb != null) MAIN.post(() -> cb.ok(o));
                        return;
                    } catch (ApiError ae) { last = ae; if (ae.code == 429) break; }
                    catch (Exception e) { last = e; }
                }
            } catch (Exception e) { last = e; }
            int code = last instanceof ApiError ? ((ApiError) last).code : 0;
            String msg = last == null ? "" : String.valueOf(last.getMessage());
            if (cb != null) MAIN.post(() -> cb.err(code, msg));
        });
    }

    /** Moves a single track inside a Spotify playlist (2026 /items first, legacy /tracks fallback). */
    static void reorderPlaylistTrack(String playlistId, int from, int insertBefore, Cb cb) {
        IO.execute(() -> {
            Exception last = null;
            try {
                String body = new JSONObject().put("range_start", from).put("insert_before", insertBefore).toString();
                for (String suffix : new String[]{"/items", "/tracks"}) {
                    try {
                        JSONObject o = call("PUT", "/playlists/" + enc(playlistId) + suffix, body);
                        invalidateUserCache();
                        if (cb != null) MAIN.post(() -> cb.ok(o));
                        return;
                    } catch (ApiError ae) { last = ae; if (ae.code == 429) break; }
                    catch (Exception e) { last = e; }
                }
            } catch (Exception e) { last = e; }
            int code = last instanceof ApiError ? ((ApiError) last).code : 0;
            String msg = last == null ? "" : String.valueOf(last.getMessage());
            if (cb != null) MAIN.post(() -> cb.err(code, msg));
        });
    }

    /** Checks whether the signed-in user follows the given artist ID (cached in FOLLOW_CACHE; aborts on 429). */
    static void isFollowingArtist(String artistId, java.util.function.Consumer<Boolean> cb) {
        if (artistId == null || artistId.isEmpty() || !loggedIn()) {
            if (cb != null) MAIN.post(() -> cb.accept(false));
            return;
        }
        Boolean cached = FOLLOW_CACHE.get(artistId);
        if (cached != null) {
            if (cb != null) MAIN.post(() -> cb.accept(cached));
            return;
        }
        if (isRateLimited()) {
            if (cb != null) MAIN.post(() -> cb.accept(false));
            return;
        }
        IO.execute(() -> {
            Boolean res = null;
            boolean rateHit = false;
            // 2026 unified endpoint (/me/library/contains) first, legacy /me/following/contains after; the one that answered
            // is remembered so later checks send one request, not two (Prism 9.5 A1A1). Stops on 429.
            String p1 = "/me/library/contains?uris=" + enc("spotify:artist:" + artistId);
            String p2 = "/me/following/contains?type=artist&ids=" + enc(artistId);
            String[] order = followEndpointMode == 2 ? new String[]{p2}
                    : (followEndpointMode == 1 ? new String[]{p1} : new String[]{p1, p2});
            for (String p : order) {
                if (rateHit || isRateLimited()) break;
                try {
                    JSONObject o = call("GET", p, null);
                    JSONArray a = o == null ? null : o.optJSONArray("items");
                    if (a != null && a.length() > 0) {
                        followEndpointMode = p.startsWith("/me/library") ? 1 : 2;
                        res = a.optBoolean(0, false);
                        break;
                    }
                } catch (ApiError ae) {
                    if (ae.code == 429) rateHit = true;
                } catch (Exception ignored) {}
            }
            if (res != null) FOLLOW_CACHE.put(artistId, res);
            else res = FOLLOW_CACHE.getOrDefault(artistId, false);
            final boolean f = res;
            if (cb != null) MAIN.post(() -> cb.accept(f));
        });
    }

    /** Follows or unfollows an artist (2026 /me/library first; aborts immediately on 429). */
    static void setFollowArtist(String artistId, boolean follow, Cb cb) {
        if (artistId == null || artistId.isEmpty()) {
            if (cb != null) MAIN.post(() -> cb.err(400, "missing artist id"));
            return;
        }
        IO.execute(() -> {
            String method = follow ? "PUT" : "DELETE";
            Exception lastErr = null;
            String artistUri = "spotify:artist:" + artistId;
            try {
                JSONObject o = call(method, "/me/library?uris=" + enc(artistUri), null);
                FOLLOW_CACHE.put(artistId, follow);
                invalidateUserCache();
                if (cb != null) MAIN.post(() -> cb.ok(o));
                return;
            } catch (ApiError ae) {
                lastErr = ae;
                if (ae.code == 429) {
                    if (cb != null) MAIN.post(() -> cb.err(429, String.valueOf(ae.getMessage())));
                    return;
                }
            } catch (Exception e) {
                lastErr = e;
            }
            try {
                String body = new JSONObject().put("uris", new JSONArray().put(artistUri)).toString();
                JSONObject o1b = call(method, "/me/library", body);
                FOLLOW_CACHE.put(artistId, follow);
                invalidateUserCache();
                if (cb != null) MAIN.post(() -> cb.ok(o1b));
                return;
            } catch (ApiError ae) {
                if (ae.code == 429) {
                    if (cb != null) MAIN.post(() -> cb.err(429, String.valueOf(ae.getMessage())));
                    return;
                }
            } catch (Exception ignored) {}
            try {
                JSONObject o2 = call(method, "/me/following?type=artist&ids=" + enc(artistId), null);
                FOLLOW_CACHE.put(artistId, follow);
                invalidateUserCache();
                if (cb != null) MAIN.post(() -> cb.ok(o2));
                return;
            } catch (Exception e2) {
                if (lastErr == null) lastErr = e2;
            }
            int code = lastErr instanceof ApiError ? ((ApiError) lastErr).code : 0;
            String msg = lastErr == null ? "" : String.valueOf(lastErr.getMessage());
            if (cb != null) MAIN.post(() -> cb.err(code, msg));
        });
    }

    /**
     * Fetches upcoming live/offline concerts for an artist via the public Bandsintown REST API
     * on a dedicated background pool so it never slows down Spotify API requests.
     */
    static void fetchArtistEvents(String artistName, java.util.function.Consumer<JSONArray> cb) {
        if (artistName == null || artistName.trim().isEmpty()) {
            if (cb != null) MAIN.post(() -> cb.accept(new JSONArray()));
            return;
        }
        EVENT_IO.execute(() -> {
            JSONArray out = new JSONArray();
            try {
                if (fixtures != null) {
                    JSONObject f = fixtures.apply("EVENTS " + artistName);
                    JSONArray fa = f == null ? null : f.optJSONArray("items");
                    if (fa != null) out = fa;
                } else {
                    String url = "https://rest.bandsintown.com/artists/" + enc(artistName.trim()) + "/events?app_id=prism_music";
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setRequestMethod("GET");
                    c.setConnectTimeout(4000);
                    c.setReadTimeout(5000);
                    c.setRequestProperty("Accept", "application/json");
                    int code = c.getResponseCode();
                    if (code >= 200 && code < 300) {
                        String txt = read(c.getInputStream()).trim();
                        if (txt.startsWith("[")) out = new JSONArray(txt);
                    }
                }
            } catch (Exception ignored) {}
            final JSONArray res = out;
            if (cb != null) MAIN.post(() -> cb.accept(res));
        });
    }

    // ---- helpers ----
    static String enc(String s) {
        try { return URLEncoder.encode(s == null ? "" : s, "UTF-8").replace("+", "%20"); } catch (Exception e) { return ""; }
    }

    static String read(InputStream in) throws Exception {
        if (in == null) return "";
        try (InputStream i = in) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = i.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        }
    }

    private static String random(int n) {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~";
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(chars.charAt(r.nextInt(chars.length())));
        return sb.toString();
    }

    private static String challenge(String verifier) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.encodeToString(d, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- JSON model helpers ----
    static String image(JSONObject o, int prefer) {
        if (o == null) return null;
        JSONArray imgs = o.optJSONArray("images");
        if ((imgs == null || imgs.length() == 0) && o.optJSONObject("album") != null) imgs = o.optJSONObject("album").optJSONArray("images");
        if (imgs == null || imgs.length() == 0) return null;
        // images are sorted widest first; pick the smallest that is >= prefer px
        String best = imgs.optJSONObject(0).optString("url", null);
        for (int i = 0; i < imgs.length(); i++) {
            JSONObject im = imgs.optJSONObject(i);
            if (im == null) continue;
            int w = im.optInt("width", 0);
            if (w == 0 || w >= prefer) best = im.optString("url", best);
        }
        return best;
    }

    static String artists(JSONObject track) {
        JSONArray a = track == null ? null : track.optJSONArray("artists");
        if (a == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(a.optJSONObject(i).optString("name"));
        }
        return sb.toString();
    }

    /** Playlist items moved from "track" to "item" in newer API responses; accept both. */
    static JSONObject itemTrack(JSONObject it) {
        if (it == null) return null;
        JSONObject t = it.optJSONObject("item");
        if (t == null) t = it.optJSONObject("track");
        if (t == null && "track".equals(it.optString("type"))) t = it;
        return t;
    }

    static int total(JSONObject playlist) {
        JSONObject t = playlist.optJSONObject("items");
        if (t == null) t = playlist.optJSONObject("tracks");
        return t == null ? -1 : t.optInt("total", -1);
    }

    static boolean isPremium() { return product == null || "premium".equals(product); }
}
