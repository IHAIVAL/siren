package com.oneuibook.prism;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** Content screens. */
final class Pages {
    private Pages() {}

    static List<Widgets.Item> items(JSONArray a) {
        List<Widgets.Item> l = new ArrayList<>();
        if (a == null) return l;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            JSONObject t;
            if (o.optJSONObject("episode") != null && !o.has("type")) t = o.optJSONObject("episode");
            else if (o.optJSONObject("show") != null && !o.has("type")) t = o.optJSONObject("show");
            else if (o.has("track") || o.has("item")) t = Spotify.itemTrack(o);
            else if (!o.has("type") && o.optJSONObject("album") != null) t = o.optJSONObject("album");
            else t = o;
            Widgets.Item it = Widgets.Item.of(t);
            if (it != null && it.id != null && it.id.length() > 0) l.add(it);
        }
        return l;
    }

    static List<String> uris(List<Widgets.Item> l) {
        List<String> u = new ArrayList<>();
        for (Widgets.Item i : l) u.add(i.uri);
        return u;
    }

    // ------------------------------------------------------------------ Spotify album songs
    /** What {@link #loadAlbum} hands back on the UI thread. */
    interface AlbumCb {
        /** {@code album}: the album object the songs were found with (null when only {@code fallback} was null too). */
        void ok(JSONObject album, List<Widgets.Item> tracks);
        void err(int code, String msg);
    }

    /**
     * Loads a Spotify album's songs: {@code /albums/{id}}, then its {@code /tracks} pages, then a search matched by the
     * album's id or name. Every request goes through {@link Spotify#get} / {@link Spotify#getFirst} /
     * {@link Spotify#callCached} (the API host allow-list, the cache and the 429 handling apply); the callback runs on the UI
     * thread. {@code title}, {@code uri}, {@code image}: what is known of the album already; {@code fallback}: its object
     * so far (may be null), for the songs' album info when {@code /albums/{id}} itself fails. Used by the album page and the
     * player's album side.
     */
    static void loadAlbum(String id, String title, String uri, String image, JSONObject fallback, AlbumCb cb) {
        Spotify.get("/albums/" + id, new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                JSONObject t = o.optJSONObject("tracks");
                JSONArray a = t == null ? null : t.optJSONArray("items");
                List<Widgets.Item> l = items(a);
                if (l.isEmpty()) { albumTracksFallback(id, title, uri, image, fallback, o, 0, "", cb); return; }
                decorateAlbumTracks(l, o, id, title, uri, image);
                cb.ok(o, l);
            }
            @Override public void err(int c, String e) {
                if (c == 429) { cb.err(429, e); return; }
                albumTracksFallback(id, title, uri, image, fallback, fallback, c, e, cb);
            }
        });
    }

    private static void decorateAlbumTracks(List<Widgets.Item> l, JSONObject src, String id, String title, String uri, String image) {
        String img = src != null ? Spotify.image(src, 120) : image;
        for (Widgets.Item it : l) {
            if (it.image == null || it.image.isEmpty()) it.image = img;
            if (src != null && it.raw != null && it.raw.optJSONObject("album") == null) {
                try {
                    it.raw.put("album", new JSONObject()
                            .put("id", src.optString("id", id))
                            .put("name", src.optString("name", title))
                            .put("uri", src.optString("uri", uri))
                            .put("images", src.optJSONArray("images")));
                } catch (Exception ignored) {}
            }
        }
    }

    private static void albumTracksFallback(String id, String title, String uri, String image, JSONObject fallback,
                                            JSONObject albumObj, int prevCode, String prevErr, AlbumCb cb) {
        if (prevCode == 429 || Spotify.isRateLimited()) { cb.err(429, prevErr); return; }
        Spotify.getFirst(new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                List<Widgets.Item> l = items(o.optJSONArray("items"));
                if (l.isEmpty()) { albumSearchFallback(id, title, uri, image, fallback, albumObj, prevCode, prevErr, cb); return; }
                JSONObject src = albumObj != null ? albumObj : fallback;
                decorateAlbumTracks(l, src, id, title, uri, image);
                cb.ok(src, l);
            }
            @Override public void err(int c, String e) {
                if (c == 429) { cb.err(429, e); return; }
                albumSearchFallback(id, title, uri, image, fallback, albumObj, c != 0 ? c : prevCode, e != null && !e.isEmpty() ? e : prevErr, cb);
            }
        }, "/albums/" + id + "/tracks?limit=50", "/albums/" + id + "/tracks?limit=10");
    }

    /** Final album fallback: recover tracks via /search?type=track matched strictly by album ID (works even if /albums/{id} fails!). */
    private static void albumSearchFallback(String id, String title, String uri, String image, JSONObject fallback,
                                            JSONObject albumObj, int errCode, String errMsg, AlbumCb cb) {
        if (title == null || title.trim().isEmpty()) { cb.err(errCode, errMsg); return; }
        Spotify.IO.execute(() -> {
            JSONArray found = new JSONArray();
            String wantAlbumId = id == null ? "" : id;
            String wantTitle = DetailPage.normArtistName(title);
            String[] qs = {"album:\"" + title + "\"", title};
            for (String q : qs) {
                try {
                    JSONObject s = Spotify.callCached("/search?type=track&limit=10&q=" + Spotify.enc(q));
                    JSONObject trs = s == null ? null : s.optJSONObject("tracks");
                    JSONArray a = trs == null ? null : trs.optJSONArray("items");
                    if (a == null) continue;
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject tr = a.optJSONObject(i);
                        if (tr == null) continue;
                        JSONObject al = tr.optJSONObject("album");
                        if (al == null) continue;
                        boolean idMatch = !wantAlbumId.isEmpty() && wantAlbumId.equals(al.optString("id"));
                        boolean nameMatch = !wantTitle.isEmpty() && wantTitle.equals(DetailPage.normArtistName(al.optString("name")));
                        if (idMatch || nameMatch) found.put(tr);
                    }
                    if (found.length() > 0) break;
                } catch (Exception ignored) {}
            }
            List<Widgets.Item> l = items(found);
            java.util.Collections.sort(l, (a, b) -> {
                int da = a.raw == null ? 0 : a.raw.optInt("disc_number", 1);
                int db = b.raw == null ? 0 : b.raw.optInt("disc_number", 1);
                if (da != db) return Integer.compare(da, db);
                int ta = a.raw == null ? 0 : a.raw.optInt("track_number", 0);
                int tb = b.raw == null ? 0 : b.raw.optInt("track_number", 0);
                return Integer.compare(ta, tb);
            });
            if (!l.isEmpty()) {
                JSONObject src = albumObj != null ? albumObj : fallback;
                decorateAlbumTracks(l, src, id, title, uri, image);
                Spotify.MAIN.post(() -> cb.ok(src, l));
            } else {
                Spotify.MAIN.post(() -> cb.err(errCode, errMsg));
            }
        });
    }

    // ------------------------------------------------------------------ on-device music
    static List<Widgets.Item> localSongs() {
        List<Widgets.Item> l = new ArrayList<>();
        for (Player.Track t : LocalMusic.songs) l.add(LocalMusic.item(t));
        return l;
    }

    static List<Widgets.Item> localGroups(boolean album) {
        List<Widgets.Item> l = new ArrayList<>();
        for (Map.Entry<String, List<Player.Track>> e : LocalMusic.group(album).entrySet())
            l.add(LocalMusic.group(e.getKey(), e.getValue(), album));
        return l;
    }

    /** Returns true (and fills {@code into}) when local mode can't show music yet. */
    static boolean localBlocked(Page p, LinearLayout into) {
        MainActivity m = p.main;
        if (!LocalMusic.hasPermission(m)) {
            into.addView(Widgets.messageCard(m, Icons.NOTE, m.getString(R.string.local_permission), m.getString(R.string.allow),
                    v -> LocalMusic.requestPermission(m)));
            return true;
        }
        if (!LocalMusic.loaded) { into.addView(Widgets.spinner(m, 200)); return true; }
        if (LocalMusic.songs.isEmpty()) { into.addView(Widgets.messageCard(m, Icons.NOTE, m.getString(R.string.local_empty), null, null)); return true; }
        return false;
    }

    static void localHome(Page p) {
        MainActivity m = p.main;
        LinearLayout c = p.content;
        if (localBlocked(p, c)) return;
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        c.addView(Widgets.section(m, m.getString(h >= 5 && h < 12 ? R.string.greet_morning : (h >= 12 && h < 18 ? R.string.greet_afternoon : R.string.greet_evening))));
        if (Settings.pref(m, "home_recap", true)) c.addView(recapBanner(m, 2), Widgets.MW);
        List<Widgets.Item> albums = localGroups(true);
        LinearLayout row = Widgets.rail(c, 8);
        for (int i = 0; i < Math.min(10, albums.size()); i++) {
            Widgets.Item x = albums.get(i);
            x.caption = m.getString(R.string.recently_added);
            x.icon = Icons.CLOCK;
            Widgets.addToRail(row, Widgets.posterCard(m, x, v -> m.openItem(x)), Widgets.posterW());
        }
        c.addView(Widgets.section(m, m.getString(R.string.lib_albums)));
        LinearLayout r2 = Widgets.rail(c, 8);
        // rails stay short (the full lists live in the library): thousands of cards made the home screen hang
        for (Widgets.Item x : albums.subList(0, Math.min(40, albums.size()))) Widgets.addToRail(r2, Widgets.squareCard(m, x, Widgets.squareDp(), v -> m.openItem(x)), Ui.dp(Widgets.squareDp()));
        List<Widgets.Item> songs = localSongs();
        c.addView(Widgets.section(m, m.getString(R.string.all_songs)));
        Widgets.trackColumns(c, songs.subList(0, Math.min(30, songs.size())), i -> m.playList(songs, i, null));
        c.addView(Widgets.section(m, m.getString(R.string.lib_artists)));
        LinearLayout r3 = Widgets.rail(c, 8);
        List<Widgets.Item> artists = localGroups(false);
        for (Widgets.Item x : artists.subList(0, Math.min(40, artists.size()))) {
            x.type = "lartist";
            Widgets.addToRail(r3, Widgets.squareCard(m, x, Widgets.squareDp(), v -> m.openItem(x)), Ui.dp(Widgets.squareDp()));
        }
    }

    /** Album / artist / all-songs list for on-device music. */
    static final class LocalListPage extends Page {
        final Widgets.Item group;

        LocalListPage(MainActivity m, Widgets.Item group) {
            super(m, group.title, true);
            this.group = group;
            back = true;
            headerIcons = new int[0];
        }

        private boolean isAlbum() { return group.uri != null && group.uri.startsWith("lalbum"); }

        /** Sort for this kind of list: albums default to track order, everything else to recently added. */
        private String sortKey() { return isAlbum() ? "lsort_album" : "lsort_list"; }
        private String sort() { return MainActivity.prefs(main).getString(sortKey(), isAlbum() ? "track" : "added"); }

        private List<Player.Track> sorted() {
            List<Player.Track> l = new ArrayList<>(group.uri == null ? LocalMusic.songs : LocalMusic.tracksFor(group.uri));
            final java.text.Collator col = java.text.Collator.getInstance();
            switch (sort()) {
                case "track":
                    java.util.Collections.sort(l, (a, b) -> {
                        if (a.disc != b.disc) return Integer.compare(a.disc, b.disc);
                        // songs without a number go after the numbered ones, by title
                        int ta = a.trackNo == 0 ? Integer.MAX_VALUE : a.trackNo, tb = b.trackNo == 0 ? Integer.MAX_VALUE : b.trackNo;
                        return ta != tb ? Integer.compare(ta, tb) : col.compare(a.name, b.name);
                    });
                    break;
                case "title": java.util.Collections.sort(l, (a, b) -> col.compare(a.name, b.name)); break;
                case "artist": java.util.Collections.sort(l, (a, b) -> col.compare(a.artist, b.artist)); break;
                case "duration": java.util.Collections.sort(l, (a, b) -> Long.compare(a.duration, b.duration)); break;
                default: java.util.Collections.sort(l, (a, b) -> Long.compare(b.added, a.added));
            }
            return l;
        }

        @Override void build() {
            List<Player.Track> tracks = sorted();
            List<Widgets.Item> l = new ArrayList<>();
            for (Player.Track t : tracks) l.add(LocalMusic.item(t));
            LinearLayout row = new LinearLayout(main);
            row.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(10));
            row.addView(DetailPage.pillButton(main, Icons.PLAY_SMALL, main.getString(R.string.play), true, v -> main.playList(l, 0, group.uri, group.title, l.size())),
                    new LinearLayout.LayoutParams(0, Ui.dp(48), 1f));
            row.addView(new View(main), new LinearLayout.LayoutParams(Ui.dp(12), 1));
            row.addView(DetailPage.pillButton(main, Icons.SHUFFLE, main.getString(R.string.shuffle), false, v -> {
                Player.shuffle = true;
                main.playList(l, (int) (Math.random() * l.size()), group.uri, group.title, l.size());
            }), new LinearLayout.LayoutParams(0, Ui.dp(48), 1f));
            content.addView(row, Widgets.MW);
            content.addView(sortBar(), Widgets.MW);
            boolean numbers = isAlbum() && "track".equals(sort());
            // several discs (merged "Disc 1 / Disc 2" albums, or disc tags): a heading before each disc
            java.util.Set<Integer> discs = new java.util.TreeSet<>();
            for (Player.Track t : tracks) discs.add(t.disc);
            boolean discHeads = numbers && discs.size() > 1;
            int lastDisc = Integer.MIN_VALUE;
            for (int i = 0; i < l.size(); i++) {
                final int idx = i;
                if (discHeads && tracks.get(i).disc != lastDisc) {
                    lastDisc = tracks.get(i).disc;
                    TextView dh = Ui.text(main, lastDisc > 0 ? main.getString(R.string.disc_n, lastDisc) : main.getString(R.string.disc_other), 15, Ui.semibold, Ui.text2());
                    dh.setPadding(Ui.dp(20), Ui.dp(i == 0 ? 6 : 18), Ui.dp(20), Ui.dp(6));
                    content.addView(dh, Widgets.MW);
                }
                LinearLayout r = (LinearLayout) Widgets.trackRow(main, l.get(i), 0, v -> main.playList(l, idx, group.uri, group.title, l.size()), null);
                // album in track order: the track number sits at the very left, before the cover
                Player.Track t = tracks.get(i);
                if (numbers) {
                    TextView n = Ui.text(main, t.trackNo > 0 ? String.valueOf(t.trackNo) : "–", 14, Ui.medium, Ui.text2());
                    n.setGravity(Gravity.CENTER);
                    r.addView(n, 0, new LinearLayout.LayoutParams(Ui.dp(26), Ui.dp(44)));
                    r.setPadding(Ui.dp(8), r.getPaddingTop(), r.getPaddingRight(), r.getPaddingBottom());
                }
                content.addView(r, Widgets.MW);
            }
        }

        /** Sort chips, plus "set cover" / "reset cover" for albums. */
        private View sortBar() {
            MainActivity m = main;
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(m);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout bar = new LinearLayout(m);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setPadding(Ui.dp(16), Ui.dp(2), Ui.dp(16), Ui.dp(8));
            hs.addView(bar);
            String[][] opts = isAlbum()
                    ? new String[][]{{"track", m.getString(R.string.sort_track)}, {"title", m.getString(R.string.sort_title)}, {"added", m.getString(R.string.sort_added)}, {"duration", m.getString(R.string.sort_duration)}}
                    : new String[][]{{"added", m.getString(R.string.sort_added)}, {"title", m.getString(R.string.sort_title)}, {"artist", m.getString(R.string.sort_artist)}, {"duration", m.getString(R.string.sort_duration)}};
            String cur = sort();
            for (String[] o : opts) bar.addView(chip(o[1], o[0].equals(cur), v -> {
                MainActivity.prefs(m).edit().putString(sortKey(), o[0]).apply();
                rebuild();
            }), chipLp());
            if (isAlbum()) {
                String albumId = group.uri;
                bar.addView(chip(m.getString(R.string.cover_set), false, v -> m.pickCover(albumId)), chipLp());
                if (LocalMusic.hasCover(albumId)) bar.addView(chip(m.getString(R.string.cover_reset), false, v -> {
                    LocalMusic.clearCover(albumId);
                }), chipLp());
            }
            return hs;
        }

        private static LinearLayout.LayoutParams chipLp() {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(34));
            lp.rightMargin = Ui.dp(8);
            return lp;
        }

        private TextView chip(String label, boolean on, View.OnClickListener click) {
            TextView t = Ui.text(main, label, 14, on ? Ui.semibold : Ui.medium, on ? 0xFFFFFFFF : Ui.text());
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(14), 0, Ui.dp(14), 0);
            t.setBackground(Ui.round(on ? Ui.ACCENT : Ui.chip(), 100));
            t.setOnClickListener(click);
            Ui.press(t, Ui.PRESS_BUTTON);
            return t;
        }
    }

    static final class LocalGroupsPage extends Page {
        final boolean album;

        LocalGroupsPage(MainActivity m, boolean album) {
            super(m, m.getString(album ? R.string.lib_albums : R.string.lib_artists), true);
            this.album = album;
            back = true;
            headerIcons = new int[0];
        }

        @Override void build() {
            for (Widgets.Item x : localGroups(album)) {
                if (!album) x.type = "lartist";
                content.addView(entityRow(main, x), Widgets.MW);
            }
        }
    }

    static List<Widgets.Item> localSearch(String q) {
        String s = q.toLowerCase(Locale.ROOT);
        List<Widgets.Item> l = new ArrayList<>();
        for (Player.Track t : LocalMusic.songs)
            if (t.name.toLowerCase(Locale.ROOT).contains(s) || t.artist.toLowerCase(Locale.ROOT).contains(s) || t.album.toLowerCase(Locale.ROOT).contains(s))
                l.add(LocalMusic.item(t));
        return l;
    }

    /** Shown when Spotify is not connected yet. */
    static void connectPrompt(Page p, LinearLayout into) {
        MainActivity m = p.main;
        boolean conf = Spotify.configured();
        into.addView(Widgets.messageCard(m, Icons.PROFILE,
                m.getString(conf ? R.string.connect_message : R.string.setup_message),
                m.getString(conf ? R.string.connect_spotify : R.string.setup_spotify),
                v -> { if (Spotify.configured()) Spotify.login(m); else m.push(new Settings.SetupGuidePage(m)); }));
    }

    // ------------------------------------------------------------------ Home
    /** Default home order: "My playlists" sits right above "My charts". */
    static final String[] HOME_DEFAULT = {"recent", "foryou", "artists", "playlists", "charts"};
    static final int[] HOME_TITLES = {R.string.home_recent, R.string.home_heard, R.string.home_artists, R.string.home_playlists, R.string.home_charts};

    /** The saved order, or the default if it is missing / from an older version (all six keys, each once). */
    static String[] homeOrder(Context c) {
        String s = MainActivity.prefs(c).getString("home_order", null);
        if (s != null) {
            String[] o = s.split(",");
            java.util.Set<String> seen = new java.util.HashSet<>(java.util.Arrays.asList(o));
            if (o.length == HOME_DEFAULT.length && seen.size() == o.length && seen.containsAll(java.util.Arrays.asList(HOME_DEFAULT))) return o;
        }
        return HOME_DEFAULT.clone();
    }

    /**
     * Every row of the Spotify home that Settings > Content can hide (user 2026-12-01, "홈 화면에 표시되는 모든 항목"),
     * in the home's order: setting "home_" + id, on by default.
     */
    static final String[] HOME_ROWS = {"recap", "recent", "today", "newforyou", "playlists", "foryou", "liked", "savedalbums",
            "artists", "artistrecords", "newalbums", "charts"};
    static final int[] HOME_ROW_TITLES = {R.string.home_recap, R.string.home_recent, R.string.home_today, R.string.home_new_for_you,
            R.string.home_playlists, R.string.home_heard, R.string.lib_liked, R.string.exp_saved_albums, R.string.home_artists,
            R.string.home_artist_records_rows, R.string.exp_new_albums, R.string.home_charts};

    static boolean homeRowOn(Context c, String id) { return Settings.pref(c, "home_" + id, true); }

    static int homeTitle(String key) {
        for (int i = 0; i < HOME_DEFAULT.length; i++) if (HOME_DEFAULT[i].equals(key)) return HOME_TITLES[i];
        return R.string.tab_home;
    }

    /** Recap entry card on Home: a flat One UI card with a soft accent wash and a hairline (never samples the backdrop). */
    static View recapBanner(MainActivity m, boolean localFirst) {
        return recapBanner(m, localFirst ? 2 : 0);
    }

    /** sourceMode: 0 = Spotify, 2 = Local. */
    static View recapBanner(MainActivity m, int sourceMode) {
        FrameLayout wrap = new FrameLayout(m);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        int side = Ui.dp(20);
        wrap.setPadding(side, Ui.dp(6), side, Ui.dp(22));

        final float radDp = 24f;
        LinearLayout card = new LinearLayout(m) {
            private final android.graphics.RectF r = new android.graphics.RectF();
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Paint st = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            {
                setWillNotDraw(false);
                st.setStyle(android.graphics.Paint.Style.STROKE);
            }
            @Override protected void onDraw(android.graphics.Canvas c) {
                float w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                r.set(0, 0, w, h);
                float rad = Ui.dpf(radDp);
                // the card itself (it sits inside the backdrop, so it must not sample it)
                int baseCol = Ui.dark ? 0xFF1A1B22 : 0xFFFFFFFF;
                p.setShader(null);
                p.setColor(baseCol);
                c.drawRoundRect(r, rad, rad, p);

                // a soft accent wash from the top left
                p.setShader(new android.graphics.LinearGradient(0, 0, w * 0.72f, h,
                        new int[]{Ui.alpha(Ui.ACCENT, Ui.dark ? 0.22f : 0.13f),
                                Ui.alpha(Ui.ACCENT, Ui.dark ? 0.05f : 0.02f), 0x00000000},
                        new float[]{0f, 0.55f, 1f}, android.graphics.Shader.TileMode.CLAMP));
                c.drawRoundRect(r, rad, rad, p);
                p.setShader(null);

                // (user 2026-12-02, no Apple-style glass: the top highlight band and the bright diagonal rim are gone;
                // an even One UI hairline instead, as on the other cards)
                st.setStrokeWidth(Math.max(1f, Ui.dpf(0.95f)));
                st.setColor(Ui.dark ? 0x2EFFFFFF : 0x1A000000);
                r.inset(st.getStrokeWidth() * 0.5f, st.getStrokeWidth() * 0.5f);
                c.drawRoundRect(r, Math.max(0f, rad - st.getStrokeWidth() * 0.5f),
                        Math.max(0f, rad - st.getStrokeWidth() * 0.5f), st);
            }
        };
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(15), Ui.dp(13), Ui.dp(15), Ui.dp(13));
        card.setElevation(Ui.dpf(Ui.dark ? 0f : 1.5f));

        FrameLayout badge = new FrameLayout(m);
        android.graphics.drawable.GradientDrawable bBg = Ui.round(Ui.alpha(Ui.ACCENT, Ui.dark ? 0.24f : 0.14f), 13);
        bBg.setStroke(Math.max(1, Ui.dp(0.75f)), Ui.alpha(Ui.ACCENT, Ui.dark ? 0.42f : 0.24f));
        badge.setBackground(bBg);
        badge.addView(new Icons.IconView(m, Icons.RECAP, 21, Ui.ACCENT),
                new FrameLayout.LayoutParams(Ui.dp(24), Ui.dp(24), Gravity.CENTER));
        card.addView(badge, new LinearLayout.LayoutParams(Ui.dp(42), Ui.dp(42)));

        LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(13), 0, Ui.dp(8), 0);
        int titleRes = sourceMode == 2 ? R.string.recap_local : R.string.recap_spotify;
        col.addView(Ui.text(m, m.getString(titleRes), 15.5f, Ui.bold, Ui.text()), Widgets.MW);
        TextView sub = Ui.text(m, m.getString(R.string.recap_card_sub), 12.5f, Ui.regular, Ui.text2());
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = Ui.dp(2);
        col.addView(sub, sl);
        card.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.addView(new Icons.IconView(m, Icons.CHEVRON, 15, Ui.text3()), new LinearLayout.LayoutParams(Ui.dp(18), Ui.dp(18)));
        card.setOnClickListener(v -> m.push(new RecapPage(m, sourceMode)));
        Ui.press(card, Ui.PRESS_ROW);

        wrap.addView(card, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    static final class HomePage extends Page {
        /**
         * The playing album's colours washed in at the top of home, as on Explore (user 2026-12-02 "홈화면 배경에 앨범컬러
         * 블러 넣는건 어디감"; the wash had only ever been on Explore). Same Settings switch (AlbumTint.PREF).
         */
        private final AlbumTint tint = new AlbumTint();
        private final Runnable tintListener = () -> tint.onPlayer(main);

        HomePage(MainActivity m) {
            super(m, m.getString(R.string.tab_home), true);
            scroll.setBackground(tint);   // fixed behind the whole page (user 2026-12-02 "그라데이션 전체 화면으로 적용")
            // (user 2026-12-01 "플레이리스트 두개 더 틀었는데 최근 재생에 추가 안됨": what starts playing goes to the front of
            // the recent grid at once; Spotify's own history lists a song only after it has played a while)
            Player.listeners.add(() -> { if (RecentSeen.note(main)) refreshRecentGrid(); });
            Spotify.onQuickRefreshed = this::freshArrived;
            onPullRefresh = () -> {
                if (main.isLocalSource()) LocalMusic.load(main, this::rebuild);
                else {
                    // (while Spotify asks the app to wait, a pull keeps what home shows: a reload would only fail)
                    if (!Spotify.isRateLimited()) {
                        Spotify.invalidateUserCache();
                        shown.clear();
                    }
                    rebuild();
                }
            };
        }

        /**
         * What each part of the page showed (by a key per part), so a rebuild for a new width draws it again at once: the
         * side panel's squeeze then rebuilds home at its start and the recent tiles glide to their new cells, two by two
         * (user 2026-12-01 "최근 재생 드로워 바뀌는 애니메이션 뭔데. 이거 두개씩 묶어 바뀌기로 했잖아"; the split motion
         * approved in the foldable demo). A pull to refresh starts over.
         */
        private final java.util.Map<String, List<Widgets.Item>> shown = new java.util.HashMap<>();

        /**
         * A fresh answer came back different from the saved one home showed at once: home is drawn again from the fresh
         * answers (all in memory by then), when the user is at the top of it; otherwise with the next refresh or visit.
         */
        private void freshArrived() {
            removeCallbacks(redrawFresh);
            postDelayed(redrawFresh, 1500);
        }

        private final Runnable redrawFresh = () -> {
            if (!isAttachedToWindow() || getVisibility() != VISIBLE || main.isLocalSource()) return;
            if (scroll.getScrollY() > Ui.dp(8)) return;
            shown.clear();
            rebuild();
        };

        /** Follows the song only while home is on screen; catches up when shown (as ExplorePage). */
        @Override public void onVisibilityAggregated(boolean isVisible) {
            super.onVisibilityAggregated(isVisible);
            Player.listeners.remove(tintListener);
            if (isVisible && isAttachedToWindow()) {
                Player.listeners.add(tintListener);
                tint.onPlayer(main);
            }
        }

        @Override protected void onDetachedFromWindow() {
            Player.listeners.remove(tintListener);
            super.onDetachedFromWindow();
        }

        @Override boolean rebuildsInstantly() { return shown.containsKey("recent") && !main.isLocalSource() && Spotify.loggedIn(); }

        /**
         * A home shelf of covers (user 2026-12-01: home redesigned after Spotify's home, built with every row the API can
         * give, numbered, and trimmed with the user from there). Loaded once near the screen, like explore's.
         */
        static final class HomeShelf {
            final String title;
            final boolean tracks;
            final HomeSource src;
            volatile String loadedTitle;
            TextView head;
            LinearLayout slot, rail;
            boolean started;
            int number;
            HomeShelf(String title, boolean tracks, HomeSource src) { this.title = title; this.tracks = tracks; this.src = src; }
        }

        /** Fills one home row; runs on {@link Spotify#IO}. An empty list (or an exception) hides the row. */
        interface HomeSource { List<Widgets.Item> load(HomeShelf s) throws Exception; }

        private final List<HomeShelf> shelves = new ArrayList<>();
        private boolean nearListener;
        private int req;

        /** Section title led by its number while the rows are trimmed (2026-12-01; the numbers go once the set is settled). */
        private static TextView numbered(Context c, int n, String title) {
            TextView t = Widgets.section(c, "");
            t.setText(numberedTitle(n, title));
            return t;
        }

        private static CharSequence numberedTitle(int n, String title) {
            android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
            b.append(String.valueOf(n)).append("  ");
            b.setSpan(new android.text.style.ForegroundColorSpan(Ui.text3()), 0, b.length(), 0);
            b.append(title);
            return b;
        }

        /**
         * Every row home can show, in order: the user's five sections (in the order set in Settings → Home order) at their
         * places, and the rows after Spotify's home between them.
         */
        private List<Object> homeSpecs() {
            MainActivity m = main;
            final String topArtists = "/me/top/artists?limit=20&time_range=medium_term";
            final String following = "/me/following?type=artist&limit=50";
            List<Object> l = new ArrayList<>();
            // (user 2026-12-01 "순서 배정 필요 ... 추천순", then "최근 들, 다시들어보세요, 많이 들은 추천도 내 플레이 리스트
            // 아래로": the places played from, today's picks and new music, the user's playlists, then what was heard lately
            // and most, the user's collection, the artists, new and wider rows)
            l.add("recent");
            // (Spotify: "today's picks": saved albums and long-time favourites, a new handful each day)
            if (homeRowOn(m, "today")) l.add(new HomeShelf(m.getString(R.string.home_today), false, s -> {
                List<Widgets.Item> pool = new ArrayList<>(items(ExplorePage.page("/me/albums?limit=50", null)));
                pool.addAll(ExplorePage.albumsOf(ExplorePage.page("/me/top/tracks?limit=50&time_range=long_term", null), 50));
                pool = ExplorePage.distinctByName(pool);
                java.util.Collections.shuffle(pool, new java.util.Random(java.time.LocalDate.now().toEpochDay()));
                return pool.size() > 12 ? new ArrayList<>(pool.subList(0, 12)) : pool;
            }));
            // (Spotify: "new music for you": the latest releases of the artists listened to and followed)
            if (homeRowOn(m, "newforyou")) l.add(new HomeShelf(m.getString(R.string.home_new_for_you), false, s -> {
                List<JSONObject> ar = new ArrayList<>();
                java.util.Set<String> ids = new java.util.HashSet<>();
                JSONArray top = ExplorePage.page(topArtists, null), f = ExplorePage.page(following, "artists");
                for (JSONArray a : new JSONArray[]{top, f})
                    for (int i = 0; i < a.length() && ar.size() < 8; i++) {
                        JSONObject o = a.optJSONObject(i);
                        if (o != null && ids.add(o.optString("id"))) ar.add(o);
                    }
                List<JSONObject> rel = new ArrayList<>();
                for (JSONObject o : ar) {
                    JSONArray a = ExplorePage.page("/artists/" + o.optString("id") + "/albums?include_groups=album,single&limit=3", null);
                    for (int j = 0; j < a.length(); j++) if (a.optJSONObject(j) != null) rel.add(a.optJSONObject(j));
                }
                rel.sort((x, y) -> y.optString("release_date").compareTo(x.optString("release_date")));
                JSONArray out = new JSONArray();
                for (JSONObject o : rel) out.put(o);
                return ExplorePage.distinctByName(items(out));
            }));
            l.add("playlists");
            // (the songs heard lately, most and over the years: one row, see forYouSection)
            l.add("foryou");
            if (homeRowOn(m, "liked"))
                l.add(new HomeShelf(m.getString(R.string.lib_liked), true, s -> ExplorePage.tracksOf(ExplorePage.page("/me/tracks?limit=50", null), 30)));
            if (homeRowOn(m, "savedalbums"))
                l.add(new HomeShelf(m.getString(R.string.exp_saved_albums), false, s -> items(ExplorePage.page("/me/albums?limit=50", null))));
            l.add("artists");
            if (homeRowOn(m, "artistrecords")) { l.add(artistShelf(0)); l.add(artistShelf(1)); }
            if (homeRowOn(m, "newalbums"))
                l.add(new HomeShelf(m.getString(R.string.exp_new_albums), false, s -> ExplorePage.distinctByName(items(ExplorePage.search("album", "tag:new", 0)))));
            l.add("charts");
            return l;
        }

        /** The records of the {@code k}-th most played artist ("Vaundy" in Spotify's "for fans of" rows). */
        private HomeShelf artistShelf(int k) {
            MainActivity m = main;
            return new HomeShelf(m.getString(R.string.home_artist_records, "…"), false, s -> {
                JSONArray ar = ExplorePage.page("/me/top/artists?limit=20&time_range=medium_term", null);
                JSONObject a = ar.optJSONObject(k);
                if (a == null || a.optString("id").isEmpty()) return new ArrayList<>();
                s.loadedTitle = m.getString(R.string.home_artist_records, a.optString("name"));
                return ExplorePage.distinctByName(items(ExplorePage.page("/artists/" + a.optString("id") + "/albums?include_groups=album,single&limit=20", null)));
            });
        }

        @Override void build() {
            MainActivity m = main;
            if (m.isLocalSource()) { localHome(this); return; }
            if (m.isAppleSource()) { ApplePages.home(this); return; }
            if (!Spotify.loggedIn()) { connectPrompt(this, content); return; }
            ++req;
            shelves.clear();
            // (user 2026-12-01 "인사말 삭제": no greeting; then "리캡 제목열 에 pill로 만들어서 넣어": the recap, when on,
            // is a pill in the title's row, after the title)
            recapPill = null;
            // (user 2026-12-02 "랩드 카드 리캡자리에 넣고 디자인 좀 꽉 채워서": in Wrapped's season its card takes the recap's place)
            // (user 2026-12-03 "랩드 맨 위에 홈이랑 계정사이에 올리라니깐": in the season Wrapped is the title row's pill)
            if (Wrapped.inSeason()) {
                if (bigTitle == null || !titleInHeaderRow) slot().addView(Wrapped.card(m), Widgets.MW);
                else addTitlePill(Wrapped.pill(m));
            }
            else if (Settings.pref(m, "home_recap", true)) addRecapPill();
            // the user's five sections stand in their places here; an order set in Settings → Home order fills those five
            // places in that order
            boolean custom = MainActivity.prefs(m).getString("home_order", null) != null;
            String[] order = homeOrder(m);
            int oi = 0, n = 0;
            for (Object spec : homeSpecs()) {
                if (spec instanceof HomeShelf) {
                    HomeShelf s = (HomeShelf) spec;
                    s.number = ++n;
                    s.slot = slot();
                    s.head = numbered(m, s.number, s.title);
                    s.slot.addView(s.head);
                    s.rail = Widgets.rail(s.slot, 8);
                    shelves.add(s);
                    List<Widgets.Item> was = shown.get("shelf:" + s.title);
                    if (was != null) {
                        s.started = true;
                        s.loadedTitle = shownTitles.get(s.title);
                        fillShelf(s, was, false);
                        continue;
                    }
                    int sz = Ui.dp(Widgets.squareDp());
                    for (int i = 0; i < 6; i++) Widgets.addToRail(s.rail, Widgets.coverCard(m, null, sz, null), sz, false);
                    continue;
                }
                String key = custom ? order[oi] : (String) spec;
                oi++;
                // (a row hidden in Settings > Content keeps its place in the order, empty)
                if (!homeRowOn(m, key)) continue;
                LinearLayout slot = slot();
                switch (key) {
                    case "recent": n = recentSection(slot, n); break;
                    case "foryou": n = forYouSection(slot, n); break;
                    case "artists": loadRail(slot, ++n, R.string.home_artists, "/me/top/artists?limit=15&time_range=medium_term", "items"); break;
                    case "playlists": loadRail(slot, ++n, R.string.home_playlists, "/me/playlists?limit=50", "items"); break;
                    case "charts": n = chartsSection(slot, n); break;
                }
            }
            // rows near the screen load once laid out, and again whenever rows above them hide or fill
            if (!nearListener) { nearListener = true; content.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> loadNearShelves()); }
            content.post(this::loadNearShelves);
        }

        /** The recap pill, in the big title's row just after the title (it overlaps that row; see Page#addBigTitle). */
        private void addRecapPill() {
            MainActivity m = main;
            if (bigTitle == null || !titleInHeaderRow) { slot().addView(recapBanner(m, false), Widgets.MW); return; }
            LinearLayout pill = new LinearLayout(m);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setPadding(Ui.dp(12), 0, Ui.dp(14), 0);
            pill.setBackground(Ui.round(Ui.alpha(Ui.ACCENT, Ui.dark ? 0.22f : 0.12f), 100));
            pill.addView(new Icons.IconView(m, Icons.RECAP, 15, Ui.ACCENT), new LinearLayout.LayoutParams(Ui.dp(17), Ui.dp(17)));
            TextView t = Ui.text(m, m.getString(R.string.recap_spotify), 13, Ui.semibold, Ui.ACCENT);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.leftMargin = Ui.dp(5);
            pill.addView(t, tl);
            pill.setOnClickListener(v -> m.push(new RecapPage(m, 0)));
            Ui.press(pill, Ui.PRESS_BUTTON);
            pill.setContentDescription(m.getString(R.string.recap_spotify));
            addTitlePill(pill);
        }

        /** {@code pill} in the title's row, centred on it, 12dp after the title's text; it fades with the title. */
        private void addTitlePill(View pill) {
            int h = Ui.dp(32);
            LinearLayout.LayoutParams tlp = (LinearLayout.LayoutParams) bigTitle.getLayoutParams();
            int titleH = bigTitle.getLineHeight();
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, h);
            // (up into the title's row, centred on it, 12dp after the title's text)
            lp.leftMargin = tlp.leftMargin + Math.round(bigTitle.getPaint().measureText(title)) + Ui.dp(12);
            lp.topMargin = -(tlp.bottomMargin + titleH) + (titleH - h) / 2;
            lp.bottomMargin = tlp.bottomMargin + (titleH - h) / 2;
            // (straight into the page, after the title: a row inside a slot would cut it off above the slot's top)
            content.addView(pill, lp);
            recapPill = pill;
            // (the title fades as it scrolls under the header: the pill with it)
            if (!pillListener) {
                pillListener = true;
                scroll.getViewTreeObserver().addOnScrollChangedListener(() -> {
                    if (recapPill != null && bigTitle != null) recapPill.setAlpha(bigTitle.getAlpha());
                });
            }
        }

        private View recapPill;
        private boolean pillListener;

        @Override void onScrolled(int y) { loadNearShelves(); }

        /** Starts the rows within two screens below the visible area (the API is paced; far rows wait). */
        private void loadNearShelves() {
            if (shelves.isEmpty() || content.getHeight() == 0) return;
            int viewH = scroll.getHeight() > 0 ? scroll.getHeight() : Ui.screenH;
            int limit = scroll.getScrollY() + viewH * 2;
            for (HomeShelf s : shelves) {
                if (s.started || s.slot.getParent() != content) continue;
                if (s.slot.getTop() > limit) break;
                startShelf(s);
            }
        }

        private void startShelf(HomeShelf s) {
            s.started = true;
            final int my = req;
            Spotify.IO.execute(() -> {
                List<Widgets.Item> got;
                Spotify.QUICK.set(true);
                try { got = s.src.load(s); } catch (Exception e) { got = null; } finally { Spotify.QUICK.set(false); }
                final List<Widgets.Item> l = got == null ? new ArrayList<>() : got;
                Spotify.MAIN.post(() -> {
                    if (my != req) return;
                    if (!l.isEmpty()) shown.put("shelf:" + s.title, l);
                    if (s.loadedTitle != null) shownTitles.put(s.title, s.loadedTitle);
                    fillShelf(s, l, true);
                });
            });
        }

        private final java.util.Map<String, String> shownTitles = new java.util.HashMap<>();

        private void fillShelf(HomeShelf s, List<Widgets.Item> l, boolean animate) {
            MainActivity m = main;
            s.rail.removeAllViews();
            if (l.isEmpty()) { ShelfMotion.clear(s.rail); s.slot.setVisibility(GONE); return; }
            if (s.loadedTitle != null) s.head.setText(numberedTitle(s.number, s.loadedTitle));
            int sz = Ui.dp(Widgets.squareDp());
            // (user 2026-12-02: titles under the artwork off -> the album / playlist shelves move with the scroll)
            if (!s.tracks && ShelfMotion.fill(m, s.rail, l, sz)) return;
            Widgets.addCardsGradually(s.rail, l.size(), idx -> {
                Widgets.Item it = l.get(idx);
                View card = Widgets.coverCard(m, it, sz, s.tracks ? v -> m.playList(l, idx, null) : v -> m.openItem(it));
                if (s.tracks) card.setOnLongClickListener(v -> { m.trackMenu(it, v); return true; });
                return card;
            }, sz, animate);
        }

        /**
         * Recently played (user 2026-12-01: "최근재생을 격자형으로 ... 플레이리스트, 앨범 싱글 가리지 않고"): what was
         * played from, in a grid of small tiles (two across a phone page, four on a wide one), playlists, albums, singles,
         * artists and the liked songs alike. The tiles' look is plain on purpose: the user will design it. (The songs
         * played lately are a row of their own further down.)
         */
        private int recentSection(LinearLayout s1, int n) {
            MainActivity m = main;
            final int nGrid = ++n;
            final int my = req;
            s1.addView(numbered(m, nGrid, m.getString(R.string.home_recent)));
            LinearLayout grid = new LinearLayout(m);
            grid.setOrientation(LinearLayout.VERTICAL);
            grid.setPadding(Ui.dp(Widgets.PAGE_MARGIN_DP), 0, Ui.dp(Widgets.PAGE_MARGIN_DP), 0);
            s1.addView(grid, Widgets.MW);
            recentGrid = grid;
            List<Widgets.Item> was = shown.get("recent");
            if (was != null) {
                // (drawn again at once from what it showed; the places played since come with the next player change)
                fillRecentGrid(grid, was);
                return n;
            }
            View sp = Widgets.spinner(m, 120);
            grid.addView(sp);
            Spotify.getQuick("/me/player/recently-played?limit=50", new Spotify.Cb() {
                @Override public void ok(JSONObject o) {
                    JSONArray a0 = o.optJSONArray("items");
                    final JSONArray a = a0 == null ? new JSONArray() : a0;
                    RecentSeen.load(m);
                    if (a.length() == 0 && RecentSeen.list.isEmpty()) { s1.setVisibility(GONE); return; }
                    recentGrid = grid;
                    recentPlays = a;
                    Spotify.IO.execute(() -> {
                        List<Widgets.Item> tiles = recentContexts(a, 8);
                        Spotify.MAIN.post(() -> {
                            if (my != req) return;
                            grid.removeView(sp);
                            if (tiles.isEmpty()) { grid.setVisibility(GONE); return; }
                            shown.put("recent", tiles);
                            fillRecentGrid(grid, tiles);
                        });
                    });
                }
                @Override public void err(int code, String msg) { s1.setVisibility(GONE); }
            });
            return n;
        }

        private LinearLayout recentGrid;
        private JSONArray recentPlays;
        private final Runnable recentRefresh = this::reloadRecentGrid;

        /** A new place started playing: the grid is drawn again shortly (once, for a burst of player changes). */
        private void refreshRecentGrid() {
            if (recentGrid == null) return;
            recentGrid.removeCallbacks(recentRefresh);
            recentGrid.postDelayed(recentRefresh, 600);
        }

        private void reloadRecentGrid() {
            final LinearLayout grid = recentGrid;
            final JSONArray a = recentPlays != null ? recentPlays : new JSONArray();
            if (grid == null || !grid.isAttachedToWindow()) return;
            final int my = req;
            Spotify.IO.execute(() -> {
                List<Widgets.Item> tiles = recentContexts(a, 8);
                Spotify.MAIN.post(() -> {
                    if (my != req || grid != recentGrid || tiles.isEmpty()) return;
                    grid.removeAllViews();
                    grid.setVisibility(VISIBLE);
                    ((View) grid.getParent()).setVisibility(VISIBLE);
                    shown.put("recent", tiles);
                    fillRecentGrid(grid, tiles);
                });
            });
        }

        /**
         * Places the app has seen start playing, newest first ({uri, name, picture}), kept across launches: they lead
         * the recent grid before Spotify's history has them.
         */
        static final class RecentSeen {
            static final int MAX = 8;
            static final List<String[]> list = new ArrayList<>();
            private static boolean loaded;

            static synchronized List<String[]> snapshot() { return new ArrayList<>(list); }

            static synchronized void load(Context c) {
                if (loaded) return;
                loaded = true;
                try {
                    JSONArray a = new JSONArray(MainActivity.prefs(c).getString("home_seen", "[]"));
                    for (int i = 0; i < a.length() && list.size() < MAX; i++) {
                        JSONArray e = a.optJSONArray(i);
                        if (e != null && e.length() == 3) list.add(new String[]{e.optString(0), e.optString(1), e.optString(2)});
                    }
                } catch (Exception ignored) { }
            }

            /** Notes the place now playing; true if it is new at the front. */
            static synchronized boolean note(Context c) {
                Player.Track t = Player.track;
                if (t == null) return false;
                String uri = Player.playingSourceUri;
                if (uri == null || uri.isEmpty()) uri = Player.contextUri;
                boolean local = Player.local();
                // (user 2026-12-01, approved plan "소스를 섞은 홈": the device's music and the shared playlists go in the
                // recent grid too: a shared playlist by its id, a device song by its album when it has no list of its own)
                if (local && (uri == null || !(uri.startsWith("upl:") || uri.startsWith("lalbum") || uri.startsWith("lartist:"))))
                    uri = t.albumUri != null && t.albumUri.startsWith("lalbum") ? t.albumUri : null;
                if (uri == null) return false;
                boolean ok = uri.startsWith("upl:") || (local
                        ? uri.startsWith("lalbum") || uri.startsWith("lartist:")
                        : uri.equals("liked") || uri.endsWith(":collection") || uri.startsWith("spotify:playlist:")
                                || uri.startsWith("spotify:album:") || uri.startsWith("spotify:artist:"));
                if (!ok) return false;
                load(c);
                if (!list.isEmpty() && list.get(0)[0].equals(uri)) return false;
                for (int i = list.size() - 1; i >= 0; i--) if (list.get(i)[0].equals(uri)) list.remove(i);
                String title = Player.playingSourceTitle;
                if ((title == null || title.isEmpty()) && uri.startsWith("spotify:album:")) title = t.album;
                list.add(0, new String[]{uri, title == null ? "" : title, t.art == null ? "" : t.art});
                while (list.size() > MAX) list.remove(list.size() - 1);
                JSONArray a = new JSONArray();
                for (String[] e : list) a.put(new JSONArray().put(e[0]).put(e[1]).put(e[2]));
                MainActivity.prefs(c).edit().putString("home_seen", a.toString()).apply();
                return true;
            }
        }

        /**
         * The places the recent songs were played from, newest first, each once: the playlist, album or artist of the
         * play (looked up for its name and picture), the liked songs, or the song's album when the play has no place
         * (or the place can't be read, as Spotify's own playlists for apps in development mode). Runs on {@link Spotify#IO}.
         */
        /**
         * Places the API refused to read (403/404: Spotify's own playlists for apps in development mode), asked once per
         * run, not again on every redraw of the grid (2026-12-01 rate limit: each new place redrew it and asked again).
         * While Spotify asks the app to wait, {@link Spotify#callCached} answers from what it fetched before.
         */
        static final java.util.Set<String> UNREADABLE = java.util.concurrent.ConcurrentHashMap.newKeySet();

        private static JSONObject lookUp(String path) {
            if (UNREADABLE.contains(path)) return null;
            try { return Spotify.callCached(path); }
            catch (Spotify.ApiError ae) { if (ae.code == 403 || ae.code == 404) UNREADABLE.add(path); }
            catch (Exception ignored) { }
            return null;
        }

        private List<Widgets.Item> recentContexts(JSONArray a, int max) {
            MainActivity m = main;
            List<Widgets.Item> out = new ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            // (first what the app saw start playing, newest first)
            for (String[] e : RecentSeen.snapshot()) {
                if (out.size() >= max) break;
                String uri = e[0];
                boolean liked = "liked".equals(uri) || uri.endsWith(":collection");
                if (!seen.add(liked ? "liked" : uri)) continue;
                Widgets.Item x = null;
                if (liked) {
                    x = new Widgets.Item();
                    x.type = "liked";
                    x.id = "liked";
                    x.title = m.getString(R.string.lib_liked);
                    x.subtitle = "";
                    x.action = () -> m.openLibrarySection("liked");
                } else if (uri.startsWith("upl:")) {
                    // (a shared playlist: Spotify and device songs together)
                    final String id = uri.substring(4);
                    UnifiedPlaylist.Playlist pl = UnifiedPlaylist.get(m, id);
                    if (pl == null) continue;
                    x = new Widgets.Item();
                    x.type = "upl";
                    x.id = id;
                    x.uri = uri;
                    x.title = pl.name;
                    x.subtitle = m.getString(R.string.upl_title);
                    x.image = pl.coverArt();
                    x.action = () -> m.push(new UnifiedPlaylistDetailPage(m, id));
                } else if (uri.startsWith("lalbum") || uri.startsWith("lartist:")) {
                    // (the device's music: its album or artist, as long as it is still on the device)
                    List<Player.Track> l;
                    try { l = LocalMusic.tracksFor(uri); } catch (RuntimeException ce) { continue; }   // (library reloading)
                    if (l.isEmpty()) continue;
                    x = LocalMusic.group(uri, l, uri.startsWith("lalbum"));
                } else {
                    String[] parts = uri.split(":");
                    String type = parts.length >= 3 ? parts[1] : "", id = parts.length >= 3 ? parts[2] : "";
                    JSONObject o = lookUp("playlist".equals(type)
                            ? "/playlists/" + id + "?fields=id,uri,type,name,images,owner(display_name),description"
                            : "/" + type + "s/" + id);
                    if (o != null) x = Widgets.Item.of(o);
                    if (x == null || x.title == null || x.title.isEmpty()) {
                        // (a place the API won't read, as Spotify's own playlists for apps in development mode: the name
                        // and picture seen while it played)
                        x = new Widgets.Item();
                        x.type = type;
                        x.id = id;
                        x.uri = uri;
                        x.title = e[1];
                        x.subtitle = "";
                        x.image = e[2];
                        final String u = uri, t = e[1];
                        x.action = () -> m.openUri(u, t);
                    }
                }
                if (x.title != null && !x.title.isEmpty()) out.add(x);
            }
            for (int i = 0; i < a.length() && out.size() < max; i++) {
                JSONObject it = a.optJSONObject(i);
                JSONObject tr = it == null ? null : it.optJSONObject("track");
                if (tr == null) continue;
                JSONObject ctx = it.optJSONObject("context");
                String type = ctx == null ? "" : ctx.optString("type");
                String uri = ctx == null ? "" : ctx.optString("uri");
                Widgets.Item x = null;
                if ("collection".equals(type) || uri.endsWith(":collection")) {
                    if (!seen.add("liked")) continue;
                    x = new Widgets.Item();
                    x.type = "liked";
                    x.id = "liked";
                    x.title = m.getString(R.string.lib_liked);
                    x.subtitle = "";
                    x.action = () -> m.openLibrarySection("liked");
                } else if (("playlist".equals(type) || "artist".equals(type)) && uri.split(":").length >= 3) {
                    if (seen.contains(uri)) continue;
                    String id = uri.substring(uri.lastIndexOf(':') + 1);
                    JSONObject o = lookUp("playlist".equals(type)
                            ? "/playlists/" + id + "?fields=id,uri,type,name,images,owner(display_name),description"
                            : "/artists/" + id);
                    if (o != null) x = Widgets.Item.of(o);
                    if (x != null) seen.add(uri);
                }
                if (x == null) {
                    // (an album, a single, or a place that couldn't be read: the song's album)
                    JSONObject al = tr.optJSONObject("album");
                    if (al == null) continue;
                    String key = "spotify:album:" + al.optString("id");
                    if (!seen.add(key) || (!uri.isEmpty() && !uri.equals(key) && seen.contains(uri))) continue;
                    x = Widgets.Item.of(al);
                }
                if (x != null && x.title != null && !x.title.isEmpty()) out.add(x);
            }
            return out;
        }

        /**
         * The recent places in rows of equal tiles: picture, then the name. (user 2026-12-01: "사이즈를 지금의 세로반으로
         * 하고 배치를 스포티파이처럼 커버 2×4 메인 4×2": a tile half as tall as a home cover, two across and four down on
         * the cover screen, four across and two down on the main screen)
         */
        private void fillRecentGrid(LinearLayout grid, List<Widgets.Item> tiles) {
            MainActivity m = main;
            int cols = Widgets.contentW(m) / Ui.density >= 600 ? 4 : 2;
            int gap = Ui.dp(8), h = recentTileH();
            LinearLayout row = null;
            for (int i = 0; i < tiles.size(); i++) {
                if (i % cols == 0) {
                    row = new LinearLayout(m);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    if (i > 0) rl.topMargin = gap;
                    grid.addView(row, rl);
                }
                Widgets.Item it = tiles.get(i);
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, h, 1f);
                if (i % cols != 0) tl.leftMargin = gap;
                View tile = recentTile(m, it, h, v -> m.openItem(it));
                // (found again after a rebuild for a new width, so it glides to its new cell: Page.tiles)
                Page.TILES.put(tile, "recent:" + (it.uri != null && !it.uri.isEmpty() ? it.uri : it.type + ":" + it.id));
                row.addView(tile, tl);
            }
            // (a short last row keeps its tiles the width of the others)
            int rest = tiles.size() % cols;
            if (rest != 0 && row != null) for (int k = rest; k < cols; k++) {
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, h, 1f);
                tl.leftMargin = gap;
                row.addView(new View(m), tl);
            }
        }

        /**
         * Height of a recent tile: 0.4 of a home cover (half of one, then "두께 약 0.8배로 하고 텍스트 영역 조금 더 확보",
         * user 2026-12-01: the square picture narrows with it, leaving the name more room).
         */
        static int recentTileH() { return Math.round(Ui.dp(Widgets.squareDp()) * 0.4f); }

        private static View recentTile(Context c, Widgets.Item it, int h, View.OnClickListener click) {
            LinearLayout t = new LinearLayout(c);
            t.setOrientation(LinearLayout.HORIZONTAL);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setBackground(Ui.round(Ui.chip(), 10));
            t.setClipToOutline(true);
            Img.ArtView art = new Img.ArtView(c, 0f);
            art.circle = "artist".equals(it.type);
            if ("liked".equals(it.type)) art.placeholderIcon = Icons.HEART;
            else if (art.circle) art.placeholderIcon = Icons.ARTIST;
            art.setUrl(it.image);
            t.addView(art, new LinearLayout.LayoutParams(h, h));
            TextView name = Ui.text(c, it.title, 13f, Ui.semibold, Ui.text());
            name.setSingleLine(false);
            name.setMaxLines(2);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            nl.leftMargin = Ui.dp(8);
            nl.rightMargin = Ui.dp(6);
            t.addView(name, nl);
            t.setOnClickListener(click);
            Ui.press(t, Ui.PRESS_BUTTON);
            t.setContentDescription(it.title);
            return t;
        }

        /**
         * The songs heard lately and most, in pages of columns (user 2026-12-01: "추천곡 이거 많이 들은 노래랑 같은거면
         * 합치기" (the made-for-you pages were the last four weeks' most played), then on the card "한 줄로 합치기": the
         * recently heard songs, the most played (four weeks, six months) and the jump-back-in ones (over the years) in one
         * row, each song once, in that order).
         */
        private int forYouSection(LinearLayout s3, int n) {
            MainActivity m = main;
            final int my = req;
            s3.addView(numbered(m, ++n, m.getString(R.string.home_heard)));
            List<Widgets.Item> was = shown.get("heard");
            if (was != null) {
                Widgets.trackColumns(s3, was, i -> m.playList(was, i, null));
                return n;
            }
            Spotify.IO.execute(() -> {
                List<Widgets.Item> l = new ArrayList<>();
                java.util.Set<String> ids = new java.util.HashSet<>();
                // (the four weeks' query is the one RecapPage asks: one cached answer for both)
                String[] paths = {"/me/player/recently-played?limit=50", "/me/top/tracks?limit=20&time_range=short_term",
                        "/me/top/tracks?limit=20&time_range=medium_term", "/me/top/tracks?limit=50&time_range=long_term"};
                Spotify.QUICK.set(true);
                for (String path : paths) {
                    try {
                        for (Widgets.Item it : ExplorePage.tracksOf(ExplorePage.page(path, null), 50))
                            if (l.size() < HEARD_MAX && ids.add(it.id)) l.add(it);
                    } catch (Exception ignored) { }
                }
                Spotify.QUICK.set(false);
                Spotify.MAIN.post(() -> {
                    if (my != req) return;
                    if (l.isEmpty()) { s3.setVisibility(GONE); return; }
                    shown.put("heard", l);
                    Widgets.trackColumns(s3, l, i -> m.playList(l, i, null));
                });
            });
            return n;
        }

        /** The most songs in the heard row (15 columns of three). */
        static final int HEARD_MAX = 45;

        private int chartsSection(LinearLayout s5, int n) {
            MainActivity m = main;
            s5.addView(numbered(m, ++n, m.getString(R.string.home_charts)));
            LinearLayout charts = Widgets.rail(s5, 8);
            String[][] ranges = {{"short_term", m.getString(R.string.chart_short)}, {"medium_term", m.getString(R.string.chart_medium)}, {"long_term", m.getString(R.string.chart_long)}};
            int[][] cols = {{0xFF32D74B, 0xFF8BE36A}, {0xFF5E3BEE, 0xFF2E2A8F}, {0xFFFF375F, 0xFFFF8A65}};
            for (int i = 0; i < ranges.length; i++) {
                final String range = ranges[i][0], label = ranges[i][1];
                Widgets.addToRail(charts, Widgets.gradientTile(m, label, null, cols[i][0], cols[i][1], Widgets.squareDp(),
                        v -> m.push(new ListPage(m, label, "top:" + range))), Ui.dp(Widgets.squareDp()));
            }
            return n;
        }

        /** A rail of small song covers (title on the cover); a tap plays the rail from that song. */
        private void smallTrackRail(LinearLayout slot, List<Widgets.Item> songs) {
            MainActivity m = main;
            LinearLayout row = Widgets.rail(slot, 8);
            int sz = Ui.dp(Widgets.smallSquareDp());
            for (int i = 0; i < songs.size(); i++) {
                final int idx = i;
                Widgets.addToRail(row, Widgets.coverCard(m, songs.get(i), sz, v -> m.playList(songs, idx, null)), sz);
            }
        }

        private void loadRail(LinearLayout slot, int n, int titleRes, String path, String key) {
            MainActivity m = main;
            slot.addView(numbered(m, n, m.getString(titleRes)));
            List<Widgets.Item> was = shown.get(path);
            if (was != null) { fillRail(slot, was, false); return; }
            Spotify.getQuick(path, new Spotify.Cb() {
                @Override public void ok(JSONObject o) {
                    List<Widgets.Item> l = items(o.optJSONArray(key));
                    if (l.isEmpty()) { slot.setVisibility(GONE); return; }
                    shown.put(path, l);
                    fillRail(slot, l, true);
                }
                @Override public void err(int c, String e) { slot.setVisibility(GONE); }
            });
        }

        private void fillRail(LinearLayout slot, List<Widgets.Item> l, boolean animate) {
            MainActivity m = main;
            LinearLayout row = Widgets.rail(slot, 8);
            int sz = Ui.dp(Widgets.squareDp());
            // (jank thread 2026-12-01, frame report: 50 cards built at once held the main thread 44-61 ms while the
            // home page filled; the ones on screen come at once, the rest a few per frame after them)
            Widgets.addCardsGradually(row, l.size(), i -> {
                Widgets.Item x = l.get(i);
                return Widgets.coverCard(m, x, sz, v -> m.openItem(x));
            }, sz, animate);
        }
    }

    // ------------------------------------------------------------------ Explore
    static final class ExplorePage extends Page {
        static final String[] QUERIES = {"top hits", "k-pop", "pop", "hip hop", "r&b", "j-pop", "rock", "indie", "jazz", "classical", "ballad", "electronic"};
        private LinearLayout body;
        private int req;
        private int seedSalt = 0;

        /** Siren D: the playing album's colours washed in at the top of the page (AlbumTint). */
        private final AlbumTint tint = new AlbumTint();
        private final Runnable tintListener = () -> tint.onPlayer(main);

        ExplorePage(MainActivity m) {
            super(m, m.getString(R.string.tab_explore), true);
            scroll.setBackground(tint);   // fixed behind the whole page (user 2026-12-02 "그라데이션 전체 화면으로 적용")
        }

        /** Follows the song only while the page is on screen (no cover loads for a hidden tab); catches up when shown. */
        @Override public void onVisibilityAggregated(boolean isVisible) {
            super.onVisibilityAggregated(isVisible);
            Player.listeners.remove(tintListener);
            if (isVisible && isAttachedToWindow()) {
                Player.listeners.add(tintListener);
                tint.onPlayer(main);
            }
        }

        @Override protected void onDetachedFromWindow() {
            Player.listeners.remove(tintListener);
            super.onDetachedFromWindow();
        }

        @Override void build() {
            MainActivity m = main;
            if (m.isLocalSource()) { buildLocal(); return; }
            if (m.isAppleSource()) { ApplePages.home(this); return; }
            if (!Spotify.loggedIn()) { connectPrompt(this, content); return; }

            LinearLayout topBar = new LinearLayout(m);
            topBar.setOrientation(LinearLayout.HORIZONTAL);
            topBar.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            topBar.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(16), Ui.dp(2));
            topBar.addView(makeRefreshChip(m, () -> { seedSalt++; buildShelves(); }),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(30)));
            content.addView(topBar, Widgets.MW);

            body = new LinearLayout(m);
            body.setOrientation(LinearLayout.VERTICAL);
            content.addView(body, Widgets.MW);
            // rows near the screen load once laid out, and again whenever rows above them hide or fill
            body.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> loadNearShelves());
            buildShelves();
        }

        private static View makeRefreshChip(Context c, Runnable onClick) {
            LinearLayout b = new LinearLayout(c);
            b.setOrientation(LinearLayout.HORIZONTAL);
            b.setGravity(Gravity.CENTER);
            b.setPadding(Ui.dp(12), 0, Ui.dp(12), 0);
            b.setBackground(Ui.round(Ui.chip(), 100));
            b.addView(new Icons.IconView(c, Icons.REPEAT, 14, Ui.ACCENT), new LinearLayout.LayoutParams(Ui.dp(16), Ui.dp(16)));
            TextView t = Ui.text(c, c.getString(R.string.exp_refresh), 12, Ui.semibold, Ui.ACCENT);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.leftMargin = Ui.dp(5);
            b.addView(t, tl);
            b.setOnClickListener(v -> onClick.run());
            Ui.press(b, Ui.PRESS_BUTTON);
            return b;
        }

        private void addTrackCard(LinearLayout parent, List<Widgets.Item> tracks, int limit) {
            MainActivity m = main;
            LinearLayout card = new LinearLayout(m);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.round(Ui.card(), 26));
            card.setClipToOutline(true);
            for (int i = 0; i < limit; i++) {
                final int idx = i;
                Widgets.Item it = tracks.get(i);
                card.addView(Widgets.trackRow(m, it, 0, v -> m.playList(tracks, idx, null),
                        v -> m.trackMenu(it, v)), Widgets.MW);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = lp.rightMargin = Ui.dp(16);
            parent.addView(card, lp);
        }


        /** Search filters per chip: fresh tracks in the genre (albums are always readable, unlike others' playlists). */
        static final String[] GENRE_QUERY = {"year:2025-2026", "genre:\"k-pop\" year:2024-2026", "genre:pop year:2024-2026",
                "genre:\"hip hop\" year:2024-2026", "genre:r&b year:2024-2026", "genre:\"j-pop\" year:2024-2026", "genre:rock year:2024-2026",
                "genre:indie year:2024-2026", "genre:jazz", "genre:classical", "genre:\"k-ballad\"", "genre:edm year:2024-2026"};

        // ---- shelves: rows of small covers, many kinds on one page (user picks 2026-12-01: rows, 96dp covers) ----

        /** Cover size of a shelf card. */
        // (user 2026-12-01, "탐색 너무 작다": about two and a half tiles across a phone page, was nearly four)
        static final int SHELF_DP = 136;

        /**
         * Cover size of a shelf card on a page {@code pageW} wide (user 2026-12-01, "탐색 앨범 크기 키우기(현재 5개 fit)
         * 4개로 확대"): on a wide page four covers fill the row between its margins; on a phone page {@link #SHELF_DP}.
         */
        static int shelfPx(int pageW) {
            int gap = Ui.dp(SHELF_GAP_DP + 4);   // (Widgets.rail: the gap after each card)
            int four = (pageW - Ui.dp(Widgets.PAGE_MARGIN_DP * 2) - 3 * gap) / 4;
            return Math.max(Ui.dp(SHELF_DP), four);
        }

        /**
         * The page width the covers are sized for: the window's, as on home (Widgets.squareDp), so the player's side
         * panel opening leaves them their size and the row shows fewer of them (user 2026-12-02 "탐색은 앨범 크기가
         * 작아지네": they shrank to keep four across the narrower page).
         */
        static int shelfPageW() { return Ui.screenW; }

        static final int SHELF_GAP_DP = 6;
        /** The shelf card size the page was last built with ({@link #shelfPx}). */
        private int shelfPx;
        /** Search: era shelves (decade start years). */
        static final int[] ERAS = {1980, 1990, 2000, 2010};

        /** Fills one shelf; runs on {@link Spotify#IO}. An empty list (or an exception) hides the shelf. */
        interface ShelfSource { List<Widgets.Item> load(Shelf s, int salt, java.util.Random rng) throws Exception; }

        static final class Shelf {
            final String title;
            final boolean tracks;
            final ShelfSource src;
            /** A title known only once loaded (e.g. the artist of "because you listen to"). */
            volatile String loadedTitle;
            TextView head;
            View scroller;
            LinearLayout rail;
            boolean started, done;
            Shelf(String title, boolean tracks, ShelfSource src) { this.title = title; this.tracks = tracks; this.src = src; }
        }

        final List<Shelf> shelves = new ArrayList<>();
        /**
         * What each shelf showed (by its place), for {@link #shownSalt}: a rebuild for a new width (the side panel, the
         * sidebar) draws the same rows at once instead of loading them again with new random picks (user 2026-12-01,
         * "탐색탭 리프레쉬"). Refresh starts over.
         */
        private final java.util.Map<Integer, List<Widgets.Item>> shown = new java.util.HashMap<>();
        private final java.util.Map<Integer, String> shownTitles = new java.util.HashMap<>();
        private int shownSalt = -1;

        /** Every shelf this page can show, in order (the maximum set; trimmed with the user from here). */
        private List<Shelf> shelfSpecs() {
            MainActivity m = main;
            List<Shelf> l = new ArrayList<>();
            final String recent = "/me/player/recently-played?limit=50";   // same URL as Home: a cache hit
            final String topArtists = "/me/top/artists?limit=50&time_range=medium_term";
            final String following = "/me/following?type=artist&limit=50";
            l.add(new Shelf(m.getString(R.string.exp_recent_tracks), true, (s, salt, rng) -> tracksOf(page(recent, null), 30)));
            l.add(new Shelf(m.getString(R.string.exp_recent_albums), false, (s, salt, rng) -> albumsOf(page(recent, null), 30)));
            l.add(new Shelf(m.getString(R.string.exp_top_4w), true, (s, salt, rng) -> tracksOf(page("/me/top/tracks?limit=20&time_range=short_term", null), 50)));
            l.add(new Shelf(m.getString(R.string.exp_top_6m), true, (s, salt, rng) -> tracksOf(page("/me/top/tracks?limit=50&time_range=medium_term", null), 50)));
            l.add(new Shelf(m.getString(R.string.exp_top_all), true, (s, salt, rng) -> tracksOf(page("/me/top/tracks?limit=50&time_range=long_term", null), 50)));
            l.add(new Shelf(m.getString(R.string.exp_top_artists), false, (s, salt, rng) -> items(page(topArtists, null))));
            l.add(new Shelf(m.getString(R.string.exp_because, "…"), false, (s, salt, rng) -> {
                JSONArray ar = page(topArtists, null);
                if (ar.length() == 0) ar = page(following, "artists");
                if (ar.length() == 0) return new ArrayList<>();
                JSONObject fav = ar.optJSONObject(salt == 0 ? 0 : rng.nextInt(Math.min(ar.length(), 10)));
                if (fav == null || fav.optString("id").isEmpty()) return new ArrayList<>();
                s.loadedTitle = m.getString(R.string.exp_because, fav.optString("name"));
                return distinctByName(items(page("/artists/" + fav.optString("id") + "/albums?include_groups=album,single&limit=10", null)));
            }));
            l.add(new Shelf(m.getString(R.string.exp_your_genre, "…"), false, (s, salt, rng) -> {
                List<String> genres = new ArrayList<>();
                JSONArray ar = page(topArtists, null);
                for (int i = 0; i < ar.length(); i++) {
                    JSONArray gs = ar.optJSONObject(i) == null ? null : ar.optJSONObject(i).optJSONArray("genres");
                    for (int j = 0; gs != null && j < gs.length(); j++) {
                        String g = gs.optString(j, "").trim();
                        if (!g.isEmpty() && !genres.contains(g)) genres.add(g);
                    }
                }
                if (genres.isEmpty()) return new ArrayList<>();
                String g = genres.get(salt == 0 ? 0 : rng.nextInt(genres.size()));
                s.loadedTitle = m.getString(R.string.exp_your_genre, g);
                return albumsOf(search("track", "genre:\"" + g + "\"", salt), 20);
            }));
            l.add(new Shelf(m.getString(R.string.exp_followed_new), false, (s, salt, rng) -> {
                List<JSONObject> ar = new ArrayList<>();
                JSONArray f = page(following, "artists");
                for (int i = 0; i < f.length(); i++) if (f.optJSONObject(i) != null) ar.add(f.optJSONObject(i));
                java.util.Collections.shuffle(ar, rng);
                List<JSONObject> rel = new ArrayList<>();
                for (int i = 0; i < Math.min(5, ar.size()); i++) {
                    JSONArray a = page("/artists/" + ar.get(i).optString("id") + "/albums?include_groups=album,single&limit=5", null);
                    for (int j = 0; j < a.length(); j++) if (a.optJSONObject(j) != null) rel.add(a.optJSONObject(j));
                }
                rel.sort((x, y) -> y.optString("release_date").compareTo(x.optString("release_date")));
                JSONArray out = new JSONArray();
                for (JSONObject o : rel) out.put(o);
                return distinctByName(items(out));
            }));
            l.add(new Shelf(m.getString(R.string.exp_followed), false, (s, salt, rng) -> items(page(following, "artists"))));
            l.add(new Shelf(m.getString(R.string.exp_saved_albums), false, (s, salt, rng) -> items(page("/me/albums?limit=50", null))));
            l.add(new Shelf(m.getString(R.string.lib_liked), true, (s, salt, rng) -> tracksOf(page("/me/tracks?limit=50", null), 50)));
            l.add(new Shelf(m.getString(R.string.exp_new_albums), false, (s, salt, rng) -> distinctByName(items(search("album", "tag:new", salt)))));
            final int year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
            l.add(new Shelf(m.getString(R.string.exp_this_year, year), true, (s, salt, rng) -> tracksOf(search("track", "year:" + year, salt), 10)));
            String[] genreNames = m.getResources().getStringArray(R.array.genres);
            for (int i = 1; i < Math.min(genreNames.length, GENRE_QUERY.length); i++) {
                final String q = GENRE_QUERY[i];
                l.add(new Shelf(genreNames[i], false, (s, salt, rng) -> albumsOf(search("track", q, salt), 10)));
            }
            for (int era : ERAS) {
                l.add(new Shelf(m.getString(R.string.exp_era, era), true, (s, salt, rng) -> tracksOf(search("track", "year:" + era + "-" + (era + 9), salt), 10)));
            }
            return l;
        }

        /** The {@code items} of a GET (inside {@code key} when the list is wrapped, as in search and following). */
        private static JSONArray page(String path, String key) throws Exception {
            JSONObject o = Spotify.callCached(path);
            if (o == null) return new JSONArray();
            if (key != null && o.optJSONObject(key) != null) o = o.optJSONObject(key);
            JSONArray a = o.optJSONArray("items");
            return a == null ? new JSONArray() : a;
        }

        /** One search page (10, the most Spotify allows); refresh walks the offsets, falling back to the first page. */
        private static JSONArray search(String type, String q, int salt) throws Exception {
            int off = (salt % 3) * 10;
            JSONArray a = page("/search?type=" + type + "&limit=10&offset=" + off + "&q=" + Spotify.enc(q), type + "s");
            if (a.length() == 0 && off > 0) a = page("/search?type=" + type + "&limit=10&offset=0&q=" + Spotify.enc(q), type + "s");
            return a;
        }

        private static List<Widgets.Item> tracksOf(JSONArray a, int max) {
            List<Widgets.Item> out = new ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (Widgets.Item it : items(a)) {
                if (!"track".equals(it.type) || !seen.add(it.id)) continue;
                out.add(it);
                if (out.size() >= max) break;
            }
            return out;
        }

        private static List<Widgets.Item> albumsOf(JSONArray tracks, int max) {
            JSONArray al = new JSONArray();
            for (int i = 0; i < tracks.length(); i++) {
                JSONObject o = tracks.optJSONObject(i);
                if (o == null) continue;
                JSONObject t = o.has("track") || o.has("item") ? Spotify.itemTrack(o) : o;
                JSONObject a = t == null ? null : t.optJSONObject("album");
                if (a != null) al.put(a);
            }
            List<Widgets.Item> l = distinctByName(items(al));
            return l.size() > max ? new ArrayList<>(l.subList(0, max)) : l;
        }

        private static List<Widgets.Item> distinctByName(List<Widgets.Item> l) {
            List<Widgets.Item> out = new ArrayList<>();
            java.util.Set<String> ids = new java.util.HashSet<>(), names = new java.util.HashSet<>();
            for (Widgets.Item it : l) {
                String n = (it.title == null ? "" : it.title.toLowerCase(java.util.Locale.ROOT)) + "|" + (it.subtitle == null ? "" : it.subtitle);
                if (ids.add(it.id) && names.add(n)) out.add(it);
            }
            return out;
        }

        /** Lays out every shelf (title + a row of empty cards the size of real ones), then loads the ones near the screen. */
        /** (the filled rows are redrawn at once from what was shown, so the squeeze can rebuild it at its start) */
        @Override boolean rebuildsInstantly() { return !shown.isEmpty() && shownSalt == seedSalt; }

        /** (Spotify: rows of rails, which follow a new width by themselves; device music has a grid) */
        @Override boolean rebuildsForWidth() { return main.isLocalSource(); }

        /**
         * (user 2026-12-01 "스플릿 뷰 펼칠때마다 탐색탭 리프레쉬 되는건") the side panel opening or closing never builds the
         * Spotify rows again (no placeholders, no rows starting over at their first card); the covers keep their size
         * ({@link #shelfPageW}), and are resized in place only if the window itself changed.
         */
        @Override void insetChanged(boolean now) {
            if (rebuildsForWidth() || body == null || shelves.isEmpty()) { super.insetChanged(now); return; }
            removeCallbacks(resizeShelves);
            postDelayed(resizeShelves, 60);
        }

        private final Runnable resizeShelves = () -> {
            int px = shelfPx(shelfPageW());
            if (px == shelfPx) return;
            shelfPx = px;
            for (Shelf s : shelves) for (int i = 0; i < s.rail.getChildCount(); i++) sizeShelfCard(s.rail.getChildAt(i), px);
        };

        /** A {@link #shelfCard} made {@code s} wide: the card, its square cover and its two lines. */
        private static void sizeShelfCard(View card, int s) {
            ViewGroup.LayoutParams lp = card.getLayoutParams();
            if (lp != null && lp.width != s) { lp.width = s; card.setLayoutParams(lp); }
            if (!(card instanceof ViewGroup)) return;
            ViewGroup g = (ViewGroup) card;
            for (int i = 0; i < g.getChildCount(); i++) {
                View ch = g.getChildAt(i);
                ViewGroup.LayoutParams cl = ch.getLayoutParams();
                if (cl == null) continue;
                cl.width = s;
                if (i == 0) cl.height = s;
                ch.setLayoutParams(cl);
            }
        }

        private void buildShelves() {
            MainActivity m = main;
            ++req;
            body.removeAllViews();
            shelves.clear();
            if (shownSalt != seedSalt) { shown.clear(); shownTitles.clear(); shownSalt = seedSalt; }
            shelfPx = shelfPx(shelfPageW());
            int n = 0;
            for (Shelf s : shelfSpecs()) {
                n++;
                s.head = shelfHead(m, n, s.title);
                body.addView(s.head);
                s.rail = Widgets.rail(body, SHELF_GAP_DP);
                s.scroller = (View) s.rail.getParent();
                if (!shown.containsKey(n - 1)) {
                    for (int i = 0; i < 8; i++) Widgets.addToRail(s.rail, shelfCard(m, shelfPx, null, false, null), shelfPx, false);
                }
                shelves.add(s);
            }
            for (int k = 0; k < shelves.size(); k++) {
                List<Widgets.Item> l = shown.get(k);
                if (l == null) continue;
                Shelf s = shelves.get(k);
                s.started = true;
                s.loadedTitle = shownTitles.get(k);
                fillShelf(s, l, false);
            }
            View end = new View(m);
            body.addView(end, new LinearLayout.LayoutParams(1, Ui.dp(16)));
            body.post(this::loadNearShelves);   // (rows wait for the layout; see loadNearShelves)
        }

        @Override void onScrolled(int y) { loadNearShelves(); }

        /** Starts the shelves whose rows are within two screens below the visible area (the API is paced; far rows wait). */
        private void loadNearShelves() {
            if (body == null || shelves.isEmpty() || body.getHeight() == 0) return;
            int viewH = scroll.getHeight() > 0 ? scroll.getHeight() : Ui.screenH;
            int limit = scroll.getScrollY() + viewH * 2;
            for (Shelf s : shelves) {
                if (s.started) continue;
                if (s.head.getParent() != body) continue;
                int top = body.getTop() + s.head.getTop();
                if (top > limit) break;
                startShelf(s);
            }
        }

        private void startShelf(Shelf s) {
            s.started = true;
            final int my = req, salt = seedSalt;
            final java.util.Random rng = new java.util.Random(System.nanoTime() ^ ((long) (salt + 1) * 0x9E3779B97F4A7C15L));
            Spotify.IO.execute(() -> {
                List<Widgets.Item> got;
                try { got = s.src.load(s, salt, rng); } catch (Exception e) { got = null; }
                final List<Widgets.Item> l = got == null ? new ArrayList<>() : got;
                Spotify.MAIN.post(() -> {
                    if (my != req) return;
                    int k = shelves.indexOf(s);
                    if (!l.isEmpty()) shown.put(k, l);   // (an empty row is asked again next time)
                    if (s.loadedTitle != null) shownTitles.put(k, s.loadedTitle);
                    fillShelf(s, l, true);
                });
            });
        }

        private void fillShelf(Shelf s, List<Widgets.Item> l, boolean animate) {
            MainActivity m = main;
            s.done = true;
            s.rail.removeAllViews();
            if (l.isEmpty()) {
                ShelfMotion.clear(s.rail);
                s.head.setVisibility(View.GONE);
                s.scroller.setVisibility(View.GONE);
                boolean any = false, all = true;
                for (Shelf o : shelves) { all &= o.done; any |= o.done && (o.scroller.getVisibility() == View.VISIBLE || ShelfMotion.showing(o.rail)); }
                if (all && !any) body.addView(Widgets.caption(m, m.getString(R.string.load_failed)), 0);
                return;   // (the rows below move up: the layout listener loads them)
            }
            if (s.loadedTitle != null) s.head.setText(shelfTitle(shelves.indexOf(s) + 1, s.loadedTitle));
            // (user 2026-12-02: titles under the artwork off -> the album / playlist shelves move with the scroll)
            if (!s.tracks && ShelfMotion.fill(m, s.rail, l, shelfPx)) return;
            // (jank thread 2026-12-01: the first cards at once, the rest a few per frame)
            Widgets.addCardsGradually(s.rail, l.size(), idx -> {
                Widgets.Item it = l.get(idx);
                View.OnClickListener click = s.tracks ? v -> m.playList(l, idx, null) : v -> m.openItem(it);
                View card = shelfCard(m, shelfPx, it, s.tracks, click);
                if (s.tracks) card.setOnLongClickListener(v -> { m.trackMenu(it, v); return true; });
                return card;
            }, shelfPx, animate);
        }

        /**
         * Shelf title: small and bold, led by its number in the list so rows can be named while the set is trimmed
         * (2026-12-01; the number goes once the set is settled).
         */
        private static TextView shelfHead(Context c, int n, String title) {
            TextView t = Ui.text(c, "", 15, Ui.bold, Ui.text());
            t.setText(shelfTitle(n, title));
            t.setLetterSpacing(-0.01f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(Ui.dp(20), Ui.dp(14), Ui.dp(20), Ui.dp(7));
            t.setLayoutParams(lp);
            return t;
        }

        private static CharSequence shelfTitle(int n, String title) {
            android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
            b.append(String.valueOf(n)).append("  ");
            b.setSpan(new android.text.style.ForegroundColorSpan(Ui.text2()), 0, b.length(), 0);
            b.append(title);
            return b;
        }

        /**
         * A small cover card (96dp): cover, one-line title, one-line second line. {@code it == null}: an empty card of the
         * same size, held while the shelf loads, so the page does not jump when it fills.
         */
        private static View shelfCard(Context c, int s, Widgets.Item it, boolean track, View.OnClickListener click) {
            float rad = 10f;
            LinearLayout v = new LinearLayout(c);
            v.setOrientation(LinearLayout.VERTICAL);
            boolean circle = it != null && "artist".equals(it.type);
            if (it == null) {
                View ph = new View(c);
                ph.setBackground(Ui.round(Ui.chip(), rad));
                v.addView(ph, new LinearLayout.LayoutParams(s, s));
            } else {
                Img.ArtView art = new Img.ArtView(c, rad);
                art.circle = circle;
                if (circle) art.placeholderIcon = Icons.ARTIST;
                art.setUrl(it.image);
                v.addView(art, new LinearLayout.LayoutParams(s, s));
            }
            TextView t = Ui.text(c, it == null ? " " : it.title, 12, Ui.semibold, Ui.text());
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(s, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.topMargin = Ui.dp(5);
            if (circle) t.setGravity(Gravity.CENTER);
            v.addView(t, tl);
            String sub = it == null ? " " : (circle ? " " : Widgets.nonEmpty(it.subtitle, " "));
            TextView st = Ui.text(c, sub, 12f, Ui.regular, Ui.text2());
            st.setSingleLine(true);
            st.setEllipsize(android.text.TextUtils.TruncateAt.END);
            v.addView(st, new LinearLayout.LayoutParams(s, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (click != null) {
                v.setOnClickListener(click);
                Ui.press(v, Ui.PRESS_BUTTON);
            }
            if (it != null) v.setContentDescription(it.title + (it.subtitle == null || it.subtitle.isEmpty() ? "" : ", " + it.subtitle));
            return v;
        }

        /** Local explore: refreshable spotlight hero + rediscover tracks + album grid. */
        private void buildLocal() {
            if (localBlocked(this, content)) return;
            MainActivity m = main;
            LinearLayout topBar = new LinearLayout(m);
            topBar.setOrientation(LinearLayout.HORIZONTAL);
            topBar.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            topBar.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(16), Ui.dp(8));
            body = new LinearLayout(m);
            body.setOrientation(LinearLayout.VERTICAL);
            topBar.addView(makeRefreshChip(m, () -> { seedSalt++; renderLocalBody(); }),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(34)));
            content.addView(topBar, Widgets.MW);
            content.addView(body, Widgets.MW);
            renderLocalBody();
        }

        private long localSeed;
        private int localSeedSalt = -1;

        private void renderLocalBody() {
            MainActivity m = main;
            body.removeAllViews();
            List<Widgets.Item> l = new ArrayList<>(localGroups(true));
            if (l.isEmpty()) { body.addView(Widgets.caption(m, m.getString(R.string.empty))); return; }
            // (user 2026-12-01: a rebuild for a new width shows the same picks; only the refresh chip draws new ones)
            if (localSeedSalt != seedSalt) { localSeedSalt = seedSalt; localSeed = System.nanoTime(); }
            java.util.Random rng = new java.util.Random(localSeed ^ ((long) (seedSalt + 1) * 0x9E3779B97F4A7C15L));
            if (seedSalt > 0) java.util.Collections.shuffle(l, rng);
            body.addView(hero(l.get(0)));
            if (!LocalMusic.songs.isEmpty()) {
                List<Player.Track> pool = new ArrayList<>(LocalMusic.songs);
                java.util.Collections.shuffle(pool, rng);
                List<Widgets.Item> picks = new ArrayList<>();
                for (int i = 0; i < Math.min(5, pool.size()); i++) picks.add(LocalMusic.item(pool.get(i)));
                body.addView(Widgets.section(m, m.getString(R.string.exp_fresh_tracks)));
                addTrackCard(body, picks, picks.size());
            }
            if (l.size() > 1) {
                body.addView(Widgets.section(m, m.getString(R.string.exp_discover_albums)));
                addGrid(body, l, 1);
            }
        }

        /** Cards after the hero: 2 columns on a phone, more on unfolded / tablet screens (never stretched huge). */
        private void addGrid(LinearLayout parent, List<Widgets.Item> l, int startIdx) {
            int avail = Widgets.contentW(main) - Ui.dp(32);
            // (user 2026-12-01, the demo: the wide count a multiple of the narrow one, so tiles move two at a time and
            // there is no in-between count: 2 beside the side panel, 4 with the page wide)
            int n = Math.max(2, avail / Ui.dp(170));
            int cols = Math.min(4, Math.max(2, n - n % 2));
            int gap = Ui.dp(12), colW = (avail - gap * (cols - 1)) / cols;
            LinearLayout grid = null;
            for (int i = startIdx; i < l.size(); i++) {
                int k = (i - startIdx) % cols;
                if (k == 0) {
                    grid = new LinearLayout(main);
                    LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    gl.setMargins(Ui.dp(16), Ui.dp(12), Ui.dp(16), 0);
                    parent.addView(grid, gl);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(colW, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (k < cols - 1) lp.rightMargin = gap;
                View card = gridCard(l.get(i), colW);
                Page.TILES.put(card, "g" + i + ":" + l.get(i).title);
                grid.addView(card, lp);
            }
        }

        private View hero(Widgets.Item it) {
            MainActivity m = main;
            // phone: tall 1:0.89 card; unfolded / tablet: a wide banner that leaves room for the grid below
            int w = Widgets.contentW(m) - Ui.dp(32);
            boolean wideScreen = w / Ui.density >= 560;
            int h = wideScreen ? (int) Math.min(w * 0.42f, Ui.screenH * 0.42f) : (int) Math.min(w * 0.89f, Ui.screenH * 0.62f);
            FrameLayout f = new FrameLayout(m);
            Img.ArtView art = new Img.ArtView(m, 20);
            art.setUrl(it.raw != null ? Spotify.image(it.raw, 640) : it.image);
            f.addView(art, new FrameLayout.LayoutParams(w, h));
            f.addView(new Shade(m, 20, 0.38f), new FrameLayout.LayoutParams(w, h));
            LinearLayout col = new LinearLayout(m);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(Ui.dp(20), 0, Ui.dp(20), Ui.dp(18));
            TextView d = Ui.text(m, Widgets.nonEmpty(it.subtitle, ""), 12, Ui.regular, 0xCCFFFFFF);
            col.addView(d, Widgets.MW);
            TextView t = Ui.text(m, it.title, 24, Ui.bold, 0xFFFFFFFF);
            t.setSingleLine(false);
            t.setMaxLines(2);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.topMargin = Ui.dp(6);
            col.addView(t, tl);
            if (it.count >= 0) {
                TextView n = Ui.text(m, m.getString(R.string.n_tracks, it.count), 14, Ui.medium, 0xE6FFFFFF);
                LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ll.topMargin = Ui.dp(6);
                col.addView(n, ll);
            }
            f.addView(col, new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
            lp.leftMargin = Ui.dp(16);
            f.setLayoutParams(lp);
            f.setOnClickListener(v -> m.openItem(it));
            Ui.press(f, Ui.PRESS_ROW);
            return f;
        }

        private View gridCard(Widgets.Item it, int w) {
            MainActivity m = main;
            LinearLayout v = new LinearLayout(m);
            v.setOrientation(LinearLayout.VERTICAL);
            FrameLayout f = new FrameLayout(m);
            int h = (int) (w * 0.92f);
            Img.ArtView art = new Img.ArtView(m, 16);
            art.setUrl(it.image);
            f.addView(art, new FrameLayout.LayoutParams(w, h));
            if (it.count >= 0) {
                TextView chip = Ui.text(m, m.getString(R.string.n_tracks, it.count), 12f, Ui.semibold, 0xFFFFFFFF);
                chip.setPadding(Ui.dp(8), 0, Ui.dp(8), 0);
                chip.setGravity(Gravity.CENTER);
                chip.setBackground(Ui.round(0x66000000, 100));
                FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(22), Gravity.END);
                cl.setMargins(0, Ui.dp(8), Ui.dp(8), 0);
                f.addView(chip, cl);
            }
            v.addView(f, new LinearLayout.LayoutParams(w, h));
            TextView t = Ui.text(m, it.title, 13, Ui.medium, Ui.text());
            t.setSingleLine(false);
            t.setMaxLines(2);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.topMargin = Ui.dp(7);
            v.addView(t, tl);
            v.setOnClickListener(x -> m.openItem(it));
            Ui.press(v, Ui.PRESS_BUTTON);
            return v;
        }
    }

    /** Bottom darkening gradient for text over artwork. */
    static final class Shade extends View {
        final float r, from;
        final Paint p = new Paint();
        final RectF rect = new RectF();
        Shade(Context c, float radiusDp, float from) { super(c); r = Ui.dpf(radiusDp); this.from = from; }
        @Override protected void onDraw(Canvas c) {
            p.setShader(new LinearGradient(0, getHeight() * from, 0, getHeight(), 0x00000000, 0xC0000000, Shader.TileMode.CLAMP));
            rect.set(0, 0, getWidth(), getHeight());
            c.drawRoundRect(rect, r, r, p);
        }
    }

    // ------------------------------------------------------------------ Library
    static final class LibraryPage extends Page {
        LibraryPage(MainActivity m) {
            super(m, m.getString(R.string.tab_library), true);
            setGrouped(true);
            // (the album-colour wash as on Home: user 2026-12-03 "여기여기여기 배경 그라데이션 안먹넹")
            if (AlbumTint.enabled(m)) albumWash();
        }

        @Override void build() {
            MainActivity m = main;
            int uplCount = UnifiedPlaylist.list(m).size();
            String uplBadge = uplCount > 0 ? String.valueOf(uplCount) : null;
            if (m.isLocalSource()) {
                Widgets.Group lg = new Widgets.Group(m, null);
                lg.row(Icons.RECAP, Ui.ACCENT, m.getString(R.string.recap_local), null, true, v -> m.push(new RecapPage(m, true)));
                lg.row(Icons.LIST, Ui.ACCENT, m.getString(R.string.upl_title), uplBadge, true, v -> m.push(new UnifiedPlaylistsPage(m)));
                lg.row(Icons.NOTE, Ui.ACCENT, m.getString(R.string.all_songs), null, true, v -> { Widgets.Item all = new Widgets.Item(); all.title = m.getString(R.string.all_songs); m.push(new LocalListPage(m, all)); });
                lg.row(Icons.ALBUM, Ui.ACCENT, m.getString(R.string.lib_albums), null, true, v -> m.push(new LocalGroupsPage(m, true)));
                lg.row(Icons.ARTIST, Ui.ACCENT, m.getString(R.string.lib_artists), null, true, v -> m.push(new LocalGroupsPage(m, false)));
                content.addView(lg, Widgets.MW);
                LinearLayout s = slot();
                if (!localBlocked(this, s)) s.addView(Widgets.caption(m, m.getString(R.string.n_tracks, LocalMusic.songs.size())));
                return;
            }
            if (m.isAppleSource()) { ApplePages.home(this); return; }
            Widgets.Group g = new Widgets.Group(m, null);
            g.row(Icons.RECAP, Ui.ACCENT, m.getString(R.string.recap_spotify), null, true, v -> m.push(new RecapPage(m, false)));
            g.row(Icons.LIST, Ui.ACCENT, m.getString(R.string.upl_title), uplBadge, true, v -> m.push(new UnifiedPlaylistsPage(m)));
            g.row(Icons.HEART, Ui.ACCENT, m.getString(R.string.lib_liked), null, true, v -> open(R.string.lib_liked, "liked"));
            g.row(Icons.QUEUE, Ui.ACCENT, m.getString(R.string.lib_playlists), null, true, v -> open(R.string.lib_playlists, "playlists"));
            g.row(Icons.ALBUM, Ui.ACCENT, m.getString(R.string.lib_albums), null, true, v -> open(R.string.lib_albums, "albums"));
            g.row(Icons.ARTIST, Ui.ACCENT, m.getString(R.string.lib_artists), null, true, v -> open(R.string.lib_artists, "artists"));
            g.row(Icons.CLOCK, Ui.ACCENT, m.getString(R.string.lib_recent), null, true, v -> open(R.string.lib_recent, "recent"));
            // podcasts and audiobooks (F1 #25)
            g.row(Icons.HEADPHONES, Ui.ACCENT, m.getString(R.string.lib_shows), null, true, v -> open(R.string.lib_shows, "shows"));
            g.row(Icons.WAVE, Ui.ACCENT, m.getString(R.string.lib_episodes), null, true, v -> open(R.string.lib_episodes, "episodes"));
            g.row(Icons.LYRICS, Ui.ACCENT, m.getString(R.string.lib_audiobooks), null, true, v -> open(R.string.lib_audiobooks, "audiobooks"));
            content.addView(g, Widgets.MW);
            if (!Spotify.loggedIn()) {
                View card = Widgets.messageCard(m, Icons.PROFILE, m.getString(R.string.lib_signin), m.getString(R.string.connect_spotify),
                        v -> { if (Spotify.configured()) Spotify.login(m); else m.push(new Settings.SetupGuidePage(m)); });
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) card.getLayoutParams();
                lp.topMargin = Math.max(Ui.dp(40), Ui.screenH / 2 - Ui.dp(330));
                content.addView(card);
                return;
            }
            content.addView(Widgets.section(m, m.getString(R.string.lib_recently_saved)));
            LinearLayout list = slot();
            list.addView(Widgets.spinner(m, 120));
            Spotify.get("/me/tracks?limit=20", new Spotify.Cb() {
                @Override public void ok(JSONObject o) {
                    list.removeAllViews();
                    List<Widgets.Item> l = items(o.optJSONArray("items"));
                    if (l.isEmpty()) { list.addView(Widgets.caption(m, m.getString(R.string.empty))); return; }
                    LinearLayout card = new LinearLayout(m);
                    card.setOrientation(LinearLayout.VERTICAL);
                    card.setBackground(Ui.round(Ui.card(), 26));
                    card.setClipToOutline(true);
                    for (int i = 0; i < l.size(); i++) {
                        final int idx = i;
                        card.addView(Widgets.trackRow(m, l.get(i), 0, v -> m.playList(l, idx, null), v -> m.trackMenu(l.get(idx), v)), Widgets.MW);
                    }
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.leftMargin = lp.rightMargin = Ui.dp(16);
                    list.addView(card, lp);
                }
                @Override public void err(int c, String e) {
                    list.removeAllViews();
                    list.addView(Widgets.caption(m, m.getString(R.string.load_failed)));
                }
            });
        }

        private void open(int title, String kind) {
            if (!Spotify.loggedIn()) { Player.toast(R.string.login_needed); return; }
            main.push(new ListPage(main, main.getString(title), kind));
        }
    }

    /** Compact circular source badge (Spotify green / Local accent) for unified playlists & queues. */
    static View sourceBadgeView(Context c, String source, boolean onDark) {
        int col = UnifiedPlaylist.sourceColor(source);
        int ic = UnifiedPlaylist.sourceIcon(source);
        FrameLayout badge = new FrameLayout(c);
        android.graphics.drawable.GradientDrawable bg = Ui.round(Ui.alpha(col, onDark ? 0.24f : (Ui.dark ? 0.22f : 0.14f)), 100);
        bg.setStroke(Math.max(1, Ui.dp(0.75f)), Ui.alpha(col, onDark ? 0.60f : 0.36f));
        badge.setBackground(bg);
        badge.addView(new Icons.IconView(c, ic, 12.5f, col),
                new FrameLayout.LayoutParams(Ui.dp(15), Ui.dp(15), Gravity.CENTER));
        return badge;
    }

    /** Cross-platform Unified Playlists list page (Spotify + Local). */
    static final class UnifiedPlaylistsPage extends Page {
        UnifiedPlaylistsPage(MainActivity m) {
            super(m, m.getString(R.string.upl_title), true);
            back = true;
            headerIcons = new int[0];
        }

        @Override void build() {
            MainActivity m = main;
            LinearLayout createRow = new LinearLayout(m);
            createRow.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(10));
            createRow.addView(DetailPage.pillButton(m, Icons.QUEUE, m.getString(R.string.upl_create), true,
                    v -> m.createUnifiedPlaylistDialog(created -> rebuild())),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(46)));
            content.addView(createRow, Widgets.MW);

            List<UnifiedPlaylist.Playlist> pls = UnifiedPlaylist.list(m);
            if (pls.isEmpty()) {
                content.addView(Widgets.messageCard(m, Icons.LIST, m.getString(R.string.upl_empty),
                        m.getString(R.string.upl_create), v -> m.createUnifiedPlaylistDialog(created -> rebuild())));
                return;
            }
            for (UnifiedPlaylist.Playlist pl : pls) {
                Widgets.Item it = new Widgets.Item();
                it.type = "playlist";
                it.id = pl.id;
                it.title = pl.name;
                it.subtitle = pl.desc;
                it.count = pl.tracks.size();
                it.image = pl.coverArt();
                View row = entityRow(m, it);
                row.setOnClickListener(v -> m.push(new UnifiedPlaylistDetailPage(m, pl.id)));
                content.addView(row, Widgets.MW);
            }
        }
    }

    /** Detail page for a cross-platform Unified Playlist: shows each track's playback source badge (Spotify/Local) on the right edge! */
    static final class UnifiedPlaylistDetailPage extends Page {
        final String playlistId;

        UnifiedPlaylistDetailPage(MainActivity m, String playlistId) {
            super(m, m.getString(R.string.upl_title), false);
            this.playlistId = playlistId;
            back = true;
            headerIcons = new int[]{Icons.MORE};
        }

        @Override boolean largeTop() { return false; }

        @Override void build() {
            MainActivity m = main;
            UnifiedPlaylist.Playlist pl = UnifiedPlaylist.get(m, playlistId);
            if (pl == null) {
                content.addView(Widgets.caption(m, m.getString(R.string.empty)));
                return;
            }
            title = pl.name;
            m.syncHeader();

            LinearLayout head = new LinearLayout(m);
            head.setOrientation(LinearLayout.VERTICAL);
            head.setGravity(Gravity.CENTER_HORIZONTAL);
            int s = Math.min(Ui.dp(228), Ui.screenW - Ui.dp(120));
            Img.ArtView art = new Img.ArtView(m, 14);
            art.placeholderIcon = Icons.QUEUE;
            String cov = pl.coverArt();
            if (!cov.isEmpty()) art.setUrl(cov);
            art.setElevation(Ui.dpf(10));
            art.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dpf(14));
                }
            });
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(s, s);
            al.topMargin = Ui.dp(8);
            head.addView(art, al);

            TextView tv = Ui.text(m, pl.name, 22, Ui.bold, Ui.text());
            tv.setSingleLine(false);
            tv.setMaxLines(2);
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.setMargins(Ui.dp(24), Ui.dp(18), Ui.dp(24), 0);
            head.addView(tv, tl);

            // Count summary per platform (e.g. "Spotify 3 · On this phone 4")
            int spN = 0, loN = 0;
            for (UnifiedPlaylist.Entry e : pl.tracks) {
                if (UnifiedPlaylist.SRC_LOCAL.equals(e.source)) loN++;
                else spN++;
            }
            StringBuilder subSb = new StringBuilder();
            if (spN > 0) subSb.append("Spotify ").append(spN);
            if (loN > 0) { if (subSb.length() > 0) subSb.append(" · "); subSb.append(m.getString(R.string.source_local)).append(" ").append(loN); }
            String subTxt = subSb.length() > 0 ? subSb.toString() : Widgets.nonEmpty(pl.desc, m.getString(R.string.upl_subtitle));
            TextView sv = Ui.text(m, subTxt, 14, Ui.medium, Ui.ACCENT);
            sv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.setMargins(Ui.dp(24), Ui.dp(4), Ui.dp(24), 0);
            head.addView(sv, sl);

            LinearLayout btns = new LinearLayout(m);
            btns.setPadding(Ui.dp(16), Ui.dp(18), Ui.dp(16), Ui.dp(10));
            btns.addView(DetailPage.pillButton(m, Icons.PLAY_SMALL, m.getString(R.string.play), true, v -> {
                if (pl.tracks.isEmpty()) Player.toast(R.string.empty);
                else UnifiedPlaylist.play(pl, 0, false);
            }), new LinearLayout.LayoutParams(0, Ui.dp(48), 1f));
            btns.addView(new View(m), new LinearLayout.LayoutParams(Ui.dp(12), 1));
            btns.addView(DetailPage.pillButton(m, Icons.SHUFFLE, m.getString(R.string.shuffle), false, v -> {
                if (pl.tracks.isEmpty()) Player.toast(R.string.empty);
                else UnifiedPlaylist.play(pl, (int) (Math.random() * pl.tracks.size()), true);
            }), new LinearLayout.LayoutParams(0, Ui.dp(48), 1f));
            head.addView(btns, Widgets.MW);
            content.addView(head, Widgets.MW);

            if (pl.tracks.isEmpty()) {
                content.addView(Widgets.caption(m, m.getString(R.string.upl_empty)));
                return;
            }
            for (int i = 0; i < pl.tracks.size(); i++) {
                final int idx = i;
                final UnifiedPlaylist.Entry en = pl.tracks.get(i);
                Widgets.Item item = en.toItem();
                LinearLayout row = (LinearLayout) Widgets.trackRow(m, item, 0,
                        v -> UnifiedPlaylist.play(pl, idx, false),
                        v -> trackRowMenu(pl, en, idx, v));
                // Right-edge color-coded source badge icon (Spotify green / Local accent) right beside the ⋯ button
                View badge = sourceBadgeView(m, en.source, false);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(24), Ui.dp(24));
                blp.leftMargin = Ui.dp(4);
                blp.rightMargin = Ui.dp(2);
                row.addView(badge, Math.max(0, row.getChildCount() - 1), blp);
                content.addView(row, Widgets.MW);
            }
            content.addView(Widgets.caption(m, m.getString(R.string.n_tracks, pl.tracks.size())));
        }

        private void trackRowMenu(UnifiedPlaylist.Playlist pl, UnifiedPlaylist.Entry en, int idx, View anchor) {
            float[] o = Glass.abs(anchor);
            RectF a = new RectF(o[0], o[1], o[0] + anchor.getWidth(), o[1] + anchor.getHeight());
            List<GlassMenu.Entry> e = new ArrayList<>();
            e.add(new GlassMenu.Entry(main.getString(R.string.play), Icons.PLAY_SMALL, false, () -> UnifiedPlaylist.play(pl, idx, false)));
            if (idx > 0) {
                e.add(new GlassMenu.Entry(main.getString(R.string.pl_move_up), Icons.CHEVRON_UP, false, () -> {
                    UnifiedPlaylist.moveTrack(main, pl.id, idx, idx - 1);
                    rebuild();
                }));
            }
            if (idx < pl.tracks.size() - 1) {
                e.add(new GlassMenu.Entry(main.getString(R.string.pl_move_down), Icons.CHEVRON, false, () -> {
                    UnifiedPlaylist.moveTrack(main, pl.id, idx, idx + 1);
                    rebuild();
                }));
            }
            if (en.albumUri != null && !en.albumUri.isEmpty()) {
                e.add(new GlassMenu.Entry(main.getString(R.string.go_album), Icons.ALBUM, false, () -> main.openUri(en.albumUri, en.album)));
            }
            if (en.artistUri != null && !en.artistUri.isEmpty()) {
                e.add(new GlassMenu.Entry(main.getString(R.string.go_artist), Icons.ARTIST, false, () -> main.openUri(en.artistUri, en.artist)));
            }
            e.add(new GlassMenu.Entry(main.getString(R.string.pl_remove_track), Icons.CLOSE, false, () -> {
                UnifiedPlaylist.removeTrack(main, pl.id, idx);
                Player.toast(R.string.pl_removed);
                rebuild();
            }));
            GlassMenu.bottomSheet(main, en.title, en.artist, en.art, e);
        }

        void openMenu(RectF anchor) {
            UnifiedPlaylist.Playlist pl = UnifiedPlaylist.get(main, playlistId);
            if (pl == null) return;
            List<GlassMenu.Entry> e = new ArrayList<>();
            if (!pl.tracks.isEmpty()) {
                e.add(new GlassMenu.Entry(main.getString(R.string.play), Icons.PLAY_SMALL, false, () -> UnifiedPlaylist.play(pl, 0, false)));
                e.add(new GlassMenu.Entry(main.getString(R.string.shuffle), Icons.SHUFFLE, false, () -> UnifiedPlaylist.play(pl, (int) (Math.random() * pl.tracks.size()), true)));
            }
            e.add(new GlassMenu.Entry(main.getString(R.string.pl_edit), Icons.APPEARANCE, false, () -> main.editUnifiedPlaylistDialog(pl, this::rebuild)));
            e.add(new GlassMenu.Entry(main.getString(R.string.upl_delete), Icons.CLOSE, false, () -> {
                UnifiedPlaylist.delete(main, pl.id);
                main.pop();
            }));
            GlassMenu.bottomSheet(main, pl.name, main.getString(R.string.n_tracks, pl.tracks.size()), pl.coverArt(), e);
        }
    }

    // ------------------------------------------------------------------ Generic list
    static final class ListPage extends Page {
        final String kind;
        private String next;
        private boolean loading;
        private final List<Widgets.Item> all = new ArrayList<>();
        private LinearLayout list;

        ListPage(MainActivity m, String title, String kind) {
            super(m, title, true);
            this.kind = kind;
            back = true;
            headerIcons = new int[0];
        }

        @Override void build() {
            list = slot();
            String path;
            switch (kind) {
                case "liked": path = "/me/tracks?limit=50"; break;
                case "playlists": path = "/me/playlists?limit=50"; break;
                case "albums": path = "/me/albums?limit=50"; break;
                case "artists": path = "/me/following?type=artist&limit=50"; break;
                case "recent": path = "/me/player/recently-played?limit=50"; break;
                case "shows": path = "/me/shows?limit=50"; break;
                case "episodes": path = "/me/episodes?limit=50"; break;
                case "audiobooks": path = "/me/audiobooks?limit=50"; break;
                default: path = "/me/top/tracks?limit=50&time_range=" + kind.substring(4); break;
            }
            if (isTracks()) addPlayButtons();
            else if ("playlists".equals(kind)) addCreatePlaylistButton();
            more(path);
        }

        private void addCreatePlaylistButton() {
            LinearLayout row = new LinearLayout(main);
            row.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(10));
            row.addView(DetailPage.pillButton(main, Icons.QUEUE, main.getString(R.string.pl_create), true,
                    v -> main.createPlaylistDialog(this::rebuild)), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(46)));
            content.addView(row, 0 + (bigTitle != null ? 1 : 0));
        }

        private boolean isTracks() { return kind.equals("liked") || kind.equals("recent") || kind.equals("episodes") || kind.startsWith("top:"); }

        private void addPlayButtons() {
            LinearLayout row = new LinearLayout(main);
            row.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(10));
            row.addView(DetailPage.pillButton(main, Icons.PLAY_SMALL, main.getString(R.string.play), true, v -> { if (!all.isEmpty()) main.playList(all, 0, "liked".equals(kind) ? "liked" : null, "liked".equals(kind) ? title : null, -1); }),
                    new LinearLayout.LayoutParams(0, Ui.dp(48), 1f));
            View gap = new View(main);
            row.addView(gap, new LinearLayout.LayoutParams(Ui.dp(12), 1));
            row.addView(DetailPage.pillButton(main, Icons.SHUFFLE, main.getString(R.string.shuffle), false, v -> {
                if (all.isEmpty()) return;
                main.shuffleList(all);
            }), new LinearLayout.LayoutParams(0, Ui.dp(48), 1f));
            content.addView(row, 0 + (bigTitle != null ? 1 : 0));
        }

        private void more(String path) {
            if (path == null || loading) return;
            loading = true;
            View sp = Widgets.spinner(main, 90);
            list.addView(sp);
            Spotify.get(path, new Spotify.Cb() {
                @Override public void ok(JSONObject o) {
                    loading = false;
                    list.removeView(sp);
                    JSONObject src = o.optJSONObject("artists") != null ? o.optJSONObject("artists") : o;
                    JSONArray arr = src.optJSONArray("items");
                    String n = src.optString("next", null);
                    next = n == null || "null".equals(n) ? null : n;
                    List<Widgets.Item> l = items(arr);
                    int base = all.size();
                    all.addAll(l);
                    if (all.isEmpty()) { list.addView(Widgets.caption(main, main.getString(R.string.empty))); return; }
                    for (int i = 0; i < l.size(); i++) {
                        final int idx = base + i;
                        Widgets.Item it = l.get(i);
                        if (isTracks()) {
                            list.addView(Widgets.trackRow(main, it, 0, v -> main.playList(all, idx, "liked".equals(kind) ? "liked" : null, "liked".equals(kind) ? title : null, -1), v -> main.trackMenu(it, v)), Widgets.MW);
                        } else {
                            list.addView(entityRow(main, it), Widgets.MW);
                        }
                    }
                }
                @Override public void err(int c, String e) {
                    loading = false;
                    list.removeView(sp);
                    // saved episodes need a permission older sign-ins don't have
                    boolean scope = "episodes".equals(kind) && (c == 401 || c == 403) && !Spotify.hasScope("user-read-playback-position");
                    list.addView(Widgets.caption(main, main.getString(scope ? R.string.lib_episodes_scope : R.string.load_failed)));
                }
            });
        }

        @Override void onScrolled(int y) {
            if (next != null && !loading && y + scroll.getHeight() > content.getHeight() - Ui.dp(600)) more(next);
        }
    }

    static View entityRow(MainActivity m, Widgets.Item it) {
        LinearLayout r = new LinearLayout(m);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(16), Ui.dp(7), Ui.dp(16), Ui.dp(7));
        Img.ArtView art = new Img.ArtView(m, 8);
        boolean isArt = "artist".equals(it.type) || "lartist".equals(it.type);
        art.circle = isArt;
        if (art.circle) art.placeholderIcon = Icons.ARTIST;
        art.setUrl(it.image);
        r.addView(art, new LinearLayout.LayoutParams(Ui.dp(58), Ui.dp(58)));
        LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(14), 0, Ui.dp(6), 0);
        col.addView(Ui.text(m, it.title, 16, Ui.regular, Ui.text()), Widgets.MW);
        String sub = it.subtitle;
        if ("artist".equals(it.type) || "lartist".equals(it.type))
            sub = m.getString(R.string.artist);
        else if (it.count >= 0) sub = (sub == null || sub.isEmpty() ? "" : sub + " · ") + m.getString(R.string.n_tracks, it.count);
        TextView s = Ui.text(m, Widgets.nonEmpty(sub, ""), 13, Ui.regular, Ui.text2());
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = Ui.dp(3);
        col.addView(s, sl);
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(new Icons.IconView(m, Icons.CHEVRON, 15, Ui.text3()), new LinearLayout.LayoutParams(Ui.dp(18), Ui.dp(18)));
        r.setBackground(Widgets.ripple());
        r.setOnClickListener(v -> m.openItem(it));
        return r;
    }

    // ------------------------------------------------------------------ Detail (playlist / album / artist)
    static final class DetailPage extends Page {
        final Widgets.Item item;
        private final List<Widgets.Item> tracks = new ArrayList<>();
        private LinearLayout list, albumsSlot;

        DetailPage(MainActivity m, Widgets.Item it) {
            super(m, it.title, false);
            item = it;
            back = true;
            headerIcons = new int[]{Icons.MORE};
        }

        @Override boolean largeTop() { return false; }

        static View pillButton(Context c, int icon, String label, boolean accent, View.OnClickListener click) {
            LinearLayout b = new LinearLayout(c);
            b.setGravity(Gravity.CENTER);
            b.setBackground(Ui.round(accent ? Ui.ACCENT : Ui.chip(), 100));
            int fg = accent ? 0xFFFFFFFF : Ui.ACCENT;
            b.addView(new Icons.IconView(c, icon, 17, fg), new LinearLayout.LayoutParams(Ui.dp(20), Ui.dp(20)));
            TextView t = Ui.text(c, label, 16, Ui.semibold, fg);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.leftMargin = Ui.dp(6);
            b.addView(t, tl);
            b.setOnClickListener(click);
            Ui.press(b, Ui.PRESS_BUTTON);
            return b;
        }

        @Override void applyInsets() {
            super.applyInsets();
            // the artist photo runs edge-to-edge under the status bar and header
            // (on wide screens the photo is a card in the left column, below the header)
            if ("artist".equals(item == null ? null : item.type) && !wideArtist()) content.setPadding(0, 0, 0, main.bottomPadding());
        }

        @Override void build() {
            MainActivity m = main;
            boolean artist = "artist".equals(item.type);
            if (artist) { applyInsets(); builtWide = wideArtist(); buildArtist(); return; }
            LinearLayout head = new LinearLayout(m);
            head.setOrientation(LinearLayout.VERTICAL);
            head.setGravity(Gravity.CENTER_HORIZONTAL);
            int s = Math.min(Ui.dp(250), Ui.screenW - Ui.dp(120));
            Img.ArtView art = new Img.ArtView(m, 12);
            art.circle = artist;
            art.setElevation(Ui.dpf(10));
            art.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) {
                    if (artist) o.setOval(0, 0, v.getWidth(), v.getHeight());
                    else o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dpf(12));
                }
            });
            art.setUrl(Spotify.image(item.raw, 640));
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(s, s);
            al.topMargin = Ui.dp(8);
            head.addView(art, al);
            TextView t = Ui.text(m, item.title, 22, Ui.bold, Ui.text());
            t.setSingleLine(false);
            t.setMaxLines(2);
            t.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.setMargins(Ui.dp(24), Ui.dp(20), Ui.dp(24), 0);
            head.addView(t, tl);
            TextView sub = Ui.text(m, artist ? m.getString(R.string.artist) : Widgets.nonEmpty(item.subtitle, ""), 18, Ui.regular, Ui.ACCENT);
            sub.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.setMargins(Ui.dp(24), Ui.dp(4), Ui.dp(24), 0);
            head.addView(sub, sl);
            LinearLayout row = new LinearLayout(m);
            row.setPadding(Ui.dp(16), Ui.dp(18), Ui.dp(16), Ui.dp(10));
            row.addView(pillButton(m, Icons.PLAY_SMALL, m.getString(R.string.play), true, v -> playAt(0, false)), new LinearLayout.LayoutParams(0, Ui.dp(48), 1f));
            row.addView(new View(m), new LinearLayout.LayoutParams(Ui.dp(12), 1));
            row.addView(pillButton(m, Icons.SHUFFLE, m.getString(R.string.shuffle), false, v -> playAt(0, true)), new LinearLayout.LayoutParams(0, Ui.dp(48), 1f));
            head.addView(row, Widgets.MW);
            content.addView(head, Widgets.MW);
            list = slot();
            albumsSlot = slot();
            list.addView(Widgets.spinner(m, 140));
            if (isAlbumItem()) loadAlbum();
            else if ("artist".equals(item.type)) loadArtistTracks();
            else if (isShowItem()) loadEpisodes();
            else loadPlaylist();
        }

        /** A podcast or an audiobook (F1 #25): its episodes / chapters instead of songs. */
        private boolean isShowItem() { return "show".equals(item.type) || "audiobook".equals(item.type); }

        private void loadEpisodes() {
            boolean book = "audiobook".equals(item.type);
            String path = book ? "/audiobooks/" + item.id + "/chapters?limit=50" : "/shows/" + item.id + "/episodes?limit=50";
            Spotify.get(path, new Spotify.Cb() {
                @Override public void ok(JSONObject o) {
                    // episodes come newest first; chapters in the book's order, numbered
                    showTracks(items(o.optJSONArray("items")), book);
                }
                @Override public void err(int c, String e) { failed(c, e); }
            });
        }

        private boolean isAlbumItem() {
            return "album".equals(item.type) || (item.uri != null && item.uri.startsWith("spotify:album:"));
        }

        private void showTracks(List<Widgets.Item> l, boolean numbered) {
            list.removeAllViews();
            tracks.clear();
            tracks.addAll(l);
            if (l.isEmpty()) { list.addView(Widgets.caption(main, main.getString(R.string.empty))); return; }
            boolean isPl = "playlist".equals(item.type);
            for (int i = 0; i < l.size(); i++) {
                final int idx = i;
                Widgets.Item it = l.get(i);
                View.OnClickListener moreClick = isPl
                        ? (v -> playlistTrackMenu(it, idx, v))
                        : (v -> main.trackMenu(it, v));
                list.addView(Widgets.trackRow(main, it, numbered ? i + 1 : 0, v -> playAt(idx, false), moreClick), Widgets.MW);
            }
            long total = 0;
            for (Widgets.Item it : l) if (it.raw != null) total += it.raw.optLong("duration_ms");
            list.addView(Widgets.caption(main, main.getString(isShowItem() ? R.string.n_episodes : R.string.n_tracks, l.size()) + " · " + main.getString(R.string.n_minutes, total / 60000)));
        }

        /** Track menu inside a Spotify playlist: includes remove & reorder actions for owned/editable playlists. */
        private void playlistTrackMenu(Widgets.Item it, int idx, View anchor) {
            float[] o = Glass.abs(anchor);
            android.graphics.RectF a = new android.graphics.RectF(o[0], o[1], o[0] + anchor.getWidth(), o[1] + anchor.getHeight());
            List<GlassMenu.Entry> e = new ArrayList<>();
            e.add(new GlassMenu.Entry(main.getString(R.string.play), Icons.PLAY_SMALL, false, () -> playAt(idx, false)));
            e.add(new GlassMenu.Entry(main.getString(R.string.add_to_queue), Icons.LIST, false, () ->
                    Spotify.send("POST", "/me/player/queue?uri=" + Spotify.enc(it.uri), null, new Spotify.Cb() {
                        @Override public void ok(JSONObject o2) { Player.toast(R.string.added_to_queue); }
                        @Override public void err(int c, String m) { Player.toast(R.string.action_failed); }
                    })));
            if (it.uri != null && it.uri.startsWith("spotify:track:")) {
                e.add(new GlassMenu.Entry(main.getString(R.string.pl_add_track), Icons.QUEUE, false, () -> main.addToPlaylistDialog(it.uri)));
                e.add(new GlassMenu.Entry(main.getString(R.string.upl_add_track), Icons.LIST, false, () -> main.addToUnifiedPlaylistDialog(UnifiedPlaylist.Entry.fromItem(it))));
                if (idx > 0) {
                    e.add(new GlassMenu.Entry(main.getString(R.string.pl_move_up), Icons.CHEVRON_UP, false, () ->
                            Spotify.reorderPlaylistTrack(item.id, idx, idx - 1, new Spotify.Cb() {
                                @Override public void ok(JSONObject r) { loadPlaylist(); }
                                @Override public void err(int c, String m) { Player.toast(c == 403 ? R.string.pl_relogin_scope : R.string.action_failed); }
                            })));
                }
                if (idx < tracks.size() - 1) {
                    e.add(new GlassMenu.Entry(main.getString(R.string.pl_move_down), Icons.CHEVRON, false, () ->
                            Spotify.reorderPlaylistTrack(item.id, idx, idx + 2, new Spotify.Cb() {
                                @Override public void ok(JSONObject r) { loadPlaylist(); }
                                @Override public void err(int c, String m) { Player.toast(c == 403 ? R.string.pl_relogin_scope : R.string.action_failed); }
                            })));
                }
                e.add(new GlassMenu.Entry(main.getString(R.string.pl_remove_track), Icons.CLOSE, false, () ->
                        Spotify.removeTrackFromPlaylist(item.id, it.uri, new Spotify.Cb() {
                            @Override public void ok(JSONObject r) { Player.toast(R.string.pl_removed); loadPlaylist(); }
                            @Override public void err(int c, String m) { Player.toast(c == 403 ? R.string.pl_relogin_scope : R.string.action_failed); }
                        })));
            }
            JSONObject al = it.raw == null ? null : it.raw.optJSONObject("album");
            if (al != null && al.optString("uri", null) != null)
                e.add(new GlassMenu.Entry(main.getString(R.string.go_album), Icons.ALBUM, false, () -> main.openUri(al.optString("uri"), al.optString("name"))));
            JSONArray ar = it.raw == null ? null : it.raw.optJSONArray("artists");
            if (ar != null && ar.length() > 0)
                e.add(new GlassMenu.Entry(main.getString(R.string.go_artist), Icons.ARTIST, false, () -> main.openUri(ar.optJSONObject(0).optString("uri"), ar.optJSONObject(0).optString("name"))));
            main.addRadioEntry(e, it);
            e.add(new GlassMenu.Entry(main.getString(R.string.open_in_spotify), Icons.LINK, false, () -> Player.openInSpotify(it.uri)));
            if (LyricsCard.webUrl(it.uri) != null) e.add(new GlassMenu.Entry(main.getString(R.string.share), Icons.LINK, false, () -> LyricsCard.shareLink(main, it.uri, it.title, it.subtitle)));
            GlassMenu.bottomSheet(main, it.title, it.subtitle, it.image, e);
        }

        private boolean isOwnedPlaylist() {
            if (isAlbumItem() || item.raw == null) return false;
            if (item.raw.optBoolean("collaborative", false)) return true;
            JSONObject ow = item.raw.optJSONObject("owner");
            String me = Spotify.userId();
            return ow != null && !me.isEmpty() && me.equals(ow.optString("id"));
        }

        private void failed(int code, String msg) {
            // Only hide third-party playlists when Spotify explicitly refuses them with 403 (NEVER on 429 and NEVER own playlists!)
            if (code == 403 && "playlist".equals(item.type) && !isOwnedPlaylist()) {
                Spotify.block(item.id);
            }
            list.removeAllViews();
            String codeLabel;
            if (code == 429 && !Spotify.lastRateReason.isEmpty()) codeLabel = Spotify.lastRateReason;
            else codeLabel = code > 0 ? ("HTTP " + code) : (msg != null && !msg.isEmpty() ? msg : "net");
            String text;
            if (code == 429) {
                text = main.getString(R.string.rate_limited_retry, codeLabel);
            } else if (isAlbumItem()) {
                text = main.getString(R.string.album_tracks_unavailable, codeLabel);
            } else {
                text = main.getString(R.string.playlist_tracks_unavailable, codeLabel);
            }
            // Never kick the user back on error: always offer Retry + Open in Spotify.
            list.addView(Widgets.messageCard(main, Icons.REPEAT, text, main.getString(R.string.retry), v -> {
                Spotify.cooldownUntil = 0;
                list.removeAllViews();
                list.addView(Widgets.spinner(main, 140));
                if (isAlbumItem()) loadAlbum(); else if (isShowItem()) loadEpisodes(); else loadPlaylist();
            }));
            TextView openBtn = Ui.text(main, main.getString(R.string.open_in_spotify), 14, Ui.semibold, Ui.ACCENT);
            openBtn.setGravity(Gravity.CENTER);
            openBtn.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(16), Ui.dp(14));
            openBtn.setOnClickListener(v -> Player.openInSpotify(item.uri));
            list.addView(openBtn, Widgets.MW);
        }

        private void loadPlaylist() {
            Spotify.get("/playlists/" + item.id, new Spotify.Cb() {
                @Override public void ok(JSONObject o) {
                    JSONObject t = o.optJSONObject("items");
                    if (t == null) t = o.optJSONObject("tracks");
                    JSONArray a = t == null ? null : t.optJSONArray("items");
                    if (a == null) { fallbackPlaylist(0, ""); return; }
                    showTracks(items(a), false);
                }
                @Override public void err(int c, String e) {
                    if (c == 429) { failed(429, e); return; }
                    fallbackPlaylist(c, e);
                }
            });
        }

        private void fallbackPlaylist(int prevCode, String prevErr) {
            if (prevCode == 429 || Spotify.isRateLimited()) { failed(429, prevErr); return; }
            // Feb 2026 Spotify Web API enforces max limit=50 on GET /playlists/{id}/items (limit=100 fails with 400!)
            Spotify.getFirst(new Spotify.Cb() {
                @Override public void ok(JSONObject o) { showTracks(items(o.optJSONArray("items")), false); }
                @Override public void err(int c, String e) { failed(c != 0 ? c : prevCode, e != null && !e.isEmpty() ? e : prevErr); }
            }, "/playlists/" + item.id + "/items?limit=50", "/playlists/" + item.id + "/tracks?limit=50");
        }

        private void loadAlbum() {
            Pages.loadAlbum(item.id, item.title, item.uri, item.image, item.raw, new AlbumCb() {
                @Override public void ok(JSONObject album, List<Widgets.Item> l) { showTracks(l, true); }
                @Override public void err(int code, String msg) { failed(code, msg); }
            });
        }

        // ------------------------------------------------------------ artist
        private LinearLayout topSlot;
        private LinearLayout[] discogSlots;
        private LinearLayout discogStatusSlot;
        /** Fans also like, and the artist's "About" (from the web player's profile; user 2026-12-02 pick). */
        private LinearLayout relatedSlot, aboutSlot;
        private int discogGen;
        private final Object discogLock = new Object();
        private final List<LinkedHashMap<String, JSONObject>> discogBuckets = new ArrayList<>(4);
        private boolean following;
        private boolean followBusy;
        private LinearLayout followBtn;
        private Icons.IconView followIcon;
        private TextView followLabel;

        /** Unfolded foldable / tablet: photo + name + buttons in a left column, songs and releases on the right. */
        private boolean wideArtist() { return (Ui.screenW - main.contentInsetPx()) / Ui.density >= 600; }

        /**
         * User 2026-12-02 ("스플릿뷰 아티스트 창 이상하게 움직임", recording): the split opening or closing rebuilt the
         * artist page for its new width at once, its two-column and one-column layouts swapping and its lists showing
         * spinners while the cached rows came back. Now it fades out of the old layout and back in once it is rebuilt
         * (the rows come from the cache in that time); a width that keeps the same layout is not rebuilt at all.
         */
        private Boolean builtWide;
        @Override void insetChanged(boolean now) {
            if (!"artist".equals(item.type)) { super.insetChanged(now); return; }
            boolean w = wideArtist();
            if (builtWide != null && builtWide == w && w) return;   // (the two columns follow a width by themselves)
            if (!now) { super.insetChanged(false); return; }
            // (user 2026-12-02, "아티스트 애니메이션 유동 이동으로 언제 고칠건지?": no fade out and back in; the photo and the
            // name move from where they were to their places in the new layout, the rest fades in around them)
            String[] keys = {"artist_photo", "artist_name"};
            final android.graphics.RectF[] was = new android.graphics.RectF[keys.length];
            for (int i = 0; i < keys.length; i++) was[i] = windowRect(content.findViewWithTag(keys[i]));
            content.animate().cancel();
            content.setAlpha(1f);
            super.insetChanged(true);
            content.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    content.getViewTreeObserver().removeOnPreDrawListener(this);
                    java.util.List<View> moving = new java.util.ArrayList<>();
                    for (int i = 0; i < keys.length; i++) {
                        View v = content.findViewWithTag(keys[i]);
                        android.graphics.RectF now = windowRect(v);
                        if (v == null || now == null || was[i] == null || now.width() < 1f || now.height() < 1f) continue;
                        v.setPivotX(0f);
                        v.setPivotY(0f);
                        v.setTranslationX(was[i].left - now.left);
                        v.setTranslationY(was[i].top - now.top);
                        v.setScaleX(was[i].width() / now.width());
                        v.setScaleY(was[i].height() / now.height());
                        v.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f)
                                .setDuration(ARTIST_MOVE_MS).setInterpolator(Ui.EMPHASIZED).start();
                        moving.add(v);
                    }
                    // the rest comes in around them
                    fadeInExcept(content, moving);
                    return true;
                }
            });
        }

        /** How long the photo and the name take to their new places. */
        static final long ARTIST_MOVE_MS = 420;

        private static android.graphics.RectF windowRect(View v) {
            if (v == null || !v.isAttachedToWindow() || v.getWidth() <= 0) return null;
            int[] at = new int[2];
            v.getLocationInWindow(at);
            return new android.graphics.RectF(at[0], at[1], at[0] + v.getWidth() * v.getScaleX(), at[1] + v.getHeight() * v.getScaleY());
        }

        /** Fades in every leaf under {@code g} that is not (inside) one of {@code keep}. */
        private static void fadeInExcept(ViewGroup g, java.util.List<View> keep) {
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (keep.contains(c)) continue;
                boolean holds = false;
                for (View k : keep) { for (android.view.ViewParent p = k.getParent(); p != null; p = p.getParent()) if (p == c) { holds = true; break; } if (holds) break; }
                if (holds && c instanceof ViewGroup) { fadeInExcept((ViewGroup) c, keep); continue; }
                c.setAlpha(0f);
                c.animate().alpha(1f).setStartDelay(120).setDuration(260).start();
            }
        }

        private View makeFollowButton(MainActivity m) {
            followBtn = new LinearLayout(m);
            followBtn.setGravity(Gravity.CENTER);
            followIcon = new Icons.IconView(m, Icons.HEART, 17, Ui.ACCENT);
            followBtn.addView(followIcon, new LinearLayout.LayoutParams(Ui.dp(20), Ui.dp(20)));
            followLabel = Ui.text(m, m.getString(R.string.follow), 15, Ui.semibold, Ui.ACCENT);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.leftMargin = Ui.dp(6);
            followBtn.addView(followLabel, tl);
            syncFollowUi();
            followBtn.setOnClickListener(v -> toggleFollow());
            Ui.press(followBtn, Ui.PRESS_BUTTON);
            Spotify.isFollowingArtist(item.id, f -> {
                following = f != null && f;
                syncFollowUi();
            });
            return followBtn;
        }

        private void syncFollowUi() {
            if (followBtn == null) return;
            int fg = following ? 0xFFFFFFFF : Ui.ACCENT;
            followBtn.setBackground(Ui.round(following ? Ui.ACCENT : Ui.chip(), 100));
            followIcon.icon = following ? Icons.HEART_FILL : Icons.HEART;
            followIcon.color = fg;
            followIcon.invalidate();
            followLabel.setText(main.getString(following ? R.string.following : R.string.follow));
            followLabel.setTextColor(fg);
        }

        private void toggleFollow() {
            if (followBusy || !Spotify.loggedIn()) {
                if (!Spotify.loggedIn()) Player.toast(R.string.login_needed);
                return;
            }
            if (!Spotify.hasScope("user-library-modify") && !Spotify.hasScope("user-follow-modify") && Spotify.fixtures == null) {
                Player.toast(R.string.follow_relogin);
                return;
            }
            followBusy = true;
            final boolean target = !following;
            Spotify.setFollowArtist(item.id, target, new Spotify.Cb() {
                @Override public void ok(JSONObject o) {
                    followBusy = false;
                    following = target;
                    syncFollowUi();
                }
                @Override public void err(int c, String e) {
                    followBusy = false;
                    Player.toast(c == 401 || c == 403 ? R.string.follow_relogin : R.string.action_failed);
                }
            });
        }

        private void loadArtistEvents(LinearLayout slot) {
            MainActivity m = main;
            Spotify.fetchArtistEvents(item.title, arr -> {
                slot.removeAllViews();
                slot.addView(Widgets.section(m, m.getString(R.string.artist_events)));
                if (arr == null || arr.length() == 0) {
                    LinearLayout emptyCard = new LinearLayout(m);
                    emptyCard.setOrientation(LinearLayout.HORIZONTAL);
                    emptyCard.setGravity(Gravity.CENTER_VERTICAL);
                    emptyCard.setPadding(Ui.dp(18), Ui.dp(16), Ui.dp(18), Ui.dp(16));
                    emptyCard.setBackground(Ui.round(Ui.card(), 24));
                    emptyCard.addView(new Icons.IconView(m, Icons.CLOCK, 18, Ui.text3()), new LinearLayout.LayoutParams(Ui.dp(20), Ui.dp(20)));
                    TextView msg = Ui.text(m, m.getString(R.string.artist_no_events), 14, Ui.regular, Ui.text2());
                    msg.setSingleLine(false);
                    LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    ml.leftMargin = Ui.dp(12);
                    emptyCard.addView(msg, ml);
                    LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    cl.leftMargin = cl.rightMargin = Ui.dp(16);
                    slot.addView(emptyCard, cl);
                    return;
                }
                LinearLayout card = new LinearLayout(m);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackground(Ui.round(Ui.card(), 26));
                card.setClipToOutline(true);
                int count = Math.min(6, arr.length());
                for (int i = 0; i < count; i++) {
                    JSONObject ev = arr.optJSONObject(i);
                    if (ev == null) continue;
                    if (i > 0) {
                        View div = new View(m);
                        div.setBackgroundColor(Ui.separator());
                        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
                        dl.leftMargin = Ui.dp(16);
                        card.addView(div, dl);
                    }
                    String dt = ev.optString("datetime", "");
                    String dateStr = dt.length() >= 10 ? dt.substring(0, 10).replace('-', '.') : "";
                    JSONObject vObj = ev.optJSONObject("venue");
                    String venueName = vObj == null ? "" : vObj.optString("name", "");
                    String city = vObj == null ? "" : vObj.optString("city", "");
                    String country = vObj == null ? "" : vObj.optString("country", "");
                    String loc = city.isEmpty() ? country : (country.isEmpty() ? city : city + ", " + country);
                    String title = ev.optString("title", "").trim();
                    if (title.isEmpty()) title = venueName.isEmpty() ? item.title : venueName;
                    String sub = venueName.isEmpty() || venueName.equals(title) ? loc : (loc.isEmpty() ? venueName : venueName + " · " + loc);
                    final String evUrl = ev.optString("url", "");

                    LinearLayout row = new LinearLayout(m);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Ui.dp(16), Ui.dp(13), Ui.dp(14), Ui.dp(13));
                    row.setBackground(Widgets.ripple());

                    if (!dateStr.isEmpty()) {
                        TextView badge = Ui.text(m, dateStr, 12, Ui.semibold, Ui.ACCENT);
                        badge.setGravity(Gravity.CENTER);
                        badge.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), Ui.dp(6));
                        badge.setBackground(Ui.round(Ui.alpha(Ui.ACCENT, 0.14f), 100));
                        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        bl.rightMargin = Ui.dp(12);
                        row.addView(badge, bl);
                    }
                    LinearLayout col = new LinearLayout(m);
                    col.setOrientation(LinearLayout.VERTICAL);
                    TextView tv = Ui.text(m, title, 15, Ui.semibold, Ui.text());
                    col.addView(tv, Widgets.MW);
                    if (!sub.isEmpty()) {
                        TextView sv = Ui.text(m, sub, 13, Ui.regular, Ui.text2());
                        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        sl.topMargin = Ui.dp(2);
                        col.addView(sv, sl);
                    }
                    row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    if (!evUrl.isEmpty()) {
                        row.addView(new Icons.IconView(m, Icons.CHEVRON, 15, Ui.text3()), new LinearLayout.LayoutParams(Ui.dp(18), Ui.dp(18)));
                        row.setOnClickListener(x -> {
                            try {
                                android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(evUrl));
                                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                                m.startActivity(intent);
                            } catch (Exception ignored) {}
                        });
                    }
                    card.addView(row, Widgets.MW);
                }
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cl.leftMargin = cl.rightMargin = Ui.dp(16);
                slot.addView(card, cl);
            });
        }

        private void buildArtistWide() {
            MainActivity m = main;
            int W = Ui.screenW - m.contentInsetPx();
            int colW = (int) Math.min(W * 0.36f, Math.min(Ui.dp(400), Ui.screenH * 0.55f));
            LinearLayout split = new LinearLayout(m);
            split.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout left = new LinearLayout(m);
            left.setOrientation(LinearLayout.VERTICAL);
            left.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(8), 0);
            FrameLayout card = new FrameLayout(m);
            Img.ArtView photo = new Img.ArtView(m, 24);
            photo.placeholderIcon = Icons.ARTIST;
            photo.setUrl(Spotify.image(item.raw, 640));
            card.addView(photo, new FrameLayout.LayoutParams(colW, colW));
            card.setTag("artist_photo");
            card.setElevation(Ui.dpf(4));
            card.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dpf(24)); }
            });
            left.addView(card, new LinearLayout.LayoutParams(colW, colW));
            TextView name = Ui.text(m, item.title, 30, Ui.heavy, Ui.text());
            name.setTag("artist_name");
            name.setSingleLine(false);
            name.setMaxLines(3);
            name.setPadding(Ui.dp(4), Ui.dp(18), 0, Ui.dp(14));
            left.addView(name, new LinearLayout.LayoutParams(colW, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout btns = new LinearLayout(m);
            btns.addView(pillButton(m, Icons.PLAY_SMALL, m.getString(R.string.play), true, v -> playAt(0, false)), new LinearLayout.LayoutParams(0, Ui.dp(46), 1f));
            btns.addView(new View(m), new LinearLayout.LayoutParams(Ui.dp(10), 1));
            btns.addView(pillButton(m, Icons.SHUFFLE, m.getString(R.string.shuffle), false, v -> playAt(0, true)), new LinearLayout.LayoutParams(0, Ui.dp(46), 1f));
            left.addView(btns, new LinearLayout.LayoutParams(colW, Ui.dp(46)));
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(colW, Ui.dp(44));
            fl.topMargin = Ui.dp(10);
            left.addView(makeFollowButton(m), fl);
            split.addView(left, new LinearLayout.LayoutParams(colW + Ui.dp(28), ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout right = new LinearLayout(m);
            right.setOrientation(LinearLayout.VERTICAL);
            split.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            content.addView(split, Widgets.MW);
            // every section below lands in the right-hand column
            slotHost = right;
            topSlot = slot();
            topSlot.addView(Widgets.section(m, m.getString(R.string.popular_songs)));
            list = slot();
            list.addView(Widgets.spinner(m, 120));
            initArtistDiscog();
            loadArtistEvents(slot());
            relatedSlot = slot();
            aboutSlot = slot();
            loadArtistTracks();
        }

        private void buildArtist() {
            if (wideArtist()) { buildArtistWide(); return; }
            MainActivity m = main;
            int W = Ui.screenW - m.contentInsetPx();
            int H = Math.min((int) (W * 0.92f), Ui.dp(480));
            FrameLayout hero = new FrameLayout(m);
            Img.ArtView photo = new Img.ArtView(m, 0);
            photo.placeholderIcon = Icons.ARTIST;
            photo.setUrl(Spotify.image(item.raw, 640));
            hero.addView(photo, new FrameLayout.LayoutParams(W, H));
            photo.setTag("artist_photo");
            hero.addView(new Shade(m, 0, 0.45f), new FrameLayout.LayoutParams(W, H));
            TextView name = Ui.text(m, item.title, 36, Ui.heavy, 0xFFFFFFFF);
            name.setTag("artist_name");
            name.setSingleLine(false);
            name.setMaxLines(2);
            FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(W - Ui.dp(110), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            nl.setMargins(Ui.dp(20), 0, 0, Ui.dp(22));
            hero.addView(name, nl);
            FrameLayout play = new FrameLayout(m);
            play.setBackground(Ui.round(Ui.ACCENT, 100));
            play.setElevation(Ui.dpf(6));
            play.addView(new Icons.IconView(m, Icons.PLAY_SMALL, 24, 0xFFFFFFFF), new FrameLayout.LayoutParams(Ui.dp(56), Ui.dp(56)));
            FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(Ui.dp(56), Ui.dp(56), Gravity.BOTTOM | Gravity.END);
            pl.setMargins(0, 0, Ui.dp(20), Ui.dp(20));
            hero.addView(play, pl);
            play.setOnClickListener(v -> playAt(0, false));
            Ui.press(play, Ui.PRESS_ICON);
            content.addView(hero, new LinearLayout.LayoutParams(W, H));

            LinearLayout row = new LinearLayout(m);
            row.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), 0);
            row.addView(pillButton(m, Icons.SHUFFLE, m.getString(R.string.shuffle), false, v -> playAt(0, true)), new LinearLayout.LayoutParams(0, Ui.dp(44), 1f));
            row.addView(new View(m), new LinearLayout.LayoutParams(Ui.dp(10), 1));
            row.addView(makeFollowButton(m), new LinearLayout.LayoutParams(0, Ui.dp(44), 1f));
            content.addView(row, Widgets.MW);

            topSlot = slot();
            topSlot.addView(Widgets.section(m, m.getString(R.string.popular_songs)));
            list = slot();
            list.addView(Widgets.spinner(m, 120));
            initArtistDiscog();
            loadArtistEvents(slot());
            relatedSlot = slot();
            aboutSlot = slot();
            loadArtistTracks();
        }

        /** Sets up the 4 horizontal 9.5.7 release slots (album / single / appears_on / compilation) and starts loading. */
        private void initArtistDiscog() {
            final int gen = ++discogGen;
            synchronized (discogLock) {
                discogBuckets.clear();
                for (int i = 0; i < 4; i++) discogBuckets.add(new LinkedHashMap<>());
            }
            discogSlots = new LinearLayout[]{slot(), slot(), slot(), slot()};
            discogStatusSlot = slot();
            discogStatusSlot.addView(Widgets.spinner(main, 64));
            loadAllArtistGroups(gen);
        }

        /** Siren's web-player path for the artist's real top songs, related artists and "About" (null: no id). */
        static String overviewPath(String artistId) {
            return artistId == null || !artistId.matches("[A-Za-z0-9]{22}") ? null : "/artists/" + artistId + "/overview";
        }

        private void loadArtistTracks() {
            final int gen = discogGen;
            Spotify.IO.execute(() -> {
                // (user 2026-12-02 "아티스트 페이지" pick: the real top songs, as Spotify ranks them, come from the web
                // player's profile; a fresh saved one shows at once, else the search below shows first and they replace it)
                final String ovPath = overviewPath(item.id);
                JSONObject ov0 = ovPath == null ? null : Spotify.callWeb(ovPath, false);
                if (ov0 != null && ov0.optJSONArray("tracks") != null && ov0.optJSONArray("tracks").length() > 0) {
                    Spotify.MAIN.post(() -> {
                        if (gen != discogGen) return;
                        showTopTracks(items(ov0.optJSONArray("tracks")));
                        showArtistExtras(ov0);
                    });
                    return;
                }
                // /artists/{id}/top-tracks was removed in Spotify's Feb 2026 dev-mode update -> go straight to 1 cached search!
                JSONArray trArr = new JSONArray();
                String wantId = item.id == null ? "" : item.id;
                String wantName = normArtistName(item.title);
                try {
                    String q = "/search?type=track&limit=10&q=" + Spotify.enc("artist:\"" + item.title + "\"");
                    JSONObject t = Spotify.callCached(q).optJSONObject("tracks");
                    JSONArray a = t == null ? null : t.optJSONArray("items");
                    if (a != null) {
                        for (int i = 0; i < a.length(); i++) {
                            JSONObject tr = a.optJSONObject(i);
                            if (tr != null) trArr.put(tr);
                        }
                    }
                } catch (Exception ignored) {}
                // Fallback for artists whose localized/punctuation name doesn't match quoted artist:"..."
                if (trArr.length() == 0 && item.title != null && !item.title.trim().isEmpty()) {
                    try {
                        String q2 = "/search?type=track&limit=10&q=" + Spotify.enc(item.title);
                        JSONObject t2 = Spotify.callCached(q2).optJSONObject("tracks");
                        JSONArray a2 = t2 == null ? null : t2.optJSONArray("items");
                        if (a2 != null) {
                            for (int i = 0; i < a2.length(); i++) {
                                JSONObject tr = a2.optJSONObject(i);
                                if (tr != null && artistMatchRank(tr.optJSONArray("artists"), wantId, wantName) > 0) trArr.put(tr);
                            }
                        }
                    } catch (Exception ignored) {}
                }
                // Immediately seed release rails from these proven tracks (0 extra API calls!) so albums appear the
                // instant Popular Songs appear, even if /artists/{id}/albums or /search?type=album is 403/429!
                if (trArr.length() > 0 && mergeTracksIntoDiscog(gen, trArr, true)) {
                    Spotify.MAIN.post(() -> renderDiscogBuckets(gen));
                }
                final JSONArray ft = trArr;
                Spotify.MAIN.post(() -> showTopTracks(items(ft)));
                if (ovPath == null) return;
                JSONObject ov = ov0 != null ? ov0 : Spotify.callWeb(ovPath, true);
                if (ov == null) return;
                Spotify.MAIN.post(() -> {
                    if (gen != discogGen || !isAttachedToWindow()) return;
                    JSONArray top = ov.optJSONArray("tracks");
                    if (top != null && top.length() > 0) showTopTracks(items(top));
                    showArtistExtras(ov);
                });
            });
        }

        /** "Fans also like" and "About" from the web player's profile answer ({@link #overviewPath}). */
        private void showArtistExtras(JSONObject ov) {
            if (ov == null || relatedSlot == null || aboutSlot == null) return;
            MainActivity m = main;
            relatedSlot.removeAllViews();
            List<Widgets.Item> rel = items(ov.optJSONArray("artists"));
            if (!rel.isEmpty()) {
                relatedSlot.addView(Widgets.section(m, m.getString(R.string.artist_related)));
                LinearLayout row = Widgets.rail(relatedSlot, 10);
                int size = Widgets.squareDp();
                for (Widgets.Item x : rel) Widgets.addToRail(row, Widgets.squareCard(m, x, size, v -> m.openItem(x)), Ui.dp(size));
            }
            aboutSlot.removeAllViews();
            JSONObject about = ov.optJSONObject("about");
            if (about == null || about.length() == 0) return;
            java.text.NumberFormat nf = java.text.NumberFormat.getIntegerInstance();
            LinearLayout card = new LinearLayout(m);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(Ui.dp(18), Ui.dp(16), Ui.dp(18), Ui.dp(16));
            card.setBackground(Ui.round(Ui.card(), 26));
            if (about.optLong("monthly_listeners", 0) > 0) {
                TextView ml = Ui.text(m, m.getString(R.string.artist_monthly, nf.format(about.optLong("monthly_listeners"))), 17, Ui.bold, Ui.text());
                card.addView(ml, Widgets.MW);
            }
            StringBuilder line = new StringBuilder();
            if (about.optLong("followers", 0) > 0) line.append(m.getString(R.string.artist_followers, nf.format(about.optLong("followers"))));
            if (about.optInt("world_rank", 0) > 0) {
                if (line.length() > 0) line.append(" · ");
                line.append(m.getString(R.string.artist_world_rank, about.optInt("world_rank")));
            }
            if (line.length() > 0) {
                TextView st = Ui.text(m, line.toString(), 13, Ui.regular, Ui.text2());
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                sl.topMargin = Ui.dp(2);
                card.addView(st, sl);
            }
            String bio = about.optString("biography", "");
            if (!bio.isEmpty()) {
                // (Spotify's own HTML: links to other artists and albums; shown as plain text, four lines until tapped)
                String plain = android.text.Html.fromHtml(bio, 0).toString().trim();
                TextView bt = Ui.text(m, plain, 14, Ui.regular, Ui.text());
                bt.setSingleLine(false);
                bt.setMaxLines(4);
                bt.setEllipsize(android.text.TextUtils.TruncateAt.END);
                bt.setLineSpacing(0, 1.15f);
                bt.setOnClickListener(v -> bt.setMaxLines(bt.getMaxLines() == 4 ? Integer.MAX_VALUE : 4));
                LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bl.topMargin = Ui.dp(12);
                card.addView(bt, bl);
            }
            JSONArray cities = about.optJSONArray("top_cities");
            if (cities != null && cities.length() > 0) {
                TextView ch = Ui.text(m, m.getString(R.string.artist_cities), 14, Ui.semibold, Ui.text());
                LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hl.topMargin = Ui.dp(14);
                card.addView(ch, hl);
                for (int i = 0; i < Math.min(5, cities.length()); i++) {
                    JSONObject c = cities.optJSONObject(i);
                    if (c == null) continue;
                    LinearLayout r = new LinearLayout(m);
                    r.setGravity(Gravity.CENTER_VERTICAL);
                    r.setPadding(0, Ui.dp(6), 0, 0);
                    String where = c.optString("city") + (c.optString("country").isEmpty() ? "" : ", " + c.optString("country"));
                    r.addView(Ui.text(m, where, 13.5f, Ui.regular, Ui.text()), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    r.addView(Ui.text(m, m.getString(R.string.artist_city_listeners, nf.format(c.optLong("listeners"))), 13, Ui.regular, Ui.text2()));
                    card.addView(r, Widgets.MW);
                }
            }
            if (card.getChildCount() == 0) return;
            aboutSlot.addView(Widgets.section(m, m.getString(R.string.artist_about)));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cl.leftMargin = cl.rightMargin = Ui.dp(16);
            aboutSlot.addView(card, cl);
        }

        /** Top 5 rows, with a "show all" row that expands in place. */
        private void showTopTracks(List<Widgets.Item> l) {
            list.removeAllViews();
            tracks.clear();
            tracks.addAll(l);
            if (l.isEmpty()) { topSlot.setVisibility(GONE); list.setVisibility(GONE); return; }
            int shown = Math.min(5, l.size());
            for (int i = 0; i < l.size(); i++) {
                final int idx = i;
                Widgets.Item it = l.get(i);
                View r = Widgets.trackRow(main, it, 0, v -> playAt(idx, false), v -> main.trackMenu(it, v));
                if (i >= shown) r.setVisibility(GONE);
                list.addView(r, Widgets.MW);
            }
            if (l.size() > shown) {
                TextView more = Ui.text(main, main.getString(R.string.show_all), 15, Ui.semibold, Ui.ACCENT);
                more.setPadding(Ui.dp(20), Ui.dp(10), Ui.dp(20), Ui.dp(10));
                more.setOnClickListener(v -> {
                    for (int i = 0; i < list.getChildCount(); i++) list.getChildAt(i).setVisibility(VISIBLE);
                    more.setVisibility(GONE);
                });
                list.addView(more, Widgets.MW);
            }
        }

        /**
         * 9.5.7 horizontal rail UI with clean per-group paced loading (now that SpotifyWeb SDK eliminates /me/player polling!):
         *   0) Instant 0-call seed from loadArtistTracks()
         *   1) Per-group GET /artists/{id}/albums?include_groups=<g>&limit=10 (album: up to 20, single: up to 30,
         *      appears_on: 10, compilation: 10), paced by Spotify.paceRequest(), aborting immediately on 403/404/429
         *   2) Free-text album search (/search?type=album&q=<name>) fallback when direct endpoint is blocked
         *   3) Second page of track search (offset=10) if still sparse
         */
        private void loadAllArtistGroups(int gen) {
            Spotify.IO.execute(() -> {
                String wantId = item.id == null ? "" : item.id;
                String wantName = normArtistName(item.title);
                String mkt = (Spotify.country != null && Spotify.country.length() == 2) ? ("&market=" + Spotify.enc(Spotify.country)) : "";
                StringBuilder errLog = new StringBuilder();
                boolean rateLimited = false;
                boolean directWorked = false;
                String workingMkt = "";

                // Step 0 (2026-12-02, "QUOTA_EXCEEDED (30573s)" on Vaundy's page with three releases): the artist's own albums
                // already in saved answers (library, played and top songs, searches), at once and without asking Spotify
                if (!wantId.isEmpty()) {
                    boolean changed = false;
                    for (JSONObject al : Spotify.albumsInCache(wantId)) if (putDiscog(gen, classifyBucket(al, false), al)) changed = true;
                    if (changed) Spotify.MAIN.post(() -> renderDiscogBuckets(gen));
                }

                // Step 1: Compact per-group /artists/{id}/albums (album up to 20, single up to 20, appears_on+compilation combined into 1 call;
                // stops immediately on 403/404/429 and serves instant 0-call hits from 30-min disk cache on revisits!)
                if (!wantId.isEmpty()) {
                    // (user 2026-12-01 "아티스트 들어가면 앨범만 보여주고 싱글 ep 안나오는데": each release now goes to its rail by
                    // what Spotify says it is (album_group, else album_type), not by the group asked for; one walk over the
                    // artist's own albums and singles, page by page to the end (up to 100), then what they appear on)
                    String[] groups = {"album,single", "appears_on,compilation"};
                    int[] maxOffsets = {100, 20};
                    int[] forcedBuckets = {-1, -2};
                    boolean stopDirect = false;
                    for (int gi = 0; gi < groups.length && !stopDirect; gi++) {
                        for (int off = 0; off < maxOffsets[gi] && !stopDirect; off += 10) {
                            JSONObject o = null;
                            try {
                                o = Spotify.callCached("/artists/" + wantId + "/albums?include_groups=" + groups[gi] + "&limit=10&offset=" + off + workingMkt);
                            } catch (Spotify.ApiError ae) {
                                if (ae.code == 429) rateLimited = true;
                                if (errLog.length() == 0) {
                                    errLog.append(ae.code == 429 && !Spotify.lastRateReason.isEmpty() ? Spotify.lastRateReason : ("albums " + ae.code));
                                }
                                stopDirect = true;
                                break;
                            } catch (Exception ignored) {
                                if (errLog.length() == 0) errLog.append("albums net");
                                stopDirect = true;
                                break;
                            }
                            JSONArray a = o == null ? null : o.optJSONArray("items");
                            if ((a == null || a.length() == 0) && gi == 0 && off == 0 && workingMkt.isEmpty() && !mkt.isEmpty()) {
                                try {
                                    JSONObject p2 = Spotify.callCached("/artists/" + wantId + "/albums?include_groups=album,single&limit=10&offset=0" + mkt);
                                    JSONArray a2 = p2 == null ? null : p2.optJSONArray("items");
                                    if (a2 != null && a2.length() > 0) {
                                        o = p2;
                                        a = a2;
                                        workingMkt = mkt;
                                    }
                                } catch (Spotify.ApiError ae2) {
                                    if (ae2.code == 429) rateLimited = true;
                                    stopDirect = true;
                                    break;
                                } catch (Exception ignored) {}
                            }
                            if (a == null || a.length() == 0) break;
                            directWorked = true;
                            if (mergeAlbumsIntoDiscog(gen, a, forcedBuckets[gi], wantId, wantName)) {
                                Spotify.MAIN.post(() -> renderDiscogBuckets(gen));
                            }
                            String next = o.optString("next", null);
                            if (next == null || "null".equals(next)) break;
                        }
                    }
                }

                // Step 2: Free-text album search: when the direct endpoint failed, and to top up a short list (user 2026-12-01
                // "앨범이라도 돔투어 앨범이 있어야 하는데": the direct list can come back short of the artist's releases)
                boolean topUp = directWorked && discogCount(gen) < 24;
                if (!rateLimited && !Spotify.isRateLimited() && (!directWorked || topUp) && item.title != null && !item.title.trim().isEmpty()) {
                    String q = topUp ? "artist:\"" + item.title.trim() + "\"" : item.title;
                    for (int off = 0; off < (topUp ? 20 : 10) && !rateLimited; off += 10) {
                        try {
                            JSONObject s = Spotify.callCached("/search?type=album&limit=10&offset=" + off + "&q=" + Spotify.enc(q));
                            JSONObject albObj = s == null ? null : s.optJSONObject("albums");
                            JSONArray a = albObj == null ? null : albObj.optJSONArray("items");
                            if (a == null || a.length() == 0) break;
                            boolean changed = false;
                            for (int i = 0; i < a.length(); i++) {
                                JSONObject al = a.optJSONObject(i);
                                if (al == null) continue;
                                int rank = artistMatchRank(al.optJSONArray("artists"), wantId, wantName);
                                if (rank == 0) continue;
                                int bucket = classifyBucket(al, rank == 2);
                                if (putDiscog(gen, bucket, al)) changed = true;
                            }
                            if (changed) Spotify.MAIN.post(() -> renderDiscogBuckets(gen));
                            if (a.length() < 10) break;
                        } catch (Spotify.ApiError ae) {
                            if (ae.code == 429) rateLimited = true;
                            if (errLog.length() > 0) errLog.append(" · ");
                            errLog.append(ae.code == 429 && !Spotify.lastRateReason.isEmpty() ? Spotify.lastRateReason : ("search " + ae.code));
                            break;
                        } catch (Exception ignored) { break; }
                    }
                }

                // Step 3: Second page of track search to catch more releases when direct album endpoint is blocked
                if (!rateLimited && !directWorked && discogCount(gen) < 8 && item.title != null && !item.title.trim().isEmpty()) {
                    try {
                        JSONObject s = Spotify.callCached("/search?type=track&limit=10&offset=10&q=" + Spotify.enc("artist:\"" + item.title + "\""));
                        JSONObject trObj = s == null ? null : s.optJSONObject("tracks");
                        JSONArray a = trObj == null ? null : trObj.optJSONArray("items");
                        if (a != null && a.length() > 0 && mergeTracksIntoDiscog(gen, a, false)) {
                            Spotify.MAIN.post(() -> renderDiscogBuckets(gen));
                        }
                    } catch (Exception ignored) {}
                }

                final boolean partialFail = rateLimited || (!directWorked && errLog.length() > 0);
                final String errSummary = errLog.length() > 0 ? errLog.toString() : "empty";
                Spotify.MAIN.post(() -> finishDiscog(gen, partialFail, errSummary));
            });
        }

        private int discogCount(int gen) {
            synchronized (discogLock) {
                if (gen != discogGen || discogBuckets.size() < 4) return 0;
                int n = 0;
                for (LinkedHashMap<String, JSONObject> b : discogBuckets) n += b.size();
                return n;
            }
        }

        private boolean putDiscog(int gen, int bucket, JSONObject al) {
            if (al == null || bucket < 0 || bucket >= 4) return false;
            String id = al.optString("id", "");
            String uri = al.optString("uri", "");
            if (id.isEmpty() && uri.startsWith("spotify:album:")) id = uri.substring("spotify:album:".length());
            String name = al.optString("name", "").trim();
            if (id.isEmpty() || name.isEmpty()) return false;
            String key = name.toLowerCase(java.util.Locale.ROOT);
            synchronized (discogLock) {
                if (gen != discogGen || discogBuckets.size() < 4) return false;
                // Avoid placing the exact same release in two different rails (prefer album/single over appears_on)
                for (int bi = 0; bi < 4; bi++) {
                    if (bi == bucket) continue;
                    if (discogBuckets.get(bi).containsKey(key)) {
                        if (bi < bucket) return false;
                        discogBuckets.get(bi).remove(key);
                    }
                }
                LinkedHashMap<String, JSONObject> map = discogBuckets.get(bucket);
                if (map.containsKey(key)) return false;
                map.put(key, al);
                return true;
            }
        }

        private boolean mergeAlbumsIntoDiscog(int gen, JSONArray arr, int forcedBucket, String wantId, String wantName) {
            boolean changed = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject al = arr.optJSONObject(i);
                if (al == null) continue;
                int bucket = forcedBucket;
                if (bucket < 0) {
                    // (-1: the artist's own releases; -2: the ones they appear on)
                    boolean appearsGroup = bucket == -2;
                    String grp = al.optString("album_group", "").toLowerCase(java.util.Locale.ROOT);
                    if ("album".equals(grp)) bucket = 0;
                    else if ("single".equals(grp)) bucket = 1;
                    else if ("appears_on".equals(grp)) bucket = 2;
                    else if ("compilation".equals(grp)) bucket = 3;
                    else {
                        int rank = artistMatchRank(al.optJSONArray("artists"), wantId, wantName);
                        bucket = classifyBucket(al, rank == 2 || (appearsGroup && rank != 1));
                    }
                }
                if (putDiscog(gen, bucket, al)) changed = true;
            }
            return changed;
        }

        private boolean mergeTracksIntoDiscog(int gen, JSONArray trArr, boolean trustArtist) {
            boolean changed = false;
            String wantId = item.id == null ? "" : item.id;
            String wantName = normArtistName(item.title);
            for (int i = 0; i < trArr.length(); i++) {
                JSONObject tr = trArr.optJSONObject(i);
                if (tr == null) continue;
                JSONObject al = tr.optJSONObject("album");
                if (al == null) continue;
                JSONArray alArtists = al.optJSONArray("artists");
                int arRank = artistMatchRank(alArtists, wantId, wantName);
                int trRank = artistMatchRank(tr.optJSONArray("artists"), wantId, wantName);
                if (!trustArtist && arRank == 0 && trRank == 0) continue;
                boolean isAppears = (arRank == 2) || (arRank == 0 && trRank > 0 && alArtists != null && alArtists.length() > 0);
                int bucket = classifyBucket(al, isAppears);
                if (putDiscog(gen, bucket, al)) changed = true;
            }
            return changed;
        }

        /** The discography's filter chip: 0 all, 1 albums, 2 singles and EPs, 3 compilations. */
        private int discogFilter;

        /**
         * (user 2026-12-01 "디스코 그래피로 합쳐") the artist's own releases (albums with live albums, singles and EPs,
         * compilations) are one "Discography" rail, newest first, with chips to narrow it, as Spotify's; what the artist
         * appears on stays a rail of its own.
         */
        private void renderDiscogBuckets(int gen) {
            if (gen != discogGen || discogSlots == null || discogSlots.length < 4) return;
            JSONArray[] snaps = new JSONArray[4];
            int total = 0;
            synchronized (discogLock) {
                if (gen != discogGen || discogBuckets.size() < 4) return;
                for (int bi = 0; bi < 4; bi++) {
                    JSONArray a = new JSONArray();
                    for (JSONObject o : discogBuckets.get(bi).values()) a.put(o);
                    snaps[bi] = a;
                    total += a.length();
                }
            }
            if (total > 0 && discogStatusSlot != null) discogStatusSlot.removeAllViews();
            List<Widgets.Item> own = new ArrayList<>();
            java.util.Map<Widgets.Item, Integer> kind = new java.util.IdentityHashMap<>();
            int[] counts = new int[4];
            for (int bi : new int[]{0, 1, 3}) {
                List<Widgets.Item> l = items(snaps[bi]);
                counts[bi] = l.size();
                for (Widgets.Item x : l) { kind.put(x, bi); own.add(x); }
            }
            newestFirst(own);
            renderDiscography(discogSlots[0], own, kind, counts);
            discogSlots[1].removeAllViews();
            discogSlots[3].removeAllViews();
            List<Widgets.Item> appears = items(snaps[2]);
            newestFirst(appears);
            render957Rail(discogSlots[2], main.getString(R.string.appears_on), appears);
        }

        private static void newestFirst(List<Widgets.Item> l) {
            // (YYYY-MM-DD compares as text)
            java.util.Collections.sort(l, (a, b) -> {
                String da = a.raw == null ? "" : a.raw.optString("release_date", "");
                String db = b.raw == null ? "" : b.raw.optString("release_date", "");
                return db.compareTo(da);
            });
        }

        private void renderDiscography(LinearLayout slot, List<Widgets.Item> all, java.util.Map<Widgets.Item, Integer> kind, int[] counts) {
            if (all.isEmpty()) return;
            int f = discogFilter;
            if (f != 0 && counts[f == 1 ? 0 : f == 2 ? 1 : 3] == 0) f = discogFilter = 0;
            List<Widgets.Item> l = new ArrayList<>();
            int want = f == 1 ? 0 : f == 2 ? 1 : 3;
            for (Widgets.Item x : all) if (f == 0 || kind.get(x) == want) l.add(x);
            StringBuilder sig = new StringBuilder("f").append(f).append('|');
            for (Widgets.Item x : all) sig.append(x.id).append(kind.get(x)).append('|');
            String s = sig.toString();
            if (s.equals(slot.getTag())) return;
            boolean animate = slot.getChildCount() == 0;
            slot.setTag(s);
            slot.removeAllViews();
            slot.addView(Widgets.section(main, main.getString(R.string.discography) + "  " + all.size()));
            // (the chips: all, and each kind there is)
            LinearLayout chips = Widgets.rail(slot, 8);
            int[] labels = {R.string.discog_all, R.string.albums, R.string.singles_eps, R.string.compilations};
            int[] n = {all.size(), counts[0], counts[1], counts[3]};
            for (int ci = 0; ci < 4; ci++) {
                if (ci > 0 && n[ci] == 0) continue;
                final int pick = ci;
                boolean on = ci == f;
                TextView chip = Ui.text(main, main.getString(labels[ci]), 13.5f, Ui.medium, on ? 0xFFFFFFFF : Ui.text());
                chip.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
                chip.setBackground(Widgets.chipBg(on ? Ui.ACCENT : Ui.chip()));
                chip.setSelected(on);
                chip.setOnClickListener(v -> {
                    if (discogFilter == pick) return;
                    discogFilter = pick;
                    renderDiscography(slot, all, kind, counts);
                });
                Ui.press(chip, Ui.PRESS_BUTTON);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.rightMargin = Ui.dp(8);
                chips.addView(chip, clp);
            }
            ((View) chips.getParent()).setPadding(0, 0, 0, Ui.dp(8));
            LinearLayout row = Widgets.rail(slot, 10);
            int size = Widgets.squareDp();
            // (user 2026-12-02 "디스코 그래피 볼때 무한 옆 스크롤 이상함. 펼쳐보기 추가": the rail holds the newest few;
            // "Show all" opens the whole list as a grid)
            for (int i = 0; i < Math.min(RAIL_MAX, l.size()); i++) {
                Widgets.Item x = l.get(i);
                labelRelease(main, x, kind.get(x), f == 0);
                Widgets.addToRail(row, Widgets.squareCard(main, x, size, v -> main.openItem(x)), Ui.dp(size), animate);
            }
            if (l.size() > RAIL_MAX) {
                final int from = f;
                slot.addView(showAllRow(main, l.size(), v -> main.push(new ReleasesPage(main,
                        item.title + " · " + main.getString(R.string.discography), all, kind, counts, from))), Widgets.MW);
            }
        }

        /** Releases a rail shows before "Show all". */
        static final int RAIL_MAX = 10;

        /** The accent "Show all  N" row under a rail (the popular songs' "Show all" style). */
        static View showAllRow(MainActivity m, int n, View.OnClickListener click) {
            TextView more = Ui.text(m, m.getString(R.string.show_all) + "  " + n, 15, Ui.semibold, Ui.ACCENT);
            more.setPadding(Ui.dp(22), Ui.dp(12), Ui.dp(22), Ui.dp(4));
            more.setOnClickListener(click);
            return more;
        }

        /**
         * A release card's type, uri and line under it: the year and, with {@code withKind}, what it is (Spotify's "2023 ·
         * Single"). {@code k}: 0 album, 1 single / EP, 2 appears on (year only), 3 compilation.
         */
        static void labelRelease(Context c, Widgets.Item x, int k, boolean withKind) {
            if (x.type == null || x.type.isEmpty()) x.type = "album";
            if ((x.uri == null || x.uri.isEmpty()) && x.id != null && !x.id.isEmpty()) x.uri = "spotify:album:" + x.id;
            String date = x.raw == null ? "" : x.raw.optString("release_date", "");
            String year = date.length() >= 4 ? date.substring(0, 4) : "";
            String what = k == 1 ? c.getString(x.raw != null && x.raw.optInt("total_tracks", 1) > 3 ? R.string.discog_ep : R.string.discog_single)
                    : k == 3 ? c.getString(R.string.compilations) : c.getString(R.string.discog_album);
            x.subtitle = withKind && k != 2 && !year.isEmpty() ? year + " · " + what : year;
            x.count = -1;
        }

        private void finishDiscog(int gen, boolean partialFail, String errSummary) {
            if (gen != discogGen) return;
            renderDiscogBuckets(gen);
            if (discogStatusSlot == null) return;
            discogStatusSlot.removeAllViews();
            int count = discogCount(gen);
            if (count > 0 && !partialFail) return;
            // (2026-12-02: no raw "QUOTA_EXCEEDED (30573s)" on the page; while Spotify asks the app to wait it says so)
            boolean waiting = Spotify.isRateLimited();
            int msgRes = waiting ? R.string.artist_releases_waiting : count > 0 ? R.string.artist_releases_partial : R.string.artist_releases_retry;
            TextView retry = Ui.text(main, main.getString(msgRes), 13, Ui.medium, count > 0 ? Ui.ACCENT : Ui.text2());
            retry.setSingleLine(false);
            retry.setPadding(Ui.dp(20), Ui.dp(10), Ui.dp(20), Ui.dp(10));
            retry.setBackground(Widgets.ripple());
            retry.setOnClickListener(v -> {
                // (Spotify's wait is kept: asking early only makes it longer; what is saved shows meanwhile)
                if (Spotify.isRateLimited()) { Player.toast(R.string.artist_releases_waiting); return; }
                if (discogStatusSlot != null) {
                    discogStatusSlot.removeAllViews();
                    discogStatusSlot.addView(Widgets.spinner(main, 64));
                }
                loadAllArtistGroups(discogGen);
                if (tracks.isEmpty()) loadArtistTracks();
            });
            discogStatusSlot.addView(retry, Widgets.MW);
        }

        private static String normArtistName(String s) {
            if (s == null) return "";
            return s.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ");
        }

        /** Returns 1 if primary artist matches, 2 if featured/secondary artist matches, 0 if no match. */
        private static int artistMatchRank(JSONArray artists, String wantId, String wantName) {
            if (artists == null) return 0;
            String wantCompact = wantName.replaceAll("[\\s\\p{Punct}]+", "");
            for (int i = 0; i < artists.length(); i++) {
                JSONObject ar = artists.optJSONObject(i);
                if (ar == null) continue;
                String id = ar.optString("id", "");
                String nm = normArtistName(ar.optString("name", ""));
                boolean match = (!wantId.isEmpty() && wantId.equals(id))
                        || (!wantName.isEmpty() && wantName.equals(nm))
                        || (!wantCompact.isEmpty() && wantCompact.length() >= 3 && wantCompact.equals(nm.replaceAll("[\\s\\p{Punct}]+", "")));
                if (match) return i == 0 ? 1 : 2;
            }
            return 0;
        }

        private static int classifyBucket(JSONObject al, boolean isAppearsOn) {
            if (isAppearsOn) return 2;
            String tp = al.optString("album_type", "album").toLowerCase(java.util.Locale.ROOT);
            if ("single".equals(tp)) return 1;
            if ("compilation".equals(tp)) return 3;
            return 0;
        }

        private void render957Rail(LinearLayout slot, String title, List<Widgets.Item> l) {
            if (l.isEmpty()) return;
            StringBuilder sig = new StringBuilder();
            for (Widgets.Item x : l) sig.append(x.id).append('|');
            String s = sig.toString();
            if (s.equals(slot.getTag())) return;
            boolean animate = slot.getChildCount() == 0;
            slot.setTag(s);
            slot.removeAllViews();
            slot.addView(Widgets.section(main, title + "  " + l.size()));
            LinearLayout row = Widgets.rail(slot, 10);
            int size = Widgets.squareDp();
            for (int i = 0; i < Math.min(RAIL_MAX, l.size()); i++) {
                Widgets.Item x = l.get(i);
                labelRelease(main, x, 2, false);
                Widgets.addToRail(row, Widgets.squareCard(main, x, size, v -> main.openItem(x)), Ui.dp(size), animate);
            }
            if (l.size() > RAIL_MAX)
                slot.addView(showAllRow(main, l.size(), v -> main.push(new ReleasesPage(main, item.title + " · " + title, l, null, null, 0))), Widgets.MW);
        }
        /** Songs in this album / playlist for "Playing from" (-1: not known). */
        private int sourceCount() {
            JSONObject r = item.raw;
            if (r != null) {
                int n = r.optInt("total_tracks", -1);
                if (n > 0) return n;
                JSONObject t = r.optJSONObject("tracks");
                if (t != null && t.optInt("total", -1) > 0) return t.optInt("total");
            }
            return -1;
        }

        private void playAt(int idx, boolean shuffle) {
            // "Playing from" this page (not whatever played before, nor the tapped song)
            String srcTitle = item.title;
            final String srcArt = item.image;
            int srcCount = "artist".equals(item.type) ? -1 : sourceCount();
            if (shuffle && !tracks.isEmpty()) {
                main.shuffleList(tracks);
                Player.setSource(Player.playingSourceUri, srcTitle, srcCount); Player.playingSourceArt = srcArt;
                return;
            }
            if (shuffle) {
                Spotify.sendPlay("PUT", "/me/player/shuffle?state=true", null, null);
                Player.shuffle = true;
            }
            String ctxUri = (item.uri != null && !item.uri.isEmpty())
                    ? item.uri
                    : ("spotify:" + (isAlbumItem() ? "album" : item.type) + ":" + item.id);
            Widgets.Item first = tracks.isEmpty() ? null : tracks.get(Math.min(idx, tracks.size() - 1));
            Player.Track preview = first == null ? null : Player.Track.from(first.raw);
            if ("artist".equals(item.type)) {
                if (!tracks.isEmpty()) main.playList(tracks, idx, null, srcTitle, -1);
                else { Player.setSource(ctxUri, srcTitle, -1); Player.playingSourceArt = srcArt; Player.playContext(ctxUri, null, null); }
                return;
            }
            // Build a clean playable URI window so if Spotify rejects context_uri / offset.uri, playback seamlessly falls back to uris!
            List<String> fallbackUris = new ArrayList<>();
            int fallbackPos = 0;
            if (!tracks.isEmpty()) {
                int from = Math.max(0, idx - 15), to = Math.min(tracks.size(), idx + 50);
                for (int i = from; i < to; i++) {
                    Widgets.Item it = tracks.get(i);
                    String u = it == null ? null : it.uri;
                    if (u == null || !(u.startsWith("spotify:track:") || u.startsWith("spotify:episode:") || u.startsWith("spotify:chapter:"))) continue;
                    if (i == idx) fallbackPos = fallbackUris.size();
                    fallbackUris.add(u);
                }
            }
            String offUri = (shuffle || first == null) ? null : first.uri;
            Player.setSource(ctxUri, srcTitle, srcCount); Player.playingSourceArt = srcArt;
            Player.playContext(ctxUri, offUri, shuffle ? null : preview, fallbackUris.isEmpty() ? null : fallbackUris, fallbackPos);
        }

        @Override void onScrolled(int y) {}

        void openMenu(android.graphics.RectF anchor) {
            List<GlassMenu.Entry> e = new ArrayList<>();
            if ("artist".equals(item.type)) {
                e.add(new GlassMenu.Entry(main.getString(following ? R.string.following : R.string.follow),
                        following ? Icons.HEART_FILL : Icons.HEART, following, this::toggleFollow));
                // (user 2026-12-02 pick: the artist's radio, SpotifyRadio)
                if (item.uri != null && item.uri.startsWith("spotify:artist:"))
                    e.add(new GlassMenu.Entry(main.getString(R.string.radio_artist), Icons.INFINITY, false,
                            () -> SpotifyRadio.start(main, item.uri, item.title, item.title)));
            } else if ("playlist".equals(item.type)) {
                e.add(new GlassMenu.Entry(main.getString(R.string.pl_edit), Icons.APPEARANCE, false, () -> {
                    String curDesc = item.raw == null ? "" : item.raw.optString("description", "");
                    main.editPlaylistDialog(item.id, item.title, curDesc, item.image, (newName, newDesc) -> {
                        item.title = newName;
                        title = newName;
                        if (item.raw != null) {
                            try { item.raw.put("name", newName).put("description", newDesc); } catch (Exception ignored) {}
                        }
                        main.syncHeader();
                        refreshPlaylistHeader();
                    });
                }));
                e.add(new GlassMenu.Entry(main.getString(R.string.pl_cover_change), Icons.ALBUM, false, () ->
                        main.pickPlaylistCover(uri -> Spotify.uploadPlaylistImage(main, item.id, uri, new Spotify.Cb() {
                            @Override public void ok(JSONObject r) {
                                Player.toast(R.string.pl_cover_updated);
                                refreshPlaylistHeader();
                            }
                            @Override public void err(int c, String m) {
                                Player.toast(c == 401 || c == 403 ? R.string.pl_cover_relogin : R.string.pl_cover_failed);
                            }
                        }))));
            }
            if (!"artist".equals(item.type) && !tracks.isEmpty()) {
                // (the whole album or playlist into a shared playlist)
                e.add(new GlassMenu.Entry(main.getString(R.string.upl_add_all), Icons.LIST, false, () -> {
                    List<UnifiedPlaylist.Entry> es = new ArrayList<>();
                    boolean album = "album".equals(item.type);
                    for (Widgets.Item t : tracks) {
                        UnifiedPlaylist.Entry x = UnifiedPlaylist.Entry.fromItem(t);
                        if (x == null) continue;
                        // (an album's songs come without the album's picture and name)
                        if (x.art.isEmpty() && item.image != null) x.art = item.image;
                        if (album && x.album.isEmpty() && item.title != null) x.album = item.title;
                        if (album && x.albumUri.isEmpty() && item.uri != null) x.albumUri = item.uri;
                        es.add(x);
                    }
                    main.addToUnifiedPlaylistDialog(es);
                }));
            }
            e.add(new GlassMenu.Entry(main.getString(R.string.open_in_spotify), Icons.LINK, false, () -> Player.openInSpotify(item.uri)));
            if (LyricsCard.webUrl(item.uri) != null) e.add(new GlassMenu.Entry(main.getString(R.string.share), Icons.LINK, false, () -> LyricsCard.shareLink(main, item.uri, item.title, item.subtitle)));
            e.add(new GlassMenu.Entry(main.getString(R.string.shuffle), Icons.SHUFFLE, false, () -> playAt(0, true)));
            GlassMenu.bottomSheet(main, item.title, item.subtitle, item.image, e);
        }

        private void refreshPlaylistHeader() {
            Spotify.get("/playlists/" + item.id, new Spotify.Cb() {
                @Override public void ok(JSONObject o) {
                    if (o != null) {
                        item.raw = o;
                        String newImg = Spotify.image(o, 640);
                        if (newImg != null && !newImg.isEmpty()) item.image = newImg;
                    }
                    rebuild();
                }
                @Override public void err(int c, String m) { rebuild(); }
            });
        }
    }

    // ------------------------------------------------------------------ Recap (Spotify + Local)
    /**
     * An artist's whole discography (or what they appear on) as a grid, newest first, with the discography's chips (user
     * 2026-12-02 "디스코 그래피 볼때 무한 옆 스크롤 이상함. 펼쳐보기 추가"). {@code kind} null: no chips.
     */
    static final class ReleasesPage extends Page {
        private final List<Widgets.Item> all;
        private final java.util.Map<Widgets.Item, Integer> kind;
        private final int[] counts;
        private int filter;
        private LinearLayout chipsSlot, grid;

        ReleasesPage(MainActivity m, String title, List<Widgets.Item> all, java.util.Map<Widgets.Item, Integer> kind, int[] counts, int filter) {
            super(m, title, true);
            back = true;
            headerIcons = new int[0];
            this.all = new ArrayList<>(all);
            this.kind = kind;
            this.counts = counts;
            this.filter = filter;
        }

        @Override void build() {
            chipsSlot = slot();
            grid = slot();
            render();
        }

        /** The chips (all, albums, singles and EPs, compilations: each kind there is) and the grid for the chosen one. */
        private void render() {
            MainActivity m = main;
            chipsSlot.removeAllViews();
            grid.removeAllViews();
            int want = filter == 1 ? 0 : filter == 2 ? 1 : 3;
            if (kind != null && counts != null) {
                LinearLayout chips = Widgets.rail(chipsSlot, 8);
                int[] labels = {R.string.discog_all, R.string.albums, R.string.singles_eps, R.string.compilations};
                int[] n = {all.size(), counts[0], counts[1], counts[3]};
                for (int ci = 0; ci < 4; ci++) {
                    if (ci > 0 && n[ci] == 0) continue;
                    final int pick = ci;
                    boolean on = ci == filter;
                    TextView chip = Ui.text(m, m.getString(labels[ci]), 13.5f, Ui.medium, on ? 0xFFFFFFFF : Ui.text());
                    chip.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
                    chip.setBackground(Widgets.chipBg(on ? Ui.ACCENT : Ui.chip()));
                    chip.setSelected(on);
                    chip.setOnClickListener(v -> { if (filter != pick) { filter = pick; render(); } });
                    Ui.press(chip, Ui.PRESS_BUTTON);
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    clp.rightMargin = Ui.dp(8);
                    chips.addView(chip, clp);
                }
                ((View) chips.getParent()).setPadding(0, Ui.dp(4), 0, Ui.dp(12));
            }
            List<Widgets.Item> l = new ArrayList<>();
            for (Widgets.Item x : all) {
                int k = kind == null ? 2 : kind.get(x);
                if (kind == null || filter == 0 || k == want) l.add(x);
            }
            int gap = Ui.dp(12);
            int avail = Widgets.contentW(m) - Ui.dp(40);
            int cell = Ui.dp(Widgets.squareDp());
            int cols = Math.max(2, Math.min(8, (avail + gap) / (cell + gap)));
            int cellDp = (int) ((avail - gap * (cols - 1)) / (float) cols / Ui.density);
            LinearLayout r = null;
            for (int i = 0; i < l.size(); i++) {
                Widgets.Item x = l.get(i);
                DetailPage.labelRelease(m, x, kind == null ? 2 : kind.get(x), kind != null && filter == 0);
                if (i % cols == 0) {
                    r = new LinearLayout(m);
                    LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rl.setMargins(Ui.dp(20), 0, Ui.dp(20), Ui.dp(16));
                    grid.addView(r, rl);
                }
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(Ui.dp(cellDp), ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i % cols < cols - 1) cl.rightMargin = gap;
                r.addView(Widgets.squareCard(m, x, cellDp, v -> m.openItem(x)), cl);
            }
        }
    }

    static final class RecapPage extends Page {
        private int sourceMode; // 0 = Spotify, 2 = Local
        private int periodIdx = 2; // Default: 2 = 전체 기간 (All time / long_term)
        private LinearLayout body;
        private int req;

        RecapPage(MainActivity m, boolean localFirst) {
            this(m, localFirst ? 2 : (Spotify.loggedIn() ? 0 : 2));
        }

        RecapPage(MainActivity m, int initialMode) {
            super(m, m.getString(R.string.recap_title), true);
            this.sourceMode = initialMode >= 1 ? 2 : 0;
            back = true;
            headerIcons = new int[0];
        }

        @Override void build() {
            MainActivity m = main;
            // Source switcher pills: Spotify / Local
            LinearLayout srcRow = new LinearLayout(m);
            srcRow.setOrientation(LinearLayout.HORIZONTAL);
            srcRow.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(16), Ui.dp(8));
            srcRow.addView(segPill(m, "Spotify", sourceMode == 0, v -> { sourceMode = 0; rebuild(); }),
                    new LinearLayout.LayoutParams(0, Ui.dp(38), 1f));
            srcRow.addView(new View(m), new LinearLayout.LayoutParams(Ui.dp(6), 1));
            srcRow.addView(segPill(m, m.getString(R.string.recap_local), sourceMode == 2, v -> { sourceMode = 2; rebuild(); }),
                    new LinearLayout.LayoutParams(0, Ui.dp(38), 1f));
            content.addView(srcRow, Widgets.MW);

            String[] periods = sourceMode != 0
                    ? new String[]{m.getString(R.string.recap_month), m.getString(R.string.recap_year), m.getString(R.string.recap_all)}
                    : new String[]{m.getString(R.string.chart_short), m.getString(R.string.chart_medium), m.getString(R.string.chart_long)};
            Widgets.Chips pChips = new Widgets.Chips(m, periods, idx -> { periodIdx = idx; load(); });
            pChips.set(periodIdx, false);
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pl.bottomMargin = Ui.dp(10);
            content.addView(pChips, pl);

            body = new LinearLayout(m);
            body.setOrientation(LinearLayout.VERTICAL);
            content.addView(body, Widgets.MW);
            load();
        }

        private static TextView segPill(Context c, String label, boolean sel, View.OnClickListener click) {
            TextView tv = Ui.text(c, label, 13f, sel ? Ui.bold : Ui.medium, sel ? 0xFFFFFFFF : Ui.text());
            tv.setGravity(Gravity.CENTER);
            tv.setBackground(Widgets.chipBg(sel ? Ui.ACCENT : Ui.chip()));
            tv.setOnClickListener(click);
            Ui.press(tv, Ui.PRESS_BUTTON);
            return tv;
        }

        private void load() {
            final int my = ++req;
            MainActivity m = main;
            body.removeAllViews();
            if (sourceMode == 2) {
                String p = periodIdx == 0 ? "month" : (periodIdx == 1 ? "year" : "all");
                renderOnDeviceRecap(m, p);
                return;
            }

            // Spotify Recap mode
            if (!Spotify.loggedIn()) {
                connectPrompt(this, body);
                return;
            }
            body.addView(Widgets.spinner(m, 180));
            String range = periodIdx == 0 ? "short_term" : (periodIdx == 1 ? "medium_term" : "long_term");
            Spotify.IO.execute(() -> {
                JSONObject trObj = null, arObj = null, plObj = null;
                try { trObj = Spotify.callCached("/me/top/tracks?limit=20&time_range=" + range); } catch (Exception ignored) {}
                try { arObj = Spotify.callCached("/me/top/artists?limit=15&time_range=" + range); } catch (Exception ignored) {}
                // (the library's playlist list, the same saved answer the library uses: no extra request when it is fresh)
                try { plObj = Spotify.callCached("/me/playlists?limit=50"); } catch (Exception ignored) {}
                final List<Widgets.Item> topT = items(trObj == null ? null : trObj.optJSONArray("items"));
                final List<Widgets.Item> topA = items(arObj == null ? null : arObj.optJSONArray("items"));
                final List<Widgets.Item> offPls = spotifyRecapPlaylists(plObj);
                Spotify.MAIN.post(() -> {
                    if (my != req) return;
                    body.removeAllViews();
                    // (Wrapped's season: the same card as Home's, first, so Recap opens Wrapped too)
                    if (Wrapped.inSeason()) body.addView(Wrapped.card(m), Widgets.MW);
                    if (topT.isEmpty() && topA.isEmpty() && offPls.isEmpty()) {
                        body.addView(Widgets.messageCard(m, Icons.RECAP, m.getString(R.string.recap_empty), null, null));
                        return;
                    }
                    String topArtist = topA.isEmpty() ? "" : topA.get(0).title;
                    String periodLabel = periodIdx == 0 ? m.getString(R.string.chart_short) : (periodIdx == 1 ? m.getString(R.string.chart_medium) : m.getString(R.string.chart_long));
                    body.addView(heroCard(m, m.getString(R.string.recap_spotify), periodLabel, m.getString(R.string.n_tracks, topT.size()), topArtist));
                    // (Prism 9.5 A1A4: Spotify's own Wrapped / Your Top Songs / On Repeat playlists, when in the library)
                    if (!offPls.isEmpty()) {
                        body.addView(Widgets.section(m, m.getString(R.string.recap_official_playlists)));
                        LinearLayout row = Widgets.rail(body, 10);
                        int sz = Widgets.squareDp();
                        for (Widgets.Item pl : offPls) Widgets.addToRail(row, Widgets.squareCard(m, pl, sz, v -> m.openItem(pl)), Ui.dp(sz));
                    }
                    // (Prism 9.5 A1A4: top artists as a ranked list, numbered like the top tracks)
                    if (!topA.isEmpty()) {
                        body.addView(Widgets.section(m, m.getString(R.string.recap_top_artists)));
                        LinearLayout aCard = rankedCard(m);
                        for (int i = 0; i < topA.size(); i++) {
                            Widgets.Item x = topA.get(i);
                            aCard.addView(Widgets.rankedArtistRow(m, x, i + 1, v -> m.openItem(x)), Widgets.MW);
                        }
                        body.addView(aCard, rankedCardParams());
                    }
                    if (!topT.isEmpty()) {
                        body.addView(Widgets.section(m, m.getString(R.string.recap_top_tracks)));
                        LinearLayout card = new LinearLayout(m);
                        card.setOrientation(LinearLayout.VERTICAL);
                        card.setBackground(Ui.round(Ui.card(), Ui.cardRadius()));
                        card.setClipToOutline(true);
                        for (int i = 0; i < topT.size(); i++) {
                            final int idx = i;
                            card.addView(Widgets.trackRow(m, topT.get(i), i + 1, v -> m.playList(topT, idx, null), v -> m.trackMenu(topT.get(idx), v)), Widgets.MW);
                        }
                        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        clp.leftMargin = clp.rightMargin = Ui.dp(16);
                        body.addView(card, clp);
                    }
                });
            });
        }

        /** The card the ranked lists sit in (the top tracks' card). */
        private static LinearLayout rankedCard(Context c) {
            LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.round(Ui.card(), Ui.cardRadius()));
            card.setClipToOutline(true);
            return card;
        }

        private static LinearLayout.LayoutParams rankedCardParams() {
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = clp.rightMargin = Ui.dp(16);
            return clp;
        }

        /**
         * Spotify's own recap playlists in the user's library (owner "spotify"): Wrapped, Your Top Songs, On Repeat,
         * Repeat Rewind, Best of (from Prism 9.5 A1A4, names in English and Korean).
         */
        static List<Widgets.Item> spotifyRecapPlaylists(JSONObject plsObj) {
            List<Widgets.Item> out = new ArrayList<>();
            JSONArray arr = plsObj == null ? null : plsObj.optJSONArray("items");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                JSONObject own = o.optJSONObject("owner");
                String oid = own != null ? own.optString("id", "") : "";
                String name = o.optString("name", "");
                String low = name.toLowerCase(Locale.US);
                if (!"spotify".equalsIgnoreCase(oid)) continue;
                if (low.contains("top songs") || low.contains("wrapped") || low.contains("on repeat") || low.contains("repeat rewind")
                        || low.contains("best of") || name.contains("인기곡") || name.contains("리캡") || name.contains("랩드")
                        || name.contains("반복 재생") || name.contains("リピート") || name.contains("トップソング")) {
                    Widgets.Item it = new Widgets.Item();
                    it.type = "playlist";
                    it.id = o.optString("id");
                    it.uri = o.optString("uri");
                    it.title = name;
                    it.subtitle = "Spotify";
                    it.image = Spotify.image(o, 300);
                    it.raw = o;
                    out.add(it);
                }
            }
            return out;
        }

        private void renderOnDeviceRecap(MainActivity m, String p) {
            Recap.Summary s = Recap.localSummary(m, p);
            if (s.totalPlays == 0) {
                body.addView(Widgets.messageCard(m, Icons.RECAP, m.getString(R.string.recap_empty), null, null));
                return;
            }
            String statTime = s.totalMs >= 3600_000L
                    ? m.getString(R.string.recap_hours, s.totalMs / 3600_000f)
                    : m.getString(R.string.recap_mins, Math.max(1, (int) (s.totalMs / 60_000L)));
            String topAr = s.topArtists.isEmpty() ? "" : s.topArtists.get(0).name;
            body.addView(heroCard(m, m.getString(R.string.recap_local),
                    statTime, m.getString(R.string.recap_plays, s.totalPlays), topAr));

            if (!s.topArtists.isEmpty()) {
                body.addView(Widgets.section(m, m.getString(R.string.recap_top_artists)));
                LinearLayout aCard = rankedCard(m);
                for (int i = 0; i < Math.min(15, s.topArtists.size()); i++) {
                    Recap.Entry ar = s.topArtists.get(i);
                    Widgets.Item it = new Widgets.Item();
                    it.type = "lartist";
                    it.title = ar.name;
                    it.subtitle = m.getString(R.string.recap_plays, ar.plays);
                    it.image = ar.art;
                    aCard.addView(Widgets.rankedArtistRow(m, it, i + 1, v -> {
                        String uri = "lartist:" + ar.name;
                        if (!LocalMusic.tracksFor(uri).isEmpty()) { m.openUri(uri, ar.name); return; }
                        m.onSearch();
                        m.onQuery(ar.name, true);
                    }), Widgets.MW);
                }
                body.addView(aCard, rankedCardParams());
            }
            if (!s.topTracks.isEmpty()) {
                body.addView(Widgets.section(m, m.getString(R.string.recap_top_tracks)));
                List<Widgets.Item> playItems = new ArrayList<>();
                for (Recap.Entry e : s.topTracks) {
                    Player.Track tr = new Player.Track();
                    tr.id = e.id; tr.uri = e.uri; tr.name = e.name; tr.artist = e.artist; tr.album = e.album;
                    tr.art = e.art; tr.artSmall = e.art; tr.duration = e.durationMs;
                    Widgets.Item it = new Widgets.Item();
                    it.type = "ltrack";
                    it.id = e.id; it.uri = e.uri; it.title = e.name;
                    it.subtitle = e.artist + " · " + m.getString(R.string.recap_plays, e.plays);
                    it.image = e.art; it.track = tr;
                    playItems.add(it);
                }
                LinearLayout card = new LinearLayout(m);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackground(Ui.round(Ui.card(), Ui.cardRadius()));
                card.setClipToOutline(true);
                for (int i = 0; i < Math.min(15, playItems.size()); i++) {
                    final int idx = i;
                    Widgets.Item it = playItems.get(i);
                    card.addView(Widgets.trackRow(m, it, i + 1, v -> m.playList(playItems, idx, null),
                            v -> m.trackMenu(it, v)), Widgets.MW);
                }
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.leftMargin = clp.rightMargin = Ui.dp(16);
                body.addView(card, clp);
            }
            if (!s.topAlbums.isEmpty()) {
                body.addView(Widgets.section(m, m.getString(R.string.recap_top_albums)));
                LinearLayout row = Widgets.rail(body, 10);
                int sz = Widgets.squareDp();
                for (int i = 0; i < Math.min(10, s.topAlbums.size()); i++) {
                    Recap.Entry al = s.topAlbums.get(i);
                    Widgets.Item it = new Widgets.Item();
                    it.type = "album";
                    it.title = al.name;
                    it.subtitle = al.artist + " · " + m.getString(R.string.recap_plays, al.plays);
                    it.image = al.art;
                    Widgets.addToRail(row, Widgets.squareCard(m, it, sz, v -> {
                        for (Widgets.Item g : localGroups(true)) {
                            if (al.name != null && al.name.equalsIgnoreCase(g.title)) { m.openItem(g); return; }
                        }
                        m.onSearch();
                        m.onQuery(al.name, true);
                    }), Ui.dp(sz));
                }
            }
        }

        private static View heroCard(Context c, String kicker, String bigStat, String subStat, String topArtist) {
            final float radDp = 24f;
            final int accent = Ui.ACCENT;
            LinearLayout box = new LinearLayout(c) {
                private final RectF r = new RectF();
                private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                private final Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
                { setWillNotDraw(false); st.setStyle(Paint.Style.STROKE); }
                @Override protected void onDraw(Canvas cv) {
                    float w = getWidth(), h = getHeight();
                    if (w <= 0 || h <= 0) return;
                    r.set(0, 0, w, h);
                    float rad = Ui.dpf(radDp);
                    p.setShader(null);
                    p.setColor(Ui.card());
                    cv.drawRoundRect(r, rad, rad, p);
                    // a soft accent wash over the card (no loud gradient)
                    p.setShader(new LinearGradient(0, 0, w * 0.85f, h,
                            new int[]{Ui.alpha(accent, Ui.dark ? 0.24f : 0.12f), Ui.alpha(accent, Ui.dark ? 0.06f : 0.02f)},
                            null, Shader.TileMode.CLAMP));
                    cv.drawRoundRect(r, rad, rad, p);
                    p.setShader(null);
                    st.setStrokeWidth(Math.max(1f, Ui.dpf(0.95f)));
                    st.setColor(Ui.dark ? 0x2EFFFFFF : 0x1A000000);
                    float half = st.getStrokeWidth() * 0.5f;
                    r.inset(half, half);
                    cv.drawRoundRect(r, Math.max(0f, rad - half), Math.max(0f, rad - half), st);
                }
            };
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(Ui.dp(20), Ui.dp(18), Ui.dp(20), Ui.dp(18));
            box.setElevation(Ui.dpf(Ui.dark ? 0f : 1.5f));
            box.addView(Ui.text(c, kicker, 12.5f, Ui.semibold, accent), Widgets.MW);
            TextView big = Ui.text(c, bigStat, 25f, Ui.heavy, Ui.text());
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bl.topMargin = Ui.dp(4);
            box.addView(big, bl);
            String line2 = topArtist != null && !topArtist.isEmpty() ? (subStat + " · #1 " + topArtist) : subStat;
            TextView sub = Ui.text(c, line2, 13.5f, Ui.medium, Ui.text2());
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.topMargin = Ui.dp(6);
            box.addView(sub, sl);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(Ui.dp(16), Ui.dp(4), Ui.dp(16), Ui.dp(8));
            box.setLayoutParams(lp);
            return box;
        }
    }

    // ------------------------------------------------------------------ Search
    static final class SearchPage extends Page {
        private static final String PREF_HISTORY = "search_history_v1";
        private LinearLayout suggestSlot;
        private LinearLayout results;
        private String pending = "";
        private int req, sugReq;
        private final Runnable run = this::doSearch;
        private final Runnable runSug = this::doSuggestions;

        SearchPage(MainActivity m) {
            super(m, m.getString(R.string.search), true);
            headerIcons = new int[0];
        }

        @Override void build() {
            suggestSlot = slot();
            results = slot();
            showBrowse();
        }

        private List<String> getHistory() {
            String raw = MainActivity.prefs(main).getString(PREF_HISTORY, "");
            List<String> out = new ArrayList<>();
            if (!raw.isEmpty()) {
                for (String s : raw.split("\n")) {
                    String t = s.trim();
                    if (!t.isEmpty() && !out.contains(t)) out.add(t);
                }
            }
            return out;
        }

        private void pushHistory(String q) {
            if (q == null || q.trim().isEmpty()) return;
            String clean = q.trim().replace("\n", " ");
            List<String> h = getHistory();
            h.remove(clean);
            h.add(0, clean);
            while (h.size() > 10) h.remove(h.size() - 1);
            MainActivity.prefs(main).edit().putString(PREF_HISTORY, String.join("\n", h)).apply();
        }

        private void showBrowse() {
            MainActivity m = main;
            suggestSlot.removeAllViews();
            results.removeAllViews();
            List<String> hist = getHistory();
            if (!hist.isEmpty()) {
                LinearLayout hRow = new LinearLayout(m);
                hRow.setOrientation(LinearLayout.HORIZONTAL);
                hRow.setGravity(Gravity.CENTER_VERTICAL);
                TextView sec = Widgets.section(m, m.getString(R.string.search_recent));
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                slp.setMargins(Ui.dp(18), Ui.dp(20), Ui.dp(8), Ui.dp(10));
                hRow.addView(sec, slp);
                TextView clr = Ui.text(m, m.getString(R.string.search_clear), 13, Ui.semibold, Ui.ACCENT);
                clr.setPadding(Ui.dp(16), Ui.dp(18), Ui.dp(18), Ui.dp(8));
                clr.setOnClickListener(v -> { MainActivity.prefs(m).edit().remove(PREF_HISTORY).apply(); showBrowse(); });
                hRow.addView(clr);
                results.addView(hRow, Widgets.MW);
                LinearLayout chipRail = Widgets.rail(results, 8);
                for (String term : hist) {
                    TextView chip = Ui.text(m, term, 13.5f, Ui.medium, Ui.text());
                    chip.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
                    chip.setBackground(Widgets.chipBg(Ui.chip()));
                    chip.setOnClickListener(v -> pickSuggestion(term));
                    Ui.press(chip, Ui.PRESS_BUTTON);
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    clp.rightMargin = Ui.dp(8);
                    chipRail.addView(chip, clp);
                }
            }
            results.addView(Widgets.section(m, m.getString(R.string.browse_genres)));
            String[] g = m.getResources().getStringArray(R.array.genres);
            int[][] cols = {{0xFFFF375F, 0xFFFF9F0A}, {0xFF5E5CE6, 0xFFBF5AF2}, {0xFF30B0C7, 0xFF32D74B}, {0xFFFF9F0A, 0xFFFFD60A},
                    {0xFF0A84FF, 0xFF64D2FF}, {0xFFBF5AF2, 0xFFFF375F}, {0xFF8E8E93, 0xFF3A3A3C}, {0xFF34C759, 0xFF30D158},
                    {0xFFAC8E68, 0xFF5E4B3C}, {0xFF1C1C1E, 0xFF5E5CE6}, {0xFFFF6482, 0xFFFFB3C1}, {0xFF00C7BE, 0xFF0A84FF}};
            int avail = Widgets.contentW(m) - Ui.dp(32);
            int gcols = Math.max(2, Math.min(4, avail / Ui.dp(200)));
            int colW = (avail - Ui.dp(12) * (gcols - 1)) / gcols;
            LinearLayout grid = null;
            for (int i = 1; i < g.length; i++) {
                if ((i - 1) % gcols == 0) {
                    grid = new LinearLayout(m);
                    LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    gl.setMargins(Ui.dp(16), 0, Ui.dp(16), Ui.dp(12));
                    results.addView(grid, gl);
                }
                final String label = g[i];
                final String q = ExplorePage.QUERIES[i];
                FrameLayout tile = genreTile(m, label, cols[i % cols.length]);
                if (i < ExplorePage.GENRE_QUERY.length && !m.isLocalSource() && Spotify.loggedIn()) {
                    // the same search Explore's genre row makes, so after a visit there it costs no request
                    final android.widget.ImageView art = (android.widget.ImageView) tile.getChildAt(0);
                    Spotify.getQuick(genreSearchPath(ExplorePage.GENRE_QUERY[i]), new Spotify.Cb() {
                        @Override public void ok(JSONObject o) {
                            String u = genreArtUrl(o);
                            if (u != null) Img.load(u, b -> {
                                if (b == null || !art.isAttachedToWindow()) return;
                                art.setImageBitmap(b);
                                art.animate().alpha(1f).setDuration(220).start();
                            });
                        }
                    });
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(colW, Ui.dp(96));
                if ((i - 1) % gcols < gcols - 1) lp.rightMargin = Ui.dp(12);
                tile.setOnClickListener(v -> pickSuggestion(q));
                Ui.press(tile, Ui.PRESS_BUTTON);
                grid.addView(tile, lp);
            }
        }

        /**
         * A genre tile of the browse grid: its colours, its name at the bottom left and, tilted into the bottom right
         * corner, the cover of a song in that genre (user 2026-12-02 "장르 둘러보기 아트가 없네"). The cover (child 0)
         * fades in when it has loaded; until then, or with no Spotify, the tile is its colours and name as before.
         */
        static FrameLayout genreTile(Context c, String label, int[] col) {
            FrameLayout tile = new FrameLayout(c);
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{col[0], col[1]});
            gd.setCornerRadius(Ui.dpf(12));
            tile.setBackground(gd);
            tile.setClipToOutline(true);
            android.widget.ImageView art = new android.widget.ImageView(c);
            art.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            art.setBackground(Ui.round(0x33000000, 6));
            art.setClipToOutline(true);
            art.setRotation(GENRE_ART_TILT);
            art.setAlpha(0f);
            art.setElevation(Ui.dpf(4));
            int s = Ui.dp(GENRE_ART_DP);
            FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(s, s, Gravity.END | Gravity.BOTTOM);
            ap.rightMargin = -Ui.dp(10);
            ap.bottomMargin = -Ui.dp(8);
            tile.addView(art, ap);
            TextView name = Ui.text(c, label, 17, Ui.bold, 0xFFFFFFFF);
            name.setGravity(Gravity.BOTTOM | Gravity.START);
            name.setPadding(Ui.dp(14), 0, Ui.dp(GENRE_ART_DP - 4), Ui.dp(12));
            name.setShadowLayer(Ui.dpf(4), 0, Ui.dpf(1), 0x40000000);
            tile.addView(name, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return tile;
        }

        static final float GENRE_ART_TILT = 25f;
        static final int GENRE_ART_DP = 72;

        static String genreSearchPath(String q) {
            return "/search?type=track&limit=10&offset=0&q=" + Spotify.enc(q);
        }

        /** The first album cover among a track search's answer (null: none). */
        static String genreArtUrl(JSONObject o) {
            JSONObject tr = o == null ? null : o.optJSONObject("tracks");
            JSONArray items = tr == null ? null : tr.optJSONArray("items");
            for (int i = 0; items != null && i < items.length(); i++) {
                String u = Spotify.image(items.optJSONObject(i), 300);
                if (u != null && !u.isEmpty()) return u;
            }
            return null;
        }

        private void pickSuggestion(String q) {
            pushHistory(q);
            main.dock.field.setText(q);
            main.dock.field.setSelection(q.length());
            query(q, true);
        }

        /** Something is typed: the page shows results (or suggestions), not the browse grid. */
        boolean hasQuery() { return !pending.isEmpty(); }

        /** The text last submitted with Enter / a pick; suggestions stay closed until the text changes. */
        private String committed = null;

        void query(String q, boolean now) {
            String next = q == null ? "" : q.trim();
            // a text-change echo of what was just submitted (IME commit, setText) must not reopen suggestions
            if (!now && committed != null && committed.equals(next)) return;
            pending = next;
            removeCallbacks(run);
            removeCallbacks(runSug);
            if (pending.isEmpty()) { committed = null; req++; sugReq++; if (results != null) showBrowse(); return; }
            if (now) {
                committed = pending;
                pushHistory(pending);
                // 9.5.31: also invalidate the online suggestion request still in flight — when it came back
                // (same text) it redrew the suggestion box after Enter
                sugReq++;
                if (suggestSlot != null) suggestSlot.removeAllViews();
                post(run);
            } else {
                committed = null;
                postDelayed(runSug, 120);
                postDelayed(run, 420);
            }
        }

        /** Live recommended search terms (local library matches + recent matches + remote suggest API). */
        private void doSuggestions() {
            final int my = ++sugReq;
            final String q = pending;
            if (q.isEmpty() || suggestSlot == null) return;
            List<String> instant = new ArrayList<>();
            String low = q.toLowerCase(Locale.ROOT);
            for (String h : getHistory()) {
                if (h.toLowerCase(Locale.ROOT).contains(low) && !instant.contains(h)) instant.add(h);
                if (instant.size() >= 3) break;
            }
            for (Player.Track t : LocalMusic.songs) {
                if (t.name.toLowerCase(Locale.ROOT).contains(low) && !instant.contains(t.name)) instant.add(t.name);
                else if (t.artist.toLowerCase(Locale.ROOT).contains(low) && !instant.contains(t.artist)) instant.add(t.artist);
                if (instant.size() >= 5) break;
            }
            renderSuggestions(instant);
            SearchSuggest.fetch(q, remote -> {
                if (my != sugReq || !q.equals(pending) || q.equals(committed)) return;
                List<String> merged = new ArrayList<>(instant);
                for (String r : remote) {
                    if (!merged.contains(r)) merged.add(r);
                    if (merged.size() >= 7) break;
                }
                renderSuggestions(merged);
            });
        }

        private void renderSuggestions(List<String> list) {
            if (suggestSlot == null) return;
            suggestSlot.removeAllViews();
            if (list == null || list.isEmpty()) return;
            MainActivity m = main;
            // (user 2026-12-01, "추천검색어때문에 노래 찾아진것도 안뜨는데": a tall list of up to seven terms pushed the
            // songs found below the screen; the terms are one row of chips above the results now)
            LinearLayout chipRail = Widgets.rail(suggestSlot, 8);
            ((View) chipRail.getParent()).setPadding(0, Ui.dp(10), 0, Ui.dp(4));
            for (String term : list) {
                LinearLayout chip = new LinearLayout(m);
                chip.setGravity(Gravity.CENTER_VERTICAL);
                chip.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(14), Ui.dp(8));
                chip.setBackground(Widgets.chipBg(Ui.chip()));
                chip.addView(new Icons.IconView(m, Icons.SEARCH, 13, Ui.text2()), new LinearLayout.LayoutParams(Ui.dp(16), Ui.dp(16)));
                TextView tv = Ui.text(m, term, 13.5f, Ui.medium, Ui.text());
                tv.setSingleLine(true);
                tv.setMaxWidth(Ui.dp(220));
                tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                tv.setPadding(Ui.dp(6), 0, 0, 0);
                chip.addView(tv);
                chip.setContentDescription(m.getString(R.string.search_suggestions) + ": " + term);
                chip.setOnClickListener(v -> pickSuggestion(term));
                Ui.press(chip, Ui.PRESS_BUTTON);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.rightMargin = Ui.dp(8);
                chipRail.addView(chip, clp);
            }
        }

        private void doSearch() {
            final int my = ++req;
            final String q = pending;
            MainActivity m = main;
            results.removeAllViews();
            if (m.isLocalSource()) {
                List<Widgets.Item> tr = localSearch(q);
                if (tr.isEmpty()) { results.addView(Widgets.caption(m, m.getString(R.string.no_results))); return; }
                results.addView(Widgets.section(m, m.getString(R.string.songs)));
                for (int i = 0; i < Math.min(100, tr.size()); i++) {
                    final int idx = i;
                    results.addView(Widgets.trackRow(m, tr.get(i), 0, v -> m.playList(tr, idx, null), null), Widgets.MW);
                }
                return;
            }
            if (m.isAppleSource()) { ApplePages.search(this, results, q, () -> my == req); return; }
            results.addView(Widgets.spinner(m, 160));
            // (user 2026-12-02 "검색에서 팟캐스트·에피소드·오디오북" pick: the same one request finds them too)
            Spotify.get(SEARCH_PATH + Spotify.enc(q), new Spotify.Cb() {
                @Override public void ok(JSONObject o) {
                    if (my != req) return;
                    results.removeAllViews();
                    List<Widgets.Item> tr = items(sub(o, "tracks"));
                    List<Widgets.Item> ar = items(sub(o, "artists"));
                    List<Widgets.Item> al = items(sub(o, "albums"));
                    List<Widgets.Item> pl = items(sub(o, "playlists"));
                    List<Widgets.Item> sh = items(sub(o, "shows"));
                    List<Widgets.Item> ep = items(sub(o, "episodes"));
                    List<Widgets.Item> ab = items(sub(o, "audiobooks"));
                    if (tr.isEmpty() && ar.isEmpty() && al.isEmpty() && pl.isEmpty() && sh.isEmpty() && ep.isEmpty() && ab.isEmpty()) {
                        results.addView(Widgets.caption(m, m.getString(R.string.no_results)));
                        return;
                    }
                    if (!tr.isEmpty()) {
                        results.addView(Widgets.section(m, m.getString(R.string.songs)));
                        for (int i = 0; i < tr.size(); i++) {
                            final int idx = i;
                            results.addView(Widgets.trackRow(m, tr.get(i), 0, v -> m.playList(tr, idx, null), v -> m.trackMenu(tr.get(idx), v)), Widgets.MW);
                        }
                    }
                    rail(R.string.artists, ar);
                    rail(R.string.albums, al);
                    rail(R.string.playlists, pl);
                    rail(R.string.lib_shows, sh);
                    if (!ep.isEmpty()) {
                        results.addView(Widgets.section(m, m.getString(R.string.search_episodes)));
                        for (int i = 0; i < Math.min(5, ep.size()); i++) {
                            final Widgets.Item it = ep.get(i);
                            results.addView(Widgets.trackRow(m, it, 0, v -> m.openItem(it), v -> m.trackMenu(it, v)), Widgets.MW);
                        }
                    }
                    rail(R.string.lib_audiobooks, ab);
                }
                @Override public void err(int c, String e) {
                    if (my != req) return;
                    results.removeAllViews();
                    if (!Spotify.loggedIn()) { results.addView(Widgets.caption(m, m.getString(R.string.login_needed))); return; }
                    // (user 2026-12-01: "hero" gave "check the connection" while music played fine. Spotify's "wait" (429)
                    // is said as such and the search runs again by itself when the wait is over; any other refusal shows
                    // its code, so the next screenshot says what it was)
                    long wait = Spotify.cooldownUntil - System.currentTimeMillis();
                    if (c == 429 && wait > 0) {
                        results.addView(Widgets.caption(m, m.getString(R.string.search_rate_limited, (int) Math.ceil(wait / 1000.0))));
                        results.postDelayed(() -> { if (my == req && q.equals(pending) && isAttachedToWindow()) doSearch(); }, wait + 500);
                        return;
                    }
                    String why = c > 0 ? " (" + c + (e == null || e.isEmpty() || e.equals("null") ? "" : " " + e) + ")" : "";
                    results.addView(Widgets.caption(m, m.getString(R.string.load_failed) + why));
                }
            });
        }

        /** One search for every kind the page shows (Spotify allows up to 10 of each). */
        static final String SEARCH_PATH = "/search?type=track,artist,album,playlist,show,episode,audiobook&limit=8&q=";

        private JSONArray sub(JSONObject o, String k) {
            JSONObject x = o.optJSONObject(k);
            return x == null ? null : x.optJSONArray("items");
        }

        private void rail(int title, List<Widgets.Item> l) {
            if (l.isEmpty()) return;
            results.addView(Widgets.section(main, main.getString(title)));
            LinearLayout row = Widgets.rail(results, 10);
            for (Widgets.Item x : l) Widgets.addToRail(row, Widgets.squareCard(main, x, 120, v -> main.openItem(x)), Ui.dp(120));
        }
    }
}
