package com.example.buzzai

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import com.example.buzzai.databinding.FragmentHistoryBinding
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Tasarımlarım: üretilen görseller, bitmiş tasarımlar ve videolar. */
class HistoryFragment : PageFragment() {

    override val showsNavigation = true

    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!

    private val adapter = HistoryAdapter { openOnTop(ResultFragment.of(it)) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.rvHistory.layoutManager = GridLayoutManager(requireContext(), resources.getInteger(R.integer.gallery_columns))
        binding.rvHistory.adapter = adapter
        binding.btnGoHome.setOnClickListener { (activity as MainActivity).openTab(R.id.navHome) }
        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, _ -> refresh() }

        // Üretim bu sayfa açıkken biterse liste kendiliğinden yenilensin
        val studio = ViewModelProvider(requireActivity())[StudioViewModel::class.java]
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                studio.state.map { it.isGenerating }.distinctUntilChanged().collect { refresh() }
            }
        }
    }

    // Üstte açılan sayfada eklenen veya silinen tasarım listeye yansısın
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && view != null) refresh()
    }

    private fun refresh() {
        val all = ImageStore(requireContext()).history()
        val items = when (binding.chipGroupFilter.checkedChipId) {
            R.id.chipImages -> all.filterNot { ImageStore.isVideo(it) }
            R.id.chipVideos -> all.filter { ImageStore.isVideo(it) }
            else -> all
        }
        adapter.submit(items)
        // Sayfa son tasarımın rengini alır
        all.firstOrNull()?.let { takeColorsFrom(it) }
        binding.chipGroupFilter.isVisible = all.isNotEmpty()
        binding.layoutEmpty.isVisible = items.isEmpty()
        binding.tvEmpty.text = if (all.isEmpty()) "İlk tasarımın burada duracak. Vitrinden bir afiş seç, ürününün fotoğrafını ekle."
        else if (binding.chipGroupFilter.checkedChipId == R.id.chipVideos) "Henüz videon yok. Bir görseli aç, yazı ekle ve \"Hareketli video yap\"a bas."
        else "Henüz görselin yok."
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.rvHistory.adapter = null
        _binding = null
    }
}
