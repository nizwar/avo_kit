package com.avodroid.gamelink

import android.view.Surface
import com.avodroid.gamelink.GameControl.Type
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Layouts, their JSON (Android's own org.json, so on Robolectric) and the templates. */
@RunWith(RobolectricTestRunner::class)
class LayoutTest {
    @Test
    fun everyTemplateSurvivesBeingKept() {
        val copies = GameTemplates.all.map { it.copyAs("My ${it.name}") }
        assertEquals(copies, LayoutJson.read(LayoutJson.write(copies)))
    }

    @Test
    fun templatesHoldToTheirOwnRules() {
        assertEquals(GameTemplates.all.size, GameTemplates.all.map { it.id }.toSet().size)
        for (template in GameTemplates.all) {
            assertTrue(template.isTemplate)
            assertEquals("${template.name} changes when cleaned up", template, template.sanitized())
            assertEquals(template.controls.size, template.controls.map { it.id }.toSet().size)
        }
        assertTrue(GameTemplates.keyboard.all { it.pad == null })
        assertTrue("no driver needed", GameTemplates.joysticks.all { it.pad == null })
        // Every button a controller has is on its template.
        for (template in GameTemplates.controllers) {
            val pressed = template.controls.flatMap { it.actions }.filterIsInstance<GameAction.Pad>().map { it.button }.toSet()
            val dpad = setOf(PadButton.UP, PadButton.DOWN, PadButton.LEFT, PadButton.RIGHT, PadButton.TOUCHPAD)
            assertEquals(PadButton.entries.toSet() - dpad, pressed)
        }
    }

    @Test
    fun controlsOfATemplateDoNotCoverEachOther() {
        // The smallest screens these are for: 640 × 360 dp, and a tall phone on its side.
        for (area in listOf(GameEngine.Area(0f, 0f, 640f, 336f), GameEngine.Area(0f, 0f, 860f, 380f))) {
            for (template in GameTemplates.all) {
                val controls = template.controls.filter { !it.type.isArea }.map { it to GameEngine.rect(it, area, 1f) }
                for (x in 0..area.width.toInt() step 3) {
                    for (y in 0..area.height.toInt() step 3) {
                        val there = controls.filter { (control, rect) ->
                            val (fromX, fromY) = turned(x - rect.left - rect.width / 2, y - rect.top - rect.height / 2, -control.rotation)
                            // They may touch.
                            control.shape.contains(fromX, fromY, rect.width - 4, rect.height - 4, 0f)
                        }
                        assertTrue("${template.name}: ${there.map { it.first.id }} on ${area.width} × ${area.height}", there.size < 2)
                    }
                }
            }
        }
    }

    @Test
    fun brokenTextGivesWhatMakesSense() {
        assertEquals(emptyList<GameLayout>(), LayoutJson.read(null))
        assertEquals(emptyList<GameLayout>(), LayoutJson.read("not json"))
        assertEquals(emptyList<GameLayout>(), LayoutJson.read("[]"))
        val text = """{"version":9,"layouts":[
            {"id":"template.shooter","name":"Taken"}, {"name":"No id"}, 7,
            {"id":"a","name":"${"n".repeat(90)}","motion":{"use":"controller","speed":99},"controls":[
              {"id":"1","type":"button","x":7,"y":-1,"width":9000,"actions":["key:W","key:Nope","pad:a","rocket"],"label":"far too long a label"},
              {"id":"1","type":"button","x":0.5,"y":0.5,"width":60},
              {"type":"hologram"},
              {"id":"2","type":"touchpad"},
              {"id":"3","type":"stick","directions":"leftStick"}
            ]}]}"""
        val layout = LayoutJson.read(text).single()
        assertEquals(GameLayout.MAX_NAME, layout.name.length)
        assertEquals(GameMotion.Use.OFF, layout.motion.use)
        assertEquals(listOf("1", "3"), layout.controls.map { it.id })
        val button = layout.controls[0]
        assertEquals(listOf(GameAction.Key(GameKey.of("W"))), button.actions)
        assertEquals(1f, button.x, 0f)
        assertEquals(0f, button.y, 0f)
        assertEquals(240f, button.width, 0f)
        assertEquals("far too lo", button.label)
        // No controller: the stick drives keys.
        assertFalse(layout.controls[1].directions.needsPad)
    }

    @Test
    fun shapeSizeAndTurnAreKeptAndOldLayoutsStayRound() {
        val pedal = GameControl("gas", Type.BUTTON, 0.5f, 0.5f, 70f, 130f, shape = ControlShape.RECTANGLE, rotation = -35f)
        val pad = GameControl("pad", Type.DPAD, 0.5f, 0.5f, 150f, rotation = 45f)
        // A stick is the same all round, and as high as wide.
        val stick = GameControl("stick", Type.STICK, 0.5f, 0.5f, 150f, 99f, shape = ControlShape.HEXAGON, rotation = 45f)
        val turned = GameControl("round", Type.BUTTON, 0.5f, 0.5f, 60f, rotation = 725f)
        val read = LayoutJson.read(
            LayoutJson.write(listOf(GameLayout("a", "DiRT 3", controls = listOf(pedal, pad, stick, turned)))),
        ).single()
        assertEquals("DiRT 3", read.name)
        assertEquals(pedal, read.controls[0])
        assertEquals(pad, read.controls[1])
        assertEquals(GameControl("stick", Type.STICK, 0.5f, 0.5f, 150f), read.controls[2])
        assertEquals(5f, read.controls[3].rotation, 0.01f)
        val old = """{"layouts":[{"id":"a","controls":[
            {"id":"1","type":"button","width":64,"height":64,"shape":"cloud","rotation":"up"}]}]}"""
        val button = LayoutJson.read(old).single().controls.single()
        assertEquals(ControlShape.CIRCLE, button.shape)
        assertEquals(0f, button.rotation, 0f)
        assertEquals(64f to 64f, button.width to button.height)
    }

    @Test
    fun sizingKeepsTheProportions() {
        val pedal = GameControl("gas", Type.BUTTON, 0.5f, 0.5f, 60f, 120f, shape = ControlShape.RECTANGLE)
        assertEquals(90f to 180f, pedal.scaledTo(180f).let { it.width to it.height })
        // Neither side gets too thin for a finger.
        assertEquals(40f to 40f, pedal.scaledTo(40f).let { it.width to it.height })
    }

    @Test
    fun aMouseAreaStartsAtFourAndGoesHigher() {
        assertEquals(4f, GameControl("look", Type.MOUSE_AREA, 0.5f, 0.5f, 1f).speed, 0f)
        for (area in GameTemplates.all.flatMap { it.controls }.filter { it.type == Type.MOUSE_AREA }) assertEquals(4f, area.speed, 0f)
        assertEquals(1f, GameControl("move", Type.STICK, 0.5f, 0.5f, 148f, directions = Directions.MOUSE).speed, 0f)
        fun kept(speed: Float) =
            GameLayout("a", "A", controls = listOf(GameControl("look", Type.MOUSE_AREA, 0.5f, 0.5f, 1f, speed = speed)))
                .let { LayoutJson.read(LayoutJson.write(listOf(it))).single().controls.single().speed }
        // One the player set stays, and it has room above the start.
        assertEquals(1f, kept(1f), 0f)
        assertEquals(7.5f, kept(7.5f), 0f)
        assertEquals(10f, kept(99f), 0f)
        val old = """{"layouts":[{"id":"a","controls":[{"id":"1","type":"mouseArea"}]}]}"""
        assertEquals(4f, LayoutJson.read(old).single().controls.single().speed, 0f)
    }

    @Test
    fun aTouchpadAndItsSensorsNeedAPlayStationController() {
        val playStation = GameTemplates.byId(GameTemplates.PLAYSTATION_5)!!
        assertTrue(playStation.controls.any { it.type == Type.TOUCHPAD })
        val xbox = playStation.copy(pad = PadKind.XBOX).sanitized()
        assertFalse(xbox.controls.any { it.type == Type.TOUCHPAD })
        assertEquals(GameMotion.Use.OFF, xbox.motion.use)
    }

    @Test
    fun everyActionReadsBackFromItsName() {
        val actions = GameKey.all.map { GameAction.Key(it) } + MouseButton.entries.map { GameAction.Mouse(it) } +
            PadButton.entries.map { GameAction.Pad(it) } + GameAction.Wheel(true) + GameAction.Wheel(false)
        assertEquals(actions.size, actions.map { it.token }.toSet().size)
        for (action in actions) assertEquals(action, GameAction.parse(action.token))
        assertEquals(1 shl 17, PadButton.TOUCHPAD.bit)
        assertEquals(1 shl 14, PadButton.MENU.bit)
    }

    @Test
    fun theSensorsFollowTheScreen() {
        // Lying on its back, gravity reads up out of the screen whichever way the screen is turned.
        for (rotation in 0..3) assertArrayEquals(floatArrayOf(0f, 1f, 0f), MotionSensors.toController(rotation, 0f, 0f, 1f), 0f)
        // Upright as held: the screen's top is up, so the player's side (the screen's bottom) is down.
        assertArrayEquals(floatArrayOf(0f, 0f, -1f), MotionSensors.toController(Surface.ROTATION_0, 0f, 1f, 0f), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, -1f), MotionSensors.toController(Surface.ROTATION_90, 1f, 0f, 0f), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, -1f), MotionSensors.toController(Surface.ROTATION_270, -1f, 0f, 0f), 0f)
    }
}
