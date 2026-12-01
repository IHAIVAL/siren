package com.oneuibook.prism;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Settings screens (grouped inset lists). */
final class Settings {
    private Settings() {}

    static boolean pref(Context c, String k, boolean def) { return MainActivity.prefs(c).getBoolean(k, def); }

    static String glassLabel(Context c, float t) {
        if (t <= 0.005f) return c.getString(R.string.glass_opaque);
        if (Math.abs(t - 0.5f) < 0.005f) return c.getString(R.string.glass_default);
        return Math.round(t * 100) + "%";
    }

    static View toggleRow(Widgets.Group g, int icon, String title, String key, boolean def, Runnable after) {
        View r = g.row(icon, Ui.ACCENT, title, null, false, null);
        Widgets.Toggle t = new Widgets.Toggle(g.getContext(), pref(g.getContext(), key, def));
        t.change = on -> {
            MainActivity.prefs(g.getContext()).edit().putBoolean(key, on).apply();
            if (after != null) after.run();
        };
        ((LinearLayout) r).addView(t);
        return r;
    }

    // ------------------------------------------------------------------ root
    static final class SettingsPage extends Page {
        SettingsPage(MainActivity m) {
            super(m, m.getString(R.string.tab_settings), true);
            headerIcons = new int[]{Icons.PROFILE};
            setGrouped(true);
        }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group acc = new Widgets.Group(m, m.getString(R.string.set_account));
            String who = Spotify.loggedIn() ? Widgets.nonEmpty(Spotify.userName, m.getString(R.string.connected)) : m.getString(R.string.not_connected);
            acc.row(Icons.PROFILE, Ui.ACCENT, "Spotify", who, true, v -> m.push(new AccountPage(m)));
            content.addView(acc, Widgets.MW);

            Widgets.Group app = new Widgets.Group(m, m.getString(R.string.set_application));
            app.row(Icons.SETTINGS, Ui.ACCENT, m.getString(R.string.set_general), null, true, v -> m.push(new GeneralPage(m)));
            app.row(Icons.APPEARANCE, Ui.ACCENT, m.getString(R.string.set_appearance), null, true, v -> m.push(new AppearancePage(m)));
            app.row(Icons.CONTENT, Ui.ACCENT, m.getString(R.string.set_content), null, true, v -> m.push(new ContentPage(m)));
            app.row(Icons.WAVE, Ui.ACCENT, m.getString(R.string.set_playback), null, true, v -> m.push(new PlaybackPage(m)));
            app.row(Icons.HEADPHONES, Ui.ACCENT, m.getString(R.string.bpa_title), NpuAudio.summary(m), true, v -> m.push(new BitPerfectAssistPage(m)));
            app.row(Icons.LYRICS, Ui.ACCENT, m.getString(R.string.set_lyrics), null, true, v -> m.push(new LyricsPage(m)));
            app.row(Icons.STORAGE, Ui.ACCENT, m.getString(R.string.set_storage), null, true, v -> m.push(new StoragePage(m)));
            content.addView(app, Widgets.MW);

            Widgets.Group about = new Widgets.Group(m, null);
            about.row(Icons.INFO, Ui.ACCENT, m.getString(R.string.set_about), MainActivity.VERSION, true, v -> m.push(new AboutPage(m)));
            content.addView(about, Widgets.MW);
        }
    }

    abstract static class Sub extends Page {
        Sub(MainActivity m, int title) {
            super(m, m.getString(title), true);
            back = true;
            headerIcons = new int[0];
            setGrouped(true);
        }
    }

    // ------------------------------------------------------------------ account
    static final class AccountPage extends Sub {
        AccountPage(MainActivity m) { super(m, R.string.set_spotify_account); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group st = new Widgets.Group(m, m.getString(R.string.set_status));
            if (Spotify.loggedIn()) {
                String plan = Spotify.product == null ? "" : ("premium".equals(Spotify.product) ? "Premium" : "Free");
                st.row(Icons.PROFILE, Ui.ACCENT, Widgets.nonEmpty(Spotify.userName, m.getString(R.string.connected)), plan, false, null);
                st.row(Icons.LINK, Ui.ACCENT, m.getString(R.string.reconnect), Spotify.hasScope("streaming") ? null : m.getString(R.string.needed_for_inapp), true, v -> Spotify.login(m));
                st.row(Icons.LOGOUT, Ui.ACCENT, m.getString(R.string.logout), null, false, v -> {
                    Spotify.logout();
                    Player.track = null;
                    Player.notifyAll0();
                    m.reloadAll();
                    rebuild();
                });
            } else {
                st.row(Icons.PROFILE, Ui.ACCENT, m.getString(R.string.not_connected), null, false, null);
                st.row(Icons.LINK, Ui.ACCENT, m.getString(R.string.connect_spotify), null, true, v -> {
                    if (!Spotify.configured()) { editClientId(); return; }
                    Spotify.login(m);
                });
            }
            content.addView(st, Widgets.MW);
            if (Spotify.loggedIn() && !Spotify.isPremium())
                content.addView(Widgets.caption(m, m.getString(R.string.free_note)));

            Widgets.Group dev = new Widgets.Group(m, m.getString(R.string.set_developer));
            String id = Spotify.clientId();
            dev.row(Icons.KEY, Ui.ACCENT, "Client ID", id.isEmpty() ? m.getString(R.string.not_set) : mask(id), true, v -> editClientId());
            dev.row(Icons.LINK, Ui.ACCENT, "Redirect URI", Spotify.REDIRECT, false, v -> {
                ClipboardManager cm = (ClipboardManager) m.getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Redirect URI", Spotify.REDIRECT));
                Toast.makeText(m, R.string.copied, Toast.LENGTH_SHORT).show();
            });
            dev.row(Icons.GLOBE, Ui.ACCENT, m.getString(R.string.open_dashboard), null, true, v -> {
                try { m.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.spotify.com/dashboard"))); } catch (Exception ignored) {}
            });
            content.addView(dev, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.setup_steps, Spotify.REDIRECT, m.getPackageName())));
        }

        private static String mask(String s) { return s.length() <= 8 ? s : s.substring(0, 4) + "…" + s.substring(s.length() - 4); }

        private void editClientId() {
            MainActivity m = main;
            EditText e = new EditText(m);
            e.setSingleLine(true);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            e.setText(Spotify.clientId());
            e.setHint("0123456789abcdef…");
            FrameLayout f = new FrameLayout(m);
            f.setPadding(Ui.dp(22), Ui.dp(8), Ui.dp(22), 0);
            f.addView(e);
            new AlertDialog.Builder(m)
                    .setTitle("Spotify Client ID")
                    .setMessage(R.string.client_id_help)
                    .setView(f)
                    .setPositiveButton(R.string.save, (d, w) -> {
                        String v = e.getText().toString().trim().replaceAll("[^A-Za-z0-9]", "");
                        MainActivity.prefs(m).edit().putString("client_id", v).apply();
                        rebuild();
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        }
    }

    // ------------------------------------------------------------------ general (language)
    static final class GeneralPage extends Sub {
        GeneralPage(MainActivity m) { super(m, R.string.set_general); }

        @Override void build() {
            MainActivity m = main;
            String cur = MainActivity.prefs(m).getString("lang", "system");
            Widgets.Group g = new Widgets.Group(m, m.getString(R.string.set_language));
            String[][] opts = {{"system", m.getString(R.string.lang_system)}, {"ko", "한국어"}, {"en", "English"}, {"ja", "日本語"}};
            for (String[] o : opts) g.option(o[1], o[0].equals(cur), v -> {
                MainActivity.prefs(m).edit().putString("lang", o[0]).apply();
                m.recreate();
            });
            content.addView(g, Widgets.MW);
        }
    }

    // ------------------------------------------------------------------ appearance
    static final class AppearancePage extends Sub {
        AppearancePage(MainActivity m) { super(m, R.string.set_appearance); }

        @Override void build() {
            MainActivity m = main;
            String cur = MainActivity.prefs(m).getString("theme", "system");
            Widgets.Group g = new Widgets.Group(m, m.getString(R.string.set_theme));
            String[][] opts = {{"system", m.getString(R.string.theme_system)}, {"light", m.getString(R.string.theme_light)}, {"dark", m.getString(R.string.theme_dark)}};
            for (String[] o : opts) g.option(o[1], o[0].equals(cur), v -> {
                MainActivity.prefs(m).edit().putString("theme", o[0]).apply();
                m.recreate();
            });
            content.addView(g, Widgets.MW);
            // accent color palette (8 presets including system dynamic color)
            Widgets.Group cg = new Widgets.Group(m, m.getString(R.string.set_accent));
            cg.card.addView(buildAccentPicker(m), Widgets.MW);
            content.addView(cg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.accent_note)));
            Widgets.Group ui = new Widgets.Group(m, m.getString(R.string.set_interface));
            int raise = MainActivity.prefs(m).getInt("raise_dp", Dock.RAISE_DEFAULT);
            View rr = ui.row(Icons.CHEVRON_UP, Ui.ACCENT, m.getString(R.string.raise_controls), raise + " dp", false, null);
            Widgets.GlassSlider sl = new Widgets.GlassSlider(m, raise / 24f, 12);
            sl.change = v -> {
                int dp = Math.round(v * 24);
                MainActivity.prefs(m).edit().putInt("raise_dp", dp).apply();
                Object tv = rr.getTag();
                if (tv instanceof TextView) ((TextView) tv).setText(dp + " dp");
                m.dock.requestLayout();
                m.dock.invalidate();
            };
            ui.card.addView(sl, Widgets.MW);
            content.addView(ui, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.raise_note)));
            Widgets.Group lv = new Widgets.Group(m, null);
            View lr = lv.row(Icons.APPEARANCE, Ui.ACCENT, m.getString(R.string.glass_level), glassLabel(m, Ui.glassT), false, null);
            // 0 = opaque, middle = default, 1 = the old "high" transparency; snaps to the middle near it
            Widgets.GlassSlider gs = new Widgets.GlassSlider(m, Ui.glassT, 10);
            gs.change = v -> {
                float t = Math.abs(v - 0.5f) < 0.03f ? 0.5f : v;
                Ui.glassT = t;
                MainActivity.prefs(m).edit().putFloat("glass_t", t).apply();
                Object tv = lr.getTag();
                if (tv instanceof TextView) ((TextView) tv).setText(glassLabel(m, t));
                m.invalidateChrome();
            };
            lv.card.addView(gs, Widgets.MW);
            content.addView(lv, Widgets.MW);
            Widgets.Group fx = new Widgets.Group(m, m.getString(R.string.set_effects));
            toggleRow(fx, Icons.APPEARANCE, m.getString(R.string.glass_effect), "glass", true, () -> { Ui.glass = pref(m, "glass", true); m.invalidateChrome(); });
            content.addView(fx, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.glass_note)));
        }

        private View buildAccentPicker(MainActivity m) {
            String curKey = Ui.accentKey(MainActivity.prefs(m));
            LinearLayout grid = new LinearLayout(m);
            grid.setOrientation(LinearLayout.VERTICAL);
            grid.setPadding(Ui.dp(10), Ui.dp(14), Ui.dp(10), Ui.dp(10));
            int cols = 4;
            LinearLayout row = null;
            for (int i = 0; i < Ui.ACCENT_KEYS.length; i++) {
                if (i % cols == 0) {
                    row = new LinearLayout(m);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    if (i > 0) rlp.topMargin = Ui.dp(10);
                    grid.addView(row, rlp);
                }
                final String key = Ui.ACCENT_KEYS[i];
                final int color = Ui.resolveAccent(m, key);
                final boolean sel = key.equals(curKey);
                LinearLayout cell = new LinearLayout(m);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                cell.setPadding(Ui.dp(2), Ui.dp(4), Ui.dp(2), Ui.dp(4));
                cell.setTag("accent:" + key);

                FrameLayout ring = new FrameLayout(m);
                if (sel) {
                    android.graphics.drawable.GradientDrawable rg = Ui.round(0x00000000, 100);
                    rg.setStroke(Ui.dp(2.2f), color);
                    ring.setBackground(rg);
                }
                FrameLayout dot = new FrameLayout(m);
                dot.setBackground(Ui.round(color, 100));
                if (sel) {
                    Icons.IconView ck = new Icons.IconView(m, Icons.CHECK, 18, 0xFFFFFFFF);
                    dot.addView(ck, new FrameLayout.LayoutParams(Ui.dp(20), Ui.dp(20), android.view.Gravity.CENTER));
                }
                ring.addView(dot, new FrameLayout.LayoutParams(Ui.dp(36), Ui.dp(36), android.view.Gravity.CENTER));
                cell.addView(ring, new LinearLayout.LayoutParams(Ui.dp(44), Ui.dp(44)));

                TextView lbl = Ui.text(m, m.getString(Ui.ACCENT_LABELS[i]), 11.5f, sel ? Ui.semibold : Ui.regular, sel ? Ui.text() : Ui.text2());
                lbl.setGravity(android.view.Gravity.CENTER);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                llp.topMargin = Ui.dp(4);
                cell.addView(lbl, llp);

                cell.setOnClickListener(v -> {
                    if (key.equals(Ui.accentKey(MainActivity.prefs(m)))) return;
                    MainActivity.prefs(m).edit().putString("accent_color", key).apply();
                    Ui.ACCENT = Ui.resolveAccent(m, key);
                    m.refreshAppearance();
                });
                Ui.press(cell, 0.92f);
                row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            return grid;
        }
    }

    // ------------------------------------------------------------------ content
    static final class ContentPage extends Sub {
        ContentPage(MainActivity m) { super(m, R.string.set_content); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group g = new Widgets.Group(m, m.getString(R.string.set_home_sections));
            toggleRow(g, Icons.RECAP, m.getString(R.string.home_recap), "home_recap", true, m::reloadContent);
            toggleRow(g, Icons.ARTIST, m.getString(R.string.home_artists), "home_artists", true, m::reloadContent);
            content.addView(g, Widgets.MW);

            // device music: albums tagged "Name Disc 1", "Name Disc 2"… shown as one album
            Widgets.Group dg = new Widgets.Group(m, m.getString(R.string.source_local));
            toggleRow(dg, Icons.ALBUM, m.getString(R.string.merge_discs), "merge_discs", true, () -> LocalMusic.reload(m, m::reloadContent));
            content.addView(dg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.merge_discs_note)));

            // home order: each section with up / down buttons
            Widgets.Group og = new Widgets.Group(m, m.getString(R.string.home_order));
            String[] order = Pages.homeOrder(m);
            for (int i = 0; i < order.length; i++) {
                final int idx = i;
                View r = og.row(0, 0, m.getString(Pages.homeTitle(order[i])), null, false, null);
                LinearLayout row = (LinearLayout) r;
                row.addView(moveButton(m, true, idx > 0, () -> moveHome(order, idx, -1)));
                row.addView(moveButton(m, false, idx < order.length - 1, () -> moveHome(order, idx, 1)));
            }
            content.addView(og, Widgets.MW);
            Widgets.Group rg = new Widgets.Group(m, null);
            rg.row(Icons.REPEAT, Ui.ACCENT, m.getString(R.string.home_order_reset), null, false, v -> {
                MainActivity.prefs(m).edit().remove("home_order").apply();
                m.reloadContent();
                rebuild();
            });
            content.addView(rg, Widgets.MW);
        }

        private void moveHome(String[] order, int i, int d) {
            int j = i + d;
            if (j < 0 || j >= order.length) return;
            String t = order[i]; order[i] = order[j]; order[j] = t;
            MainActivity.prefs(main).edit().putString("home_order", String.join(",", order)).apply();
            main.reloadContent();
            rebuild();
        }

        private static View moveButton(MainActivity m, boolean up, boolean enabled, Runnable r) {
            Icons.IconView b = new Icons.IconView(m, Icons.CHEVRON_UP, 18, enabled ? Ui.ACCENT : Ui.text3());
            if (!up) b.setRotation(180);
            b.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40)));
            if (enabled) {
                b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Ui.pressed()), null, Ui.round(0xFFFFFFFF, 100)));
                b.setOnClickListener(v -> r.run());
            }
            return b;
        }
    }

    /**
     * Small pictures of the player for the player screen's choice cards ({@link Widgets.ChoiceCards}), drawn with plain
     * shapes in the text colour (both themes); the part a choice is about takes the accent colour when it is chosen.
     */
    static final class PlayerPictures {
        private PlayerPictures() {}
        private static final android.graphics.Paint P = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private static final android.graphics.Path PATH = new android.graphics.Path();
        private static final android.graphics.RectF R = new android.graphics.RectF();

        /**
         * The phone player, as tall as {@code r}: the cover at the top with its reflection fading under it, title and
         * artist, the progress bar, the round prev / play / next, the strip at the bottom. {@code pos} 1 and 2 (raised)
         * lift the title, bar and transport (the cover gets smaller, between soft gutters, as in the player); 2 adds the
         * volume bar under the transport. {@code accent} (0: not chosen) colours the transport.
         */
        /**
         * The full window with lyrics beside the player: 0 a cover card with a short reflection, 1 a cover card alone,
         * 2 the cover filling the left column from the top with the long mirror behind the card.
         */
        static void wideMirror(android.graphics.Canvas c, android.graphics.RectF r, int kind, int accent) {
            android.graphics.Paint p = P;
            int fg = Ui.text();
            float h = r.height(), w = Math.min(r.width(), h * 1.5f);
            float l = r.centerX() - w / 2f, t = r.top, rt = l + w, b = r.bottom;
            float u = h / 100f, rad = 8 * u;
            p.setStyle(android.graphics.Paint.Style.FILL);
            R.set(l, t, rt, b);
            p.setColor(Ui.alpha(fg, 0.05f));
            c.drawRoundRect(R, rad, rad, p);
            int save = c.save();
            PATH.reset();
            PATH.addRoundRect(R, rad, rad, android.graphics.Path.Direction.CW);
            c.clipPath(PATH);
            float half = w / 2f, cl = l, cr = l + half;
            // the card at the bottom of the left column
            float cardT = b - 34 * u, cardL = cl + 5 * u, cardR = cr - 5 * u;
            float cs, cx0, cy0;
            if (kind == 2) {
                cs = Math.min(half, cardT - 3 * u - t);
                cx0 = cl + (half - cs) / 2f; cy0 = t;
                if (cs < half) { p.setColor(Ui.alpha(fg, 0.08f)); c.drawRect(cl, t, cr, t + cs, p); }
            } else {
                float room = cardT - 4 * u - (t + 8 * u);
                cs = kind == 0 ? room / 1.25f : room;
                cx0 = cl + (half - cs) / 2f; cy0 = cardT - 4 * u - cs - (kind == 0 ? cs * 0.25f : 0f);
            }
            p.setColor(Ui.alpha(fg, 0.26f));
            R.set(cx0, cy0, cx0 + cs, cy0 + cs);
            if (kind == 2) c.drawRect(R, p); else c.drawRoundRect(R, 2.5f * u, 2.5f * u, p);
            // the mirror
            float mt = cy0 + cs, mb = kind == 0 ? mt + cs * 0.25f : (kind == 2 ? b : mt);
            int steps = 6;
            for (int i = 0; i < steps && mb > mt; i++) {
                p.setColor(Ui.alpha(fg, (kind == 0 ? 0.14f : 0.12f) * (1f - i / (float) steps)));
                c.drawRect(cx0, mt + (mb - mt) * i / steps, cx0 + cs, mt + (mb - mt) * (i + 1) / steps, p);
            }
            // the glass card with title and transport
            p.setColor(Ui.alpha(fg, 0.16f));
            R.set(cardL, cardT, cardR, b - 4 * u);
            c.drawRoundRect(R, 3 * u, 3 * u, p);
            p.setColor(accent != 0 ? accent : Ui.alpha(fg, 0.5f));
            c.drawCircle((cardL + cardR) / 2f, b - 14 * u, 4.5f * u, p);
            p.setColor(Ui.alpha(fg, 0.6f));
            R.set(cardL + 3 * u, cardT + 4 * u, cardL + (cardR - cardL) * 0.5f, cardT + 7 * u);
            c.drawRoundRect(R, 1.5f * u, 1.5f * u, p);
            // lyrics on the right
            for (int i = 0; i < 6; i++) {
                p.setColor(Ui.alpha(fg, i == 2 ? 0.6f : 0.22f));
                float y = t + 20 * u + i * 12 * u;
                R.set(cr + 8 * u, y, cr + 8 * u + half * (i % 2 == 0 ? 0.62f : 0.48f), y + 4 * u);
                c.drawRoundRect(R, 2 * u, 2 * u, p);
            }
            c.restoreToCount(save);
        }

        static void player(android.graphics.Canvas c, android.graphics.RectF r, int pos, int accent) {
            android.graphics.Paint p = P;
            int fg = Ui.text();
            float h = r.height(), w = Math.min(r.width(), h * 0.56f);
            float l = r.centerX() - w / 2f, t = r.top, rt = l + w, b = r.bottom, cx = r.centerX();
            float u = h / 100f, rad = w * 0.2f;
            p.setStyle(android.graphics.Paint.Style.FILL);
            R.set(l, t, rt, b);
            p.setColor(Ui.alpha(fg, 0.05f));
            c.drawRoundRect(R, rad, rad, p);
            int save = c.save();
            PATH.reset();
            PATH.addRoundRect(R, rad, rad, android.graphics.Path.Direction.CW);
            c.clipPath(PATH);
            // from the bottom up, like the player: strip, transport, progress bar, artist, title; the cover above them
            float strip = b - 11 * u;
            float ctrl = strip - 10 * u - (pos > 0 ? 12 * u : 0);
            float seek = ctrl - 9 * u, t2 = seek - 6.5f * u, t1 = t2 - 5 * u, coverB = t1 - 5 * u;
            float cs = Math.max(8 * u, Math.min(w, coverB - t));
            if (cs < w - 0.5f) {
                // gutters beside a smaller cover
                p.setColor(Ui.alpha(fg, 0.08f));
                c.drawRect(l, t, rt, t + cs, p);
            }
            p.setColor(Ui.alpha(fg, 0.24f));
            c.drawRect(cx - cs / 2f, t, cx + cs / 2f, t + cs, p);
            // its reflection, fading down towards the controls
            float rb = ctrl, rh = Math.max(1f, rb - (t + cs));
            for (int i = 0; i < 6; i++) {
                p.setColor(Ui.alpha(fg, 0.11f * (1f - i / 6f)));
                c.drawRect(cx - cs / 2f, t + cs + rh * i / 6f, cx + cs / 2f, t + cs + rh * (i + 1) / 6f, p);
            }
            // title, artist
            float x0 = l + w * 0.12f;
            p.setColor(Ui.alpha(fg, 0.7f));
            R.set(x0, t1 - 1.6f * u, x0 + w * 0.46f, t1 + 1.6f * u);
            c.drawRoundRect(R, 1.6f * u, 1.6f * u, p);
            p.setColor(Ui.alpha(fg, 0.38f));
            R.set(x0, t2 - 1.2f * u, x0 + w * 0.3f, t2 + 1.2f * u);
            c.drawRoundRect(R, 1.2f * u, 1.2f * u, p);
            // the progress bar
            float sx0 = x0, sx1 = rt - w * 0.12f, sh = Math.max(1f, 0.9f * u);
            p.setColor(Ui.alpha(fg, 0.2f));
            R.set(sx0, seek - sh, sx1, seek + sh);
            c.drawRoundRect(R, sh, sh, p);
            p.setColor(Ui.alpha(fg, 0.6f));
            R.set(sx0, seek - sh, sx0 + (sx1 - sx0) * 0.42f, seek + sh);
            c.drawRoundRect(R, sh, sh, p);
            // prev / play / next on their round backgrounds
            float step = w * 0.27f;
            p.setColor(accent != 0 ? Ui.alpha(accent, 0.55f) : Ui.alpha(fg, 0.26f));
            c.drawCircle(cx - step, ctrl, w * 0.075f, p);
            c.drawCircle(cx + step, ctrl, w * 0.075f, p);
            p.setColor(accent != 0 ? accent : Ui.alpha(fg, 0.5f));
            c.drawCircle(cx, ctrl, w * 0.105f, p);
            if (pos == 2) {
                // the volume bar under the transport
                float vy = ctrl + 9 * u, vx0 = l + w * 0.18f, vx1 = rt - w * 0.18f;
                p.setColor(Ui.alpha(fg, 0.2f));
                R.set(vx0, vy - sh, vx1, vy + sh);
                c.drawRoundRect(R, sh, sh, p);
                p.setColor(accent != 0 ? accent : Ui.alpha(fg, 0.5f));
                R.set(vx0, vy - sh, vx0 + (vx1 - vx0) * 0.6f, vy + sh);
                c.drawRoundRect(R, sh, sh, p);
                c.drawCircle(vx0 + (vx1 - vx0) * 0.6f, vy, 2.2f * u, p);
            }
            // the "playing from" strip, its small cover at the left
            p.setColor(Ui.alpha(fg, 0.12f));
            R.set(l, strip, rt, b + rad);
            c.drawRoundRect(R, 3 * u, 3 * u, p);
            p.setColor(Ui.alpha(fg, 0.3f));
            float th = 5.5f * u, tc = (strip + b) / 2f;
            R.set(l + w * 0.1f, tc - th / 2f, l + w * 0.1f + th, tc + th / 2f);
            c.drawRoundRect(R, u, u, p);
            p.setColor(Ui.alpha(fg, 0.3f));
            R.set(l + w * 0.1f + th + 2 * u, tc - 0.9f * u, l + w * 0.62f, tc + 0.9f * u);
            c.drawRoundRect(R, 0.9f * u, 0.9f * u, p);
            c.restoreToCount(save);
            // the phone's edge
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, Ui.dpf(1)));
            p.setColor(Ui.alpha(fg, 0.28f));
            R.set(l, t, rt, b);
            R.inset(p.getStrokeWidth() / 2f, p.getStrokeWidth() / 2f);
            c.drawRoundRect(R, rad, rad, p);
            p.setStyle(android.graphics.Paint.Style.FILL);
        }

        /**
         * The progress bar close up with its two times under it: the G wave over the played part with its round thumb
         * ({@code wave}), or a flat line. {@code accent} (0: not chosen) colours the played part.
         */
        static void seek(android.graphics.Canvas c, android.graphics.RectF r, boolean wave, int accent) {
            android.graphics.Paint p = P;
            int fg = Ui.text();
            int col = accent != 0 ? accent : Ui.alpha(fg, 0.55f);
            float x0 = r.left + Ui.dpf(8), x1 = r.right - Ui.dpf(8);
            float y = r.centerY() + Ui.dpf(3), xp = x0 + (x1 - x0) * 0.42f;
            float th = Ui.dpf(1.5f);
            p.setStyle(android.graphics.Paint.Style.FILL);
            p.setColor(Ui.alpha(fg, 0.18f));
            R.set(x0, y - th, x1, y + th);
            c.drawRoundRect(R, th, th, p);
            if (wave) {
                // two rolling layers rising from the line over the played part, like the player's wave
                float amp = Math.min(Ui.dpf(12), r.height() * 0.32f);
                for (int layer = 0; layer < 2; layer++) {
                    PATH.reset();
                    PATH.moveTo(x0, y);
                    int n = 40;
                    for (int i = 1; i <= n; i++) {
                        float k = i / (float) n;
                        double env = Math.sin(Math.PI * k);
                        double lv = env * env * (0.68 + 0.32 * Math.sin(Math.PI * (4.2 + layer * 0.6) * k + layer * 1.8));
                        PATH.lineTo(x0 + (xp - x0) * k, y - (float) (amp * lv * (1f - layer * 0.15f)));
                    }
                    PATH.close();
                    p.setColor(Ui.alpha(col, layer == 0 ? 0.35f : 0.6f));
                    c.drawPath(PATH, p);
                }
                p.setColor(col);
                R.set(x0, y - th, xp, y + th);
                c.drawRoundRect(R, th, th, p);
                // the thumb: a disc with a ring of the card colour
                c.drawCircle(xp, y, Ui.dpf(5.5f), p);
                p.setColor(Ui.card());
                c.drawCircle(xp, y, Ui.dpf(2.5f), p);
            } else {
                p.setColor(col);
                R.set(x0, y - th, xp, y + th);
                c.drawRoundRect(R, th, th, p);
            }
            // the times under the ends
            float ty = y + Ui.dpf(11), tw = Ui.dpf(1.5f);
            p.setColor(Ui.alpha(fg, 0.32f));
            R.set(x0, ty - tw, x0 + Ui.dpf(18), ty + tw);
            c.drawRoundRect(R, tw, tw, p);
            R.set(x1 - Ui.dpf(22), ty - tw, x1, ty + tw);
            c.drawRoundRect(R, tw, tw, p);
        }
    }

    // ------------------------------------------------------------------ playback (devices)
    static final class PlaybackPage extends Sub {
        PlaybackPage(MainActivity m) { super(m, R.string.set_playback); }

        /** Values of the "reflection" setting, in the order of its choices. */
        static final String[] REFLECTION = {"auto", "always", "never"};
        /** Values of the "np_ctrl_pos" setting (where the phone / side panel controls sit), in the order of its choices. */
        static final String[] CTRL_POS = {"bottom", "raised", "raised_vol"};
        /** Values of the "seek_style" setting (the player's progress bar), in the order of its choices. */
        static final String[] SEEK_STYLE = {"wave", "line"};

        /** A block of the card with a setting's title and its subtitle on top. */
        private static LinearLayout titledBlock(MainActivity m, int title, int subtitle) {
            LinearLayout block = new LinearLayout(m);
            block.setOrientation(LinearLayout.VERTICAL);
            LinearLayout head = new LinearLayout(m);
            head.setOrientation(LinearLayout.VERTICAL);
            int side = Ui.dp(20);
            head.setPadding(side, Ui.dp(14), side, Ui.dp(2));
            head.addView(Ui.text(m, m.getString(title), 16.5f, Ui.medium, Ui.text()), Widgets.MW);
            TextView sub = Ui.text(m, m.getString(subtitle), 13.5f, Ui.regular, Ui.text2());
            sub.setSingleLine(false);
            head.addView(sub, Widgets.MW);
            block.addView(head, Widgets.MW);
            return block;
        }

        /**
         * Player screen: "Controls position" (Bottom / Raised / Raised, volume) and "Seek bar" (Wave / Line), each a row of
         * choice cards with a small picture of the player; a pick is stored and the open player follows it at once.
         */
        private static void playerChoiceBlocks(MainActivity m, Widgets.Group g) {
            // (user 2026-12-01: the full window's mirror, three ways to try)
            LinearLayout wm = titledBlock(m, R.string.wide_mirror, R.string.wide_mirror_sub);
            int curW = Math.max(0, java.util.Arrays.asList(NowPlaying.WIDE_MIRRORS).indexOf(
                    MainActivity.prefs(m).getString(NowPlaying.PREF_WIDE_MIRROR, NowPlaying.WIDE_MIRROR_FULL)));
            Widgets.ChoiceCards.Preview[] wp = new Widgets.ChoiceCards.Preview[NowPlaying.WIDE_MIRRORS.length];
            for (int i = 0; i < wp.length; i++) {
                final int k = i;
                wp[i] = (c, r, sel, acc) -> PlayerPictures.wideMirror(c, r, k, sel ? acc : 0);
            }
            wm.addView(new Widgets.ChoiceCards(m, new String[]{m.getString(R.string.wide_mirror_short), m.getString(R.string.wide_mirror_none),
                    m.getString(R.string.wide_mirror_full)}, wp, curW, 124, i -> {
                MainActivity.prefs(m).edit().putString(NowPlaying.PREF_WIDE_MIRROR, NowPlaying.WIDE_MIRRORS[i]).apply();
                if (m.np != null) m.np.playerOptionsChanged();
            }), Widgets.MW);
            g.addBlock(wm);
            LinearLayout pos = titledBlock(m, R.string.np_controls_position, R.string.np_controls_position_sub);
            int cur = Math.max(0, java.util.Arrays.asList(CTRL_POS).indexOf(MainActivity.prefs(m).getString("np_ctrl_pos", CTRL_POS[0])));
            Widgets.ChoiceCards.Preview[] pp = new Widgets.ChoiceCards.Preview[CTRL_POS.length];
            for (int i = 0; i < pp.length; i++) {
                final int k = i;
                pp[i] = (c, r, sel, acc) -> PlayerPictures.player(c, r, k, sel ? acc : 0);
            }
            pos.addView(new Widgets.ChoiceCards(m, new String[]{m.getString(R.string.np_controls_bottom), m.getString(R.string.np_controls_raised),
                    m.getString(R.string.np_controls_raised_volume)}, pp, cur, 124, i -> {
                MainActivity.prefs(m).edit().putString("np_ctrl_pos", CTRL_POS[i]).apply();
                // ("Raised, volume" turns the volume bar setting on; it is one switch for every layout now)
                // (and the other two turn it off, so a choice there shows what its picture shows)
                MainActivity.prefs(m).edit().putBoolean(NowPlaying.PREF_VOLUME, "raised_vol".equals(CTRL_POS[i])).apply();
                if (m.np != null) m.np.playerOptionsChanged();
            }), Widgets.MW);
            g.addBlock(pos);
            LinearLayout seek = titledBlock(m, R.string.np_seek_bar, R.string.np_seek_bar_sub);
            int curS = Math.max(0, java.util.Arrays.asList(SEEK_STYLE).indexOf(MainActivity.prefs(m).getString("seek_style", SEEK_STYLE[0])));
            Widgets.ChoiceCards.Preview[] sp = {
                    (c, r, sel, acc) -> PlayerPictures.seek(c, r, true, sel ? acc : 0),
                    (c, r, sel, acc) -> PlayerPictures.seek(c, r, false, sel ? acc : 0)};
            seek.addView(new Widgets.ChoiceCards(m, new String[]{m.getString(R.string.np_seek_wave), m.getString(R.string.np_seek_line)}, sp, curS, i -> {
                MainActivity.prefs(m).edit().putString("seek_style", SEEK_STYLE[i]).apply();
                if (m.np != null) m.np.playerOptionsChanged();
            }), Widgets.MW);
            g.addBlock(seek);
        }

        /** Player screen: "Reflection" with its subtitle over an Automatic / Always / Never choice. */
        private static void reflectionBlock(MainActivity m, Widgets.Group g) {
            LinearLayout block = titledBlock(m, R.string.reflection, R.string.reflection_sub);
            String cur = MainActivity.prefs(m).getString("reflection", "auto");
            int sel = Math.max(0, java.util.Arrays.asList(REFLECTION).indexOf(cur));
            // the size rows under it, greyed out with Never
            List<View> sizes = new ArrayList<>();
            Widgets.Segmented seg = new Widgets.Segmented(m, new String[]{m.getString(R.string.reflection_auto),
                    m.getString(R.string.reflection_always), m.getString(R.string.reflection_never)}, sel, i -> {
                MainActivity.prefs(m).edit().putString("reflection", REFLECTION[i]).apply();
                if (m.np != null) m.np.reflectionChanged();
                enableRows(sizes, !"never".equals(REFLECTION[i]));
            });
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.topMargin = Ui.dp(10);
            block.addView(seg, sl);
            g.addBlock(block);
            String off = m.getString(R.string.reflection_size_off);
            // (user 2026-12-01, "반사 비율 설정은 상하 여유공간을 보고 정해야": the reflection's sizes follow the room above
            // and below the cover (NowPlaying.autoTopBand); "Top reflection", "Bottom reflection" and "Reflection height"
            // are gone, and one strength slider stays)
            sizeRow(m, g, R.string.imm_refl_alpha, "imm_refl_alpha", NowPlaying.IMM_REFL_A_DEFAULT, 1f, 50,
                    v -> v < 0.001f ? off : Math.round(v * 100) + "%", sizes);
            enableRows(sizes, !"never".equals(cur));
            List<View> always = new ArrayList<>();
            sizeRow(m, g, R.string.imm_bg_blur, "imm_bg_blur", NowPlaying.IMM_BG_BLUR_DEFAULT, 80f, 16,
                    v -> Math.round(v) + "dp", always);
            sizeRow(m, g, R.string.swap_ms, "swap_ms", NowPlaying.SWAP_MS_DEFAULT, 1000f, 40,
                    v -> Math.round(v) + "ms", always);
        }

        /** "2×", "1.5×". */
        private static String times(float v) {
            float h = Math.round(v * 2f) / 2f;
            return (h == (int) h ? String.valueOf((int) h) : String.valueOf(h)) + "×";
        }

        /**
         * A reflection size: a row with its value over a slider from 0 to {@code max} in {@code steps}, stored as
         * {@code key} as it moves; the open player builds its reflection again once the slider rests
         * ({@link NowPlaying#reflectionSizeChanged}). The row and the slider are added to {@code rows}.
         */
        private static void sizeRow(MainActivity m, Widgets.Group g, int title, String key, float def, float max, int steps,
                                    java.util.function.Function<Float, String> label, List<View> rows) {
            float cur = Ui.clamp(MainActivity.prefs(m).getFloat(key, def), 0f, max);
            View r = g.row(0, 0, m.getString(title), label.apply(cur), false, null);
            Widgets.GlassSlider s = new Widgets.GlassSlider(m, cur / max, steps);
            s.change = v -> {
                float x = v * max;
                MainActivity.prefs(m).edit().putFloat(key, x).apply();
                Object tv = r.getTag();
                if (tv instanceof TextView) ((TextView) tv).setText(label.apply(x));
                if (m.np != null) m.np.reflectionSizeChanged();
            };
            g.card.addView(s, Widgets.MW);
            rows.add(r);
            rows.add(s);
        }

        /** Greys {@code rows} out (40%, no touches) or brings them back. */
        private static void enableRows(List<View> rows, boolean on) {
            for (View v : rows) {
                v.setEnabled(on);
                v.setAlpha(on ? 1f : 0.4f);
            }
        }

        /** Settings > Playback > Listening: what happens around the songs (F1). */
        private static void listeningRows(MainActivity m, Widgets.Group g) {
            String st = SleepTimer.status(m);
            View[] sleepRow = new View[1];
            sleepRow[0] = g.row(Icons.CLOCK, Ui.ACCENT, m.getString(R.string.sleep_timer), st == null ? m.getString(R.string.eq_state_off) : st, true, v -> {
                float[] o = Glass.abs(v);
                android.graphics.RectF a = new android.graphics.RectF(o[0], o[1], o[0] + v.getWidth(), o[1] + v.getHeight());
                GlassMenu.sheet(m, a, m.getString(R.string.sleep_timer), GlassMenu.sleepEntries(m, () -> {
                    Object tv = sleepRow[0].getTag();
                    String now = SleepTimer.status(m);
                    if (tv instanceof TextView) ((TextView) tv).setText(now == null ? m.getString(R.string.eq_state_off) : now);
                }), v);
            });
            int xf = Math.max(0, Math.min(LocalMusic.XFADE_MAX_S, MainActivity.prefs(m).getInt(LocalMusic.PREF_XFADE, 0)));
            java.util.function.IntFunction<String> xfLabel = s -> s <= 0 ? m.getString(R.string.eq_state_off) : m.getString(R.string.crossfade_s, s);
            View xr = g.row(Icons.WAVE, Ui.ACCENT, m.getString(R.string.crossfade), xfLabel.apply(xf), false, null);
            Widgets.GlassSlider xs = new Widgets.GlassSlider(m, xf / (float) LocalMusic.XFADE_MAX_S, LocalMusic.XFADE_MAX_S);
            xs.change = v -> {
                int sec = Math.round(v * LocalMusic.XFADE_MAX_S);
                MainActivity.prefs(m).edit().putInt(LocalMusic.PREF_XFADE, sec).apply();
                Object tv = xr.getTag();
                if (tv instanceof TextView) ((TextView) tv).setText(xfLabel.apply(sec));
                LocalMusic.queueChanged();
            };
            g.card.addView(xs, Widgets.MW);
            toggleRow(g, Icons.INFINITY, m.getString(R.string.gapless), LocalMusic.PREF_GAPLESS, true, LocalMusic::queueChanged);
            toggleRow(g, Icons.VOLUME_LOW, m.getString(R.string.fade_pause), LocalMusic.PREF_FADE_PAUSE, false, null);
            // ReplayGain: the same switch as in Bit-Perfect Assist's DSP page, with per song / per album under it
            List<View> rgRows = new ArrayList<>();
            toggleRow(g, Icons.SLIDERS, m.getString(R.string.bpa_replaygain), BitPerfect.PREF_REPLAYGAIN, false, () -> {
                LocalMusic.applyChannelBalance();
                if (BitPerfect.replayGain(m) && Player.track != null) ReplayGain.load(m, Player.track.uri, LocalMusic::applyChannelBalance);
                enableRows(rgRows, BitPerfect.replayGain(m));
            });
            int rgSel = ReplayGain.MODE_ALBUM.equals(ReplayGain.mode(m)) ? 1 : 0;
            Widgets.Segmented rgSeg = new Widgets.Segmented(m, new String[]{m.getString(R.string.rg_mode_track), m.getString(R.string.rg_mode_album)}, rgSel, i -> {
                MainActivity.prefs(m).edit().putString(ReplayGain.PREF_MODE, i == 1 ? ReplayGain.MODE_ALBUM : ReplayGain.MODE_TRACK).apply();
                LocalMusic.applyChannelBalance();
            });
            LinearLayout rgBox = new LinearLayout(m);
            rgBox.setPadding(Ui.dp(20), Ui.dp(2), Ui.dp(20), Ui.dp(12));
            rgBox.addView(rgSeg, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            g.card.addView(rgBox, Widgets.MW);
            rgRows.add(rgBox);
            enableRows(rgRows, BitPerfect.replayGain(m));
            toggleRow(g, Icons.HEADPHONES, m.getString(R.string.pause_on_unplug), PlaybackGuard.PREF_UNPLUG, true, null);
            toggleRow(g, Icons.PLAY, m.getString(R.string.resume_after_focus), PlaybackGuard.PREF_RESUME, true, null);
        }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group g = new Widgets.Group(m, m.getString(R.string.devices));
            content.addView(g, Widgets.MW);
            View sp = Widgets.spinner(m, 80);
            content.addView(sp);
            if (!Spotify.loggedIn()) { content.removeView(sp); g.row(0, 0, m.getString(R.string.login_needed), null, false, null); }
            else Player.devices(new Spotify.Cb() {
                @Override public void ok(JSONObject o) {
                    content.removeView(sp);
                    JSONArray ds = o.optJSONArray("devices");
                    if (ds == null || ds.length() == 0) g.row(0, 0, m.getString(R.string.no_devices), null, false, null);
                    else for (int i = 0; i < ds.length(); i++) {
                        JSONObject d = ds.optJSONObject(i);
                        g.option(d.optString("name") + "  ·  " + d.optString("type"), d.optBoolean("is_active"), v -> { Player.transfer(d.optString("id")); m.pop(); });
                    }
                }
                @Override public void err(int c, String e) { content.removeView(sp); g.row(0, 0, m.getString(R.string.load_failed), null, false, null); }
            });
            Widgets.Group a = new Widgets.Group(m, null);
            a.row(Icons.LINK, Ui.ACCENT, m.getString(R.string.open_spotify_app), null, true, v -> Player.openInSpotify("spotify:"));
            content.addView(a, Widgets.MW);
            // (F1, user 2026-12-01: the listening settings a music app has)
            Widgets.Group li = new Widgets.Group(m, m.getString(R.string.grp_listening));
            listeningRows(m, li);
            content.addView(li, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.listening_note)));
            content.addView(Widgets.caption(m, m.getString(R.string.crossfade_note)));
            content.addView(Widgets.caption(m, m.getString(R.string.rg_note)));
            Widgets.Group sc = new Widgets.Group(m, null);
            String who = Scrobbler.lastfmOn(m) ? "Last.fm" : null;
            if (Scrobbler.listenBrainzOn(m)) who = who == null ? "ListenBrainz" : who + ", ListenBrainz";
            sc.row(Icons.RECAP, Ui.ACCENT, m.getString(R.string.scrobble), who == null ? m.getString(R.string.eq_state_off) : who, true, v -> m.push(new ScrobblePage(m)));
            content.addView(sc, Widgets.MW);
            Widgets.Group fx = new Widgets.Group(m, m.getString(R.string.set_player_screen));
            toggleRow(fx, Icons.ALBUM, m.getString(R.string.shrink_paused), "shrink_paused", true, null);
            toggleRow(fx, Icons.CLOCK, m.getString(R.string.show_total), "show_total", false, Player::notifyAll0);
            // (user 2026-12-01: the full window's glass card on the phone player too, as an option)
            toggleRow(fx, Icons.APPEARANCE, m.getString(R.string.player_card), NowPlaying.PREF_CARD, false, () -> { if (m.np != null) m.np.playerOptionsChanged(); });
            // (user 2026-12-01: one switch for the volume bar on every player layout, off by default)
            toggleRow(fx, Icons.VOLUME, m.getString(R.string.player_volume), NowPlaying.PREF_VOLUME, false, () -> { if (m.np != null) m.np.playerOptionsChanged(); });
            playerChoiceBlocks(m, fx);
            reflectionBlock(m, fx);
            fx.row(Icons.WAVE, Ui.ACCENT, m.getString(R.string.eq_title), m.getString(Eq.on(m) ? R.string.eq_state_on : R.string.eq_state_off), true, v -> m.push(new EqPage(m)));
            content.addView(fx, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.devices_note)));
            Widgets.Group bp = new Widgets.Group(m, m.getString(R.string.bp_group));
            View bpRow = toggleRow(bp, Icons.DEVICE, m.getString(R.string.bp_title), BitPerfect.PREF, false, () -> {
                if (!BitPerfect.enabled(m)) BitPerfect.clear(m);
                // the open stream keeps its format: reopen the current song where it is
                LocalMusic.reopen();
                // refresh the status line once the switch has finished its own animation
                Spotify.MAIN.postDelayed(() -> { if (isAttachedToWindow()) rebuild(); }, 450);
            });
            bp.row(0, 0, BitPerfect.status(m), null, false, null);
            content.addView(bp, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.bp_note)));
            Widgets.Group npu = new Widgets.Group(m, m.getString(R.string.npu_group));
            npu.row(Icons.HEADPHONES, Ui.ACCENT, m.getString(R.string.bpa_title), NpuAudio.summary(m), true, v -> m.push(new BitPerfectAssistPage(m)));
            content.addView(npu, Widgets.MW);
        }
    }

    // ------------------------------------------------------------------ Bit-Perfect Assist (Overhauled Audiophile + NPU Hub)
    static final class BitPerfectAssistPage extends Sub {
        BitPerfectAssistPage(MainActivity m) { super(m, R.string.bpa_title); }

        @Override void build() {
            MainActivity m = main;
            boolean supported = NpuAudio.isSupported();
            boolean active = NpuAudio.enabled(m);
            AudioInfo.OutputSpec spec = AudioInfo.current(m);
            int tier = AudioInfo.hiResTier(m, spec);

            // 1) Crisp Signal-Path Telemetry Card (Source -> Processing -> Output)
            Widgets.Group spg = new Widgets.Group(m, m.getString(R.string.bpa_signal_path));
            spg.card.addView(buildSignalPathCard(m, spec, tier, active), Widgets.MW);
            content.addView(spg, Widgets.MW);

            // 2) Flagship SoC NPU Enhancement Hero + Master LiquidToggle
            Widgets.Group mg = new Widgets.Group(m, m.getString(R.string.npu_group));
            LinearLayout hero = new LinearLayout(m);
            hero.setOrientation(LinearLayout.HORIZONTAL);
            hero.setGravity(android.view.Gravity.CENTER_VERTICAL);
            hero.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));
            NpuAudio.ChipSpec curChip = NpuAudio.currentChipSpec();
            hero.addView(new NpuAudio.ChipArtView(m, curChip, NpuAudio.displaySoc(m)), new LinearLayout.LayoutParams(Ui.dp(56), Ui.dp(56)));
            LinearLayout hcol = new LinearLayout(m);
            hcol.setOrientation(LinearLayout.VERTICAL);
            hcol.setPadding(Ui.dp(14), 0, 0, 0);
            hcol.addView(Ui.text(m, NpuAudio.displaySoc(m), 16f, Ui.bold, Ui.text()), Widgets.MW);
            TextView stTv = Ui.text(m, NpuAudio.status(m), 12.5f, Ui.regular, supported ? Ui.ACCENT : Ui.text2());
            stTv.setSingleLine(false);
            LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            stLp.topMargin = Ui.dp(3);
            hcol.addView(stTv, stLp);
            hero.addView(hcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            mg.card.addView(hero, Widgets.MW);

            if (supported) {
                toggleRow(mg, Icons.HEADPHONES, m.getString(R.string.npu_title), NpuAudio.PREF_ON, false, () -> {
                    NpuAudio.apply(m);
                    Player.notifyAll0();
                    Spotify.MAIN.postDelayed(() -> { if (isAttachedToWindow()) rebuild(); }, 350);
                });
            } else {
                View r = mg.row(Icons.HEADPHONES, Ui.text3(), m.getString(R.string.npu_title), m.getString(R.string.eq_state_off), false, null);
                r.setAlpha(0.55f);
            }
            toggleRow(mg, Icons.APPEARANCE, m.getString(R.string.bpa_hires_glow), NpuAudio.PREF_HIRES_GLOW, true, Player::notifyAll0);
            mg.row(Icons.INFO, Ui.ACCENT, m.getString(R.string.bpa_supported_socs), m.getString(R.string.bpa_supported_socs_sub, NpuAudio.SUPPORTED_CHIPS.length), true, v -> m.push(new SupportedChipsetsPage(m)));
            content.addView(mg, Widgets.MW);

            // 3) Grouped sub-pages below NPU 음질 향상 for crisp readability & scannability
            Widgets.Group subG = new Widgets.Group(m, m.getString(R.string.bpa_categories));
            String dacSub = BitPerfect.enabled(m) ? m.getString(R.string.eq_state_on) : m.getString(R.string.eq_state_off);
            subG.row(Icons.DAC, Ui.ACCENT, m.getString(R.string.bpa_dac_section), dacSub, true, v -> m.push(new BitPerfectDacPage(m)));
            String dspSub = formatDspSummary(m);
            subG.row(Icons.SLIDERS, Ui.ACCENT, m.getString(R.string.bpa_dsp_section), dspSub, true, v -> m.push(new BitPerfectDspPage(m)));
            String tuneSub = supported ? (active ? (NpuAudio.strength(m) + "%") : m.getString(R.string.eq_state_off)) : m.getString(R.string.bpa_sub_unsupported);
            subG.row(Icons.WAVE, Ui.ACCENT, m.getString(R.string.bpa_tuning_page), tuneSub, true, v -> m.push(new BitPerfectTuningPage(m)));
            content.addView(subG, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.npu_note)));
        }

        private static String formatDspSummary(Context c) {
            int activeCount = 0;
            if (BitPerfect.replayGain(c)) activeCount++;
            if (BitPerfect.crossfeed(c)) activeCount++;
            if (BitPerfect.mono(c)) activeCount++;
            if (BitPerfect.balance(c) != 0) activeCount++;
            if (!"off".equals(BitPerfect.dither(c))) activeCount++;
            return activeCount == 0 ? c.getString(R.string.glass_default) : c.getString(R.string.bpa_active_count, activeCount);
        }

        static String formatBalance(Context c, int b) {
            if (b == 0) return c.getString(R.string.bpa_balance_center);
            return b < 0 ? ("L " + (-b) + "%") : ("R " + b + "%");
        }

        private static View buildSignalPathCard(MainActivity m, AudioInfo.OutputSpec spec, int tier, boolean npuOn) {
            LinearLayout col = new LinearLayout(m);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));

            String srcFmt = BitPerfect.sourceRate > 0
                    ? (BitPerfect.sourceBits + "-bit / " + String.format(java.util.Locale.US, "%.1f kHz", BitPerfect.sourceRate / 1000f))
                    : (Player.local() ? m.getString(R.string.source_local) : "Spotify");
            String procLabel = BitPerfect.isActive()
                    ? (BitPerfect.activeBitPerfect ? m.getString(R.string.bpa_proc_bp) : m.getString(R.string.bpa_proc_direct))
                    : (npuOn ? ("NPU DSP · " + BitPerfect.filter(m).toUpperCase(java.util.Locale.US)) : m.getString(R.string.bpa_proc_default));
            String outName = spec.deviceName.isEmpty() ? m.getString(R.string.this_device) : spec.deviceName;
            String outFmt = spec.formatLine().isEmpty() ? (spec.bits + "bit / " + spec.khzText()) : spec.formatLine();

            int tierColor = tier == AudioInfo.TIER_MASTER ? 0xFFA855F7
                    : (tier == AudioInfo.TIER_BLUE ? 0xFF38BDF8
                    : (tier == AudioInfo.TIER_GOLD ? 0xFFD4A017 : Ui.ACCENT));

            col.addView(pathStep(m, Icons.NOTE, Ui.text2(), m.getString(R.string.bpa_step_source), srcFmt), Widgets.MW);
            col.addView(pathConnector(m), Widgets.MW);
            col.addView(pathStep(m, Icons.WAVE, tierColor, m.getString(R.string.bpa_step_engine), procLabel), Widgets.MW);
            col.addView(pathConnector(m), Widgets.MW);
            col.addView(pathStep(m, AudioInfo.deviceIcon(spec), Ui.ACCENT, m.getString(R.string.bpa_step_output), outName + " · " + outFmt), Widgets.MW);
            return col;
        }

        private static View pathStep(Context c, int icon, int color, String tag, String value) {
            LinearLayout r = new LinearLayout(c);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(android.view.Gravity.CENTER_VERTICAL);
            FrameLayout dot = new FrameLayout(c);
            dot.setBackground(Ui.round(Ui.alpha(color, 0.16f), 100));
            dot.addView(new Icons.IconView(c, icon, 15, color), new FrameLayout.LayoutParams(Ui.dp(17), Ui.dp(17), android.view.Gravity.CENTER));
            r.addView(dot, new LinearLayout.LayoutParams(Ui.dp(30), Ui.dp(30)));
            LinearLayout txt = new LinearLayout(c);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setPadding(Ui.dp(11), 0, 0, 0);
            txt.addView(Ui.text(c, tag, 11f, Ui.semibold, Ui.text2()), Widgets.MW);
            txt.addView(Ui.text(c, value, 14f, Ui.semibold, Ui.text()), Widgets.MW);
            r.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            return r;
        }

        private static View pathConnector(Context c) {
            View v = new View(c);
            v.setBackgroundColor(Ui.separator());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(2), Ui.dp(10));
            lp.leftMargin = Ui.dp(14);
            lp.topMargin = Ui.dp(2);
            lp.bottomMargin = Ui.dp(2);
            v.setLayoutParams(lp);
            return v;
        }

        static View pillSectionLabel(Context c, String label) {
            TextView tv = Ui.text(c, label, 12.5f, Ui.semibold, Ui.text2());
            tv.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(4));
            return tv;
        }

        static View pillSelectorRow(Context c, String[] values, int[] labelRes, String current, boolean enabled, java.util.function.Consumer<String> onPick) {
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(c);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(10));
            for (int i = 0; i < values.length; i++) {
                final String val = values[i];
                boolean sel = val.equals(current);
                TextView pill = Ui.text(c, c.getString(labelRes[i]), 13f, sel ? Ui.bold : Ui.medium, sel ? 0xFFFFFFFF : Ui.text());
                pill.setGravity(android.view.Gravity.CENTER);
                pill.setPadding(Ui.dp(13), Ui.dp(8), Ui.dp(13), Ui.dp(8));
                pill.setBackground(Widgets.chipBg(sel ? Ui.ACCENT : Ui.chip()));
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) plp.leftMargin = Ui.dp(8);
                if (enabled) {
                    pill.setOnClickListener(v -> onPick.accept(val));
                    Ui.press(pill, 0.94f);
                } else {
                    pill.setAlpha(0.5f);
                }
                row.addView(pill, plp);
            }
            hs.addView(row);
            return hs;
        }

        static View sampleRateRow(MainActivity m, Runnable onChange) {
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(m);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(m);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(10));
            int cur = BitPerfect.targetSampleRate(m);
            for (int i = 0; i < BitPerfect.SAMPLE_RATES.length; i++) {
                final int rate = BitPerfect.SAMPLE_RATES[i];
                boolean sel = rate == cur;
                TextView pill = Ui.text(m, BitPerfect.formatRateLabel(m, rate), 13f, sel ? Ui.bold : Ui.medium, sel ? 0xFFFFFFFF : Ui.text());
                pill.setGravity(android.view.Gravity.CENTER);
                pill.setPadding(Ui.dp(13), Ui.dp(8), Ui.dp(13), Ui.dp(8));
                pill.setBackground(Widgets.chipBg(sel ? Ui.ACCENT : Ui.chip()));
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) plp.leftMargin = Ui.dp(8);
                pill.setOnClickListener(v -> {
                    MainActivity.prefs(m).edit().putInt(BitPerfect.PREF_SAMPLE_RATE, rate).apply();
                    LocalMusic.reopen();
                    if (onChange != null) onChange.run();
                });
                Ui.press(pill, 0.94f);
                row.addView(pill, plp);
            }
            hs.addView(row);
            return hs;
        }

        static void addTuningSlider(Widgets.Group g, MainActivity m, int titleRes, String key, int curPct, boolean interactive, NpuAudio.CurveView curve) {
            View row = g.row(0, 0, m.getString(titleRes), curPct + "%", false, null);
            Widgets.GlassSlider sl = new Widgets.GlassSlider(m, curPct / 100f, 20);
            if (!interactive) {
                row.setAlpha(0.5f);
                sl.setAlpha(0.45f);
                sl.setEnabled(false);
            } else {
                sl.change = v -> {
                    int pct = Math.round(v * 100f);
                    NpuAudio.setParam(m, key, pct);
                    Object tv = row.getTag();
                    if (tv instanceof TextView) ((TextView) tv).setText(pct + "%");
                    if (curve != null) curve.invalidate();
                };
            }
            g.card.addView(sl, Widgets.MW);
        }
    }

    // ---- Sub-page 1: USB DAC & Hardware Output ----
    static final class BitPerfectDacPage extends Sub {
        BitPerfectDacPage(MainActivity m) { super(m, R.string.bpa_dac_section); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group dacG = new Widgets.Group(m, m.getString(R.string.bpa_dac_section));
            dacG.row(Icons.DAC, Ui.ACCENT, m.getString(R.string.bpa_dac_specs), BitPerfect.dacProfileSummary(m), false, null);
            toggleRow(dacG, Icons.DEVICE, m.getString(R.string.bp_title), BitPerfect.PREF, false, () -> {
                if (!BitPerfect.enabled(m)) BitPerfect.clear(m);
                LocalMusic.reopen();
                Spotify.MAIN.postDelayed(() -> { if (isAttachedToWindow()) rebuild(); }, 400);
            });
            content.addView(dacG, Widgets.MW);

            Widgets.Group cfgG = new Widgets.Group(m, m.getString(R.string.bpa_output_mode));
            cfgG.card.addView(BitPerfectAssistPage.pillSectionLabel(m, m.getString(R.string.bpa_output_mode)), Widgets.MW);
            cfgG.card.addView(BitPerfectAssistPage.pillSelectorRow(m, BitPerfect.OUTPUT_MODES, BitPerfect.OUTPUT_MODE_LABELS, BitPerfect.outputMode(m), true, val -> {
                MainActivity.prefs(m).edit().putString(BitPerfect.PREF_OUTPUT_MODE, val).apply();
                LocalMusic.reopen();
                rebuild();
            }), Widgets.MW);
            cfgG.card.addView(BitPerfectAssistPage.pillSectionLabel(m, m.getString(R.string.bpa_sample_rate)), Widgets.MW);
            cfgG.card.addView(BitPerfectAssistPage.sampleRateRow(m, this::rebuild), Widgets.MW);
            cfgG.card.addView(BitPerfectAssistPage.pillSectionLabel(m, m.getString(R.string.bpa_buffer)), Widgets.MW);
            String[] bufKeys = {"20", "45", "90"};
            cfgG.card.addView(BitPerfectAssistPage.pillSelectorRow(m, bufKeys, BitPerfect.BUFFER_LABELS, String.valueOf(BitPerfect.bufferMs(m)), true, val -> {
                MainActivity.prefs(m).edit().putInt(BitPerfect.PREF_BUFFER_MS, Integer.parseInt(val)).apply();
                rebuild();
            }), Widgets.MW);
            content.addView(cfgG, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.bp_note)));
        }
    }

    // ---- Sub-page 2: Sound Fine-Tuning (DSP & Filters) ----
    static final class BitPerfectDspPage extends Sub {
        BitPerfectDspPage(MainActivity m) { super(m, R.string.bpa_dsp_section); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group filtG = new Widgets.Group(m, m.getString(R.string.bpa_filter));
            filtG.card.addView(BitPerfectAssistPage.pillSectionLabel(m, m.getString(R.string.bpa_dither)), Widgets.MW);
            filtG.card.addView(BitPerfectAssistPage.pillSelectorRow(m, BitPerfect.DITHERS, BitPerfect.DITHER_LABELS, BitPerfect.dither(m), true, val -> {
                MainActivity.prefs(m).edit().putString(BitPerfect.PREF_DITHER, val).apply();
                NpuAudio.apply(m, true);
                rebuild();
            }), Widgets.MW);
            filtG.card.addView(BitPerfectAssistPage.pillSectionLabel(m, m.getString(R.string.bpa_filter)), Widgets.MW);
            filtG.card.addView(BitPerfectAssistPage.pillSelectorRow(m, BitPerfect.FILTERS, BitPerfect.FILTER_LABELS, BitPerfect.filter(m), true, val -> {
                MainActivity.prefs(m).edit().putString(BitPerfect.PREF_FILTER, val).apply();
                NpuAudio.apply(m, true);
                rebuild();
            }), Widgets.MW);
            content.addView(filtG, Widgets.MW);

            Widgets.Group dspG = new Widgets.Group(m, m.getString(R.string.bpa_dsp_section));
            toggleRow(dspG, Icons.WAVE, m.getString(R.string.bpa_replaygain), BitPerfect.PREF_REPLAYGAIN, false, () -> {
                LocalMusic.applyChannelBalance();
            });
            toggleRow(dspG, Icons.HEADPHONES, m.getString(R.string.bpa_crossfeed), BitPerfect.PREF_CROSSFEED, false, () -> NpuAudio.apply(m, true));
            toggleRow(dspG, Icons.VOLUME, m.getString(R.string.bpa_mono), BitPerfect.PREF_MONO, false, () -> NpuAudio.apply(m, true));
            int curBal = BitPerfect.balance(m);
            View balRow = dspG.row(Icons.SLIDERS, Ui.ACCENT, m.getString(R.string.bpa_balance), BitPerfectAssistPage.formatBalance(m, curBal), false, null);
            Widgets.GlassSlider balSl = new Widgets.GlassSlider(m, (curBal + 100) / 200f, 20);
            balSl.change = v -> {
                int b = Math.round(v * 200f) - 100;
                if (Math.abs(b) < 6) b = 0;
                MainActivity.prefs(m).edit().putInt(BitPerfect.PREF_BALANCE, b).apply();
                Object tv = balRow.getTag();
                if (tv instanceof TextView) ((TextView) tv).setText(BitPerfectAssistPage.formatBalance(m, b));
                LocalMusic.applyChannelBalance();
            };
            dspG.card.addView(balSl, Widgets.MW);
            content.addView(dspG, Widgets.MW);
        }
    }

    // ---- Sub-page 3: NPU Profile, Curve, A/B Compare & 6-Band Tuning ----
    static final class BitPerfectTuningPage extends Sub {
        BitPerfectTuningPage(MainActivity m) { super(m, R.string.bpa_tuning_page); }

        @Override void build() {
            MainActivity m = main;
            boolean supported = NpuAudio.isSupported();
            boolean active = NpuAudio.enabled(m);

            NpuAudio.CurveView curveView = new NpuAudio.CurveView(m);
            Widgets.Group cg = new Widgets.Group(m, m.getString(R.string.bpa_curve));
            cg.card.addView(curveView, Widgets.MW);
            if (supported && active) {
                TextView abBtn = Ui.text(m, m.getString(R.string.bpa_ab_hold), 13.5f, Ui.semibold, Ui.ACCENT);
                abBtn.setClickable(true);
                abBtn.setGravity(android.view.Gravity.CENTER);
                abBtn.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
                abBtn.setBackground(Ui.round(Ui.alpha(Ui.ACCENT, 0.14f), 14));
                LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                abLp.setMargins(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(14));
                abBtn.setOnTouchListener((v, ev) -> {
                    int act = ev.getActionMasked();
                    if (act == android.view.MotionEvent.ACTION_DOWN) {
                        if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                        NpuAudio.setBypassHold(m, true);
                        abBtn.setText(R.string.bpa_ab_bypassing);
                        abBtn.setBackground(Ui.round(Ui.alpha(0xFFFF9F0A, 0.28f), 14));
                        abBtn.setTextColor(0xFFFF9F0A);
                        curveView.invalidate();
                        return true;
                    } else if (act == android.view.MotionEvent.ACTION_UP || act == android.view.MotionEvent.ACTION_CANCEL) {
                        if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(false);
                        NpuAudio.setBypassHold(m, false);
                        abBtn.setText(R.string.bpa_ab_hold);
                        abBtn.setBackground(Ui.round(Ui.alpha(Ui.ACCENT, 0.14f), 14));
                        abBtn.setTextColor(Ui.ACCENT);
                        curveView.invalidate();
                        return true;
                    }
                    return true;
                });
                cg.card.addView(abBtn, abLp);
            }
            content.addView(cg, Widgets.MW);

            Widgets.Group pg = new Widgets.Group(m, m.getString(R.string.bpa_profile));
            pg.card.addView(BitPerfectAssistPage.pillSelectorRow(m, NpuAudio.PROFILES, NpuAudio.PROFILE_NAMES, NpuAudio.profile(m), supported, val -> {
                for (int i = 0; i < NpuAudio.PROFILES.length; i++) {
                    if (NpuAudio.PROFILES[i].equals(val)) {
                        NpuAudio.setProfile(m, i);
                        if (!NpuAudio.enabled(m)) NpuAudio.setEnabled(m, true);
                        rebuild();
                        return;
                    }
                }
            }), Widgets.MW);
            pg.card.addView(BitPerfectAssistPage.pillSectionLabel(m, m.getString(R.string.bpa_harmonics)), Widgets.MW);
            pg.card.addView(BitPerfectAssistPage.pillSelectorRow(m, NpuAudio.HARMONICS, NpuAudio.HARMONIC_NAMES, NpuAudio.harmonics(m), supported && active, val -> {
                NpuAudio.setHarmonics(m, val);
                rebuild();
            }), Widgets.MW);
            content.addView(pg, Widgets.MW);

            Widgets.Group tg = new Widgets.Group(m, m.getString(R.string.bpa_tuning));
            BitPerfectAssistPage.addTuningSlider(tg, m, R.string.bpa_strength, NpuAudio.PREF_STRENGTH, NpuAudio.strength(m), supported && active, curveView);
            BitPerfectAssistPage.addTuningSlider(tg, m, R.string.bpa_air, NpuAudio.PREF_AIR, NpuAudio.air(m), supported && active, curveView);
            BitPerfectAssistPage.addTuningSlider(tg, m, R.string.bpa_dyn, NpuAudio.PREF_DYN, NpuAudio.dyn(m), supported && active, curveView);
            BitPerfectAssistPage.addTuningSlider(tg, m, R.string.bpa_vocal, NpuAudio.PREF_VOCAL, NpuAudio.vocal(m), supported && active, curveView);
            BitPerfectAssistPage.addTuningSlider(tg, m, R.string.bpa_bass, NpuAudio.PREF_BASS, NpuAudio.bass(m), supported && active, curveView);
            BitPerfectAssistPage.addTuningSlider(tg, m, R.string.bpa_space, NpuAudio.PREF_SPACE, NpuAudio.space(m), supported && active, curveView);
            if (supported) {
                toggleRow(tg, Icons.WAVE, m.getString(R.string.bpa_limiter), NpuAudio.PREF_LIMITER, true, () -> NpuAudio.apply(m, true));
                toggleRow(tg, Icons.DEVICE, m.getString(R.string.bpa_per_device), NpuAudio.PREF_PER_DEVICE, true, null);
            }
            content.addView(tg, Widgets.MW);
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            NpuAudio.setBypassHold(main, false);
        }
    }

    // ------------------------------------------------------------------ Supported Chipsets (15 Flagship SoCs)
    static final class SupportedChipsetsPage extends Sub {
        SupportedChipsetsPage(MainActivity m) { super(m, R.string.bpa_supported_socs); }

        @Override void build() {
            MainActivity m = main;
            NpuAudio.ChipSpec current = NpuAudio.currentChipSpec();
            addVendorGroup(m, "Qualcomm Snapdragon", NpuAudio.VENDOR_QUALCOMM, current);
            addVendorGroup(m, "MediaTek Dimensity", NpuAudio.VENDOR_MEDIATEK, current);
            addVendorGroup(m, "Samsung Exynos", NpuAudio.VENDOR_SAMSUNG, current);
            addVendorGroup(m, "Google Tensor", NpuAudio.VENDOR_GOOGLE, current);
        }

        /** 9.5.31: one row per silicon family (model number), e.g. "MT6991 계열 — 디멘시티 9400 / 9400+ / 9500s". */
        private void addVendorGroup(MainActivity m, String title, int vendor, NpuAudio.ChipSpec current) {
            Widgets.Group g = new Widgets.Group(m, title);
            boolean first = true;
            for (java.util.List<NpuAudio.ChipSpec> fam : NpuAudio.chipFamilies(vendor)) {
                NpuAudio.ChipSpec cs = fam.get(0);
                boolean here = false;
                for (NpuAudio.ChipSpec x : fam) if (current != null && current.id.equals(x.id)) { cs = x; here = true; }
                if (!here) for (NpuAudio.ChipSpec x : fam) if (x.drawableRes != 0) { cs = x; break; }
                if (!first) {
                    View div = new View(m);
                    div.setBackgroundColor(Ui.separator());
                    LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(0.6f)));
                    dlp.leftMargin = Ui.dp(76);
                    g.card.addView(div, dlp);
                }
                first = false;
                LinearLayout row = new LinearLayout(m);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.dp(14), Ui.dp(10), Ui.dp(16), Ui.dp(10));
                boolean showArt = cs.drawableRes != 0 || !"S5E9975".equals(cs.id);
                if (showArt) {
                    row.addView(new NpuAudio.ChipArtView(m, cs, cs.id), new LinearLayout.LayoutParams(Ui.dp(50), Ui.dp(50)));
                }
                LinearLayout col = new LinearLayout(m);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(showArt ? Ui.dp(12) : Ui.dp(2), 0, Ui.dp(8), 0);
                String famName = cs.family().isEmpty() ? m.getString(R.string.bpa_family_unknown) : m.getString(R.string.bpa_family, cs.family());
                col.addView(Ui.text(m, famName, 15f, Ui.semibold, Ui.text()), Widgets.MW);
                // "디멘시티 9400 / 9400+ / 9500s": the vendor name once, then the variants
                StringBuilder names = new StringBuilder();
                String firstName = fam.get(0).displayName(m);
                int cut = firstName.lastIndexOf(' ');
                String prefix = cut > 0 ? firstName.substring(0, cut + 1) : "";
                for (NpuAudio.ChipSpec x : fam) {
                    String n = x.displayName(m);
                    if (names.length() > 0) { names.append(" / "); if (!prefix.isEmpty() && n.startsWith(prefix)) n = n.substring(prefix.length()); }
                    names.append(n);
                }
                TextView variants = Ui.text(m, names.toString(), 13.5f, Ui.medium, Ui.text());
                LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                vlp.topMargin = Ui.dp(1);
                col.addView(variants, vlp);
                TextView sub = Ui.text(m, cs.npu, 12f, Ui.regular, Ui.text2());
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                slp.topMargin = Ui.dp(2);
                col.addView(sub, slp);
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (current != null && current.id.equals(cs.id)) {
                    TextView tag = Ui.text(m, m.getString(R.string.bpa_current_device), 11.5f, Ui.semibold, Ui.ACCENT);
                    tag.setPadding(Ui.dp(9), Ui.dp(4), Ui.dp(9), Ui.dp(4));
                    tag.setBackground(Ui.round(Ui.alpha(Ui.ACCENT, 0.14f), 100));
                    row.addView(tag, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                }
                g.card.addView(row, Widgets.MW);
            }
            content.addView(g, Widgets.MW);
        }
    }

    // ------------------------------------------------------------------ equalizer
    static final class EqPage extends Sub {
        EqPage(MainActivity m) { super(m, R.string.eq_title); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group g = new Widgets.Group(m, null);
            toggleRow(g, Icons.WAVE, m.getString(R.string.eq_use), Eq.PREF_ON, false, () -> { Eq.apply(m); rebuildSoon(); });
            content.addView(g, Widgets.MW);
            // the ten bands in a card
            Widgets.Group bg = new Widgets.Group(m, m.getString(R.string.eq_bands));
            Eq.Bands bands = new Eq.Bands(m);
            bands.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
            bands.changed = this::rebuildSoon;
            bg.card.addView(bands, Widgets.MW);
            content.addView(bg, Widgets.MW);
            Widgets.Group pg = new Widgets.Group(m, m.getString(R.string.eq_presets));
            int cur = MainActivity.prefs(m).getInt(Eq.PREF_PRESET, 0);
            for (int i = 0; i < Eq.PRESET_NAMES.length; i++) {
                final int idx = i;
                pg.option(m.getString(Eq.PRESET_NAMES[i]), i == cur, v -> {
                    Eq.setPreset(m, idx);
                    if (!Eq.on(m)) Eq.setOn(m, true);
                    rebuild();
                });
            }
            if (cur < 0) pg.option(m.getString(R.string.eq_custom), true, null);
            content.addView(pg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.eq_note)));
        }

        /** Refresh the preset ticks once a slider or switch has settled (not mid-gesture). */
        private void rebuildSoon() { Spotify.MAIN.postDelayed(() -> { if (isAttachedToWindow()) rebuild(); }, 350); }
    }

    // ------------------------------------------------------------------ lyrics
    static final class LyricsPage extends Sub {
        LyricsPage(MainActivity m) { super(m, R.string.set_lyrics); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group g = new Widgets.Group(m, null);
            toggleRow(g, Icons.LYRICS, m.getString(R.string.lyrics_online), "lyrics", true, Lyrics::settingsChanged);
            toggleRow(g, Icons.GLOBE, m.getString(R.string.lyrics_ko_trans), Lyrics.PREF_KO_TRANS, true, () -> Lyrics.clearCache(m));
            // L1 (user 2026-12-01): the Hangul pronunciation line under Japanese lyrics (Korean app only)
            if (LyricsPron.wanted(m)) toggleRow(g, Icons.LYRICS, m.getString(R.string.lyrics_pron), LyricsPron.PREF, true, Lyrics::settingsChanged);
            // (F1, user 2026-12-01: the lyric lines' size, 80–150% in 5% steps)
            float sc = NowPlaying.lyricsScale(m);
            float span = NowPlaying.LYRICS_SCALE_MAX - NowPlaying.LYRICS_SCALE_MIN;
            View sr = g.row(Icons.LYRICS, Ui.ACCENT, m.getString(R.string.lyrics_size), Math.round(sc * 100) + "%", false, null);
            Widgets.GlassSlider ss = new Widgets.GlassSlider(m, (sc - NowPlaying.LYRICS_SCALE_MIN) / span, Math.round(span / 0.05f));
            ss.change = v -> {
                float x = Math.round((NowPlaying.LYRICS_SCALE_MIN + v * span) * 20f) / 20f;
                MainActivity.prefs(m).edit().putFloat(NowPlaying.PREF_LYRICS_SCALE, x).apply();
                Object tv = sr.getTag();
                if (tv instanceof TextView) ((TextView) tv).setText(Math.round(x * 100) + "%");
                if (m.np != null) m.np.lyricsSizeChanged();
            };
            g.card.addView(ss, Widgets.MW);
            content.addView(g, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.lyrics_ko_trans_note)));
            if (LyricsPron.wanted(m)) content.addView(Widgets.caption(m, m.getString(R.string.lyrics_pron_note)));

            // 9.5.31: "Namuwiki first" became a general "ask this provider first"
            Widgets.Group prg = new Widgets.Group(m, m.getString(R.string.lyrics_priority));
            String prio = Lyrics.priority(m);
            prg.row(Icons.STAR, Ui.ACCENT, m.getString(R.string.lyrics_priority),
                    Lyrics.PRIORITY_AUTO.equals(prio) ? m.getString(R.string.lyrics_priority_auto) : Lyrics.providerName(prio), true, v -> pickPriority());
            content.addView(prg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.lyrics_priority_note)));

            Widgets.Group pg = new Widgets.Group(m, m.getString(R.string.lyrics_providers));
            for (int i = 0; i < Lyrics.PROVIDER_IDS.length; i++) {
                String id = Lyrics.PROVIDER_IDS[i];
                String label = Lyrics.PROVIDER_NAMES[i];
                boolean def = Lyrics.isProviderEnabled(m, id);   // Namuwiki: on in a Korean app
                toggleRow(pg, Lyrics.SRC_NAMU.equals(id) || Lyrics.SRC_GENIUS.equals(id) ? Icons.LINK : Icons.NOTE, label, Lyrics.providerPrefKey(id), def, () -> { Lyrics.clearCache(m); rebuild(); });
            }
            pg.row(Icons.LINK, Ui.ACCENT, m.getString(R.string.mxm_key),
                    Lyrics.musixmatchKeySet(m) ? m.getString(R.string.key_set) : m.getString(R.string.not_set), true,
                    v -> editSecret(m.getString(R.string.mxm_key), m.getString(R.string.mxm_key_help), Lyrics.PREF_MXM_KEY));
            content.addView(pg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.mxm_key_note)));
            content.addView(Widgets.caption(m, m.getString(R.string.lyrics_namuwiki_note)));
            content.addView(Widgets.caption(m, m.getString(R.string.lyrics_genius_note)));

            // machine translation (off by default)
            Widgets.Group mg = new Widgets.Group(m, m.getString(R.string.mt_group));
            String eng = LyricsTranslate.engine(m);
            mg.row(Icons.GLOBE, Ui.ACCENT, m.getString(R.string.mt_engine), LyricsTranslate.engineName(m, eng), true, v -> pickEngine());
            if (LyricsTranslate.DEEPL.equals(eng))
                mg.row(Icons.LINK, Ui.ACCENT, "DeepL " + m.getString(R.string.mt_key), keyState(LyricsTranslate.KEY_DEEPL), true,
                        v -> editSecret("DeepL " + m.getString(R.string.mt_key), m.getString(R.string.mt_key_help_deepl), LyricsTranslate.KEY_DEEPL));
            if (LyricsTranslate.GOOGLE.equals(eng))
                mg.row(Icons.LINK, Ui.ACCENT, "Google " + m.getString(R.string.mt_key), keyState(LyricsTranslate.KEY_GOOGLE), true,
                        v -> editSecret("Google " + m.getString(R.string.mt_key), m.getString(R.string.mt_key_help_google), LyricsTranslate.KEY_GOOGLE));
            if (LyricsTranslate.PAPAGO.equals(eng)) {
                mg.row(Icons.LINK, Ui.ACCENT, "Papago Client ID", keyState(LyricsTranslate.KEY_PAPAGO_ID), true,
                        v -> editSecret("Papago Client ID", m.getString(R.string.mt_key_help_papago), LyricsTranslate.KEY_PAPAGO_ID));
                mg.row(Icons.LINK, Ui.ACCENT, "Papago Client Secret", keyState(LyricsTranslate.KEY_PAPAGO_SECRET), true,
                        v -> editSecret("Papago Client Secret", m.getString(R.string.mt_key_help_papago), LyricsTranslate.KEY_PAPAGO_SECRET));
            }
            content.addView(mg, Widgets.MW);
            if (LyricsTranslate.DEVICE.equals(eng) && !LyricsTranslate.deviceAvailable(m))
                content.addView(Widgets.caption(m, m.getString(R.string.mt_device_unavailable)));
            content.addView(Widgets.caption(m, m.getString(R.string.mt_note)));

            Widgets.Group cg = new Widgets.Group(m, null);
            cg.row(Icons.CLOSE, Ui.ACCENT, m.getString(R.string.lyrics_clear_cache), null, false, v -> {
                LyricsTransMemory.clear(m);   // (only this button empties the kept translations)
                Lyrics.clearCache(m);
                Toast.makeText(m, R.string.cleared, Toast.LENGTH_SHORT).show();
            });
            content.addView(cg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.lyrics_note)));
        }

        private String keyState(String key) {
            return SecureVault.has(MainActivity.prefs(main), key) ? main.getString(R.string.key_set) : main.getString(R.string.not_set);
        }

        private void pickPriority() {
            MainActivity m = main;
            List<String> ids = new ArrayList<>(), names = new ArrayList<>();
            ids.add(Lyrics.PRIORITY_AUTO); names.add(m.getString(R.string.lyrics_priority_auto));
            for (int i = 0; i < Lyrics.PROVIDER_IDS.length; i++) {
                if (!Lyrics.isProviderEnabled(m, Lyrics.PROVIDER_IDS[i])) continue;   // only providers that are switched on
                ids.add(Lyrics.PROVIDER_IDS[i]); names.add(Lyrics.PROVIDER_NAMES[i]);
            }
            int cur = Math.max(0, ids.indexOf(Lyrics.priority(m)));
            new AlertDialog.Builder(m)
                    .setTitle(R.string.lyrics_priority)
                    .setSingleChoiceItems(names.toArray(new String[0]), cur, (d, w) -> {
                        MainActivity.prefs(m).edit().putString(Lyrics.PREF_PRIORITY, ids.get(w)).apply();
                        d.dismiss();
                        Lyrics.clearCache(m);
                        rebuild();
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        }

        private void pickEngine() {
            MainActivity m = main;
            String[] names = new String[LyricsTranslate.ENGINES.length];
            for (int i = 0; i < names.length; i++) names[i] = LyricsTranslate.engineName(m, LyricsTranslate.ENGINES[i]);
            int cur = Math.max(0, java.util.Arrays.asList(LyricsTranslate.ENGINES).indexOf(LyricsTranslate.engine(m)));
            new AlertDialog.Builder(m)
                    .setTitle(R.string.mt_engine)
                    .setSingleChoiceItems(names, cur, (d, w) -> {
                        MainActivity.prefs(m).edit().putString(LyricsTranslate.PREF_ENGINE, LyricsTranslate.ENGINES[w]).apply();
                        d.dismiss();
                        Lyrics.clearCache(m);
                        rebuild();
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        }

        /** API keys are stored encrypted (SecureVault) and never shown back in full. */
        private void editSecret(String title, String help, String key) {
            MainActivity m = main;
            EditText e = new EditText(m);
            e.setSingleLine(true);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            e.setHint(SecureVault.has(MainActivity.prefs(m), key) ? m.getString(R.string.key_set) : "");
            FrameLayout f = new FrameLayout(m);
            f.setPadding(Ui.dp(22), Ui.dp(8), Ui.dp(22), 0);
            f.addView(e);
            new AlertDialog.Builder(m)
                    .setTitle(title)
                    .setMessage(help)
                    .setView(f)
                    .setPositiveButton(R.string.save, (d, w) -> {
                        String v = e.getText().toString().trim();
                        if (v.isEmpty()) return;
                        SecureVault.put(MainActivity.prefs(m), key, v);
                        Lyrics.clearCache(m);
                        rebuild();
                    })
                    .setNeutralButton(R.string.key_remove, (d, w) -> {
                        SecureVault.remove(MainActivity.prefs(m), key);
                        Lyrics.clearCache(m);
                        rebuild();
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        }
    }

    // ------------------------------------------------------------------ scrobbling (F1)
    static final class ScrobblePage extends Sub {
        ScrobblePage(MainActivity m) { super(m, R.string.scrobble); }

        @Override void build() {
            MainActivity m = main;
            android.content.SharedPreferences p = MainActivity.prefs(m);
            Widgets.Group lf = new Widgets.Group(m, "Last.fm");
            if (Scrobbler.lastfmOn(m)) {
                lf.row(Icons.CHECK, Ui.ACCENT, m.getString(R.string.scrobble_connected, p.getString(Scrobbler.P_LF_USER, "")), null, false, null);
                lf.row(Icons.LOGOUT, Ui.ACCENT, m.getString(R.string.scrobble_disconnect), null, false, v -> { Scrobbler.disconnectLastfm(m); rebuild(); });
            } else lf.row(Icons.LINK, Ui.ACCENT, m.getString(R.string.lastfm_connect), null, true, v -> lastfmDialog());
            content.addView(lf, Widgets.MW);
            Widgets.Group lb = new Widgets.Group(m, "ListenBrainz");
            if (Scrobbler.listenBrainzOn(m)) {
                lb.row(Icons.CHECK, Ui.ACCENT, m.getString(R.string.scrobble_connected, p.getString(Scrobbler.P_LB_USER, "")), null, false, null);
                lb.row(Icons.LOGOUT, Ui.ACCENT, m.getString(R.string.scrobble_disconnect), null, false, v -> { Scrobbler.disconnectListenBrainz(m); rebuild(); });
            } else lb.row(Icons.LINK, Ui.ACCENT, m.getString(R.string.lb_connect), null, true, v -> listenBrainzDialog());
            content.addView(lb, Widgets.MW);
            Widgets.Group o = new Widgets.Group(m, null);
            toggleRow(o, Icons.SPOTIFY, m.getString(R.string.scrobble_spotify), Scrobbler.P_SPOTIFY, false, null);
            int n = Scrobbler.pendingCount(m);
            if (n > 0) o.row(Icons.CLOCK, Ui.ACCENT, m.getString(R.string.scrobble_pending, n), null, false, v -> Scrobbler.flush(m));
            content.addView(o, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.scrobble_note)));
        }

        private EditText field(LinearLayout form, int hint, boolean secret) {
            EditText e = new EditText(main);
            e.setSingleLine(true);
            e.setHint(hint);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    | (secret ? InputType.TYPE_TEXT_VARIATION_PASSWORD : 0));
            form.addView(e, Widgets.MW);
            return e;
        }

        private LinearLayout form() {
            LinearLayout f = new LinearLayout(main);
            f.setOrientation(LinearLayout.VERTICAL);
            f.setPadding(Ui.dp(22), Ui.dp(8), Ui.dp(22), 0);
            return f;
        }

        private void lastfmDialog() {
            MainActivity m = main;
            LinearLayout f = form();
            EditText key = field(f, R.string.api_key, true), secret = field(f, R.string.api_secret, true);
            EditText user = field(f, R.string.username, false), pass = field(f, R.string.password, true);
            new AlertDialog.Builder(m)
                    .setTitle(R.string.lastfm_connect)
                    .setMessage(R.string.lastfm_help)
                    .setView(f)
                    .setPositiveButton(R.string.connect, (d, w) -> {
                        String k = key.getText().toString().trim(), s = secret.getText().toString().trim();
                        String u = user.getText().toString().trim(), pw = pass.getText().toString();
                        if (k.isEmpty() || s.isEmpty() || u.isEmpty() || pw.isEmpty()) return;
                        Scrobbler.connectLastfm(m, k, s, u, pw, err -> {
                            if (err != null) android.widget.Toast.makeText(m, m.getString(R.string.scrobble_failed, err), android.widget.Toast.LENGTH_LONG).show();
                            if (isAttachedToWindow()) rebuild();
                        });
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        }

        private void listenBrainzDialog() {
            MainActivity m = main;
            LinearLayout f = form();
            EditText token = field(f, R.string.lb_token, true);
            new AlertDialog.Builder(m)
                    .setTitle(R.string.lb_connect)
                    .setMessage(R.string.lb_help)
                    .setView(f)
                    .setPositiveButton(R.string.connect, (d, w) -> {
                        String t = token.getText().toString().trim();
                        if (t.isEmpty()) return;
                        Scrobbler.connectListenBrainz(m, t, err -> {
                            if (err != null) android.widget.Toast.makeText(m, m.getString(R.string.scrobble_failed, err), android.widget.Toast.LENGTH_LONG).show();
                            if (isAttachedToWindow()) rebuild();
                        });
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        }
    }

    // ------------------------------------------------------------------ storage
    static final class StoragePage extends Sub {
        StoragePage(MainActivity m) { super(m, R.string.set_storage); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group g = new Widgets.Group(m, m.getString(R.string.image_cache));
            View r = g.row(Icons.STORAGE, Ui.ACCENT, m.getString(R.string.cache_size), size(Img.dir), false, null);
            g.row(Icons.CLOSE, Ui.ACCENT, m.getString(R.string.clear_cache), null, false, v -> {
                File[] fs = Img.dir.listFiles();
                if (fs != null) for (File f : fs) f.delete();
                Object tv = r.getTag();
                if (tv instanceof TextView) ((TextView) tv).setText(size(Img.dir));
                Toast.makeText(m, R.string.cleared, Toast.LENGTH_SHORT).show();
            });
            content.addView(g, Widgets.MW);
            // settings to a file and back (F1 #29); sign-ins and keys stay out of it
            Widgets.Group b = new Widgets.Group(m, m.getString(R.string.backup_group));
            b.row(Icons.DOWNLOAD, Ui.ACCENT, m.getString(R.string.backup_export), null, true, v -> SettingsBackup.pickExport(m));
            b.row(Icons.STORAGE, Ui.ACCENT, m.getString(R.string.backup_import), null, true, v -> SettingsBackup.pickImport(m));
            content.addView(b, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.backup_note)));
        }

        static String size(File dir) {
            long n = 0;
            File[] fs = dir == null ? null : dir.listFiles();
            if (fs != null) for (File f : fs) n += f.length();
            return n < 1024 * 1024 ? (n / 1024) + " KB" : String.format(java.util.Locale.US, "%.1f MB", n / 1048576.0);
        }
    }

    // ------------------------------------------------------------------ about
    static final class AboutPage extends Sub {
        AboutPage(MainActivity m) { super(m, R.string.set_about); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group g = new Widgets.Group(m, null);
            g.row(Icons.INFO, Ui.ACCENT, m.getString(R.string.version), MainActivity.VERSION, false, null);
            g.row(Icons.NOTE, Ui.ACCENT, m.getString(R.string.music_service), "Spotify · " + m.getString(R.string.source_local), false, null);
            g.row(Icons.LYRICS, Ui.ACCENT, m.getString(R.string.lyrics_source), "LRCLIB · NetEase · QQ · Kugou · SimpMusic · lyrics.ovh", false, null);
            content.addView(g, Widgets.MW);
            // updates from the GitHub releases
            Widgets.Group u = new Widgets.Group(m, m.getString(R.string.upd_group));
            View[] holder = new View[1];
            View checkRow = u.row(Icons.DOWNLOAD, Ui.ACCENT, m.getString(R.string.upd_check), MainActivity.VERSION, true, v -> {
                Object tv = holder[0].getTag();
                if (tv instanceof TextView) ((TextView) tv).setText(R.string.loading);
                Updater.check((r, err) -> {
                    String s = err != null ? m.getString(R.string.upd_failed) : r == null ? m.getString(R.string.upd_latest) : m.getString(R.string.upd_available, r.version);
                    if (tv instanceof TextView) ((TextView) tv).setText(s);
                    else Toast.makeText(m, s, Toast.LENGTH_SHORT).show();
                    if (r != null) Updater.offer(m, r);
                });
            });
            holder[0] = checkRow;
            toggleRow(u, Icons.CLOCK, m.getString(R.string.upd_auto), Updater.PREF_AUTO, true, null);
            content.addView(u, Widgets.MW);
            if (FrameStats.enabled) {
                // debug builds: share where frames dropped since the last report (then a new recording starts)
                Widgets.Group d = new Widgets.Group(m, null);
                d.row(Icons.WAVE, Ui.ACCENT, m.getString(R.string.frame_report), FrameStats.summaryLine(), true, v -> {
                    android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND)
                            .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, FrameStats.report(true));
                    m.startActivity(android.content.Intent.createChooser(send, m.getString(R.string.frame_report)));
                });
                content.addView(d, Widgets.MW);
            }
            TextView t = (TextView) Widgets.caption(m, m.getString(R.string.about_note));
            content.addView(t);
            content.addView(Widgets.caption(m, m.getString(R.string.about_based_on)));
        }
    }
}
