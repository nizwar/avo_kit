package com.avodroid.gamelink

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Game Link on one screen: which layout is played, picked or edited, and when
 * its [GameEngine] and the sensors run. The host opens and closes it, tells it
 * when something of its own is over the controls ([covered]), when the screen
 * goes ([inBackground]) and when the connection was lost or came back; every
 * one of those lets go of everything first. Main thread.
 *
 * As a [joystick] there is no picture behind the controls: the player looks
 * at the computer's screen, so the engine helps the thumbs find them, and the
 * joystick layouts come first.
 */
@Stable
class GameLinkState(
    private val context: Context,
    private val sink: GameLinkSink,
    private val sensors: GameSensors,
    private val store: GameLayoutStore,
    private val scope: CoroutineScope,
    private val density: Float,
    internal val now: () -> Long = SystemClock::uptimeMillis,
    val joystick: Boolean = false,
) {
    enum class Screen { PLAY, PICK, EDIT }

    /** Game Link shows. */
    var on by mutableStateOf(false)
        private set

    var screen by mutableStateOf(Screen.PLAY)
        private set

    /** The computer can show its games a controller. */
    var canShowPads by mutableStateOf(false)

    /** What is played; null until one is picked. */
    var layout by mutableStateOf<GameLayout?>(null)
        private set

    var own by mutableStateOf<List<GameLayout>>(emptyList())
        private set

    /** The built-in layouts, in the phone's language. */
    val templates: List<GameLayout> = GameTemplates.all.map { it.localized(context) }

    internal var engine by mutableStateOf<GameEngine?>(null)
        private set

    /** Counts what the engine did: what is drawn from it reads this. */
    internal var version by mutableIntStateOf(0)
        private set

    /** A frame has something to do ([GameEngine.needsTicks]). */
    internal var ticking by mutableStateOf(false)
        private set

    internal var editor by mutableStateOf<EditorState?>(null)
        private set

    /** Someone wanted another layout with [GameLayout.MAX_LAYOUTS] kept already. */
    internal var full by mutableStateOf(false)
        private set

    private val vibration = GameVibration(context)

    /** The phone has a motor: there is something to switch. */
    internal val canVibrate: Boolean get() = vibration.works

    /** A tapped control vibrates. */
    internal var vibrates by mutableStateOf(true)
        private set

    private var area = GameEngine.Area(0f, 0f, 0f, 0f)
    private var isCovered = false
    private var isInBackground = false

    init {
        scope.launch {
            var before = emptySet<String>()
            store.own.collect { layouts ->
                own = layouts
                val ids = layouts.map { it.id }.toSet()
                // Deleted (one not kept yet isn't): nothing is played then.
                val id = layout?.id
                if (id != null && id in before && id !in ids) {
                    use(null)
                    if (on && screen == Screen.PLAY) pick()
                }
                before = ids
            }
        }
        scope.launch { store.vibrates.collect { vibrates = it } }
    }

    // MARK: The host

    /** Starts with the layout last played on this computer, or with the choice of one. */
    fun open() {
        if (on) return
        on = true
        screen = Screen.PLAY
        scope.launch {
            val kept = store.own.first()
            own = kept
            val id = store.played.first()
            if (!on || layout != null || screen != Screen.PLAY) return@launch
            val last = (kept + templates).firstOrNull { it.id == id }
            if (last != null && canPlay(last)) use(last) else screen = Screen.PICK
            sync()
        }
    }

    fun close() {
        if (!on) return
        on = false
        editor = null
        full = false
        use(null)
        sync()
    }

    /** The host's menu or a message is over the controls. */
    fun covered(covered: Boolean) {
        isCovered = covered
        sync()
    }

    fun inBackground(away: Boolean) {
        isInBackground = away
        sync()
    }

    /** The connection went, and the computer let go of everything. */
    fun disconnected() {
        engine?.cancel()
        changed()
    }

    /** A new connection takes input now. */
    fun connected() {
        engine?.reconnected()
        changed()
    }

    fun pick() {
        if (!on) return
        screen = Screen.PICK
        sync()
    }

    // MARK: Picking

    fun canPlay(layout: GameLayout): Boolean = layout.pad == null || canShowPads

    fun play(layout: GameLayout) {
        if (!on || !canPlay(layout)) return
        full = false
        use(layout)
        screen = Screen.PLAY
        sync()
        scope.launch { store.setPlayed(layout.id) }
    }

    /** Back to what is played; with nothing picked, out of Game Link. */
    internal fun closePicker() {
        if (layout?.let(::canPlay) != true) return close()
        full = false
        screen = Screen.PLAY
        sync()
    }

    internal fun duplicate(layout: GameLayout) {
        if (isFull()) return
        val copy = layout.copyAs(copyName(layout.name))
        scope.launch { store.update { it + copy } }
    }

    internal fun delete(layout: GameLayout) {
        full = false
        scope.launch { store.update { kept -> kept.filter { it.id != layout.id } } }
    }

    internal fun rename(layout: GameLayout, name: String) {
        val next = name.trim().take(GameLayout.MAX_NAME)
        if (next.isEmpty() || layout.isTemplate) return
        fun List<GameLayout>.renamed() = map { if (it.id == layout.id) it.copy(name = next) else it }
        own = own.renamed()
        if (this.layout?.id == layout.id) this.layout?.let { use(it.copy(name = next)) }
        scope.launch { store.update { it.renamed() } }
    }

    private fun isFull(): Boolean {
        full = own.size >= GameLayout.MAX_LAYOUTS
        return full
    }

    /** "My Shooter", then "My Shooter 2". */
    private fun copyName(name: String): String {
        val taken = own.map { it.name }.toSet()
        return freeName(if (name in taken) name else context.getString(R.string.gamelink_copy_name, name))
    }

    /** [name], or with a number when one of the player's own has it. */
    private fun freeName(name: String): String {
        val taken = own.map { it.name }.toSet()
        val base = name.take(GameLayout.MAX_NAME - 3)
        return if (base !in taken) base else (2..GameLayout.MAX_LAYOUTS + 2).map { "$base $it" }.first { it !in taken }
    }

    /** Turning it on shows at once how it feels. */
    internal fun vibrate(on: Boolean) {
        vibrates = on
        if (on) vibration.click()
        scope.launch { store.setVibrates(on) }
    }

    // MARK: Editing

    /** Edits [target], what is played by default; a template as a copy of it, which is kept with Done. */
    fun edit(target: GameLayout? = layout) {
        if (!on) return
        if (target == null) return pick()
        if (target.isTemplate && isFull()) return pick()
        editor = EditorState(if (target.isTemplate) target.copyAs(copyName(target.name)) else target)
        screen = Screen.EDIT
        sync()
    }

    /** Whether another layout fits; says so when none does. */
    internal fun hasRoom(): Boolean = !isFull()

    /** What a new layout is called unless the player names it. */
    internal fun newName(): String = freeName(context.getString(R.string.gamelink_custom))

    /** Edits a layout with nothing on it yet; Done keeps it once it has a control. */
    internal fun create(name: String = newName()) {
        if (!on || isFull()) return
        editor = EditorState(GameLayout(GameControl.newId(), name.trim().take(GameLayout.MAX_NAME).ifEmpty { newName() }))
        screen = Screen.EDIT
        sync()
    }

    /** Keeps the edited layout and plays it. */
    internal fun finishEditing() {
        val edited = editor ?: return
        val result = edited.result()
        if (result.controls.isEmpty() && own.none { it.id == result.id }) return dropEditing()
        editor = null
        own = if (own.any { it.id == result.id }) own.map { if (it.id == result.id) result else it } else own + result
        scope.launch {
            store.update { kept ->
                if (kept.none { it.id == result.id }) return@update kept + result
                kept.map { if (it.id == result.id) result else it }
            }
        }
        if (canPlay(result)) {
            play(result)
        } else {
            screen = Screen.PICK
            sync()
        }
    }

    /** Leaves the editor and its changes. */
    internal fun dropEditing() {
        editor = null
        screen = if (layout?.let(::canPlay) == true) Screen.PLAY else Screen.PICK
        sync()
    }

    // MARK: Playing

    internal fun setArea(next: GameEngine.Area) {
        if (next == area) return
        area = next
        // Turned round: what the fingers held is somewhere else now.
        engine?.cancel()
        engine?.area = next
        changed()
    }

    internal fun down(id: Long, x: Float, y: Float, now: Long) {
        engine?.down(id, x, y, now)
        changed()
    }

    internal fun move(id: Long, x: Float, y: Float) {
        engine?.move(id, x, y)
        changed()
    }

    internal fun up(id: Long, now: Long) {
        engine?.up(id, now)
        changed()
    }

    internal fun cancel() {
        engine?.cancel()
        changed()
    }

    internal fun tick() {
        engine?.tick(now())
        changed()
    }

    /** TalkBack's double tap on a control. */
    internal fun tap(control: GameControl) {
        val engine = engine ?: return
        val rect = engine.rect(control)
        down(ACCESSIBILITY_FINGER, rect.left + rect.width / 2, rect.top + rect.height / 2, now())
        scope.launch {
            delay(GameEngine.PULSE_MS)
            up(ACCESSIBILITY_FINGER, now())
        }
    }

    private fun changed() {
        version++
        ticking = engine?.needsTicks == true
    }

    private fun use(next: GameLayout?) {
        val before = engine
        if (next == layout && before?.layout == next) return
        layout = next
        before?.stop(unplug = next?.pad == null || next.pad != before.layout.pad)
        engine = next?.let { played ->
            GameEngine(played, sink, density, eyesFree = joystick).also {
                it.area = area
                it.onPress = { if (vibrates) vibration.click() }
                it.onEdge = { if (vibrates) vibration.tick() }
            }
        }
        sync()
    }

    /** The engine and the sensors run while the controls are what the player touches. */
    private fun sync() {
        val engine = engine
        val motion = layout?.motion?.use ?: GameMotion.Use.OFF
        if (on && screen == Screen.PLAY && !isCovered && !isInBackground && engine != null) {
            engine.start()
            if (motion != GameMotion.Use.OFF && sensors.can(motion)) sensors.start(engine::motion) else sensors.stop()
        } else {
            sensors.stop()
            engine?.cancel()
        }
        changed()
    }

    internal fun can(use: GameMotion.Use): Boolean = sensors.can(use)

    private companion object {
        const val ACCESSIBILITY_FINGER = -1L
    }
}

/** A layout being edited. What [GameLayout.sanitized] would drop stays until Done, so another controller and back loses nothing. */
@Stable
internal class EditorState(private val original: GameLayout) {
    var draft by mutableStateOf(original)
        private set

    /** The control picked; its panel shows. */
    var selected by mutableStateOf<String?>(null)

    /** The layout's own panel shows: name, controller, motion. */
    var settings by mutableStateOf(false)

    val changed: Boolean get() = draft != original

    /** As it would be played. */
    val shown: List<GameControl> get() = draft.sanitized().controls

    val control: GameControl? get() = shown.firstOrNull { it.id == selected }

    val canAdd: Boolean get() = draft.controls.size < GameLayout.MAX_CONTROLS

    fun change(next: (GameLayout) -> GameLayout) {
        draft = next(draft)
    }

    fun change(id: String, next: (GameControl) -> GameControl) {
        draft = draft.copy(controls = draft.controls.map { if (it.id == id) next(it).clamped() else it })
    }

    fun add(type: GameControl.Type) {
        if (!canAdd) return
        val pad = draft.pad
        val size = when (type) {
            GameControl.Type.BUTTON -> 64f to 64f
            GameControl.Type.STICK, GameControl.Type.DPAD -> 148f to 148f
            GameControl.Type.MOUSE_AREA -> 0.5f to 0.8f
            GameControl.Type.TOUCHPAD -> 0.3f to 0.3f
        }
        val (x, y) = freePlace(type)
        val control = GameControl(
            GameControl.newId(),
            type,
            x,
            y,
            size.first,
            size.second,
            opacity = if (type == GameControl.Type.MOUSE_AREA) GameControl.MIN_OPACITY else GameControl.DEFAULT_OPACITY,
            actions = when {
                type != GameControl.Type.BUTTON -> emptyList()
                pad != null -> listOf(GameAction.Pad(PadButton.A))
                else -> listOf(GameAction.Key(GameKey.of("Space")))
            },
            directions = Directions.choices(type, pad).firstOrNull() ?: Directions.WASD,
        )
        draft = draft.copy(controls = draft.controls + control)
        settings = false
        selected = control.id
    }

    /** Where a thumb reaches and nothing is yet, so one added after another doesn't hide it; else the middle. */
    private fun freePlace(type: GameControl.Type): Pair<Float, Float> {
        val places = when (type) {
            GameControl.Type.BUTTON -> BUTTON_PLACES
            GameControl.Type.STICK, GameControl.Type.DPAD -> STICK_PLACES
            GameControl.Type.MOUSE_AREA, GameControl.Type.TOUCHPAD -> emptyList()
        }
        return places.firstOrNull { (x, y) ->
            shown.none { !it.type.isArea && abs(it.x - x) < reach(type, it.type, 0.10f) && abs(it.y - y) < reach(type, it.type, 0.20f) }
        } ?: (0.5f to 0.5f)
    }

    /** How near two controls may stand, as a share of the screen: [buttons] for two buttons, more with a stick. */
    private fun reach(a: GameControl.Type, b: GameControl.Type, buttons: Float): Float =
        buttons * (1 + listOf(a, b).count { it != GameControl.Type.BUTTON } * 0.6f)

    /** Another one like [id], a little to its side. */
    fun duplicate(id: String) {
        val control = draft.controls.firstOrNull { it.id == id } ?: return
        if (!canAdd) return
        val copy = control.copy(id = GameControl.newId(), x = if (control.x > 0.5f) control.x - 0.1f else control.x + 0.1f)
        draft = draft.copy(controls = draft.controls + copy)
        selected = copy.id
    }

    fun remove(id: String) {
        draft = draft.copy(controls = draft.controls.filter { it.id != id })
        selected = null
    }

    fun result(): GameLayout = draft.sanitized().let { if (it.name.isEmpty()) it.copy(name = original.name) else it }

    private companion object {
        val BUTTON_PLACES = listOf(
            0.88f to 0.74f, 0.76f to 0.84f, 0.76f to 0.58f, 0.88f to 0.48f, 0.64f to 0.74f, 0.64f to 0.50f,
            0.88f to 0.20f, 0.76f to 0.20f, 0.12f to 0.20f, 0.24f to 0.20f, 0.36f to 0.84f, 0.50f to 0.84f,
        )
        val STICK_PLACES = listOf(0.16f to 0.64f, 0.84f to 0.64f, 0.38f to 0.72f, 0.62f to 0.72f)
    }
}
