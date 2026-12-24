package com.example.buzzai

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.buzzai.databinding.FragmentDesignBinding
import com.google.gson.Gson
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Görsele kampanya yazısı, fiyat ve işletme kimliği ekler. Kredi harcamaz. */
class DesignFragment : PageFragment() {

    private var _binding: FragmentDesignBinding? = null
    private val binding get() = _binding!!

    private val viewModel by lazy { ViewModelProvider(this)[DesignViewModel::class.java] }
    private val brandViewModel by lazy { ViewModelProvider(requireActivity())[BrandViewModel::class.java] }
    private val imageUrl get() = requireArguments().getString(ARG_IMAGE).orEmpty()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDesignBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.topBar.tvBarTitle.text = "Yazı ve logo"
        takeColorsFrom(imageUrl)

        viewModel.open(Gson().fromJson(requireArguments().getString(ARG_SPEC), DesignSpec::class.java))
        val fields = TextFields(binding.fields, viewModel::edit)
        fields.fill(viewModel.spec.value)

        binding.btnBrand.setOnClickListener { openOnTop(BrandFragment()) }
        binding.btnFinish.setOnClickListener { viewModel.save(imageUrl, brandViewModel.brand.value) }

        binding.btnVideo.setOnClickListener { openOnTop(VideoFragment.of(imageUrl, viewModel.spec.value)) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.spec.collect { fields.show(it) } }
                launch {
                    brandViewModel.brand.collect {
                        binding.btnBrand.text = if (it.isEmpty) "Logonu ve iletişim bilgilerini ekle" else "İşletme bilgilerimi düzenle"
                    }
                }
                launch {
                    // Hızlı yazarken yarım kalan çizim iptal edilir, son hali çizilir
                    combine(viewModel.spec, brandViewModel.brand) { spec, brand -> spec to brand }.collectLatest { (spec, brand) ->
                        viewModel.preview(imageUrl, brand, spec)?.let { binding.ivPreview.setImageBitmap(it) }
                    }
                }
                launch {
                    viewModel.isSaving.collect {
                        binding.btnFinish.isEnabled = !it
                        binding.btnFinish.text = if (it) "Kaydediliyor" else "Kaydet"
                    }
                }
                launch {
                    viewModel.saved.collect { openOnTop(ResultFragment.of(it)) }
                }
                launch { viewModel.errors.collect { Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show() } }
            }
        }
    }

    override fun onDestroyView() { super.onDestroyView(); _binding = null }

    companion object {
        private const val ARG_IMAGE = "imageUrl"
        private const val ARG_SPEC = "spec"

        /** [imageUrl] yazısız görseldir. */
        fun of(imageUrl: String, spec: DesignSpec) = DesignFragment().apply {
            arguments = bundleOf(ARG_IMAGE to imageUrl, ARG_SPEC to Gson().toJson(spec))
        }
    }
}
