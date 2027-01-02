package com.oneuibook.siren.next.output

import android.content.Context
import android.media.MediaRoute2Info
import android.media.MediaRoute2ProviderService
import android.media.MediaRouter2
import android.media.RouteDiscoveryPreference
import android.media.RoutingSessionInfo
import android.os.Bundle
import androidx.annotation.RequiresApi
import com.oneuibook.siren.next.SirenApp
import java.util.UUID

/**
 * Siren's outputs as Android asks an app for them ([RemoteRoute] says which). The system binds it only while Siren itself
 * looks for routes or has a session on one (the manifest's SELF_SCAN_ONLY), so no other app's search and no other app's
 * media card starts Siren: true from Android 16 on (AOSP MediaRoute2ProviderServiceProxy.shouldBind), and below it the
 * service is off (`names_remote`).
 */
@RequiresApi(36)
class RemoteRouteService : MediaRoute2ProviderService() {
    private val phone get() = (application as SirenApp).routePhone

    override fun onCreate() {
        super.onCreate()
        phone?.bound(this)
    }

    override fun onDestroy() {
        phone?.unbound(this)
        super.onDestroy()
    }

    override fun onCreateSession(requestId: Long, packageName: String, routeId: String, sessionHints: Bundle?) {
        val s = if (packageName == this.packageName) phone?.session(UUID.randomUUID().toString(), routeId) else null
        if (s != null) notifySessionCreated(requestId, s) else notifyRequestFailed(requestId, REASON_ROUTE_NOT_AVAILABLE)
    }

    override fun onReleaseSession(requestId: Long, sessionId: String) {
        phone?.told("the system ends the route session", sessionId)
        // (in this order, as in [RouterPhone.drop])
        notifySessionReleased(sessionId)
        phone?.released(sessionId)
    }

    override fun onTransferToRoute(requestId: Long, sessionId: String, routeId: String) {
        phone?.told("the system moves the route session to another device", sessionId)
        phone?.heard?.picked(routeId)
    }

    // (a session is on one device, and that one's volume is its own affair)
    override fun onSelectRoute(requestId: Long, sessionId: String, routeId: String) = notifyRequestFailed(requestId, REASON_INVALID_COMMAND)
    override fun onDeselectRoute(requestId: Long, sessionId: String, routeId: String) = notifyRequestFailed(requestId, REASON_INVALID_COMMAND)
    override fun onSetRouteVolume(requestId: Long, routeId: String, volume: Int) = notifyRequestFailed(requestId, REASON_INVALID_COMMAND)
    override fun onSetSessionVolume(requestId: Long, sessionId: String, volume: Int) = notifyRequestFailed(requestId, REASON_INVALID_COMMAND)

    companion object {
        /** What only Siren looks for. */
        const val FEATURE = "com.oneuibook.siren.next.REMOTE"

        fun route(s: RemoteRoute.Spot, packageName: String): MediaRoute2Info = MediaRoute2Info.Builder(s.route, s.name)
            .addFeature(FEATURE).addFeature(MediaRoute2Info.FEATURE_REMOTE_AUDIO_PLAYBACK)
            .setType(RemoteRoute.typeOf(s))
            .setVolumeHandling(MediaRoute2Info.PLAYBACK_VOLUME_FIXED)
            // (the system's own list shows them; another app does not)
            .setVisibilityRestricted(setOf(packageName))
            .build()

        /** The session [id] on [s], from where it can go on on [others]: only so the system's list has them. */
        fun session(id: String, packageName: String, s: RemoteRoute.Spot, others: List<RemoteRoute.Spot>): RoutingSessionInfo = RoutingSessionInfo.Builder(id, packageName)
            .setName(s.name).addSelectedRoute(s.route).setVolumeHandling(MediaRoute2Info.PLAYBACK_VOLUME_FIXED)
            .apply { for (o in others) addTransferableRoute(o.route) }.build()
    }
}

/** [RemoteRoute.Phone] on Android's MediaRouter2: this app as the one that looks for routes, and [RemoteRouteService] as the one that has them. */
@RequiresApi(36)
class RouterPhone(context: Context) : RemoteRoute.Phone {
    private val app = context.applicationContext
    private val router by lazy { MediaRouter2.getInstance(app) }
    override lateinit var heard: RemoteRoute.Heard
    private var spots = emptyList<RemoteRoute.Spot>()
    private var service: RemoteRouteService? = null
    private var looking: Boolean? = null
    /** The session: as the router has it, its id as the service gave it, and the device it is on. */
    private var held: MediaRouter2.RoutingController? = null
    private var session = ""
    private var on: RemoteRoute.Spot? = null
    /** Where the next session is to be, once this one lets it ([move]). */
    private var next: String? = null

    private val routes = object : MediaRouter2.RouteCallback() {
        override fun onRoutesUpdated(routes: List<MediaRoute2Info>) { proceed(); heard.listed() }
    }
    private val moves = object : MediaRouter2.TransferCallback() {
        override fun onTransfer(oldController: MediaRouter2.RoutingController, newController: MediaRouter2.RoutingController) {
            if (newController === router.systemController) {
                // (01-02: written with Android's own word on why, FALLBACK being a change nobody chose; it is acted on only where this
                // device follows by itself, as no phone has shown what One UI says for a pick in its panel)
                val why = newController.routingSessionInfo.transferReason
                if (oldController === held) told("the system's own output took over: " + when (why) {
                    RoutingSessionInfo.TRANSFER_REASON_SYSTEM_REQUEST -> "asked by the system (its panel)"
                    RoutingSessionInfo.TRANSFER_REASON_APP -> "asked by this app"
                    else -> "nobody asked (fallback)"
                })
                // (the router lets the session go right after this)
                if (oldController === held) {
                    held = null; next = null; service?.notifySessionReleased(session)
                    if (why == RoutingSessionInfo.TRANSFER_REASON_SYSTEM_REQUEST || why == RoutingSessionInfo.TRANSFER_REASON_APP) heard.left() else heard.fellBack()
                }
                return
            }
            held = newController
            session = own(newController.id)
            val route = newController.routingSessionInfo.selectedRoutes.firstOrNull()?.let(::own).orEmpty()
            on = spotOf(route)
            heard.on(newController.id, route)
            if (oldController !== router.systemController) oldController.release()
        }
        override fun onTransferFailure(requestedRoute: MediaRoute2Info) { if (!requestedRoute.isSystemRoute) heard.refused() }
        override fun onStop(controller: MediaRouter2.RoutingController) { if (controller === held) { held = null; heard.lost() } }
    }
    private val updates = object : MediaRouter2.ControllerCallback() {
        override fun onControllerUpdated(controller: MediaRouter2.RoutingController) { if (controller === held) proceed() }
    }

    /** The system puts the provider's name before the ids it is given. */
    private fun own(id: String) = id.substringAfter(':')
    private fun spotOf(route: String): RemoteRoute.Spot? = spots.firstOrNull { it.route == route }

    override fun publish(spots: List<RemoteRoute.Spot>) {
        this.spots = spots
        service?.let(::tellRoutes)
        if (next == null) tellSession(spots)
    }
    private fun tellRoutes(s: RemoteRouteService) = s.notifyRoutes(spots.map { RemoteRouteService.route(it, app.packageName) })
    /** The session there is can go on on [others]. */
    private fun tellSession(others: List<RemoteRoute.Spot>) {
        val at = on
        if (held != null && at != null) service?.notifySessionUpdated(RemoteRouteService.session(session, app.packageName, at, others - at))
    }

    /** A new session [id] on [route], or null: no such device. */
    fun session(id: String, route: String): RoutingSessionInfo? = spotOf(route)?.let { RemoteRouteService.session(id, app.packageName, it, spots - it) }

    override fun look(looking: Boolean?) {
        if (looking == this.looking) return
        if (looking == null) {
            router.unregisterRouteCallback(routes)
            router.unregisterTransferCallback(moves)
            router.unregisterControllerCallback(updates)
        } else {
            if (this.looking == null) {
                // (at once, not a turn later: the router tells it on the main thread, and [drop]'s order holds for a pick of this phone too)
                router.registerTransferCallback(Runnable::run, moves)
                router.registerControllerCallback(app.mainExecutor, updates)
            }
            // (live audio: the phone's own outputs, without which the system's list has no way back to this phone)
            router.registerRouteCallback(app.mainExecutor, routes,
                RouteDiscoveryPreference.Builder(listOf(RemoteRouteService.FEATURE, MediaRoute2Info.FEATURE_LIVE_AUDIO), looking).build())
        }
        this.looking = looking
    }

    override fun go(route: String): Boolean {
        val r = router.routes.firstOrNull { !it.isSystemRoute && own(it.id) == route } ?: return false
        router.transferTo(r)
        return true
    }

    /**
     * A new session for the new device, so that the media session's id changes with it: that is when the system's screens
     * read the name anew (of a change within a session, Android 17 tells only those that follow this very app). A session
     * that offers the device itself would only be changed, so it offers none first. It says the new device already: that
     * is the answer the system's list waits for after a pick, else it says half a minute later that the pick failed.
     */
    override fun move(route: String) {
        next = route
        on = spotOf(route) ?: on
        tellSession(emptyList())
        proceed()
    }
    private fun proceed() {
        val to = next ?: return
        if (held?.routingSessionInfo?.transferableRoutes?.isEmpty() == true && go(to)) next = null
    }

    override fun drop() {
        val h = held ?: return
        held = null; next = null
        // (in this order: the system looks whether it still needs the service as it hears the second, and the session has
        // to be gone by then; else it would keep the app's process up until some app looks for routes)
        service?.notifySessionReleased(session)
        h.release()
    }

    /** For the record of songs that move between the user's devices. Of session [id] (null: the one held); not what this app ended itself. */
    fun told(what: String, id: String? = null) { if (held != null && (id == null || id == session)) com.oneuibook.siren.next.playback.EventLogs.buds.add(what) }

    fun bound(s: RemoteRouteService) { service = s; tellRoutes(s) }
    fun unbound(s: RemoteRouteService) { if (service === s) service = null }
    /** The system asks for the session's end: a button of its own. */
    fun released(id: String) { if (held != null && id == session) { held = null; next = null; heard.left() } }
}
