package com.example.buzzai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import com.google.gson.Gson
import kotlinx.coroutines.delay
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import java.io.ByteArrayOutputStream
import java.io.IOException

data class GenerationRequest(
    val inputUri: String,
    val design: Design,
    /** Sahneye ek istek; referansın sahne tarifi sunucuda eklenir. */
    val note: String,
    val format: OutputFormat,
    /** 0-100: düşükse ürün aynı kalır, yüksekse ortama uyar. */
    val changeLevel: Int,
    val spec: DesignSpec
) {
    /** Yazının altında kalmasın diye ürünün kaçınacağı kenarın payı. */
    val textShare get() = if (spec.template.hasText) 0.24f else 0f
}

/** Fotoğrafı hazırlar, sunucuya gönderir ve sonucu kaydeder. Arka plan thread'inde çağrılır. */
class ImageGenerator(
    private val context: Context,
    private val store: ImageStore,
    private val session: ServerSession
) {

    private val api get() = RetrofitClient.instance

    /** Kaydedilen sonucun adresini döndürür. */
    suspend fun generate(request: GenerationRequest): String {
        val photo = prepare(request).toJpeg()
        val image = MultipartBody.Part.createFormData("image", "image.jpg", photo.toRequestBody("image/jpeg".toMediaTypeOrNull()))

        val created = session.call { auth ->
            api.createGeneration(
                auth = auth,
                image = image,
                mode = textPart("background"),
                prompt = textPart(request.note.trim()),
                changeLevel = textPart(request.changeLevel.toString()),
                designId = textPart(request.design.id)
            )
        }
        val body = session.bodyOf(created)
        val result = if (created.code() == 202) awaitResult(jobId(body)) else body
        return store.saveResult(result.byteStream(), before = photo)
    }

    private fun jobId(body: ResponseBody): String =
        Gson().fromJson(body.string(), GenerationJob::class.java)?.id ?: throw ServerException(ServerSession.errorMessage(null))

    private suspend fun awaitResult(id: String): ResponseBody {
        var connectionErrors = 0
        repeat(MAX_POLLS) {
            delay(POLL_INTERVAL_MS)
            val response = try {
                session.call { auth -> api.getGeneration(auth, id) }
            } catch (e: ServerException) {
                throw e
            } catch (e: IOException) {
                // Kredisi harcanmış iş, anlık bağlantı kopmasında kaybolmasın
                if (++connectionErrors >= 3) throw e
                return@repeat
            }
            connectionErrors = 0
            if (response.code() != 202) return session.bodyOf(response)
            response.body()?.close()
        }
        throw ServerException("Üretim çok uzun sürdü, lütfen tekrar deneyin.")
    }

    private fun textPart(value: String) = value.toRequestBody("text/plain".toMediaTypeOrNull())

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
            val keepWhole = request.format != OutputFormat.ORIGINAL
            return if (keepWhole) fitInside(source, target, request) else cropTo(source, target)
        } finally {
            glide.clear(load)
        }
    }

    private fun cropTo(source: Bitmap, target: ImageSizing.Size): Bitmap =
        Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888).also { result ->
            Canvas(result).drawBitmap(source, centerCropRect(source, target), Rect(0, 0, target.width, target.height), smooth)
        }

    /** Fotoğrafın tamamını yazıya ayrılan kenarın dışına yerleştirir, boşluğu bulanık haliyle doldurur. */
    private fun fitInside(source: Bitmap, target: ImageSizing.Size, request: GenerationRequest): Bitmap {
        val result = Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val blurred = Bitmap.createScaledBitmap(cropTo(source, target), 12, 12, true)
        canvas.drawBitmap(blurred, null, Rect(0, 0, target.width, target.height), smooth)

        val free = target.copy(height = (target.height * (1 - request.textShare)).toInt())
        val fit = ImageSizing.fitSize(source.width, source.height, free)
        val left = (target.width - fit.width) / 2
        val top = (free.height - fit.height) / 2 + if (request.spec.style.position == "top") target.height - free.height else 0
        canvas.drawBitmap(source, null, Rect(left, top, left + fit.width, top + fit.height), smooth)
        return result
    }

    private fun centerCropRect(source: Bitmap, target: ImageSizing.Size): Rect {
        val crop = ImageSizing.cropSize(source.width, source.height, target)
        val left = (source.width - crop.width) / 2
        val top = (source.height - crop.height) / 2
        return Rect(left, top, left + crop.width, top + crop.height)
    }

    private fun Bitmap.toJpeg(): ByteArray =
        ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()

    companion object {
        private const val MAX_DECODE_SIDE = 2048
        private const val POLL_INTERVAL_MS = 10_000L
        private const val MAX_POLLS = 30 // 5 dakika
        private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    }
}
