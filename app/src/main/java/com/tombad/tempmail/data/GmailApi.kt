package com.tombad.tempmail.data

import com.google.gson.annotations.SerializedName
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class GmailMessageRef(
    val id: String,
    val threadId: String?,
)

data class GmailMessageList(
    val messages: List<GmailMessageRef>?,
    val nextPageToken: String?,
    val resultSizeEstimate: Int?,
)

data class GmailHeader(
    val name: String,
    val value: String,
)

data class GmailBody(
    val data: String?,
    val size: Int?,
)

data class GmailPayload(
    val partId: String?,
    val mimeType: String?,
    val filename: String?,
    val headers: List<GmailHeader>?,
    val body: GmailBody?,
    val parts: List<GmailPayload>?,
)

data class GmailMessage(
    val id: String,
    val threadId: String?,
    val labelIds: List<String>?,
    val snippet: String?,
    val internalDate: String?,
    val payload: GmailPayload?,
)

data class GmailFilterCriteria(
    val to: String,
)

data class GmailFilterAction(
    @SerializedName("removeLabelIds") val removeLabelIds: List<String>,
)

data class GmailFilterRequest(
    val criteria: GmailFilterCriteria,
    val action: GmailFilterAction,
)

data class GmailFilter(
    val id: String?,
    val criteria: GmailFilterCriteria?,
    val action: GmailFilterAction?,
)

interface GmailApi {
    @GET("gmail/v1/users/me/messages")
    suspend fun listMessages(
        @Header("Authorization") auth: String,
        @Query("q") query: String,
        @Query("maxResults") maxResults: Int = 20,
    ): GmailMessageList

    @GET("gmail/v1/users/me/messages/{id}")
    suspend fun getMessage(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Query("format") format: String = "full",
        @Query("metadataHeaders") metadataHeaders: List<String> = emptyList(),
    ): GmailMessage

    @POST("gmail/v1/users/me/settings/filters")
    suspend fun createFilter(
        @Header("Authorization") auth: String,
        @Body request: GmailFilterRequest,
    ): GmailFilter
}

object GmailClient {
    val api: GmailApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://gmail.googleapis.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GmailApi::class.java)
    }
}
