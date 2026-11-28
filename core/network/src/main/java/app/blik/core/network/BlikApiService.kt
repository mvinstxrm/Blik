package app.blik.core.network

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface BlikApiService {
    @POST("auth/request-otp")
    suspend fun requestOtp(@Body body: RequestOtpRequest): RequestOtpResponse

    @POST("auth/verify-otp")
    suspend fun verifyOtp(@Body body: VerifyOtpRequest): VerifyOtpResponse

    @POST("auth/lookup")
    suspend fun lookupPhone(@Body body: LookupPhoneRequest): LookupPhoneResponse

    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequest): RegisterResponse

    @POST("auth/refresh")
    suspend fun refresh(@Body body: RefreshRequest): RefreshResponse

    @POST("auth/logout")
    suspend fun logout()

    @DELETE("auth/account")
    suspend fun deleteAccount()

    @GET("users/me")
    suspend fun getMe(): UserDto

    @PATCH("users/me")
    suspend fun patchMe(@Body body: PatchMeRequest): UserDto

    @GET("users/search")
    suspend fun searchUsers(@Query("q") query: String): List<UserDto>

    @GET("users/{bID}")
    suspend fun getUserByBid(@Path("bID") bId: String): UserDto

    @GET("users/me/sessions")
    suspend fun getSessions(): List<DeviceSessionDto>

    @DELETE("users/me/sessions/{id}")
    suspend fun terminateSession(@Path("id") sessionId: String)

    @POST("users/me/avatar")
    suspend fun presignAvatar(@Body body: PresignMediaRequest): PresignMediaResponse

    @GET("chats")
    suspend fun getChats(): List<ChatDto>

    @POST("chats")
    suspend fun createChat(@Body body: CreateChatRequest): ChatDto

    @GET("chats/{id}/messages")
    suspend fun getMessages(
        @Path("id") chatId: String,
        @Query("before") before: String? = null,
        @Query("limit") limit: Int = 50,
    ): List<MessageEnvelopeDto>

    @POST("chats/{id}/messages")
    suspend fun sendMessage(
        @Path("id") chatId: String,
        @Body body: SendMessageRequest,
    ): MessageEnvelopeDto

    @PATCH("messages/{id}/state")
    suspend fun updateMessageState(
        @Path("id") messageId: String,
        @Body body: UpdateMessageStateRequest,
    )

    @DELETE("messages/{id}")
    suspend fun deleteMessage(@Path("id") messageId: String)

    @POST("messages/{id}/blink")
    suspend fun toggleBlink(@Path("id") messageId: String)

    @POST("media/presign")
    suspend fun presignMedia(@Body body: PresignMediaRequest): PresignMediaResponse

    @POST("media/{id}/finalize")
    suspend fun finalizeMedia(@Path("id") mediaId: String)

    @POST("calls/initiate")
    suspend fun initiateCall(@Body body: InitiateCallRequest): InitiateCallResponse

    @POST("calls/{id}/accept")
    suspend fun acceptCall(@Path("id") callId: String)

    @POST("calls/{id}/decline")
    suspend fun declineCall(@Path("id") callId: String)

    @POST("calls/{id}/end")
    suspend fun endCall(@Path("id") callId: String)

    @GET("stickers/packs")
    suspend fun getStickerPacks(): List<StickerPackDto>

    @GET("gif/search")
    suspend fun searchGifs(@Query("q") query: String): List<GifResultDto>

    @GET("moments/feed")
    suspend fun getMomentsFeed(): List<MomentDto>

    @POST("moments")
    suspend fun createMoment(@Body body: CreateMomentRequest): MomentDto
}
