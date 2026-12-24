package com.example.buzzai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.gson.Gson
import java.io.File
import java.io.IOException
import java.io.InputStream

/** Bitmiş tasarımın yeniden düzenlenmesi için gerekenler. */
data class Recipe(val source: String, val spec: DesignSpec)

/**
 * Görselleri uygulamanın kalıcı klasöründe tutar.
 * cacheDir kullanılmaz: Android yer açmak için orayı istediği an silebilir.
 */
class ImageStore(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val resultsDir get() = File(context.filesDir, "results").apply { mkdirs() }
    private val inputsDir get() = File(context.filesDir, "inputs").apply { mkdirs() }

    /** Galeriden seçilen fotoğrafı kopyalar; galeri izni uygulama kapanınca düşer. */
    fun importInput(source: Uri): String {
        val file = File(inputsDir, "input_${System.currentTimeMillis()}")
        val stream = context.contentResolver.openInputStream(source) ?: throw IOException("Fotoğraf açılamadı")
        return write(file, stream)
    }

    /** Sonucu ve karşılaştırma için gönderilen fotoğrafı ("önce") yan yana kaydeder. */
    fun saveResult(stream: InputStream, before: ByteArray): String {
        val name = "result_${System.currentTimeMillis()}"
        val uri = write(File(resultsDir, "$name.png"), stream)
        write(File(resultsDir, name + BEFORE_SUFFIX), before.inputStream())
        return uri
    }

    /** Yazı ve logo eklenmiş tasarımı, sonradan düzenlenebilsin diye yazısız haliyle bağlantılı kaydeder. */
    fun saveDesign(bitmap: Bitmap, sourceUri: String, spec: DesignSpec): String {
        val file = File(resultsDir, "$DESIGN_PREFIX${System.currentTimeMillis()}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        recipeFile(file).writeText(Gson().toJson(Recipe(sourceUri, spec)))
        return Uri.fromFile(file).toString()
    }

    /** Kayıt bitince [addVideo] ile adlandırılacak geçici dosya; yarım kalan video listeye karışmaz. */
    fun newVideoFile(): File {
        resultsDir.listFiles { file -> file.name.endsWith(PARTIAL_SUFFIX) }?.forEach { it.delete() }
        return File(resultsDir, "video_${System.currentTimeMillis()}$VIDEO_SUFFIX$PARTIAL_SUFFIX")
    }

    /** Tamamlanan videoyu listeye ekler, adresini döner. */
    fun addVideo(partial: File): String {
        val file = File(partial.path.removeSuffix(PARTIAL_SUFFIX))
        if (!partial.renameTo(file)) throw IOException("Video kaydedilemedi")
        return Uri.fromFile(file).toString().also { addToHistory(it) }
    }

    private fun write(file: File, stream: InputStream): String {
        try {
            stream.use { input -> file.outputStream().use { input.copyTo(it) } }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        return Uri.fromFile(file).toString()
    }

    fun history(): List<String> = readHistory().filter { existingFile(it) != null }

    fun addToHistory(uri: String) = writeHistory(listOf(uri) + readHistory())

    /** Görseli veya videoyu kalıcı olarak siler; yazısız hali başka tasarımda kullanılmıyorsa onu da siler. */
    fun delete(uri: String) {
        val source = recipeOf(uri)?.source ?: uri
        existingFile(uri)?.let { recipeFile(it).delete(); it.delete() }
        val rest = readHistory() - uri
        writeHistory(rest)
        if (source !in rest && rest.none { recipeOf(it)?.source == source }) {
            beforeOf(source)?.delete()
            existingFile(source)?.delete()
        }
    }

    /** Kullanılmayan eski ham fotoğrafları siler. */
    fun deleteInputsExcept(keepUri: String?) {
        val keep = keepUri?.let { existingFile(it) }
        inputsDir.listFiles()?.filter { it != keep }?.forEach { it.delete() }
    }

    /** Eski sürümün cacheDir'e yazdığı sonuçları kalıcı klasöre taşır. */
    fun migrateFromCache() {
        val old = readHistory()
        val moved = old.associateWith { moveOutOfCache(it) }
        if (moved.any { (before, after) -> before != after }) {
            writeHistory(old.mapNotNull { moved[it] })
            prefs.getString(KEY_RESULT, null)?.let { current ->
                prefs.edit().putString(KEY_RESULT, moved[current] ?: current).apply()
            }
        }
    }

    private fun moveOutOfCache(uri: String): String? {
        val file = existingFile(uri) ?: return null
        if (file.parentFile != context.cacheDir) return uri
        val target = File(resultsDir, file.name)
        return if (file.renameTo(target)) Uri.fromFile(target).toString() else uri
    }

    private fun readHistory(): List<String> =
        prefs.getString(KEY_HISTORY, "").orEmpty().split(",").filter { it.isNotBlank() }

    private fun writeHistory(items: List<String>) =
        prefs.edit().putString(KEY_HISTORY, items.joinToString(",")).apply()

    companion object {
        const val PREFS_NAME = "BuzzAI_Prefs"
        const val KEY_RESULT = "STUDIO_URETILEN_GORSEL"
        private const val KEY_HISTORY = "BUZZAI_HISTORY"
        private const val DESIGN_PREFIX = "design_"
        private const val VIDEO_SUFFIX = ".mp4"
        private const val PARTIAL_SUFFIX = ".part"
        private const val BEFORE_SUFFIX = "_before.jpg"

        /** Üstünde zaten yazı ve logo var mı? */
        fun isDesign(uri: String) = existingFile(uri)?.name?.startsWith(DESIGN_PREFIX) == true

        /** Tasarımın yazısız hali ve yazıları; yazısız görselde veya eski sürümün tasarımında null. */
        fun recipeOf(uri: String): Recipe? = existingFile(uri)
            ?.let { recipeFile(it) }?.takeIf { it.isFile }
            ?.let { runCatching { Gson().fromJson(it.readText(), Recipe::class.java) }.getOrNull() }
            ?.takeIf { existingFile(it.source) != null }

        private fun recipeFile(design: File) = File(design.parentFile, design.nameWithoutExtension + ".json")

        fun isVideo(uri: String) = uri.endsWith(VIDEO_SUFFIX)

        /** Kayıtlı görseli açar; uzun kenarı [maxSide] değerini aşarsa küçültür. */
        fun decode(uri: String, maxSide: Int = Int.MAX_VALUE): Bitmap? {
            val full = BitmapFactory.decodeFile((existingFile(uri) ?: return null).path) ?: return null
            val scale = maxSide.toFloat() / maxOf(full.width, full.height)
            return if (scale >= 1) full
            else Bitmap.createScaledBitmap(full, (full.width * scale).toInt(), (full.height * scale).toInt(), true)
        }

        /** Sonucun "önce" fotoğrafı; eski sürümde üretilenlerde yoktur. */
        fun beforeOf(resultUri: String): File? = existingFile(recipeOf(resultUri)?.source ?: resultUri)
            ?.let { File(it.parentFile, it.nameWithoutExtension + BEFORE_SUFFIX) }
            ?.takeIf { it.isFile }

        /** "file://" adresinin dosyası; dosya yoksa veya adres dosya değilse null. */
        fun existingFile(uri: String): File? {
            val parsed = Uri.parse(uri)
            if (parsed.scheme != "file") return null
            return parsed.path?.let { File(it) }?.takeIf { it.isFile }
        }
    }
}
