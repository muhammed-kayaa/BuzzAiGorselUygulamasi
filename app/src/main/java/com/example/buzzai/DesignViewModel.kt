package com.example.buzzai

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.max

/** Tasarım ekranının yazıları ve çizimi. */
class DesignViewModel(app: Application) : AndroidViewModel(app) {

    private val store = ImageStore(app)

    private val _spec = MutableStateFlow(DesignSpec())
    val spec: StateFlow<DesignSpec> get() = _spec

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> get() = _isSaving

    /** Kaydedilen tasarımın adresi. */
    private val _saved = Channel<String>(Channel.BUFFERED)
    val saved = _saved.receiveAsFlow()

    private val _errors = Channel<String>(Channel.BUFFERED)
    val errors = _errors.receiveAsFlow()

    private var previewSource: Bitmap? = null

    fun edit(change: (DesignSpec) -> DesignSpec) = _spec.update(change)

    /** Küçük önizleme; görsel açılamazsa null. */
    suspend fun preview(imageUri: String, brand: BrandKit, spec: DesignSpec): Bitmap? = withContext(Dispatchers.Default) {
        val source = previewSource ?: decode(imageUri, PREVIEW_SIDE)?.also { previewSource = it }
        source?.let { DesignRenderer(it, logoOf(brand), brand, spec).render() }
    }

    fun save(imageUri: String, brand: BrandKit) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                val uri = withContext(Dispatchers.Default) {
                    val source = decode(imageUri, Int.MAX_VALUE) ?: throw IOException("Görsel bulunamadı")
                    store.saveDesign(DesignRenderer(source, logoOf(brand), brand, _spec.value).render())
                }
                store.addToHistory(uri)
                _saved.send(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errors.send("Tasarım kaydedilemedi: ${e.message}")
            } finally {
                _isSaving.value = false
            }
        }
    }

    private fun logoOf(brand: BrandKit): Bitmap? = brand.logo?.let { BitmapFactory.decodeFile(it.path) }

    private fun decode(imageUri: String, maxSide: Int): Bitmap? {
        val file: File = ImageStore.existingFile(imageUri) ?: return null
        val full = BitmapFactory.decodeFile(file.path) ?: return null
        val scale = maxSide.toFloat() / max(full.width, full.height)
        return if (scale >= 1) full
        else Bitmap.createScaledBitmap(full, (full.width * scale).toInt(), (full.height * scale).toInt(), true)
    }

    private companion object {
        const val PREVIEW_SIDE = 900
    }
}
