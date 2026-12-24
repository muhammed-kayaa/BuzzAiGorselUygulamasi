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

    /** Ajansın yayınladığı referans tasarımlar, yeniden eskiye. */
    @GET("v1/designs")
    suspend fun getDesigns(@Header("Authorization") auth: String): Response<DesignList>

    /** 200: görsel hazır, 202: iş açıldı, sonuç getGeneration ile sorulur. */
    @Multipart
    @POST("v1/generations")
    suspend fun createGeneration(
        @Header("Authorization") auth: String,
        @Part image: MultipartBody.Part,
        @Part("mode") mode: RequestBody,
        @Part("prompt") prompt: RequestBody,
        @Part("change_level") changeLevel: RequestBody,
        @Part("design_id") designId: RequestBody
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

data class DesignList(@SerializedName("designs") val designs: List<Design>)

/** Ajansın hazırladığı referans tasarım. */
data class Design(
    @SerializedName("id") val id: String,
    @SerializedName("title") val title: String,
    @SerializedName("sector") val sector: String,
    @SerializedName("image") val image: String,
    /** false: kontenjanı başka işletmeler doldurdu. */
    @SerializedName("available") val available: Boolean,
    /** Ajansın seçtiği yazı stili; eski kayıtlarda yoktur. */
    @SerializedName("text") val text: TextStyle? = null
) {
    val imageUrl: String get() = BuildConfig.SERVER_URL.trimEnd('/') + image
}

data class GenerationJob(@SerializedName("id") val id: String?)

data class ErrorBody(@SerializedName("error") val error: String?)
