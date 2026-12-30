package dev.bkar81.nudgely.places

// Nudgely · reminders that ring at a place · © BYK. All Rights Reserved.
// Android checks the saved places itself (geofences). The location never leaves the phone.
import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dev.bkar81.nudgely.App
import dev.bkar81.nudgely.alerts.Alerts
import dev.bkar81.nudgely.data.Extras
import dev.bkar81.nudgely.data.Place
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.logic.Logic
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

object Places {
    fun hasFine(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun hasBackground(ctx: Context) = Build.VERSION.SDK_INT < 29 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    /** Place reminders can ring: turned on, and Android lets Nudgely check places in the background. */
    fun ready(ctx: Context) = Store.settings.placesOn && hasFine(ctx) && hasBackground(ctx)

    private fun pi(ctx: Context) = PendingIntent.getBroadcast(ctx, 7301, Intent(ctx, GeofenceReceiver::class.java).setAction("dev.bkar81.nudgely.PLACE"),
        PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))

    /** Tells Android which places to watch. Only places with an open place reminder are watched. */
    @SuppressLint("MissingPermission")
    fun register(ctx: Context, force: Boolean = false) {
        val c = LocationServices.getGeofencingClient(ctx)
        val want = if (ready(ctx)) Extras.activeLinks().groupBy { it.place }.mapNotNull { (pid, ls) ->
            val p = Extras.placeById(pid) ?: return@mapNotNull null
            var tr = 0
            if (ls.any { !it.leave }) tr = tr or Geofence.GEOFENCE_TRANSITION_ENTER
            if (ls.any { it.leave }) tr = tr or Geofence.GEOFENCE_TRANSITION_EXIT
            p to tr
        } else emptyList()
        val sig = want.joinToString("|") { (p, t) -> "${p.id},${p.lat},${p.lng},${p.radius},$t" }
        if (!force && sig == (Store.str("geoSig") ?: "")) return
        Store.putStr("geoSig", sig)
        runCatching { c.removeGeofences(pi(ctx)) }
        if (want.isEmpty()) return
        val req = GeofencingRequest.Builder().setInitialTrigger(0).addGeofences(want.map { (p, t) ->
            Geofence.Builder().setRequestId(p.id).setCircularRegion(p.lat, p.lng, p.radius.toFloat().coerceAtLeast(100f))
                .setExpirationDuration(Geofence.NEVER_EXPIRE).setTransitionTypes(t).build()
        }).build()
        runCatching { c.addGeofences(req, pi(ctx)).addOnFailureListener { Store.putStr("geoSig", "fail") } }.onFailure { Store.putStr("geoSig", "fail") }
    }

    /** Where the phone is now, or null. */
    @SuppressLint("MissingPermission")
    suspend fun here(ctx: Context): Location? {
        if (!hasFine(ctx)) return null
        val c = LocationServices.getFusedLocationProviderClient(ctx)
        return withTimeoutOrNull(20_000) {
            runCatching { c.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token).await() }.getOrNull()
                ?: runCatching { c.lastLocation.await() }.getOrNull()
        }
    }

    /** "12.97, 77.59" or a map link with @lat,lng or q=lat,lng */
    fun parseLatLng(text: String): Pair<Double, Double>? {
        val t = java.net.URLDecoder.decode(text.trim(), "UTF-8")
        val m = Regex("@(-?\\d{1,2}(?:\\.\\d+)?),\\s*(-?\\d{1,3}(?:\\.\\d+)?)").find(t)
            ?: Regex("[?&](?:q|ll|query|destination)=(-?\\d{1,2}(?:\\.\\d+)?),\\s*(-?\\d{1,3}(?:\\.\\d+)?)").find(t)
            ?: Regex("(-?\\d{1,2}\\.\\d{3,})\\s*[, ]\\s*(-?\\d{1,3}\\.\\d{3,})").find(t) ?: return null
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null; val lng = m.groupValues[2].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        return lat to lng
    }

    fun addPlace(name: String, lat: Double, lng: Double, radius: Int = 150): Place {
        val nm = Logic.validName(name).replaceFirstChar { it.uppercase() }
        val old = Extras.findPlace(nm)?.takeIf { it.name.equals(nm, true) }
        val p = old?.apply { this.lat = lat; this.lng = lng; this.radius = radius } ?: Place(Logic.uid(), nm, lat, lng, radius)
        Extras.savePlaces(Extras.places().filter { it.id != p.id } + p)
        return p
    }
    fun removePlace(ctx: Context, id: String) {
        Extras.savePlaces(Extras.places().filter { it.id != id })
        Extras.saveLinks(Extras.links().filter { it.place != id })
        register(ctx); Store.bump()
    }

    /** You reached (or left) a place: its reminders ring now. */
    fun arrived(ctx: Context, placeId: String, leave: Boolean, speak: Boolean = true): List<dev.bkar81.nudgely.data.Note> {
        val p = Extras.placeById(placeId) ?: return emptyList()
        val now = System.currentTimeMillis(); var k = 0
        for (l in Extras.links().filter { it.place == placeId && it.leave == leave }) {
            val n = Store.byId(l.note) ?: continue
            if (n.done && !l.every) continue
            if (n.done) { n.done = false; n.doneAt = null; n.doneBy = "" }
            n.due = now; n.lastAlert = null; n.nag = n.nag || Store.settings.nag
            n.notes = (if (leave) "You left the " else "You reached the ") + p.name
            if (!l.every) Extras.dropLink(n.id)
            Logic.touch(n); k++
        }
        val fired = if (k > 0) Alerts.fireDue(ctx) else emptyList()
        if (speak && fired.isNotEmpty()) Alerts.speakFired(ctx, fired, prefix(p.name, leave))
        register(ctx)
        return fired
    }
    fun prefix(name: String, leave: Boolean) = (if (leave) "You\u2019re leaving the " else "You\u2019ve reached the ") + name + ". "
}

class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx.applicationContext)
        val e = GeofencingEvent.fromIntent(intent) ?: return
        if (e.hasError()) return
        val leave = e.geofenceTransition == Geofence.GEOFENCE_TRANSITION_EXIT
        if (e.geofenceTransition != Geofence.GEOFENCE_TRANSITION_ENTER && !leave) return
        val all = e.triggeringGeofences.orEmpty().flatMap { g -> Places.arrived(ctx, g.requestId, leave, speak = false).map { it to g.requestId } }
        if (all.isEmpty()) return
        val name = dev.bkar81.nudgely.data.Extras.placeById(all.first().second)?.name ?: "place"
        Alerts.speakFired(ctx, all.map { it.first }, Places.prefix(name, leave), goAsync())
    }
}
