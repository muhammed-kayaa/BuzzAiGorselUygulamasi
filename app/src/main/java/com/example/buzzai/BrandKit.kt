package com.example.buzzai

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import java.io.File

/** İşletmenin tasarımlara eklenen kimliği. */
data class BrandKit(
    val name: String = "",
    val sector: String = "",
    val phone: String = "",
    val instagram: String = "",
    val color: Int = DEFAULT_COLOR,
    val logo: File? = null
) {
    val isEmpty get() = name.isBlank() && phone.isBlank() && instagram.isBlank() && logo == null

    fun logoBitmap(): Bitmap? = logo?.let { BitmapFactory.decodeFile(it.path) }

    /** Tasarımın altına yazılan satır, örn. "0555 123 45 67  ·  @kafem". */
    val contactLine: String
        get() = listOf(phone.trim(), handle(instagram)).filter { it.isNotEmpty() }.joinToString("  ·  ")

    companion object {
        const val DEFAULT_COLOR = 0xFFA855F7.toInt()

        /** "@kafem", "kafem" veya profil bağlantısını "@kafem" yapar. */
        fun handle(input: String): String {
            val name = input.trim().substringAfter("instagram.com/").substringBefore("?").trim('/', '@', ' ')
            return if (name.isEmpty()) "" else "@$name"
        }
    }
}

/** İşletme bilgilerini cihazda saklar; tasarım ve profil ekranları ortak kullanır. */
class BrandViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences(ImageStore.PREFS_NAME, Context.MODE_PRIVATE)
    private val logoDir get() = File(getApplication<Application>().filesDir, "brand").apply { mkdirs() }

    private val _brand = MutableStateFlow(
        BrandKit(
            name = prefs.getString(KEY_NAME, null).orEmpty(),
            sector = prefs.getString(KEY_SECTOR, null).orEmpty(),
            phone = prefs.getString(KEY_PHONE, null).orEmpty(),
            instagram = prefs.getString(KEY_INSTAGRAM, null).orEmpty(),
            color = prefs.getInt(KEY_COLOR, BrandKit.DEFAULT_COLOR),
            logo = prefs.getString(KEY_LOGO, null)?.let { File(logoDir, it) }?.takeIf { it.isFile }
        )
    )
    val brand: StateFlow<BrandKit> get() = _brand

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun setName(value: String) = save { it.copy(name = value) }
    fun setSector(value: String) = save { it.copy(sector = value) }
    fun setPhone(value: String) = save { it.copy(phone = value) }
    fun setInstagram(value: String) = save { it.copy(instagram = value) }
    fun setColor(value: Int) = save { it.copy(color = value) }

    /** Karşılama yalnızca ilk açılışta, bilgisi olmayan işletmeye gösterilir. */
    fun shouldWelcome() = brand.value.isEmpty && !prefs.getBoolean(KEY_WELCOMED, false)
    fun welcomed() = prefs.edit().putBoolean(KEY_WELCOMED, true).apply()

    fun removeLogo() {
        _brand.value.logo?.delete()
        save { it.copy(logo = null) }
    }

    fun setLogo(source: Uri) {
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) { importLogo(source) }
                _brand.value.logo?.delete()
                save { it.copy(logo = file) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.send("Logo yüklenemedi, başka bir görsel deneyin.")
            }
        }
    }

    /** Saydamlık bozulmasın diye PNG olarak, küçültülmüş saklanır. */
    private fun importLogo(source: Uri): File {
        val glide = Glide.with(getApplication<Application>())
        val load = glide.asBitmap().load(source)
            .downsample(DownsampleStrategy.AT_MOST)
            .disallowHardwareConfig()
            .skipMemoryCache(true)
            .diskCacheStrategy(DiskCacheStrategy.NONE)
            .submit(LOGO_SIDE, LOGO_SIDE)
        try {
            val file = File(logoDir, "logo_${System.currentTimeMillis()}.png")
            val bitmap = load.get()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return file
        } finally {
            glide.clear(load)
        }
    }

    private fun save(change: (BrandKit) -> BrandKit) {
        _brand.update(change)
        val kit = _brand.value
        prefs.edit()
            .putString(KEY_NAME, kit.name)
            .putString(KEY_SECTOR, kit.sector)
            .putString(KEY_PHONE, kit.phone)
            .putString(KEY_INSTAGRAM, kit.instagram)
            .putInt(KEY_COLOR, kit.color)
            .putString(KEY_LOGO, kit.logo?.name)
            .apply()
    }

    companion object {
        const val KEY_WELCOMED = "KARSILAMA_GOSTERILDI"
        private const val LOGO_SIDE = 512
        private const val KEY_NAME = "ISLETME_ADI"
        private const val KEY_SECTOR = "ISLETME_SEKTOR"
        private const val KEY_PHONE = "ISLETME_TELEFON"
        private const val KEY_INSTAGRAM = "ISLETME_INSTAGRAM"
        private const val KEY_COLOR = "ISLETME_RENK"
        private const val KEY_LOGO = "ISLETME_LOGO"
    }
}
