package com.tala.tala

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** How often prices are checked for the negative-bubble alert while it is on. */
val NEGATIVE_BUBBLE_CHECK_INTERVAL = 15.minutes

/**
 * The first time strictly after [after] on the grid
 * `anchor + k * step` (k may be negative). Times are Unix milliseconds.
 */
fun nextOnGrid(after: Long, anchor: Long, step: Duration): Long {
    val stepMs = step.inWholeMilliseconds
    return anchor + (Math.floorDiv(after - anchor, stepMs) + 1) * stepMs
}

/** When the regular notification is due next, or null if it's off. */
fun nextRegularNotification(now: Long, interval: NotificationInterval, anchor: Long): Long? =
    interval.frequency?.let { nextOnGrid(now, anchor, it) }

/**
 * When the background check should run, and whether the regular notification is
 * due then (otherwise it's only a negative-bubble check).
 */
data class PriceCheck(val time: Long, val regular: Boolean)

/** The next background check. null = nothing is on, so nothing should be scheduled. */
fun nextPriceCheck(
    now: Long,
    interval: NotificationInterval,
    anchor: Long,
    negativeBubbleAlert: Boolean,
): PriceCheck? {
    val regular = nextRegularNotification(now, interval, anchor)
    val alert =
        if (negativeBubbleAlert) nextOnGrid(now, anchor, NEGATIVE_BUBBLE_CHECK_INTERVAL) else null
    return when {
        regular != null && (alert == null || alert >= regular) -> PriceCheck(regular, true)
        alert != null -> PriceCheck(alert, false)
        else -> null
    }
}
