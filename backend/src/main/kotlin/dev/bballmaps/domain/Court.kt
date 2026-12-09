package dev.bballmaps.domain

import kotlin.math.hypot

enum class ShotZone {
    RESTRICTED_AREA, PAINT, MIDRANGE, LEFT_CORNER_3, RIGHT_CORNER_3, ABOVE_BREAK_3, BACKCOURT
}

/**
 * Court geometry in feet, baseline at y = 0, looking at one basket.
 *
 * ESPN play coordinates put x at 0..50 across the court and measure y from about the
 * rim line (the hoop sits near ESPN (25, 1)), fitted against the stated distance of
 * 122 shots. Adding [ESPN_Y_OFFSET] moves y to feet from the baseline.
 */
object Court {
    const val WIDTH = 50.0
    const val HALF_LENGTH = 47.0
    const val HOOP_X = 25.0
    const val HOOP_Y = 5.25
    const val ESPN_Y_OFFSET = 4.25
    const val CORNER_THREE_MAX_Y = 14.2 // where the straight corner line meets the arc

    /** ESPN uses a large negative sentinel for plays without a location (free throws). */
    fun isValidEspn(x: Double, y: Double) = x > -100 && y > -100

    fun fromEspn(x: Double, y: Double): Pair<Double, Double> = x to (y + ESPN_Y_OFFSET)

    fun distanceFromHoop(x: Double, y: Double) = hypot(x - HOOP_X, y - HOOP_Y)

    fun zone(x: Double, y: Double, pointsAttempted: Int): ShotZone {
        if (y > HALF_LENGTH) return ShotZone.BACKCOURT
        if (pointsAttempted == 3) {
            if (y <= CORNER_THREE_MAX_Y) return if (x < HOOP_X) ShotZone.LEFT_CORNER_3 else ShotZone.RIGHT_CORNER_3
            return ShotZone.ABOVE_BREAK_3
        }
        if (distanceFromHoop(x, y) <= 4.0) return ShotZone.RESTRICTED_AREA
        if (x in 17.0..33.0 && y <= 19.0) return ShotZone.PAINT
        return ShotZone.MIDRANGE
    }
}
