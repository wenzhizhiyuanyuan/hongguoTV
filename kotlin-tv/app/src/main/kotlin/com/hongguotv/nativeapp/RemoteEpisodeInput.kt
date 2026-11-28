// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.view.KeyEvent

/** Bounded decimal input; invalid/overflowing numbers never reach an episode array. */
internal class RemoteEpisodeInput {
    var digits = ""
        private set
    private var overflow = false
    fun append(digit: Int) {
        require(digit in 0..9)
        if (digits.length < 10) digits += digit.toString() else overflow = true
    }
    fun index(count: Int): Int? = if (overflow) null else digits.toIntOrNull()?.takeIf { it in 1..count }?.minus(1)
    fun clear() { digits = ""; overflow = false }
    companion object {
        fun digit(key: Int): Int? = when (key) {
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> key - KeyEvent.KEYCODE_0
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> key - KeyEvent.KEYCODE_NUMPAD_0
            else -> null
        }
    }
}
