package com.example.buzzai

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException

data class StudioState(
    val styleName: String,
    val stylePrompt: String,
    val inputUri: String?,
    val resultUri: String?,
    val isGenerating: Boolean = false
)

/**
 * Stüdyonun durumu ve üretim işi. Activity'ye bağlıdır; bu yüzden sekme değişince
 * veya ekran dönünce üretim iptal olmaz.
 */
class StudioViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences(ImageStore.PREFS_NAME, Context.MODE_PRIVATE)
    private val store = ImageStore(app)
    private val credits = CreditManager(prefs)
    private val notifier = GenerationNotifier(app)

    private val _state: MutableStateFlow<StudioState>
    val state: StateFlow<StudioState> get() = _state

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** Kullanıcıya bir kez gösterilecek mesajlar (MainActivity gösterir). */
    val messages = _messages.receiveAsFlow()

    // Konsept değişince artar: eski üretimin sonucu yeni konseptin ekranına düşmesin
    private var session = 0

    init {
        store.migrateFromCache()
        _state = MutableStateFlow(
            StudioState(
                styleName = prefs.getString(KEY_STYLE_NAME, null) ?: DEFAULT_STYLE_NAME,
                stylePrompt = prefs.getString(KEY_STYLE, null) ?: DEFAULT_PROMPT,
                inputUri = savedFile(KEY_INPUT),
                resultUri = savedFile(ImageStore.KEY_RESULT)
            )
        )
        store.deleteInputsExcept(_state.value.inputUri)
    }

    private fun savedFile(key: String) =
        prefs.getString(key, null)?.takeIf { ImageStore.existingFile(it) != null }

    fun selectStyle(prompt: String, name: String) {
        prefs.edit().putString(KEY_STYLE, prompt).putString(KEY_STYLE_NAME, name).apply()
        clearImages(name, prompt)
    }

    fun reset() {
        prefs.edit().remove(KEY_STYLE).remove(KEY_STYLE_NAME).apply()
        clearImages(DEFAULT_STYLE_NAME, DEFAULT_PROMPT)
    }

    private fun clearImages(name: String, prompt: String) {
        session++
        prefs.edit().remove(KEY_INPUT).remove(ImageStore.KEY_RESULT).apply()
        _state.update { it.copy(styleName = name, stylePrompt = prompt, inputUri = null, resultUri = null) }
    }

    fun pickImage(source: Uri) {
        val startedIn = session
        viewModelScope.launch {
            try {
                val uri = withContext(Dispatchers.IO) { store.importInput(source) }
                if (startedIn != session) return@launch
                prefs.edit().putString(KEY_INPUT, uri).apply()
                _state.update { it.copy(inputUri = uri) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.send("Fotoğraf yüklenemedi: ${e.message}")
            }
        }
    }

    fun generate() {
        val current = _state.value
        if (current.isGenerating) return
        val problem = when {
            current.inputUri == null -> "Lütfen görsel yükleyin!"
            credits.remaining() <= 0 -> "Krediniz bitti!"
            BuildConfig.STABILITY_API_KEY.isBlank() -> "API anahtarı eksik: local.properties dosyasına STABILITY_API_KEY ekleyin."
            else -> null
        }
        if (problem != null) {
            _messages.trySend(problem)
            return
        }

        val startedIn = session
        _state.update { it.copy(isGenerating = true) }
        notifier.showProcessing()

        viewModelScope.launch {
            var succeeded = false
            try {
                val resultUri = withContext(Dispatchers.IO) { requestImage(current.inputUri!!, current.stylePrompt) }
                credits.spendOne()
                store.addToHistory(resultUri)
                succeeded = true

                if (startedIn == session) {
                    prefs.edit().putString(ImageStore.KEY_RESULT, resultUri).apply()
                    _state.update { it.copy(resultUri = resultUri) }
                    _messages.send("${current.styleName} başarıyla uygulandı!")
                } else {
                    _messages.send("${current.styleName} görselin hazır, Geçmiş'te bulabilirsin.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.send("Hata: ${e.message}")
            } finally {
                _state.update { it.copy(isGenerating = false) }
                if (succeeded) notifier.showDone() else notifier.cancel()
            }
        }
    }

    private suspend fun requestImage(inputUri: String, prompt: String): String {
        val response = RetrofitClient.instance.generateImage(
            apiKey = "Bearer ${BuildConfig.STABILITY_API_KEY}",
            image = MultipartBody.Part.createFormData(
                "image", "image.png", preparePng(inputUri).toRequestBody("image/png".toMediaTypeOrNull())
            ),
            prompt = textPart(prompt),
            mode = textPart("image-to-image"),
            strength = textPart("0.45"), // Düşük tutuldu ki sonuç orijinale benzesin
            outputFormat = textPart("png")
        )
        val body = response.body()
        if (!response.isSuccessful || body == null) {
            throw IOException(response.errorBody()?.string()?.takeIf { it.isNotBlank() } ?: "Sunucu kodu ${response.code()}")
        }
        return store.saveResult(body.byteStream())
    }

    private fun textPart(value: String) = value.toRequestBody("text/plain".toMediaTypeOrNull())

    /** Glide fotoğrafın yönünü (EXIF) düzeltir ve dev fotoğrafları belleği doldurmadan açar. */
    private fun preparePng(uri: String): ByteArray {
        val glide = Glide.with(getApplication<Application>())
        val request = glide.asBitmap()
            .load(uri)
            .downsample(DownsampleStrategy.AT_MOST)
            .disallowHardwareConfig()
            .skipMemoryCache(true)
            .diskCacheStrategy(DiskCacheStrategy.NONE)
            .submit(MAX_DECODE_SIDE, MAX_DECODE_SIDE)
        try {
            val source = request.get()
            val target = ImageSizing.targetSize(source.width, source.height)
            val crop = ImageSizing.cropSize(source.width, source.height, target)
            val cropped = Bitmap.createBitmap(
                source, (source.width - crop.width) / 2, (source.height - crop.height) / 2, crop.width, crop.height
            )
            val scaled = Bitmap.createScaledBitmap(cropped, target.width, target.height, true)
            return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        } finally {
            glide.clear(request)
        }
    }

    companion object {
        private const val KEY_STYLE = "SELECTED_STYLE"
        private const val KEY_STYLE_NAME = "SELECTED_STYLE_NAME"
        private const val KEY_INPUT = "STUDIO_HAM_GORSEL"
        private const val DEFAULT_STYLE_NAME = "Serbest Üretim"
        private const val DEFAULT_PROMPT = "Cinematic high-end product photography"
        private const val MAX_DECODE_SIDE = 2048
    }
}
