package app.jannetra

import app.jannetra.data.*
import app.jannetra.ui.FeedFilter
import app.jannetra.ui.Visibility
import app.jannetra.ui.findReports
import app.jannetra.ui.alertReceipt
import org.junit.Assert.*
import org.junit.Test

class ReportSearchTest {
    private val first = Report(12, "Secret", "Delhi", "Hospital", "Today", "Desk", "Fee 123",
        status = Status.Verified, hasPhoto = true, office = "North Wing")
    private val second = first.copy(id = 123, city = "Mumbai", status = Status.InReview,
        confirmations = 10, hasPhoto = false)
    private val rows = listOf(first, second)
    private fun results(f: FeedFilter) = f.select(rows, setOf("Delhi"), setOf("12"))

    @Test fun localizedLabelsMatchWithoutChangingServerValues() {
        val label = { value: String -> if (value == "Hospital") "अस्पताल" else value }
        val query = FeedFilter(query = "अस्पताल Delhi")
        assertEquals(listOf(first), query.select(rows, emptySet(), emptySet(), label))
        val own = Submission(12, "Delhi", "Hospital", 0, 1, 0)
        assertEquals(listOf(own), listOf(own).findReports(query.query, null, label))
    }

    @Test fun numberIsExactWithHash() {
        assertEquals(listOf(second), results(FeedFilter(query = " #123 ")))
        assertEquals(listOf(first), results(FeedFilter(query = "#१२")))
        assertTrue(results(FeedFilter(query = "#")).isEmpty())
    }

    @Test fun termsCrossFieldsAndIgnoreCaseButExcludeAliases() {
        assertEquals(listOf(first), results(FeedFilter(query = "north  DELHI desk")))
        assertTrue(results(FeedFilter(query = "secret")).isEmpty())
    }

    @Test fun filtersIntersect() {
        val f = FeedFilter(city = "Following", savedOnly = true, photosOnly = true, status = Status.Verified)
        assertEquals(listOf(first), results(f))
        assertTrue(results(f.copy(status = Status.InReview)).isEmpty())
        assertTrue(results(f.copy(type = "School")).isEmpty())
        assertTrue(f.select(rows, setOf("Delhi"), emptySet()).isEmpty())
        assertEquals(3, f.count)
    }

    @Test fun topDoesNotChangeOriginalOrder() {
        assertEquals(listOf(second, first), results(FeedFilter(top = true)))
        assertEquals(listOf(first, second), results(FeedFilter()))
    }

    @Test fun privateHistoryUsesPublicationFlagsRatherThanStatus() {
        val pending = Submission(12, "Delhi", "Hospital", 0, 1, 0)
        val hidden = pending.copy(id = 13, reviewed = 1)
        val public = hidden.copy(id = 14, hidden = 0)
        val history = listOf(pending, hidden, public)
        assertEquals(listOf(hidden), history.findReports("delhi hospital", Visibility.Hidden))
        assertEquals(listOf(public), history.findReports("#14", null))
        assertEquals(listOf(pending), history.findReports("12", Visibility.Pending))
        assertTrue(history.findReports("#14", Visibility.Pending).isEmpty())
    }

    @Test fun alertsOnlyLinkExplicitReceiptNumbers() {
        assertEquals(42L, alertReceipt("Report #42 · Verified"))
        assertEquals(42L, alertReceipt("Someone commented on report #42."))
        assertNull(alertReceipt("10 people confirmed your report."))
        assertNull(alertReceipt("Report #42a"))
        assertNull(alertReceipt("Report #9999999999999999999999999"))
    }

    @Test fun maskingIsLocalAndRepeatable() {
        val input = "Call +91 (000) 000-0000 or test+1@example.org. Fee 500."
        val masked = PrivacyCheck.maskContact(input)
        assertEquals("Call [•••] or [•••]. Fee 500.", masked)
        assertEquals(masked, PrivacyCheck.maskContact(masked))
        assertEquals("नंबर [•••]", PrivacyCheck.maskContact("नंबर १२३४ ५६७८ ९०१२"))
        assertEquals("₹ 12345", PrivacyCheck.maskContact("₹ 12345"))
    }
}
