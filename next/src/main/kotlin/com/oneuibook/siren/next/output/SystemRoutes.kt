package com.oneuibook.siren.next.output

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRoute2Info
import android.media.MediaRouter2
import android.media.RouteDiscoveryPreference
import androidx.annotation.RequiresApi
import com.oneuibook.siren.next.state.OutputDevice

/**
 * 3.7.4: the phone's own media outputs as the system switches them (what the output button of the quick settings does):
 * a transfer moves the whole phone's media sound, so also the in-app web player's, which no app can route by itself.
 * Android shows them to an app that holds both "nearby devices" permissions ([PERMISSIONS]); to any other it shows one
 * default route and refuses every transfer (AOSP MediaRouter2ServiceImpl, Android 14 and later; not in the public
 * documentation). An interface so the switching is tested without a phone.
 */
interface SystemRoutes {
    /** The outputs, the connected but idle Bluetooth devices too, and the one media plays to ([selected] null: a kind Siren has no row for). */
    data class Seen(val routes: List<Outputs.Route>, val selected: Outputs.Route?)

    /** The app holds the permissions the system asks for. */
    fun allowed(): Boolean

    /** From now on [changed] when the outputs or the selected one change, [refused] when the system turns a transfer down; main thread. */
    fun start(changed: () -> Unit, refused: () -> Unit)

    /** What the system shows this app now; null when that is only its default route (it won't let the app switch). */
    fun seen(): Seen?

    /** Asks for the sound to go to the route [sys] ([Outputs.Route.sys]); false when it is not there any more. */
    fun transfer(sys: String): Boolean

    companion object {
        /** Siren never scans: the system only looks at whether both are held. */
        val PERMISSIONS = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
    }
}

/** The platform's MediaRouter2 (its system routes and the system controller). Registered once, as long as the app lives. */
@RequiresApi(34)
class RouterRoutes(context: Context) : SystemRoutes {
    private val app = context.applicationContext
    private var router: MediaRouter2? = null

    override fun allowed(): Boolean = SystemRoutes.PERMISSIONS.all { app.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    override fun start(changed: () -> Unit, refused: () -> Unit) {
        val r = MediaRouter2.getInstance(app)
        val main = app.mainExecutor
        // (passive: the outputs already connected, nothing is searched for)
        r.registerRouteCallback(main, object : MediaRouter2.RouteCallback() {
            override fun onRoutesUpdated(routes: List<MediaRoute2Info>) = changed()
        }, RouteDiscoveryPreference.Builder(listOf(MediaRoute2Info.FEATURE_LIVE_AUDIO), false).build())
        r.registerControllerCallback(main, object : MediaRouter2.ControllerCallback() {
            override fun onControllerUpdated(controller: MediaRouter2.RoutingController) = changed()
        })
        // (onTransfer is no proof: it is also told when nothing moved. The selected route is what counts)
        r.registerTransferCallback(main, object : MediaRouter2.TransferCallback() {
            override fun onTransferFailure(requestedRoute: MediaRoute2Info) = refused()
        })
        router = r
    }

    override fun seen(): SystemRoutes.Seen? = router?.let { r -> runCatching { look(r) }.getOrNull() }

    private fun look(r: MediaRouter2): SystemRoutes.Seen? {
        val infos = r.routes.filter { it.isSystemRoute && !it.id.endsWith(DEFAULT) }
        if (infos.isEmpty()) return null
        val selected = r.systemController.selectedRoutes.firstOrNull()?.id
        return SystemRoutes.Seen(infos.mapNotNull(::route), infos.firstOrNull { it.id == selected }?.let(::route))
    }

    override fun transfer(sys: String): Boolean {
        val r = router ?: return false
        val target = r.routes.firstOrNull { it.id == sys } ?: return false
        r.transferTo(target)
        return true
    }

    // (a system route's type numbers are AudioDeviceInfo's)
    private fun route(i: MediaRoute2Info): Outputs.Route? {
        val kind = LocalRoutes.kindOf(i.type) ?: return null
        return Outputs.Route(0, if (kind == OutputDevice.Kind.THIS_PHONE) "" else i.name.toString().trim(), kind, i.id, LocalRoutes.formOf(i.type))
    }

    private companion object {
        /** MediaRoute2Info.ROUTE_ID_DEFAULT (hidden): the one route an app without the permissions is shown. */
        const val DEFAULT = "DEFAULT_ROUTE"
    }
}
