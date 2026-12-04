package ru.mospolytech.barakholka.data

import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap

data class LoginRequest(val email: String, val password: String)
data class RegisterRequest(val email: String, val password: String, val firstName: String, val lastName: String)
data class AuthResult(val user: Person, val accessToken: String)
data class Person(
    val id: Int,
    val firstName: String,
    val lastName: String,
    val email: String? = null,
    val createdAt: String? = null,
) {
    val fullName: String get() = "$firstName $lastName".trim()
    val initials: String
        get() {
            val f = firstName.trim().firstOrNull()?.uppercaseChar()
            val l = lastName.trim().firstOrNull()?.uppercaseChar()
            return buildString {
                if (f != null) append(f)
                if (l != null) append(l)
            }.ifEmpty { "?" }
        }
}
data class Option(
    val id: Int,
    val name: String,
    val address: String? = null,
    val locationType: String? = null,
)
data class Items<T>(val items: List<T>)
data class Pagination(val total: Int)
data class Page<T>(val items: List<T>, val pagination: Pagination)
data class Offer(
    val id: Int,
    val title: String,
    val price: String,
    val status: String,
    val mainImageUrl: String?,
    val categoryId: Int? = null,
    val locationId: Int? = null,
    val createdAt: String? = null,
)
data class AdPhoto(val id: Int, val imageUrl: String, val isMain: Boolean)
data class AdDetails(
    val id: Int,
    val title: String,
    val description: String,
    val price: String,
    val status: String,
    val seller: Person,
    val category: Option,
    val location: Option,
    val images: List<AdPhoto>,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)
data class SaveAd(
    val title: String,
    val description: String,
    val price: String,
    val categoryId: Int,
    val locationId: Int,
)
data class IdResult(val id: Int)
data class LastMessage(val text: String, val createdAt: String)
data class ChatListItem(
    val id: Int,
    val adId: Int = 0,
    val adTitle: String,
    val interlocutor: Person,
    val lastMessage: LastMessage?,
    val unreadCount: Int,
)
data class ChatAd(val id: Int, val title: String, val price: String, val status: String)
data class ChatDetails(
    val id: Int,
    val ad: ChatAd,
    val buyer: Person,
    val seller: Person,
    val createdAt: String? = null,
)
data class ChatMessage(
    val id: Int,
    val chatId: Int,
    val senderId: Int,
    val text: String,
    val createdAt: String,
    val isRead: Boolean,
)
data class SendMessage(val text: String)
data class MarkRead(val lastReadMessageId: Int)
data class ReadResult(val unreadCount: Int)
data class SendComplaint(val reason: String, val comment: String?)

interface MarketplaceApi {
    @POST("auth/login")
    suspend fun login(@Body credentials: LoginRequest): AuthResult

    @POST("auth/register")
    suspend fun register(@Body credentials: RegisterRequest): AuthResult

    @GET("users/me")
    suspend fun profile(): Person

    @GET("users/me/ads")
    suspend fun myAds(@Query("status") status: String?, @Query("offset") offset: Int): Page<Offer>

    @GET("categories")
    suspend fun categories(): Items<Option>

    @GET("locations")
    suspend fun locations(): Items<Option>

    @GET("ads")
    suspend fun feed(@QueryMap filters: Map<String, String>, @Query("offset") offset: Int): Page<Offer>

    @GET("ads/{id}")
    suspend fun ad(@Path("id") id: Int): AdDetails

    @POST("ads")
    suspend fun create(@Body ad: SaveAd): IdResult

    @PATCH("ads/{id}")
    suspend fun update(@Path("id") id: Int, @Body ad: SaveAd): IdResult

    @POST("ads/{id}/{action}")
    suspend fun status(@Path("id") id: Int, @Path("action") action: String): IdResult

    @Multipart
    @POST("ads/{id}/images")
    suspend fun uploadPhoto(@Path("id") id: Int, @Part file: MultipartBody.Part): AdPhoto

    @DELETE("ads/{id}/images/{imageId}")
    suspend fun deletePhoto(@Path("id") id: Int, @Path("imageId") imageId: Int): Response<Unit>

    @PATCH("ads/{id}/images/{imageId}/main")
    suspend fun mainPhoto(@Path("id") id: Int, @Path("imageId") imageId: Int): AdPhoto

    @POST("ads/{id}/complaints")
    suspend fun complaint(@Path("id") id: Int, @Body complaint: SendComplaint): IdResult

    @POST("ads/{id}/chats")
    suspend fun openChat(@Path("id") id: Int): IdResult

    @GET("chats")
    suspend fun chats(@Query("offset") offset: Int): Page<ChatListItem>

    @GET("chats/{id}")
    suspend fun chat(@Path("id") id: Int): ChatDetails

    @GET("chats/{id}/messages")
    suspend fun messages(@Path("id") id: Int, @Query("offset") offset: Int = 0): Page<ChatMessage>

    @POST("chats/{id}/messages")
    suspend fun send(@Path("id") id: Int, @Body message: SendMessage): ChatMessage

    @PATCH("chats/{id}/read")
    suspend fun read(@Path("id") id: Int, @Body mark: MarkRead): ReadResult
}
