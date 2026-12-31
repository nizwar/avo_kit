package com.avodroid.gamelink.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.avodroid.gamelink.GameLayout
import com.avodroid.gamelink.GameLinkState
import com.avodroid.gamelink.GameTemplates
import com.avodroid.gamelink.R
import com.avodroid.gamelink.title

/** A card is at least as wide as its name's longest word, whatever the text size, and what stands beside the name. */
private val CardAround = 62.dp
private val CardName = 106.dp

private val JOYSTICKS = GameTemplates.joysticks.map { it.id }.toSet()

/** Every layout, the player's own first: a tap plays it. */
@Composable
internal fun LayoutPicker(state: GameLinkState) {
    val look = LocalGameLinkLook.current
    BackHandler { state.closePicker() }
    // The one whose card shows what can be done with it.
    var open by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<GameLayout?>(null) }
    val joysticks = state.templates.filter { it.id in JOYSTICKS }
    val keyboard = state.templates.filter { it.pad == null && it.id !in JOYSTICKS }
    val controllers = state.templates.filter { it.pad != null }
    Column(
        Modifier
            .fillMaxSize()
            .testTag(GameLinkTags.PICKER)
            .background(look.ground)
            .clickable(interactionSource = null, indication = null, onClick = { open = null })
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Label(stringResource(R.string.gamelink_layouts), look.title, look.text, Modifier.weight(1f).semantics { heading() })
            look.Button(
                "+ " + stringResource(R.string.gamelink_custom),
                { creating = state.hasRoom() },
                Modifier.testTag(GameLinkTags.CUSTOM),
                GameLinkLook.ButtonKind.SECONDARY,
                true,
            )
            look.Button(
                stringResource(R.string.gamelink_close),
                state::closePicker,
                Modifier.testTag(GameLinkTags.CLOSE),
                GameLinkLook.ButtonKind.SECONDARY,
                true,
            )
        }
        LazyVerticalGrid(
            GridCells.Adaptive(CardAround + CardName * LocalDensity.current.fontScale),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.full) note { stringResource(R.string.gamelink_full, GameLayout.MAX_LAYOUTS) }
            if (state.canVibrate) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    SwitchRow(
                        stringResource(R.string.gamelink_vibrate),
                        state.vibrates,
                        state::vibrate,
                        Modifier.testTag(GameLinkTags.VIBRATE),
                    )
                }
            }
            fun cards(layouts: List<GameLayout>) = items(layouts, key = { it.id }) { layout ->
                LayoutCard(state, layout, open == layout.id, onOpen = { open = if (it) layout.id else null }, onRename = {
                    open = null
                    renaming = layout
                })
            }
            if (state.own.isNotEmpty()) {
                section { stringResource(R.string.gamelink_layouts_mine) }
                cards(state.own)
            }
            val families = listOf(R.string.gamelink_layouts_joystick to joysticks, R.string.gamelink_layouts_keyboard to keyboard)
            for ((title, layouts) in if (state.joystick) families else families.reversed()) {
                section { stringResource(title) }
                cards(layouts)
            }
            section { stringResource(R.string.gamelink_layouts_controller) }
            if (!state.canShowPads) note { stringResource(R.string.gamelink_no_controller) }
            cards(controllers)
        }
    }
    if (creating) {
        NameCard(
            stringResource(R.string.gamelink_name_new),
            "",
            state.newName(),
            stringResource(R.string.gamelink_create),
            onName = {
                creating = false
                state.create(it)
            },
            onLeave = { creating = false },
        )
    }
    renaming?.let { layout ->
        NameCard(
            stringResource(R.string.gamelink_rename),
            layout.name,
            layout.name,
            stringResource(R.string.gamelink_save),
            onName = {
                renaming = null
                state.rename(layout, it)
            },
            onLeave = { renaming = null },
        )
    }
}

private fun LazyGridScope.section(text: @Composable () -> String) = item(span = { GridItemSpan(maxLineSpan) }) {
    Heading(text(), Modifier.padding(top = 8.dp))
}

private fun LazyGridScope.note(text: @Composable () -> String) = item(span = { GridItemSpan(maxLineSpan) }) {
    val look = LocalGameLinkLook.current
    Label(text(), look.body, look.warning)
}

@Composable
private fun LayoutCard(state: GameLinkState, layout: GameLayout, open: Boolean, onOpen: (Boolean) -> Unit, onRename: () -> Unit) {
    val look = LocalGameLinkLook.current
    val playable = state.canPlay(layout)
    val selected = state.layout?.id == layout.id
    val chosen = stringResource(R.string.gamelink_selected)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(look.cardShape)
            .background(if (selected) look.selection else look.card)
            .border(1.dp, if (selected) look.accent.copy(alpha = 0.6f) else look.hairline, look.cardShape)
            .testTag(GameLinkTags.card(layout.id))
            .clickable(enabled = playable && !open, role = Role.Button) { state.play(layout) }
            .semantics { if (selected) stateDescription = chosen },
    ) {
        if (open) {
            CardActions(state, layout, onOpen, onRename)
        } else {
            LayoutPreview(
                layout,
                Modifier.fillMaxWidth().aspectRatio(2.1f).alpha(if (playable) 1f else 0.35f).background(look.ground.copy(alpha = 0.5f)),
            )
        }
        Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Label(layout.name, look.body, if (playable) look.text else look.textTertiary, maxLines = 2)
                // The built-in ones stand under a heading that says it.
                if (!layout.isTemplate) {
                    val kind = if (layout.pad == null) R.string.gamelink_layouts_keyboard else layout.pad.title
                    Label(stringResource(kind), look.small, look.textTertiary, maxLines = 2)
                }
            }
            val more = stringResource(R.string.gamelink_more, layout.name)
            Box(
                Modifier
                    .size(44.dp)
                    .clip(look.fieldShape)
                    .testTag(GameLinkTags.more(layout.id))
                    .clickable(role = Role.Button) { onOpen(!open) }
                    .semantics { contentDescription = more },
                contentAlignment = Alignment.Center,
            ) {
                Label(if (open) "✕" else "⋯", look.heading, look.textSecondary, Modifier.semantics { }, align = TextAlign.Center)
            }
        }
    }
}

/** In place of the card's picture: edit, rename, duplicate, delete (asked again). */
@Composable
private fun CardActions(state: GameLinkState, layout: GameLayout, onOpen: (Boolean) -> Unit, onRename: () -> Unit) {
    val look = LocalGameLinkLook.current
    var asking by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().heightIn(min = 80.dp).padding(start = 10.dp, end = 10.dp, top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val wide = Modifier.fillMaxWidth()
        if (asking) {
            Label(stringResource(R.string.gamelink_delete_question, layout.name), look.body, look.text, Modifier.padding(4.dp))
            look.Button(stringResource(R.string.gamelink_delete), {
                onOpen(false)
                state.delete(layout)
            }, wide, GameLinkLook.ButtonKind.DESTRUCTIVE, true)
            look.Button(stringResource(R.string.gamelink_cancel), { asking = false }, wide, GameLinkLook.ButtonKind.SECONDARY, true)
            return@Column
        }
        look.Button(
            stringResource(if (layout.isTemplate) R.string.gamelink_edit_copy else R.string.gamelink_edit),
            {
                onOpen(false)
                state.edit(layout)
            },
            wide,
            GameLinkLook.ButtonKind.SECONDARY,
            true,
        )
        if (!layout.isTemplate) {
            look.Button(
                stringResource(R.string.gamelink_rename),
                onRename,
                wide.testTag(GameLinkTags.RENAME),
                GameLinkLook.ButtonKind.SECONDARY,
                true,
            )
            look.Button(stringResource(R.string.gamelink_duplicate), {
                onOpen(false)
                state.duplicate(layout)
            }, wide, GameLinkLook.ButtonKind.SECONDARY, true)
            look.Button(stringResource(R.string.gamelink_delete), { asking = true }, wide, GameLinkLook.ButtonKind.DESTRUCTIVE, true)
        }
    }
}
