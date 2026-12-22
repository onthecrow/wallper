package com.onthecrow.wallper.starrynight.scene

import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Where the light on the paint's relief comes from, across the picture: x to the right, y up. It stays where it
 * is in the room, above and a little to the left, as the phone tilts under it; held as usual, about halfway up,
 * the phone has it where it is without a sensor ([RESTING_X], [RESTING_Y]).
 */
internal class TiltLight {
    var x = RESTING_X
        private set
    var y = RESTING_Y
        private set

    private var targetX = RESTING_X
    private var targetY = RESTING_Y

    /**
     * What the accelerometer says: the way up, in the device's axes, however long.
     * @param displayRotationDeg 0, 90, 180 or 270: how the screen is turned against the device.
     */
    fun onUp(deviceX: Float, deviceY: Float, deviceZ: Float, displayRotationDeg: Int) {
        val length = sqrt(deviceX * deviceX + deviceY * deviceY + deviceZ * deviceZ)
        if (length < 1e-3f) return
        // Device axes to screen axes, as SensorManager.remapCoordinateSystem does for each display rotation.
        val (screenX, screenY) = when (displayRotationDeg) {
            90 -> deviceY to -deviceX
            180 -> -deviceX to -deviceY
            270 -> -deviceY to deviceX
            else -> deviceX to deviceY
        }
        targetX = (RESTING_X + screenX / length * TILT_X).coerceIn(-LIMIT, LIMIT)
        targetY = (screenY / length * TILT_Y).coerceIn(-LIMIT, LIMIT)
    }

    /** Follows the tilt smoothly: a hand trembles, and a step shakes the phone. */
    fun advance(seconds: Float) {
        val part = 1 - exp(-seconds * RATE)
        x += (targetX - x) * part
        y += (targetY - y) * part
    }

    companion object {
        const val RESTING_X = -0.55f
        const val RESTING_Y = 0.6f
        private const val TILT_X = 1.7f

        /** Halfway up, at 45°, this gives [RESTING_Y]. */
        private const val TILT_Y = 0.85f
        private const val LIMIT = 1.2f

        /** How fast the light follows, a second. */
        private const val RATE = 3f
    }
}
