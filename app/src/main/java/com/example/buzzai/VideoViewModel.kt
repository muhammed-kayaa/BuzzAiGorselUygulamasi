package com.example.buzzai

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

data class VideoState(
    val motion: Motion = Motion.ZOOM_IN,
    val seconds: Int = 5,
    /** Kayıt sürüyorsa yüzdesi. */
    val progress: Int? = null
)

/** Hareketli video ekranının ayarları ve kaydı. Sayfadan çıkılırsa kayıt iptal olur. */
class VideoViewModel(app: Application) : AndroidViewModel(app) {

    private val store = ImageStore(app)

    private val _state = MutableStateFlow(VideoState())
    val state: StateFlow<VideoState> get() = _state

    /** Kaydedilen videonun adresi. */
    private val _saved = Channel<String>(Channel.BUFFERED)
    val saved = _saved.receiveAsFlow()

    private val _errors = Channel<String>(Channel.BUFFERED)
    val errors = _errors.receiveAsFlow()

    private var renderer: DesignRenderer? = null

    fun setMotion(motion: Motion) = _state.update { it.copy(motion = motion) }
    fun setSeconds(seconds: Int) = _state.update { it.copy(seconds = seconds) }

    /** Görsel açılamazsa null. */
    suspend fun scene(imageUri: String, brand: BrandKit, spec: DesignSpec, motion: Motion, seconds: Int): VideoScene? {
        val ready = renderer ?: withContext(Dispatchers.IO) {
            ImageStore.decode(imageUri, MAX_SIDE)?.let { DesignRenderer(it, brand.logoBitmap(), brand, spec, getApplication()) }
        }?.also { renderer = it }
        return ready?.let { VideoScene(it, motion, seconds * 1000L) }
    }

    fun save(imageUri: String, brand: BrandKit, spec: DesignSpec) {
        val (motion, seconds, progress) = _state.value
        if (progress != null) return
        _state.update { it.copy(progress = 0) }
        viewModelScope.launch {
            val file = store.newVideoFile()
            try {
                withContext(Dispatchers.Default) {
                    // Önizleme aynı anda çizdiği için kayıt kendi kopyasını kullanır
                    val source = ImageStore.decode(imageUri, MAX_SIDE) ?: throw IOException("Görsel bulunamadı")
                    val scene = VideoScene(DesignRenderer(source, brand.logoBitmap(), brand, spec, getApplication()), motion, seconds * 1000L)
                    VideoEncoder(scene).encode(file) { percent ->
                        ensureActive()
                        _state.update { it.copy(progress = percent) }
                    }
                }
                _saved.send(store.addVideo(file))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("BuzzAI", "Video oluşturulamadı", e)
                _errors.send("Video oluşturulamadı. Tekrar deneyin.")
            } finally {
                file.delete()
                _state.update { it.copy(progress = null) }
            }
        }
    }

    private companion object {
        const val MAX_SIDE = 1920
    }
}
