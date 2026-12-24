package com.example.buzzai

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.core.os.bundleOf
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.buzzai.databinding.FragmentResultBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Biten görsel veya video: karşılaştır, düzenle, indir, paylaş, sil. */
class ResultFragment : PageFragment() {

    private var _binding: FragmentResultBinding? = null
    private val binding get() = _binding!!

    private val imageUrl get() = arguments?.getString("imageUrl")

    private val isVideo get() = imageUrl?.let { ImageStore.isVideo(it) } == true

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

        imageUrl?.let { takeColorsFrom(it) }
        binding.topBar.tvBarTitle.text = if (isVideo) "Videon" else "Tasarımın"
        binding.topBar.btnAction.isVisible = true
        binding.topBar.btnAction.setOnClickListener { confirmDelete() }

        if (isVideo) {
            // Dosyadan okur; sessizdir ve başa sararak oynar
            binding.compareView.isVisible = false
            binding.videoView.isVisible = true
            binding.videoView.setVideoURI(Uri.parse(imageUrl))
            binding.videoView.setOnPreparedListener { it.isLooping = true }
        } else if (!imageUrl.isNullOrEmpty()) {
            Glide.with(this).load(imageUrl).into(binding.resultImageView)
        }
        val before = imageUrl?.let { ImageStore.beforeOf(it) }
        if (before != null) Glide.with(this).load(before).into(binding.beforeImageView)
        binding.compareView.isComparing = before != null
        binding.tvCompareHint.isVisible = before != null

        // Tasarımda yazısız haliyle ve yazılarıyla, yazısız görselde boş alanlarla açılır
        val url = imageUrl
        val recipe = url?.let { ImageStore.recipeOf(it) }
            ?: url?.takeIf { ImageStore.existingFile(it) != null && !ImageStore.isDesign(it) && !isVideo }?.let { Recipe(it, DesignSpec()) }
        binding.layoutEdit.isVisible = recipe != null
        if (recipe != null) {
            binding.btnDesign.text = if (recipe.source != url) "Yazıyı değiştir" else "Yazı ekle"
            binding.btnDesign.setOnClickListener { openOnTop(DesignFragment.of(recipe.source, recipe.spec)) }
            binding.btnVideo.setOnClickListener { openOnTop(VideoFragment.of(recipe.source, recipe.spec)) }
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

    override fun onStart() {
        super.onStart()
        if (isVideo) binding.videoView.start()
    }

    private fun confirmDelete() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (isVideo) "Video silinsin mi?" else "Tasarım silinsin mi?")
            .setMessage("Uygulamadan kalıcı olarak silinir. Galeriye indirdiğin kopya durur.")
            .setPositiveButton("Sil") { _, _ -> delete() }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun delete() {
        val uri = imageUrl ?: return
        ImageStore(requireContext()).delete(uri)
        ViewModelProvider(requireActivity())[StudioViewModel::class.java].forgetResult(uri)
        parentFragmentManager.popBackStack()
    }

    private fun needsStoragePermission() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
        ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) != PackageManager.PERMISSION_GRANTED

    private fun withImageFile(action: (File) -> Unit) {
        val file = imageUrl?.let { ImageStore.existingFile(it) }
        if (file != null) action(file) else toast(if (isVideo) "Video bulunamadı." else "Görsel bulunamadı.")
    }

    private fun saveToGallery(file: File) {
        val appContext = requireContext().applicationContext
        lifecycleScope.launch {
            val message = try {
                withContext(Dispatchers.IO) { copyToGallery(appContext, file) }
                if (isVideo) "Video galeriye kaydedildi." else "Görsel galeriye kaydedildi."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Kaydetme başarısız: ${e.message}"
            }
            Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
        }
    }

    private val mimeType get() = if (isVideo) "video/mp4" else "image/png"

    /** Ekrandaki kırpılmış hali değil, üretilen dosyanın kendisini kaydeder. */
    private fun copyToGallery(context: Context, file: File) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "BuzzAI_${System.currentTimeMillis()}.${file.extension}")
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, (if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/BuzzAI")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val collection = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = resolver.insert(collection, values)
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
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, if (isVideo) "Videoyu Paylaş" else "Görseli Paylaş"))
        } catch (e: Exception) {
            toast("Paylaşım hatası: ${e.message}")
        }
    }

    private fun toast(text: String) = Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        fun of(uri: String) = ResultFragment().apply { arguments = bundleOf("imageUrl" to uri) }
    }
}
