package com.avodroid.gamelink.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangedIgnoreConsumed
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import com.avodroid.gamelink.GameControl
import com.avodroid.gamelink.GameEngine
import com.avodroid.gamelink.GameLinkState
import com.avodroid.gamelink.name
import kotlin.math.roundToInt

/** Test tags of Game Link's screens. */
object GameLinkTags {
    const val PLAY = "gamelink_play"
    const val PICKER = "gamelink_picker"
    const val EDITOR = "gamelink_editor"
    const val PANEL = "gamelink_panel"
    const val KEYS = "gamelink_keys"
    const val DONE = "gamelink_done"
    const val CANCEL = "gamelink_cancel"
    const val ADD = "gamelink_add"
    const val LAYOUT = "gamelink_layout"
    const val CUSTOM = "gamelink_custom"
    const val CLOSE = "gamelink_close"
    const val VIBRATE = "gamelink_vibrate"
    const val SIZE = "gamelink_size"
    const val TURN = "gamelink_turn"
    const val ROTATION = "gamelink_rotation"
    const val NAME = "gamelink_name"
    const val NAME_DONE = "gamelink_name_done"
    const val RENAME = "gamelink_rename"

    fun shape(token: String) = "gamelink_shape_$token"

    fun control(id: String) = "gamelink_control_$id"

    fun card(id: String) = "gamelink_card_$id"

    fun more(id: String) = "gamelink_more_$id"
}

/**
 * Game Link over the host's picture: the controls while playing, the choice
 * of a layout, or the editor, as [state] says; nothing while it is off. It
 * takes every touch that falls on it.
 */
@Composable
fun GameLink(state: GameLinkState, look: GameLinkLook, modifier: Modifier = Modifier) {
    if (!state.on) return
    CompositionLocalProvider(LocalGameLinkLook provides look) {
        Box(modifier.fillMaxSize()) {
            when (state.screen) {
                GameLinkState.Screen.PLAY -> PlayLayer(state)
                GameLinkState.Screen.PICK -> LayoutPicker(state)
                GameLinkState.Screen.EDIT -> state.editor?.let { LayoutEditor(state, it) }
            }
        }
    }
}

/** The screen without its cutout and bars, where controls can be. */
@Composable
internal fun playArea(width: Int, height: Int): GameEngine.Area {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val left = insets.getLeft(density, direction).toFloat()
    val top = insets.getTop(density).toFloat()
    return GameEngine.Area(
        left,
        top,
        (width - left - insets.getRight(density, direction)).coerceAtLeast(0f),
        (height - top - insets.getBottom(density)).coerceAtLeast(0f),
    )
}

@Composable
private fun PlayLayer(state: GameLinkState) {
    // A tap's press ends, and a stick moves the mouse, frame by frame.
    LaunchedEffect(state.ticking) {
        while (state.ticking) {
            withFrameNanos {}
            state.tick()
        }
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .testTag(GameLinkTags.PLAY)
            .pointerInput(state) {
                awaitPointerEventScope { while (true) play(state, awaitPointerEvent()) }
            },
    ) {
        val area = playArea(constraints.maxWidth, constraints.maxHeight)
        LaunchedEffect(area) { state.setArea(area) }
        val engine = state.engine ?: return@BoxWithConstraints
        val controls = remember(engine) { engine.layout.controls.sortedBy { if (it.type.isArea) 0 else 1 } }
        for (control in controls) key(control.id) { PlayedControl(state, engine, control, area) }
    }
}

/** One batch of touches to the engine, every finger on its own. */
private fun play(state: GameLinkState, event: PointerEvent) {
    // Android took the touches away (a system gesture, a call): nothing may stay held, and it is no tap.
    if (event.changes.any { it.changedToUpIgnoreConsumed() && it.isConsumed }) state.cancel()
    for (change in event.changes) {
        val at = change.position
        when {
            change.changedToDownIgnoreConsumed() -> state.down(change.id.value, at.x, at.y, change.uptimeMillis)

            change.changedToUpIgnoreConsumed() -> {
                state.move(change.id.value, at.x, at.y)
                state.up(change.id.value, change.uptimeMillis)
            }

            change.positionChangedIgnoreConsumed() -> state.move(change.id.value, at.x, at.y)
        }
        change.consume()
    }
}

@Composable
private fun PlayedControl(state: GameLinkState, engine: GameEngine, control: GameControl, area: GameEngine.Area) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val rect = GameEngine.rect(control, area, density.density)
    val name = control.name(context, engine.layout.pad)
    Box(
        Modifier
            .offset {
                val (x, y) = if (state.version >= 0) engine.drift(control) else 0f to 0f
                IntOffset((rect.left + x).roundToInt(), (rect.top + y).roundToInt())
            }
            .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
            .testTag(GameLinkTags.control(control.id))
            .semantics {
                contentDescription = name
                if (control.type == GameControl.Type.BUTTON) {
                    role = Role.Button
                    onClick {
                        state.tap(control)
                        true
                    }
                }
            },
    ) {
        // Nothing over the game where the finger aims; the editor shows where it is.
        if (control.type == GameControl.Type.MOUSE_AREA) return@Box
        ControlFace(
            control,
            engine.layout.pad,
            with(density) { rect.width.toDp() },
            with(density) { rect.height.toDp() },
            pressed = { state.version >= 0 && engine.isPressed(control) },
            push = { if (state.version >= 0) engine.push(control) else 0f to 0f },
            solid = state.joystick,
        )
    }
}
