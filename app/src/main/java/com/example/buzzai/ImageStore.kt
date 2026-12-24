package com.example.buzzai

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream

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

    fun saveResult(stream: InputStream): String =
        write(File(resultsDir, "result_${System.currentTimeMillis()}.png"), stream)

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

        /** "file://" adresinin dosyası; dosya yoksa veya adres dosya değilse null. */
        fun existingFile(uri: String): File? {
            val parsed = Uri.parse(uri)
            if (parsed.scheme != "file") return null
            return parsed.path?.let { File(it) }?.takeIf { it.isFile }
        }
    }
}
