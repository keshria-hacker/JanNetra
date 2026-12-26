package app.jannetra.data

import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.util.Base64

@Serializable
data class Notice(val text: String, val createdAt: Long = 0)

data class InboxItem(val key: String, val notice: Notice)

// The current and previous API return timestamps, without exposing global alert IDs.
// Distinguish identical notices within one millisecond. Only fingerprints go into preferences.
fun inboxItems(notices: List<Notice>): List<InboxItem> {
    val digest = MessageDigest.getInstance("SHA-256")
    val counts = mutableMapOf<Notice, Int>()
    return notices.asReversed().map { notice ->
        val occurrence = counts.getOrDefault(notice, 0)
        counts[notice] = occurrence + 1
        val input = "${notice.createdAt}:$occurrence:${notice.text}"
        InboxItem(Base64.getEncoder().encodeToString(digest.digest(input.toByteArray())), notice)
    }.asReversed()
}

fun readMarkers(current: Set<String>, items: List<InboxItem>, targets: Set<String>, read: Boolean): Set<String> {
    val loaded = items.mapTo(mutableSetOf()) { it.key }
    val updated = if (read) current + targets else current - targets
    return updated.intersect(loaded)
}
