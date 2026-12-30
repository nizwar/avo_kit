package com.avodroid.gamelink

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.view.Surface

/** The phone's motion sensors, or a test's. */
interface GameSensors {
    /** Whether this phone can do [use]. */
    fun can(use: GameMotion.Use): Boolean

    fun start(onSample: (MotionSample) -> Unit)

    fun stop()
}

/**
 * The phone's gyroscope and accelerometer as a controller's ([MotionSample]),
 * at 120 a second: no permission needed below 200. [rotation] is how the
 * screen is turned now (`Display.getRotation`). Runs only between [start]
 * and [stop], on the main thread.
 */
class MotionSensors(context: Context, private val rotation: () -> Int) :
    GameSensors,
    SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val gyroscope: Sensor? = manager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelerometer: Sensor? = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var accel = floatArrayOf(0f, 1f, 0f)
    private var onSample: ((MotionSample) -> Unit)? = null

    override fun can(use: GameMotion.Use): Boolean = when (use) {
        GameMotion.Use.OFF -> true
        GameMotion.Use.STEER -> accelerometer != null
        GameMotion.Use.LOOK, GameMotion.Use.CONTROLLER -> gyroscope != null && accelerometer != null
    }

    override fun start(onSample: (MotionSample) -> Unit) {
        val running = this.onSample != null
        this.onSample = onSample
        if (running) return
        val main = Handler(Looper.getMainLooper())
        accelerometer?.let { manager?.registerListener(this, it, INTERVAL_US, main) }
        gyroscope?.let { manager?.registerListener(this, it, INTERVAL_US, main) }
    }

    override fun stop() {
        if (onSample == null) return
        onSample = null
        manager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val send = onSample ?: return
        val axes = toController(rotation(), event.values[0], event.values[1], event.values[2])
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                accel = FloatArray(3) { axes[it] / SensorManager.GRAVITY_EARTH }
                // Without a gyroscope the tilt alone still steers.
                if (gyroscope == null) send(MotionSample(FloatArray(3), accel, event.timestamp))
            }

            Sensor.TYPE_GYROSCOPE ->
                send(MotionSample(FloatArray(3) { Math.toDegrees(axes[it].toDouble()).toFloat() }, accel, event.timestamp))
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val INTERVAL_US = 1_000_000 / 120

        /**
         * A sensor's reading in the phone's own axes (x right and y up with
         * the phone upright, z out of the screen) as a controller's, for the
         * way the screen is turned: x the screen's right, y out of the
         * screen, z the screen's bottom.
         */
        fun toController(rotation: Int, x: Float, y: Float, z: Float): FloatArray {
            val (right, top) = when (rotation) {
                Surface.ROTATION_90 -> -y to x
                Surface.ROTATION_180 -> -x to -y
                Surface.ROTATION_270 -> y to -x
                else -> x to y
            }
            return floatArrayOf(right, z, -top)
        }
    }
}
