package com.example.buzzai

import com.google.gson.annotations.SerializedName
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

/** BuzzAI sunucusu (server/ klasörü). Yapay zeka anahtarı uygulamada değil, orada durur. */
interface ApiService {
    @POST("v1/register")
    suspend fun register(@Body request: RegisterRequest): Response<Registration>

    @GET("v1/credits")
    suspend fun getCredits(@Header("Authorization") auth: String): Response<Credits>

    /** 200: görsel hazır, 202: iş açıldı, sonuç getGeneration ile sorulur. */
    @Multipart
    @POST("v1/generations")
    suspend fun createGeneration(
        @Header("Authorization") auth: String,
        @Part image: MultipartBody.Part,
        @Part("mode") mode: RequestBody,
        @Part("prompt") prompt: RequestBody,
        @Part("change_level") changeLevel: RequestBody
    ): Response<ResponseBody>

    /** 200: görsel hazır, 202: hâlâ işleniyor. */
    @GET("v1/generations/{id}")
    suspend fun getGeneration(@Header("Authorization") auth: String, @Path("id") id: String): Response<ResponseBody>
}

data class RegisterRequest(@SerializedName("device") val device: String)

data class Registration(
    @SerializedName("token") val token: String,
    @SerializedName("remaining") val remaining: Int,
    @SerializedName("limit") val limit: Int
)

data class Credits(
    @SerializedName("remaining") val remaining: Int,
    @SerializedName("limit") val limit: Int
)

data class GenerationJob(@SerializedName("id") val id: String?)

data class ErrorBody(@SerializedName("error") val error: String?)
