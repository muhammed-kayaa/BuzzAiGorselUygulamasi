package com.example.buzzai

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

/** Sunucudan gelen, kullanıcıya gösterilebilir hata. */
class ServerException(message: String) : IOException(message)

/** Sunucudaki hesabı tutar: ilk kullanımda cihazı kaydeder, kalan krediyi izler. */
class ServerSession(private val context: Context) {

    private val prefs = context.getSharedPreferences(ImageStore.PREFS_NAME, Context.MODE_PRIVATE)
    private val registering = Mutex()

    private val _credits = MutableStateFlow<Credits?>(null)
    /** Henüz sunucudan öğrenilmediyse null. */
    val credits: StateFlow<Credits?> get() = _credits

    suspend fun refreshCredits() {
        _credits.value = bodyOf(call { RetrofitClient.instance.getCredits(it) })
    }

    /** İsteği hesap anahtarıyla yapar; anahtar geçersizse bir kez yeniden kaydolur. */
    suspend fun <T> call(request: suspend (auth: String) -> Response<T>): Response<T> {
        if (BuildConfig.SERVER_URL.isBlank()) {
            throw ServerException("Sunucu adresi eksik: local.properties dosyasına BUZZAI_SERVER_URL ekleyin.")
        }
        val token = tokenOtherThan(null)
        val response = request("Bearer $token")
        return if (response.code() == 401) request("Bearer ${tokenOtherThan(token)}") else response
    }

    private suspend fun tokenOtherThan(rejected: String?): String = registering.withLock {
        val saved = prefs.getString(KEY_TOKEN, null)
        if (saved != null && saved != rejected) return saved

        val registration = bodyOf(RetrofitClient.instance.register(RegisterRequest(deviceId())))
        prefs.edit().putString(KEY_TOKEN, registration.token).apply()
        _credits.value = Credits(registration.remaining, registration.limit)
        registration.token
    }

    /**
     * Uygulama silinip kurulsa da aynı kalan kimlik; krediyi sıfırlamayı önler.
     * Sunucuya kimliğin kendisi değil özeti gider.
     */
    @SuppressLint("HardwareIds")
    private fun deviceId(): String {
        val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?: prefs.getString(KEY_FALLBACK_ID, null)
            ?: UUID.randomUUID().toString().also { prefs.edit().putString(KEY_FALLBACK_ID, it).apply() }
        return MessageDigest.getInstance("SHA-256").digest("buzzai:$id".toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    fun <T> bodyOf(response: Response<T>): T {
        val body = response.body()
        if (response.isSuccessful && body != null) return body
        throw ServerException(errorMessage(errorCode(response.errorBody()?.string())))
    }

    companion object {
        private const val KEY_TOKEN = "SERVER_TOKEN"
        private const val KEY_FALLBACK_ID = "DEVICE_FALLBACK_ID"

        private fun errorCode(body: String?): String? =
            runCatching { Gson().fromJson(body, ErrorBody::class.java)?.error }.getOrNull()

        fun errorMessage(code: String?): String = when (code) {
            "no_credits" -> "Bugünkü krediniz bitti, yarın yenilenecek."
            "design_full" -> "Bu tasarımın kontenjanı doldu, başka bir tasarım seçin."
            "design_not_found" -> "Bu tasarım artık yayında değil, başka bir tasarım seçin."
            "daily_limit" -> "Bugün çok yoğunuz, lütfen yarın tekrar deneyin."
            "busy" -> "Yapay zeka şu an yoğun, biraz sonra tekrar deneyin."
            "moderation" -> "Fotoğraf veya açıklama güvenlik filtresine takıldı. Krediniz iade edildi."
            "image_too_large" -> "Fotoğraf çok büyük."
            "too_many_devices" -> "Bu internet bağlantısından bugün çok fazla kayıt yapıldı."
            "upstream_error" -> "Görsel üretilemedi. Krediniz iade edildi."
            else -> "Sunucuda bir sorun oluştu, biraz sonra tekrar deneyin."
        }
    }
}
