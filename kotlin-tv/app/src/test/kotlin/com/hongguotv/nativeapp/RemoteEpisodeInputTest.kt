package com.hongguotv.nativeapp

import android.view.KeyEvent
import org.junit.Assert.*
import org.junit.Test

class RemoteEpisodeInputTest {
    @Test fun remoteAndNumpadDigitsComposeAnEpisode() {
        val input = RemoteEpisodeInput()
        input.append(RemoteEpisodeInput.digit(KeyEvent.KEYCODE_1)!!)
        input.append(RemoteEpisodeInput.digit(KeyEvent.KEYCODE_NUMPAD_2)!!)
        assertEquals(11, input.index(12))
        assertNull(input.index(11))
        assertNull(RemoteEpisodeInput.digit(KeyEvent.KEYCODE_A))
        input.clear()
        assertNull(input.index(12))
    }

    @Test fun invalidAndOverflowingInputNeverBecomesAnEpisode() {
        val input = RemoteEpisodeInput()
        input.append(0)
        assertNull(input.index(100))
        repeat(20) { input.append(9) }
        assertNull(input.index(Int.MAX_VALUE))
        assertEquals(10, input.digits.length)
        input.clear()
        repeat(9) { input.append(0) }
        input.append(1)
        input.append(2)
        assertNull(input.index(100))
        input.clear()
        input.append(1)
        assertEquals(0, input.index(100))
    }
}
