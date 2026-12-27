package app.jannetra

import app.jannetra.data.*
import app.jannetra.net.Net
import org.junit.Assert.*
import org.junit.Test

class InboxTest {
    private val first = Notice("Report #4 is now public.", 10)
    private val second = Notice("Report #5 is hidden.", 11)

    @Test fun supportsOldAndCurrentServers() {
        val old = Net.json.decodeFromString<Notice>("""{"text":"Example"}""")
        assertEquals(0L, old.createdAt)
        val live = Net.json.decodeFromString<Notice>("""{"text":"Example","createdAt":1798273099559}""")
        assertEquals(1798273099559L, live.createdAt)
    }

    @Test fun duplicateRowsStayDistinctAndExistingKeysSurviveNewerArrivals() {
        val before = inboxItems(listOf(first, first))
        val after = inboxItems(listOf(second, first, first, first))
        assertEquals(before, after.takeLast(2))
        assertEquals(4, after.map { it.key }.distinct().size)
        assertFalse(after.any { it.key.contains("Report") })
    }

    @Test fun readAllDoesNotSwallowNewArrivals() {
        val items = inboxItems(listOf(second, first))
        val old = items.last().key
        assertEquals(setOf(old), readMarkers(setOf("expired"), items, setOf(old), true))
        assertEquals(emptySet<String>(), readMarkers(setOf(old), items, setOf(old), false))
    }

    @Test fun threadSelectionPreservesOtherReadMarkers() {
        val rows = inboxItems(listOf(second, first))
        val keys = rows.map { it.key }.toSet()
        assertEquals(keys, readMarkers(setOf(rows.first().key), rows, setOf(rows.last().key), true))
        assertEquals(setOf(rows.last().key), readMarkers(keys, rows, setOf(rows.first().key), false))
    }

    @Test fun lookupRequiresAnExplicitSafeReportNumber() {
        listOf("0", "42", "No #42", "#+42", "#0", "#-42", "#9007199254740992", "#", "#42 extra").forEach {
            assertNull(app.jannetra.ui.exactReceipt(it))
        }
        assertEquals(42L, app.jannetra.ui.exactReceipt(" #42 "))
        assertEquals(42L, app.jannetra.ui.exactReceipt("#४२"))
    }
}
