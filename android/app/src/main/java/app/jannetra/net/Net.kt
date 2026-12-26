package app.jannetra.net

import android.content.Context
import app.jannetra.BuildConfig
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

object Net {
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

    internal fun retrofit(baseUrl: String, client: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl.trimEnd('/') + "/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json; charset=UTF-8".toMediaType()))
            .build()

    // A free service can take a minute to wake up after an idle period.
    private fun client(timeout: Long) = OkHttpClient.Builder()
        .followRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(if (BuildConfig.CLOUD_TEST) 100L else timeout, TimeUnit.SECONDS)

    fun authApi(baseUrl: String): Api = retrofit(baseUrl, client(10).build()).create(Api::class.java)

    internal fun api(baseUrl: String, session: Session): Api {
        val client = client(30)
            .addInterceptor(AuthInterceptor(session))
            .build()
        return retrofit(baseUrl, client).create(Api::class.java)
    }
}

/**
 * An anonymous account: no phone number, no email. The server hands out a random name and tokens.
 * Tokens are encrypted using an Android Keystore key and bound to the configured service.
 */
internal interface Credentials {
    fun read(name: String): String?
    fun alias(): String?
    fun setAlias(alias: String)
    fun save(account: AuthDto)
    fun clear()
}

private class DeviceCredentials(ctx: Context, private val baseUrl: String) : Credentials {
    private val sp = ctx.getSharedPreferences("session", Context.MODE_PRIVATE)

    override fun read(name: String): String? {
        val encrypted = sp.getString("sealed_$name", null)
        if (encrypted != null) return TokenCipher.decrypt("$baseUrl/$name", encrypted)
        // Upgrade legacy sessions on first use without invalidating the account.
        val legacy = sp.getString(name, null) ?: return null
        val sealedValue = TokenCipher.encrypt("$baseUrl/$name", legacy)
        check(sp.edit().putString("sealed_$name", sealedValue).remove(name).commit())
        return legacy
    }

    override fun alias(): String? = sp.getString("alias", null)
    override fun setAlias(alias: String) { sp.edit().putString("alias", alias).apply() }
    override fun clear() { check(sp.edit().clear().commit()) }

    override fun save(account: AuthDto) {
        val access = TokenCipher.encrypt("$baseUrl/access", account.accessToken)
        val refresh = TokenCipher.encrypt("$baseUrl/refresh", account.refreshToken)
        check(sp.edit().remove("access").remove("refresh").putString("sealed_access", access)
            .putString("sealed_refresh", refresh).putString("alias", account.alias).commit())
    }
}

/** A session belongs to one account for its entire lifetime, including concurrent 401s. */
internal class Session(private val credentials: Credentials, private val auth: Api) {
    constructor(ctx: Context, baseUrl: String) : this(DeviceCredentials(ctx, baseUrl), Net.authApi(baseUrl))

    private var cached: String? = null
    private var retired = false
    private val _expired = MutableStateFlow(false)
    val expired = _expired.asStateFlow()

    @Synchronized fun alias(): String? = if (retired) null else credentials.alias()
    @Synchronized fun setAlias(alias: String) { if (!retired) credentials.setAlias(alias) }

    @Synchronized fun token(): String {
        if (retired || expired.value) throw AuthFailure(401)
        cached?.let { return it }
        val access = credentials.read("access")
        if (access != null) {
            // Migrate both legacy tokens to encrypted storage on first use.
            credentials.read("refresh")
            cached = access
            return access
        }
        if (credentials.read("refresh") != null) return renew("")
        if (credentials.alias() != null) expiredSession()
        return save(runBlocking { auth.register() })
    }

    @Synchronized fun renew(stale: String): String {
        if (retired || expired.value) throw AuthFailure(401)
        cached?.takeIf { it != stale }?.let { return it }
        val token = credentials.read("refresh") ?: expiredSession()
        val account = try {
            runBlocking { auth.refresh(RefreshReq(token)) }
        } catch (e: HttpException) {
            if (e.code() == 401) expiredSession()
            throw e
        }
        return save(account)
    }

    private fun expiredSession(): Nothing {
        _expired.value = true
        throw AuthFailure(401)
    }

    @Synchronized fun retry() { if (!retired) _expired.value = false }

    // Retire the entire client before a new one is created. Late 401s and queued writes
    // from this client must never use credentials belonging to another account.
    @Synchronized fun retire(onlyIfExpired: Boolean): Boolean {
        if (retired || (onlyIfExpired && !expired.value)) return false
        credentials.clear()
        retired = true
        cached = null
        return true
    }

    private fun save(account: AuthDto): String {
        credentials.save(account)
        cached = account.accessToken
        return account.accessToken
    }
}

internal class AuthInterceptor(private val s: Session) : Interceptor {
    // OkHttp only handles IOException here. Anything else thrown from an interceptor crashes the app.
    private fun <T> safely(block: () -> T): T = try {
        block()
    } catch (e: HttpException) {
        throw AuthFailure(e.code())
    } catch (e: IOException) {
        throw e
    } catch (e: Exception) {
        throw IOException("Sign-in failed", e)
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val token = safely { s.token() }
        var res = chain.proceed(chain.request().newBuilder().header("Authorization", "Bearer $token").build())
        if (res.code == 401) {
            res.close()
            val fresh = safely { s.renew(token) }
            res = chain.proceed(chain.request().newBuilder().header("Authorization", "Bearer $fresh").build())
        }
        return res
    }
}
