package com.example.buzzai

import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import com.example.buzzai.databinding.FragmentBrandBinding
import kotlinx.coroutines.launch

/** İşletme Bilgilerim: logo, ad, iletişim ve marka rengi. Yazdıkça kaydeder. */
class BrandFragment : Fragment() {

    private var _binding: FragmentBrandBinding? = null
    private val binding get() = _binding!!

    private val viewModel by lazy { ViewModelProvider(requireActivity())[BrandViewModel::class.java] }

    private val pickLogo = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) viewModel.setLogo(uri)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBrandBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val pick = View.OnClickListener {
            pickLogo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        binding.cardLogo.setOnClickListener(pick)
        binding.btnRemoveLogo.setOnClickListener { viewModel.removeLogo() }
        binding.btnDone.setOnClickListener { parentFragmentManager.popBackStack() }

        val brand = viewModel.brand.value
        bind(binding.etBrandName, brand.name, viewModel::setName)
        bind(binding.etPhone, brand.phone, viewModel::setPhone)
        bind(binding.etInstagram, brand.instagram, viewModel::setInstagram)
        COLORS.forEach { (color, name) -> binding.layoutColors.addView(swatch(color, name)) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.brand.collect { render(it) } }
                launch { viewModel.messages.collect { Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show() } }
            }
        }
    }

    private fun bind(field: EditText, value: String, save: (String) -> Unit) {
        field.setText(value)
        field.doAfterTextChanged { save(it.toString()) }
    }

    private fun render(brand: BrandKit) {
        binding.tvLogoHint.isVisible = brand.logo == null
        binding.btnRemoveLogo.isVisible = brand.logo != null
        if (brand.logo == null) Glide.with(this).clear(binding.ivLogo) else Glide.with(this).load(brand.logo).into(binding.ivLogo)

        for (i in COLORS.indices) {
            val swatch = binding.layoutColors.getChildAt(i)
            swatch.isSelected = COLORS[i].first == brand.color
            swatch.background = circle(COLORS[i].first, swatch.isSelected)
        }
    }

    private fun swatch(color: Int, name: String) = View(requireContext()).apply {
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(8) }
        contentDescription = name
        isFocusable = true
        setOnClickListener { viewModel.setColor(color) }
    }

    private fun circle(color: Int, selected: Boolean) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke(dp(if (selected) 4 else 1), if (selected) 0xFFFFFFFF.toInt() else 0xFF52525B.toInt())
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() { super.onDestroyView(); _binding = null }

    private companion object {
        val COLORS = listOf(
            BrandKit.DEFAULT_COLOR to "Mor",
            0xFFDC2626.toInt() to "Kırmızı",
            0xFFF97316.toInt() to "Turuncu",
            0xFFFACC15.toInt() to "Sarı",
            0xFF16A34A.toInt() to "Yeşil",
            0xFF2563EB.toInt() to "Mavi",
            0xFFEC4899.toInt() to "Pembe",
            0xFF111111.toInt() to "Siyah",
            0xFFFFFFFF.toInt() to "Beyaz"
        )
    }
}
