package com.avodroid.gamelink

import android.content.Context
import android.os.Looper
import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.avodroid.gamelink.ui.GameLink
import com.avodroid.gamelink.ui.GameLinkLook
import com.avodroid.gamelink.ui.GameLinkTags
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Game Link's screens from the first time on: pick, play, edit, keep or drop, delete. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w800dp-h360dp-land-mdpi")
class GameLinkUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private class Store(own: List<GameLayout> = emptyList(), played: String? = null) : GameLayoutStore {
        override val own = MutableStateFlow(own)
        override val played = MutableStateFlow(played)

        override suspend fun update(change: (List<GameLayout>) -> List<GameLayout>) {
            // Through the text a host keeps.
            own.value = LayoutJson.read(LayoutJson.write(change(own.value)))
        }

        override suspend fun setPlayed(id: String) {
            played.value = id
        }

        override val vibrates = MutableStateFlow(true)

        override suspend fun setVibrates(on: Boolean) {
            vibrates.value = on
        }
    }

    private class Sensors(private val gyro: Boolean = true) : GameSensors {
        var running: ((MotionSample) -> Unit)? = null

        override fun can(use: GameMotion.Use) = gyro || !use.needsGyro

        override fun start(onSample: (MotionSample) -> Unit) {
            running = onSample
        }

        override fun stop() {
            running = null
        }
    }

    private val sink = RecordingSink()
    private val sensors = Sensors()
    private var store = Store()
    private lateinit var state: GameLinkState

    private fun show(kept: Store = store, pads: Boolean = true, joystick: Boolean = false) {
        store = kept
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        state = GameLinkState(compose.activity as Context, sink, sensors, store, scope, 1f, joystick = joystick)
        state.canShowPads = pads
        compose.setContent { GameLink(state, PlainLook) }
        compose.runOnIdle { state.open() }
        compose.waitForIdle()
    }

    @Test
    fun asAJoystickItsLayoutsComeFirstAndTheStickFollowsTheThumb() {
        show(pads = false, joystick = true)
        // On top without scrolling, and with the keyboard's still there below.
        tag(GameLinkTags.card(GameTemplates.TWO_STICKS)).assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals(GameTemplates.TWO_STICKS, state.layout?.id)
        val stick = state.layout!!.controls.first { it.id == "move" }
        val engine = state.engine!!
        val rect = engine.rect(stick)
        val place = tag(GameLinkTags.control("move")).fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { state.down(1, rect.left + rect.width / 2 + 30, rect.top + rect.height / 2 - 20, 0) }
        compose.waitForIdle()
        assertTrue(sink.keys.isEmpty())
        val held = tag(GameLinkTags.control("move")).fetchSemanticsNode().boundsInRoot
        assertEquals(30f, held.left - place.left, 1f)
        assertEquals(-20f, held.top - place.top, 1f)
        compose.runOnIdle { state.up(1, 100) }
        compose.waitForIdle()
        assertEquals(place, tag(GameLinkTags.control("move")).fetchSemanticsNode().boundsInRoot)
    }

    @Before
    fun start() = sink.log.clear()

    private fun tag(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)

    @Test
    fun theFirstTimeAsksForALayoutAndTheNextPlaysIt() {
        show()
        tag(GameLinkTags.PICKER).assertIsDisplayed()
        assertNull(state.layout)
        tag(GameLinkTags.card(GameTemplates.SHOOTER)).performClick()
        tag(GameLinkTags.PLAY).assertIsDisplayed()
        assertEquals(GameTemplates.SHOOTER, store.played.value)
        compose.runOnIdle { state.close() }
        compose.runOnIdle { state.open() }
        tag(GameLinkTags.PLAY).assertIsDisplayed()
        assertEquals(GameTemplates.SHOOTER, state.layout?.id)
    }

    @Test
    fun closingThePickerWithNothingPickedLeavesGameLink() {
        show()
        tag(GameLinkTags.CLOSE).performClick()
        assertFalse(state.on)
    }

    @Test
    fun fingersPlayAndEverythingOverTheControlsLetsGo() {
        show(Store(played = GameTemplates.SHOOTER))
        tag(GameLinkTags.PLAY).performTouchInput {
            down(1, Offset(0.14f * width, 0.66f * height - 60))
            down(2, Offset(0.90f * width, 0.60f * height))
        }
        assertEquals(setOf("W"), sink.keys)
        assertEquals(1, sink.buttons)
        tag(GameLinkTags.PLAY).performTouchInput { up(2) }
        assertEquals(0, sink.buttons)
        compose.runOnIdle { state.covered(true) }
        assertTrue(sink.keys.isEmpty())
        compose.runOnIdle { state.covered(false) }
        tag(GameLinkTags.PLAY).performTouchInput {
            up(1)
            down(3, Offset(0.14f * width, 0.66f * height + 60))
        }
        assertEquals(setOf("S"), sink.keys)
        // Android takes the touches away: a system gesture.
        tag(GameLinkTags.PLAY).performTouchInput { cancel() }
        assertTrue(sink.keys.isEmpty())
        assertEquals(0, sink.buttons)
        // TalkBack's double tap on a control.
        compose.onNodeWithContentDescription("Jump").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        assertEquals(setOf("Space"), sink.keys)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        assertTrue(sink.keys.isEmpty())
    }

    @Test
    fun fireAndSwipeWithOneThumb() {
        show(Store(played = GameTemplates.SHOOTER))
        tag(GameLinkTags.PLAY).performTouchInput {
            down(1, Offset(0.14f * width, 0.66f * height - 60))
            down(2, Offset(0.90f * width, 0.60f * height))
            repeat(5) { moveBy(2, Offset(-20f, 4f)) }
        }
        assertEquals("walking", setOf("W"), sink.keys)
        assertEquals("firing", 1, sink.buttons)
        assertTrue("aiming: ${sink.movedX}, ${sink.movedY}", sink.movedX < -90 * 4 && sink.movedY > 0)
        tag(GameLinkTags.PLAY).performTouchInput { up(2) }
        assertEquals(0, sink.buttons)
        assertEquals(setOf("W"), sink.keys)
    }

    /** Off the button, over others, over the stick, out of the mouse area, off the screen: held until the finger lifts. */
    @Test
    fun aButtonStaysHeldWhereverItsFingerGoes() {
        show(Store(played = GameTemplates.SHOOTER))
        fun swipe(vararg way: Pair<Float, Float>) = way.forEach { (x, y) ->
            tag(GameLinkTags.PLAY).performTouchInput {
                advanceEventTime(500)
                moveTo(1, Offset(x * width, y * height))
            }
        }

        val way = arrayOf(0.78f to 0.52f, 0.68f to 0.64f, 0.45f to 0.3f, 0.14f to 0.66f, 0.05f to 0.28f, 0.6f to -0.1f, 1.1f to 0.5f)
        tag(GameLinkTags.PLAY).performTouchInput { down(1, Offset(0.90f * width, 0.60f * height)) }
        swipe(*way)
        assertEquals("one press, nothing else", listOf("mouse:1"), sink.log.filter { it != "releaseAll" })
        tag(GameLinkTags.PLAY).performTouchInput { up(1) }
        assertEquals(listOf("mouse:1", "mouse:0"), sink.log.filter { it != "releaseAll" })

        sink.log.clear()
        compose.onNodeWithContentDescription("Jump").performTouchInput { down(1, center) }
        swipe(*way)
        assertEquals(setOf("Space"), sink.keys)
        tag(GameLinkTags.PLAY).performTouchInput { up(1) }
        assertEquals(listOf("+Space", "-Space"), sink.log)
    }

    @Test
    fun aTapVibratesUntilThePlayerTurnsItOff() {
        show()
        val motor = shadowOf((compose.activity as Context).getSystemService(Vibrator::class.java))

        fun tapJump(): Boolean {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
            val before = motor.isVibrating
            compose.onNodeWithContentDescription("Jump").performTouchInput { down(center) }
            val now = motor.isVibrating
            compose.onNodeWithContentDescription("Jump").performTouchInput { up() }
            return !before && now
        }
        tag(GameLinkTags.VIBRATE).assertIsOn()
        tag(GameLinkTags.card(GameTemplates.SHOOTER)).performClick()
        assertTrue(tapJump())
        compose.runOnIdle { state.pick() }
        tag(GameLinkTags.VIBRATE).performClick()
        tag(GameLinkTags.VIBRATE).assertIsOff()
        assertFalse(store.vibrates.value)
        tag(GameLinkTags.CLOSE).performClick()
        assertFalse(tapJump())
        // Back on, it is felt at once.
        compose.runOnIdle { state.pick() }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertFalse(motor.isVibrating)
        tag(GameLinkTags.VIBRATE).performClick()
        assertTrue(motor.isVibrating)
        assertTrue(store.vibrates.value)
    }

    @Test
    fun aControllerStaysPluggedThroughAMenuAndComesBackWithTheConnection() {
        show(Store(played = GameTemplates.PLAYSTATION_5))
        assertEquals(PadState(PadKind.DUALSENSE), sink.pad)
        assertTrue(sensors.running != null)
        compose.runOnIdle { state.covered(true) }
        assertNull(sensors.running)
        assertEquals(PadState(PadKind.DUALSENSE), sink.pad)
        compose.runOnIdle { state.covered(false) }
        assertTrue(sensors.running != null)
        compose.runOnIdle { state.disconnected() }
        // The new connection knows no controller.
        sink.pad = null
        compose.runOnIdle { state.connected() }
        assertEquals(PadState(PadKind.DUALSENSE), sink.pad)
        compose.runOnIdle { state.inBackground(true) }
        assertNull(sensors.running)
        compose.runOnIdle { state.inBackground(false) }
        compose.runOnIdle { state.close() }
        assertNull(sink.pad)
        assertNull(sensors.running)
    }

    @Test
    fun withoutAControllerOnTheComputerItsLayoutsSayWhy() {
        show(Store(played = GameTemplates.XBOX), pads = false)
        // The one last played can't be played here: the choice comes instead.
        tag(GameLinkTags.PICKER).assertIsDisplayed()
        val grid = compose.onNode(androidx.compose.ui.test.hasScrollToNodeAction())
        grid.performScrollToNode(androidx.compose.ui.test.hasTestTag(GameLinkTags.card(GameTemplates.PLAYSTATION_4)))
        tag(GameLinkTags.card(GameTemplates.PLAYSTATION_4)).assertIsNotEnabled()
        compose.onNodeWithText("act as a controller yet", substring = true).assertExists()
        assertNull(sink.pad)
    }

    @Test
    fun editingATemplateKeepsACopyAndPlaysIt() {
        show(Store(played = GameTemplates.SHOOTER))
        compose.runOnIdle { state.edit() }
        tag(GameLinkTags.EDITOR).assertIsDisplayed()
        val before = state.editor!!.draft.controls.first { it.id == "fire" }
        tag(GameLinkTags.control("fire")).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-12f, -8f)) }
            up()
        }
        val moved = state.editor!!.draft.controls.first { it.id == "fire" }
        assertTrue("${before.x} to ${moved.x}", moved.x < before.x - 0.08f && moved.y < before.y)
        tag(GameLinkTags.control("fire")).performClick()
        tag(GameLinkTags.PANEL).assertIsDisplayed()
        tag(GameLinkTags.KEYS).performScrollTo().performClick()
        tag("mouse:left").performClick()
        compose.onNodeWithText("Keyboard").performClick()
        tag("key:F").performScrollTo().performClick()
        tag(GameLinkTags.DONE).performClick()
        compose.onNodeWithContentDescription("Label").performScrollTo().performTextReplacement("Boom and more")
        tag(GameLinkTags.CLOSE).performClick()
        tag(GameLinkTags.DONE).performClick()
        tag(GameLinkTags.PLAY).assertIsDisplayed()
        val kept = store.own.value.single()
        assertEquals("My Shooter", kept.name)
        assertEquals(kept.id, store.played.value)
        assertEquals(kept, state.layout)
        val fire = kept.controls.first { it.id == "fire" }
        assertEquals(listOf(GameAction.Key(GameKey.of("F"))), fire.actions)
        assertEquals("Boom and m", fire.label)
        // The template itself never changes.
        assertNotEquals(fire, state.templates.first { it.id == GameTemplates.SHOOTER }.controls.first { it.id == "fire" })
        // Edited again, it is the same layout.
        compose.runOnIdle { state.edit() }
        compose.runOnIdle { state.editor!!.remove("fire") }
        tag(GameLinkTags.DONE).performClick()
        assertEquals(kept.id, store.own.value.single().id)
        assertFalse(store.own.value.single().controls.any { it.id == "fire" })
    }

    @Test
    fun customStartsEmptyAndPressesTheKeysChosen() {
        show()
        // Asked for a name first; nothing written is fine.
        tag(GameLinkTags.CUSTOM).performClick()
        compose.onNodeWithText("Cancel").performClick()
        tag(GameLinkTags.PICKER).assertIsDisplayed()
        tag(GameLinkTags.CUSTOM).performClick()
        tag(GameLinkTags.NAME_DONE).performClick()
        // Nothing added: nothing kept, and back to the choice.
        tag(GameLinkTags.EDITOR).assertIsDisplayed()
        compose.onNodeWithText("Tap Add for your first button or stick.").assertIsDisplayed()
        tag(GameLinkTags.DONE).performClick()
        tag(GameLinkTags.PICKER).assertIsDisplayed()
        assertTrue(store.own.value.isEmpty())

        tag(GameLinkTags.CUSTOM).performClick()
        tag(GameLinkTags.NAME_DONE).performClick()
        tag(GameLinkTags.ADD).performClick()
        compose.onNodeWithText("Stick").performClick()
        tag(GameLinkTags.CLOSE).performClick()
        repeat(2) {
            tag(GameLinkTags.ADD).performClick()
            compose.onNodeWithText("Button").performClick()
            tag(GameLinkTags.CLOSE).performClick()
        }
        val (stick, first, second) = state.editor!!.shown
        assertTrue("$stick", stick.x < 0.5f)
        assertNotEquals("one behind the other", first.x to first.y, second.x to second.y)
        // Two keys at once on one button.
        tag(GameLinkTags.control(second.id)).performClick()
        tag(GameLinkTags.KEYS).performScrollTo().performClick()
        tag("key:Space").performScrollTo().performClick()
        tag("key:Command").performScrollTo().performClick()
        tag("key:Q").performScrollTo().performClick()
        tag(GameLinkTags.DONE).performClick()
        tag(GameLinkTags.CLOSE).performClick()
        tag(GameLinkTags.DONE).performClick()

        tag(GameLinkTags.PLAY).assertIsDisplayed()
        val kept = store.own.value.single()
        assertEquals("Custom", kept.name)
        assertEquals(kept.id, store.played.value)
        tag(GameLinkTags.PLAY).performTouchInput { down(Offset(second.x * width, second.y * height)) }
        assertEquals(setOf("Command", "Q"), sink.keys)
        tag(GameLinkTags.PLAY).performTouchInput { up() }
        assertTrue(sink.keys.isEmpty())
        // The next one has a name of its own.
        compose.runOnIdle { state.pick() }
        tag(GameLinkTags.CUSTOM).performClick()
        tag(GameLinkTags.NAME_DONE).performClick()
        assertEquals("Custom 2", state.editor!!.draft.name)
    }

    @Test
    fun aLayoutIsNamedAfterItsGameAndRenamedFromItsCard() {
        show()
        tag(GameLinkTags.CUSTOM).performClick()
        tag(GameLinkTags.NAME).performTextReplacement("  DiRT 3 ")
        tag(GameLinkTags.NAME_DONE).performClick()
        tag(GameLinkTags.ADD).performClick()
        compose.onNodeWithText("Button").performClick()
        tag(GameLinkTags.CLOSE).performClick()
        tag(GameLinkTags.DONE).performClick()
        val kept = store.own.value.single()
        assertEquals("DiRT 3", kept.name)
        compose.runOnIdle { state.pick() }
        compose.onNodeWithText("DiRT 3").assertIsDisplayed()
        tag(GameLinkTags.more(kept.id)).performClick()
        tag(GameLinkTags.RENAME).performScrollTo().performClick()
        // Emptied, it keeps the name it has.
        tag(GameLinkTags.NAME).performTextReplacement("")
        tag(GameLinkTags.NAME_DONE).performClick()
        assertEquals("DiRT 3", store.own.value.single().name)
        tag(GameLinkTags.more(kept.id)).performClick()
        tag(GameLinkTags.RENAME).performScrollTo().performClick()
        tag(GameLinkTags.NAME).performTextReplacement("DiRT Rally")
        tag(GameLinkTags.NAME_DONE).performClick()
        assertEquals(kept.copy(name = "DiRT Rally"), store.own.value.single())
        assertEquals("DiRT Rally", state.layout?.name)
        compose.onNodeWithText("DiRT Rally").assertIsDisplayed()
        // It is still the one that is played.
        tag(GameLinkTags.CLOSE).performClick()
        tag(GameLinkTags.PLAY).assertIsDisplayed()
        assertEquals(kept.id, state.layout?.id)
    }

    @Test
    fun aButtonIsShapedSizedAndTurnedInTheEditor() {
        show(Store(played = GameTemplates.ARROWS))
        compose.runOnIdle { state.edit() }

        fun now() = state.editor!!.draft.controls.first { it.id == "c" }

        /** Drags a handle by so much, in steps. */
        fun drag(handle: String, x: Float, y: Float) {
            tag(handle).performTouchInput {
                down(center)
                repeat(20) { moveBy(Offset(x / 20, y / 20)) }
                up()
            }
            compose.waitForIdle()
        }
        tag(GameLinkTags.TURN).assertDoesNotExist()
        tag(GameLinkTags.control("c")).performClick()
        tag(GameLinkTags.shape("rectangle")).performScrollTo().performClick()
        assertEquals(ControlShape.RECTANGLE, now().shape)
        // Its corner: both ways, each its own.
        val before = now()
        drag(GameLinkTags.SIZE, 20f, 0f)
        assertTrue("${now()}", now().width in before.width + 20f..before.width + 42f)
        assertEquals(before.height, now().height, 4f)
        // A quarter turn, from above it to its right.
        val sized = now()
        val reach = sized.height / 2 + 30
        drag(GameLinkTags.TURN, reach, reach)
        assertEquals(90f, now().rotation, 0f)
        assertEquals("only turned", sized.copy(rotation = 90f), now())
        // Turned, its corner still follows the finger: down the screen is its width now.
        drag(GameLinkTags.SIZE, 0f, 20f)
        assertTrue("${now()}", now().width > sized.width + 15f)
        assertEquals(sized.height, now().height, 4f)
        // And it moves where the finger goes on the screen, not the way it is turned.
        val turned = now()
        tag(GameLinkTags.control("c")).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 8f)) }
            up()
        }
        assertTrue("${turned.y} to ${now().y}", now().y > turned.y + 0.1f)
        assertEquals(turned.x, now().x, 0.01f)
        tag("slider Rotation").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(-30f) }
        assertEquals(-30f, now().rotation, 0f)
        tag("slider Height").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(120f) }
        assertEquals(120f, now().height, 0f)
        // A stick has nothing to turn, but its size.
        compose.runOnIdle { state.editor!!.add(GameControl.Type.STICK) }
        tag(GameLinkTags.TURN).assertDoesNotExist()
        drag(GameLinkTags.SIZE, 15f, 15f)
        val stick = state.editor!!.control!!
        assertTrue("$stick", stick.width > 160f && stick.width == stick.height)
        tag(GameLinkTags.CLOSE).performClick()
        tag(GameLinkTags.DONE).performClick()
        assertEquals(ControlShape.RECTANGLE, store.own.value.single().controls.first { it.id == "c" }.shape)
    }

    @Test
    fun cancelAsksOnlyWhenSomethingChanged() {
        show(Store(played = GameTemplates.ARROWS))
        compose.runOnIdle { state.edit() }
        tag(GameLinkTags.CANCEL).performClick()
        tag(GameLinkTags.PLAY).assertIsDisplayed()
        compose.runOnIdle { state.edit() }
        tag(GameLinkTags.ADD).performClick()
        compose.onNodeWithText("Stick").performClick()
        // What was added is chosen; its panel closes first.
        tag(GameLinkTags.PANEL).assertIsDisplayed()
        tag(GameLinkTags.CLOSE).performClick()
        tag(GameLinkTags.CANCEL).performClick()
        compose.onNodeWithText("Keep Editing").performClick()
        tag(GameLinkTags.EDITOR).assertIsDisplayed()
        tag(GameLinkTags.CANCEL).performClick()
        compose.onNodeWithText("Discard").performClick()
        tag(GameLinkTags.PLAY).assertIsDisplayed()
        assertTrue(store.own.value.isEmpty())
        assertEquals(GameTemplates.ARROWS, state.layout?.id)
    }

    @Test
    fun anotherControllerAndBackLosesNothing() {
        val mine = GameTemplates.byId(GameTemplates.PLAYSTATION_4)!!.copyAs("Mine")
        show(Store(listOf(mine), mine.id))
        compose.runOnIdle { state.edit() }
        tag(GameLinkTags.LAYOUT).performClick()
        compose.onNodeWithText("Xbox").performScrollTo().performClick()
        assertFalse(state.editor!!.shown.any { it.type == GameControl.Type.TOUCHPAD })
        assertEquals(GameMotion.Use.OFF, state.editor!!.draft.motion.use)
        compose.onNodeWithText("PlayStation 5").performScrollTo().performClick()
        assertTrue(state.editor!!.shown.any { it.type == GameControl.Type.TOUCHPAD })
        compose.onNodeWithContentDescription("Name").performScrollTo().performTextReplacement("  ")
        tag(GameLinkTags.CLOSE).performClick()
        tag(GameLinkTags.DONE).performClick()
        val kept = store.own.value.single()
        assertEquals("Mine", kept.name)
        assertEquals(PadKind.DUALSENSE, kept.pad)
        assertEquals(PadState(PadKind.DUALSENSE), sink.pad)
    }

    @Test
    fun ownLayoutsAreDuplicatedAndDeletedFromTheirCard() {
        val mine = GameTemplates.byId(GameTemplates.MOUSE)!!.copyAs("Mine")
        show(Store(listOf(mine), mine.id))
        compose.runOnIdle { state.pick() }
        tag(GameLinkTags.more(mine.id)).performClick()
        compose.onNodeWithText("Duplicate").performScrollTo().performClick()
        assertEquals(listOf("Mine", "Mine 2"), store.own.value.map { it.name })
        tag(GameLinkTags.more(mine.id)).performClick()
        compose.onNodeWithText("Delete").performScrollTo().performClick()
        assertEquals("asked first", 2, store.own.value.size)
        compose.onNodeWithText("Delete").performScrollTo().performClick()
        assertEquals(listOf("Mine 2"), store.own.value.map { it.name })
        // The one that was played is gone.
        assertNull(state.layout)
        tag(GameLinkTags.CLOSE).performClick()
        assertFalse(state.on)
    }

    @Test
    fun fiftyLayoutsAreTheMost() {
        val many = (1..GameLayout.MAX_LAYOUTS).map { GameTemplates.keyboard[0].copyAs("Layout $it") }
        show(Store(many, GameTemplates.SHOOTER))
        compose.runOnIdle { state.edit() }
        tag(GameLinkTags.PICKER).assertIsDisplayed()
        compose.onNodeWithText("Delete one to add another", substring = true).assertExists()
        assertEquals(GameLayout.MAX_LAYOUTS, store.own.value.size)
        // An own one still opens.
        compose.runOnIdle { state.edit(many[3]) }
        tag(GameLinkTags.EDITOR).assertIsDisplayed()
    }

    /** A host's look with nothing to it. */
    private object PlainLook : GameLinkLook {
        override val text = Color.White
        override val textSecondary = Color.LightGray
        override val textTertiary = Color.Gray
        override val accent = Color.Green
        override val onAccent = Color.Black
        override val accentText = Color.Green
        override val selection = Color.DarkGray
        override val warning = Color.Yellow
        override val ground = Color.Black
        override val panel = Color.Black
        override val card = Color.DarkGray
        override val field = Color.DarkGray
        override val hairline = Color.Gray
        override val panelShape = RoundedCornerShape(16.dp)
        override val cardShape = RoundedCornerShape(12.dp)
        override val fieldShape = RoundedCornerShape(8.dp)
        override val title = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold)
        override val heading = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold)
        override val body = TextStyle(fontSize = 14.sp)
        override val small = TextStyle(fontSize = 12.sp)
        override val cap = TextStyle(fontWeight = FontWeight.Bold)

        @Composable
        override fun Button(text: String, onClick: () -> Unit, modifier: Modifier, kind: GameLinkLook.ButtonKind, enabled: Boolean) =
            BasicText(
                text,
                modifier.clickable(enabled = enabled, onClick = onClick).background(Color.DarkGray).padding(12.dp),
                TextStyle(color = Color.White),
            )

        @Composable
        override fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier) =
            BasicText(if (checked) "on" else "off", modifier, TextStyle(color = Color.White))

        @Composable
        override fun Slider(
            value: Float,
            onValueChange: (Float) -> Unit,
            range: ClosedFloatingPointRange<Float>,
            step: Float,
            label: String,
            valueText: String,
            modifier: Modifier,
        ) = Box(
            modifier.testTag("slider $label").semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                setProgress {
                    onValueChange(it)
                    true
                }
            },
        )

        @Composable
        override fun TextField(value: String, onValueChange: (String) -> Unit, label: String, placeholder: String, modifier: Modifier) =
            BasicTextField(value, onValueChange, modifier.semantics { contentDescription = label })
    }
}
