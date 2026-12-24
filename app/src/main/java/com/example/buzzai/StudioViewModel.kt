package com.example.buzzai

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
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
    /** Vitrinden seçilen tasarım; henüz seçilmediyse null. */
    val design: Design? = null,
    val spec: DesignSpec = DesignSpec(),
    val note: String = "",
    val format: OutputFormat = OutputFormat.PORTRAIT,
    val changeLevel: Int = DEFAULT_CHANGE_LEVEL,
    val inputUri: String? = null,
    val resultUri: String? = null,
    /** Üretilmekte olan tasarımın adı; kullanıcı bu sırada başka tasarım seçmiş olabilir. */
    val generatingTitle: String? = null
) {
    val isGenerating get() = generatingTitle != null
    val title get() = design?.title.orEmpty()

    companion object {
        const val DEFAULT_CHANGE_LEVEL = 30
    }
}

/** Vitrindeki tasarımlar. */
data class LibraryState(
    val designs: List<Design> = emptyList(),
    val isLoading: Boolean = false,
    val failed: Boolean = false
)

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

    private val _library = MutableStateFlow(LibraryState(designs = savedDesigns()))
    val library: StateFlow<LibraryState> get() = _library

    /** Vitrinde kalınan yer; sekme değişince kaybolmasın. */
    var shownSector: String? = null
    var shownPoster: String? = null

    // Tasarım değişince artar: eski üretimin sonucu yeni tasarımın ekranına düşmesin
    private var session = 0

    init {
        store.migrateFromCache()
        _state = MutableStateFlow(
            StudioState(
                design = fromJson<Design>(prefs.getString(KEY_DESIGN, null)),
                spec = fromJson<DesignSpec>(prefs.getString(KEY_SPEC, null)) ?: DesignSpec(),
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

    fun select(design: Design) {
        session++
        val fresh = StudioState(design, DesignSpec(style = design.text ?: TextStyle()))
        prefs.edit()
            .putString(KEY_DESIGN, Gson().toJson(design))
            .remove(KEY_SPEC).remove(KEY_NOTE).remove(KEY_FORMAT).remove(KEY_CHANGE_LEVEL)
            .remove(KEY_INPUT).remove(ImageStore.KEY_RESULT)
            .apply()
        _state.update { fresh.copy(generatingTitle = it.generatingTitle) }
    }

    fun editText(change: (DesignSpec) -> DesignSpec) {
        _state.update { it.copy(spec = change(it.spec)) }
        prefs.edit().putString(KEY_SPEC, Gson().toJson(_state.value.spec)).apply()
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

    /** Görseli üretir, işletmenin yazısını ve logosunu yerleştirir; sonuç paylaşmaya hazırdır. */
    fun generate(brand: BrandKit) {
        val current = _state.value
        if (current.isGenerating) return
        val design = current.design ?: return
        val inputUri = current.inputUri
        if (inputUri == null) {
            _messages.trySend("Önce ürününün fotoğrafını seç.")
            return
        }

        val request = GenerationRequest(inputUri, design, current.note, current.format, current.changeLevel, current.spec)
        val startedIn = session
        _state.update { it.copy(generatingTitle = current.title) }
        notifier.showProcessing()

        viewModelScope.launch {
            var succeeded = false
            try {
                val resultUri = withContext(Dispatchers.IO) { finish(generator.generate(request), brand, current.spec) }
                store.addToHistory(resultUri)
                succeeded = true

                if (startedIn == session) {
                    prefs.edit().putString(ImageStore.KEY_RESULT, resultUri).apply()
                    _state.update { it.copy(resultUri = resultUri) }
                }
                _messages.send("${current.title} hazır, Tasarımlarım'da bulabilirsin.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.send(readable(e))
            } finally {
                _state.update { it.copy(generatingTitle = null) }
                if (succeeded) notifier.showDone() else notifier.cancel()
            }
            refreshCredits()
        }
    }

    /** Yazılar yerleştirilemezse hakkı harcanmış görsel kaybolmaz, yazısız hali verilir. */
    private suspend fun finish(imageUri: String, brand: BrandKit, spec: DesignSpec): String = try {
        val source = ImageStore.decode(imageUri) ?: throw IOException("Görsel açılamadı")
        store.saveDesign(DesignRenderer(source, brand.logoBitmap(), brand, spec, getApplication()).render(), imageUri, spec)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("BuzzAI", "Yazılar yerleştirilemedi", e)
        _messages.send("Görsel hazır ama yazılar eklenemedi. Sonuç ekranından ekleyebilirsin.")
        imageUri
    }

    /** Silinen görsel stüdyoda da gösterilmesin. */
    fun forgetResult(uri: String) {
        if (_state.value.resultUri != uri) return
        prefs.edit().remove(ImageStore.KEY_RESULT).apply()
        _state.update { it.copy(resultUri = null) }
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

    /** Son liste cihazda saklanır; internet yokken vitrin boş kalmaz. */
    fun refreshDesigns() {
        if (_library.value.isLoading) return
        _library.update { it.copy(isLoading = true, failed = false) }
        viewModelScope.launch {
            try {
                val list = server.bodyOf(server.call { RetrofitClient.instance.getDesigns(it) })
                prefs.edit().putString(KEY_LIBRARY, Gson().toJson(list)).apply()
                _library.value = LibraryState(list.designs)
            } catch (e: IOException) {
                Log.w("BuzzAI", "Tasarımlar alınamadı", e)
                _library.update { it.copy(isLoading = false, failed = true) }
            }
        }
    }

    private fun savedDesigns() = fromJson<DesignList>(prefs.getString(KEY_LIBRARY, null))?.designs.orEmpty()

    private inline fun <reified T> fromJson(json: String?): T? =
        runCatching { Gson().fromJson(json, T::class.java) }.getOrNull()

    private fun readable(e: Exception): String = when (e) {
        is ServerException -> e.message.orEmpty()
        is UnknownHostException, is ConnectException, is SocketTimeoutException ->
            "Sunucuya ulaşılamadı, internet bağlantınızı kontrol edin."
        else -> "Hata: ${e.message}"
    }

    companion object {
        private const val KEY_SPEC = "STUDIO_YAZILAR"
        private const val KEY_DESIGN = "STUDIO_TASARIM"
        private const val KEY_LIBRARY = "TASARIM_LISTESI"
        private const val KEY_NOTE = "STUDIO_ACIKLAMA"
        private const val KEY_FORMAT = "STUDIO_BOYUT"
        private const val KEY_CHANGE_LEVEL = "STUDIO_DEGISIM"
        private const val KEY_INPUT = "STUDIO_HAM_GORSEL"
    }
}
