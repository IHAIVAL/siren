package com.oneuibook.prism;

import android.content.Context;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Multi-provider synced lyrics fetcher with per-provider toggles in Settings:
 *   1) LRCLIB        (lrclib.net — synced LRC & dual-language LRC)
 *   2) NetEase       (music.163.com — word-synced YRC, LRC & native tlyric Korean subtitle track)
 *   3) QQ Music      (c.y.qq.com — LRC & native trans Korean subtitle track)
 *   4) Kugou         (krcs.kugou.com — synced LRC)
 *
 * Never runs awkward machine translation: Korean subtitle lines are displayed under non-Korean lyrics
 * ONLY when the lyric source itself includes a native Korean translation track or dual-language LRC
 * (and only when the app language is Korean and the setting is enabled).
 */
public final class Lyrics {
    private Lyrics() {}

    static final String PREF_KO_TRANS = "lyrics_ko_trans";
    static final String PREF_NAMUWIKI = "lyrics_namuwiki";

    static final String SRC_LRCLIB = "lrclib";
    static final String SRC_NETEASE = "netease";
    static final String SRC_QQ = "qq";
    static final String SRC_KUGOU = "kugou";
    static final String SRC_NAMU = "namuwiki";
    /** Web fallback after Namuwiki (user 2026-12-01): Korean translations and plain lyrics, see {@link LyricsGenius}. */
    static final String SRC_GENIUS = "genius";
    /** Official videos' own captions (user 2026-12-01), see {@link LyricsYouTube}. */
    static final String SRC_YOUTUBE = "youtube";
    /**
     * Blogs and other web pages a web search finds (user 2026-12-01), see {@link LyricsWeb}. Takes in sites such as
     * yure.me too (user 2026-12-02, "유레 강제가 아니라 웹 전체를 대상으로"), so there is no source per site.
     */
    static final String SRC_WEB = "web";
    /** Bugs (벅스) lyrics (user 2026-12-02), see {@link LyricsBugs}. */
    static final String SRC_BUGS = "bugs";

    // 9.5.31: Namuwiki is one of the providers (a toggle in the list, off by default). Musixmatch (9.5.31) removed
    // 2026-12-02 (user, "Musixmatch 빼기"): it needed the user's own API key and gave only part of the lyrics without one.
    // The table and its order: LyricsProviders (2026-12-02: the two arrays were kept side by side by hand before).
    static final String[] PROVIDER_IDS = LyricsProviders.ids();
    static final String[] PROVIDER_NAMES = LyricsProviders.names();

    /** "auto" (the order above) or a provider id that is asked first. Replaces 9.5.30's "Namuwiki first" switch. */
    static final String PREF_PRIORITY = "lyrics_priority";
    static final String PRIORITY_AUTO = "auto";
    /** Settings Musixmatch (removed 2026-12-02) left behind: its API key (encrypted) and what it remembered. */
    private static final String[] REMOVED_PREFS = {"mxm_api_key", "mxm_state"};

    /** Forgets what removed providers left in the settings, once a start. */
    static void forgetRemoved(Context c) {
        android.content.SharedPreferences p = MainActivity.prefs(c);
        android.content.SharedPreferences.Editor e = null;
        for (String k : REMOVED_PREFS) if (p.contains(k)) { if (e == null) e = p.edit(); e.remove(k); }
        if (e != null) e.apply();
    }

    static String providerPrefKey(String id) { return "lyr_src_" + id; }

    static boolean isProviderEnabled(Context c, String id) {
        if (c == null) c = Img.appContext;
        LyricsProviders.Provider pr = LyricsProviders.of(id);
        boolean koreanOnly = pr != null && pr.koreanOnly;
        if (c == null) return !koreanOnly;
        android.content.SharedPreferences p = MainActivity.prefs(c);
        // Namuwiki: on by default in a Korean app (user 2026-12-01); elsewhere off unless 9.5.30's "Namuwiki first" was on
        // Genius (2026-12-01, web fallback after Namuwiki): the same, on by default in a Korean app
        // YouTube's official captions (user 2026-12-01, "지인배포용이니까 약관 무시"): also on by default in a Korean app
        // blogs and other web pages (user 2026-12-01, "나무위키 아닌 블로그, 웹에서도 가사 긁어오게"): the same
        boolean def = !koreanOnly || isKoreanApp(c) || (SRC_NAMU.equals(id) && p.getBoolean(PREF_NAMUWIKI, false));
        return p.getBoolean(providerPrefKey(id), def);
    }

    static boolean namuwikiEnabled(Context c) { return isProviderEnabled(c, SRC_NAMU); }

    /**
     * The providers in the order dragged into in Settings > Lyrics (user 2026-12-01, "가사 우선순위 설정을 끌어서 재배치"),
     * comma separated. Without it: {@link #PROVIDER_IDS}, with the old "asked first" choice ({@link #PREF_PRIORITY}) on top.
     */
    static final String PREF_ORDER = "lyrics_order";

    /** Set once a saved order has had the web search moved above Namuwiki ({@link #order}). */
    static final String PREF_WEB_FIRST = "lyrics_order_web_first";

    /** Set once a saved order has had Bugs moved under the web search ({@link #order}). */
    static final String PREF_BUGS_MOVED = "lyrics_order_bugs_moved";

    /** Every provider, in the order they are asked; a provider added in a later version joins at the end. */
    static String[] order(Context c) {
        if (c == null) c = Img.appContext;
        List<String> out = new ArrayList<>();
        android.content.SharedPreferences p = c == null ? null : MainActivity.prefs(c);
        String saved = p == null ? null : p.getString(PREF_ORDER, null);
        if (saved != null) {
            for (String id : saved.split(",")) if (isProvider(id) && !out.contains(id)) out.add(id);
            // (user 2026-12-02, "벅스가사는 웹 아래 중요도로 빼"): an order saved while Bugs was among the synced-lyrics
            // sources has it moved once to just under the web search; dragged back up afterwards, it stays there
            // (user 2026-12-02, "나무위키보다 웹 검색 결과"): an order saved with Namuwiki above the web search has the web
            // search moved once to just above Namuwiki
            if (!p.getBoolean(PREF_WEB_FIRST, false)) {
                int namu = out.indexOf(SRC_NAMU), web = out.indexOf(SRC_WEB);
                if (namu >= 0 && web > namu) { out.remove(SRC_WEB); out.add(namu, SRC_WEB); }
                p.edit().putString(PREF_ORDER, String.join(",", out)).putBoolean(PREF_WEB_FIRST, true).apply();
            }
            if (!p.getBoolean(PREF_BUGS_MOVED, false)) {
                if (out.remove(SRC_BUGS)) {
                    int under = Math.max(out.indexOf(SRC_WEB), out.indexOf(SRC_NAMU));
                    out.add(under < 0 ? out.size() : under + 1, SRC_BUGS);
                }
                p.edit().putString(PREF_ORDER, String.join(",", out)).putBoolean(PREF_BUGS_MOVED, true).apply();
            }
        } else if (p != null) {
            String v = p.getString(PREF_PRIORITY, null);
            if (v == null && p.getBoolean(PREF_NAMUWIKI, false)) v = SRC_NAMU;
            if (isProvider(v)) out.add(v);
        }
        for (String id : PROVIDER_IDS) if (!out.contains(id)) out.add(id);
        // (user 2026-12-02, "두 묶음으로"): the synced-lyrics sources always come before the ones that fill in
        List<String> grouped = new ArrayList<>(out.size());
        for (String id : out) if (isSyncSource(id)) grouped.add(id);
        for (String id : out) if (!isSyncSource(id)) grouped.add(id);
        return grouped.toArray(new String[0]);
    }

    /**
     * The first group in Settings > Lyrics (user 2026-12-02, "두 묶음으로"): the sources asked for synced lyrics. The
     * others (Namuwiki, web search, YouTube, Genius) fill in translations, pronunciation or plain lyrics afterwards.
     */
    static boolean isSyncSource(String id) { return LyricsProviders.isSync(id); }

    /** Stores the dragged order (and drops the old single "asked first" choice it replaces). */
    static void setOrder(Context c, List<String> ids) {
        MainActivity.prefs(c).edit().putString(PREF_ORDER, String.join(",", ids)).putBoolean(PREF_BUGS_MOVED, true).putBoolean(PREF_WEB_FIRST, true).remove(PREF_PRIORITY).apply();
    }

    /** Stores one group's dragged order: its sources take the places the group holds in the whole order. */
    static void setGroupOrder(Context c, List<String> group) {
        List<String> all = new ArrayList<>(java.util.Arrays.asList(order(c)));
        java.util.Iterator<String> next = group.iterator();
        for (int i = 0; i < all.size() && next.hasNext(); i++) if (group.contains(all.get(i))) all.set(i, next.next());
        setOrder(c, all);
    }

    static boolean isProvider(String id) { return LyricsProviders.of(id) != null; }

    /**
     * The provider asked first, or {@link #PRIORITY_AUTO}. With a dragged order: the first one switched on, unless it is
     * the one the built-in order asks first anyway. Migrates 9.5.30's "Namuwiki first" switch.
     */
    static String priority(Context c) {
        if (c == null) c = Img.appContext;
        if (c == null) return PRIORITY_AUTO;
        android.content.SharedPreferences p = MainActivity.prefs(c);
        if (p.contains(PREF_ORDER)) {
            String first = null, builtIn = null;
            for (String id : order(c)) if (isProviderEnabled(c, id)) { first = id; break; }
            for (String id : PROVIDER_IDS) if (isProviderEnabled(c, id)) { builtIn = id; break; }
            return first == null || first.equals(builtIn) ? PRIORITY_AUTO : first;
        }
        String v = p.getString(PREF_PRIORITY, null);
        if (v == null) v = p.getBoolean(PREF_NAMUWIKI, false) ? SRC_NAMU : PRIORITY_AUTO;
        if (!PRIORITY_AUTO.equals(v) && !isProviderEnabled(c, v)) return PRIORITY_AUTO;   // turned off → back to the list order
        return v;
    }

    static String providerName(String id) { return LyricsProviders.name(id); }

    /** Translation lines under the lyrics: the source's own Korean translation, or machine translation when switched on. */
    static boolean showKoreanSubtitles(Context c) {
        if (c == null) c = Img.appContext;
        if (c == null) return false;
        // the "Korean translation" switch decides (Namuwiki is on by default now, so it must not override it)
        return (isKoreanApp(c) && MainActivity.prefs(c).getBoolean(PREF_KO_TRANS, true))
                || LyricsTranslate.enabled(c);
    }

    /** Only the source's own Korean translations (never machine translation): kept for a Korean app. */
    static boolean wantNativeKorean(Context c) {
        if (c == null) c = Img.appContext;
        return c != null && isKoreanApp(c) && MainActivity.prefs(c).getBoolean(PREF_KO_TRANS, true);
    }

    /**
     * Bumped on every settings change / cache clear. A lookup that was already running under the old settings
     * must not write its result into the cache (memory or disk) afterwards — 9.5.30 let such stale results land,
     * so toggling lyrics settings back and forth could leave songs stuck on "no lyrics" or wrong lyrics.
     */
    private static volatile int generation;
    /** What the last Namuwiki lookup on this thread did, article by article (diagnostics, user 2026-12-01). */
    static final ThreadLocal<StringBuilder> NAMU_LOG = new ThreadLocal<>();
    /** Per song (this run of the app): what happened with Namuwiki, shown from the lyrics' … menu. */
    static final java.util.Map<String, String> NAMU_DIAG = new java.util.concurrent.ConcurrentHashMap<>();

    static String namuDiag(String trackId) { return trackId == null ? null : NAMU_DIAG.get(trackId); }

    /** Songs whose Namuwiki lookup is running now (the lyrics info sheet says "looking" instead of "not asked"). */
    private static final java.util.Set<String> NAMU_BUSY = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static boolean namuBusy(String trackId) { return trackId != null && NAMU_BUSY.contains(trackId); }

    /**
     * The one line above the lyrics (user 2026-12-02, "가사 맨 위에 출처 표기하게 하자", names not addresses): "가사 LRCLIB
     * · 번역 짱짱이의 짱짱한 일상"; the translation part left out when there is none or it is the lyrics' own source.
     */
    static String sourceLine(Context c, Result r) {
        if (r == null || r.source == null || r.source.isEmpty()) return null;
        String name = LyricsWeb.displayName(r);
        String[] parts = r.source.split(" · ");
        String lyr = parts[parts.length - 1];
        if (name != null && lyr.equals("Web")) lyr = name;
        String ts = translationSource(r);
        if (ts != null && name != null) ts = ts.replaceFirst("^Web(?= \\+|$)", java.util.regex.Matcher.quoteReplacement(name));
        String line = c.getString(R.string.lyrics_top_lyrics, lyr);
        if (ts != null && !ts.equals(lyr) && !ts.equals(r.source)) line += " · " + c.getString(R.string.lyrics_top_trans, ts);
        return line;
    }

    /** Where the shown translation comes from: the engine's name, the lyrics' own source, or null for none. */
    static String translationSource(Result r) {
        if (r == null || !hasTranslations(r)) return null;
        String web = r.source == null ? null : r.source.contains("Namuwiki") ? "Namuwiki" : r.source.startsWith("yure.me") ? "yure.me" : r.source.startsWith("YouTube") ? "YouTube"
                : r.source.startsWith("Genius") ? "Genius" : r.source.startsWith("Web") ? "Web"
                : r.source.startsWith("Bugs · ") ? "Bugs" : null;
        if (r.transEngine != null) return web != null ? web + " + " + r.transEngine : r.transEngine;
        return web != null ? web : r.source;
    }

    private static String namuOutcome(NamuMatch nm, Result r) {
        if (nm == null || !nm.hasLyrics()) return "asked: nothing usable found";
        if (r != null && r.source != null && r.source.contains("Namuwiki")) {
            int tr = 0;
            for (Line l : r.lines) if (l.trans != null && !l.trans.isEmpty()) tr++;
            return "asked: used (" + tr + " of " + r.lines.size() + " lines translated, article has " + nm.pairs.size() + ")";
        }
        return "asked: found, but its lines did not match the synced lyrics (another version or page)";
    }

    private static void noteNamu(Player.Track t, String what) {
        if (t == null || t.id == null) return;
        StringBuilder l = NAMU_LOG.get();
        NAMU_DIAG.put(t.id, what + (l != null && l.length() > 0 ? "\n" + l.toString().trim() : ""));
        NAMU_LOG.remove();
    }

    /** Songs whose engine translation already asked Namuwiki again in this run (see resolve). */
    private static final java.util.Set<String> NAMU_RETRIED = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    /** Called on the main thread after a cache clear, so an open lyrics panel reloads with the new settings. */
    static Runnable onCleared;

    static void clearCache(Context c) {
        synchronized (CACHE) { CACHE.clear(); MISSING.clear(); FAILED.clear(); generation++; }
        Context ctx = c != null ? c : Img.appContext;
        LyricsGenius.clear(ctx);
        LyricsYouTube.clear(ctx);
        LyricsWeb.clear(ctx);
        if (ctx != null) {
            for (String dirName : new String[]{"lyrics_v4", "lyrics_v5", "lyrics_v6", "lyrics_v7", "lyrics_v8", "lyrics_v9", "lyrics_v10"}) {
                File d = new File(ctx.getCacheDir(), dirName);
                File[] fs = d.listFiles();
                if (fs != null) for (File f : fs) f.delete();
            }
        }
        settingsChanged();
    }

    /**
     * "다시 찾기" in the lyrics info sheet (user 2026-12-02, "가사 웹 땡겨오기 또 안된다"): [trackId]'s lyrics are looked
     * up again from every source, its "nothing there" memories and once-a-run retries forgotten.
     */
    static void searchAgain(Context c, String trackId) {
        if (trackId == null) return;
        LyricsWeb.forgetSong(trackId);
        LyricsGenius.forgetSong(trackId);
        LyricsYouTube.forgetSong(trackId);
        NAMU_RETRIED.remove(trackId);
        forget(c, trackId);
    }

    /** After a backup put lyrics on the disk: what is in memory goes, and an open lyrics pane reloads from the disk. */
    static void reloadFromDisk() {
        synchronized (CACHE) { CACHE.clear(); MISSING.clear(); FAILED.clear(); generation++; }
        settingsChanged();
    }

    /** Tests: forgets what is in memory (as a new run of the app would), keeping the disk cache. */
    static void clearCacheMemoryForTest() {
        synchronized (CACHE) { CACHE.clear(); MISSING.clear(); FAILED.clear(); }
    }

    /**
     * L1-B6: drops one song's lyrics from the memory cache, "no lyrics" memory and disk cache, then tells an open lyrics
     * pane to reload. Used after lyrics are picked or set back to automatic. A lookup still running is thrown away.
     */
    /**
     * (Pregen, 2026-12-02) drops a song's lyrics from memory only (they stay on disk), unless it is the one playing: a run
     * over hundreds of liked songs does not keep them all in memory.
     */
    static void evict(String trackId) {
        if (trackId == null) return;
        Player.Track now = Player.track;
        if (now != null && trackId.equals(now.id)) return;
        synchronized (CACHE) { CACHE.remove(trackId); }
    }

    static void forget(Context c, String trackId) {
        if (trackId == null) return;
        synchronized (CACHE) { CACHE.remove(trackId); MISSING.remove(trackId); FAILED.remove(trackId); generation++; }
        try {
            File f = file(trackId);
            if (f != null) f.delete();
        } catch (Exception ignored) {}
        settingsChanged();
    }

    /**
     * (2026-12-02) Korean lines found after the lyrics were shown (a lyric video's burned-in translation, see
     * {@link LyricsVideoOcr}): on the main thread, [edit] gets this song's lyrics (memory, else disk) when they are synced,
     * not picked by hand and still without a translation of their own (an engine's may be replaced); when it returns true
     * they are saved and an open lyrics pane reloads.
     */
    static void addLateTranslation(String trackId, java.util.function.Predicate<Result> edit) {
        if (trackId == null) return;
        Spotify.MAIN.post(() -> {
            Result r;
            synchronized (CACHE) { r = CACHE.get(trackId); }
            if (r == null) r = readDisk(trackId);
            // (a video's lines may be read again over a video's lines)
            if (r == null || r.pinned || !r.synced
                    || (r.transEngine == null && hasTranslations(r) && (r.source == null || !r.source.contains("YouTube OCR")))) return;
            if (edit.test(r)) {
                cleanEntities(r);
                writeDisk(trackId, r);
                settingsChanged();
            }
        });
    }

    /** Tells an open lyrics pane to reload (lyrics on/off, providers, translation, Namuwiki). */
    static void settingsChanged() {
        Runnable r = onCleared;
        if (r != null) Spotify.MAIN.post(r);
    }

    static final class Word {
        final long start;
        final long duration;
        final String text;
        Word(long s, long d, String t) { start = s; duration = Math.max(1L, d); text = t; }
    }

    static final class Line {
        final long time;
        long endTime;
        boolean explicitEnd;
        final String text;
        String trans; // native Korean translation line from lyric source (never machine-translated)
        /** L1: how the line sounds, in Hangul (Japanese lyrics only, see LyricsPron; disk key "pr"). */
        String pron;
        final List<Word> words;
        /** {@link #isCreditLine}: 0 not worked out yet, 1 a credit line, 2 a lyric. */
        byte credit;

        Line(long t, String s) { this(t, 0, s, null, null); }
        Line(long t, long end, String s, List<Word> w) { this(t, end, s, null, w); }
        Line(long t, long end, String s, String tr, List<Word> w) {
            time = t; endTime = end; explicitEnd = end > t; text = s; trans = tr; words = w;
        }
    }

    public static final class Result {
        final List<Line> lines = new ArrayList<>();
        boolean synced;
        String source = "";
        /** Machine translation engine that filled {@code trans} (null: the source's own translations or none). */
        String transEngine;
        /** L1-B1: from another version of the song whose length doesn't match (disk key "lz"). */
        boolean loose;
        /** L1-B1: lyrics the user picked by hand (disk key "pn"). */
        boolean pinned;
        /** L1-B1: length in ms of the recording these lyrics belong to, 0 when unknown (disk key "sd"). */
        long srcDurationMs;
        /** The tempo of the recording these lyrics belong to (borrowed lyrics only), 0 when unknown (disk key "sb"). */
        float srcBpm;
        /** L1-B1: the provider's copyright line (disk key "cr"). */
        String copyright;
        /** L1-B1: URL the provider asks to be called when the lyrics are shown (disk key "tk"). */
        String trackingUrl;
        /** The web page the lyrics or translation came from (web search or a page linked by hand; disk key "wp"). */
        String webPage;
        /** That page's name ("짱짱이의 짱짱한 일상"; disk key "wn"). */
        String webName;
    }

    /** Index of the line sung at {@code pos} (ms, sync offset already applied), or -1 before the first one / no lines. */
    static int lineAt(Result r, long pos) {
        if (r == null) return -1;
        int idx = -1;
        // (user 2026-12-02, "가사 아닌부분에 포커스 안들어가게"): a credit line ("作词 : …") is never the sung line
        for (int i = 0; i < r.lines.size(); i++) {
            Line l = r.lines.get(i);
            if (l.time <= pos + 80 && !isCreditLine(l)) idx = i;
        }
        return idx;
    }

    /** Credit lines some providers time like lyrics ("作词 : なとり", "Composer: …", "TME享有本翻译作品的著作权"). */
    private static final Pattern CREDIT_LINE = Pattern.compile("(?i)^\\s*(作词|作詞|作曲|编曲|編曲|词|詞|曲|制作人|製作人|监制|監製|混音|母带|和声|和聲|录音|錄音|"
            + "吉他|贝斯|貝斯|鼓|弦乐|弦樂|出品|发行|發行|OP|SP|lyrics?|lyricist|composer|composed by|written by|words by|music by|"
            + "arranger|arranged by|producer|produced by|mixed by|mastered by|mixing|mastering)\\s*[:：]");

    /** True for a credit or copyright line, not a lyric (worked out once per line). */
    static boolean isCreditLine(Line l) {
        if (l == null) return false;
        if (l.credit == 0) {
            String t = l.text == null ? "" : l.text;
            boolean c = CREDIT_LINE.matcher(t).find() || t.contains("著作权") || t.contains("未经许可") || t.contains("未經許可");
            l.credit = (byte) (c ? 1 : 2);
        }
        return l.credit == 1;
    }

    private static final Map<String, Result> CACHE = new HashMap<>();
    /** track id → time it was found to have no lyrics; retried after {@link #MISSING_TTL_MS} (a network blip isn't forever) */
    private static final Map<String, Long> MISSING = new HashMap<>();
    private static final long MISSING_TTL_MS = 10 * 60_000L;
    /** track id whose last lookup reached no server at all (L1-A4): not remembered as "no lyrics", looked up again */
    private static final java.util.Set<String> FAILED = new java.util.HashSet<>();
    private static final Map<String, List<Consumer<Result>>> PENDING = new HashMap<>();
    // (user 2026-12-03, "미러, 가사 미리 작업하는 속도 좀 빠르게 해줘 … 개느리던데"): the liked songs' run (Pregen) looks up 4
    // songs at once; 6 leaves room for the playing song's own lookup. The lookups wait on the network, not the CPU.
    static final int POOL_THREADS = 6;
    private static final java.util.concurrent.ExecutorService POOL = java.util.concurrent.Executors.newFixedThreadPool(POOL_THREADS);
    private static final Pattern TAG = Pattern.compile("\\[(\\d+):(\\d+)(?:[.:](\\d+))?]");
    private static final Pattern OFFSET_TAG = Pattern.compile("\\[offset:([+-]?\\d+)]", Pattern.CASE_INSENSITIVE);
    private static final Pattern ELRC_WORD = Pattern.compile("<(\\d+):(\\d+)(?:[.:](\\d+))?>([^<]*)");
    private static final Pattern YRC_LINE = Pattern.compile("^\\[(\\d+),(\\d+)](.*)$");
    private static final Pattern YRC_WORD = Pattern.compile("\\((\\d+),(\\d+),\\d+\\)([^(]*)");
    private static final String LRCLIB = "https://lrclib.net/api/";

    static boolean isKoreanApp(Context c) {
        if (c == null) c = Img.appContext;
        if (c == null) return false;
        try {
            String lang = c.getResources().getConfiguration().getLocales().get(0).getLanguage();
            return Locale.KOREAN.getLanguage().equals(lang);
        } catch (Throwable t) { return false; }
    }

    /**
     * Per-track fine sync offset ("nudge") in ms. Positive = the lyrics show earlier (the shown lyrics time is the
     * playback position plus this), negative = later. Up to ±60 s (L1-D1); see {@link LyricsSync} for rate and anchors.
     */
    static long syncOffsetMs(Context c, String trackId) {
        if (c == null || trackId == null) return 0L;
        return MainActivity.prefs(c).getLong("lyr_off_" + trackId, 0L);
    }

    static void setSyncOffsetMs(Context c, String trackId, long ms) {
        if (c == null || trackId == null) return;
        MainActivity.prefs(c).edit().putLong("lyr_off_" + trackId, Math.max(-LyricsSync.MAX_NUDGE_MS, Math.min(LyricsSync.MAX_NUDGE_MS, ms))).apply();
        LyricsSync.invalidate(trackId);
    }

    private static boolean missingNow(String id) {
        Long at = MISSING.get(id);
        if (at == null) return false;
        if (System.currentTimeMillis() - at > MISSING_TTL_MS) { MISSING.remove(id); return false; }
        return true;
    }

    /** True when this song's last lookup failed because no lyrics server could be reached (L1-A4). */
    static boolean lastFailed(String trackId) {
        if (trackId == null) return false;
        synchronized (CACHE) { return FAILED.contains(trackId); }
    }

    static void prefetch(Player.Track t) {
        if (t == null || t.id == null) return;
        synchronized (CACHE) { if (CACHE.containsKey(t.id) || missingNow(t.id)) return; }
        fetch(t, null);
    }

    /** Main thread. Callbacks always run (on the main thread), even when a lookup throws. */
    static void fetch(Player.Track t, Consumer<Result> cb) {
        if (t == null || t.id == null) { if (cb != null) cb.accept(null); return; }
        Result cached;
        boolean miss;
        synchronized (CACHE) {
            cached = CACHE.get(t.id);
            miss = cached == null && missingNow(t.id);
        }
        if (cached != null || miss) { if (cb != null) cb.accept(cached); return; }
        List<Consumer<Result>> waiting = PENDING.get(t.id);
        if (waiting != null) { if (cb != null) waiting.add(cb); return; }
        waiting = new ArrayList<>();
        if (cb != null) waiting.add(cb);
        PENDING.put(t.id, waiting);
        final Context ctx = Img.appContext;
        final int gen = generation;
        POOL.execute(() -> {
            Result r = null;
            boolean failed = false;
            boolean offline;
            LyricsNet.begin();
            try {
                r = resolve(ctx, t, gen);
            } catch (Throwable e) {
                failed = true;   // a broken provider response must not wedge this song's lyrics
            }
            // L1-A4: nothing found, no server answered and a connection failed → a failed lookup, not "no lyrics"
            offline = r == null && LyricsNet.offline();
            final Result res = r;
            final boolean err = failed || offline;
            final boolean netFailed = offline;
            Spotify.MAIN.post(() -> {
                List<Consumer<Result>> cbs = PENDING.remove(t.id);
                if (gen != generation) {
                    // settings changed while this lookup ran: throw it away and look up again with the new settings
                    if (cbs != null && !cbs.isEmpty()) {
                        Consumer<Result> first = cbs.get(0);
                        fetch(t, first);
                        List<Consumer<Result>> again = PENDING.get(t.id);
                        for (int i = 1; i < cbs.size(); i++) { if (again != null) again.add(cbs.get(i)); else cbs.get(i).accept(null); }
                    }
                    return;
                }
                synchronized (CACHE) {
                    if (res != null) CACHE.put(t.id, res);
                    else if (!err) MISSING.put(t.id, System.currentTimeMillis());
                    if (netFailed) FAILED.add(t.id); else FAILED.remove(t.id);
                }
                if (cbs != null) for (Consumer<Result> k : cbs) k.accept(res);
            });
        });
    }

    private static final java.util.Set<String> RELINKED = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    /** A Next.js reference ("$L9", "$Sreact.fragment") read as a line. */
    private static final java.util.regex.Pattern JUNK_LINE = java.util.regex.Pattern.compile("^\\$[A-Za-z@]*[0-9a-f]*(\\.[a-z]+)?$");

    /** True for lyrics with lines that are a page's data rather than words (2026-12-02: yure.me's old reader). */
    static boolean hasJunkLines(Result r) {
        if (r == null) return false;
        for (Line l : r.lines) if (l.text != null && JUNK_LINE.matcher(l.text.trim()).matches()) return true;
        return false;
    }

    /**
     * The fill-in sources' translation for synced lyrics that have none, in the user's order (Settings > Lyrics), as
     * {@link #resolve} asks them after the providers: the first that has this song's Korean lines puts them on. Worker thread.
     */
    static Result fillTranslation(Context ctx, Player.Track t, Result r, boolean wantKoSub,
                                  boolean useNamu, boolean useGenius, boolean useYouTube, boolean useWeb) {
        String artist = primaryArtist(t.artist), title = t.name == null ? "" : t.name.trim();
        for (String id : order(ctx)) {
            if (hasTranslations(r) || !needsKoreanTranslation(r)) break;
            switch (id) {
                case SRC_NAMU:
                    if (useNamu) {
                        NamuMatch nm = fetchNamuFor(t, artist, title, cleanTitle(title));
                        if (nm != null && nm.hasLyrics()) {
                            Result n = resolveWithNamuPriority(nm, r, wantKoSub);
                            if (n != null) r = n;
                        }
                    }
                    break;
                case SRC_YOUTUBE: if (useYouTube) LyricsYouTube.addTranslation(t, r); break;
                case SRC_GENIUS: if (useGenius) LyricsGenius.addTranslation(t, r); break;
                case SRC_BUGS: if (isProviderEnabled(ctx, SRC_BUGS)) addBugsTranslation(ctx, t, r); break;
                case SRC_WEB: if (useWeb) LyricsWeb.addTranslation(t, r); break;
                default: break;
            }
        }
        return r;
    }

    /** Worker thread: disk cache → providers (Namuwiki first when enabled), honouring the current settings. */
    private static Result resolve(Context ctx, Player.Track t, int gen) {
        Result r = readDisk(t.id);
        boolean wantKoSub = wantNativeKorean(ctx);
        boolean useNamu = namuwikiEnabled(ctx);
        boolean useGenius = LyricsGenius.enabled(ctx);
        boolean useYouTube = LyricsYouTube.enabled(ctx);
        boolean useWeb = LyricsWeb.enabled(ctx);
        String prio = priority(ctx);
        boolean dirty = false;
        String namuArtist = primaryArtist(t.artist);
        String namuTitle = t.name == null ? "" : t.name.trim();
        String namuClean = cleanTitle(namuTitle);
        if (r != null && hasJunkLines(r)) r = null;
        // (user 2026-12-02, "가사 출처 블로그인데 안보여줌") web lyrics saved before the page was kept: looked up again once
        if (r != null && r.webPage == null && r.source != null && r.source.startsWith("Web")) r = null;   // saved from a page read wrongly (yure.me's "$L9", 2026-12-02)
        LyricsPin.Entry pin = r == null ? LyricsPin.read(ctx, LyricsPin.keyOf(t)) : null;
        if (pin != null && !pin.getNone() && hasJunkLines(pin.getResult()) && RELINKED.add(String.valueOf(t.id))) {
            // (user 2026-12-02, "유레.미 연결 결과 왜이랴") a page linked by hand that the old reader got wrong: linked again
            // from the same address onto the providers' lyrics; when that finds nothing the song goes back to automatic
            String url = pin.getId();
            LyricsPin.remove(ctx, LyricsPin.keyOf(t));
            if (url.startsWith("https://")) {
                try { LyricsPick.linkUrl(ctx, t, url, lookup(ctx, t, wantKoSub, null)); } catch (Exception ignored) {}
            }
            pin = LyricsPin.read(ctx, LyricsPin.keyOf(t));
            if (pin != null && hasJunkLines(pin.getResult())) { LyricsPin.remove(ctx, LyricsPin.keyOf(t)); pin = null; }
        }
        if (pin != null) {
            // L1-B6: lyrics the user picked (or "no lyrics for this song") win over every provider
            if (pin.getNone()) return null;
            r = pin.getResult();
            r.pinned = true;
            dirty = true;
            // (user 2026-12-03, "싱크 가사 고르기랑 번역가사 고르기 별도로 돌게. 지금은 싱크만 잡아도 번역이 날아감"): synced
            // lyrics picked by hand with the translation left on automatic get it as automatic lyrics do
            boolean syncOnly = pin.getFill() == null && (pin.getSync() != null || isSyncSource(pin.getProvider()));
            if (syncOnly && r.synced && wantKoSub && !hasTranslations(r) && needsKoreanTranslation(r)) {
                r = fillTranslation(ctx, t, r, wantKoSub, useNamu, useGenius, useYouTube, useWeb);
                r.pinned = true;
            }
        } else if (r == null) {
            if (SRC_NAMU.equals(prio)) {
                // Namuwiki asked first: its lyrics / translations win when they belong to this song
                NamuMatch nm = fetchNamuFor(t, namuArtist, namuTitle, namuClean);
                Result other = lookup(ctx, t, wantKoSub, SRC_NAMU);
                r = resolveWithNamuPriority(nm, other, wantKoSub);
                noteNamu(t, namuOutcome(nm, r));
            } else if (!PRIORITY_AUTO.equals(prio)) {
                // another provider asked first: its synced lyrics win; its plain lyrics win unless a synced
                // version of the same text exists elsewhere (then that one supplies the timing)
                Result first = lookupOne(ctx, t, prio, wantKoSub);
                if (first != null && first.synced) r = first;
                else {
                    Result other = lookup(ctx, t, wantKoSub, prio);
                    r = preferPlain(first, other);
                }
            } else {
                r = lookup(ctx, t, wantKoSub, null);
            }
            // the web sources fill in after the providers, in the user's order among themselves (Settings > Lyrics)
            boolean looseDone = false;
            for (String web : order(ctx)) {
              switch (web) {
              case SRC_NAMU: {
            // Namuwiki in the list (not first): fills in when nothing else had lyrics, or adds its Korean
            // translation to synced lyrics of the same song
            if (useNamu && !SRC_NAMU.equals(prio) && (r == null || (wantKoSub && !hasTranslations(r) && needsKoreanTranslation(r)))) {
                NamuMatch nm = fetchNamuFor(t, namuArtist, namuTitle, namuClean);
                if (nm != null && nm.hasLyrics()) r = r == null ? resolveWithNamuPriority(nm, null, wantKoSub) : resolveWithNamuPriority(nm, r, wantKoSub);
                noteNamu(t, namuOutcome(nm, r));
            } else if (!useNamu) {
                noteNamu(t, "not asked: Namuwiki is off in the lyrics providers");
            } else if (r != null && hasTranslations(r)) {
                noteNamu(t, "not asked: " + r.source + " had its own translation");
            }
            // L1-F3 (user 2026-12-01: a live recording showed "no lyrics"): the same song's lyrics from another version
            if (r == null) r = LyricsSearch.loose(ctx, t, wantKoSub);
            looseDone = true;
            break;
              }
            // (user 2026-12-01, "나무위키 말고도 웹 가사들 좀 긁어봐"): Genius after Namuwiki: its Korean translation for
            // lyrics that have none, or its plain lyrics when nothing else had any (asked first: already done above)
            // (user 2026-12-01, "유튜브에 공식이 있고 거기에 자막이 있잖아"): the official video's own captions after
            // Namuwiki and before Genius: its Korean captions as the translation, or its timed lines when nothing had any
              case SRC_YOUTUBE:
            if (useYouTube) {
                if (r == null) { if (!SRC_YOUTUBE.equals(prio)) r = LyricsYouTube.lookupTimed(t, wantKoSub); }
                else if (wantKoSub && !hasTranslations(r) && needsKoreanTranslation(r)) LyricsYouTube.addTranslation(t, r);
            }
            break;
              case SRC_GENIUS:
            if (useGenius) {
                if (r == null) { if (!SRC_GENIUS.equals(prio)) r = LyricsGenius.lookupPlain(t, wantKoSub); }
                else if (wantKoSub && !hasTranslations(r) && needsKoreanTranslation(r)) LyricsGenius.addTranslation(t, r);
            }
            break;
              case SRC_BUGS:
            // (user 2026-12-02, "벅스가사는 웹 아래 중요도로 빼ㅡ 여기 좀 퀄이"): Bugs fills in like the web sources, in their
            // order: its lyrics when nothing had any, or its Korean lines for synced lyrics still without a translation
            if (isProviderEnabled(ctx, SRC_BUGS)) {
                if (r == null) { if (!SRC_BUGS.equals(prio)) r = lookupOne(ctx, t, SRC_BUGS, wantKoSub); }
                else if (wantKoSub && !hasTranslations(r) && needsKoreanTranslation(r)) addBugsTranslation(ctx, t, r);
            }
            break;
              case SRC_WEB:
            // (user 2026-12-01, "나무위키 아닌 블로그, 웹에서도 가사 긁어오게"): blogs a web search finds
            if (useWeb) {
                if (r == null) { if (!SRC_WEB.equals(prio)) r = LyricsWeb.lookupPlain(t, wantKoSub); }
                else if (wantKoSub && !hasTranslations(r) && needsKoreanTranslation(r)) LyricsWeb.addTranslation(t, r);
            }
            break;
              default: break;
              }
            }
            if (!looseDone && r == null) r = LyricsSearch.loose(ctx, t, wantKoSub);
            dirty = r != null;
        }
        // (user 2026-12-02, "나무위키보다 웹 검색 결과(순위순 우선으로)"): saved lyrics whose translation came from an engine,
        // or that have none, ask the web search again first (once per song in a run; yure.me and the like are found by it):
        // its lines may replace the saved ones (retimed), so the saved lines are put back when nothing matched
        if (r != null && !r.pinned && wantKoSub && useWeb && r.source != null && !r.source.contains("Namuwiki")
                && !r.source.startsWith("Genius") && !r.source.startsWith("YouTube") && !r.source.startsWith("Web")
                && (r.transEngine != null || !hasTranslations(r)) && needsKoreanTranslation(r) && LyricsWeb.firstRetry(t.id)) {
            List<Line> saved = new ArrayList<>(r.lines);
            String[] before = new String[r.lines.size()];
            for (int i = 0; i < before.length; i++) { before[i] = r.lines.get(i).trans; r.lines.get(i).trans = null; }
            String eng = r.transEngine;
            r.transEngine = null;
            if (LyricsWeb.addTranslation(t, r)) dirty = true;
            else {
                r.lines.clear();
                r.lines.addAll(saved);
                for (int i = 0; i < before.length; i++) r.lines.get(i).trans = before[i];
                r.transEngine = eng;
            }
        }
        // then Namuwiki (user 2026-12-01, "가사번역 꼬라지. 나무위키 가져온거 맞나?"): a machine translation kept in the disk cache never
        // stood aside for the site's own translation, because the providers are only asked when nothing is cached. Lyrics
        // whose translation came from an engine ask Namuwiki again (once per song in a run of the app); when it has
        // this song's Korean translation, that replaces the engine's lines and the engine only fills what is left.
        // (user 2026-12-01, Vaundy 呼び声: "나무위키 맞아?") also Namuwiki lyrics whose other lines an engine translated
        if (r != null && !r.pinned && wantKoSub && useNamu
                && (r.source == null || !r.source.contains("Namuwiki") || (r.synced && r.transEngine != null))
                && needsKoreanTranslation(r) && NAMU_RETRIED.add(t.id)) {
            NamuMatch nm = fetchNamuFor(t, namuArtist, namuTitle, namuClean);
            String why = nm == null ? "nothing usable found" : nm.pairs.size() < 3 ? "article has no translated lines" : null;
            if (why != null) noteNamu(t, "asked again (saved lyrics were from " + r.source + "): " + why);
            if (nm != null && nm.pairs.size() >= 3) {
                String[] before = new String[r.lines.size()], beforeP = new String[r.lines.size()];
                for (int i = 0; i < before.length; i++) {
                    before[i] = r.lines.get(i).trans; r.lines.get(i).trans = null;
                    beforeP[i] = r.lines.get(i).pron; r.lines.get(i).pron = null;
                }
                String eng = r.transEngine, src = r.source;
                r.transEngine = null;
                if (src != null) r.source = src.replaceFirst("^(Namuwiki · )+", "");
                Result merged = resolveWithNamuPriority(nm, r, true);
                if (merged == r && hasTranslations(r)) {
                    dirty = true;
                    noteNamu(t, "asked again: Namuwiki's translation replaced the saved one");
                } else {
                    noteNamu(t, "asked again: Namuwiki's lines did not match these lyrics (another version or page)");
                    for (int i = 0; i < before.length; i++) { r.lines.get(i).trans = before[i]; r.lines.get(i).pron = beforeP[i]; }
                    r.transEngine = eng;
                    r.source = src;
                }
            }
        }
        // the same for YouTube's official captions, then Genius (once per song in a run, after Namuwiki)
        if (r != null && !r.pinned && wantKoSub && useYouTube && r.source != null && !r.source.contains("Namuwiki") && !r.source.startsWith("Web")
                && !r.source.startsWith("YouTube") && !r.source.startsWith("Genius") && (r.transEngine != null || !hasTranslations(r))
                && needsKoreanTranslation(r) && LyricsYouTube.firstRetry(t.id)) {
            String[] before = new String[r.lines.size()];
            for (int i = 0; i < before.length; i++) { before[i] = r.lines.get(i).trans; r.lines.get(i).trans = null; }
            String eng = r.transEngine;
            r.transEngine = null;
            if (LyricsYouTube.addTranslation(t, r)) dirty = true;
            else {
                for (int i = 0; i < before.length; i++) r.lines.get(i).trans = before[i];
                r.transEngine = eng;
            }
        }
        // the same for Genius (once per song in a run, after Namuwiki): saved lyrics translated by an engine, or not at all
        if (r != null && !r.pinned && wantKoSub && useGenius && r.source != null && !r.source.contains("Namuwiki") && !r.source.startsWith("Web")
                && !r.source.startsWith("Genius") && !r.source.startsWith("YouTube") && (r.transEngine != null || !hasTranslations(r))
                && needsKoreanTranslation(r) && LyricsGenius.firstRetry(t.id)) {
            String[] before = new String[r.lines.size()];
            for (int i = 0; i < before.length; i++) { before[i] = r.lines.get(i).trans; r.lines.get(i).trans = null; }
            String eng = r.transEngine;
            r.transEngine = null;
            if (LyricsGenius.addTranslation(t, r)) dirty = true;
            else {
                for (int i = 0; i < before.length; i++) r.lines.get(i).trans = before[i];
                r.transEngine = eng;
            }
        }
        // L1 (user 2026-12-01, "가사 발음"): a Hangul pronunciation line for Japanese lyrics; NetEase's romaji lines when the
        // lyrics came from elsewhere (one search and one request, once: the lines are kept in the disk cache)
        if (r != null && LyricsPron.wanted(ctx) && LyricsPron.isJapanese(r)) {
            // (the site's pronunciation stays; the app's fills only the lines without one)
            Result roma = !hasPron(r) && r.synced && (r.source == null || !r.source.startsWith("NetEase")) ? netEaseRomaji(t) : null;
            if (LyricsPron.fill(r, roma)) dirty = true;
        }
        if (r != null && !wantKoSub && r.transEngine == null) {
            for (Line l : r.lines) l.trans = null;   // r is this lookup's own copy (fresh or read from disk)
        }
        // machine translation (off unless chosen in settings), only for the lines the source has no translation of its
        // own for (user 2026-12-01: original > the site's Korean translation > pronunciation > the engine for the rest)
        if (r != null && r.transEngine == null && !allTranslated(r) && LyricsTranslate.enabled(ctx)) {
            if (LyricsTranslate.translate(ctx, r)) dirty = true;
        }
        // only results made under the current settings reach the disk cache
        cleanEntities(r);   // (user 2026-12-01, 美電球: "&lsquo;" shown) whatever the source, before it is shown or saved
        if (dirty && r != null && gen == generation) writeDisk(t.id, r);
        // (user 2026-12-02, "번역은 있는데 자막으로 되어있진 않고 영상만 있는건 어쩌지"): no translation of its own anywhere:
        // a fan lyric video's burned-in Korean lines are read in the background and put on these lyrics when they line up
        if (r != null && !r.pinned && r.synced && wantKoSub && useYouTube && LyricsVideoOcr.enabled(ctx) && needsKoreanTranslation(r)
                && (r.transEngine != null || !hasTranslations(r) || LyricsVideoOcr.reapplies(ctx, r, t.id))) LyricsVideoOcr.request(ctx, t);
        return r;
    }

    private static boolean hasPron(Result r) {
        for (Line l : r.lines) if (l.pron != null) return true;
        return false;
    }

    /**
     * What the lyrics screens show. Synced lyrics of another version whose length differs (L1-F4) are shown with borrowed
     * timing (user 2026-12-01, "시작부만 맞추면 엥간한건 맞고든"): their first sung line moved to where this recording's
     * singing starts, guessed or marked by the user, under a note that the timing is approximate; see {@link LyricsBorrow}.
     * Until then (L1-F4) they were shown without timing until the user adjusted their sync.
     */
    static Result forDisplay(Context c, String trackId, Result r) {
        if (c == null || r == null || !r.synced || !r.loose || LyricsSync.hasCurve(c, trackId, r)) return r;
        Player.Track t = Player.track;
        boolean same = t != null && trackId != null && trackId.equals(t.id);
        // (user 2026-12-02, "BPM 비교해서 간격 조정하기") this recording's tempo, then the lyrics are spaced again
        if (same && r.srcBpm > 0f && TrackBpm.cached(trackId) <= 0f) TrackBpm.request(c, t, Lyrics::settingsChanged);
        return LyricsBorrow.forTrack(c, trackId, same ? t.name : null, same ? t.duration : 0L, r,
                c.getString(R.string.lyr_other_version_timed));
    }

    /** A copy of {@code r} shown without timing, {@code note} as its first line ({@code r} itself when it can't be copied). */
    static Result withoutTiming(String trackId, Result r, String note) {
        try {
            Result d = fromJson(toJson(trackId == null ? "" : trackId, r));
            if (d == null) return r;
            d.synced = false;
            d.lines.add(0, new Line(0, note));
            return d;
        } catch (Exception e) {
            return r;
        }
    }

    /** Preferred provider gave plain lyrics: keep them, unless {@code other} is a synced version of the same text. */
    private static Result preferPlain(Result first, Result other) {
        if (first == null) return other;
        if (other != null && other.synced && !other.lines.isEmpty()) {
            List<String> plain = new ArrayList<>();
            for (Line l : first.lines) plain.add(l.text);
            int need = Math.max(2, Math.min(other.lines.size(), plain.size()) / 4);
            if (countPlainOverlap(other, plain) >= need) { other.source = first.source + " · " + other.source; return other; }
        }
        return first;
    }

    /**
     * Bugs' Korean lines for {@code r} (synced lyrics from another provider without a translation): each line of Bugs'
     * lyrics with its translation is a pair, put onto {@code r}'s lines as a web page's pairs are (retimed onto them).
     */
    private static void addBugsTranslation(Context c, Player.Track t, Result r) {
        Result b = lookupOne(c, t, SRC_BUGS, true);
        if (b == null || !hasTranslations(b)) return;
        List<String[]> pairs = new ArrayList<>();
        for (Line l : b.lines) {
            if (l.text == null || l.trans == null || l.trans.isEmpty()) continue;
            pairs.add(l.pron == null || l.pron.isEmpty() ? new String[]{l.text, l.trans} : new String[]{l.text, l.trans, l.pron});
        }
        if (pairs.size() < 3) return;
        if (LyricsWeb.applyPairs(r, pairs) > 0) r.source = r.source == null || r.source.isEmpty() ? "Bugs" : "Bugs · " + r.source;
    }

    /**
     * Asks one provider for {@code t}'s lyrics as it answers them (before {@link #extractDualKoreanLines} and
     * {@link #finish}); null for none or a provider asked otherwise (Namuwiki). The one place each provider's lookup is
     * called from ({@link #lookup}, {@link #lookupOne}).
     */
    static Result askProvider(Player.Track t, String id, boolean wantKoSub) {
        String artist = primaryArtist(t.artist), name = t.name == null ? "" : t.name.trim(), clean = cleanTitle(name);
        switch (id) {
            case SRC_LRCLIB: return lookupLrclib(artist, name, clean, t.album, t.duration / 1000L);
            case SRC_NETEASE: return lookupNetEase(artist, name, clean, t.duration, wantKoSub);   // YRC word sync + native Korean tlyric
            case SRC_QQ: return lookupQqMusic(artist, name, clean, t.duration, wantKoSub);       // LRC + native Korean trans track
            case SRC_BUGS: return LyricsBugs.lookup(artist, name, clean);                       // Korean service, synced
            case SRC_KUGOU: return lookupKugou(artist, clean, t.duration);
            case SRC_GENIUS: return LyricsGenius.lookupPlain(t, wantKoSub);
            case SRC_YOUTUBE: return LyricsYouTube.lookupTimed(t, wantKoSub);
            case SRC_WEB: return LyricsWeb.lookupPlain(t, wantKoSub);
            default: return null;
        }
    }

    /** One provider only (for "ask this one first"). */
    private static Result lookupOne(Context c, Player.Track t, String id, boolean wantKoSub) {
        Result r = null;
        try {
            r = askProvider(t, id, wantKoSub);
        } catch (Exception ignored) {}
        if (r == null) return null;
        if (wantKoSub) extractDualKoreanLines(r);
        return finish(r, t.duration, wantKoSub);
    }

    /** Self test (Settings > Debug): one provider for [t], asked as the lookup asks it. Worker thread. */
    static Result probeProvider(Context c, Player.Track t, String id) {
        return lookupOne(c, t, id, wantNativeKorean(c));
    }

    /** Self test: Namuwiki for [t] as the lookup asks it, what it tried added to [log]. Worker thread. */
    static NamuMatch probeNamu(Player.Track t, StringBuilder log) {
        String artist = primaryArtist(t.artist), name = t.name == null ? "" : t.name.trim();
        try {
            return fetchNamuFor(t, artist, name, cleanTitle(name));
        } finally {
            StringBuilder l = NAMU_LOG.get();
            if (l != null && log != null) log.append(l);
            NAMU_LOG.remove();
        }
    }

    /**
     * All enabled providers in the user's order ({@link #order}); {@code skip} = a provider already asked (null for none).
     * Synced lyrics with the song's own Korean lines win at once; synced lyrics without them win unless a provider that
     * can carry them ({@link LyricsProviders.Provider#translating}) has them further down; then the first plain lyrics.
     * Only the synced-lyrics group is asked here; the others fill in afterwards ({@link #resolve}).
     */
    static Result lookup(Context c, Player.Track t, boolean wantKoSub, String skip) {
        Result bestSynced = null;
        int bestRank = Integer.MAX_VALUE;
        Result plainFallback = null;
        Result mixedFallback = null;
        for (String id : order(c)) {
            if (!isSyncSource(id) || id.equals(skip) || !isProviderEnabled(c, id)) continue;
            // (word-timed lyrics are in hand: only a provider that may have them with Korean lines is still worth asking)
            if (bestRank <= 1 && !LyricsProviders.isTranslating(id)) continue;
            Result r = askProvider(t, id, wantKoSub);
            if (r == null) continue;
            if (wantKoSub) extractDualKoreanLines(r);
            // (user 2026-12-02, "Cry Baby" with Korean lines in the originals' places: "싱크 원본을 바꾸니까 멀쩡해짐")
            if (r.synced && mixedKorean(r)) { if (mixedFallback == null) mixedFallback = r; continue; }
            if (r.synced) {
                int rank = syncRank(r, wantKoSub);
                if (rank == 0) return finish(r, t.duration, wantKoSub);
                // (ties: the provider asked first, the user's order)
                if (rank < bestRank) { bestSynced = r; bestRank = rank; }
            } else if (plainFallback == null) plainFallback = r;
        }
        if (bestSynced != null) return finish(bestSynced, t.duration, wantKoSub);
        if (plainFallback != null) return finish(plainFallback, t.duration, wantKoSub);
        if (mixedFallback != null) return finish(mixedFallback, t.duration, wantKoSub);
        return null;
    }

    /**
     * Which synced lyrics win (user 12-03 22:25, "단어 싱크 최우선 ... 인기도 대부분 안주면 출처순 우선"), smaller first:
     * 0 word-timed and complete (the song's own Korean lines, or none needed), 1 word-timed, 2 line-timed and complete,
     * 3 line-timed. Ties go to the provider first in the user's order (no provider gives a popularity to rank by).
     */
    static int syncRank(Result r, boolean wantKoSub) {
        boolean complete = hasTranslations(r) || !wantKoSub || !needsKoreanTranslation(r);
        return (hasWordTiming(r) ? 0 : 2) + (complete ? 0 : 1);
    }

    /** Some line carries its words' own timing. */
    static boolean hasWordTiming(Result r) {
        for (Line l : r.lines) if (l.words != null && !l.words.isEmpty()) return true;
        return false;
    }

    /**
     * A foreign song's synced lyrics with Korean lines timed as lines of their own, in the originals' places (user
     * 2026-12-02, Official HIGE DANdism "Cry Baby": "걍 얘가 이상해", fine with another synced source): at least half the
     * lines are Japanese or Chinese (or nearly all in Latin letters) and at least 2 lines, a tenth of them, are Korean only with nothing under them.
     * Such lyrics are taken only when no provider has others.
     */
    static boolean mixedKorean(Result r) {
        if (r == null || r.lines.isEmpty()) return false;
        int cjk = 0, latin = 0, korean = 0;
        for (Line l : r.lines) {
            int m = scripts(l.text);
            if ((m & 2) != 0) cjk++;
            else if ((m & 9) != 0) latin++;
            else if ((m & 4) != 0 && (l.trans == null || l.trans.isEmpty())) korean++;
        }
        int n = r.lines.size();
        // (a Korean song half in English is not this: lines in Latin letters count only when nearly all are)
        boolean foreignSong = cjk * 2 >= n || (cjk + latin) * 10 >= n * 8;
        return foreignSong && korean >= 2 && korean * 10 >= n;
    }

    static Result finish(Result r, long trackDurationMs, boolean wantKoSub) {
        if (!wantKoSub) for (Line l : r.lines) l.trans = null;
        return finalizeEndTimes(r, trackDurationMs);
    }

    static String primaryArtist(String a) {
        if (a == null) return "";
        int i = a.indexOf(',');
        if (i > 0) a = a.substring(0, i);
        int j = a.indexOf('&');
        if (j > 0) a = a.substring(0, j);
        return a.trim();
    }

    /** Penalizes mismatched variants (live / remix / acoustic / cover / sped up) when the target track isn't one. */
    static boolean isVersionMismatch(String targetTitle, String candTitle) {
        String t = targetTitle == null ? "" : targetTitle.toLowerCase(Locale.ROOT);
        String c = candTitle == null ? "" : candTitle.toLowerCase(Locale.ROOT);
        String[] tags = {"live", "remix", "acoustic", "instrumental", "karaoke", "sped up", "slowed", "nightcore", "cover", "piano ver"};
        for (String tag : tags) {
            if (c.contains(tag) && !t.contains(tag)) return true;
        }
        return false;
    }

    static String norm(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /**
     * User 2026-12-01 (a live track, "Koikaze ni nosete - DOME TOUR 2026 ..." by Vaundy, got a Chinese song's lyrics): a
     * search hit is only taken when its title or its artist is the song's; one that shares neither (a near duration is
     * not enough) is skipped, and no lyrics are better than another song's.
     */
    static boolean sameTitle(String clean, String cand) {
        String a = norm(clean), b = norm(cleanTitle(cand));
        return !a.isEmpty() && !b.isEmpty() && (a.contains(b) || b.contains(a));
    }

    static boolean sameArtist(String artist, String cand) {
        String a = norm(artist), b = norm(cand);
        return !a.isEmpty() && !b.isEmpty() && (a.contains(b) || b.contains(a));
    }

    /** The names in a search hit's artist array ({@code name} of each), joined. */
    private static String names(JSONArray arr) {
        if (arr == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) sb.append(o.optString("name", "")).append(' ');
        }
        return sb.toString();
    }

    /**
     * Not this song. User 2026-12-01 (a local file of Vaundy's "逆光" showed another Vaundy song's lyrics): a hit by the
     * same artist whose title is different was taken when its length was close, which a live recording's length can
     * be by chance. A title and an artist only count as different when they are written in the same script (a
     * romanized Spotify title and the provider's Japanese title can't be compared). So:
     * <ul>
     * <li>same title and same artist: this song;</li>
     * <li>same title, the artist unknown or in another script: this song (as before);</li>
     * <li>same title, another artist in the same script: only the exact title with {@code lengthsClose} (a cover
     *     sings the same words);</li>
     * <li>same artist, the title in another script: only with {@code lengthsClose};</li>
     * <li>same artist, another title in the same script, or neither: not this song.</li>
     * </ul>
     * {@code lengthsClose}: both lengths known and within the provider's limit. No lyrics beat another song's.
     */
    static boolean unrelated(String artist, String clean, String candTitle, String candArtists, boolean lengthsClose) {
        String ca = candArtists == null ? "" : candArtists;
        boolean artistOk = false;
        for (String one : ca.split("[,&/、]| feat\\.? | ft\\.? ")) if (sameArtist(artist, one.trim())) { artistOk = true; break; }
        if (sameTitle(clean, candTitle)) {
            if (artistOk || norm(ca).isEmpty() || !sameScript(artist, ca)) return false;
            return !(lengthsClose && norm(clean).equals(norm(cleanTitle(candTitle))));
        }
        if (!artistOk) return true;
        return !(lengthsClose && !sameScript(clean, cleanTitle(candTitle)));
    }

    /** Writing systems in {@code s}: 1 Latin, 2 Han or kana, 4 Hangul, 8 any other letters. */
    static int scripts(String s) {
        int m = 0;
        if (s == null) return 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (!Character.isLetter(cp)) continue;
            Character.UnicodeScript sc = Character.UnicodeScript.of(cp);
            if (sc == Character.UnicodeScript.LATIN) m |= 1;
            else if (sc == Character.UnicodeScript.HAN || sc == Character.UnicodeScript.HIRAGANA || sc == Character.UnicodeScript.KATAKANA) m |= 2;
            else if (sc == Character.UnicodeScript.HANGUL) m |= 4;
            else m |= 8;
        }
        return m;
    }

    /** Both written (at least partly) in the same script, so a difference between them means something. */
    static boolean sameScript(String a, String b) {
        return (scripts(a) & scripts(b)) != 0;
    }

    // ---- Provider 1: LRCLIB ----
    private static Result lookupLrclib(String artist, String name, String clean, String album, long dur) {
        String q = "artist_name=" + Spotify.enc(artist) + "&track_name=" + Spotify.enc(name);
        Result plain = null;
        try {
            JSONObject o = getObj(LRCLIB + "get-cached?" + q + "&album_name=" + Spotify.enc(album == null ? "" : album) + "&duration=" + dur, 5000);
            if (o != null && (dur <= 0 || Math.abs((long) o.optDouble("duration", dur) - dur) <= 4)) {
                Result r = parse(o.optString("syncedLyrics", ""), o.optString("plainLyrics", ""));
                if (r != null) { r.source = "LRCLIB"; if (r.synced) return r; plain = r; }
            }
        } catch (Exception ignored) {}
        Result r = searchLrclib(q, artist, name, dur);
        if (r != null) { r.source = "LRCLIB"; if (r.synced) return r; if (plain == null) plain = r; }
        if (!clean.equals(name)) {
            r = searchLrclib("artist_name=" + Spotify.enc(artist) + "&track_name=" + Spotify.enc(clean), artist, clean, dur);
            if (r != null) { r.source = "LRCLIB"; if (r.synced) return r; if (plain == null) plain = r; }
        }
        r = searchLrclib("q=" + Spotify.enc((artist + " " + clean).trim()), artist, clean, dur);
        if (r != null) { r.source = "LRCLIB"; if (r.synced) return r; if (plain == null) plain = r; }
        try {
            JSONObject o = getObj(LRCLIB + "get?" + q + "&duration=" + dur, 7000);
            if (o != null && (dur <= 0 || Math.abs((long) o.optDouble("duration", dur) - dur) <= 4)) {
                r = parse(o.optString("syncedLyrics", ""), o.optString("plainLyrics", ""));
                if (r != null) { r.source = "LRCLIB"; if (r.synced) return r; if (plain == null) plain = r; }
            }
        } catch (Exception ignored) {}
        return plain;
    }

    private static Result searchLrclib(String q, String wantArtist, String wantTitle, long dur) {
        try {
            String body = getText(LRCLIB + "search?" + q, 5500);
            if (body == null) return null;
            JSONArray a = new JSONArray(body);
            JSONObject best = null;
            long bestScore = Long.MAX_VALUE;
            String nTitle = norm(cleanTitle(wantTitle));
            String nArtist = norm(wantArtist);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String cTitle = o.optString("trackName", "");
                String cArtist = o.optString("artistName", "");
                if (isVersionMismatch(wantTitle, cTitle)) continue;
                long cd = (long) o.optDouble("duration", 0);
                long d = Math.abs(cd - dur);
                if (unrelated(wantArtist, cleanTitle(wantTitle), cTitle, cArtist, dur > 0 && cd > 0 && d <= 4)) continue;
                if (dur > 0 && d > 4) continue;
                boolean synced = !o.isNull("syncedLyrics") && !o.optString("syncedLyrics", "").isEmpty();
                boolean plain = !o.isNull("plainLyrics") && !o.optString("plainLyrics", "").isEmpty();
                if (!synced && !plain) continue;
                long score = d * 25 + (synced ? 0 : 200);
                if (!nTitle.isEmpty() && !norm(cleanTitle(cTitle)).contains(nTitle) && !nTitle.contains(norm(cleanTitle(cTitle)))) score += 120;
                if (!nArtist.isEmpty() && !norm(cArtist).contains(nArtist) && !nArtist.contains(norm(cArtist))) score += 120;
                if (score < bestScore) { bestScore = score; best = o; }
            }
            return best == null ? null : parse(best.optString("syncedLyrics", ""), best.optString("plainLyrics", ""));
        } catch (Exception e) { return null; }
    }

    // ---- Provider 2: NetEase Cloud Music (YRC + LRC + native Korean tlyric) ----
    private static Result lookupNetEase(String artist, String origTitle, String clean, long durMs, boolean wantKoSub) {
        try {
            long bestId = pickNetEase(artist, origTitle, clean, durMs);
            if (bestId <= 0) return null;
            return netEaseLyrics(bestId, wantKoSub);
        } catch (Exception ignored) {}
        return null;
    }

    /** The NetEase song that is this track (same checks as the lyrics lookup), or -1. */
    static long pickNetEase(String artist, String origTitle, String clean, long durMs) {
        String kw = (artist + " " + clean).trim();
        if (kw.isEmpty()) return -1;
        // L1-A3: the web search sometimes answers with an encrypted result; LyricsSearch falls back to cloudsearch
        List<LyricsCandidate> songs = LyricsSearch.netEaseSongs(kw);
        if (songs.isEmpty()) return -1;
        long bestId = -1, bestScore = Long.MAX_VALUE;
        String nTitle = norm(clean);
        for (int i = 0; i < songs.size(); i++) {
            LyricsCandidate item = songs.get(i);
            String cname = item.title;
            if (isVersionMismatch(origTitle, cname)) continue;
            long d = item.durationMs;
            long diff = (durMs > 0 && d > 0) ? Math.abs(d - durMs) : 0;
            if (unrelated(artist, clean, cname, item.artist, durMs > 0 && d > 0 && diff <= 4500)) continue;
            if (durMs > 0 && d > 0 && diff > 4500) continue;
            long score = diff + i * 150L;
            if (!nTitle.isEmpty() && !norm(cleanTitle(cname)).contains(nTitle) && !nTitle.contains(norm(cleanTitle(cname)))) score += 3000;
            try {
                if (score < bestScore) { bestScore = score; bestId = Long.parseLong(item.id); }
            } catch (NumberFormatException ignored) {}
        }
        return bestId;
    }

    /**
     * L1 (pronunciation): the romaji lyrics NetEase keeps for a Japanese song ({@code romalrc}), as timed lines, for a
     * result that came from another provider. Null when the song or its romaji is not there.
     */
    static Result netEaseRomaji(Player.Track t) {
        try {
            String clean = cleanTitle(t.name == null ? "" : t.name.trim());
            long id = pickNetEase(primaryArtist(t.artist), t.name == null ? "" : t.name.trim(), clean, t.duration);
            if (id <= 0) return null;
            JSONObject lyr = getObj("https://music.163.com/api/song/lyric?id=" + id + "&lv=1&rv=1", 5500);
            return lyr == null ? null : romajiOf(lyr);
        } catch (Exception ignored) {}
        return null;
    }

    private static Result romajiOf(JSONObject lyr) {
        JSONObject roma = lyr.optJSONObject("romalrc");
        String s = roma == null ? "" : roma.optString("lyric", "");
        if (s.trim().isEmpty()) return null;
        Result r = parse(s, "");
        return r != null && r.synced ? r : null;
    }

    /** NetEase lyrics of one song id: YRC word-sync, else LRC, plus its Korean tlyric when wanted. Null if none. */
    static Result netEaseLyrics(long id, boolean wantKoSub) {
        try {
            // (rv: NetEase's romaji lines for Japanese songs, for the pronunciation line)
            JSONObject lyr = getObj("https://music.163.com/api/song/lyric?id=" + id + "&lv=1&yv=1&tv=1&rv=1", 5500);
            if (lyr == null) return null;
            Result out = null;
            JSONObject yrc = lyr.optJSONObject("yrc");
            if (yrc != null) {
                Result r = parseYrc(yrc.optString("lyric", ""));
                if (r != null && r.synced) { r.source = "NetEase"; out = r; }
            }
            if (out == null) {
                JSONObject lrc = lyr.optJSONObject("lrc");
                if (lrc != null) {
                    Result r = parse(lrc.optString("lyric", ""), "");
                    if (r != null) { r.source = "NetEase"; out = r; }
                }
            }
            if (out != null && wantKoSub) {
                JSONObject tlyr = lyr.optJSONObject("tlyric");
                String tStr = tlyr == null ? "" : tlyr.optString("lyric", "");
                if (hasHangul(tStr)) {
                    Result tr = parse(tStr, "");
                    if (tr != null && tr.synced) mergeTranslationByTime(out, tr);
                }
            }
            if (out != null) LyricsPron.fill(out, romajiOf(lyr));
            return out;
        } catch (Exception ignored) {}
        return null;
    }

    // ---- Provider 3: QQ Music (LRC + native Korean trans track) ----
    private static Result lookupQqMusic(String artist, String origTitle, String clean, long durMs, boolean wantKoSub) {
        try {
            String kw = (artist + " " + clean).trim();
            if (kw.isEmpty()) return null;
            JSONObject s = getObj("https://c.y.qq.com/soso/fcgi-bin/client_search_cp?w=" + Spotify.enc(kw) + "&p=1&n=8&format=json", 5500);
            JSONObject data = s == null ? null : s.optJSONObject("data");
            JSONObject songObj = data == null ? null : data.optJSONObject("song");
            JSONArray list = songObj == null ? null : songObj.optJSONArray("list");
            if (list == null || list.length() == 0) return null;
            String bestMid = null;
            long bestScore = Long.MAX_VALUE;
            String nTitle = norm(clean);
            for (int i = 0; i < list.length(); i++) {
                JSONObject item = list.optJSONObject(i);
                if (item == null) continue;
                String cname = item.optString("songname", "");
                if (isVersionMismatch(origTitle, cname)) continue;
                long dMs = item.optLong("interval", 0) * 1000L;
                long diff = (durMs > 0 && dMs > 0) ? Math.abs(dMs - durMs) : 0;
                if (unrelated(artist, clean, cname, names(item.optJSONArray("singer")), durMs > 0 && dMs > 0 && diff <= 4500)) continue;
                if (durMs > 0 && dMs > 0 && diff > 4500) continue;
                long score = diff + i * 150L;
                if (!nTitle.isEmpty() && !norm(cleanTitle(cname)).contains(nTitle) && !nTitle.contains(norm(cleanTitle(cname)))) score += 3000;
                if (score < bestScore) { bestScore = score; bestMid = item.optString("songmid", null); }
            }
            if (bestMid == null || bestMid.isEmpty()) return null;
            return qqLyrics(bestMid, wantKoSub);
        } catch (Exception ignored) {}
        return null;
    }

    /** QQ Music lyrics of one songmid (LRC), plus its Korean trans track when wanted. Null if none. */
    static Result qqLyrics(String songmid, boolean wantKoSub) {
        try {
            String lyrUrl = "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?songmid=" + Spotify.enc(songmid) + "&format=json&nobase64=0";
            JSONObject lyr = getObjWithHeader(lyrUrl, "Referer", "https://y.qq.com/", 5500);
            if (lyr == null) return null;
            String b64 = lyr.optString("lyric", "");
            if (b64.isEmpty()) return null;
            String lrcStr = new String(Base64.decode(b64, Base64.DEFAULT), StandardCharsets.UTF_8);
            Result out = parse(lrcStr, "");
            if (out == null) return null;
            out.source = "QQ Music";
            if (wantKoSub) {
                String tb64 = lyr.optString("trans", "");
                if (!tb64.isEmpty()) {
                    String tStr = new String(Base64.decode(tb64, Base64.DEFAULT), StandardCharsets.UTF_8);
                    if (hasHangul(tStr)) {
                        Result tr = parse(tStr, "");
                        if (tr != null && tr.synced) mergeTranslationByTime(out, tr);
                    }
                }
            }
            return out;
        } catch (Exception ignored) {}
        return null;
    }

    // ---- Provider 4: Kugou Lyrics (strict duration check) ----
    private static Result lookupKugou(String artist, String title, long durMs) {
        try {
            String kw = (artist.isEmpty() ? title : artist + "-" + title).trim();
            if (kw.isEmpty()) return null;
            String url = "https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=" + Spotify.enc(kw)
                    + (durMs > 0 ? "&duration=" + durMs : "");
            JSONObject s = getObj(url, 5500);
            JSONArray cands = s == null ? null : s.optJSONArray("candidates");
            if (cands == null || cands.length() == 0) return null;
            JSONObject best = null;
            long bestDiff = Long.MAX_VALUE;
            for (int i = 0; i < cands.length(); i++) {
                JSONObject c = cands.optJSONObject(i);
                if (c == null) continue;
                long d = c.optLong("duration", 0);
                long diff = (durMs > 0 && d > 0) ? Math.abs(d - durMs) : 0;
                if (unrelated(artist, title, c.optString("song", ""), c.optString("singer", ""), durMs > 0 && d > 0 && diff <= 4500)) continue;
                if (durMs > 0 && d > 0 && diff > 4500) continue;
                if (diff < bestDiff) { bestDiff = diff; best = c; }
            }
            if (best == null) return null;
            String id = best.optString("id", "");
            String key = best.optString("accesskey", "");
            if (id.isEmpty() || key.isEmpty()) return null;
            return kugouLyrics(id, key);
        } catch (Exception ignored) {}
        return null;
    }

    /** Kugou lyrics download for one search candidate (id + accesskey). Null if none. */
    static Result kugouLyrics(String id, String accesskey) {
        try {
            JSONObject dl = getObj("https://lyrics.kugou.com/download?ver=1&client=pc&id=" + Spotify.enc(id)
                    + "&accesskey=" + Spotify.enc(accesskey) + "&fmt=lrc&charset=utf8", 5500);
            if (dl == null) return null;
            String b64 = dl.optString("content", "");
            if (b64.isEmpty()) return null;
            String lrcText = new String(Base64.decode(b64, Base64.DEFAULT), StandardCharsets.UTF_8);
            Result r = parse(lrcText, "");
            if (r != null) { r.source = "Kugou"; return r; }
        } catch (Exception ignored) {}
        return null;
    }

    // ---- Native Korean translation subtitle helpers (NO machine translation!) ----
    static boolean hasHangul(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= 0xAC00 && ch <= 0xD7A3) return true;
        }
        return false;
    }

    static boolean needsKoreanTranslation(Result r) {
        if (r == null || r.lines.isEmpty()) return false;
        int letters = 0, hangul = 0;
        for (Line l : r.lines) {
            if (l.text == null) continue;
            for (int i = 0; i < l.text.length(); i++) {
                char ch = l.text.charAt(i);
                if (Character.isLetter(ch)) {
                    letters++;
                    if (ch >= 0xAC00 && ch <= 0xD7A3) hangul++;
                }
            }
        }
        return letters >= 12 && (hangul / (float) letters) < 0.15f;
    }

    /** Every line with letters has a translation (nothing left for the engine). */
    private static boolean allTranslated(Result r) {
        for (Line l : r.lines) {
            if (l.trans != null && !l.trans.isEmpty()) continue;
            String t = l.text == null ? "" : l.text.trim();
            for (int i = 0; i < t.length(); i++) if (Character.isLetter(t.charAt(i))) return false;
        }
        return true;
    }

    static boolean hasTranslations(Result r) {
        for (Line l : r.lines) if (l.trans != null && !l.trans.isEmpty()) return true;
        return false;
    }

    /**
     * Detects dual-language LRC where a non-Korean lyric line and its human-authored Korean translation
     * share the same timestamp (<= 150ms apart), merging the Korean line into {@code line.trans}.
     */
    static void extractDualKoreanLines(Result r) {
        if (r == null || !r.synced || r.lines.size() < 2) return;
        List<Line> merged = new ArrayList<>(r.lines.size());
        int i = 0;
        while (i < r.lines.size()) {
            Line a = r.lines.get(i);
            if (i + 1 < r.lines.size()) {
                Line b = r.lines.get(i + 1);
                if (Math.abs(b.time - a.time) <= 150L) {
                    boolean aKo = hasHangul(a.text);
                    boolean bKo = hasHangul(b.text);
                    if (!aKo && bKo) {
                        a.trans = b.text;
                        merged.add(a);
                        i += 2;
                        continue;
                    } else if (aKo && !bKo) {
                        b.trans = a.text;
                        merged.add(b);
                        i += 2;
                        continue;
                    }
                }
            }
            merged.add(a);
            i++;
        }
        r.lines.clear();
        r.lines.addAll(merged);
    }

    private static void mergeTranslationByTime(Result target, Result trans) {
        for (Line l : target.lines) {
            Line best = null;
            long bestDiff = 600L;
            for (Line tl : trans.lines) {
                long d = Math.abs(tl.time - l.time);
                if (d < bestDiff) { bestDiff = d; best = tl; }
            }
            if (best != null && best.text != null && !best.text.isEmpty() && !best.text.equals(l.text)) {
                l.trans = best.text;
            }
        }
    }

    // ---- Optional real-time Namuwiki song article lyrics & Korean translation lookup (default OFF; honest app UA) ----
    private static final Pattern HTML_TR = Pattern.compile("(?is)<tr\\b[^>]*>(.*?)</tr>");
    private static final Pattern HTML_TD = Pattern.compile("(?is)<td\\b[^>]*>(.*?)</td>");
    private static final Pattern HTML_DETAILS_LYRICS = Pattern.compile("(?is)<summary\\b[^>]*>[^<]*가사[^<]*</summary>(.*?)</details>");
    /**
     * Namuwiki's own folding box as its pages are served: {@code <dl><dt>[ 가사 보기 ]</dt><dd>…</dd></dl>} (the
     * title may be wrapped in spans). The device diagnostic (SPECIALZ, user 2026-12-01: "article found, 0 translated
     * lines") showed the article was read but no lyrics came out: only the {@code <details>} form was looked for.
     */
    private static final Pattern HTML_DT_LYRICS = Pattern.compile("(?is)<dt\\b[^>]*>((?:(?!</dt>).)*?)</dt>\\s*<dd\\b[^>]*>(.*?)</dd>");
    private static final Pattern HTML_RUBY_ANNO = Pattern.compile("(?is)<(?:rt|rp)\\b[^>]*>.*?</(?:rt|rp)>");
    // (table cells and rows end a line too: a lyric written one line per row came out as one long line)
    private static final Pattern HTML_BREAK = Pattern.compile("(?i)<(?:br\\b[^>]*|/p\\s*|/div\\s*|/li\\s*|/td\\s*|/th\\s*|/tr\\s*|/dt\\s*|/dd\\s*|/h[1-6]\\s*)>");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");
    private static final Pattern HTML_SCRIPT_STYLE = Pattern.compile("(?is)<(?:script|style|noscript)\\b[^>]*>.*?</(?:script|style|noscript)>");
    private static final Pattern HTML_ENTITY_NUM = Pattern.compile("&#(x?[0-9a-fA-F]+);");

    static final class NamuMatch {
        final List<String[]> pairs;
        final List<String> plain;
        NamuMatch(List<String[]> pairs, List<String> plain) {
            this.pairs = pairs == null ? new ArrayList<>() : pairs;
            this.plain = plain == null ? new ArrayList<>() : plain;
        }
        boolean hasLyrics() {
            return pairs.size() >= 3 || plain.size() >= 4;
        }
    }

    private static List<String> namuCandidates(String artist, String origTitle, String clean) {
        String base = !clean.isEmpty() ? clean : origTitle;
        List<String> out = new ArrayList<>(6);
        if (base == null || base.isEmpty()) return out;
        if (artist != null && !artist.isEmpty()) {
            // Handle "IVE (아이브)" -> try full artist name and primary/alias tokens
            String a = artist.trim();
            addUnique(out, base + "(" + a + ")");
            int par = a.indexOf('(');
            int parEnd = a.indexOf(')');
            if (par > 0 && parEnd > par) {
                String before = a.substring(0, par).trim();
                String inside = a.substring(par + 1, parEnd).trim();
                if (!before.isEmpty()) addUnique(out, base + "(" + before + ")");
                if (!inside.isEmpty()) addUnique(out, base + "(" + inside + ")");
            }
        }
        addUnique(out, base);
        addUnique(out, base + "(노래)");
        addUnique(out, base + "(곡)");
        if (origTitle != null && !origTitle.isEmpty() && !origTitle.equals(base)) addUnique(out, origTitle);
        return out;
    }

    private static void addUnique(List<String> list, String v) {
        if (v != null && !v.isEmpty() && !list.contains(v)) list.add(v);
    }

    /**
     * Namuwiki for this song. A song Spotify titles in Latin letters while its article is named in Japanese (user
     * 2026-12-01: Ado "Ibara") is looked up by its own-script title as well ({@link LyricsTitle}, remembered per song):
     * the remembered title first, then the title as given, then a title looked up now. The diagnostic shows the title used.
     */
    private static NamuMatch fetchNamuFor(Player.Track t, String artist, String title, String clean) {
        if (t.id != null) NAMU_BUSY.add(t.id);
        try {
            return fetchNamuForNow(t, artist, title, clean);
        } finally {
            if (t.id != null) NAMU_BUSY.remove(t.id);
        }
    }

    private static NamuMatch fetchNamuForNow(Player.Track t, String artist, String title, String clean) {
        StringBuilder all = new StringBuilder();
        String alt = LyricsTitle.cached(t.id);
        NamuMatch m = null;
        if (alt != null && !alt.isEmpty()) {
            all.append("title: ").append(clean).append(" → ").append(alt).append(" (").append(LyricsTitle.cachedSource(t.id)).append(", saved)\n");
            m = fetchNamuwiki(artist, alt, cleanTitle(alt));
            takeNamuLog(all);
        }
        if (m == null) {
            m = fetchNamuwiki(artist, title, clean);
            takeNamuLog(all);
        }
        if (m == null && alt == null && LyricsTitle.isLatinOnly(clean)) {
            // the title found now and the article names it tried go first in the diagnostic, which shows a few lines only
            StringBuilder head = new StringBuilder();
            alt = LyricsTitle.resolve(t, head);
            if (alt != null) {
                m = fetchNamuwiki(artist, alt, cleanTitle(alt));
                takeNamuLog(head);
            }
            all.insert(0, head);
        }
        // (user 2026-12-01, "구글에 서치를 해서 나무위키를 후크 하면 제목 차이는 살리겠는데"): the article a web search finds
        if (m == null && LyricsWeb.enabled(Img.appContext)) {
            for (String doc : LyricsWeb.namuDocs(t.id, artist, alt != null && !alt.isEmpty() ? alt : clean, all)) {
                m = namuDocument(doc, artist, all);
                if (m != null) { all.insert(0, "web search: " + doc + "\n"); break; }
            }
        }
        NAMU_LOG.set(all);
        return m;
    }

    /**
     * One Namuwiki article by its exact name, for lyrics the user links by hand ({@link LyricsPick}): no check that it is
     * this song's article, since the user chose it. Null for no answer, a bot check or an article without lyrics.
     */
    static NamuMatch namuDocument(String doc, StringBuilder log) { return namuDocument(doc, null, log); }

    /** The same, and when [artist] is given the article must name the artist (an article a web search found). */
    static NamuMatch namuDocument(String doc, String artist, StringBuilder log) {
        if (doc == null || doc.trim().isEmpty()) return null;
        try {
            String html = getText("https://namu.wiki/w/" + Spotify.enc(doc.trim()).replace("+", "%20"), 7000);
            if (html == null || html.isEmpty()) { if (log != null) log.append(doc).append(": HTTP ").append(LyricsNet.lastStatus()).append('\n'); return null; }
            if (isNamuChallengePage(html)) { if (log != null) log.append(doc).append(": bot check\n"); return null; }
            if (artist != null && !artist.isEmpty()) {
                String lower = html.toLowerCase(Locale.ROOT);
                boolean named = false;
                for (String a : artistAliases(artist)) if (a.length() >= 2 && lower.contains(a.toLowerCase(Locale.ROOT))) { named = true; break; }
                if (!named) { if (log != null) log.append(doc).append(": not this artist's article\n"); return null; }
            }
            String songTitle = cleanTitle(doc.replaceAll("\\s*\\([^)]*\\)\\s*$", "").trim());
            NamuMatch m = new NamuMatch(parseNamuwikiHtml(html, songTitle), parseNamuwikiPlainLines(html, songTitle));
            if (log != null) log.append(doc).append(": ").append(m.pairs.size()).append(" translated lines, ").append(m.plain.size()).append(" plain lines\n");
            return m.hasLyrics() ? m : null;
        } catch (Exception e) {
            if (log != null) log.append(doc).append(": no answer (").append(e.getMessage()).append(")\n");
            return null;
        }
    }

    /** A separate copy of [r] (through the disk format). Null when it can't be copied. */
    static Result copyOf(Result r) {
        if (r == null) return null;
        try {
            Result c = fromJson(toJson("copy", r));
            if (c != null) { c.pinned = r.pinned; c.loose = r.loose; }
            return c;
        } catch (Exception e) { return null; }
    }

    /** The lyrics this song has now (memory, then disk), as a copy; null for none. */
    static Result current(String trackId) {
        if (trackId == null) return null;
        Result r;
        synchronized (CACHE) { r = CACHE.get(trackId); }
        if (r == null) r = readDisk(trackId);
        return copyOf(r);
    }

    private static void takeNamuLog(StringBuilder into) {
        StringBuilder l = NAMU_LOG.get();
        if (l != null) into.append(l);
        NAMU_LOG.remove();
    }

    /** Queries Namuwiki public song articles (honest app UA, stops immediately on Cloudflare/challenge pages). */
    private static NamuMatch fetchNamuwiki(String artist, String origTitle, String clean) {
        List<String> candidates = namuCandidates(artist, origTitle, clean);
        int tried = 0;
        StringBuilder log = new StringBuilder();
        NAMU_LOG.set(log);
        if (candidates.isEmpty()) log.append("no article name to try\n");
        for (String doc : candidates) {
            if (tried >= 4) break;
            tried++;
            log.append(doc).append(": ");
            try {
                String url = "https://namu.wiki/w/" + Spotify.enc(doc).replace("+", "%20");
                LyricsNet.clearStatus();
                String html = getText(url, 5500);
                int code = LyricsNet.lastStatus();
                if (html == null || html.isEmpty()) { log.append(code > 0 ? "HTTP " + code : "empty answer").append('\n'); continue; }
                // Respect anti-bot / Cloudflare challenge responses: stop immediately without bypassing.
                if (isNamuChallengePage(html)) {
                    log.append(hasHangul(html) ? "challenge page (bot check)" : "page without Korean text (bot check or script-only page)")
                            .append(", ").append(html.length()).append(" chars\n");
                    return null;
                }
                // 9.5.31: only the song's own article — a bare title often lands on an unrelated article
                // (another song, a film, an astronomy page…) whose text was being shown as "lyrics"
                if (!isNamuSongArticle(html, artist, origTitle, clean)) { log.append("not this song's article\n"); continue; }
                String songTitle = clean.isEmpty() ? origTitle : clean;
                int at = log.length();
                List<String[]> pairs = parseNamuwikiHtml(html, songTitle);
                List<String> plain = parseNamuwikiPlainLines(html, songTitle);
                NamuMatch m = new NamuMatch(pairs, plain);
                log.insert(at, "article found, " + pairs.size() + " translated lines, " + plain.size() + " plain lines\n");
                if (m.hasLyrics()) return m;
            } catch (Exception ex) {
                log.append("no answer (").append(ex.getMessage()).append(")\n");
            }
        }
        return null;
    }

    /**
     * Resolves final lyrics with Namuwiki as TOP priority:
     * - If Namuwiki has (original, Korean) pairs:
     *   - When a synced source matches the same song, merges Namuwiki's Korean translations (overwriting other
     *     providers' translations so Namuwiki always wins) while preserving synced timestamps.
     *   - When no synced source matches (or only plain/wrong-song lyrics exist), returns Namuwiki's lyrics directly.
     * - If Namuwiki has plain lyrics (e.g. Korean songs):
     *   - Keeps synced timestamps only when the synced text matches Namuwiki; otherwise returns Namuwiki directly.
     */
    static Result resolveWithNamuPriority(NamuMatch nm, Result other, boolean wantKoSub) {
        if (nm == null || !nm.hasLyrics()) return other;
        if (nm.pairs.size() >= 3) {
            if (other != null && other.synced && !other.lines.isEmpty() && namuRetime(other, nm.pairs, wantKoSub)) {
                other.source = (other.source == null || other.source.isEmpty()) ? "Namuwiki" : ("Namuwiki · " + other.source);
                return other;
            }
            if (other != null && other.synced && !other.lines.isEmpty()) {
                int minNeed = Math.max(2, Math.min(other.lines.size(), nm.pairs.size()) / 4);
                String[] before = new String[other.lines.size()];
                String[] beforeP = new String[other.lines.size()];
                for (int i = 0; i < before.length; i++) { before[i] = other.lines.get(i).trans; beforeP[i] = other.lines.get(i).pron; }
                int matched = applyNamuwikiPairs(other, nm.pairs);
                if (matched < minNeed) for (int i = 0; i < before.length; i++) { other.lines.get(i).trans = before[i]; other.lines.get(i).pron = beforeP[i]; }   // wrong page: undo
                if (matched >= minNeed) {
                    other.source = (other.source == null || other.source.isEmpty())
                            ? "Namuwiki" : ("Namuwiki · " + other.source);
                    return other;
                }
                // 9.5.31: synced lyrics exist and Namuwiki's text doesn't match them → Namuwiki found the wrong page
                if (other.lines.size() >= 8) return other;
            }
            Result res = new Result();
            res.synced = false;
            res.source = "Namuwiki";
            for (String[] pair : nm.pairs) {
                Line ln = new Line(-1, 0, pair[0], wantKoSub ? pair[1] : null, null);
                if (pair.length > 2) ln.pron = pair[2];
                res.lines.add(ln);
            }
            return res;
        }
        if (nm.plain.size() >= 4) {
            if (other != null && other.synced && !other.lines.isEmpty()) {
                int minNeed = Math.max(2, Math.min(other.lines.size(), nm.plain.size()) / 4);
                if (countPlainOverlap(other, nm.plain) >= minNeed) {
                    other.source = (other.source == null || other.source.isEmpty())
                            ? "Namuwiki" : ("Namuwiki · " + other.source);
                    return other;
                }
                if (other.lines.size() >= 8) return other;   // see above
            }
            Result res = new Result();
            res.synced = false;
            res.source = "Namuwiki";
            for (String ln : nm.plain) res.lines.add(new Line(-1, ln));
            return res;
        }
        return other;
    }

    private static int countPlainOverlap(Result r, List<String> plain) {
        if (r == null || plain == null || plain.isEmpty()) return 0;
        String[] normPlain = new String[plain.size()];
        for (int i = 0; i < plain.size(); i++) normPlain[i] = norm(plain.get(i));
        int matched = 0;
        for (Line l : r.lines) {
            String nl = norm(l.text);
            if (nl.length() < 2) continue;
            for (String np : normPlain) {
                if (np.length() >= 2 && lineSimilarity(nl, np) >= 0.65f) {
                    matched++;
                    break;
                }
            }
        }
        return matched;
    }

    static boolean isNamuChallengePage(String html) {
        if (html == null || html.isEmpty()) return true;
        String head = html.length() > 4000 ? html.substring(0, 4000).toLowerCase(Locale.ROOT) : html.toLowerCase(Locale.ROOT);
        if (head.contains("just a moment") || head.contains("cf-browser-verification")
                || head.contains("challenge-platform") || head.contains("attention required")) return true;
        return !hasHangul(html);
    }

    /** Extracts the best collapsible "[ 가사 보기 ]" block from a Namuwiki song article (preferring full over TV Ver.). */
    private static String extractNamuLyricsBlock(String body) {
        Matcher dm = HTML_DETAILS_LYRICS.matcher(body);
        String best = null;
        int bestLen = 0;
        while (dm.find()) {
            String block = dm.group(1);
            if (block == null) continue;
            // Prefer the longest lyrics foldout (skips short TV Ver. / chorus snippets)
            if (block.length() > bestLen) {
                best = block;
                bestLen = block.length();
            }
        }
        return best;
    }

    /** Extracts plain lyrics lines from a Namuwiki song article's lyrics box (supports Korean-only songs too). */
    static List<String> parseNamuwikiPlainLines(String html) { return parseNamuwikiPlainLines(html, null); }

    static List<String> parseNamuwikiPlainLines(String html, String title) {
        List<String> out = new ArrayList<>();
        if (html == null || html.isEmpty()) return out;
        String body = HTML_SCRIPT_STYLE.matcher(html).replaceAll("");
        NamuRegion reg = namuLyricsRegion(body, title);
        if (reg == null) return out;
        String block = reg.foldout != null ? reg.foldout : (reg.lyricsHeading ? reg.html : null);
        if (block == null) return out;
        List<String> lines = namuBlockLines(block);
        // a foldout that is mostly page chrome isn't lyrics
        if (junkShare(lines) > .3f) return out;
        // a translated song ("original / Korean translation" alternating) is handled as pairs, not as plain lyrics
        if (isTranslationLayout(lines)) return out;
        for (String line : lines) {
            if (line.length() <= 180 && !isMetaLine(line) && !isJunkLine(line)) out.add(line);
        }
        return out;
    }

    /** The foldout's lines in order, without the member colour legend ("ALL 카리나 지젤 윈터 닝닝") at the top. */
    static List<String> namuBlockLines(String block) {
        List<String> lines = splitCellLines(block);
        while (!lines.isEmpty() && isMemberLegend(lines.get(0))) lines.remove(0);
        return lines;
    }

    /** "ALL 카리나 지젤 윈터 닝닝", "카리나 지젤 윈터 닝닝": short name tokens only, the part-colour key of a group song. */
    static boolean isMemberLegend(String line) {
        String t = line.trim();
        String[] tok = t.split("\\s+");
        if (tok.length < 3) return false;
        boolean all = tok[0].equalsIgnoreCase("ALL") || tok[0].equals("전원") || tok[0].equals("모두");
        int names = 0;
        for (String k : tok) {
            if (k.length() > 6) return false;
            if (hasHangul(k) || k.equalsIgnoreCase("ALL")) names++;
        }
        return all || names == tok.length && t.length() <= 40 && !t.matches(".*[,.!?~].*");
    }

    /**
     * Namuwiki writes a foreign song as original line + Korean translation (Japanese: + reading), strictly alternating.
     * A Korean song mixes English and Korean freely — treating its next Korean line as the "translation" of an
     * English line (9.5.30) mangled it: "Look at me go" got "재미 좀 볼" as a translation and Korean lines vanished.
     */
    static boolean isTranslationLayout(List<String> lines) {
        int foreign = 0, followed = 0, hangul = 0, orphan = 0;
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i);
            if (isMetaLine(l) || isJunkLine(l) || !hasLettersStr(l)) continue;
            if (!hasHangul(l)) {
                foreign++;
                if (i + 1 < lines.size() && hasHangul(lines.get(i + 1))) followed++;
            } else {
                hangul++;
                boolean afterForeign = (i >= 1 && !hasHangul(lines.get(i - 1)) && hasLettersStr(lines.get(i - 1)))
                        || (i >= 2 && hasHangul(lines.get(i - 1)) && !hasHangul(lines.get(i - 2)) && hasLettersStr(lines.get(i - 2)));
                if (!afterForeign) orphan++;
            }
        }
        // (followed .85 → .75: a Japanese song's short English shouts — "Woo", "Yeah" — often have no translation)
        return foreign >= 4 && hangul >= 4 && followed >= foreign * .75f && orphan <= hangul * .15f;
    }

    /** "12 lines: 5 foreign, 7 Korean" for the diagnostic (no text of the page, no URL). */
    static String layoutStats(List<String> lines) {
        int f = 0, k = 0;
        for (String l : lines) { if (!hasLettersStr(l)) continue; if (hasHangul(l)) k++; else f++; }
        return lines.size() + " lines: " + f + " foreign, " + k + " Korean" + (isTranslationLayout(lines) ? ", translated layout" : "");
    }

    private static void namuNote(String s) {
        StringBuilder l = NAMU_LOG.get();
        if (l != null) l.append("  ").append(s).append('\n');
    }

    /** Extracts (original, Korean translation) line pairs from a Namuwiki song article's HTML. */
    static List<String[]> parseNamuwikiHtml(String html) { return parseNamuwikiHtml(html, null); }

    static List<String[]> parseNamuwikiHtml(String html, String title) {
        List<String[]> pairs = new ArrayList<>();
        if (html == null || html.isEmpty()) return pairs;
        String full = HTML_SCRIPT_STYLE.matcher(html).replaceAll("");
        // 9.5.31: never the whole article — the top of the page (infobox, overview, other tracks) isn't lyrics
        NamuRegion reg = namuLyricsRegion(full, title);
        if (reg == null) return pairs;
        String body = reg.html;

        // 1) Modern Namuwiki collapsible "[ 가사 보기 ]" lyrics block (handles both 2-line EN/KO and 3-line JP/pronunciation/KO)
        String lyricsBlock = reg.foldout;
        if (lyricsBlock != null) {
            List<String> bl = namuBlockLines(lyricsBlock);
            namuNote("foldout " + layoutStats(bl));
            // only a real translated layout gives pairs; a Korean song is plain lyrics (parseNamuwikiPlainLines)
            if (junkShare(bl) <= .3f && isTranslationLayout(bl)) extractPairsFromSequentialLines(bl, pairs);
            if (!pairs.isEmpty() || !reg.lyricsHeading) return pairs;
        }
        // 1b) (user 2026-12-01, SPECIALZ: "article found, 0 translated lines") a "가사" section whose lyrics are
        // written straight in the section or in one table cell, without a foldout: the section's lines in order
        if (reg.lyricsHeading) {
            List<String> bl = namuBlockLines(body);
            namuNote("section " + layoutStats(bl));
            if (isTranslationLayout(bl)) {
                extractPairsFromSequentialLines(bl, pairs);
                if (pairs.size() >= 3) return pairs;
                pairs.clear();
            }
        } else if (lyricsBlock == null) namuNote("no lyrics foldout or 가사 section");

        // 2) Legacy 2-column / 3-column lyric tables (orig cell + Korean translation cell)
        Matcher trm = HTML_TR.matcher(body);
        while (trm.find()) {
            String row = trm.group(1);
            List<String> cells = new ArrayList<>();
            Matcher tdm = HTML_TD.matcher(row);
            while (tdm.find()) cells.add(tdm.group(1));
            if (cells.size() < 2) continue;
            List<String> origLines = null, koLines = null;
            for (String cell : cells) {
                List<String> lines = splitCellLines(cell);
                if (lines.isEmpty()) continue;
                boolean ko = majorityHangul(lines);
                if (!ko && origLines == null && hasLetters(lines)) origLines = lines;
                else if (ko && !isMetaCell(lines)) koLines = lines; // keep last Korean cell (translation over pronunciation)
            }
            if (origLines != null && koLines != null) {
                int n = Math.min(origLines.size(), koLines.size());
                if (n > 0 && Math.abs(origLines.size() - koLines.size()) <= Math.max(2, n / 3)) {
                    for (int i = 0; i < n; i++) {
                        String o = origLines.get(i), k = koLines.get(i);
                        if (!hasHangul(o) && hasHangul(k) && !isMetaLine(k) && !isJunkLine(o) && !isJunkLine(k)) {
                            pairs.add(new String[]{o, k});
                        }
                    }
                }
            }
        }
        if (pairs.size() >= 2) return pairs;

        // (9.5.31) the old 3rd fallback — pairing any English line with the next Korean line anywhere after the
        // word "가사", or across the WHOLE page when it wasn't found — produced the unrelated "recommendation"-like
        // text. Lyrics now come only from the lyrics foldout or lyric tables.
        return pairs;
    }

    private static final Pattern HTML_TITLE = Pattern.compile("(?is)<title[^>]*>(.*?)</title>");
    private static final Pattern HTML_HEADING = Pattern.compile("(?is)<h([1-6])\\b[^>]*>(.*?)</h\\1>");

    /** The part of an article that holds the lyrics: a section's HTML and the "[ 가사 보기 ]" foldout in it (if any). */
    static final class NamuRegion {
        final String html, foldout;
        final boolean lyricsHeading;
        NamuRegion(String html, String foldout, boolean lyricsHeading) { this.html = html; this.foldout = foldout; this.lyricsHeading = lyricsHeading; }
    }

    /** "3.1. Supernova[편집]" → "Supernova" */
    static String headingText(String h) {
        String t = decodeHtmlEntities(HTML_TAG.matcher(h).replaceAll(" ")).replace('\u00A0', ' ').trim();
        t = t.replaceAll("^[0-9]+(?:\\.[0-9]+)*\\.?\\s*", "").replaceAll("\\s*\\[?편집\\]?$", "").trim();
        return t;
    }

    private static boolean isLyricsHeading(String name) {
        String n = name.replace(" ", "");
        return n.equals("가사") || n.startsWith("가사") || n.endsWith("가사") || n.equals("Lyrics");
    }

    /**
     * Finds where this song's lyrics are, by the article's section headings — never by scanning the whole page:
     *  1. a "가사" section inside the section named after the song (album articles: "3.1. Supernova" › "가사")
     *  2. a "가사" section ("2. 가사" in a song article)
     *  3. the section named after the song ("2. Shape of You", "3.1. Supernova") — its lyrics foldout
     *  4. no such heading: only when the whole article has exactly one "가사 보기" foldout
     * The section ends at the next heading of the same or a higher level. Inside it, the FIRST lyrics foldout
     * is used (the longest one was sometimes another track's lyrics in an album article).
     */
    static NamuRegion namuLyricsRegion(String body, String title) {
        List<int[]> hs = new ArrayList<>();
        List<String> names = new ArrayList<>();
        Matcher m = HTML_HEADING.matcher(body);
        while (m.find()) { hs.add(new int[]{m.start(), m.end(), Integer.parseInt(m.group(1))}); names.add(headingText(m.group(2))); }
        String nt = title == null ? "" : norm(cleanTitle(title));
        int best = -1, bestScore = 0;
        for (int i = 0; i < hs.size(); i++) {
            int lv = hs.get(i)[2];
            if (lv <= 1) continue;   // the article title
            String name = names.get(i);
            boolean songHead = !nt.isEmpty() && norm(cleanTitle(name)).equals(nt);
            int score = 0;
            if (isLyricsHeading(name)) {
                score = 3;
                // inside the song's own section (nearest enclosing heading)?
                for (int j = i - 1; j >= 0; j--) {
                    if (hs.get(j)[2] < lv) { if (!nt.isEmpty() && norm(cleanTitle(names.get(j))).equals(nt)) score = 5; break; }
                }
            } else if (songHead) score = 2;
            if (score > bestScore) { bestScore = score; best = i; }
        }
        if (best >= 0) {
            int lv = hs.get(best)[2], end = body.length();
            for (int j = best + 1; j < hs.size(); j++) if (hs.get(j)[2] <= lv) { end = hs.get(j)[0]; break; }
            String region = body.substring(hs.get(best)[1], end);
            String fold = firstLyricsFoldout(region);
            if (fold != null || bestScore >= 3) return new NamuRegion(region, fold, bestScore >= 3);
        }
        // no lyrics / song heading: accept only an unambiguous single foldout in the article
        Matcher dm = HTML_DETAILS_LYRICS.matcher(body);
        String only = null;
        int n = 0;
        while (dm.find()) { n++; only = dm.group(1); }
        for (String f : dtLyricsFoldouts(body)) { n++; only = f; }
        return n == 1 ? new NamuRegion(only, only, false) : null;
    }

    private static String firstLyricsFoldout(String region) {
        Matcher dm = HTML_DETAILS_LYRICS.matcher(region);
        if (dm.find()) return dm.group(1);
        List<String> f = dtLyricsFoldouts(region);
        return f.isEmpty() ? null : f.get(0);
    }

    /** The {@code <dt>…가사…</dt><dd>…</dd>} folding boxes, in order. */
    static List<String> dtLyricsFoldouts(String html) {
        List<String> out = new ArrayList<>();
        Matcher m = HTML_DT_LYRICS.matcher(html);
        while (m.find()) {
            String t = decodeHtmlEntities(HTML_TAG.matcher(m.group(1)).replaceAll("")).replace(" ", "");
            if (t.contains("가사") && t.length() <= 24) out.add(m.group(2));
        }
        return out;
    }

    /** Is this Namuwiki page the article about this song by this artist? */
    static boolean isNamuSongArticle(String html, String artist, String origTitle, String clean) {
        if (html == null) return false;
        Matcher tm = HTML_TITLE.matcher(html);
        String title = tm.find() ? decodeHtmlEntities(HTML_TAG.matcher(tm.group(1)).replaceAll("")).trim() : "";
        title = title.replaceAll("\\s*-\\s*나무위키\\s*$", "").trim();
        if (title.isEmpty()) return false;
        String base = title, paren = null;
        int p = title.lastIndexOf('(');
        if (p > 0 && title.endsWith(")")) { base = title.substring(0, p).trim(); paren = title.substring(p + 1, title.length() - 1).trim(); }
        String nb = norm(base), nc = norm(clean), no = norm(origTitle);
        boolean titleOk = !nb.isEmpty() && (nb.equals(nc) || nb.equals(no)
                || (nc.length() >= 3 && (nb.contains(nc) || nc.contains(nb)) && Math.min(nb.length(), nc.length()) * 10 >= Math.max(nb.length(), nc.length()) * 7));
        if (!titleOk) return false;
        String lower = html.toLowerCase(Locale.ROOT);
        List<String> aliases = artistAliases(artist);
        if (paren != null) {
            String np = norm(paren);
            boolean parenOk = np.equals("노래") || np.equals("곡") || np.equals("싱글") || np.startsWith("노래") || np.endsWith("노래") || np.endsWith("곡");
            for (String a : aliases) if (!norm(a).isEmpty() && (np.contains(norm(a)) || norm(a).contains(np))) parenOk = true;
            if (!parenOk) return false;   // e.g. "Supernova(천문학)", "Hype Boy(다른 가수)"
        }
        boolean artistOk = aliases.isEmpty();
        for (String a : aliases) if (a.length() >= 2 && lower.contains(a.toLowerCase(Locale.ROOT))) { artistOk = true; break; }
        if (!artistOk) return false;
        // a song article lists its credits / release
        return html.contains("작사") || html.contains("작곡") || html.contains("수록") || html.contains("발매");
    }

    /**
     * True when the Namuwiki article name {@code doc} names the song {@code title}: the same name, or one holding the
     * other with at most 30% more, once a "(노래)"-style part and an "Artist/" page prefix are left out.
     */
    static boolean namuDocNames(String doc, String title) {
        if (doc == null || title == null) return false;
        String nb = norm(namuDocBase(doc)), nt = norm(cleanTitle(title));
        if (nb.isEmpty() || nt.isEmpty()) return false;
        if (nb.equals(nt)) return true;
        return Math.min(nb.length(), nt.length()) >= 3 && (nb.contains(nt) || nt.contains(nb))
                && Math.min(nb.length(), nt.length()) * 10 >= Math.max(nb.length(), nt.length()) * 7;
    }

    /**
     * True when an article a web search found may be the song's: it is named after the song ({@link #namuDocNames}), or
     * the title is a Japanese title in Latin letters ("Yuyake", "Kaiju no Hanauta") and the article is named in another
     * script ("夕焼け"), which the names cannot be compared in. A title in English words ("Gift") must match the name:
     * 0.9.53 on the phone read "1リッター分の愛をこめて", another song of the same artist, for Vaundy's "Gift".
     */
    static boolean namuDocFits(String doc, String title) {
        if (namuDocNames(doc, title)) return true;
        if (doc == null || title == null) return false;
        String base = namuDocBase(doc), t = cleanTitle(title).toLowerCase(Locale.ROOT);
        if (base.isEmpty() || LATIN_LETTER.matcher(base).find()) return false;
        if (!LyricsTitle.isLatinOnly(t)) return false;
        boolean any = false;
        for (String w : t.split("[^a-z]+")) {
            if (w.isEmpty()) continue;
            if (!ROMAJI_WORD.matcher(w).matches()) return false;
            any = true;
        }
        return any;
    }

    private static final Pattern LATIN_LETTER = Pattern.compile("[A-Za-z]");
    /** A word made of Japanese syllables in Hepburn letters: "yuyake", "kesshite", "matcha", "shinunoga", "hanauta". */
    private static final Pattern ROMAJI_WORD = Pattern.compile(
            "(?:(?:([kgsztdbphfjmr])(?=\\1)|t(?=ch))?(?:ky|gy|sh|ch|ts|ny|hy|by|py|my|ry|j|f|[kgsztdnhbpmyrwv])?[aeiou]|n(?![aeiouy]))+");

    /** An article name without its "Artist/" page prefix and "(노래)"-style part. */
    private static String namuDocBase(String doc) {
        String base = doc.trim();
        int slash = base.lastIndexOf('/');
        if (slash >= 0) base = base.substring(slash + 1).trim();
        return base.replaceAll("\\s*\\([^)]*\\)\\s*$", "").trim();
    }

    /** "IVE (아이브)" → ["IVE (아이브)", "IVE", "아이브"] */
    static List<String> artistAliases(String artist) {
        List<String> out = new ArrayList<>();
        if (artist == null) return out;
        String a = artist.trim();
        if (a.isEmpty()) return out;
        addUnique(out, a);
        int par = a.indexOf('('), end = a.indexOf(')');
        if (par > 0 && end > par) { addUnique(out, a.substring(0, par).trim()); addUnique(out, a.substring(par + 1, end).trim()); }
        // (user 2026-12-02, 星街すいせい "駆けろ": "웹가사 후킹 안되는거 꽤 많네"): a Japanese name Spotify writes in romaji
        // is written in Hangul on Korean pages ("Hoshimachi Suisei" → "호시마치 스이세이"), in either order
        String h = artistReading(a);
        if (h != null) {
            addUnique(out, h);
            String[] w = h.split(" ");
            if (w.length == 2) addUnique(out, w[1] + " " + w[0]);
        }
        return out;
    }

    /**
     * A romaji name read in Hangul the way Korean pages write Japanese names ({@link LyricsPron#romajiToHangul}), or null
     * when part of it is not romaji (an English name) or it is not in Latin letters.
     */
    static String artistReading(String artist) {
        if (artist == null || !LyricsTitle.isLatinOnly(artist)) return null;
        String h = LyricsPron.romajiToHangul(artist);
        if (h == null || (scripts(h) & ~4) != 0 || norm(h).length() < 2) return null;
        return h;
    }

    private static float junkShare(List<String> lines) {
        if (lines == null || lines.isEmpty()) return 1f;
        int j = 0;
        for (String l : lines) if (isJunkLine(l)) j++;
        return j / (float) lines.size();
    }

    /** Text that is page chrome, links or recommendations rather than a lyric line. */
    static boolean isJunkLine(String s) {
        if (s == null) return true;
        String t = s.trim(), l = t.toLowerCase(Locale.ROOT);
        if (t.length() < 2) return true;
        if (l.contains("http") || l.contains("www.") || l.contains(".com") || l.contains("youtube") || l.contains("유튜브")) return true;
        String[] chrome = {"조회수", "구독자", "재생목록", "추천 영상", "추천 문서", "광고", "최근 변경", "최근 토론", "문서로", "편집 요청", "분류:", "틀:", "각주",
                "댓글", "알고리즘", "관련 영상", "다음 동영상", "앨범 정보", "수록곡", "트랙리스트", "뮤직비디오", "ⓒ", "©", "▶", "|", "[편집]"};
        for (String c : chrome) if (t.contains(c)) return true;
        int digits = 0;
        for (int i = 0; i < t.length(); i++) if (Character.isDigit(t.charAt(i))) digits++;
        return digits >= 5 || (t.length() > 3 && digits * 2 > t.length());
    }

    /**
     * Parses sequential Namuwiki lyric lines into (original, Korean translation) pairs.
     * Supports both 2-line blocks (English -> Korean translation) and 3-line Japanese blocks
     * (Japanese original -> Korean phonetic reading -> Korean translation, taking the last Hangul line).
     */
    private static void extractPairsFromSequentialLines(List<String> lines, List<String[]> out) {
        int i = 0;
        while (i < lines.size()) {
            String a = lines.get(i);
            if (a.length() < 2 || a.length() > 180 || hasHangul(a) || !hasLettersStr(a) || isMetaLine(a) || isJunkLine(a)) {
                i++;
                continue;
            }
            // Collect 1..2 immediately following Hangul lines (2 lines = phonetic reading + meaning translation)
            int j = i + 1;
            String bestKo = null, pron = null;
            while (j < lines.size() && j <= i + 2) {
                String cand = lines.get(j);
                if (cand.length() < 2 || cand.length() > 180 || !hasHangul(cand) || isMetaLine(cand) || isJunkLine(cand)) break;
                if (bestKo != null) pron = bestKo;   // (two Korean lines: the first is how it sounds, user 2026-12-01)
                bestKo = cand; // overwrite phonetic line with meaning translation line when 2 Korean lines follow
                j++;
            }
            if (bestKo != null) {
                out.add(pron != null ? new String[]{a, bestKo, pron} : new String[]{a, bestKo});
                i = j;
            } else {
                i++;
            }
        }
    }

    /**
     * (user 2026-12-01, "어차피 줄바꿈 문제니까 대충 맞는것만 싱크 찾아서 나무위키껄 통째로 때려박으면 되잖아") Puts Namuwiki's
     * own lines, translations and pronunciations on the synced lyrics' times, whatever the line breaks: both texts are
     * laid end to end without spaces and punctuation, each Namuwiki line is found in the synced text in order, and its
     * time is where it starts there (inside a synced line, in proportion to the characters before it). Lines not found
     * get times between their neighbours. Synced lines Namuwiki has no text for (a repeated chorus it leaves out, lines
     * in Korean) stay as they were. False, and {@code r} untouched, when too little of the article is found in the
     * synced lyrics (another version or page).
     */
    static boolean namuRetime(Result r, List<String[]> pairs, boolean wantKoSub) { return namuRetime(r, pairs, wantKoSub, true); }

    /** [keepMissing] false: article lines not found in the synced lyrics are left out (a blog's other text). */
    static boolean namuRetime(Result r, List<String[]> pairs, boolean wantKoSub, boolean keepMissing) {
        if (r == null || !r.synced || r.lines.isEmpty() || pairs == null || pairs.size() < 3) return false;
        int ns = r.lines.size();
        StringBuilder sb = new StringBuilder();
        int[] start = new int[ns + 1];
        for (int k = 0; k < ns; k++) { start[k] = sb.length(); sb.append(norm(r.lines.get(k).text)); }
        start[ns] = sb.length();
        String S = sb.toString();
        if (S.isEmpty()) return false;
        boolean[] covered = new boolean[S.length()];
        int np = pairs.size();
        int[] at = new int[np], len = new int[np];
        int cursor = 0, foundChars = 0, totalChars = 0, foundLines = 0;
        for (int j = 0; j < np; j++) {
            String n = norm(pairs.get(j)[0]);
            len[j] = n.length();
            at[j] = -1;
            totalChars += n.length();
            if (n.length() < 2) continue;
            int window = Math.min(S.length(), cursor + n.length() * 3 + 60);
            int p = S.indexOf(n, cursor);
            // far ahead (the synced lyrics repeat a part the article leaves out) only for a line long enough to be sure
            if (p > window && n.length() < 6) p = -1;
            if (p < 0) {
                // a small difference in writing: the start of the line, then its end
                int k = Math.min(6, n.length());
                int q = S.indexOf(n.substring(0, k), cursor);
                if (q >= 0 && q <= window) p = q;
                else {
                    q = S.indexOf(n.substring(n.length() - k), cursor);
                    p = q >= 0 && q <= window + n.length() ? Math.max(cursor, q - (n.length() - k)) : -1;
                }
            }
            if (p < 0) continue;
            at[j] = p;
            int end = Math.min(S.length(), p + n.length());
            for (int c = p; c < end; c++) covered[c] = true;
            cursor = end;
            foundChars += n.length();
            foundLines++;
        }
        if (foundLines < 3 || foundChars * 2 < totalChars) return false;
        // times of the lines found
        long[] t = new long[np];
        java.util.Arrays.fill(t, -1L);
        for (int j = 0; j < np; j++) {
            if (at[j] < 0) continue;
            int k = 0;
            while (k + 1 < ns && start[k + 1] <= at[j]) k++;
            long t0 = r.lines.get(k).time;
            long t1 = k + 1 < ns ? r.lines.get(k + 1).time : t0 + 4000L;
            int l = Math.max(1, start[k + 1] - start[k]);
            t[j] = t0 + Math.round((double) (at[j] - start[k]) / l * Math.max(0L, t1 - t0));
        }
        // lines not found: evenly between the found ones around them
        for (int j = 0; j < np; j++) {
            if (t[j] >= 0) continue;
            int a = j - 1, b = j + 1;
            while (b < np && t[b] < 0) b++;
            long ta = a >= 0 ? t[a] : r.lines.get(0).time;
            long tb = b < np ? t[b] : ta + 4000L * (b - j);
            int gap = b - a;
            for (int x = j; x < b; x++) t[x] = ta + (tb - ta) * (x - a) / gap;
            j = b - 1;
        }
        List<Line> out = new ArrayList<>();
        for (int j = 0; j < np; j++) {
            if (!keepMissing && at[j] < 0) continue;
            String[] pr = pairs.get(j);
            Line same = null;
            // a line that is exactly one synced line keeps its word timing and end
            if (at[j] >= 0) for (int k = 0; k < ns; k++) if (start[k] == at[j] && start[k + 1] - start[k] == len[j]) { same = r.lines.get(k); break; }
            Line ln = same != null
                    ? new Line(same.time, same.explicitEnd ? same.endTime : 0, pr[0], wantKoSub ? pr[1] : null, same.words)
                    : new Line(t[j], 0, pr[0], wantKoSub ? pr[1] : null, null);
            if (pr.length > 2) ln.pron = pr[2];
            out.add(ln);
        }
        // synced lines with no Namuwiki text over them stay (their translation from the article's lines when they match)
        Result rest = new Result();
        for (int k = 0; k < ns; k++) {
            int c = 0, l = start[k + 1] - start[k];
            for (int x = start[k]; x < start[k + 1]; x++) if (covered[x]) c++;
            if (l >= 2 && c * 10 < l * 3) rest.lines.add(r.lines.get(k));
        }
        if (!rest.lines.isEmpty()) {
            if (wantKoSub) applyNamuwikiPairs(rest, pairs);
            out.addAll(rest.lines);
        }
        java.util.Collections.sort(out, (x, y) -> Long.compare(x.time, y.time));
        for (int i = 1; i < out.size(); i++) {
            if (out.get(i).time <= out.get(i - 1).time) {
                Line o = out.get(i);
                Line f = new Line(out.get(i - 1).time + 1, o.explicitEnd ? o.endTime : 0, o.text, o.trans, o.words);
                f.pron = o.pron;
                out.set(i, f);
            }
        }
        r.lines.clear();
        r.lines.addAll(out);
        return true;
    }

    /** Matches extracted Namuwiki (original, Korean) pairs to synced Result lines and returns match count. */
    static int applyNamuwikiPairs(Result r, List<String[]> pairs) {
        if (r == null || pairs == null || pairs.isEmpty()) return 0;
        String[] normPairs = new String[pairs.size()];
        for (int i = 0; i < pairs.size(); i++) normPairs[i] = norm(pairs.get(i)[0]);
        int matched = 0;
        int cursor = 0;
        for (Line l : r.lines) {
            if (l.text == null || l.text.isEmpty() || hasHangul(l.text)) continue;
            String nl = norm(l.text);
            if (nl.length() < 2) continue;
            int bestIdx = -1, bestSpan = 1;
            float bestScore = 0f;
            for (int i = 0; i < pairs.size(); i++) {
                String np = normPairs[i];
                if (np.length() < 2) continue;
                // (user 2026-12-01, Ado "いばら": "もう この甘ったれた 浅い眠りに傷をつけてさ" is one synced line and two
                // Namuwiki lines) a synced line may be two or three of the article's lines in a row: their translations join
                StringBuilder joined = new StringBuilder(np);
                for (int span = 1; span <= 3 && i + span <= pairs.size(); span++) {
                    if (span > 1) joined.append(normPairs[i + span - 1]);
                    if (span > 1 && joined.length() > nl.length() + 2) break;
                    float sc = lineSimilarity(nl, span == 1 ? np : joined.toString());
                    // Small locality boost for sequential lines so repeated choruses align naturally
                    if (i >= cursor && i <= cursor + 6) sc += 0.08f;
                    if (sc > bestScore) { bestScore = sc; bestIdx = i; bestSpan = span; }
                }
            }
            if (bestIdx >= 0 && bestScore >= 0.65f) {
                StringBuilder tr = new StringBuilder(), pr = new StringBuilder();
                boolean allPron = true;
                for (int k = bestIdx; k < bestIdx + bestSpan; k++) {
                    String[] p = pairs.get(k);
                    if (p[1] != null && !p[1].isEmpty()) tr.append(tr.length() > 0 ? " " : "").append(p[1]);
                    if (p.length > 2 && p[2] != null && !p[2].isEmpty()) pr.append(pr.length() > 0 ? " " : "").append(p[2]);
                    else allPron = false;
                }
                l.trans = tr.toString();
                // (Namuwiki's own pronunciation over the app's, user 2026-12-01)
                if (allPron) l.pron = pr.toString();
                cursor = bestIdx + bestSpan;
                matched++;
            }
        }
        return matched;
    }

    private static float lineSimilarity(String a, String b) {
        if (a.equals(b)) return 1.0f;
        int min = Math.min(a.length(), b.length()), max = Math.max(a.length(), b.length());
        if (min >= 4 && (a.contains(b) || b.contains(a))) return (float) min / max;
        if (a.length() < 2 || b.length() < 2) return 0f;
        Map<String, Integer> bg = new HashMap<>();
        int total = (a.length() - 1) + (b.length() - 1);
        for (int i = 0; i < a.length() - 1; i++) {
            String k = a.substring(i, i + 2);
            Integer c = bg.get(k);
            bg.put(k, c == null ? 1 : c + 1);
        }
        int common = 0;
        for (int i = 0; i < b.length() - 1; i++) {
            String k = b.substring(i, i + 2);
            Integer c = bg.get(k);
            if (c != null && c > 0) { common++; bg.put(k, c - 1); }
        }
        return (2f * common) / total;
    }

    private static List<String> splitCellLines(String html) {
        // Strip <rt>/<rp> furigana annotations BEFORE stripping tags so Japanese kanji stays exact for matching
        String s = HTML_RUBY_ANNO.matcher(html).replaceAll("");
        s = HTML_BREAK.matcher(s).replaceAll("\n");
        s = HTML_TAG.matcher(s).replaceAll("");
        s = decodeHtmlEntities(s);
        List<String> out = new ArrayList<>();
        for (String raw : s.split("\n")) {
            String t = raw.replace('\u00A0', ' ').replaceAll("\\[[0-9]+\\]", "").trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    /** Named entities a page may write (user 2026-12-01, Vaundy 美電球: "&lsquo;정말 부족해&rsquo;" was shown as is). */
    private static final java.util.Map<String, String> HTML_NAMED = new HashMap<>();
    static {
        String[] kv = {"amp", "&", "lt", "<", "gt", ">", "quot", "\"", "apos", "'", "nbsp", " ", "ensp", " ", "emsp", " ",
                "thinsp", " ", "zwnj", "", "zwj", "", "shy", "", "lsquo", "\u2018", "rsquo", "\u2019", "sbquo", "\u201A",
                "ldquo", "\u201C", "rdquo", "\u201D", "bdquo", "\u201E", "laquo", "\u00AB", "raquo", "\u00BB",
                "lsaquo", "\u2039", "rsaquo", "\u203A", "hellip", "\u2026", "middot", "\u00B7", "bull", "\u2022",
                "ndash", "\u2013", "mdash", "\u2014", "horbar", "\u2015", "prime", "\u2032", "Prime", "\u2033",
                "tilde", "~", "sim", "~", "times", "\u00D7", "divide", "\u00F7", "deg", "\u00B0", "plusmn", "\u00B1",
                "hearts", "\u2665", "spades", "\u2660", "clubs", "\u2663", "diams", "\u2666", "copy", "\u00A9",
                "reg", "\u00AE", "trade", "\u2122", "iexcl", "\u00A1", "iquest", "\u00BF", "sect", "\u00A7",
                "para", "\u00B6", "cent", "\u00A2", "pound", "\u00A3", "yen", "\u00A5", "euro", "\u20AC",
                "larr", "\u2190", "rarr", "\u2192", "uarr", "\u2191", "darr", "\u2193", "harr", "\u2194",
                "frasl", "\u2044", "micro", "\u00B5", "infin", "\u221E", "hearts", "\u2665", "star", "\u2606",
                "agrave", "\u00E0", "aacute", "\u00E1", "acirc", "\u00E2", "auml", "\u00E4", "ccedil", "\u00E7",
                "egrave", "\u00E8", "eacute", "\u00E9", "ecirc", "\u00EA", "euml", "\u00EB", "iacute", "\u00ED",
                "iuml", "\u00EF", "ntilde", "\u00F1", "oacute", "\u00F3", "ocirc", "\u00F4", "ouml", "\u00F6",
                "uacute", "\u00FA", "ugrave", "\u00F9", "uuml", "\u00FC", "szlig", "\u00DF", "Eacute", "\u00C9",
                "Agrave", "\u00C0", "Ouml", "\u00D6", "Uuml", "\u00DC", "Auml", "\u00C4"};
        for (int i = 0; i + 1 < kv.length; i += 2) HTML_NAMED.put(kv[i], kv[i + 1]);
    }
    private static final Pattern HTML_ENTITY_ANY = Pattern.compile("&(#[xX][0-9a-fA-F]{1,6}|#[0-9]{1,7}|[A-Za-z][A-Za-z0-9]{1,8});");

    /**
     * Named and numeric entities decoded. A page that escapes its text twice ("&amp;lsquo;") is decoded again (at most
     * three times); an unknown name stays as written.
     */
    static String decodeHtmlEntities(String s) {
        if (s == null) return "";
        String cur = s;
        for (int pass = 0; pass < 3 && cur.indexOf('&') >= 0; pass++) {
            Matcher m = HTML_ENTITY_ANY.matcher(cur);
            StringBuffer sb = new StringBuffer();
            boolean changed = false;
            while (m.find()) {
                String g = m.group(1), rep = null;
                if (g.charAt(0) == '#') {
                    try {
                        int cp = g.charAt(1) == 'x' || g.charAt(1) == 'X' ? Integer.parseInt(g.substring(2), 16) : Integer.parseInt(g.substring(1));
                        rep = cp == 0xA0 ? " " : new String(Character.toChars(cp));
                    } catch (Exception e) { rep = ""; }
                } else {
                    rep = HTML_NAMED.get(g);
                }
                if (rep == null) rep = m.group();
                else changed = true;
                m.appendReplacement(sb, Matcher.quoteReplacement(rep));
            }
            m.appendTail(sb);
            cur = sb.toString();
            if (!changed) break;
        }
        return cur;
    }

    /** A line's text as shown: entities a source left in it decoded (lyrics saved before 2026-12-02 too). */
    static String cleanText(String s) {
        return s == null || s.indexOf('&') < 0 || s.indexOf(';') < 0 ? s : decodeHtmlEntities(s);
    }

    /** Every line of [r] through {@link #cleanText}. */
    static void cleanEntities(Result r) {
        if (r == null) return;
        for (int i = 0; i < r.lines.size(); i++) {
            Line l = r.lines.get(i);
            String x = cleanText(l.text), tr = cleanText(l.trans), pr = cleanText(l.pron);
            if (x != null && !x.equals(l.text)) {
                Line n = new Line(l.time, l.explicitEnd ? l.endTime : 0, x, tr, l.words);
                n.pron = pr;
                r.lines.set(i, n);
            } else {
                l.trans = tr;
                l.pron = pr;
            }
            if (l.words != null) {
                try {
                    for (int j = 0; j < l.words.size(); j++) {
                        Word w = l.words.get(j);
                        String wt = cleanText(w.text);
                        if (wt != null && !wt.equals(w.text)) l.words.set(j, new Word(w.start, w.duration, wt));
                    }
                } catch (UnsupportedOperationException ignored) {}
            }
        }
    }

    private static boolean majorityHangul(List<String> lines) {
        int ko = 0;
        for (String s : lines) if (hasHangul(s)) ko++;
        return ko * 2 >= lines.size();
    }

    private static boolean hasLetters(List<String> lines) {
        for (String s : lines) if (hasLettersStr(s)) return true;
        return false;
    }

    private static boolean hasLettersStr(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) n++;
        return n >= 2;
    }

    private static boolean isMetaCell(List<String> lines) {
        return lines.size() == 1 && isMetaLine(lines.get(0));
    }

    private static boolean isMetaLine(String s) {
        if (s == null) return true;
        String t = s.trim();
        return t.startsWith("작사") || t.startsWith("작곡") || t.startsWith("편곡")
                || t.startsWith("가수") || t.startsWith("발매") || t.startsWith("수록")
                || t.startsWith("번역") || t.startsWith("출처") || t.startsWith("원문")
                || t.startsWith("해석") || t.startsWith("편집") || t.startsWith("분류:");
    }

    static String cleanTitle(String s) {
        if (s == null) return "";
        String r = s.replaceAll("(?i)\\s*[(\\[](feat\\.?|ft\\.?|with|prod\\.?|ver\\.?|version|remaster|live|ost|from\\s)[^)\\]]*[)\\]]", "");
        r = r.replaceAll("(?i)\\s+-\\s+.*(remaster|version|edit|live|mix|mono|stereo|ver\\.|tour|concert|session|acoustic|unplugged|ライブ).*$", "");
        return r.trim().isEmpty() ? s : r.trim();
    }

    private static String getText(String url, int timeout) throws Exception {
        return getTextWithHeader(url, null, null, timeout);
    }

    /** Every lyrics request goes through {@link LyricsNet} (same connection settings as before, L1-A1). */
    private static String getTextWithHeader(String url, String hKey, String hVal, int timeout) throws Exception {
        return LyricsNet.get(url, hKey, hVal, timeout);
    }

    private static JSONObject getObj(String url, int timeout) throws Exception {
        String s = getText(url, timeout);
        return s == null ? null : new JSONObject(s);
    }

    private static JSONObject getObjWithHeader(String url, String hKey, String hVal, int timeout) throws Exception {
        String s = getTextWithHeader(url, hKey, hVal, timeout);
        return s == null ? null : new JSONObject(s);
    }

    /** Cache (and picked lyrics) file name for a track id. */
    static String fileName(String id) { return Integer.toHexString(id.hashCode()) + "_" + id.length() + ".json"; }

    // ---- disk cache (v5: Namuwiki top-priority lyrics + native translation tracks) ----
    private static File file(String id) {
        if (Img.appContext == null) return null;
        File d = new File(Img.appContext.getCacheDir(), "lyrics_v10");
        d.mkdirs();
        return new File(d, fileName(id));
    }

    private static Result readDisk(String id) {
        try {
            File f = file(id);
            if (f == null || !f.exists()) return null;
            JSONObject o = new JSONObject(new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            if (!id.equals(o.optString("id"))) return null;
            Result r = fromJson(o);
            return r == null || r.lines.isEmpty() ? null : r;
        } catch (Exception e) { return null; }
    }

    /** A result as stored in the disk cache (also the format of picked lyrics, LyricsPin). Null if it has no lines array. */
    static Result fromJson(JSONObject o) throws Exception {
        Result r = new Result();
        r.synced = o.optBoolean("synced", false);
        r.source = o.optString("src", "");
        String te = o.optString("te", "");
        r.transEngine = te.isEmpty() ? null : te;
        r.loose = o.optBoolean("lz", false);
        r.pinned = o.optBoolean("pn", false);
        r.srcDurationMs = o.optLong("sd", 0L);
        r.srcBpm = (float) o.optDouble("sb", 0.0);
        String cr = o.optString("cr", "");
        r.copyright = cr.isEmpty() ? null : cr;
        String tk = o.optString("tk", "");
        r.trackingUrl = tk.isEmpty() ? null : tk;
        String wp = o.optString("wp", "");
        r.webPage = wp.startsWith("https://") ? wp : null;
        String wn = o.optString("wn", "");
        r.webName = wn.isEmpty() ? null : wn;
        JSONArray la = o.optJSONArray("lines");
        if (la == null) return null;
        for (int i = 0; i < la.length(); i++) {
            JSONObject lo = la.getJSONObject(i);
            List<Word> words = null;
            JSONArray wa = lo.optJSONArray("w");
            if (wa != null && wa.length() > 0) {
                words = new ArrayList<>(wa.length());
                for (int j = 0; j < wa.length(); j++) {
                    JSONObject wo = wa.getJSONObject(j);
                    words.add(new Word(wo.optLong("s"), wo.optLong("d"), wo.optString("t")));
                }
            }
            String tr = lo.optString("tr", null);
            // (2026-12-02) entities a source left in lyrics saved earlier are decoded when read
            Line line = new Line(lo.optLong("t"), lo.optLong("e"), cleanText(lo.optString("x")), (tr == null || tr.isEmpty()) ? null : cleanText(tr), words);
            String pr = lo.optString("pr", "");
            if (!pr.isEmpty()) line.pron = cleanText(pr);
            r.lines.add(line);
        }
        return r;
    }

    private static void writeDisk(String id, Result r) {
        try {
            File f = file(id);
            if (f == null) return;
            java.nio.file.Files.write(f.toPath(), toJson(id, r).toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    static JSONObject toJson(String id, Result r) throws Exception {
        JSONArray la = new JSONArray();
        for (Line l : r.lines) {
            JSONObject lo = new JSONObject().put("t", l.time).put("e", l.endTime).put("x", l.text);
            if (l.trans != null && !l.trans.isEmpty()) lo.put("tr", l.trans);
            if (l.pron != null && !l.pron.isEmpty()) lo.put("pr", l.pron);
            if (l.words != null && !l.words.isEmpty()) {
                JSONArray wa = new JSONArray();
                for (Word w : l.words) wa.put(new JSONObject().put("s", w.start).put("d", w.duration).put("t", w.text));
                lo.put("w", wa);
            }
            la.put(lo);
        }
        JSONObject o = new JSONObject().put("id", id).put("synced", r.synced).put("src", r.source).put("lines", la);
        if (r.transEngine != null) o.put("te", r.transEngine);
        if (r.loose) o.put("lz", true);
        if (r.pinned) o.put("pn", true);
        if (r.srcDurationMs > 0) o.put("sd", r.srcDurationMs);
        if (r.srcBpm > 0f) o.put("sb", (double) r.srcBpm);
        if (r.copyright != null && !r.copyright.isEmpty()) o.put("cr", r.copyright);
        if (r.trackingUrl != null && !r.trackingUrl.isEmpty()) o.put("tk", r.trackingUrl);
        if (r.webPage != null && !r.webPage.isEmpty()) o.put("wp", r.webPage);
        if (r.webName != null && !r.webName.isEmpty()) o.put("wn", r.webName);
        return o;
    }

    /** Estimates natural vocal duration for a sung lyric line so instrumental interludes never drag out the fill. */
    static long estimateVocalDurationMs(String text) {
        if (text == null || text.trim().isEmpty()) return 1800L;
        String s = text.trim();
        int cjk = 0, other = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isWhitespace(ch)) continue;
            if ((ch >= 0xAC00 && ch <= 0xD7A3) || (ch >= 0x3040 && ch <= 0x30FF) || (ch >= 0x4E00 && ch <= 0x9FFF)) cjk++;
            else other++;
        }
        long est = 1050L + cjk * 240L + other * 95L;
        return Math.max(2000L, Math.min(6800L, est));
    }

    /**
     * The end of each line as shown (user 2026-12-02, "가끔 싱크 가사중에 가사+간주를 합쳐놔서 가사 진도가 엄청 길어지는
     * 애들이 있네"): some synced lyrics time a line (or its last word) through the interlude after it, so the line fills
     * slowly for a long while. A last word much longer than the line's other words is cut to three times their usual
     * length (at least 1.2 s); a line without word timing whose own end is far past what its text takes to sing
     * ({@link #estimateVocalDurationMs} + 3 s) ends at that estimate; then {@link #finalizeEndTimes}, which also ends a
     * line at its estimate when the gap to the next one is long. The rest of the gap shows the interlude dots. Lyrics that
     * did not come through a provider lookup (web pages, Namuwiki, borrowed, picked) get the same. Changes {@code r}.
     */
    static Result fitEnds(Result r, long trackDurationMs) {
        if (r == null || !r.synced || r.lines.isEmpty()) return r;
        for (Line l : r.lines) {
            long est = estimateVocalDurationMs(l.text);
            if (l.words != null && !l.words.isEmpty()) {
                int n = l.words.size();
                Word last = l.words.get(n - 1);
                long cap;
                if (n >= 2) {
                    long[] d = new long[n - 1];
                    for (int i = 0; i < n - 1; i++) d[i] = l.words.get(i).duration;
                    java.util.Arrays.sort(d);
                    cap = Math.max(1200L, d[d.length / 2] * 3);
                    if (last.duration <= Math.max(2500L, cap)) continue;
                } else {
                    if (last.duration <= est + 3000L) continue;
                    cap = est;
                }
                try {
                    l.words.set(n - 1, new Word(last.start, cap, last.text));
                    if (l.explicitEnd && l.endTime > last.start + cap) l.endTime = last.start + cap;
                } catch (UnsupportedOperationException ignored) {}
            } else if (l.explicitEnd && l.endTime - l.time > est + 3000L) {
                l.endTime = l.time + est;
            }
        }
        return finalizeEndTimes(r, trackDurationMs);
    }

    static Result finalizeEndTimes(Result r, long trackDurationMs) {
        if (r == null || !r.synced || r.lines.isEmpty()) return r;
        // Pass 1: collapse explicit blank/interlude timestamp lines (e.g. "[01:24.00] ") into the previous line's endTime!
        List<Line> cleaned = new ArrayList<>(r.lines.size());
        for (int i = 0; i < r.lines.size(); i++) {
            Line cur = r.lines.get(i);
            String txt = cur.text == null ? "" : cur.text.trim();
            boolean isBlankMarker = txt.isEmpty() || "♪".equals(txt) || "🎵".equals(txt) || "...".equals(txt) || "…".equals(txt);
            if (isBlankMarker && !cleaned.isEmpty()) {
                Line prev = cleaned.get(cleaned.size() - 1);
                if (!prev.explicitEnd && cur.time > prev.time + 300L) {
                    prev.endTime = cur.time;
                    prev.explicitEnd = true;
                }
                continue;
            }
            cleaned.add(cur);
        }
        if (!cleaned.isEmpty()) {
            r.lines.clear();
            r.lines.addAll(cleaned);
        }

        // Pass 2: assign vocal endTimes; cap across long instrumental interludes so live fill finishes cleanly on tempo!
        for (int i = 0; i < r.lines.size(); i++) {
            Line cur = r.lines.get(i);
            long next = (i + 1 < r.lines.size()) ? r.lines.get(i + 1).time : -1L;
            if (cur.words != null && !cur.words.isEmpty()) {
                Word last = cur.words.get(cur.words.size() - 1);
                long wEnd = last.start + last.duration;
                if (wEnd > cur.time) {
                    cur.endTime = next > cur.time ? Math.min(wEnd, next) : wEnd;
                    cur.explicitEnd = true;
                    continue;
                }
            }
            if (cur.explicitEnd && cur.endTime > cur.time) {
                if (next > cur.time && cur.endTime > next) cur.endTime = next;
                continue;
            }
            long est = estimateVocalDurationMs(cur.text);
            if (next > cur.time) {
                long gap = next - cur.time;
                // If there is a clear instrumental interlude (> est + 2.2s), end vocal fill at cur.time + est!
                if (gap > est + 2200L) {
                    cur.endTime = cur.time + est;
                } else {
                    cur.endTime = next;
                }
            } else {
                long tail = trackDurationMs > cur.time ? Math.min(cur.time + Math.max(est, 4800L), trackDurationMs) : cur.time + est;
                cur.endTime = Math.max(cur.time + 1800L, tail);
            }
        }
        return r;
    }

    static Result parseYrc(String yrc) {
        if (yrc == null || yrc.isEmpty()) return null;
        Result r = new Result();
        for (String raw : yrc.split("\n")) {
            String trimmed = raw.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("{")) continue;
            Matcher lm = YRC_LINE.matcher(trimmed);
            if (!lm.matches()) continue;
            long start = Long.parseLong(lm.group(1));
            long dur = Long.parseLong(lm.group(2));
            String body = lm.group(3);
            Matcher wm = YRC_WORD.matcher(body);
            List<Word> words = new ArrayList<>();
            StringBuilder full = new StringBuilder();
            while (wm.find()) {
                long ws = Long.parseLong(wm.group(1));
                long wd = Long.parseLong(wm.group(2));
                String wt = wm.group(3);
                if (wt == null || wt.isEmpty()) continue;
                words.add(new Word(ws, wd, wt));
                full.append(wt);
            }
            String text = full.toString().trim();
            if (!text.isEmpty()) r.lines.add(new Line(start, start + Math.max(1L, dur), text, words.isEmpty() ? null : words));
        }
        r.lines.sort((a, b) -> Long.compare(a.time, b.time));
        r.synced = !r.lines.isEmpty();
        return r.synced ? r : null;
    }

    /** Parses standard LRC (including [offset:±ms] tag!), Enhanced LRC, and plain text fallback. */
    static Result parse(String synced, String plain) {
        Result r = new Result();
        if (synced != null && !synced.isEmpty() && !"null".equals(synced)) {
            long offsetMs = 0L;
            Matcher om = OFFSET_TAG.matcher(synced);
            if (om.find()) {
                try { offsetMs = Long.parseLong(om.group(1)); } catch (Exception ignored) {}
            }
            for (String raw : synced.split("\n")) {
                Matcher m = TAG.matcher(raw);
                List<Long> times = new ArrayList<>();
                int end = 0;
                while (m.find()) {
                    long ms = Math.max(0L, parseTagMs(m.group(1), m.group(2), m.group(3)) - offsetMs);
                    times.add(ms);
                    end = m.end();
                }
                if (times.isEmpty()) continue;
                String body = raw.substring(end).trim();
                List<Word> words = parseEnhancedWords(body, offsetMs);
                String text = words != null ? joinWords(words) : body;
                for (long tm : times) r.lines.add(new Line(tm, 0, text, words));
            }
            r.lines.sort((a, b) -> Long.compare(a.time, b.time));
            r.synced = !r.lines.isEmpty();
        }
        if (r.lines.isEmpty() && plain != null && !plain.isEmpty() && !"null".equals(plain)) {
            for (String s : plain.split("\n")) {
                String t = s.trim();
                if (!t.isEmpty()) r.lines.add(new Line(-1, t));
            }
        }
        return r.lines.isEmpty() ? null : r;
    }

    private static long parseTagMs(String min, String sec, String frac) {
        long ms = Long.parseLong(min) * 60000L + Long.parseLong(sec) * 1000L;
        if (frac != null) {
            ms += frac.length() == 2 ? Long.parseLong(frac) * 10L
                    : (frac.length() == 1 ? Long.parseLong(frac) * 100L : Long.parseLong(frac.substring(0, 3)));
        }
        return ms;
    }

    private static List<Word> parseEnhancedWords(String body, long offsetMs) {
        if (!body.contains("<")) return null;
        Matcher wm = ELRC_WORD.matcher(body);
        List<Long> starts = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        while (wm.find()) {
            starts.add(Math.max(0L, parseTagMs(wm.group(1), wm.group(2), wm.group(3)) - offsetMs));
            texts.add(wm.group(4));
        }
        if (starts.isEmpty()) return null;
        List<Word> out = new ArrayList<>(starts.size());
        for (int i = 0; i < starts.size(); i++) {
            long s = starts.get(i);
            long d = i + 1 < starts.size() ? Math.max(80L, starts.get(i + 1) - s) : 500L;
            out.add(new Word(s, d, texts.get(i)));
        }
        return out;
    }

    private static String joinWords(List<Word> words) {
        StringBuilder sb = new StringBuilder();
        for (Word w : words) sb.append(w.text);
        return sb.toString().trim();
    }
}
