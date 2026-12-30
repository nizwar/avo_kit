package com.avodroid.gamelink.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle

/** The host's colours, type and controls, so Game Link looks like a part of its app. */
interface GameLinkLook {
    val text: Color
    val textSecondary: Color
    val textTertiary: Color

    /** What is chosen or pressed, and the text on it. */
    val accent: Color
    val onAccent: Color

    /** Text on [selection]. */
    val accentText: Color
    val selection: Color
    val warning: Color

    /** Under everything: the pickers' ground, and a control's over the picture. */
    val ground: Color

    /** An opaque panel over the picture. */
    val panel: Color
    val card: Color
    val field: Color
    val hairline: Color

    val panelShape: Shape
    val cardShape: Shape
    val fieldShape: Shape

    val title: TextStyle
    val heading: TextStyle
    val body: TextStyle
    val small: TextStyle

    /** On a control; the size is the control's. */
    val cap: TextStyle

    enum class ButtonKind { PRIMARY, SECONDARY, DESTRUCTIVE }

    @Composable
    fun Button(text: String, onClick: () -> Unit, modifier: Modifier, kind: ButtonKind, enabled: Boolean)

    @Composable
    fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier)

    @Composable
    fun Slider(
        value: Float,
        onValueChange: (Float) -> Unit,
        range: ClosedFloatingPointRange<Float>,
        step: Float,
        label: String,
        valueText: String,
        modifier: Modifier,
    )

    @Composable
    fun TextField(value: String, onValueChange: (String) -> Unit, label: String, placeholder: String, modifier: Modifier)
}

internal val LocalGameLinkLook = staticCompositionLocalOf<GameLinkLook> { error("GameLink() provides the look") }
