package probe.drm;

import android.app.Activity;
import android.media.MediaDrm;
import android.os.*;
import android.util.Log;
import android.webkit.*;
import android.widget.FrameLayout;
import java.util.UUID;

/** Throwaway: what MediaDrm.isCryptoSchemeSupported costs, first and later, and when the WebView asks it on the main thread. */
public class Main extends Activity {
    static final UUID WV = new UUID(0xEDEF8BA979D64ACEL, 0xA3C827DCD51D21EDL);
    static final long T0 = SystemClock.elapsedRealtime();
    static MediaDrm held;
    static void say(String s) { Log.i("PROBE", (SystemClock.elapsedRealtime() - T0) + " " + s); }
    static long check(String what) {
        long t = System.nanoTime();
        boolean ok = MediaDrm.isCryptoSchemeSupported(WV);
        long ms = (System.nanoTime() - t) / 1000;
        say("check " + what + ": " + ms / 1000.0 + " ms, " + ok);
        return ms;
    }
    static void hold() {
        long t = System.nanoTime();
        try { held = new MediaDrm(WV); say("held: " + (System.nanoTime() - t) / 1e6 + " ms, level " + held.getPropertyString("securityLevel")); } catch (Throwable e) { say("hold failed: " + e); }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String mode = getIntent().getStringExtra("mode"), page = getIntent().getStringExtra("page");
        say("mode " + mode + " page " + page + " webview " + WebView.getCurrentWebViewPackage().versionName);
        if ("race".equals(mode)) { new Thread(() -> { race("free"); hold(); race("held"); say("done"); }).start(); return; }
        if ("checks".equals(mode)) { new Thread(() -> checks()).start(); return; }
        sampler();
        if ("warm".equals(mode) || "hold".equals(mode)) new Thread(() -> { if ("hold".equals(mode)) hold(); else check("warm"); }).start();
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false);
        w.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage m) { say("page: " + m.message()); return true; }
            @Override public void onPermissionRequest(PermissionRequest r) { say("permission " + r.getOrigin()); r.grant(r.getResources()); }
        });
        w.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { say("net " + r.getUrl().getHost() + r.getUrl().getPath()); return null; }
        });
        ((FrameLayout) findViewById(android.R.id.content)).addView(w, new FrameLayout.LayoutParams(1, 1));
        say("webview made");
        w.loadDataWithBaseURL("https://siren.local/", "sdk".equals(page) ? sdk() : eme(), "text/html", "utf-8", null);
    }

    static void race(String how) {
        check(how + " first");
        for (int gap = 2500; gap <= 6000; gap += 250) { SystemClock.sleep(gap); check(how + ", " + gap + " ms after the last"); }
    }

    static void checks() {
        check("1st"); check("2nd"); check("3rd");
        for (int s : new int[] {1, 4, 10, 20, 40}) { SystemClock.sleep(s * 1000L); check("after " + s + " s"); }
        hold();
        for (int s : new int[] {10, 40}) { SystemClock.sleep(s * 1000L); check("held, after " + s + " s"); }
        held.close(); held = null;
        SystemClock.sleep(40_000); check("let go, after 40 s");
        say("done");
    }

    /** The main thread in MediaDrm, and anything that holds it long. */
    static void sampler() {
        final Thread main = Looper.getMainLooper().getThread();
        Thread t = new Thread(() -> {
            String in = null; long since = 0;
            while (true) {
                String now = null;
                for (StackTraceElement e : main.getStackTrace()) if (e.getClassName().startsWith("android.media.MediaDrm")) now = e.getMethodName();
                long c = SystemClock.elapsedRealtime();
                if (now == null ? in != null : !now.equals(in)) {
                    if (in != null) say("MAIN in MediaDrm." + in + " for " + (c - since) + " ms");
                    in = now; since = c;
                }
                SystemClock.sleep(2);
            }
        });
        t.setDaemon(true); t.start();
        final long[] from = {0};
        Looper.getMainLooper().setMessageLogging(x -> {
            if (x.startsWith(">")) from[0] = SystemClock.elapsedRealtime();
            else { long ms = SystemClock.elapsedRealtime() - from[0]; if (ms >= 40) say("MAIN busy " + ms + " ms: " + x); }
        });
    }

    static String eme() {
        return "<!DOCTYPE html><script>var c=[{initDataTypes:['cenc'],audioCapabilities:[{contentType:'audio/mp4; codecs=\"mp4a.40.2\"'}]}];"
            + "function ask(n){var t=performance.now();return navigator.requestMediaKeySystemAccess('com.widevine.alpha',c).then(function(a){console.log('eme '+n+' yes '+Math.round(performance.now()-t)+' ms');return a;},function(e){console.log('eme '+n+' '+e);});}"
            + "console.log('page up');setTimeout(function(){ask('1st').then(function(){return ask('2nd');}).then(function(a){var t=performance.now();return a&&a.createMediaKeys().then(function(){console.log('keys '+Math.round(performance.now()-t)+' ms');},function(e){console.log('keys '+e);});}).then(function(){setTimeout(function(){ask('later');},5000);});},3000);</script>";
    }

    /** Spotify's own script with a token that is none, as Siren's hidden page has it; connect() 12 s after it is ready. */
    static String sdk() {
        return "<!DOCTYPE html><script>window.onSpotifyWebPlaybackSDKReady=function(){console.log('sdk ready');"
            + "var p=new Spotify.Player({name:'probe',volume:1,enableMediaSession:false,getOAuthToken:function(cb){console.log('token asked');cb('none');}});"
            + "['ready','not_ready','initialization_error','authentication_error','account_error','playback_error'].forEach(function(n){p.addListener(n,function(e){console.log(n+' '+((e&&e.message)||''));});});"
            + "console.log('player made');setTimeout(function(){console.log('connect');p.connect().then(function(x){console.log('connect says '+x);});},12000);};</script>"
            + "<script src='https://sdk.scdn.co/spotify-player.js'></script>";
    }
}
