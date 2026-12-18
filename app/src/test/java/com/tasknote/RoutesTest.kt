package com.tasknote

import org.junit.Assert.*
import org.junit.Test

class RoutesTest {
    @Test fun shortcutNamesMapToTabs() {
        assertEquals(Routes.TASKS, Routes.fromName("Tasks"))
        assertEquals(Routes.NOTES, Routes.fromName("Notes"))
        assertEquals(Routes.MATCHES, Routes.fromName("Call Break"))
        assertEquals(Routes.SETTINGS, Routes.fromName("Settings"))
    }

    @Test fun unknownOrMissingNameOpensHome() {
        assertEquals(Routes.HOME, Routes.fromName(null))
        assertEquals(Routes.HOME, Routes.fromName("nope"))
    }

    @Test fun detailRoutesCarryTheId() {
        assertEquals("task/7", Routes.task(7))
        assertEquals("note/0", Routes.note())
        assertEquals("match/12", Routes.match(12))
    }

    @Test fun everyTabIsATopLevelRouteAndDetailsAreNot() {
        assertEquals(5, Routes.tabs.size)
        assertTrue(Routes.fromName("Tasks") in Routes.tabs)
        assertFalse(Routes.TASK in Routes.tabs)
        assertFalse(Routes.STATS in Routes.tabs)
    }
}
