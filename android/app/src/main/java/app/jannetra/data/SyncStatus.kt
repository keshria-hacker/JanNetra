package app.jannetra.data

enum class RequestIssue {
    Unavailable, Network, Timeout, SecureConnection, Busy, Service, Access, Rejected, Incompatible, Photo
}

/** Only a refresh changes these results. Optional calls and local reads are independent. */
data class SyncStatus(
    val refreshing: Boolean = false,
    val feedIssue: RequestIssue? = null,
    val alertsIssue: RequestIssue? = null,
    val lastSuccessMs: Long? = null,
) {
    fun completed(feed: RequestIssue?, alerts: RequestIssue?, nowMs: Long) = SyncStatus(
        feedIssue = feed,
        alertsIssue = alerts,
        lastSuccessMs = if (feed == null && alerts == null) nowMs else lastSuccessMs,
    )
}

sealed interface SubmissionResult {
    data class Received(val reportId: Long) : SubmissionResult
    data class Failed(val issue: RequestIssue) : SubmissionResult
}
