package com.ddiary.insights

/**
 * Carry-forward of docs/specs/0007-insights.md §5 over slots counted back from now (index 0 is
 * the newest): an empty slot takes the own value of the next-earlier slot, else of the one
 * after it. Only own values are taken, so a carried value never carries on. Returns the filled
 * values by slot index (`null` stays empty); the input is not changed.
 */
internal fun <T : Any> carryForward(own: Array<T?>): Array<T?> {
    val filled = own.copyOf()
    for (slot in own.indices) {
        if (own[slot] == null) {
            filled[slot] = own.getOrNull(slot + 1) ?: own.getOrNull(slot + 2)
        }
    }
    return filled
}
