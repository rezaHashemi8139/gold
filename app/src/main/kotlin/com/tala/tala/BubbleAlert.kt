package com.tala.tala

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey

/** Remembers whether we already alerted for the current negative period. */
private val alertedKey = booleanPreferencesKey("negative_bubble_alerted")

data class BubbleDecision(val notify: Boolean, val alerted: Boolean)

/**
 * Decides whether to send the "bubble is negative" alert.
 *
 * Alerts once when the 18k bubble turns negative, stays quiet while it
 * remains negative, and re-arms once the bubble is back to positive.
 */
fun negativeBubbleDecision(bubble: Bubble, alreadyAlerted: Boolean) = BubbleDecision(
    notify = !bubble.isPositive && !alreadyAlerted,
    alerted = !bubble.isPositive,
)

/**
 * Forgets an earlier alert, so turning the alert back on while the bubble
 * is already negative sends it again.
 */
suspend fun resetNegativeBubbleAlert(context: Context) =
    context.store.write { it.remove(alertedKey) }

/** Called by the background check. */
suspend fun checkNegativeBubble(context: Context, prices: Prices) {
    val decision = negativeBubbleDecision(
        bubble = prices.bubble18,
        alreadyAlerted = context.store.read(alertedKey) ?: false,
    )
    if (decision.notify) showNegativeBubbleAlert(context, prices)
    context.store.write { it[alertedKey] = decision.alerted }
}
