package com.oneuibook.prism;

import android.content.Context;
import android.graphics.RectF;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The back of the full-bleed player's cover (round 2, user item I): a tap on the cover turns it over to the playing song's
 * album. A header (thumbnail, album, artist, "year · type · genre", save and more) over the album's songs with the
 * playing one marked; a tap on a song plays the album from it. A tap on the thumbnail or on an empty part turns the cover
 * back. Spotify albums come through {@link Pages#loadAlbum} (the API allow-list, the cache and the rate limits apply) and
 * are kept for the 16 most recent albums; device albums come from the library's album grouping. White on the dark,
 * deeply blurred ground the player draws behind it, like the queue.
 */
final class AlbumBack extends FrameLayout {
    /** What the back shows for one album. */
    static final class Album {
        String uri, name, artist, artistUri, year, type, genre, image;
        int total = -1;
        boolean spotify;
        /** Spotify songs (with their track objects). */
        final List<Widgets.Item> items = new ArrayList<>();
        /** Device songs, in disc and track order. */
        final List<Player.Track> local = new ArrayList<>();
    }

    /** Spotify albums already looked up, by album uri (network only: device albums are read again each time). */
    static final android.util.LruCache<String, Album> CACHE = new android.util.LruCache<>(16);

    private final MainActivity main;
    private final NowPlaying np;
    final ScrollView scroll;
    private final LinearLayout body;
    /** The songs, or the spinner, or the message. */
    final LinearLayout rows;
    final Img.ArtView thumb;
    final TextView name, artist, meta;
    final Icons.IconView heart, more;
    /** The album asked for (its uri), the song it was asked for, and the album once known. */
    String boundUri;
    private String boundTrack;
    Album album;
    private boolean saved;
    private NowPlaying.QueueWaveView wave;

    AlbumBack(MainActivity m, NowPlaying np) {
        super(m);
        main = m;
        this.np = np;
        scroll = new ScrollView(m);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(Ui.dp(24));
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        addView(scroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        body = new LinearLayout(m);
        body.setOrientation(LinearLayout.VERTICAL);
        // an empty part of the back (between and under the songs) turns the cover back
        body.setOnClickListener(v -> np.flipBack(true));
        body.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        scroll.addView(body, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout head = new LinearLayout(m);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(24), 0, Ui.dp(14), Ui.dp(16));
        head.setOnClickListener(v -> np.flipBack(true));
        head.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        thumb = new Img.ArtView(m, 8);
        thumb.setContentDescription(m.getString(R.string.np_show_cover));
        thumb.setOnClickListener(v -> np.flipBack(true));
        head.addView(thumb, new LinearLayout.LayoutParams(Ui.dp(64), Ui.dp(64)));
        LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(14), 0, Ui.dp(6), 0);
        name = Ui.text(m, "", 20, Ui.bold, 0xFFFFFFFF);
        name.setSingleLine(false);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        artist = Ui.text(m, "", 15, Ui.regular, 0xB3FFFFFF);
        meta = Ui.text(m, "", 13, Ui.regular, 0x99FFFFFF);
        for (TextView t : new TextView[]{artist, meta}) { t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END); }
        col.addView(name, Widgets.MW);
        col.addView(artist, Widgets.MW);
        col.addView(meta, Widgets.MW);
        head.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        heart = new Icons.IconView(m, Icons.HEART, 23, 0xFFFFFFFF);
        heart.setContentDescription(m.getString(R.string.like));
        heart.setOnClickListener(v -> toggleSave());
        head.addView(heart, new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40)));
        more = new Icons.IconView(m, Icons.MORE, 23, 0xFFFFFFFF);
        more.setContentDescription(m.getString(R.string.more_actions));
        more.setOnClickListener(this::menu);
        head.addView(more, new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40)));
        for (View v : new View[]{heart, more}) Ui.press(v, Ui.PRESS_ICON);
        body.addView(head, Widgets.MW);
        rows = new LinearLayout(m);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(0, 0, 0, Ui.dp(24));
        body.addView(rows, Widgets.MW);
    }

    /** Room over the header: the status bar and the grabber (and, in the side panel, the expand button). */
    void setTopInset(int px) {
        if (body.getPaddingTop() != px) body.setPadding(0, px, 0, 0);
    }

    /**
     * Space kept free at the bottom (pixels): the list's scrolling area ends that much above the region's bottom, where
     * the live lyric line lies over a cover that runs under it (short cover screens).
     */
    void setBottomInset(int px) {
        LayoutParams lp = (LayoutParams) scroll.getLayoutParams();
        if (lp.bottomMargin == px) return;
        lp.bottomMargin = px;
        scroll.setLayoutParams(lp);
    }

    // ---------------------------------------------------------------- data
    /** Shows the album of {@code t}: at once when it is known (device music, a Spotify album looked up before), else a spinner first. */
    void bind(Player.Track t) {
        boundTrack = t == null ? null : t.id;
        String uri = t == null ? null : t.albumUri;
        boundUri = uri;
        album = null;
        saved = false;
        wave = null;
        rows.removeAllViews();
        scroll.scrollTo(0, 0);
        thumb.setUrl(t == null ? null : (t.artSmall != null ? t.artSmall : t.art));
        name.setText(t == null || t.album == null ? "" : t.album);
        artist.setText(t == null || t.artist == null ? "" : t.artist);
        meta.setText("");
        meta.setVisibility(GONE);
        heart.setVisibility(GONE);
        if (uri == null || uri.isEmpty()) { message(R.string.np_album_none); return; }
        if (uri.startsWith("lalbum")) { show(localAlbum(uri, t)); return; }
        if (!uri.startsWith("spotify:album:")) { message(R.string.np_album_none); return; }
        Album cached = CACHE.get(uri);
        if (cached != null) { show(cached); return; }
        rows.addView(Widgets.spinner(getContext(), 120));
        String id = uri.substring("spotify:album:".length());
        Pages.loadAlbum(id, t.album, uri, t.art, null, new Pages.AlbumCb() {
            @Override public void ok(JSONObject al, List<Widgets.Item> l) {
                Album a = spotifyAlbum(uri, al, l, t);
                CACHE.put(uri, a);
                if (stillFor(uri)) show(a);
            }
            @Override public void err(int code, String msg) {
                if (!stillFor(uri)) return;
                rows.removeAllViews();
                // (nothing found is "no album info"; the network or the rate limit failing is a failed load)
                message(code == 429 || code == 0 ? R.string.load_failed : R.string.np_album_none);
            }
        });
    }

    /** The answer is still wanted: the same album asked for, the same song playing. */
    private boolean stillFor(String uri) {
        Player.Track now = Player.track;
        return uri.equals(boundUri) && now != null && java.util.Objects.equals(now.id, boundTrack);
    }

    static Album localAlbum(String uri, Player.Track t) {
        Album a = new Album();
        a.uri = uri;
        a.local.addAll(LocalMusic.tracksFor(uri));
        final java.text.Collator col = java.text.Collator.getInstance();
        java.util.Collections.sort(a.local, (x, y) -> {
            if (x.disc != y.disc) return Integer.compare(x.disc, y.disc);
            int tx = x.trackNo == 0 ? Integer.MAX_VALUE : x.trackNo, ty = y.trackNo == 0 ? Integer.MAX_VALUE : y.trackNo;
            return tx != ty ? Integer.compare(tx, ty) : col.compare(x.name, y.name);
        });
        Player.Track f = a.local.isEmpty() ? t : a.local.get(0);
        a.name = f == null ? "" : f.albumGroup != null ? f.albumGroup : (f.album == null || f.album.isEmpty() ? f.name : f.album);
        a.artist = f == null ? "" : f.artist;
        a.artistUri = f == null ? null : f.artistUri;
        a.image = f == null ? null : f.art;
        a.total = a.local.size();
        return a;
    }

    Album spotifyAlbum(String uri, JSONObject al, List<Widgets.Item> l, Player.Track t) {
        Album a = new Album();
        a.spotify = true;
        a.uri = uri;
        a.items.addAll(l);
        a.name = al != null && !al.optString("name").isEmpty() ? al.optString("name") : t.album;
        String who = al == null ? "" : Spotify.artists(al);
        a.artist = who.isEmpty() ? t.artist : who;
        JSONArray ar = al == null ? null : al.optJSONArray("artists");
        a.artistUri = ar != null && ar.length() > 0 && ar.optJSONObject(0) != null ? ar.optJSONObject(0).optString("uri", null) : t.artistUri;
        String date = al == null ? "" : al.optString("release_date", "");
        a.year = date.length() >= 4 ? date.substring(0, 4) : null;
        String type = al == null ? "" : al.optString("album_type", "").toLowerCase(java.util.Locale.ROOT);
        Context c = getContext();
        a.type = "single".equals(type) ? c.getString(R.string.np_type_single) : "compilation".equals(type) ? c.getString(R.string.np_type_compilation)
                : "album".equals(type) ? c.getString(R.string.np_type_album) : null;
        JSONArray g = al == null ? null : al.optJSONArray("genres");
        a.genre = g != null && g.length() > 0 && !g.optString(0).isEmpty() ? g.optString(0) : null;
        String img = al == null ? null : Spotify.image(al, 300);
        a.image = img != null && !img.isEmpty() ? img : t.art;
        a.total = al == null ? -1 : al.optInt("total_tracks", -1);
        return a;
    }

    private void message(int res) {
        TextView m = Ui.text(getContext(), getContext().getString(res), 15, Ui.regular, 0x99FFFFFF);
        m.setSingleLine(false);
        m.setPadding(Ui.dp(24), Ui.dp(8), Ui.dp(24), Ui.dp(8));
        rows.addView(m, Widgets.MW);
    }

    private void show(Album a) {
        album = a;
        rows.removeAllViews();
        wave = null;
        name.setText(a.name == null ? "" : a.name);
        artist.setText(a.artist == null ? "" : a.artist);
        StringBuilder sb = new StringBuilder();
        for (String s : new String[]{a.year, a.type, a.genre}) {
            if (s == null || s.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" · ");
            sb.append(s);
        }
        meta.setText(sb.toString());
        meta.setVisibility(sb.length() > 0 ? VISIBLE : GONE);
        if (a.image != null) thumb.setUrl(a.image);
        heart.setVisibility(a.spotify ? VISIBLE : GONE);
        if (a.spotify) checkSaved(a.uri);
        Player.Track cur = Player.track;
        int n = a.spotify ? a.items.size() : a.local.size();
        if (n == 0) { message(R.string.np_album_none); return; }
        for (int i = 0; i < n; i++) {
            final int idx = i;
            if (a.spotify) {
                Widgets.Item it = a.items.get(i);
                JSONObject raw = it.raw;
                boolean isCur = cur != null && ((it.uri != null && it.uri.equals(cur.uri)) || (it.id != null && it.id.equals(cur.id)));
                String who = raw == null ? "" : Spotify.artists(raw);
                int no = raw == null ? 0 : raw.optInt("track_number", 0);
                long ms = raw == null ? 0 : raw.optLong("duration_ms", 0);
                rows.addView(row(no > 0 ? no : i + 1, it.title, who.equals(a.artist) ? "" : who, ms, isCur, () -> playSpotify(a, idx)));
            } else {
                Player.Track tr = a.local.get(i);
                boolean isCur = cur != null && java.util.Objects.equals(tr.id, cur.id);
                rows.addView(row(tr.trackNo, tr.name, tr.artist == null || tr.artist.equals(a.artist) ? "" : tr.artist, tr.duration, isCur, () -> playLocal(a, idx)));
            }
        }
    }

    /** A song row, in the queue's look: number (or, playing, the moving bars), title (and artist if not the album's), length. */
    private View row(int no, String title, String who, long ms, boolean current, Runnable play) {
        Context c = getContext();
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(14), Ui.dp(10));
        if (current) {
            wave = new NowPlaying.QueueWaveView(c);
            r.addView(wave, new LinearLayout.LayoutParams(Ui.dp(26), Ui.dp(26)));
        } else {
            TextView n = Ui.text(c, no > 0 ? String.valueOf(no) : "–", 14, Ui.medium, 0x80FFFFFF);
            n.setGravity(Gravity.CENTER);
            r.addView(n, new LinearLayout.LayoutParams(Ui.dp(26), Ui.dp(26)));
        }
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(12), 0, Ui.dp(8), 0);
        TextView t = Ui.text(c, title == null ? "" : title, 15, current ? Ui.bold : Ui.medium, current ? Ui.ACCENT : 0xFFFFFFFF);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t, Widgets.MW);
        if (who != null && !who.isEmpty()) {
            TextView w = Ui.text(c, who, 13, Ui.regular, 0x99FFFFFF);
            w.setSingleLine(true);
            w.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(w, Widgets.MW);
        }
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (ms > 0) {
            TextView len = Ui.text(c, Ui.time(ms), 13, Ui.medium, 0x80FFFFFF);
            len.setFontFeatureSettings("tnum");   // a column of lengths: one digit width
            r.addView(len);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Ui.dp(12), Ui.dp(1), Ui.dp(12), Ui.dp(1));
        r.setLayoutParams(lp);
        if (current) {
            android.graphics.drawable.GradientDrawable border = Ui.round(0x1FFFFFFF, 14);
            border.setStroke(Math.max(2, Ui.dp(1.5f)), Ui.alpha(Ui.ACCENT, 0.8f));
            r.setBackground(border);
        }
        NowPlaying.tapToPlay(r, current, play);
        return r;
    }

    /** The playing song's row follows play / pause. */
    void syncPlaying() {
        if (wave != null) wave.syncPlaying();
    }

    // ---------------------------------------------------------------- actions
    private void playSpotify(Album a, int idx) {
        Widgets.Item it = a.items.get(idx);
        Player.Track preview = it.raw != null ? Player.Track.from(it.raw) : null;
        // (the same as the album page: the album as the context, and a window of its songs if Spotify refuses the context)
        List<String> uris = new ArrayList<>();
        int pos = 0;
        for (int i = Math.max(0, idx - 15); i < Math.min(a.items.size(), idx + 50); i++) {
            String u = a.items.get(i).uri;
            if (u == null || !u.startsWith("spotify:track:")) continue;
            if (i == idx) pos = uris.size();
            uris.add(u);
        }
        np.flipBack(false);
        Player.setSource(a.uri, a.name, a.total > 0 ? a.total : a.items.size());
        Player.playContext(a.uri, it.uri, preview, uris.isEmpty() ? null : uris, pos);
    }

    private void playLocal(Album a, int idx) {
        // (the song changes: the cover is shown again at once)
        np.flipBack(false);
        LocalMusic.play(new ArrayList<>(a.local), idx, a.uri, a.name);
    }

    private void checkSaved(String uri) {
        Spotify.get("/me/library/contains?uris=" + Spotify.enc(uri), new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                JSONArray r = o == null ? null : o.optJSONArray("items");
                if (!uri.equals(boundUri) || r == null || r.length() == 0) return;
                saved = r.optBoolean(0, false);
                syncHeart();
            }
            @Override public void err(int c, String m) {}
        });
        syncHeart();
    }

    private void syncHeart() {
        heart.set(saved ? Icons.HEART_FILL : Icons.HEART, false);
        heart.setColor(saved ? Ui.ACCENT : 0xFFFFFFFF);
        heart.setContentDescription(getContext().getString(saved ? R.string.unlike : R.string.like));
    }

    /** Saves the album to (or removes it from) the library, through the same library endpoint as liking a song. */
    private void toggleSave() {
        Album a = album;
        if (a == null || !a.spotify) return;
        if (!Spotify.loggedIn() && Spotify.fixtures == null) { Player.toast(R.string.login_needed); return; }
        final boolean to = !saved;
        saved = to;
        syncHeart();
        Spotify.send(to ? "PUT" : "DELETE", "/me/library?uris=" + Spotify.enc(a.uri), null, new Spotify.Cb() {
            @Override public void ok(JSONObject o) {}
            @Override public void err(int c, String m) {
                if (!a.uri.equals(boundUri)) return;
                saved = !to;
                syncHeart();
                Player.toast(R.string.action_failed);
            }
        });
    }

    /** "…": go to the album or its artist, open it in Spotify. */
    private void menu(View v) {
        Context c = getContext();
        Album a = album;
        Player.Track t = Player.track;
        String uri = a != null ? a.uri : boundUri;
        String title = a != null ? a.name : (t == null ? null : t.album);
        String artistUri = a != null ? a.artistUri : (t == null ? null : t.artistUri);
        String who = a != null ? a.artist : (t == null ? null : t.artist);
        List<GlassMenu.Entry> e = new ArrayList<>();
        if (uri != null && !uri.isEmpty()) e.add(new GlassMenu.Entry(c.getString(R.string.go_album), Icons.ALBUM, false, () -> { np.close(); main.openUri(uri, title); }));
        if (artistUri != null && !artistUri.isEmpty()) e.add(new GlassMenu.Entry(c.getString(R.string.go_artist), Icons.ARTIST, false, () -> { np.close(); main.openUri(artistUri, who); }));
        if (uri != null && uri.startsWith("spotify:")) e.add(new GlassMenu.Entry(c.getString(R.string.open_in_spotify), Icons.LINK, false, () -> Player.openInSpotify(uri)));
        if (LyricsCard.webUrl(uri) != null) e.add(new GlassMenu.Entry(c.getString(R.string.share), Icons.LINK, false, () -> LyricsCard.shareLink(main, uri, title, who)));
        if (e.isEmpty()) return;
        float[] o = Glass.abs(v);
        GlassMenu.bottomSheet(main, title, who, a != null && a.image != null ? a.image : (t == null ? null : (t.artSmall != null ? t.artSmall : t.art)), e);
    }
}
