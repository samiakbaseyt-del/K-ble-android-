package com.samqibla.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat

/** Framework LocationManager: works offline and without Google Play Services. */
class LocationSource(
    private val context: Context,
    private val onLocation: (Location, Boolean) -> Unit
) : LocationListener {

    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var best: Location? = null

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasPermission() = granted(Manifest.permission.ACCESS_FINE_LOCATION) ||
        granted(Manifest.permission.ACCESS_COARSE_LOCATION)

    fun isEnabled() = LocationManagerCompat.isLocationEnabled(manager)

    @SuppressLint("MissingPermission")
    fun start() {
        stop()
        if (!hasPermission()) return
        best = null
        val providers = buildList {
            if (granted(Manifest.permission.ACCESS_FINE_LOCATION)) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { it in manager.allProviders }

        try {
            providers.mapNotNull { manager.getLastKnownLocation(it) }
                .maxByOrNull { it.time }
                ?.let { onLocation(it, true) }
            providers.forEach {
                manager.requestLocationUpdates(it, 5_000L, 10f, this, Looper.getMainLooper())
            }
        } catch (_: SecurityException) {
            // Permission was revoked while running.
        } catch (_: IllegalArgumentException) {
            // Provider is not available on this device.
        }
    }

    fun stop() = manager.removeUpdates(this)

    override fun onLocationChanged(location: Location) {
        val old = best
        // Do not replace a recent accurate fix with a much worse one.
        if (old == null || location.accuracy <= old.accuracy * 2 ||
            location.time - old.time > 30_000
        ) {
            best = location
            onLocation(location, false)
        }
    }

    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    @Deprecated("Required on Android 8-9")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
}
