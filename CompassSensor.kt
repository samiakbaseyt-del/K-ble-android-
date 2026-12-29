package com.samqibla.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import kotlin.math.abs
import kotlin.math.sqrt

data class CompassReading(
    /** Continuous, filtered heading from MAGNETIC north, degrees. */
    val magneticHeading: Double,
    /** SensorManager.SENSOR_STATUS_* */
    val accuracy: Int,
    val fieldMicroTesla: Float,
    val tilted: Boolean
)

class CompassSensor(
    context: Context,
    private val displayRotation: () -> Int,
    private val onReading: (CompassReading) -> Unit
) : SensorEventListener {

    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationVector = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val magnetometer = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    val available = magnetometer != null && (rotationVector != null || accelerometer != null)

    private val filter = HeadingFilter()
    private val gravity = FloatArray(3)
    private val magnetic = FloatArray(3)
    private var hasGravity = false
    private var hasMagnetic = false
    private var accuracy = SensorManager.SENSOR_STATUS_UNRELIABLE
    private var field = 0f
    private var lastTimestamp = 0L

    fun start() {
        if (!available) return
        stop()
        filter.reset()
        lastTimestamp = 0L
        hasGravity = false
        hasMagnetic = false
        val rate = SensorManager.SENSOR_DELAY_GAME
        manager.registerListener(this, magnetometer, rate)
        if (rotationVector != null) manager.registerListener(this, rotationVector, rate)
        else manager.registerListener(this, accelerometer, rate)
    }

    fun stop() = manager.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        val matrix = FloatArray(9)
        when (event.sensor.type) {
            Sensor.TYPE_MAGNETIC_FIELD -> {
                lowPass(event.values, magnetic, hasMagnetic)
                hasMagnetic = true
                accuracy = event.accuracy
                val (x, y, z) = Triple(magnetic[0], magnetic[1], magnetic[2])
                field = sqrt(x * x + y * y + z * z)
                return
            }
            Sensor.TYPE_ACCELEROMETER -> {
                lowPass(event.values, gravity, hasGravity)
                hasGravity = true
                if (!hasMagnetic ||
                    !SensorManager.getRotationMatrix(matrix, null, gravity, magnetic)) return
            }
            Sensor.TYPE_ROTATION_VECTOR ->
                // Some older devices fail on vectors longer than 4.
                SensorManager.getRotationMatrixFromVector(
                    matrix, event.values.copyOf(minOf(4, event.values.size))
                )
            else -> return
        }
        publish(matrix, event.timestamp)
    }

    private fun publish(matrix: FloatArray, timestamp: Long) {
        val (ax, ay) = when (displayRotation()) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        var screen = FloatArray(9)
        SensorManager.remapCoordinateSystem(matrix, ax, ay, screen)
        val tilted = abs(screen[7]) > 0.5f || screen[8] < 0.5f
        // Phone held upright: use the direction the back camera faces.
        if (screen[7] > 0.75f) {
            val upright = FloatArray(9)
            SensorManager.remapCoordinateSystem(
                screen, SensorManager.AXIS_X, SensorManager.AXIS_Z, upright
            )
            screen = upright
        }
        val orientation = FloatArray(3)
        SensorManager.getOrientation(screen, orientation)
        val dt = if (lastTimestamp == 0L) 0.02 else (timestamp - lastTimestamp) / 1e9
        lastTimestamp = timestamp
        val heading = filter.add(Math.toDegrees(orientation[0].toDouble()), dt)
        onReading(CompassReading(heading, accuracy, field, tilted))
    }

    private fun lowPass(input: FloatArray, output: FloatArray, initialized: Boolean) {
        for (i in 0..2) {
            output[i] = if (initialized) output[i] + 0.15f * (input[i] - output[i]) else input[i]
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, value: Int) {
        if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) accuracy = value
    }
}
