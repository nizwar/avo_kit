package com.avodroid.gamelink

import com.avodroid.gamelink.GameControl.Type
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {
    private val sink = RecordingSink()

    private fun engine(layout: GameLayout) = GameEngine(layout, sink).apply {
        area = GameEngine.Area(0f, 0f, 800f, 360f)
        start()
        sink.log.clear()
    }

    private fun button(id: String, x: Float, vararg actions: String, hold: Boolean = false) =
        GameControl(id, Type.BUTTON, x, 0.5f, 60f, actions = actions.map { GameAction.parse(it)!! }, hold = hold)

    private fun keyboard(vararg controls: GameControl, motion: GameMotion = GameMotion()) =
        engine(GameLayout("test", "Test", controls = controls.toList(), motion = motion))

    private fun controller(kind: PadKind, vararg controls: GameControl, motion: GameMotion = GameMotion()) =
        engine(GameLayout("test", "Test", kind, controls.toList(), motion))

    @Test
    fun fiveFingersPressAndLetGoEachTheirOwn() {
        val engine = keyboard(
            button("a", 0.1f, "key:A"),
            button("b", 0.3f, "key:B"),
            button("c", 0.5f, "key:Shift", "key:C"),
            button("d", 0.7f, "mouse:left"),
            button("e", 0.9f, "mouse:right"),
        )
        listOf(80f, 240f, 400f, 560f, 720f).forEachIndexed { finger, x -> assertTrue(engine.down(finger.toLong(), x, 180f, 0)) }
        assertEquals(setOf("A", "B", "Shift", "C"), sink.keys)
        assertEquals(3, sink.buttons)
        // A finger that slides away still holds its button.
        engine.move(1, 700f, 10f)
        engine.up(0, 500)
        engine.up(3, 500)
        assertEquals(setOf("B", "Shift", "C"), sink.keys)
        assertEquals(2, sink.buttons)
        listOf(1L, 2L, 4L).forEach { engine.up(it, 500) }
        assertTrue(sink.keys.isEmpty())
        assertEquals(0, sink.buttons)
    }

    @Test
    fun aButtonIsTouchedWhereItsShapeIs() {
        fun hit(control: GameControl, x: Float, y: Float): Boolean {
            val engine = keyboard(control)
            return engine.down(1, 400f + x, 180f + y, 0).also { engine.up(1, 10) }
        }

        fun shaped(shape: ControlShape, width: Float, height: Float, rotation: Float = 0f) =
            button("b", 0.5f, "key:B").copy(width = width, height = height, shape = shape, rotation = rotation)
        // A wide pill: its ends, not above and below it.
        val pill = shaped(ControlShape.PILL, 160f, 40f)
        assertTrue(hit(pill, 78f, 0f))
        assertFalse(hit(pill, 0f, 40f))
        assertFalse("past its round end", hit(pill, 78f, 22f))
        // Turned upright it is the other way round; at an angle it follows.
        assertTrue(hit(pill.copy(rotation = 90f), 0f, 78f))
        assertFalse(hit(pill.copy(rotation = 90f), 78f, 0f))
        assertTrue("clockwise: right and down", hit(pill.copy(rotation = 45f), 50f, 50f))
        assertFalse(hit(pill.copy(rotation = 45f), 50f, -50f))
        // A rectangle has corners, a circle of the same size hasn't.
        assertTrue(hit(shaped(ControlShape.RECTANGLE, 80f, 120f), 38f, 58f))
        assertFalse(hit(shaped(ControlShape.CIRCLE, 80f, 120f), 38f, 58f))
        // A triangle is wide at its base; turned over, at its top.
        val triangle = shaped(ControlShape.TRIANGLE, 120f, 120f)
        assertTrue(hit(triangle, 50f, 55f))
        assertFalse(hit(triangle, 50f, -50f))
        assertTrue(hit(triangle.copy(rotation = 180f), 50f, -55f))
        assertFalse(hit(triangle.copy(rotation = 180f), 50f, 50f))
        for (shape in ControlShape.entries) assertTrue("$shape", hit(shaped(shape, 60f, 90f, 30f), 0f, 0f))
        assertFalse(hit(shaped(ControlShape.DIAMOND, 120f, 120f), 45f, 45f))
        assertTrue(hit(shaped(ControlShape.HEXAGON, 120f, 120f), 40f, 40f))
    }

    @Test
    fun aTurnedButtonIsWholeOnTheScreen() {
        val area = GameEngine.Area(10f, 20f, 800f, 360f)
        val pedal = GameControl("gas", Type.BUTTON, 1f, 1f, 60f, 200f, shape = ControlShape.RECTANGLE, rotation = 90f)
        val rect = GameEngine.rect(pedal, area, 1f)
        // Lying on its side: 200 wide and 60 high in the corner.
        assertEquals(810f - 100f, rect.left + rect.width / 2, 0.01f)
        assertEquals(380f - 30f, rect.top + rect.height / 2, 0.01f)
        assertEquals(60f to 200f, rect.width to rect.height)
    }

    @Test
    fun aTurnedDpadPushesWhereItsArrowsPoint() {
        val engine = keyboard(GameControl("pad", Type.DPAD, 0.5f, 0.5f, 160f, directions = Directions.ARROWS, rotation = 90f))
        // Its upper arrow points right now.
        engine.down(1, 470f, 180f, 0)
        assertEquals(setOf("Up"), sink.keys)
        engine.move(1, 400f, 250f)
        assertEquals(setOf("Right"), sink.keys)
        engine.move(1, 330f, 180f)
        assertEquals(setOf("Down"), sink.keys)
        engine.up(1, 300)
        assertTrue(sink.keys.isEmpty())
    }

    @Test
    fun aKeyTwoControlsPressGoesUpWithTheLast() {
        val engine = keyboard(
            button("one", 0.2f, "key:W"),
            button("two", 0.4f, "key:W"),
            GameControl("move", Type.STICK, 0.8f, 0.5f, 160f, directions = Directions.WASD),
        )
        engine.down(1, 160f, 180f, 0)
        engine.down(2, 320f, 180f, 0)
        engine.down(3, 640f, 110f, 0) // the stick, up
        engine.up(1, 300)
        engine.up(3, 300)
        assertEquals(listOf("+W"), sink.log)
        engine.up(2, 300)
        assertEquals(listOf("+W", "-W"), sink.log)
        engine.down(3, 640f, 110f, 0)
        engine.down(1, 160f, 180f, 0)
        engine.up(1, 300)
        assertEquals(setOf("W"), sink.keys)
        engine.up(3, 300)
        assertTrue(sink.keys.isEmpty())
    }

    @Test
    fun aHoldButtonStaysUntilTheNextTap() {
        val engine = keyboard(button("run", 0.5f, "key:Shift", hold = true))
        engine.down(1, 400f, 180f, 0)
        engine.up(1, 50)
        assertEquals(setOf("Shift"), sink.keys)
        assertTrue(engine.isPressed(engine.layout.controls[0]))
        engine.down(1, 400f, 180f, 900)
        engine.up(1, 950)
        assertTrue(sink.keys.isEmpty())
        assertFalse(engine.isPressed(engine.layout.controls[0]))
    }

    @Test
    fun aStickPressesTwoKeysOnTheDiagonalAndNoneInTheMiddle() {
        val engine = keyboard(GameControl("move", Type.STICK, 0.5f, 0.5f, 160f, directions = Directions.WASD))
        engine.down(1, 402f, 181f, 0)
        assertTrue(sink.keys.isEmpty())
        engine.move(1, 440f, 140f)
        assertEquals(setOf("W", "D"), sink.keys)
        engine.move(1, 400f, 260f)
        assertEquals(setOf("S"), sink.keys)
        engine.up(1, 400)
        assertTrue(sink.keys.isEmpty())
        assertEquals(0f to 0f, engine.push(engine.layout.controls[0]))
    }

    @Test
    fun theMouseAreaMovesAndATapClicksLongEnoughToBeSeen() {
        val engine = keyboard(GameControl("look", Type.MOUSE_AREA, 0.5f, 0.5f, 1f, 1f, speed = 2f), button("fire", 0.9f, "mouse:left"))
        engine.down(1, 200f, 100f, 0)
        engine.move(1, 210f, 95f)
        engine.move(1, 230f, 95f)
        engine.up(1, 100)
        assertEquals(30 * GameEngine.POINTS_PER_DP * 2, sink.movedX, 0.01f)
        assertEquals(-5 * GameEngine.POINTS_PER_DP * 2, sink.movedY, 0.01f)
        assertTrue("it moved: no click", sink.log.isEmpty())
        engine.down(1, 200f, 100f, 1000)
        engine.up(1, 1100)
        assertEquals(1, sink.buttons)
        assertTrue(engine.needsTicks)
        engine.tick(1120)
        assertEquals(1, sink.buttons)
        engine.tick(1151)
        assertEquals(0, sink.buttons)
        assertFalse(engine.needsTicks)
        // The button over the area gets its own touch.
        engine.down(2, 720f, 180f, 2000)
        assertEquals(1, sink.buttons)
    }

    @Test
    fun aButtonOverTheMouseAreaAimsWhileItIsPressed() {
        val engine = keyboard(
            GameControl("look", Type.MOUSE_AREA, 0.75f, 0.5f, 0.5f, 1f, speed = 2f),
            button("fire", 0.9f, "mouse:left"),
            button("run", 0.7f, "key:Shift", hold = true),
            button("jump", 0.1f, "key:Space"),
        )
        engine.down(1, 720f, 180f, 0)
        // A thumb rolling on the button only presses.
        engine.move(1, 723f, 180f)
        assertEquals(0f, sink.movedX, 0f)
        assertEquals(1, sink.buttons)
        // What is beyond that counts, and every bit after it, off the button as well.
        engine.move(1, 734f, 180f)
        assertEquals(10 * GameEngine.POINTS_PER_DP * 2, sink.movedX, 0.01f)
        engine.move(1, 733f, 100f)
        assertEquals(9 * GameEngine.POINTS_PER_DP * 2, sink.movedX, 0.01f)
        assertEquals(-80 * GameEngine.POINTS_PER_DP * 2, sink.movedY, 0.01f)
        assertEquals("still firing", 1, sink.buttons)
        // Another finger aims at the same time.
        engine.down(2, 500f, 60f, 10)
        engine.move(2, 520f, 60f)
        assertEquals(29 * GameEngine.POINTS_PER_DP * 2, sink.movedX, 0.01f)
        assertEquals(1, sink.buttons)
        engine.up(1, 900)
        assertEquals(0, sink.buttons)
        engine.up(2, 900)
        // One that stays held keeps held after the swipe.
        engine.down(3, 560f, 180f, 1000)
        engine.move(3, 580f, 180f)
        engine.up(3, 1300)
        assertEquals(setOf("Shift"), sink.keys)
        val before = sink.movedX
        // Beside the area a button only presses.
        engine.down(4, 80f, 180f, 2000)
        engine.move(4, 200f, 180f)
        assertEquals(before, sink.movedX, 0f)
        assertEquals(setOf("Shift", "Space"), sink.keys)
    }

    @Test
    fun aTapIsFeltAndASwipeIsNot() {
        var felt = 0
        val engine = keyboard(GameControl("look", Type.MOUSE_AREA, 0.5f, 0.5f, 1f, 1f), button("fire", 0.9f, "mouse:left"))
        engine.onPress = { felt++ }
        engine.down(1, 720f, 180f, 0)
        engine.move(1, 760f, 180f)
        engine.up(1, 90)
        assertEquals(1, felt)
        engine.down(1, 200f, 100f, 1000)
        engine.move(1, 260f, 100f)
        engine.up(1, 1090)
        assertEquals(1, felt)
        engine.down(1, 200f, 100f, 2000)
        engine.up(1, 2090)
        assertEquals(2, felt)
    }

    @Test
    fun withoutLookingAStickStartsWhereTheThumbLands() {
        val stick = GameControl("s", Type.STICK, 0.25f, 0.5f, 160f, directions = Directions.WASD)
        fun engine(eyesFree: Boolean) = GameEngine(GameLayout("test", "Test", controls = listOf(stick)), sink, eyesFree = eyesFree).apply {
            area = GameEngine.Area(0f, 0f, 800f, 360f)
            start()
            sink.log.clear()
        }
        // Looking at the picture, the middle of the stick is where it is drawn.
        engine(eyesFree = false).run {
            down(1, 250f, 180f, 0)
            assertEquals(setOf("D"), sink.keys)
            assertEquals(0f to 0f, drift(stick))
            up(1, 10)
        }
        var edges = 0
        engine(eyesFree = true).run {
            onEdge = { edges++ }
            down(1, 250f, 200f, 0)
            assertTrue("landing beside the middle pushes nothing", sink.keys.isEmpty())
            assertEquals(50f to 20f, drift(stick))
            move(1, 250f, 130f)
            assertEquals(setOf("W"), sink.keys)
            // Felt once each time it gets there, not all the while it is held there.
            assertEquals(1, edges)
            move(1, 252f, 120f)
            assertEquals(1, edges)
            move(1, 250f, 195f)
            move(1, 250f, 100f)
            assertEquals(2, edges)
            // The next thumb lands somewhere else.
            up(1, 10)
            assertEquals(0f to 0f, drift(stick))
            down(2, 160f, 180f, 20)
            assertTrue(sink.keys.isEmpty())
            assertEquals(-40f to 0f, drift(stick))
            cancel()
            assertEquals(0f to 0f, drift(stick))
        }
    }

    @Test
    fun withoutLookingATouchBesideAButtonIsStillTheNearestOne() {
        val controls = listOf(button("a", 0.25f, "key:A"), button("b", 0.45f, "key:B"))
        fun engine(eyesFree: Boolean, vararg more: GameControl) =
            GameEngine(GameLayout("test", "Test", controls = controls + more), sink, eyesFree = eyesFree).apply {
                area = GameEngine.Area(0f, 0f, 800f, 360f)
                start()
                sink.log.clear()
            }
        assertFalse(engine(eyesFree = false).down(1, 255f, 180f, 0))
        engine(eyesFree = true).run {
            assertTrue(down(1, 255f, 180f, 0))
            assertEquals(setOf("A"), sink.keys)
            assertTrue(down(2, 305f, 180f, 0))
            assertEquals(setOf("A", "B"), sink.keys)
            assertFalse("far from everything", down(3, 700f, 180f, 0))
            cancel()
        }
        // An area under the finger is what it touched.
        val look = GameControl("look", Type.MOUSE_AREA, 0.5f, 0.5f, 1f, 1f)
        engine(eyesFree = true, look).run {
            assertTrue(down(1, 255f, 180f, 0))
            assertTrue(sink.keys.isEmpty())
            cancel()
        }
    }

    @Test
    fun aStickCanMoveTheMouseAsLongAsItIsPushed() {
        val engine = keyboard(GameControl("look", Type.STICK, 0.5f, 0.5f, 160f, directions = Directions.MOUSE))
        engine.down(1, 480f, 180f, 0)
        assertTrue(engine.needsTicks)
        engine.tick(1000)
        engine.tick(1010)
        engine.tick(1020)
        assertEquals(GameEngine.STICK_POINTS_PER_S * 0.02f, sink.movedX, 0.5f)
        assertEquals(0f, sink.movedY, 0.001f)
        engine.up(1, 1030)
        assertFalse(engine.needsTicks)
    }

    @Test
    fun aControllerSendsItsWholeState() {
        val engine = controller(
            PadKind.XBOX,
            GameControl("left", Type.STICK, 0.15f, 0.5f, 160f, directions = Directions.LEFT_STICK),
            GameControl("dpad", Type.DPAD, 0.4f, 0.5f, 120f, directions = Directions.DPAD),
            button("a", 0.7f, "pad:a"),
            button("rt", 0.9f, "pad:rightTrigger"),
        )
        engine.down(1, 200f, 180f, 0) // the stick's right edge
        engine.down(2, 320f, 130f, 0) // up
        engine.down(3, 560f, 180f, 0)
        engine.down(4, 720f, 180f, 0)
        val state = sink.pad!!
        assertEquals(1f, state.leftX, 0.001f)
        assertEquals(0f, state.leftY, 0.001f)
        assertEquals(1f, state.rightTrigger, 0f)
        assertEquals(PadButton.A.bit or PadButton.RIGHT_TRIGGER.bit or PadButton.UP.bit, state.buttons)
        engine.stop()
        assertNull(sink.pad)
        assertEquals("unplugged", sink.log.last())
        // Nothing goes out after it stopped.
        sink.log.clear()
        assertFalse(engine.down(1, 560f, 180f, 0))
        assertTrue(sink.log.isEmpty())
    }

    @Test
    fun cancelLetsGoOfEverything() {
        val engine = controller(
            PadKind.DUALSENSE,
            GameControl("move", Type.STICK, 0.15f, 0.5f, 160f, directions = Directions.WASD),
            button("run", 0.4f, "key:Shift", hold = true),
            button("fire", 0.6f, "mouse:left", "pad:a"),
            GameControl("touchpad", Type.TOUCHPAD, 0.85f, 0.5f, 0.2f, 0.5f),
        )
        engine.down(1, 120f, 110f, 0)
        engine.down(2, 320f, 180f, 0)
        engine.up(2, 50)
        engine.down(3, 480f, 180f, 0)
        engine.down(4, 700f, 180f, 0)
        assertTrue(sink.touches.first.down)
        engine.cancel()
        assertTrue(sink.keys.isEmpty())
        assertEquals(0, sink.buttons)
        assertEquals(PadState(PadKind.DUALSENSE), sink.pad)
        assertFalse(sink.touches.first.down)
        assertEquals("releaseAll", sink.log.last())
        // The fingers still on the glass press nothing until they come down again.
        sink.log.clear()
        engine.move(1, 120f, 250f)
        engine.up(1, 900)
        engine.up(3, 900)
        assertTrue(sink.log.isEmpty())
        assertFalse(engine.needsTicks)
    }

    @Test
    fun theTouchpadTakesTwoFingersAndATapClicksIt() {
        val engine = controller(PadKind.DUALSHOCK_4, GameControl("touchpad", Type.TOUCHPAD, 0.5f, 0.5f, 0.5f, 0.5f))
        engine.down(1, 200f, 90f, 0)
        engine.down(2, 600f, 270f, 0)
        assertFalse(engine.down(3, 400f, 180f, 0))
        assertEquals(PadTouch(true, 0f, 0f) to PadTouch(true, 1f, 1f), sink.touches)
        engine.move(1, 400f, 180f)
        assertEquals(0.5f, sink.touches.first.x, 0.001f)
        engine.up(1, 500)
        assertFalse(sink.touches.first.down)
        assertTrue(sink.touches.second.down)
        assertEquals(0, sink.pad!!.buttons)
        engine.up(2, 500)
        engine.down(1, 400f, 180f, 1000)
        engine.up(1, 1060)
        assertEquals(PadButton.TOUCHPAD.bit, sink.pad!!.buttons)
        engine.tick(1111)
        assertEquals(0, sink.pad!!.buttons)
    }

    // MARK: Motion

    private fun sample(ms: Long, gyro: FloatArray = FloatArray(3), accel: FloatArray = floatArrayOf(0f, 1f, 0f)) =
        MotionSample(gyro, accel, 1 + ms * 1_000_000)

    @Test
    fun turningThePhoneLooksAroundHoweverItIsHeld() {
        val layout = GameMotion(GameMotion.Use.LOOK)
        // Face up: turning right is about the way up, which is out of the screen.
        keyboard(motion = layout).apply {
            motion(sample(0))
            motion(sample(10, gyro = floatArrayOf(0f, -90f, 0f)))
        }
        val flat = sink.movedX
        assertEquals(90 * 0.01f * GameEngine.LOOK_POINTS_PER_DEGREE, flat, 0.01f)
        assertEquals(0f, sink.movedY, 0.001f)
        // Upright, facing the player: the same turn is about the screen's top.
        keyboard(motion = layout).apply {
            motion(sample(0, accel = floatArrayOf(0f, 0f, -1f)))
            motion(sample(10, gyro = floatArrayOf(0f, 0f, 90f), accel = floatArrayOf(0f, 0f, -1f)))
        }
        assertEquals(flat * 2, sink.movedX, 0.01f)
    }

    @Test
    fun aPhoneLyingStillMovesNothingAndTippingItLooksUp() {
        val engine = keyboard(motion = GameMotion(GameMotion.Use.LOOK))
        for (ms in 0L..1000L step 8) engine.motion(sample(ms, gyro = floatArrayOf(0.9f, -1.2f, 0.7f)))
        assertEquals(0f, sink.movedX, 0f)
        assertEquals(0f, sink.movedY, 0f)
        engine.motion(sample(1010, gyro = floatArrayOf(60f, 0f, 0f)))
        assertTrue("up the screen", sink.movedY < 0)
    }

    @Test
    fun onlyWhileAiming() {
        val engine = keyboard(button("aim", 0.5f, "mouse:right"), motion = GameMotion(GameMotion.Use.LOOK, aimOnly = true))
        engine.motion(sample(0))
        engine.motion(sample(10, gyro = floatArrayOf(0f, -90f, 0f)))
        assertEquals(0f, sink.movedX, 0f)
        engine.down(1, 400f, 180f, 0)
        engine.motion(sample(20, gyro = floatArrayOf(0f, -90f, 0f)))
        assertTrue(sink.movedX > 0)
    }

    @Test
    fun lookingWithAControllerIsItsRightStick() {
        val engine = controller(PadKind.XBOX, motion = GameMotion(GameMotion.Use.LOOK))
        engine.motion(sample(0))
        engine.motion(sample(10, gyro = floatArrayOf(0f, -60f, 0f)))
        assertEquals(0.5f, sink.pad!!.rightX, 0.001f)
        engine.motion(sample(20))
        assertEquals(0f, sink.pad!!.rightX, 0f)
    }

    @Test
    fun tiltingSteersWithKeysOrTheLeftStick() {
        val tilted = floatArrayOf(-0.5f, 0.866f, 0f) // 30° down on the right
        val keys = keyboard(motion = GameMotion(GameMotion.Use.STEER))
        keys.motion(sample(0))
        assertTrue(sink.keys.isEmpty())
        for (ms in 1L..60L) keys.motion(sample(ms, accel = tilted))
        assertEquals(setOf("D"), sink.keys)
        keys.cancel()
        assertTrue(sink.keys.isEmpty())
        val pad = controller(PadKind.GENERIC, motion = GameMotion(GameMotion.Use.STEER))
        for (ms in 0L..60L) pad.motion(sample(ms, accel = tilted))
        assertEquals((30 - GameEngine.STEER_DEAD) / (GameEngine.STEER_FULL - GameEngine.STEER_DEAD), sink.pad!!.leftX, 0.02f)
    }

    @Test
    fun onlyAPlayStationControllerGetsTheSensorsThemselves() {
        controller(PadKind.DUALSENSE, motion = GameMotion(GameMotion.Use.CONTROLLER)).motion(sample(0))
        assertEquals(1, sink.motions.size)
        controller(PadKind.XBOX, motion = GameMotion(GameMotion.Use.CONTROLLER)).motion(sample(0))
        assertEquals(1, sink.motions.size)
    }

    @Test
    fun aControlStaysWholeOnASmallScreen() {
        val rect = GameEngine.rect(GameControl("a", Type.BUTTON, 1f, 0f, 100f), GameEngine.Area(10f, 20f, 400f, 200f), 1f)
        assertEquals(GameEngine.Area(310f, 20f, 100f, 100f), rect)
    }
}
