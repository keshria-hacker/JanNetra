package app.jannetra.ui

import app.jannetra.data.Report
import app.jannetra.data.Status
import app.jannetra.data.Submission

// Search only the data already available to this device. Never send terms to the API.
private class ReportQuery(raw: String) {
    private val text = raw.trim()
    private val receipt = text.removePrefix("#").toLongOrNull()
    private val terms = text.split(Regex("\\s+")).filter(String::isNotEmpty)

    fun matches(id: Long, vararg fields: String): Boolean {
        if (text.isEmpty()) return true
        if (text.startsWith("#")) return receipt == id
        return receipt == id || terms.all { term -> fields.any { it.contains(term, ignoreCase = true) } }
    }
}

data class FeedFilter(
    val query: String = "",
    val top: Boolean = false,
    val city: String = "All",
    val type: String? = null,
    val status: Status? = null,
    val savedOnly: Boolean = false,
    val photosOnly: Boolean = false,
) {
    val count get() = listOf(top, type != null, status != null, savedOnly, photosOnly).count { it }

    fun select(rows: List<Report>, follow: Set<String>, saved: Set<String>,
               label: (String) -> String = { it }): List<Report> {
        val search = ReportQuery(query)
        val hits = rows.filter { r ->
            val cityOk = when (city) {
                "All" -> true
                "Following" -> r.city in follow
                else -> city == r.city
            }
            cityOk && (type == null || type == r.category) && (status == null || status == r.status) &&
                (!photosOnly || r.hasPhoto) && (!savedOnly || r.id.toString() in saved) &&
                (query.isBlank() || search.matches(r.id, r.city, r.category, r.title, r.body, r.office.orEmpty(),
                    label(r.city), label(r.category)))
        }
        return if (top) hits.sortedByDescending { it.confirmations } else hits
    }
}

internal enum class Visibility { Pending, Public, Hidden, Restricted }

internal val Submission.visibility get() = when {
    privateOnly -> Visibility.Restricted
    hidden == 0 -> Visibility.Public
    reviewed == 0 || appeal == 1 -> Visibility.Pending
    else -> Visibility.Hidden
}

internal fun List<Submission>.findReports(query: String, visibility: Visibility?,
                                          label: (String) -> String = { it }): List<Submission> {
    val search = ReportQuery(query)
    return filter { (visibility == null || visibility == it.visibility) &&
        (query.isBlank() || search.matches(it.id, it.city, it.category, label(it.city), label(it.category))) }
}

// Legacy alerts carry only text. A reference is a local filter, never authorization to fetch a report.
private val alertReference = Regex("""\breport #(\d+)\b""", RegexOption.IGNORE_CASE)
internal fun alertReceipt(message: String): Long? =
    alertReference.find(message)?.groupValues?.get(1)?.toLongOrNull()?.takeIf { it > 0 }

internal fun exactReceipt(query: String): Long? {
    val text = query.trim()
    if (!text.startsWith('#')) return null
    val digits = text.drop(1)
    return digits.takeIf { it.all(Char::isDigit) }?.toLongOrNull()?.takeIf { it in 1..9007199254740991L }
}
