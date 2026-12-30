package com.avodroid.gamelink.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.avodroid.gamelink.EditorState
import com.avodroid.gamelink.GameAction
import com.avodroid.gamelink.GameControl
import com.avodroid.gamelink.GameKey
import com.avodroid.gamelink.MouseButton
import com.avodroid.gamelink.PadButton
import com.avodroid.gamelink.R
import com.avodroid.gamelink.cap
import com.avodroid.gamelink.name

private enum class Tab(val title: Int) {
    KEYBOARD(R.string.gamelink_tab_keyboard),
    MOUSE(R.string.gamelink_tab_mouse),
    CONTROLLER(R.string.gamelink_controller),
}

/** What a button presses: up to three keys, mouse buttons and controller buttons at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KeyPicker(editor: EditorState, control: GameControl, onDone: () -> Unit) {
    val look = LocalGameLinkLook.current
    val context = LocalContext.current
    val pad = editor.draft.pad
    var tab by remember {
        mutableStateOf(
            when (control.actions.firstOrNull()) {
                is GameAction.Mouse, is GameAction.Wheel -> Tab.MOUSE
                is GameAction.Pad -> Tab.CONTROLLER
                is GameAction.Key -> Tab.KEYBOARD
                null -> if (pad == null) Tab.KEYBOARD else Tab.CONTROLLER
            },
        )
    }

    fun toggle(action: GameAction) = editor.change(control.id) {
        it.copy(actions = if (action in it.actions) it.actions - action else it.actions + action)
    }

    @Composable
    fun Key(action: GameAction, text: String = action.cap(pad)) {
        val chosen = action in control.actions
        val name = action.name(context, pad)
        Choice(
            text,
            chosen,
            { toggle(action) },
            Modifier.testTag(action.token).semantics { contentDescription = name },
            enabled = chosen || control.actions.size < GameControl.MAX_ACTIONS,
        )
    }

    @Composable
    fun Group(actions: List<GameAction>, words: Boolean = false) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (action in actions) if (words) Key(action, action.name(context, pad)) else Key(action)
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(look.ground.copy(alpha = 0.97f))
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Heading(stringResource(R.string.gamelink_presses_title, GameControl.MAX_ACTIONS))
                val names = control.actions.joinToString(" + ") { it.name(context, pad) }
                Label(names.ifEmpty { stringResource(R.string.gamelink_presses_nothing) }, look.small, look.textSecondary, maxLines = 1)
            }
            look.Button(
                stringResource(R.string.gamelink_done),
                onDone,
                Modifier.testTag(GameLinkTags.DONE),
                GameLinkLook.ButtonKind.PRIMARY,
                true,
            )
        }
        FlowRow(
            Modifier.padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (each in Tab.entries) {
                if (each != Tab.CONTROLLER || pad != null) Choice(stringResource(each.title), tab == each, { tab = each })
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (tab) {
                Tab.KEYBOARD -> for (group in GameKey.Group.entries) {
                    Group(
                        GameKey.all.filter {
                            it.group == group
                        }.map { GameAction.Key(it) },
                    )
                }

                Tab.MOUSE -> Group(
                    MouseButton.entries.map { GameAction.Mouse(it) } + GameAction.Wheel(up = true) + GameAction.Wheel(up = false),
                    words = true,
                )

                Tab.CONTROLLER -> Group(PadButton.entries.filter { pad != null && it.isOn(pad) }.map { GameAction.Pad(it) })
            }
        }
    }
}
