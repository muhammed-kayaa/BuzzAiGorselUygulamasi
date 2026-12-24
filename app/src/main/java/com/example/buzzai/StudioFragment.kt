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
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import com.example.buzzai.databinding.FragmentStudioBinding
import kotlinx.coroutines.launch

/** İşletmenin ürününü, yazısını ve logosunu verip seçtiği tasarımın kendine özel halini ürettiği sayfa. */
class StudioFragment : PageFragment() {

    private var _binding: FragmentStudioBinding? = null
    private val binding get() = _binding!!

    private val viewModel by lazy { ViewModelProvider(requireActivity())[StudioViewModel::class.java] }

    private val brand by lazy { ViewModelProvider(requireActivity())[BrandViewModel::class.java] }
    private lateinit var fields: TextFields

    /** Kendiliğinden açılmış son sonuç; geri dönünce yeniden açılmasın. */
    private var openedResult: String? = null
    private var showsDetails = false

    private val pickMedia = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) viewModel.pickImage(uri)
    }

    // İzin verilmese de üretim yapılır, sadece bildirim gösterilmez
    private val askNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.generate(brand.brand.value) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentStudioBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        openedResult = if (savedInstanceState == null) viewModel.state.value.resultUri else savedInstanceState.getString(KEY_OPENED)
        showsDetails = savedInstanceState?.getBoolean(KEY_DETAILS) ?: showsDetails
        viewModel.state.value.design?.let {
            takeColorsFrom(it.imageUrl)
            Glide.with(this).load(it.imageUrl).centerCrop().into(binding.ivPoster)
        }
        fields = TextFields(binding.fields, viewModel::editText)
        fields.fill(viewModel.state.value.spec)
        binding.btnBrand.setOnClickListener { openOnTop(BrandFragment()) }

        binding.cardInput.setOnClickListener { pickPhoto() }
        binding.btnCreate.setOnClickListener { if (viewModel.state.value.inputUri == null) pickPhoto() else create() }
        binding.btnShowResult.setOnClickListener { viewModel.state.value.resultUri?.let { openResult(it) } }
        binding.btnDetails.setOnClickListener {
            showsDetails = !showsDetails
            showDetails()
        }
        showDetails()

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

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.refreshCredits()
                launch { viewModel.state.collect { render(it) } }
                launch {
                    brand.brand.collect {
                        binding.btnBrand.text = when {
                            it.isEmpty -> "Logonu ve iletişim bilgilerini ekle"
                            it.logo == null -> "Logonu ekle"
                            else -> "Logo ve iletişim bilgilerin eklenecek"
                        }
                    }
                }
                launch {
                    viewModel.credits.collect {
                        binding.tvCredits.isInvisible = it == null
                        binding.tvCredits.text = "Bugün ${it?.remaining} hakkın var, bu tasarım 1 hak kullanır. Yazıyı sonradan değiştirmek ücretsiz."
                    }
                }
            }
        }
    }

    private fun pickPhoto() =
        pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    private fun create() {
        val missing = fields.askForMissing(viewModel.state.value.spec)
        if (missing != null) {
            Toast.makeText(requireContext(), missing, Toast.LENGTH_LONG).show()
            return
        }
        if (shouldAskNotificationPermission()) askNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else viewModel.generate(brand.brand.value)
    }

    private fun render(state: StudioState) {
        binding.topBar.tvBarTitle.text = state.title
        fields.show(state.spec)
        formatChips.forEach { (chipId, format) -> if (format == state.format) binding.chipGroupFormat.check(chipId) }
        binding.sliderChange.value = state.changeLevel.toFloat()
        // Yazarken imleç başa dönmesin diye sadece dışarıdan değişince yazılır
        if (binding.etNote.text.toString() != state.note) binding.etNote.setText(state.note)

        showImage(binding.imageView, state.inputUri)
        binding.layoutPickHint.isVisible = state.inputUri == null
        binding.tvChangePhoto.isVisible = state.inputUri != null && !state.isGenerating

        binding.progressIndicator.isInvisible = !state.isGenerating
        binding.cardInput.isEnabled = !state.isGenerating
        binding.btnCreate.isEnabled = !state.isGenerating
        binding.btnCreate.text = when {
            state.isGenerating && state.generatingTitle != state.title -> "Önce ${state.generatingTitle} bitecek"
            state.isGenerating -> "Hazırlanıyor, 1-2 dakika sürer"
            state.inputUri == null -> "Fotoğraf seç"
            state.resultUri != null -> "Yeniden oluştur"
            else -> "Tasarımı oluştur"
        }
        binding.btnShowResult.isVisible = state.resultUri != null && !state.isGenerating

        if (state.resultUri != null && state.resultUri != openedResult && !isHidden) openResult(state.resultUri)
    }

    private fun openResult(uri: String) {
        openedResult = uri
        openOnTop(ResultFragment.of(uri))
    }

    private fun showDetails() {
        binding.layoutDetails.isVisible = showsDetails
        binding.btnDetails.setCompoundDrawablesRelativeWithIntrinsicBounds(
            0, 0, if (showsDetails) R.drawable.ic_up else R.drawable.ic_down, 0
        )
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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_OPENED, openedResult)
        outState.putBoolean(KEY_DETAILS, showsDetails)
    }

    override fun onDestroyView() { super.onDestroyView(); _binding = null }

    private companion object {
        const val KEY_OPENED = "opened_result"
        const val KEY_DETAILS = "shows_details"
    }
}
