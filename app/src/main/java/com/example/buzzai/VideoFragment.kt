package com.example.buzzai

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.core.view.isInvisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.buzzai.databinding.FragmentVideoBinding
import com.google.gson.Gson
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Tasarımı hareketli videoya çevirir. Telefonda üretilir, kredi harcamaz. */
class VideoFragment : PageFragment() {

    private var _binding: FragmentVideoBinding? = null
    private val binding get() = _binding!!

    private val viewModel by lazy { ViewModelProvider(this)[VideoViewModel::class.java] }
    private val brand get() = ViewModelProvider(requireActivity())[BrandViewModel::class.java].brand.value
    private val imageUrl get() = requireArguments().getString(ARG_IMAGE).orEmpty()
    private val spec by lazy { Gson().fromJson(requireArguments().getString(ARG_SPEC), DesignSpec::class.java) }

    private val motionChips = mapOf(R.id.chipZoomIn to Motion.ZOOM_IN, R.id.chipZoomOut to Motion.ZOOM_OUT, R.id.chipPan to Motion.PAN)
    private val durationChips = mapOf(R.id.chipShort to 5, R.id.chipMedium to 8, R.id.chipLong to 12)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentVideoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.topBar.tvBarTitle.text = "Hareketli video"
        takeColorsFrom(imageUrl)

        motionChips.forEach { (id, motion) -> view.findViewById<View>(id).setOnClickListener { viewModel.setMotion(motion) } }
        durationChips.forEach { (id, seconds) -> view.findViewById<View>(id).setOnClickListener { viewModel.setSeconds(seconds) } }
        binding.btnSaveVideo.setOnClickListener { viewModel.save(imageUrl, brand, spec) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect { render(it) } }
                launch {
                    viewModel.state.map { it.motion to it.seconds }.distinctUntilChanged().collectLatest { (motion, seconds) ->
                        binding.videoPreview.scene = viewModel.scene(imageUrl, brand, spec, motion, seconds)
                    }
                }
                launch {
                    viewModel.saved.collect { openOnTop(ResultFragment.of(it)) }
                }
                launch { viewModel.errors.collect { Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show() } }
            }
        }
    }

    private fun render(state: VideoState) {
        val isSaving = state.progress != null
        binding.chipGroupMotion.check(motionChips.entries.first { it.value == state.motion }.key)
        binding.chipGroupDuration.check(durationChips.entries.first { it.value == state.seconds }.key)
        (motionChips.keys + durationChips.keys).forEach { binding.root.findViewById<View>(it).isEnabled = !isSaving }

        binding.btnSaveVideo.isEnabled = !isSaving
        binding.btnSaveVideo.text = if (isSaving) "Hazırlanıyor %${state.progress}" else "Videoyu oluştur"
        binding.progressVideo.isInvisible = !isSaving
        binding.progressVideo.progress = state.progress ?: 0

        // Ekran kapanırsa kayıt yarım kalabilir
        val window = requireActivity().window
        if (isSaving) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        requireActivity().window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        _binding = null
    }

    companion object {
        private const val ARG_IMAGE = "imageUrl"
        private const val ARG_SPEC = "spec"

        fun of(imageUrl: String, spec: DesignSpec) = VideoFragment().apply {
            arguments = bundleOf(ARG_IMAGE to imageUrl, ARG_SPEC to Gson().toJson(spec))
        }
    }
}
