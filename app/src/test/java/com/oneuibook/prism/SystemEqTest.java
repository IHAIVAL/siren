package com.oneuibook.prism;

import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.audiofx.AudioEffect;
import android.os.Looper;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowPackageManager;

import java.time.Duration;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * The phone's equalizer instead of the app's own (user 2026-12-03, "EQ말인데 걍 시스템으로 넘기고 앱애선 빼지?"): the settings
 * row opens the system panel and is hidden when the phone has none; on-device songs announce their audio session.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SystemEqTest {

    private static void idle(long ms) {
        for (long t = 0; t < ms; t += 16) Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
    }

    @After public void tearDown() { Eq.release(RuntimeEnvironment.getApplication()); }

    private static String allText(android.view.View v) {
        StringBuilder sb = new StringBuilder();
        collect(v, sb);
        return sb.toString();
    }

    private static void collect(android.view.View v, StringBuilder sb) {
        if (v instanceof android.widget.TextView) sb.append(((android.widget.TextView) v).getText()).append('\n');
        sb.append(ComposeText.of(v));
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), sb);
        }
    }

    /** A phone equalizer app (as Samsung's SoundAlive answers the panel action). */
    private static void installEqualizer() {
        ShadowPackageManager pm = Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
        ComponentName cn = new ComponentName("com.sec.android.app.soundalive", "com.sec.android.app.soundalive.ControlPanel");
        pm.addActivityIfNotPresent(cn);
        IntentFilter f = new IntentFilter(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
        f.addCategory(Intent.CATEGORY_DEFAULT);   // as every activity that implicit intents can start declares
        pm.addIntentFilterForActivity(cn, f);
    }

    @Test public void settingsRowOpensThePhonesEqualizerOnlyWhenThereIsOne() {
        RuntimeEnvironment.setQualifiers("ko-w393dp-h852dp-xxhdpi");
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
        idle(600);
        MainActivity a = c.get();
        String title = a.getString(R.string.eq_title);

        assertFalse("no equalizer on this phone", Eq.available(a));
        a.push(new Settings.PlaybackPage(a)); idle(600);
        assertFalse("no row without a phone equalizer:\n" + allText(a.currentPage()), allText(a.currentPage()).contains(title));
        a.pop(); idle(400);

        installEqualizer();
        assertTrue("the phone's equalizer is seen", Eq.available(a));
        a.push(new Settings.PlaybackPage(a)); idle(600);
        String t = allText(a.currentPage());
        assertTrue("the row is there:\n" + t, t.contains(title) && t.contains(a.getString(R.string.eq_system)));
        a.pop(); idle(400);

        Eq.open(a);
        ShadowActivity.IntentForResult started = Shadows.shadowOf(a).getNextStartedActivityForResult();
        assertNotNull("the panel was opened", started);
        assertEquals(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL, started.intent.getAction());
        assertEquals(a.getPackageName(), started.intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME));
        assertTrue("it names an audio session", started.intent.hasExtra(AudioEffect.EXTRA_AUDIO_SESSION));
        assertEquals(Eq.REQUEST_PANEL, started.requestCode);
        c.pause().stop().destroy();
    }

    @Test public void onDeviceSongsAnnounceTheirSession() {
        android.app.Application app = RuntimeEnvironment.getApplication();
        Eq.attach(app, 41);
        Eq.attach(app, 41);   // the same session again: no second announcement
        Eq.release(app);
        List<Intent> sent = Shadows.shadowOf(app).getBroadcastIntents();
        int open = 0, close = 0;
        for (Intent i : sent) {
            if (AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(i.getAction())) {
                open++;
                assertEquals(41, i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1));
                assertEquals(app.getPackageName(), i.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME));
            } else if (AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION.equals(i.getAction())) {
                close++;
                assertEquals(41, i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1));
            }
        }
        assertEquals("opened once", 1, open);
        assertEquals("closed once", 1, close);
        assertEquals(0, Eq.announced());
    }
}
