package app.jannetra.data

import java.text.Normalizer
import java.util.Currency
import java.util.Locale
import kotlinx.serialization.Serializable

const val NO_PLACE = "Other city"

@Serializable
data class Places(val regions: List<String>, val currencies: List<String>,
    val categories: List<String> = Categories, val whenOptions: List<String> = WhenOptions,
    val privateReports: Boolean = false)

private val suffix = Regex(""" \(([A-Z]{2})\)$""")
fun regionCode(place: String): String? = suffix.find(place)?.groupValues?.get(1)
fun indianPlace(place: String) = regionCode(place) == "IN" || (place in Cities && place != NO_PLACE)

fun localRegion(place: String, locale: Locale): String {
    val code = regionCode(place) ?: return place
    val name = Locale.Builder().setRegion(code).build().getDisplayCountry(locale)
    return if (name.isBlank() || name == code) place else "$name ($code)"
}

fun suggestedCurrency(place: String, supported: List<String>): String? {
    if (place == NO_PLACE) return null
    val code = regionCode(place) ?: return "INR"
    return runCatching { Currency.getInstance(Locale.Builder().setRegion(code).build())?.currencyCode }.getOrNull()
        ?.takeIf { it in supported }
}

fun amountForReport(place: String, digits: String, currency: String?): String? {
    if (digits.isBlank()) return ""
    if (!digits.matches(Regex("[0-9]{1,9}"))) return null
    if (regionCode(place) == null && place != NO_PLACE) return digits
    if (currency == null || !currency.matches(Regex("[A-Z]{3}"))) return null
    return "$currency $digits"
}

fun displayAmount(value: String) = if (value.all(Char::isDigit)) "INR $value" else value

private val accents = Regex("\\p{InCombiningDiacriticalMarks}+")
fun searchKey(text: String) = Normalizer.normalize(text.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
    .replace(accents, "")

// Preserve the value of localized whole numbers. Never turn "12.50" into "1250".
fun wholeAmount(input: String): String? {
    if (input.length > 9 || input.any { !it.isDigit() }) return null
    return input.map { it.digitToInt() }.joinToString("")
}
