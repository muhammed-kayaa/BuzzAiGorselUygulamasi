package com.example.buzzai

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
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
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

data class StudioState(
    val concept: Concept,
    val note: String = "",
    val format: OutputFormat = OutputFormat.ORIGINAL,
    val changeLevel: Int = DEFAULT_CHANGE_LEVEL,
    val inputUri: String? = null,
    val resultUri: String? = null,
    val isGenerating: Boolean = false
) {
    companion object {
        const val DEFAULT_CHANGE_LEVEL = 30
    }
}

/**
 * Stüdyonun durumu ve üretim işi. Activity'ye bağlıdır; bu yüzden sekme değişince
 * veya ekran dönünce üretim iptal olmaz.
 */
class StudioViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences(ImageStore.PREFS_NAME, Context.MODE_PRIVATE)
    private val store = ImageStore(app)
    private val server = ServerSession(app)
    private val generator = ImageGenerator(app, store, server)
    private val notifier = GenerationNotifier(app)

    private val _state: MutableStateFlow<StudioState>
    val state: StateFlow<StudioState> get() = _state

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** Kullanıcıya bir kez gösterilecek mesajlar (MainActivity gösterir). */
    val messages = _messages.receiveAsFlow()

    /** Kalan günlük kredi; henüz sunucudan öğrenilmediyse null. */
    val credits: StateFlow<Credits?> get() = server.credits

    // Konsept değişince artar: eski üretimin sonucu yeni konseptin ekranına düşmesin
    private var session = 0

    init {
        store.migrateFromCache()
        _state = MutableStateFlow(
            StudioState(
                concept = Concept.fromTitle(prefs.getString(KEY_CONCEPT, null)),
                note = prefs.getString(KEY_NOTE, null).orEmpty(),
                format = OutputFormat.fromName(prefs.getString(KEY_FORMAT, null)),
                changeLevel = prefs.getInt(KEY_CHANGE_LEVEL, StudioState.DEFAULT_CHANGE_LEVEL),
                inputUri = savedFile(KEY_INPUT),
                resultUri = savedFile(ImageStore.KEY_RESULT)
            )
        )
        store.deleteInputsExcept(_state.value.inputUri)
    }

    private fun savedFile(key: String) =
        prefs.getString(key, null)?.takeIf { ImageStore.existingFile(it) != null }

    fun selectConcept(concept: Concept) = startOver(StudioState(concept))

    fun reset() = startOver(StudioState(Concept.FREE))

    private fun startOver(fresh: StudioState) {
        session++
        prefs.edit()
            .putString(KEY_CONCEPT, fresh.concept.title)
            .remove(KEY_NOTE).remove(KEY_FORMAT).remove(KEY_CHANGE_LEVEL)
            .remove(KEY_INPUT).remove(ImageStore.KEY_RESULT)
            .apply()
        _state.update { fresh.copy(isGenerating = it.isGenerating) }
    }

    fun setNote(note: String) {
        prefs.edit().putString(KEY_NOTE, note).apply()
        _state.update { it.copy(note = note) }
    }

    fun setFormat(format: OutputFormat) {
        prefs.edit().putString(KEY_FORMAT, format.name).apply()
        _state.update { it.copy(format = format) }
    }

    fun setChangeLevel(level: Int) {
        prefs.edit().putInt(KEY_CHANGE_LEVEL, level).apply()
        _state.update { it.copy(changeLevel = level) }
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
        val inputUri = current.inputUri
        if (inputUri == null) {
            _messages.trySend("Lütfen görsel yükleyin!")
            return
        }

        val request = GenerationRequest(inputUri, current.concept, current.note, current.format, current.changeLevel)
        val startedIn = session
        _state.update { it.copy(isGenerating = true) }
        notifier.showProcessing()

        viewModelScope.launch {
            var succeeded = false
            try {
                val resultUri = withContext(Dispatchers.IO) { generator.generate(request) }
                store.addToHistory(resultUri)
                succeeded = true

                if (startedIn == session) {
                    prefs.edit().putString(ImageStore.KEY_RESULT, resultUri).apply()
                    _state.update { it.copy(resultUri = resultUri) }
                    _messages.send("${current.concept.title} başarıyla uygulandı!")
                } else {
                    _messages.send("${current.concept.title} görselin hazır, Geçmiş'te bulabilirsin.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.send(readable(e))
            } finally {
                _state.update { it.copy(isGenerating = false) }
                if (succeeded) notifier.showDone() else notifier.cancel()
            }
            refreshCredits()
        }
    }

    /** Bağlantı yoksa sessizce geçer; kredi son bilinen haliyle kalır. */
    fun refreshCredits() {
        viewModelScope.launch {
            try {
                server.refreshCredits()
            } catch (e: IOException) {
                Log.w("BuzzAI", "Kredi alınamadı", e)
            }
        }
    }

    private fun readable(e: Exception): String = when (e) {
        is ServerException -> e.message.orEmpty()
        is UnknownHostException, is ConnectException, is SocketTimeoutException ->
            "Sunucuya ulaşılamadı, internet bağlantınızı kontrol edin."
        else -> "Hata: ${e.message}"
    }

    companion object {
        private const val KEY_CONCEPT = "SELECTED_STYLE_NAME"
        private const val KEY_NOTE = "STUDIO_ACIKLAMA"
        private const val KEY_FORMAT = "STUDIO_BOYUT"
        private const val KEY_CHANGE_LEVEL = "STUDIO_DEGISIM"
        private const val KEY_INPUT = "STUDIO_HAM_GORSEL"
    }
}
