package com.avodroid.gamelink

import android.content.Context

/** A template in the phone's language: its name and what its controls say. An own layout stays as it was written. */
internal fun GameLayout.localized(context: Context): GameLayout {
    val name = when (id) {
        GameTemplates.SHOOTER -> R.string.gamelink_template_shooter
        GameTemplates.ADVENTURE -> R.string.gamelink_template_adventure
        GameTemplates.ARROWS -> R.string.gamelink_template_arrows
        GameTemplates.DRIVING -> R.string.gamelink_template_driving
        GameTemplates.MOUSE -> R.string.gamelink_template_mouse
        GameTemplates.TWO_STICKS -> R.string.gamelink_template_two_sticks
        GameTemplates.ONE_STICK -> R.string.gamelink_template_one_stick
        GameTemplates.RETRO -> R.string.gamelink_template_retro
        GameTemplates.ARCADE -> R.string.gamelink_template_arcade
        GameTemplates.TILT -> R.string.gamelink_template_tilt
        GameTemplates.GAMEPAD -> R.string.gamelink_pad_generic
        else -> null
    }
    return copy(
        name = name?.let(context::getString) ?: this.name,
        controls = controls.map { control ->
            val label = LABELS[control.label] ?: return@map control
            control.copy(label = context.getString(label).take(GameControl.MAX_LABEL))
        },
    )
}

/** What the templates' controls say, by the English written in [GameTemplates]. */
internal val LABELS = mapOf(
    "Fire" to R.string.gamelink_label_fire,
    "Aim" to R.string.gamelink_label_aim,
    "Jump" to R.string.gamelink_label_jump,
    "Run" to R.string.gamelink_label_run,
    "Attack" to R.string.gamelink_label_attack,
    "Block" to R.string.gamelink_label_block,
    "Gas" to R.string.gamelink_label_gas,
    "Brake" to R.string.gamelink_label_brake,
    "Drift" to R.string.gamelink_label_drift,
    "Left" to R.string.gamelink_label_left,
    "Right" to R.string.gamelink_label_right,
)

/** What is written on a control for [action]. */
internal fun GameAction.cap(pad: PadKind?): String = when (this) {
    is GameAction.Key -> key.label

    is GameAction.Mouse -> when (button) {
        MouseButton.LEFT -> "LMB"
        MouseButton.RIGHT -> "RMB"
        MouseButton.MIDDLE -> "MMB"
        MouseButton.BACK -> "MB4"
        MouseButton.FORWARD -> "MB5"
    }

    is GameAction.Wheel -> if (up) "▲" else "▼"

    is GameAction.Pad -> button.label(pad)
}

/** What a button shows: its label, or everything it presses. */
internal fun GameControl.cap(pad: PadKind?): String = label.ifEmpty { actions.joinToString("+") { it.cap(pad) } }

/** [action] in words, for the editor and TalkBack. */
internal fun GameAction.name(context: Context, pad: PadKind?): String = when (this) {
    is GameAction.Key -> when (key.token) {
        "Shift", "Control", "Option", "Command", "Delete", "ForwardDelete", "Up", "Down", "Left", "Right" ->
            context.getString(KEY_NAMES.getValue(key.token))

        else -> key.label
    }

    is GameAction.Mouse -> context.getString(
        when (button) {
            MouseButton.LEFT -> R.string.gamelink_mouse_left
            MouseButton.RIGHT -> R.string.gamelink_mouse_right
            MouseButton.MIDDLE -> R.string.gamelink_mouse_middle
            MouseButton.BACK -> R.string.gamelink_mouse_back
            MouseButton.FORWARD -> R.string.gamelink_mouse_forward
        },
    )

    is GameAction.Wheel -> context.getString(if (up) R.string.gamelink_wheel_up else R.string.gamelink_wheel_down)

    is GameAction.Pad -> context.getString(R.string.gamelink_pad_button, button.label(pad))
}

private val KEY_NAMES = mapOf(
    "Shift" to R.string.gamelink_key_shift,
    "Control" to R.string.gamelink_key_control,
    "Option" to R.string.gamelink_key_option,
    "Command" to R.string.gamelink_key_command,
    "Delete" to R.string.gamelink_key_delete,
    "ForwardDelete" to R.string.gamelink_key_forward_delete,
    "Up" to R.string.gamelink_key_up,
    "Down" to R.string.gamelink_key_down,
    "Left" to R.string.gamelink_key_left,
    "Right" to R.string.gamelink_key_right,
)

/** A control in words: what it says or presses, or what kind it is. */
internal fun GameControl.name(context: Context, pad: PadKind?): String = when (type) {
    GameControl.Type.BUTTON -> label.ifEmpty { actions.joinToString { it.name(context, pad) } }
        .ifEmpty { context.getString(R.string.gamelink_type_button) }

    else -> context.getString(type.title)
}

internal val GameControl.Type.title: Int
    get() = when (this) {
        GameControl.Type.BUTTON -> R.string.gamelink_type_button
        GameControl.Type.STICK -> R.string.gamelink_type_stick
        GameControl.Type.DPAD -> R.string.gamelink_type_dpad
        GameControl.Type.MOUSE_AREA -> R.string.gamelink_type_mouse_area
        GameControl.Type.TOUCHPAD -> R.string.gamelink_type_touchpad
    }

internal val ControlShape.title: Int
    get() = when (this) {
        ControlShape.CIRCLE -> R.string.gamelink_shape_circle
        ControlShape.RECTANGLE -> R.string.gamelink_shape_rectangle
        ControlShape.PILL -> R.string.gamelink_shape_pill
        ControlShape.DIAMOND -> R.string.gamelink_shape_diamond
        ControlShape.TRIANGLE -> R.string.gamelink_shape_triangle
        ControlShape.HEXAGON -> R.string.gamelink_shape_hexagon
    }

internal val Directions.title: Int
    get() = when (this) {
        Directions.WASD -> R.string.gamelink_directions_wasd
        Directions.ARROWS -> R.string.gamelink_directions_arrows
        Directions.LEFT_STICK -> R.string.gamelink_directions_left_stick
        Directions.RIGHT_STICK -> R.string.gamelink_directions_right_stick
        Directions.DPAD -> R.string.gamelink_type_dpad
        Directions.MOUSE -> R.string.gamelink_directions_mouse
    }

internal val GameMotion.Use.title: Int
    get() = when (this) {
        GameMotion.Use.OFF -> R.string.gamelink_motion_off
        GameMotion.Use.LOOK -> R.string.gamelink_motion_look
        GameMotion.Use.STEER -> R.string.gamelink_motion_steer
        GameMotion.Use.CONTROLLER -> R.string.gamelink_motion_controller
    }

/** The controller's name; null: keyboard and mouse. */
internal val PadKind?.title: Int
    get() = when (this) {
        null -> R.string.gamelink_pad_none
        PadKind.XBOX -> R.string.gamelink_pad_xbox
        PadKind.DUALSHOCK_4 -> R.string.gamelink_pad_playstation4
        PadKind.DUALSENSE -> R.string.gamelink_pad_playstation5
        PadKind.GENERIC -> R.string.gamelink_pad_generic
    }
