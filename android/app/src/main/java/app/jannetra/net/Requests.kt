package app.jannetra.net

import app.jannetra.data.RequestIssue
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.io.InterruptedIOException
import javax.net.ssl.SSLException

/** OkHttp interceptors can only propagate IOExceptions to callers. */
internal class AuthFailure(val status: Int) : IOException("Account request failed")

internal fun Exception.issue(): RequestIssue {
    val status = when (this) {
        is AuthFailure -> status
        is HttpException -> code()
        is SSLException -> return RequestIssue.SecureConnection
        is InterruptedIOException -> return RequestIssue.Timeout
        is SerializationException -> return RequestIssue.Incompatible
        is IOException -> return RequestIssue.Network
        else -> return RequestIssue.Incompatible
    }
    return when (status) {
        401, 403 -> RequestIssue.Access
        408, 504 -> RequestIssue.Timeout
        413, 415 -> RequestIssue.Photo
        429 -> RequestIssue.Busy
        in 500..599 -> RequestIssue.Service
        400, 409, 422 -> RequestIssue.Rejected
        else -> RequestIssue.Incompatible
    }
}

internal data class Reply<T>(val value: T? = null, val issue: RequestIssue? = null)

internal suspend fun <T> request(block: suspend () -> T): Reply<T> = try {
    Reply(value = block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Reply(issue = e.issue())
}
