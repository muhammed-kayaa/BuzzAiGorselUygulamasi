package com.example.buzzai

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.buzzai.databinding.FragmentResultBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class ResultFragment : Fragment() {

    private var _binding: FragmentResultBinding? = null
    private val binding get() = _binding!!

    private val imageUrl get() = arguments?.getString("imageUrl")

    // Sadece Android 7-9'da gerekir
    private val askStoragePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) withImageFile { saveToGallery(it) } else toast("Kaydetmek için depolama izni gerekiyor.")
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentResultBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        if (!imageUrl.isNullOrEmpty()) {
            Glide.with(this).load(imageUrl).into(binding.resultImageView)
        }
        val before = imageUrl?.let { ImageStore.beforeOf(it) }
        if (before != null) Glide.with(this).load(before).into(binding.beforeImageView)
        binding.compareView.isComparing = before != null
        binding.tvCompareHint.isVisible = before != null

        val url = imageUrl
        binding.btnDesign.isVisible = url != null && ImageStore.existingFile(url) != null && !ImageStore.isDesign(url)
        binding.btnDesign.setOnClickListener {
            openOnTop(DesignFragment().apply { arguments = Bundle().apply { putString("imageUrl", url) } })
        }

        binding.btnDownload.setOnClickListener {
            if (needsStoragePermission()) {
                askStoragePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                withImageFile { saveToGallery(it) }
            }
        }

        binding.btnShare.setOnClickListener { withImageFile { shareImage(it) } }
    }

    private fun needsStoragePermission() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
        ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) != PackageManager.PERMISSION_GRANTED

    private fun withImageFile(action: (File) -> Unit) {
        val file = imageUrl?.let { ImageStore.existingFile(it) }
        if (file != null) action(file) else toast("Görsel bulunamadı!")
    }

    private fun saveToGallery(file: File) {
        val appContext = requireContext().applicationContext
        lifecycleScope.launch {
            val message = try {
                withContext(Dispatchers.IO) { copyToGallery(appContext, file) }
                "Görsel galeriye kaydedildi! 📸"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Kaydetme başarısız: ${e.message}"
            }
            Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
        }
    }

    /** Ekrandaki kırpılmış hali değil, üretilen dosyanın kendisini kaydeder. */
    private fun copyToGallery(context: Context, file: File) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "BuzzAI_${System.currentTimeMillis()}.png")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/BuzzAI")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Galeri açılamadı")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("Galeriye yazılamadı")
            output.use { out -> file.inputStream().use { it.copyTo(out) } }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            }
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    // Dosyayı doğrudan paylaşır: izin gerekmez, galeriye fazladan kopya düşmez
    private fun shareImage(file: File) {
        try {
            val uri = FileProvider.getUriForFile(requireContext(), "${requireContext().packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Görseli Paylaş"))
        } catch (e: Exception) {
            toast("Paylaşım hatası: ${e.message}")
        }
    }

    private fun toast(text: String) = Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
