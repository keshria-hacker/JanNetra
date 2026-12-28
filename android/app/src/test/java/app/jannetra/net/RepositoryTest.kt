package app.jannetra.net

import app.jannetra.data.NewReport
import app.jannetra.data.RequestIssue
import app.jannetra.data.SubmissionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.SocketTimeoutException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLHandshakeException

/** Run Retrofit and the production auth interceptor against synthetic responses, with no device or external service. */
class RepositoryTest {
    private val base = "https://test.invalid/"
    private val user = AuthDto("one", "Observer", "old", "refresh")
    private val updated = user.copy(accessToken = "fresh")
    private val report = ReportDto(42, "Example", "Delhi", "Other", "Today", "Example", "Synthetic test description")
    private val draft = NewReport("Alias", "Delhi", "Other", "Today", report.body, "", "", null, null, false)
    private val requests = CopyOnWriteArrayList<Request>()
    private val credentials = object : Credentials {
        var current: AuthDto? = user
        override fun read(name: String) = if (name == "access") current?.accessToken else current?.refreshToken
        override fun alias() = current?.alias
        override fun setAlias(alias: String) { current = current?.copy(alias = alias) }
        override fun save(account: AuthDto) { current = account }
        override fun clear() { current = null }
    }

    private fun backend(reply: (Request) -> Pair<Int, String>): ServerReportRepository {
        fun build(session: Session? = null): Api {
            val client = OkHttpClient.Builder()
            if (session != null) client.addInterceptor(AuthInterceptor(session))
            client.addInterceptor { chain ->
                val req = chain.request()
                requests.add(req)
                val (code, body) = reply(req)
                Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
                    .code(code).message("Stub").body(body.toResponseBody("application/json".toMediaType())).build()
            }
            return Net.retrofit(base, client.build()).create(Api::class.java)
        }
        val session = Session(credentials, build())
        return ServerReportRepository(session, base, build(session))
    }

    private fun Request.path() = url.encodedPath
    private fun Request.payload(): CreateReq {
        val buffer = Buffer()
        requireNotNull(body).writeTo(buffer)
        return Net.json.decodeFromString(buffer.readUtf8())
    }

    @Test fun partialRefreshKeepsDataAndErrorsIndependent() = runBlocking {
        var feed = 200
        var alerts = 200
        val repo = backend {
            when (it.path()) {
                "/v1/reports" -> feed to Net.json.encodeToString(FeedDto(listOf(report)))
                "/v1/alerts" -> alerts to """[{"text":"A notice"}]"""
                else -> 404 to "{}"
            }
        }
        repo.refresh()
        val last = repo.sync.value.lastSuccessMs
        assertNotNull(last)
        feed = 503
        repo.refresh()
        assertEquals("Observer", repo.alias())
        assertNull(repo.history())
        assertEquals(RequestIssue.Service, repo.sync.value.feedIssue)
        assertNull(repo.sync.value.alertsIssue)
        assertEquals(last, repo.sync.value.lastSuccessMs)
        assertEquals(42L, repo.reports.value.single().id)
        alerts = 429
        feed = 200
        repo.refresh()
        assertNull(repo.sync.value.feedIssue)
        assertEquals(RequestIssue.Busy, repo.sync.value.alertsIssue)
        assertEquals(listOf("A notice"), repo.alerts.value.map { it.notice.text })
        alerts = 200
        repo.refresh()
        assertFalse(repo.sync.value.refreshing)
        assertNull(repo.sync.value.alertsIssue)
    }

    @Test fun rejectedSessionDoesNotRegisterOrReplayAWritingRequest() = runBlocking {
        val repo = backend { 401 to "{}" }
        assertEquals(SubmissionResult.Failed(RequestIssue.Access), repo.create(draft))
        assertTrue(repo.sessionExpired.value)
        assertFalse(repo.deleteAccount())
        assertEquals(listOf("/v1/reports", "/v1/auth/refresh"), requests.map { it.path() })
        assertEquals(user, credentials.current)
        assertTrue(repo.abandonExpiredSession())
        assertNull(credentials.current)
        // Even if another activity now has a valid session, this retired client must never join it.
        credentials.current = updated
        repo.create(draft)
        assertEquals(2, requests.size)
        assertEquals(updated, credentials.current)
    }

    @Test fun userCanRetryExistingCredentialsAfterARejection() = runBlocking {
        var restored = false
        val repo = backend {
            when {
                it.path() == "/v1/auth/refresh" && restored -> 200 to Net.json.encodeToString(updated)
                it.header("Authorization") != "Bearer fresh" -> 401 to "{}"
                it.path() == "/v1/alerts" -> 200 to "[]"
                else -> 200 to """{"items":[]}"""
            }
        }
        repo.refresh()
        assertTrue(repo.sessionExpired.value)
        restored = true
        repo.retrySession()
        assertFalse(repo.sessionExpired.value)
        assertFalse(repo.abandonExpiredSession())
        assertEquals(updated, credentials.current)
        assertNotNull(repo.sync.value.lastSuccessMs)
        assertEquals(2, requests.count { it.path() == "/v1/auth/refresh" })
        assertFalse(requests.any { it.path() == "/v1/auth/anonymous" })
    }

    @Test fun temporaryAuthFailureIsNotAccountLoss() = runBlocking {
        for ((code, reason) in listOf(403 to RequestIssue.Access, 503 to RequestIssue.Service, 429 to RequestIssue.Busy)) {
            val repo = backend { if (it.path() == "/v1/auth/refresh") code to "{}" else 401 to "{}" }
            assertEquals(SubmissionResult.Failed(reason), repo.create(draft))
            assertFalse(repo.sessionExpired.value)
            assertFalse(repo.abandonExpiredSession())
            assertEquals(user, credentials.current)
        }
    }

    @Test fun firstRunRegistersOnceAndThenUsesTheSameAccount() = runBlocking {
        credentials.current = null
        val repo = backend {
            when (it.path()) {
                "/v1/auth/anonymous" -> 201 to Net.json.encodeToString(user)
                "/v1/alerts" -> 200 to "[]"
                else -> 200 to """{"items":[]}"""
            }
        }
        repo.refresh()
        repo.refresh()
        assertEquals(1, requests.count { it.path() == "/v1/auth/anonymous" })
        assertEquals(4, requests.count { it.header("Authorization") == "Bearer old" })
    }

    @Test fun failedFirstSignUpIsNotRepeatedForAlerts() = runBlocking {
        credentials.current = null
        val repo = backend { 429 to "{}" }
        repo.refresh()
        assertEquals(listOf("/v1/auth/anonymous"), requests.map { it.path() })
        assertNull(repo.alias())
        assertEquals(RequestIssue.Busy, repo.sync.value.feedIssue)
        assertEquals(RequestIssue.Busy, repo.sync.value.alertsIssue)
        assertNull(repo.sync.value.lastSuccessMs)
        assertFalse(repo.sync.value.refreshing)
        assertFalse(repo.sessionExpired.value)
    }

    @Test fun successfulRenewalOnlyReplaysForTheSameAccount() = runBlocking {
        val repo = backend {
            when {
                it.path() == "/v1/auth/refresh" -> 200 to Net.json.encodeToString(updated)
                it.header("Authorization") == "Bearer fresh" -> 201 to Net.json.encodeToString(report)
                else -> 401 to "{}"
            }
        }
        assertEquals(SubmissionResult.Received(42), repo.create(draft))
        assertEquals(listOf("/v1/reports", "/v1/auth/refresh", "/v1/reports"), requests.map { it.path() })
        assertEquals(requests.first().payload(), requests.last().payload())
        assertNull(requests[1].header("Authorization"))
    }

    @Test fun confirmedUploadIsReusedAfterLostResponse() = runBlocking {
        val posts = AtomicInteger()
        val repo = backend {
            when {
                it.path() == "/v1/media" -> 201 to """{"mediaId":"one","sha256":"example"}"""
                posts.incrementAndGet() == 1 -> throw SocketTimeoutException()
                else -> 200 to Net.json.encodeToString(report)
            }
        }
        val file = File.createTempFile("test", ".jpg")
        try {
            val submission = draft.copy(photoPath = file.path)
            assertEquals(SubmissionResult.Failed(RequestIssue.Timeout), repo.create(submission))
            assertEquals(SubmissionResult.Received(42), repo.create(submission))
            val calls = requests.filter { it.path() == "/v1/reports" }.map { it.payload() }
            assertEquals(2, calls.size)
            assertEquals(calls.first(), calls.last())
            assertEquals("one", calls.last().mediaId)
            assertEquals(1, requests.count { it.path() == "/v1/media" })
            assertTrue(repo.reports.value.isEmpty())
            repo.create(submission)
            assertNotEquals(calls.last().requestId, requests.last().payload().requestId)
        } finally {
            file.delete()
        }
        Unit
    }

    @Test fun editsAndDiscardDoNotReuseAnOldAttempt() = runBlocking {
        val repo = backend { 503 to "{}" }
        repo.create(draft)
        val edited = draft.copy(body = "A different synthetic description")
        repo.create(edited)
        repo.forgetRetry()
        repo.create(edited)
        assertEquals(3, requests.map { it.payload().requestId }.distinct().size)
    }

    @Test fun secureConnectionAndCancellationRemainDistinct() {
        assertEquals(RequestIssue.SecureConnection, SSLHandshakeException("failed").issue())
        assertThrows(CancellationException::class.java) {
            runBlocking { request<Unit> { throw CancellationException() } }
        }
    }

    @Test fun olderPageCanRetryWithoutLosingFeedOrDuplicatingRows() = runBlocking {
        val attempts = AtomicInteger()
        val repo = backend {
            when {
                it.path() == "/v1/alerts" -> 200 to "[]"
                it.url.queryParameter("before") == null -> 200 to Net.json.encodeToString(FeedDto(listOf(report), 42))
                attempts.incrementAndGet() == 1 -> 503 to "{}"
                else -> 200 to Net.json.encodeToString(FeedDto(listOf(report, report.copy(id = 41)), 42))
            }
        }
        repo.refresh()
        assertEquals(RequestIssue.Service, repo.loadMore())
        assertTrue(repo.hasMore.value)
        assertNull(repo.sync.value.feedIssue)
        assertEquals(42L, repo.reports.value.single().id)
        assertNull(repo.loadMore())
        assertEquals(listOf(42L, 41L), repo.reports.value.map { it.id })
        assertFalse(repo.hasMore.value)
        assertEquals(2, attempts.get())
    }

    @Test fun secondReviewOnlySendsRevisionForEligiblePrivateReport() = runBlocking {
        val repo = backend { 204 to "" }
        val legacy = Net.json.decodeFromString<app.jannetra.data.Submission>(
            """{"id":12,"city":"Delhi","category":"Other","status":0,"hidden":1,"reviewed":1}""")
        assertFalse(repo.appeal(legacy))
        val row = legacy.copy(revision = 4, appeal = 0, reason = "privacy")
        assertFalse(repo.appeal(row.copy(hidden = 0)))
        assertFalse(repo.appeal(row.copy(reviewed = 0)))
        assertFalse(repo.appeal(row.copy(appeal = 1)))
        assertFalse(repo.appeal(row.copy(appeal = 2)))
        assertTrue(repo.appeal(row))
        val sent = requests.single()
        assertEquals("/v1/me/reports/12/appeal", sent.path())
        val body = Buffer()
        sent.body!!.writeTo(body)
        assertEquals("""{"revision":4}""", body.readUtf8())
    }

    @Test fun explicitLookupLeavesPageCursorAlone() = runBlocking {
        val repo = backend { req ->
            when {
                req.path() == "/v1/alerts" -> 200 to "[]"
                req.path() == "/v1/reports/2" -> 200 to Net.json.encodeToString(report.copy(id = 2))
                req.url.queryParameter("before") == "42" -> 200 to Net.json.encodeToString(
                    FeedDto(listOf(report.copy(id = 40), report.copy(id = 2))))
                else -> 200 to Net.json.encodeToString(FeedDto(listOf(report), 42))
            }
        }
        repo.refresh()
        assertEquals(2, requests.size)
        assertNull(repo.loadReport(2))
        assertNull(repo.loadReport(2))
        assertEquals(1, requests.count { it.path() == "/v1/reports/2" })
        assertNull(repo.loadMore())
        assertEquals(listOf(42L, 40L, 2L), repo.reports.value.map { it.id })
        assertFalse(repo.hasMore.value)
    }

    @Test fun lookupDoesNotDisplayMissingOrMismatchedReports() = runBlocking {
        val repo = backend {
            when (it.path()) {
                "/v1/reports/1" -> 404 to "{}"
                "/v1/reports/2" -> 200 to Net.json.encodeToString(report)
                else -> 429 to "{}"
            }
        }
        assertEquals(RequestIssue.Unavailable, repo.loadReport(1))
        assertEquals(RequestIssue.Incompatible, repo.loadReport(2))
        assertEquals(RequestIssue.Busy, repo.loadReport(3))
        assertTrue(repo.reports.value.isEmpty())
        assertNull(repo.sync.value.feedIssue)
    }

    @Test fun privateRetryNeverFallsBackToPublication() = runBlocking {
        val repo = backend { 404 to "{}" }
        val restricted = draft.copy(privateOnly = true, commentsOpen = true, freshAlias = false)
        repeat(2) { assertTrue(repo.create(restricted) is SubmissionResult.Failed) }
        assertEquals(List(2) { "/v1/private-reports" }, requests.map { it.path() })
        val first = requests.first().payload()
        assertEquals(first, requests.last().payload())
        assertFalse(first.commentsOpen)
        assertTrue(first.freshAlias)
        assertTrue(repo.create(restricted.copy(privateOnly = false)) is SubmissionResult.Failed)
        assertEquals("/v1/reports", requests.last().path())
        assertNotEquals(first.requestId, requests.last().payload().requestId)
    }

    @Test fun reviewerOnlyReportsNeverOfferAnAppealForPublication() {
        val row = """{"id":1,"city":"Delhi","category":"Other","status":0,"hidden":1,"reviewed":1,"revision":2,"appeal":0}"""
        assertTrue(Net.json.decodeFromString<app.jannetra.data.Submission>(row).canAppeal)
        val restricted = row.dropLast(1) + ""","privateOnly":true}"""
        assertFalse(Net.json.decodeFromString<app.jannetra.data.Submission>(restricted).canAppeal)
    }
}
