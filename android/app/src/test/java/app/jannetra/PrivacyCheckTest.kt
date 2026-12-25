package app.jannetra

import app.jannetra.data.PrivacyCheck
import org.junit.Assert.*
import org.junit.Test

class PrivacyCheckTest {
    @Test fun flagsContactDetails() {
        listOf("Contact user@example.org", "0000 0000 0000", "000-000-0000", "१२३४५६७८९०").forEach {
            assertTrue(PrivacyCheck.containsContact(it))
        }
        assertFalse(PrivacyCheck.containsContact("Asked for 500 at the office last week."))
    }
}
