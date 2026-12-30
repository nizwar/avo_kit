package com.avodroid.gamelink.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.avodroid.gamelink.Directions
import com.avodroid.gamelink.EditorState
import com.avodroid.gamelink.GameControl
import com.avodroid.gamelink.GameControl.Type
import com.avodroid.gamelink.GameEngine
import com.avodroid.gamelink.GameLayout
import com.avodroid.gamelink.GameLinkState
import com.avodroid.gamelink.GameMotion
import com.avodroid.gamelink.PadKind
import com.avodroid.gamelink.R
import com.avodroid.gamelink.name
import com.avodroid.gamelink.title
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The layout as it is played, to move and change: a drag moves a control, a
 * tap opens its panel on the other side of the screen. The bar, where it
 * covers the least of the layout, adds one, opens the layout's own panel, and
 * ends with Done or Cancel (asked again when something changed).
 */
@Composable
internal fun LayoutEditor(state: GameLinkState, editor: EditorState) {
    val look = LocalGameLinkLook.current
    var adding by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var barSize by remember { mutableStateOf(IntSize.Zero) }

    fun leave() = if (editor.changed) leaving = true else state.dropEditing()
    BackHandler {
        when {
            choosing -> choosing = false
            leaving -> leaving = false
            adding -> adding = false
            editor.settings -> editor.settings = false
            editor.selected != null -> editor.selected = null
            else -> leave()
        }
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .testTag(GameLinkTags.EDITOR)
            .background(look.ground.copy(alpha = 0.6f))
            .pointerInput(editor) {
                detectTapGestures {
                    editor.selected = null
                    editor.settings = false
                    adding = false
                }
            },
    ) {
        val area = playArea(constraints.maxWidth, constraints.maxHeight)
        val controls = editor.shown
        for (control in controls.sortedBy { if (it.type.isArea) 0 else 1 }) {
            key(control.id) {
                EditedControl(editor, control, area, onDrag = { dragging = it }, onSelect = {
                    adding = false
                    editor.settings = false
                    editor.selected = control.id
                })
            }
        }
        val control = editor.control
        val insets = Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
        when {
            // Out of the way while a control is moved.
            dragging -> Unit

            control != null -> {
                val left = control.x >= 0.5f
                Panel(
                    stringResource(control.type.title),
                    onClose = { editor.selected = null },
                    Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd).then(insets),
                ) { ControlPanel(editor, control, onChoose = { choosing = true }) }
            }

            editor.settings -> Panel(
                stringResource(R.string.gamelink_layout),
                onClose = { editor.settings = false },
                Modifier.align(Alignment.CenterStart).then(insets),
            ) { LayoutPanel(state, editor) }

            adding -> AddCard(editor, Modifier.align(Alignment.Center)) { adding = false }

            else -> Bar(
                Modifier
                    .align(barPlace(controls, area, LocalDensity.current.density, barSize))
                    .then(insets)
                    .padding(vertical = 8.dp)
                    .onSizeChanged { barSize = it },
                onCancel = ::leave,
                onLayout = { editor.settings = true },
                onAdd = { adding = true },
                onDone = state::finishEditing,
                hint = when {
                    controls.isEmpty() -> R.string.gamelink_edit_hint_empty
                    editor.changed -> null
                    else -> R.string.gamelink_edit_hint
                },
            )
        }
        if (choosing && control != null) KeyPicker(editor, control) { choosing = false }
        if (leaving) {
            Question(
                stringResource(R.string.gamelink_discard_question),
                stringResource(R.string.gamelink_discard),
                stringResource(R.string.gamelink_keep_editing),
                onYes = state::dropEditing,
                onNo = { leaving = false },
            )
        }
    }
}

/** The middle of the screen, or its top or bottom when the bar covers fewer controls there. */
private fun barPlace(controls: List<GameControl>, area: GameEngine.Area, density: Float, bar: IntSize): Alignment {
    val margin = 8 * density
    val places = listOf(
        Alignment.Center to area.top + (area.height - bar.height) / 2,
        Alignment.TopCenter to area.top + margin,
        Alignment.BottomCenter to area.top + area.height - bar.height - margin,
    )
    val left = area.left + (area.width - bar.width) / 2
    return places.minBy { (_, top) ->
        controls.count { control ->
            val rect = GameEngine.rect(control, area, density)
            !control.type.isArea && rect.left < left + bar.width && rect.left + rect.width > left &&
                rect.top < top + bar.height && rect.top + rect.height > top
        }
    }.first
}

@Composable
private fun EditedControl(
    editor: EditorState,
    control: GameControl,
    area: GameEngine.Area,
    onDrag: (Boolean) -> Unit,
    onSelect: () -> Unit,
) {
    val look = LocalGameLinkLook.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val rect = GameEngine.rect(control, area, density.density)
    val selected = editor.selected == control.id
    val shape = if (control.type.isArea) look.cardShape else CircleShape

    fun move(dx: Float, dy: Float) {
        if (area.width <= 0f || area.height <= 0f) return
        editor.change(control.id) {
            // From where it is now (several moves may come in one frame), which is always whole on the screen.
            val place = GameEngine.rect(it, area, density.density)
            val x = place.left + place.width / 2 + dx - area.left
            val y = place.top + place.height / 2 + dy - area.top
            val halfWidth = (place.width / 2).coerceAtMost(area.width / 2)
            val halfHeight = (place.height / 2).coerceAtMost(area.height / 2)
            it.copy(
                x = x.coerceIn(halfWidth, area.width - halfWidth) / area.width,
                y = y.coerceIn(halfHeight, area.height - halfHeight) / area.height,
            )
        }
    }
    val name = control.name(context, editor.draft.pad)
    val step = 16f * density.density
    val moves = listOf(
        CustomAccessibilityAction(stringResource(R.string.gamelink_move_left)) { move(-step, 0f).let { true } },
        CustomAccessibilityAction(stringResource(R.string.gamelink_move_right)) { move(step, 0f).let { true } },
        CustomAccessibilityAction(stringResource(R.string.gamelink_move_up)) { move(0f, -step).let { true } },
        CustomAccessibilityAction(stringResource(R.string.gamelink_move_down)) { move(0f, step).let { true } },
    )
    Box(
        Modifier
            .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
            .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
            .testTag(GameLinkTags.control(control.id))
            .then(if (selected) Modifier.border(2.dp, look.accent, shape) else Modifier)
            .semantics {
                contentDescription = name
                customActions = moves
                onClick {
                    onSelect()
                    true
                }
            }
            .pointerInput(control.id) { detectTapGestures { onSelect() } }
            .pointerInput(control.id, area) {
                detectDragGestures(
                    onDragStart = { onDrag(true) },
                    onDragEnd = { onDrag(false) },
                    onDragCancel = { onDrag(false) },
                ) { change, amount ->
                    change.consume()
                    move(amount.x, amount.y)
                }
            },
    ) {
        // Never too faint to find here.
        ControlFace(control.copy(opacity = control.opacity.coerceAtLeast(0.45f)), editor.draft.pad, with(density) { rect.width.toDp() })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Bar(
    modifier: Modifier,
    onCancel: () -> Unit,
    onLayout: () -> Unit,
    onAdd: () -> Unit,
    onDone: () -> Unit,
    /** What to do first, until something was done. */
    hint: Int?,
) {
    val look = LocalGameLinkLook.current
    Column(
        modifier
            .widthIn(max = 480.dp)
            .clip(look.panelShape)
            .background(look.panel)
            .border(1.dp, look.hairline, look.panelShape)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val plain = GameLinkLook.ButtonKind.SECONDARY
            look.Button(stringResource(R.string.gamelink_cancel), onCancel, Modifier.testTag(GameLinkTags.CANCEL), plain, true)
            look.Button(stringResource(R.string.gamelink_layout), onLayout, Modifier.testTag(GameLinkTags.LAYOUT), plain, true)
            look.Button(stringResource(R.string.gamelink_add), onAdd, Modifier.testTag(GameLinkTags.ADD), plain, true)
            look.Button(
                stringResource(R.string.gamelink_done),
                onDone,
                Modifier.testTag(GameLinkTags.DONE),
                GameLinkLook.ButtonKind.PRIMARY,
                true,
            )
        }
        if (hint != null) Label(stringResource(hint), look.small, look.textSecondary, align = TextAlign.Center)
    }
}

/** What can be added, in the middle of the screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCard(editor: EditorState, modifier: Modifier, onDone: () -> Unit) {
    val look = LocalGameLinkLook.current
    Column(
        modifier
            .widthIn(max = 380.dp)
            .clip(look.panelShape)
            .background(look.panel)
            .border(1.dp, look.hairline, look.panelShape)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Heading(stringResource(R.string.gamelink_add))
        if (!editor.canAdd) Label(stringResource(R.string.gamelink_add_full, GameLayout.MAX_CONTROLS), look.body, look.warning)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (type in Type.entries) {
                if (type == Type.TOUCHPAD && editor.draft.pad?.isPlayStation != true) continue
                look.Button(
                    stringResource(type.title),
                    {
                        editor.add(type)
                        onDone()
                    },
                    Modifier,
                    GameLinkLook.ButtonKind.SECONDARY,
                    editor.canAdd,
                )
            }
        }
        look.Button(
            stringResource(R.string.gamelink_cancel),
            onDone,
            Modifier.align(Alignment.End),
            GameLinkLook.ButtonKind.SECONDARY,
            true,
        )
    }
}

/** A panel at one side, over the controls there, as high as it needs and scrolling. */
@Composable
internal fun Panel(title: String, onClose: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val look = LocalGameLinkLook.current
    Column(
        modifier
            .imePadding()
            .padding(12.dp)
            .widthIn(max = 304.dp)
            .fillMaxWidth()
            .testTag(GameLinkTags.PANEL)
            .clip(look.panelShape)
            .background(look.panel)
            .border(1.dp, look.hairline, look.panelShape)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Heading(title, Modifier.weight(1f))
            look.Button(
                stringResource(R.string.gamelink_close),
                onClose,
                Modifier.testTag(GameLinkTags.CLOSE),
                GameLinkLook.ButtonKind.SECONDARY,
                true,
            )
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ControlPanel(editor: EditorState, control: GameControl, onChoose: () -> Unit) {
    val look = LocalGameLinkLook.current
    val context = LocalContext.current
    val pad = editor.draft.pad

    fun change(next: (GameControl) -> GameControl) = editor.change(control.id, next)
    when (control.type) {
        Type.BUTTON -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(stringResource(R.string.gamelink_presses), look.body, look.textSecondary)
                val names = control.actions.joinToString(" + ") { it.name(context, pad) }
                Label(names.ifEmpty { stringResource(R.string.gamelink_presses_nothing) }, look.body, look.text)
                look.Button(
                    stringResource(R.string.gamelink_presses_choose),
                    onChoose,
                    Modifier.testTag(GameLinkTags.KEYS),
                    GameLinkLook.ButtonKind.SECONDARY,
                    true,
                )
            }
            TextRow(
                stringResource(R.string.gamelink_label),
                control.label,
                GameControl.MAX_LABEL,
                control.copy(label = "").let { bare ->
                    bare.name(context, pad)
                },
            ) { text -> change { it.copy(label = text) } }
            SwitchRow(
                stringResource(R.string.gamelink_hold),
                control.hold,
                { on -> change { it.copy(hold = on) } },
                hint = stringResource(R.string.gamelink_hold_hint),
            )
        }

        Type.STICK, Type.DPAD -> Choices(stringResource(R.string.gamelink_controls)) {
            for (directions in Directions.choices(control.type, pad)) {
                Choice(stringResource(directions.title), control.directions == directions, { change { it.copy(directions = directions) } })
            }
        }

        Type.MOUSE_AREA -> SwitchRow(
            stringResource(R.string.gamelink_tap_clicks),
            control.tapClicks,
            { on -> change { it.copy(tapClicks = on) } },
        )

        Type.TOUCHPAD -> Unit
    }
    if (control.type == Type.MOUSE_AREA || (control.type == Type.STICK && control.directions == Directions.MOUSE)) {
        SpeedRow(control.speed, GameControl.speeds(control.type)) { speed -> change { it.copy(speed = speed) } }
    }
    val sizes = GameControl.sizes(control.type)
    if (control.type.isArea) {
        PercentRow(stringResource(R.string.gamelink_width), control.width, sizes) { width -> change { it.copy(width = width) } }
        PercentRow(stringResource(R.string.gamelink_height), control.height, sizes) { height -> change { it.copy(height = height) } }
    } else {
        SliderRow(stringResource(R.string.gamelink_size), control.width, sizes, 4f, "${control.width.roundToInt()}") { size ->
            change { it.copy(width = size, height = size) }
        }
    }
    // A mouse area isn't drawn while playing.
    if (control.type != Type.MOUSE_AREA) {
        PercentRow(stringResource(R.string.gamelink_opacity), control.opacity, GameControl.MIN_OPACITY..1f) { opacity ->
            change { it.copy(opacity = opacity) }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        look.Button(
            stringResource(R.string.gamelink_duplicate),
            { editor.duplicate(control.id) },
            Modifier,
            GameLinkLook.ButtonKind.SECONDARY,
            editor.canAdd,
        )
        look.Button(
            stringResource(R.string.gamelink_delete),
            { editor.remove(control.id) },
            Modifier,
            GameLinkLook.ButtonKind.DESTRUCTIVE,
            true,
        )
    }
}

@Composable
private fun LayoutPanel(state: GameLinkState, editor: EditorState) {
    val draft = editor.draft
    val motion = draft.motion
    TextRow(stringResource(R.string.gamelink_name), draft.name, GameLayout.MAX_NAME, "") { name -> editor.change { it.copy(name = name) } }
    Choices(
        stringResource(R.string.gamelink_controller),
        note = if (state.canShowPads) null else stringResource(R.string.gamelink_no_controller),
    ) {
        for (kind in listOf(null) + PadKind.entries) {
            Choice(
                stringResource(kind.title),
                draft.pad == kind,
                {
                    editor.change {
                        val sensors = it.motion.use == GameMotion.Use.CONTROLLER && kind?.isPlayStation != true
                        it.copy(pad = kind, motion = if (sensors) it.motion.copy(use = GameMotion.Use.OFF) else it.motion)
                    }
                },
                // The one it has stays chosen; another can't be tried on this computer.
                enabled = kind == null || state.canShowPads || draft.pad == kind,
            )
        }
    }
    val uses = GameMotion.Use.entries.filter { it != GameMotion.Use.CONTROLLER || draft.pad?.isPlayStation == true }
    Choices(
        stringResource(R.string.gamelink_motion),
        note = when {
            !state.can(GameMotion.Use.STEER) -> stringResource(R.string.gamelink_motion_none)
            !state.can(GameMotion.Use.LOOK) -> stringResource(R.string.gamelink_motion_missing)
            else -> null
        },
    ) {
        for (use in uses) {
            Choice(
                stringResource(use.title),
                motion.use == use,
                { editor.change { it.copy(motion = it.motion.copy(use = use)) } },
                enabled = state.can(use),
            )
        }
    }
    if (motion.use == GameMotion.Use.LOOK || motion.use == GameMotion.Use.STEER) {
        SpeedRow(motion.speed, GameMotion.SPEEDS) { speed -> editor.change { it.copy(motion = it.motion.copy(speed = speed)) } }
    }
    if (motion.use == GameMotion.Use.LOOK) {
        SwitchRow(
            stringResource(R.string.gamelink_aim_only),
            motion.aimOnly,
            { on -> editor.change { it.copy(motion = it.motion.copy(aimOnly = on)) } },
            hint = stringResource(R.string.gamelink_aim_only_hint),
        )
    }
    if (motion.use == GameMotion.Use.STEER && draft.pad == null) {
        Choices(stringResource(R.string.gamelink_steer_with)) {
            for (keys in listOf(Directions.WASD, Directions.ARROWS)) {
                Choice(
                    stringResource(keys.title),
                    motion.steerKeys == keys,
                    { editor.change { it.copy(motion = it.motion.copy(steerKeys = keys)) } },
                )
            }
        }
    }
}

@Composable
private fun TextRow(title: String, text: String, longest: Int, placeholder: String, onChange: (String) -> Unit) {
    val look = LocalGameLinkLook.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Label(title, look.body, look.textSecondary)
        look.TextField(text, { onChange(it.take(longest)) }, title, placeholder, Modifier.fillMaxWidth())
    }
}

@Composable
private fun SpeedRow(speed: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) = SliderRow(
    stringResource(R.string.gamelink_speed),
    speed,
    range,
    0.1f,
    stringResource(R.string.gamelink_times, String.format(Locale.getDefault(), "%.1f", speed)),
    onChange = onChange,
)

@Composable
private fun PercentRow(title: String, share: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) =
    SliderRow(title, share, range, 0.05f, stringResource(R.string.gamelink_percent, (share * 100).roundToInt()), onChange = onChange)

/** A question in the middle, over everything. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Question(text: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit) {
    val look = LocalGameLinkLook.current
    Box(
        Modifier.fillMaxSize().background(look.ground.copy(alpha = 0.6f)).pointerInput(Unit) { detectTapGestures { onNo() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(24.dp)
                .widthIn(max = 380.dp)
                .clip(look.panelShape)
                .background(look.panel)
                .border(1.dp, look.hairline, look.panelShape)
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Label(text, look.heading, look.text, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            FlowRow(
                Modifier.align(Alignment.End),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                look.Button(yes, onYes, Modifier, GameLinkLook.ButtonKind.DESTRUCTIVE, true)
                look.Button(no, onNo, Modifier, GameLinkLook.ButtonKind.PRIMARY, true)
            }
        }
    }
}
