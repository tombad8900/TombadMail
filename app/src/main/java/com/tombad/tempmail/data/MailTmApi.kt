package com.tombad.tempmail.data

import com.google.gson.annotations.SerializedName
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class HydraList<T>(
    @SerializedName("hydra:member") val member: List<T>,
    @SerializedName("hydra:totalItems") val totalItems: Int,
)

data class Domain(
    val id: String,
    val domain: String,
    val isActive: Boolean,
)

data class CreateAccountRequest(
    val address: String,
    val password: String,
)

data class Account(
    val id: String,
    val address: String,
    val quota: Int,
    val used: Int,
    val isDisabled: Boolean,
    val isDeleted: Boolean,
    val createdAt: String,
    val updatedAt: String,
)

data class TokenRequest(
    val address: String,
    val password: String,
)

data class TokenResponse(
    val token: String,
    val id: String,
)

data class Address(
    val address: String,
    val name: String?,
)

data class MailMessage(
    val id: String,
    val accountId: String,
    val msgid: String,
    val from: Address,
    val to: List<Address>,
    val subject: String,
    val intro: String,
    val seen: Boolean,
    val isDeleted: Boolean,
    val hasAttachments: Boolean,
    val size: Int,
    val downloadUrl: String?,
    val createdAt: String,
    val updatedAt: String,
)

data class MessageDetail(
    val id: String,
    val accountId: String,
    val msgid: String,
    val from: Address,
    val to: List<Address>,
    val subject: String,
    val intro: String?,
    val seen: Boolean,
    val hasAttachments: Boolean,
    val size: Int,
    val downloadUrl: String?,
    val createdAt: String,
    val text: String?,
    val html: List<String>?,
    val cc: List<String>?,
    val bcc: List<String>?,
)

data class SeenRequest(
    val seen: Boolean,
)

interface MailTmApi {
    @GET("domains")
    suspend fun getDomains(
        @Query("page") page: Int = 1,
    ): HydraList<Domain>

    @POST("accounts")
    suspend fun createAccount(
        @Body request: CreateAccountRequest,
    ): Account

    @POST("token")
    suspend fun getToken(
        @Body request: TokenRequest,
    ): TokenResponse

    @GET("messages")
    suspend fun getMessages(
        @Header("Authorization") auth: String,
        @Query("page") page: Int = 1,
    ): HydraList<MailMessage>

    @GET("messages/{id}")
    suspend fun getMessage(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
    ): MessageDetail

    @DELETE("accounts/{id}")
    suspend fun deleteAccount(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
    )

    @DELETE("messages/{id}")
    suspend fun deleteMessage(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
    )

    @PATCH("messages/{id}")
    suspend fun markSeen(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Body request: SeenRequest,
    )
}

object MailTmClient {
    val api: MailTmApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.mail.tm/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(MailTmApi::class.java)
    }
}
