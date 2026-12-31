package com.avodroid.gamelink

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Layouts as the JSON text a host keeps. Reading never throws: a layout or
 * control that makes no sense is left out, an action this version doesn't
 * know is dropped, and numbers land inside the editor's limits.
 */
object LayoutJson {
    private const val VERSION = 1

    fun write(layouts: List<GameLayout>): String =
        JSONObject().put("version", VERSION).put("layouts", JSONArray(layouts.map(::layout))).toString()

    fun read(text: String?): List<GameLayout> {
        if (text.isNullOrBlank()) return emptyList()
        val list = try {
            JSONObject(text).optJSONArray("layouts") ?: return emptyList()
        } catch (_: JSONException) {
            return emptyList()
        }
        return list.objects().mapNotNull(::layout).distinctBy { it.id }.take(GameLayout.MAX_LAYOUTS)
    }

    private fun layout(layout: GameLayout): JSONObject = JSONObject()
        .put("id", layout.id)
        .put("name", layout.name)
        .putOpt("pad", layout.pad?.token)
        .put(
            "motion",
            JSONObject()
                .put("use", layout.motion.use.token)
                .put("speed", layout.motion.speed.toDouble())
                .put("aimOnly", layout.motion.aimOnly)
                .put("keys", layout.motion.steerKeys.token),
        )
        .put("controls", JSONArray(layout.controls.map(::control)))

    private fun layout(json: JSONObject): GameLayout? {
        val id = json.optString("id").ifEmpty { return null }
        // A template's id can't be taken by a stored layout.
        if (id.startsWith(GameLayout.TEMPLATE_PREFIX)) return null
        val motion = json.optJSONObject("motion") ?: JSONObject()
        return GameLayout(
            id = id,
            name = json.optString("name"),
            pad = PadKind.entries.firstOrNull { it.token == json.optString("pad") },
            controls = json.optJSONArray("controls")?.objects()?.mapNotNull(::control).orEmpty(),
            motion = GameMotion(
                use = GameMotion.Use.entries.firstOrNull { it.token == motion.optString("use") } ?: GameMotion.Use.OFF,
                speed = motion.float("speed", 1f),
                aimOnly = motion.optBoolean("aimOnly"),
                steerKeys = Directions.entries.firstOrNull { it.token == motion.optString("keys") } ?: Directions.WASD,
            ),
        ).sanitized()
    }

    private fun control(control: GameControl): JSONObject {
        val json = JSONObject()
            .put("id", control.id)
            .put("type", control.type.token)
            .put("x", control.x.toDouble())
            .put("y", control.y.toDouble())
            .put("width", control.width.toDouble())
            .put("height", control.height.toDouble())
            .put("opacity", control.opacity.toDouble())
        if (control.label.isNotEmpty()) json.put("label", control.label)
        if (control.shape != ControlShape.CIRCLE) json.put("shape", control.shape.token)
        if (control.rotation != 0f) json.put("rotation", control.rotation.toDouble())
        when (control.type) {
            GameControl.Type.BUTTON -> json.put("actions", JSONArray(control.actions.map { it.token })).put("hold", control.hold)

            GameControl.Type.STICK, GameControl.Type.DPAD ->
                json.put("directions", control.directions.token).put("speed", control.speed.toDouble())

            GameControl.Type.MOUSE_AREA -> json.put("speed", control.speed.toDouble()).put("tapClicks", control.tapClicks)

            GameControl.Type.TOUCHPAD -> Unit
        }
        return json
    }

    private fun control(json: JSONObject): GameControl? {
        val type = GameControl.Type.entries.firstOrNull { it.token == json.optString("type") } ?: return null
        val width = json.float("width", GameControl.sizes(type).start)
        val actions = json.optJSONArray("actions")
        return GameControl(
            id = json.optString("id").ifEmpty { GameControl.newId() },
            type = type,
            x = json.float("x", 0.5f),
            y = json.float("y", 0.5f),
            width = width,
            height = json.float("height", width),
            label = json.optString("label"),
            opacity = json.float("opacity", GameControl.DEFAULT_OPACITY),
            shape = ControlShape.entries.firstOrNull { it.token == json.optString("shape") } ?: ControlShape.CIRCLE,
            rotation = json.float("rotation", 0f),
            actions = if (actions ==
                null
            ) {
                emptyList()
            } else {
                (0 until actions.length()).mapNotNull { GameAction.parse(actions.optString(it)) }
            },
            hold = json.optBoolean("hold"),
            directions = Directions.entries.firstOrNull { it.token == json.optString("directions") } ?: Directions.WASD,
            speed = json.float("speed", GameControl.defaultSpeed(type)),
            tapClicks = json.optBoolean("tapClicks", true),
        )
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull(::optJSONObject)

    private fun JSONObject.float(name: String, default: Float): Float = optDouble(name, default.toDouble()).toFloat()
}
