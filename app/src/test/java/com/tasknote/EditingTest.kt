package com.tasknote

import org.junit.Assert.*
import org.junit.Test

class ChecklistTest {
    @Test fun roundTripKeepsTrailingSpaces() {
        val items = listOf(CheckItem("milk "), CheckItem("eggs", true))
        val (text, parsed) = Checklist.parse(Checklist.compose("Shopping", items))
        assertEquals("Shopping", text)
        assertEquals(items, parsed)
    }

    @Test fun textAndItemsAreSeparated() {
        val (text, items) = Checklist.parse("Intro\nMore\n☐ a\n☑ b")
        assertEquals("Intro\nMore", text)
        assertEquals(listOf(CheckItem("a"), CheckItem("b", true)), items)
    }

    @Test fun noteWithoutItemsIsUntouched() {
        assertEquals("plain\ntext", Checklist.compose("plain\ntext", emptyList()))
    }

    @Test fun fromTextSkipsBlankLines() {
        assertEquals(listOf(CheckItem("a"), CheckItem("b")), Checklist.fromText("a\n\n  b  \n"))
    }

    @Test fun progressCountsDoneItems() {
        assertEquals(1 to 3, Checklist.progress("☑ a\n☐ b\n☐ c"))
        assertEquals(0 to 0, Checklist.progress(""))
    }
}

class UndoHistoryTest {
    @Test fun undoAndRedoWalkTheHistory() {
        val h = UndoHistory<String>()
        h.record("a"); h.record("b")           // current is now "c"
        assertEquals("b", h.undo("c"))
        assertEquals("a", h.undo("b"))
        assertNull(h.undo("a"))
        assertEquals("b", h.redo("a"))
        assertEquals("c", h.redo("b"))
        assertFalse(h.canRedo)
    }

    @Test fun typingInOneFieldMergesIntoOneStep() {
        val h = UndoHistory<String>()
        h.record("", "title", now = 0); h.record("a", "title", now = 300); h.record("ab", "title", now = 600)
        assertEquals("", h.undo("abc"))
        assertFalse(h.canUndo)
    }

    @Test fun pauseOrDifferentFieldStartsANewStep() {
        val h = UndoHistory<String>()
        h.record("", "title", now = 0)
        h.record("a", "title", now = 5_000)
        h.record("ab", "body", now = 5_100)
        assertEquals("ab", h.undo("abc"))
        assertEquals("a", h.undo("ab"))
        assertEquals("", h.undo("a"))
    }

    @Test fun anEditAfterUndoClearsRedo() {
        val h = UndoHistory<String>()
        h.record("a")
        h.undo("b")
        assertTrue(h.canRedo)
        h.record("a")
        assertFalse(h.canRedo)
    }
}

class QuickParseTest {
    private val now = 1_700_000_000_000L

    @Test fun readsDateTagsAndPriority() {
        val q = parseQuickTask("Buy milk tomorrow #home !!", now)
        assertEquals("Buy milk", q.title)
        assertEquals(listOf("home"), q.tags)
        assertEquals(2, q.priority)
        assertTrue(q.due!! > now)
    }

    @Test fun plainTextStaysAsTheTitle() {
        val q = parseQuickTask("  Call the bank  ", now)
        assertEquals("Call the bank", q.title)
        assertNull(q.due); assertNull(q.priority); assertTrue(q.tags.isEmpty())
    }

    @Test fun onlyKeywordsStillGivesATitle() {
        assertEquals("tomorrow", parseQuickTask("tomorrow", now).title)
    }

    @Test fun singleExclamationIsJustText() {
        assertEquals("Wow!", parseQuickTask("Wow!", now).title)
        assertEquals("Hi !", parseQuickTask("Hi !", now).title)
    }
}
