package com.letter.zeropwa

import com.letter.zeropwa.data.model.PwaItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PwaItemBackgroundKeepAliveTest {
    private fun sample() = PwaItem(
        id = 1,
        name = "Test",
        url = "https://example.com",
        startUrl = "https://example.com"
    )

    @Test
    fun backgroundKeepAliveDefaultsOff() {
        assertFalse(sample().enableBackgroundKeepAlive)
    }

    @Test
    fun copyPreservesBackgroundKeepAlive() {
        val enabled = sample().copy(enableBackgroundKeepAlive = true)
        assertTrue(enabled.enableBackgroundKeepAlive)
        assertTrue(enabled.copy(name = "Renamed").enableBackgroundKeepAlive)
    }
}
