package com.avodroid.gamelink

/** A controller at one moment: [PadButton] bits, sticks −1…1 with up positive, triggers 0…1. */
data class PadState(
    val kind: PadKind,
    val buttons: Int = 0,
    val leftX: Float = 0f,
    val leftY: Float = 0f,
    val rightX: Float = 0f,
    val rightY: Float = 0f,
    val leftTrigger: Float = 0f,
    val rightTrigger: Float = 0f,
)

/**
 * The motion sensors at one moment, in a controller's axes: x right, y out
 * of its face, z toward the player. [gyro] in degrees a second, [accel] in g
 * (lying face up: 0, 1, 0), [nanos] on the sensor's clock.
 */
class MotionSample(val gyro: FloatArray, val accel: FloatArray, val nanos: Long)

/** A finger on a PlayStation touchpad, [x] and [y] 0…1 across it. */
data class PadTouch(val down: Boolean, val x: Float, val y: Float) {
    companion object {
        val NONE = PadTouch(false, 0f, 0f)
    }
}

/** Where what the controls press goes: the host sends it to the Mac, in order. */
interface GameLinkSink {
    fun key(key: GameKey, down: Boolean)

    /** The mouse moved by ([dx], [dy]) points, right and down positive, with [buttons] ([MouseButton] bits) held now. */
    fun mouse(dx: Float, dy: Float, buttons: Int)

    fun wheel(up: Boolean)

    /** The controller's whole state; the first one plugs it in. */
    fun pad(state: PadState)

    fun padRemoved()

    fun motion(sample: MotionSample)

    fun touchpad(first: PadTouch, second: PadTouch)

    /** Let go of everything the Mac still holds. */
    fun releaseAll()
}
