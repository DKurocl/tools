package ua.olex.tools.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.location.Location
import android.location.LocationManager

/** Difference between true and magnetic north, from the World Magnetic Model in the platform. */
object Declination {
    /** Degrees, east positive. */
    fun at(latitude: Double, longitude: Double, altitudeMetres: Double, timeMillis: Long): Double =
        GeomagneticField(latitude.toFloat(), longitude.toFloat(), altitudeMetres.toFloat(), timeMillis).declination.toDouble()

    fun at(location: Location, timeMillis: Long): Double = at(location.latitude, location.longitude, if (location.hasAltitude()) location.altitude else 0.0, timeMillis)
}

/**
 * The last place the phone knew (network or passive), never a new fix: declination changes by a degree
 * over hundreds of kilometres, so an approximate, old position is enough. Needs only the approximate
 * location permission; returns null without it.
 */
class ApproximateLocation(private val context: Context) {
    val granted: Boolean get() = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // The permission is declared by the app and checked right here; lint cannot see through the library boundary.
    @SuppressLint("MissingPermission")
    fun lastKnown(): Location? {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        return listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.FUSED_PROVIDER)
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
    }
}
