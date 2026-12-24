package com.example.buzzai

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.buzzai.databinding.FragmentDesignBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Görsele kampanya yazısı, fiyat ve işletme kimliği ekler. Kredi harcamaz. */
class DesignFragment : Fragment() {

    private var _binding: FragmentDesignBinding? = null
    private val binding get() = _binding!!

    private val viewModel by lazy { ViewModelProvider(this)[DesignViewModel::class.java] }
    private val brandViewModel by lazy { ViewModelProvider(requireActivity())[BrandViewModel::class.java] }
    private val imageUrl get() = requireArguments().getString("imageUrl").orEmpty()

    private val templateChips = mapOf(
        R.id.chipCampaign to DesignTemplate.CAMPAIGN,
        R.id.chipPrice to DesignTemplate.PRICE,
        R.id.chipNewProduct to DesignTemplate.NEW_PRODUCT,
        R.id.chipSignature to DesignTemplate.SIGNATURE
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDesignBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        templateChips.forEach { (chipId, template) ->
            view.findViewById<View>(chipId).setOnClickListener { viewModel.edit { it.copy(template = template) } }
        }
        bind(binding.etTitle, { it.title }) { spec, text -> spec.copy(title = text) }
        bind(binding.etSubtitle, { it.subtitle }) { spec, text -> spec.copy(subtitle = text) }
        bind(binding.etDiscount, { it.discount }) { spec, text -> spec.copy(discount = text) }
        bind(binding.etPrice, { it.price }) { spec, text -> spec.copy(price = text) }
        bind(binding.etOldPrice, { it.oldPrice }) { spec, text -> spec.copy(oldPrice = text) }

        binding.btnBrand.setOnClickListener { openOnTop(BrandFragment()) }
        binding.btnFinish.setOnClickListener { viewModel.save(imageUrl, brandViewModel.brand.value) }

        binding.btnVideo.setOnClickListener { openOnTop(VideoFragment.of(imageUrl, viewModel.spec.value)) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.spec.collect { showFields(it) } }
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
                        binding.btnFinish.text = if (it) "Kaydediliyor…" else "Görsel Olarak Bitir"
                    }
                }
                launch {
                    viewModel.saved.collect { openOnTop(ResultFragment().apply { arguments = Bundle().apply { putString("imageUrl", it) } }) }
                }
                launch { viewModel.errors.collect { Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show() } }
            }
        }
    }

    private fun bind(field: EditText, read: (DesignSpec) -> String, write: (DesignSpec, String) -> DesignSpec) {
        field.setText(read(viewModel.spec.value))
        field.doAfterTextChanged { text -> viewModel.edit { write(it, text.toString()) } }
    }

    private fun showFields(spec: DesignSpec) {
        templateChips.forEach { (chipId, template) -> if (template == spec.template) binding.chipGroupTemplate.check(chipId) }
        binding.layoutText.isVisible = spec.template.hasText
        binding.etDiscount.isVisible = spec.template.hasBadge
        binding.layoutPrice.isVisible = spec.template.hasPrice
    }

    override fun onDestroyView() { super.onDestroyView(); _binding = null }
}
