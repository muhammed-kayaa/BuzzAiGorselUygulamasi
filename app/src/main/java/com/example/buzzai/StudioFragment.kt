package com.example.buzzai

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import com.example.buzzai.databinding.FragmentStudioBinding
import kotlinx.coroutines.launch

class StudioFragment : Fragment() {

    private var _binding: FragmentStudioBinding? = null
    private val binding get() = _binding!!

    private val viewModel by lazy { ViewModelProvider(requireActivity())[StudioViewModel::class.java] }

    private val pickMedia = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) viewModel.pickImage(uri)
    }

    // İzin verilmese de üretim yapılır, sadece bildirim gösterilmez
    private val askNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.generate() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentStudioBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(it) }
            }
        }

        // YENİLE/SIFIRLA BUTONU
        binding.btnRefreshConcept.setOnClickListener {
            viewModel.reset()
            Toast.makeText(requireContext(), "Stüdyo Sıfırlandı!", Toast.LENGTH_SHORT).show()
        }

        val pick = View.OnClickListener {
            pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        binding.pickImageButton.setOnClickListener(pick)
        binding.cardInput.setOnClickListener(pick)

        // AYARLAR
        formatChips.forEach { (chipId, format) ->
            view.findViewById<View>(chipId).setOnClickListener { viewModel.setFormat(format) }
        }
        binding.sliderChange.addOnChangeListener { _, value, fromUser ->
            if (fromUser) viewModel.setChangeLevel(value.toInt())
        }
        binding.etNote.setText(viewModel.state.value.note)
        binding.etNote.doAfterTextChanged {
            val text = it.toString()
            if (text != viewModel.state.value.note) viewModel.setNote(text)
        }

        // Sonuca tıklayınca büyüt (hide & add tekniği ile sayfa ölmez)
        binding.cardResult.setOnClickListener {
            val resultUri = viewModel.state.value.resultUri ?: return@setOnClickListener
            parentFragmentManager.beginTransaction()
                .hide(this@StudioFragment)
                .add(R.id.fragment_container, ResultFragment().apply { arguments = bundleOf("imageUrl" to resultUri) })
                .addToBackStack(null)
                .commit()
        }

        binding.sendImageButton.setOnClickListener {
            if (viewModel.state.value.inputUri != null && shouldAskNotificationPermission()) {
                askNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.generate()
            }
        }
    }

    private fun render(state: StudioState) {
        binding.tvActiveStyleName.text = state.title
        binding.tvModeDescription.text = state.description
        binding.ivDesignPreview.isVisible = state.design != null
        binding.ivActiveStyleIcon.isVisible = state.design == null
        showImage(binding.ivDesignPreview, state.design?.imageUrl)
        formatChips.forEach { (chipId, format) -> if (format == state.format) binding.chipGroupFormat.check(chipId) }
        binding.sliderChange.value = state.changeLevel.toFloat()
        // Yazarken imleç başa dönmesin diye sadece dışarıdan değişince (sıfırlama) yazılır
        if (binding.etNote.text.toString() != state.note) binding.etNote.setText(state.note)

        showImage(binding.imageView, state.inputUri)
        binding.layoutPickHint.isVisible = state.inputUri == null
        binding.layoutResult.isVisible = state.resultUri != null
        showImage(binding.ivResult, state.resultUri)

        binding.progressIndicator.isVisible = state.isGenerating
        binding.sendImageButton.isEnabled = !state.isGenerating
        binding.sendImageButton.text = if (state.isGenerating) "Üretiliyor…" else "Bu Tarzda Üret"
        binding.pickImageButton.isEnabled = !state.isGenerating
        binding.cardInput.isEnabled = !state.isGenerating
    }

    private fun showImage(target: ImageView, uri: String?) {
        if (uri == null) Glide.with(this).clear(target) else Glide.with(this).load(uri).into(target)
    }

    private fun shouldAskNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val wanted = requireContext().getSharedPreferences(ImageStore.PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(GenerationNotifier.KEY_ENABLED, true)
        return wanted && ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED
    }

    private val formatChips = mapOf(
        R.id.chipOriginal to OutputFormat.ORIGINAL,
        R.id.chipSquare to OutputFormat.SQUARE,
        R.id.chipPortrait to OutputFormat.PORTRAIT,
        R.id.chipStory to OutputFormat.STORY
    )

    override fun onDestroyView() { super.onDestroyView(); _binding = null }
}
