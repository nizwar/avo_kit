package com.avodroid.gamelink.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.avodroid.gamelink.GameLayout
import com.avodroid.gamelink.R

@Composable
internal fun Label(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Start,
) = BasicText(text, modifier, style.copy(color = color, textAlign = align), maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier) {
    val look = LocalGameLinkLook.current
    Label(text, look.heading, look.text, modifier.semantics { heading() })
}

/** One of a few: a capsule that fills when chosen. */
@Composable
internal fun Choice(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val look = LocalGameLinkLook.current
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .heightIn(min = 44.dp)
            .widthIn(min = 44.dp)
            .clip(shape)
            .background(if (selected) look.selection else look.field)
            .border(1.dp, if (selected) look.accent.copy(alpha = 0.5f) else Color.Transparent, shape)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, look.body, if (selected) look.accentText else look.text, align = TextAlign.Center)
    }
}

/** A heading and its choices, on as many lines as they need. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Choices(title: String, note: String? = null, content: @Composable () -> Unit) {
    val look = LocalGameLinkLook.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(title, look.body, look.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        if (note != null) Label(note, look.small, look.textTertiary)
    }
}

/** A name, what it means, and a switch; the whole row switches. */
@Composable
internal fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, hint: String? = null) {
    val look = LocalGameLinkLook.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Label(title, look.body, look.text)
            if (hint != null) Label(hint, look.small, look.textTertiary)
        }
        look.Switch(checked, null, Modifier)
    }
}

/** A name, the value in words, and a slider. */
@Composable
internal fun SliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    text: String,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit,
) {
    val look = LocalGameLinkLook.current
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Label(title, look.body, look.text, Modifier.weight(1f))
            Label(text, look.body, look.textSecondary)
        }
        look.Slider(value, onChange, range, step, title, text, Modifier)
    }
}

/** A card in the middle, over everything; a tap beside it is [onLeave]. */
@Composable
internal fun MiddleCard(onLeave: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val look = LocalGameLinkLook.current
    Box(
        Modifier.fillMaxSize().background(look.ground.copy(alpha = 0.6f)).pointerInput(Unit) {
            detectTapGestures { onLeave() }
        }.imePadding(),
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
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.CardButtons(content: @Composable () -> Unit) = FlowRow(
    Modifier.align(Alignment.End),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) { content() }

/** Asks what a layout is called; [name] is what it is called now, [placeholder] what it gets with nothing written. */
@Composable
internal fun NameCard(title: String, name: String, placeholder: String, done: String, onName: (String) -> Unit, onLeave: () -> Unit) {
    val look = LocalGameLinkLook.current
    var text by remember { mutableStateOf(name) }
    BackHandler { onLeave() }
    MiddleCard(onLeave) {
        Heading(title)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            look.TextField(
                text,
                { text = it.take(GameLayout.MAX_NAME) },
                stringResource(R.string.gamelink_name),
                placeholder,
                Modifier.fillMaxWidth().testTag(GameLinkTags.NAME),
            )
            Label(stringResource(R.string.gamelink_name_hint), look.small, look.textTertiary)
        }
        CardButtons {
            look.Button(stringResource(R.string.gamelink_cancel), onLeave, Modifier, GameLinkLook.ButtonKind.SECONDARY, true)
            look.Button(
                done,
                { onName(text.trim().ifEmpty { placeholder }) },
                Modifier.testTag(GameLinkTags.NAME_DONE),
                GameLinkLook.ButtonKind.PRIMARY,
                true,
            )
        }
    }
}
