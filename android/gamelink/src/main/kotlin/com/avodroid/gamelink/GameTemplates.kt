package com.avodroid.gamelink

import com.avodroid.gamelink.GameControl.Type

/** The layouts that come with Game Link, laid out for a phone held sideways. Editing one makes a copy. */
object GameTemplates {
    const val SHOOTER = "template.shooter"
    const val ADVENTURE = "template.adventure"
    const val ARROWS = "template.arrows"
    const val DRIVING = "template.driving"
    const val MOUSE = "template.mouse"
    const val TWO_STICKS = "template.joystick.two"
    const val ONE_STICK = "template.joystick.one"
    const val RETRO = "template.joystick.retro"
    const val ARCADE = "template.joystick.arcade"
    const val TILT = "template.joystick.tilt"
    const val XBOX = "template.xbox"
    const val PLAYSTATION_4 = "template.playstation4"
    const val PLAYSTATION_5 = "template.playstation5"
    const val GAMEPAD = "template.gamepad"

    val keyboard: List<GameLayout> = listOf(
        GameLayout(
            SHOOTER,
            "Shooter",
            controls = listOf(
                look(0.70f, 0.5f, 0.60f, 1f),
                stick("move", 0.14f, 0.66f, Directions.WASD),
                button("fire", 0.90f, 0.60f, 84f, "mouse:left", label = "Fire"),
                button("aim", 0.78f, 0.80f, 64f, "mouse:right", label = "Aim"),
                button("jump", 0.92f, 0.86f, 60f, "key:Space", label = "Jump"),
                button("reload", 0.79f, 0.52f, 52f, "key:R"),
                button("use", 0.68f, 0.64f, 52f, "key:E"),
                button("crouch", 0.67f, 0.87f, 52f, "key:C"),
                button("run", 0.28f, 0.42f, 56f, "key:Shift", label = "Run", hold = true),
                button("one", 0.40f, 0.92f, 44f, "key:1"),
                button("two", 0.47f, 0.92f, 44f, "key:2"),
                button("three", 0.54f, 0.92f, 44f, "key:3"),
                button("tab", 0.14f, 0.10f, 44f, "key:Tab"),
                button("esc", 0.06f, 0.10f, 44f, "key:Escape"),
            ),
            motion = GameMotion(aimOnly = true),
        ),
        GameLayout(
            ADVENTURE,
            "Adventure",
            controls = listOf(
                look(0.68f, 0.5f, 0.64f, 1f),
                stick("move", 0.14f, 0.66f, Directions.WASD),
                button("attack", 0.90f, 0.62f, 80f, "mouse:left", label = "Attack"),
                button("jump", 0.92f, 0.87f, 60f, "key:Space", label = "Jump"),
                button("block", 0.79f, 0.80f, 60f, "mouse:right", label = "Block"),
                button("use", 0.79f, 0.52f, 52f, "key:E"),
                button("q", 0.68f, 0.66f, 52f, "key:Q"),
                button("f", 0.68f, 0.88f, 52f, "key:F"),
                button("run", 0.28f, 0.42f, 56f, "key:Shift", label = "Run", hold = true),
                button("bag", 0.92f, 0.12f, 44f, "key:I"),
                button("map", 0.84f, 0.12f, 44f, "key:M"),
                button("esc", 0.06f, 0.10f, 44f, "key:Escape"),
            ),
        ),
        GameLayout(
            ARROWS,
            "Arrow Keys",
            controls = listOf(
                GameControl("move", Type.DPAD, 0.15f, 0.64f, 168f, directions = Directions.ARROWS),
                button("z", 0.80f, 0.82f, 72f, "key:Z"),
                button("x", 0.92f, 0.62f, 72f, "key:X"),
                button("c", 0.80f, 0.46f, 60f, "key:C"),
                button("space", 0.62f, 0.88f, 120f, "key:Space").shaped(ControlShape.PILL, 52f),
                button("shift", 0.68f, 0.62f, 56f, "key:Shift"),
                button("return", 0.92f, 0.12f, 52f, "key:Return"),
                button("esc", 0.06f, 0.10f, 44f, "key:Escape"),
            ),
        ),
        GameLayout(
            DRIVING,
            "Driving",
            controls = listOf(
                button("left", 0.09f, 0.72f, 92f, "key:A", label = "◀"),
                button("right", 0.24f, 0.72f, 92f, "key:D", label = "▶"),
                button("gas", 0.92f, 0.62f, 84f, "key:W", label = "Gas").pedal(136f),
                button("brake", 0.78f, 0.68f, 84f, "key:S", label = "Brake").pedal(100f),
                button("handbrake", 0.62f, 0.86f, 96f, "key:Space", label = "Drift").shaped(ControlShape.PILL, 48f),
                button("camera", 0.92f, 0.12f, 44f, "key:C"),
                button("horn", 0.84f, 0.12f, 44f, "key:H"),
                button("esc", 0.06f, 0.10f, 44f, "key:Escape"),
            ),
            motion = GameMotion(steerKeys = Directions.WASD),
        ),
        GameLayout(
            MOUSE,
            "Mouse",
            controls = listOf(
                look(0.5f, 0.5f, 1f, 1f),
                button("click", 0.92f, 0.60f, 80f, "mouse:left", label = "Left"),
                button("menu", 0.92f, 0.86f, 64f, "mouse:right", label = "Right"),
                button("up", 0.80f, 0.70f, 48f, "scroll:up", label = "▲"),
                button("down", 0.80f, 0.88f, 48f, "scroll:down", label = "▼"),
                button("shift", 0.07f, 0.88f, 56f, "key:Shift", hold = true),
                button("command", 0.17f, 0.88f, 56f, "key:Command", hold = true),
                button("space", 0.07f, 0.66f, 56f, "key:Space"),
                button("return", 0.17f, 0.66f, 56f, "key:Return"),
                button("esc", 0.06f, 0.10f, 44f, "key:Escape"),
            ),
        ),
    )

    /**
     * Controllers of large controls for a phone that is only held, their keys what most games use without setting
     * anything: WASD with the mouse, RetroArch's for Retro, MAME's for Arcade.
     */
    val joysticks: List<GameLayout> = listOf(
        GameLayout(
            TWO_STICKS,
            "Two Sticks",
            controls = listOf(
                stick("move", 0.15f, 0.62f, Directions.WASD, 172f),
                stick("look", 0.63f, 0.70f, Directions.MOUSE, 140f),
                button("a", 0.87f, 0.84f, 68f, "key:Space", label = "A"),
                button("b", 0.955f, 0.60f, 68f, "key:C", label = "B"),
                button("x", 0.785f, 0.60f, 68f, "key:R", label = "X"),
                button("y", 0.87f, 0.38f, 68f, "key:E", label = "Y"),
                button("left", 0.205f, 0.11f, 132f, "mouse:right", label = "L").shaped(ControlShape.PILL, 56f),
                button("right", 0.795f, 0.11f, 132f, "mouse:left", label = "R").shaped(ControlShape.PILL, 56f),
                button("run", 0.36f, 0.84f, 60f, "key:Shift", label = "Run", hold = true),
                button("select", 0.39f, 0.11f, 76f, "key:Tab", label = "Select").shaped(ControlShape.PILL, 44f),
                button("start", 0.61f, 0.11f, 76f, "key:Escape", label = "Start").shaped(ControlShape.PILL, 44f),
            ),
        ),
        GameLayout(
            ONE_STICK,
            "One Stick",
            controls = listOf(
                stick("move", 0.19f, 0.60f, Directions.WASD, 216f),
                button("a", 0.88f, 0.60f, 120f, "key:Space", label = "A"),
                button("b", 0.72f, 0.78f, 92f, "key:E", label = "B"),
                button("start", 0.90f, 0.12f, 88f, "key:Escape", label = "Start").shaped(ControlShape.PILL, 48f),
                button("return", 0.75f, 0.12f, 88f, "key:Return").shaped(ControlShape.PILL, 48f),
            ),
        ),
        GameLayout(
            RETRO,
            "Retro",
            controls = listOf(
                GameControl("move", Type.DPAD, 0.17f, 0.62f, 184f, directions = Directions.ARROWS),
                button("a", 0.94f, 0.60f, 76f, "key:X", label = "A"),
                button("b", 0.85f, 0.83f, 76f, "key:Z", label = "B"),
                button("x", 0.85f, 0.37f, 76f, "key:S", label = "X"),
                button("y", 0.76f, 0.60f, 76f, "key:A", label = "Y"),
                button("left", 0.205f, 0.11f, 132f, "key:Q", label = "L").shaped(ControlShape.PILL, 56f),
                button("right", 0.795f, 0.11f, 132f, "key:W", label = "R").shaped(ControlShape.PILL, 56f),
                button("select", 0.42f, 0.86f, 88f, "key:Shift", label = "Select").shaped(ControlShape.PILL, 44f).turnedBy(-24f),
                button("start", 0.56f, 0.86f, 88f, "key:Return", label = "Start").shaped(ControlShape.PILL, 44f).turnedBy(-24f),
            ),
        ),
        GameLayout(
            ARCADE,
            "Arcade",
            controls = listOf(
                stick("move", 0.18f, 0.60f, Directions.ARROWS, 200f),
                button("one", 0.60f, 0.50f, 84f, "key:Control", label = "1"),
                button("two", 0.75f, 0.42f, 84f, "key:Option", label = "2"),
                button("three", 0.90f, 0.42f, 84f, "key:Space", label = "3"),
                button("four", 0.60f, 0.80f, 84f, "key:Shift", label = "4"),
                button("five", 0.75f, 0.72f, 84f, "key:Z", label = "5"),
                button("six", 0.90f, 0.72f, 84f, "key:X", label = "6"),
                button("coin", 0.80f, 0.11f, 88f, "key:5", label = "Coin").shaped(ControlShape.PILL, 46f),
                button("start", 0.93f, 0.11f, 88f, "key:1", label = "Start").shaped(ControlShape.PILL, 46f),
            ),
        ),
        GameLayout(
            TILT,
            "Tilt Racing",
            controls = listOf(
                button("brake", 0.10f, 0.62f, 120f, "key:S", label = "Brake").pedal(150f),
                button("gas", 0.90f, 0.58f, 120f, "key:W", label = "Gas").pedal(200f),
                button("handbrake", 0.71f, 0.80f, 116f, "key:Space", label = "Drift").shaped(ControlShape.PILL, 60f),
                GameControl("menu", Type.DPAD, 0.35f, 0.70f, 132f, directions = Directions.ARROWS),
                button("return", 0.52f, 0.80f, 64f, "key:Return"),
                button("camera", 0.60f, 0.12f, 52f, "key:C"),
                button("start", 0.39f, 0.12f, 88f, "key:Escape", label = "Start").shaped(ControlShape.PILL, 46f),
            ),
            motion = GameMotion(use = GameMotion.Use.STEER, steerKeys = Directions.WASD),
        ),
    )

    val controllers: List<GameLayout> = listOf(
        controller(XBOX, "Xbox", PadKind.XBOX),
        controller(PLAYSTATION_4, "PlayStation 4", PadKind.DUALSHOCK_4),
        controller(PLAYSTATION_5, "PlayStation 5", PadKind.DUALSENSE),
        controller(GAMEPAD, "Gamepad", PadKind.GENERIC),
    )

    val all: List<GameLayout> = keyboard + joysticks + controllers

    fun byId(id: String?): GameLayout? = all.firstOrNull { it.id == id }

    private fun controller(id: String, name: String, kind: PadKind): GameLayout {
        val controls = mutableListOf(
            stick("leftStick", 0.14f, 0.52f, Directions.LEFT_STICK),
            GameControl("dpad", Type.DPAD, 0.29f, 0.80f, 116f, directions = Directions.DPAD),
            stick("rightStick", 0.71f, 0.76f, Directions.RIGHT_STICK, 124f),
            pad("a", 0.88f, 0.70f, 56f),
            pad("b", 0.95f, 0.53f, 56f),
            pad("x", 0.81f, 0.53f, 56f),
            pad("y", 0.88f, 0.36f, 56f),
            pad("leftTrigger", 0.06f, 0.10f, 68f).shaped(ControlShape.RECTANGLE, 48f),
            pad("leftShoulder", 0.17f, 0.10f, 76f).shaped(ControlShape.PILL, 44f),
            pad("rightShoulder", 0.83f, 0.10f, 76f).shaped(ControlShape.PILL, 44f),
            pad("rightTrigger", 0.94f, 0.10f, 68f).shaped(ControlShape.RECTANGLE, 48f),
            pad("leftThumbstick", 0.05f, 0.88f, 44f),
            pad("rightThumbstick", 0.95f, 0.90f, 44f),
            pad("options", 0.30f, 0.10f, 60f).shaped(ControlShape.PILL, 40f),
            pad("menu", 0.70f, 0.10f, 60f).shaped(ControlShape.PILL, 40f),
            pad("home", 0.50f, 0.90f, 44f),
        )
        if (kind.isPlayStation) {
            controls += GameControl("touchpad", Type.TOUCHPAD, 0.5f, 0.17f, 0.26f, 0.28f)
        }
        val use = if (kind.isPlayStation) GameMotion.Use.CONTROLLER else GameMotion.Use.OFF
        return GameLayout(id, name, kind, controls, GameMotion(use))
    }

    private fun button(id: String, x: Float, y: Float, size: Float, action: String, label: String = "", hold: Boolean = false) =
        GameControl(id, Type.BUTTON, x, y, size, label = label, actions = listOf(GameAction.parse(action)!!), hold = hold)

    private fun GameControl.shaped(shape: ControlShape, height: Float) = copy(shape = shape, height = height)

    private fun GameControl.turnedBy(degrees: Float) = copy(rotation = degrees)

    /** As high as a foot pedal is. */
    private fun GameControl.pedal(height: Float) = shaped(ControlShape.RECTANGLE, height)

    private fun pad(button: String, x: Float, y: Float, size: Float) = button(button, x, y, size, "pad:$button")

    private fun stick(id: String, x: Float, y: Float, directions: Directions, size: Float = 148f) =
        GameControl(id, Type.STICK, x, y, size, directions = directions)

    private fun look(x: Float, y: Float, width: Float, height: Float) =
        GameControl("look", Type.MOUSE_AREA, x, y, width, height, opacity = GameControl.MIN_OPACITY)
}
