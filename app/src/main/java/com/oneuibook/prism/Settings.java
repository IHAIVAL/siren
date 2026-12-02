package com.oneuibook.prism;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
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
            // (user 2026-12-02: the bottom bar's tabs, their order, the source switch, folding and the search side)
            app.row(Icons.SIDEBAR, Ui.ACCENT, m.getString(R.string.nav_bar), null, true, v -> m.push(new NavBarPage(m)));
            app.row(Icons.CONTENT, Ui.ACCENT, m.getString(R.string.set_content), null, true, v -> m.push(new ContentPage(m)));
            app.row(Icons.WAVE, Ui.ACCENT, m.getString(R.string.set_playback), null, true, v -> m.push(new PlaybackPage(m)));
            app.row(Icons.HEADPHONES, Ui.ACCENT, m.getString(R.string.sound_title), null, true, v -> m.push(new BitPerfectAssistPage(m)));
            app.row(Icons.LYRICS, Ui.ACCENT, m.getString(R.string.set_lyrics), null, true, v -> m.push(new LyricsPage(m)));
            app.row(Icons.STORAGE, Ui.ACCENT, m.getString(R.string.set_storage), null, true, v -> m.push(new StoragePage(m)));
            content.addView(app, Widgets.MW);

            Widgets.Group about = new Widgets.Group(m, null);
            about.row(Icons.INFO, Ui.ACCENT, m.getString(R.string.set_about), MainActivity.VERSION, true, v -> m.push(new AboutPage(m)));
            about.row(Icons.HOME, Ui.ACCENT, m.getString(R.string.tour_title), null, true, v -> m.push(new TourPage(m)));
            // (user 2026-12-02, "테스터가 직접 불만 업로드 할수 있게"): what they write and their screenshots, to GitHub
            about.row(Icons.NOTE, Ui.ACCENT, m.getString(R.string.feedback_title), null, true, v -> m.push(new FeedbackPage(m)));
            content.addView(about, Widgets.MW);
            // (user 2026-12-02, "원 터치로 니가 필요한 검증동작 수행하고 자동 결과 레포트까지"): every on-device check in one tap
            Widgets.Group dbg = new Widgets.Group(m, m.getString(R.string.debug_group));
            dbg.row(Icons.CHECK, Ui.ACCENT, m.getString(R.string.selftest_title), SelfTest.summaryLine(m), true, v -> m.push(new SelfTestPage(m)));
            content.addView(dbg, Widgets.MW);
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
                    if (!Spotify.configured()) { m.push(new SetupGuidePage(m)); return; }
                    Spotify.login(m);
                });
            }
            content.addView(st, Widgets.MW);
            if (Spotify.loggedIn() && !Spotify.isPremium())
                content.addView(Widgets.caption(m, m.getString(R.string.free_note)));
            // (user 2026-12-02: the shared developer app ran out of its daily quota; it says so here, where the Client ID is changed)
            if (Spotify.isRateLimited() && Spotify.lastRateQuota) {
                long h = Math.max(1, Math.round(Spotify.rateLimitLeftMs() / 3_600_000.0));
                content.addView(Widgets.caption(m, m.getString(R.string.quota_status, (int) h)));
            }

            Widgets.Group dev = new Widgets.Group(m, m.getString(R.string.set_developer));
            // step-by-step first-run guide for friends (alpha, 2026-12-02)
            dev.row(Icons.INFO, Ui.ACCENT, m.getString(R.string.guide_open), null, true, v -> m.push(new SetupGuidePage(m)));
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

            Widgets.Group fb = new Widgets.Group(m, null);
            toggleRow(fb, Icons.GLOBE, m.getString(R.string.open_fallback), SpotifyOpen.PREF, true, null);
            // (user 2026-12-02: signed in to the web player, the library and playlists are read there too while the API waits)
            boolean webIn = SpotifyOpen.signedIn();
            fb.row(Icons.PROFILE, Ui.ACCENT, m.getString(R.string.open_signin), m.getString(webIn ? R.string.open_signed_in : R.string.open_signed_out), true, v -> {
                if (SpotifyOpen.signedIn()) {
                    new android.app.AlertDialog.Builder(m)
                            .setMessage(R.string.open_signout_confirm)
                            .setPositiveButton(R.string.logout, (d, w) -> { SpotifyOpen.signOut(); rebuild(); })
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                } else {
                    SpotifyOpen.signIn(m, this::rebuild);
                }
            });
            // (user 2026-12-02 "api 호출은 중요한거에만": the Spotify app's playback notification as the player's state and remote)
            boolean sess = SpotifySession.allowed(m);
            fb.row(Icons.WAVE, Ui.ACCENT, m.getString(R.string.session_access), m.getString(sess ? R.string.session_on : R.string.session_off), true, v -> {
                try { m.startActivity(SpotifySession.settingsIntent(m)); }
                catch (Exception e) { try { m.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); } catch (Exception ignored) {} }
            });
            content.addView(fb, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.open_fallback_note)));
            content.addView(Widgets.caption(m, m.getString(R.string.session_note)));

            // (user 2026-12-02: the app's likes and playlist songs go to Spotify, gathered and sent together)
            Widgets.Group sy = new Widgets.Group(m, m.getString(R.string.sync_group));
            toggleRow(sy, Icons.HEART, m.getString(R.string.sync_toggle), SpotifySync.PREF, true, () -> {
                if (SpotifySync.enabled(m)) Spotify.IO.execute(() -> SpotifySync.backfill(m, true));
                rebuild();
            });
            if (SpotifySync.enabled(m)) {
                int waiting = SpotifySync.pending(m);
                sy.row(Icons.LINK, Ui.ACCENT, m.getString(R.string.sync_now),
                        waiting > 0 ? m.getString(R.string.sync_waiting, waiting) : m.getString(R.string.sync_nothing), false, v ->
                        SpotifySync.flushAsync(m, r -> {
                            String msg;
                            if ("login".equals(r.error)) msg = m.getString(R.string.login_needed);
                            else if ("429".equals(r.error)) msg = m.getString(R.string.sync_wait);
                            else if ("scope".equals(r.error)) msg = m.getString(R.string.pl_relogin_scope);
                            else if ("busy".equals(r.error)) msg = m.getString(R.string.sync_busy);
                            else msg = m.getString(R.string.sync_sent, r.sent, r.left);
                            Toast.makeText(m, msg, Toast.LENGTH_SHORT).show();
                            rebuild();
                        }));
            }
            content.addView(sy, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.sync_note, SpotifySync.THRESHOLD)));
        }

        static String mask(String s) { return s.length() <= 8 ? s : s.substring(0, 4) + "…" + s.substring(s.length() - 4); }

        private void editClientId() { clientIdDialog(main, this::rebuild); }
    }

    /** Spotify Client IDs are 32 hex characters; finds one inside pasted text (null if there is none). */
    static String findClientId(CharSequence text) {
        if (text == null) return null;
        java.util.regex.Matcher mt = java.util.regex.Pattern.compile("(?<![0-9A-Fa-f])[0-9A-Fa-f]{32}(?![0-9A-Fa-f])").matcher(text);
        return mt.find() ? mt.group().toLowerCase(java.util.Locale.ROOT) : null;
    }

    /** Saves a new Client ID; another app's ID drops the old sign-in (Spotify.switchClient). True if it was saved. */
    static boolean saveClientId(MainActivity m, String raw, boolean loginAfter) {
        String v = raw == null ? "" : raw.trim();
        if (!v.isEmpty()) {
            String found = findClientId(v);
            if (found == null) { Toast.makeText(m, R.string.guide_id_invalid, Toast.LENGTH_LONG).show(); return false; }
            v = found;
        }
        boolean again = Spotify.switchClient(v);
        if (again && loginAfter && Spotify.configured()) {
            Toast.makeText(m, R.string.client_id_relogin, Toast.LENGTH_LONG).show();
            Spotify.login(m);
        }
        return true;
    }

    static void clientIdDialog(MainActivity m, Runnable after) {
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
                    // another app's ID: the old sign-in and Spotify's wait go with the old app; sign in with the new one
                    saveClientId(m, e.getText().toString(), true);
                    if (after != null) after.run();
                })
                .setNeutralButton(R.string.open_dashboard_short, (d, w) -> {
                    try { m.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.spotify.com/dashboard"))); } catch (Exception ignored) {}
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ------------------------------------------------------------------ first-run guide (alpha, friends)
    /**
     * Step by step: every friend makes their own Spotify developer app (the daily request quota is per account and
     * per Client ID), copies the redirect URI, pastes the Client ID (checked), signs in, and what to do when the
     * quota runs out (web player sign-in). User 2026-12-02 ("ㅇㅇ" to the first-run guide before the alpha).
     */
    static final class SetupGuidePage extends Sub {
        static final String DASHBOARD = "https://developer.spotify.com/dashboard";

        SetupGuidePage(MainActivity m) { super(m, R.string.guide_title); }

        @Override void build() {
            MainActivity m = main;
            content.addView(Widgets.caption(m, m.getString(R.string.guide_intro)));

            Widgets.Group g1 = new Widgets.Group(m, m.getString(R.string.guide_step1));
            g1.row(Icons.GLOBE, Ui.ACCENT, m.getString(R.string.open_dashboard), "developer.spotify.com", true, v -> openDashboard(m));
            content.addView(g1, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.guide_step1_note)));

            Widgets.Group g2 = new Widgets.Group(m, m.getString(R.string.guide_step2));
            g2.row(Icons.LINK, Ui.ACCENT, "Redirect URI", Spotify.REDIRECT, false, v -> {
                ClipboardManager cm = (ClipboardManager) m.getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Redirect URI", Spotify.REDIRECT));
                Toast.makeText(m, R.string.copied, Toast.LENGTH_SHORT).show();
            });
            content.addView(g2, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.guide_step2_note, Spotify.REDIRECT)));

            Widgets.Group g3 = new Widgets.Group(m, m.getString(R.string.guide_step3));
            String id = Spotify.clientId();
            g3.row(Icons.KEY, Ui.ACCENT, "Client ID", id.isEmpty() ? m.getString(R.string.not_set) : AccountPage.mask(id), false, null);
            g3.row(Icons.DOWNLOAD, Ui.ACCENT, m.getString(R.string.guide_paste), null, true, v -> {
                ClipboardManager cm = (ClipboardManager) m.getSystemService(Context.CLIPBOARD_SERVICE);
                CharSequence clip = null;
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0)
                    clip = cm.getPrimaryClip().getItemAt(0).coerceToText(m);
                if (clip == null || clip.toString().trim().isEmpty()) { Toast.makeText(m, R.string.guide_clip_empty, Toast.LENGTH_LONG).show(); return; }
                if (saveClientId(m, clip.toString(), false)) {
                    Toast.makeText(m, R.string.guide_id_saved, Toast.LENGTH_LONG).show();
                    rebuild();
                }
            });
            g3.row(Icons.KEY, Ui.ACCENT, m.getString(R.string.guide_type), null, true, v -> clientIdDialog(m, this::rebuild));
            content.addView(g3, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.guide_step3_note)));

            Widgets.Group g4 = new Widgets.Group(m, m.getString(R.string.guide_step4));
            if (Spotify.loggedIn()) {
                g4.row(Icons.CHECK, Ui.ACCENT, Widgets.nonEmpty(Spotify.userName, m.getString(R.string.connected)), null, false, null);
            } else {
                g4.row(Icons.LINK, Ui.ACCENT, m.getString(R.string.connect_spotify), Spotify.configured() ? null : m.getString(R.string.guide_need_id), true, v -> {
                    if (!Spotify.configured()) { Toast.makeText(m, R.string.guide_need_id, Toast.LENGTH_LONG).show(); return; }
                    Spotify.login(m);
                });
            }
            content.addView(g4, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.guide_step4_note)));

            Widgets.Group g5 = new Widgets.Group(m, m.getString(R.string.guide_quota));
            boolean webIn = SpotifyOpen.signedIn();
            g5.row(Icons.PROFILE, Ui.ACCENT, m.getString(R.string.open_signin), m.getString(webIn ? R.string.open_signed_in : R.string.open_signed_out), true, v -> {
                if (!SpotifyOpen.signedIn()) SpotifyOpen.signIn(m, this::rebuild);
            });
            content.addView(g5, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.guide_quota_note)));

            Widgets.Group g6 = new Widgets.Group(m, m.getString(R.string.guide_trouble));
            g6.row(Icons.GLOBE, Ui.ACCENT, m.getString(R.string.open_dashboard), null, true, v -> openDashboard(m));
            content.addView(g6, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.guide_trouble_note, Spotify.REDIRECT)));
        }

        static void openDashboard(MainActivity m) {
            try { m.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(DASHBOARD))); } catch (Exception ignored) {}
        }
    }

    // ------------------------------------------------------------------ app tour (alpha, friends)
    /**
     * A short tour of the main features, one card at a time (buttons or a sideways swipe), shown once on the first
     * launch and again from Settings. The last card leads into the Spotify setup guide when no Client ID is saved.
     * User 2026-12-02 ("배포 전에 앱 튜토리얼 필요").
     */
    static final class TourPage extends Sub {
        static final String PREF_SEEN = "tour_seen_v1";
        /** Tests launch the activity many times: the tour opens by itself only on a device, or when a test asks. */
        static boolean autoInTests = false;

        static final int[] ICONS = {Icons.HOME, Icons.PLAY, Icons.LYRICS, Icons.INFO, Icons.SIDEBAR, Icons.LIST, Icons.HEART, Icons.CHECK, Icons.PROFILE};
        static final int[] TITLES = {R.string.tour_1_t, R.string.tour_2_t, R.string.tour_3_t, R.string.tour_4_t, R.string.tour_5_t,
                R.string.tour_6_t, R.string.tour_7_t, R.string.tour_8_t, R.string.tour_9_t};
        static final int[] BODIES = {R.string.tour_1_b, R.string.tour_2_b, R.string.tour_3_b, R.string.tour_4_b, R.string.tour_5_b,
                R.string.tour_6_b, R.string.tour_7_b, R.string.tour_8_b, R.string.tour_9_b};

        int step;

        TourPage(MainActivity m) { super(m, R.string.tour_title); }

        /** First launch only (after an update too, once), never in tests unless asked. */
        static boolean shouldAutoShow(Context c) {
            if ("robolectric".equals(android.os.Build.FINGERPRINT) && !autoInTests) return false;
            return !MainActivity.prefs(c).getBoolean(PREF_SEEN, false);
        }

        static void markSeen(Context c) { MainActivity.prefs(c).edit().putBoolean(PREF_SEEN, true).apply(); }

        @Override void build() {
            MainActivity m = main;
            markSeen(m);
            int n = TITLES.length;
            boolean last = step == n - 1;

            LinearLayout card = new LinearLayout(m);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setPadding(Ui.dp(24), Ui.dp(30), Ui.dp(24), Ui.dp(28));
            android.graphics.drawable.GradientDrawable bg = Ui.round(Ui.card(), Ui.cardRadius());
            bg.setStroke(Math.max(1, Ui.dp(0.6f)), Ui.dark ? 0x18FFFFFF : 0x0E000000);
            card.setBackground(bg);

            FrameLayout badge = new FrameLayout(m);
            badge.setBackground(Ui.round(Ui.alpha(Ui.ACCENT, Ui.dark ? 0.18f : 0.10f), 100));
            badge.addView(new Icons.IconView(m, ICONS[step], 30, Ui.ACCENT), new FrameLayout.LayoutParams(Ui.dp(32), Ui.dp(32), Gravity.CENTER));
            card.addView(badge, new LinearLayout.LayoutParams(Ui.dp(64), Ui.dp(64)));

            TextView count = Ui.text(m, (step + 1) + " / " + n, 13, Ui.medium, Ui.text2());
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cl.topMargin = Ui.dp(16);
            card.addView(count, cl);

            TextView title = Ui.text(m, m.getString(TITLES[step]), 21, Ui.semibold, Ui.text());
            title.setSingleLine(false);
            title.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.topMargin = Ui.dp(6);
            card.addView(title, tl);

            String text = m.getString(BODIES[step]);
            if (last) text += "\n\n" + m.getString(Spotify.configured() ? R.string.tour_9_ready : R.string.tour_9_setup);
            TextView body = Ui.text(m, text, 15, Ui.regular, Ui.text());
            body.setSingleLine(false);
            body.setLineSpacing(Ui.dpf(3), 1f);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bl.topMargin = Ui.dp(16);
            card.addView(body, bl);

            // dots
            LinearLayout dots = new LinearLayout(m);
            dots.setGravity(Gravity.CENTER);
            for (int i = 0; i < n; i++) {
                View d = new View(m);
                d.setBackground(Ui.round(i == step ? Ui.ACCENT : Ui.alpha(Ui.text2(), 0.35f), 100));
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(i == step ? 18 : 7), Ui.dp(7));
                dl.leftMargin = dl.rightMargin = Ui.dp(3);
                dots.addView(d, dl);
            }
            LinearLayout.LayoutParams dsl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dsl.topMargin = Ui.dp(24);
            card.addView(dots, dsl);

            // buttons: skip (or back) on the left, next / start on the right
            LinearLayout btns = new LinearLayout(m);
            btns.setGravity(Gravity.CENTER_VERTICAL);
            TextView left = Ui.text(m, m.getString(step == 0 ? R.string.tour_skip : R.string.tour_prev), 15, Ui.semibold, Ui.ACCENT);
            left.setGravity(Gravity.CENTER);
            left.setPadding(Ui.dp(18), 0, Ui.dp(18), 0);
            left.setOnClickListener(v -> { if (step == 0) finish(); else go(step - 1); });
            btns.addView(left, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(44)));
            btns.addView(new View(m), new LinearLayout.LayoutParams(0, 1, 1f));
            String nextLabel = m.getString(!last ? R.string.tour_next : Spotify.configured() ? R.string.tour_done : R.string.setup_spotify);
            TextView next = Ui.text(m, nextLabel, 15, Ui.semibold, 0xFFFFFFFF);
            next.setGravity(Gravity.CENTER);
            next.setPadding(Ui.dp(22), 0, Ui.dp(22), 0);
            next.setBackground(Ui.round(Ui.ACCENT, 100));
            next.setOnClickListener(v -> { if (!last) go(step + 1); else finish(); });
            Ui.press(next, 0.95f);
            btns.addView(next, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(44)));
            LinearLayout.LayoutParams btl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            btl.topMargin = Ui.dp(22);
            card.addView(btns, btl);

            // a sideways swipe on the card turns the page too
            android.view.GestureDetector gd = new android.view.GestureDetector(m, new android.view.GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }
                @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                    if (a == null || Math.abs(vx) < Math.abs(vy) * 1.5f || Math.abs(b.getX() - a.getX()) < Ui.dp(48)) return false;
                    if (vx < 0 && step < n - 1) go(step + 1);
                    else if (vx > 0 && step > 0) go(step - 1);
                    return true;
                }
            });
            card.setOnTouchListener((v, e) -> gd.onTouchEvent(e));

            FrameLayout wrap = new FrameLayout(m);
            FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(Math.min(Ui.dp(440), Ui.screenW - Ui.dp(36)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL);
            wrap.addView(card, wl);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(20);
            content.addView(wrap, lp);
        }

        void go(int i) { step = Math.max(0, Math.min(TITLES.length - 1, i)); rebuild(); }

        /** Closes the tour; without a Client ID it continues straight into the Spotify setup guide. */
        void finish() {
            MainActivity m = main;
            markSeen(m);
            m.pop();
            if (!Spotify.configured()) m.push(new SetupGuidePage(m));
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
            // (user 2026-12-01): the Explore page's album-colour wash can be switched off
            Widgets.Group wg = new Widgets.Group(m, null);
            toggleRow(wg, Icons.EXPLORE, m.getString(R.string.explore_wash), AlbumTint.PREF, true, null);
            content.addView(wg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.explore_wash_note)));
            // (user 2026-12-02, shelf motion: off puts the titles on the covers and lets the shelves move with the scroll)
            Widgets.Group sg = new Widgets.Group(m, null);
            toggleRow(sg, Icons.ALBUM, m.getString(R.string.shelf_titles_below), ShelfMotion.PREF, true, m::reloadContent);
            content.addView(sg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.shelf_titles_below_note)));
            // (user 2026-12-01: no glass transparency or glass effect choice; the glass is always the frosted blur)
        }

        private View buildAccentPicker(MainActivity m) {
            String curKey = Ui.accentKey(MainActivity.prefs(m));
            LinearLayout grid = new LinearLayout(m);
            grid.setOrientation(LinearLayout.VERTICAL);
            grid.setPadding(Ui.dp(10), Ui.dp(14), Ui.dp(10), Ui.dp(10));
            int cols = 5;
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
                if ("album".equals(key) && AlbumAccent.getColor() == 0) {
                    // (no cover read yet: a colour wheel says "from the album")
                    android.graphics.drawable.GradientDrawable wheel = new android.graphics.drawable.GradientDrawable();
                    wheel.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                    wheel.setGradientType(android.graphics.drawable.GradientDrawable.SWEEP_GRADIENT);
                    wheel.setColors(new int[]{0xFFE92D44, 0xFFF2C21F, 0xFF28B457, 0xFF387AFF, 0xFF7B61FF, 0xFFE92D44});
                    dot.setBackground(wheel);
                } else dot.setBackground(Ui.round(color, 100));
                int glyph = sel ? Icons.CHECK : "album".equals(key) ? Icons.ALBUM : "custom".equals(key) ? Icons.SLIDERS : 0;
                if (glyph != 0) {
                    Icons.IconView ck = new Icons.IconView(m, glyph, 18, 0xFFFFFFFF);
                    dot.addView(ck, new FrameLayout.LayoutParams(Ui.dp(20), Ui.dp(20), android.view.Gravity.CENTER));
                }
                ring.addView(dot, new FrameLayout.LayoutParams(Ui.dp(36), Ui.dp(36), android.view.Gravity.CENTER));
                cell.addView(ring, new LinearLayout.LayoutParams(Ui.dp(44), Ui.dp(44)));

                TextView lbl = Ui.text(m, m.getString(Ui.ACCENT_LABELS[i]), 11.5f, sel ? Ui.semibold : Ui.regular, sel ? Ui.text() : Ui.text2());
                lbl.setGravity(android.view.Gravity.CENTER);
                lbl.setSingleLine(true);
                lbl.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                llp.topMargin = Ui.dp(4);
                cell.addView(lbl, llp);

                cell.setOnClickListener(v -> {
                    if (key.equals(Ui.accentKey(MainActivity.prefs(m)))) return;
                    MainActivity.prefs(m).edit().putString("accent_color", key).apply();
                    if ("album".equals(key)) AlbumAccent.attach(m);
                    Ui.ACCENT = Ui.resolveAccent(m, key);
                    m.refreshAppearance();
                });
                Ui.press(cell, 0.92f);
                row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            // fill the last row so its cells keep the same width as the ones above
            if (row != null) for (int k = Ui.ACCENT_KEYS.length % cols; k > 0 && k < cols; k++)
                row.addView(new View(m), new LinearLayout.LayoutParams(0, 1, 1f));
            if ("custom".equals(curKey)) grid.addView(rgbEditor(m), Widgets.MW);
            return grid;
        }

        /**
         * The colour of "Custom" (user 2026-12-01, "강조 색상도 rgb 셀렉터 추가"): a swatch with its hex code over red, green
         * and blue sliders. The bars and the player follow while a slider moves; the other pages take the colour when they
         * are shown again (this one is not rebuilt under the finger).
         */
        private View rgbEditor(MainActivity m) {
            LinearLayout box = new LinearLayout(m);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setTag("accent:rgb");
            box.setPadding(0, Ui.dp(14), 0, 0);
            final int[] rgb = new int[1];
            rgb[0] = MainActivity.prefs(m).getInt(Ui.PREF_ACCENT_RGB, Ui.ACCENT_RGB_DEFAULT) | 0xFF000000;
            LinearLayout head = new LinearLayout(m);
            head.setGravity(android.view.Gravity.CENTER_VERTICAL);
            head.setPadding(Ui.dp(10), 0, Ui.dp(10), Ui.dp(4));
            View sw = new View(m);
            sw.setBackground(Ui.round(rgb[0], 100));
            head.addView(sw, new LinearLayout.LayoutParams(Ui.dp(28), Ui.dp(28)));
            TextView hex = Ui.text(m, hexOf(rgb[0]), 15f, Ui.medium, Ui.text());
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hl.leftMargin = Ui.dp(12);
            head.addView(hex, hl);
            box.addView(head, Widgets.MW);
            int[] names = {R.string.accent_rgb_red, R.string.accent_rgb_green, R.string.accent_rgb_blue};
            for (int ch = 0; ch < 3; ch++) {
                final int shift = 16 - ch * 8;
                TextView lab = Ui.text(m, m.getString(names[ch]), 13f, Ui.regular, Ui.text2());
                lab.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), 0);
                box.addView(lab, Widgets.MW);
                Widgets.GlassSlider s = new Widgets.GlassSlider(m, ((rgb[0] >> shift) & 0xFF) / 255f, 255);
                s.setTag("accent:rgb" + ch);
                s.change = v -> {
                    int val = Math.round(v * 255);
                    rgb[0] = (rgb[0] & ~(0xFF << shift)) | (val << shift) | 0xFF000000;
                    MainActivity.prefs(m).edit().putInt(Ui.PREF_ACCENT_RGB, rgb[0]).apply();
                    Ui.ACCENT = rgb[0];
                    sw.setBackground(Ui.round(rgb[0], 100));
                    hex.setText(hexOf(rgb[0]));
                    m.accentChanged();
                };
                box.addView(s, Widgets.MW);
            }
            return box;
        }

        private static String hexOf(int c) { return String.format(java.util.Locale.US, "#%06X", c & 0xFFFFFF); }
    }

    // ------------------------------------------------------------------ content
    static final class ContentPage extends Sub {
        ContentPage(MainActivity m) { super(m, R.string.set_content); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group g = new Widgets.Group(m, m.getString(R.string.set_home_sections));
            // (user 2026-12-01: every row the home shows, not only two)
            for (int i = 0; i < Pages.HOME_ROWS.length; i++)
                toggleRow(g, homeRowIcon(Pages.HOME_ROWS[i]), m.getString(Pages.HOME_ROW_TITLES[i]), "home_" + Pages.HOME_ROWS[i], true, m::reloadContent);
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

        private static int homeRowIcon(String id) {
            switch (id) {
                case "recap": return Icons.RECAP;
                case "artists": case "artistrecords": return Icons.ARTIST;
                case "playlists": return Icons.LIST;
                case "liked": return Icons.HEART;
                case "savedalbums": case "newalbums": case "today": case "newforyou": return Icons.ALBUM;
                case "charts": return Icons.WAVE;
                default: return Icons.CLOCK;
            }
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
            // (user 2026-12-01, "전체화면 미러 선택창이랑 컨트롤 위치 선택창도 제거": only the seek bar choice is left)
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
                        g.option(DeviceNames.label(m, d.optString("name")), d.optBoolean("is_active"), v -> { Player.transfer(d.optString("id")); m.pop(); });
                    }
                }
                @Override public void err(int c, String e) { content.removeView(sp); g.row(0, 0, m.getString(c == 429 ? R.string.devices_limit : R.string.load_failed), null, false, null); }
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
            toggleRow(fx, Icons.CLOCK, m.getString(R.string.show_total), "show_total", false, Player::notifyAll0);
            // (user 2026-12-01: the full window's glass card on the phone player too, as an option)
            // (user 2026-12-01: one switch for the volume bar on every player layout, off by default)
            toggleRow(fx, Icons.VOLUME, m.getString(R.string.player_volume), NowPlaying.PREF_VOLUME, false, () -> { if (m.np != null) m.np.playerOptionsChanged(); });
            playerChoiceBlocks(m, fx);
            fx.row(Icons.WAVE, Ui.ACCENT, m.getString(R.string.eq_title), m.getString(Eq.on(m) ? R.string.eq_state_on : R.string.eq_state_off), true, v -> m.push(new EqPage(m)));
            content.addView(fx, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.devices_note)));
            // (user 2026-12-01: "일시정지 앨범 아트 축소", the reflection sliders and bit-perfect output are gone: the first
            // two were tuning aids, the player uses their defaults)
        }
    }

    // ------------------------------------------------------------------ sound (was the NPU "Bit-Perfect Assist" hub)
    /**
     * The sound settings in one page (user 2026-12-01: "비트퍼펙트 보정 기능 빼지? 그거 누르면 Eq랑 잡다한 설정 나오고"):
     * where the sound goes, the equalizer, bit-perfect USB output, channel balance and the Hi-Res glow. The NPU
     * enhancement, its profiles, tuning and chipset list were removed. The class keeps its name (tests open it by name).
     */
    static final class BitPerfectAssistPage extends Sub {
        BitPerfectAssistPage(MainActivity m) { super(m, R.string.sound_title); }

        @Override void build() {
            MainActivity m = main;
            AudioInfo.OutputSpec spec = AudioInfo.current(m);
            int tier = AudioInfo.hiResTier(m, spec);

            Widgets.Group spg = new Widgets.Group(m, m.getString(R.string.bpa_signal_path));
            spg.card.addView(buildSignalPathCard(m, spec, tier), Widgets.MW);
            content.addView(spg, Widgets.MW);

            Widgets.Group subG = new Widgets.Group(m, m.getString(R.string.bpa_categories));
            subG.row(Icons.WAVE, Ui.ACCENT, m.getString(R.string.eq_title), m.getString(Eq.on(m) ? R.string.eq_state_on : R.string.eq_state_off), true, v -> m.push(new EqPage(m)));
            subG.row(Icons.SLIDERS, Ui.ACCENT, m.getString(R.string.bpa_dsp_section), formatDspSummary(m), true, v -> m.push(new BitPerfectDspPage(m)));
            content.addView(subG, Widgets.MW);
            // (user 2026-12-02, "심심하니 무지개 옵션으로": the player's quality text in moving rainbow letters, whatever the quality)
            Widgets.Group lookG = new Widgets.Group(m, null);
            toggleRow(lookG, Icons.WAVE, m.getString(R.string.badge_rainbow), NowPlaying.PREF_BADGE_RAINBOW, false, () -> { if (m.np != null) m.np.badgeLookChanged(); });
            content.addView(lookG, Widgets.MW);
        }

        private static String formatDspSummary(Context c) {
            int activeCount = 0;
            if (BitPerfect.replayGain(c)) activeCount++;
            if (BitPerfect.balance(c) != 0) activeCount++;
            return activeCount == 0 ? c.getString(R.string.glass_default) : c.getString(R.string.bpa_active_count, activeCount);
        }

        static String formatBalance(Context c, int b) {
            if (b == 0) return c.getString(R.string.bpa_balance_center);
            return b < 0 ? ("L " + (-b) + "%") : ("R " + b + "%");
        }

        private static View buildSignalPathCard(MainActivity m, AudioInfo.OutputSpec spec, int tier) {
            LinearLayout col = new LinearLayout(m);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));

            String srcFmt = BitPerfect.sourceRate > 0
                    ? (BitPerfect.sourceBits + "-bit / " + String.format(java.util.Locale.US, "%.1f kHz", BitPerfect.sourceRate / 1000f))
                    : (Player.local() ? m.getString(R.string.source_local) : "Spotify");
            String procLabel = BitPerfect.isActive()
                    ? (BitPerfect.activeBitPerfect ? m.getString(R.string.bpa_proc_bp) : m.getString(R.string.bpa_proc_direct))
                    : m.getString(R.string.bpa_proc_default);
            String outName = spec.deviceName.isEmpty() ? m.getString(R.string.this_device) : spec.deviceName;
            String outFmt = spec.formatLine();

            int tierColor = tier == AudioInfo.TIER_MASTER ? 0xFFA855F7
                    : (tier == AudioInfo.TIER_BLUE ? 0xFF38BDF8
                    : (tier == AudioInfo.TIER_GOLD ? 0xFFD4A017 : Ui.ACCENT));

            col.addView(pathStep(m, Icons.NOTE, Ui.text2(), m.getString(R.string.bpa_step_source), srcFmt), Widgets.MW);
            col.addView(pathConnector(m), Widgets.MW);
            col.addView(pathStep(m, Icons.WAVE, tierColor, m.getString(R.string.bpa_step_engine), procLabel), Widgets.MW);
            col.addView(pathConnector(m), Widgets.MW);
            col.addView(pathStep(m, AudioInfo.deviceIcon(spec), Ui.ACCENT, m.getString(R.string.bpa_step_output), outFmt.isEmpty() ? outName : outName + " · " + outFmt), Widgets.MW);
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
    }

    // ---- Sub-page 1: USB DAC & Hardware Output ----
    static final class BitPerfectDspPage extends Sub {
        BitPerfectDspPage(MainActivity m) { super(m, R.string.bpa_dsp_section); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group dspG = new Widgets.Group(m, m.getString(R.string.bpa_dsp_section));
            toggleRow(dspG, Icons.WAVE, m.getString(R.string.bpa_replaygain), BitPerfect.PREF_REPLAYGAIN, false, () -> {
                LocalMusic.applyChannelBalance();
            });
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
    /**
     * Settings > Lyrics: every lyrics provider in the order it is asked, each with its switch (user 2026-12-01, "가사 우선순위
     * 설정을 끌어서 재배치 하는 식으로"). A row is dragged by its handle; the rows it passes slide out of the way, and the order is
     * stored ({@link Lyrics#setOrder}) when it is let go.
     */
    static final class ProviderOrder extends LinearLayout {
        /** The rows top to bottom as they are shown (while dragging: where they will land). */
        final List<View> rows = new ArrayList<>();
        final int rowH = Ui.dp(58);
        private View dragging;
        private int from, at;
        private float downY, pos;

        /** One group of Settings > Lyrics (user 2026-12-02, "두 묶음으로"): the synced-lyrics sources, or the others. */
        ProviderOrder(MainActivity m, boolean sync) {
            super(m);
            setOrientation(VERTICAL);
            for (String id : Lyrics.order(m)) {
                if (Lyrics.isSyncSource(id) != sync) continue;
                View r = row(m, id);
                rows.add(r);
                addView(r, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowH));
            }
            separators();
        }

        /** The provider ids top to bottom. */
        List<String> ids() {
            List<String> out = new ArrayList<>();
            for (View r : rows) out.add((String) r.getTag());
            return out;
        }

        private View row(MainActivity m, String id) {
            FrameLayout f = new FrameLayout(m);
            f.setTag(id);
            LinearLayout r = new LinearLayout(m);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(Ui.dp(8), 0, Ui.dp(18), 0);
            FrameLayout handle = new FrameLayout(m);
            handle.setContentDescription(m.getString(R.string.lyrics_order_drag, Lyrics.providerName(id)));
            handle.addView(new Icons.IconView(m, Icons.DRAG, 20, Ui.text3()), new FrameLayout.LayoutParams(Ui.dp(22), Ui.dp(22), Gravity.CENTER));
            handle.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: start(f, e.getRawY()); return true;
                    case MotionEvent.ACTION_MOVE: drag(e.getRawY()); return true;
                    case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: drop(); return true;
                    default: return true;
                }
            });
            r.addView(handle, new LinearLayout.LayoutParams(Ui.dp(48), ViewGroup.LayoutParams.MATCH_PARENT));
            TextView t = Ui.text(m, Lyrics.providerName(id), 16.5f, Ui.medium, Ui.text());
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Widgets.Toggle tg = new Widgets.Toggle(m, Lyrics.isProviderEnabled(m, id));   // Namuwiki: on in a Korean app
            tg.change = on -> {
                MainActivity.prefs(m).edit().putBoolean(Lyrics.providerPrefKey(id), on).apply();
                Lyrics.clearCache(m);
            };
            r.addView(tg);
            f.addView(r, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            View sep = new View(m);
            sep.setBackgroundColor(Ui.separator());
            FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(0.5f)), Gravity.TOP);
            sl.leftMargin = Ui.dp(56);
            sl.rightMargin = Ui.dp(22);
            f.addView(sep, sl);
            return f;
        }

        /** A line above every row but the first. */
        private void separators() {
            for (int i = 0; i < rows.size(); i++) ((ViewGroup) rows.get(i)).getChildAt(1).setVisibility(i == 0 ? INVISIBLE : VISIBLE);
        }

        private void start(View r, float y) {
            if (dragging != null) return;
            dragging = r;
            from = at = rows.indexOf(r);
            downY = y;
            pos = from * rowH;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);   // not a scroll or a swipe back
            r.animate().cancel();
            r.setBackgroundColor(Ui.card());
            r.setElevation(Ui.dp(6));
            r.setScaleX(1.02f);
            r.setScaleY(1.02f);
        }

        private void drag(float y) {
            if (dragging == null) return;
            pos = Ui.clamp(from * rowH + (y - downY), 0, (rows.size() - 1) * rowH);
            int to = Math.round(pos / rowH);
            if (to != at) {
                rows.remove(at);
                rows.add(to, dragging);
                at = to;
                for (View r : rows) {   // the others slide to their new places
                    if (r == dragging) continue;
                    float ty = (rows.indexOf(r) - indexOfChild(r)) * (float) rowH;
                    if (r.getTranslationY() != ty) r.animate().translationY(ty).setDuration(160).start();
                }
            }
            dragging.setTranslationY(pos - indexOfChild(dragging) * rowH);
        }

        private void drop() {
            View r = dragging;
            if (r == null) return;
            dragging = null;
            boolean moved = at != from;
            float rest = pos - at * rowH;
            post(() -> {   // (not inside the touch: the views are put in their new order)
                if (moved) {
                    removeAllViews();
                    for (View v : rows) {
                        v.animate().cancel();
                        v.setTranslationY(0);
                        addView(v, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowH));
                    }
                    separators();
                }
                r.setTranslationY(moved ? rest : r.getTranslationY());
                r.animate().translationY(0).scaleX(1f).scaleY(1f).setDuration(180).withEndAction(() -> {
                    r.setElevation(0);
                    r.setBackground(null);
                }).start();
            });
            if (moved) {
                Lyrics.setGroupOrder(getContext(), ids());
                Lyrics.clearCache(getContext());
            }
        }
    }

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

            // (user 2026-12-01, "가사 우선순위 설정을 끌어서 재배치"): the providers in the order they are asked, dragged by
            // the handle, each with its switch (was a "provider asked first" choice above a list of switches).
            // (user 2026-12-02, "두 묶음으로"): two groups, synced lyrics first, then the sources that fill in
            Widgets.Group pg = new Widgets.Group(m, m.getString(R.string.lyrics_group_sync));
            pg.addBlock(new ProviderOrder(m, true));
            content.addView(pg, Widgets.MW);
            Widgets.Group fg = new Widgets.Group(m, m.getString(R.string.lyrics_group_fill));
            fg.addBlock(new ProviderOrder(m, false));
            // (user 2026-12-02, "유튜브 가사 직접 읽기는 설정 접근법이 없나?"): fan lyric videos' burned-in Korean lines
            toggleRow(fg, Icons.PLAY, m.getString(R.string.lyrics_video_ocr), LyricsVideoOcr.PREF_ENABLED, true, () -> Lyrics.clearCache(m));
            // (user 2026-12-02, "배터리 소모 좀 빠른거같은데") the app's own video readings wait for the charger
            toggleRow(fg, Icons.CLOCK, m.getString(R.string.lyrics_video_ocr_charging), LyricsVideoOcr.PREF_CHARGING, true, null);
            content.addView(fg, Widgets.MW);
            // (user 2026-12-02, "한 줄로"): one line under the lists; the group titles say what each group does
            content.addView(Widgets.caption(m, m.getString(R.string.lyrics_priority_note)));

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
                LyricsTitle.clear(m);   // (and the songs' own-script titles found for Namuwiki)
                Lyrics.clearCache(m);
                Toast.makeText(m, R.string.cleared, Toast.LENGTH_SHORT).show();
            });
            content.addView(cg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.lyrics_note)));
        }

        private String keyState(String key) {
            return SecureVault.has(MainActivity.prefs(main), key) ? main.getString(R.string.key_set) : main.getString(R.string.not_set);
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
            // (user 2026-12-02, "그거 어디서 받는데": the model for person covers (CoverFill) was downloaded unseen; its state
            // shows here, with a download and a delete)
            Widgets.Group mg = new Widgets.Group(m, m.getString(R.string.cover_model_group));
            View st = mg.row(Icons.STORAGE, Ui.ACCENT, m.getString(R.string.cover_model_status), modelState(m), false, null);
            Runnable refresh = new Runnable() {
                @Override public void run() {
                    Object tv = st.getTag();
                    if (tv instanceof TextView) ((TextView) tv).setText(modelState(m));
                    if (CoverFill.isDownloading() && st.isAttachedToWindow()) st.postDelayed(this, 500);
                }
            };
            mg.row(Icons.DOWNLOAD, Ui.ACCENT, m.getString(R.string.cover_model_download), null, false, v -> {
                if (CoverFill.hasModel(m) || CoverFill.isDownloading()) return;
                CoverFill.downloadNow(m, () -> {
                    refresh.run();
                    if (CoverFill.getLastFailed()) Toast.makeText(m, R.string.cover_model_failed, Toast.LENGTH_SHORT).show();
                });
                st.postDelayed(refresh, 100);
            });
            mg.row(Icons.CLOSE, Ui.ACCENT, m.getString(R.string.cover_model_delete), null, false, v -> {
                CoverFill.deleteModel(m);
                refresh.run();
            });
            // (user 2026-12-02, "거기에 생성된 확장 인물커버 관리 넣고 재생성도 되게")
            mg.row(Icons.ALBUM, Ui.ACCENT, m.getString(R.string.cover_fills), fillsSummary(m), true, v -> m.push(new CoverFillPage(m)));
            if (CoverFill.isDownloading()) st.postDelayed(refresh, 500);
            // (user 2026-12-02, "3:4 확장기능에 실험적으로 모든 앨범 적용하는 기능 넣자": off by default)
            toggleRow(mg, Icons.ALBUM, m.getString(R.string.cover_fill_all), CoverFill.PREF_ALL, false, () -> {
                CoverFill.rejudge();
                if (m.np != null) m.np.invalidate();
            });
            content.addView(mg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.cover_model_note)));
            content.addView(Widgets.caption(m, m.getString(R.string.cover_fill_all_note)));
            // (user 2026-12-02, "가사랑 미러를 좋아요 표기한 노래들은 미리 생성하게 하는 기능 놓자")
            Widgets.Group pg = new Widgets.Group(m, m.getString(R.string.pregen_group));
            toggleRow(pg, Icons.HEART_FILL, m.getString(R.string.pregen_on), Pregen.PREF_ON, true, () -> Pregen.schedule(m));
            toggleRow(pg, Icons.CLOCK, m.getString(R.string.pregen_charging), Pregen.PREF_CHARGING, true, () -> {
                // (taken away and set up again with the new condition)
                android.app.job.JobScheduler js = m.getSystemService(android.app.job.JobScheduler.class);
                if (js != null) js.cancel(Pregen.JOB_PERIODIC);
                Pregen.schedule(m);
            });
            Runnable[] pRefresh = new Runnable[1];
            View ps = pg.row(Icons.LYRICS, Ui.ACCENT, m.getString(R.string.pregen_status), pregenState(m), false, v -> pRefresh[0].run());
            View pr = pg.row(Icons.REPEAT, Ui.ACCENT, m.getString(Pregen.getRunning() ? R.string.pregen_stop : R.string.pregen_run_now), null, false, v -> {
                if (Pregen.getRunning()) Pregen.stop();
                else Pregen.start(m, true, null);
                v.postDelayed(pRefresh[0], 200);
            });
            // (user 2026-12-02, "싱크가사 못찾은놈, 정확한 번역 매치 못찾은 애들 모아서 알려줘")
            View pgap = pg.row(Icons.LYRICS, Ui.ACCENT, m.getString(R.string.pregen_gaps), "…", true, v -> PregenGaps.show(m));
            Runnable gapRefresh = () -> PregenGaps.summary(m, text -> {
                Object gv = pgap.getTag();
                if (gv instanceof TextView) ((TextView) gv).setText(text);
                return kotlin.Unit.INSTANCE;
            });
            gapRefresh.run();
            View pc = pg.row(Icons.CLOSE, Ui.ACCENT, m.getString(R.string.pregen_clear), mb(Pregen.mirrorBytes()), false, v -> {
                if (Pregen.getRunning()) return;
                Pregen.clearMirrors(m);
                pRefresh[0].run();
                Toast.makeText(m, R.string.cleared, Toast.LENGTH_SHORT).show();
            });
            pRefresh[0] = new Runnable() {
                @Override public void run() {
                    ps.removeCallbacks(this);
                    Object tv = ps.getTag();
                    if (tv instanceof TextView) ((TextView) tv).setText(pregenState(m));
                    TextView title = firstText(pr);
                    if (title != null) title.setText(Pregen.getRunning() ? R.string.pregen_stop : R.string.pregen_run_now);
                    Object cv = pc.getTag();
                    if (cv instanceof TextView) ((TextView) cv).setText(mb(Pregen.mirrorBytes()));
                    if (Pregen.getRunning() && ps.isAttachedToWindow()) ps.postDelayed(this, 1000);
                    if (!Pregen.getRunning() || System.currentTimeMillis() % 10_000 < 1000) gapRefresh.run();
                }
            };
            if (Pregen.getRunning()) ps.postDelayed(pRefresh[0], 1000);
            content.addView(pg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.pregen_note)));
            // settings to a file and back (F1 #29); sign-ins and keys stay out of it
            Widgets.Group b = new Widgets.Group(m, m.getString(R.string.backup_group));
            b.row(Icons.DOWNLOAD, Ui.ACCENT, m.getString(R.string.backup_export), null, true, v -> SettingsBackup.pickExport(m));
            // (user 2026-12-02, "설정 저장할때 가사데이터도 저장 가능하게")
            toggleRow(b, Icons.LYRICS, m.getString(R.string.backup_with_lyrics), SettingsBackup.PREF_WITH_LYRICS, true, null);
            b.row(Icons.STORAGE, Ui.ACCENT, m.getString(R.string.backup_import), null, true, v -> SettingsBackup.pickImport(m));
            content.addView(b, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.backup_note)));
        }

        /** The liked songs made ready ahead: how far, or why the last run stopped, or not run yet. */
        static String pregenState(MainActivity m) {
            if (Pregen.getRunning() || Pregen.getTotal() > 0) {
                String s = m.getString(R.string.pregen_progress, Pregen.getReady(), Pregen.getTotal(), Pregen.percent()) + "\n"
                        + m.getString(R.string.pregen_detail, Pregen.getWithLyrics(), Pregen.getWithMirrors(), Pregen.getWithFills());
                if (Pregen.getVideoLeft() > 0) s += "\n" + m.getString(R.string.pregen_video_left, Pregen.getVideoLeft());
                // (user 2026-12-02, "가사 일괄생성 진도는?") where the run is now
                String cur = Pregen.getCurrent();
                if (Pregen.getRunning() && cur != null) s += "\n" + m.getString(R.string.pregen_notify_title, Math.min(Pregen.getPosition() + 1, Pregen.getTotal()), Pregen.getTotal())
                        + "\n" + m.getString(R.string.pregen_now, cur);
                if (!Pregen.getRunning() && Pregen.STOP_NETWORK.equals(Pregen.getStopped())) s += "\n" + m.getString(R.string.pregen_wait_wifi);
                return s;
            }
            if (Pregen.STOP_LOGIN.equals(Pregen.getStopped())) return m.getString(R.string.pregen_need_login);
            if (Pregen.STOP_NETWORK.equals(Pregen.getStopped())) return m.getString(R.string.pregen_wait_wifi);
            if (Pregen.STOP_LIST.equals(Pregen.getStopped())) return m.getString(R.string.pregen_no_list);
            long last = Pregen.lastRun(m);
            if (last > 0) return m.getString(R.string.pregen_last, android.text.format.DateUtils.getRelativeTimeSpanString(last));
            return m.getString(R.string.pregen_never);
        }

        /** The first text in a settings row (its title). */
        static TextView firstText(View v) {
            if (v instanceof TextView) return (TextView) v;
            if (v instanceof android.view.ViewGroup) {
                android.view.ViewGroup g = (android.view.ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) { TextView t = firstText(g.getChildAt(i)); if (t != null) return t; }
            }
            return null;
        }

        /** "3 covers · 1.2 MB", or "none". */
        static String fillsSummary(MainActivity m) {
            java.util.List<CoverFill.Entry> es = CoverFill.entries(m);
            int n = 0; long bytes = 0;
            for (CoverFill.Entry e : es) if (!e.off) { n++; bytes += e.bytes; }
            if (n == 0) return m.getString(R.string.cover_fills_none);
            return m.getString(R.string.cover_fills_count, n, mb(bytes));
        }

        static String mb(long n) {
            return n < 1024 * 1024 ? (n / 1024) + " KB" : String.format(java.util.Locale.US, "%.1f MB", n / 1048576.0);
        }

        /** The person-cover model: downloaded (its size), being downloaded (how far), or not there. */
        static String modelState(MainActivity m) {
            if (CoverFill.isDownloading()) {
                float p = CoverFill.getProgress();
                return p < 0f ? m.getString(R.string.cover_model_downloading_n) : m.getString(R.string.cover_model_downloading, Math.round(p * 100));
            }
            File f = CoverFill.modelFile(m);
            return CoverFill.hasModel(m) ? m.getString(R.string.cover_model_ready, String.format(java.util.Locale.US, "%.0f MB", f.length() / 1048576.0))
                    : m.getString(R.string.cover_model_none);
        }

        static String size(File dir) {
            long n = 0;
            File[] fs = dir == null ? null : dir.listFiles();
            if (fs != null) for (File f : fs) n += f.length();
            return n < 1024 * 1024 ? (n / 1024) + " KB" : String.format(java.util.Locale.US, "%.1f MB", n / 1048576.0);
        }
    }

    /**
     * The extended person covers made so far (user 2026-12-02, "거기에 생성된 확장 인물커버 관리 넣고 재생성도 되게"): each
     * with its picture and name, to make again (the next time it is shown; at once for the one playing) or to turn
     * back to the mirrors; and all of them at once.
     */
    static final class CoverFillPage extends Sub {
        CoverFillPage(MainActivity m) { super(m, R.string.cover_fills); }

        @Override void build() {
            MainActivity m = main;
            java.util.List<CoverFill.Entry> es = CoverFill.entries(m);
            Widgets.Group all = new Widgets.Group(m, null);
            // (user 2026-12-02, "재생성 로직이 왜 다음에 보일때야, 그러면 걍 삭제잖아": made again now, the old one kept till then)
            all.row(Icons.REPEAT, Ui.ACCENT, m.getString(R.string.cover_fills_redo_all), null, false, v -> redo(m, null));
            all.row(Icons.CLOSE, Ui.ACCENT, m.getString(R.string.cover_fills_delete_all), null, false, v -> {
                CoverFill.forget(m, null, false);
                changed(m, R.string.cleared);
            });
            content.addView(all, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(es.isEmpty() ? R.string.cover_fills_empty : R.string.cover_fills_note)));
            for (CoverFill.Entry e : es) {
                String name = e.label != null ? e.label : m.getString(R.string.cover_fills_unnamed);
                Widgets.Group g = new Widgets.Group(m, name);
                if (!e.files.isEmpty()) {
                    android.widget.ImageView iv = new android.widget.ImageView(m);
                    iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                    iv.setAdjustViewBounds(true);
                    iv.setMaxHeight(Ui.dp(220));
                    iv.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(12));
                    android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                    o.inSampleSize = 2;
                    iv.setImageBitmap(android.graphics.BitmapFactory.decodeFile(e.files.get(0).getAbsolutePath(), o));
                    g.addBlock(iv);
                }
                g.row(Icons.REPEAT, Ui.ACCENT, m.getString(e.off ? R.string.cover_fills_on : R.string.cover_fills_redo),
                        e.off ? m.getString(R.string.cover_fills_off_now)
                                : CoverFill.isRedoing(e.id) ? m.getString(R.string.cover_fills_redoing) : StoragePage.mb(e.bytes), false, v -> {
                    if (e.off) {
                        CoverFill.forget(m, e.id, false);
                        changed(m, R.string.cover_fills_redone);
                    } else redo(m, e.id);
                });
                if (!e.off) g.row(Icons.CLOSE, Ui.ACCENT, m.getString(R.string.cover_fills_off), null, false, v -> {
                    CoverFill.forget(m, e.id, true);
                    changed(m, R.string.cover_fills_off_done);
                });
                content.addView(g, Widgets.MW);
            }
        }

        private void redo(MainActivity m, Integer id) {
            Toast.makeText(m, R.string.cover_fills_redoing, Toast.LENGTH_SHORT).show();
            CoverFill.redo(m, id, new CoverFill.Made() {
                @Override public void run() {
                    changed(m, made > 0 ? R.string.cover_fills_redo_done : R.string.cover_fills_redo_failed);
                }
            });
            rebuild();
        }

        private void changed(MainActivity m, int toast) {
            Toast.makeText(m, toast, Toast.LENGTH_SHORT).show();
            if (m.np != null) m.np.invalidate();
            rebuild();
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
            g.row(Icons.LYRICS, Ui.ACCENT, m.getString(R.string.lyrics_source), "LRCLIB · NetEase · QQ · 벅스 · Kugou", false, null);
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
