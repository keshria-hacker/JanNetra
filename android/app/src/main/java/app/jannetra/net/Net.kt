package app.jannetra.net

import android.content.Context
import app.jannetra.BuildConfig
import kotlinx.coroutines.runBlocking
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

    private fun retrofit(baseUrl: String, client: OkHttpClient): Retrofit =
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

    fun api(baseUrl: String, session: Session): Api {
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
class Session(ctx: Context, private val baseUrl: String) {
    private val sp = ctx.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val auth = Net.authApi(baseUrl)

    private var cached: String? = null

    private fun read(name: String): String? {
        val encrypted = sp.getString("sealed_$name", null)
        if (encrypted != null) return TokenCipher.decrypt("$baseUrl/$name", encrypted)
        // Upgrade legacy sessions on first use without invalidating the account.
        val legacy = sp.getString(name, null) ?: return null
        val sealedValue = TokenCipher.encrypt("$baseUrl/$name", legacy)
        check(sp.edit().putString("sealed_$name", sealedValue).remove(name).commit())
        return legacy
    }

    fun alias(): String? = sp.getString("alias", null)
    fun setAlias(a: String) { sp.edit().putString("alias", a).apply() }
    @Synchronized fun clear() { cached = null; sp.edit().clear().apply() }

    @Synchronized fun token(): String = cached ?: read("access")?.also { cached = it; read("refresh") } ?: register()

    /** Called after a 401. If another thread already renewed the token, reuse it. */
    @Synchronized fun renew(stale: String): String {
        val current = cached
        if (current != null && current != stale) return current
        val rt = read("refresh")
        if (rt != null) {
            try {
                return save(runBlocking { auth.refresh(RefreshReq(rt)) })
            } catch (e: HttpException) {
                if (e.code() != 401) throw e // a network problem must never create a new identity
            }
        }
        return register()
    }

    private fun register(): String = save(runBlocking { auth.register() })

    private fun save(a: AuthDto): String {
        val access = TokenCipher.encrypt("$baseUrl/access", a.accessToken)
        val refresh = TokenCipher.encrypt("$baseUrl/refresh", a.refreshToken)
        check(sp.edit().remove("access").remove("refresh").putString("sealed_access", access)
            .putString("sealed_refresh", refresh).putString("alias", a.alias).commit())
        cached = a.accessToken
        return a.accessToken
    }
}

class AuthInterceptor(private val s: Session) : Interceptor {
    // OkHttp only handles IOException here. Anything else thrown from an interceptor crashes the app.
    private fun <T> safely(block: () -> T): T = try {
        block()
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
