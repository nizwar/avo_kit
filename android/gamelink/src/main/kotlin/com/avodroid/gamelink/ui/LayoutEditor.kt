package com.avodroid.gamelink.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.avodroid.gamelink.ControlShape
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
import com.avodroid.gamelink.turned
import com.avodroid.gamelink.turnedSize
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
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
                EditedControl(editor, control, area, state.joystick, onDrag = { dragging = it }, onSelect = {
                    adding = false
                    editor.settings = false
                    editor.selected = control.id
                })
            }
        }
        val control = editor.control
        if (control != null) Handles(editor, control, area) { dragging = it }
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
    solid: Boolean,
    onDrag: (Boolean) -> Unit,
    onSelect: () -> Unit,
) {
    val look = LocalGameLinkLook.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val rect = GameEngine.rect(control, area, density.density)
    val selected = editor.selected == control.id

    fun move(dx: Float, dy: Float) {
        if (area.width <= 0f || area.height <= 0f) return
        editor.change(control.id) {
            // From where it is now (several moves may come in one frame), which is always whole on the screen as it is turned.
            val place = GameEngine.rect(it, area, density.density)
            val (width, height) = turnedSize(place.width, place.height, it.rotation)
            val x = place.left + place.width / 2 + dx - area.left
            val y = place.top + place.height / 2 + dy - area.top
            val halfWidth = (width / 2).coerceAtMost(area.width / 2)
            val halfHeight = (height / 2).coerceAtMost(area.height / 2)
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
            .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() }),
    ) {
        // Never too faint to find here.
        ControlFace(
            control.copy(opacity = control.opacity.coerceAtLeast(0.45f)),
            editor.draft.pad,
            with(density) { rect.width.toDp() },
            with(density) { rect.height.toDp() },
            solid = solid,
        )
        // What is touched is turned with it.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = control.rotation }
                .testTag(GameLinkTags.control(control.id))
                .drawBehind { if (selected) selection(control, look) }
                .semantics {
                    contentDescription = name
                    customActions = moves
                    onClick {
                        onSelect()
                        true
                    }
                }
                .pointerInput(control.id) { detectTapGestures { onSelect() } }
                .pointerInput(control.id, area, control.rotation) {
                    detectDragGestures(
                        onDragStart = { onDrag(true) },
                        onDragEnd = { onDrag(false) },
                        onDragCancel = { onDrag(false) },
                    ) { change, amount ->
                        change.consume()
                        val (x, y) = turned(amount.x, amount.y, control.rotation)
                        move(x, y)
                    }
                },
        )
    }
}

private fun DrawScope.selection(control: GameControl, look: GameLinkLook) {
    val line = Stroke(2.dp.toPx(), join = StrokeJoin.Round)
    if (control.type.isArea) {
        drawOutline(look.cardShape.createOutline(size, layoutDirection, this), look.accent, style = line)
    } else {
        drawPath(outline(control.shape, size, line.width / 2), look.accent, style = line)
    }
}

/** On the picked control: drag its corner to size it, and the one above it to turn it. */
@Composable
private fun Handles(editor: EditorState, control: GameControl, area: GameEngine.Area, onDrag: (Boolean) -> Unit) {
    val density = LocalDensity.current.density

    fun now() = editor.control ?: control

    fun middle(): Offset = GameEngine.rect(now(), area, density).let { Offset(it.left + it.width / 2, it.top + it.height / 2) }

    /** From its middle to the corner that sizes it, or to the handle that turns it, on the screen. */
    fun corner(): Offset = GameEngine.rect(now(), area, density)
        .let { turned(it.width / 2, it.height / 2, now().rotation) }.let { (x, y) -> Offset(x, y) }

    fun top(): Offset {
        val reach = GameEngine.rect(now(), area, density).height / 2 + HANDLE_AWAY_DP * density
        val (x, y) = turned(0f, -reach, now().rotation)
        // Below it when there is no room above.
        return if ((middle() + Offset(x, y)).y >= area.top) Offset(x, y) else Offset(-x, -y)
    }
    if (control.type.turns) {
        var from by remember(control.id) { mutableFloatStateOf(0f) }
        var angle by remember(control.id) { mutableFloatStateOf(0f) }
        Handle(middle() + top(), area, GameLinkTags.TURN, onDrag, { finger ->
            from = now().rotation
            angle = degrees(finger - middle())
        }, { finger ->
            editor.change(control.id) { it.copy(rotation = snapped(from + degrees(finger - middle()) - angle)) }
        }) { turnIcon(it) }
    }
    var grab by remember(control.id) { mutableStateOf(Offset.Zero) }
    Handle(middle() + corner(), area, GameLinkTags.SIZE, onDrag, { finger -> grab = finger - middle() - corner() }, { finger ->
        val to = finger - grab - middle()
        editor.change(control.id) {
            val (x, y) = turned(to.x, to.y, -it.rotation)
            // Past the middle is as small as it gets, not bigger again.
            it.sized(x.coerceAtLeast(0f) * 2, y.coerceAtLeast(0f) * 2, area, density)
        }
    }) { sizeIcon(it) }
}

/** [width] × [height] pixels as what this control keeps: shares for the areas, dp for the others, nearly as high as wide as just that. */
private fun GameControl.sized(width: Float, height: Float, area: GameEngine.Area, density: Float): GameControl = when {
    type.isArea -> copy(width = width / area.width, height = height / area.height)

    type != Type.BUTTON -> (maxOf(width, height) / density).roundToInt().toFloat().let { copy(width = it, height = it) }

    else -> {
        val across = (width / density).roundToInt().toFloat()
        val down = (height / density).roundToInt().toFloat()
        if (abs(across - down) <=
            SAME_DP
        ) {
            maxOf(across, down).let { copy(width = it, height = it) }
        } else {
            copy(width = across, height = down)
        }
    }
}

private fun degrees(to: Offset): Float = Math.toDegrees(atan2(to.y, to.x).toDouble()).toFloat()

/** Whole degrees, and exactly every 45 when it is near. */
private fun snapped(degrees: Float): Float {
    val eighth = (degrees / 45f).roundToInt() * 45f
    return GameControl.turn(if (abs(degrees - eighth) <= SNAP_DEGREES) eighth else degrees.roundToInt().toFloat())
}

private const val HANDLE_AWAY_DP = 30f
private const val SAME_DP = 3f
private const val SNAP_DEGREES = 4f

/** A round knob at [at], on the screen even when what it belongs to reaches past it; tells where the finger is. */
@Composable
private fun Handle(
    at: Offset,
    area: GameEngine.Area,
    tag: String,
    onDrag: (Boolean) -> Unit,
    onStart: (Offset) -> Unit,
    onMove: (Offset) -> Unit,
    icon: DrawScope.(Color) -> Unit,
) {
    val look = LocalGameLinkLook.current
    val half = with(LocalDensity.current) { 22.dp.toPx() }
    val place = Offset(
        at.x.coerceIn(area.left + half, maxOf(area.left + half, area.left + area.width - half)) - half,
        at.y.coerceIn(area.top + half, maxOf(area.top + half, area.top + area.height - half)) - half,
    )
    val current by rememberUpdatedState(place)
    val start by rememberUpdatedState(onStart)
    val move by rememberUpdatedState(onMove)
    Box(
        Modifier
            .offset { IntOffset(place.x.roundToInt(), place.y.roundToInt()) }
            .size(44.dp)
            .testTag(tag)
            .pointerInput(tag) {
                // From the first pixel on: a handle is only ever dragged.
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var finger = current + down.position
                    var dragged = false
                    start(finger)
                    drag(down.id) { change ->
                        if (!dragged) onDrag(true)
                        dragged = true
                        finger += change.positionChange()
                        change.consume()
                        move(finger)
                    }
                    if (dragged) onDrag(false)
                }
            }
            .drawBehind {
                drawCircle(look.panel, 14.dp.toPx())
                drawCircle(look.accent, 14.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                icon(look.text)
            },
    )
}

private fun DrawScope.sizeIcon(color: Color) {
    val line = 1.6.dp.toPx()
    val reach = 5.dp.toPx()
    drawLine(color, center - Offset(reach, reach), center + Offset(reach, reach), line, StrokeCap.Round)
    for (side in listOf(-1f, 1f)) {
        val tip = center + Offset(reach, reach) * side
        drawLine(color, tip, tip - Offset(reach * 0.95f, 0f) * side, line, StrokeCap.Round)
        drawLine(color, tip, tip - Offset(0f, reach * 0.95f) * side, line, StrokeCap.Round)
    }
}

private fun DrawScope.turnIcon(color: Color) {
    val line = 1.6.dp.toPx()
    val radius = 5.5.dp.toPx()
    drawArc(
        color,
        -40f,
        280f,
        false,
        center - Offset(radius, radius),
        Size(radius, radius) * 2f,
        style = Stroke(line, cap = StrokeCap.Round),
    )
    // The arrowhead where the arc begins, pointing back along it.
    val (x, y) = turned(radius, 0f, -40f)
    val tip = center + Offset(x, y)
    drawLine(color, tip, tip + Offset(-4.dp.toPx(), 0.4.dp.toPx()), line, StrokeCap.Round)
    drawLine(color, tip, tip + Offset(0.6.dp.toPx(), -4.dp.toPx()), line, StrokeCap.Round)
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
            ShapeChoices(control.shape) { shape -> change { it.copy(shape = shape) } }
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
        val size = maxOf(control.width, control.height)
        SliderRow(stringResource(R.string.gamelink_size), size, sizes, 4f, "${size.roundToInt()}") { next -> change { it.scaledTo(next) } }
        if (control.type == Type.BUTTON) {
            SliderRow(stringResource(R.string.gamelink_width), control.width, sizes, 4f, "${control.width.roundToInt()}") { width ->
                change { it.copy(width = width) }
            }
            SliderRow(stringResource(R.string.gamelink_height), control.height, sizes, 4f, "${control.height.roundToInt()}") { height ->
                change { it.copy(height = height) }
            }
        }
    }
    if (control.type.turns) {
        SliderRow(
            stringResource(R.string.gamelink_rotation),
            control.rotation,
            -180f..180f,
            5f,
            stringResource(R.string.gamelink_degrees, control.rotation.roundToInt()),
            Modifier.testTag(GameLinkTags.ROTATION),
        ) { rotation -> change { it.copy(rotation = rotation) } }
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

/** The shapes themselves to choose from. */
@Composable
private fun ShapeChoices(shape: ControlShape, onChange: (ControlShape) -> Unit) {
    val look = LocalGameLinkLook.current
    Choices(stringResource(R.string.gamelink_shape)) {
        for (each in ControlShape.entries) {
            val name = stringResource(each.title)
            val chosen = each == shape
            Box(
                Modifier
                    .size(44.dp)
                    .clip(look.fieldShape)
                    .background(if (chosen) look.selection else look.field)
                    .border(1.dp, if (chosen) look.accent.copy(alpha = 0.5f) else Color.Transparent, look.fieldShape)
                    .testTag(GameLinkTags.shape(each.token))
                    .selectable(chosen, role = Role.RadioButton) { onChange(each) }
                    .semantics { contentDescription = name }
                    .drawBehind {
                        // A wide one says better what these two are.
                        val height = if (each.turnsText) 15.dp.toPx() else 22.dp.toPx()
                        val box = Size(24.dp.toPx(), height)
                        translate((size.width - box.width) / 2, (size.height - box.height) / 2) {
                            drawPath(
                                outline(each, box),
                                if (chosen) look.accentText else look.text,
                                style = Stroke(1.8.dp.toPx(), join = StrokeJoin.Round),
                            )
                        }
                    },
            )
        }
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
@Composable
private fun Question(text: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit) {
    val look = LocalGameLinkLook.current
    MiddleCard(onNo) {
        Label(text, look.heading, look.text, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        CardButtons {
            look.Button(yes, onYes, Modifier, GameLinkLook.ButtonKind.DESTRUCTIVE, true)
            look.Button(no, onNo, Modifier, GameLinkLook.ButtonKind.PRIMARY, true)
        }
    }
}
