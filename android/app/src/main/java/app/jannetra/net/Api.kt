package app.jannetra.net

import kotlinx.serialization.Serializable
import app.jannetra.data.Submission
import app.jannetra.data.PublicStats
import okhttp3.MultipartBody
import retrofit2.http.*

@Serializable data class ReportDto(
    val id: Long, val alias: String, val city: String, val category: String, val whenText: String,
    val title: String, val body: String, val status: Int = 0, val confirmations: Int = 0,
    val commentCount: Int = 0, val office: String? = null, val amount: String? = null,
    val photoUrl: String? = null, val evidenceHash: String? = null, val mine: Boolean = false,
    val commentsOpen: Boolean = true, val officialResponse: String? = null,
    val confirmedByMe: Boolean = false, val createdAt: Long = 0, val reportedAmount: String? = null,
)
@Serializable data class FeedDto(val items: List<ReportDto>, val nextCursor: Long? = null)
@Serializable data class CommentDto(val id: Long, val alias: String, val text: String)
@Serializable data class AuthDto(val userId: String, val alias: String, val accessToken: String, val refreshToken: String)
@Serializable data class AliasDto(val alias: String)
@Serializable data class ReviewRequest(val revision: Long)
@Serializable data class RefreshReq(val refreshToken: String)
@Serializable data class CommentReq(val text: String)
@Serializable data class MediaDto(val mediaId: String, val sha256: String)
@Serializable data class CreateReq(
    val requestId: String, val freshAlias: Boolean,
    val city: String, val category: String, val whenText: String, val body: String,
    val office: String? = null, val amount: String? = null, val mediaId: String? = null,
    val evidenceHash: String? = null, val commentsOpen: Boolean = true,
)

@Serializable data class ReleaseDto(val versionCode: Int, val tag: String)

interface Api {
    @GET("v1/places") suspend fun places(): app.jannetra.data.Places
    @GET("v1/release") suspend fun release(): ReleaseDto
    @POST("v1/auth/anonymous") suspend fun register(): AuthDto
    @POST("v1/auth/refresh") suspend fun refresh(@Body b: RefreshReq): AuthDto
    @GET("v1/reports/{id}") suspend fun report(@Path("id") id: Long): ReportDto
    @GET("v1/reports") suspend fun reports(@Query("before") before: Long? = null, @Query("limit") limit: Int = 20): FeedDto
    @POST("v1/private-reports") suspend fun createPrivate(@Body b: CreateReq): ReportDto
    @POST("v1/reports") suspend fun create(@Body b: CreateReq): ReportDto
    @POST("v1/reports/{id}/confirm") suspend fun confirm(@Path("id") id: Long)
    @GET("v1/reports/{id}/comments") suspend fun comments(@Path("id") id: Long): List<CommentDto>
    @POST("v1/reports/{id}/comments") suspend fun comment(@Path("id") id: Long, @Body b: CommentReq): CommentDto
    @POST("v1/reports/{id}/flag") suspend fun flag(@Path("id") id: Long)
    @Multipart @POST("v1/media") suspend fun upload(@Part file: MultipartBody.Part): MediaDto
    @GET("v1/alerts") suspend fun alerts(): List<app.jannetra.data.Notice>
    @POST("v1/me/alias") suspend fun newAlias(): AliasDto
    @GET("v1/stats") suspend fun stats(): PublicStats
    @GET("v1/me/reports") suspend fun history(): List<Submission>
    @POST("v1/me/reports/{id}/appeal") suspend fun appeal(@Path("id") id: Long, @Body request: ReviewRequest)
    @DELETE("v1/me/reports/{id}") suspend fun withdraw(@Path("id") id: Long)
    @DELETE("v1/me/reports") suspend fun deleteMyReports()
    @DELETE("v1/me") suspend fun deleteMe()
}
