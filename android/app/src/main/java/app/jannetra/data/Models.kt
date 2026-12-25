package app.jannetra.data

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
) {
    val hasPhoto get() = photoPath != null
}
