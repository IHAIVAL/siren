package com.oneuibook.prism;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.audiofx.AudioEffect;

/**
 * The phone's own equalizer (user 2026-12-03, "EQ말인데 걍 시스템으로 넘기고 앱애선 빼지?"): the app no longer has an
 * equalizer of its own. Settings and the player's menus open the system one (Samsung's SoundAlive, or any app that
 * answers {@link AudioEffect#ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL}); the entries are hidden when nothing answers.
 * On-device songs announce their audio session so a per-session equalizer can attach to it, as music players do.
 */
final class Eq {
    private Eq() {}

    /** Request code for the panel: equalizer apps expect startActivityForResult (they read the calling package). */
    static final int REQUEST_PANEL = 79;

    /** The session announced to the system equalizer (0 = none). */
    private static int announced;

    /** The panel intent for the on-device player's session (0 = the whole output, which Samsung's SoundAlive uses). */
    static Intent panel(Context c) {
        return new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
                .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, LocalMusic.audioSession())
                .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, c.getPackageName())
                .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC);
    }

    /** Whether the phone has an equalizer to open (the manifest's queries lets the app see it). */
    static boolean available(Context c) {
        try { return panel(c).resolveActivity(c.getPackageManager()) != null; } catch (Exception e) { return false; }
    }

    static void open(Activity a) {
        try { a.startActivityForResult(panel(a), REQUEST_PANEL); }
        catch (Exception e) { android.widget.Toast.makeText(a, R.string.action_failed, android.widget.Toast.LENGTH_SHORT).show(); }
    }

    /** An on-device song plays on this session: let the system equalizer attach to it. */
    static void attach(Context c, int session) {
        if (session <= 0 || session == announced) return;
        release(c);
        c.sendBroadcast(new Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
                .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, session)
                .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, c.getPackageName())
                .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC));
        announced = session;
    }

    /** Bit-perfect output (an effect would pull the stream back into the mixer) or playback over: detach. */
    static void release(Context c) {
        if (announced <= 0) return;
        c.sendBroadcast(new Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
                .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, announced)
                .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, c.getPackageName()));
        announced = 0;
    }

    /** The announced session, for tests. */
    static int announced() { return announced; }
}
