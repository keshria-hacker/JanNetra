package app.jannetra.net

import android.content.Context
import app.jannetra.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

internal class ServerReportRepository(
    private val session: Session,
    private val baseUrl: String,
    private val api: Api = Net.api(baseUrl, session),
) : ReportRepository {
    constructor(ctx: Context, baseUrl: String) : this(Session(ctx, baseUrl), baseUrl)

    private val _reports = MutableStateFlow<List<Report>>(emptyList())
    private val _alerts = MutableStateFlow<List<InboxItem>>(emptyList())
    private val _sync = MutableStateFlow(SyncStatus())
    override val reports = _reports.asStateFlow()
    override val alerts = _alerts.asStateFlow()
    override val sync = _sync.asStateFlow()
    override val sessionExpired = session.expired

    override val hasMore = MutableStateFlow(false)
    private var cursor: Long? = null
        set(value) {
            field = value
            hasMore.value = value != null
        }
    private val pages = Mutex()
    private val refreshLock = Mutex()

    private fun ReportDto.toReport() = Report(
        id = id, alias = alias, city = city, category = category, whenText = whenText, title = title, body = body,
        status = Status.entries[status.coerceIn(0, 3)], confirmations = confirmations, comments = emptyList(),
        office = office, amount = reportedAmount ?: amount, hasPhoto = photoUrl != null, mine = mine, commentsOpen = commentsOpen,
        officialResponse = officialResponse, commentCount = commentCount,
        photoUrl = photoUrl?.let { baseUrl.trimEnd('/') + it }, evidenceHash = evidenceHash,
        confirmedByMe = confirmedByMe, createdAt = createdAt,
    )

    private suspend fun <T> call(block: suspend () -> T): T? = request(block).value

    private fun patch(id: Long, f: (Report) -> Report) = _reports.update { l -> l.map { if (it.id == id) f(it) else it } }

    override suspend fun refresh() {
        if (!refreshLock.tryLock()) return
        try {
            _sync.update { it.copy(refreshing = true) }
            // A cold launch needs one sign-up, even if the first request fails. Do not
            // make feed and alerts independently wait through the same sign-up timeout.
            val access = request { withContext(Dispatchers.IO) { session.token() } }
            if (access.issue != null) {
                _sync.update { it.completed(access.issue, access.issue, System.currentTimeMillis()) }
                return
            }
            pages.withLock {
                coroutineScope {
                    val alerts = async { request { api.alerts() } }
                    val feed = request { api.reports() }
                    feed.value?.let { page ->
                        val loaded = _reports.value.associate { it.id to it.comments }
                        _reports.value = page.items.map { it.toReport().copy(comments = loaded[it.id].orEmpty()) }
                        cursor = page.nextCursor
                    }
                    val notices = alerts.await()
                    notices.value?.let { list -> _alerts.value = inboxItems(list) }
                    _sync.update { it.completed(feed.issue, notices.issue, System.currentTimeMillis()) }
                }
            }
        } finally {
            _sync.update { it.copy(refreshing = false) }
            refreshLock.unlock()
        }
    }

    // Only on an explicit lookup. Keep the paging cursor independent of this single row.
    override suspend fun loadReport(id: Long): RequestIssue? = pages.withLock {
        if (id <= 0) return@withLock RequestIssue.Unavailable
        if (_reports.value.any { it.id == id }) return@withLock null
        val row = try {
            api.report(id)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: retrofit2.HttpException) {
            return@withLock if (e.code() == 404) RequestIssue.Unavailable else e.issue()
        } catch (e: Exception) {
            return@withLock e.issue()
        }
        if (row.id != id) return@withLock RequestIssue.Incompatible
        val report = row.toReport()
        _reports.update { rows -> (rows + report).sortedByDescending { it.id } }
        null
    }

    override suspend fun loadMore(): RequestIssue? {
        if (!pages.tryLock()) return null
        try {
            val c = cursor ?: return null
            val result = request { api.reports(before = c) }
            val page = result.value ?: return result.issue
            _reports.update { current ->
                val seen = current.mapTo(mutableSetOf()) { it.id }
                (current + page.items.filter { seen.add(it.id) }.map { it.toReport() }).sortedByDescending { it.id }
            }
            // A stale server cursor must not cause endless requests for the same page.
            cursor = page.nextCursor?.takeIf { it < c }
            return null
        } finally {
            pages.unlock()
        }
    }

    override suspend fun loadComments(id: Long) {
        call { api.comments(id) }?.let { list ->
            patch(id) { it.copy(comments = list.map { c -> Comment(c.alias, c.text) }, commentCount = list.size) }
        }
    }

    // Keep the acknowledgement in memory only. An interrupted report POST can be retried
    // with the same request ID and uploaded photo instead of transmitting the image again.
    private data class Attempt(val draft: NewReport, val id: String, var mediaId: String? = null)
    private var retry: Attempt? = null

    override fun forgetRetry() { retry = null }

    override suspend fun create(n: NewReport): SubmissionResult {
        val attempt = retry?.takeIf { it.draft == n }
            ?: Attempt(n, java.util.UUID.randomUUID().toString()).also { retry = it }
        val result = request {
            if (n.photoPath != null && attempt.mediaId == null) {
                val file = File(n.photoPath).asRequestBody("image/jpeg".toMediaType())
                attempt.mediaId = api.upload(MultipartBody.Part.createFormData("file", "photo.jpg", file)).mediaId
            }
            val body = CreateReq(
                requestId = attempt.id, freshAlias = n.privateOnly || n.freshAlias,
                city = n.city, category = n.category, whenText = n.whenText, body = n.body,
                office = n.office.ifBlank { null }, amount = n.amount.ifBlank { null },
                mediaId = attempt.mediaId, evidenceHash = n.evidenceHash, commentsOpen = !n.privateOnly && n.commentsOpen,
            )
            // An older server could ignore a privacy flag in the ordinary payload.
            if (n.privateOnly) api.createPrivate(body) else api.create(body)
        }
        result.value?.let {
            retry = null
            return SubmissionResult.Received(it.id)
        }
        // An unused upload may have expired on the server. Keep the idempotency key.
        if (result.issue == RequestIssue.Rejected) attempt.mediaId = null
        return SubmissionResult.Failed(requireNotNull(result.issue))
    }

    override suspend fun confirm(id: Long): Boolean {
        patch(id) { it.copy(confirmations = it.confirmations + 1, confirmedByMe = true) } // instant feedback
        val ok = call { api.confirm(id) } != null
        if (!ok) patch(id) { it.copy(confirmations = it.confirmations - 1, confirmedByMe = false) }
        return ok
    }

    override suspend fun comment(id: Long, text: String, alias: String): Boolean {
        val c = call { api.comment(id, CommentReq(text)) } ?: return false
        patch(id) { it.copy(comments = it.comments + Comment(c.alias, c.text), commentCount = it.commentCount + 1) }
        return true
    }

    override suspend fun flag(id: Long): Boolean = call { api.flag(id) } != null

    override suspend fun history() = call { api.history() }
    override suspend fun stats() = call { api.stats() }
    override suspend fun appeal(row: Submission): Boolean =
        row.canAppeal && call { api.appeal(row.id, ReviewRequest(row.revision)) } != null

    override suspend fun withdraw(id: Long): Boolean = pages.withLock {
        if (call { api.withdraw(id) } == null) return false
        _reports.update { rows -> rows.filterNot { it.id == id } }
        true
    }

    override suspend fun deleteMine(): Boolean = pages.withLock {
        if (call { api.deleteMyReports() } == null) return false
        _reports.update { l -> l.filterNot { it.mine } }
        true
    }

    override suspend fun deleteAccount(): Boolean {
        if (call { api.deleteMe() } == null) return false
        return retire(onlyIfExpired = false)
    }

    override suspend fun retrySession() {
        withContext(Dispatchers.IO) { session.retry() }
        refresh()
    }

    override suspend fun abandonExpiredSession() = retire(onlyIfExpired = true)

    private suspend fun retire(onlyIfExpired: Boolean): Boolean {
        if (call { withContext(Dispatchers.IO) { session.retire(onlyIfExpired) } } != true) return false
        retry = null
        _reports.value = emptyList()
        _alerts.value = emptyList()
        cursor = null
        return true
    }

    override suspend fun alias(): String? = withContext(Dispatchers.IO) { session.alias() }

    override suspend fun newAlias(): String? = call {
        val alias = api.newAlias().alias
        withContext(Dispatchers.IO) { session.setAlias(alias) }
        alias
    }
}
