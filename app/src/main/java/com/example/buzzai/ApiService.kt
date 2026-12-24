package com.example.buzzai

import com.google.gson.annotations.SerializedName
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

interface ApiService {
    /** Fotoğrafın tamamını yeni tarzda çizer; görsel cevabın içinde döner. */
    @Multipart
    @POST("v2beta/stable-image/generate/sd3")
    suspend fun generateImage(
        @Header("Authorization") apiKey: String,
        @Header("Accept") accept: String = "image/*",
        @Part image: MultipartBody.Part,
        @Part("prompt") prompt: RequestBody,
        @Part("mode") mode: RequestBody,
        @Part("strength") strength: RequestBody,
        @Part("output_format") outputFormat: RequestBody
    ): Response<ResponseBody>

    /** Ürünü koruyup arka planı ve ışığı değiştirir; sonuç getResult ile sorulur. */
    @Multipart
    @POST("v2beta/stable-image/edit/replace-background-and-relight")
    suspend fun replaceBackground(
        @Header("Authorization") apiKey: String,
        @Header("Accept") accept: String = "application/json",
        @Part subjectImage: MultipartBody.Part,
        @Part("background_prompt") backgroundPrompt: RequestBody,
        @Part("preserve_original_subject") preserveOriginalSubject: RequestBody,
        @Part("output_format") outputFormat: RequestBody
    ): Response<GenerationJob>

    /** 202: hâlâ işleniyor, 200: görsel hazır. */
    @GET("v2beta/results/{id}")
    suspend fun getResult(
        @Header("Authorization") apiKey: String,
        @Header("Accept") accept: String = "image/*",
        @Path("id") id: String
    ): Response<ResponseBody>
}

data class GenerationJob(@SerializedName("id") val id: String?)
