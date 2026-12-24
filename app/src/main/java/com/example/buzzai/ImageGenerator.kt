package com.example.buzzai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import kotlinx.coroutines.delay
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale

data class GenerationRequest(
    val inputUri: String,
    val concept: Concept,
    val note: String,
    val format: OutputFormat,
    /** 0-100: düşükse orijinale yakın, yüksekse daha farklı. */
    val changeLevel: Int
)

/** Fotoğrafı hazırlar, yapay zekaya gönderir ve sonucu kaydeder. Arka plan thread'inde çağrılır. */
class ImageGenerator(private val context: Context, private val store: ImageStore) {

    private val api get() = RetrofitClient.instance
    private val apiKey = "Bearer ${BuildConfig.STABILITY_API_KEY}"

    /** Kaydedilen sonucun adresini döndürür. */
    suspend fun generate(request: GenerationRequest): String {
        val input = prepare(request)
        val png = input.encode(Bitmap.CompressFormat.PNG, 100)
        val prompt = request.concept.promptWith(request.note)

        val body = when (request.concept.mode) {
            GenerationMode.BACKGROUND -> replaceBackground(png, prompt, request.changeLevel)
            GenerationMode.RESTYLE -> restyle(png, prompt, request.changeLevel)
        }
        return store.saveResult(body.byteStream(), before = input.encode(Bitmap.CompressFormat.JPEG, 85))
    }

    private suspend fun restyle(png: ByteArray, prompt: String, changeLevel: Int): ResponseBody =
        bodyOf(
            api.generateImage(
                apiKey = apiKey,
                image = imagePart("image", png),
                prompt = textPart(prompt),
                mode = textPart("image-to-image"),
                strength = textPart(decimal(0.30 + 0.5 * changeLevel / 100)),
                outputFormat = textPart("png")
            )
        )

    private suspend fun replaceBackground(png: ByteArray, prompt: String, changeLevel: Int): ResponseBody {
        val job = bodyOf(
            api.replaceBackground(
                apiKey = apiKey,
                subjectImage = imagePart("subject_image", png),
                backgroundPrompt = textPart(prompt),
                preserveOriginalSubject = textPart(decimal(1 - 0.5 * changeLevel / 100)),
                outputFormat = textPart("png")
            )
        )
        return awaitResult(job.id ?: throw IOException("Sunucu iş numarası vermedi"))
    }

    private suspend fun awaitResult(id: String): ResponseBody {
        var connectionErrors = 0
        repeat(MAX_POLLS) {
            delay(POLL_INTERVAL_MS)
            val response = try {
                api.getResult(apiKey = apiKey, id = id)
            } catch (e: IOException) {
                // Ücreti ödenmiş iş, anlık bağlantı kopmasında kaybolmasın
                if (++connectionErrors >= 3) throw e
                return@repeat
            }
            connectionErrors = 0
            if (response.code() != 202) return bodyOf(response)
        }
        throw IOException("Üretim çok uzun sürdü, lütfen tekrar deneyin.")
    }

    private fun <T> bodyOf(response: Response<T>): T {
        val body = response.body()
        if (response.isSuccessful && body != null) return body
        throw IOException(errorMessage(response.code(), response.errorBody()?.string().orEmpty()))
    }

    private fun imagePart(name: String, png: ByteArray) =
        MultipartBody.Part.createFormData(name, "image.png", png.toRequestBody("image/png".toMediaTypeOrNull()))

    private fun textPart(value: String) = value.toRequestBody("text/plain".toMediaTypeOrNull())

    // Türkçe telefonda "0,45" yazılmasın
    private fun decimal(value: Double) = String.format(Locale.US, "%.2f", value)

    /** Glide fotoğrafın yönünü (EXIF) düzeltir ve dev fotoğrafları belleği doldurmadan açar. */
    private fun prepare(request: GenerationRequest): Bitmap {
        val glide = Glide.with(context)
        val load = glide.asBitmap()
            .load(request.inputUri)
            .downsample(DownsampleStrategy.AT_MOST)
            .disallowHardwareConfig()
            .skipMemoryCache(true)
            .diskCacheStrategy(DiskCacheStrategy.NONE)
            .submit(MAX_DECODE_SIDE, MAX_DECODE_SIDE)
        try {
            val source = load.get()
            val target = request.format.size ?: ImageSizing.targetSize(source.width, source.height)
            // Arka plan zaten değişeceği için ürün kırpılmaz, etrafı doldurulur
            val keepWhole = request.format != OutputFormat.ORIGINAL && request.concept.mode == GenerationMode.BACKGROUND
            return if (keepWhole) fitInside(source, target) else cropTo(source, target)
        } finally {
            glide.clear(load)
        }
    }

    private fun cropTo(source: Bitmap, target: ImageSizing.Size): Bitmap =
        Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888).also { result ->
            Canvas(result).drawBitmap(source, centerCropRect(source, target), Rect(0, 0, target.width, target.height), smooth)
        }

    /** Fotoğrafın tamamını ortalar, boşluğu bulanık haliyle doldurur. */
    private fun fitInside(source: Bitmap, target: ImageSizing.Size): Bitmap {
        val result = Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val blurred = Bitmap.createScaledBitmap(cropTo(source, target), 12, 12, true)
        canvas.drawBitmap(blurred, null, Rect(0, 0, target.width, target.height), smooth)

        val fit = ImageSizing.fitSize(source.width, source.height, target)
        val left = (target.width - fit.width) / 2
        val top = (target.height - fit.height) / 2
        canvas.drawBitmap(source, null, Rect(left, top, left + fit.width, top + fit.height), smooth)
        return result
    }

    private fun centerCropRect(source: Bitmap, target: ImageSizing.Size): Rect {
        val crop = ImageSizing.cropSize(source.width, source.height, target)
        val left = (source.width - crop.width) / 2
        val top = (source.height - crop.height) / 2
        return Rect(left, top, left + crop.width, top + crop.height)
    }

    private fun Bitmap.encode(format: Bitmap.CompressFormat, quality: Int): ByteArray =
        ByteArrayOutputStream().also { compress(format, quality, it) }.toByteArray()

    companion object {
        private const val MAX_DECODE_SIDE = 2048
        private const val POLL_INTERVAL_MS = 10_000L
        private const val MAX_POLLS = 30 // 5 dakika
        private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        fun errorMessage(code: Int, body: String): String = when {
            code == 401 -> "API anahtarı geçersiz."
            code == 402 -> "Stability hesabında kredi kalmamış."
            code == 403 && "moderation" in body -> "Fotoğraf veya açıklama güvenlik filtresine takıldı."
            code == 429 -> "Çok fazla istek gönderildi, biraz sonra tekrar deneyin."
            code >= 500 -> "Yapay zeka servisi şu an cevap vermiyor, biraz sonra tekrar deneyin."
            else -> "Sunucu isteği kabul etmedi ($code). ${body.take(200)}".trim()
        }
    }
}
