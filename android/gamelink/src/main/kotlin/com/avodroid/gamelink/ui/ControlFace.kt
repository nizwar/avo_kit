package com.avodroid.gamelink.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.avodroid.gamelink.ControlShape
import com.avodroid.gamelink.GameControl
import com.avodroid.gamelink.GameControl.Type
import com.avodroid.gamelink.GameEngine
import com.avodroid.gamelink.GameLayout
import com.avodroid.gamelink.PadKind
import com.avodroid.gamelink.cap
import com.avodroid.gamelink.name
import com.avodroid.gamelink.turnedSize
import kotlin.math.min

/**
 * How a control looks over the picture, filling its box of [width] × [height],
 * turned about its middle. [pressed] and [push] are read while drawing, so a
 * finger redraws only this. On a joystick there is no picture to leave free:
 * there it is [solid].
 */
@Composable
internal fun ControlFace(
    control: GameControl,
    pad: PadKind?,
    width: Dp,
    height: Dp,
    pressed: () -> Boolean = { false },
    push: () -> Pair<Float, Float> = { 0f to 0f },
    solid: Boolean = false,
) {
    val look = LocalGameLinkLook.current
    val context = LocalContext.current
    val text = if (control.type.isArea) control.name(context, pad) else control.cap(pad)
    Box(
        Modifier
            .fillMaxSize()
            // A pressed one shows clearly however faint it is at rest.
            .graphicsLayer {
                val opacity = if (solid) (1f + control.opacity) / 2 else control.opacity
                alpha = if (pressed()) maxOf(opacity, 0.85f) else opacity
                rotationZ = control.rotation
            }
            .drawBehind { face(control, look, pressed(), push(), solid) },
        contentAlignment = if (control.type.isArea) Alignment.BottomCenter else Alignment.Center,
    ) {
        if (control.type != Type.BUTTON && !control.type.isArea) return@Box
        val upright = Modifier.graphicsLayer {
            rotationZ = control.capTurn
            // A triangle's middle is nearer its base.
            if (control.shape == ControlShape.TRIANGLE) translationY = height.toPx() * TRIANGLE_MIDDLE
        }
        if (text in SYMBOLS) {
            Canvas(upright.fillMaxSize()) { symbol(text, if (pressed()) look.onAccent else look.text) }
            return@Box
        }
        // The cap fits the control whatever the phone's text size: a bigger one is a bigger control.
        val size = if (control.type.isArea) 12.dp else capSize(text, control, width, height)
        BasicText(
            text,
            upright,
            style = look.cap.copy(fontSize = with(LocalDensity.current) { size.toSp() }, textAlign = TextAlign.Center),
            color = ColorProducer { if (pressed() && !control.type.isArea) look.onAccent else look.text },
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** The turn that leaves what a button says readable: along the shape, or upright. */
internal val GameControl.capTurn: Float
    get() = when {
        !shape.turnsText -> -rotation

        // Never upside down.
        rotation > 90f || rotation <= -90f -> 180f

        else -> 0f
    }

private const val TRIANGLE_MIDDLE = 0.14f

/** The text size at which [text], as wide as the host's font makes it, stays clear of the control's edge. */
@Composable
private fun capSize(text: String, control: GameControl, width: Dp, height: Dp): Dp {
    val style = LocalGameLinkLook.current.cap.copy(fontSize = 100.sp)
    val measurer = rememberTextMeasurer()
    val sizes = remember(text, style) {
        measurer.measure(text, style, maxLines = 1, softWrap = false, density = Density(1f)).size.width /
            100f
    }
    // Upright text on a turned one has the width that is there across the screen.
    val (across, down) = if (control.shape.turnsText) {
        width to height
    } else {
        turnedSize(width.value, height.value, control.rotation).let { (across, down) -> minOf(across, width.value * 1.2f).dp to down.dp }
    }
    val room = when (control.shape) {
        ControlShape.TRIANGLE -> 0.46f
        ControlShape.DIAMOND -> 0.56f
        else -> 0.72f
    }
    return minOf(minOf(across, down) * (if (room < 0.72f) 0.3f else 0.36f), across * room / sizes.coerceAtLeast(0.1f))
}

/** PlayStation's four, drawn: as text they come from another font, thin beside the other caps. */
private val SYMBOLS = setOf("✕", "○", "□", "△")

private fun DrawScope.symbol(name: String, color: Color) {
    val reach = size.minDimension * 0.17f
    val line = Stroke(size.minDimension * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (name) {
        "○" -> drawCircle(color, reach * 1.08f, style = line)

        "□" -> drawRect(color, center - Offset(reach, reach) * 0.95f, Size(reach, reach) * 1.9f, style = line)

        "△" -> drawPath(
            Path().apply {
                moveTo(center.x, center.y - reach * 1.2f)
                lineTo(center.x + reach * 1.12f, center.y + reach * 0.75f)
                lineTo(center.x - reach * 1.12f, center.y + reach * 0.75f)
                close()
            },
            color,
            style = line,
        )

        else -> for (side in listOf(-1f, 1f)) {
            val to = Offset(reach * side, reach)
            drawLine(color, center - to, center + to, line.width, StrokeCap.Round)
        }
    }
}

/** The outline of a button of [shape] over [size], its corners a little round, with [inset] left free all round. */
internal fun outline(shape: ControlShape, size: Size, inset: Float = 0f): Path = Path().apply {
    val box = Rect(inset, inset, size.width - inset, size.height - inset)
    val round = box.minDimension
    when (shape) {
        ControlShape.CIRCLE -> addOval(box)

        ControlShape.RECTANGLE -> addRoundRect(RoundRect(box, CornerRadius(round * 0.2f)))

        ControlShape.PILL -> addRoundRect(RoundRect(box, CornerRadius(round / 2)))

        else -> {
            val corners = shape.corners.map { (x, y) -> box.center + Offset(x * box.width / 2, y * box.height / 2) }
            val radius = round * 0.14f
            corners.forEachIndexed { index, corner ->
                val before = corners[(index + corners.size - 1) % corners.size] - corner
                val after = corners[(index + 1) % corners.size] - corner
                val from = corner + before * (radius / before.getDistance()).coerceAtMost(0.5f)
                val to = corner + after * (radius / after.getDistance()).coerceAtMost(0.5f)
                if (index == 0) moveTo(from.x, from.y) else lineTo(from.x, from.y)
                quadraticTo(corner.x, corner.y, to.x, to.y)
            }
            close()
        }
    }
}

private fun DrawScope.face(control: GameControl, look: GameLinkLook, pressed: Boolean, push: Pair<Float, Float>, solid: Boolean) {
    val type = control.type

    // Darker than the picture under it, or lighter than the ground a joystick stands on.
    fun under(darkness: Float) = if (solid) look.text.copy(alpha = darkness * 0.2f) else look.ground.copy(alpha = darkness)
    val line = 1.5.dp.toPx()
    val radius = size.minDimension / 2
    when (type) {
        Type.BUTTON -> {
            val path = outline(control.shape, size, line)
            drawPath(path, if (pressed) look.accent else under(0.62f))
            drawPath(path, if (pressed) look.accent else look.text.copy(alpha = 0.55f), style = Stroke(line, join = StrokeJoin.Round))
        }

        Type.STICK -> {
            drawCircle(under(0.45f), radius - line)
            drawCircle(look.text.copy(alpha = 0.4f), radius - line, style = Stroke(line))
            val knob = radius * 0.42f
            val travel = radius * GameEngine.STICK_TRAVEL
            val at = center + Offset(push.first * travel, -push.second * travel)
            drawCircle(if (pressed) look.accent else look.text.copy(alpha = 0.75f), knob, at)
        }

        Type.DPAD -> {
            drawCircle(under(0.45f), radius - line)
            drawCircle(look.text.copy(alpha = 0.4f), radius - line, style = Stroke(line))
            val lit = { on: Boolean -> if (on) look.accent else look.text.copy(alpha = 0.75f) }
            arrow(Offset(0f, -1f), lit(push.second > 0))
            arrow(Offset(0f, 1f), lit(push.second < 0))
            arrow(Offset(-1f, 0f), lit(push.first < 0))
            arrow(Offset(1f, 0f), lit(push.first > 0))
        }

        Type.MOUSE_AREA, Type.TOUCHPAD -> {
            val corner = CornerRadius(min(16.dp.toPx(), radius))
            val inner = Size(size.width - line, size.height - line)
            if (type == Type.TOUCHPAD) drawRoundRect(under(0.55f), Offset(line / 2, line / 2), inner, corner)
            val edge = if (pressed) look.accent else look.text.copy(alpha = 0.55f)
            drawRoundRect(edge, Offset(line / 2, line / 2), inner, corner, style = Stroke(line))
        }
    }
}

/** An arrowhead of the D-pad, pointing along [to]. */
private fun DrawScope.arrow(to: Offset, color: Color) {
    val radius = size.minDimension / 2
    val tip = center + to * (radius * 0.82f)
    val base = center + to * (radius * 0.48f)
    val side = Offset(-to.y, to.x) * (radius * 0.24f)
    drawPath(
        Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(base.x + side.x, base.y + side.y)
            lineTo(base.x - side.x, base.y - side.y)
            close()
        },
        color,
    )
}

/** A layout in small, for its card. */
@Composable
internal fun LayoutPreview(layout: GameLayout, modifier: Modifier = Modifier) {
    val look = LocalGameLinkLook.current
    val controls = remember(layout) { layout.controls.sortedBy { if (it.type.isArea) 0 else 1 } }
    Canvas(modifier) {
        // As on a phone 780 × 360 dp.
        val scale = size.width / 780f
        val area = GameEngine.Area(0f, 0f, size.width, size.height)
        for (control in controls) {
            val rect = GameEngine.rect(control, area, scale)
            val at = Offset(rect.left, rect.top)
            val box = Size(rect.width, rect.height)
            if (control.type.isArea) {
                val corner = CornerRadius(5.dp.toPx())
                drawRoundRect(look.text.copy(alpha = if (control.type == Type.TOUCHPAD) 0.22f else 0.06f), at, box, corner)
                continue
            }
            val middle = at + Offset(rect.width / 2, rect.height / 2)
            if (control.type == Type.BUTTON) {
                rotate(control.rotation, middle) {
                    translate(at.x, at.y) { drawPath(outline(control.shape, box), look.accent.copy(alpha = 0.75f)) }
                }
            } else {
                drawCircle(look.text.copy(alpha = 0.18f), rect.width / 2, middle)
                drawCircle(look.text.copy(alpha = 0.8f), rect.width * 0.2f, middle)
            }
        }
    }
}
