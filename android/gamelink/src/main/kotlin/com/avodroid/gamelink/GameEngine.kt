package com.avodroid.gamelink

import com.avodroid.gamelink.GameControl.Type
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Turns fingers on a layout's controls, and the phone's motion, into what
 * [sink] sends the Mac. No Android in it; one thread.
 *
 * - A finger belongs to the control it came down on until it lifts, wherever
 *   it goes. The topmost control wins; the areas lie under all others.
 * - A button over a mouse area aims too: swiping from it moves the mouse while
 *   it stays pressed.
 * - Two controls pressing the same key count: it goes up with the last one.
 * - [cancel] lets go of everything, and every way out of playing calls it.
 *
 * With [eyesFree] the phone is only the controller and the player looks at
 * the computer's screen: a stick's middle is where the thumb lands, a touch
 * beside a control still counts for the nearest one, and [onEdge] says that a
 * stick is all the way out.
 */
class GameEngine(
    val layout: GameLayout,
    private val sink: GameLinkSink,
    private val density: Float = 1f,
    private val eyesFree: Boolean = false,
) {
    /** The play area on the screen, in pixels. */
    data class Area(val left: Float, val top: Float, val width: Float, val height: Float)

    var area = Area(0f, 0f, 0f, 0f)

    /** A control was tapped: time for a short vibration. */
    var onPress: () -> Unit = {}

    /** A stick reached its edge ([eyesFree]): a vibration of its own. */
    var onEdge: () -> Unit = {}

    private class Finger(
        val control: GameControl,
        val startX: Float,
        val startY: Float,
        val downAt: Long,
        val slot: Int,
        /** The mouse area this finger moves the mouse with: its control, or the one under the button it is on. */
        val aim: GameControl?,
    ) {
        var x = startX
        var y = startY

        /** Moved further than a tap does. */
        var moved = false

        /** Swiping from a button: far enough that it isn't the press itself. */
        var swiping = false
    }

    private class Pulse(val action: GameAction, val until: Long)

    private val fingers = LinkedHashMap<Long, Finger>()
    private val latched = HashSet<String>()
    private val pulses = ArrayList<Pulse>()

    /** How many controls press each action now. */
    private val held = HashMap<GameAction, Int>()

    /** Directions held as keys, by the control (or the sensors) holding them. */
    private val directionKeys = HashMap<String, Set<GameKey>>()

    /** Each stick's or D-pad's push, −1…1 with up positive. */
    private val pushes = HashMap<String, Pair<Float, Float>>()

    /** How far each stick's middle moved to where the thumb landed ([eyesFree]), and the sticks that are all the way out. */
    private val drifts = HashMap<String, Pair<Float, Float>>()
    private val atEdge = HashSet<String>()
    private var mouseButtons = 0
    private var padButtons = 0
    private var motionStick = 0f to 0f
    private var steer = 0f
    private var up: FloatArray? = null
    private var motionAt = 0L
    private var lastPad: PadState? = null
    private var touches = PadTouch.NONE to PadTouch.NONE
    private var tickAt = 0L
    private var playing = false

    /** Plugs the layout's controller in; nothing goes out before. */
    fun start() {
        if (playing) return
        playing = true
        lastPad = null
        sendPad()
    }

    /** Lets go of everything and takes the controller away; [unplug] false: the next layout plays the same one. */
    fun stop(unplug: Boolean = true) {
        if (!playing) return
        cancel()
        playing = false
        if (unplug && layout.pad != null) sink.padRemoved()
    }

    /** The host has a new connection that knows no controller yet: everything let go, and plugged in again. */
    fun reconnected() {
        if (!playing) return
        cancel()
        lastPad = null
        sendPad()
    }

    // MARK: Fingers

    /** A finger came down at ([x], [y]) pixels; true when it is on a control. */
    fun down(id: Long, x: Float, y: Float, now: Long): Boolean {
        if (!playing) return false
        val control = hit(x, y) ?: return false
        val slot = if (control.type == Type.TOUCHPAD) {
            val taken = fingers.values.filter { it.control.type == Type.TOUCHPAD }.map { it.slot }
            (0..1).firstOrNull { it !in taken } ?: return false
        } else {
            0
        }
        val aim = when (control.type) {
            Type.MOUSE_AREA -> control

            Type.BUTTON -> areaAt(x, y, Type.MOUSE_AREA) ?: rect(control).let {
                areaAt(it.left + it.width / 2, it.top + it.height / 2, Type.MOUSE_AREA)
            }

            else -> null
        }
        val finger = Finger(control, x, y, now, slot, aim)
        fingers[id] = finger
        when (control.type) {
            Type.BUTTON -> when {
                !control.hold -> press(control)
                latched.remove(control.id) -> release(control)
                else -> latched.add(control.id).also { press(control) }
            }

            Type.STICK, Type.DPAD -> {
                if (eyesFree && control.type == Type.STICK && control.id !in drifts) {
                    val rect = rect(control)
                    drifts[control.id] = x - rect.left - rect.width / 2 to y - rect.top - rect.height / 2
                }
                steerBy(finger)
            }

            Type.TOUCHPAD -> touch(finger, true)

            Type.MOUSE_AREA -> Unit
        }
        if (!control.type.isArea) onPress()
        return true
    }

    fun move(id: Long, x: Float, y: Float) {
        val finger = fingers[id] ?: return
        val dx = x - finger.x
        val dy = y - finger.y
        if (dx == 0f && dy == 0f) return
        finger.x = x
        finger.y = y
        if (hypot(x - finger.startX, y - finger.startY) > TAP_SLOP_DP * density) finger.moved = true
        when (finger.control.type) {
            Type.STICK, Type.DPAD -> steerBy(finger)
            Type.MOUSE_AREA -> aim(finger, dx, dy)
            Type.TOUCHPAD -> touch(finger, true)
            Type.BUTTON -> swipe(finger, dx, dy)
        }
    }

    /** From a button over a mouse area: a thumb that only presses rolls a little, and that must not move the aim. */
    private fun swipe(finger: Finger, dx: Float, dy: Float) {
        if (finger.aim == null) return
        if (finger.swiping) return aim(finger, dx, dy)
        val wayX = finger.x - finger.startX
        val wayY = finger.y - finger.startY
        val way = hypot(wayX, wayY)
        val slop = SWIPE_SLOP_DP * density
        if (way <= slop) return
        finger.swiping = true
        // What is beyond the slop counts: a quick flick loses nothing, a slow one doesn't jump.
        aim(finger, wayX * (1 - slop / way), wayY * (1 - slop / way))
    }

    private fun aim(finger: Finger, dx: Float, dy: Float) {
        val points = POINTS_PER_DP * (finger.aim ?: return).speed / density
        moveMouse(dx * points, dy * points)
    }

    fun up(id: Long, now: Long) {
        val finger = fingers.remove(id) ?: return
        val control = finger.control
        val tapped = !finger.moved && now - finger.downAt <= TAP_MS
        when (control.type) {
            Type.BUTTON -> if (!control.hold) release(control)

            // Another finger may still be on the same stick.
            Type.STICK, Type.DPAD -> fingers.values.lastOrNull { it.control.id == control.id }?.let(::steerBy) ?: run {
                drifts.remove(control.id)
                atEdge.remove(control.id)
                push(control, 0f, 0f)
            }

            Type.MOUSE_AREA -> if (tapped && control.tapClicks) click(GameAction.Mouse(MouseButton.LEFT), now)

            Type.TOUCHPAD -> {
                touch(finger, false)
                if (tapped) click(GameAction.Pad(PadButton.TOUCHPAD), now)
            }
        }
    }

    /** Lets go of everything: leaving, a menu, another layout, the link gone. */
    fun cancel() {
        if (!playing) return
        fingers.clear()
        latched.clear()
        pulses.clear()
        directionKeys.values.flatten().toSet().forEach { sink.key(it, false) }
        held.keys.filterIsInstance<GameAction.Key>().map { it.key }.filter { key -> directionKeys.values.none { key in it } }
            .forEach { sink.key(it, false) }
        directionKeys.clear()
        held.clear()
        pushes.clear()
        drifts.clear()
        atEdge.clear()
        padButtons = 0
        motionStick = 0f to 0f
        steer = 0f
        up = null
        motionAt = 0L
        if (mouseButtons != 0) {
            mouseButtons = 0
            sink.mouse(0f, 0f, 0)
        }
        if (touches != PadTouch.NONE to PadTouch.NONE) {
            touches = PadTouch.NONE to PadTouch.NONE
            sink.touchpad(PadTouch.NONE, PadTouch.NONE)
        }
        sendPad()
        sink.releaseAll()
    }

    // MARK: Time

    /** Whether [tick] has something to do: a tap to let go of, or a stick moving the mouse. */
    val needsTicks: Boolean
        get() = pulses.isNotEmpty() || layout.controls.any { it.directions == Directions.MOUSE && it.type == Type.STICK && it.id in pushes }

    /** Once a frame while [needsTicks]; [now] in ms. */
    fun tick(now: Long) {
        if (!playing) return
        val due = pulses.filter { now >= it.until }
        pulses.removeAll(due)
        due.forEach { release(it.action) }
        val seconds = if (tickAt == 0L) 0f else ((now - tickAt).coerceIn(0, MAX_TICK_MS)) / 1000f
        var dx = 0f
        var dy = 0f
        for (control in layout.controls) {
            if (control.type != Type.STICK || control.directions != Directions.MOUSE) continue
            val (x, y) = pushes[control.id] ?: continue
            // Slow near the middle for aiming, fast at the edge.
            val reach = hypot(x, y)
            dx += x * reach * STICK_POINTS_PER_S * control.speed * seconds
            dy -= y * reach * STICK_POINTS_PER_S * control.speed * seconds
        }
        moveMouse(dx, dy)
        tickAt = if (needsTicks) now else 0L
    }

    // MARK: The phone's motion

    fun motion(sample: MotionSample) {
        if (!playing) return
        val before = motionAt
        motionAt = sample.nanos
        val length = sqrt(sample.accel[0] * sample.accel[0] + sample.accel[1] * sample.accel[1] + sample.accel[2] * sample.accel[2])
        if (length > 0.2f) {
            val now = FloatArray(3) { sample.accel[it] / length }
            up = up?.let { last -> FloatArray(3) { last[it] + (now[it] - last[it]) * GRAVITY_FOLLOW } } ?: now
        }
        when (layout.motion.use) {
            GameMotion.Use.OFF -> Unit
            GameMotion.Use.CONTROLLER -> if (layout.pad?.isPlayStation == true) sink.motion(sample)
            GameMotion.Use.LOOK -> look(sample, if (before == 0L) 0f else ((sample.nanos - before) / 1e9f).coerceIn(0f, 0.05f))
            GameMotion.Use.STEER -> tilt()
        }
    }

    private fun look(sample: MotionSample, seconds: Float) {
        val aiming = held.containsKey(GameAction.Mouse(MouseButton.RIGHT)) || held.containsKey(GameAction.Pad(PadButton.LEFT_TRIGGER))
        val gravity = up
        val live = gravity != null && (!layout.motion.aimOnly || aiming)
        // Turning about the way up, however the phone is held, and tipping about its long side.
        val yaw = if (live) still(-(0..2).sumOf { (sample.gyro[it] * gravity!![it]).toDouble() }.toFloat()) else 0f
        val pitch = if (live) still(sample.gyro[0]) else 0f
        if (layout.pad == null) {
            val points = LOOK_POINTS_PER_DEGREE * layout.motion.speed * seconds
            moveMouse(yaw * points, -pitch * points)
        } else {
            val full = LOOK_FULL_STICK_DPS / layout.motion.speed
            motionStick = (yaw / full).coerceIn(-1f, 1f) to (pitch / full).coerceIn(-1f, 1f)
            sendPad()
        }
    }

    private fun still(degrees: Float) = if (abs(degrees) < LOOK_STILL_DPS) 0f else degrees

    private fun tilt() {
        val gravity = up ?: return
        val degrees = Math.toDegrees(-asin(gravity[0].coerceIn(-1f, 1f)).toDouble()).toFloat() * layout.motion.speed
        val reach = ((abs(degrees) - STEER_DEAD) / (STEER_FULL - STEER_DEAD)).coerceIn(0f, 1f)
        val next = if (degrees < 0) -reach else reach
        if (next == steer) return
        steer = next
        if (layout.pad != null) sendPad() else keys(MOTION, layout.motion.steerKeys, steer, 0f)
    }

    // MARK: Pressing

    private fun press(control: GameControl) = control.actions.forEach(::press)

    private fun release(control: GameControl) = control.actions.forEach(::release)

    private fun press(action: GameAction) {
        val count = (held[action] ?: 0) + 1
        held[action] = count
        when (action) {
            is GameAction.Wheel -> sink.wheel(action.up)

            is GameAction.Key -> if (count == 1 && directionKeys.values.none { action.key in it }) sink.key(action.key, true)

            is GameAction.Mouse -> if (count == 1) {
                mouseButtons = mouseButtons or action.button.bit
                sink.mouse(0f, 0f, mouseButtons)
            }

            is GameAction.Pad -> if (count == 1) {
                padButtons = padButtons or action.button.bit
                sendPad()
            }
        }
    }

    private fun release(action: GameAction) {
        val count = held[action] ?: return
        if (count > 1) {
            held[action] = count - 1
            return
        }
        held.remove(action)
        when (action) {
            is GameAction.Wheel -> Unit

            is GameAction.Key -> if (directionKeys.values.none { action.key in it }) sink.key(action.key, false)

            is GameAction.Mouse -> {
                mouseButtons = mouseButtons and action.button.bit.inv()
                sink.mouse(0f, 0f, mouseButtons)
            }

            is GameAction.Pad -> {
                padButtons = padButtons and action.button.bit.inv()
                sendPad()
            }
        }
    }

    /** A tap on an area: a press long enough that a game reading its input once a frame sees it. */
    private fun click(action: GameAction, now: Long) {
        press(action)
        pulses.add(Pulse(action, now + PULSE_MS))
        onPress()
    }

    private fun moveMouse(dx: Float, dy: Float) {
        if (dx != 0f || dy != 0f) sink.mouse(dx, dy, mouseButtons)
    }

    // MARK: Sticks and D-pads

    private fun steerBy(finger: Finger) {
        val control = finger.control
        val rect = rect(control)
        val radius = rect.width / 2
        if (radius <= 0f) return
        val (driftX, driftY) = drifts[control.id] ?: (0f to 0f)
        // As the control sees it: a turned D-pad's up is where its upper arrow points.
        val (acrossX, downY) = turned(finger.x - rect.left - radius - driftX, finger.y - rect.top - radius - driftY, -control.rotation)
        val x = acrossX / radius
        val y = -downY / radius
        if (control.type == Type.DPAD) {
            // Eight ways; the middle is none.
            fun way(value: Float) = if (value > DPAD_PRESS) {
                1f
            } else if (value < -DPAD_PRESS) {
                -1f
            } else {
                0f
            }
            val reach = hypot(x, y)
            if (reach < DPAD_DEAD) push(control, 0f, 0f) else push(control, way(x / reach), way(y / reach))
            return
        }
        // The knob reaches the edge before the finger leaves the ring.
        val reach = hypot(x, y) / STICK_TRAVEL
        if (eyesFree && reach >= 1f && atEdge.add(control.id)) onEdge()
        if (reach < EDGE_LEFT) atEdge.remove(control.id)
        if (reach <= STICK_DEAD) return push(control, 0f, 0f)
        val strength = ((min(reach, 1f) - STICK_DEAD) / (1f - STICK_DEAD))
        push(control, x / hypot(x, y) * strength, y / hypot(x, y) * strength)
    }

    private fun push(control: GameControl, x: Float, y: Float) {
        if (x == 0f && y == 0f) pushes.remove(control.id) else pushes[control.id] = x to y
        if (control.directions.needsPad) sendPad() else keys(control.id, control.directions, x, y)
    }

    /** The keys [directions] stand for, as [owner] pushes them now; the ones it no longer pushes go up. */
    private fun keys(owner: String, directions: Directions, x: Float, y: Float) {
        val names = directions.keys ?: return
        val now = buildSet {
            if (y > KEY_PRESS) add(names[0])
            if (y < -KEY_PRESS) add(names[1])
            if (x < -KEY_PRESS) add(names[2])
            if (x > KEY_PRESS) add(names[3])
        }
        val before = directionKeys[owner].orEmpty()
        if (now == before) return
        val others = directionKeys.filterKeys { it != owner }.values.flatten().toSet() +
            held.keys.filterIsInstance<GameAction.Key>().map { it.key }
        if (now.isEmpty()) directionKeys.remove(owner) else directionKeys[owner] = now
        (before - now - others).forEach { sink.key(it, false) }
        (now - before - others).forEach { sink.key(it, true) }
    }

    private fun sendPad() {
        val kind = layout.pad ?: return
        if (!playing) return
        fun sum(directions: Directions) =
            layout.controls.filter { it.directions == directions && !it.type.isArea && it.type != Type.BUTTON }
                .mapNotNull { pushes[it.id] }.fold(0f to 0f) { sum, push -> sum.first + push.first to sum.second + push.second }
        val left = sum(Directions.LEFT_STICK)
        val right = sum(Directions.RIGHT_STICK)
        val dpad = sum(Directions.DPAD)
        var buttons = padButtons
        if (dpad.second > 0) buttons = buttons or PadButton.UP.bit
        if (dpad.second < 0) buttons = buttons or PadButton.DOWN.bit
        if (dpad.first < 0) buttons = buttons or PadButton.LEFT.bit
        if (dpad.first > 0) buttons = buttons or PadButton.RIGHT.bit
        val state = PadState(
            kind,
            buttons,
            leftX = (left.first + steer).coerceIn(-1f, 1f),
            leftY = left.second.coerceIn(-1f, 1f),
            rightX = (right.first + motionStick.first).coerceIn(-1f, 1f),
            rightY = (right.second + motionStick.second).coerceIn(-1f, 1f),
            leftTrigger = if (buttons and PadButton.LEFT_TRIGGER.bit != 0) 1f else 0f,
            rightTrigger = if (buttons and PadButton.RIGHT_TRIGGER.bit != 0) 1f else 0f,
        )
        if (state == lastPad) return
        lastPad = state
        sink.pad(state)
    }

    private fun touch(finger: Finger, down: Boolean) {
        val rect = rect(finger.control)
        val touch = PadTouch(
            down,
            ((finger.x - rect.left) / rect.width).finiteOr(0f).coerceIn(0f, 1f),
            ((finger.y - rect.top) / rect.height).finiteOr(0f).coerceIn(0f, 1f),
        )
        touches = if (finger.slot == 0) touch to touches.second else touches.first to touch
        sink.touchpad(touches.first, touches.second)
    }

    // MARK: Where things are

    /** Where [control] is on the screen, whole inside the play area. */
    fun rect(control: GameControl): Area = rect(control, area, density)

    /** What a finger at ([x], [y]) takes; [eyesFree], beside every control and off the areas, the nearest one still. */
    private fun hit(x: Float, y: Float): GameControl? =
        control(x, y, HIT_SLOP_DP) ?: areaAt(x, y) ?: if (eyesFree) NEAR_SLOPS_DP.firstNotNullOfOrNull { control(x, y, it) } else null

    private fun control(x: Float, y: Float, slopDp: Float): GameControl? {
        val slop = slopDp * density
        val near = layout.controls.withIndex().filter { (_, control) -> !control.type.isArea }.mapNotNull { (index, control) ->
            val rect = rect(control)
            val (fromX, fromY) = turned(x - rect.left - rect.width / 2, y - rect.top - rect.height / 2, -control.rotation)
            if (control.shape.contains(fromX, fromY, rect.width, rect.height, slop)) {
                Triple(control, hypot(fromX / rect.width, fromY / rect.height), index)
            } else {
                null
            }
        }
        // Between two that overlap, the one the finger is closer to the middle of.
        return near.minWithOrNull(compareBy({ it.second }, { -it.third }))?.first
    }

    /** The topmost area there, of [type] when given. */
    private fun areaAt(x: Float, y: Float, type: Type? = null): GameControl? = layout.controls.lastOrNull { control ->
        val rect = rect(control)
        control.type.isArea && (type == null || control.type == type) &&
            x >= rect.left && x <= rect.left + rect.width && y >= rect.top && y <= rect.top + rect.height
    }

    // MARK: What the screen shows

    fun isPressed(control: GameControl): Boolean = control.id in latched || fingers.values.any { it.control.id == control.id }

    /** Where a stick's knob or a D-pad's push is, −1…1 with up positive. */
    fun push(control: GameControl): Pair<Float, Float> = pushes[control.id] ?: (0f to 0f)

    /** How far a held stick stands from its place, in pixels: where the thumb landed ([eyesFree]). */
    fun drift(control: GameControl): Pair<Float, Float> = drifts[control.id] ?: (0f to 0f)

    companion object {
        private const val MOTION = "motion"

        /** Points the mouse moves for each dp of finger, at speed 1. */
        const val POINTS_PER_DP = 1.6f
        const val STICK_POINTS_PER_S = 1400f
        const val STICK_TRAVEL = 0.62f
        const val STICK_DEAD = 0.12f
        const val KEY_PRESS = 0.38f
        const val DPAD_DEAD = 0.18f
        const val DPAD_PRESS = 0.38f
        const val TAP_MS = 220L
        const val TAP_SLOP_DP = 8f

        /** How far a finger goes on a button before it aims as well. */
        const val SWIPE_SLOP_DP = 4f
        const val HIT_SLOP_DP = 6f

        /** How far beside a control a touch still counts when nobody looks at the phone, the nearest control first. */
        val NEAR_SLOPS_DP = listOf(12f, 18f, 25f, 32f)

        /** A stick back inside this far may say again that it reached its edge. */
        const val EDGE_LEFT = 0.9f
        const val PULSE_MS = 50L
        const val MAX_TICK_MS = 50L
        const val LOOK_POINTS_PER_DEGREE = 12f
        const val LOOK_STILL_DPS = 1.5f
        const val LOOK_FULL_STICK_DPS = 120f
        const val STEER_DEAD = 4f
        const val STEER_FULL = 35f
        const val GRAVITY_FOLLOW = 0.2f

        /** [control]'s box before it is turned about its middle. */
        fun rect(control: GameControl, area: Area, density: Float): Area {
            val width = if (control.type.isArea) control.width * area.width else control.width * density
            val height = when {
                control.type.isArea -> control.height * area.height
                control.type == Type.BUTTON -> control.height * density
                else -> width
            }
            // Whole on the screen as it is turned, whatever screen the layout was made on.
            val (across, down) = turnedSize(width, height, if (control.type == Type.BUTTON) control.rotation else 0f)
            fun middle(share: Float, length: Float, whole: Float) =
                (share * whole - length / 2).coerceIn(0f, maxOf(0f, whole - length)) + length / 2
            return Area(
                area.left + middle(control.x, across, area.width) - width / 2,
                area.top + middle(control.y, down, area.height) - height / 2,
                width,
                height,
            )
        }
    }
}
