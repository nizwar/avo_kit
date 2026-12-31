package com.avodroid.gamelink

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator

/**
 * The short vibration of a tapped control. Not the view's haptic feedback,
 * which stays silent when the phone's touch feedback is off: Game Link has a
 * switch of its own, and this counts as a game's vibration.
 */
internal class GameVibration(context: Context) {
    private val motor: Vibrator? = context.getSystemService(Vibrator::class.java)?.takeIf { it.hasVibrator() }
    private val click = VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
    private val tick = VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)

    /** The phone can vibrate; many tablets can't. */
    val works: Boolean get() = motor != null

    fun click() = play(click)

    /** Lighter than a click: a stick is all the way out. */
    fun tick() = play(tick)

    private fun play(effect: VibrationEffect) {
        val motor = motor ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            motor.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
        } else {
            @Suppress("DEPRECATION")
            motor.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
        }
    }
}
