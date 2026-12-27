package app.jannetra

import app.jannetra.data.*
import app.jannetra.net.Net
import app.jannetra.net.ReportDto
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class PlacesTest {
    @Test fun skippingOnboardingDoesNotAssumeIndia() {
        assertEquals(NO_PLACE, UserPrefs().home)
        assertFalse(indianPlace(NO_PLACE))
        assertFalse(indianPlace("France (FR)"))
        assertTrue(indianPlace("India (IN)"))
        assertTrue(indianPlace("Delhi"))
    }

    @Test fun countryNamesAreLocalizedOnlyForDisplay() {
        assertEquals("FR", regionCode("France (FR)"))
        assertEquals("Germany (DE)", localRegion("Germany (DE)", Locale.ENGLISH))
        assertEquals("Deutschland (DE)", localRegion("Germany (DE)", Locale.GERMAN))
        assertEquals("Delhi", localRegion("Delhi", Locale.GERMAN))
        assertEquals("aland islands", searchKey("  Åland Islands "))
        assertEquals("भारत", searchKey("भारत"))
    }

    @Test fun suggestedCurrencyMustBeAvailable() {
        assertEquals("EUR", suggestedCurrency("France (FR)", listOf("USD","EUR")))
        assertNull(suggestedCurrency("France (FR)", listOf("USD")))
        assertNull(suggestedCurrency("Test (ZZ)", listOf("USD")))
        assertEquals("INR", suggestedCurrency("Kerala", emptyList()))
    }

    @Test fun wholeUnitsNeverChangeDecimalOrSignedAmounts() {
        assertEquals("123", wholeAmount("१२३"))
        assertEquals("456", wholeAmount("٤٥٦"))
        assertEquals("", wholeAmount(""))
        listOf("12.50","2,50","-3","1234567890","JPY 123","10 00").forEach { assertNull(wholeAmount(it)) }
    }

    @Test fun reportsRequireExplicitCurrencyForCountrySelections() {
        assertNull(suggestedCurrency(NO_PLACE, listOf("INR", "USD")))
        assertEquals("JPY 100", amountForReport(NO_PLACE, "100", "JPY"))
        assertEquals("EUR 240", amountForReport("France (FR)", "240", "EUR"))
        assertEquals("240", amountForReport("Delhi", "240", "INR"))
        assertEquals("", amountForReport("France (FR)", "", null))
        assertNull(amountForReport("France (FR)", "240", null))
        assertEquals("INR 240", displayAmount("240"))
        assertEquals("EUR 240", displayAmount("EUR 240"))
    }

    @Test fun readsBothLegacyAndNewResponseShapes() {
        val common = """{"id":1,"alias":"a","city":"France (FR)","category":"Other","whenText":"Today","title":"title","body":"body","amount":"""
        val old = Net.json.decodeFromString<ReportDto>(common + "\"45\"}")
        val recent = Net.json.decodeFromString<ReportDto>(common + """null,"reportedAmount":"EUR 45"}""")
        assertNull(old.reportedAmount)
        assertEquals("45", old.amount)
        assertNull(recent.amount)
        assertEquals("EUR 45", recent.reportedAmount)
    }
}
