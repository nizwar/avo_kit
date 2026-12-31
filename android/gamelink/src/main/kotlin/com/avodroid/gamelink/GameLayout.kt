package com.avodroid.gamelink

import java.util.UUID

/** Where a stick's or D-pad's directions go. */
enum class Directions(val token: String) {
    WASD("wasd"),
    ARROWS("arrows"),
    LEFT_STICK("leftStick"),
    RIGHT_STICK("rightStick"),
    DPAD("dpad"),

    /** The mouse, moving as long as the stick is pushed. */
    MOUSE("mouse"),
    ;

    val needsPad: Boolean get() = this == LEFT_STICK || this == RIGHT_STICK || this == DPAD

    /** Up, down, left, right as keys; null where directions aren't keys. */
    internal val keys: List<GameKey>?
        get() = when (this) {
            WASD -> listOf("W", "S", "A", "D").map(GameKey::of)
            ARROWS -> listOf("Up", "Down", "Left", "Right").map(GameKey::of)
            else -> null
        }

    companion object {
        /** What a control of [type] in a layout with this [pad] can drive. */
        fun choices(type: GameControl.Type, pad: PadKind?): List<Directions> = when (type) {
            GameControl.Type.STICK -> listOf(LEFT_STICK, RIGHT_STICK, WASD, ARROWS, MOUSE)
            GameControl.Type.DPAD -> listOf(DPAD, ARROWS, WASD)
            else -> emptyList()
        }.filter { pad != null || !it.needsPad }
    }
}

/**
 * One control on the screen. ([x], [y]) is its centre as a share of the play
 * area, so a layout fits every screen; [width] and [height] are dp for
 * buttons, sticks and D-pads (these two are as high as wide) and shares of
 * the play area for the two areas, both before [rotation].
 */
data class GameControl(
    val id: String,
    val type: Type,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float = width,
    /** What it says; empty: its first action's name. */
    val label: String = "",
    val opacity: Float = DEFAULT_OPACITY,
    /** BUTTON. */
    val shape: ControlShape = ControlShape.CIRCLE,
    /** BUTTON, DPAD: degrees it is turned clockwise; a D-pad's directions turn with it. */
    val rotation: Float = 0f,
    /** BUTTON: everything it presses at once. */
    val actions: List<GameAction> = emptyList(),
    /** BUTTON: a tap holds it down until the next tap. */
    val hold: Boolean = false,
    /** STICK, DPAD. */
    val directions: Directions = Directions.WASD,
    /** MOUSE_AREA, and a STICK that moves the mouse. */
    val speed: Float = defaultSpeed(type),
    /** MOUSE_AREA: a tap clicks. */
    val tapClicks: Boolean = true,
) {
    enum class Type(val token: String) {
        BUTTON("button"),
        STICK("stick"),
        DPAD("dpad"),
        MOUSE_AREA("mouseArea"),

        /** A PlayStation controller's touchpad. */
        TOUCHPAD("touchpad"),
        ;

        /** Its size is a share of the play area, and it lies under the other controls. */
        val isArea: Boolean get() = this == MOUSE_AREA || this == TOUCHPAD

        /** Turning it changes something; a stick is the same all round. */
        val turns: Boolean get() = this == BUTTON || this == DPAD
    }

    /** Within what the editor allows, whatever a file said. */
    fun clamped(): GameControl {
        val sizes = sizes(type)
        val wide = width.finiteOr(sizes.start).coerceIn(sizes)
        return copy(
            x = x.finiteOr(0.5f).coerceIn(0f, 1f),
            y = y.finiteOr(0.5f).coerceIn(0f, 1f),
            width = wide,
            height = if (type == Type.STICK || type == Type.DPAD) wide else height.finiteOr(sizes.start).coerceIn(sizes),
            shape = if (type == Type.BUTTON) shape else ControlShape.CIRCLE,
            rotation = if (type.turns) turn(rotation.finiteOr(0f)) else 0f,
            label = label.take(MAX_LABEL),
            opacity = opacity.finiteOr(DEFAULT_OPACITY).coerceIn(MIN_OPACITY, 1f),
            actions = actions.distinct().take(MAX_ACTIONS),
            speed = speed.finiteOr(defaultSpeed(type)).coerceIn(speeds(type)),
        )
    }

    /** As big as [size] (its longer side) with the same proportions, neither side beyond what a control may have. */
    fun scaledTo(size: Float): GameControl {
        val longer = maxOf(width, height)
        if (longer <= 0f) return this
        return copy(width = width * size / longer, height = height * size / longer).clamped()
    }

    companion object {
        const val DEFAULT_OPACITY = 0.6f
        const val MIN_OPACITY = 0.15f
        const val MAX_LABEL = 10
        const val MAX_ACTIONS = 3

        /** A mouse area's until the player sets another. */
        const val MOUSE_SPEED = 4f

        fun defaultSpeed(type: Type): Float = if (type == Type.MOUSE_AREA) MOUSE_SPEED else 1f

        fun speeds(type: Type): ClosedFloatingPointRange<Float> = if (type == Type.MOUSE_AREA) 0.2f..10f else 0.2f..4f

        fun sizes(type: Type): ClosedFloatingPointRange<Float> = when (type) {
            Type.BUTTON -> 40f..240f
            Type.STICK, Type.DPAD -> 96f..260f
            Type.MOUSE_AREA, Type.TOUCHPAD -> 0.15f..1f
        }

        /** [degrees] as −180…180, straight up as 0. */
        fun turn(degrees: Float): Float {
            val turned = degrees % 360f
            return when {
                turned > 180f -> turned - 360f
                turned < -180f -> turned + 360f
                else -> turned
            }
        }

        fun newId(): String = UUID.randomUUID().toString().take(8)
    }
}

/** What the phone's motion sensors do while a layout is played. */
data class GameMotion(
    val use: Use = Use.OFF,
    val speed: Float = 1f,
    /** LOOK: only while the right mouse button or the left trigger is held. */
    val aimOnly: Boolean = false,
    /** STEER without a controller: the keys for left and right (WASD: A and D; ARROWS). */
    val steerKeys: Directions = Directions.WASD,
) {
    enum class Use(val token: String) {
        OFF("off"),

        /** Turning the phone moves the mouse, or the right stick of a layout with a controller. */
        LOOK("look"),

        /** Tilting the phone sideways is the left stick, or two keys. */
        STEER("steer"),

        /** The sensors as they are, for a PlayStation controller's own. */
        CONTROLLER("controller"),
        ;

        val needsGyro: Boolean get() = this == LOOK || this == CONTROLLER
    }

    companion object {
        val SPEEDS = 0.2f..4f
    }
}

/** Controls, what the sensors do, and the controller they play, if any. */
data class GameLayout(
    val id: String,
    val name: String,
    /** The controller the Mac shows its games; null: keyboard and mouse only. */
    val pad: PadKind? = null,
    val controls: List<GameControl> = emptyList(),
    val motion: GameMotion = GameMotion(),
) {
    /** A built-in one, which never changes: editing it makes a copy. */
    val isTemplate: Boolean get() = id.startsWith(TEMPLATE_PREFIX)

    /** An own copy to edit and keep, called [name]. */
    fun copyAs(name: String): GameLayout = copy(id = GameControl.newId(), name = name)

    /** Only what this layout can do: no controller parts without a controller, within the limits. */
    fun sanitized(): GameLayout {
        fun allowed(action: GameAction) = action !is GameAction.Pad || (pad != null && action.button.isOn(pad))
        val kept = controls
            .filter { it.type != GameControl.Type.TOUCHPAD || pad?.isPlayStation == true }
            .map { control ->
                val choices = Directions.choices(control.type, pad)
                control.copy(
                    actions = control.actions.filter(::allowed),
                    directions = control.directions.takeIf { choices.isEmpty() || it in choices } ?: choices.first(),
                ).clamped()
            }
            .distinctBy { it.id }
            .take(MAX_CONTROLS)
        val use = motion.use.takeIf { it != GameMotion.Use.CONTROLLER || pad?.isPlayStation == true } ?: GameMotion.Use.OFF
        return copy(
            name = name.trim().take(MAX_NAME),
            controls = kept,
            motion = motion.copy(
                use = use,
                speed = motion.speed.finiteOr(1f).coerceIn(GameMotion.SPEEDS),
                steerKeys = motion.steerKeys.takeIf { it.keys != null } ?: Directions.WASD,
            ),
        )
    }

    companion object {
        const val TEMPLATE_PREFIX = "template."
        const val MAX_CONTROLS = 40
        const val MAX_LAYOUTS = 50
        const val MAX_NAME = 40
    }
}

internal fun Float.finiteOr(other: Float): Float = if (isFinite()) this else other
