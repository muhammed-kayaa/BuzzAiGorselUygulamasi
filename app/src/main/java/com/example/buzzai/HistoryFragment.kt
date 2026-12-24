package com.example.buzzai

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class HistoryFragment : Fragment() {

    // Üstte açılan sayfadan her dönüşte artar; yeni tasarım listede görünsün
    private val returned = MutableStateFlow(0)

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) returned.value++
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.fragment_history, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val rvHistory = view.findViewById<RecyclerView>(R.id.rvHistory)
        val tvEmpty = view.findViewById<TextView>(R.id.tvEmptyHistory)

        val adapter = HistoryAdapter(emptyList()) { clickedImageUrl ->
            // Bir resme tıklandığında ResultFragment'ı (Tam Boy / Kaydet ekranını) aç
            parentFragmentManager.beginTransaction()
                .hide(this@HistoryFragment)
                .add(R.id.fragment_container, ResultFragment().apply { arguments = bundleOf("imageUrl" to clickedImageUrl) })
                .addToBackStack(null) // Geri tuşuyla tekrar History'ye dönebilmek için
                .commit()
        }
        rvHistory.layoutManager = LinearLayoutManager(requireContext())
        rvHistory.adapter = adapter

        // Üretim bu sayfa açıkken biterse liste kendiliğinden yenilensin
        val store = ImageStore(requireContext().applicationContext)
        val viewModel = ViewModelProvider(requireActivity())[StudioViewModel::class.java]
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.map { it.isGenerating }.distinctUntilChanged().combine(returned) { _, _ -> }.collect {
                    val items = store.history()
                    adapter.submitList(items)
                    tvEmpty.isVisible = items.isEmpty()
                    rvHistory.isVisible = items.isNotEmpty()
                }
            }
        }
    }
}
