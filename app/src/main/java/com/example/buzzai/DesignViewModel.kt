package com.example.buzzai

import android.app.Application
import android.graphics.Bitmap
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
import java.io.IOException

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

    private var isOpened = false

    /** Tasarımın yazılarıyla başlar; ekran dönünce yapılan değişiklikler korunur. */
    fun open(spec: DesignSpec) {
        if (isOpened) return
        isOpened = true
        _spec.value = spec
    }

    fun edit(change: (DesignSpec) -> DesignSpec) = _spec.update(change)

    /** Küçük önizleme; görsel açılamazsa null. */
    suspend fun preview(imageUri: String, brand: BrandKit, spec: DesignSpec): Bitmap? = withContext(Dispatchers.Default) {
        val source = previewSource ?: ImageStore.decode(imageUri, PREVIEW_SIDE)?.also { previewSource = it }
        source?.let { DesignRenderer(it, brand.logoBitmap(), brand, spec, getApplication()).render() }
    }

    fun save(imageUri: String, brand: BrandKit) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                val uri = withContext(Dispatchers.Default) {
                    val source = ImageStore.decode(imageUri) ?: throw IOException("Görsel bulunamadı")
                    val spec = _spec.value
                    store.saveDesign(DesignRenderer(source, brand.logoBitmap(), brand, spec, getApplication()).render(), imageUri, spec)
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

    private companion object {
        const val PREVIEW_SIDE = 900
    }
}
