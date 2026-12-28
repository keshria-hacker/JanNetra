package app.jannetra.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The only thing the screens know about your backend.
 * FakeReportRepository (sample data) and net/ServerReportRepository (your server) both implement it.
 */
interface ReportRepository {
    val reports: StateFlow<List<Report>>
    val alerts: StateFlow<List<InboxItem>>
    val sync: StateFlow<SyncStatus>
    val sessionExpired: StateFlow<Boolean>
    suspend fun abandonExpiredSession(): Boolean
    suspend fun retrySession()
    val hasMore: StateFlow<Boolean>
    suspend fun history(): List<Submission>?
    suspend fun appeal(row: Submission): Boolean = false
    suspend fun withdraw(id: Long): Boolean
    suspend fun stats(): PublicStats?
    suspend fun refresh()
    suspend fun loadReport(id: Long): RequestIssue? =
        if (reports.value.any { it.id == id }) null else RequestIssue.Unavailable
    suspend fun loadMore(): RequestIssue?
    suspend fun loadComments(id: Long)
    fun forgetRetry() {}
    suspend fun create(n: NewReport): SubmissionResult
    suspend fun confirm(id: Long): Boolean
    suspend fun comment(id: Long, text: String, alias: String): Boolean
    suspend fun flag(id: Long): Boolean
    suspend fun deleteMine(): Boolean
    suspend fun deleteAccount(): Boolean
    /** The name the server gave this install, or null when there is no server. */
    suspend fun alias(): String?
    suspend fun newAlias(): String?
}

/** In-memory sample data so the app runs before any server exists. */
class FakeReportRepository : ReportRepository {
    private val state = MutableStateFlow(seed())
    override val reports: StateFlow<List<Report>> = state.asStateFlow()
    override val alerts: StateFlow<List<InboxItem>> = MutableStateFlow(
        inboxItems(listOf(
            Notice("Your report about the RTO clerk in Bhopal was sent to the authority."),
            Notice("61 people confirmed your report."),
        ))
    )
    override val sync = MutableStateFlow(SyncStatus())
    override val sessionExpired = MutableStateFlow(false)
    override suspend fun abandonExpiredSession() = false
    override suspend fun retrySession() {}

    override suspend fun refresh() {}
    override val hasMore = MutableStateFlow(false)
    override suspend fun history() = state.value.filter { it.mine }.map {
        Submission(it.id, it.city, it.category, it.status.ordinal, 0, 1)
    }
    override suspend fun withdraw(id: Long): Boolean {
        state.update { rows -> rows.filterNot { it.mine && it.id == id } }
        return true
    }
    override suspend fun stats(): PublicStats? = null
    override suspend fun loadMore(): RequestIssue? = null
    override suspend fun loadComments(id: Long) {}
    override suspend fun alias(): String? = null
    override suspend fun newAlias(): String? = null

    override suspend fun create(n: NewReport): SubmissionResult {
        if (n.privateOnly) return SubmissionResult.Failed(RequestIssue.Incompatible)
        val r = Report(
            id = System.currentTimeMillis(),
            alias = if (n.freshAlias) Alias.create() else n.alias, city = n.city, category = n.category, whenText = n.whenText,
            title = n.body.split('.', '!', '?', '\n').first().trim().take(90),
            body = n.body,
            office = n.office.ifBlank { null },
            amount = n.amount.ifBlank { null },
            hasPhoto = n.hasPhoto, mine = true, commentsOpen = n.commentsOpen,
            evidenceHash = n.evidenceHash, createdAt = System.currentTimeMillis(),
        )
        state.update { listOf(r) + it }
        return SubmissionResult.Received(r.id)
    }

    override suspend fun confirm(id: Long): Boolean {
        state.update { l -> l.map { if (it.id == id) it.copy(confirmations = it.confirmations + 1, confirmedByMe = true) else it } }
        return true
    }

    override suspend fun comment(id: Long, text: String, alias: String): Boolean {
        state.update { l ->
            l.map { if (it.id == id) it.copy(comments = it.comments + Comment(alias, text), commentCount = it.commentCount + 1) else it }
        }
        return true
    }

    override suspend fun flag(id: Long): Boolean = true
    override suspend fun deleteMine(): Boolean {
        state.update { l -> l.filterNot { it.mine } }
        return true
    }
    override suspend fun deleteAccount(): Boolean = deleteMine()

    private fun seed() = listOf(
        Report(1, "Steady Heron 412", "Delhi", "Police", "Today",
            "Traffic constable asking ₹500 at the CP roundabout",
            "Stopped for no reason and asked for cash to let me go. Badge 4782. He was doing the same to other cars.",
            Status.Verified, 38, listOf(
                Comment("Calm Ledger 207", "Same officer took ₹200 from me last week at the same spot."),
                Comment("Honest Sparrow 330", "The badge number matches what I saw."),
            ), hasPhoto = true),
        Report(2, "Calm Ledger 207", "Mumbai", "Ration (PDS)", "Today",
            "Ration dealer says stock hasn’t come, but a truck was loaded at night",
            "Dharavi colony has had no rice for three months. Saw sacks going into a truck behind the shop around 11 pm.",
            Status.InReview, 12, hasPhoto = true),
        Report(3, "Quiet Banyan 561", "Bhopal", "Government office", "This week",
            "RTO clerk asked ₹2,000 for a licence renewal that is free online",
            "Applied on the Sarathi portal. Counter 7 said the server was down and asked for cash instead.",
            Status.SentToAuthority, 61, listOf(Comment("Careful Lantern 719", "This happens at counter 7 every month. File the RTI.")),
            office = "RTO Bhopal, counter 7", amount = "2000", mine = true),
        Report(4, "Patient Compass 138", "Bengaluru", "Hospital", "This week",
            "Government hospital doctor sends patients to his private clinic",
            "Refused to examine my mother until tests were done at his clinic. Three other families said the same.",
            Status.ActionTaken, 94,
            officialResponse = "The doctor was served a notice. The OPD now displays that tests at the hospital are free."),
        Report(5, "Bright Monsoon 884", "Kerala", "Traffic", "This week",
            "Toll plaza charging ₹80 instead of ₹40, no receipt",
            "Cash lane only, no FASTag scan. Two weeks now. Video shows the collector pocketing the difference.",
            Status.Verified, 27, hasPhoto = true),
    )
}
