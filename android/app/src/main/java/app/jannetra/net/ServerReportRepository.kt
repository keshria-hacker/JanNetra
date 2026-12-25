package app.jannetra.net

import android.content.Context
import app.jannetra.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.IOException

class ServerReportRepository(ctx: Context, private val baseUrl: String) : ReportRepository {
    private val session = Session(ctx, baseUrl)
    private val api: Api = Net.api(baseUrl, session)

    private val _reports = MutableStateFlow<List<Report>>(emptyList())
    private val _alerts = MutableStateFlow<List<String>>(emptyList())
    private val _loading = MutableStateFlow(false)
    private val _offline = MutableStateFlow(false)
    override val reports: StateFlow<List<Report>> = _reports.asStateFlow()
    override val alerts: StateFlow<List<String>> = _alerts.asStateFlow()
    override val loading: StateFlow<Boolean> = _loading.asStateFlow()
    override val offline: StateFlow<Boolean> = _offline.asStateFlow()

    private var cursor: Long? = null
    private var paging = false

    private fun ReportDto.toReport() = Report(
        id = id, alias = alias, city = city, category = category, whenText = whenText, title = title, body = body,
        status = Status.entries[status.coerceIn(0, 3)], confirmations = confirmations, comments = emptyList(),
        office = office, amount = amount, hasPhoto = photoUrl != null, mine = mine, commentsOpen = commentsOpen,
        officialResponse = officialResponse, commentCount = commentCount,
        photoUrl = photoUrl?.let { baseUrl.trimEnd('/') + it }, evidenceHash = evidenceHash,
        confirmedByMe = confirmedByMe, createdAt = createdAt,
    )

    /** Runs a call. Returns null if it failed, and remembers whether the phone is offline. */
    private suspend fun <T> call(block: suspend () -> T): T? = try {
        val r = withContext(Dispatchers.IO) { block() }
        _offline.value = false
        r
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) { // no network, server error, or a reply that is not our API
        _offline.value = true; null
    }

    private fun patch(id: Long, f: (Report) -> Report) = _reports.update { l -> l.map { if (it.id == id) f(it) else it } }

    override suspend fun refresh() {
        _loading.value = true
        call { api.reports() }?.let { page ->
            val loaded = _reports.value.associate { it.id to it.comments }
            _reports.value = page.items.map { d -> d.toReport().copy(comments = loaded[d.id].orEmpty()) }
            cursor = page.nextCursor
        }
        call { api.alerts() }?.let { a -> _alerts.value = a.map { it.text } }
        _loading.value = false
    }

    override suspend fun loadMore() {
        val c = cursor ?: return
        if (paging) return
        paging = true
        call { api.reports(before = c) }?.let { page ->
            val seen = _reports.value.map { it.id }.toSet()
            _reports.update { it + page.items.filter { d -> d.id !in seen }.map { d -> d.toReport() } }
            cursor = page.nextCursor
        }
        paging = false
    }

    override suspend fun loadComments(id: Long) {
        call { api.comments(id) }?.let { list ->
            patch(id) { it.copy(comments = list.map { c -> Comment(c.alias, c.text) }, commentCount = list.size) }
        }
    }

    override suspend fun create(n: NewReport): Boolean {
        val dto = call {
            val mediaId = n.photoPath?.let { path ->
                val part = MultipartBody.Part.createFormData("file", "photo.jpg", File(path).asRequestBody("image/jpeg".toMediaType()))
                api.upload(part).mediaId
            }
            api.create(
                CreateReq(
                    city = n.city, category = n.category, whenText = n.whenText, body = n.body,
                    office = n.office.ifBlank { null }, amount = n.amount.ifBlank { null },
                    mediaId = mediaId, evidenceHash = n.evidenceHash, commentsOpen = n.commentsOpen,
                )
            )
        } ?: return false
        _reports.update { listOf(dto.toReport()) + it }
        return true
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

    override suspend fun deleteMine(): Boolean {
        if (call { api.deleteMyReports() } == null) return false
        _reports.update { l -> l.filterNot { it.mine } }
        return true
    }

    override suspend fun deleteAccount(): Boolean {
        if (call { api.deleteMe() } == null) return false
        session.clear()
        _reports.value = emptyList()
        return true
    }

    override suspend fun alias(): String? = call { session.token(); session.alias() }

    override suspend fun newAlias(): String? = call { api.newAlias().alias }?.also { session.setAlias(it) }
}
