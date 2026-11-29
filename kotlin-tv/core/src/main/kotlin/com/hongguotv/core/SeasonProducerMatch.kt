// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.core

/** Names alone are supporting evidence, never a confirmed series identity. */
enum class SeasonProducerMatch { CONFIRMED, DIFFERENT, UNKNOWN }

fun seasonProducerMatch(expected: Producer?, actual: Producer?): SeasonProducerMatch = when {
    expected == null || actual == null || expected.id.isBlank() || actual.id.isBlank() -> SeasonProducerMatch.UNKNOWN
    expected.id == actual.id -> SeasonProducerMatch.CONFIRMED
    else -> SeasonProducerMatch.DIFFERENT
}
