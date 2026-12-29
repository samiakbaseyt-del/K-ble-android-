package com.samqibla.app

import android.app.Application
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.location.Geocoder
import android.location.Location
import android.view.Display
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Place(
    val lat: Double,
    val lon: Double,
    val qibla: Double,
    val distanceKm: Double,
    val declination: Float,
    val expectedField: Float,
    val stale: Boolean,
    val city: String? = null
)

data class LocationState(
    val permission: Boolean = false,
    val enabled: Boolean = true,
    val place: Place? = null
)

class QiblaViewModel(app: Application) : AndroidViewModel(app) {
    private val display = (app.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
        .getDisplay(Display.DEFAULT_DISPLAY)

    private val _compass = MutableStateFlow<CompassReading?>(null)
    val compass = _compass.asStateFlow()

    private val _location = MutableStateFlow(LocationState())
    val location = _location.asStateFlow()

    private val sensor = CompassSensor(app, { display.rotation }) { _compass.value = it }
    private val source = LocationSource(app, ::onLocation)
    private var geocodeJob: Job? = null
    private var geocodedAt: Location? = null

    val hasSensor get() = sensor.available

    fun start() {
        sensor.start()
        refreshLocation()
    }

    fun stop() {
        sensor.stop()
        source.stop()
    }

    fun refreshLocation() {
        _location.update {
            val permission = source.hasPermission()
            it.copy(
                permission = permission,
                enabled = source.isEnabled(),
                place = if (permission) it.place else null
            )
        }
        geocodedAt = if (_location.value.place?.city == null) null else geocodedAt
        source.start()
    }

    private fun onLocation(location: Location, stale: Boolean) {
        val field = GeomagneticField(
            location.latitude.toFloat(),
            location.longitude.toFloat(),
            location.altitude.toFloat(),
            System.currentTimeMillis()
        )
        _location.update {
            it.copy(
                enabled = source.isEnabled(),
                place = Place(
                    lat = location.latitude,
                    lon = location.longitude,
                    qibla = QiblaMath.bearing(location.latitude, location.longitude),
                    distanceKm = QiblaMath.distanceKm(location.latitude, location.longitude),
                    declination = field.declination,
                    expectedField = field.fieldStrength / 1000f,
                    stale = stale,
                    city = it.place?.city
                )
            )
        }
        geocode(location)
    }

    /** City name needs the system geocoder (usually internet). Qibla works without it. */
    private fun geocode(location: Location) {
        val previous = geocodedAt
        if (previous != null && previous.distanceTo(location) < 1_000) return
        geocodedAt = location
        geocodeJob?.cancel()
        geocodeJob = viewModelScope.launch {
            val city = withContext(Dispatchers.IO) {
                try {
                    @Suppress("DEPRECATION")
                    Geocoder(getApplication<Application>(), Locale.getDefault())
                        .getFromLocation(location.latitude, location.longitude, 1)
                        ?.firstOrNull()
                        ?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
                } catch (_: Exception) {
                    null
                }
            }
            if (city == null) geocodedAt = null
            // A far move without a new name must not keep the old city.
            _location.update { s -> s.copy(place = s.place?.copy(city = city)) }
        }
    }

    override fun onCleared() = stop()
}

/** Heading relative to TRUE north (continuous value). */
fun trueHeading(reading: CompassReading, place: Place?): Double =
    reading.magneticHeading + (place?.declination ?: 0f)

fun hasInterference(reading: CompassReading, place: Place?): Boolean {
    val field = reading.fieldMicroTesla
    if (field == 0f) return false
    return if (place != null) abs(field - place.expectedField) > 12f
    else field < 22f || field > 68f
}

fun needsCalibration(reading: CompassReading) =
    reading.accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
