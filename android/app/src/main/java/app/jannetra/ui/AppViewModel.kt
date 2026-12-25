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
import app.jannetra.updates.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

data class FeedFilter(
    val query: String = "",
    val top: Boolean = false,
    val city: String = "All",
    val type: String? = null,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = PrefsStore(app)

    // Blank API_BASE_URL runs on sample data. Set -PapiBaseUrl=... to use your server.
    private val repo: ReportRepository =
        if (BuildConfig.API_BASE_URL.isBlank()) FakeReportRepository()
        else ServerReportRepository(app, BuildConfig.API_BASE_URL)

    val prefs: StateFlow<UserPrefs?> = store.flow.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val reports: StateFlow<List<Report>> = repo.reports
    val alerts: StateFlow<List<String>> = repo.alerts
    val hasMore = repo.hasMore
    val historyRevision = MutableStateFlow(0)
    val withdrawing = MutableStateFlow(false)
    suspend fun history() = repo.history()
    suspend fun stats() = repo.stats()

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

    val loading: StateFlow<Boolean> = repo.loading
    val offline: StateFlow<Boolean> = repo.offline
    val filter = MutableStateFlow(FeedFilter())
    val updater = Updater(app, viewModelScope)
    val covered = MutableStateFlow(false)
    val flagged = MutableStateFlow(emptySet<Long>())

    /** One-shot messages for the snackbar. Values are string resource ids. */
    val events = MutableSharedFlow<Int>(extraBufferCapacity = 4)

    val feed: StateFlow<List<Report>> = combine(repo.reports, filter, prefs) { list, f, p ->
        val follow = p?.follow.orEmpty()
        val q = f.query.trim()
        val filtered = list.filter { r ->
            val cityOk = when (f.city) {
                "All" -> true
                "Following" -> r.city in follow
                else -> r.city == f.city
            }
            val typeOk = f.type == null || r.category == f.type
            val textOk = q.isEmpty() || r.title.contains(q, true) || r.body.contains(q, true) ||
                r.city.contains(q, true) || r.category.contains(q, true)
            cityOk && typeOk && textOk
        }
        if (f.top) filtered.sortedByDescending { it.confirmations } else filtered
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // No report text in DataStore or the activity saved-state bundle.
    val draftBody = mutableStateOf("")
    val draftOffice = mutableStateOf("")
    val draftAmount = mutableStateOf("")
    val sending = mutableStateOf(false)

    fun discardDraft() {
        clearDraft()
        repo.forgetRetry()
    }

    private fun clearDraft() {
        draftBody.value = ""
        draftOffice.value = ""
        draftAmount.value = ""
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
        // Every install gets a random name. With a server, the server's name wins as soon as we can reach it.
        viewModelScope.launch {
            store.flow.map { it.alias.isBlank() }.distinctUntilChanged().collect { blank ->
                if (blank) {
                    val a = repo.alias() ?: Alias.create()
                    store.edit { this[Keys.alias] = a }
                }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            repo.refresh()
            repo.alias()?.let { a -> if (a != prefs.value?.alias) store.edit { this[Keys.alias] = a } }
        }
    }

    fun loadMore() { viewModelScope.launch { repo.loadMore() } }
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
            store.edit { this[Keys.alias] = a }
        }
    }

    fun finishOnboarding(city: String?) = edit {
        this[Keys.onboarded] = true
        if (city != null) {
            this[Keys.home] = city
            this[Keys.follow] = (this[Keys.follow] ?: emptySet()) + city
        }
    }

    private val confirmationsInFlight = mutableSetOf<Long>()

    fun confirm(id: Long) {
        val report = reports.value.firstOrNull { it.id == id } ?: return
        if (report.mine || report.confirmedByMe || !confirmationsInFlight.add(id)) return
        viewModelScope.launch {
            try {
                if (repo.confirm(id)) store.edit { this[Keys.confirmed] = this[Keys.confirmed].orEmpty() + id.toString() }
                else events.emit(R.string.err_network)
            } finally {
                confirmationsInFlight.remove(id)
            }
        }
    }

    /** True while our own photo picker or voice screen is open, so "hide when I leave" does not trigger. */
    var awaitingResult = false

    fun create(n: NewReport, onDone: (Boolean) -> Unit) {
        if (sending.value) return
        sending.value = true
        viewModelScope.launch {
            try {
                val photo = n.photoPath?.let { File(it) }
                if (photo != null && !photo.exists()) {
                    events.emit(R.string.photo_gone)
                    onDone(false)
                    return@launch
                }
                val ok = repo.create(n)
                if (ok) {
                    photo?.delete()
                    clearDraft()
                    events.emit(if (BuildConfig.API_BASE_URL.isBlank()) R.string.demo_saved else R.string.sent_ok)
                } else events.emit(R.string.err_network)
                onDone(ok)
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
        viewModelScope.launch {
            if (repo.deleteMine()) historyRevision.update { it + 1 }
            else events.emit(R.string.err_delete)
        }
    }

    /** The phone is wiped only after the server has confirmed the delete. */
    fun deleteAccount() {
        viewModelScope.launch {
            if (repo.deleteAccount()) { clearDraft(); flagged.value = emptySet(); store.edit { clear() }; refresh() }
            else events.emit(R.string.err_delete)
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
