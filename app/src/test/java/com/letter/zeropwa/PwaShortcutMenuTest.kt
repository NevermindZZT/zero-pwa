package com.letter.zeropwa

import com.letter.zeropwa.data.model.PwaItem
import com.letter.zeropwa.shortcut.PwaShortcutManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PwaShortcutMenuTest {

    private fun item(id: Long, joined: Boolean, lastOpened: Long) = PwaItem(
        id = id,
        name = "PWA$id",
        url = "https://pwa$id.example.com",
        startUrl = "https://pwa$id.example.com",
        isPinnedToShortcuts = joined,
        lastOpenedAt = lastOpened,
        createdAt = id
    )

    @Test
    fun disabledMenuExposesNothing() {
        val list = listOf(item(1, true, 10), item(2, true, 20))
        assertTrue(PwaShortcutManager.resolveShortcutItems(list, enabled = false).isEmpty())
    }

    @Test
    fun onlyJoinedAppsAreExposed() {
        val list = listOf(item(1, true, 10), item(2, false, 99), item(3, true, 50))
        val resolved = PwaShortcutManager.resolveShortcutItems(list, enabled = true)
        assertEquals(listOf(3L, 1L), resolved.map { it.id })
    }

    @Test
    fun noJoinedAppsMeansEmptyMenu() {
        val list = listOf(item(1, false, 10), item(2, false, 20))
        assertTrue(PwaShortcutManager.resolveShortcutItems(list, enabled = true).isEmpty())
    }
}
