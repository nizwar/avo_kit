package com.avodroid.gamelink

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** What a button looks like, and where a finger is on it. */
enum class ControlShape(val token: String) {
    /** An oval when it is wider than high. */
    CIRCLE("circle"),
    RECTANGLE("rectangle"),
    PILL("pill"),
    DIAMOND("diamond"),

    /** Pointing up until it is turned. */
    TRIANGLE("triangle"),
    HEXAGON("hexagon"),
    ;

    /** What it says is written along it, so it turns with it; on the others it stays upright. */
    val turnsText: Boolean get() = this == RECTANGLE || this == PILL

    /** Its corners clockwise from the top, as shares of half its width and height; empty for the round ones and the rectangle. */
    val corners: List<Pair<Float, Float>>
        get() = when (this) {
            CIRCLE, RECTANGLE, PILL -> emptyList()
            DIAMOND -> listOf(0f to -1f, 1f to 0f, 0f to 1f, -1f to 0f)
            TRIANGLE -> listOf(0f to -1f, 1f to 1f, -1f to 1f)
            HEXAGON -> listOf(-0.5f to -1f, 0.5f to -1f, 1f to 0f, 0.5f to 1f, -0.5f to 1f, -1f to 0f)
        }

    /** Whether ([x], [y]) from its middle is on a [width] × [height] one, or within [slop] of it. */
    fun contains(x: Float, y: Float, width: Float, height: Float, slop: Float = 0f): Boolean {
        val halfWidth = width / 2
        val halfHeight = height / 2
        return when (this) {
            CIRCLE -> hypot(x / (halfWidth + slop), y / (halfHeight + slop)) <= 1f

            RECTANGLE -> abs(x) <= halfWidth + slop && abs(y) <= halfHeight + slop

            PILL -> {
                // The nearest point of the line through its middle.
                val round = minOf(halfWidth, halfHeight)
                val nearX = x.coerceIn(-(halfWidth - round), halfWidth - round)
                val nearY = y.coerceIn(-(halfHeight - round), halfHeight - round)
                hypot(x - nearX, y - nearY) <= round + slop
            }

            else -> {
                val points = corners.map { (cornerX, cornerY) -> cornerX * halfWidth to cornerY * halfHeight }
                points.indices.all { index ->
                    val (fromX, fromY) = points[index]
                    val (toX, toY) = points[(index + 1) % points.size]
                    val length = hypot(toX - fromX, toY - fromY)
                    // How far outside this side, all of them running clockwise.
                    length == 0f || ((toY - fromY) * (x - fromX) - (toX - fromX) * (y - fromY)) / length <= slop
                }
            }
        }
    }
}

/** ([x], [y]) turned by [degrees] clockwise on a screen, whose y points down. */
internal fun turned(x: Float, y: Float, degrees: Float): Pair<Float, Float> {
    if (degrees == 0f) return x to y
    val angle = Math.toRadians(degrees.toDouble())
    val cos = cos(angle).toFloat()
    val sin = sin(angle).toFloat()
    return x * cos - y * sin to x * sin + y * cos
}

/** The upright box around a [width] × [height] one turned by [degrees]. */
internal fun turnedSize(width: Float, height: Float, degrees: Float): Pair<Float, Float> {
    if (degrees == 0f) return width to height
    val angle = Math.toRadians(degrees.toDouble())
    val cos = abs(cos(angle)).toFloat()
    val sin = abs(sin(angle)).toFloat()
    return width * cos + height * sin to width * sin + height * cos
}
