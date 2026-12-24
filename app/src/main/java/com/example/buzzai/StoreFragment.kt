package com.example.buzzai

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.buzzai.databinding.FragmentStoreBinding
import kotlinx.coroutines.launch

/** Üyelik. Paketler hazır olana kadar yalnızca gerçekten sunulanı anlatır. */
class StoreFragment : PageFragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_store, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val binding = FragmentStoreBinding.bind(view)
        binding.topBar.tvBarTitle.text = "Üyelik"
        val brand = ViewModelProvider(requireActivity())[BrandViewModel::class.java].brand.value
        setColors(PageColors.from(brand.color), animate = false)
        val credits = ViewModelProvider(requireActivity())[StudioViewModel::class.java].credits
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                credits.collect {
                    binding.tvDaily.text = if (it == null) "Her gün yapay zeka ile tasarım" else "Her gün yapay zeka ile ${it.limit} tasarım"
                }
            }
        }
    }
}
