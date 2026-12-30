package com.avodroid.gamelink

import android.view.KeyEvent

/** The controllers a Mac can be shown (GAMEPAD's `kind`). */
enum class PadKind(val wire: Int, val token: String) {
    XBOX(1, "xbox"),
    DUALSHOCK_4(2, "dualshock4"),
    DUALSENSE(3, "dualsense"),
    GENERIC(4, "generic"),
    ;

    /** Has a touchpad and motion sensors. */
    val isPlayStation: Boolean get() = this == DUALSHOCK_4 || this == DUALSENSE
}

/** A controller's buttons by their bit in GAMEPAD's `buttons`, with what the makers write on them. */
enum class PadButton(val token: String, private val xbox: String, private val playStation: String) {
    A("a", "A", "✕"),
    B("b", "B", "○"),
    X("x", "X", "□"),
    Y("y", "Y", "△"),
    LEFT_SHOULDER("leftShoulder", "LB", "L1"),
    RIGHT_SHOULDER("rightShoulder", "RB", "R1"),
    LEFT_TRIGGER("leftTrigger", "LT", "L2"),
    RIGHT_TRIGGER("rightTrigger", "RT", "R2"),
    UP("dpadUp", "↑", "↑"),
    DOWN("dpadDown", "↓", "↓"),
    LEFT("dpadLeft", "←", "←"),
    RIGHT("dpadRight", "→", "→"),
    LEFT_STICK("leftThumbstick", "LS", "L3"),
    RIGHT_STICK("rightThumbstick", "RS", "R3"),
    MENU("menu", "Menu", "Options"),
    OPTIONS("options", "View", "Share"),
    HOME("home", "Home", "PS"),

    /** PlayStation's touchpad pressed in. */
    TOUCHPAD("touchpad", "Pad", "Pad"),
    ;

    val bit: Int get() = 1 shl ordinal

    fun label(kind: PadKind?): String = when {
        kind == PadKind.DUALSENSE && this == OPTIONS -> "Create"
        kind?.isPlayStation == true -> playStation
        else -> xbox
    }

    fun isOn(kind: PadKind): Boolean = this != TOUCHPAD || kind.isPlayStation
}

/** A mouse's buttons, by their bit in MOVE's `buttons`. */
enum class MouseButton(val token: String) {
    LEFT("left"),
    RIGHT("right"),
    MIDDLE("middle"),
    BACK("button4"),
    FORWARD("button5"),
    ;

    val bit: Int get() = 1 shl ordinal
}

/**
 * What a control presses on the Mac. As text it is one of avo_kit's trigger
 * names ("key:W", "mouse:left", "scroll:up", "pad:a"), the ones AvoKeymap's
 * profiles use, so a layout reads the same everywhere.
 */
sealed interface GameAction {
    val token: String

    data class Key(val key: GameKey) : GameAction {
        override val token get() = "key:${key.token}"
    }

    data class Mouse(val button: MouseButton) : GameAction {
        override val token get() = "mouse:${button.token}"
    }

    /** One notch of the wheel per press. */
    data class Wheel(val up: Boolean) : GameAction {
        override val token get() = if (up) "scroll:up" else "scroll:down"
    }

    data class Pad(val button: PadButton) : GameAction {
        override val token get() = "pad:${button.token}"
    }

    companion object {
        /** The action [token] names, or null for one this version doesn't know. */
        fun parse(token: String): GameAction? {
            val name = token.substringAfter(':', "")
            return when (token.substringBefore(':')) {
                "key" -> GameKey.byToken[name]?.let(::Key)
                "mouse" -> MouseButton.entries.firstOrNull { it.token == name }?.let(::Mouse)
                "scroll" -> if (name == "up" || name == "down") Wheel(name == "up") else null
                "pad" -> PadButton.entries.firstOrNull { it.token == name }?.let(::Pad)
                else -> null
            }
        }
    }
}

/** A Mac keyboard's key: AvoKeymap's name for it, the Android key code the host sends, and the cap's text. */
class GameKey private constructor(val token: String, val code: Int, val label: String, val group: Group) {
    enum class Group { LETTERS, DIGITS, CONTROL, ARROWS, SYMBOLS, FUNCTION }

    override fun toString() = token

    companion object {
        val all: List<GameKey> = buildList {
            ('A'..'Z').forEach { add(GameKey("$it", KeyEvent.KEYCODE_A + (it - 'A'), "$it", Group.LETTERS)) }
            ('0'..'9').forEach { add(GameKey("$it", KeyEvent.KEYCODE_0 + (it - '0'), "$it", Group.DIGITS)) }
            fun control(token: String, code: Int, label: String) = add(GameKey(token, code, label, Group.CONTROL))
            control("Space", KeyEvent.KEYCODE_SPACE, "Space")
            control("Escape", KeyEvent.KEYCODE_ESCAPE, "Esc")
            control("Return", KeyEvent.KEYCODE_ENTER, "Return")
            control("Tab", KeyEvent.KEYCODE_TAB, "Tab")
            control("Shift", KeyEvent.KEYCODE_SHIFT_LEFT, "⇧")
            control("Control", KeyEvent.KEYCODE_CTRL_LEFT, "⌃")
            control("Option", KeyEvent.KEYCODE_ALT_LEFT, "⌥")
            control("Command", KeyEvent.KEYCODE_META_LEFT, "⌘")
            control("Delete", KeyEvent.KEYCODE_DEL, "⌫")
            control("ForwardDelete", KeyEvent.KEYCODE_FORWARD_DEL, "⌦")
            control("RightShift", KeyEvent.KEYCODE_SHIFT_RIGHT, "R⇧")
            control("RightControl", KeyEvent.KEYCODE_CTRL_RIGHT, "R⌃")
            control("RightOption", KeyEvent.KEYCODE_ALT_RIGHT, "R⌥")
            control("RightCommand", KeyEvent.KEYCODE_META_RIGHT, "R⌘")
            fun arrow(token: String, code: Int, label: String) = add(GameKey(token, code, label, Group.ARROWS))
            arrow("Up", KeyEvent.KEYCODE_DPAD_UP, "↑")
            arrow("Down", KeyEvent.KEYCODE_DPAD_DOWN, "↓")
            arrow("Left", KeyEvent.KEYCODE_DPAD_LEFT, "←")
            arrow("Right", KeyEvent.KEYCODE_DPAD_RIGHT, "→")
            arrow("Home", KeyEvent.KEYCODE_MOVE_HOME, "Home")
            arrow("End", KeyEvent.KEYCODE_MOVE_END, "End")
            arrow("PageUp", KeyEvent.KEYCODE_PAGE_UP, "Pg↑")
            arrow("PageDown", KeyEvent.KEYCODE_PAGE_DOWN, "Pg↓")
            fun symbol(token: String, code: Int, label: String) = add(GameKey(token, code, label, Group.SYMBOLS))
            symbol("Minus", KeyEvent.KEYCODE_MINUS, "-")
            symbol("Equal", KeyEvent.KEYCODE_EQUALS, "=")
            symbol("LeftBracket", KeyEvent.KEYCODE_LEFT_BRACKET, "[")
            symbol("RightBracket", KeyEvent.KEYCODE_RIGHT_BRACKET, "]")
            symbol("Backslash", KeyEvent.KEYCODE_BACKSLASH, "\\")
            symbol("Semicolon", KeyEvent.KEYCODE_SEMICOLON, ";")
            symbol("Quote", KeyEvent.KEYCODE_APOSTROPHE, "'")
            symbol("Comma", KeyEvent.KEYCODE_COMMA, ",")
            symbol("Period", KeyEvent.KEYCODE_PERIOD, ".")
            symbol("Slash", KeyEvent.KEYCODE_SLASH, "/")
            symbol("Grave", KeyEvent.KEYCODE_GRAVE, "`")
            (1..12).forEach { add(GameKey("F$it", KeyEvent.KEYCODE_F1 + it - 1, "F$it", Group.FUNCTION)) }
        }

        val byToken: Map<String, GameKey> = all.associateBy { it.token }

        fun of(token: String): GameKey = byToken.getValue(token)
    }
}
