package com.oneuibook.siren.next.output

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.media.MediaRoute2Info
import android.media.RoutingSessionInfo
import android.media.session.MediaController
import android.media.session.MediaSession
import android.os.Binder
import android.os.IInterface
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.link.OldSirens
import com.oneuibook.siren.next.link.old.LinkSession
import com.oneuibook.siren.next.link.old.LinkSong
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowApplicationPackageManager
import org.robolectric.shadows.ShadowBinder
import org.robolectric.shadows.ShadowServiceManager
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.time.Duration

/**
 * User 12-26, the Now Bar says "이 휴대전화" while the tablet plays. Android's own code on both sides of Siren: the app's
 * MediaRouter2, the system server's MediaRouter2ServiceImpl (which binds [RemoteRouteService] by its own rules, from the
 * manifest) and MediaRouter2Manager, which the system's screens ask for the name of a media session's device. Only the
 * one question "is this phone user active" is answered for the server. What One UI draws from it only a phone shows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36, 37], instrumentedPackages = ["com.android.server.media"], shadows = [RemoteRouteSystemTest.Server::class, RemoteRouteSystemTest.Packages::class, RemoteRouteSystemTest.Audio::class, RemoteRouteSystemTest.Installed::class])
class RemoteRouteSystemTest {
    @Implements(className = "com.android.server.media.MediaRouter2ServiceImpl", isInAndroidSdk = false)
    class Server {
        @Implementation fun isUserActiveLocked(user: Int): Boolean = true
        /** (the permission to look for routes with the screen off: Siren has none) */
        @Implementation fun checkMediaRoutingControlPermission(uid: Int, pid: Int, packageName: String): Boolean = false
    }
    /** (it waits for apps to be taken off the phone) */
    @Implements(className = "com.android.internal.content.PackageMonitor")
    class Packages { @Implementation fun register(c: Context, l: Looper, user: android.os.UserHandle, external: Boolean) {} }
    /** (the services a system server may ask for: this app's, from its manifest) */
    @Implements(className = "android.app.ApplicationPackageManager", isInAndroidSdk = false)
    class Installed : ShadowApplicationPackageManager() {
        @Implementation fun queryIntentServicesAsUser(i: Intent, flags: PackageManager.ResolveInfoFlags, user: Int): List<ResolveInfo> = queryIntentServices(i, flags.value.toInt())
    }
    /** (the phone's own outputs: its speaker is enough) */
    @Implements(className = "com.android.server.media.AudioRoutingUtils", isInAndroidSdk = false)
    class Audio {
        companion object { @Implementation @JvmStatic fun getMediaAudioProductStrategy(): Any? = null }
    }

    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private val tab = OutputDevice("tab", "Tab S10+", OutputDevice.Kind.CONNECT, "Tablet")
    private lateinit var manager: Any
    private val provider get() = ComponentName(app, RemoteRouteService::class.java)

    @Before fun system() {
        app.noSession = true // (Robolectric has no service to bind)
        ShadowBinder.setCallingUid(1000)
        shadowOf(app).grantPermissions(Binder.getCallingPid(), 1000, "android.permission.MEDIA_CONTENT_CONTROL")
        screen(true)
        // the system server's half, answering as the media_router service
        val server = Class.forName("com.android.server.media.MediaRouter2ServiceImpl")
        val made = server.declaredConstructors.maxBy { it.parameterCount }.apply { isAccessible = true }
        // (its context, its looper and, from Android 17 on, where it counts)
        val it = made.newInstance(*made.parameterTypes.map { p ->
            when (p) { Context::class.java -> app; Looper::class.java -> Looper.getMainLooper(); else -> p.getDeclaredConstructor().apply { isAccessible = true }.newInstance() }
        }.toTypedArray())
        @Suppress("UNCHECKED_CAST") val face = Class.forName("android.media.IMediaRouterService") as Class<out IInterface>
        val binder = Binder()
        val service = Proxy.newProxyInstance(face.classLoader, arrayOf(face)) { _, m, args ->
            if (m.name == "asBinder") return@newProxyInstance binder
            // (as MediaRouterService hands its calls on: by the same name and with the same values, now and then in another order)
            val given = args.orEmpty()
            val (real, sent) = if (m.name.startsWith("getSystemSessionInfo"))
                server.declaredMethods.first { r -> r.name == "getSystemSessionInfo" } to (if (args == null) arrayOf(null, null, false) else given)
            else {
                val types = m.parameterTypes.toList()
                val r = server.declaredMethods.first { r -> r.name == m.name && r.parameterTypes.sortedBy { it.name } == types.sortedBy { it.name } }
                r to (if (r.parameterTypes.toList() == types) given else Array(given.size) { i -> given[types.indexOf(r.parameterTypes[i])] })
            }
            try { real.invoke(it, *sent) } catch (e: InvocationTargetException) { throw e.targetException }
        }
        ShadowServiceManager.addBinderService(Context.MEDIA_ROUTER_SERVICE, face, service as IInterface)
        // Siren's half, where the system binds it
        val intent = Intent("android.media.MediaRoute2ProviderService").setComponent(provider)
        val s = Robolectric.buildService(RemoteRouteService::class.java, intent).create().get()
        shadowOf(app).setComponentNameAndServiceForBindServiceForIntent(intent, provider, s.onBind(intent))
        val screens = Class.forName("android.media.MediaRouter2Manager")
        // (one for each process: the last test's would ask the last test's server)
        screens.getDeclaredField("sInstance").apply { isAccessible = true }.set(null, null)
        manager = screens.getMethod("getInstance", Context::class.java).invoke(null, app)!!
        app.onScreen = true
        turn()
    }

    private fun screen(on: Boolean) = shadowOf(app.getSystemService(ActivityManager::class.java)).setUidImportance(app.applicationInfo.uid,
        if (on) ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND else ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE)
    private fun turn(ms: Long = 1_000) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun play(out: OutputDevice) {
        app.store.update {
            it.copy(track = Track(TrackId("spotify:Lemon"), "Lemon", "米津玄師", "Lemon", 255_000), output = out,
                playback = Playback(playing = true, reportedAtMs = android.os.SystemClock.elapsedRealtime(), durationMs = 255_000))
        }
        turn()
    }

    /** The session whose name the system's media card shows for Siren's media session (AOSP MediaDeviceManager.updateCurrent). */
    private fun named(): RoutingSessionInfo? {
        val session = MediaSession(app, "card")
        val controller = MediaController(app, session.sessionToken)
        val info = MediaController.PlaybackInfo::class.java.declaredConstructors.first { it.parameterCount == 6 }.apply { isAccessible = true }
            .newInstance(MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE, 0, 0, 0, null, app.sessionPlayer.deviceInfo.routingControllerId)
        shadowOf(controller).setPlaybackInfo(info as MediaController.PlaybackInfo)
        shadowOf(controller).setPackageName(app.packageName)
        return manager.javaClass.getMethod("getRoutingSessionForMediaController", MediaController::class.java).invoke(manager, controller) as RoutingSessionInfo?
    }

    /** The rows of the system's list for that session, beside the one playing, and a pick in it. */
    private fun rows(): List<MediaRoute2Info> {
        @Suppress("UNCHECKED_CAST")
        return manager.javaClass.getMethod("getTransferableRoutes", RoutingSessionInfo::class.java).invoke(manager, named()!!) as List<MediaRoute2Info>
    }
    private fun pick(r: MediaRoute2Info) {
        manager.javaClass.getMethod("transfer", RoutingSessionInfo::class.java, MediaRoute2Info::class.java, UserHandle::class.java, String::class.java)
            .invoke(manager, named()!!, r, Process.myUserHandle(), app.packageName)
        turn()
    }
    /** What the system's list hears of a pick. */
    private fun told(): List<String> {
        val l = ArrayList<String>()
        val face = Class.forName("android.media.MediaRouter2Manager\$Callback")
        val heard = Proxy.newProxyInstance(face.classLoader, arrayOf(face)) { p, m, a ->
            when (m.name) { "equals" -> p === a[0]; "hashCode" -> 1; "toString" -> "heard"; else -> { if (m.name.startsWith("onTransfer")) l += m.name; null } }
        }
        manager.javaClass.getMethod("registerCallback", java.util.concurrent.Executor::class.java, face).invoke(manager, app.mainExecutor, heard)
        return l
    }
    /** How often the system server holds Siren's service: it is the only one that binds here. */
    private fun bound() = shadowOf(app).boundServiceConnections.size

    @Test fun theSystemFindsTheDevicesNameForSirensMediaSession() {
        play(tab)
        assertEquals("Tab S10+", named()!!.name)
        assertEquals("told as a tablet", MediaRoute2Info.TYPE_REMOTE_TABLET, routes().single().type)
        assertEquals("its volume is its own", MediaRoute2Info.PLAYBACK_VOLUME_FIXED, named()!!.volumeHandling)
        play(tab.copy(id = "pc", name = "RogAlly", type = "Computer"))
        assertEquals("RogAlly", named()!!.name)
        play(OutputDevice.THIS_PHONE)
        assertNull(named())
        assertTrue(routes().isEmpty())
    }
    private fun routes(): List<MediaRoute2Info> {
        @Suppress("UNCHECKED_CAST")
        return (manager.javaClass.getMethod("getAllRoutes").invoke(manager) as List<MediaRoute2Info>).filter { !it.isSystemRoute }
    }

    /** For this phone's own sound the system keeps nothing of Siren's awake; a device's name stays with the app off the screen, and changes. */
    @Test fun itIsBoundOnlyWhileAnotherDevicePlays() {
        play(OutputDevice.THIS_PHONE)
        assertEquals(0, bound())
        app.onScreen = false; screen(false); turn()
        play(tab)
        assertEquals("the system starts no search with the app off the screen", 0, bound())
        assertNull(named())
        app.onScreen = true; screen(true); turn()
        assertEquals("Tab S10+", named()!!.name); assertEquals(1, bound())
        app.onScreen = false; screen(false); turn(60_000)
        assertEquals("Tab S10+", named()!!.name)
        play(tab.copy(id = "pc", name = "RogAlly", type = "Computer"))
        assertEquals("RogAlly", named()!!.name)
        play(OutputDevice.THIS_PHONE)
        assertNull(named()); assertEquals(0, bound())
    }

    private fun playing() = LinkSession(LinkSession.DEVICE, playing = true, atMs = System.currentTimeMillis(),
        songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)))

    /** The name pressed in the card, Siren 링크: the user's other Sirens and this phone, and each pick does what Siren's own list does. */
    @Test fun theSystemsListOffersTheOtherSirensAndThisPhone() {
        val others = OldSirens(app)
        val s10 = others.device("tabtabtab1", "탭 S10+", "TABLET")
        val fold = others.device("foldfold01", "Z Fold6", "FOLDABLE")
        s10.shows(playing())
        others.pump(); turn()
        assertEquals("탭 S10+", named()!!.name)
        assertEquals(listOf("Z Fold6"), rows().filter { !it.isSystemRoute }.map { it.name.toString() } - "탭 S10+")
        assertEquals("this phone is there too", 1, rows().count { it.isSystemRoute })
        val told = told()
        pick(rows().first { it.name == "Z Fold6" })
        others.pump()
        assertTrue("the tablet is asked to hand the song over: " + s10.log, "hand foldfold01 done=false" in s10.log)
        assertEquals("Z Fold6", named()!!.name)
        s10.hub.handTo(others.me, "foldfold01", done = true)
        others.pump()
        // (longer than the list waits for an answer, MediaRouter2Manager.TRANSFER_TIMEOUT_MS; a Siren that says nothing is lost)
        repeat(4) { fold.says(playing()); turn(10_000) }
        assertEquals("the list hears that it went there, never that it failed", listOf("onTransferred"), told.distinct())
        assertEquals("Z Fold6", named()!!.name)
        fold.log.clear()
        // (from the Now Bar: Siren is not on the screen)
        app.onScreen = false; screen(false); turn()
        pick(rows().first { it.isSystemRoute })
        others.pump()
        assertTrue("the Fold is asked to hand it back: " + fold.log, fold.log.any { "back" in it })
        assertNull(named())
        app.link.remote.end(false); turn()
        assertEquals(0, bound())
    }
}
