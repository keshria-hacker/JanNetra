package app.jannetra.net

import android.content.Context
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

    fun authApi(baseUrl: String): Api = retrofit(baseUrl, OkHttpClient()).create(Api::class.java)

    fun api(baseUrl: String, session: Session): Api {
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(session))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
        return retrofit(baseUrl, client).create(Api::class.java)
    }
}

/**
 * An anonymous account: no phone number, no email. The server hands out a random name and tokens.
 * Tokens live in app-private storage. For extra safety wrap them with the Android Keystore (see SERVER_SPEC.md).
 */
class Session(ctx: Context, baseUrl: String) {
    private val sp = ctx.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val auth = Net.authApi(baseUrl)

    fun alias(): String? = sp.getString("alias", null)
    fun setAlias(a: String) { sp.edit().putString("alias", a).apply() }
    fun clear() { sp.edit().clear().apply() }

    @Synchronized fun token(): String = sp.getString("access", null) ?: register()

    /** Called after a 401. If another thread already renewed the token, reuse it. */
    @Synchronized fun renew(stale: String): String {
        val current = sp.getString("access", null)
        if (current != null && current != stale) return current
        val rt = sp.getString("refresh", null)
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
        sp.edit().putString("access", a.accessToken).putString("refresh", a.refreshToken).putString("alias", a.alias).apply()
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
