package app.jannetra.ui

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.jannetra.BuildConfig
import app.jannetra.R
import app.jannetra.data.*
import app.jannetra.net.ServerReportRepository
import app.jannetra.net.Net
import app.jannetra.net.request
import app.jannetra.updates.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = PrefsStore(app)

    // Blank API_BASE_URL runs on sample data. Set -PapiBaseUrl=... to use your server.
    private val repo: ReportRepository =
        if (BuildConfig.API_BASE_URL.isBlank()) FakeReportRepository()
        else ServerReportRepository(app, BuildConfig.API_BASE_URL)

    val places = MutableStateFlow<Places?>(null)
    val loadingPlaces = MutableStateFlow(false)

    fun loadPlaces() {
        if (places.value != null || BuildConfig.API_BASE_URL.isBlank() ||
            !loadingPlaces.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                places.value = request { Net.authApi(BuildConfig.API_BASE_URL).places() }.value
            } finally {
                loadingPlaces.value = false
            }
        }
    }

    val prefs: StateFlow<UserPrefs?> = store.flow.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val reports: StateFlow<List<Report>> = repo.reports
    val alerts = repo.alerts

    fun markAlerts(targets: Set<String>, read: Boolean) {
        if (endingSession.value) return
        edit {
            if (!endingSession.value) {
                this[Keys.readAlerts] = readMarkers(this[Keys.readAlerts].orEmpty(), alerts.value, targets, read)
            }
        }
    }
    val hasMore = repo.hasMore
    val historyRevision = MutableStateFlow(0)
    val withdrawing = MutableStateFlow(false)
    suspend fun loadReport(id: Long) = repo.loadReport(id)
    suspend fun history() = repo.history()
    suspend fun stats() = repo.stats()

    fun requestReview(row: Submission) {
        if (!row.canAppeal || endingSession.value || !withdrawing.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val accepted = repo.appeal(row)
                historyRevision.update { it + 1 }
                events.emit(if (accepted) R.string.appeal_sent else R.string.appeal_check)
            } finally {
                withdrawing.value = false
            }
        }
    }

    fun withdraw(id: Long) {
        if (!withdrawing.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                if (repo.withdraw(id)) {
                    store.edit { this[Keys.saved] = this[Keys.saved].orEmpty() - id.toString() }
                    historyRevision.update { it + 1 }
                    events.emit(R.string.withdraw_done)
                } else events.emit(R.string.err_delete)
            } finally {
                withdrawing.value = false
            }
        }
    }

    // A synchronous first refresh (for example, with sample data) can finish inside init.
    val loadingMore = MutableStateFlow(false)
    val pageIssue = MutableStateFlow<RequestIssue?>(null)
    val sync = repo.sync
    val sessionExpired = repo.sessionExpired
    val endingSession = MutableStateFlow(false)
    val restart = MutableStateFlow(false)
    val sessionError = MutableStateFlow<Int?>(null)
    val receipt = MutableStateFlow<Long?>(null)
    val submissionIssue = MutableStateFlow<RequestIssue?>(null)
    val filter = MutableStateFlow(FeedFilter())
    val updater = Updater(app, viewModelScope)
    val covered = MutableStateFlow(false)
    val flagged = MutableStateFlow(emptySet<Long>())

    /** One-shot messages for the snackbar. Values are string resource ids. */
    val events = MutableSharedFlow<Int>(extraBufferCapacity = 4)

    val feed: StateFlow<List<Report>> = combine(repo.reports, filter, prefs) { list, f, p ->
        f.select(list, p?.follow.orEmpty(), p?.saved.orEmpty(), searchLabels(app.resources))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // No report text in DataStore or the activity saved-state bundle.
    val photoPath = mutableStateOf<String?>(null)
    val photoHash = mutableStateOf<String?>(null)
    val freshAlias = mutableStateOf(true)
    internal val audience = mutableStateOf<Audience?>(null)
    val allowComments = mutableStateOf(false)
    val draftCategory = mutableStateOf("")
    val draftCity = mutableStateOf<String?>(null)
    val draftWhen = mutableStateOf("")
    val draftBody = mutableStateOf("")
    val draftOffice = mutableStateOf("")
    val draftCurrency = mutableStateOf<String?>(null)
    val draftAmount = mutableStateOf("")
    val sending = mutableStateOf(false)

    internal val draftStage = mutableStateOf(ReportStage.Story)
    internal val hasDraft: Boolean
        get() = draftBody.value.isNotBlank() || draftCategory.value.isNotBlank() ||
            draftWhen.value.isNotBlank() || draftCity.value != null || draftOffice.value.isNotBlank() ||
            draftAmount.value.isNotBlank() || photoPath.value != null

    fun discardDraft() {
        clearDraft()
        repo.forgetRetry()
    }

    private fun clearDraft() {
        draftStage.value = ReportStage.Story
        draftCategory.value = ""
        draftCity.value = null
        draftWhen.value = ""
        draftBody.value = ""
        draftOffice.value = ""
        draftCurrency.value = null
        draftAmount.value = ""
        freshAlias.value = true
        audience.value = null
        allowComments.value = false
        submissionIssue.value = null
        val photo = photoPath.value
        photoPath.value = null
        photoHash.value = null
        if (photo != null) viewModelScope.launch(Dispatchers.IO) { File(photo).delete() }
    }

    init {
        if (BuildConfig.API_BASE_URL.isNotBlank()) viewModelScope.launch {
            if (store.flow.first().autoUpdate) {
                updater.checkAtStartup()
                return@launch
            }
            try {
                val release = Net.authApi(BuildConfig.API_BASE_URL).release()
                if (release.versionCode > BuildConfig.VERSION_CODE &&
                    release.tag.matches(Regex("v[0-9]+[.][0-9]+[.][0-9]+"))) {
                    updater.suggest(release.tag)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // Older servers and offline sessions still support normal app use.
            }
        }
        viewModelScope.launch {
            val legacy = store.draft()
            if (legacy.isNotEmpty()) {
                if (draftBody.value.isEmpty()) draftBody.value = legacy
                store.edit { remove(Keys.draft) }
            }
        }
        // Remove photos from reports that were never sent, after a day.
        viewModelScope.launch(Dispatchers.IO) {
            val old = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            File(app.cacheDir, "updates").listFiles()?.filter { it.lastModified() < old }?.forEach { it.delete() }
            app.cacheDir.listFiles()?.filter { it.name.startsWith("upload_") && it.lastModified() < old }?.forEach { it.delete() }
        }
        viewModelScope.launch {
            store.edit { if (this[Keys.alias].isNullOrBlank()) this[Keys.alias] = Alias.create() }
        }
        refresh()
    }

    fun refresh() = syncAccount(retrySession = false)
    fun retrySession() = syncAccount(retrySession = true)

    private fun syncAccount(retrySession: Boolean) {
        if (endingSession.value || sync.value.refreshing || (sessionExpired.value && !retrySession)) return
        viewModelScope.launch {
            if (retrySession) repo.retrySession() else repo.refresh()
            if (sync.value.feedIssue == null) pageIssue.value = null
            repo.alias()?.let { a ->
                if (!endingSession.value && a != prefs.value?.alias) store.edit { this[Keys.alias] = a }
            }
        }
    }

    fun loadMore() {
        if (!hasMore.value || sync.value.refreshing || !loadingMore.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                pageIssue.value = repo.loadMore()
            } finally {
                loadingMore.value = false
            }
        }
    }
    fun loadComments(id: Long) { viewModelScope.launch { repo.loadComments(id) } }

    private fun edit(block: MutablePreferences.() -> Unit) {
        viewModelScope.launch { store.edit(block) }
    }

    fun toggle(key: Preferences.Key<Set<String>>, item: String) = edit {
        val c = this[key] ?: emptySet()
        this[key] = if (item in c) c - item else c + item
    }
    fun setTheme(v: String) = edit { this[Keys.theme] = v }
    fun setFlag(key: Preferences.Key<Boolean>, v: Boolean) = edit { this[key] = v }
    fun setHome(city: String) = edit { this[Keys.home] = city }

    fun rerollAlias() {
        viewModelScope.launch {
            val a = repo.newAlias() ?: if (BuildConfig.API_BASE_URL.isBlank()) Alias.create() else {
                events.emit(R.string.err_network)
                return@launch
            }
            if (!endingSession.value) store.edit { this[Keys.alias] = a }
        }
    }

    fun finishOnboarding(city: String?) = edit {
        this[Keys.onboarded] = true
        if (city != null) {
            this[Keys.home] = city
            if (city != NO_PLACE) this[Keys.follow] = (this[Keys.follow] ?: emptySet()) + city
        }
    }

    private val confirmationsInFlight = mutableSetOf<Long>()

    fun confirm(id: Long) {
        val report = reports.value.firstOrNull { it.id == id } ?: return
        if (report.mine || report.confirmedByMe || !confirmationsInFlight.add(id)) return
        viewModelScope.launch {
            try {
                val confirmed = repo.confirm(id)
                if (endingSession.value) return@launch
                if (confirmed) store.edit { this[Keys.confirmed] = this[Keys.confirmed].orEmpty() + id.toString() }
                else events.emit(R.string.err_network)
            } finally {
                confirmationsInFlight.remove(id)
            }
        }
    }

    /** True while our own photo picker or voice screen is open, so "hide when I leave" does not trigger. */
    var awaitingResult = false

    fun create(n: NewReport) {
        if (sending.value || endingSession.value) return
        sending.value = true
        submissionIssue.value = null
        viewModelScope.launch {
            try {
                val photo = n.photoPath?.let { File(it) }
                if (photo != null && !withContext(Dispatchers.IO) { photo.exists() }) {
                    events.emit(R.string.photo_gone)
                    return@launch
                }
                when (val result = repo.create(n)) {
                    is SubmissionResult.Received -> {
                        clearDraft()
                        historyRevision.update { it + 1 }
                        if (BuildConfig.API_BASE_URL.isBlank()) events.emit(R.string.demo_saved)
                        else receipt.value = result.reportId
                        // Reporting success must never wait for an unrelated feed refresh.
                        refresh()
                    }
                    is SubmissionResult.Failed -> submissionIssue.value = result.issue
                }
            } finally {
                sending.value = false
            }
        }
    }

    fun comment(id: Long, text: String, done: (Boolean) -> Unit) {
        val alias = reports.value.firstOrNull { it.id == id && it.mine }?.alias ?: prefs.value?.alias
        viewModelScope.launch {
            val ok = alias != null && repo.comment(id, text, alias)
            done(ok)
            if (!ok) events.emit(R.string.err_network)
        }
    }

    fun flag(id: Long) {
        viewModelScope.launch {
            if (repo.flag(id)) { flagged.update { it + id }; events.emit(R.string.flag_thanks) }
            else events.emit(R.string.err_network)
        }
    }

    fun deleteMine() {
        if (sending.value || endingSession.value) return
        viewModelScope.launch {
            if (repo.deleteMine()) historyRevision.update { it + 1 }
            else events.emit(R.string.err_delete)
        }
    }

    fun deleteAccount() = endSession(deleteRemote = true)
    fun abandonExpiredSession() = endSession(deleteRemote = false)

    private fun endSession(deleteRemote: Boolean) {
        if (sending.value || withdrawing.value || !endingSession.compareAndSet(false, true)) return
        viewModelScope.launch {
            val ended = if (deleteRemote) repo.deleteAccount() else repo.abandonExpiredSession()
            if (!ended) {
                endingSession.value = false
                sessionError.value = if (deleteRemote) R.string.err_delete else R.string.reset_failed
                return@launch
            }
            discardDraft()
            receipt.value = null
            store.edit {
                if (deleteRemote) clear()
                else {
                    remove(Keys.alias)
                    remove(Keys.saved)
                    remove(Keys.readAlerts)
                    remove(Keys.confirmed)
                    remove(Keys.draft)
                    remove(Keys.onboarded)
                }
            }
            withContext(Dispatchers.IO) {
                getApplication<Application>().cacheDir.listFiles()
                    ?.filter { it.name.startsWith("upload_") }?.forEach { it.delete() }
            }
            // A new activity gets a new client. Never carry an old request or saved screen across accounts.
            restart.value = true
        }
    }

    /** Finds an existing report the person could confirm instead of posting a duplicate. */
    fun similar(city: String, category: String, body: String): Report? {
        val words = Regex("[a-z]{5,}").findAll(body.lowercase()).map { it.value }.toList()
        if (words.size < 2) return null
        return repo.reports.value.firstOrNull { r ->
            val text = "${r.title} ${r.body}".lowercase()
            !r.mine && r.city == city && r.category == category && words.count { it in text } >= 2
        }
    }
}
