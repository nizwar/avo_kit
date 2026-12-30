package com.avodroid.gamelink

/** What the engine sent, in order, and what the Mac holds after it. */
class RecordingSink : GameLinkSink {
    val log = mutableListOf<String>()
    val keys = mutableSetOf<String>()
    var buttons = 0
    var movedX = 0f
    var movedY = 0f
    var pad: PadState? = null
    val motions = mutableListOf<MotionSample>()
    var touches = PadTouch.NONE to PadTouch.NONE

    override fun key(key: GameKey, down: Boolean) {
        log += "${if (down) "+" else "-"}$key"
        check(if (down) keys.add(key.token) else keys.remove(key.token)) { "$key twice: $log" }
    }

    override fun mouse(dx: Float, dy: Float, buttons: Int) {
        if (buttons != this.buttons) log += "mouse:$buttons"
        this.buttons = buttons
        movedX += dx
        movedY += dy
    }

    override fun wheel(up: Boolean) {
        log += if (up) "wheel:up" else "wheel:down"
    }

    override fun pad(state: PadState) {
        check(state != pad) { "the same state twice" }
        pad = state
        log += "pad"
    }

    override fun padRemoved() {
        pad = null
        log += "unplugged"
    }

    override fun motion(sample: MotionSample) {
        motions += sample
    }

    override fun touchpad(first: PadTouch, second: PadTouch) {
        touches = first to second
    }

    override fun releaseAll() {
        log += "releaseAll"
    }
}
