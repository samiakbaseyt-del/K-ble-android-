package com.samqibla.app

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Pure math: no Android dependencies, independent of the compass sensors. */
object QiblaMath {
    const val KAABA_LAT = 21.4225
    const val KAABA_LON = 39.8262
    private const val EARTH_RADIUS_KM = 6371.0088

    /** Initial great-circle bearing to the Kaaba, degrees clockwise from TRUE north. */
    fun bearing(lat: Double, lon: Double): Double {
        val p1 = Math.toRadians(lat)
        val p2 = Math.toRadians(KAABA_LAT)
        val dl = Math.toRadians(KAABA_LON - lon)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return normalize(Math.toDegrees(atan2(y, x)))
    }

    fun distanceKm(lat: Double, lon: Double): Double {
        val p1 = Math.toRadians(lat)
        val p2 = Math.toRadians(KAABA_LAT)
        val dp = p2 - p1
        val dl = Math.toRadians(KAABA_LON - lon)
        val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * EARTH_RADIUS_KM * asin(min(1.0, sqrt(a)))
    }

    fun normalize(deg: Double): Double = ((deg % 360) + 360) % 360

    /** Signed shortest rotation from [from] to [to], in -180..180. Positive = turn right. */
    fun delta(from: Double, to: Double): Double = normalize(to - from + 180) - 180
}

/**
 * Adaptive low-pass filter for angles. The output is continuous (not wrapped),
 * so the dial never spins the long way round at 359° -> 0°.
 */
class HeadingFilter {
    private var value: Double? = null

    fun reset() { value = null }

    fun add(raw: Double, dtSeconds: Double): Double {
        val current = value ?: return QiblaMath.normalize(raw).also { value = it }
        val d = QiblaMath.delta(current, raw)
        // Small changes (jitter) are smoothed strongly, real turns follow quickly.
        val tau = if (abs(d) > 20) 0.08 else if (abs(d) > 5) 0.15 else 0.35
        val alpha = 1 - exp(-dtSeconds.coerceIn(0.001, 0.5) / tau)
        return (current + d * alpha).also { value = it }
    }
}
