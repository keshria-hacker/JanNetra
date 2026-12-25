package app.jannetra.updates

import android.app.Application
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import app.jannetra.BuildConfig
import app.jannetra.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import okhttp3.*
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

sealed interface Update {
    data object Idle : Update
    data object Checking : Update
    data class Message(val text: Int) : Update
    data class Offer(val tag: String) : Update
    data class Download(val percent: Int) : Update
    data class Ready(val file: File) : Update
}

/** No JanNetra interceptor, authentication header, cookies or user identifiers on these calls. */
class Updater(private val app: Application, private val scope: CoroutineScope) {
    private val client by lazy {
        OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .callTimeout(3, TimeUnit.MINUTES).readTimeout(25, TimeUnit.SECONDS).build()
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow<Update>(Update.Idle)
    val status = state.asStateFlow()
    private var job: Job? = null
    private var manuallyChecked = false

    fun suggest(tag: String) {
        if (!manuallyChecked && UpdatePolicy.newer(tag, BuildConfig.VERSION_NAME)) {
            state.compareAndSet(Update.Idle, Update.Offer(tag))
        }
    }

    fun dismiss() {
        if (job?.isActive == true) {
            job?.cancel()
            client.dispatcher.cancelAll()
        }
        state.value = Update.Idle
    }

    // Only enabled by the user. Failed automatic checks stay quiet.
    suspend fun checkAtStartup() {
        try {
            val latest = withContext(Dispatchers.IO) {
                metadata("latest")?.also { UpdatePolicy.asset(it, BuildConfig.CLOUD_TEST) }
            }
            if (latest != null) suggest(latest.tag_name)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The manual action shows the error and lets the user retry.
        }
    }

    fun check() {
        manuallyChecked = true
        run(Update.Checking) {
            val release = metadata("latest")
            when {
                release == null -> Update.Message(R.string.no_releases)
                !UpdatePolicy.newer(release.tag_name, BuildConfig.VERSION_NAME) -> Update.Message(R.string.up_to_date)
                else -> {
                    UpdatePolicy.asset(release, BuildConfig.CLOUD_TEST)
                    Update.Offer(release.tag_name)
                }
            }
        }
    }

    fun download(tag: String) {
        manuallyChecked = true
        run(Update.Download(0)) {
            require(UpdatePolicy.newer(tag, BuildConfig.VERSION_NAME))
            val release = requireNotNull(metadata("tags/$tag"))
            require(release.tag_name == tag)
            val asset = UpdatePolicy.asset(release, BuildConfig.CLOUD_TEST)
            val dir = File(app.cacheDir, "updates").apply { mkdirs() }
            val tmp = File.createTempFile("update-", ".apk", dir)
            try {
                val hash = MessageDigest.getInstance("SHA-256")
                request("https://github.com/${UpdatePolicy.repo}/releases/download/$tag/${asset.name}").use { response ->
                    check(response.code == 200)
                    val input = requireNotNull(response.body).byteStream()
                    tmp.outputStream().use { out ->
                        val buffer = ByteArray(65536)
                        var count = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            currentCoroutineContext().ensureActive()
                            if (n < 0) break
                            count += n
                            require(count <= asset.size)
                            hash.update(buffer, 0, n)
                            out.write(buffer, 0, n)
                            state.compareAndSet(Update.Download(((count - n) * 100 / asset.size).toInt()),
                                Update.Download((count * 100 / asset.size).toInt()))
                        }
                        require(count == asset.size)
                    }
                }
                require("sha256:" + hash.digest().joinToString("") { "%02x".format(it) } == asset.digest)
                verify(tmp, tag)
                currentCoroutineContext().ensureActive()
                Update.Ready(tmp)
            } catch (e: Exception) {
                tmp.delete()
                throw e
            }
        }
    }

    private fun run(initial: Update, work: suspend () -> Update) {
        if (job?.isActive == true) return
        state.value = initial
        job = scope.launch {
            state.value = try {
                withContext(Dispatchers.IO) { work() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: java.io.IOException) {
                Update.Message(R.string.update_network)
            } catch (_: Exception) {
                Update.Message(R.string.update_invalid)
            }
        }
    }

    private fun metadata(path: String): Release? =
        request("https://api.github.com/repos/${UpdatePolicy.repo}/releases/$path").use { response ->
            if (response.code == 404) return null
            if (response.code != 200) throw java.io.IOException()
            val bytes = response.peekBody(1024 * 1024).bytes()
            require(bytes.size < 1024 * 1024)
            json.decodeFromString<Release>(bytes.decodeToString())
        }

    private fun request(url: String): Response {
        var request = Request.Builder().url(url).header("User-Agent", "JanNetra-Android").build()
        repeat(5) {
            require(UpdatePolicy.trusted(request.url.toUri()))
            val response = client.newCall(request).execute()
            if (!response.isRedirect) return response
            response.use {
                val next = requireNotNull(request.url.resolve(requireNotNull(response.header("Location"))))
                request = request.newBuilder().url(next).build()
            }
        }
        error("Redirect limit")
    }

    @Suppress("DEPRECATION")
    private fun verify(file: File, tag: String) {
        val pm = app.packageManager
        val modern = Build.VERSION.SDK_INT >= 28
        val flags = if (modern) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val apk = requireNotNull(pm.getPackageArchiveInfo(file.path, flags))
        val installed = pm.getPackageInfo(app.packageName, flags)
        fun PackageInfo.signers() = (if (modern) signingInfo?.apkContentsSigners else signatures).orEmpty().toSet()
        fun PackageInfo.code() = if (modern) longVersionCode else versionCode.toLong()
        UpdatePolicy.verifyIdentity(app.packageName, installed.code(), installed.signers(),
            apk.packageName, apk.code(), apk.signers(), apk.versionName, tag)
    }
}
