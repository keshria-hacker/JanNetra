package app.jannetra.data

import kotlinx.serialization.Serializable

@Serializable
data class Submission(val id: Long, val city: String, val category: String, val status: Int, val hidden: Int, val reviewed: Int,
    val reason: String? = null, val appeal: Int = -1, val revision: Long = -1, val privateOnly: Boolean = false) {
    // Servers before 0.4.3 omit appeal metadata. Never offer unsupported actions.
    val canAppeal get() = !privateOnly && hidden == 1 && reviewed == 1 && appeal == 0 && revision >= 0
}

@Serializable
data class Tally(val name: String, val n: Int)

@Serializable
data class PublicStats(val total: Int, val verified: Int, val actionTaken: Int, val cities: List<Tally>,
    val categories: List<Tally>, val offices: List<Tally>)

enum class Status { InReview, Verified, SentToAuthority, ActionTaken }

val Categories = listOf("Police", "Traffic", "Ration (PDS)", "Government office", "Hospital", "School", "Other")
val Cities = listOf("Delhi", "Mumbai", "Bengaluru", "Bhopal", "Kerala", "Other city")
val WhenOptions = listOf("Just now", "Today", "This week")

data class Comment(val alias: String, val text: String)

data class Report(
    val id: Long,
    val alias: String,
    val city: String,
    val category: String,
    val whenText: String,
    val title: String,
    val body: String,
    val status: Status = Status.InReview,
    val confirmations: Int = 0,
    val comments: List<Comment> = emptyList(),
    val office: String? = null,
    val amount: String? = null,
    val hasPhoto: Boolean = false,
    val mine: Boolean = false,
    val commentsOpen: Boolean = true,
    val officialResponse: String? = null,
    val commentCount: Int = comments.size,
    val photoUrl: String? = null,
    val evidenceHash: String? = null,
    val confirmedByMe: Boolean = false,
    val createdAt: Long = 0,
)

data class NewReport(
    val alias: String,
    val city: String,
    val category: String,
    val whenText: String,
    val body: String,
    val office: String,
    val amount: String,
    val photoPath: String?,
    val evidenceHash: String?,
    val commentsOpen: Boolean,
    val freshAlias: Boolean = true,
    val privateOnly: Boolean = false,
) {
    val hasPhoto get() = photoPath != null
}
